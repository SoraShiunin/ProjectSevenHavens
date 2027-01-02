package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
            var gate1454 = BloodGate.ChargeBolt_ChargeBolt_gate1.observe(eligible());
            if (gate1454.probe == 2) gate1454 = gate1454.observe(allowed(GeneralMethods.getBendingEye(player)));
            if (gate1454.accept()) return;
            double[] config = {
                Wilds.ticks(this, "charge", BloodTuning.Wilds_ChargeBolt_Charge),
                Wilds.ticks(this, "bolts", BloodTuning.Wilds_ChargeBolt_Bolts),
                Wilds.ticks(this, "speed", BloodTuning.Wilds_ChargeBolt_Speed),
                Wilds.number(this, "damage", BloodTuning.Wilds_ChargeBolt_Damage),
                Wilds.number(this, "range", BloodTuning.Wilds_ChargeBolt_Range),
                Wilds.number(this, "blast-range", BloodTuning.Wilds_ChargeBolt_BlastRange)
            };
            BloodRules.charge_bolt_settings(config);
            charge = (int) config[0];
            remaining = (int) config[1];
            steps = (int) config[2];
            damage = config[3];
            range = config[4];
            spreadRange = config[5];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_ChargeBolt_Cooldown);
            start(false);
            var effectGate247 = BloodGate.ChargeBolt_ChargeBolt_effect1.observe(CastChecks.active(this));
            if (effectGate247.probe == 2) effectGate247 = effectGate247.observe(held());
            if (effectGate247.accept()) remove();
        });
    }

    private boolean eligible() {
        var policy = BloodGate.ChargeBolt_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> bPlayer.canLightningbend();
                case 2 -> bPlayer.canCurrentlyBendWithWeapons();
                case 3 -> allowJet;
                case 4 -> hasAbility(player, FireJet.class);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean held() {
        var decision772 = BloodGate.ChargeBolt_held_decision1.observe(world == player.getWorld());
        if (decision772.probe == 2) decision772 = decision772.observe(eligible());
        if (decision772.probe == 3) decision772 = decision772.observe(CastChecks.bound(this, slot));
        if (decision772.probe == 4) decision772 = decision772.observe(CastChecks.maintain(this, true));
        if (decision772.probe == 5) decision772 = decision772.observe(BloodRules.volt_volley(getRunningTicks(), charge, remaining, paid, false, false) >= 0);
        return decision772.accept();
    }

    public int remaining() { return remaining; }
    private int chargePhase() {
        return BloodRules.finalthunderhead_volley(getRunningTicks(), charge, remaining, isStarted() && !isRemoved());
    }

    public boolean ready() { return chargePhase() > 0; }

    /** Punch fires from the right hand. Sneak release fires the rest from a common forward origin. */
    public void fire(boolean release) {
        var gate1455 = BloodGate.ChargeBolt_fire_gate1.observe(firing);
        if (gate1455.probe == 2) gate1455 = gate1455.observe(remaining == 0);
        if (gate1455.probe == 3) gate1455 = gate1455.observe(CastChecks.active(this));
        if (gate1455.accept()) return;
        firing = true;
        try {
            if (!held()) { dismiss(); return; }
            double[] plan = new double[3];
            int count = BloodRules.charge_volley(getRunningTicks(), charge, remaining, paid, release,
                    !release && player.isSneaking(), range, spreadRange, plan);
            if (count < 0) { dismiss(); return; }
            if (count == 0) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            Vector horizontal = release ? null : CastChecks.horizontal(player);
            double[] shift = new double[3];
            BloodRules.storm_muzzle(aim.getX(), aim.getY(), aim.getZ(), release ? 0 : horizontal.getX(),
                    release ? 0 : horizontal.getZ(), shift);
            Vector offset = new Vector(shift[0], shift[1], shift[2]);
            Location muzzle = eye.clone().add(offset);
            var gate1456 = BloodGate.ChargeBolt_fire_gate2.observe(allowed(muzzle));
            if (gate1456.probe == 2) gate1456 = gate1456.observe(AirMovementRoute.clear(this, eye, offset, Conduction.Circuit.boltClearance));
            if (gate1456.probe == 3) gate1456 = gate1456.observe(AirShield.blocksAttack(this, eye, muzzle));
            if (gate1456.probe == 4) gate1456 = gate1456.observe(FireShield.isWithinShield(muzzle, player));
            if (gate1456.accept()) {
                if (plan[2] != 0) dismiss();
                return;
            }
            if (plan[1] != 0) {
                if (!CastChecks.pay(this)) { remove(); return; }
                paid = true;
            }
            var gate1457 = BloodGate.ChargeBolt_fire_gate3.observe(held());
            if (gate1457.probe == 2) gate1457 = gate1457.observe(allowed(muzzle));
            if (gate1457.accept()) { dismiss(); return; }
            for (int n = 0; n < count; n++)
                flying.add(new Spark(muzzle.clone(), plan[2] != 0 ? spread(aim) : aim, plan[0]));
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

    private int[] tickChecks;

    private int check(int guards) {
        for (; guards != 0; guards >>>= 8) {
            boolean pass = switch (guards & 15) {
                case BloodRules.ELECTROCAST_OP_WORLD -> player.getWorld() == world;
                case BloodRules.ELECTROCAST_OP_LIGHTNING -> bPlayer.canLightningbend();
                case BloodRules.ELECTROCAST_OP_MAINTAIN -> CastChecks.maintain(this, false);
                case BloodRules.ELECTROCAST_OP_HOLD -> held();
                case BloodRules.ELECTROCAST_OP_SNEAK -> player.isSneaking();
                default -> throw new IllegalStateException("Unknown ChargeBolt guard");
            };
            if (!pass) return (guards >>> 4) & 15;
        }
        return 0;
    }

    @Override public void progress() {
        if (tickChecks == null) {
            int[] checks = new int[7];
            if (!BloodRules.electrocast_checks(checks)) throw new IllegalStateException("ChargeBolt guards");
            tickChecks = checks;
        }
        int action = check(tickChecks[0]);
        if (action == 0) action = check(tickChecks[remaining > 0 ? 2 : 1]);
        switch (action) {
            case BloodRules.ELECTROCAST_OP_REMOVE -> { remove(); return; }
            case BloodRules.ELECTROCAST_OP_DISMISS -> dismiss();
            case BloodRules.ELECTROCAST_OP_RELEASE -> fire(true);
            case 0 -> { }
            default -> throw new IllegalStateException("Unknown ChargeBolt action");
        }
        if (isRemoved()) return;
        visual.begin();
        try {
            int frame = BloodRules.electrocast_tick(getRunningTicks(), charge, remaining, isStarted() && !isRemoved());
            for (; frame != 0; frame >>>= 4) {
                switch (frame & 15) {
                    case BloodRules.ELECTROCAST_OP_CHARGE -> visual.charge(false, getCurrentTick());
                    case BloodRules.ELECTROCAST_OP_SPARK -> {
                        Location front = GeneralMethods.pointAhead(player, Conduction.Circuit.sparkReach);
                        if (allowed(front)) visual.spark(front, getCurrentTick());
                    }
                    case BloodRules.ELECTROCAST_OP_NOTICE -> ChatUtil.sendActionBar(
                            UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE, "Charged"), player);
                    case BloodRules.ELECTROCAST_OP_ADVANCE -> {
                        for (Spark spark : List.copyOf(flying)) {
                            if (isRemoved()) return;
                            var effectGate248 = BloodGate.ChargeBolt_progress_effect1.observe(flying.contains(spark));
                            if (effectGate248.probe == 2) effectGate248 = effectGate248.observe(spark.advance());
                            if (effectGate248.accept()) flying.remove(spark);
                        }
                    }
                    default -> throw new IllegalStateException("Unknown ChargeBolt frame");
                }
            }
        } finally { visual.end(); }
        int state = (remaining == 0 ? 1 : 0) | (flying.isEmpty() ? 2 : 0);
        if (tickChecks[3 + state] == BloodRules.ELECTROCAST_OP_REMOVE) remove();
    }

    private final class Spark {
        private Location point;
        private final Location visualOrigin = DisplayOrigin.body(player);
        private final Vector direction;
        private final double reach;
        private double traveled;
        private final double[] distances = new double[steps];
        private final double[] path = new double[6 + steps * 4];

        Spark(Location point, Vector direction, double reach) {
            this.point = point;
            this.direction = direction;
            this.reach = reach;
        }

        boolean advance() {
            var gate1458 = BloodGate.ChargeBolt_advance_gate1.observe(allowed(point));
            if (gate1458.probe == 2) gate1458 = gate1458.observe(GeneralMethods.projectileClear(point, Conduction.Circuit.boltClearance));
            if (gate1458.accept()) return false;
            Location previous = point;
            int count = BloodRules.storm_spark(traveled, reach, direction.getX(), direction.getY(),
                    direction.getZ(), distances, path);
            for (int n = 0; n < count; n++) {
                double distance = distances[n];
                int p = 6 + 4 * n;
                Vector motion = new Vector(path[p], path[p+1], path[p+2]);
                Location next = point.clone().add(motion);
                if (!allowed(next)) return false;
                // Use the muzzle's clearance at each end. The ray below still catches thin faces between samples.
                if (!GeneralMethods.projectileClear(next, Conduction.Circuit.boltClearance)) {
                    FireBlast.wallImpact(ChargeBolt.this, next.getBlock(), point, next);
                    return false;
                }
                var gate1459 = BloodGate.ChargeBolt_advance_gate2.observe(GeneralMethods.crossesClosedCorner(point, next));
                if (gate1459.probe == 2) gate1459 = gate1459.observe(BlockSource.clearAim(point, direction, distance, null));
                if (gate1459.probe == 3) gate1459 = gate1459.observe(AirShield.blocksAttack(ChargeBolt.this, point, next));
                if (gate1459.probe == 4) gate1459 = gate1459.observe(FireShield.isWithinShield(next, player));
                if (gate1459.probe == 5) gate1459 = gate1459.observe(Conduction.redirect(ChargeBolt.this, next));
                if (gate1459.probe == 6) gate1459 = gate1459.observe(reactAt(next, BOLT, motion));
                if (gate1459.accept()) return false;
                for (var entity : ProjectileContact.between(ChargeBolt.this, point, next, Lightning.ARC_RADIUS)) {
                    if (!(entity instanceof LivingEntity target)) continue;
                    var liveBranch467 = BloodGate.ChargeBolt_advance_branch1.observe(Wilds.hostile(ChargeBolt.this, target));
                    if (liveBranch467.probe == 2) liveBranch467 = liveBranch467.observe(canAffectTarget(ChargeBolt.this, target));
                    if (liveBranch467.accept()) continue;
                    Vector toBody = target.getBoundingBox().getCenter().subtract(point.toVector());
                    var gate1460 = BloodGate.ChargeBolt_advance_gate3.observe(AirMovementRoute.clear(ChargeBolt.this, point, toBody, Conduction.Circuit.boltClearance));
                    if (gate1460.probe == 2) gate1460 = gate1460.observe(isRemoved());
                    if (gate1460.accept()) continue;
                    var gate1461 = BloodGate.ChargeBolt_advance_gate4.observe(DamageHandler.rapidDamage(target, damage, ChargeBolt.this));
                    if (gate1461.probe == 2) gate1461 = gate1461.observe(isRemoved());
                    if (gate1461.accept()) {
                        visual.spark(next, getCurrentTick());
                        playLightningbendingHitSound(next);
                    }
                    return false;
                }
                point = next;
                traveled = path[p+3];
            }
            if (count < steps) return false;
            double tail = path[0];
            Location from = point.clone().subtract(path[1], path[2], path[3]);
            if (!BlockSource.clearAim(from, direction, tail, null)) visual.line(previous, point, getCurrentTick());
            else visual.line(from, point, getCurrentTick(), path[4] != 0 ? visualOrigin : null);
            // Keep each head visible even when the shared stroke pool is full.
            if (!isRemoved()) playLightningbendingParticle(point, 0, 0, 0);
            return path[5] != 0;
        }
    }

    private void recover() {
        var gate1462 = BloodGate.ChargeBolt_recover_gate1.observe(paid);
        if (gate1462.probe == 2) gate1462 = gate1462.observe(recovered);
        if (gate1462.accept()) {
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

    @Override public boolean isCollidable() {
        var policy = BloodGate.ChargeBolt_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying != null;
                case 2 -> flying.isEmpty();
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return Lightning.ARC_RADIUS; }
    @Override public List<Location> getLocations() {
        return isCollidable() ? flying.stream().map(spark -> spark.point.clone()).toList() : List.of();
    }
    @Override public void handleCollision(Collision collision) {
        Location contact = collision.getLocationFirst();
        var gate1463 = BloodGate.ChargeBolt_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate1463.probe == 2) gate1463 = gate1463.observe(contact == null);
        if (gate1463.probe == 3) gate1463 = gate1463.observe(contact.getWorld() != world);
        if (gate1463.accept()) return;
        if (flying.isEmpty()) return;
        double[] points = new double[3 * flying.size()];
        int p = 0;
        for (Spark spark : flying) {
            points[p++] = spark.point.getX();
            points[p++] = spark.point.getY();
            points[p++] = spark.point.getZ();
        }
        int hit = BloodRules.storm_intercept(contact.getX(), contact.getY(), contact.getZ(), points);
        if (hit < 0) return;
        flying.remove(hit);
        var effectGate249 = BloodGate.ChargeBolt_handleCollision_effect1.observe(remaining == 0);
        if (effectGate249.probe == 2) effectGate249 = effectGate249.observe(flying.isEmpty());
        if (effectGate249.accept()) remove();
    }

    @Override public Location getLocation() {
        if (isCollidable()) return flying.getFirst().point.clone();
        return player == null ? null : GeneralMethods.getBendingEye(player);
    }
    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? BOLT : ElementalPart.NONE; }
    @Override public String getName() { return "ChargeBolt"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.ChargeBolt.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.ChargeBolt.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.ChargeBolt.consumesSustainedStamina; }
}
