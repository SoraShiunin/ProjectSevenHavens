package com.projectsevenhavens.team;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

/** Surge carries the earth shot downhill. Only the supporting soil changes, never an occupied cell. */
public final class Slurry extends CooperativeMove {
    private static final ElementalPart SLURRY = ElementalPart.of(ElementalPart.Matter.EARTH,
            ElementalPart.State.LAUNCHED, ElementalPart.Effect.WET);
    private record Mound(BlockDisplay cap, TempBlock soil, int until) {
        void release() {
            cap.remove();
            if (soil != null) soil.revertBlock();
        }
    }

    private TeamFront wave;
    private BlockData mud;
    private Location falling;
    private BlockDisplay drop;
    private final DisplayMotion descent = new DisplayMotion();
    private final Set<UUID> caught = new HashSet<>();
    private final ArrayDeque<Mound> mounds = new ArrayDeque<>();

    public Slurry(Player player) { super(player); }

    @Override protected boolean prepare() {
        wave = new TeamFront(this, openerDirection(), 2);
        mud = Material.MUD.createBlockData();
        return wave.allowed(contact()) && wave.allowed(arrival());
    }

    @Override protected boolean activate() {
        // Find a landing before payment. Only the falling mud travels there during the channel.
        if (!wave.step(0, 5) || !supported(wave.center())) return false;
        if (contact().getY() - wave.center().getY() > .2) falling = contact();
        return true;
    }

    private boolean supported(Location base) {
        Location under = base.clone().subtract(0, 1, 0);
        if (!wave.allowed(under)) return false;
        // TeamFront samples down in .2 steps. Mud itself is an eighth block low.
        double gap = base.getY() - GeneralMethods.collisionTop(under.getBlock(), base);
        return gap >= 0 && gap <= .33;
    }

    private boolean descend() {
        Location landing = wave.center();
        if (!supported(landing)) return false;
        if (drop == null) {
            drop = MovingBlock.spawn(this, falling, mud, .68f);
            if (drop == null) return false;
            if (isRemoved()) { drop.remove(); return false; }
            descent.launched();
            return true;
        }
        Location next = falling.clone();
        next.setY(Math.max(landing.getY(), falling.getY() - .48));
        if (!wave.clear(falling, next) || !MovingBlock.move(this, drop, next, descent.due())) return false;
        falling = next;
        falling.getWorld().spawnParticle(Particle.BLOCK, falling, 4, .18, .16, .18, .03, mud);
        if (falling.getY() <= landing.getY()) {
            drop.remove();
            drop = null;
            falling = null;
        }
        return true;
    }

    @Override protected void advance(int tick) {
        while (!mounds.isEmpty() && mounds.getFirst().until <= tick) mounds.removeFirst().release();
        if (tick > 52) { remove(); return; }
        if (falling != null) {
            if (!descend()) remove();
            return;
        }
        if (!wave.step(.32, 1) || !wave.spread((lane, base) -> surge(lane, base, tick))) {
            remove();
            return;
        }
        if (tick % 6 == 1) EarthAbility.playMudbendingSound(wave.center());
    }

    private boolean surge(int lane, Location base, int tick) {
        if (!supported(base)) return false;
        float height = (float) (1.55 - .17 * Math.abs(lane) + .13 * Math.sin(.42 * tick + lane));
        Location lip = base.clone().add(0, height - .35, 0);
        if (!wave.column(lane, base, mud, height, 1.15f, .22f)
                || reactAt(lip, SLURRY, wave.motion(.32)) || isRemoved()) return false;
        lip.getWorld().spawnParticle(Particle.BLOCK, lip, 4, .35, .29, .3, .04, mud);
        lip.getWorld().spawnParticle(Particle.SPLASH, lip, 3, .3, .22, .25, .02);
        for (var entity : ProjectileContact.between(this, base.clone().add(0, .45, 0), lip, .5)) {
            if (caught.size() >= 16 || isRemoved()) break;
            if (!(entity instanceof LivingEntity victim) || caught.contains(victim.getUniqueId())
                    || !wave.reaches(lip, victim)) continue;
            caught.add(victim.getUniqueId());
            if (victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 46, 3))
                    && wave.reaches(lip, victim)) bury(victim.getLocation(), tick);
        }
        return !isRemoved();
    }

    private void bury(Location feet, int tick) {
        Location at = feet.clone().add(0, .19, 0);
        if (!wave.allowed(at) || !at.getBlock().isPassable()) return;
        BlockDisplay cap = MovingBlock.spawn(this, at, mud, .85f);
        if (cap == null) return;
        MovingBlock.pose(cap, 1.15f, .56f, 1.15f, new Quaternionf().rotationY(.42f));
        TempBlock soil = null;
        Location under = feet.clone().subtract(0, .08, 0);
        if (wave.allowed(under)) {
            Block block = under.getBlock();
            // The real mud remains conductive for Electrify. Avoid replacing structures and leased layers.
            if (switch (block.getType()) {
                case DIRT, GRASS_BLOCK, COARSE_DIRT, PODZOL, ROOTED_DIRT -> true;
                default -> false;
            } && EarthAbility.isEarthbendable(partner(), getName(), block)
                    && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block) && !isRemoved()) {
                soil = new TempBlock(block, mud, 1200, this).setBendableSource(false).setCanSuffocate(false);
            }
        }
        Mound mound = new Mound(cap, soil, tick + 22);
        if (isRemoved()) mound.release();
        else mounds.addLast(mound);
    }

    @Override protected void cleanup() {
        if (drop != null) drop.remove();
        if (wave != null) wave.close();
        while (!mounds.isEmpty()) mounds.removeFirst().release();
    }

    @Override public Location getLocation() {
        if (falling != null) return falling.clone();
        return wave == null ? super.getLocation() : wave.center();
    }
}
