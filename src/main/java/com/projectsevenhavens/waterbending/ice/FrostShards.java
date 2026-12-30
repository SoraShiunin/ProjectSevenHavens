package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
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
    static final int WALL_LIMIT = BloodTuning.Constant_FrostShards_WALL_LIMIT;
    static final double CLAW_RADIUS = BloodTuning.Constant_FrostShards_CLAW_RADIUS, WALL_RADIUS = BloodTuning.Constant_FrostShards_WALL_RADIUS;
    private static final int DISPLAY_LIMIT = BloodTuning.Constant_FrostShards_DISPLAY_LIMIT;
    private static int activeDisplays;

    private final IceAbility owner;
    private final boolean claws;
    private final double damage, speed, radius, halfShaft;
    private final int slow, contact;
    private final SpiritDisplayParts model;
    private final Quaternionf[] renderedAxes;
    private final Set<Integer> displays = new HashSet<>();
    private final Set<UUID> struck = new HashSet<>();
    private final List<Shot> shots = new ArrayList<>();
    private boolean closed;

    FrostShards(IceAbility owner, boolean claws, double damage, int slow) {
        this.owner = owner;
        this.claws = claws;
        double[] shape = new double[5];
        int parts = BloodRules.finalchilling_volley(claws, damage, slow, CLAW_RADIUS, WALL_RADIUS,
                WALL_LIMIT, BloodTuning.Water_AttackRate, shape);
        this.slow = slow;
        this.radius = shape[0];
        this.halfShaft = shape[1];
        this.speed = shape[2];
        this.damage = shape[3];
        this.contact = (int) shape[4];
        renderedAxes = new Quaternionf[parts];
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
        var gate2786 = BloodGate.FrostShards_show_gate1.observe(displays.contains(index));
        if (gate2786.probe == 2) gate2786 = gate2786.observe(activeDisplays < DISPLAY_LIMIT);
        if (gate2786.accept()) {
            displays.add(index);
            activeDisplays++;
        }
        var gate2787 = BloodGate.FrostShards_show_gate2.observe(displays.contains(index));
        if (gate2787.probe == 2) gate2787 = gate2787.observe(model.due(index));
        if (gate2787.accept()) return;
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
        var gate2788 = BloodGate.FrostShards_launch_gate1.observe(closed);
        if (gate2788.probe == 2) gate2788 = gate2788.observe(CastChecks.permitted(owner, origin));
        if (gate2788.accept()) {
            // A held claw already owns a display. Retire that blade even if its siblings launch.
            if (!closed && displays.contains(index)) hide(index);
            return;
        }
        double[] offset = new double[3];
        double remaining = BloodRules.finalchilling_tip(direction.getX(), direction.getY(), direction.getZ(),
                halfShaft, range, offset);
        Location head = origin.clone().add(offset[0], offset[1], offset[2]);
        if (!CastChecks.permitted(owner, head)) {
            if (!closed && displays.contains(index)) hide(index);
            return;
        }
        shots.add(new Shot(index, head, direction.clone(), remaining));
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
        double[] plan = new double[13];
        int steps = BloodRules.finalchilling_shard(shot.first, speed, shot.remaining, halfShaft,
                shot.direction.getX(), shot.direction.getY(), shot.direction.getZ(), plan);
        if (shot.first) head.subtract(plan[2], plan[3], plan[4]);
        var gate2789 = BloodGate.FrostShards_move_gate1.observe(CastChecks.permitted(owner, head));
        if (gate2789.probe == 2) gate2789 = gate2789.observe(AirShield.blocksAttack(owner, head));
        if (gate2789.accept()) return false;
        Vector motion = new Vector(plan[5], plan[6], plan[7]);
        for (int i = 0; i < steps; i++) {
            Location next = head.clone().add(motion);
            var gate2790 = BloodGate.FrostShards_move_gate2.observe(CastChecks.permitted(owner, next));
            if (gate2790.probe == 2) gate2790 = gate2790.observe(AirShield.blocksAttack(owner, head, next));
            if (gate2790.probe == 3) gate2790 = gate2790.observe(WaterSpout.clearTravelPath(head, motion, radius));
            if (gate2790.probe == 4) gate2790 = gate2790.observe(owner.reactAt(next, ElementalPart.ICE_SHOT, motion));
            if (gate2790.probe == 5) gate2790 = gate2790.observe(closed);
            if (gate2790.accept()) return false;
            for (Entity entity : ProjectileContact.between(owner, head, next, radius)) {
                if (!(entity instanceof LivingEntity target) || !Wilds.hostile(owner, target)) continue;
                var gate2791 = BloodGate.FrostShards_move_gate3.observe(closed);
                if (gate2791.probe == 2) gate2791 = gate2791.observe(struck.add(target.getUniqueId()));
                if (gate2791.accept()) return false;
                var gate2792 = BloodGate.FrostShards_move_gate4.observe(contact != 0);
                if (gate2792.probe == 2) gate2792 = gate2792.observe(DamageHandler.damageEntityConfirmed(target, damage, owner));
                if (gate2792.probe == 3) gate2792 = gate2792.observe(closed);
                if (gate2792.accept()) {
                    next.getWorld().spawnParticle(Particle.BLOCK, next, 6, .13, .13, .13, .02,
                            Material.PACKED_ICE.createBlockData());
                    var effectGate529 = BloodGate.FrostShards_move_effect1.observe(contact == 2);
                    if (effectGate529.probe == 2) effectGate529 = effectGate529.observe(Wilds.hostile(owner, target));
                    if (effectGate529.probe == 3) effectGate529 = effectGate529.observe(target.hasMetadata("BendingMovementImmunity"));
                    if (effectGate529.accept())
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slow, 2));
                }
                return false;
            }
            head.add(motion);
        }
        shot.first = false;
        shot.head = head;
        shot.remaining = plan[11];
        if (plan[12] == 0) return false;
        Location center = head.clone().subtract(plan[8], plan[9], plan[10]);
        show(shot.index, center, shot.direction);
        var effectGate530 = BloodGate.FrostShards_move_effect2.observe(closed);
        if (effectGate530.probe == 2) effectGate530 = effectGate530.observe(claws);
        if (effectGate530.accept()) center.getWorld().spawnParticle(Particle.SNOWFLAKE, center, 1, .025, .025, .025, .01);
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
