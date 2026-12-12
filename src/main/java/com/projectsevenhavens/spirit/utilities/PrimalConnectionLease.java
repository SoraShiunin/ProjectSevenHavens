package com.projectsevenhavens.spirit.utilities;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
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
    private boolean closed, active, checking, mounting, ownsPassenger, releasing;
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
        return player != null && player.isOnline() && player.isValid() && !player.isDead() && !player.hasMetadata("NPC")
                && (!passenger || !player.isInvulnerable())
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && BendingPlayer.getBendingPlayer(player) != null && !MultiAbilityManager.hasMultiAbilityBound(player);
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

    /** Caller must have checked the same-target tether recipe and consent for passenger mode. */
    public static PrimalConnectionLease open(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        if (!Bukkit.isPrimaryThread() || source == null || source.getPlayer() != caster
                || !available(caster, target, passenger) || caster.isHandRaised()
                || passenger && (caster.isSneaking() || target.isSneaking() || !target.hasLineOfSight(caster))) return null;
        var lease = new PrimalConnectionLease(caster, target, source, passenger, ticks);
        OWNERS.put(caster.getUniqueId(), lease);
        RECIPIENTS.put(target.getUniqueId(), lease);
        boolean success = false;
        try {
            caster.closeInventory();
            if (!lease.permitted() || !unmounted(caster) || !unmounted(target)) return null;
            if (passenger) {
                var saddle = target.getLocation().add(0, target.getHeight() * .75, 0);
                if (!lease.safePath(caster.getLocation(), saddle) || lease.closed
                        || !unmounted(caster) || !unmounted(target)) return null;
                lease.mounting = true;
                try {
                    lease.ownsPassenger = target.addPassenger(caster);
                    if (!lease.ownsPassenger || caster.getVehicle() != target || lease.closed) return null;
                } finally {
                    lease.mounting = false;
                }
            }
            lease.previous = caster.getLocation();
            if (!lease.tick()) return null;
            success = true;
            return lease;
        } finally {
            if (!success) lease.close();
        }
    }

    /** Do not lend any access during mount, teleport, concealment or payment callbacks. */
    public boolean activate() {
        if (!valid()) return false;
        active = true;
        world.playSound(target.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .2f, 1.5f);
        return !closed;
    }

    private boolean authorized(Location at) {
        return at.getWorld() == world && SpiritRelocation.allowed(source, at)
                && !RegionProtection.isRegionProtected(target, at, source) && !closed;
    }

    private boolean permitted() {
        if (closed || checking || source.isRemoved() || !source.isEnabled() || CoreAbility.getCurrentTick() >= expires
                || !eligible(caster, passenger) || !eligible(target, passenger)
                || caster.getWorld() != world || target.getWorld() != world) return false;
        checking = true;
        try {
            var profile = BendingPlayer.getBendingPlayer(caster);
            return profile != null && profile.canBendIgnoreBindsCooldowns(source)
                    && authorized(caster.getLocation()) && authorized(target.getLocation()) && !source.isRemoved();
        } finally {
            checking = false;
        }
    }

    private boolean valid() {
        if (!permitted()) return false;
        if (!passenger) return unmounted(caster) && unmounted(target);
        var riders = target.getPassengers();
        return caster.getVehicle() == target && caster.getPassengers().isEmpty() && !target.isInsideVehicle()
                && riders.size() == 1 && riders.getFirst() == caster;
    }

    public static boolean occupied(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        return OWNERS.containsKey(id) || RECIPIENTS.containsKey(id);
    }

    public static boolean controlsCaster(Player caster) {
        if (caster == null) return false;
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && lease.caster == caster && !lease.closed;
    }

    public static boolean mayMaintain(Player caster, CoreAbility ability) {
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && lease.caster == caster && !lease.closed && (lease.source == ability
                || !lease.passenger && ability instanceof TetherAbility tether && tether.trackedBy(caster));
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
        if (lease == null || !lease.active) return false;
        String name = ability.getName().toLowerCase(Locale.ROOT);
        if (name.equals("avatarstate") || name.equals("spiritavatar")) return true;
        Element element = ability.getElement();
        if (lease.passenger) return element == SpiritElement.PRIMAL
                && !name.equals("primallink") && !name.equals("primallink2");
        return element == Element.AIR || element == Element.WATER || element == Element.EARTH || element == Element.FIRE;
    }

    public boolean tick() {
        if (!valid() || !(passenger ? safePath(previous, caster.getLocation()) : follow())) {
            close();
            return false;
        }
        previous = caster.getLocation();
        concealment.maintain(caster);
        if (closed) concealment.release(caster);
        return !closed;
    }

    // Follow with a real, vulnerable body. Never write game mode, flight flags or player saves.
    private boolean follow() {
        Location from = caster.getLocation();
        Location host = target.getLocation();
        var delta = host.toVector().subtract(from.toVector());
        double distance = delta.length();
        if (!Double.isFinite(distance) || distance > 48) return false;
        if (distance <= 1) return safePath(from, from);
        Location to = from.clone().add(delta.multiply((distance - 1) / distance));
        if (!safePath(from, to) || !SpiritRelocation.canOccupy(source, caster, to) || closed) return false;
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
                        if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return false;
                        if (y >= feet && seen.add(block) && !authorized(block.getLocation().add(.5, .5, .5))) return false;
                    }
                }
            }
        }
        return !closed;
    }

    public static void checkHostMove(Player host, Location from, Location to) {
        var lease = RECIPIENTS.get(host.getUniqueId());
        if (lease == null || lease.target != host || !lease.passenger || !lease.active || to == null || samePoint(from, to)) return;
        Location rider = lease.caster.getLocation();
        if (!lease.authorized(to) || !lease.safePath(rider, rider.clone().add(to.toVector().subtract(from.toVector()))))
            lease.close();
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

    /** A cancelled dismount retains only cleanup ownership, never temporary bending access. */
    public static void retryDismounts() {
        for (var lease : new ArrayList<>(OWNERS.values())) if (lease.closed) lease.close();
    }

    public static void closeAll() {
        for (var lease : new ArrayList<>(OWNERS.values())) lease.close();
    }

    @Override public void close() {
        if (releasing || OWNERS.get(caster.getUniqueId()) != this || RECIPIENTS.get(target.getUniqueId()) != this) return;
        releasing = true;
        closed = true;
        active = false;
        try {
            // A mount callback can close the link before Bukkit actually attaches the passenger.
            if (!mounting && ownsPassenger && caster.getVehicle() == target) target.removePassenger(caster);
        } finally {
            try {
                if (!mounting && (!ownsPassenger || caster.getVehicle() != target || !caster.isOnline()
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
