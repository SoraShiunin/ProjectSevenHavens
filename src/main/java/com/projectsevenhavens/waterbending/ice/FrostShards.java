package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Each piece has a separate swept path and clash lifetime. A volley can strike a body only once. */
final class FrostShards implements AutoCloseable {
    static final int WALL_LIMIT = 32;
    static final double CLAW_RADIUS = .06, WALL_RADIUS = .11;
    private static final int DISPLAY_LIMIT = 256;
    private static int activeDisplays;

    private final IceAbility owner;
    private final boolean claws;
    private final double damage, speed, radius, halfShaft;
    private final int slow;
    private final SpiritDisplayParts model;
    private final Quaternionf[] renderedAxes;
    private final Set<Integer> displays = new HashSet<>();
    private final Set<UUID> struck = new HashSet<>();
    private final List<Shot> shots = new ArrayList<>();
    private boolean closed;

    FrostShards(IceAbility owner, boolean claws, double damage, int slow) {
        this.owner = owner;
        this.claws = claws;
        this.damage = Math.clamp(damage, 0, 100);
        this.slow = slow;
        this.speed = WaterPace.ATTACK.scale(claws ? 1.2 : .8);
        this.radius = claws ? CLAW_RADIUS : WALL_RADIUS;
        this.halfShaft = (claws ? .275 : .25) - radius;
        renderedAxes = new Quaternionf[claws ? 3 : WALL_LIMIT];
        model = new SpiritDisplayParts(renderedAxes.length);
    }

    private static final class Shot {
        final int index;
        Location head;
        final Vector direction;
        double remaining;
        boolean first = true;

        Shot(int index, Location head, Vector direction, double remaining) {
            this.index = index;
            this.head = head;
            this.direction = direction;
            this.remaining = remaining;
        }
    }

    private void hide(int index) {
        if (displays.remove(index)) activeDisplays--;
        renderedAxes[index] = null;
        model.hide(index);
    }

    void show(int index, Location center, Vector direction) {
        if (closed) return;
        Location at = center.clone();
        at.setYaw(0);
        at.setPitch(0);
        if (!displays.contains(index) && activeDisplays < DISPLAY_LIMIT) {
            displays.add(index);
            activeDisplays++;
        }
        if (displays.contains(index) && !model.due(index)) return;
        var axis = new Quaternionf().rotationTo(0, 0, 1, (float) direction.getX(),
                (float) direction.getY(), (float) direction.getZ());
        if (!claws) axis.rotateZ((float) Math.PI / 4);
        float width = (float) (radius * (claws ? 2 : Math.sqrt(2)));
        float length = (float) (2 * (radius + halfShaft));
        BlockDisplay part = null;
        if (displays.contains(index)) {
            try {
                Material material = index % 3 == 1 ? Material.BLUE_ICE : Material.PACKED_ICE;
                if (!model.pose(index, at, material, width, width, length, axis)) return;
                part = model.place(index, at, material);
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
                // A vetoed display can fall back to a visible particle trail.
            }
        }
        if (closed) return;
        if (part == null) {
            hide(index);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 3, radius, radius, radius, .01);
            return;
        }
        if (part.getTeleportDuration() == 0) {
            renderedAxes[index] = null;
            part.setGravity(false);
            part.setInvulnerable(true);
            part.setBrightness(new Display.Brightness(13, 15));
            DisplayMotion.smooth(part);
            part.setShadowRadius(0);
        }
        // Dimensions are fixed for this model. Travel alone needs no matrix restart.
        if (axis.equals(renderedAxes[index])) return;
        renderedAxes[index] = axis;
        part.setTransformationMatrix(new Matrix4f().rotate(axis).scale(width, width, length)
                .translate(-.5f, -.5f, -.5f));
        part.setInterpolationDelay(0);
    }

    void launch(int index, Location origin, Vector direction, double range) {
        if (closed || !CastChecks.permitted(owner, origin)) return;
        Location head = origin.clone().add(direction.clone().multiply(halfShaft));
        if (!CastChecks.permitted(owner, head)) return;
        shots.add(new Shot(index, head, direction.clone(), range - halfShaft));
        show(index, origin, direction);
    }

    boolean flying() { return !shots.isEmpty(); }
    List<Location> heads() { return shots.stream().map(shot -> shot.head.clone()).toList(); }

    void collide(Collision collision) {
        if (collision.isRemovingFirst()) {
            for (Shot shot : shots) {
                if (shot.head.equals(collision.getLocationFirst())) {
                    retire(shot);
                    return;
                }
            }
        }
    }

    private void retire(Shot shot) {
        if (shots.remove(shot)) hide(shot.index);
    }

    void progress() {
        for (Shot shot : List.copyOf(shots)) {
            if (closed) break;
            if (!move(shot)) retire(shot);
        }
    }

    private boolean move(Shot shot) {
        // Sweep the entire model on its first step, then only newly visited space at the tip.
        Location head = shot.head.clone();
        if (shot.first) head.subtract(shot.direction.clone().multiply(halfShaft * 2));
        if (!CastChecks.permitted(owner, head) || AirShield.blocksAttack(owner, head)) return false;
        double distance = Math.min(speed, shot.remaining);
        double sweep = distance + (shot.first ? halfShaft * 2 : 0);
        int steps = (int) Math.ceil(sweep / .16);
        Vector motion = shot.direction.clone().multiply(sweep / steps);
        for (int i = 0; i < steps; i++) {
            Location next = head.clone().add(motion);
            if (!CastChecks.permitted(owner, next) || AirShield.blocksAttack(owner, head, next)
                    || !WaterSpout.clearTravelPath(head, motion, radius)
                    || owner.reactAt(next, ElementalPart.ICE_SHOT, motion) || closed) return false;
            for (Entity entity : ProjectileContact.between(owner, head, next, radius)) {
                if (!(entity instanceof LivingEntity target) || !Wilds.hostile(owner, target)) continue;
                if (closed || !struck.add(target.getUniqueId())) return false;
                if (damage > 0 && DamageHandler.damageEntityConfirmed(target, damage, owner) && !closed) {
                    next.getWorld().spawnParticle(Particle.BLOCK, next, 6, .13, .13, .13, .02,
                            Material.PACKED_ICE.createBlockData());
                    if (slow > 0 && Wilds.hostile(owner, target) && !target.hasMetadata("BendingMovementImmunity"))
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slow, 2));
                }
                return false;
            }
            head.add(motion);
        }
        shot.first = false;
        shot.head = head;
        shot.remaining -= distance;
        if (shot.remaining <= 0) return false;
        Location center = head.clone().subtract(shot.direction.clone().multiply(halfShaft));
        show(shot.index, center, shot.direction);
        if (!closed && claws) center.getWorld().spawnParticle(Particle.SNOWFLAKE, center, 1, .025, .025, .025, .01);
        return !closed;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        shots.clear();
        activeDisplays -= displays.size();
        displays.clear();
        model.close();
    }
}
