package com.projectsevenhavens.firebending.combustion;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CombustionAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.JetInputs;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** MeteorDash: repeated limb explosions, a forward hot wake and a speed-gated landing. */
public final class JetsCombustion extends CombustionAbility {
    private final Set<UUID> auraHits = new HashSet<>();
    private World world;
    private int slot, boosts, limit, interval, window;
    private long last, cooldown;
    private boolean armed, airborne, boosting;
    private double boost, push, auraDamage, meteorDamage, auraRadius, auraSpeed, meteorSpeed;
    private double peak, minimumHeight, clearance, previousSpeed, extraCost;
    private int bonus;
    private final double[] frame = new double[6];

    public JetsCombustion(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate1448 = BloodGate.JetsCombustion_JetsCombustion_gate1.observe(bPlayer.canCombustionbend());
            if (gate1448.probe == 2) gate1448 = gate1448.observe(JetInputs.available(this));
            if (gate1448.probe == 3) gate1448 = gate1448.observe(bPlayer.canCurrentlyBendWithWeapons());
            if (gate1448.accept()) return;
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_JetsCombustion_Cooldown);
            int[] timing = {
                Wilds.ticks(this, "boost-count", BloodTuning.Wilds_JetsCombustion_BoostCount),
                Wilds.ticks(this, "minimum-interval", BloodTuning.Wilds_JetsCombustion_MinimumInterval),
                Wilds.ticks(this, "boost-window", BloodTuning.Wilds_JetsCombustion_BoostWindow)
            };
            double[] tuning = {
                Wilds.number(this, "boost", BloodTuning.Wilds_JetsCombustion_Boost),
                Wilds.number(this, "push", BloodTuning.Wilds_JetsCombustion_Push),
                Wilds.number(this, "close-distance", BloodTuning.Wilds_JetsCombustion_CloseDistance),
                Wilds.number(this, "minimum-height", BloodTuning.Wilds_JetsCombustion_MinimumHeight),
                Wilds.number(this, "aura-threshold", BloodTuning.Wilds_JetsCombustion_AuraThreshold),
                Wilds.number(this, "meteor-threshold", BloodTuning.Wilds_JetsCombustion_MeteorThreshold),
                Wilds.number(this, "radius", BloodTuning.Wilds_JetsCombustion_Radius),
                Wilds.number(this, "meteor-damage", BloodTuning.Wilds_JetsCombustion_MeteorDamage),
                Wilds.number(this, "aura-damage", BloodTuning.Wilds_JetsCombustion_AuraDamage),
                Wilds.number(this, "secondary-cost", BloodTuning.Wilds_JetsCombustion_SecondaryCost)
            };
            BloodRules.combojet_limits(timing, tuning);
            limit = timing[0];
            interval = timing[1];
            window = timing[2];
            boost = tuning[0];
            push = tuning[1];
            clearance = tuning[2];
            minimumHeight = tuning[3];
            auraSpeed = tuning[4];
            meteorSpeed = tuning[5];
            auraRadius = tuning[6];
            meteorDamage = tuning[7];
            auraDamage = tuning[8];
            extraCost = tuning[9];
            // Both impacts use the original integral bonus derived from meteor damage.
            double adjusted = getDayFactor(meteorDamage);
            boolean blue = bPlayer.hasElement(Element.BLUE_FIRE);
            double factor = blue ? CastChecks.number("Properties.Fire.BlueFire.DamageFactor",
                    BloodTuning.Limit_Properties_Fire_BlueFire_DamageFactor_Initial,
                    BloodTuning.Limit_Properties_Fire_BlueFire_DamageFactor_Min,
                    BloodTuning.Limit_Properties_Fire_BlueFire_DamageFactor_Max) : 1;
            bonus = BloodRules.combojet_bonus(meteorDamage, adjusted, blue, factor);
            peak = player.getLocation().getY();
            start(false);
            var effectGate246 = BloodGate.JetsCombustion_JetsCombustion_effect1.observe(CastChecks.active(this));
            if (effectGate246.probe == 2) effectGate246 = effectGate246.observe(valid());
            if (effectGate246.accept()) remove();
        });
    }

    private int boostWindow() {
        return BloodRules.volt_jet_window(getRunningTicks(), last, boosts, window, interval, limit);
    }

    private boolean valid() {
        var policy = BloodGate.JetsCombustion_valid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getWorld() == world;
                case 2 -> player.isInsideVehicle();
                case 3 -> JetInputs.available(this);
                case 4 -> boostWindow() >= 0;
                case 5 -> CastChecks.bound(this, slot);
                case 6 -> bPlayer.canCombustionbend();
                case 7 -> bPlayer.canCurrentlyBendWithWeapons();
                case 8 -> CastChecks.maintain(this, true);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public void arm() {
        var liveBranch419 = BloodGate.JetsCombustion_arm_branch1.observe(boostPhase(BloodRules.COMBOJET_OP_ARM, !boosting && boostWindow() == 1) == BloodRules.COMBOJET_OP_ARM);
        if (liveBranch419.probe == 2) liveBranch419 = liveBranch419.observe(valid());
        if (liveBranch419.accept()) armed = true;
    }

    public void boost() {
        var decision769 = BloodGate.JetsCombustion_boost_decision1.observe(boostPhase(BloodRules.COMBOJET_OP_BEGIN, false) != BloodRules.COMBOJET_OP_BOOST);
        if (decision769.probe == 2) decision769 = decision769.observe(valid());
        if (decision769.accept()) return;
        armed = false;
        boosting = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            Location rear = eye.clone().subtract(aim);
            var gate1449 = BloodGate.JetsCombustion_boost_gate1.observe(CastChecks.permitted(this, rear));
            if (gate1449.probe == 2) gate1449 = gate1449.observe(AirMovementRoute.clear(this, eye, aim.clone().multiply(clearance), .01));
            if (gate1449.accept()) {
                if (boostPhase(BloodRules.COMBOJET_OP_BLOCKED, false) == BloodRules.COMBOJET_OP_REMOVE) remove();
                return;
            }
            boolean wet = isWater(rear.getBlock());
            double[] thrust = new double[5];
            BloodRules.storm_thrust(aim.getX(), aim.getY(), aim.getZ(), boost, wet, push, meteorDamage, bonus, thrust);
            Vector impulse = new Vector(thrust[0], thrust[1], thrust[2]);
            if (!JetInputs.thrust(this, impulse, () -> valid() && (boostPhase(BloodRules.COMBOJET_OP_PAY, false) == BloodRules.COMBOJET_OP_PAY
                    ? CastChecks.pay(this) : Stamina.spendAmount(this, extraCost)))) {
                if (boostPhase(BloodRules.COMBOJET_OP_REJECT, boosts != 0 && Stamina.exhausted(player)) == BloodRules.COMBOJET_OP_REMOVE) remove();
                return;
            }
            boosts++;
            last = getRunningTicks();
            peak = BloodRules.finaljetstream_climb(peak, player.getLocation().getY(), frame);
            previousSpeed = player.getVelocity().length();
            auraHits.clear();
            explosion(player.getLocation(), false);
            if (AirMovementRoute.clear(this, eye, aim.multiply(-1), .05)) {
                impact(rear, frame[2], thrust[4], thrust[3], false);
            }
        } finally {
            boosting = false;
        }
    }

    /** Only the live, paid high-speed phase supports the caster when a fall event arrives. */
    public boolean powered() {
        var decision770 = BloodGate.JetsCombustion_powered_decision1.observe(boosts > 0);
        if (decision770.probe == 2) decision770 = decision770.observe(valid());
        if (decision770.probe == 3) decision770 = decision770.observe(BloodRules.combojet_support(player.getVelocity().lengthSquared(), auraSpeed));
        return decision770.accept();
    }

    private int boostPhase(int action, boolean input) {
        return BloodRules.combojet_boost(action, boosts, limit, armed, boosting, input);
    }

    @Override public void progress() {
        if (!valid()) { remove(); return; }
        var decision771 = BloodGate.JetsCombustion_progress_decision1.observe(boosts != 0);
        if (decision771.probe == 2) decision771 = decision771.observe(player.isSneaking());
        boolean held = decision771.accept();
        int input = BloodRules.combojet_input(held, held && player.isSneaking());
        if (input == BloodRules.COMBOJET_OP_REMOVE) { remove(); return; }
        if (input == BloodRules.COMBOJET_OP_ARM) arm();
        else armed = false;
        Location feet = player.getLocation();
        Vector motion = player.getVelocity();
        double speed = motion.length();
        peak = BloodRules.finaljetstream_climb(peak, feet.getY(), frame);
        limbs(feet, speed);
        var gate1450 = BloodGate.JetsCombustion_progress_gate1.observe(boosts == 0);
        if (gate1450.probe == 2) gate1450 = gate1450.observe(isRemoved());
        if (gate1450.accept()) return;
        double[] wake = {motion.getX(), motion.getY(), motion.getZ(), 0, 0};
        int phase = BloodRules.storm_wake(player.isOnGround(), airborne, peak, feet.getY(),
                minimumHeight, previousSpeed, meteorSpeed, speed, auraSpeed, auraRadius, auraDamage, bonus, wake);
        if ((phase & 2) != 0) {
            Location landing = feet.clone().add(0, frame[4], 0);
            if (CastChecks.permitted(this, landing)) {
                explosion(landing, true);
                impact(landing, frame[3], meteorDamage, push, false);
            }
            remove();
            return;
        }
        airborne = (phase & 1) != 0;
        if ((phase & 4) != 0) peak = feet.getY();
        if ((phase & 8) != 0) {
            Location chest = feet.clone().add(0, frame[5], 0);
            Vector front = new Vector(wake[0], wake[1], wake[2]);
            if (AirMovementRoute.clear(this, chest, front, .05)) {
                Location center = chest.add(front);
                if (!reactAt(center, ElementalPart.FLAME, front)) {
                    playFirebendingParticles(center, 5, wake[3], wake[3], wake[3]);
                    impact(center, auraRadius, wake[4], push, true);
                }
            }
        }
        previousSpeed = speed;
    }

    private void impact(Location center, double radius, double damage, double strength, boolean aura) {
        double[] plan = new double[6];
        int budget = BloodRules.finaljetstream_impact(radius, damage, aura, plan);
        var gate1451 = BloodGate.JetsCombustion_impact_gate1.observe(budget == 0);
        if (gate1451.probe == 2) gate1451 = gate1451.observe(CastChecks.permitted(this, center));
        if (gate1451.accept()) return;
        for (var entity : world.getNearbyEntities(center, radius, radius, radius, LivingEntity.class::isInstance)) {
            var liveBranch420 = BloodGate.JetsCombustion_impact_branch1.observe(isRemoved());
            if (liveBranch420.probe == 2) liveBranch420 = liveBranch420.observe(--budget < 0);
            if (liveBranch420.probe == 3) liveBranch420 = liveBranch420.observe(aura);
            if (liveBranch420.probe == 4) liveBranch420 = liveBranch420.observe(auraHits.size() >= plan[1]);
            if (liveBranch420.accept()) return;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch421 = BloodGate.JetsCombustion_impact_branch2.observe(aura);
            if (liveBranch421.probe == 2) liveBranch421 = liveBranch421.observe(auraHits.contains(target.getUniqueId()));
            if (liveBranch421.probe == 3) liveBranch421 = liveBranch421.observe(ProjectileContact.overlapsSphere(center, radius, target.getBoundingBox()));
            if (liveBranch421.probe == 4) liveBranch421 = liveBranch421.observe(Wilds.hostile(this, target));
            if (liveBranch421.probe == 5) liveBranch421 = liveBranch421.observe(canAffectTarget(this, target));
            if (liveBranch421.accept()) continue;
            Location body = target.getBoundingBox().getCenter().toLocation(world);
            Location origin = aura ? player.getEyeLocation() : center;
            Vector away = body.toVector().subtract(origin.toVector());
            var liveBranch422 = BloodGate.JetsCombustion_impact_branch3.observe(AirMovementRoute.clear(this, origin, away, plan[5]));
            if (liveBranch422.probe == 2) liveBranch422 = liveBranch422.observe(AirShield.blocksAttack(this, origin, body));
            if (liveBranch422.probe == 3) liveBranch422 = liveBranch422.observe(reactAt(body, aura ? ElementalPart.FLAME : ElementalPart.COMBUSTION, away));
            if (liveBranch422.probe == 4) liveBranch422 = liveBranch422.observe(DamageHandler.damageEntityConfirmed(target, plan[0], this));
            if (liveBranch422.accept()) continue;
            if (aura) auraHits.add(target.getUniqueId());
            var gate1452 = BloodGate.JetsCombustion_impact_gate2.observe(isRemoved());
            if (gate1452.probe == 2) gate1452 = gate1452.observe(Wilds.hostile(this, target));
            if (gate1452.probe == 3) gate1452 = gate1452.observe(target.getBoundingBox().getCenter().distanceSquared(body.toVector()) > plan[3]);
            if (gate1452.accept()) continue;
            if (plan[4] != 0) {
                FireDamageTimer.ignite(this, target, (int) plan[2]);
                sound(body, 1.8f);
            }
            double[] kick = new double[3];
            if (BloodRules.storm_push(away.getX(), away.getY(), away.getZ(), strength, true, kick))
                CastChecks.move(this, target, new Vector(kick[0], kick[1], kick[2]));
        }
    }

    private void explosion(Location at, boolean landing) {
        boolean permitted = CastChecks.permitted(this, at);
        int[] counts = new int[3];
        int burst = BloodRules.heatwave_explosion(permitted, permitted && reactAt(at), landing, counts);
        if (burst == 0) return;
        world.spawnParticle(Particle.EXPLOSION, at, counts[0], .2, .2, .2, 0);
        playFirebendingParticles(at, counts[1], .25, .25, .25);
        if (counts[2] != 0) world.spawnParticle(Particle.CRIT, at, counts[2], 1, 1, 1, 0);
        sound(at, 1.2f);
        ExplosionDebris.burst(this, at, burst == 2 ? Material.MAGMA_BLOCK : Material.OCHRE_FROGLIGHT);
    }

    private void sound(Location at, float pitch) {
        if (getConfig().getBoolean("Properties.Fire.PlaySound")) world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, .75f, pitch);
    }

    private void limbs(Location feet, double speed) {
        Vector forward = CastChecks.horizontal(player);
        double[] hands = new double[8];
        boolean fast = BloodRules.combojet_limbs(feet.getX(), feet.getY(), feet.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), speed, hands);
        for (int i = 0; i < 6; i += 3) {
            Location hand = feet.clone();
            hand.setX(hands[i]);
            hand.setY(hands[i+1]);
            hand.setZ(hands[i+2]);
            if (!CastChecks.permitted(this, hand)) continue;
            var gate1453 = BloodGate.JetsCombustion_limbs_gate1.observe(boosts > 0);
            if (gate1453.probe == 2) gate1453 = gate1453.observe(fast);
            if (gate1453.accept()) {
                if (isWater(hand.getBlock())) world.spawnParticle(Particle.BUBBLE_POP, hand, 5, .07, .07, .07, 0);
                else {
                    playFirebendingParticles(hand, (int) hands[6], .07, .07, .07);
                    if (hands[7] != 0) world.spawnParticle(Particle.SMOKE, hand, 2, .04, .04, .04, 0);
                }
            } else {
                var liveBranch423 = BloodGate.JetsCombustion_limbs_branch1.observe(armed);
                if (liveBranch423.probe == 2) liveBranch423 = liveBranch423.observe((getRunningTicks() & (long) frame[0]) == 0);
                if (liveBranch423.accept()) world.spawnParticle(Particle.CRIT, hand, 1, .025, .025, .025, 0);
            }
        }
        var liveBranch424 = BloodGate.JetsCombustion_limbs_branch2.observe(boosts > 0);
        if (liveBranch424.probe == 2) liveBranch424 = liveBranch424.observe(fast);
        if (liveBranch424.probe == 3) liveBranch424 = liveBranch424.observe((getRunningTicks() & (long) frame[1]) == 0);
        if (liveBranch424.accept()) playFirebendingSound(feet);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (boosts > 0) bPlayer.addCooldown(this);
        auraHits.clear();
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public String getName() { return "JetsCombustion"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.JetsCombustion.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.JetsCombustion.isSneakAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.JetsCombustion.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.JetsCombustion.consumesSustainedStamina; }
    @Override public ElementalPart elementAt(Location point) { return boosts > 0 ? ElementalPart.COMBUSTION : ElementalPart.NONE; }
}
