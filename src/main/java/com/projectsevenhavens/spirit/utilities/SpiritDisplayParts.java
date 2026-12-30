package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/** Independent pieces of a ring or burst keep their original indices across gaps. */
public final class SpiritDisplayParts {
    private final DisplayMotion motion = new DisplayMotion();
    private final BlockDisplay[] parts;
    private final Location position = new Location(null, 0, 0, 0);
    private boolean closed;

    public SpiritDisplayParts(int count) {
        parts = new BlockDisplay[count];
    }

    /** Always create missing pieces immediately, even between motion samples. */
    public boolean due(int index) {
        boolean sample = motion.due();
        var decision1010 = BloodGate.SpiritDisplayParts_due_decision1.observe(sample);
        if (decision1010.probe == 2) decision1010 = decision1010.observe(closed);
        if (decision1010.probe == 3) decision1010 = decision1010.observe(parts[index] != null);
        if (decision1010.probe == 4) decision1010 = decision1010.observe(parts[index].isValid());
        boolean valid = decision1010.accept();
        return BloodRules.wear_publish(sample, closed, valid, false);
    }

    public void launched() { motion.launched(); }

    /** Measure pieces separately, so a moving satellite never slows down with a still center. */
    public boolean pose(int index, Location at, Material material,
                        float width, float height, float depth, Quaternionfc rotation) {
        BlockDisplay part = parts[index];
        var decision1011 = BloodGate.SpiritDisplayParts_pose_decision1.observe(closed);
        if (decision1011.probe == 2) decision1011 = decision1011.observe(part != null);
        if (decision1011.probe == 3) decision1011 = decision1011.observe(part.isValid());
        boolean valid = decision1011.accept();
        var decision1012 = BloodGate.SpiritDisplayParts_pose_decision2.observe(BloodRules.wear_publish(false, closed, valid, valid && part.getBlock().getMaterial() != material));
        if (decision1012.probe == 2) decision1012 = decision1012.observe(motion.pose(index, part, at, width, height, depth, rotation));
        return decision1012.accept();
    }

    /** Projectile pieces may share an anchor but orbit at different radii. */
    public boolean offsetPose(int index, Location at, Vector3fc offset, Material material,
                              float width, float height, float depth, Quaternionfc rotation) {
        return pose(index, at.clone().add(offset.x(), offset.y(), offset.z()), material, width, height, depth, rotation);
    }

    /** The caller checks permission for this particular point before placing it. */
    public BlockDisplay place(int index, Location at, Material material) {
        if (closed) return null;
        var effectGate406 = BloodGate.SpiritDisplayParts_place_effect1.observe(parts[index] != null);
        if (effectGate406.probe == 2) effectGate406 = effectGate406.observe(parts[index].isValid());
        if (effectGate406.accept()) hide(index);
        if (closed) return null;
        BlockDisplay part = parts[index];
        if (part == null) {
            part = DisplaySpawn.block(at, display -> {
                display.setPersistent(false);
                display.setBlock(material.createBlockData());
            });
            var decision1013 = BloodGate.SpiritDisplayParts_place_decision1.observe(closed);
            if (decision1013.probe == 2) decision1013 = decision1013.observe(parts[index] == null);
            boolean vacant = decision1013.accept();
            if (BloodRules.wear_display(true, true, closed, vacant, vacant && part.isValid(), true, 0) == 0) {
                part.remove();
                return null;
            }
            parts[index] = part;
        }
        // A teleport hook can veto or redirect just this piece, or cancel the whole cast.
        boolean moved = part.teleport(at);
        boolean owned = parts[index] == part;
        var decision1014 = BloodGate.SpiritDisplayParts_place_decision2.observe(moved);
        if (decision1014.probe == 2) decision1014 = decision1014.observe(closed);
        if (decision1014.probe == 3) decision1014 = decision1014.observe(owned);
        if (decision1014.probe == 4) decision1014 = decision1014.observe(part.isValid());
        boolean valid = decision1014.accept();
        var decision1015 = BloodGate.SpiritDisplayParts_place_decision3.observe(valid);
        if (decision1015.probe == 2) decision1015 = decision1015.observe(part.getWorld() == at.getWorld());
        boolean sameWorld = decision1015.accept();
        double distance = sameWorld ? part.getLocation(position).distanceSquared(at) : 0;
        int action = BloodRules.wear_display(false, moved, closed, owned, valid, sameWorld, distance);
        if (action != 1) {
            var effectGate407 = BloodGate.SpiritDisplayParts_place_effect2.observe(action == 2);
            if (effectGate407.probe == 2) effectGate407 = effectGate407.observe(parts[index] == part);
            if (effectGate407.accept()) hide(index);
            return null;
        }
        return part;
    }

    public void hide(int index) {
        BlockDisplay part = parts[index];
        parts[index] = null;
        motion.forget(index);
        if (part != null) part.remove();
    }

    public boolean isEmpty() {
        for (BlockDisplay part : parts) if (part != null) return false;
        return true;
    }

    public void clear() {
        for (int i = 0; i < parts.length; i++) hide(i);
    }

    public void close() {
        closed = true;
        clear();
    }
}
