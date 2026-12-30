package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.wilds.Wilds;

/** Each tap lifts one real source. Only ready shards with a clear exit join the paid volley. */
public final class EarthShard extends StoneVolley {
    private static final double RADIUS = BloodTuning.Constant_EarthShard_RADIUS;
    private static final double SPEED = BloodTuning.Constant_EarthShard_SPEED;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute("MetalDamage") private double metalDamage;
    private final int limit;
    private int drawn;
    private final double[] rays = new double[3];

    public EarthShard(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthShard_Cooldown);
        range = Wilds.number(this, "range", BloodTuning.Wilds_EarthShard_Range);
        damage = Wilds.number(this, "damage", BloodTuning.Wilds_EarthShard_Damage);
        metalDamage = Wilds.number(this, "metal-damage", BloodTuning.Wilds_EarthShard_MetalDamage);
        limit = BloodRules.finallandscape_shards(Wilds.ticks(this, "shards", BloodTuning.Wilds_EarthShard_Shards), rays);
        open(() -> draw(true));
    }

    void addSource() {
        input(() -> {
            var effectGate124 = BloodGate.EarthShard_addSource_effect1.observe(committed);
            if (effectGate124.probe == 2) effectGate124 = effectGate124.observe(BloodRules.flyrock_shard_input(false, selected(), 0, true, drawn, limit) == 1);
            if (effectGate124.probe == 3) effectGate124 = effectGate124.observe(bPlayer.canBend(this));
            if (effectGate124.accept()) draw(false);
        });
    }

    void returnShard() {
        input(() -> {
            var decision450 = BloodGate.EarthShard_returnShard_decision1.observe(committed);
            if (decision450.probe == 2) decision450 = decision450.observe(BloodRules.flyrock_shard_input(false, selected(), getRunningTicks(), false, drawn, limit) != 1);
            if (decision450.accept()) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector look = eye.getDirection();
            Piece chosen = null;
            double nearest = rays[1];
            double[] local = new double[6];
            for (Piece shard : List.copyOf(pieces)) {
                var gate719 = BloodGate.EarthShard_returnShard_gate1.observe(shard.velocity != null);
                if (gate719.probe == 2) gate719 = gate719.observe(shard.display.isValid());
                if (gate719.probe == 3) gate719 = gate719.observe(shard.display.getWorld() != eye.getWorld());
                if (gate719.accept()) continue;
                // The rising display samples less often than the simulation. Aim at its published, rotated cube.
                Location center = shard.display.getLocation();
                var spin = shard.display.getTransformation().getLeftRotation();
                double inverseYaw = rays[2] * Math.atan2(spin.y(), spin.w());
                BloodRules.flyrock_local(eye.getX() - center.getX(), eye.getY() - center.getY(), eye.getZ() - center.getZ(),
                        look.getX(), look.getY(), look.getZ(), Math.cos(inverseYaw), Math.sin(inverseYaw), local);
                Vector from = new Vector(local[0], local[1], local[2]);
                var hit = BoundingBox.of(new Vector(), RADIUS, RADIUS, RADIUS)
                        .rayTrace(from, new Vector(local[3], local[4], local[5]), nearest);
                if (hit == null) continue;
                nearest = hit.getHitPosition().distance(from);
                chosen = shard;
            }
            var gate720 = BloodGate.EarthShard_returnShard_gate2.observe(chosen == null);
            if (gate720.probe == 2) gate720 = gate720.observe(BlockSource.clearAim(eye, look, nearest, null));
            if (gate720.probe == 3) gate720 = gate720.observe(AirMovementRoute.permitted(this, eye, look.clone().multiply(nearest)));
            if (gate720.probe == 4) gate720 = gate720.observe(intact(chosen));
            if (gate720.probe == 5) gate720 = gate720.observe(selected());
            if (gate720.probe == 6) gate720 = gate720.observe(committed);
            if (gate720.probe == 7) gate720 = gate720.observe(pieces.contains(chosen));
            if (gate720.accept()) return;
            Location at = chosen.display.getLocation();
            var gate721 = BloodGate.EarthShard_returnShard_gate3.observe(CastChecks.permitted(this, at));
            if (gate721.probe == 2) gate721 = gate721.observe(chosen.display.isValid());
            if (gate721.probe == 3) gate721 = gate721.observe(pieces.contains(chosen));
            if (gate721.accept()) return;
            var data = chosen.display.getBlock();
            retire(chosen);
            if (CastChecks.permitted(this, at)) {
                at.getWorld().spawnParticle(Particle.BLOCK, at, 7, .12, .12, .12, .02, data);
                sound(at, Sound.BLOCK_STONE_PLACE, .45f, .85f);
            }
            if (pieces.isEmpty()) remove();
        });
    }

    private boolean clearLift(Block block) {
        if (!available(block) || pieces.stream().anyMatch(p -> p.source.getX() == block.getX()
                && p.source.getZ() == block.getZ())) return false;
        var cover = EarthLayers.snowOver(this, block);
        if (cover == null) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        double rise = GeneralMethods.getBendingEye(player).getY() - center.getY();
        if (!AirMovementRoute.permitted(this, center, new Vector(0, rise, 0))) return false;
        double[] samples = new double[64];
        int steps = BloodRules.rocks_lift(center.getY(), rise, samples);
        if (steps < 0) {
            samples = new double[-steps];
            steps = BloodRules.rocks_lift(center.getY(), rise, samples);
        }
        for (int i = 0; i < steps; i++) {
            Vector at = center.toVector().setY(samples[i]);
            if (!GeneralMethods.projectileClear(center.getWorld(), at, RADIUS,
                    cell -> cell.equals(block) || cover.before() != null && cell.equals(cover.cell()))) return false;
        }
        return !isRemoved();
    }

    private boolean draw(boolean first) {
        Block block = choose(rays[0], this::clearLift);
        if (block == null) return false;
        var snapshot = new EarthLayers.Source(block);
        var cover = EarthLayers.snowOver(this, block);
        if (cover == null) return false;
        if (first) {
            origin = block.getLocation().add(.5, .5, .5);
            start(false);
            var gate722 = BloodGate.EarthShard_draw_gate1.observe(selected());
            if (gate722.probe == 2) gate722 = gate722.observe(block.equals(choose(rays[0], this::clearLift)));
            if (gate722.accept()) return false;
        }
        if (!snapshot.matches(block)) return false;
        Piece shard = piece(block, block.getLocation().add(.5, .5, .5));
        if (shard == null) return false;
        boolean accepted = false;
        try {
            shard.height = GeneralMethods.getBendingEye(player).getY();
            Location high = shard.at.clone();
            high.setY(shard.height);
            var gate723 = BloodGate.EarthShard_draw_gate2.observe(selected());
            if (gate723.probe == 2) gate723 = gate723.observe(shard.display.isValid());
            if (gate723.probe == 3) gate723 = gate723.observe(cover.borrow(this, shard.layers));
            if (gate723.probe == 4) gate723 = gate723.observe(snapshot.take(this, block, shard.layers));
            if (gate723.probe == 5) gate723 = gate723.observe(SourceExit.clear(this, shard.at, high, RADIUS));
            if (gate723.accept()) return false;
            accepted = true;
            drawn++;
            return true;
        } finally {
            if (!accepted) retire(shard);
        }
    }

    private boolean intact(Piece shard) {
        var type = shard.data.getMaterial();
        return (!isMetal(type) || bPlayer.canMetalbend()) && (!isSand(type) || bPlayer.canSandbend())
                && (!isLava(type) || bPlayer.canLavabend()) && shard.display.isValid() && CastChecks.permitted(this, shard.at)
                && layersIntact(shard) && !isRemoved();
    }

    private boolean layersIntact(Piece shard) {
        // A protection callback may retire the shard and drain its layers.
        int count = shard.layers.size();
        for (int i = 0; i < count; i++) {
            var layer = shard.layers.get(i);
            if (!layer.isExposed() || !CastChecks.permitted(this, layer.getBlock().getLocation())
                    || shard.layers.size() != count) return false;
        }
        return count != 0;
    }

    private boolean ready(Piece shard) {
        return BloodRules.flyrock_raise(shard.height, shard.at.getY(), shard.age, frame);
    }

    private boolean raise(Piece shard) {
        if (!intact(shard)) return false;
        BloodRules.flyrock_raise(shard.height, shard.at.getY(), shard.age, frame);
        double rise = frame[0];
        Location next = shard.at.clone().add(0, rise, 0);
        boolean sample = displayMotion.due();
        var spin = sample ? new Quaternionf().rotateY((float) frame[1]) : null;
        var decision451 = BloodGate.EarthShard_raise_decision1.observe(sample);
        if (decision451.probe == 2) decision451 = decision451.observe(shard.travel.pose(0, shard.display, next, .7f, .7f, .7f, spin));
        boolean draw = decision451.accept();
        var gate724 = BloodGate.EarthShard_raise_gate1.observe(SourceExit.clear(this, shard.at, next, RADIUS));
        if (gate724.probe == 2) gate724 = gate724.observe(MovingBlock.move(this, shard.display, next, draw));
        if (gate724.accept()) return false;
        shard.at = next;
        shard.age++;
        if (draw) MovingBlock.pose(shard.display, .7f, .7f, .7f, spin);
        return true;
    }

    void release() {
        input(() -> {
            if (committed) return;
            if (BloodRules.flyrock_shard_input(false, selected(), getRunningTicks(), false, drawn, limit) < 0) { remove(); return; }
            if (pieces.stream().noneMatch(this::ready)) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector direction = eye.getDirection();
            double[] launch = new double[6];
            double reachSquared = BloodRules.flyrock_release(direction.getX(), direction.getY(), direction.getZ(),
                    range, SPEED, PACE, launch);
            for (Piece shard : List.copyOf(pieces)) {
                var liveBranch314 = BloodGate.EarthShard_release_branch1.observe(ready(shard));
                if (liveBranch314.probe == 2) liveBranch314 = liveBranch314.observe(intact(shard));
                if (liveBranch314.probe == 3) liveBranch314 = liveBranch314.observe(eye.getWorld() != shard.at.getWorld());
                if (liveBranch314.probe == 4) liveBranch314 = liveBranch314.observe(eye.distanceSquared(shard.at) > reachSquared);
                if (liveBranch314.probe == 5) liveBranch314 = liveBranch314.observe(unobstructed(eye, shard.at));
                if (liveBranch314.probe == 6) liveBranch314 = liveBranch314.observe(SourceExit.clear(this, shard.at,
                        shard.at.clone().add(launch[0], launch[1], launch[2]), RADIUS));
                if (liveBranch314.accept()) retire(shard);
            }
            var gate725 = BloodGate.EarthShard_release_gate1.observe(pieces.isEmpty());
            if (gate725.probe == 2) gate725 = gate725.observe(pay());
            if (gate725.accept()) { remove(); return; }
            for (Piece shard : List.copyOf(pieces)) {
                if (isRemoved()) return;
                DynamicSources.remember(this, shard.source, shard.data.getMaterial());
                EarthLayers.recoverSources(shard.layers);
                shard.velocity = new Vector(launch[3], launch[4], launch[5]);
                shard.travel.forget(0);
                DisplayMotion.smooth(shard.display);
                MovingBlock.pose(shard.display, .7f, .7f, .7f, new Quaternionf());
                sound(shard.at, isMetal(shard.data.getMaterial()) ? Sound.BLOCK_ANVIL_HIT : Sound.BLOCK_STONE_BREAK, .5f, 1.1f);
            }
            if (!isRemoved()) bPlayer.addCooldown(this);
        });
    }

    private boolean fly(Piece shard) {
        int state = BloodRules.flyrock_shard(range, shard.distance, SPEED, PACE,
                shard.velocity.getX(), shard.velocity.getY(), shard.velocity.getZ(),
                isMetal(shard.data.getMaterial()), metalDamage, damage, frame);
        if (state == 0) return false;
        shard.velocity.setY(frame[0]);
        Vector motion = new Vector(frame[4], frame[5], frame[6]);
        shard.distance = frame[2];
        var decision452 = BloodGate.EarthShard_fly_decision1.observe(advance(shard, motion, frame[3], false));
        if (decision452.probe == 2) decision452 = decision452.observe(state == 1);
        return decision452.accept();
    }

    @Override public void progress() {
        boolean fired = committed;
        boolean eligible = fired ? CastChecks.maintain(this, false) : selected();
        if (BloodRules.flyrock_shard_input(fired, eligible, fired ? 0 : getRunningTicks(), false, drawn, limit) < 0) {
            remove();
            return;
        }
        for (Piece shard : List.copyOf(pieces)) {
            if (isRemoved()) return;
            if (!(committed ? fly(shard) : raise(shard))) {
                if (committed) debris(shard, 12);
                retire(shard);
            }
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public String getName() { return "EarthShard"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return RADIUS; }
}
