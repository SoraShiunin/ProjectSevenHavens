package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;

/** FireBlast melts an EarthBlast in flight or on its trail. Earth aims the resulting hot boulder. */
public final class MoltenSiege extends CooperativeMove {
    private static final double RANGE = 28, SHARD = .19;
    private static final int HOLD = 100;
    private static final Display.Brightness GLOW = new Display.Brightness(15, 15);
    private static final ElementalPart MOLTEN = ElementalPart.of(ElementalPart.Matter.LAVA,
            ElementalPart.State.LAUNCHED, ElementalPart.Effect.HEAT);

    private enum Step { MOVED, IMPACT, STOP }

    private static final class Rock {
        final BlockDisplay display;
        Location at;
        Vector velocity;

        Rock(BlockDisplay display, Location at) {
            this.display = display;
            this.at = at;
        }
    }

    private final DisplayMotion motion = new DisplayMotion();
    private final List<Rock> shards = new ArrayList<>();
    private final Set<UUID> struck = new HashSet<>();
    private Location center;
    private Rock rock;
    private int fragmentAge;
    private double radius = .9, distance;

    public MoltenSiege(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = contact();
        // Keep a low shot at its actual point of contact. Grow only as far as the free space permits.
        if (room(true)) return true;
        radius = .5;
        return room(true);
    }

    private boolean launchedStone(TempBlock layer) {
        return layer != null && openerCast() != null && layer.getAbility().orElse(null) == openerCast()
                && layer.isExposed();
    }

    private boolean room(boolean handoff) {
        return permitted(center) && !BlockSource.liquidStopsFire(center.getBlock())
                && !AirShield.blocksAttack(this, center)
                && CastChecks.clearBody(this, partner(), BoundingBox.of(center.toVector(), radius, radius, radius),
                        handoff ? block -> launchedStone(TempBlock.get(block))
                                || openerCast() instanceof EarthBlast shot && shot.liveLegacyStone(block) : null)
                && !isRemoved();
    }

    @Override protected boolean activate() {
        Location fire = arrival();
        if (!permitted(fire) || BlockSource.liquidStopsFire(fire.getBlock()) || !room(true)) return false;
        Vector path = center.toVector().subtract(fire.toVector());
        double length = path.length();
        return AirMovementRoute.permitted(this, partner(), fire, path)
                && !AirShield.blocksAttack(this, fire, center)
                && (length < .001 || openerCast() instanceof EarthBlast shot && shot.liveLegacyStone(center.getBlock())
                        && AirMovementRoute.clearFromSource(this, partner(), center, path.clone().multiply(-1), .001)
                        || BlockSource.clearAim(fire, path.normalize(), length, this::launchedStone))
                && !isRemoved();
    }

    private boolean permitted(Location at) {
        Player other = partner();
        return CastChecks.permitted(this, at) && (other == null || other == player
                || other.getWorld() == at.getWorld() && !RegionProtection.isRegionProtected(other, at, this)) && !isRemoved();
    }

    private void prompt(String text) {
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TITLE, text), player);
    }

    // EarthBlast retires its own moving block on commit. Recheck the real clearance before spawning.
    private boolean form() {
        if (!room(false)) return false;
        BlockDisplay display = MovingBlock.spawn(this, center, Material.MAGMA_BLOCK.createBlockData(), (float) (radius * 2));
        if (display == null) return false;
        rock = new Rock(display, center);
        if (!room(false) || !display.isValid()) return false;
        display.setBrightness(GLOW);
        center.getWorld().playSound(center, Sound.BLOCK_LAVA_POP, 1, .6f);
        center.getWorld().spawnParticle(Particle.FLAME, center, 32, radius * .7, radius * .7, radius * .7, .045);
        return true;
    }

    @Override protected boolean acceptsPunch(Player actor) {
        return actor == player && rock != null && rock.velocity == null;
    }

    @Override protected void trigger(Player actor) {
        if (!room(false) || !rock.display.isValid()) { remove(); return; }
        Location aim = BlockSource.projectileAim(player, RANGE, .55, this::enemy);
        if (aim == null || isRemoved() || aim.getWorld() != center.getWorld() || aim.distanceSquared(center) < .001) return;
        rock.velocity = aim.toVector().subtract(center.toVector()).normalize();
        motion.launched();
        center.getWorld().playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1, .65f);
        prompt("Launched");
    }

    @Override protected void advance(int tick) {
        if (!shards.isEmpty()) { scatter(); return; }
        if (rock == null) {
            if (!form()) { remove(); return; }
        } else if (rock.velocity != null) { fly(); return; }
        else if (!room(false) || !rock.display.isValid()) { remove(); return; }
        int left = HOLD + 1 - tick;
        if (left <= 0) { remove(); return; }
        if (left % 10 == 0) prompt("Aim and punch to launch · " + ((left + 19) / 20) + "s");
        center.getWorld().spawnParticle(Particle.LAVA, center.clone().add(0, radius, 0), 1, .4, .04, .4, 0);
    }

    /** A guard consumes the shot without triggering its impact. */
    private Step travel(Rock piece, Vector delta, double radius, double damage) {
        if (!piece.display.isValid() || !permitted(piece.at)
                || !CastChecks.clearBody(this, partner(), BoundingBox.of(piece.at.toVector(), radius, radius, radius), null)
                || isRemoved()) return Step.STOP;
        int samples = Math.max(1, (int) Math.ceil(delta.length() / .18));
        Vector step = delta.clone().multiply(1d / samples);
        for (int i = 0; i < samples; i++) {
            Location next = piece.at.clone().add(step);
            if (!permitted(next) || !BlockSource.loaded(next.clone().subtract(radius, radius, radius))
                    || !BlockSource.loaded(next.clone().add(radius, radius, radius))
                    || !BlockSource.loaded(next.clone().add(radius, 0, -radius))
                    || !BlockSource.loaded(next.clone().add(-radius, 0, radius))) return Step.STOP;
            if (!AirMovementRoute.clear(this, partner(), piece.at, step, radius))
                return !isRemoved() && AirMovementRoute.permitted(this, partner(), piece.at, step) ? Step.IMPACT : Step.STOP;
            if (isRemoved() || AirShield.blocksAttack(this, piece.at, next)
                    || ContactFields.intercept(this, next, MOLTEN, delta) || isRemoved()
                    || BlockSource.liquidStopsFire(next.getBlock())) return Step.STOP;
            Location previous = piece.at;
            piece.at = next;
            for (var body : ProjectileContact.between(this, previous, next, radius)) {
                if (!(body instanceof LivingEntity target) || struck.contains(target.getUniqueId()) || !enemy(target)
                        || AirShield.blocksAttack(this, target.getLocation())) continue;
                if (isRemoved()) return Step.STOP;
                struck.add(target.getUniqueId());
                DamageHandler.damageEntityConfirmed(target, damage, this);
                return Step.IMPACT;
            }
        }
        if (!MovingBlock.move(this, piece.display, piece.at, motion.due())) return Step.STOP;
        piece.at.getWorld().spawnParticle(Particle.FLAME, piece.at, piece == rock ? 8 : 2, radius * .55,
                radius * .55, radius * .55, .01);
        return Step.MOVED;
    }

    private void fly() {
        Step result = travel(rock, rock.velocity.clone().multiply(.8), radius, 6);
        if (isRemoved()) return;
        if (result == Step.STOP) { remove(); return; }
        distance += .8;
        if (result == Step.MOVED && distance < RANGE) return;
        Location impact = rock.at;
        rock.display.remove();
        rock = null;
        if (!permitted(impact)) { remove(); return; }
        impact.getWorld().playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, .95f, .85f);
        var magma = Material.MAGMA_BLOCK.createBlockData();
        impact.getWorld().spawnParticle(Particle.BLOCK, impact, 42, .6, .6, .6, .08, magma);
        impact.getWorld().spawnParticle(Particle.FLAME, impact, 27, .38, .38, .38, .09);
        for (int i = 0; i < 8 && !isRemoved(); i++) {
            BlockDisplay chip = MovingBlock.spawn(this, impact, magma, (float) (SHARD * 2));
            if (chip == null) continue;
            Rock shard = new Rock(chip, impact);
            shards.add(shard);
            chip.setBrightness(GLOW);
            double angle = i * Math.PI / 4;
            shard.velocity = new Vector(.39 * Math.cos(angle), i % 2 == 0 ? .12 : .27, .39 * Math.sin(angle));
        }
        motion.launched();
        if (shards.isEmpty()) remove();
    }

    private void scatter() {
        if (++fragmentAge > 14) { remove(); return; }
        for (Rock shard : List.copyOf(shards)) {
            Step result = travel(shard, shard.velocity, SHARD, 2.5);
            if (isRemoved()) return;
            if (result == Step.MOVED) {
                shard.velocity.multiply(.97).subtract(new Vector(0, .045, 0));
            } else {
                shards.remove(shard);
                shard.display.remove();
            }
        }
        if (shards.isEmpty()) remove();
    }

    @Override public Location getLocation() {
        if (rock != null) return rock.at.clone();
        if (shards != null && !shards.isEmpty()) return shards.getFirst().at.clone();
        return center == null ? super.getLocation() : center.clone();
    }

    @Override protected void cleanup() {
        if (rock != null) rock.display.remove();
        for (Rock shard : shards) shard.display.remove();
        shards.clear();
    }
}
