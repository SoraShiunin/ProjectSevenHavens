package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** A single steering head. The older blocks are visible remnants, never extra hitboxes. */
abstract class WaterLash extends RiverCast implements ContactFields.Receiver {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final BlockData FALLING = GeneralMethods.getWaterData(8);
    private record Wake(TempBlock layer, long until) {}
    private final Map<Block, Wake> trail = new HashMap<>();
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
    private BlockDisplay model;
    private Block tip;
    private BlockData data;
    private ElementalPart part;
    private double damage;
    double range;

    WaterLash(Player player) { super(player); }

    @Override final void configure(Material source) {
        boolean whip = this instanceof Whip;
        double[] stats = new double[2];
        int material = BloodRules.wave_lash(whip, isPlantSource(source),
                isSnow(source) || source == Material.POWDER_SNOW_CAULDRON, WaterSourceVolume.isIceMaterial(source),
                Wilds.number(this, "damage", whip ? 4 : 2), Wilds.number(this, "range", whip ? 11 : 15), stats);
        damage = stats[0];
        range = stats[1];
        if (material == 1) {
            part = ElementalPart.VINE;
            data = whip ? Material.SHORT_GRASS.createBlockData()
                    : Material.OAK_LEAVES.createBlockData(block -> ((Leaves) block).setPersistent(true));
        } else if (material == 2) {
            part = ElementalPart.ICE_SHOT;
            data = Material.SNOW_BLOCK.createBlockData();
        } else if (material == 3) {
            part = ElementalPart.ICE_SHOT;
            data = (whip ? source : Material.ICE).createBlockData();
        } else {
            part = ElementalPart.WATER_SHOT;
            data = whip ? WATER : FALLING;
        }
    }

    final boolean due(WaterPace pace) {
        var entries = List.copyOf(trail.entrySet());
        long[] wakes = new long[entries.isEmpty() ? 1 : entries.size() * 2];
        for (int i = 0; i < entries.size(); i++) wakes[2*i] = entries.get(i).getValue().until();
        long age = entries.isEmpty() ? 0 : getRunningTicks();
        long interval = BloodRules.finalafloat_wakes(age, 0, wakes);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            Wake wake = entry.getValue();
            long tick = i == 0 ? age : getRunningTicks();
            var gate2577 = BloodGate.WaterLash_due_gate1.observe(tick != age);
            if (gate2577.probe == 2) gate2577 = gate2577.observe(wake.until() != wakes[2*i]);
            if (gate2577.accept()) {
                // A callback in an earlier cell may have refreshed this layer.
                age = tick;
                wakes[2*i] = wake.until();
                interval = BloodRules.finalafloat_wakes(age, i, wakes);
            }
            var gate2578 = BloodGate.WaterLash_due_gate2.observe(wakes[2*i+1] != 0);
            if (gate2578.probe == 2) gate2578 = gate2578.observe(wake.layer().isExposed());
            if (gate2578.probe == 3) gate2578 = gate2578.observe(CastChecks.permitted(this, wake.layer().getLocation()));
            if (gate2578.accept()) {
                trail.remove(entry.getKey());
                WaterSourceVolume.releaseLayer(wake.layer());
                if (entry.getKey().equals(tip)) { remove(); return false; }
            }
        }
        var decision1221 = BloodGate.WaterLash_due_decision1.observe(isRemoved());
        if (decision1221.probe == 2) decision1221 = decision1221.observe(cadence.due(getRunningTicks(), interval, pace));
        return decision1221.accept();
    }

    private boolean owns(Block cell) {
        Wake wake = trail.get(cell);
        return wake != null && wake.layer().isExposed();
    }

    final void advance(Vector motion, Vector push, boolean drawing) {
        Location next = head.clone().add(motion);
        if (!clearStep(head, next, this::owns)) { finish(); return; }
        if (reactAlong(head, motion)) { remove(); return; }
        head = next;
        if (!showHead()) { finish(); return; }
        int[] contact = new int[5];
        int cue = BloodRules.tidepool_lash(drawing, getRunningTicks(), part == ElementalPart.VINE,
                part == ElementalPart.ICE_SHOT, this instanceof Stream, this instanceof Whip, contact);
        switch (cue) {
            case -1 -> { return; }
            case 1 -> playPlantbendingSound(head);
            case 2 -> playIcebendingSound(head);
            case 3 -> playWaterbendingSound(head);
        }
        if (part == ElementalPart.WATER_SHOT) head.getWorld().spawnParticle(Particle.SPLASH, head, 4, .26, .2, .26, .01);
        ContactFields.publish(this, List.of(center()), .5);
        int budget = contact[0];
        for (var entity : ProjectileContact.inBlock(this, tip, .5)) {
            var liveBranch825 = BloodGate.WaterLash_advance_branch1.observe(--budget < 0);
            if (liveBranch825.probe == 2) liveBranch825 = liveBranch825.observe(isCollidable());
            if (liveBranch825.accept()) break;
            if (!(entity instanceof LivingEntity living)) {
                var effectGate491 = BloodGate.WaterLash_advance_effect1.observe(contact[1] != 0);
                if (effectGate491.probe == 2) effectGate491 = effectGate491.observe(loose(entity));
                if (effectGate491.accept()) CastChecks.move(this, entity, push.clone());
                continue;
            }
            var gate2579 = BloodGate.WaterLash_advance_gate1.observe(contact[1] != 0);
            if (gate2579.probe == 2) gate2579 = gate2579.observe(((Stream) this).recalling());
            if (gate2579.accept()) continue;
            var gate2580 = BloodGate.WaterLash_advance_gate2.observe(Wilds.hostile(this, living));
            if (gate2580.probe == 2) gate2580 = gate2580.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
            if (gate2580.probe == 3) gate2580 = gate2580.observe(isCollidable());
            if (gate2580.probe == 4) gate2580 = gate2580.observe(Wilds.hostile(this, living));
            if (gate2580.accept()) continue;
            CastChecks.move(this, living, push.clone());
            var gate2581 = BloodGate.WaterLash_advance_gate3.observe(contact[2] != 0);
            if (gate2581.probe == 2) gate2581 = gate2581.observe(isCollidable());
            if (gate2581.probe == 3) gate2581 = gate2581.observe(Wilds.hostile(this, living));
            if (gate2581.probe == 4) gate2581 = gate2581.observe(part != ElementalPart.WATER_SHOT);
            if (gate2581.accept()) {
                var effect = data.getMaterial() == Material.SNOW_BLOCK ? PotionEffectType.BLINDNESS : PotionEffectType.SLOWNESS;
                living.addPotionEffect(new PotionEffect(effect, contact[3], contact[4]));
            }
        }
    }

    private boolean loose(Entity object) {
        if (!PhysicalObjects.loose(object)) return false;
        Object owner = object instanceof Projectile shot ? shot.getShooter()
                : object instanceof TNTPrimed tnt ? tnt.getSource() : null;
        return !(owner instanceof Player actor) || actor == player || Wilds.hostile(this, actor);
    }

    private boolean showHead() {
        Block block = head.getBlock();
        Wake old = trail.get(block);
        boolean icy = part == ElementalPart.ICE_SHOT;
        boolean available = old != null ? old.layer().isExposed() : open(head);
        long[] lifetime = new long[1];
        int action = BloodRules.sea_head(old != null, available,
                available && old == null && TempBlock.occupied(block, data), this instanceof Stream,
                icy, lifetime);
        if (action < 0) return false;
        if (action == 0) {
            if (!preview(block.getLocation().add(.5, .5, .5), data, 1)) return false;
        } else {
            hide();
            TempBlock layer = action == 2 ? new TempBlock(block, data, this) : old.layer();
            var effectGate492 = BloodGate.WaterLash_showHead_effect1.observe(layer.isExposed());
            if (effectGate492.probe == 2) effectGate492 = effectGate492.observe(layer.getBlockData().equals(data));
            if (effectGate492.accept()) layer.setType(data);
            var gate2582 = BloodGate.WaterLash_showHead_gate1.observe(isRemoved());
            if (gate2582.probe == 2) gate2582 = gate2582.observe(layer.isExposed());
            if (gate2582.probe == 3) gate2582 = gate2582.observe(layer.getBlockData().equals(data));
            if (gate2582.accept()) {
                WaterSourceVolume.releaseLayer(layer);
                return false;
            }
            layer.surface(part, WaterSourceVolume::releaseLayer);
            trail.put(block, new Wake(layer, getRunningTicks() + lifetime[0]));
        }
        tip = block;
        return true;
    }

    private boolean preview(Location at, BlockData block, float scale) {
        var liveBranch826 = BloodGate.WaterLash_preview_branch1.observe(model != null);
        if (liveBranch826.probe == 2) liveBranch826 = liveBranch826.observe(model.getBlock().equals(block));
        if (liveBranch826.probe == 3) liveBranch826 = liveBranch826.observe(MovingBlock.move(this, model, at,
                displayMotion.due() && displayMotion.position(0, model, at)));
        if (liveBranch826.accept()) hide();
        if (model == null) {
            model = MovingBlock.spawn(this, at, block, scale);
            if (model == null) return false;
            model.setBrightness(new Display.Brightness(12, 15));
        }
        return true;
    }

    private void hide() {
        if (model != null) model.remove();
        model = null;
    }

    final void finish() {
        var liveBranch827 = BloodGate.WaterLash_finish_branch1.observe(tip != null);
        if (liveBranch827.probe == 2) liveBranch827 = liveBranch827.observe(owns(tip));
        if (liveBranch827.accept()) recall(trail.get(tip).layer());
        remove();
    }

    @Override final void clearCells() {
        hide();
        for (Wake wake : List.copyOf(trail.values())) WaterSourceVolume.releaseLayer(wake.layer());
        trail.clear();
        tip = null;
    }

    private Location center() { return tip.getLocation().add(.5, .5, .5); }

    @Override public boolean isCollidable() {
        var policy = BloodGate.WaterLash_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> super.isCollidable();
                case 2 -> isRemoved();
                case 3 -> tip != null;
                case 4 -> owns(tip);
                case 5 -> model != null;
                case 6 -> model.isValid();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public List<Location> getLocations() { return isCollidable() ? List.of(center()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return !paid || part == null ? ElementalPart.NONE : part; }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
        var gate2583 = BloodGate.WaterLash_accepts_gate1.observe(isCollidable());
        if (gate2583.probe == 2) gate2583 = gate2583.observe(CastChecks.permitted(this, head));
        if (gate2583.accept()) return false;
        int reaction = BloodRules.sea_reaction(false, part == ElementalPart.VINE, part == ElementalPart.ICE_SHOT,
                part == ElementalPart.WATER_SHOT, rule == Reaction.HEAT_BURNS_PLANTS, rule == Reaction.HEAT_THAWS_ICE,
                rule == Reaction.COLD_FREEZES_WATER, false);
        var decision1222 = BloodGate.WaterLash_accepts_decision1.observe(reaction != 0);
        if (decision1222.probe == 2) decision1222 = decision1222.observe(reaction != 3);
        if (decision1222.probe == 3) decision1222 = decision1222.observe(bPlayer.canIcebend());
        if (decision1222.probe == 4) decision1222 = decision1222.observe(TempBlock.occupied(tip, Material.ICE.createBlockData()));
        return decision1222.accept();
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location where) {
        if (!accepts(rule, source, where)) return false;
        int change = BloodRules.tidepool_change(rule == Reaction.HEAT_BURNS_PLANTS,
                rule == Reaction.COLD_FREEZES_WATER, this instanceof Whip);
        if (change < 0) { remove(); return true; }
        var gate2584 = BloodGate.WaterLash_receive_gate1.observe(change == 1);
        if (gate2584.probe == 2) gate2584 = gate2584.observe(TempBlock.occupied(tip, Material.ICE.createBlockData()));
        if (gate2584.accept()) return false;
        part = change == 1 ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
        data = change == 1 ? Material.ICE.createBlockData() : change == 2 ? WATER : FALLING;
        if (showHead()) return true;
        remove();
        return false;
    }
}
