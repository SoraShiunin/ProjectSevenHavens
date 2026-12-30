package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A held six-block focus followed by a straight, independently moving comet. */
public final class FireComet extends FlameCast {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final int slot;
    private final int charge;
    private final double speed, range, radius;
    private BlockDisplay core;
    private Vector direction;
    private double travelled;
    private final double[] sweepPlan = new double[6], fusePlan = new double[2];
    private final int[] impactPlan = new int[3];
    private final double[] pose = new double[2], trig = new double[16], offsets = new double[48];
    private boolean ready, launched, releasing;

    public FireComet(Player player) {
        super(player);
        slot = player.getInventory().getHeldItemSlot();
        double[] setup = new double[3];
        charge = BloodRules.finalchiread_comet(Wilds.ticks(this, "charge", BloodTuning.Wilds_FireComet_Charge),
                Wilds.number(this, "speed", BloodTuning.Rule_FireComet_Wilds_number_speed_Default), Wilds.number(this, "range", BloodTuning.Rule_FireComet_Wilds_number_range_Default), Wilds.number(this, "radius", BloodTuning.Rule_FireComet_Wilds_number_radius_Default), setup);
        speed = setup[0];
        range = setup[1];
        radius = setup[2];
        begin(true, this::focus);
    }

    private boolean focus() {
        Location eye = GeneralMethods.getBendingEye(player);
        var gate1212 = BloodGate.FireComet_focus_gate1.observe(slot != player.getInventory().getHeldItemSlot());
        if (gate1212.probe == 2) gate1212 = gate1212.observe(open(eye));
        if (gate1212.accept()) return false;
        direction = eye.getDirection();
        at = eye;
        double[] ray = new double[30 * 3];
        int end = BloodRules.embers_path(direction.getX(), direction.getY(), direction.getZ(), 6, .2, 0, ray);
        for (int k = 0; k < end; k += 3) {
            Location next = eye.clone().add(ray[k], ray[k + 1], ray[k + 2]);
            if (!permitted(next)) return false;
            var gate1213 = BloodGate.FireComet_focus_gate2.observe(next.getBlock().getType().isAir());
            if (gate1213.probe == 2) gate1213 = gate1213.observe(clear(at, next));
            if (gate1213.accept()) break;
            at = next;
        }
        return true;
    }

    boolean preparing() {
        var policy = BloodGate.FireComet_preparing;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> launched;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void release() {
        var gate1214 = BloodGate.FireComet_release_gate1.observe(preparing());
        if (gate1214.probe == 2) gate1214 = gate1214.observe(releasing);
        if (gate1214.accept()) return;
        releasing = true;
        try {
            var decision669 = BloodGate.FireComet_release_decision1.observe(BloodRules.blazejet_comet(getRunningTicks(), charge, ready, true, false) < 0);
            if (decision669.probe == 2) decision669 = decision669.observe(CastChecks.maintain(this, true));
            if (decision669.probe == 3) decision669 = decision669.observe(focus());
            if (decision669.probe == 4) decision669 = decision669.observe(pay());
            if (decision669.accept()) {
                remove();
                return;
            }
            launched = true;
            ready = true;
            render();
        } finally {
            releasing = false;
        }
    }

    private void render() {
        boolean wasReady = ready;
        int points = BloodRules.blazejet_focus(getRunningTicks(), charge, wasReady, pose);
        float size = (float) pose[0];
        double yaw = Math.atan2(-direction.getX(), direction.getZ());
        var decision670 = BloodGate.FireComet_render_decision1.observe(displayMotion.due());
        if (decision670.probe == 2) decision670 = decision670.observe(core == null);
        boolean sample = decision670.accept();
        var rotation = sample ? new Quaternionf().rotateY((float) -yaw) : null;
        var decision671 = BloodGate.FireComet_render_decision2.observe(sample);
        if (decision671.probe == 2) decision671 = decision671.observe(displayMotion.pose(0, core, at, size, size, size, rotation));
        boolean draw = decision671.accept();
        if (core == null) {
            core = MovingBlock.spawn(this, at, getFireType().createBlockData(), size);
            if (core == null) {
                remove();
                return;
            }
            core.setBrightness(new Display.Brightness(15, 15));
        } else if (!MovingBlock.move(this, core, at, draw)) {
            remove();
            return;
        }
        if (draw) MovingBlock.pose(core, size, size, size, rotation);
        // Two counter-tilted hoops. Each starts as a single spark and fills out when ready.
        if (ready != wasReady) points = BloodRules.blazejet_focus(getRunningTicks(), charge, ready, pose);
        for (int i = 0; i < points; i++) {
            double angle = pose[1] + i * Math.PI / 4;
            trig[i*2] = Math.cos(angle);
            trig[i*2+1] = Math.sin(angle);
        }
        int end = BloodRules.blazejet_hoops(points, Math.cos(.7 * Math.PI), Math.sin(.7 * Math.PI),
                Math.cos(Math.PI / 2 - yaw), Math.sin(Math.PI / 2 - yaw), trig, offsets);
        for (int i = 0; i < end; i += 3) {
            Location spark = at.clone().add(offsets[i], offsets[i+1], offsets[i+2]);
            if (!open(spark)) continue;
            playFirebendingParticles(spark, 1, 0, 0, 0);
            spark.getWorld().spawnParticle(Particle.LARGE_SMOKE, spark, 1, 0, 0, 0, .02);
        }
        emitFirebendingLight(at);
    }

    @Override public void progress() {
        var gate1215 = BloodGate.FireComet_progress_gate1.observe(CastChecks.maintain(this, !launched));
        if (gate1215.probe == 2) gate1215 = gate1215.observe(permitted(at));
        if (gate1215.accept()) {
            remove();
            return;
        }
        if (!launched) {
            boolean held = player.isSneaking();
            int stage = BloodRules.blazejet_comet(getRunningTicks(), charge, ready, false, held);
            var gate1216 = BloodGate.FireComet_progress_gate2.observe(stage < 0);
            if (gate1216.probe == 2) gate1216 = gate1216.observe(focus());
            if (gate1216.accept()) {
                remove();
                return;
            }
            var gate1217 = BloodGate.FireComet_progress_gate3.observe(ready);
            if (gate1217.probe == 2) gate1217 = gate1217.observe(stage == 1);
            if (gate1217.accept()) {
                ready = true;
                at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2, .8f);
            }
            render();
            return;
        }

        int samples = BloodRules.finalchiread_sweep(speed, range, travelled, direction.getX(), direction.getY(),
                direction.getZ(), sweepPlan);
        double distance = sweepPlan[0], contact = sweepPlan[5];
        Vector stride = new Vector(sweepPlan[2], sweepPlan[3], sweepPlan[4]);
        for (int i = 0; i < samples; i++) {
            Location next = at.clone().add(stride);
            Step result = step(at, next, ElementalPart.FIRE_SHOT);
            if (result != Step.OPEN) {
                if (result == Step.SOLID) blast(next.getBlock());
                else remove();
                return;
            }
            Location previous = at;
            at = next;
            for (var entity : ProjectileContact.between(this, previous, next, contact)) {
                if (entity instanceof LivingEntity target && reachable(at, target)) {
                    blast(at.getBlock());
                    return;
                }
            }
        }
        int signal = BloodRules.finalchiread_fuse(getRunningTicks(), travelled, distance, range, radius, fusePlan);
        travelled = fusePlan[1];
        var gate1218 = BloodGate.FireComet_progress_gate4.observe(signal < 0);
        if (gate1218.probe == 2) gate1218 = gate1218.observe(nearEnemy());
        if (gate1218.accept()) {
            blast(at.getBlock());
            return;
        }
        if (signal == 1) playFirebendingSound(at);
        render();
    }

    /** The proximity fuse is distinct from direct contact with the 1.6-block core. */
    private boolean nearEnemy() {
        double fuse = fusePlan[0];
        for (var entity : at.getWorld().getNearbyEntities(at, fuse, fuse, fuse))
            {
                if (entity instanceof LivingEntity target) {
                    var liveBranch434 = BloodGate.FireComet_nearEnemy_branch1.observe(ProjectileContact.overlapsSphere(at, fuse, target.getBoundingBox()));
                    if (liveBranch434.probe == 2) liveBranch434 = liveBranch434.observe(reachable(at, target));
                    if (liveBranch434.accept()) return true;
                }
            }
        return false;
    }

    private void blast(Block impact) {
        var gate1219 = BloodGate.FireComet_blast_gate1.observe(CastChecks.active(this));
        if (gate1219.probe == 2) gate1219 = gate1219.observe(permitted(at));
        if (gate1219.accept()) {
            remove();
            return;
        }
        try {
            int particles = BloodRules.blazejet_blast(radius, impactPlan);
            playFirebendingParticles(at, particles, .5, .5, .5);
            at.getWorld().spawnParticle(Particle.FIREWORK, at, particles, .5, .5, .5, .5);
            at.getWorld().playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 5, 1);
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 5, .8f);
            // Resolve sight lines before opening a crater. Cover still shields the far side.
            int checked = 0;
            for (var entity : at.getWorld().getNearbyEntities(at, radius, radius, radius, LivingEntity.class::isInstance)) {
                var liveBranch435 = BloodGate.FireComet_blast_branch1.observe(++checked > impactPlan[2]);
                if (liveBranch435.probe == 2) liveBranch435 = liveBranch435.observe(isRemoved());
                if (liveBranch435.accept()) break;
                if (entity instanceof LivingEntity target) {
                    var liveBranch436 = BloodGate.FireComet_blast_branch2.observe(ProjectileContact.overlapsSphere(at, radius, target.getBoundingBox()));
                    if (liveBranch436.probe == 2) liveBranch436 = liveBranch436.observe(reachable(at, target));
                    if (liveBranch436.accept())
                    DamageHandler.damageEntityConfirmed(target, number("damage", BloodTuning.Rule_FireComet_number_damage_Default, BloodTuning.Rule_FireComet_number_damage_Min, BloodTuning.Rule_FireComet_number_damage_Max), this);
                }
            }
            if (!CastChecks.active(this)) return;
            var debris = new ExplosionDebris(this, at,
                    getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
            if (Wilds.flag(this, "terrain-enabled", BloodTuning.Wilds_FireComet_TerrainEnabled)) excavate(impact, debris);
            var effectGate213 = BloodGate.FireComet_blast_effect1.observe(CastChecks.active(this));
            if (effectGate213.probe == 2) effectGate213 = effectGate213.observe(CastChecks.permitted(this, at));
            if (effectGate213.accept()) debris.emit();
        } finally {
            remove();
        }
    }

    private boolean editable(Block cell) {
        var material = cell.getType();
        var decision672 = BloodGate.FireComet_editable_decision1.observe(material.isSolid());
        if (decision672.probe == 2) decision672 = decision672.observe(cell.isPassable());
        if (decision672.probe == 3) decision672 = decision672.observe(material.hasGravity());
        if (decision672.probe == 4) decision672 = decision672.observe(material.getHardness() >= 0);
        if (decision672.probe == 5) decision672 = decision672.observe(Float.isFinite(material.getBlastResistance()));
        if (decision672.probe == 6) decision672 = decision672.observe(material.getBlastResistance() >= 0);
        if (decision672.probe == 7) decision672 = decision672.observe(wet(cell));
        if (decision672.probe == 8) decision672 = decision672.observe(isIce(cell));
        if (decision672.probe == 9) decision672 = decision672.observe(TempBlock.isTempBlock(cell));
        if (decision672.probe == 10) decision672 = decision672.observe(TempBlock.hasRecoveryRecord(cell));
        if (decision672.probe == 11) decision672 = decision672.observe(cell.getState() instanceof TileState);
        if (decision672.probe == 12) decision672 = decision672.observe(cell.getBlockData() instanceof Bisected);
        if (decision672.probe == 13) decision672 = decision672.observe(cell.getBlockData() instanceof Bed);
        return decision672.accept();
    }

    private void excavate(Block impact, ExplosionDebris debris) {
        int n = impactPlan[0];
        List<Block> cells = new ArrayList<>();
        int[] offsets = new int[impactPlan[1]];
        int count = BloodRules.fire_open_sphere(n, offsets);
        for (int i = 0; i < count; i += 3) {
            Location point = impact.getLocation().add(offsets[i] + .5, offsets[i + 1] + .5, offsets[i + 2] + .5);
            var effectGate214 = BloodGate.FireComet_excavate_effect1.observe(BlockSource.loaded(point));
            if (effectGate214.probe == 2) effectGate214 = effectGate214.observe(editable(point.getBlock()));
            if (effectGate214.accept()) cells.add(point.getBlock());
        }
        double[] centers = new double[3 * cells.size()];
        int[] order = new int[128];
        int cursor = 0;
        for (Block block : cells) {
            centers[cursor++] = block.getX() + .5;
            centers[cursor++] = block.getY() + .5;
            centers[cursor++] = block.getZ() + .5;
        }
        int limit = BloodRules.embers_crater(at.getX(), at.getY(), at.getZ(), centers, order);
        long duration = BloodRules.blazejet_crater(Wilds.ticks(this, "terrain-duration", BloodTuning.Wilds_FireComet_TerrainDuration));
        for (int rank = 0; rank < limit; rank++) {
            Block cell = cells.get(order[rank]);
            if (!CastChecks.active(this)) break;
            Location center = cell.getLocation().add(.5, .5, .5);
            var gate1220 = BloodGate.FireComet_excavate_gate1.observe(permitted(center));
            if (gate1220.probe == 2) gate1220 = gate1220.observe(editable(cell));
            if (gate1220.accept()) continue;
            var before = cell.getBlockData();
            var event = new BlockBreakEvent(cell, player);
            event.setDropItems(false);
            event.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(event);
            var gate1221 = BloodGate.FireComet_excavate_gate2.observe(event.isCancelled());
            if (gate1221.probe == 2) gate1221 = gate1221.observe(CastChecks.active(this));
            if (gate1221.probe == 3) gate1221 = gate1221.observe(permitted(center));
            if (gate1221.probe == 4) gate1221 = gate1221.observe(before.equals(cell.getBlockData()));
            if (gate1221.probe == 5) gate1221 = gate1221.observe(editable(cell));
            if (gate1221.accept()) continue;
            new TempBlock(cell, Material.AIR.createBlockData(), duration, this).setCanSuffocate(false);
            debris.changed(cell, before);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        if (core != null) {
            core.remove();
            core = null;
        }
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "FireComet"; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FireComet.isSneakAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.FireComet.isExplosiveAbility; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.FireComet.getCooldown); }
    @Override public boolean isCollidable() { return launched; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.FireComet.getCollisionRadius; }
    @Override public List<Location> getLocations() { return launched ? List.of(at.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return launched ? ElementalPart.FIRE_SHOT : ElementalPart.NONE; }
}
