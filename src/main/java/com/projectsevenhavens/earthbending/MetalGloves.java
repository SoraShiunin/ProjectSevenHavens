package com.projectsevenhavens.earthbending;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;

/** Alternate throwing hands. Sneaking catches a victim at contact, not when the glove is fired. */
public final class MetalGloves extends MetalVolley {
    private static final Set<UUID> LEFT = new HashSet<>();
    private static final String THROW = "MetalGloves Throw";
    private long nextThrow;

    public MetalGloves(Player player, boolean counter) {
        super(player);
        firstShot(counter ? this::counter : this::fire);
    }

    static void input(Player player, boolean counter) {
        MetalGloves existing = getAbility(player, MetalGloves.class);
        if (existing == null) new MetalGloves(player, counter);
        else existing.input(counter ? existing::counter : existing::fire);
    }

    static void forget(Player player) { LEFT.remove(player.getUniqueId()); }
    static void clearHands() { LEFT.clear(); }

    private boolean fire() {
        if (shots.size() >= 2 || getRunningTicks() < nextThrow || bPlayer.isOnCooldown(THROW)) return false;
        MetalSupply iron = MetalSupply.ingot(player);
        if (iron == null) return false;
        boolean left = LEFT.contains(player.getUniqueId());
        Location eye = GeneralMethods.getBendingEye(player);
        Vector side = CastChecks.horizontal(player).crossProduct(new Vector(0, 1, 0));
        Location hand = player.getLocation().add(0, .8, 0).add(side.multiply(left ? -.5 : .5));
        if (!SourceExit.clear(this, eye, hand, getCollisionRadius())) return false;
        double reach = Math.clamp(Wilds.number(this, "range", 20), 1, 40);
        Location aim = BlockSource.projectileAim(player, reach, .5,
                living -> !(living instanceof ArmorStand) && Wilds.hostile(this, living));
        if (aim == null || aim.distanceSquared(hand) < 1e-6) return false;
        Glove glove = new Glove(hand, aim.toVector().subtract(hand.toVector()), reach);
        if (!launch(List.of(glove), iron, !paid, Wilds.number(this, "throw-cost", 8))) return false;
        if (left) LEFT.remove(player.getUniqueId()); else LEFT.add(player.getUniqueId());
        int delay = Math.clamp(Wilds.ticks(this, "throw-cooldown", 20), 0, 2400);
        nextThrow = getRunningTicks() + delay;
        if (delay > 0) bPlayer.addCooldown(THROW, delay * 50L);
        return true;
    }

    private static final double COUNTER_COS = Math.cos(Math.toRadians(35));

    private double alignment(MetalGloves other, Glove glove, Location eye) {
        if (other.player == player || !glove.live() || glove.returning || glove.at.getWorld() != eye.getWorld()) return -1;
        Vector offset = glove.at.toVector().subtract(eye.toVector());
        double distance = offset.lengthSquared();
        if (distance < 1e-8 || distance > 64 || glove.direction.dot(offset) >= 0) return -1;
        double cosine = eye.getDirection().dot(offset) / Math.sqrt(distance);
        if (cosine < COUNTER_COS || !Wilds.hostile(this, other.player)
                || !CastChecks.permitted(other, glove.at) || !CastChecks.permitted(this, glove.at)
                || !SourceExit.clear(this, eye, glove.at, .1) || !glove.live() || glove.returning) return -1;
        return cosine;
    }

    private boolean counter() {
        MetalSupply iron = MetalSupply.ingot(player);
        if (iron == null) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        MetalGloves incoming = null;
        Glove selected = null;
        double best = -1, nearest = Double.POSITIVE_INFINITY;
        for (MetalGloves other : List.copyOf(getAbilities(MetalGloves.class))) {
            for (Head head : List.copyOf(other.shots)) {
                if (!(head instanceof Glove glove)) continue;
                double aim = alignment(other, glove, eye);
                if (aim < 0) continue;
                double distance = eye.distanceSquared(glove.at);
                if (aim > best + 1e-9 || Math.abs(aim - best) <= 1e-9 && distance < nearest) {
                    incoming = other;
                    selected = glove;
                    best = aim;
                    nearest = distance;
                }
            }
        }
        if (selected == null) return false;
        Location point = selected.at.clone();
        if (!mayBreak(incoming, point) || !bPlayer.canBend(this)
                || alignment(incoming, selected, GeneralMethods.getBendingEye(player)) < 0
                || !selected.at.equals(point) || !iron.commit(this, !paid, 0)) return false;
        paid = true;
        selected.close();
        selected.chips(7);
        point.getWorld().playSound(point, Sound.BLOCK_CHAIN_BREAK, .4f, 1.6f);
        return true;
    }

    private final class Glove extends Head {
        private LivingEntity caught;
        private boolean returning;

        Glove(Location hand, Vector heading, double reach) {
            super(hand, heading, reach, 1.2, Material.IRON_BLOCK, 2);
        }

        @Override void draw(Location anchor) {
            if (!model.piece(0, anchor, material, direction, .36, .34, .3)) chips(2);
            Location cuff = anchor.clone().subtract(direction.clone().multiply(.16));
            model.piece(1, cuff, Material.POLISHED_ANDESITE, direction, .29, .29, .12);
        }

        @Override boolean hit(Entity entity) {
            LivingEntity target = (LivingEntity) entity;
            if (player.isSneaking() && !target.hasMetadata("BendingMovementImmunity")
                    && !MovementHandler.isStopped(target) && !target.isInsideVehicle()) {
                caught = target;
                returning = true;
                return retrieve();
            }
            Location before = target.getLocation();
            double damage = Math.clamp(Wilds.number(MetalGloves.this, "damage", 1), 0, 100);
            if (DamageHandler.rapidDamage(target, damage, MetalGloves.this) && live()
                    && Wilds.hostile(MetalGloves.this, target) && before.getWorld() == target.getWorld()
                    && before.distanceSquared(target.getLocation()) < .000001)
                CastChecks.move(MetalGloves.this, target, new Vector());
            chips(5);
            return false;
        }

        @Override void blocked(Location point) { chips(5); }

        @Override boolean limit() {
            returning = true;
            return retrieve();
        }

        @Override boolean step() {
            double distance = player.getLocation().distance(at);
            if (distance > range + 5) { chips(5); return false; }
            if (distance > range) returning = true;
            return returning ? retrieve() : super.step();
        }

        private boolean retrieve() {
            if (!player.isSneaking()) { chips(5); return false; }
            Location eye = GeneralMethods.getBendingEye(player);
            Location goal = eye.clone().add(eye.getDirection().multiply(1.5));
            if (caught != null) {
                if (!Wilds.hostile(MetalGloves.this, caught)) return false;
                Location center = caught.getBoundingBox().getCenter().toLocation(caught.getWorld());
                if (center.distanceSquared(at) > 25 || !follow(center)) return false;
            }
            Vector delta = goal.toVector().subtract(at.toVector());
            if (delta.lengthSquared() < 1) {
                if (caught != null) CastChecks.move(MetalGloves.this, caught, new Vector());
                return false;
            }
            direction = delta.normalize();
            if (caught == null) {
                if (!follow(at.clone().add(direction.clone().multiply(speed)))) return false;
            } else if (!CastChecks.move(MetalGloves.this, caught, direction.clone().multiply(.6))) return false;
            if (!live()) return false;
            draw(at);
            return true;
        }

        private boolean follow(Location to) {
            if (!SourceExit.clear(MetalGloves.this, at, to, getCollisionRadius())
                    || AirShield.blocksAttack(MetalGloves.this, at, to) || !live()) return false;
            Vector motion = to.toVector().subtract(at.toVector());
            int samples = Math.max(1, (int) Math.ceil(motion.length() / .18));
            for (int step = 1; step <= samples; step++) {
                Location point = at.clone().add(motion.clone().multiply(step / (double) samples));
                if (reactAt(point, ElementalPart.METAL_SHOT, motion) || !live()) return false;
            }
            at = to;
            return true;
        }
    }

    @Override boolean advance() { return !shots.isEmpty() || getRunningTicks() < nextThrow; }
    @Override void finish() {
        if (paid && getCooldown() > 0) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "MetalGloves"; }
    @Override public double getCollisionRadius() { return .18; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 0); }
}
