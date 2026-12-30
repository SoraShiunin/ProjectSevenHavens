package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private static final int HOPS = BloodTuning.Constant_GroundListening_HOPS;
    private static final double AHEAD = Math.cos(Math.toRadians(20));

    private final Tremorsense owner;
    private final Player listener;
    private final Block floor;
    private final BlockData material;
    private final Location origin;
    private final int slot;
    private final long until;
    private final double[] heading = new double[3];
    private static final double[] DUST_TRIG = new double[24];
    static {
        for (int i = 0; i < 12; i++) {
            double theta = Math.PI * i / 6;
            DUST_TRIG[2 * i] = Math.cos(theta);
            DUST_TRIG[2 * i + 1] = Math.sin(theta);
        }
    }
    private final Map<Player, Step> steps = new HashMap<>();

    private record Step(long tick, Block cell, String bearing, double distanceSquared) {}

    static Block aim(Player player) {
        var decision483 = BloodGate.GroundListening_aim_decision1.observe(CoreAbility.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_GroundListening_Enabled));
        if (decision483.probe == 2) decision483 = decision483.observe(canStand(player));
        if (decision483.accept()) return null;
        Location feet = player.getLocation();
        Location below = feet.clone().subtract(0, .06, 0);
        if (!EarthAim.loaded(feet) || !EarthAim.loaded(below)) return null;
        Block support = below.getBlock();
        Location eye = player.getEyeLocation();
        var decision484 = BloodGate.GroundListening_aim_decision2.observe(eye.getPitch() < 60);
        if (decision484.probe == 2) decision484 = decision484.observe(natural(player, support));
        if (decision484.probe == 3) decision484 = decision484.observe(BloodRules.sense_foot(eye.getPitch(), true, GeneralMethods.collisionTop(support, feet), feet.getY()));
        if (decision484.accept()) return null;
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
        int duration = CoreAbility.getConfig().getInt(CONFIG + "Duration", BloodTuning.Read_GroundListening_Duration);
        long now = CoreAbility.getCurrentTick();
        double yaw = Math.toRadians(origin.getYaw());
        double range = CastChecks.number(CONFIG + "Range", 7, 1, HOPS);
        until = BloodRules.sense_hold(now, duration, Math.sin(yaw), Math.cos(yaw), range, heading);
    }

    private static boolean canStand(Player body) {
        var gate790 = BloodGate.GroundListening_canStand_gate1.observe(body.isOnline());
        if (gate790.probe == 2) gate790 = gate790.observe(body.isValid());
        if (gate790.accept()) return false;
        return BloodRules.sense_body(true, true, true, body.isDead(), body.isOnGround(), body.isInWater(),
                body.isSwimming(), body.isGliding(), body.isFlying(), body.isInsideVehicle(), body.isRiptiding());
    }

    private static boolean natural(Player listener, Block cell) {
        var policy = BloodGate.GroundListening_natural;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> EarthAim.loaded(cell.getLocation());
                case 2 -> cell.getType().isSolid();
                case 3 -> cell.isLiquid();
                case 4 -> EarthAbility.isWater(cell.getBlockData());
                case 5 -> TempBlock.isTempBlock(cell);
                case 6 -> TempBlock.hasRecoveryRecord(cell);
                case 7 -> EarthAbility.getMovedEarth().containsKey(cell);
                case 8 -> cell.getState() instanceof TileState;
                case 9 -> EarthAbility.isEarthbendable(listener, "Tremorsense", cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Block footing(Location at) {
        var gate791 = BloodGate.GroundListening_footing_gate1.observe(at.getWorld() != origin.getWorld());
        if (gate791.probe == 2) gate791 = gate791.observe(CastChecks.permitted(owner, at));
        if (gate791.accept()) return null;
        Location below = at.clone().subtract(0, .06, 0);
        if (!EarthAim.loaded(below)) return null;
        Block support = below.getBlock();
        return natural(listener, support) && BloodRules.sense_foot(0, false, GeneralMethods.collisionTop(support, at), at.getY())
                ? support : null;
    }

    boolean valid() {
        var decision485 = BloodGate.GroundListening_valid_decision1.observe(canStand(listener));
        if (decision485.probe == 2) decision485 = decision485.observe(listener.isSneaking());
        if (decision485.probe == 3) decision485 = decision485.observe(listener.getWorld() == origin.getWorld());
        if (decision485.probe == 4) decision485 = decision485.observe(listener.getInventory().getHeldItemSlot() == slot);
        if (decision485.probe == 5) decision485 = decision485.observe(owner.isEnabled());
        if (decision485.probe == 6) decision485 = decision485.observe(CoreAbility.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_GroundListening_Enabled));
        if (decision485.probe == 7) decision485 = decision485.observe(listener.hasPotionEffect(PotionEffectType.DARKNESS));
        if (decision485.probe == 8) decision485 = decision485.observe(Smokescreen.getBlindedToAbility().containsKey(listener.getName()));
        if (decision485.probe == 9) decision485 = decision485.observe(CastChecks.maintain(owner, true));
        if (decision485.probe == 10) decision485 = decision485.observe(owner.getBendingPlayer().canCurrentlyBendWithWeapons());
        if (decision485.probe == 11) decision485 = decision485.observe(floor.equals(footing(listener.getLocation())));
        if (decision485.probe == 12) decision485 = decision485.observe(floor.getBlockData().equals(material));
        return decision485.accept();
    }

    void dust() {
        double[] ring = new double[36];
        int end = BloodRules.sense_dust(origin.getX(), origin.getY(), origin.getZ(), DUST_TRIG, ring);
        for (int i = 0; i < end; i += 3) {
            Location point = origin.clone();
            point.setX(ring[i]); point.setY(ring[i + 1]); point.setZ(ring[i + 2]);
            if (CastChecks.permitted(owner, point))
                point.getWorld().spawnParticle(Particle.BLOCK, point, 2, .025, .04, .025, .01, material);
        }
    }

    boolean done() {
        return BloodRules.sense_listen(true, CoreAbility.getCurrentTick(), until) > 0;
    }

    int progress() {
        boolean ready = valid();
        return BloodRules.sense_listen(ready, ready ? CoreAbility.getCurrentTick() : 0, until);
    }

    private boolean eligible(Player actor) {
        return canStand(actor) && owner.observable(actor)
                && actor.getMetadata("vanished").stream().noneMatch(value -> value.asBoolean())
                && !RegionProtection.isRegionProtected(owner, actor.getLocation());
    }

    void step(Player actor, Location from, Location to) {
        var gate792 = BloodGate.GroundListening_step_gate1.observe(to.getWorld() != origin.getWorld());
        if (gate792.probe == 2) gate792 = gate792.observe(done());
        if (gate792.probe == 3) gate792 = gate792.observe(owner.isRemoved());
        if (gate792.accept()) return;
        Step last = steps.get(actor);
        long now = CoreAbility.getCurrentTick();
        double[] sample = new double[1];
        int reading = BloodRules.sense_step(to.getX(), to.getZ(), origin.getX(), origin.getZ(), AHEAD,
                last != null, steps.size(), last == null ? 0 : last.tick, now,
                last == null ? Double.POSITIVE_INFINITY : last.distanceSquared, heading, sample);
        if (reading == 0) return;
        var gate793 = BloodGate.GroundListening_step_gate2.observe(eligible(actor));
        if (gate793.probe == 2) gate793 = gate793.observe(footing(from) == null);
        if (gate793.accept()) return;
        Block cell = footing(to);
        var liveBranch321 = BloodGate.GroundListening_step_branch1.observe(cell == null);
        if (liveBranch321.probe == 2) liveBranch321 = liveBranch321.observe(connected(cell));
        if (liveBranch321.accept()) return;
        var liveBranch322 = BloodGate.GroundListening_step_branch2.observe(last == null);
        if (liveBranch322.probe == 2) liveBranch322 = liveBranch322.observe(connected(last.cell));
        if (liveBranch322.accept()) {
            steps.put(actor, new Step(now, cell, null, Double.POSITIVE_INFINITY));
            return;
        }
        if (reading == 1) return;
        String bearing = reading == 2 ? "ahead" : reading == 3 ? "to your right" : "to your left";
        steps.put(actor, new Step(now, cell, bearing, sample[0]));
    }

    String cue() {
        Step nearest = null;
        for (var entry : steps.entrySet()) {
            Step step = entry.getValue();
            var gate794 = BloodGate.GroundListening_cue_gate1.observe(step.bearing == null);
            if (gate794.probe == 2) gate794 = gate794.observe(nearest != null);
            if (gate794.probe == 3) gate794 = gate794.observe(nearest.distanceSquared <= step.distanceSquared);
            if (gate794.accept()) continue;
            Player actor = entry.getKey();
            var effectGate134 = BloodGate.GroundListening_cue_effect1.observe(eligible(actor));
            if (effectGate134.probe == 2) effectGate134 = effectGate134.observe(footing(actor.getLocation()) != null);
            if (effectGate134.probe == 3) effectGate134 = effectGate134.observe(connected(step.cell));
            if (effectGate134.accept()) nearest = step;
        }
        return nearest == null ? "No strong vibration." : "Strong vibration " + nearest.bearing + ".";
    }

    // With at most one corner the only possible horizontal paths are X then Z or Z then X.
    private boolean connected(Block end) {
        int dx = end.getX() - floor.getX(), dz = end.getZ() - floor.getZ();
        var decision486 = BloodGate.GroundListening_connected_decision1.observe(route(end, true));
        if (decision486.probe == 2) decision486 = decision486.observe(dx != 0);
        if (decision486.probe == 3) decision486 = decision486.observe(dz != 0);
        if (decision486.probe == 4) decision486 = decision486.observe(route(end, false));
        return decision486.accept();
    }

    private boolean route(Block end, boolean xFirst) {
        int[] paths = new int[2 * HOPS];
        int limit = BloodRules.ground_paths(end.getX() - floor.getX(), end.getY() - floor.getY(),
                end.getZ() - floor.getZ(), HOPS, xFirst, paths);
        if (limit < 0) return false;
        Block current = floor;
        int[] hops = new int[1];
        for (int i = 0; i < limit; i += 2) {
            if (hops[0] >= HOPS) return false;
            Block next = current.getRelative(paths[i], 0, paths[i + 1]);
            if (!EarthAim.loaded(next.getLocation())) return false;
            // Each height change requires a real face-connected riser and costs one extra hop.
            boolean solid = natural(listener, next);
            int height = next.getY() - floor.getY();
            int action = BloodRules.sense_route(solid, solid && height < 1 && natural(listener, next.getRelative(BlockFace.UP)),
                    height, !solid && height > -1 && next.isPassable(), HOPS, hops);
            if (action == 0) return false;
            if (action == 2) next = next.getRelative(BlockFace.UP);
            if (action == 3) {
                if (!natural(listener, current.getRelative(BlockFace.DOWN))) return false;
                next = next.getRelative(BlockFace.DOWN);
                if (!natural(listener, next)) return false;
            }
            Block open = next.getRelative(BlockFace.UP);
            var gate795 = BloodGate.GroundListening_route_gate1.observe(hops[0] > HOPS);
            if (gate795.probe == 2) gate795 = gate795.observe(CastChecks.permitted(owner, open.getLocation()));
            if (gate795.probe == 3) gate795 = gate795.observe(open.isPassable());
            if (gate795.probe == 4) gate795 = gate795.observe(open.isLiquid());
            if (gate795.probe == 5) gate795 = gate795.observe(EarthAbility.isWater(open.getBlockData()));
            if (gate795.probe == 6) gate795 = gate795.observe(TempBlock.isTempBlock(open));
            if (gate795.probe == 7) gate795 = gate795.observe(TempBlock.hasRecoveryRecord(open));
            if (gate795.accept()) return false;
            current = next;
        }
        return current.equals(end);
    }
}
