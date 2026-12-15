package com.projectsevenhavens.waterbending.blood;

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
        for (var entity : viewer.getNearbyEntities(range, range, range)) {
            if (seen.size() >= 128 || !cast.mapping()) break;
            if (!(entity instanceof LivingEntity body) || body.getWorld() != origin.getWorld()
                    || body.getLocation().distanceSquared(origin) > range * range
                    || !viewer.canSee(body) || !cast.sense(body)) continue;
            Location at = BloodTargets.center(body);
            // Sensing can outline around cover, but cannot cross a protected or unloaded area.
            if (!AirMovementRoute.permitted(cast, origin, at.toVector().subtract(origin.toVector()))) continue;
            seen.add(body);
            Marker marker = markers.get(body);
            if (marker != null && !marker.display().isValid()) hide(body);
            if (markers.containsKey(body) || active >= 256 || !cast.mapping()) continue;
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
                float width = (float) Math.clamp(body.getWidth() * .75, .12, 2.5);
                float height = (float) Math.clamp(body.getHeight() * .8, .15, 4);
                display.setTransformation(new Transformation(new Vector3f(-width / 2, -height / 2, -width / 2),
                        new Quaternionf(), new Vector3f(width, height, width), new Quaternionf()));
            });
            if (!outline.isValid() || !cast.mapping() || !viewer.canSee(body) || !cast.sense(body)) {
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
            if (!marker.isValid() || !cast.mapping() || !viewer.canSee(body) || !cast.sense(body)
                    || body.getLocation().distanceSquared(viewer.getLocation()) > range * range) {
                hide(body);
                continue;
            }
            if (!displayMotion.due()) continue;
            Location at = BloodTargets.center(body);
            at.setYaw(0);
            at.setPitch(0);
            if (!tracked.motion().position(0, marker, at)) continue;
            if (!marker.teleport(at) || !marker.isValid() || marker.getWorld() != at.getWorld()
                    || marker.getLocation().distanceSquared(at) > .01) hide(body);
        }
    }
}
