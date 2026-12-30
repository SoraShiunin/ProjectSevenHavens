package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.Ripple;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** The incoming water opens the fissure at the struck crest, following its outward heading. */
public final class TidalFault extends CooperativeMove {
    private static final int RANGE = BloodTuning.Constant_TidalFault_RANGE;
    private final int[] phases = new int[RANGE];
    private record Segment(Block ground, Material type, Location joint) {}
    private record Spray(TempBlock layer, int until) {}

    private final List<Segment> fault = new ArrayList<>();
    private final List<BlockDisplay> seams = new ArrayList<>();
    private final ArrayDeque<Spray> spray = new ArrayDeque<>();
    private final Set<UUID> hit = new HashSet<>();
    private Location crest, origin, front;
    private final double[] groundPlan = new double[5];
    private final int[] deadlines = new int[8];
    private int floodTick;
    private final double[] offsets = new double[8 + 4 * RANGE];
    private final double[] tide = new double[8 + 4 * RANGE];

    public TidalFault(Player player) {
        super(player);
    }

    private boolean allowed(Location at) {
        Player water = partner();
        var decision1072 = BloodGate.TidalFault_allowed_decision1.observe(CastChecks.permitted(this, at));
        if (decision1072.probe == 2) decision1072 = decision1072.observe(water == null);
        if (decision1072.probe == 3) decision1072 = decision1072.observe(water == player);
        if (decision1072.probe == 4) decision1072 = decision1072.observe(water.getWorld() == at.getWorld());
        if (decision1072.probe == 5) decision1072 = decision1072.observe(RegionProtection.isRegionProtected(water, at, this));
        if (decision1072.probe == 6) decision1072 = decision1072.observe(isRemoved());
        if (decision1072.probe == 7) decision1072 = decision1072.observe(BlockSource.loaded(at));
        return decision1072.accept();
    }

    private boolean ground(Block block) {
        Location center = block.getLocation().add(.5, 1, .5);
        var decision1073 = BloodGate.TidalFault_ground_decision1.observe(allowed(block.getLocation()));
        if (decision1073.probe == 2) decision1073 = decision1073.observe(allowed(center));
        if (decision1073.probe == 3) decision1073 = decision1073.observe(TempBlock.isTempBlock(block));
        if (decision1073.probe == 4) decision1073 = decision1073.observe(TempBlock.hasRecoveryRecord(block));
        if (decision1073.probe == 5) decision1073 = decision1073.observe(EarthAbility.isEarthbendable(player, getName(), block));
        if (decision1073.probe == 6) decision1073 = decision1073.observe(GeneralMethods.collisionTop(block, center) == center.getY());
        return decision1073.accept();
    }

    private boolean open(Location from, Location to) {
        Vector travel = to.toVector().subtract(from.toVector());
        var decision1074 = BloodGate.TidalFault_open_decision1.observe(allowed(from));
        if (decision1074.probe == 2) decision1074 = decision1074.observe(allowed(to));
        if (decision1074.probe == 3) decision1074 = decision1074.observe(GeneralMethods.checkDiagonalWall(from, travel));
        if (decision1074.probe == 4) decision1074 = decision1074.observe(AirMovementRoute.clear(this, partner(), from, travel, groundPlan[4]));
        if (decision1074.probe == 5) decision1074 = decision1074.observe(AirShield.blocksAttack(this, from, to));
        return decision1074.accept();
    }

    // A terrain Shockwave retracts its own columns on handoff. Only project that wave's exposed layers.
    private TempBlock ripple(Block cell) {
        TempBlock layer = TempBlock.get(cell);
        return layer != null && openerCast() instanceof Shockwave wave
                && layer.getAbility().orElse(null) instanceof Ripple column && column.belongsTo(wave)
                && layer.isExposed() ? layer : null;
    }

    private Material floor(Block support) {
        TempBlock moving = ripple(support);
        if (moving == null) return ground(support) ? support.getType() : null;
        Material type = moving.getState().getType();
        return allowed(support.getLocation()) && type.isSolid() && EarthAbility.isEarthbendable(type, true, true, false)
                ? type : null;
    }

    // The incoming shot releases its own head and tail after the handoff. Never borrow another layer.
    private boolean exposed(Block above) {
        TempBlock moving = ripple(above);
        if (moving != null) return moving.getState().getType().isAir()
                || BlockSource.groundCover(moving.getState().getType());
        TempBlock layer = TempBlock.get(above);
        if (layer != null) return above.getType() == Material.WATER && layer.isExposed()
                && finisherCast() != null && layer.getAbility().orElse(null) == finisherCast();
        return available(above);
    }

    private boolean available(Block cell) {
        var policy = BloodGate.TidalFault_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cell.getType().isAir();
                case 2 -> BlockSource.groundCover(cell.getType());
                case 3 -> cell.isPassable();
                case 4 -> ElementalAbility.isWater(cell.getBlockData());
                case 5 -> TempBlock.owns(cell);
                case 6 -> TempBlock.hasRecoveryRecord(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Reserve both halves together, but only fill the upper cell when the rising front reaches it.
    private TempBlock flood(Block cell, BlockData before) {
        var gate2277 = BloodGate.TidalFault_flood_gate1.observe(available(cell));
        if (gate2277.probe == 2) gate2277 = gate2277.observe(before.equals(cell.getBlockData()));
        if (gate2277.accept()) return null;
        int[] actions = new int[5];
        boolean paired = before instanceof Bisected;
        var decision1075 = BloodGate.TidalFault_flood_decision1.observe(paired);
        if (decision1075.probe == 2) decision1075 = decision1075.observe(((Bisected) before).getHalf() == Bisected.Half.BOTTOM);
        boolean bottom = decision1075.accept();
        int count = BloodRules.siege_flood(paired, bottom, bottom ? cell.getY() : 0,
                bottom ? cell.getWorld().getMaxHeight() : 0, actions);
        if (count < 0) return null;
        Block upper = null;
        TempBlock layer = null, companion = null;
        int until = (int) tide[paired ? 3 : 2];
        for (int i = 0; i < count; i++) {
            switch (actions[i]) {
                case 1 -> {
                    upper = cell.getRelative(0, 1, 0);
                    if (!allowed(upper.getLocation()) || !available(upper) || upper.getType() != cell.getType()
                            || !(upper.getBlockData() instanceof Bisected top) || top.getHalf() != Bisected.Half.TOP
                            || !available(cell) || !before.equals(cell.getBlockData())) return null;
                }
                case 2 -> {
                    companion = new TempBlock(upper, Material.AIR.createBlockData(), this).setBendableSource(false);
                    var gate2278 = BloodGate.TidalFault_flood_gate2.observe(companion.isExposed());
                    if (gate2278.probe == 2) gate2278 = gate2278.observe(isRemoved());
                    if (gate2278.probe == 3) gate2278 = gate2278.observe(available(cell));
                    if (gate2278.probe == 4) gate2278 = gate2278.observe(before.equals(cell.getBlockData()));
                    if (gate2278.accept()) {
                        WaterSourceVolume.releaseLayer(companion);
                        return null;
                    }
                }
                case 3 -> {
                    layer = new TempBlock(cell, Material.WATER.createBlockData(), this).setBendableSource(false);
                    var gate2279 = BloodGate.TidalFault_flood_gate3.observe(layer.isExposed());
                    if (gate2279.probe == 2) gate2279 = gate2279.observe(isRemoved());
                    if (gate2279.probe == 3) gate2279 = gate2279.observe(companion != null);
                    if (gate2279.probe == 4) gate2279 = gate2279.observe(companion.isExposed());
                    if (gate2279.accept()) {
                        WaterSourceVolume.releaseLayer(layer);
                        WaterSourceVolume.releaseLayer(companion);
                        return null;
                    }
                }
                case 4 -> spray.addLast(new Spray(layer, until));
                case 5 -> spray.addLast(new Spray(companion, until));
            }
        }
        return layer;
    }

    @Override protected boolean prepare() {
        crest = contact();
        var gate2280 = BloodGate.TidalFault_prepare_gate1.observe(allowed(crest));
        if (gate2280.probe == 2) gate2280 = gate2280.observe(ripple(crest.getBlock()) != null);
        if (gate2280.probe == 3) gate2280 = gate2280.observe(exposed(crest.getBlock()));
        if (gate2280.accept()) return false;
        origin = crest.clone();
        int levels = BloodRules.siege_crest(crest.getBlockY(),
                openerCast() instanceof Shockwave wave && wave.movesTerrain(), groundPlan);
        origin.setY(groundPlan[0]);
        for (int drop = 1; drop < levels; drop++) {
            Location below = origin.clone();
            below.setY(groundPlan[drop]);
            var gate2281 = BloodGate.TidalFault_prepare_gate2.observe(allowed(below));
            if (gate2281.probe == 2) gate2281 = gate2281.observe(exposed(below.getBlock()));
            if (gate2281.accept()) break;
            origin = below;
        }
        if (origin.getBlockY() <= origin.getWorld().getMinHeight()) return false;
        Vector direction = openerDirection().setY(0);
        double[] track = new double[2 + 2 * RANGE], joints = new double[3 * RANGE];
        if (!BloodRules.breach_fault(origin.getX(), origin.getZ(), direction.getX(), direction.getZ(), track, joints)) return false;
        Location next = origin.clone(), previous = origin;
        for (int step = 0; step < RANGE; step++) {
            next.setX(track[2 + step * 2]);
            next.setZ(track[3 + step * 2]);
            if (!allowed(next)) break;
            Block support = next.getBlock().getRelative(0, -1, 0);
            if (joints[3*step] == 0) continue;
            Location joint = support.getLocation().add(0, joints[3*step], 0);
            joint.setX(joints[3*step + 1]);
            joint.setZ(joints[3*step + 2]);
            Material type = floor(support);
            var gate2282 = BloodGate.TidalFault_prepare_gate3.observe(type == null);
            if (gate2282.probe == 2) gate2282 = gate2282.observe(exposed(next.getBlock()));
            if (gate2282.accept()) break;
            var gate2283 = BloodGate.TidalFault_prepare_gate4.observe(ripple(previous.getBlock()) != null);
            if (gate2283.probe == 2) gate2283 = gate2283.observe(ripple(joint.getBlock()) != null);
            if (gate2283.accept()) {
                // Solid columns still occupy these cells. Recheck the real path before each reveal.
                Vector path = joint.toVector().subtract(previous.toVector());
                var gate2284 = BloodGate.TidalFault_prepare_gate5.observe(AirMovementRoute.permitted(this, partner(), previous, path));
                if (gate2284.probe == 2) gate2284 = gate2284.observe(AirShield.blocksAttack(this, previous, joint));
                if (gate2284.accept()) break;
            } else if (!open(previous, joint)) break;
            fault.add(new Segment(support, type, joint));
            previous = joint;
        }
        var decision1076 = BloodGate.TidalFault_prepare_decision1.observe(fault.size() >= groundPlan[3]);
        if (decision1076.probe == 2) decision1076 = decision1076.observe(isRemoved());
        return decision1076.accept();
    }

    private boolean intact(int index) {
        Segment part = fault.get(index);
        Location from = index == 0 ? origin : fault.get(index - 1).joint();
        var decision1077 = BloodGate.TidalFault_intact_decision1.observe(ground(part.ground()));
        if (decision1077.probe == 2) decision1077 = decision1077.observe(part.ground().getType() == part.type());
        if (decision1077.probe == 3) decision1077 = decision1077.observe(open(from, part.joint()));
        if (decision1077.probe == 4) decision1077 = decision1077.observe(index >= seams.size());
        if (decision1077.probe == 5) decision1077 = decision1077.observe(seams.get(index).isValid());
        return decision1077.accept();
    }

    // Keep the ground itself intact. Recheck each section before drawing and again as the water arrives.
    private boolean reveal() {
        int index = seams.size();
        if (index == fault.size()) return true;
        if (!intact(index)) return false;
        Segment part = fault.get(index);
        Location from = index == 0 ? origin : fault.get(index - 1).joint();
        double[] shape = new double[8];
        Location joint = part.joint();
        int sound = BloodRules.clouds_seam(index, fault.size(), from.getX(), from.getY(), from.getZ(),
                joint.getX(), joint.getY(), joint.getZ(), shape);
        Location middle = from.clone();
        middle.setX(shape[0]);
        middle.setY(shape[1]);
        middle.setZ(shape[2]);
        if (!allowed(middle)) return false;
        float yaw = (float) Math.atan2(shape[4], shape[5]);
        // Sample after Shockwave retracts so the seam and chips share the restored surface.
        BlockData surface = part.ground().getBlockData();
        BlockDisplay seam = DisplaySpawn.block(middle, display -> {
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setBlock(surface);
            MovingBlock.pose(display, (float) shape[6], (float) shape[7], (float) shape[3], new Quaternionf().rotationY(yaw));
        });
        var gate2285 = BloodGate.TidalFault_reveal_gate1.observe(seam.isValid());
        if (gate2285.probe == 2) gate2285 = gate2285.observe(isRemoved());
        if (gate2285.accept()) { seam.remove(); return false; }
        seams.add(seam);
        front = part.joint();
        front.getWorld().spawnParticle(Particle.BLOCK, front, 8, .22, .1, .22, .05, surface);
        if (sound == 1) front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, .55f, .65f);
        return true;
    }

    @Override protected boolean activate() {
        var gate2286 = BloodGate.TidalFault_activate_gate1.observe(open(arrival(), crest));
        if (gate2286.probe == 2) gate2286 = gate2286.observe(AirMovementRoute.permitted(this, partner(), crest, origin.toVector().subtract(crest.toVector())));
        if (gate2286.probe == 3) gate2286 = gate2286.observe(AirShield.blocksAttack(this, crest, origin));
        if (gate2286.accept()) return false;
        front = crest;
        return true;
    }

    @Override protected void advance(int tick) {
        int[] commands = new int[4];
        int count = BloodRules.clouds_tide(fault.size(), seams.size(), commands);
        for (int i = 0; i < count; i++) {
            switch (commands[i]) {
                case 1 -> {
                    if (!open(crest, origin)) { remove(); return; }
                    Location water = arrival();
                    if (!allowed(water)) { remove(); return; }
                    water.getWorld().spawnParticle(Particle.SPLASH, water, 16, .25, .18, .25, .05);
                }
                case 2 -> { if (!reveal()) { remove(); return; } }
                case 3 -> releaseDue();
                case 4 -> {
                    for (Spray cell : spray) {
                        var gate2287 = BloodGate.TidalFault_advance_gate1.observe(cell.layer().isExposed());
                        if (gate2287.probe == 2) gate2287 = gate2287.observe(allowed(cell.layer().getBlock().getLocation()));
                        if (gate2287.accept()) { remove(); return; }
                    }
                }
            }
        }
        int end = BloodRules.clouds_rise(floodTick, fault.size(), phases, tide, offsets);
        for (int offset = 8; offset < end; offset += 4) {
            int index = (int) tide[offset];
            if (!intact(index)) { remove(); return; }
            Segment part = fault.get(index);
            if (offsets[offset] != 0) {
                front = part.joint();
                front.getWorld().spawnParticle(Particle.SPLASH, front, 10, .3, .1, .3, .04);
            }
            if (offsets[offset+1] != 0) {
                Location seep = part.joint().clone().add(0, tide[offset+2], 0);
                seep.getWorld().spawnParticle(Particle.FALLING_WATER, seep, 4, .12, .04, .12, 0);
            } else if (!erupt(part, offset)) { remove(); return; }
        }
        floodTick = (int) tide[0];
        var effectGate437 = BloodGate.TidalFault_advance_effect1.observe(tide[1] != 0);
        if (effectGate437.probe == 2) effectGate437 = effectGate437.observe(spray.isEmpty());
        if (effectGate437.accept()) remove();
    }

    private void releaseDue() {
        while (!spray.isEmpty()) {
            int n = 0;
            for (Spray cell : spray) {
                deadlines[n++] = cell.until();
                if (n == deadlines.length) break;
            }
            int due = BloodRules.siege_due(floodTick, deadlines, n);
            if (due == 0) break;
            for (int i = 0; i < due && !spray.isEmpty(); i++)
                WaterSourceVolume.releaseLayer(spray.removeFirst().layer());
            if (due < n) break;
        }
    }

    /** The rising front visits every vertical cell. Only an exposed, owned water block can hit. */
    private boolean erupt(Segment part, int offset) {
        Location at = part.ground().getLocation().add(offsets[offset+3], tide[offset+2], offsets[offset+3]);
        Location below = at.clone().subtract(0, tide[offset+3], 0);
        if (!open(below, at)) return false;
        Block cell = at.getBlock();
        TempBlock reserved = TempBlock.get(cell);
        BlockData original = cell.getBlockData();
        if (reserved == null ? !available(cell) : reserved.getAbility().orElse(null) != this
                || !reserved.isExposed() || !original.getMaterial().isAir()) return false;
        at.getWorld().spawnParticle(Particle.SPLASH, at, 12, .32, .35, .32, .06);
        if (offsets[offset+2] != 0) at.getWorld().playSound(at, Sound.ENTITY_PLAYER_SPLASH, .45f, 1.15f);
        Vector rise = new Vector(0, 1, 0);
        var gate2288 = BloodGate.TidalFault_erupt_gate1.observe(reactAt(at, ElementalPart.WATER_SHOT, rise));
        if (gate2288.probe == 2) gate2288 = gate2288.observe(allowed(at));
        if (gate2288.accept()) return false;
        TempBlock layer = reserved == null ? flood(cell, original) : reserved;
        var liveBranch654 = BloodGate.TidalFault_erupt_branch1.observe(reserved != null);
        if (liveBranch654.probe == 2) liveBranch654 = liveBranch654.observe(reserved.isExposed());
        if (liveBranch654.accept()) reserved.setType(Material.WATER.createBlockData());
        var gate2289 = BloodGate.TidalFault_erupt_gate2.observe(layer == null);
        if (gate2289.probe == 2) gate2289 = gate2289.observe(layer.isExposed());
        if (gate2289.probe == 3) gate2289 = gate2289.observe(cell.getType() != Material.WATER);
        if (gate2289.probe == 4) gate2289 = gate2289.observe(isRemoved());
        if (gate2289.accept()) return false;
        layer.setCanSuffocate(false).surface(ElementalPart.WATER_SHOT, ignored -> remove());
        for (var entity : ProjectileContact.inBlock(this, cell, tide[7])) {
            var gate2290 = BloodGate.TidalFault_erupt_gate3.observe(isRemoved());
            if (gate2290.probe == 2) gate2290 = gate2290.observe(hit.size() >= tide[4]);
            if (gate2290.accept()) break;
            if (!(entity instanceof LivingEntity victim)) continue;
            var liveBranch655 = BloodGate.TidalFault_erupt_branch2.observe(hit.contains(victim.getUniqueId()));
            if (liveBranch655.probe == 2) liveBranch655 = liveBranch655.observe(enemy(victim));
            if (liveBranch655.accept()) continue;
            Location center = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
            var gate2291 = BloodGate.TidalFault_erupt_gate4.observe(allowed(center));
            if (gate2291.probe == 2) gate2291 = gate2291.observe(SurfaceMark.clear(this, at, center));
            if (gate2291.probe == 3) gate2291 = gate2291.observe(AirShield.blocksAttack(this, at, center));
            if (gate2291.accept()) continue;
            var gate2292 = BloodGate.TidalFault_erupt_gate5.observe(layer.isExposed());
            if (gate2292.probe == 2) gate2292 = gate2292.observe(isRemoved());
            if (gate2292.accept()) return false;
            Location before = victim.getLocation();
            if (!DamageHandler.damageEntityConfirmed(victim, tide[5], this)) continue;
            hit.add(victim.getUniqueId());
            var gate2293 = BloodGate.TidalFault_erupt_gate6.observe(layer.isExposed());
            if (gate2293.probe == 2) gate2293 = gate2293.observe(isRemoved());
            if (gate2293.accept()) return false;
            GeneralMethods.trySetVelocity(this, victim, new Vector(0, tide[6], 0), (actual, velocity) ->
                    actual == victim && !isRemoved() && enemy(victim) && victim.getWorld() == before.getWorld()
                            && BloodRules.siege_impulse(false, victim.getLocation().distanceSquared(before)) && layer.isExposed()
                            && CastChecks.canMove(this, victim, velocity)
                            && AirMovementRoute.permitted(this, partner(), before, velocity));
        }
        return !isRemoved();
    }

    @Override protected void cleanup() {
        while (!spray.isEmpty()) WaterSourceVolume.releaseLayer(spray.removeFirst().layer());
        seams.forEach(BlockDisplay::remove);
        seams.clear();
    }

    @Override public Location getLocation() {
        return front != null ? front.clone() : player != null ? player.getLocation() : null;
    }
}
