package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodRules;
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



    private static final long[] NO_PARENTS = new long[0];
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
                if (cached != null && !cached.ownsProfile()) {
                    return CompletableFuture.failedFuture(new java.util.concurrent.CancellationException("Player session changed during login"));
                }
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
        OfflineBendingPlayer result = null;
        try {
            PlayerProfile data = request.data().join();
            // At initial enable, dependent plugins may register elements and moves a few ticks later.
            boolean missing = retries > 0 && (hasUnknownAddon(data.elements()) || hasUnknownAddon(data.subelements())
                    || data.slots().values().stream().anyMatch(name -> CoreAbility.getAbility(name) == null));
            Player online = missing ? null : Bukkit.getPlayer(uuid);
            long plan = BloodRules.identity_session(retries, missing, online != null, false);
            if (plan < 0) {
                int next = (int) -plan - 1;
                Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> finishLoad(uuid, request, next), 5L);
                return;
            }
            result = online == null ? new OfflineBendingPlayer(uuid) : new BendingPlayer(online);
            result.publishSession(plan, request, data, null);
        } catch (RuntimeException failure) {
            if (LOADING.remove(uuid, request) && result != null) {
                PLAYERS.remove(uuid, result);
                if (result instanceof BendingPlayer online) ONLINE_PLAYERS.remove(uuid, online);
            }
            // The request may already have been claimed before dispatching the load event.
            if (request.ready().completeExceptionally(failure)) {
                ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE, "Could not load bending data for " + uuid, failure);
            }
        }
    }

    private void publishSession(long plan, Load request, PlayerProfile data, OfflineBendingPlayer prior) {
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_RESTORE -> {
                    restore(data);
                    loading = false;
                }
                case BloodRules.IDENTITY_OP_UNLOAD_CANCEL -> {
                    if (prior.uncache != null) prior.uncache.cancel();
                }
                case BloodRules.IDENTITY_OP_PUBLISH -> PLAYERS.put(uuid, this);
                case BloodRules.IDENTITY_OP_ONLINE -> {
                    BendingPlayer active = (BendingPlayer) this;
                    ONLINE_PLAYERS.put(uuid, active);
                    active.postLoad();
                }
                case BloodRules.IDENTITY_OP_IDLE -> uncacheAfter(30_000);
                case BloodRules.IDENTITY_OP_CLAIM -> {
                    if (!LOADING.remove(uuid, request)) return;
                }
                case BloodRules.IDENTITY_OP_NOTIFY -> {
                    if (!ownsProfile()) {
                        if (request != null) request.ready().cancel(false);
                        return;
                    }
                    Bukkit.getPluginManager().callEvent(new BendingPlayerLoadEvent(this));
                }
                case BloodRules.IDENTITY_OP_COMPLETE -> {
                    // A load listener can synchronously retire this database or replace the session.
                    if (DBConnection.sql != request.db() || !ownsProfile()) request.ready().cancel(false);
                    else request.ready().complete(this);
                }
                default -> throw new IllegalStateException("Unknown Blood session operation");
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

    // Resolve the built-in objects only after element registration.
    private static final class GrantTable {
        private static final Element[] PRIMARY = {
                Element.AIR, Element.WATER, Element.EARTH, Element.FIRE, Element.CHI
        };
        private static final SubElement[] SECONDARY = {
                Element.METAL, Element.LAVA, Element.SAND, Element.COMBUSTION, Element.LIGHTNING,
                Element.SPIRITUAL, Element.FLIGHT, Element.ICE, Element.HEALING, Element.BLOOD,
                Element.PLANT, Element.BLUE_FIRE, Element.SOUND, Element.DAGGERS, Element.ENERGY
        };
    }

    private static <T extends Element> void restoreBuiltins(String stored, boolean sub, T[] table, List<T> grants) {
        String primary = codes(stored);
        if (primary.isEmpty()) return;
        int mask = BloodRules.people_decode_grants(sub, primary.chars().toArray());
        for (int i = 0; i < table.length; i++) if ((mask & (1 << i)) != 0) grants.add(table[i]);
    }

    private static StringBuilder storedBuiltins(boolean sub, Element[] table, List<? extends Element> grants) {
        int mask = 0;
        for (int i = 0; i < table.length; i++) if (grants.contains(table[i])) mask |= 1 << i;
        int[] units = new int[table.length];
        int length = BloodRules.people_encode_grants(sub, mask, units);
        return new StringBuilder(new String(units, 0, length));
    }

    private void restore(PlayerProfile data) {
        long plan = BloodRules.identity_restore(data.bendingEnabled() != null, Boolean.TRUE.equals(data.bendingEnabled()));
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_ROOTS -> {
                    restoreBuiltins(data.elements(), false, GrantTable.PRIMARY, elements);
                    restoreExtras(data.elements(), false);
                }
                case BloodRules.IDENTITY_OP_BRANCHES -> {
                    restoreBuiltins(data.subelements(), true, GrantTable.SECONDARY, subelements);
                    restoreExtras(data.subelements(), true);
                }
                case BloodRules.IDENTITY_OP_FLAGS -> {
                    permaRemoved = data.removed();
                    savedBendingEnabled = data.bendingEnabled();
                }
                case BloodRules.IDENTITY_OP_ENABLE -> toggled = true;
                case BloodRules.IDENTITY_OP_DISABLE -> toggled = false;
                case BloodRules.IDENTITY_OP_SLOTS -> data.slots().forEach((slot, name) -> {
                    CoreAbility ability = CoreAbility.getAbility(name);
                    if (ability != null && ability.isEnabled()) abilities.put(slot, ability.getName());
                });
                case BloodRules.IDENTITY_OP_CLOCKS -> data.cooldowns().forEach((name, until) -> {
                    if (name != null && BloodRules.players_cooling(until, System.currentTimeMillis()))
                        cooldowns.put(name, new Cooldown(until, true));
                });
                case BloodRules.IDENTITY_OP_TEMPORARY -> data.temporary().forEach((name, until) -> {
                    if (name == null || name.isBlank()) return;
                    Element element = Element.getElement(name);
                    if (element instanceof SubElement sub) tempSubElements.put(sub, until);
                    else if (element != null) tempElements.put(element, until);
                    else missingTemporary.put(name, until);
                });
                default -> throw new IllegalStateException("Unknown Blood profile operation");
            }
        }
    }

    private void restoreExtras(String stored, boolean sub) {
        if (stored == null || !stored.contains(";")) return;
        String[] names = stored.substring(stored.indexOf(';') + 1).split(",");
        Element[] resolved = new Element[names.length];
        int[] kinds = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            if (names[i].isBlank()) continue;
            Element extra = resolved[i] = Element.getElement(names[i]);
            kinds[i] = extra == null ? BloodRules.IDENTITY_OP_ABSENT
                    : extra instanceof SubElement ? BloodRules.IDENTITY_OP_BRANCH : BloodRules.IDENTITY_OP_ROOT;
        }
        BloodRules.identity_addons(sub, kinds);
        for (int i = 0; i < names.length; i++) {
            if (kinds[i] == 0) continue;
            switch (kinds[i]) {
                case BloodRules.IDENTITY_OP_BRANCH -> {
                    SubElement child = (SubElement) resolved[i];
                    if (!subelements.contains(child)) subelements.add(child);
                }
                case BloodRules.IDENTITY_OP_ROOT -> {
                    if (!elements.contains(resolved[i])) elements.add(resolved[i]);
                }
                case BloodRules.IDENTITY_OP_ABSENT -> (sub ? missingSubs : missingElements).add(names[i]);
                default -> throw new IllegalStateException("Unknown Blood add-on operation");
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
            // A failed cooldown snapshot must not prevent other profiles from being saved.
            for (BendingPlayer player : ONLINE_PLAYERS.values()) {
                ProjectSevenHavens.cleanup("profile cooldowns", () -> player.saveCooldowns(true));
            }
            DBConnection.sql.flush();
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
        StringBuilder saved = storedBuiltins(false, GrantTable.PRIMARY, elements);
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
        StringBuilder saved = storedBuiltins(true, GrantTable.SECONDARY, subelements);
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
        if (!BloodRules.grants_slot(slot)) return;
        BendingPlayer active = this instanceof BendingPlayer bp ? bp : null;
        long plan = BloodRules.identity_bind(active != null,
                active != null && MultiAbilityManager.hasMultiAbilityBound(active.getPlayer()));
        CoreAbility move = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_BLOCKED -> ChatUtil.sendBrandingMessage(active.getPlayer(), UiColors.NEGATIVE
                        + ConfigManager.languageConfig.get().getString("Commands.Bind.CantEditBinds"));
                case BloodRules.IDENTITY_OP_OFFER -> {
                    move = CoreAbility.getAbility(ability);
                    if (move == null || !editSlot(slot, move)) return;
                }
                case BloodRules.IDENTITY_OP_SUCCESS -> ChatUtil.sendBrandingMessage(active.getPlayer(), UiColors.POSITIVE
                        + ConfigManager.languageConfig.get().getString("Commands.Bind.SuccessfullyBound")
                        .replace("{ability}", move.getElement().getColor() + move.getName() + UiColors.POSITIVE)
                        .replace("{slot}", UiColors.TITLE + String.valueOf(slot) + UiColors.POSITIVE));
                default -> throw new IllegalStateException("Unknown Blood bind request");
            }
        }
    }

    public boolean clearBinding(int slot) {
        return BloodRules.grants_slot(slot) && editSlot(slot, null);
    }

    /** Preflight every occupied slot before committing one complete hotbar change. */
    public boolean clearBindings() {
        if (!ownsProfile() || !currentForEdit() || !editingSlots.isEmpty()) return false;
        var original = abilities;
        var before = new HashMap<>(original);
        if (before.isEmpty()) return true;
        int occupied = 0;
        for (int slot = 1; slot <= 9; slot++) {
            if (before.get(slot) != null) occupied |= 1 << (slot - 1);
        }
        long plan = BloodRules.grants_clear(occupied, this instanceof BendingPlayer);
        for (int slot = 1; slot <= 9; slot++) editingSlots.add(slot);
        try {
            for (; plan != 0 && (plan & 15) <= 9; plan >>>= 4) {
                int slot = (int) (plan & 15);
                var event = new PlayerBindChangeEvent(getPlayer(), before.get(slot), slot, false, false);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled() || !ownsProfile() || !currentForEdit()
                        || original != abilities || !before.equals(abilities)) return false;
            }
        } finally {
            editingSlots.clear();
        }
        // End handlers can make subsequent edits after the preflight lock is released.
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_CLEAR_BAR -> {
                    setAbilities(new HashMap<>());
                    if (!ownsProfile()) return false;
                }
                case BloodRules.GRANTS_OP_REDRAW ->
                        com.projectsevenhavens.board.BendingBoardManager.updateAllSlots(((BendingPlayer) this).getPlayer());
                case BloodRules.GRANTS_OP_CHECK_CLEAR -> { return savedBinds().isEmpty(); }
                default -> throw new IllegalStateException("Unknown Blood clear operation");
            }
        }
        return false;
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
            BendingPlayer active = this instanceof BendingPlayer online ? online : null;
            long plan = BloodRules.people_edit_slot(previous != null, move != null, active != null,
                    move instanceof ComboAbility, move instanceof com.projectsevenhavens.team.CooperativeMove);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.PEOPLE_OP_EDIT_EVENT -> {
                        var event = new PlayerBindChangeEvent(getPlayer(), move == null ? previous : replacement, slot, move != null, false);
                        Bukkit.getPluginManager().callEvent(event);
                        if (event.isCancelled() || !currentForEdit()) return false;
                    }
                    case BloodRules.PEOPLE_OP_REGISTERED -> {
                        if (isPermaRemoved() || CoreAbility.getAbility(replacement) != move) return false;
                    }
                    case BloodRules.PEOPLE_OP_REJECT_COMBO -> { return false; }
                    case BloodRules.PEOPLE_OP_SLOT_ACCESS -> { if (!active.canBindSlot(move)) return false; }
                    case BloodRules.PEOPLE_OP_UNCHANGED -> {
                        if (!currentForEdit() || original != abilities || !java.util.Objects.equals(previous, original.get(slot))) return false;
                    }
                    case BloodRules.PEOPLE_OP_ERASE -> original.remove(slot);
                    case BloodRules.PEOPLE_OP_REPLACE -> original.put(slot, replacement);
                    case BloodRules.PEOPLE_OP_SAVE_SLOT -> saveAbility(replacement, slot);
                    case BloodRules.PEOPLE_OP_BINDING_CHANGED -> BendingListener.bindingChanged(active.getPlayer(), slot, previous, replacement);
                    case BloodRules.PEOPLE_OP_BOARD -> {
                        if (currentForEdit()) com.projectsevenhavens.board.BendingBoardManager.updateAllSlots(active.getPlayer());
                    }
                    default -> throw new IllegalStateException("Unknown Blood slot operation");
                }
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
        if (!BloodRules.grants_slot(slot)) return;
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
        return branchAccess(sub, true);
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
        this.cooldowns.entrySet().removeIf(entry -> {
            long now = System.currentTimeMillis();
            return !BloodRules.players_cooling(entry.getValue().getCooldown(), now);
        });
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
		return value != null && BloodRules.players_cooling(value.getCooldown(), System.currentTimeMillis());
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
        long plan = BloodRules.grants_cooldown(false, true, cooldown);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_START_CLOCK ->
                        cooldowns.put(ability, new Cooldown(BloodRules.players_deadline(System.currentTimeMillis(), cooldown), database));
                case BloodRules.GRANTS_OP_REGISTER -> CooldownCommand.addCooldownType(ability);
                default -> throw new IllegalStateException("Unknown Blood offline cooldown operation");
            }
        }
    }

    /**
     * Commits cooldowns to the database
     */
    public void saveCooldowns(boolean async) {
        Map<String, Long> times = new HashMap<>();
        long now = System.currentTimeMillis();
        if (!cooldowns.isEmpty()) {
            var entries = new ArrayList<>(cooldowns.entrySet());
            long[] rows = new long[entries.size() * 2];
            int i = 0;
            for (var entry : entries) {
                Cooldown cooldown = entry.getValue();
                boolean persistent = cooldown.isDatabase();
                rows[i++] = persistent ? 1 : 0;
                rows[i++] = persistent ? cooldown.getCooldown() : 0;
            }
            int count = BloodRules.grants_persistent(now, rows);
            for (int row = 0; row < count; row++) {
                var entry = entries.get((int) rows[row]);
                times.put(entry.getKey(), entry.getValue().getCooldown());
            }
        }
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
        int route = BloodRules.players_membership(element == Element.GLOBAL, element == Element.AVATAR,
                element == Element.ENERGY, element == Element.SOUND, element == Element.DAGGERS, element instanceof SubElement);
        return switch (route) {
            case 1 -> true;
            case 2 -> getPlayer() instanceof Player online && online.hasPermission("bending.avatar");
            case 3 -> hasSubElement(Element.ENERGY);
            case 4 -> {
                SubElement branch = (SubElement) element;
                yield hasElement(branch.getParentElement()) && hasSubElement(branch);
            }
            case 5 -> hasTempElement(element) || hasSubElement((SubElement) element);
            case 6 -> hasTempElement(element) || getElements().contains(element);
            default -> throw new IllegalStateException("Unknown element membership rule");
        };
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a specific subelement.
     *
     * @param sub The subelement to check
     * @return true If the player knows the element
     */
    public boolean hasSubElement(@NotNull final SubElement sub) {
        return branchAccess(sub, false);
    }

    private boolean branchAccess(SubElement sub, boolean legacy) {
        long plan = BloodRules.grants_branch(legacy, this instanceof BendingPlayer, sub == Element.SOUND,
                sub == Element.DAGGERS, sub == Element.ENERGY);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_AVATAR -> { if (!hasElement(Element.AVATAR)) return false; }
                case BloodRules.GRANTS_OP_PERMISSION -> { if (((BendingPlayer) this).hasSubElementPermission(sub)) return true; }
                case BloodRules.GRANTS_OP_OWNED -> { if (subelements.contains(sub)) return true; }
                case BloodRules.GRANTS_OP_TIMED -> { return hasTempSubElement(sub); }
                case BloodRules.GRANTS_OP_ELEMENT -> { return hasElement(sub); }
                default -> throw new IllegalStateException("Unknown Blood subelement operation");
            }
        }
        return false;
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary element.
     * @param element The element to check
     * @return true If the player has the element
     */
    public boolean hasTempElement(@NotNull final Element element) {
        long plan = BloodRules.identity_probe(element.isAvatarElement(), element instanceof SubElement);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_TRY_AVATAR -> { if (hasTempElement(Element.AVATAR)) return true; }
                case BloodRules.IDENTITY_OP_BRANCH_CLOCK -> { return hasTempSubElement((SubElement) element); }
                case BloodRules.IDENTITY_OP_ROOT_CLOCK -> {
                    return tempElements.containsKey(element)
                            && BloodRules.people_temporary(tempElements.get(element), System.currentTimeMillis(), false, false) == 1;
                }
                default -> throw new IllegalStateException("Unknown Blood temporary access rule");
            }
        }
        return false;
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary subelement. Includes subelements tied to temp parent elements
     * @param sub The subelement to check
     * @return true If the player has the subelement
     */
    public boolean hasTempSubElement(@NotNull final SubElement sub) {
        long expiry = tempSubElements.getOrDefault(sub, 0L);
        int route = BloodRules.people_temporary(expiry, expiry == -1L ? 0L : System.currentTimeMillis(), true, true);
        return route == 2 ? hasTemporaryParent(sub) : route == 1;
    }

    protected boolean hasTemporaryParent(SubElement sub) {
        return checkParents(sub, false, false, this::hasTempElement);
    }

    static boolean checkParents(Element element, boolean blocked, boolean strict, java.util.function.Predicate<Element> check) {
        int route = BloodRules.grants_ancestry(blocked, element instanceof SubElement,
                element instanceof Element.MultiSubElement, strict);
        return switch (route) {
            case BloodRules.GRANTS_OP_DENY -> false;
            case BloodRules.GRANTS_OP_ALLOW -> true;
            case BloodRules.GRANTS_OP_SINGLE -> check.test(((SubElement) element).getParentElement());
            case BloodRules.GRANTS_OP_EVERY, BloodRules.GRANTS_OP_ANY -> {
                boolean decisive = route == BloodRules.GRANTS_OP_ANY;
                for (Element parent : ((Element.MultiSubElement) element).getParentElements()) {
                    if (check.test(parent) == decisive) yield decisive;
                }
                yield !decisive;
            }
            default -> throw new IllegalStateException("Unknown Blood parent rule");
        };
    }

    /**
     * Checks to see if the {@link BendingPlayer} has a temporary subelement that is not linked to a parent element
     * @param sub The subelement to check
     * @return true If the player has the subelement
     */
    public boolean hasTempSubElementExcludeParents(@NotNull final SubElement sub) {
        return this.tempSubElements.containsKey(sub)
                && BloodRules.people_temporary(this.tempSubElements.get(sub), System.currentTimeMillis(), true, false) == 1;
    }

    /**
     * Checks to see if the {@link BendingPlayer} has any temporary elements that have not expired.
     * @return true If the player has any temporary elements
     */
    public boolean hasTempElements() {
        Map<Element, Long> tempMap = new HashMap<>(this.tempElements);
        tempMap.putAll(this.tempSubElements);
        return tempMap.values().stream().anyMatch(until ->
                BloodRules.people_temporary(until, System.currentTimeMillis(), false, false) == 1);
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
        return BloodRules.players_remaining(tempElements.getOrDefault(element, 0L), System.currentTimeMillis(), NO_PARENTS);
    }

    /**
     * Gets the time that a temporary subelement expires, relative to now. If the subelement is not temporary, it will return 0.
     * @param sub The subelement to check
     * @return The relative time the subelement expires, or 0 if it is not temporary
     */
    public long getTempSubElementRelativeTime(@NotNull final SubElement sub) {
        long expiry = tempSubElements.getOrDefault(sub, 0L);
        long[] parents = NO_PARENTS;
        if (expiry == -1L) {
            parents = new long[tempElements.size()];
            int count = 0;
            for (var entry : tempElements.entrySet()) {
                Element parent = entry.getKey();
                if (sub.childOf(parent) || (parent == Element.AVATAR && checkParents(sub, false, false, Element::isAvatarElement))) {
                    parents[count++] = entry.getValue();
                }
            }
        }
        return BloodRules.players_remaining(expiry, System.currentTimeMillis(), parents);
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
        return checkParents(element, disabled.contains(element), true, parent -> enabledByParents(parent, disabled));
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
        BendingPlayer online = this instanceof BendingPlayer bp ? bp : null;
        Player active = online == null ? null : online.getPlayer();
        long plan = BloodRules.grants_install(online != null, online != null && MultiAbilityManager.playerAbilities.containsKey(active), offhand);
        for (; plan != 0; plan >>>= 4) {
            int step = (int) (plan & 15);
            switch (step) {
                case BloodRules.GRANTS_OP_REPLACE_BAR -> abilities = replacement;
                case BloodRules.GRANTS_OP_UNDERLAY -> MultiAbilityManager.playerAbilities.put(active, replacement);
                case BloodRules.GRANTS_OP_INTERRUPT -> BendingListener.interruptLoadout(active);
                case 1, 2, 3, 4, 5, 6, 7, 8, 9 -> {
                    if (online != BendingPlayer.getBendingPlayer(active)) return;
                    // Re-read after each end handler, which can edit or replace the hotbar.
                    var live = MultiAbilityManager.playerAbilities.getOrDefault(active, abilities);
                    if (java.util.Objects.equals(live.get(step), bindings.get(step))) {
                        BendingListener.bindingChanged(active, step, before.get(step), bindings.get(step));
                    }
                }
                default -> throw new IllegalStateException("Unknown Blood hotbar operation");
            }
        }
    }

    /**
     * Sets the {@link BendingPlayer}'s abilities. This method also saves the
     * abilities to the database.
     *
     * @param abilities The abilities to set/save
     */
    public void setAbilities(@NotNull final HashMap<Integer, String> abilities) {
        if (!ownsProfile()) return;
        boolean unchanged = savedBinds().equals(abilities);
        long plan = BloodRules.identity_bar(unchanged,
                !unchanged && this instanceof BendingPlayer online && online.spiritSwitch().active());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_WRITE_SLOTS -> persistSlots(abilities, false);
                case BloodRules.IDENTITY_OP_APPLY_SLOTS -> applySavedBinds(abilities);
                default -> throw new IllegalStateException("Unknown Blood bar edit");
            }
        }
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
        changeAccess(element, false);
    }

    /** Revoke permanent grants together. Temporary grants keep expiring while access is suspended. */
    public void revokePermanentBending() {
        changeAccess(null, true);
    }

    private void changeAccess(Element element, boolean revoke) {
        for (long plan = BloodRules.identity_access(revoke); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_REMOVE_ACCESS -> permaRemoved = true;
                case BloodRules.IDENTITY_OP_CLEAR_ROOTS -> elements.clear();
                case BloodRules.IDENTITY_OP_CLEAR_BRANCHES -> subelements.clear();
                case BloodRules.IDENTITY_OP_REPLACE_ROOT -> elements.add(element);
                case BloodRules.IDENTITY_OP_COMMIT_ACCESS -> saveElementAccess();
                default -> throw new IllegalStateException("Unknown Blood permanent grant operation");
            }
        }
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
        for (long plan = BloodRules.identity_preferences(); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_BENDING -> toggled = !data.has(toggleKey("bending", null), PersistentDataType.BYTE);
                case BloodRules.IDENTITY_OP_MIRROR -> rememberBendingToggle();
                case BloodRules.IDENTITY_OP_PASSIVES -> allPassivesToggled = !data.has(toggleKey("passives", null), PersistentDataType.BYTE);
                case BloodRules.IDENTITY_OP_SWITCHES -> {
                    toggledElements.clear();
                    toggledPassives.clear();
                }
                case BloodRules.IDENTITY_OP_READ_REGISTERED -> {
                    List<Element> registered = new ArrayList<>(Arrays.asList(Element.getAllElements()));
                    registered.addAll(Arrays.asList(Element.getAllSubElements()));
                    registered.add(Element.GLOBAL);
                    for (Element element : registered) {
                        if (data.has(toggleKey("element", element), PersistentDataType.BYTE)) toggledElements.add(element);
                        if (data.has(toggleKey("passives", element), PersistentDataType.BYTE)) toggledPassives.add(element);
                    }
                }
                default -> throw new IllegalStateException("Unknown Blood switch restore operation");
            }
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
        flipPreference(BloodRules.IDENTITY_OP_BENDING, "bending", null, null, !toggled);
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
        flipPreference(BloodRules.IDENTITY_OP_PASSIVES, "passives", null, null, !allPassivesToggled);
    }

    public void toggleElement(@NotNull final Element element) {
        flipPreference(BloodRules.IDENTITY_OP_ELEMENTS, "element", element, toggledElements, toggledElements.contains(element));
    }

    public void togglePassive(@NotNull final Element element) {
        flipPreference(BloodRules.IDENTITY_OP_ELEMENT_PASSIVES, "passives", element, toggledPassives, toggledPassives.contains(element));
    }

    private void flipPreference(int group, String key, Element element, Set<Element> disabled, boolean wasDisabled) {
        long plan = BloodRules.identity_toggle(group, wasDisabled, this instanceof BendingPlayer);
        for (; plan != 0; plan >>>= 4) {
            int step = (int) (plan & 15);
            switch (step) {
                case BloodRules.IDENTITY_OP_TURN_ON, BloodRules.IDENTITY_OP_TURN_OFF -> {
                    boolean enabled = step == BloodRules.IDENTITY_OP_TURN_ON;
                    if (group == BloodRules.IDENTITY_OP_BENDING) toggled = enabled;
                    else if (group == BloodRules.IDENTITY_OP_PASSIVES) allPassivesToggled = enabled;
                    else if (enabled) disabled.remove(element);
                    else disabled.add(element);
                }
                case BloodRules.IDENTITY_OP_WRITE_FLAG -> saveToggle(key, element,
                        disabled == null ? stepDisabled(group) : disabled.contains(element));
                case BloodRules.IDENTITY_OP_MIRROR -> { if (ownsProfile()) rememberBendingToggle(); }
                default -> throw new IllegalStateException("Unknown Blood preference operation");
            }
        }
    }

    private boolean stepDisabled(int group) {
        return group == BloodRules.IDENTITY_OP_BENDING ? !toggled : !allPassivesToggled;
    }

    /**
     * Checks to see if a player can BloodBend.
     *
     * @return true If player has permission node "bending.earth.bloodbending"
     */
    public boolean canBloodbend() {
        return branchAccess(Element.BLOOD, false);
    }

    public boolean canBloodbendAtAnytime() {
        return false; //Offline players can't do it at anytime because OfflinePlayers have no permissions
    }

    public boolean canCombustionbend() {
        return branchAccess(Element.COMBUSTION, false);
    }

    public boolean canIcebend() {
        return branchAccess(Element.ICE, false);
    }

    /**
     * Checks to see if a player can LavaBend.
     *
     * @return true If player has permission node "bending.earth.lavabending"
     */
    public boolean canLavabend() {
        return branchAccess(Element.LAVA, false);
    }

    public boolean canLightningbend() {
        return branchAccess(Element.LIGHTNING, false);
    }

    /**
     * Checks to see if a player can MetalBend.
     *
     * @return true If player has permission node "bending.earth.metalbending"
     */
    public boolean canMetalbend() {
        return branchAccess(Element.METAL, false);
    }

    /**
     * Checks to see if a player can PlantBend.
     *
     * @return true If player has permission node "bending.ability.plantbending"
     */
    public boolean canPlantbend() {
        return branchAccess(Element.PLANT, false);
    }

    /**
     * Checks to see if a player can SandBend.
     *
     * @return true If player has permission node "bending.earth.sandbending"
     */
    public boolean canSandbend() {
        return branchAccess(Element.SAND, false);
    }

    /**
     * Checks to see if a player can use Flight.
     *
     * @return true If player has permission node "bending.air.flight"
     */
    public boolean canUseFlight() {
        return branchAccess(Element.FLIGHT, false);
    }

    /**
     * Checks to see if a player can use SpiritualProjection.
     *
     * @return true If player has permission node
     *         "bending.air.spiritualprojection"
     */
    public boolean canUseSpiritualProjection() {
        return branchAccess(Element.SPIRITUAL, false);
    }

    /**
     * Checks to see if a player can use Water Healing.
     *
     * @return true If player has permission node "bending.water.healing"
     */
    public boolean canWaterHeal() {
        return branchAccess(Element.HEALING, false);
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
        long plan = BloodRules.identity_session(0, false, true, true);
        ((OfflineBendingPlayer) bendingPlayer).publishSession(plan, null, null, offlineBendingPlayer);
        return bendingPlayer;
    }

    protected static OfflineBendingPlayer convertToOffline(@NotNull BendingPlayer bendingPlayer) {
        boolean current = ONLINE_PLAYERS.get(bendingPlayer.uuid) == bendingPlayer;
        long plan = BloodRules.identity_depart(current,
                current && bendingPlayer.getPlayer() != null && bendingPlayer.getPlayer().isOnline());
        OfflineBendingPlayer result = bendingPlayer;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_COPY -> {
                    result = new OfflineBendingPlayer(bendingPlayer);
                    result.lastAccessed = System.currentTimeMillis();
                }
                case BloodRules.IDENTITY_OP_UNLIST -> {
                    if (bendingPlayer.getPlayer() == null || !bendingPlayer.getPlayer().isOnline())
                        ONLINE_PLAYERS.remove(bendingPlayer.getUUID());
                }
                case BloodRules.IDENTITY_OP_PUBLISH -> PLAYERS.put(bendingPlayer.getUUID(), result);
                case BloodRules.IDENTITY_OP_UNQUEUE ->
                        TEMP_ELEMENTS.removeIf(pair -> pair.getLeft().getUniqueId().equals(bendingPlayer.getUUID()));
                default -> throw new IllegalStateException("Unknown Blood session departure operation");
            }
        }
        return result;
    }

    /**
     * Uncaches this instance of an Offline BendingPlayer.
     */
    public void uncache() {
        if (this.player.isOnline() || this instanceof BendingPlayer) return;

        long ticks = BloodRules.players_cache_delay(this.lastAccessed, this.uncacheTime, System.currentTimeMillis());
        if (ticks > 0) { //If there is at least half a second to go, delay the uncache
            if (this.uncache != null) this.uncache.cancel(); //Cancel existing task
            this.uncache = Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, this::uncache, ticks);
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
            long plan = BloodRules.identity_grant_event(element instanceof SubElement);
            Map<?, Long> grants = null;
            Long previous = null;
            for (; plan != 0; plan >>>= 4) {
                int step = (int) (plan & 15);
                switch (step) {
                    case BloodRules.IDENTITY_OP_ROOT_CLOCK, BloodRules.IDENTITY_OP_BRANCH_CLOCK -> {
                        grants = step == BloodRules.IDENTITY_OP_BRANCH_CLOCK ? tempSubElements : tempElements;
                        previous = grants.get(element);
                    }
                    case BloodRules.IDENTITY_OP_DISPATCH -> Bukkit.getPluginManager().callEvent((Event) event);
                    case BloodRules.IDENTITY_OP_VETO -> { if (event.isCancelled()) return false; }
                    case BloodRules.IDENTITY_OP_OWNERSHIP -> { if (!ownsProfile()) return false; }
                    case BloodRules.IDENTITY_OP_UNCHANGED -> { return java.util.Objects.equals(previous, grants.get(element)); }
                    default -> throw new IllegalStateException("Unknown Blood grant event operation");
                }
            }
            return false;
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
        return requestGrant(element, sender, time, true);
    }

    private boolean requestGrant(Element element, CommandSender sender, long time, boolean adding) {
        if (!ownsProfile()) return false;
        boolean removed = (adding || element != Element.GLOBAL && time > 0) && isPermaRemoved();
        SubElement child = element instanceof SubElement sub ? sub : null;
        BendingPlayer active = this instanceof BendingPlayer online ? online : null;
        long plan = BloodRules.people_grant_request(adding, removed, element == Element.GLOBAL, element == null,
                child != null, element == Element.AVATAR, active != null, time);
        long expiry = 0;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_BULK -> {
                    return expandGrant(false, adding, sender, time, active);
                }
                case BloodRules.PEOPLE_OP_SHORTEN -> {
                    time = BloodRules.players_shorten(getTempElementRelativeTime(element), time);
                    if (time == 0) return removeTempElement(element, sender);
                }
                case BloodRules.PEOPLE_OP_REMOVE -> { return removeTempElement(element, sender); }
                case BloodRules.PEOPLE_OP_RETIME -> {
                    long next = BloodRules.people_retime_grant(System.currentTimeMillis(), getTempElementTime(element), time);
                    return next == 0 ? addTempElement(element, sender, time) : saveTempExpiry(element, next);
                }
                case BloodRules.PEOPLE_OP_OFFER_GRANT -> {
                    expiry = BloodRules.players_deadline(System.currentTimeMillis(), time);
                    Cancellable event = child != null
                            ? new PlayerChangeSubElementEvent(sender, player, child, PlayerChangeSubElementEvent.Result.TEMP_ADD)
                            : new PlayerChangeElementEvent(sender, player, element, PlayerChangeElementEvent.Result.TEMP_ADD);
                    if (!grantEvent(element, event) || isPermaRemoved()) return false;
                }
                case BloodRules.PEOPLE_OP_STORE_BRANCH -> getTempSubElements().put(child, expiry);
                case BloodRules.PEOPLE_OP_STORE_PARENT -> getTempElements().put(element, expiry);
                case BloodRules.PEOPLE_OP_GRANT_CHILDREN -> addTempElementsSubs(element, sender, active);
                case BloodRules.PEOPLE_OP_AVATAR_CHILDREN -> expandGrant(true, adding, sender, time, active);
                case BloodRules.PEOPLE_OP_VERIFY_OWNER -> { if (!ownsProfile()) return false; }
                case BloodRules.PEOPLE_OP_RECALCULATE -> active.recalculateTempElements(false);
                case BloodRules.PEOPLE_OP_SAVE_TIMES -> saveTempElements();
                case BloodRules.PEOPLE_OP_VERIFY_GRANT -> {
                    return ownsProfile() && !isPermaRemoved() && getTempElementTime(element) == expiry;
                }
                default -> throw new IllegalStateException("Unknown Blood grant operation");
            }
        }
        return false;
    }

    private boolean expandGrant(boolean avatar, boolean adding, CommandSender sender, long time, BendingPlayer active) {
        long steps = BloodRules.identity_expand(avatar, adding);
        boolean changed = false;
        candidates: for (Element candidate : Element.getAllElements()) {
            for (long plan = steps; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.IDENTITY_OP_SKIP_AVATAR -> {
                        if (candidate == Element.AVATAR) continue candidates;
                    }
                    case BloodRules.IDENTITY_OP_AVATAR_MEMBER -> {
                        if (candidate.equals(Element.AVATAR) || !candidate.isAvatarElement) continue candidates;
                    }
                    case BloodRules.IDENTITY_OP_ADD -> changed |= addTempElement(candidate, sender, time);
                    case BloodRules.IDENTITY_OP_SET -> changed |= setTempElement(candidate, sender, time);
                    case BloodRules.IDENTITY_OP_LINK -> addTempElementsSubs(candidate, sender, active);
                    default -> throw new IllegalStateException("Unknown Blood grant expansion");
                }
            }
        }
        return changed;
    }

    private void addTempElementsSubs(@NotNull Element element, @Nullable CommandSender sender, BendingPlayer bPlayer) {
        long plan = BloodRules.people_child_offer(true, true, false, false, false);
        for (SubElement sub : Element.getSubElements(element)) {
            if (offerChild(plan, element, sub, sender, bPlayer, this.player) < 0) return;
        }
    }

    // Negative aborts this parent scan, zero skips the candidate. A positive
    // result tells the caller to persist the new permanent branch.
    final int offerChild(long plan, Element parent, SubElement sub, CommandSender sender, BendingPlayer active, OfflinePlayer recipient) {
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_PARENT_LIVE -> {
                    if (!ownsProfile() || isPermaRemoved() || !hasTempElement(parent)) return -1;
                }
                case BloodRules.PEOPLE_OP_MISSING_BRANCH -> { if (subelements.contains(sub)) return 0; }
                case BloodRules.PEOPLE_OP_CHILD_PERMISSION -> { if (!active.hasSubElementPermission(sub)) return 0; }
                case BloodRules.PEOPLE_OP_AVAILABLE -> { if (hasSubElement(sub)) return 0; }
                case BloodRules.PEOPLE_OP_INDEPENDENT -> {
                    if (getSubElements().contains(sub) || hasTempSubElement(sub)) return 0;
                }
                case BloodRules.PEOPLE_OP_PARENT_EVENT, BloodRules.PEOPLE_OP_PERMANENT_EVENT -> {
                    var action = (plan & 15) == BloodRules.PEOPLE_OP_PARENT_EVENT
                            ? PlayerChangeSubElementEvent.Result.TEMP_PARENT_ADD : PlayerChangeSubElementEvent.Result.ADD;
                    if (!grantEvent(sub, new PlayerChangeSubElementEvent(sender, recipient, sub, action))) return 0;
                }
                case BloodRules.PEOPLE_OP_ABORT_STALE -> { if (!ownsProfile() || isPermaRemoved()) return -1; }
                case BloodRules.PEOPLE_OP_SKIP_STALE -> { if (!ownsProfile() || isPermaRemoved()) return 0; }
                case BloodRules.PEOPLE_OP_ATTACH -> {
                    if (hasTempElement(parent) && !hasSubElement(sub)) getTempSubElements().put(sub, -1L);
                }
                case BloodRules.PEOPLE_OP_RESTORE_BRANCH -> {
                    if (hasTempElement(parent) && !hasSubElement(sub)) tempSubElements.putIfAbsent(sub, -1L);
                }
                case BloodRules.PEOPLE_OP_ADD_BRANCH -> {
                    if (!elements.contains(parent) || subelements.contains(sub)) return 0;
                    addSubElement(sub);
                    return 1;
                }
                default -> throw new IllegalStateException("Unknown Blood branch operation");
            }
        }
        return 0;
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
        return requestGrant(element, sender, time, false);
    }

    /** Adjust an independent, live grant. Never create access or detach a child from its parent. */
    public boolean adjustTempElement(@NotNull Element element, @Nullable CommandSender sender, long delta) {
        if (!ownsProfile()) return false;
        long before = 0, expiry = 0;
        for (long plan = BloodRules.identity_adjust(element == Element.GLOBAL, delta); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.IDENTITY_OP_ACCESS_REQUIRED -> { if (isPermaRemoved()) return false; }
                case BloodRules.IDENTITY_OP_READ_DEADLINE -> before = getTempElementTime(element);
                case BloodRules.IDENTITY_OP_ADJUST_CLOCK -> {
                    expiry = BloodRules.players_adjust_grant(before, System.currentTimeMillis(), delta);
                    if (expiry == -1L) return false;
                }
                case BloodRules.IDENTITY_OP_APPLY_EXPIRY -> {
                    return expiry == 0L ? removeTempElement(element, sender) : saveTempExpiry(element, expiry);
                }
                default -> throw new IllegalStateException("Unknown Blood grant adjustment");
            }
        }
        return false;
    }

    private boolean saveTempExpiry(Element element, long expiry) {
        long plan = BloodRules.grants_retime(element instanceof SubElement, this instanceof BendingPlayer);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_STORE_BRANCH -> tempSubElements.put((SubElement) element, expiry);
                case BloodRules.PEOPLE_OP_STORE_PARENT -> tempElements.put(element, expiry);
                case BloodRules.PEOPLE_OP_RECALCULATE -> ((BendingPlayer) this).recalculateTempElements(false);
                case BloodRules.PEOPLE_OP_SAVE_TIMES -> saveTempElements();
                case BloodRules.PEOPLE_OP_VERIFY_GRANT -> { return ownsProfile() && getTempElementTime(element) == expiry; }
                default -> throw new IllegalStateException("Unknown Blood grant timer operation");
            }
        }
        return false;
    }

    final boolean detachBranches(Iterable<SubElement> snapshot, CommandSender sender, OfflinePlayer recipient, boolean expired) {
        long steps = BloodRules.grants_detach(expired);
        branches: for (SubElement sub : snapshot) {
            boolean accepted = false;
            for (long plan = steps; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.GRANTS_OP_LINKED -> {
                        if (tempSubElements.getOrDefault(sub, 0L) != -1L) continue branches;
                    }
                    case BloodRules.GRANTS_OP_NO_PARENT -> { if (hasTemporaryParent(sub)) continue branches; }
                    case BloodRules.GRANTS_OP_EXPIRED, BloodRules.GRANTS_OP_REMOVED -> {
                        var action = (plan & 15) == BloodRules.GRANTS_OP_EXPIRED
                                ? PlayerChangeSubElementEvent.Result.TEMP_PARENT_EXPIRE
                                : PlayerChangeSubElementEvent.Result.TEMP_PARENT_REMOVE;
                        accepted = grantEvent(sub, new PlayerChangeSubElementEvent(sender, recipient, sub, action));
                    }
                    case BloodRules.GRANTS_OP_UNLINK -> {
                        if (accepted && !hasTemporaryParent(sub)) tempSubElements.remove(sub, -1L);
                    }
                    case BloodRules.GRANTS_OP_OWNER -> { if (!ownsProfile()) return false; }
                    default -> throw new IllegalStateException("Unknown Blood linked grant operation");
                }
            }
        }
        return true;
    }

    /**
     * Removes a temporary element from the player. Does not send messages.
     * @param element The element to remove. Null for all elements.
     * @param sender The sender of the command. Can be null.
     * @return true If the element was removed successfully
     */
    public boolean removeTempElement(@Nullable Element element, @Nullable CommandSender sender) {
        if (!ownsProfile()) return false;
        BendingPlayer active = this instanceof BendingPlayer online ? online : null;
        SubElement child = element instanceof SubElement sub ? sub : null;
        long plan = BloodRules.people_revoke_grant(element == null, child != null, active != null);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_BULK_REMOVE -> {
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
                case BloodRules.PEOPLE_OP_CHILD_ACTIVE -> { if (!hasTempSubElement(child)) return false; }
                case BloodRules.PEOPLE_OP_PARENT_ACTIVE -> {
                    // Avatar's implicit access cannot be removed as an independent grant.
                    if (BloodRules.players_grant_due(tempElements.getOrDefault(element, 0L), System.currentTimeMillis(), false)) return false;
                }
                case BloodRules.PEOPLE_OP_OFFER_REMOVE -> {
                    Cancellable event = child != null
                            ? new PlayerChangeSubElementEvent(sender, player, child, PlayerChangeSubElementEvent.Result.TEMP_REMOVE)
                            : new PlayerChangeElementEvent(sender, player, element, PlayerChangeElementEvent.Result.TEMP_REMOVE);
                    if (!grantEvent(element, event)) return false;
                }
                case BloodRules.PEOPLE_OP_DELETE -> {
                    if (child != null) tempSubElements.remove(child);
                    else tempElements.remove(element);
                }
                case BloodRules.PEOPLE_OP_TOMBSTONE -> {
                    if (child != null) tempSubElements.put(child, 0L);
                    else tempElements.put(element, 0L);
                }
                case BloodRules.PEOPLE_OP_DETACH_CHILDREN -> {
                    if (!detachBranches(List.copyOf(tempSubElements.keySet()), sender, player, false)) return false;
                }
                case BloodRules.PEOPLE_OP_RECALCULATE -> active.recalculateTempElements(false);
                case BloodRules.PEOPLE_OP_SAVE_TIMES -> saveTempElements();
                case BloodRules.PEOPLE_OP_VERIFY_ABSENT -> {
                    return ownsProfile() && !(child == null ? tempElements : tempSubElements).containsKey(element);
                }
                case BloodRules.PEOPLE_OP_VERIFY_TOMBSTONE -> {
                    return ownsProfile() && Long.valueOf(0L).equals((child == null ? tempElements : tempSubElements).get(element));
                }
                default -> throw new IllegalStateException("Unknown Blood revocation operation");
            }
        }
        return false;
    }

}
