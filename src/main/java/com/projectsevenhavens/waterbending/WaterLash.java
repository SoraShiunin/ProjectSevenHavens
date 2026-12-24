package com.projectsevenhavens.waterbending;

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
        damage = Math.clamp(Wilds.number(this, "damage", whip ? 4 : 2), 0, 100);
        range = Math.clamp(Wilds.number(this, "range", whip ? 11 : 15), 1, 64);
        if (isPlantSource(source)) {
            part = ElementalPart.VINE;
            data = whip ? Material.SHORT_GRASS.createBlockData()
                    : Material.OAK_LEAVES.createBlockData(block -> ((Leaves) block).setPersistent(true));
        } else if (whip && (isSnow(source) || source == Material.POWDER_SNOW_CAULDRON)) {
            part = ElementalPart.ICE_SHOT;
            data = Material.SNOW_BLOCK.createBlockData();
        } else if (WaterSourceVolume.isIceMaterial(source)) {
            part = ElementalPart.ICE_SHOT;
            data = (whip ? source : Material.ICE).createBlockData();
        } else {
            part = ElementalPart.WATER_SHOT;
            data = whip ? WATER : FALLING;
        }
    }

    final boolean due(WaterPace pace) {
        for (var entry : List.copyOf(trail.entrySet())) {
            Wake wake = entry.getValue();
            if (getRunningTicks() >= wake.until() || !wake.layer().isExposed()
                    || !CastChecks.permitted(this, wake.layer().getLocation())) {
                trail.remove(entry.getKey());
                WaterSourceVolume.releaseLayer(wake.layer());
                if (entry.getKey().equals(tip)) { remove(); return false; }
            }
        }
        return !isRemoved() && cadence.due(getRunningTicks(), 50, pace);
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
        if (drawing) return;
        if (getRunningTicks() % 4 == 0) {
            if (part == ElementalPart.VINE) playPlantbendingSound(head);
            else if (part == ElementalPart.ICE_SHOT) playIcebendingSound(head);
            else playWaterbendingSound(head);
        }
        if (part == ElementalPart.WATER_SHOT) head.getWorld().spawnParticle(Particle.SPLASH, head, 4, .26, .2, .26, .01);
        ContactFields.publish(this, List.of(center()), .5);
        int budget = 64;
        for (var entity : ProjectileContact.inBlock(this, tip, .5)) {
            if (--budget < 0 || !isCollidable()) break;
            if (!(entity instanceof LivingEntity living)) {
                if (this instanceof Stream && loose(entity)) CastChecks.move(this, entity, push.clone());
                continue;
            }
            if (this instanceof Stream stream && stream.recalling()) continue;
            if (!Wilds.hostile(this, living)
                    || !DamageHandler.damageEntityConfirmed(living, damage, this)
                    || !isCollidable() || !Wilds.hostile(this, living)) continue;
            CastChecks.move(this, living, push.clone());
            if (this instanceof Whip && isCollidable() && Wilds.hostile(this, living) && part != ElementalPart.WATER_SHOT) {
                var effect = data.getMaterial() == Material.SNOW_BLOCK ? PotionEffectType.BLINDNESS : PotionEffectType.SLOWNESS;
                living.addPotionEffect(new PotionEffect(effect, 60, 2));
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
        if (old != null && !old.layer().isExposed()) return false;
        int lifetime = this instanceof Stream ? 12 : part == ElementalPart.ICE_SHOT ? 24 : 16;
        if (old == null && !open(head)) return false;
        // A solid cannot be placed inside a body. Use the same one-cell model for
        // contact here, and keep the original terrain and entity collision free.
        if (old == null && TempBlock.occupied(block, data)) {
            if (!preview(block.getLocation().add(.5, .5, .5), data, 1)) return false;
        } else {
            hide();
            TempBlock layer = old == null ? new TempBlock(block, data, this) : old.layer();
            if (layer.isExposed() && !layer.getBlockData().equals(data)) layer.setType(data);
            if (isRemoved() || !layer.isExposed() || !layer.getBlockData().equals(data)) {
                WaterSourceVolume.releaseLayer(layer);
                return false;
            }
            layer.surface(part, WaterSourceVolume::releaseLayer);
            trail.put(block, new Wake(layer, getRunningTicks() + lifetime));
        }
        tip = block;
        return true;
    }

    private boolean preview(Location at, BlockData block, float scale) {
        if (model != null && (!model.getBlock().equals(block) || !MovingBlock.move(this, model, at,
                displayMotion.due() && displayMotion.position(0, model, at)))) hide();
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
        if (tip != null && owns(tip)) recall(trail.get(tip).layer());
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
        return super.isCollidable() && !isRemoved() && tip != null && (owns(tip) || model != null && model.isValid());
    }

    @Override public List<Location> getLocations() { return isCollidable() ? List.of(center()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return !paid || part == null ? ElementalPart.NONE : part; }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
        return isCollidable() && CastChecks.permitted(this, head) && switch (rule) {
            case HEAT_BURNS_PLANTS -> part == ElementalPart.VINE;
            case HEAT_THAWS_ICE -> part == ElementalPart.ICE_SHOT;
            case COLD_FREEZES_WATER -> part == ElementalPart.WATER_SHOT && bPlayer.canIcebend()
                    && !TempBlock.occupied(tip, Material.ICE.createBlockData());
            default -> false;
        };
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location where) {
        if (!accepts(rule, source, where)) return false;
        if (rule == Reaction.HEAT_BURNS_PLANTS) { remove(); return true; }
        boolean ice = rule == Reaction.COLD_FREEZES_WATER;
        if (ice && TempBlock.occupied(tip, Material.ICE.createBlockData())) return false;
        part = ice ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
        data = ice ? Material.ICE.createBlockData() : this instanceof Whip ? WATER : FALLING;
        if (showHead()) return true;
        remove();
        return false;
    }
}
