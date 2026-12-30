package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.util.FootRestraint;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/** A single short ankle hold. Every shard belongs to the restraint, including during spawn callbacks. */
final class FrostCuff implements AutoCloseable {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final LivingEntity target;
    private final long until;
    private final double maxStepSquared, redrawSquared;
    private final List<BlockDisplay> shards = new ArrayList<>(6);
    private final FootRestraint hold;
    private Location origin;
    private boolean closed;

    FrostCuff(IceAbility owner, LivingEntity target, long until) {
        this(owner, target, until, 0, new double[6]);
    }

    FrostCuff(IceAbility owner, LivingEntity target, long tick, int duration, double[] effect) {
        this.target = target;
        this.until = BloodRules.finalchilling_cuff(tick, duration, effect);
        this.maxStepSquared = effect[4];
        this.redrawSquared = effect[5];
        this.origin = feet();
        this.hold = FootRestraint.apply(target, owner, this::clear);
    }

    private Location feet() {
        Location location = target.getLocation();
        location.setYaw(0);
        location.setPitch(0);
        return location;
    }

    void show() {
        var liveBranch720 = BloodGate.FrostCuff_show_branch1.observe(hold == null);
        if (liveBranch720.probe == 2) liveBranch720 = liveBranch720.observe(closed);
        if (liveBranch720.accept()) return;
        double[] ring = new double[12];
        float radius = (float) BloodRules.freeze_shards(target.getWidth(), Math.PI, ring);
        for (int i = 0; i < 6; i++) {
            float angle = (float) ring[2 * i];
            float height = (float) ring[2 * i + 1];
            BlockDisplay shard = DisplaySpawn.block(origin, display -> {
                display.setPersistent(false);
                display.setTeleportDuration(DisplayMotion.TICKS);
                display.setGravity(false);
                display.setBrightness(new Display.Brightness(12, 15));
                display.setBlock((height > .4f ? Material.PACKED_ICE : Material.ICE).createBlockData());
                var matrix = new org.joml.Matrix4f().rotateY(angle).translate(0, .02f, radius)
                        .rotateX(.16f).scale(radius * 1.08f, height, .16f).translate(-.5f, 0, -.5f);
                display.setTransformationMatrix(matrix);
            });
            var gate2782 = BloodGate.FrostCuff_show_gate1.observe(closed);
            if (gate2782.probe == 2) gate2782 = gate2782.observe(shard.isValid());
            if (gate2782.accept()) {
                shard.remove();
                close();
                return;
            }
            shards.add(shard);
        }
    }

    boolean progress(long tick) {
        var gate2783 = BloodGate.FrostCuff_progress_gate1.observe(hold == null);
        if (gate2783.probe == 2) gate2783 = gate2783.observe(closed);
        if (gate2783.probe == 3) gate2783 = gate2783.observe(tick >= until);
        if (gate2783.probe == 4) gate2783 = gate2783.observe(hold.progress());
        if (gate2783.accept()) return false;
        Location next = feet();
        var gate2784 = BloodGate.FrostCuff_progress_gate2.observe(next.getWorld() != origin.getWorld());
        if (gate2784.probe == 2) gate2784 = gate2784.observe(next.distanceSquared(origin) > maxStepSquared);
        if (gate2784.accept()) return false;
        boolean draw = displayMotion.due();
        var pieces = List.copyOf(shards);
        for (int i = 0; i < pieces.size(); i++) {
            var shard = pieces.get(i);
            var gate2785 = BloodGate.FrostCuff_progress_gate3.observe(closed);
            if (gate2785.probe == 2) gate2785 = gate2785.observe(shard.isValid());
            if (gate2785.probe == 3) gate2785 = gate2785.observe(draw);
            if (gate2785.probe == 4) gate2785 = gate2785.observe(displayMotion.position(i, shard, next));
            if (gate2785.probe == 5) {
                Location at = shard.getLocation();
                if (at.getWorld() != next.getWorld()) return false;
                gate2785 = gate2785.observe(at.distanceSquared(next) > redrawSquared);
            }
            if (gate2785.probe == 6) gate2785 = gate2785.observe(shard.teleport(next));
            if (gate2785.accept()) return false;
        }
        origin = next;
        return !closed;
    }

    private void clear() {
        closed = true;
        shards.forEach(BlockDisplay::remove);
        shards.clear();
    }

    @Override public void close() {
        if (hold != null) hold.close();
    }
}
