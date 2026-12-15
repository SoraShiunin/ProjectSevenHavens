package com.projectsevenhavens.firebending.lightning;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** Charge once for a volley. Each bolt owns its trajectory and can be intercepted separately. */
public final class ChargeBolt extends LightningAbility {
    private static final double STEP = .25;
    private static final ElementalPart BOLT = ElementalPart.of(ElementalPart.Matter.ELECTRICITY,
            ElementalPart.State.LAUNCHED, ElementalPart.Effect.ELECTRIC);

    private final LightningVisual visual = new LightningVisual(this);
    private final List<Spark> flying = new ArrayList<>();
    private World world;
    private int charge, remaining, steps, slot;
    private double damage, range, spreadRange;
    private long cooldown;
    private boolean paid, recovered, firing, allowJet;

    public ChargeBolt(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            allowJet = getConfig().getBoolean("Abilities.Fire.Lightning.AllowOnFireJet");
            if (!eligible() || !allowed(GeneralMethods.getBendingEye(player))) return;
            charge = Math.clamp(Wilds.ticks(this, "charge", 50), 0, 2399);
            remaining = Math.clamp(Wilds.ticks(this, "bolts", 6), 1, 64);
            steps = Math.clamp(Wilds.ticks(this, "speed", 6), 1, 32);
            damage = Math.clamp(Wilds.number(this, "damage", 1), 0, 100);
            range = Math.clamp(Wilds.number(this, "range", 26), STEP, 128);
            spreadRange = Math.clamp(Wilds.number(this, "blast-range", 13), STEP, 128);
            cooldown = Wilds.cooldown(this, 2000);
            start(false);
            if (CastChecks.active(this) && !held()) remove();
        });
    }

    private boolean eligible() {
        return bPlayer.canLightningbend() && bPlayer.canCurrentlyBendWithWeapons()
                && (allowJet || !hasAbility(player, FireJet.class));
    }

    private boolean held() {
        return world == player.getWorld() && eligible() && CastChecks.bound(this, slot) && CastChecks.maintain(this, true)
                && getRunningTicks() <= (paid ? 2400 : Math.max(200, charge + 1));
    }

    public int remaining() { return remaining; }
    public boolean ready() { return isStarted() && !isRemoved() && remaining > 0 && getRunningTicks() >= charge; }

    /** Punch fires from the right hand. Sneak release fires the rest from a common forward origin. */
    public void fire(boolean release) {
        if (firing || remaining == 0 || !CastChecks.active(this)) return;
        firing = true;
        try {
            if (!held()) { dismiss(); return; }
            if (!ready()) {
                if (release) dismiss();
                return;
            }
            if (!release && !player.isSneaking()) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            Vector offset = aim.clone().multiply(.6);
            if (!release) offset.add(CastChecks.horizontal(player).crossProduct(new Vector(0, 1, 0)).multiply(.3));
            Location muzzle = eye.clone().add(offset);
            if (!allowed(muzzle) || !AirMovementRoute.clear(this, eye, offset, .01)
                    || AirShield.blocksAttack(this, eye, muzzle) || FireShield.isWithinShield(muzzle, player)) {
                if (release) dismiss();
                return;
            }
            if (!paid) {
                if (!CastChecks.pay(this)) { remove(); return; }
                paid = true;
            }
            if (!held() || !allowed(muzzle)) { dismiss(); return; }
            int count = release ? remaining : 1;
            for (int n = 0; n < count; n++)
                flying.add(new Spark(muzzle.clone(), release ? spread(aim) : aim, release ? spreadRange : range));
            remaining -= count;
            playLightningbendingSound(muzzle);
            if (remaining == 0) recover();
            else ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT,
                    remaining + (remaining == 1 ? " bolt remaining" : " bolts remaining")), player);
        } finally { firing = false; }
    }

    private static Vector spread(Vector aim) {
        var random = ThreadLocalRandom.current();
        Vector turned = aim.clone().rotateAroundY(Math.toRadians(random.nextInt(-30, 30)));
        Vector right = LightningVisual.right(turned);
        return turned.rotateAroundAxis(right, Math.toRadians(random.nextInt(-23, 23))).normalize();
    }

    @Override public void progress() {
        if (player.getWorld() != world || !bPlayer.canLightningbend() || !CastChecks.maintain(this, false)) {
            remove();
            return;
        }
        if (remaining > 0) {
            if (!held()) dismiss();
            else if (!player.isSneaking()) fire(true);
        }
        if (isRemoved()) return;
        visual.begin();
        try {
            if (remaining > 0) {
                if (!ready()) visual.charge(false, getCurrentTick());
                else {
                    Location front = GeneralMethods.pointAhead(player, .6);
                    if (allowed(front)) visual.spark(front, getCurrentTick());
                    if (getRunningTicks() == charge) ChatUtil.sendActionBar(
                            UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE, "Charged"), player);
                }
            }
            for (Spark spark : List.copyOf(flying)) {
                if (isRemoved()) return;
                if (flying.contains(spark) && !spark.advance()) flying.remove(spark);
            }
        } finally { visual.end(); }
        if (remaining == 0 && flying.isEmpty()) remove();
    }

    private final class Spark {
        private Location point;
        private final Location visualOrigin = DisplayOrigin.body(player);
        private final Vector direction;
        private final double reach;
        private double traveled;

        Spark(Location point, Vector direction, double reach) {
            this.point = point;
            this.direction = direction;
            this.reach = reach;
        }

        boolean advance() {
            if (!allowed(point) || !point.getBlock().isPassable()) return false;
            Location previous = point;
            for (int n = 0; n < steps; n++) {
                double distance = Math.min(STEP, reach - traveled);
                if (distance <= .000001) return false;
                Vector motion = direction.clone().multiply(distance);
                Location next = point.clone().add(motion);
                if (!allowed(next)) return false;
                if (!next.getBlock().isPassable()) {
                    FireBlast.wallImpact(ChargeBolt.this, next.getBlock(), point, next);
                    return false;
                }
                if (GeneralMethods.crossesClosedCorner(point, next)
                        || !BlockSource.clearAim(point, direction, distance, null)
                        || AirShield.blocksAttack(ChargeBolt.this, point, next) || FireShield.isWithinShield(next, player)
                        || Conduction.redirect(ChargeBolt.this, next) || reactAt(next, BOLT, motion)) return false;
                for (var entity : ProjectileContact.between(ChargeBolt.this, point, next, Lightning.ARC_RADIUS)) {
                    if (!(entity instanceof LivingEntity target) || !Wilds.hostile(ChargeBolt.this, target)
                            || !canAffectTarget(ChargeBolt.this, target)) continue;
                    Vector toBody = target.getBoundingBox().getCenter().subtract(point.toVector());
                    if (!AirMovementRoute.clear(ChargeBolt.this, point, toBody, .01) || isRemoved()) continue;
                    if (DamageHandler.rapidDamage(target, damage, ChargeBolt.this) && !isRemoved()) {
                        visual.spark(next, getCurrentTick());
                        playLightningbendingHitSound(next);
                    }
                    return false;
                }
                point = next;
                traveled += distance;
            }
            double tail = Math.min(4, traveled);
            Location from = point.clone().subtract(direction.clone().multiply(tail));
            if (!BlockSource.clearAim(from, direction, tail, null)) visual.line(previous, point, getCurrentTick());
            else visual.line(from, point, getCurrentTick(), traveled <= 4 ? visualOrigin : null);
            // Keep each head visible even when the shared stroke pool is full.
            if (!isRemoved()) playLightningbendingParticle(point, 0, 0, 0);
            return traveled < reach;
        }
    }

    private void recover() {
        if (paid && !recovered) {
            recovered = true;
            bPlayer.addCooldown(this);
        }
    }

    private void dismiss() {
        remaining = 0;
        recover();
        if (flying.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        remaining = 0;
        flying.clear();
        try { super.remove(); } finally {
            visual.close();
            recover();
        }
    }

    @Override public boolean isCollidable() { return flying != null && !flying.isEmpty() && !isRemoved(); }
    @Override public double getCollisionRadius() { return Lightning.ARC_RADIUS; }
    @Override public List<Location> getLocations() {
        return isCollidable() ? flying.stream().map(spark -> spark.point.clone()).toList() : List.of();
    }
    @Override public void handleCollision(Collision collision) {
        Location contact = collision.getLocationFirst();
        if (!collision.isRemovingFirst() || contact == null || contact.getWorld() != world) return;
        for (Spark spark : List.copyOf(flying)) {
            if (spark.point.distanceSquared(contact) > 1e-8) continue;
            flying.remove(spark);
            if (remaining == 0 && flying.isEmpty()) remove();
            break;
        }
    }

    @Override public Location getLocation() {
        if (isCollidable()) return flying.getFirst().point.clone();
        return player == null ? null : GeneralMethods.getBendingEye(player);
    }
    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? BOLT : ElementalPart.NONE; }
    @Override public String getName() { return "ChargeBolt"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
