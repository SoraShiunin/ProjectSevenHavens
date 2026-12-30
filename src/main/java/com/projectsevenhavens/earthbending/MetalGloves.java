package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        var decision487 = BloodGate.MetalGloves_fire_decision1.observe(BloodRules.finalgauntlet_glove(true, shots.size(), getRunningTicks(), nextThrow));
        if (decision487.probe == 2) decision487 = decision487.observe(bPlayer.isOnCooldown(THROW));
        if (decision487.accept()) return false;
        MetalSupply iron = MetalSupply.ingot(player);
        if (iron == null) return false;
        boolean left = LEFT.contains(player.getUniqueId());
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = CastChecks.horizontal(player);
        Location hand = player.getLocation();
        double[] xyz = new double[3];
        BloodRules.ore_hand(left, hand.getX(), hand.getY(), hand.getZ(), forward.getX(), forward.getY(), forward.getZ(), xyz);
        hand.setX(xyz[0]); hand.setY(xyz[1]); hand.setZ(xyz[2]);
        if (!SourceExit.clear(this, eye, hand, getCollisionRadius())) return false;
        double reach = Math.clamp(Wilds.number(this, "range", BloodTuning.Wilds_MetalGloves_Range), GLOVE_MIN_REACH, GLOVE_MAX_REACH);
        Location aim = BlockSource.projectileAim(player, reach, GLOVE_AIM_RADIUS,
                living -> !(living instanceof ArmorStand) && Wilds.hostile(this, living));
        var gate802 = BloodGate.MetalGloves_fire_gate1.observe(aim == null);
        if (gate802.probe == 2) gate802 = gate802.observe(aim.distanceSquared(hand) < MOTION_TOLERANCE_SQ);
        if (gate802.accept()) return false;
        Glove glove = new Glove(hand, aim.toVector().subtract(hand.toVector()), reach);
        if (!launch(List.of(glove), iron, !paid, Wilds.number(this, "throw-cost", BloodTuning.Wilds_MetalGloves_ThrowCost))) return false;
        if (left) LEFT.remove(player.getUniqueId()); else LEFT.add(player.getUniqueId());
        int delay = Wilds.ticks(this, "throw-cooldown", BloodTuning.Wilds_MetalGloves_ThrowCooldown);
        long[] clock = new long[1];
        long millis = BloodRules.ore_delay(true, getRunningTicks(), delay, clock);
        nextThrow = clock[0];
        if (millis > 0) bPlayer.addCooldown(THROW, millis);
        return true;
    }

    private static final double COUNTER_COS = Math.cos(Math.toRadians(35));

    private double alignment(MetalGloves other, Glove glove, Location eye) {
        var gate803 = BloodGate.MetalGloves_alignment_gate1.observe(other.player == player);
        if (gate803.probe == 2) gate803 = gate803.observe(glove.live());
        if (gate803.probe == 3) gate803 = gate803.observe(glove.returning);
        if (gate803.probe == 4) gate803 = gate803.observe(glove.at.getWorld() != eye.getWorld());
        if (gate803.accept()) return -1;
        Vector offset = glove.at.toVector().subtract(eye.toVector());
        Vector direction = glove.direction;
        Vector aim = eye.getDirection();
        double cosine = BloodRules.finalgauntlet_incoming(offset.getX(), offset.getY(), offset.getZ(),
                direction.getX(), direction.getY(), direction.getZ(), aim.getX(), aim.getY(), aim.getZ(), COUNTER_COS);
        var gate804 = BloodGate.MetalGloves_alignment_gate2.observe(cosine < 0);
        if (gate804.probe == 2) gate804 = gate804.observe(Wilds.hostile(this, other.player));
        if (gate804.probe == 3) gate804 = gate804.observe(CastChecks.permitted(other, glove.at));
        if (gate804.probe == 4) gate804 = gate804.observe(CastChecks.permitted(this, glove.at));
        if (gate804.probe == 5) gate804 = gate804.observe(SourceExit.clear(this, eye, glove.at, .1));
        if (gate804.probe == 6) gate804 = gate804.observe(glove.live());
        if (gate804.probe == 7) gate804 = gate804.observe(glove.returning);
        if (gate804.accept()) return -1;
        return cosine;
    }

    private boolean counter() {
        MetalSupply iron = MetalSupply.ingot(player);
        if (iron == null) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        MetalGloves incoming = null;
        Glove selected = null;
        double[] score = {-1, Double.POSITIVE_INFINITY};
        for (MetalGloves other : List.copyOf(getAbilities(MetalGloves.class))) {
            for (Head head : List.copyOf(other.shots)) {
                if (!(head instanceof Glove glove)) continue;
                double aim = alignment(other, glove, eye);
                if (aim < 0) continue;
                double distance = eye.distanceSquared(glove.at);
                if (BloodRules.ore_counter(aim, distance, score)) {
                    incoming = other;
                    selected = glove;
                }
            }
        }
        if (selected == null) return false;
        Location point = selected.at.clone();
        var gate805 = BloodGate.MetalGloves_counter_gate1.observe(mayBreak(incoming, point));
        if (gate805.probe == 2) gate805 = gate805.observe(bPlayer.canBend(this));
        if (gate805.probe == 3) gate805 = gate805.observe(alignment(incoming, selected, GeneralMethods.getBendingEye(player)) < 0);
        if (gate805.probe == 4) gate805 = gate805.observe(selected.at.equals(point));
        if (gate805.probe == 5) gate805 = gate805.observe(iron.commit(this, !paid, 0));
        if (gate805.accept()) return false;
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
            super(hand, heading, reach, GLOVE_SPEED, Material.IRON_BLOCK, 2);
        }

        @Override void draw(Location anchor) {
            if (!model.piece(0, anchor, material, direction, .36, .34, .3)) chips(2);
            Location cuff = anchor.clone().subtract(direction.clone().multiply(.16));
            model.piece(1, cuff, Material.POLISHED_ANDESITE, direction, .29, .29, .12);
        }

        @Override boolean hit(Entity entity) {
            LivingEntity target = (LivingEntity) entity;
            boolean sneak = player.isSneaking();
            var decision488 = BloodGate.MetalGloves_hit_decision1.observe(sneak);
            if (decision488.probe == 2) decision488 = decision488.observe(target.hasMetadata("BendingMovementImmunity"));
            boolean immune = decision488.accept();
            var decision489 = BloodGate.MetalGloves_hit_decision2.observe(sneak);
            if (decision489.probe == 2) decision489 = decision489.observe(immune);
            if (decision489.probe == 3) decision489 = decision489.observe(MovementHandler.isStopped(target));
            boolean stopped = decision489.accept();
            if (BloodRules.ore_catch(sneak, immune, stopped, sneak && !immune && !stopped && target.isInsideVehicle())) {
                caught = target;
                returning = true;
                return retrieve();
            }
            Location before = target.getLocation();
            double damage = Math.clamp(Wilds.number(MetalGloves.this, "damage", BloodTuning.Wilds_MetalGloves_Damage), 0, GLOVE_MAX_DAMAGE);
            var liveBranch354 = BloodGate.MetalGloves_hit_branch1.observe(DamageHandler.rapidDamage(target, damage, MetalGloves.this));
            if (liveBranch354.probe == 2) liveBranch354 = liveBranch354.observe(live());
            if (liveBranch354.probe == 3) liveBranch354 = liveBranch354.observe(Wilds.hostile(MetalGloves.this, target));
            if (liveBranch354.probe == 4) liveBranch354 = liveBranch354.observe(before.getWorld() == target.getWorld());
            if (liveBranch354.probe == 5) liveBranch354 = liveBranch354.observe(before.distanceSquared(target.getLocation()) < MOTION_TOLERANCE_SQ);
            if (liveBranch354.accept())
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
            int leg = BloodRules.rocks_glove(distance, range, returning);
            if (leg < 0) { chips(5); return false; }
            returning = leg == 1;
            return returning ? retrieve() : super.step();
        }

        private boolean retrieve() {
            if (BloodGate.MetalGloves_sneakEdge.observe(player.isSneaking()).accept()) { chips(5); return false; }
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            if (caught != null) {
                if (!Wilds.hostile(MetalGloves.this, caught)) return false;
                Location center = caught.getBoundingBox().getCenter().toLocation(caught.getWorld());
                var gate806 = BloodGate.MetalGloves_retrieve_gate1.observe(center.distanceSquared(at) > GLOVE_TETHER_SQ);
                if (gate806.probe == 2) gate806 = gate806.observe(follow(center));
                if (gate806.accept()) return false;
            }
            double[] course = new double[6];
            if (!BloodRules.ore_return(eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(),
                    at.getX(), at.getY(), at.getZ(), speed, caught != null, course)) {
                if (caught != null) CastChecks.move(MetalGloves.this, caught, new Vector());
                return false;
            }
            direction = new Vector(course[0], course[1], course[2]);
            Vector travel = new Vector(course[3], course[4], course[5]);
            if (caught == null) {
                if (!follow(at.clone().add(travel))) return false;
            } else if (!CastChecks.move(MetalGloves.this, caught, travel)) return false;
            if (!live()) return false;
            draw(at);
            return true;
        }

        private boolean follow(Location to) {
            var gate807 = BloodGate.MetalGloves_follow_gate1.observe(SourceExit.clear(MetalGloves.this, at, to, getCollisionRadius()));
            if (gate807.probe == 2) gate807 = gate807.observe(AirShield.blocksAttack(MetalGloves.this, at, to));
            if (gate807.probe == 3) gate807 = gate807.observe(live());
            if (gate807.accept()) return false;
            double[] path = new double[32 * 3]; // caught center stays within five blocks
            int samples = BloodRules.ore_follow(at.getX(), at.getY(), at.getZ(), to.getX(), to.getY(), to.getZ(), path);
            if (samples == 0) return false;
            Vector motion = new Vector(path[0], path[1], path[2]);
            for (int step = 1; step <= samples; step++) {
                Location point = at.clone();
                point.setX(path[step*3]); point.setY(path[step*3+1]); point.setZ(path[step*3+2]);
                var gate808 = BloodGate.MetalGloves_follow_gate2.observe(reactAt(point, ElementalPart.METAL_SHOT, motion));
                if (gate808.probe == 2) gate808 = gate808.observe(live());
                if (gate808.accept()) return false;
            }
            at = to;
            return true;
        }
    }

    @Override boolean advance() {
        int count = shots.size();
        return BloodRules.finalgauntlet_glove(false, count, count == 0 ? getRunningTicks() : 0, nextThrow);
    }
    @Override void finish() {
        var effectGate135 = BloodGate.MetalGloves_finish_effect1.observe(paid);
        if (effectGate135.probe == 2) effectGate135 = effectGate135.observe(getCooldown() > 0);
        if (effectGate135.accept()) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "MetalGloves"; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.MetalGloves.getCollisionRadius; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.MetalGloves.getCooldown); }
}
