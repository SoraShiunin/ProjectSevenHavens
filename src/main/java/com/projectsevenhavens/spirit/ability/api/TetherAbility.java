package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.potion.*;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.TetherPath;
import org.bukkit.util.Vector;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.spirit.SpiritModule;

/** Darkermoon's Spirit add-on tether family, integrated with native ProjectSevenHavens safety and configuration. */
public abstract class TetherAbility extends SpiritAbility {
    private record LinkKey(UUID owner, String ability) { }
    private static final class SharedBenefits {
        private static final Set<PotionEffectType> TYPES = resolve();

        private static Set<PotionEffectType> resolve() {
            int[] names = new int[256];
            int length = BloodRules.anchor_benefits(names);
            return Arrays.stream(new String(names, 0, length).split(","))
                    .map(NamespacedKey::minecraft).map(Registry.EFFECT::get).filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
    }

    private final double[] selection = new double[5];
    private final double[] charging = new double[43];
    private final double[] turns = new double[12], arcs = new double[9];
    private final int[] pulseClock = new int[1];
    private final long[] chargeElapsed = new long[1];
    private static final int MAX_ACTIVE_OWNERS = BloodTuning.Constant_TetherAbility_MAX_ACTIVE_OWNERS;
    private static final double[] HOOP_X = new double[12], HOOP_Y = new double[12];
    static {
        for (int i = 0; i < HOOP_X.length; i++) {
            double angle = i * Math.PI / 6;
            HOOP_X[i] = Math.cos(angle);
            HOOP_Y[i] = Math.sin(angle);
        }
    }
    private static final Map<LinkKey, TetherAbility> ACTIVE = new LinkedHashMap<>();
    private static final Map<UUID, Set<TetherAbility>> PREPARING = new HashMap<>();
    // Only fully extended links participate in lending or health events. Key by the current entity,
    // so a reconnect cannot inherit a queued receipt from the preceding login.
    private static final Map<LivingEntity, Set<TetherAbility>> INCOMING = new IdentityHashMap<>();
    private static final Map<LivingEntity, Set<TetherAbility>> HEALTH = new IdentityHashMap<>();

    private void connect(Link link) {
        link.arrived = true;
        BloodRules.summon_arrival(true, getCurrentTick(), joined);
        INCOMING.computeIfAbsent(link.target, ignored -> new LinkedHashSet<>()).add(this);
        if (!sharesHealth()) return;
        HEALTH.computeIfAbsent(player, ignored -> new LinkedHashSet<>()).add(this);
        HEALTH.computeIfAbsent(link.target, ignored -> new LinkedHashSet<>()).add(this);
    }

    private void unindex(Map<LivingEntity, Set<TetherAbility>> index, LivingEntity endpoint) {
        var set = index.get(endpoint);
        var effectGate287 = BloodGate.TetherAbility_unindex_effect1.observe(set != null);
        if (effectGate287.probe == 2) effectGate287 = effectGate287.observe(set.remove(this));
        if (effectGate287.probe == 3) effectGate287 = effectGate287.observe(set.isEmpty());
        if (effectGate287.accept()) index.remove(endpoint);
    }

    private void detach(Link link) {
        if (!link.arrived) { link.clear(); return; }
        link.arrived = false;
        BloodRules.summon_arrival(false, 0, joined);
        unindex(INCOMING, link.target);
        if (sharesHealth()) {
            unindex(HEALTH, player);
            unindex(HEALTH, link.target);
        }
        link.clear();
    }

    private static final class Link {
        final LivingEntity target;
        final List<BlockDisplay> segments = new ArrayList<>();
        final Set<PotionEffectType> granted = new HashSet<>();
        final Set<PotionEffectType> instantApplied = new HashSet<>();
        final TetherPath path = new TetherPath();
        final double[] frame = new double[7 + 3 * 24];
        final DisplayMotion.Path strand = new DisplayMotion.Path(25);
        final long[] growth = {-1, 0, 0};
        boolean arrived;
        Link(LivingEntity target) { this.target = target; }
        void release(PotionEffectType type) {
            if (granted.remove(type)) SpiritBuffs.release(target, this, type);
        }
        void clear() {
            for (var type : Set.copyOf(granted)) release(type);
            for (BlockDisplay segment : segments) segment.remove();
            segments.clear();
        }
    }
    private final List<Link> links = new ArrayList<>();
    private LinkKey key() { return new LinkKey(player.getUniqueId(), getName()); }

    private static boolean hasOwnerCapacity(UUID owner) {
        int casts = ACTIVE.size();
        Set<UUID> owners = casts < MAX_ACTIVE_OWNERS ? Set.of() : new HashSet<>();
        if (casts >= MAX_ACTIVE_OWNERS) for (LinkKey key : ACTIVE.keySet()) owners.add(key.owner());
        return BloodRules.anchor_capacity(casts, owners.size(), owners.contains(owner), MAX_ACTIVE_OWNERS);
    }
    private double range;
    // Joined count, formation tick, end of retarget lock.
    private final long[] joined = new long[3];
    private boolean cleaned;
    private final Map<PotionEffectType, Integer> configuredEffects = new HashMap<>();
    private boolean effectsConfigured;
    private final World castWorld;
    private final int preparationSlot;
    private boolean charged;
    private SpiritShards chargeShards;
    private SpiritPalette palette;
    private int retargets;
    private long chargeMillis;
    protected TetherAbility(Player player) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        preparationSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        var gate1631 = BloodGate.TetherAbility_TetherAbility_gate1.observe(player == null);
        if (gate1631.probe == 2) gate1631 = gate1631.observe(bPlayer == null);
        if (gate1631.probe == 3) gate1631 = gate1631.observe(hasOwnerCapacity(player.getUniqueId()));
        if (gate1631.accept()) return;
        TetherAbility old = ACTIVE.get(key());
        var gate1632 = BloodGate.TetherAbility_TetherAbility_gate2.observe(old != null);
        if (gate1632.probe == 2) gate1632 = gate1632.observe(old.hasOriginalBinding());
        if (gate1632.accept()) {
            old.remove();
            old = null;
        }
        if (old == null ? !bPlayer.canBend(this) : !bPlayer.canBendIgnoreCooldowns(this)) return;
        String path = configPath();
        loadEffects(path);
        if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        double legacyRange = sharesHealth() ? SpiritModule.getConfig().getDouble("Abilities.Spirits.Spirit.SpiritTether.Range", BloodTuning.Read_Spirits_Spirit_SpiritTether_Range) : 16;
        double configured = SpiritModule.getConfig().getDouble(path + "Range", legacyRange);
        long delay = SpiritModule.getConfig().getLong(path + "ChargeTime", BloodTuning.Read_TetherAbility_ChargeTime);
        double radius = isAreaTether() ? SpiritModule.getConfig().getDouble(path + "SelectionRange", BloodTuning.Read_TetherAbility_SelectionRange) : 0;
        chargeMillis = BloodRules.summon_select(configured, delay, isAreaTether(), radius, old != null,
                old == null ? 0 : (int) old.joined[0], old != null && old.cleaned,
                getCurrentTick(), old == null ? 0 : old.joined[2], selection);
        range = selection[0];
        if (chargeMillis < 0) return;
        if (chargeMillis == 0) { old.remove(); return; }
        List<LivingEntity> selected = select(path);
        if (old != null) {
            var gate1633 = BloodGate.TetherAbility_TetherAbility_gate3.observe(old.cleaned);
            if (gate1633.probe == 2) gate1633 = gate1633.observe(ACTIVE.get(key()) != old);
            if (gate1633.accept()) return;
            boolean same = !selected.isEmpty() && old.links.stream().anyMatch(link -> link.target == selected.getFirst());
            int next = BloodRules.summon_retarget(same, selected.isEmpty(), old.retargets, getCurrentTick(), old.joined);
            if (next < 0) return;
            old.remove();
            if (next == 0) return;
            retargets = next;
        }
        for (LivingEntity recipient : selected) links.add(new Link(recipient));
        if (links.isEmpty()) return;
        var gate1634 = BloodGate.TetherAbility_TetherAbility_gate4.observe(beginSelection());
        if (gate1634.probe == 2) gate1634 = gate1634.observe(cleaned);
        if (gate1634.accept()) return;
        var gate1635 = BloodGate.TetherAbility_TetherAbility_gate5.observe(player.getWorld() != castWorld);
        if (gate1635.probe == 2) gate1635 = gate1635.observe(hasOriginalBinding());
        if (gate1635.probe == 3) gate1635 = gate1635.observe(player.getInventory().getHeldItemSlot() != preparationSlot);
        if (gate1635.probe == 4) gate1635 = gate1635.observe(player.isOnline());
        if (gate1635.probe == 5) gate1635 = gate1635.observe(player.isDead());
        if (gate1635.accept()) { remove(); return; }
        var gate1636 = BloodGate.TetherAbility_TetherAbility_gate6.observe(hasOwnerCapacity(player.getUniqueId()));
        if (gate1636.probe == 2) gate1636 = gate1636.observe(ACTIVE.putIfAbsent(key(), this) != null);
        if (gate1636.accept()) {
            remove();
            return;
        }
        PREPARING.computeIfAbsent(player.getUniqueId(), ignored -> new HashSet<>()).add(this);
        // Primal variants use the matching Light or Dark cord throughout their windup.
        int[] shards = new int[1];
        boolean health = sharesHealth();
        palette = switch (BloodRules.anchor_palette(health, !health && getName().endsWith("LightTether"),
                getElement() == SpiritElement.LIGHT || getElement() == SpiritElement.DARK, shards)) {
            case 0 -> SpiritPalette.SPIRIT;
            case 1 -> SpiritPalette.LIGHT;
            default -> SpiritPalette.DARK;
        };
        if (shards[0] > 0) chargeShards = new SpiritShards(shards[0], palette);
    }
    private List<LivingEntity> select(String path) {
        double reach = selection[1];
        var origin = player.getLocation();
        var eye = GeneralMethods.getBendingEye(player);
        if (origin.getWorld() != castWorld || eye.getWorld() != castWorld) return List.of();
        var from = eye.toVector();
        var direction = eye.getDirection();
        double[] bounds = new double[6];
        BloodRules.anchor_bounds(isAreaTether(), origin.getX(), origin.getY(), origin.getZ(), from.getX(), from.getY(),
                from.getZ(), direction.getX(), direction.getY(), direction.getZ(), selection, bounds);
        var box = new BoundingBox(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        List<LivingEntity> candidates = new ArrayList<>();
        for (Entity object : castWorld.getNearbyEntities(box)) {
            if (object instanceof LivingEntity target) {
                var liveBranch532 = BloodGate.TetherAbility_select_branch1.observe(target.getWorld() == castWorld);
                if (liveBranch532.probe == 2) liveBranch532 = liveBranch532.observe(target.getLocation().distanceSquared(origin) <= selection[3]);
                if (liveBranch532.probe == 3) liveBranch532 = liveBranch532.observe(isAreaTether());
                if (liveBranch532.probe == 4) liveBranch532 = liveBranch532.observe(target.getBoundingBox().expand(selection[4]).rayTrace(from, direction, reach) != null);
                if (liveBranch532.probe == 5) liveBranch532 = liveBranch532.observe(eligible(target));
                if (liveBranch532.accept()) candidates.add(target);
            }
        }
        if (candidates.isEmpty()) return List.of();
        double[] centers = new double[candidates.size() * 3];
        int[] order = new int[candidates.size() * 2];
        if (candidates.size() > 1) for (int i = 0; i < candidates.size(); i++) {
            Vector point = candidates.get(i).getBoundingBox().getCenter();
            centers[i * 3] = point.getX();
            centers[i * 3 + 1] = point.getY();
            centers[i * 3 + 2] = point.getZ();
        }
        int start = BloodRules.anchor_rank(from.getX(), from.getY(), from.getZ(), centers, order);
        List<LivingEntity> selected = new ArrayList<>();
        for (int i = start; i < start + candidates.size() && selected.size() < (int) selection[2]; i++) {
            LivingEntity candidate = candidates.get(order[i]);
            if (visible(candidate)) selected.add(candidate);
        }
        return List.copyOf(selected);
    }

    private boolean visible(LivingEntity target) {
        var eye = player.getEyeLocation();
        var decision828 = BloodGate.TetherAbility_visible_decision1.observe(target.getWorld() == castWorld);
        if (decision828.probe == 2) decision828 = decision828.observe(eye.getWorld() == castWorld);
        if (decision828.probe == 3) decision828 = decision828.observe(AirMovementRoute.clear(this, eye, target.getBoundingBox().getCenter().subtract(eye.toVector()), .08));
        if (decision828.probe == 4) decision828 = decision828.observe(inCastWorld(target) && player.hasLineOfSight(target));
        return decision828.accept();
    }

    protected boolean isAreaTether() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.isAreaTether; }
    protected boolean sharesEffects() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.sharesEffects; }
    protected boolean sharesHealth() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.sharesHealth; }
    private boolean hasOriginalBinding() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(preparationSlot + 1));
    }

    private int roles(int slot) {
        return BloodRules.anchor_roles(joined[0], charged, cleaned, retargets, preparationSlot, slot);
    }

    private boolean isChargedAndBound() {
        var policy = BloodGate.TetherAbility_isChargedAndBound;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> (roles(preparationSlot) & 1) != 0;
                case 2 -> hasOriginalBinding();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Existing cords may follow their owner. A new cast cannot borrow this exemption. */
    public boolean trackedBy(Player owner) {
        var policy = BloodGate.TetherAbility_trackedBy;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> owner != null;
                case 2 -> player == owner;
                case 3 -> isChargedAndBound();
                case 4 -> ACTIVE.get(key()) == this;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void release(Player owner) {
        var pending = PREPARING.get(owner.getUniqueId());
        if (pending != null) for (var tether : List.copyOf(pending)) if ((tether.roles(tether.preparationSlot) & 4) != 0) tether.remove();
    }

    public static boolean reserves(Player owner, String boundName) {
        if (owner == null) return false;
        var pending = PREPARING.get(owner.getUniqueId());
        return pending != null && pending.stream().anyMatch(tether -> !tether.getName().equalsIgnoreCase(boundName));
    }

    private void endPreparation() {
        UUID id = player.getUniqueId();
        var pending = PREPARING.get(id);
        var effectGate288 = BloodGate.TetherAbility_endPreparation_effect1.observe(pending != null);
        if (effectGate288.probe == 2) effectGate288 = effectGate288.observe(pending.remove(this));
        if (effectGate288.probe == 3) effectGate288 = effectGate288.observe(pending.isEmpty());
        if (effectGate288.accept()) PREPARING.remove(id);
        if (chargeShards != null) chargeShards.close();
    }

    public static void preparationSlotChanged(Player owner, int selectedSlot) {
        removeOwnedIf(owner, tether -> (tether.roles(selectedSlot) & 8) != 0);
    }

    public static void casterChangedWorld(Player owner, World departedWorld) {
        removeOwnedIf(owner, tether -> tether.castWorld == departedWorld);
    }

    public static void originalBindingChanged(Player owner, int editedSlot, String replacement) {
        removeOwnedIf(owner, tether -> tether.preparationSlot + 1 == editedSlot
                && !tether.getName().equalsIgnoreCase(replacement));
    }

    private static void removeOwnedIf(Player owner, java.util.function.Predicate<TetherAbility> shouldRemove) {
        final UUID ownerId = owner.getUniqueId();
        ACTIVE.entrySet().stream()
                .filter(entry -> entry.getKey().owner().equals(ownerId))
                .map(Map.Entry::getValue)
                .filter(shouldRemove)
                .toList().forEach(TetherAbility::remove);
    }

    private boolean canShareWithPlayers(String name) {
        var policy = BloodGate.TetherAbility_canShareWithPlayers;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> name.equals(getName());
                case 2 -> isChargedAndBound();
                case 3 -> player.isOnline();
                case 4 -> player.isValid();
                case 5 -> player.isDead();
                case 6 -> player.hasMetadata("NPC");
                case 7 -> player.getGameMode() != GameMode.SPECTATOR;
                case 8 -> player.getWorld() == castWorld;
                case 9 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 10 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean connected(Player recipient) {
        var incoming = INCOMING.get(recipient);
        var decision829 = BloodGate.TetherAbility_connected_decision1.observe(incoming != null);
        if (decision829.probe == 2) decision829 = decision829.observe(incoming.contains(this));
        if (decision829.probe == 3) decision829 = decision829.observe(recipient.isOnline());
        if (decision829.probe == 4) decision829 = decision829.observe(recipient.hasMetadata("NPC"));
        if (decision829.probe == 5) decision829 = decision829.observe(eligible(recipient));
        if (decision829.probe == 6) decision829 = decision829.observe(recipient.getLocation().distanceSquared(player.getLocation()) <= selection[3]);
        return decision829.accept();
    }

    public static boolean hasChargedTether(String name, Player recipient) {
        return sourceOf(name, recipient) != null;
    }

    private static final class SourceChecks {
        static final int[] DISPLAY = new int[8], LIVE = new int[8];
        static final int DISPLAY_COUNT = BloodRules.bindspirit_lookup(true, DISPLAY);
        static final int LIVE_COUNT = BloodRules.bindspirit_lookup(false, LIVE);
    }

    /** Display only. Read the last accepted links without replaying cast or region callbacks. */
    public static TetherAbility displayedSource(String name, Player recipient) {
        var gate1637 = BloodGate.TetherAbility_displayedSource_gate1.observe(recipient == null);
        if (gate1637.probe == 2) gate1637 = gate1637.observe(name == null);
        if (gate1637.probe == 3) gate1637 = gate1637.observe(Bukkit.isPrimaryThread());
        if (gate1637.accept()) return null;
        Set<TetherAbility> incoming = INCOMING.get(recipient);
        var liveBranch533 = BloodGate.TetherAbility_displayedSource_branch1.observe(incoming == null);
        if (liveBranch533.probe == 2) liveBranch533 = liveBranch533.observe(recipient.isInvisible());
        if (liveBranch533.accept()) return null;
        int[] checks = SourceChecks.DISPLAY;
        int count = SourceChecks.DISPLAY_COUNT;
        if (count == 0) return null;
        sources: for (TetherAbility tether : List.copyOf(incoming)) {
            Player owner = tether.player;
            var profile = tether.bPlayer;
            for (int i = 0; i < count; i++) {
                boolean valid = switch (checks[i]) {
                    case BloodRules.BINDSPIRIT_OP_IDENTITY ->
                            name.equals(tether.getName()) && tether.trackedBy(owner) && !tether.isRemoved();
                    case BloodRules.BINDSPIRIT_OP_ONLINE -> owner.isOnline() && owner.isValid() && !owner.isDead()
                            && !owner.hasMetadata("NPC") && owner.getGameMode() != GameMode.SPECTATOR;
                    case BloodRules.BINDSPIRIT_OP_SESSION -> Bukkit.getPlayer(owner.getUniqueId()) == owner
                            && owner.getWorld() == tether.castWorld && recipient.getWorld() == tether.castWorld;
                    case BloodRules.BINDSPIRIT_OP_VISIBILITY -> owner.canSee(recipient)
                            && owner.getLocation().distanceSquared(recipient.getLocation()) <= tether.selection[3];
                    case BloodRules.BINDSPIRIT_OP_PROFILE -> profile != null && profile.getPlayer() == owner
                            && BendingPlayer.getBendingPlayer(owner) == profile;
                    case BloodRules.BINDSPIRIT_OP_TOGGLE ->
                            !profile.isPermaRemoved() && profile.canBendInWorld() && profile.isToggled();
                    case BloodRules.BINDSPIRIT_OP_ELEMENT ->
                            profile.isElementToggled(tether.getElement()) && profile.hasElement(tether.getElement());
                    case BloodRules.BINDSPIRIT_OP_PERMISSION ->
                            tether.isEnabled() && owner.hasPermission("bending.ability." + name);
                    default -> false;
                };
                if (!valid) continue sources;
            }
            return tether;
        }
        return null;
    }

    public static TetherAbility sourceOf(String name, Player recipient) {
        Set<TetherAbility> incoming = INCOMING.get(recipient);
        if (incoming == null) return null;
        for (TetherAbility tether : List.copyOf(incoming)) {
            var gate1638 = BloodGate.TetherAbility_sourceOf_gate1.observe(tether.canShareWithPlayers(name));
            if (gate1638.probe == 2) gate1638 = gate1638.observe(tether.connected(recipient));
            if (gate1638.probe == 3) gate1638 = gate1638.observe(tether.cleaned);
            if (gate1638.probe == 4) gate1638 = gate1638.observe(incoming.contains(tether));
            if (gate1638.accept()) return tether;
        }
        return null;
    }

    public static boolean hasIncoming(Player player) {
        return INCOMING.containsKey(player);
    }

    public static List<Player> connectedRecipients() {
        if (INCOMING.isEmpty()) return List.of();
        return INCOMING.keySet().stream().filter(Player.class::isInstance).map(Player.class::cast).toList();
    }

    public static Set<UUID> connectedPlayers(String name) {
        Set<UUID> result = new HashSet<>();
        for (Player target : connectedPlayerEntities(name)) result.add(target.getUniqueId());
        return result;
    }

    public static Set<Player> connectedPlayerEntities(String name) {
        Set<Player> result = new HashSet<>();
        int[] checks = SourceChecks.LIVE;
        int count = SourceChecks.LIVE_COUNT;
        if (count == 0) return result;
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) {
            var decision830 = BloodGate.TetherAbility_connectedPlayerEntities_decision1.observe(checks[0] == BloodRules.BINDSPIRIT_OP_SHARE);
            if (decision830.probe == 2) decision830 = decision830.observe(tether.canShareWithPlayers(name));
            if (decision830.accept()) continue;
            recipients: for (Link link : List.copyOf(tether.links)) {
                if (!(link.target instanceof Player target)) continue;
                for (int i = 1; i < count; i++) {
                    boolean valid = switch (checks[i]) {
                        case BloodRules.BINDSPIRIT_OP_CONNECTED -> tether.connected(target);
                        case BloodRules.BINDSPIRIT_OP_ATTACHED -> !tether.cleaned;
                        default -> false;
                    };
                    if (!valid) continue recipients;
                }
                result.add(target);
            }
        }
        return result;
    }
    public static Set<Player> chargedSpiritOwners() {
        Set<Player> owners = new HashSet<>();
        for (TetherAbility tether : ACTIVE.values())
            {
                var liveBranch534 = BloodGate.TetherAbility_chargedSpiritOwners_branch1.observe(tether.isChargedAndBound());
                if (liveBranch534.probe == 2) liveBranch534 = liveBranch534.observe("SpiritTether".equals(tether.getName()));
                if (liveBranch534.probe == 3) liveBranch534 = liveBranch534.observe(tether.player.isOnline());
                if (liveBranch534.probe == 4) liveBranch534 = liveBranch534.observe(tether.player.isDead());
                if (liveBranch534.probe == 5) liveBranch534 = liveBranch534.observe(tether.player.hasMetadata("NPC"));
                if (liveBranch534.accept())
                owners.add(tether.player);
            }
        return owners;
    }
    public static long tripleAge(Player owner) {
        long[] dates = new long[3];
        int i = 0;
        for (String name : List.of("SpiritTether", "LightTether", "DarkTether")) {
            TetherAbility tether = ACTIVE.get(new LinkKey(owner.getUniqueId(), name));
            var liveBranch535 = BloodGate.TetherAbility_tripleAge_branch1.observe(tether == null);
            if (liveBranch535.probe == 2) liveBranch535 = liveBranch535.observe(tether.trackedBy(owner));
            if (liveBranch535.accept()) return -1;
            dates[i++] = tether.joined[1];
        }
        return BloodRules.spirits_triple(getCurrentTick(), dates);
    }

    public static Set<Player> tripleTargets(Player owner) {
        var players = new LinkedHashMap<Player, int[]>();
        int cord = 0;
        for (String name : List.of("SpiritTether", "LightTether", "DarkTether")) {
            TetherAbility tether = ACTIVE.get(new LinkKey(owner.getUniqueId(), name));
            var gate1639 = BloodGate.TetherAbility_tripleTargets_gate1.observe(tether == null);
            if (gate1639.probe == 2) gate1639 = gate1639.observe(tether.isChargedAndBound());
            if (gate1639.probe == 3) gate1639 = gate1639.observe(owner.isOnline());
            if (gate1639.probe == 4) gate1639 = gate1639.observe(owner.isDead());
            if (gate1639.probe == 5) gate1639 = gate1639.observe(owner.hasMetadata("NPC"));
            if (gate1639.probe == 6) gate1639 = gate1639.observe(tether.bPlayer.canBendIgnoreBindsCooldowns(tether));
            if (gate1639.probe == 7) gate1639 = gate1639.observe(GeneralMethods.isRegionProtectedFromBuild(tether, owner.getLocation()));
            if (gate1639.accept()) return Collections.emptySet();
            for (Link link : List.copyOf(tether.links)) {
                if (link.target instanceof Player target) {
                    var liveBranch536 = BloodGate.TetherAbility_tripleTargets_branch1.observe(tether.connected(target));
                    if (liveBranch536.probe == 2) liveBranch536 = liveBranch536.observe(tether.trackedBy(owner));
                    if (liveBranch536.accept()) players.computeIfAbsent(target, ignored -> new int[3])[cord] = 1;
                }
            }
            cord++;
        }
        Set<Player> result = new HashSet<>();
        if (players.isEmpty()) return result;
        Player[] recipients = players.keySet().toArray(Player[]::new);
        int[] flags = new int[3 * recipients.length];
        for (int i = 0; i < recipients.length; i++) System.arraycopy(players.get(recipients[i]), 0, flags, 3 * i, 3);
        int count = BloodRules.anchor_common(flags);
        for (int i = 0; i < count; i++) result.add(recipients[flags[i]]);
        return result;
    }
    public static void endOwned(Player owner) {
        removeOwnedIf(owner, tether -> true);
    }
    public static void suspendPrimalEffects(Player caster, Player target) {
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) for (Link link : List.copyOf(tether.links)) {
            var gate1640 = BloodGate.TetherAbility_suspendPrimalEffects_gate1.observe(tether.player.equals(caster));
            if (gate1640.probe == 2) gate1640 = gate1640.observe(link.target.equals(caster));
            if (gate1640.probe == 3) gate1640 = gate1640.observe(link.target.equals(target));
            if (gate1640.accept()) continue;
            link.clear();
        }
    }
    public static Set<LivingEntity> healthPartners(LivingEntity source) {
        return new HashSet<>(healthLinks(source).values());
    }

    /** Keep each direction of a reciprocal pair and the exact cast that observed the event. */
    public static Map<TetherAbility, LivingEntity> healthLinks(LivingEntity source) {
        Set<TetherAbility> involved = HEALTH.get(source);
        if (involved == null) return Collections.emptyMap();
        Map<TetherAbility, LivingEntity> links = new LinkedHashMap<>();
        for (TetherAbility tether : List.copyOf(involved)) {
            LivingEntity partner = tether.healthPartner(source);
            if (partner != null) links.put(tether, partner);
        }
        return links;
    }

    public LivingEntity healthPartner(LivingEntity source) {
        var gate1641 = BloodGate.TetherAbility_healthPartner_gate1.observe(sharesHealth());
        if (gate1641.probe == 2) gate1641 = gate1641.observe(isChargedAndBound());
        if (gate1641.probe == 3) gate1641 = gate1641.observe(links.isEmpty());
        if (gate1641.probe == 4) gate1641 = gate1641.observe(links.getFirst().arrived);
        if (gate1641.accept()) return null;
        LivingEntity target = links.getFirst().target;
        var gate1642 = BloodGate.TetherAbility_healthPartner_gate2.observe(source != player);
        if (gate1642.probe == 2) gate1642 = gate1642.observe(source != target);
        if (gate1642.accept()) return null;
        var gate1643 = BloodGate.TetherAbility_healthPartner_gate3.observe(player.isOnline());
        if (gate1643.probe == 2) gate1643 = gate1643.observe(player.isValid());
        if (gate1643.probe == 3) gate1643 = gate1643.observe(player.isDead());
        if (gate1643.probe == 4) gate1643 = gate1643.observe(player.getWorld() != castWorld);
        if (gate1643.probe == 5) gate1643 = gate1643.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1643.probe == 6) gate1643 = gate1643.observe(eligible(target));
        if (gate1643.probe == 7) gate1643 = gate1643.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1643.accept() || !inCastWorld(target)) return null;
        return switch (BloodRules.anchor_partner(source == player, target.getLocation().distanceSquared(player.getLocation()),
                selection[3], cleaned, !cleaned && ACTIVE.get(key()) == this)) {
            case 1 -> target;
            case 2 -> player;
            default -> null;
        };
    }

    private static boolean loadedContact(Location at) {
        World world = at.getWorld();
        var decision831 = BloodGate.TetherAbility_loadedContact_decision1.observe(world != null);
        if (decision831.probe == 2) decision831 = decision831.observe(at.getBlockY() >= world.getMinHeight());
        if (decision831.probe == 3) decision831 = decision831.observe(at.getBlockY() < world.getMaxHeight());
        if (decision831.probe == 4) decision831 = decision831.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        return decision831.accept();
    }

    // Permission and region hooks can end the link or change worlds synchronously.
    private boolean inCastWorld(LivingEntity entity) {
        return !cleaned && player.getWorld() == castWorld && entity.getWorld() == castWorld;
    }

    private boolean eligible(LivingEntity entity) {
        if (!inCastWorld(entity)) return false;
        Location contact = entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
        var gate1644 = BloodGate.TetherAbility_eligible_gate1.observe(entity.equals(player));
        if (gate1644.probe == 2) gate1644 = gate1644.observe(entity.isValid());
        if (gate1644.probe == 3) gate1644 = gate1644.observe(entity.isDead());
        if (gate1644.probe == 4) gate1644 = gate1644.observe(entity instanceof ArmorStand);
        if (gate1644.probe == 5) gate1644 = gate1644.observe(loadedContact(contact));
        if (gate1644.probe == 6) gate1644 = gate1644.observe(loadedContact(entity.getLocation()));
        if (gate1644.probe == 7) gate1644 = gate1644.observe(player.canSee(entity));
        if (gate1644.probe == 8) gate1644 = gate1644.observe(GeneralMethods.isRegionProtectedFromBuild(this, contact));
        if (gate1644.probe == 9) gate1644 = gate1644.observe(GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
        if (gate1644.accept()) return false;
        Player other = entity instanceof Player p ? p : null;
        boolean health = sharesHealth(), hostile = !health && !isHarmlessAbility();
        var decision832 = BloodGate.TetherAbility_eligible_decision1.observe(health);
        if (decision832.probe == 2) decision832 = decision832.observe(hostile);
        boolean restrict = decision832.accept();
        int decision = BloodRules.channel_recipient(health, hostile,
                other != null && other.getGameMode() == GameMode.SPECTATOR,
                other != null && other.isInvisible(), other != null && !other.isOnline(),
                other != null && other.hasMetadata("NPC"), other != null && other.getGameMode() == GameMode.CREATIVE,
                restrict && entity.isInvulnerable(), restrict && entity.hasMetadata("BendingImmunity"),
                restrict && entity instanceof Tameable tame && tame.getOwner() != null
                        && player.getUniqueId().equals(tame.getOwner().getUniqueId()),
                health && other != null && com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
        var decision833 = BloodGate.TetherAbility_eligible_decision2.observe(decision == 1);
        if (decision833.probe == 2) decision833 = decision833.observe(decision == 2);
        if (decision833.probe == 3) decision833 = decision833.observe(Methods.canTargetOpponent(player, entity, this));
        return decision833.accept() && inCastWorld(entity);
    }

    private boolean retain(Link link, boolean preparing) {
        var gate1645 = BloodGate.TetherAbility_retain_gate1.observe(link.target.getWorld().equals(player.getWorld()));
        if (gate1645.probe == 2) gate1645 = gate1645.observe(eligible(link.target));
        if (gate1645.accept()) return false;
        int action = BloodRules.channel_link(link.target.getLocation().distanceSquared(player.getLocation()),
                range, preparing, preparing && isAreaTether(), link.arrived);
        var decision834 = BloodGate.TetherAbility_retain_decision1.observe(action == 1);
        if (decision834.probe == 2) decision834 = decision834.observe(action == 2);
        if (decision834.probe == 3) decision834 = decision834.observe(visible(link.target));
        return decision834.accept() && inCastWorld(link.target);
    }

    private void loadEffects(String path) {
        effectsConfigured = true;

        if (sharesHealth()) return;
        var config = SpiritModule.getConfig();
        Object raw = config.get(path + "Effects");
        List<String> entries = new ArrayList<>();
        if (raw instanceof String text) entries.addAll(Arrays.asList(text.split(",")));
        else if (raw instanceof List<?> list) for (Object entry : list) entries.add(String.valueOf(entry));
        else {
            var section = config.getConfigurationSection(path + "Effects");
            if (section != null) for (String name : section.getKeys(false)) {
                if (section.getBoolean(name + ".Enabled", BloodTuning.Read_TetherAbility_Enabled)) entries.add(name + section.getInt(name + ".Level", BloodTuning.Read_TetherAbility_Level));
            }
            else if (intrinsicEffect() != null) configuredEffects.put(intrinsicEffect(), 0);
        }
        for (String entry : entries) {
            String text = entry.trim();
            if (text.isEmpty()) continue;
            int[] letters = text.chars().toArray();
            int[] parsed = new int[letters.length * 2 + 1];
            int length = BloodRules.anchor_effect(letters, parsed);
            if (length == 0) { SpiritModule.getInstance().getLogger().warning(getName() + ": invalid effect '" + text + "'; skipped."); continue; }
            String name = new String(parsed, 1, length);
            NamespacedKey key = NamespacedKey.fromString(name);
            PotionEffectType type = key == null ? null : Registry.EFFECT.get(key);
            if (type == null) {
                SpiritModule.getInstance().getLogger().warning(getName() + ": unknown effect '" + text + "'; skipped.");
                continue;
            }
            if (parsed[0] < 0) {
                SpiritModule.getInstance().getLogger().warning(getName() + ": invalid power '" + text + "'; skipped.");
                continue;
            }
            configuredEffects.merge(type, parsed[0], Math::max);
        }
    }
    private boolean hasHarmfulEffects() {
        if (!effectsConfigured) return intrinsicEffect() != null && intrinsicEffect().getCategory() == PotionEffectTypeCategory.HARMFUL;
        return configuredEffects.keySet().stream().anyMatch(type -> type.getCategory() == PotionEffectTypeCategory.HARMFUL);
    }
    protected abstract PotionEffectType intrinsicEffect();
    protected abstract Color tetherColor();
    @Override public boolean consumesSustainedStamina() {
        if (joined == null) return false; // Registry prototypes skip field initialization.
        // A new recipient needs its own charge, but the original paid session still owes upkeep.
        var policy = BloodGate.TetherAbility_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> (roles(preparationSlot) & 2) != 0;
                case 2 -> hasOriginalBinding();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        var gate1646 = BloodGate.TetherAbility_progress_gate1.observe(cleaned);
        if (gate1646.probe == 2) gate1646 = gate1646.observe(links.isEmpty());
        if (gate1646.accept()) return;
        var decision835 = BloodGate.TetherAbility_progress_decision1.observe(player.isOnline());
        if (decision835.probe == 2) decision835 = decision835.observe(player.isDead());
        if (decision835.probe == 3) decision835 = decision835.observe(player.getWorld() == castWorld);
        if (decision835.probe == 4) decision835 = decision835.observe(hasOriginalBinding());
        if (decision835.probe == 5) decision835 = decision835.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (decision835.probe == 6) decision835 = decision835.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        boolean accepted = decision835.accept();
        var decision836 = BloodGate.TetherAbility_progress_decision2.observe(accepted);
        if (decision836.probe == 2) decision836 = decision836.observe(charged);
        if (decision836.probe == 3) decision836 = decision836.observe(player.isSneaking());
        boolean held = decision836.accept();
        int slot = held ? player.getInventory().getHeldItemSlot() : -1;
        int phase = 0;
        long age = 0;
        while (true) {
            phase = BloodRules.finalribbon_tether(phase, accepted, charged, cleaned, links.size(), (int) joined[0],
                    phase == 5 && sharesHealth(), age, chargeMillis, held, slot, preparationSlot,
                    pulseClock, charging, chargeElapsed);
            switch (phase) {
                case -1 -> { remove(); return; }
                case 0 -> { return; }
                case 1 -> {
                    accepted = getName().equalsIgnoreCase(bPlayer.getBoundAbilityName());
                    if (accepted) {
                        for (Link link : List.copyOf(links)) {
                            if (!retain(link, true)) links.remove(link);
                            if (cleaned) return;
                        }
                        age = getRunningTicks();
                    }
                }
                case 2 -> accepted = Stamina.spend(this, false);
                case 3 -> { charged = true; endPreparation(); }
                case 4 -> bPlayer.addCooldown(this);
                case 5 -> {
                    for (Link link : new ArrayList<>(links)) {
                        if (!retain(link, false)) {
                            if (links.remove(link)) detach(link);
                        } else updateVisual(link);
                        if (cleaned) return;
                    }
                }
                case 6 -> {
                    for (Link link : List.copyOf(links)) {
                        if (cleaned) return;
                        if (link.arrived) applyEffects(link);
                    }
                    return;
                }
                case 7 -> { chargeParticles(chargeElapsed[0]); return; }
                default -> throw new IllegalStateException("Unknown tether phase " + phase);
            }
        }
    }
    private void chargeParticles(long elapsed) {
        // Paired vertical hoops pulse around both endpoints; moving sparks carry energy along each link.
        BloodRules.summon_hoops(elapsed, Math.sin(elapsed / 120.0), HOOP_X, HOOP_Y, charging);
        // Preserve the host's exact trigonometric samples for chunk-boundary checks.
        if (chargeShards != null) for (int i = 0; i < 6; i++) {
            turns[2 * i] = Math.cos(charging[35 + i]);
            turns[2 * i + 1] = Math.sin(charging[35 + i]);
        }
        for (int i = 0; i < (int) charging[1]; i++) arcs[i] = Math.sin(Math.PI * charging[2 + i]);
        chargeHoops(player, charging[0], elapsed, charging[41]);
        Location origin = player.getLocation().add(0, 1, 0);
        // All outgoing pulses meet at exactly zero progress. Combine only those points,
        // inside this cast and frame. Custom protection callbacks still see each original draw.
        boolean packOrigin = links.size() > 1 && RegionProtection.getActiveProtections().isEmpty();
        double[] sparks = new double[9 * 4];
        int atOrigin = 0;
        for (Link link : List.copyOf(links)) {
            if (cleaned) break;
            chargeHoops(link.target, charging[0], elapsed, charging[41]);
            Location end = link.target.getLocation();
            int used = BloodRules.anchor_sparks(origin.getX(), origin.getY(), origin.getZ(), end.getX(), end.getY(),
                    end.getZ(), link.target.getHeight(), packOrigin, charging, arcs, sparks);
            for (int p = 0; p < used; p += 4) {
                var gate1647 = BloodGate.TetherAbility_chargeParticles_gate1.observe(sparks[p + 3] != 0);
                if (gate1647.probe == 2) gate1647 = gate1647.observe(RegionProtection.getActiveProtections().isEmpty());
                if (gate1647.accept()) {
                    if (chargePointAllowed(origin)) atOrigin++;
                    continue;
                }
                spawnChargeParticle(atPoint(origin, sparks, p), 1);
            }
        }
        if (atOrigin > 0) castWorld.spawnParticle(palette.particle, origin, atOrigin, 0, 0, 0, 0);
    }
    private static Location atPoint(Location origin, double[] rows, int p) {
        Location point = origin.clone();
        point.setX(rows[p]);
        point.setY(rows[p + 1]);
        point.setZ(rows[p + 2]);
        return point;
    }

    private void chargeHoops(LivingEntity entity, double progress, long elapsed, double radius) {
        Location center = entity.getLocation();
        double[] rows = new double[12 * 7 + 3 * 6];
        BloodRules.anchor_hoop(center.getX(), center.getY(), center.getZ(), entity.getHeight(),
                entity == player, radius, charging, turns, rows);
        for (int p = 0; p < 84; p += 7) {
            Location first = atPoint(center, rows, p);
            var gate1648 = BloodGate.TetherAbility_chargeHoops_gate1.observe(rows[p + 6] != 0);
            if (gate1648.probe == 2) gate1648 = gate1648.observe(RegionProtection.getActiveProtections().isEmpty());
            if (gate1648.accept()) {
                spawnChargeParticle(first, 2);
            } else {
                spawnChargeParticle(first, 1);
                spawnChargeParticle(atPoint(center, rows, p + 3), 1);
            }
        }
        if (chargeShards == null) return;
        for (int p = 84; p < rows.length && !cleaned && !charged; p += 6) {
            Location at = atPoint(center, rows, p);
            int index = (int) rows[p + 3];
            var gate1649 = BloodGate.TetherAbility_chargeHoops_gate2.observe(at.getWorld() != castWorld);
            if (gate1649.probe == 2) gate1649 = gate1649.observe(loadedContact(at));
            if (gate1649.probe == 3) gate1649 = gate1649.observe(castWorld.getWorldBorder().isInside(at));
            if (gate1649.probe == 4) gate1649 = gate1649.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate1649.accept()) {
                chargeShards.hide(index);
                continue;
            }
            chargeShards.place(index, at, p == 84 ? palette.body : palette.core, .09F,
                    (float) charging[42], .09F, rows[p + 4], rows[p + 5]);
        }
    }
    private boolean chargePointAllowed(Location point) {
        var policy = BloodGate.TetherAbility_chargePointAllowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cleaned;
                case 2 -> point.getWorld() == castWorld;
                case 3 -> loadedContact(point);
                case 4 -> GeneralMethods.isRegionProtectedFromBuild(this, point);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void spawnChargeParticle(Location point, int count) {
        if (chargePointAllowed(point)) {
            castWorld.spawnParticle(palette.particle, point, count, 0, 0, 0, 0);
        }
    }

    private void applyEffects(Link link) {
        LivingEntity target = link.target;
        Map<PotionEffectType, Integer> effects = new HashMap<>(configuredEffects);
        for (PotionEffect source : sharesEffects() ? player.getActivePotionEffects() : Collections.<PotionEffect>emptyList()) {
            var type = source.getType();
            var gate1650 = BloodGate.TetherAbility_applyEffects_gate1.observe(type.getCategory() != PotionEffectTypeCategory.BENEFICIAL);
            if (gate1650.probe == 2) gate1650 = gate1650.observe(type.isInstant());
            if (gate1650.probe == 3) gate1650 = gate1650.observe(SharedBenefits.TYPES.contains(type));
            if (gate1650.accept()) continue;
            // A borrowed effect can outlive its incoming link. Never copy it back around a loop.
            int grant = BloodRules.spirits_share(SpiritBuffs.suppliedByTether(player, source), source.isInfinite(),
                    source.getDuration(), source.getAmplifier(), effects.getOrDefault(type, -1));
            if (grant >= 0) effects.put(type, grant);
        }
        for (var type : Set.copyOf(link.granted)) if (!effects.containsKey(type)) link.release(type);
        for (var entry : effects.entrySet()) {
            var gate1651 = BloodGate.TetherAbility_applyEffects_gate2.observe(cleaned);
            if (gate1651.probe == 2) gate1651 = gate1651.observe(links.contains(link));
            if (gate1651.probe == 3) gate1651 = gate1651.observe(eligible(target));
            if (gate1651.accept()) return;
            // Protection callbacks may have detached the recipient or changed either world.
            var liveBranch537 = BloodGate.TetherAbility_applyEffects_branch1.observe(cleaned);
            if (liveBranch537.probe == 2) liveBranch537 = liveBranch537.observe(target.getWorld() != castWorld);
            if (liveBranch537.probe == 3) liveBranch537 = liveBranch537.observe(player.getWorld() != castWorld);
            if (liveBranch537.accept()) return;
            var type = entry.getKey();
            int grant = BloodRules.summon_grant(target.getLocation().distanceSquared(player.getLocation()), selection[3],
                    type.isInstant(), link.instantApplied.contains(type));
            if (grant < 0) return;
            if (grant == 1) {
                if (target.addPotionEffect(new PotionEffect(type, 1, entry.getValue(), true, false, true)))
                    link.instantApplied.add(type);
            } else if (grant == 2) {
                link.granted.add(type);
                SpiritBuffs.maintainTether(target, link, type, entry.getValue());
            }
        }
    }
    private void updateVisual(Link link) {
        LivingEntity target = link.target;
        List<BlockDisplay> segments = link.segments;
        Location from = DisplayOrigin.body(player);
        Location end = target.getLocation();
        double height = target.getHeight();
        boolean light = palette == SpiritPalette.LIGHT;
        boolean awakened = sharesEffects() && !sharesHealth() && target instanceof Player recipient
                && TrueConnections.awakened(recipient);
        long now = getCurrentTick();
        // A change of palette never restarts growth. Each recipient connects at its own tip.
        Vector body = from.toVector();
        var frame = link.frame;
        int count = BloodRules.anchor_strand(body.getX(), body.getY(), body.getZ(), end.getX(), end.getY(),
                end.getZ(), height, now, DisplayMotion.TICKS, link.arrived, sharesHealth(), light,
                range, isAreaTether(), awakened, link.growth, frame);
        if (link.growth[2] != 0) link.path.reset();
        if (count == 0) return;
        Vector delta = new Vector(frame[0], frame[1], frame[2]);
        double length = frame[3];
        boolean landing = frame[4] != 0;
        link.path.follow(body, delta);
        boolean sample = frame[5] != 0;
        var strand = link.strand;
        if (sample) strand.put(0, from);
        double separation = frame[6];
        while (segments.size() > count) segments.remove(segments.size() - 1).remove();
        Location start = from;
        for (int i = 0; i < count; i++) {
            double fraction = frame[7 + i];
            Location next = link.path.point(from, delta, length, fraction, getRunningTicks(), separation, 1);
            var gate1652 = BloodGate.TetherAbility_updateVisual_gate1.observe(loadedContact(start));
            if (gate1652.probe == 2) gate1652 = gate1652.observe(loadedContact(next));
            if (gate1652.accept()) { remove(); return; }
            var gate1653 = BloodGate.TetherAbility_updateVisual_gate2.observe(i < segments.size());
            if (gate1653.probe == 2) gate1653 = gate1653.observe(segments.get(i).isValid());
            if (gate1653.accept()) { remove(); return; }
            if (sample) strand.put(i + 1, next);
            start = next;
        }
        var gate1654 = BloodGate.TetherAbility_updateVisual_gate3.observe(sample);
        if (gate1654.probe == 2) gate1654 = gate1654.observe(strand.draw(count + 1));
        if (gate1654.probe == 3) gate1654 = gate1654.observe(landing);
        if (gate1654.probe == 4) gate1654 = gate1654.observe(segments.size() == count);
        if (gate1654.accept()) return;
        for (int i = 0; i < count; i++) {
            start = strand.at(i);
            Location next = strand.at(i + 1);
            // Gold marks a joined LightTether. An ordinary light cord stays ivory.
            Material material = switch ((int) frame[55 + i]) {
                case 1 -> palette.core;
                case 2 -> palette.accent;
                case 3 -> palette.body;
                default -> palette.segment(i);
            };
            BlockDisplay display;
            if (segments.size() <= i) {
                Location zero = start.clone(); zero.setYaw(0); zero.setPitch(0);
                display = DisplaySpawn.block(zero, entity -> {
                    entity.setBlock(material.createBlockData());
                    entity.setPersistent(false); entity.setInvulnerable(true); entity.setGravity(false);
                    entity.setGlowing(true); entity.setGlowColorOverride(tetherColor());
                    entity.setBrightness(palette.brightness);
                    entity.setShadowRadius(0); entity.setShadowStrength(0); entity.setViewRange(1.5f);
                    DisplayMotion.smooth(entity);
                    entity.addScoreboardTag("psh_spirit_tether");
                });
                var gate1655 = BloodGate.TetherAbility_updateVisual_gate4.observe(cleaned);
                if (gate1655.probe == 2) gate1655 = gate1655.observe(links.contains(link));
                if (gate1655.accept()) { display.remove(); return; }
                segments.add(display);
            } else display = segments.get(i);
            if (!display.isValid()) { remove(); return; }
            if (display.getBlock().getMaterial() != material) display.setBlock(material.createBlockData());
            strand.interpolate(display);
            display.setGlowColorOverride(tetherColor());
            start.setYaw(0); start.setPitch(0);
            var gate1656 = BloodGate.TetherAbility_updateVisual_gate5.observe(display.teleport(start));
            if (gate1656.probe == 2) gate1656 = gate1656.observe(cleaned);
            if (gate1656.probe == 3) gate1656 = gate1656.observe(links.contains(link));
            if (gate1656.accept()) { remove(); return; }
            float width = (float) frame[31 + i];
            DisplayMotion.transform(display, TetherPath.rod(start, next, width, 0));
        }
        var effectGate289 = BloodGate.TetherAbility_updateVisual_effect1.observe(landing);
        if (effectGate289.probe == 2) effectGate289 = effectGate289.observe(cleaned);
        if (effectGate289.probe == 3) effectGate289 = effectGate289.observe(links.contains(link));
        if (effectGate289.accept()) connect(link);
    }

    private String configPath() {
        return "Abilities.Spirits." + ((SpiritElement) getElement()).getConfigName() + "." + getName() + ".";
    }
    public static void cleanupAll() {
        for (TetherAbility link : List.copyOf(ACTIVE.values())) link.remove();
        TrueConnections.clearConnections();
    }
    @Override public void remove() {
        if (cleaned) return;
        cleaned = true;
        if (player != null) {
            endPreparation();
            ACTIVE.remove(key(), this);
        }
        for (Link link : List.copyOf(links)) detach(link);
        links.clear();
        super.remove();
    }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(configPath() + "Cooldown", 500)); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.isSneakAbility; }
    @Override public boolean isHarmlessAbility() {
        var policy = BloodGate.TetherAbility_isHarmlessAbility;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> sharesHealth();
                case 2 -> hasHarmfulEffects();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.TetherAbility.isExplosiveAbility; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public String getAuthor() { return "Darkermoon"; }
    @Override public String getInstructions() {
        return isAreaTether()
                ? "Hold sneak to link up to eight nearby visible creatures. Release after charging. Sneak again to disconnect."
                : "Aim at a creature and hold sneak to link. Release after charging. Hold sneak on another target to retarget or sneak away from creatures to disconnect.";
    }
}
