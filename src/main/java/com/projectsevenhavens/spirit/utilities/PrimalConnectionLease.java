package com.projectsevenhavens.spirit.utilities;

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
        this.expires = CoreAbility.getCurrentTick() + Math.clamp(ticks, 1, 18000);
    }

    private static boolean eligible(Player player, boolean passenger) {
        return eligible(player, passenger, false);
    }

    private static boolean eligible(Player player, boolean passenger, boolean following) {
        return player != null && player.isOnline() && player.isValid() && !player.isDead() && !player.hasMetadata("NPC")
                && Bukkit.getPlayer(player.getUniqueId()) == player && !PrimalFollow.pending(player)
                && (!passenger || !player.isInvulnerable())
                && (following ? player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() == null
                        : player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && BendingPlayer.getBendingPlayer(player) != null && !MultiAbilityManager.hasMultiAbilityBound(player);
    }

    /** A borrowed element or binding override cannot sponsor a second merge. */
    public static boolean authorizedCaster(Player player, CoreAbility source) {
        var profile = BendingPlayer.getBendingPlayer(player);
        return profile != null && profile.hasElement(SpiritElement.PRIMAL)
                && source.isEnabled() && player.hasPermission("bending.ability." + source.getName());
    }

    private static boolean unmounted(Player player) {
        return !player.isInsideVehicle() && player.getPassengers().isEmpty();
    }

    public static boolean available(Player caster, Player target, boolean passenger) {
        return eligible(caster, passenger) && eligible(target, passenger) && caster != target
                && caster.getWorld() == target.getWorld() && unmounted(caster) && unmounted(target)
                && !occupied(caster) && !occupied(target) && OWNERS.size() < 128
                && caster.getLocation().distanceSquared(target.getLocation()) <= (passenger ? 16 : 48 * 48);
    }

    /** A pending invitation has no mount, visibility or temporary element ownership. */
    public static boolean canOffer(Player caster, Player target, CoreAbility source) {
        if (!Bukkit.isPrimaryThread() || source == null || source.getPlayer() != caster
                || source.isRemoved() || !available(caster, target, true)) return false;
        var preview = new PrimalConnectionLease(caster, target, source, true, 1);
        return preview.authorized(caster.getLocation()) && preview.authorized(target.getLocation())
                && preview.passengerPath() && available(caster, target, true) && !source.isRemoved();
    }

    private boolean passengerPath() {
        Location seat = target.getLocation().add(0, Math.max(1, target.getHeight()), 0);
        return safePath(caster.getLocation(), seat);
    }

    /** Caller must have checked the same-target tether recipe and consent for passenger mode. */
    public static PrimalConnectionLease open(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        if (!Bukkit.isPrimaryThread() || source == null || source.getPlayer() != caster
                || source.getClass() != (passenger ? PrimalLink2.class : PrimalLink.class)
                || !available(caster, target, passenger) || caster.isHandRaised()
                || passenger && (caster.isSneaking() || target.isSneaking() || !target.hasLineOfSight(caster))) return null;
        var lease = new PrimalConnectionLease(caster, target, source, passenger, ticks);
        OWNERS.put(caster.getUniqueId(), lease);
        RECIPIENTS.put(target.getUniqueId(), lease);
        boolean success = false;
        try {
            caster.closeInventory();
            if (!lease.permitted() || !unmounted(caster) || !unmounted(target)
                    || passenger && (caster.isSneaking() || target.isSneaking() || !target.hasLineOfSight(caster)
                            || caster.getLocation().distanceSquared(target.getLocation()) > 16)) return null;
            if (passenger) {
                if (!lease.passengerPath() || !lease.permitted() || caster.isSneaking() || target.isSneaking()
                        || !unmounted(caster) || !unmounted(target) || !target.hasLineOfSight(caster)
                        || caster.getLocation().distanceSquared(target.getLocation()) > 16) return null;
                lease.mounting = true;
                try {
                    lease.ownsPassenger = target.addPassenger(caster);
                    if (!lease.ownsPassenger || caster.getVehicle() != target || lease.closed) return null;
                } finally {
                    lease.mounting = false;
                }
                lease.previous = caster.getLocation();
                if (!lease.tick()) return null;
            } else if (!lease.followRoute(caster.getLocation(), target.getLocation())
                    || !lease.valid() || PrimalFollow.capture(caster) == null) {
                return null;
            }
            success = true;
            return lease;
        } finally {
            if (!success) lease.close();
        }
    }

    /** Do not lend any access during mount, teleport, concealment or payment callbacks. */
    public boolean activate() {
        if (active || entering || !valid()) return false;
        if (!passenger) {
            // Mode changes and travel must wait until the configured activation cost has been paid.
            returnState = PrimalFollow.capture(caster);
            if (returnState == null) return false;
            // A listener can end this very lease before setGameMode finishes applying its change.
            entering = true;
            try {
                if (!returnState.enter(caster) || closed) return false;
            } finally {
                entering = false;
            }
            if (!tick()) return false;
        }
        active = true;
        com.projectsevenhavens.avatar.SpiritAvatar.onLink(target);
        if (closed) return false;
        world.playSound(target.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .2f, 1.5f);
        return !closed;
    }

    private boolean authorized(Location at) {
        return at.getWorld() == world && SpiritRelocation.allowed(source, at)
                && !RegionProtection.isRegionProtected(target, at, source) && !closed;
    }

    private boolean current() {
        return !closed && !checking && !source.isRemoved() && source.isEnabled() && CoreAbility.getCurrentTick() < expires
                && eligible(caster, passenger, returnState != null) && eligible(target, passenger)
                && caster.getWorld() == world && target.getWorld() == world;
    }

    private boolean permitted() {
        if (!current()) return false;
        checking = true;
        try {
            var profile = BendingPlayer.getBendingPlayer(caster);
            return profile != null && authorizedCaster(caster, source) && profile.canBendIgnoreBindsCooldowns(source)
                    && authorized(caster.getLocation()) && authorized(target.getLocation()) && !source.isRemoved();
        } finally {
            checking = false;
        }
    }

    private boolean valid() {
        return permitted() && validMount();
    }

    private boolean validMount() {
        if (!passenger) return unmounted(caster) && unmounted(target);
        var riders = target.getPassengers();
        return caster.getVehicle() == target && caster.getPassengers().isEmpty() && !target.isInsideVehicle()
                && riders.size() == 1 && riders.getFirst() == caster;
    }

    public static boolean occupied(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        return OWNERS.containsKey(id) || RECIPIENTS.containsKey(id) || PrimalFollow.pending(player);
    }

    public static boolean controlsCaster(Player caster) {
        if (caster == null) return false;
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && lease.caster == caster && !lease.closed || PrimalFollow.pending(caster)
                || ScoutInputs.restricted(caster);
    }

    /** A spectator exception applies only to the exact live cast that owns the transition. */
    public static boolean mayFollow(Player caster, CoreAbility ability) {
        if (ScoutInputs.maintaining(caster, ability)) return true;
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && lease.caster == caster && lease.source == ability
                && !lease.closed && !lease.passenger && !lease.entering && lease.returnState != null;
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
        return lease != null && lease.target == player && lease.active && lease.valid();
    }

    /** Replaces only existing element membership checks. Never grants a Bukkit permission. */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
        if (!Bukkit.isPrimaryThread() || ability == null || ability instanceof PassiveAbility || !received(recipient)) return false;
        var lease = RECIPIENTS.get(recipient.getUniqueId());
        return lease != null && lease.active && lends(ability, lease.passenger);
    }

    /** Snapshot the active loan for a menu, without re-running caster hooks or protected-area checks. */
    public static Predicate<CoreAbility> displayedLoans(Player recipient) {
        if (recipient == null || !Bukkit.isPrimaryThread()) return ability -> false;
        var lease = RECIPIENTS.get(recipient.getUniqueId());
        if (lease == null || lease.target != recipient || !lease.active || !lease.current() || !lease.validMount()
                || !authorizedCaster(lease.caster, lease.source)) return ability -> false;
        var profile = lease.source.getBendingPlayer();
        if (profile == null || profile.getPlayer() != lease.caster || BendingPlayer.getBendingPlayer(lease.caster) != profile
                || profile.isPermaRemoved() || !profile.canBendInWorld() || !profile.isToggled()
                || !profile.isElementToggled(lease.source.getElement())) return ability -> false;
        boolean passenger = lease.passenger;
        return ability -> ability != null && !(ability instanceof PassiveAbility) && lends(ability, passenger);
    }

    private static boolean lends(CoreAbility ability, boolean passenger) {
        String name = ability.getName().toLowerCase(Locale.ROOT);
        if (name.equals("avatarstate") || name.equals("spiritavatar")) return true;
        Element element = ability.getElement();
        if (passenger) return element == SpiritElement.PRIMAL
                && !name.equals("primallink") && !name.equals("primallink2");
        return element == Element.AIR || element == Element.WATER || element == Element.EARTH || element == Element.FIRE;
    }

    public boolean tick() {
        if (!valid() || !(passenger ? safePath(previous, caster.getLocation()) : follow())) {
            close();
            return false;
        }
        previous = caster.getLocation();
        if (passenger) concealment.maintain(caster);
        if (closed) concealment.release(caster);
        return !closed;
    }

    private boolean followRoute(Location from, Location to) {
        return safePath(from, to) && SpiritRelocation.canOccupy(source, caster, to) && !closed;
    }

    // Keep the caster's view direction. Spectator travel may cross solid terrain but never protection.
    private boolean follow() {
        Location from = caster.getLocation();
        Location to = target.getLocation();
        to.setYaw(from.getYaw());
        to.setPitch(from.getPitch());
        if (!followRoute(from, to) || !samePoint(target.getLocation(), to)) return false;
        movingTo = to.clone();
        try {
            if (!caster.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN) || closed || caster.getWorld() != world
                    || !samePoint(caster.getLocation(), movingTo) || !valid()) return false;
            caster.setFallDistance(0);
            return true;
        } finally {
            movingTo = null;
        }
    }

    private static boolean samePoint(Location a, Location b) {
        return a != null && b != null && a.getWorld() == b.getWorld() && a.distanceSquared(b) < 1e-6;
    }

    /** Check every crossed body cell and the shapes below it without loading chunks. */
    private boolean safePath(Location from, Location to) {
        if (from == null || from.getWorld() != world || to.getWorld() != world) return false;
        var delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (!Double.isFinite(length) || length > (passenger ? 8 : 48)) return false;
        var local = caster.getBoundingBox().shift(caster.getLocation().toVector().multiply(-1));
        if (local.getWidthX() > 4 || local.getWidthZ() > 4 || local.getHeight() > 6) return false;
        var seen = new HashSet<org.bukkit.block.Block>();
        int steps = (int) Math.ceil(length / .2);
        for (int step = 0; step <= steps; step++) {
            var offset = from.toVector().add(delta.clone().multiply(step / (double) Math.max(steps, 1)));
            var box = local.clone().shift(offset);
            if (box.getMinY() < world.getMinHeight() || box.getMaxY() > world.getMaxHeight()) return false;
            int feet = (int) Math.floor(box.getMinY());
            for (int x = (int) Math.floor(box.getMinX()); x < box.getMaxX(); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z < box.getMaxZ(); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = Math.max(world.getMinHeight(), feet - 1); y < box.getMaxY(); y++) {
                        var block = world.getBlockAt(x, y, z);
                        if (passenger && block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return false;
                        if (y >= feet && seen.add(block) && !authorized(block.getLocation().add(.5, .5, .5))) return false;
                    }
                }
            }
        }
        return !closed;
    }

    public static boolean checkHostMove(Player moving, Location from, Location to) {
        if (PrimalFollow.pending(moving)) return samePoint(from, to);
        var lease = RECIPIENTS.get(moving.getUniqueId());
        if (lease == null) lease = OWNERS.get(moving.getUniqueId());
        if (lease == null || to == null || samePoint(from, to)
                || moving != lease.caster && moving != lease.target) return true;
        if (!lease.passenger) return moving != lease.caster;
        if (!lease.active) return true;
        Location rider = lease.caster.getLocation();
        Location destination = moving == lease.caster ? to : rider.clone().add(to.toVector().subtract(from.toVector()));
        if (lease.valid() && lease.authorized(to) && lease.safePath(rider, destination)) return true;
        lease.close();
        // A vetoed dismount must not carry a concealed body into an unsafe cell.
        return moving != lease.caster && lease.caster.getVehicle() != lease.target;
    }

    public static void unload(World world) {
        for (var lease : new ArrayList<>(OWNERS.values())) if (lease.world == world) lease.close();
    }

    public static boolean internalMode(PlayerGameModeChangeEvent event) {
        return PrimalFollow.internal(event.getPlayer(), event.getNewGameMode()) || ScoutInputs.internalMode(event);
    }

    /** Reject spectator-menu travel and redirection of a checked follow teleport before it happens. */
    public static boolean permitsTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (PrimalFollow.pending(player)) return false;
        var lease = OWNERS.get(player.getUniqueId());
        if (lease == null || lease.caster != player || lease.passenger) return true;
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE) return false;
        return lease.movingTo == null || !lease.closed && event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN
                && samePoint(event.getTo(), lease.movingTo);
    }

    public static void teleported(PlayerTeleportEvent event) {
        var lease = OWNERS.get(event.getPlayer().getUniqueId());
        if (lease != null && event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN
                && samePoint(event.getTo(), lease.movingTo)) return;
        cancelFor(event.getPlayer());
    }

    public static void cancelFor(Player player) {
        if (player == null) return;
        var id = player.getUniqueId();
        var lease = OWNERS.get(id);
        if (lease == null) lease = RECIPIENTS.get(id);
        if (lease != null && (lease.caster == player || lease.target == player)) lease.close();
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
        if (releasing || OWNERS.get(caster.getUniqueId()) != this || RECIPIENTS.get(target.getUniqueId()) != this) return;
        releasing = true;
        boolean startCooldown = active && passenger;
        closed = true;
        active = false;
        try {
            if (entering) return;
            if (returnState != null) {
                PrimalFollow.restore(caster, returnState);
                returnState = null;
            }
            // Only an accepted ride incurs recovery, once, at the exact end of the grant.
            if (startCooldown && source.getBendingPlayer() != null
                    && source.getBendingPlayer() == BendingPlayer.getBendingPlayer(caster))
                source.getBendingPlayer().addCooldown(source);
            // A mount callback can close the link before Bukkit actually attaches the passenger.
            if (!mounting && ownsPassenger && caster.getVehicle() == target) target.removePassenger(caster);
        } finally {
            try {
                if (!entering && !mounting && (!ownsPassenger || caster.getVehicle() != target || !caster.isOnline()
                        || !target.isOnline() || !caster.isValid() || !target.isValid())) {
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
