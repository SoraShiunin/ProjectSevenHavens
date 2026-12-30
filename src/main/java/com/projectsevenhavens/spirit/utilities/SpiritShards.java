package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A fixed set of lit fragments owned by one cast. No independent tasks or world blocks. */
public final class SpiritShards {
    private final SpiritDisplayParts pieces;
    private final SpiritPalette palette;
    private final int count;

    public SpiritShards(int count) {
        this(count, SpiritPalette.LIGHT);
    }

    public SpiritShards(int count, SpiritPalette palette) {
        this.count = count;
        this.palette = palette;
        pieces = new SpiritDisplayParts(count);
    }

    /** The caller checks permission at the center. Rotate around world Y, then local Z. */
    public void place(int index, Location center, Material material, float width, float height, float depth,
                      double yawRadians, double tiltRadians) {
        Location anchor = center.clone();
        anchor.setYaw(0);
        anchor.setPitch(0);
        if (!pieces.due(index)) return;
        var rotation = new Quaternionf().rotationY((float) yawRadians).rotateZ((float) tiltRadians);
        if (!pieces.pose(index, anchor, material, width, height, depth, rotation)) return;
        var display = pieces.place(index, anchor, material);
        if (display == null) return;
        if (display.getBlock().getMaterial() != material) display.setBlock(material.createBlockData());
        display.setInvulnerable(true);
        display.setGravity(false);
        display.setBrightness(palette.brightness);
        if (display.getTeleportDuration() == 0) DisplayMotion.smooth(display);
        var offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -depth / 2));
        DisplayMotion.transform(display, new Transformation(offset, rotation, new Vector3f(width, height, depth), new Quaternionf()));
    }

    /** Counter-rotating light and dark facets converge, then pulse in a steady ready ring. */
    public void beamCharge(SpiritAbility cast, long duration) {
        long age = cast.getRunningTicks();
        double pulse = age >= duration ? Math.sin((age - duration) * .3) : 0;
        double[] frame = new double[6];
        if (!BloodRules.soul_beam(age, duration, palette == SpiritPalette.DARK, pulse, frame)) return;
        double radius = frame[0], turn = frame[1];
        Location center = cast.getPlayer().getLocation().add(0, frame[2], 0);
        var world = center.getWorld();
        for (int i = 0; i < count && !cast.isRemoved(); i++) {
            double angle = turn + i * Math.TAU / count;
            double lift = i % 2 == 0 ? frame[3] : -frame[3];
            Location at = center.clone().add(radius * Math.cos(angle), lift, radius * Math.sin(angle));
            var gate2168 = BloodGate.SpiritShards_beamCharge_gate1.observe(at.getBlockY() < world.getMinHeight());
            if (gate2168.probe == 2) gate2168 = gate2168.observe(at.getBlockY() >= world.getMaxHeight());
            if (gate2168.probe == 3) gate2168 = gate2168.observe(!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
            if (gate2168.probe == 4) gate2168 = gate2168.observe(world.getWorldBorder().isInside(at));
            if (gate2168.probe == 5) gate2168 = gate2168.observe(GeneralMethods.isRegionProtectedFromBuild(cast, at));
            if (gate2168.accept()) {
                hide(i);
                continue;
            }
            float length = (float) frame[4];
            place(i, at, palette.segment(i), .085F, length, .085F, -angle, frame[5]);
        }
    }

    public void hide(int index) { pieces.hide(index); }
    public void clear() { pieces.clear(); }
    public void close() { pieces.close(); }
}
