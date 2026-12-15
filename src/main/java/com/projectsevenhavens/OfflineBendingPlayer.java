package com.projectsevenhavens;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.command.CooldownCommand;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.BendingPlayerLoadEvent;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.event.PlayerChangeSubElementEvent;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.Cooldown;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.storage.PlayerProfile;
import com.projectsevenhavens.storage.Database;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.Element.SubElement;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class OfflineBendingPlayer {

    /**
     * ConcurrentHashMap that contains all instances of ALL BendingPlayer, with UUID
     * key.
     */
    protected static final Map<UUID, OfflineBendingPlayer> PLAYERS = new ConcurrentHashMap<>();

    /**
     * ConcurrentHashMap that contains all instances of online BendingPlayer, with UUID
     * key.
     */
    protected static final Map<UUID, BendingPlayer> ONLINE_PLAYERS = new ConcurrentHashMap<>();

    /**
     * Queue of all the temporary elements, sorted by expiry time. Only for online players
     */
    protected static final PriorityQueue<Pair<Player, Long>> TEMP_ELEMENTS = new PriorityQueue<>(Comparator.comparingLong(Pair<Player, Long>::getRight));

    protected final OfflinePlayer player;
    protected final UUID uuid;
    protected boolean permaRemoved;
    protected boolean toggled;
    private Boolean savedBendingEnabled;
    protected boolean allPassivesToggled;
    protected boolean loading;

    protected final List<Element> elements = new ArrayList<>();
    protected final List<SubElement> subelements = new ArrayList<>();
    protected Map<Element, Long> tempElements = new HashMap<>();
    protected Map<SubElement, Long> tempSubElements = new HashMap<>();
    private record GrantEvent(Element element, Enum<?> action) {}
    private final Set<GrantEvent> dispatchingGrants = new HashSet<>();
    protected HashMap<Integer, String> abilities = new HashMap<>();
	private final Set<Integer> editingSlots = new HashSet<>();
    protected final Map<String, Cooldown> cooldowns = new HashMap<>();
    protected final Set<Element> toggledElements = new HashSet<>();
    protected final Set<Element> toggledPassives = new HashSet<>();



    private int currentSlot;
    private long lastAccessed;
    private long uncacheTime = 30_000; //This is the default time to unload after when the data is accessed by code, NOT when logging out
    private BukkitTask uncache;

    public OfflineBendingPlayer(@NotNull OfflinePlayer player) {
        this.player = player;
        this.uuid = player.getUniqueId();
        this.toggled = true;
        this.allPassivesToggled = true;
        this.loading = true;

        this.lastAccessed = System.currentTimeMillis();
    }

    public OfflineBendingPlayer(@NotNull OfflineBendingPlayer player) {
        this.player = Bukkit.getOfflinePlayer(player.uuid);
        this.missingElements.addAll(player.missingElements);
        this.missingSubs.addAll(player.missingSubs);
        this.missingTemporary.putAll(player.missingTemporary);
        this.uuid = player.uuid;
        this.permaRemoved = player.permaRemoved;
        this.toggled = player.toggled;
        this.savedBendingEnabled = player.savedBendingEnabled;
        this.allPassivesToggled = player.allPassivesToggled;
        this.loading = false;

        this.elements.addAll(player.elements);
        this.subelements.addAll(player.subelements);
        this.tempElements.putAll(player.tempElements);
        this.tempSubElements.putAll(player.tempSubElements);
        this.abilities.putAll(player instanceof BendingPlayer online && online.spiritSwitch().active()
                ? online.spiritSwitch().original() : player.savedBinds());
        this.cooldowns.putAll(player.cooldowns);
        this.toggledElements.addAll(player.toggledElements);
        this.toggledPassives.addAll(player.toggledPassives);

        this.currentSlot = player.currentSlot;
        this.lastAccessed = System.currentTimeMillis();
    }

    public OfflineBendingPlayer(@NotNull UUID playerUUID) {
        this(Bukkit.getOfflinePlayer(playerUUID));
    }

    // Only the detached SQL read runs off-thread. The main thread publishes a fully resolved
    // profile for the current login, or drops this request if a reload retired its database.
    private record Load(Database db, CompletableFuture<PlayerProfile> data, CompletableFuture<OfflineBendingPlayer> ready) {}
    private static final Map<UUID, Load> LOADING = new ConcurrentHashMap<>();
    private static volatile boolean retiring;
    static void resumeLoads() { retiring = false; }

    private static final Set<CompletableFuture<OfflineBendingPlayer>> scheduledLoads = ConcurrentHashMap.newKeySet();
    private final Set<String> missingElements = new java.util.LinkedHashSet<>();
    private final Set<String> missingSubs = new java.util.LinkedHashSet<>();
    private final Map<String, Long> missingTemporary = new HashMap<>();

    protected static CompletableFuture<OfflineBendingPlayer> loadAsync(@NotNull final UUID uuid, boolean onStartup) {
        if (retiring) return CompletableFuture.failedFuture(new java.util.concurrent.CancellationException("Player data is reloading"));
        if (!Bukkit.isPrimaryThread()) {
            var result = new CompletableFuture<OfflineBendingPlayer>();
            final var requested = DBConnection.sql;
            if (requested == null || !DBConnection.isOpen()) return CompletableFuture.failedFuture(new IllegalStateException("Player database is unavailable"));
            scheduledLoads.add(result);
            result.whenComplete((v, error) -> scheduledLoads.remove(result));
            if (retiring || requested != DBConnection.sql || !DBConnection.isOpen()) {
                result.cancel(false);
                return result;
            }
            Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
                if (requested != DBConnection.sql || result.isDone()) {
                    result.cancel(false);
                    return;
                }
                try {
                    loadAsync(uuid, onStartup).whenComplete((value, error) -> {
                        if (error == null) result.complete(value);
                        else result.completeExceptionally(error);
                    });
                } catch (RuntimeException failure) {
                    result.completeExceptionally(failure);
                }
            });
            return result;
        }
        OfflineBendingPlayer cached = PLAYERS.get(uuid);
        if (cached != null) {
            Player current = Bukkit.getPlayer(uuid);
            if (current != null && (!(cached instanceof BendingPlayer bp) || bp.getPlayer() != current)) {
                cached = convertToOnline(cached);
            }
            if (cached != null) {
                cached.lastAccessed = System.currentTimeMillis();
                return CompletableFuture.completedFuture(cached);
            }
        }
        Load pending = LOADING.get(uuid);
        if (pending != null) return pending.ready();
        if (!DBConnection.isOpen()) return CompletableFuture.failedFuture(new IllegalStateException("Player database is unavailable"));

        Database db = DBConnection.sql;
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        boolean includeCooldowns = ProjectSevenHavens.isDatabaseCooldownsEnabled();
        var data = db.submit(connection -> PlayerProfile.read(connection, uuid, name, includeCooldowns));
        Load request = new Load(db, data, new CompletableFuture<>());
        LOADING.put(uuid, request);
        data.whenComplete((profile, error) -> {
            if (LOADING.get(uuid) != request || !ProjectSevenHavens.plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> finishLoad(uuid, request, onStartup ? 20 : 0));
        });
        return request.ready();
    }

    /** Legacy synchronous callers on the server thread may wait for SQL, never for a Bukkit task. */
    protected static OfflineBendingPlayer loadNow(UUID uuid) {
        var ready = loadAsync(uuid, false);
        Load request = LOADING.get(uuid);
        if (!ready.isDone() && request != null) {
            request.db().flush();
            finishLoad(uuid, request, 0);
        }
        return ready.getNow(null);
    }

    private static void finishLoad(UUID uuid, Load request, int retries) {
        if (LOADING.get(uuid) != request || DBConnection.sql != request.db()) return;
        try {
            PlayerProfile data = request.data().join();
            // At initial enable, dependent plugins may register elements and moves a few ticks later.
            if (retries > 0 && (hasUnknownAddon(data.elements()) || hasUnknownAddon(data.subelements())
                    || data.slots().values().stream().anyMatch(name -> CoreAbility.getAbility(name) == null))) {
                Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> finishLoad(uuid, request, retries - 1), 5L);
                return;
            }
            Player online = Bukkit.getPlayer(uuid);
            OfflineBendingPlayer result = online == null ? new OfflineBendingPlayer(uuid) : new BendingPlayer(online);
            result.restore(data);
            result.loading = false;
            PLAYERS.put(uuid, result);
            if (result instanceof BendingPlayer active) {
                ONLINE_PLAYERS.put(uuid, active);
                active.postLoad();
            } else {
                result.uncacheAfter(30_000);
            }
            if (LOADING.remove(uuid, request)) {
                Bukkit.getPluginManager().callEvent(new BendingPlayerLoadEvent(result));
                request.ready().complete(result);
            }
        } catch (RuntimeException failure) {
            if (LOADING.remove(uuid, request)) {
                OfflineBendingPlayer partial = PLAYERS.remove(uuid);
                if (partial instanceof BendingPlayer online) ONLINE_PLAYERS.remove(uuid, online);
                request.ready().completeExceptionally(failure);
                ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE, "Could not load bending data for " + uuid, failure);
            }
        }
    }

    private static boolean hasUnknownAddon(String stored) {
        if (stored == null || !stored.contains(";")) return false;
        for (String name : stored.substring(stored.indexOf(';') + 1).split(",")) {
            if (!name.isBlank() && Element.getElement(name) == null) return true;
        }
        return false;
    }

    private static String codes(String stored) {
        return stored == null || "null".equalsIgnoreCase(stored) ? "" : stored.split(";", 2)[0];
    }

    private void restore(PlayerProfile data) {
        String primary = codes(data.elements());
        if (primary.contains("a")) elements.add(Element.AIR);
        if (primary.contains("w")) elements.add(Element.WATER);
        if (primary.contains("e")) elements.add(Element.EARTH);
        if (primary.contains("f")) elements.add(Element.FIRE);
        if (primary.contains("c")) elements.add(Element.CHI);
        restoreExtras(data.elements(), false);

        String secondary = codes(data.subelements());
        if (secondary.contains("m")) subelements.add(Element.METAL);
        if (secondary.contains("v")) subelements.add(Element.LAVA);
        if (secondary.contains("s")) subelements.add(Element.SAND);
        if (secondary.contains("c")) subelements.add(Element.COMBUSTION);
        if (secondary.contains("l")) subelements.add(Element.LIGHTNING);
        if (secondary.contains("t")) subelements.add(Element.SPIRITUAL);
        if (secondary.contains("f")) subelements.add(Element.FLIGHT);
        if (secondary.contains("i")) subelements.add(Element.ICE);
        if (secondary.contains("h")) subelements.add(Element.HEALING);
        if (secondary.contains("b")) subelements.add(Element.BLOOD);
        if (secondary.contains("p")) subelements.add(Element.PLANT);
        if (secondary.contains("r")) subelements.add(Element.BLUE_FIRE);
        if (secondary.contains("n")) subelements.add(Element.SOUND);
        if (secondary.contains("d")) subelements.add(Element.DAGGERS);
        if (secondary.contains("g")) subelements.add(Element.ENERGY);
        restoreExtras(data.subelements(), true);
        permaRemoved = data.removed();
        savedBendingEnabled = data.bendingEnabled();
        if (savedBendingEnabled != null) toggled = savedBendingEnabled;
        data.slots().forEach((slot, name) -> {
            CoreAbility ability = CoreAbility.getAbility(name);
            if (ability != null && ability.isEnabled()) abilities.put(slot, ability.getName());
        });
        data.cooldowns().forEach((name, until) -> {
            if (name != null && until > System.currentTimeMillis()) cooldowns.put(name, new Cooldown(until, true));
        });
        data.temporary().forEach((name, until) -> {
            if (name == null || name.isBlank()) return;
            Element element = Element.getElement(name);
            if (element instanceof SubElement sub) tempSubElements.put(sub, until);
            else if (element != null) tempElements.put(element, until);
            else missingTemporary.put(name, until);
        });
    }

    private void restoreExtras(String stored, boolean sub) {
        if (stored == null || !stored.contains(";")) return;
        for (String name : stored.substring(stored.indexOf(';') + 1).split(",")) {
            if (name.isBlank()) continue;
            Element extra = Element.getElement(name);
            if (sub && extra instanceof SubElement child) {
                if (!subelements.contains(child)) subelements.add(child);
            } else if (!sub && extra != null && !(extra instanceof SubElement)) {
                if (!elements.contains(extra)) elements.add(extra);
            } else {
                (sub ? missingSubs : missingElements).add(name);
            }
        }
    }

    static void prepareForShutdown() {
        retiring = true;
        // Retire cross-thread requests before the scheduler cancels their main-thread bridge.
        scheduledLoads.forEach(future -> future.cancel(false));
        for (var entry : LOADING.entrySet()) {
            if (LOADING.remove(entry.getKey(), entry.getValue())) entry.getValue().ready().cancel(false);
        }
        if (DBConnection.isOpen() && ProjectSevenHavens.isDatabaseCooldownsEnabled()) {
            for (BendingPlayer player : ONLINE_PLAYERS.values()) player.saveCooldowns(true);
        }
    }

    /** Snapshot permanent grants only. hasElement also includes temporary access. */
    public void saveElements() {
		DBConnection.sql.modifyQuery("UPDATE psh_players SET element = ? WHERE uuid = ?", storedElements(), uuid.toString());
	}

	/** The profile underneath a temporary Spirit switch, for committed element edits. */
	public final List<Element> savedElements() {
		return List.copyOf(elements);
	}

	private String storedElements() {
        StringBuilder saved = new StringBuilder();
        if (elements.contains(Element.AIR)) saved.append('a');
        if (elements.contains(Element.WATER)) saved.append('w');
        if (elements.contains(Element.EARTH)) saved.append('e');
        if (elements.contains(Element.FIRE)) saved.append('f');
        if (elements.contains(Element.CHI)) saved.append('c');
        appendExtras(saved, elements, Arrays.asList(Element.getAddonElements()), missingElements);
        return saved.toString();
    }

    public void saveSubElements() {
		DBConnection.sql.modifyQuery("UPDATE psh_players SET subelement = ? WHERE uuid = ?", storedSubElements(), uuid.toString());
	}

	/** Persist one admin edit as one SQL update, including the permanent removal flag. */
	public void saveElementAccess() {
		DBConnection.sql.modifyQuery("UPDATE psh_players SET element = ?, subelement = ?, permaremoved = ? WHERE uuid = ?",
				storedElements(), storedSubElements(), Boolean.toString(permaRemoved), uuid.toString());
	}

	private String storedSubElements() {
        StringBuilder saved = new StringBuilder();
        if (subelements.contains(Element.METAL)) saved.append('m');
        if (subelements.contains(Element.LAVA)) saved.append('v');
        if (subelements.contains(Element.SAND)) saved.append('s');
        if (subelements.contains(Element.COMBUSTION)) saved.append('c');
        if (subelements.contains(Element.LIGHTNING)) saved.append('l');
        if (subelements.contains(Element.SPIRITUAL)) saved.append('t');
        if (subelements.contains(Element.FLIGHT)) saved.append('f');
        if (subelements.contains(Element.ICE)) saved.append('i');
        if (subelements.contains(Element.HEALING)) saved.append('h');
        if (subelements.contains(Element.BLOOD)) saved.append('b');
        if (subelements.contains(Element.PLANT)) saved.append('p');
        if (subelements.contains(Element.BLUE_FIRE)) saved.append('r');
        if (subelements.contains(Element.SOUND)) saved.append('n');
        if (subelements.contains(Element.DAGGERS)) saved.append('d');
        if (subelements.contains(Element.ENERGY)) saved.append('g');
        appendExtras(saved, subelements, Arrays.asList(Element.getAddonSubElements()), missingSubs);
        return saved.toString();
    }

    private static void appendExtras(StringBuilder saved, List<? extends Element> owned,
                                     List<? extends Element> addons, Set<String> missing) {
        Set<String> names = new java.util.LinkedHashSet<>();
        for (Element element : owned) if (addons.contains(element)) names.add(element.getName());
        names.addAll(missing);
        if (!names.isEmpty()) saved.append(';').append(String.join(",", names)).append(',');
        if (saved.isEmpty()) saved.append("NULL");
    }

    public void saveTempElements() {
        if (!ownsProfile()) return;
        Map<String, Long> times = new HashMap<>(missingTemporary);
        tempElements.forEach((element, time) -> times.put(element.getName(), time));
        tempSubElements.forEach((element, time) -> times.put(element.getName(), time));
        PlayerProfile.saveTimes(DBConnection.sql, uuid, times, false, true);
    }

    /**
     * Binds an ability to the hotbar slot that the player is on.
     *
     * @param ability The ability name to bind
     * @see #bindAbility(String, int)
     */
    public void bindAbility(final String ability) {
        bindAbility(ability, getCurrentSlot() + 1);
    }

    /**
     * Binds an Ability to a specific hotbar slot.
     *
     * @param ability The ability name to bind
     * @param slot The slot to bind on
     * @see #bindAbility(String)
     */
    public void bindAbility(final String ability, final int slot) {
        if (slot < 1 || slot > 9) return;
        if (this instanceof BendingPlayer active && MultiAbilityManager.hasMultiAbilityBound(active.getPlayer())) {
            ChatUtil.sendBrandingMessage(active.getPlayer(), UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Bind.CantEditBinds"));
            return;
        }
        var move = CoreAbility.getAbility(ability);
        if (move == null || !editSlot(slot, move)) return;
        if (this instanceof BendingPlayer active) {
            ChatUtil.sendBrandingMessage(active.getPlayer(), UiColors.POSITIVE + ConfigManager.languageConfig.get()
                    .getString("Commands.Bind.SuccessfullyBound").replace("{ability}", move.getElement().getColor() + move.getName() + UiColors.POSITIVE)
                    .replace("{slot}", UiColors.TITLE + String.valueOf(slot) + UiColors.POSITIVE));
        }
    }

    public boolean clearBinding(int slot) {
        return slot >= 1 && slot <= 9 && editSlot(slot, null);
    }

    /** Preflight every occupied slot before committing one complete hotbar change. */
    public boolean clearBindings() {
        if (!ownsProfile() || !currentForEdit() || !editingSlots.isEmpty()) return false;
        var original = abilities;
        var before = new HashMap<>(original);
        if (before.isEmpty()) return true;
        for (int slot = 1; slot <= 9; slot++) editingSlots.add(slot);
        try {
            for (int slot = 1; slot <= 9; slot++) {
                String previous = before.get(slot);
                if (previous == null) continue;
                var event = new PlayerBindChangeEvent(getPlayer(), previous, slot, false, false);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled() || !ownsProfile() || !currentForEdit()
                        || original != abilities || !before.equals(abilities)) return false;
            }
        } finally {
            editingSlots.clear();
        }
        // Release the preflight lock before dispatching end handlers. Their subsequent edits win.
        setAbilities(new HashMap<>());
        if (!ownsProfile()) return false;
        if (this instanceof BendingPlayer active) {
            com.projectsevenhavens.board.BendingBoardManager.updateAllSlots(active.getPlayer());
        }
        return savedBinds().isEmpty();
    }

    boolean editingSlot(int slot) {
        return editingSlots.contains(slot);
    }

    private boolean currentForEdit() {
        if (retiring || PLAYERS.get(uuid) != this) return false;
        if (this instanceof BendingPlayer active) {
            return active.getPlayer().isOnline() && ONLINE_PLAYERS.get(uuid) == this
                    && !Preset.editingMode(active.getPlayer());
        }
        return Bukkit.getPlayer(uuid) == null;
    }

    private boolean editSlot(int slot, CoreAbility move) {
        if (!currentForEdit() || !editingSlots.add(slot)) return false;
        try {
            var original = abilities;
            String previous = original.get(slot);
            String replacement = move == null ? null : move.getName();
            if (previous == null && move == null) return true;
            var event = new PlayerBindChangeEvent(getPlayer(), move == null ? previous : replacement, slot, move != null, false);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !currentForEdit()) return false;
            if (move != null && (isPermaRemoved() || CoreAbility.getAbility(replacement) != move
                    || move instanceof ComboAbility && !(this instanceof BendingPlayer)
                    || this instanceof BendingPlayer active && !active.canBindSlot(move))) return false;
            // Include permission callbacks in the comparison. A preset or a new overlay wins the race.
            if (!currentForEdit() || original != abilities || !java.util.Objects.equals(previous, original.get(slot))) return false;
            if (move == null) original.remove(slot);
            else original.put(slot, replacement);
            saveAbility(replacement, slot);
            if (this instanceof BendingPlayer active) {
                BendingListener.bindingChanged(active.getPlayer(), slot, previous, replacement);
                if (currentForEdit()) com.projectsevenhavens.board.BendingBoardManager.updateAllSlots(active.getPlayer());
            }
            return true;
        } finally {
            editingSlots.remove(slot);
        }
    }

    /**
     * Save the bound ability in the slot to the database
     * @param ability The ability to save
     * @param slot The slot we are saving
     */
    public void saveAbility(final String ability, final int slot) {
        if (this instanceof BendingPlayer active && active.spiritSwitch().active()) return;
        if (slot < 1 || slot > 9) return;
        // Temp code to block modifications of binds, Should be replaced when bind event is added.
        if (this instanceof BendingPlayer && MultiAbilityManager.playerAbilities.containsKey((Player)this.getPlayer())) {
            return;
        }

        DBConnection.sql.modifyQuery("UPDATE psh_players SET slot" + slot + " = ? WHERE uuid = ?", (this.abilities.get(slot) == null ? "null" : abilities.get(slot)), uuid.toString());
    }

    /**
     * Gets the list of elements the {@link BendingPlayer} knows.
     *
     * @return a list of elements
     */
    public List<Element> getElements() {
        return this.elements;
    }

    /**
     * Gets the list of subelements the {@link BendingPlayer} knows.
     *
     * @return a list of subelements
     */
    public List<SubElement> getSubElements() {
        return this.subelements;
    }

    /**
     * Get the list of temporary elements and subelements the {@link BendingPlayer} has.
     *
     * @return a map of temporary elements and subelements
     */
    public Map<Element, Long> getTempElements() {
        return this.tempElements;
    }

    /**
     * Get the list of temporary subelements the {@link BendingPlayer} has.
     *
     * Temporary subelements are a bit more confusing than elements. If a subelement's expirary
     * is set to -1, it means it is linked with the temporary parent element. When that parent
     * element is removed, the sub should be removed as well.
     *
     * @return a map of temporary subelements
     */
    public Map<SubElement, Long> getTempSubElements() {
        return this.tempSubElements;
    }

    /**
     * Gets the unique identifier of the {@link BendingPlayer}.
     *
     * @return the uuid
     */
    public UUID getUUID() {
        return this.uuid;
    }

    /**
     * Convenience method to {@link #getUUID()} as a string.
     *
     * @return string version of uuid
     */
    public String getUUIDString() {
        return this.uuid.toString();
    }

    /**
     * Gets the name of the {@link BendingPlayer}.
     *
     * @return the player name
     */
    public String getName() {
        return this.player.getName();
    }

    /**
     * Gets the Ability bound to the slot that the player is in.
     *
     * @return The Ability name bounded to the slot
     */
    public String getBoundAbilityName() {
        final int slot = getCurrentSlot() + 1;
        final String name = this.getAbilities().get(slot);

        return name != null ? name : "";
    }

    public int getCurrentSlot() {
        return this.currentSlot;
    }

    /**
     * Sets the currently held slot
     * @param slot The slot number
     */
    public void setCurrentSlot(int slot) {
        this.currentSlot = slot;
    }

    /**
     * Gets the map of abilities that the {@link BendingPlayer} knows.
     *
     * @return map of abilities
     */
    public HashMap<Integer, String> getAbilities() {
        return this.abilities;
    }



    /**
     * Adds an element to the {@link BendingPlayer}'s known list.
     *
     * @param element The element to add.
     */
    public void addElement(final Element element) {
		if (!this.elements.contains(element)) this.elements.add(element);
    }

    /**
     * Adds a subelement to the {@link BendingPlayer}'s known list.
     *
     * @param subelement The subelement to add.
     */
    public void addSubElement(final SubElement subelement) {
        if (!this.subelements.contains(subelement)) this.subelements.add(subelement);
    }

    /**
     * Checks to see if a player can bend a specific sub element. Used when
     * checking addon sub elements.
     *
     * @param sub SubElement to check for.
     * @return true If the player has permission to bend that subelement.
     */
    public boolean canUseSubElement(final SubElement sub) {
        if (sub == Element.SOUND || sub == Element.DAGGERS || sub == Element.ENERGY) return hasElement(sub);
        return this.subelements.contains(sub);
    }

    public CoreAbility getBoundAbility() {
        return CoreAbility.getAbility(this.getBoundAbilityName());
    }

    /**
     * Gets the cooldown time of the ability.
     *
     * @param ability The ability to check
     * @return the cooldown time
     *         <p>
     *         or -1 if cooldown doesn't exist
     *         </p>
     */
    public long getCooldown(final String ability) {
        if (this.cooldowns.containsKey(ability)) {
            return this.cooldowns.get(ability).getCooldown();
        }

        return -1;
    }

    /**
     * Removes the cooldown of an ability.
     *
     * @param ability The ability's cooldown to remove
     */
    public void removeCooldown(final String ability) {
        this.cooldowns.remove(ability);
    }

    /**
     * Removes the cooldown of an ability
     * @param ability The ability whose cooldown to remove
     */
    public void removeCooldown(@NotNull final CoreAbility ability) {
        this.removeCooldown(ability.getName());
    }

    /**
     * Remove all cooldowns that have expired
     */
    protected void removeOldCooldowns() {
        this.cooldowns.entrySet().removeIf(entry -> System.currentTimeMillis() >= entry.getValue().getCooldown());
    }

    /**
     * Gets the map of cooldowns of the {@link BendingPlayer}.
     *
     * @return map of cooldowns
     */
    public Map<String, Cooldown> getCooldowns() {
        return this.cooldowns;
    }

    public boolean isOnCooldown(@NotNull final Ability ability) {
        return this.isOnCooldown(ability.getName());
    }

    /**
     * Checks to see if a specific ability is on cooldown.
     *
     * @param ability The ability name to check
     * @return true if the cooldown map contains the ability
     */
    public boolean isOnCooldown(final String ability) {
        Cooldown value = this.cooldowns.get(ability);
		return value != null && value.getCooldown() > System.currentTimeMillis();
    }

    public void addCooldown(final Ability ability, final long cooldown, final boolean database) {
        this.addCooldown(ability.getName(), cooldown, database);
    }

    public void addCooldown(final Ability ability, final boolean database) {
        this.addCooldown(ability.getName(), ability.getCooldown(), database);
    }

    public void addCooldown(final Ability ability, final long cooldown) {
        this.addCooldown(ability, cooldown, false);
    }

    public void addCooldown(final Ability ability) {
        this.addCooldown(ability, false);
    }

    public void addCooldown(final String ability, final long cooldown) {
        this.addCooldown(ability, cooldown, false);
    }

    /**
     * Applies a cooldown for an ability to the current BendingPlayer.
     * @param ability The ability to apply the cooldown to
     * @param cooldown The cooldown time
     * @param database Whether to save the cooldown to the database
     */
    public void addCooldown(final String ability, final long cooldown, final boolean database) {
        if (cooldown <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
		this.cooldowns.put(ability, new Cooldown(now + Math.min(cooldown, Long.MAX_VALUE - now), database));

        CooldownCommand.addCooldownType(ability);
    }

    /**
     * Commits cooldowns to the database
     */
    public void saveCooldowns(boolean async) {
        Map<String, Long> times = new HashMap<>();
        long now = System.currentTimeMillis();
        cooldowns.forEach((name, cooldown) -> {
            if (cooldown.isDatabase() && cooldown.getCooldown() > now) times.put(name, cooldown.getCooldown());
        });
        PlayerProfile.saveTimes(DBConnection.sql, uuid, times, true, async);
    }

    public void saveCooldowns() {
        this.saveCooldowns(true);
    }

    /**
     * Returns true if this BendingPlayer is fully loaded
     * @return True if the player is fully loaded
     */
    public boolean isLoaded() {
        return !this.loading;
    }

    /**
     * Checks to see if the {@link BendingPlayer} knows a specific element.
     *
     * @param element The element to check
     * @return true If the player knows the element
     */
    public boolean hasElement(@NotNull final Element element) {
        if (element == Element.GLOBAL) return true;
        if (element == Element.AVATAR) {
            return getPlayer() instanceof Player online && online.hasPermission("bending.avatar");
        } else if (element == Element.ENERGY) {
            return hasSubElement(Element.ENERGY);
        } else if (element == Element.SOUND || element == Element.DAGGERS) {
            SubElement branch = (SubElement) element;
            return hasElement(branch.getParentElement()) && hasSubElement(branch);
        } else if (hasTempElement(element)) {
            return true;
        } else if (!(element instanceof SubElement)) {
            return getElements().contains(element);
        } else {
            return this.hasSubElement((SubElement) element);
        }
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a specific subelement.
     *
     * @param sub The subelement to check
     * @return true If the player knows the element
     */
    public boolean hasSubElement(@NotNull final SubElement sub) {
        // Avatar is a live permission, never one of the four permanent or temporary elemental grants.
        if (sub == Element.ENERGY) {
            if (!hasElement(Element.AVATAR)) return false;
            if (this instanceof BendingPlayer active && active.hasSubElementPermission(sub)) return true;
        }
        return this.subelements.contains(sub) || hasTempSubElement(sub);
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary element.
     * @param element The element to check
     * @return true If the player has the element
     */
    public boolean hasTempElement(@NotNull final Element element) {
        if (element.isAvatarElement() && hasTempElement(Element.AVATAR)) return true;

        if (element instanceof SubElement) return this.hasTempSubElement((SubElement) element);
        return this.tempElements.containsKey(element) && this.tempElements.get(element) > System.currentTimeMillis();
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary subelement. Includes subelements tied to temp parent elements
     * @param sub The subelement to check
     * @return true If the player has the subelement
     */
    public boolean hasTempSubElement(@NotNull final SubElement sub) {
        long expiry = tempSubElements.getOrDefault(sub, 0L);
        return expiry == -1L ? hasTemporaryParent(sub) : expiry > System.currentTimeMillis();
    }

    protected boolean hasTemporaryParent(SubElement sub) {
        if (sub instanceof Element.MultiSubElement multi) {
            for (Element parent : multi.getParentElements()) if (hasTempElement(parent)) return true;
            return false;
        }
        return hasTempElement(sub.getParentElement());
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary subelement that is not linked to a parent element
     * @param sub The subelement to check
     * @return true If the player has the subelement
     */
    public boolean hasTempSubElementExcludeParents(@NotNull final SubElement sub) {
        return this.tempSubElements.containsKey(sub) && this.tempSubElements.get(sub) > System.currentTimeMillis();
    }

    /**
     * Checks to see if the {@link BendingPlayer} has any temporary elements that have not expired.
     * @return true If the player has any temporary elements
     */
    public boolean hasTempElements() {
        Map<Element, Long> tempMap = new HashMap<>(this.tempElements);
        tempMap.putAll(this.tempSubElements);
        return tempMap.entrySet().stream().anyMatch(entry -> entry.getValue() > System.currentTimeMillis());
    }

    /**
     * Gets the time that a temporary element expires. If the element is not temporary, it will return -1.
     * If the element has already expired but the user isn't online, it will return 0.
     * @param element The element to check
     * @return The time the element expires, or -1 if it is not temporary
     */
    public long getTempElementTime(@NotNull final Element element) {
        if (element instanceof SubElement) return this.getTempSubElementTime((SubElement) element);
        return this.tempElements.getOrDefault(element, -1L);
    }

    /**
     * Gets the time that a temporary subelement expires. If the subelement is not temporary, it will return -1.
     * If the subelement has already expired but the user isn't online, it will return 0.
     * @param sub The subelement to check
     * @return The time the subelement expires, or -1 if it is not temporary
     */
    public long getTempSubElementTime(@NotNull final SubElement sub) {
        return this.tempSubElements.getOrDefault(sub, -1L);
    }

    /**
     * Gets the time that a temporary element expires, relative to now. If the element is not temporary, it will return 0.
     * @param element The element to check
     * @return The relative time the element expires, or 0 if it is not temporary
     */
    public long getTempElementRelativeTime(@NotNull final Element element) {
        if (element instanceof SubElement sub) return getTempSubElementRelativeTime(sub);
        return Math.max(0, tempElements.getOrDefault(element, 0L) - System.currentTimeMillis());
    }

    /**
     * Gets the time that a temporary subelement expires, relative to now. If the subelement is not temporary, it will return 0.
     * @param sub The subelement to check
     * @return The relative time the subelement expires, or 0 if it is not temporary
     */
    public long getTempSubElementRelativeTime(@NotNull final SubElement sub) {
        long expiry = tempSubElements.getOrDefault(sub, 0L);
        if (expiry == -1L) {
            expiry = 0;
            for (var entry : tempElements.entrySet()) {
                Element parent = entry.getKey();
                if (sub.childOf(parent) || (parent == Element.AVATAR && sub.getParentElement().isAvatarElement())) {
                    expiry = Math.max(expiry, entry.getValue());
                }
            }
        }
        return Math.max(0, expiry - System.currentTimeMillis());
    }

    /**
     * Checks to see if the {@link BendingPlayer} is a bender.
     *
     * @return true If the player is a bender.
     */
    public boolean isBender() {
        return !this.elements.isEmpty();
    }

    /**
     * Checks to see if this {@link OfflineBendingPlayer} is an instanceof {@link BendingPlayer}.
     * @return Is the player online
     */
    public boolean isOnline() {
        return this instanceof BendingPlayer;
    }

    /**
     * Checks if the {@link BendingPlayer} has the specified element toggled on
     *
     * @param element The element to check
     * @return true if the element is toggled on
     */
    public boolean isElementToggled(final Element element) {
        return enabledByParents(element, toggledElements);
    }

    /**
     * Checks if the {@link BendingPlayer} has the specified element's passives toggled on
     *
     * @param element The element to check
     * @return true if the element's passives are toggled on
     */
    public boolean isPassiveToggled(final Element element) {
        return enabledByParents(element, toggledPassives);
    }

    // Parent switches mask a child's own setting without changing it.
    private static boolean enabledByParents(Element element, Set<Element> disabled) {
        if (disabled.contains(element)) return false;
        if (element instanceof Element.MultiSubElement multi) {
            for (Element parent : multi.getParentElements()) {
                if (!enabledByParents(parent, disabled)) return false;
            }
        } else if (element instanceof SubElement child) {
            return enabledByParents(child.getParentElement(), disabled);
        }
        return true;
    }

    /**
     * Checks if the {@link BendingPlayer} is permaremoved.
     *
     * @return true If the player is permaremoved
     */
    public boolean isPermaRemoved() {
        return this.permaRemoved;
    }

    /**
     * Checks if the {@link BendingPlayer} has bending toggled on.
     *
     * @return true If bending is toggled on
     */
    public boolean isToggled() {
        return this.toggled;
    }

    /** Last preference read from player data, or null for a legacy profile that has not logged in. */
    public @Nullable Boolean getSavedBendingEnabled() {
        return savedBendingEnabled;
    }

    /**
     * Checks if the {@link BendingPlayer} has bending passives toggled on.
     *
     * @return true If passives are toggled on
     */
    public boolean isToggledPassives() {
        return this.allPassivesToggled;
    }

    /** Snapshot the real hotbar even when ability-specific controls are temporarily displayed. */
    public HashMap<Integer, String> savedBinds() {
        if (this instanceof BendingPlayer online) {
            var underlying = MultiAbilityManager.playerAbilities.get(online.getPlayer());
            if (underlying != null) return new HashMap<>(underlying);
        }
        return new HashMap<>(abilities);
    }

    /** Install a whole hotbar after an atomic preset swap or a permission change. */
    public void applySavedBinds(Map<Integer, String> bindings) {
        applySavedBinds(bindings, false);
    }

    /** Install a committed offhand exchange before ending old casts or dispatching unbind callbacks. */
    public void applyOffhandBinds(Map<Integer, String> bindings) {
        applySavedBinds(bindings, true);
    }

    private void applySavedBinds(Map<Integer, String> bindings, boolean offhand) {
        var before = savedBinds();
        var replacement = new HashMap<>(bindings);
        if (this instanceof BendingPlayer online) {
            Player active = online.getPlayer();
            if (MultiAbilityManager.playerAbilities.containsKey(active)) {
                MultiAbilityManager.playerAbilities.put(active, replacement);
            } else {
                abilities = replacement;
            }
            if (offhand) BendingListener.interruptLoadout(active);
            for (int slot = 1; slot <= 9; slot++) {
                if (online != BendingPlayer.getBendingPlayer(active)) return;
                // A prior ability's end handler can replace the whole bar or edit another slot.
                var live = MultiAbilityManager.playerAbilities.getOrDefault(active, abilities);
                if (java.util.Objects.equals(live.get(slot), bindings.get(slot))) {
                    BendingListener.bindingChanged(active, slot, before.get(slot), bindings.get(slot));
                }
            }
        } else {
            abilities = replacement;
        }
    }

    /**
     * Sets the {@link BendingPlayer}'s abilities. This method also saves the
     * abilities to the database.
     *
     * @param abilities The abilities to set/save
     */
    public void setAbilities(@NotNull final HashMap<Integer, String> abilities) {
        if (!ownsProfile() || savedBinds().equals(abilities)) return;
        // Queue the complete edit first. Slot changes made by end handlers must be saved after it.
        if (!(this instanceof BendingPlayer online && online.spiritSwitch().active())) persistSlots(abilities, false);
        applySavedBinds(abilities);
    }

    final void persistSlots(Map<Integer, String> slots, boolean includeElements) {
        final Object[] values = new Object[includeElements ? 11 : 10];
        for (int slot = 1; slot <= 9; slot++) {
            final String ability = slots.get(slot);
            values[slot - 1] = ability == null ? "null" : ability;
        }
        if (includeElements) values[9] = storedElements();
        values[values.length - 1] = this.uuid.toString();
        DBConnection.sql.modifyQuery("UPDATE psh_players SET slot1 = ?, slot2 = ?, slot3 = ?, "
                + "slot4 = ?, slot5 = ?, slot6 = ?, slot7 = ?, slot8 = ?, slot9 = ?"
                + (includeElements ? ", element = ?" : "") + " WHERE uuid = ?", values);
    }

    /**
     * Sets the {@link BendingPlayer}'s element. If the player had elements
     * before they will be overwritten.
     *
     * @param element The element to set
     */
    public void setElement(@NotNull final Element element) {
        this.elements.clear();
        this.elements.add(element);
    }

    /** Revoke permanent grants together. Temporary grants keep expiring while access is suspended. */
	public void revokePermanentBending() {
		this.permaRemoved = true;
		elements.clear();
		subelements.clear();
		saveElementAccess();
	}

	/** Change the access flag without granting elements. */
	public void setPermaRemoved(final boolean permaRemoved) {
        this.permaRemoved = permaRemoved;
        DBConnection.sql.modifyQuery("UPDATE psh_players SET permaremoved = ? WHERE uuid = ?", Boolean.toString(permaRemoved), uuid.toString());
    }

    private static NamespacedKey toggleKey(String group, Element element) {
        String suffix = element == null ? "" : "/" + java.util.HexFormat.of().formatHex(
                element.getName().toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new NamespacedKey("projectsevenhavens", "disabled_" + group + suffix);
    }

    /** Restore before registering any passives, including after a cached profile reconnects. */
    protected final void restoreTogglePreferences() {
        if (!(this instanceof BendingPlayer active) || !ownsProfile()) return;
        var data = active.getPlayer().getPersistentDataContainer();
        toggled = !data.has(toggleKey("bending", null), PersistentDataType.BYTE);
        rememberBendingToggle();
        allPassivesToggled = !data.has(toggleKey("passives", null), PersistentDataType.BYTE);
        toggledElements.clear();
        toggledPassives.clear();
        List<Element> registered = new ArrayList<>(Arrays.asList(Element.getAllElements()));
        registered.addAll(Arrays.asList(Element.getAllSubElements()));
        registered.add(Element.GLOBAL);
        for (Element element : registered) {
            if (data.has(toggleKey("element", element), PersistentDataType.BYTE)) toggledElements.add(element);
            if (data.has(toggleKey("passives", element), PersistentDataType.BYTE)) toggledPassives.add(element);
        }
    }

    private void saveToggle(String group, Element element, boolean disabled) {
        if (!(this instanceof BendingPlayer active) || !ownsProfile()) return;
        var data = active.getPlayer().getPersistentDataContainer();
        var key = toggleKey(group, element);
        if (disabled) data.set(key, PersistentDataType.BYTE, (byte) 1);
        else data.remove(key);
    }

    public void toggleBending() {
        this.toggled = !this.toggled;
        saveToggle("bending", null, !toggled);
        if (this instanceof BendingPlayer && ownsProfile()) rememberBendingToggle();
    }

    /** Only mirror a current login's PDC preference, in the same FIFO queue as offline profile reads. */
    private void rememberBendingToggle() {
        if (savedBendingEnabled != null && savedBendingEnabled == toggled) return;
        savedBendingEnabled = toggled;
        if (DBConnection.hasBendingMirror()) {
            DBConnection.sql.modifyQuery("UPDATE psh_players SET bending_enabled = ? WHERE uuid = ?",
                    toggled ? 1 : 0, uuid.toString());
        }
    }

    public void toggleAllPassives() {
        this.allPassivesToggled = !this.allPassivesToggled;
        saveToggle("passives", null, !allPassivesToggled);
    }

    public void toggleElement(@NotNull final Element element) {
        if (this.toggledElements.contains(element)) {
            this.toggledElements.remove(element);
        } else {
            this.toggledElements.add(element);
        }
        saveToggle("element", element, toggledElements.contains(element));
    }

    public void togglePassive(@NotNull final Element element) {
        if (this.toggledPassives.contains(element)) {
            this.toggledPassives.remove(element);
        } else {
            this.toggledPassives.add(element);
        }
        saveToggle("passives", element, toggledPassives.contains(element));
    }

    /**
     * Checks to see if a player can BloodBend.
     *
     * @return true If player has permission node "bending.earth.bloodbending"
     */
    public boolean canBloodbend() {
        return this.subelements.contains(Element.BLOOD) || this.hasTempSubElement(Element.BLOOD); //If they have bloodbending OR temporary bloodbending that hasn't expired
    }

    public boolean canBloodbendAtAnytime() {
        return false; //Offline players can't do it at anytime because OfflinePlayers have no permissions
    }

    public boolean canCombustionbend() {
        return this.subelements.contains(Element.COMBUSTION) || this.hasTempSubElement(Element.COMBUSTION); //If they have combustionbending OR temporary combustionbending that hasn't expired
    }

    public boolean canIcebend() {
        return this.subelements.contains(Element.ICE) || this.hasTempSubElement(Element.ICE); //If they have icebending OR temporary icebending that hasn't expired
    }

    /**
     * Checks to see if a player can LavaBend.
     *
     * @return true If player has permission node "bending.earth.lavabending"
     */
    public boolean canLavabend() {
        return this.subelements.contains(Element.LAVA) || this.hasTempSubElement(Element.LAVA); //If they have lavabending OR temporary lavabending that hasn't expired
    }

    public boolean canLightningbend() {
        return this.subelements.contains(Element.LIGHTNING) || this.hasTempSubElement(Element.LIGHTNING); //If they have lightningbending OR temporary lightningbending that hasn't expired
    }

    /**
     * Checks to see if a player can MetalBend.
     *
     * @return true If player has permission node "bending.earth.metalbending"
     */
    public boolean canMetalbend() {
        return this.subelements.contains(Element.METAL) || this.hasTempSubElement(Element.METAL); //If they have metalbending OR temporary metalbending that hasn't expired
    }

    /**
     * Checks to see if a player can PlantBend.
     *
     * @return true If player has permission node "bending.ability.plantbending"
     */
    public boolean canPlantbend() {
        return this.subelements.contains(Element.PLANT) || this.hasTempSubElement(Element.PLANT); //If they have plantbending OR temporary plantbending that hasn't expired
    }

    /**
     * Checks to see if a player can SandBend.
     *
     * @return true If player has permission node "bending.earth.sandbending"
     */
    public boolean canSandbend() {
        return this.subelements.contains(Element.SAND) || this.hasTempSubElement(Element.SAND); //If they have sandbending OR temporary sandbending that hasn't expired
    }

    /**
     * Checks to see if a player can use Flight.
     *
     * @return true If player has permission node "bending.air.flight"
     */
    public boolean canUseFlight() {
        return this.subelements.contains(Element.FLIGHT) || this.hasTempSubElement(Element.FLIGHT); //If they have flight OR temporary flight that hasn't expired
    }

    /**
     * Checks to see if a player can use SpiritualProjection.
     *
     * @return true If player has permission node
     *         "bending.air.spiritualprojection"
     */
    public boolean canUseSpiritualProjection() {
        return this.subelements.contains(Element.SPIRITUAL) || this.hasTempSubElement(Element.SPIRITUAL); //If they have spiritual projection OR temporary spiritual projection that hasn't expired
    }

    /**
     * Checks to see if a player can use Water Healing.
     *
     * @return true If player has permission node "bending.water.healing"
     */
    public boolean canWaterHeal() {
        return this.subelements.contains(Element.HEALING) || this.hasTempSubElement(Element.HEALING); //If they have water healing OR temporary water healing that hasn't expired
    }

    public OfflinePlayer getPlayer() {
        return this.player;
    }

    @Override
    public String toString() {
        return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
    }

    protected static BendingPlayer convertToOnline(@NotNull OfflineBendingPlayer offlineBendingPlayer) {
        Player player = Bukkit.getPlayer(offlineBendingPlayer.uuid);
        if (player == null) {
            return null;
        }

        BendingPlayer bendingPlayer = new BendingPlayer(offlineBendingPlayer);
        if (offlineBendingPlayer.uncache != null) {
            offlineBendingPlayer.uncache.cancel();
        }

        PLAYERS.put(player.getUniqueId(), bendingPlayer);
        ONLINE_PLAYERS.put(player.getUniqueId(), bendingPlayer);

        bendingPlayer.postLoad();
        Bukkit.getPluginManager().callEvent(new BendingPlayerLoadEvent(bendingPlayer));
        return bendingPlayer;
    }

    protected static OfflineBendingPlayer convertToOffline(@NotNull BendingPlayer bendingPlayer) {
        if (ONLINE_PLAYERS.get(bendingPlayer.uuid) != bendingPlayer || (bendingPlayer.getPlayer() != null && bendingPlayer.getPlayer().isOnline())) return bendingPlayer;

        OfflineBendingPlayer offlineBendingPlayer = new OfflineBendingPlayer(bendingPlayer);
        offlineBendingPlayer.lastAccessed = System.currentTimeMillis();

        if (bendingPlayer.getPlayer() == null || !bendingPlayer.getPlayer().isOnline()) ONLINE_PLAYERS.remove(bendingPlayer.getUUID());
        PLAYERS.put(bendingPlayer.getUUID(), offlineBendingPlayer);

        TEMP_ELEMENTS.removeIf(pair -> pair.getLeft().getUniqueId().equals(bendingPlayer.getUUID()));

        return offlineBendingPlayer;
    }

    /**
     * Uncaches this instance of an Offline BendingPlayer.
     */
    public void uncache() {
        if (this.player.isOnline() || this instanceof BendingPlayer) return;

        long remaining = (this.lastAccessed + this.uncacheTime) - System.currentTimeMillis();

        if (remaining >= 500) { //If there is at least half a second to go, delay the uncache
            if (this.uncache != null) this.uncache.cancel(); //Cancel existing task
            this.uncache = Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, this::uncache, remaining / 50);
            return;
        }

        PLAYERS.remove(this.uuid, this);
    }

    /**
     * Uncaches this instance of an offline BendingPlayer
     * @param time The amount of milliseconds to wait before uncaching
     */
    public void uncacheAfter(long time) {
        this.uncacheTime = time;
        this.lastAccessed = System.currentTimeMillis();
        uncache();
    }

    protected final boolean ownsProfile() {
        if (!Bukkit.isPrimaryThread() || retiring || PLAYERS.get(uuid) != this) return false;
        Player current = Bukkit.getPlayer(uuid);
        return this instanceof BendingPlayer active
                ? current != null && current == active.getPlayer() && current.isOnline() && ONLINE_PLAYERS.get(uuid) == this
                : current == null;
    }

    // A listener can renew a grant while it expires, change its parent, or reload the plugin.
    // Reject recursive dispatch of the same action, but allow independent nested edits.
    protected final boolean grantEvent(Element element, Cancellable event) {
        if (!ownsProfile()) return false;
        var key = new GrantEvent(element, event instanceof PlayerChangeElementEvent parent
                ? parent.getResult() : ((PlayerChangeSubElementEvent) event).getResult());
        if (!dispatchingGrants.add(key)) return false;
        try {
            Map<?, Long> grants = element instanceof SubElement ? tempSubElements : tempElements;
            Long previous = grants.get(element);
            Bukkit.getPluginManager().callEvent((Event) event);
            return !event.isCancelled() && ownsProfile() && java.util.Objects.equals(previous, grants.get(element));
        } finally {
            dispatchingGrants.remove(key);
        }
    }

    /**
     * Adds a temporary element to the player. Does not check for existing temporary elements. Does not send messages.
     * @param element The element to add. Null for all elements.
     * @param sender The sender of the command. Can be null.
     * @param time The time in milliseconds to add the element for. Not the expiry time.
     * @return true If the element was added successfully
     */
    public boolean addTempElement(@Nullable Element element, @Nullable CommandSender sender, long time) {
		if (!ownsProfile() || isPermaRemoved() || element == Element.GLOBAL) return false;
        if (element == null) { // All elements
            boolean added = false;
            for (Element other : Element.getAllElements()) {
                if (other != Element.AVATAR) {
                    added = addTempElement(other, sender, time) || added;
                }
            }
            return added;
        }

        SubElement subElement = element instanceof SubElement sub ? sub : null;
        if (time <= 0L) return false;
        long now = System.currentTimeMillis();
        long expiry = now + Math.min(time, Long.MAX_VALUE - now);

        //Check the event isn't cancelled
        Cancellable event = subElement != null ? new PlayerChangeSubElementEvent(sender, this.player, subElement, PlayerChangeSubElementEvent.Result.TEMP_ADD) :
                new PlayerChangeElementEvent(sender, this.player, element, PlayerChangeElementEvent.Result.TEMP_ADD);
        if (!grantEvent(element, event) || isPermaRemoved()) return false;

        if (subElement != null) {
            this.getTempSubElements().put(subElement, expiry);
        } else {
            this.getTempElements().put(element, expiry);

            if (this instanceof BendingPlayer bPlayer) {
                if (element == Element.AVATAR) { //Give all subs for all parent elements marked as avatar elements
                    for (final Element avatarElement : Element.getAllElements()) {
                        if (avatarElement.equals(Element.AVATAR) || !avatarElement.isAvatarElement) continue;
                        addTempElementsSubs(avatarElement, sender, bPlayer);
                    }
                } else { //Not the avatar element
                    addTempElementsSubs(element, sender, bPlayer);
                }
            }
        }

        if (!ownsProfile()) return false;
        if (this instanceof BendingPlayer bPlayer) bPlayer.recalculateTempElements(false);
        else saveTempElements();
        return ownsProfile() && !isPermaRemoved() && getTempElementTime(element) == expiry;
    }

    private void addTempElementsSubs(@NotNull Element element, @Nullable CommandSender sender, BendingPlayer bPlayer) {
        for (final SubElement sub : Element.getSubElements(element)) {
            if (!ownsProfile() || isPermaRemoved() || !hasTempElement(element)) return;
            if (bPlayer.hasSubElementPermission(sub) && !this.getSubElements().contains(sub) && !hasTempSubElement(sub)) {
                PlayerChangeSubElementEvent subEvent = new PlayerChangeSubElementEvent(sender, this.player, sub, PlayerChangeSubElementEvent.Result.TEMP_PARENT_ADD);
                if (!grantEvent(sub, subEvent) || !bPlayer.hasSubElementPermission(sub) || !ownsProfile()
                        || isPermaRemoved() || !hasTempElement(element) || hasSubElement(sub)) continue;

                this.getTempSubElements().put(sub, -1L); //Set the expiry to -1 to indicate that the time is linked to the parent element
            }
        }
    }

    /**
     * Sets the expiry time of a temporary element. Will add/remove temp elements as needed. Does not send messages.
     * @param element The element to set. Null for all elements.
     * @param sender The sender of the command. Can be null.
     * @param time The time in milliseconds from now that the element should expiry should be set to. Negative time
     *             will reduce the expiry time. 0 will remove the element.
     * @return true If the element expiry was successfully set
     */
    public boolean setTempElement(@Nullable Element element, @Nullable CommandSender sender, long time) {
		if (!ownsProfile() || element == Element.GLOBAL || time > 0 && isPermaRemoved()) return false;
        if (element == null) { // All elements
            boolean added = false;
            for (Element other : Element.getAllElements()) {
                if (other != Element.AVATAR) {
                    added = setTempElement(other, sender, time) || added;
                }
            }
            return added;
        }

        if (time < 0) time = Math.max(0L, getTempElementRelativeTime(element) + time);
        if (time == 0) return removeTempElement(element, sender);
        long now = System.currentTimeMillis();
        if (getTempElementTime(element) <= now) return addTempElement(element, sender, time);
        return saveTempExpiry(element, now + Math.min(time, Long.MAX_VALUE - now));
    }

    /** Adjust an independent, live grant. Never create access or detach a child from its parent. */
    public boolean adjustTempElement(@NotNull Element element, @Nullable CommandSender sender, long delta) {
        if (!ownsProfile() || element == Element.GLOBAL || delta == 0 || delta > 0 && isPermaRemoved()) return false;
        long before = getTempElementTime(element);
        long now = System.currentTimeMillis();
        if (before <= now) return false;
        long expiry = before + Math.min(delta, Long.MAX_VALUE - before);
        return expiry <= now ? removeTempElement(element, sender) : saveTempExpiry(element, expiry);
    }

    private boolean saveTempExpiry(Element element, long expiry) {
        if (element instanceof SubElement sub) tempSubElements.put(sub, expiry);
        else tempElements.put(element, expiry);

        if (this instanceof BendingPlayer bPlayer) {
            bPlayer.recalculateTempElements(false);
        } else {
            saveTempElements();
        }

        return ownsProfile() && getTempElementTime(element) == expiry;
    }

    /**
     * Removes a temporary element from the player. Does not send messages.
     * @param element The element to remove. Null for all elements.
     * @param sender The sender of the command. Can be null.
     * @return true If the element was removed successfully
     */
    public boolean removeTempElement(@Nullable Element element, @Nullable CommandSender sender) {
        if (!ownsProfile()) return false;
        if (element == null) {
            boolean removed = false;
            Map<Element, Long> original = new java.util.LinkedHashMap<>(tempElements);
            original.putAll(tempSubElements);
            for (var entry : original.entrySet()) {
                if (!ownsProfile()) break;
                if (getTempElementTime(entry.getKey()) == entry.getValue().longValue())
                    removed |= removeTempElement(entry.getKey(), sender);
            }
            return removed;
        }
        // Avatar's implicit access to a parent is not an independent timed grant.
        if (element instanceof SubElement child ? !hasTempSubElement(child)
                : tempElements.getOrDefault(element, 0L) <= System.currentTimeMillis()) return false;

        SubElement subElement = element instanceof SubElement sub ? sub : null;
        BendingPlayer online = this instanceof BendingPlayer bPlayer ? bPlayer : null;

        // Check the event isn't cancelled
        Cancellable event = subElement != null
                ? new PlayerChangeSubElementEvent(sender, player, subElement, PlayerChangeSubElementEvent.Result.TEMP_REMOVE)
                : new PlayerChangeElementEvent(sender, player, element, PlayerChangeElementEvent.Result.TEMP_REMOVE);
        if (!grantEvent(element, event)) return false;

        if (subElement != null) {
            if (online != null) {
                tempSubElements.remove(element);
            } else {
                // Mark it to be removed when the player logs in next. Allowing
                // them to see that it was removed when they were offline
                tempSubElements.put(subElement, 0L);
            }
        } else { //For parent elements
            if (online != null) {
                tempElements.remove(element);
            } else {
                // Mark it to be removed when the player logs in next. Allowing
                // them to see that it was removed when they were offline
                tempElements.put(element, 0L);
            }

            for (SubElement child : List.copyOf(tempSubElements.keySet())) {
                if (tempSubElements.getOrDefault(child, 0L) != -1L || hasTemporaryParent(child)) continue;
                PlayerChangeSubElementEvent subEvent = new PlayerChangeSubElementEvent(sender, player, child, PlayerChangeSubElementEvent.Result.TEMP_PARENT_REMOVE);
                if (grantEvent(child, subEvent) && !hasTemporaryParent(child)) tempSubElements.remove(child, -1L);
                if (!ownsProfile()) return false;
            }
        }

        if (online != null) {
            online.recalculateTempElements(false);
        } else {
            saveTempElements();
        }

        Map<?, Long> grants = subElement == null ? tempElements : tempSubElements;
        return ownsProfile() && (online == null ? Long.valueOf(0L).equals(grants.get(element)) : !grants.containsKey(element));
    }

}
