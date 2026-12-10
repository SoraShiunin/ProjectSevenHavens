package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.util.DamageHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.projectsevenhavens.GeneralMethods;

public final class SpiritBeam {
    private static final Set<SpiritBeam> active = new HashSet<>();
    private final SpiritAbility ability;
    private final boolean dark;
    private final List<BlockDisplay> layers = new ArrayList<>();
    private final Map<UUID, Integer> hits = new HashMap<>();
    private Location start, end;
    private int age;

    public SpiritBeam(SpiritAbility ability, boolean dark) {
        this.ability = ability;
        this.dark = dark;
    }

    public void advance(double range, double damage, double width) {
        var player = ability.getPlayer();
        Location eye = player.getEyeLocation();
        Vector aim = eye.getDirection();
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        double reach = Math.clamp(range, 0, 64) * Math.min(1, ++age / 4.0);
        for (double d = .25; d <= reach; d += .25) {
            Location next = start.clone().add(aim.clone().multiply(d));
            if (!visible(end, next, .08) || blocked(next)) break;
            end = next;
        }
        active.add(this);
        for (SpiritBeam other : List.copyOf(active)) {
            var otherPlayer = other.ability.getPlayer();
            if (dark == other.dark || other.start == null || other.end == null
                    || !start.getWorld().equals(other.start.getWorld())
                    || !otherPlayer.isOnline() || otherPlayer.isDead() || !otherPlayer.isSneaking()
                    || !otherPlayer.getWorld().equals(start.getWorld())
                    || end.distanceSquared(start) < 1e-8 || other.end.distanceSquared(other.start) < 1e-8) continue;
            var a = new Vector3f();
            var b = new Vector3f();
            float separationSquared = org.joml.Intersectionf.findClosestPointsLineSegments(
                    0, 0, 0, (float)(end.getX()-start.getX()), (float)(end.getY()-start.getY()), (float)(end.getZ()-start.getZ()),
                    (float)(other.start.getX()-start.getX()), (float)(other.start.getY()-start.getY()), (float)(other.start.getZ()-start.getZ()),
                    (float)(other.end.getX()-start.getX()), (float)(other.end.getY()-start.getY()), (float)(other.end.getZ()-start.getZ()), a, b);
            if (separationSquared > .55 * .55) continue;
            Location impact = start.clone().add((a.x+b.x)/2, (a.y+b.y)/2, (a.z+b.z)/2);
            if (GeneralMethods.isRegionProtectedFromBuild(ability, impact) || GeneralMethods.isRegionProtectedFromBuild(other.ability, impact)) continue;
            impact.getWorld().spawnParticle(Particle.FLASH, impact, 1, org.bukkit.Color.WHITE);
            impact.getWorld().spawnParticle(Particle.END_ROD, impact, 20, .5, .5, .5, 0);
            for (SpiritBeam beam : List.of(this, other)) {
                com.projectsevenhavens.BendingPlayer.getBendingPlayer(beam.ability.getPlayer()).addCooldown(beam.ability);
                beam.ability.remove();
            }
            return;
        }
        double length = start.distance(end);
        render(length, aim, Math.clamp(width, .15, 3));
        if (length == 0) return;
        var bounds = org.bukkit.util.BoundingBox.of(start, end).expand(.8);
        for (var entity : start.getWorld().getNearbyEntities(bounds)) {
            if (!(entity instanceof org.bukkit.entity.LivingEntity living)
                    || living instanceof org.bukkit.entity.ArmorStand || hits.getOrDefault(living.getUniqueId(), -10) + 10 > age
                    || !com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, living, ability)) continue;
            var box = living.getBoundingBox().expand(.8);
            if (!box.contains(start.toVector()) && box.rayTrace(start.toVector(), aim, length) == null) continue;
            Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
            if (!visible(start, center, .05) || blocked(center)) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(living, damage, ability);
            if (living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            hits.put(living.getUniqueId(), age);
            if (dark) for (var effect : living.getActivePotionEffects()) living.removePotionEffect(effect.getType());
        }
    }

    private boolean visible(Location from, Location to, double width) {
        return from.getWorld().equals(to.getWorld())
                && !GeneralMethods.isRegionProtectedFromBuild(ability, to)
                && AirMovementRoute.clear(ability, from, to.toVector().subtract(from.toVector()), width);
    }

    private boolean blocked(Location point) {
        return AirShield.blocksAttack(ability, point) || FireShield.isWithinShield(point, ability.getPlayer());
    }

    private void render(double length, Vector direction, double width) {
        Material[] palette = dark ? new Material[]{Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.OBSIDIAN}
                : new Material[]{Material.LIGHT_BLUE_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Material.WHITE_CONCRETE};
        for (int i = 0; i < 3; i++) {
            if (layers.size() <= i) {
                BlockDisplay layer = start.getWorld().spawn(start, BlockDisplay.class);
                layer.setBlock(palette[i].createBlockData());
                layer.setPersistent(false);
                layers.add(layer);
            }
            BlockDisplay layer = layers.get(i);
            Location anchor = start.clone();
            anchor.setYaw(0);
            anchor.setPitch(0);
            layer.teleport(anchor);
            float w = (float)(width * (i == 0 ? 1 : i == 1 ? .68 : .23) * (1 + .035 * Math.sin(age * .3)));
            Quaternionf rotation = new Quaternionf().rotationTo(new Vector3f(0,0,1), new Vector3f((float) direction.getX(), (float) direction.getY(), (float) direction.getZ()))
                    .rotateZ((float)(age * .035 + (i == 1 ? Math.PI / 4 : 0)));
            layer.setTransformation(new Transformation(rotation.transform(new Vector3f(-w/2,-w/2,0)), rotation,
                    new Vector3f(w,w,(float)length), new Quaternionf()));
        }
    }

    public Location getLocation() {
        return end == null ? ability.getPlayer().getLocation() : end.clone();
    }

    public void close() {
        active.remove(this);
        layers.forEach(BlockDisplay::remove);
        layers.clear();
        hits.clear();
    }
}