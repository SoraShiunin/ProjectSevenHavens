package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A hand-raised molten disc. The thrown rim follows the aim and cuts on the outward pass. */
public final class LavaDisc extends LavaCast {
    private static final double HALF_HEIGHT = BloodTuning.Constant_LavaDisc_HALF_HEIGHT;
    private static final int RIM = BloodTuning.Constant_LavaDisc_RIM;
    private static final int PARTS = RIM + 4;
    private static int models;
    private final Map<UUID, Integer> struck = new HashMap<>();
    private SpiritDisplayParts model;
    private Source selected;
    private Location point;
    private double radius, range, speed, travelled, selectRange, sight;
    private int age, formation, recalls, flight, lifetime, maxFlight, melted;
    private boolean flying, returning, throwWhenReady;
    private float spin;
    private Vector wake;
    // At most five columns on either axis and two layers for the .2-block-thick rim.
    private final int[] footprint = new int[5 * 5 * 2 * 3];

    private final double[] samples = new double[footprint.length];
    private final double[] poses = new double[PARTS * 9];
    private final double[] sparksPlan = new double[17];
    private final double[] stride = new double[3];
    private int strideCount;

    public LavaDisc(Player player) {
        super(player);
        CastChecks.open(this, this::prepare);
    }

    private void prepare() {
        if (!bPlayer.canLavabend()) return;
        double[] options = new double[8];
        int search = BloodRules.melting_disc(Wilds.number(this, "select-range", BloodTuning.Rule_LavaDisc_Wilds_number_select_range_Default), Wilds.number(this, "range", BloodTuning.Rule_LavaDisc_Wilds_number_range_Default),
                Wilds.number(this, "speed", BloodTuning.Rule_LavaDisc_Wilds_number_speed_Default), Wilds.number(this, "radius", BloodTuning.Rule_LavaDisc_Wilds_number_radius_Default), Wilds.ticks(this, "formation", BloodTuning.Rule_LavaDisc_Wilds_ticks_formation_Default),
                Wilds.ticks(this, "lifetime", BloodTuning.Rule_LavaDisc_Wilds_ticks_lifetime_Default), Wilds.ticks(this, "flight-duration", BloodTuning.Rule_LavaDisc_Wilds_ticks_flight_duration_Default), options);
        selectRange = options[0];
        range = options[1];
        speed = options[2];
        radius = options[3];
        formation = (int) options[4];
        lifetime = (int) options[5];
        maxFlight = (int) options[6];
        sight = options[7];
        Block face = BlockSource.aimed(player, selectRange);
        Block chosen = face != null ? BlockSource.earthGround(player, face, selectRange)
                : DynamicSources.next(this, selectRange, search, cell -> exit(source(cell, true, false, false)) != null);
        selected = source(chosen, true, false, false);
        point = exit(selected);
        if (point == null) return;
        start(false);
        var gate1026 = BloodGate.LavaDisc_prepare_gate1.observe(maintain(true));
        if (gate1026.probe == 2) gate1026 = gate1026.observe(validSource());
        if (gate1026.accept()) {
            remove();
            return;
        }
        if (models < 24) {
            models++;
            model = new SpiritDisplayParts(PARTS);
        }
        draw();
    }

    private Location exit(Source source) {
        if (source == null) return null;
        Block cover = source.cover().isEmpty() ? null : source.cover().getFirst().block();
        Location preview = SourceExit.lift(this, source.block(), cover, hand(), HALF_HEIGHT, HALF_HEIGHT);
        var gate1027 = BloodGate.LavaDisc_exit_gate1.observe(preview == null);
        if (gate1027.probe == 2) gate1027 = gate1027.observe(preview.getBlockY() <= source.block().getY());
        if (gate1027.probe == 3) gate1027 = gate1027.observe(cover != null);
        if (gate1027.accept()) return preview;
        // The entire exit was checked. Begin visibly at the surface before rising to the hand.
        return SourceExit.outside(source.block(), BlockFace.UP, HALF_HEIGHT);
    }

    private boolean validSource() {
        var policy = BloodGate.LavaDisc_validSource;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> selected.matches();
                case 2 -> selected.equals(source(selected.block(), true, false, false));
                case 3 -> DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), selected.block(), sight);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Location hand() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = CastChecks.horizontal(player);
        double[] palm = new double[3];
        if (!BloodRules.melt_hand(eye.getX(), eye.getY(), eye.getZ(), forward.getX(), eye.getDirection().getY(),
                forward.getZ(), player.getMainHand() == org.bukkit.inventory.MainHand.RIGHT, palm))
            throw new IllegalStateException("Missing disc hand position");
        return new Location(eye.getWorld(), palm[0], palm[1], palm[2], eye.getYaw(), eye.getPitch());
    }

    void release() {
        var gate1028 = BloodGate.LavaDisc_release_gate1.observe(isRemoved());
        if (gate1028.probe == 2) gate1028 = gate1028.observe(flying);
        if (gate1028.accept()) return;
        boolean live = maintain(true);
        switch (BloodRules.molten_input(false, false, false, live, live && paid(), 0, 0)) {
            case BloodRules.MOLTEN_OP_STOP -> { remove(); return; }
            case BloodRules.MOLTEN_OP_QUEUE -> { throwWhenReady = true; return; }
            case BloodRules.MOLTEN_OP_LAUNCH -> {}
            default -> { return; }
        }
        throwWhenReady = false;
        if (model != null) model.launched();
        flying = true;
        returning = false;
        flight = 0;
        travelled = 0;
        point.getWorld().playSound(point, Sound.ENTITY_BLAZE_SHOOT, .38f, 1.1f);
    }

    void recall() {
        int limit = flying && !returning ? Wilds.ticks(this, "recalls", BloodTuning.Wilds_LavaDisc_Recalls) : 0;
        int action = BloodRules.molten_input(true, flying, returning, true, paid(), recalls, limit);
        if (action == BloodRules.MOLTEN_OP_CANCEL) throwWhenReady = false;
        var decision582 = BloodGate.LavaDisc_recall_decision1.observe(action != BloodRules.MOLTEN_OP_RECALL);
        if (decision582.probe == 2) decision582 = decision582.observe(maintain(true));
        if (decision582.accept()) return;
        returning = true;
        recalls++;
        point.getWorld().playSound(point, Sound.BLOCK_LAVA_POP, .6f, 1.65f);
    }

    @Override public void progress() {
        if (!maintain(true) || (age = BloodRules.molten_age(age, lifetime)) < 0 || point.getWorld() != player.getWorld()
                || !CastChecks.permitted(this, point)) {
            remove();
            return;
        }
        int phase = BloodRules.melt_disc_phase(flying, returning, !flying && player.isSneaking(), throwWhenReady,
                paid(), point.distanceSquared(player.getLocation()), range, travelled, flight, maxFlight);
        int route = BloodRules.melting_route(phase, phase != 1 || validSource(), age, returning);
        if (route == BloodRules.MELTING_OP_STOP) { remove(); return; }
        boolean attack = route != BloodRules.MELTING_OP_HOLD;
        double[] motion = new double[4];
        Location goal;
        if (attack) {
            Location eye = GeneralMethods.getBendingEye(player);
            if (route == BloodRules.MELTING_OP_BACK) goal = hand();
            else {
                Vector aim = eye.getDirection();
                if (!BloodRules.melting_crosshair(eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(),
                        aim.getZ(), range, motion)) throw new IllegalStateException("Missing disc goal");
                goal = new Location(eye.getWorld(), motion[0], motion[1], motion[2], eye.getYaw(), eye.getPitch());
            }
        } else goal = hand();
        strideCount = BloodRules.molten_route(attack, attack && returning, paid(),
                point.getX(), point.getY(), point.getZ(), goal.getX(), goal.getY(), goal.getZ(),
                speed, range, travelled, motion, stride);
        if (strideCount <= 0) { remove(); return; }
        Vector step = new Vector(motion[0], motion[1], motion[2]);
        if (!sweep(step, attack)) { remove(); return; }

        int next = BloodRules.finalstratum_arrive(attack, returning, paid(), age, formation,
                point.getX(), point.getY(), point.getZ(), goal.getX(), goal.getY(), goal.getZ(),
                travelled, flight, radius, motion);
        if (next < 0) {
            // Only a measured arrival asks Bukkit to validate the world pair.
            if (point.getWorld() == null || point.getWorld() != goal.getWorld()) point.distanceSquared(goal);
            next = -1 - next;
        }
        if (attack) {
            travelled = motion[0];
            flight = (int) motion[1];
        }
        switch (next) {
            case BloodRules.MOLTEN_OP_STOP -> { remove(); return; }
            case BloodRules.MOLTEN_OP_TAKE -> {
                var gate1029 = BloodGate.LavaDisc_progress_gate1.observe(validSource());
                if (gate1029.probe == 2) gate1029 = gate1029.observe(take(selected, Material.AIR.createBlockData(), true) == null);
                if (gate1029.accept()) {
                    remove();
                    return;
                }
                point.getWorld().playSound(point, Sound.BLOCK_LAVA_POP, .6f, 1.45f);
                point.getWorld().spawnParticle(Particle.FLAME, point, 9, motion[2], .03, motion[2], .025);
                if (throwWhenReady) release();
            }
            case BloodRules.MOLTEN_OP_CATCH -> {
                flying = returning = false;
                wake = null;
                if (model != null) model.launched();
                if (BloodGate.LavaDisc_sneakEdge.observe(player.isSneaking()).accept()) release();
            }
        }
        if (!isRemoved()) draw();
    }

    private double size() {
        return BloodRules.magma_disc_size(paid(), radius, age, formation);
    }

    /** Sample more finely than the thickness, including the first frame and the entire return. */
    private boolean sweep(Vector step, boolean attack) {
        int count = strideCount;
        Vector delta = new Vector(stride[0], stride[1], stride[2]);
        List<Entity> targets = List.of();
        if (attack) {
            double[] path = new double[6];
            if (!BloodRules.melting_sweep(point.getX(), point.getY(), point.getZ(),
                    step.getX(), step.getY(), step.getZ(), path)) throw new IllegalStateException("Missing disc sweep");
            wake = new Vector(path[3], path[4], path[5]);
            Location end = new Location(point.getWorld(), path[0], path[1], path[2], point.getYaw(), point.getPitch());
            targets = new ArrayList<>(ProjectileContact.between(this, point, end, radius));
        }
        for (int i = 0; i < count; i++) {
            Location next = point.clone().add(delta);
            var gate1030 = BloodGate.LavaDisc_sweep_gate1.observe(clear(next, attack, delta));
            if (gate1030.probe == 2) gate1030 = gate1030.observe(isRemoved());
            if (gate1030.accept()) return false;
            var gate1031 = BloodGate.LavaDisc_sweep_gate2.observe(attack);
            if (gate1031.probe == 2) gate1031 = gate1031.observe(reactAt(next, SHOT, delta));
            if (gate1031.probe == 3) gate1031 = gate1031.observe(hit(next, targets));
            if (gate1031.accept()) return false;
            point = next;
        }
        return !isRemoved();
    }

    private static boolean overlap(Location at, BoundingBox box, double radius) {
        return overlap(at, box, radius, new double[0]);
    }

    private static boolean overlap(Location at, BoundingBox box, double radius, double[] ray) {
        return BloodRules.melt_rim(at.getX(), at.getY(), at.getZ(), box.getMinX(), box.getMinY(), box.getMinZ(),
                box.getMaxX(), box.getMaxY(), box.getMaxZ(), radius, HALF_HEIGHT, ray);
    }

    private boolean clear(Location at, boolean attack, Vector direction) {
        if (!CastChecks.permitted(this, at)) return false;
        double r = size();
        List<Source> changes = null;
        int end = BloodRules.molten_footprint(at.getX(), at.getY(), at.getZ(), r, HALF_HEIGHT,
                Location.locToBlock(at.getX() - r), Location.locToBlock(at.getY() - HALF_HEIGHT),
                Location.locToBlock(at.getZ() - r), footprint, samples);
        if (end < 0) return false;
        for (int i = 0; i < end; i += 3) {
            Location sample = new Location(at.getWorld(), samples[i], samples[i+1], samples[i+2]);
            if (!CastChecks.permitted(this, sample)) return false;
            Block cell = sample.getBlock();
            var gate1032 = BloodGate.LavaDisc_clear_gate1.observe(attack);
            if (gate1032.probe == 2) gate1032 = gate1032.observe(cell.equals(at.getBlock()));
            if (gate1032.probe == 3) gate1032 = gate1032.observe(reactAt(sample, SHOT, direction));
            if (gate1032.accept()) return false;
            boolean water = isWater(cell.getBlockData());
            var gate1033 = BloodGate.LavaDisc_clear_gate2.observe(water);
            if (gate1033.probe == 2) gate1033 = gate1033.observe(cell.isPassable());
            if (gate1033.probe == 3) gate1033 = gate1033.observe(cell.getType() == Material.LAVA);
            if (gate1033.probe == 4) gate1033 = gate1033.observe(cell.getType() == Material.MAGMA_BLOCK);
            if (gate1033.accept()) continue;
            int action = BloodRules.molten_obstruction(attack, returning, water);
            if (action == BloodRules.MOLTEN_OP_STEAM) hiss(water ? sample : point);
            if (action != BloodRules.MOLTEN_OP_CUT) return false;
            Source ground = source(cell, false, false, false);
            if (ground == null) return false;
            if (changes == null) changes = new ArrayList<>();
            changes.add(ground);
        }
        if (changes == null) return true;
        for (Source terrain : changes) {
            if (!BloodRules.molten_terrain_limit(true, ++melted)) return false;
            TempBlock magma = take(terrain, Material.MAGMA_BLOCK.createBlockData(), false);
            if (magma == null) return false;
            // Occupied solid cells are rejected by TempBlock. Leave normal floor contact
            // enabled so LavaInputs can attribute a hit while the trail is active.
            magma.setCanSuffocate(true).surface(ElementalPart.LAVA_FIELD, null);
        }
        return true;
    }

    private boolean hit(Location next, List<Entity> targets) {
        for (var iterator = targets.iterator(); iterator.hasNext();) {
            if (!(iterator.next() instanceof LivingEntity target)) continue;
            var liveBranch326 = BloodGate.LavaDisc_hit_branch1.observe(target == player);
            if (liveBranch326.probe == 2) liveBranch326 = liveBranch326.observe(target.getWorld() != next.getWorld());
            if (liveBranch326.accept()) continue;
            Integer prior = struck.get(target.getUniqueId());
            var liveBranch327 = BloodGate.LavaDisc_hit_branch2.observe(prior != null);
            if (liveBranch327.probe == 2) liveBranch327 = liveBranch327.observe(BloodRules.molten_strike(age, prior));
            if (liveBranch327.accept()) continue;
            BoundingBox body = target.getBoundingBox();
            double[] contact = new double[4];
            int wound = BloodRules.molten_wound(next.getX(), next.getY(), next.getZ(),
                    body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(),
                    radius, HALF_HEIGHT, contact);
            if (wound == 0) continue;
            var gate1034 = BloodGate.LavaDisc_hit_gate1.observe(wound == 2);
            if (gate1034.probe == 2) gate1034 = gate1034.observe(BlockSource.clearAim(next, new Vector(contact[0], contact[1], contact[2]).normalize(), contact[3], null));
            if (gate1034.accept()) continue;
            // Even a vetoed hit must receive only one damage event during this frame.
            iterator.remove();
            if (!Wilds.hostile(this, target)) continue;
            if (isRemoved()) return true;
            if (DamageHandler.damageEntityConfirmed(target, number("damage", BloodTuning.Rule_LavaDisc_number_damage_Default, BloodTuning.Rule_LavaDisc_number_damage_Min, BloodTuning.Rule_LavaDisc_number_damage_Max), this)) {
                struck.put(target.getUniqueId(), age);
                next.getWorld().spawnParticle(Particle.LAVA, next, 3, .15, .05, .15, 0);
                next.getWorld().spawnParticle(Particle.FLAME, next, 12, .18, .07, .18, .055);
                next.getWorld().playSound(next, Sound.BLOCK_LAVA_EXTINGUISH, .42f, 1.45f);
                if (!Wilds.flag(this, "continue-on-hit", BloodTuning.Wilds_LavaDisc_ContinueOnHit)) return true;
            }
        }
        return isRemoved();
    }

    /** Overlapping plates give the rim a continuous outline. The hot seams counter-rotate inside it. */
    private void draw() {
        float r = (float) size();
        spin = BloodRules.hotstone_plates(r, radius, spin, returning, flying, paid(), model != null, RIM, poses);
        if (model != null) {
            Location center = new Location(point.getWorld(), point.getX(), point.getY(), point.getZ());
            // Show the face to the wielder while held. Flatten it onto the collision plane on release.
            float lift = !flying && paid() ? .36f : 0;
            Quaternionf plane = new Quaternionf().rotateY((float) Math.toRadians(-player.getLocation().getYaw()))
                    .rotateX(-lift);
            var effectGate175 = BloodGate.LavaDisc_draw_effect1.observe(flying);
            if (effectGate175.probe == 2) effectGate175 = effectGate175.observe(paid());
            if (effectGate175.accept()) plane.identity();
            for (int i = 0; i < PARTS; i++) {
                if (!model.due(i)) continue;
                if (!placePlate(i, center, plane, r)) { closeModel(); break; }
            }
        }
        if (isRemoved()) return;
        // A pair of short tangent wakes carries the direction of spin between display updates.
        int sparks = BloodRules.molten_wake(model != null, flying, returning, age, spin, r, sparksPlan);
        if (sparks == 0) return;
        double[] edges = new double[sparks * 7];
        for (int i = 0; i < sparks; i++) {
            double angle = sparksPlan[i + 3];
            edges[7*i] = Math.sin(angle);
            edges[7*i+1] = Math.cos(angle);
        }
        if (!BloodRules.melting_edges(sparks, sparksPlan, edges)) return;
        for (int n = 0; n < edges.length; n += 7) {
            Location edge = point.clone().add(edges[n], edges[n+1], edges[n+2]);
            var effectGate176 = BloodGate.LavaDisc_draw_effect2.observe(flying);
            if (effectGate176.probe == 2) effectGate176 = effectGate176.observe(wake != null);
            if (effectGate176.accept()) edge.add(wake.clone().multiply(.5));
            var gate1035 = BloodGate.LavaDisc_draw_gate1.observe(CastChecks.permitted(this, edge));
            if (gate1035.probe == 2) gate1035 = gate1035.observe(edge.getBlock().isPassable());
            if (gate1035.accept()) continue;
            edge.getWorld().spawnParticle(Particle.FLAME, edge, 0, edges[n+3], edges[n+4], edges[n+5], 1);
            if (edges[n+6] != 0)
                edge.getWorld().spawnParticle(Particle.SMOKE, edge, 1, .045, .02, .045, .01);
        }
    }

    private boolean placePlate(int index, Location center, Quaternionf plane, float r) {
        int appearance = PARTS * 6 + index * 3;
        int k = index * 6;
        Quaternionf orbit = new Quaternionf(plane).rotateY((float) poses[k]);
        Vector3f pivot = orbit.transform(new Vector3f(0, 0, (float) poses[k+1]));
        Quaternionf rotation = poses[appearance] != 0 ? new Quaternionf(orbit).rotateY((float) poses[appearance]) : orbit;
        Vector3f scale = new Vector3f((float) poses[k+2], (float) poses[k+3], (float) poses[k+4]);
        Material material = switch ((int) poses[k+5]) {
            case 0 -> Material.SMOOTH_BASALT;
            case 1 -> Material.MAGMA_BLOCK;
            case 2 -> Material.SHROOMLIGHT;
            default -> Material.OCHRE_FROGLIGHT;
        };
        if (!model.offsetPose(index, center, pivot, material, scale.x, scale.y, scale.z, rotation)) return true;
        var display = model.place(index, center, material);
        var liveBranch328 = BloodGate.LavaDisc_placePlate_branch1.observe(display == null);
        if (liveBranch328.probe == 2) liveBranch328 = liveBranch328.observe(isRemoved());
        if (liveBranch328.accept()) return false;
        if (display.getTeleportDuration() == 0) {
            display.setGravity(false);
            display.setInvulnerable(true);
            DisplayMotion.smooth(display);
            display.setBrightness(new Display.Brightness((int) poses[appearance+1], (int) poses[appearance+2]));
            display.setShadowRadius(0);
        }
        Vector3f translation = rotation.transform(new Vector3f(scale).mul(-.5f)).add(pivot);
        DisplayMotion.transform(display, new Transformation(translation, rotation, scale, new Quaternionf()));
        return true;
    }

    private void closeModel() {
        if (model == null) return;
        var current = model;
        model = null;
        models--;
        current.close();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        closeModel();
        if (paid()) bPlayer.addCooldown(this);
    }

    @Override double contactDamage(Block block) { return number("trail-damage", BloodTuning.Rule_LavaDisc_number_trail_damage_Default, BloodTuning.Rule_LavaDisc_number_trail_damage_Min, BloodTuning.Rule_LavaDisc_number_trail_damage_Max); }
    @Override public ElementalPart elementAt(Location at) { return flying ? SHOT : ElementalPart.LAVA_FIELD; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.LavaDisc_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return radius; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.LavaDisc_consumesSustainedStamina.observe(paid()).accept(); }
    @Override public String getName() { return "LavaDisc"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.LavaDisc.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LavaDisc.isSneakAbility; }
    @Override public Location getLocation() { return point == null ? null : point.clone(); }
    @Override public Block getSourceBlock() { return selected == null ? null : selected.block(); }
}
