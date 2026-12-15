package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.wilds.Wilds;

/** Charge an exposed patch, then deliver one grounded radial impulse. The rising caps are cosmetic. */
public final class EarthLaunch extends StoneCast {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private record Rising(Location base, BlockDisplay model) {}
    private final List<Rising> rocks = new ArrayList<>();
    private final List<BlockDisplay> chargePieces = new ArrayList<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("CancelCooldown") private int cancelTicks;
    @Attribute(Attribute.CHARGE_DURATION) private int chargeTicks;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.KNOCKBACK) private double horizontal;
    @Attribute(Attribute.KNOCKUP) private double vertical;
    private final int hold;
    private long fired;
    private Block source;
    private EarthLayers.Source snapshot;
    private boolean ready, charging;

    public EarthLaunch(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, 6000);
        cancelTicks = Wilds.ticks(this, "cancel-cooldown", 120);
        chargeTicks = Wilds.ticks(this, "charge", 60);
        hold = Math.clamp(Wilds.ticks(this, "hold-duration", 240), 1, 12000);
        radius = Wilds.number(this, "radius", 2.5);
        damage = Wilds.number(this, "damage", 5);
        horizontal = Wilds.number(this, "horizontal-force", 1);
        vertical = Wilds.number(this, "vertical-force", .8);
        open(this::prepare);
    }

    private boolean exposed(Block ground) {
        if (!EarthColumnGuard.canCaptureDrySource(this, ground) || !ground.getType().isSolid()) return false;
        Block above = ground.getRelative(BlockFace.UP);
        return EarthColumnGuard.canReadDryCell(this, above) && above.isPassable();
    }

    private boolean prepare() {
        // This is a fixed rupture site, never a search for a different nearby target.
        source = EarthAim.target(player, 8);
        if (source == null || !exposed(source)) return false;
        snapshot = new EarthLayers.Source(source);
        origin = source.getLocation().add(.5, 1.1, .5);
        start(false);
        if (!valid() || !source.equals(EarthAim.target(player, 8))) return false;
        charging = true;
        dust(origin, 14, .6, .1);
        return true;
    }

    private boolean valid() {
        return selected() && origin.getWorld() == player.getWorld() && getRunningTicks() <= hold
                && player.getLocation().distanceSquared(origin) <= 16 * 16
                && exposed(source) && snapshot.matches(source) && CastChecks.permitted(this, origin);
    }

    private double strength() { return Math.clamp(getRunningTicks() / (double) Math.max(1, chargeTicks), 0, 1); }

    private void dust(Location at, int amount, double width, double height) {
        if (CastChecks.permitted(this, at))
            at.getWorld().spawnParticle(Particle.BLOCK, at, amount, width, height, width, .015, snapshot.data());
    }

    private void charge() {
        double fraction = strength();
        if (fraction >= 1 && !ready) {
            ready = true;
            origin.getWorld().spawnParticle(Particle.CRIT, origin, 6, .25, .25, .25, .02);
            sound(origin, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .6f, .6f);
        }
        if (getRunningTicks() % 5 == 0) SourceFocus.earth(player, source, source.getType());
        if (getRunningTicks() % 2 == 0) {
            double reach = Math.clamp(radius, .1, 16);
            // Keep the growing charge readable without spraying the entire ring every tick.
            for (int i = 0; i < 8 && !isRemoved(); i++) {
                double angle = Math.PI * i / 4 + getRunningTicks() * .025;
                Location rim = origin.clone().add(reach * Math.cos(angle), 0, reach * Math.sin(angle));
                if (!ready && unobstructed(origin, rim)) dust(rim, 1 + (int) (fraction * 2), .08, .05 + fraction * .15);
            }
            if (!ready) dust(origin, 3 + (int) (fraction * 6), reach * .35, .05);
        }
        if (getRunningTicks() % DisplayMotion.TICKS != 0) return;
        for (int i = 0; i < 5 && !isRemoved(); i++) {
            double angle = i * Math.PI * .4 + getRunningTicks() * .11;
            Location at = origin.clone().add(Math.cos(angle) * .32, .03 + (.1 + .06 * Math.sin(angle * 2)) * fraction,
                    Math.sin(angle) * .32);
            if (i == chargePieces.size()) {
                BlockDisplay chip = show(at, snapshot.data(), .12f);
                if (chip == null) break;
                chargePieces.add(chip);
            } else if (!MovingBlock.move(this, chargePieces.get(i), at,
                    displayMotion.position(i, chargePieces.get(i), at))) {
                hide(chargePieces.remove(i));
                break;
            }
        }
    }

    void release() {
        input(() -> {
            if (committed || !charging) return;
            if (!player.isSneaking() || !valid()
                    || !DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), source, 18)) {
                remove();
                return;
            }
            charging = false;
            if (!pay()) { remove(); return; }
            fired = getCurrentTick();
            for (BlockDisplay display : chargePieces) hide(display);
            chargePieces.clear();
            bPlayer.addCooldown(this);
            if (isRemoved() || !exposed(source) || !snapshot.matches(source)) { remove(); return; }
            double reach = Math.clamp(radius, .1, 16);
            double charge = strength();
            dust(origin, 38, reach * .6, .4);
            sound(origin, Sound.BLOCK_DRIPSTONE_BLOCK_BREAK, 1, .6f);
            Set<Block> shown = new HashSet<>();
            boolean shocked = false;
            for (var body : origin.getWorld().getNearbyEntities(origin, reach, reach, reach)) {
                if (isRemoved()) return;
                if (!(body instanceof LivingEntity target) || !Wilds.hostile(this, target)
                        || !ProjectileContact.overlapsSphere(origin, reach, target.getBoundingBox())) continue;
                Location feet = target.getLocation();
                if (Math.abs(feet.getY() - origin.getY()) >= 1.4 || AirShield.blocksAttack(this, feet)
                        || !unobstructed(origin.clone().add(0, .2, 0),
                        feet.clone().add(0, target.getHeight() * .85, 0))) continue;
                Block ground = contact(target);
                if (ground == null) continue;
                double power = .2 + .8 * charge;
                Vector push = feet.toVector().subtract(origin.toVector()).setY(0);
                if (push.lengthSquared() > .01) push.normalize().multiply(Math.clamp(horizontal, 0, 4) * power);
                else push.zero();
                push.setY(Math.clamp(vertical, 0, 3) * (.25 + .75 * charge));
                if (!DamageHandler.damageEntityConfirmed(target, Math.clamp(damage, 0, 100) * power, this)
                        || isRemoved() || !impulse(target, feet, push)) continue;
                shocked = true;
                if (charge < .8 || shown.size() >= 32 || !exposed(ground) || !shown.add(ground)) continue;
                Location base = ground.getLocation().add(.5, .5, .5);
                BlockDisplay block = show(base, ground.getBlockData(), 1);
                if (block != null) rocks.add(new Rising(base, block));
            }
            if (shocked && !isRemoved() && !AirShield.blocksAttack(this, origin))
                ExplosionDebris.burst(this, origin, snapshot.data().getMaterial());
        });
    }

    @Override public void progress() {
        if (!committed) {
            if (!player.isSneaking() || !valid()) remove();
            else charge();
            return;
        }
        long age = getCurrentTick() - fired;
        if (age >= 14 || !CastChecks.maintain(this, false)) { remove(); return; }
        double rise = 1.2 * (age <= 6 ? age / 6d : (14 - age) / 8d);
        for (int i = 0; i < rocks.size(); i++) {
            Rising rock = rocks.get(i);
            Location next = rock.base.clone().add(0, rise, 0);
            boolean draw = age % DisplayMotion.TICKS == 0 && displayMotion.position(i, rock.model, next);
            if (!CastChecks.permitted(this, rock.base) || !MovingBlock.move(this, rock.model, next, draw)) {
                remove();
                return;
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        boolean cancelled = charging && !committed && CastChecks.active(this);
        super.remove();
        if (cancelled) bPlayer.addCooldown(getName(), Math.clamp(cancelTicks, 0, 12000) * 50L);
    }

    @Override public String getName() { return "EarthLaunch"; }
    @Override public long getCooldown() { return cooldown; }
}
