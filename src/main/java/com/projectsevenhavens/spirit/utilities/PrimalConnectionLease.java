package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.ScoutInputs;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink2;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Main-thread, transient ownership shared by the separate Primal link abilities. */
public final class PrimalConnectionLease implements AutoCloseable {
    private static final Map<UUID, PrimalConnectionLease> OWNERS = new HashMap<>();
    private static final Map<UUID, PrimalConnectionLease> RECIPIENTS = new HashMap<>();
    private final Player caster, target;
    private final World world;
    private final CoreAbility source;
    private final boolean passenger;
    private final long expires;
    private final double[] limits = new double[2];
    private final SpiritConcealment concealment = new SpiritConcealment();
    private boolean closed, active, checking, mounting, ownsPassenger, releasing, entering;
    private PrimalFollow returnState;
    private Location previous, movingTo;

    private PrimalConnectionLease(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        this.caster = caster;
        this.target = target;
        this.world = caster.getWorld();
        this.source = source;
        this.passenger = passenger;
        this.expires = BloodRules.finalsymbiosis_lease(CoreAbility.getCurrentTick(), ticks, limits);
    }

    private static boolean eligible(Player player, boolean passenger) {
        return eligible(player, passenger, false);
    }

    private static boolean eligible(Player player, boolean passenger, boolean following) {
        var decision995 = BloodGate.PrimalConnectionLease_eligible_decision1.observe(player != null);
        if (decision995.probe == 2) decision995 = decision995.observe(player.isOnline());
        if (decision995.probe == 3) decision995 = decision995.observe(player.isValid());
        if (decision995.probe == 4) decision995 = decision995.observe(player.isDead());
        if (decision995.probe == 5) decision995 = decision995.observe(player.hasMetadata("NPC"));
        if (decision995.probe == 6) decision995 = decision995.observe(Bukkit.getPlayer(player.getUniqueId()) == player);
        if (decision995.probe == 7) decision995 = decision995.observe(PrimalFollow.pending(player));
        if (decision995.probe == 8) decision995 = decision995.observe(BloodRules.spirits_link_user(passenger, following, passenger && player.isInvulnerable(), player.getGameMode() == GameMode.SPECTATOR, following && player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null, player.getGameMode() == GameMode.SURVIVAL, player.getGameMode() == GameMode.ADVENTURE));
        if (decision995.probe == 9) decision995 = decision995.observe(BendingPlayer.getBendingPlayer(player) != null);
        if (decision995.probe == 10) decision995 = decision995.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        return decision995.accept();
    }

    /** A borrowed element or binding override cannot sponsor a second merge. */
    public static boolean authorizedCaster(Player player, CoreAbility source) {
        var profile = BendingPlayer.getBendingPlayer(player);
        var decision996 = BloodGate.PrimalConnectionLease_authorizedCaster_decision1.observe(profile != null);
        if (decision996.probe == 2) decision996 = decision996.observe(profile.hasElement(SpiritElement.PRIMAL));
        if (decision996.probe == 3) decision996 = decision996.observe(source.isEnabled());
        if (decision996.probe == 4) decision996 = decision996.observe(player.hasPermission("bending.ability." + source.getName()));
        return decision996.accept();
    }

    private static boolean unmounted(Player player) {
        var policy = BloodGate.PrimalConnectionLease_unmounted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isInsideVehicle();
                case 2 -> player.getPassengers().isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean available(Player caster, Player target, boolean passenger) {
        var decision997 = BloodGate.PrimalConnectionLease_available_decision1.observe(eligible(caster, passenger));
        if (decision997.probe == 2) decision997 = decision997.observe(eligible(target, passenger));
        if (decision997.probe == 3) decision997 = decision997.observe(caster != target);
        if (decision997.probe == 4) decision997 = decision997.observe(caster.getWorld() == target.getWorld());
        if (decision997.probe == 5) decision997 = decision997.observe(unmounted(caster));
        if (decision997.probe == 6) decision997 = decision997.observe(unmounted(target));
        if (decision997.probe == 7) decision997 = decision997.observe(BloodRules.soul_link_available(passenger, occupied(caster) || occupied(target), OWNERS.size(), caster.getLocation().distanceSquared(target.getLocation())));
        return decision997.accept();
    }

    /** A pending invitation has no mount, visibility or temporary element ownership. */
    public static boolean canOffer(Player caster, Player target, CoreAbility source) {
        var gate2147 = BloodGate.PrimalConnectionLease_canOffer_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2147.probe == 2) gate2147 = gate2147.observe(source == null);
        if (gate2147.probe == 3) gate2147 = gate2147.observe(source.getPlayer() != caster);
        if (gate2147.probe == 4) gate2147 = gate2147.observe(source.isRemoved());
        if (gate2147.probe == 5) gate2147 = gate2147.observe(available(caster, target, true));
        if (gate2147.accept()) return false;
        var preview = new PrimalConnectionLease(caster, target, source, true, 1);
        var decision998 = BloodGate.PrimalConnectionLease_canOffer_decision1.observe(preview.authorized(caster.getLocation()));
        if (decision998.probe == 2) decision998 = decision998.observe(preview.authorized(target.getLocation()));
        if (decision998.probe == 3) decision998 = decision998.observe(preview.passengerPath());
        if (decision998.probe == 4) decision998 = decision998.observe(available(caster, target, true));
        if (decision998.probe == 5) decision998 = decision998.observe(source.isRemoved());
        return decision998.accept();
    }

    private boolean passengerPath() {
        Location seat = target.getLocation().add(0, Math.max(limits[0], target.getHeight()), 0);
        return safePath(caster.getLocation(), seat);
    }

    /** Caller must have checked the same-target tether recipe and consent for passenger mode. */
    public static PrimalConnectionLease open(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        var gate2148 = BloodGate.PrimalConnectionLease_open_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2148.probe == 2) gate2148 = gate2148.observe(source == null);
        if (gate2148.probe == 3) gate2148 = gate2148.observe(source.getPlayer() != caster);
        if (gate2148.accept()) return null;
        int[] steps = new int[8];
        int count = BloodRules.connected_lease(passenger, source.getClass() == PrimalLink.class,
                source.getClass() == PrimalLink2.class, steps);
        PrimalConnectionLease lease = null;
        boolean success = false;
        try {
            for (int i = 0; i < count; i++) {
                boolean accepted = switch (steps[i]) {
                    case BloodRules.CONNECTED_OP_AVAILABLE -> available(caster, target, passenger);
                    case BloodRules.CONNECTED_OP_HANDS_FREE -> !caster.isHandRaised();
                    case BloodRules.CONNECTED_OP_CASTER_UPRIGHT -> !caster.isSneaking();
                    case BloodRules.CONNECTED_OP_TARGET_UPRIGHT -> !target.isSneaking();
                    case BloodRules.CONNECTED_OP_VISIBLE -> target.hasLineOfSight(caster);
                    case BloodRules.CONNECTED_OP_RESERVE -> {
                        var pending = new PrimalConnectionLease(caster, target, source, passenger, ticks);
                        OWNERS.put(caster.getUniqueId(), pending);
                        RECIPIENTS.put(target.getUniqueId(), pending);
                        lease = pending;
                        yield true;
                    }
                    case BloodRules.CONNECTED_OP_CLOSE_INVENTORY -> { caster.closeInventory(); yield true; }
                    case BloodRules.CONNECTED_OP_TRANSITION -> lease.transition(false);
                    default -> throw new IllegalStateException("Unknown lease action");
                };
                if (!accepted) return null;
            }
            success = true;
            return lease;
        } finally {
            var effectGate404 = BloodGate.PrimalConnectionLease_open_effect1.observe(success);
            if (effectGate404.probe == 2) effectGate404 = effectGate404.observe(lease != null);
            if (effectGate404.accept()) lease.close();
        }
    }

    /** Do not lend any access during mount, teleport, concealment or payment callbacks. */
    public boolean activate() {
        var policy = BloodGate.PrimalConnectionLease_activate;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> active;
                case 2 -> entering;
                case 3 -> transition(true);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private enum LeaseStep {
        PERMITTED, UNMOUNTED, STANDING, VISIBLE, SEAT_ROUTE, MOUNT, TICK, FOLLOW_ROUTE,
        VALID, CAPTURE, ENTER, GRANT, ANNOUNCE, CAN_CAPTURE
    }

    private boolean transition(boolean activating) {
        int[] sequence = new int[12];
        int count = BloodRules.size_lease(passenger, activating, sequence);
        LeaseStep[] steps = LeaseStep.values();
        for (int i = 0; i < count; i++) {
            boolean accepted = switch (steps[sequence[i]]) {
                case PERMITTED -> permitted();
                case UNMOUNTED -> unmounted(caster) && unmounted(target);
                case STANDING -> !caster.isSneaking() && !target.isSneaking();
                case VISIBLE -> target.hasLineOfSight(caster)
                        && !(caster.getLocation().distanceSquared(target.getLocation()) > limits[1]);
                case SEAT_ROUTE -> passengerPath();
                case MOUNT -> {
                    mounting = true;
                    try {
                        ownsPassenger = target.addPassenger(caster);
                        var liveBranch619 = BloodGate.PrimalConnectionLease_transition_branch1.observe(ownsPassenger);
                        if (liveBranch619.probe == 2) liveBranch619 = liveBranch619.observe(caster.getVehicle() != target);
                        if (liveBranch619.probe == 3) liveBranch619 = liveBranch619.observe(closed);
                        if (liveBranch619.accept()) yield false;
                    } finally {
                        mounting = false;
                    }
                    previous = caster.getLocation();
                    yield true;
                }
                case TICK -> tick();
                case FOLLOW_ROUTE -> followRoute(caster.getLocation(), target.getLocation());
                case VALID -> valid();
                case CAN_CAPTURE -> PrimalFollow.capture(caster) != null;
                case CAPTURE -> (returnState = PrimalFollow.capture(caster)) != null;
                case ENTER -> {
                    entering = true;
                    try {
                        yield returnState.enter(caster) && !closed;
                    } finally {
                        entering = false;
                    }
                }
                case GRANT -> {
                    active = true;
                    com.projectsevenhavens.avatar.SpiritAvatar.onLink(target);
                    yield !closed;
                }
                case ANNOUNCE -> {
                    world.playSound(target.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .2f, 1.5f);
                    yield !closed;
                }
            };
            if (!accepted) return false;
        }
        return count != 0;
    }

    private boolean authorized(Location at) {
        var policy = BloodGate.PrimalConnectionLease_authorized;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> at.getWorld() == world;
                case 2 -> SpiritRelocation.allowed(source, at);
                case 3 -> RegionProtection.isRegionProtected(target, at, source);
                case 4 -> closed;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean current() {
        var policy = BloodGate.PrimalConnectionLease_current;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closed;
                case 2 -> checking;
                case 3 -> source.isRemoved();
                case 4 -> source.isEnabled();
                case 5 -> CoreAbility.getCurrentTick() < expires;
                case 6 -> eligible(caster, passenger, returnState != null);
                case 7 -> eligible(target, passenger);
                case 8 -> caster.getWorld() == world;
                case 9 -> target.getWorld() == world;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean permitted() {
        if (!current()) return false;
        checking = true;
        try {
            var profile = BendingPlayer.getBendingPlayer(caster);
            var decision999 = BloodGate.PrimalConnectionLease_permitted_decision1.observe(profile != null);
            if (decision999.probe == 2) decision999 = decision999.observe(authorizedCaster(caster, source));
            if (decision999.probe == 3) decision999 = decision999.observe(profile.canBendIgnoreBindsCooldowns(source));
            if (decision999.probe == 4) decision999 = decision999.observe(authorized(caster.getLocation()));
            if (decision999.probe == 5) decision999 = decision999.observe(authorized(target.getLocation()));
            if (decision999.probe == 6) decision999 = decision999.observe(source.isRemoved());
            return decision999.accept();
        } finally {
            checking = false;
        }
    }

    private boolean valid() {
        var policy = BloodGate.PrimalConnectionLease_valid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> permitted();
                case 2 -> validMount();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean validMount() {
        if (!passenger) return unmounted(caster) && unmounted(target);
        var riders = target.getPassengers();
        var decision1000 = BloodGate.PrimalConnectionLease_validMount_decision1.observe(caster.getVehicle() == target);
        if (decision1000.probe == 2) decision1000 = decision1000.observe(caster.getPassengers().isEmpty());
        if (decision1000.probe == 3) decision1000 = decision1000.observe(target.isInsideVehicle());
        if (decision1000.probe == 4) decision1000 = decision1000.observe(riders.size() == 1);
        if (decision1000.probe == 5) decision1000 = decision1000.observe(riders.getFirst() == caster);
        return decision1000.accept();
    }

    public static boolean occupied(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        var decision1001 = BloodGate.PrimalConnectionLease_occupied_decision1.observe(OWNERS.containsKey(id));
        if (decision1001.probe == 2) decision1001 = decision1001.observe(RECIPIENTS.containsKey(id));
        if (decision1001.probe == 3) decision1001 = decision1001.observe(PrimalFollow.pending(player));
        return decision1001.accept();
    }

    public static boolean controlsCaster(Player caster) {
        if (caster == null) return false;
        var lease = OWNERS.get(caster.getUniqueId());
        var decision1002 = BloodGate.PrimalConnectionLease_controlsCaster_decision1.observe(lease != null);
        if (decision1002.probe == 2) decision1002 = decision1002.observe(lease.caster == caster);
        if (decision1002.probe == 3) decision1002 = decision1002.observe(lease.closed);
        if (decision1002.probe == 4) decision1002 = decision1002.observe(PrimalFollow.pending(caster));
        if (decision1002.probe == 5) decision1002 = decision1002.observe(ScoutInputs.restricted(caster));
        return decision1002.accept();
    }

    /** A spectator exception applies only to the exact live cast that owns the transition. */
    public static boolean mayFollow(Player caster, CoreAbility ability) {
        if (ScoutInputs.maintaining(caster, ability)) return true;
        var lease = OWNERS.get(caster.getUniqueId());
        var decision1003 = BloodGate.PrimalConnectionLease_mayFollow_decision1.observe(lease != null);
        if (decision1003.probe == 2) decision1003 = decision1003.observe(lease.caster == caster);
        if (decision1003.probe == 3) decision1003 = decision1003.observe(lease.source == ability);
        if (decision1003.probe == 4) decision1003 = decision1003.observe(lease.closed);
        if (decision1003.probe == 5) decision1003 = decision1003.observe(lease.passenger);
        if (decision1003.probe == 6) decision1003 = decision1003.observe(lease.entering);
        if (decision1003.probe == 7) decision1003 = decision1003.observe(lease.returnState != null);
        return decision1003.accept();
    }

    public static boolean mayMaintain(Player caster, CoreAbility ability) {
        if (ScoutInputs.maintaining(caster, ability)) return true;
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && lease.caster == caster && !lease.closed && (lease.source == ability
                || !lease.active && !lease.passenger && ability instanceof TetherAbility tether && tether.trackedBy(caster));
    }

    public static boolean received(Player player) {
        if (player == null) return false;
        var lease = RECIPIENTS.get(player.getUniqueId());
        var decision1004 = BloodGate.PrimalConnectionLease_received_decision1.observe(lease != null);
        if (decision1004.probe == 2) decision1004 = decision1004.observe(lease.target == player);
        if (decision1004.probe == 3) decision1004 = decision1004.observe(lease.active);
        if (decision1004.probe == 4) decision1004 = decision1004.observe(lease.valid());
        return decision1004.accept();
    }

    /** Replaces only existing element membership checks. Never grants a Bukkit permission. */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
        var gate2149 = BloodGate.PrimalConnectionLease_lendsElement_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2149.probe == 2) gate2149 = gate2149.observe(ability == null);
        if (gate2149.probe == 3) gate2149 = gate2149.observe(ability instanceof PassiveAbility);
        if (gate2149.probe == 4) gate2149 = gate2149.observe(received(recipient));
        if (gate2149.accept()) return false;
        var lease = RECIPIENTS.get(recipient.getUniqueId());
        var decision1005 = BloodGate.PrimalConnectionLease_lendsElement_decision1.observe(lease != null);
        if (decision1005.probe == 2) decision1005 = decision1005.observe(lease.active);
        if (decision1005.probe == 3) decision1005 = decision1005.observe(lends(ability, lease.passenger));
        return decision1005.accept();
    }

    /** Snapshot the active loan for a menu, without re-running caster hooks or protected-area checks. */
    public static Predicate<CoreAbility> displayedLoans(Player recipient) {
        var liveBranch620 = BloodGate.PrimalConnectionLease_displayedLoans_branch1.observe(recipient == null);
        if (liveBranch620.probe == 2) liveBranch620 = liveBranch620.observe(Bukkit.isPrimaryThread());
        if (liveBranch620.accept()) return ability -> false;
        var lease = RECIPIENTS.get(recipient.getUniqueId());
        var gate2150 = BloodGate.PrimalConnectionLease_displayedLoans_gate1.observe(lease == null);
        if (gate2150.probe == 2) gate2150 = gate2150.observe(lease.target != recipient);
        if (gate2150.probe == 3) gate2150 = gate2150.observe(lease.active);
        if (gate2150.probe == 4) gate2150 = gate2150.observe(lease.current());
        if (gate2150.probe == 5) gate2150 = gate2150.observe(lease.validMount());
        if (gate2150.probe == 6) gate2150 = gate2150.observe(authorizedCaster(lease.caster, lease.source));
        if (gate2150.accept()) return ability -> false;
        var profile = lease.source.getBendingPlayer();
        var gate2151 = BloodGate.PrimalConnectionLease_displayedLoans_gate2.observe(profile == null);
        if (gate2151.probe == 2) gate2151 = gate2151.observe(profile.getPlayer() != lease.caster);
        if (gate2151.probe == 3) gate2151 = gate2151.observe(BendingPlayer.getBendingPlayer(lease.caster) != profile);
        if (gate2151.probe == 4) gate2151 = gate2151.observe(profile.isPermaRemoved());
        if (gate2151.probe == 5) gate2151 = gate2151.observe(profile.canBendInWorld());
        if (gate2151.probe == 6) gate2151 = gate2151.observe(profile.isToggled());
        if (gate2151.probe == 7) gate2151 = gate2151.observe(profile.isElementToggled(lease.source.getElement()));
        if (gate2151.accept()) return ability -> false;
        boolean passenger = lease.passenger;
        return ability -> ability != null && !(ability instanceof PassiveAbility) && lends(ability, passenger);
    }

    private static boolean lends(CoreAbility ability, boolean passenger) {
        String name = ability.getName().toLowerCase(Locale.ROOT);
        var decision1006 = BloodGate.PrimalConnectionLease_lends_decision1.observe(name.equals("avatarstate"));
        if (decision1006.probe == 2) decision1006 = decision1006.observe(name.equals("spiritavatar"));
        boolean avatar = decision1006.accept();
        Element element = avatar ? null : ability.getElement();
        return BloodRules.soul_loan(passenger, avatar, element == SpiritElement.PRIMAL,
                name.equals("primallink") || name.equals("primallink2"),
                element == Element.AIR || element == Element.WATER || element == Element.EARTH || element == Element.FIRE);
    }

    public boolean tick() {
        boolean granted = permitted();
        int motion = BloodRules.size_motion(passenger, granted, granted && validMount());
        boolean moved = switch (motion) {
            case 1 -> follow();
            case 2 -> safePath(previous, caster.getLocation());
            default -> false;
        };
        if (!moved) {
            close();
            return false;
        }
        previous = caster.getLocation();
        if (motion == 2) concealment.maintain(caster);
        if (closed) concealment.release(caster);
        return !closed;
    }

    private boolean followRoute(Location from, Location to) {
        var policy = BloodGate.PrimalConnectionLease_followRoute;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> safePath(from, to);
                case 2 -> SpiritRelocation.canOccupy(source, caster, to);
                case 3 -> closed;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Keep the caster's view direction. Spectator travel may cross solid terrain but never protection.
    private boolean follow() {
        Location from = caster.getLocation();
        Location to = target.getLocation();
        to.setYaw(from.getYaw());
        to.setPitch(from.getPitch());
        var gate2152 = BloodGate.PrimalConnectionLease_follow_gate1.observe(followRoute(from, to));
        if (gate2152.probe == 2) gate2152 = gate2152.observe(samePoint(target.getLocation(), to));
        if (gate2152.accept()) return false;
        movingTo = to.clone();
        try {
            var gate2153 = BloodGate.PrimalConnectionLease_follow_gate2.observe(caster.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN));
            if (gate2153.probe == 2) gate2153 = gate2153.observe(closed);
            if (gate2153.probe == 3) gate2153 = gate2153.observe(caster.getWorld() != world);
            if (gate2153.probe == 4) gate2153 = gate2153.observe(samePoint(caster.getLocation(), movingTo));
            if (gate2153.probe == 5) gate2153 = gate2153.observe(valid());
            if (gate2153.accept()) return false;
            caster.setFallDistance(0);
            return true;
        } finally {
            movingTo = null;
        }
    }

    private static boolean samePoint(Location a, Location b) {
        var policy = BloodGate.PrimalConnectionLease_samePoint;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> a != null;
                case 2 -> b != null;
                case 3 -> a.getWorld() == b.getWorld();
                case 4 -> a.distanceSquared(b) < 1e-6;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Check every crossed body cell and the shapes below it without loading chunks. */
    private boolean safePath(Location from, Location to) {
        if (from == null || from.getWorld() != world || to.getWorld() != world) return false;
        var delta = to.toVector().subtract(from.toVector());
        var local = caster.getBoundingBox().shift(caster.getLocation().toVector().multiply(-1));
        int steps = BloodRules.finalsymbiosis_route(passenger, delta.getX(), delta.getY(), delta.getZ(),
                local.getWidthX(), local.getHeight(), local.getWidthZ());
        if (steps < 0) return false;
        double[] points = new double[(steps + 1) * 3];
        double[] shape = {local.getMinX(), local.getMinY(), local.getMinZ(),
                local.getMaxX(), local.getMaxY(), local.getMaxZ()};
        int[] cells = new int[(steps + 1) * 7];
        int count = BloodRules.size_route(steps, from.getX(), from.getY(), from.getZ(), delta.getX(),
                delta.getY(), delta.getZ(), world.getMinHeight(), world.getMaxHeight(), shape, points, cells);
        var seen = new HashSet<org.bukkit.block.Block>();
        for (int i = 0; i < count; i++) {
            int p = i * 3, j = i * 7;
            var box = passenger ? local.clone().shift(points[p], points[p + 1], points[p + 2]) : null;
            int feet = cells[j + 6];
            for (int x = cells[j]; x < cells[j + 1]; x++) {
                for (int z = cells[j + 2]; z < cells[j + 3]; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = cells[j + 4]; y < cells[j + 5]; y++) {
                        var block = world.getBlockAt(x, y, z);
                        var gate2154 = BloodGate.PrimalConnectionLease_safePath_gate1.observe(passenger);
                        if (gate2154.probe == 2) gate2154 = gate2154.observe(block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z)));
                        if (gate2154.accept()) return false;
                        var gate2155 = BloodGate.PrimalConnectionLease_safePath_gate2.observe(y >= feet);
                        if (gate2155.probe == 2) gate2155 = gate2155.observe(seen.add(block));
                        if (gate2155.probe == 3) gate2155 = gate2155.observe(authorized(block.getLocation().add(.5, .5, .5)));
                        if (gate2155.accept()) return false;
                    }
                }
            }
        }
        var decision1007 = BloodGate.PrimalConnectionLease_safePath_decision1.observe(count == steps + 1);
        if (decision1007.probe == 2) decision1007 = decision1007.observe(closed);
        return decision1007.accept();
    }

    public static boolean checkHostMove(Player moving, Location from, Location to) {
        if (PrimalFollow.pending(moving)) return samePoint(from, to);
        var lease = RECIPIENTS.get(moving.getUniqueId());
        if (lease == null) lease = OWNERS.get(moving.getUniqueId());
        if (lease == null || to == null) return true;
        int decision = BloodRules.spirits_host_move(samePoint(from, to), moving == lease.caster, moving == lease.target,
                lease.passenger, lease.active);
        if (decision != 2) return decision == 1;
        Location rider = lease.caster.getLocation();
        Location destination = moving == lease.caster ? to : rider.clone().add(to.toVector().subtract(from.toVector()));
        var gate2156 = BloodGate.PrimalConnectionLease_checkHostMove_gate1.observe(lease.valid());
        if (gate2156.probe == 2) gate2156 = gate2156.observe(lease.authorized(to));
        if (gate2156.probe == 3) gate2156 = gate2156.observe(lease.safePath(rider, destination));
        if (gate2156.accept()) return true;
        lease.close();
        // A vetoed dismount must not carry a concealed body into an unsafe cell.
        return moving != lease.caster && lease.caster.getVehicle() != lease.target;
    }

    public static void unload(World world) {
        for (var lease : new ArrayList<>(OWNERS.values())) if (lease.world == world) lease.close();
    }

    public static boolean internalMode(PlayerGameModeChangeEvent event) {
        var policy = BloodGate.PrimalConnectionLease_internalMode;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> PrimalFollow.internal(event.getPlayer(), event.getNewGameMode());
                case 2 -> ScoutInputs.internalMode(event);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Reject spectator-menu travel and redirection of a checked follow teleport before it happens. */
    public static boolean permitsTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (PrimalFollow.pending(player)) return false;
        var lease = OWNERS.get(player.getUniqueId());
        var decision1008 = BloodGate.PrimalConnectionLease_permitsTeleport_decision1.observe(lease == null);
        if (decision1008.probe == 2) decision1008 = decision1008.observe(lease.caster != player);
        if (decision1008.probe == 3) decision1008 = decision1008.observe(BloodRules.spirits_follow_teleport(lease.passenger, event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE, lease.movingTo != null, lease.closed, event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN, samePoint(event.getTo(), lease.movingTo)));
        return decision1008.accept();
    }

    public static void teleported(PlayerTeleportEvent event) {
        var lease = OWNERS.get(event.getPlayer().getUniqueId());
        var gate2157 = BloodGate.PrimalConnectionLease_teleported_gate1.observe(lease != null);
        if (gate2157.probe == 2) gate2157 = gate2157.observe(event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN);
        if (gate2157.probe == 3) gate2157 = gate2157.observe(samePoint(event.getTo(), lease.movingTo));
        if (gate2157.accept()) return;
        cancelFor(event.getPlayer());
    }

    public static void cancelFor(Player player) {
        if (player == null) return;
        var id = player.getUniqueId();
        var lease = OWNERS.get(id);
        if (lease == null) lease = RECIPIENTS.get(id);
        var effectGate405 = BloodGate.PrimalConnectionLease_cancelFor_effect1.observe(lease != null);
        if (effectGate405.probe == 2) effectGate405 = effectGate405.observe(lease.caster == player);
        if (effectGate405.probe == 3) effectGate405 = effectGate405.observe(lease.target == player);
        if (effectGate405.accept()) lease.close();
    }

    public static void recover(Player player) {
        if (!OWNERS.containsKey(player.getUniqueId())) PrimalFollow.restore(player, null);
    }

    /** A cancelled dismount or mode restore retains only cleanup ownership, never bending access. */
    public static void retryDismounts() {
        for (var lease : new ArrayList<>(OWNERS.values())) if (lease.closed) lease.close();
        PrimalFollow.retry(false);
    }

    public static void closeAll() {
        for (var lease : new ArrayList<>(OWNERS.values())) lease.close();
        PrimalFollow.retry(SpiritModule.plugin != null && !SpiritModule.plugin.isEnabled());
    }

    @Override public void close() {
        var gate2158 = BloodGate.PrimalConnectionLease_close_gate1.observe(releasing);
        if (gate2158.probe == 2) gate2158 = gate2158.observe(OWNERS.get(caster.getUniqueId()) != this);
        if (gate2158.probe == 3) gate2158 = gate2158.observe(RECIPIENTS.get(target.getUniqueId()) != this);
        if (gate2158.accept()) return;
        releasing = true;
        boolean wasActive = active;
        closed = true;
        active = false;
        try {
            int[] actions = new int[3];
            if (!BloodRules.size_close(entering, returnState != null, wasActive, passenger, mounting, ownsPassenger, actions)) return;
            if (actions[0] != 0) {
                PrimalFollow.restore(caster, returnState);
                returnState = null;
            }
            // Only an accepted ride incurs recovery, once, at the exact end of the grant.
            var liveBranch621 = BloodGate.PrimalConnectionLease_close_branch1.observe(actions[1] != 0);
            if (liveBranch621.probe == 2) liveBranch621 = liveBranch621.observe(source.getBendingPlayer() != null);
            if (liveBranch621.probe == 3) liveBranch621 = liveBranch621.observe(source.getBendingPlayer() == BendingPlayer.getBendingPlayer(caster));
            if (liveBranch621.accept())
                source.getBendingPlayer().addCooldown(source);
            // A mount callback can close the link before Bukkit actually attaches the passenger.
            var liveBranch622 = BloodGate.PrimalConnectionLease_close_branch2.observe(actions[2] != 0);
            if (liveBranch622.probe == 2) liveBranch622 = liveBranch622.observe(caster.getVehicle() == target);
            if (liveBranch622.accept()) target.removePassenger(caster);
        } finally {
            try {
                if (BloodRules.spirits_link_finished(entering, mounting, ownsPassenger,
                        ownsPassenger && caster.getVehicle() == target, caster.isOnline() && target.isOnline(),
                        caster.isValid() && target.isValid())) {
                    OWNERS.remove(caster.getUniqueId(), this);
                    RECIPIENTS.remove(target.getUniqueId(), this);
                }
                concealment.release(caster);
            } finally {
                releasing = false;
            }
        }
    }
}
