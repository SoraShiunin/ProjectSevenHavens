package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** A short directional parry. Fragments are cosmetic only. */
public final class Shatter extends EarthAbility implements ContactFields.Receiver {
    private static final String CONFIG = "Abilities.Earth.Shatter.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    private int duration;
    private Location origin;
    private Vector look;
    private double reached;
    private final List<TempBlock> pending = new ArrayList<>();

    public Shatter(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!Reaction.EARTH_FRACTURE.enabled()) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Shatter_Cooldown));
            range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_Shatter_Range_Initial, BloodTuning.Limit_Shatter_Range_Min, BloodTuning.Limit_Shatter_Range_Max);
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_Shatter_Duration_Millis, BloodTuning.Limit_Shatter_Duration_Cap);
            origin = GeneralMethods.getBendingEye(player);
            look = origin.getDirection();
            var hit = BlockSource.aimed(player, range);
            var cover = hit == null ? List.<TempBlock>of() : patch(hit);
            int actions = BloodRules.finalseismic_parry(hit != null, !cover.isEmpty(),
                    hit != null && cover.isEmpty() ? origin.distanceSquared(hit.getLocation().add(.5,.5,.5)) : 0);
            for (; actions != 0; actions >>>= 4) {
                switch (actions & 15) {
                    case 1 -> {
                        start(false);
                        if (!CastChecks.active(this)) return;
                    }
                    case 2 -> {
                        var gate907 = BloodGate.Shatter_Shatter_gate1.observe(Reaction.EARTH_FRACTURE.enabled());
                        if (gate907.probe == 2) gate907 = gate907.observe(CastChecks.pay(this));
                        if (gate907.accept()) { remove(); return; }
                    }
                    case 3 -> bPlayer.addCooldown(this);
                    case 4 -> pending.addAll(cover);
                    case 5 -> BlockSource.reserveMiningClick(player, hit);
                    case 6 -> { if (!isRemoved()) playEarthbendingSound(origin); }
                }
            }
        });
    }

    private void breakReached() {
        ExplosionDebris debris = null;
        Location broken = null;
        double[] aim = new double[4];
        for (var iterator = pending.iterator(); iterator.hasNext();) {
            TempBlock layer = iterator.next();
            var gate908 = BloodGate.Shatter_breakReached_gate1.observe(isRemoved());
            if (gate908.probe == 2) gate908 = gate908.observe(Reaction.EARTH_FRACTURE.enabled());
            if (gate908.accept()) return;
            Block block = layer.getBlock();
            Location path = block.getLocation();
            int action = BloodRules.finalseismic_face(false, path.getX(), path.getY(), path.getZ(),
                    origin.getX(), origin.getY(), origin.getZ(), reached, range, aim);
            if (action < 0) continue;
            iterator.remove();
            var gate909 = BloodGate.Shatter_breakReached_gate2.observe(BlockSource.loaded(block.getLocation()));
            if (gate909.probe == 2) gate909 = gate909.observe(eligible(block) != layer);
            if (gate909.probe == 3) gate909 = gate909.observe(action == 0);
            if (gate909.accept()) continue;
            Vector ray = new Vector(aim[0], aim[1], aim[2]);
            var face = org.bukkit.util.BoundingBox.of(block).rayTrace(origin.toVector(), ray, range);
            var gate910 = BloodGate.Shatter_breakReached_gate3.observe(face == null);
            if (gate910.probe == 2) gate910 = gate910.observe(BlockSource.clearAim(origin, ray, Math.max(0, face.getHitPosition().distance(origin.toVector()) - aim[3]), null));
            if (gate910.accept()) continue;
            var surface = layer.surface();
            var data = block.getBlockData();
            if (layer.releaseSurface(surface)) {
                block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(.5,.5,.5), 14, .3,.3,.3, 0, data);
                if (!block.getBlockData().equals(data)) {
                    if (debris == null) {
                        broken = block.getLocation().add(.5,.5,.5);
                        debris = new ExplosionDebris(this, broken, data.getMaterial());
                    }
                    debris.changed(block, data);
                }
            }
        }
        var effectGate157 = BloodGate.Shatter_breakReached_effect1.observe(isRemoved());
        if (effectGate157.probe == 2) effectGate157 = effectGate157.observe(debris != null);
        if (effectGate157.probe == 3) effectGate157 = effectGate157.observe(AirShield.blocksAttack(this, broken));
        if (effectGate157.accept()) debris.emit();
    }

    private TempBlock eligible(Block cell) {
        TempBlock layer = TempBlock.get(cell);
        var gate911 = BloodGate.Shatter_eligible_gate1.observe(layer == null);
        if (gate911.probe == 2) gate911 = gate911.observe(layer.surface().solidEarth());
        if (gate911.probe == 3) gate911 = gate911.observe(layer.surface().state() != ElementalPart.State.SETTLED);
        if (gate911.probe == 4) gate911 = gate911.observe(isEarthbendable(cell));
        if (gate911.probe == 5) gate911 = gate911.observe(CastChecks.permitted(this, cell.getLocation()));
        if (gate911.accept()) return null;
        return layer.isExposed() ? layer : null;
    }

    private List<TempBlock> patch(Block anchor) {
        List<TempBlock> found = new ArrayList<>();
        if (eligible(anchor) == null) return found;
        int[] offsets = new int[27];
        double[] aim = new double[4];
        int count = BloodRules.rock_patch(look.getX(), look.getZ(), offsets);
        for (int i = 0; i < count; i++) {
            Location pos = anchor.getLocation().add(offsets[i * 3], offsets[i * 3 + 1], offsets[i * 3 + 2]);
            if (!BlockSource.loaded(pos)) continue;
            Block block = pos.getBlock();
            TempBlock layer = eligible(block);
            if (layer == null) continue;
            if (BloodRules.finalseismic_face(true, pos.getX(), pos.getY(), pos.getZ(),
                    origin.getX(), origin.getY(), origin.getZ(), reached, range, aim) == 0) continue;
            Vector ray = new Vector(aim[0], aim[1], aim[2]);
            var face = org.bukkit.util.BoundingBox.of(block).rayTrace(origin.toVector(), ray, range);
            var effectGate158 = BloodGate.Shatter_patch_effect1.observe(face != null);
            if (effectGate158.probe == 2) effectGate158 = effectGate158.observe(BlockSource.clearAim(origin, ray, Math.max(0, face.getHitPosition().distance(origin.toVector()) - aim[3]), null));
            if (effectGate158.accept()) found.add(layer);
        }
        return found;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var gate912 = BloodGate.Shatter_accepts_gate1.observe(reaction != Reaction.EARTH_FRACTURE);
        if (gate912.probe == 2) gate912 = gate912.observe(CastChecks.maintain(this, false));
        if (gate912.accept()) return false;
        Vector delta = where.toVector().subtract(origin.toVector());
        return BloodRules.flyrock_fracture(delta.getX(), delta.getY(), delta.getZ(), reached,
                look.getX(), look.getY(), look.getZ());
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location at) {
        at.getWorld().spawnParticle(Particle.BLOCK, at, 20, .3, .3, .3, 0, Material.STONE.createBlockData());
        at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .9f, .8f);
        if (!AirShield.blocksAttack(this, at)) {
            Material material = source instanceof EarthBlast shot ? shot.debrisMaterial()
                    : source instanceof EarthSmash smash ? smash.debrisMaterial() : Material.STONE;
            ExplosionDebris.burst(this, at, material);
        }
        return true;
    }

    @Override public void progress() {
        double frontDistance = BloodRules.cliffs_shatter(getRunningTicks(), duration, range);
        var decision524 = BloodGate.Shatter_progress_decision1.observe(frontDistance >= 0);
        if (decision524.probe == 2) decision524 = decision524.observe(Reaction.EARTH_FRACTURE.enabled());
        if (decision524.probe == 3) decision524 = decision524.observe(CastChecks.maintain(this, false));
        boolean active = decision524.accept();
        int actions = BloodRules.finalseismic_front(frontDistance, reached, active);
        for (; actions != 0; actions >>>= 4) {
            switch (actions & 15) {
                case 1 -> remove();
                case 2 -> reached = frontDistance;
                case 3 -> {
                    double length = BlockSource.openReach(origin, look, reached);
                    Location front = origin.clone().add(look.clone().multiply(length));
                    if (!CastChecks.permitted(this, front)) { remove(); return; }
                    front.getWorld().spawnParticle(Particle.CRIT, front, 7, .25, .25, .25, 0);
                }
                case 4 -> ContactFields.publish(this, List.of(origin), reached);
                case 5 -> { var liveBranch376 = BloodGate.Shatter_progress_branch1.observe(isRemoved());
                if (liveBranch376.probe == 2) liveBranch376 = liveBranch376.observe(pending.isEmpty());
                if (liveBranch376.accept()) breakReached(); }
            }
        }
    }

    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FRACTURE; }
    @Override public String getName() { return "Shatter"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Shatter.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Shatter.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Shatter.isHarmlessAbility; }
}
