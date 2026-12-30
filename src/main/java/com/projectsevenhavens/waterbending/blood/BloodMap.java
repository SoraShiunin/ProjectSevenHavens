package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.airbending.AirMovementRoute;

/** Private glowing silhouettes. No glowing flag, potion or team is ever set on a sensed body. */
final class BloodMap {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static int active;
    private static final Color CRIMSON = Color.fromRGB(0xe6254e);
    private record Marker(BlockDisplay display, DisplayMotion motion) {}
    private final Map<LivingEntity, Marker> markers = new HashMap<>();

    int size() { return markers.size(); }

    void clear() {
        for (LivingEntity body : List.copyOf(markers.keySet())) hide(body);
    }

    private void hide(LivingEntity body) {
        Marker marker = markers.remove(body);
        if (marker == null) return;
        active--;
        marker.display().remove();
    }

    void scan(BloodControl cast, double range) {
        var viewer = cast.getPlayer();
        Location origin = viewer.getLocation();
        Set<LivingEntity> seen = new HashSet<>();
        int[] limits = new int[2];
        double rangeSquared = BloodRules.plasma_scan(range, limits);
        for (var entity : viewer.getNearbyEntities(range, range, range)) {
            var gate2675 = BloodGate.BloodMap_scan_gate1.observe(seen.size() >= limits[0]);
            if (gate2675.probe == 2) gate2675 = gate2675.observe(cast.mapping());
            if (gate2675.accept()) break;
            if (!(entity instanceof LivingEntity body)) continue;
            var liveBranch699 = BloodGate.BloodMap_scan_branch1.observe(body.getWorld() != origin.getWorld());
            if (liveBranch699.probe == 2) liveBranch699 = liveBranch699.observe(body.getLocation().distanceSquared(origin) > rangeSquared);
            if (liveBranch699.probe == 3) liveBranch699 = liveBranch699.observe(viewer.canSee(body));
            if (liveBranch699.probe == 4) liveBranch699 = liveBranch699.observe(cast.sense(body));
            if (liveBranch699.accept()) continue;
            Location at = BloodTargets.center(body);
            // Sensing can outline around cover, but cannot cross a protected or unloaded area.
            if (!AirMovementRoute.permitted(cast, origin, at.toVector().subtract(origin.toVector()))) continue;
            seen.add(body);
            Marker marker = markers.get(body);
            if (marker != null && !marker.display().isValid()) hide(body);
            var gate2676 = BloodGate.BloodMap_scan_gate2.observe(markers.containsKey(body));
            if (gate2676.probe == 2) gate2676 = gate2676.observe(active >= limits[1]);
            if (gate2676.probe == 3) gate2676 = gate2676.observe(cast.mapping());
            if (gate2676.accept()) continue;
            at.setYaw(0);
            at.setPitch(0);
            BlockDisplay outline = DisplaySpawn.block(at, display -> {
                display.setVisibleByDefault(false);
                display.setPersistent(false);
                display.setGravity(false);
                display.setInvulnerable(true);
                display.setBlock(Material.RED_STAINED_GLASS.createBlockData());
                display.setGlowing(true);
                display.setGlowColorOverride(CRIMSON);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setTeleportDuration(DisplayMotion.TICKS);
                display.setShadowRadius(0);
                double[] shape = new double[4];
                if (!BloodRules.pulse_outline(body.getWidth(), body.getHeight(), shape))
                    throw new IllegalStateException("Incomplete sensed body shape");
                var corner = new Vector3f((float) shape[2], (float) shape[3], (float) shape[2]);
                var extent = new Vector3f((float) shape[0], (float) shape[1], (float) shape[0]);
                display.setTransformation(new Transformation(corner, new Quaternionf(), extent, new Quaternionf()));
            });
            var gate2677 = BloodGate.BloodMap_scan_gate3.observe(outline.isValid());
            if (gate2677.probe == 2) gate2677 = gate2677.observe(cast.mapping());
            if (gate2677.probe == 3) gate2677 = gate2677.observe(viewer.canSee(body));
            if (gate2677.probe == 4) gate2677 = gate2677.observe(cast.sense(body));
            if (gate2677.accept()) {
                outline.remove();
                continue;
            }
            markers.put(body, new Marker(outline, new DisplayMotion()));
            active++;
            viewer.showEntity(ProjectSevenHavens.plugin, outline);
        }
        for (var body : List.copyOf(markers.keySet())) if (!seen.contains(body)) hide(body);
    }

    void track(BloodControl cast, double range) {
        var viewer = cast.getPlayer();
        for (var body : List.copyOf(markers.keySet())) {
            var tracked = markers.get(body);
            if (tracked == null) continue;
            var marker = tracked.display();
            var decision1276 = BloodGate.BloodMap_track_decision1.observe(marker.isValid());
            if (decision1276.probe == 2) decision1276 = decision1276.observe(cast.mapping());
            if (decision1276.probe == 3) decision1276 = decision1276.observe(viewer.canSee(body));
            if (decision1276.probe == 4) decision1276 = decision1276.observe(cast.sense(body));
            Location origin = viewer.getLocation();
            boolean visible = decision1276.accept() && body.getWorld() == origin.getWorld();
            if (BloodRules.plasma_marker(visible, range, visible
                    ? body.getLocation().distanceSquared(origin) : 0, false) < 0) {
                hide(body);
                continue;
            }
            if (!displayMotion.due()) continue;
            Location at = BloodTargets.center(body);
            // Either endpoint can move behind a protected boundary between full scans.
            if (!AirMovementRoute.permitted(cast, origin, at.toVector().subtract(origin.toVector()))
                    || !cast.mapping() || markers.get(body) != tracked) {
                if (markers.get(body) == tracked) hide(body);
                continue;
            }
            at.setYaw(0);
            at.setPitch(0);
            if (!tracked.motion().position(0, marker, at)) continue;
            var decision1277 = BloodGate.BloodMap_track_decision2.observe(marker.teleport(at));
            if (decision1277.probe == 2) decision1277 = decision1277.observe(marker.isValid());
            if (decision1277.probe == 3) decision1277 = decision1277.observe(marker.getWorld() == at.getWorld());
            boolean moved = decision1277.accept();
            if (BloodRules.plasma_marker(moved, range, moved ? marker.getLocation().distanceSquared(at) : 0, true) < 0)
                hide(body);
        }
    }
}
