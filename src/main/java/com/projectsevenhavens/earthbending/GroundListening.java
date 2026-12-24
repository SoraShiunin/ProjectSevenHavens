package com.projectsevenhavens.earthbending;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;

/** A single private reading, owned and advanced by its Tremorsense instance. */
final class GroundListening {
    static final String CONFIG = "Abilities.Earth.Tremorsense.Listening.";
    static final String COOLDOWN = "GroundListening";
    private static final int HOPS = 8;
    private static final double AHEAD = Math.cos(Math.toRadians(20));

    private final Tremorsense owner;
    private final Player listener;
    private final Block floor;
    private final BlockData material;
    private final Location origin;
    private final int slot;
    private final long until;
    private final double forwardX, forwardZ, rangeSquared;
    private final Map<Player, Step> steps = new HashMap<>();

    private record Step(long tick, Block cell, String bearing, double distanceSquared) {}

    static Block aim(Player player) {
        if (!CoreAbility.getConfig().getBoolean(CONFIG + "Enabled", true) || !canStand(player)) return null;
        Location feet = player.getLocation();
        Location below = feet.clone().subtract(0, .06, 0);
        if (!EarthAim.loaded(feet) || !EarthAim.loaded(below)) return null;
        Block support = below.getBlock();
        Location eye = player.getEyeLocation();
        if (eye.getPitch() < 60 || !natural(player, support)
                || Math.abs(GeneralMethods.collisionTop(support, feet) - feet.getY()) > .065) return null;
        var hit = support.rayTrace(eye, eye.getDirection(), 3, FluidCollisionMode.NEVER);
        return hit != null && hit.getHitBlockFace() == BlockFace.UP ? support : null;
    }

    GroundListening(Tremorsense owner, Block floor) {
        this.owner = owner;
        listener = owner.getPlayer();
        this.floor = floor;
        material = floor.getBlockData();
        origin = listener.getLocation();
        slot = listener.getInventory().getHeldItemSlot();
        long duration = Math.clamp(CoreAbility.getConfig().getInt(CONFIG + "Duration", 20), 1, 120);
        until = CoreAbility.getCurrentTick() + duration;
        double yaw = Math.toRadians(origin.getYaw());
        forwardX = -Math.sin(yaw);
        forwardZ = Math.cos(yaw);
        double range = CastChecks.number(CONFIG + "Range", 7, 1, HOPS);
        rangeSquared = range * range;
    }

    private static boolean canStand(Player body) {
        return body.isOnline() && body.isValid() && !body.isDead() && body.isOnGround()
                && !body.isInWater() && !body.isSwimming() && !body.isGliding() && !body.isFlying()
                && !body.isInsideVehicle() && !body.isRiptiding();
    }

    private static boolean natural(Player listener, Block cell) {
        return EarthAim.loaded(cell.getLocation()) && cell.getType().isSolid() && !cell.isLiquid()
                && !EarthAbility.isWater(cell.getBlockData()) && !TempBlock.isTempBlock(cell)
                && !TempBlock.hasRecoveryRecord(cell) && !EarthAbility.getMovedEarth().containsKey(cell)
                && !(cell.getState() instanceof TileState) && EarthAbility.isEarthbendable(listener, "Tremorsense", cell);
    }

    private Block footing(Location at) {
        if (at.getWorld() != origin.getWorld() || !CastChecks.permitted(owner, at)) return null;
        Location below = at.clone().subtract(0, .06, 0);
        if (!EarthAim.loaded(below)) return null;
        Block support = below.getBlock();
        return natural(listener, support) && Math.abs(GeneralMethods.collisionTop(support, at) - at.getY()) <= .065
                ? support : null;
    }

    boolean valid() {
        return canStand(listener) && listener.isSneaking() && listener.getWorld() == origin.getWorld()
                && listener.getInventory().getHeldItemSlot() == slot && owner.isEnabled()
                && CoreAbility.getConfig().getBoolean(CONFIG + "Enabled", true)
                && !listener.hasPotionEffect(PotionEffectType.DARKNESS)
                && !Smokescreen.getBlindedToAbility().containsKey(listener.getName())
                && CastChecks.maintain(owner, true) && owner.getBendingPlayer().canCurrentlyBendWithWeapons()
                && floor.equals(footing(listener.getLocation())) && floor.getBlockData().equals(material);
    }

    void dust() {
        for (int i = 0; i < 12; i++) {
            double theta = Math.PI * i / 6;
            Location point = origin.clone().add(.43 * Math.cos(theta), .08, .43 * Math.sin(theta));
            if (CastChecks.permitted(owner, point))
                point.getWorld().spawnParticle(Particle.BLOCK, point, 2, .025, .04, .025, .01, material);
        }
    }

    boolean done() {
        return CoreAbility.getCurrentTick() >= until;
    }

    private boolean eligible(Player actor) {
        return canStand(actor) && owner.observable(actor)
                && actor.getMetadata("vanished").stream().noneMatch(value -> value.asBoolean())
                && !RegionProtection.isRegionProtected(owner, actor.getLocation());
    }

    void step(Player actor, Location from, Location to) {
        if (to.getWorld() != origin.getWorld() || done() || owner.isRemoved()) return;
        double dx = to.getX() - origin.getX(), dz = to.getZ() - origin.getZ();
        double distance = dx * dx + dz * dz;
        double forward = dx * forwardX + dz * forwardZ;
        if (distance < .001 || distance > rangeSquared || forward < .5 * Math.sqrt(distance)) return;
        Step last = steps.get(actor);
        long now = CoreAbility.getCurrentTick();
        if (last == null && steps.size() >= 32 || last != null && last.tick == now) return;
        if (!eligible(actor) || footing(from) == null) return;
        Block cell = footing(to);
        if (cell == null || !connected(cell)) return;
        if (last == null || !connected(last.cell)) {
            steps.put(actor, new Step(now, cell, null, Double.POSITIVE_INFINITY));
            return;
        }
        if (distance >= last.distanceSquared) return;
        double side = dz * forwardX - dx * forwardZ;
        String bearing = forward >= AHEAD * Math.sqrt(distance) ? "ahead" : side > 0 ? "to your right" : "to your left";
        steps.put(actor, new Step(now, cell, bearing, distance));
    }

    String cue() {
        Step nearest = null;
        for (var entry : steps.entrySet()) {
            Step step = entry.getValue();
            if (step.bearing == null || nearest != null && nearest.distanceSquared <= step.distanceSquared) continue;
            Player actor = entry.getKey();
            if (eligible(actor) && footing(actor.getLocation()) != null && connected(step.cell)) nearest = step;
        }
        return nearest == null ? "No strong vibration." : "Strong vibration " + nearest.bearing + ".";
    }

    // With at most one corner the only possible horizontal paths are X then Z or Z then X.
    private boolean connected(Block end) {
        int dx = end.getX() - floor.getX(), dz = end.getZ() - floor.getZ();
        if (Math.abs(dx) + Math.abs(dz) > HOPS || Math.abs(end.getY() - floor.getY()) > 1) return false;
        return route(end, true) || dx != 0 && dz != 0 && route(end, false);
    }

    private boolean route(Block end, boolean xFirst) {
        Block current = floor;
        int hops = 0;
        while (current.getX() != end.getX() || current.getZ() != end.getZ()) {
            if (++hops > HOPS) return false;
            int dx = Integer.compare(end.getX(), current.getX()), dz = Integer.compare(end.getZ(), current.getZ());
            if (dx != 0 && dz != 0) {
                if (xFirst) dz = 0;
                else dx = 0;
            }
            Block next = current.getRelative(dx, 0, dz);
            if (!EarthAim.loaded(next.getLocation())) return false;
            // Each height change requires a real face-connected riser and costs one extra hop.
            if (natural(listener, next)) {
                if (next.getY() < floor.getY() + 1 && natural(listener, next.getRelative(BlockFace.UP))) {
                    next = next.getRelative(BlockFace.UP);
                    hops++;
                }
            } else {
                if (next.getY() <= floor.getY() - 1 || !next.isPassable()
                        || !natural(listener, current.getRelative(BlockFace.DOWN))) return false;
                next = next.getRelative(BlockFace.DOWN);
                if (!natural(listener, next)) return false;
                hops++;
            }
            Block open = next.getRelative(BlockFace.UP);
            if (hops > HOPS || !CastChecks.permitted(owner, open.getLocation()) || !open.isPassable()
                    || open.isLiquid() || EarthAbility.isWater(open.getBlockData())
                    || TempBlock.isTempBlock(open) || TempBlock.hasRecoveryRecord(open)) return false;
            current = next;
        }
        return current.equals(end);
    }
}
