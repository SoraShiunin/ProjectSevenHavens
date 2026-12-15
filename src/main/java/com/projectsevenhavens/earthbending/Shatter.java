package com.projectsevenhavens.earthbending;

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

    public Shatter(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!Reaction.EARTH_FRACTURE.enabled()) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2200));
            range = CastChecks.number(CONFIG + "Range", 8, 1, 16);
            duration = CastChecks.ticks(CONFIG + "Duration", 650, 40);
            origin = GeneralMethods.getBendingEye(player);
            look = origin.getDirection();
            var hit = BlockSource.aimed(player, range);
            var cover = hit == null ? List.<TempBlock>of() : patch(hit);
            if (hit != null && cover.isEmpty() && origin.distanceSquared(hit.getLocation().add(.5,.5,.5)) < 1) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!Reaction.EARTH_FRACTURE.enabled() || !CastChecks.pay(this)) { remove(); return; }
            bPlayer.addCooldown(this);
            ExplosionDebris debris = null;
            Location broken = null;
            for (TempBlock layer : cover) {
                if (isRemoved() || !Reaction.EARTH_FRACTURE.enabled()) return;
                Block block = layer.getBlock();
                if (eligible(block) != layer) continue;
                var surface = layer.surface();
                var data = block.getBlockData();
                if (layer.releaseSurface(surface)) {
                    block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(.5,.5,.5), 14, .3,.3,.3, 0, data);
                    if (!block.getBlockData().equals(data)) {
                        if (debris == null) {
                            broken = hit.getLocation().add(.5,.5,.5);
                            debris = new ExplosionDebris(this, broken, data.getMaterial());
                        }
                        debris.changed(block, data);
                    }
                }
            }
            if (!isRemoved()) {
                playEarthbendingSound(origin);
                ContactFields.publish(this, List.of(origin), range);
                if (debris != null && !AirShield.blocksAttack(this, broken)) debris.emit();
            }
        });
    }

    private TempBlock eligible(Block cell) {
        TempBlock layer = TempBlock.get(cell);
        if (layer == null || !layer.surface().solidEarth() || layer.surface().state() != ElementalPart.State.SETTLED
                || !isEarthbendable(cell) || !CastChecks.permitted(this, cell.getLocation())) return null;
        return layer.isExposed() ? layer : null;
    }

    private List<TempBlock> patch(Block anchor) {
        List<TempBlock> found = new ArrayList<>();
        if (eligible(anchor) == null) return found;
        boolean alongZ = Math.abs(look.getZ()) >= Math.abs(look.getX());
        for (int dy = -1; dy <= 1; dy++) for (int w = -1; w <= 1; w++) {
            Location pos = anchor.getLocation().add(alongZ ? w : 0, dy, alongZ ? 0 : w);
            if (!BlockSource.loaded(pos)) continue;
            Block block = pos.getBlock();
            TempBlock layer = eligible(block);
            if (layer == null) continue;
            Vector line = pos.add(.5,.5,.5).toVector().subtract(origin.toVector());
            if (line.lengthSquared() < .001) continue;
            Vector ray = line.normalize();
            var face = org.bukkit.util.BoundingBox.of(block).rayTrace(origin.toVector(), ray, range);
            if (face != null && BlockSource.clearAim(origin, ray,
                    Math.max(0, face.getHitPosition().distance(origin.toVector()) - .001), null)) found.add(layer);
        }
        return found;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        if (reaction != Reaction.EARTH_FRACTURE || !CastChecks.maintain(this, false)) return false;
        Vector delta = where.toVector().subtract(origin.toVector());
        return delta.lengthSquared() < .01 || delta.normalize().dot(look) >= .78;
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
        if (getRunningTicks() >= duration || !Reaction.EARTH_FRACTURE.enabled() || !CastChecks.maintain(this, false)) {
            remove();
            return;
        }
        if (getRunningTicks() % 3 == 0) origin.getWorld().spawnParticle(Particle.CRIT,
                origin.clone().add(look.clone().multiply(1.3)), 7, .45, .35, .45, 0);
    }

    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FRACTURE; }
    @Override public String getName() { return "Shatter"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
