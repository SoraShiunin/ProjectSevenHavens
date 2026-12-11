package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.util.DamageHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.projectsevenhavens.GeneralMethods;

public final class SpiritBeam {
    private static final Set<SpiritBeam> pending = new LinkedHashSet<>();
    private final SpiritAbility ability;
    private final CastOrigin castOrigin;
    private final boolean dark;
    private final List<BlockDisplay> layers = new ArrayList<>();
    private final Map<UUID, Integer> hits = new HashMap<>();
    private Location start, end;
    private Vector aim;
    private double damage, width;
    private int age;

    /** The hotbar slot that began the held input, not whichever slot is currently selected. */
    public record CastOrigin(World world, int slot) {
        public static CastOrigin take(Player player) {
            return player == null ? null : new CastOrigin(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        public boolean owns(SpiritAbility cast, String abilityName) {
            final Player owner = cast.getPlayer();
            final var bending = cast.getBendingPlayer();
            return owner != null && bending != null && owner.getWorld() == world
                    && abilityName.equalsIgnoreCase(bending.getAbilities().get(slot));
        }
    }

    /** Light and dark preparations and their released beams share the same held-input lane. */
    public static boolean hasCast(Player player) {
        return CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightBeam.class)
                || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.dark.DarkBeam.class)
                || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightBeamCharge.class)
                || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge.class);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark) {
        this(ability, dark, null);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark, CastOrigin castOrigin) {
        this.ability = ability;
        this.dark = dark;
        this.castOrigin = castOrigin;
    }

    public boolean retainsOrigin() {
        return castOrigin == null || castOrigin.owns(ability, ability.getName());
    }

    public void advance(double range, double damage, double width) {
        var player = ability.getPlayer();
        Location eye = player.getEyeLocation();
        this.aim = eye.getDirection();
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        double reach = Math.clamp(range, 0, 64) * Math.min(1, ++age / 4.0);
        for (double d = .25; d <= reach; d += .25) {
            Location next = start.clone().add(aim.clone().multiply(d));
            if (!visible(end, next, .08) || blocked(next)) break;
            end = next;
        }
        this.damage = damage;
        this.width = Math.clamp(width, .15, 3);
        pending.add(this);
    }

    /** Resolve all current opposing volumes before any beam renders or damages a target. */
    public static void resolvePending() {
        if (pending.isEmpty()) return;
        final var frame = List.copyOf(pending);
        pending.clear();
        for (int i = 0; i < frame.size(); i++) {
            final SpiritBeam first = frame.get(i);
            try {
                if (!first.readyToResolve()) continue;
                for (int j = i + 1; j < frame.size(); j++) {
                    final SpiritBeam second = frame.get(j);
                    if (second.ready() && first.clash(second)) break;
                }
            } catch (RuntimeException failure) {
                first.fail(failure);
            }
        }
        for (SpiritBeam beam : frame) {
            try {
                if (beam.readyToResolve()) beam.displayAndHit();
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private boolean ready() {
        var player = ability.getPlayer();
        return aim != null && start != null && end != null && ability.isStarted() && !ability.isRemoved()
                && player != null && player.isOnline() && !player.isDead() && player.isSneaking()
                && player.getWorld().equals(start.getWorld());
    }

    private boolean readyToResolve() {
        var bending = ability.getBendingPlayer();
        if (ready() && retainsOrigin() && bending != null && (dark ? bending.canBendIgnoreBinds(ability)
                : bending.canBendIgnoreBindsCooldowns(ability))) return true;
        if (ability.isStarted() && !ability.isRemoved()) ability.remove();
        return false;
    }

    private boolean clash(SpiritBeam other) {
        if (dark == other.dark || !start.getWorld().equals(other.start.getWorld())
                || end.distanceSquared(start) < 1e-8 || other.end.distanceSquared(other.start) < 1e-8
                || !org.bukkit.util.BoundingBox.of(start, end).expand(.55)
                        .overlaps(org.bukkit.util.BoundingBox.of(other.start, other.end))) return false;
        var a = new Vector3f();
        var b = new Vector3f();
        float separationSquared = org.joml.Intersectionf.findClosestPointsLineSegments(
                0, 0, 0, (float)(end.getX()-start.getX()), (float)(end.getY()-start.getY()), (float)(end.getZ()-start.getZ()),
                (float)(other.start.getX()-start.getX()), (float)(other.start.getY()-start.getY()), (float)(other.start.getZ()-start.getZ()),
                (float)(other.end.getX()-start.getX()), (float)(other.end.getY()-start.getY()), (float)(other.end.getZ()-start.getZ()), a, b);
        if (separationSquared > .55 * .55 || !other.readyToResolve()) return false;
        Location impact = start.clone().add((a.x+b.x)/2, (a.y+b.y)/2, (a.z+b.z)/2);
        if (GeneralMethods.isRegionProtectedFromBuild(ability, impact)
                || GeneralMethods.isRegionProtectedFromBuild(other.ability, impact)) return false;
        impact.getWorld().spawnParticle(Particle.FLASH, impact, 1, org.bukkit.Color.WHITE);
        impact.getWorld().spawnParticle(Particle.END_ROD, impact, 20, .5, .5, .5, 0);
        // Retire both frames before invoking either ability's normal cleanup/cooldown.
        this.aim = null;
        other.aim = null;
        try {
            ability.remove();
        } finally {
            other.ability.remove();
        }
        return true;
    }

    private void fail(RuntimeException failure) {
        org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to resolve " + ability.getName(), failure);
        try {
            ability.remove();
        } catch (RuntimeException cleanup) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to remove " + ability.getName(), cleanup);
        } finally {
            close();
        }
    }

    private void displayAndHit() {
        var player = ability.getPlayer();
        double length = start.distance(end);
        render(length, aim, width);
        if (length == 0) return;
        hits.values().removeIf(hit -> hit + 10 <= age);
        var bounds = org.bukkit.util.BoundingBox.of(start, end).expand(.8);
        for (var entity : start.getWorld().getNearbyEntities(bounds)) {
            if (!ready()) return;
            if (!(entity instanceof org.bukkit.entity.LivingEntity living)
                    || living instanceof org.bukkit.entity.ArmorStand || hits.getOrDefault(living.getUniqueId(), -10) + 10 > age
                    || !com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, living, ability)) continue;
            var box = living.getBoundingBox().expand(.8);
            if (!box.contains(start.toVector()) && box.rayTrace(start.toVector(), aim, length) == null) continue;
            Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
            if (!visible(start, center, .05) || blocked(center)) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(living, damage, ability);
            if (!ready()) return;
            if (living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            hits.put(living.getUniqueId(), age);
            if (dark && !GeneralMethods.isRegionProtectedFromBuild(ability, living.getLocation())) {
                for (var effect : List.copyOf(living.getActivePotionEffects())) living.removePotionEffect(effect.getType());
            }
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
            if (!ready()) return;
            if (layers.size() <= i) {
                BlockDisplay layer = start.getWorld().spawn(start, BlockDisplay.class);
                if (!ready()) {
                    layer.remove();
                    return;
                }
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
        pending.remove(this);
        aim = null;
        final var displays = List.copyOf(layers);
        layers.clear();
        hits.clear();
        for (BlockDisplay layer : displays) {
            try {
                layer.remove();
            } catch (RuntimeException cleanup) {
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Unable to remove a Spirit Beam display", cleanup);
            }
        }
    }
}