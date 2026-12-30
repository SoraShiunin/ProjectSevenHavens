package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** Gather a single film of sweat. It has no terrain, bottle or reusable source representation. */
public final class SweatLash extends WaterAbility implements HeldTechnique {
    private static final double WIDTH = BloodTuning.Constant_SweatLash_WIDTH;
    private static final int STROKE_TICKS = BloodTuning.Constant_SweatLash_STROKE_TICKS;

    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int charge, readyDuration, foodCost, minimumFood, slot;
    private double range, speed, push;
    private World world;
    private Location origin, head;
    private Vector direction;
    private long launched = -1;
    private boolean paying;
    private final double[] stroke = new double[3];
    private final double[] steps = new double[32 * 3]; // Six blocks at .2 per sample, plus rounding.

    public SweatLash(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            int[] times = {Wilds.ticks(this, "charge", BloodTuning.Wilds_SweatLash_Charge), Wilds.ticks(this, "ready-duration", BloodTuning.Wilds_SweatLash_ReadyDuration),
                    Wilds.ticks(this, "food-cost", BloodTuning.Wilds_SweatLash_FoodCost), Wilds.ticks(this, "minimum-food", BloodTuning.Wilds_SweatLash_MinimumFood)};
            double[] stats = {Wilds.number(this, "range", BloodTuning.Wilds_SweatLash_Range), Wilds.number(this, "speed", BloodTuning.Wilds_SweatLash_Speed),
                    Wilds.number(this, "push", BloodTuning.Wilds_SweatLash_Push)};
            BloodRules.flood_lash_settings(times, stats, STROKE_TICKS);
            charge = times[0];
            readyDuration = times[1];
            foodCost = times[2];
            minimumFood = times[3];
            range = stats[0];
            speed = stats[1];
            push = stats[2];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SweatLash_Cooldown);
            var effectGate471 = BloodGate.SweatLash_SweatLash_effect1.observe(supplied());
            if (effectGate471.probe == 2) effectGate471 = effectGate471.observe(CastChecks.permitted(this, player.getEyeLocation()));
            if (effectGate471.accept()) start(false);
        });
    }

    private boolean supplied() {
        var policy = BloodGate.SweatLash_supplied;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getGameMode() != GameMode.CREATIVE;
                case 2 -> player.getGameMode() != GameMode.SPECTATOR;
                case 3 -> player.getFoodLevel() >= minimumFood;
                case 4 -> Stamina.canAffordActivation(player, this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean gathering() {
        var decision1193 = BloodGate.SweatLash_gathering_decision1.observe(holding());
        if (decision1193.probe == 2) decision1193 = decision1193.observe(CastChecks.active(this));
        if (decision1193.probe == 3) decision1193 = decision1193.observe(player.getWorld() == world);
        if (decision1193.probe == 4) decision1193 = decision1193.observe(player.isSneaking());
        if (decision1193.probe == 5) decision1193 = decision1193.observe(BloodRules.grove_window(getRunningTicks(), charge, readyDuration, bPlayer.getCurrentSlot() + 1, slot) >= 0);
        if (decision1193.probe == 6) decision1193 = decision1193.observe(CastChecks.bound(this, slot));
        if (decision1193.probe == 7) decision1193 = decision1193.observe(bPlayer.canBend(this));
        if (decision1193.probe == 8) decision1193 = decision1193.observe(supplied());
        if (decision1193.probe == 9) decision1193 = decision1193.observe(CastChecks.permitted(this, player.getEyeLocation()));
        return decision1193.accept();
    }

    @Override public boolean holding() { return launched < 0; }

    public void interrupt() {
        var effectGate472 = BloodGate.SweatLash_interrupt_effect1.observe(holding());
        if (effectGate472.probe == 2) effectGate472 = effectGate472.observe(isRemoved());
        if (effectGate472.accept()) remove();
    }

    @Override public void punch() {
        var gate2499 = BloodGate.SweatLash_punch_gate1.observe(paying);
        if (gate2499.probe == 2) gate2499 = gate2499.observe(holding());
        if (gate2499.accept()) return;
        if (!gathering()) { remove(); return; }
        long age = getRunningTicks();
        int cost = BloodRules.grove_offer(age, charge, foodCost);
        if (cost < 0) return;
        Location eye = GeneralMethods.getBendingEye(player);
        int before = player.getFoodLevel();
        int after = before - cost;
        paying = true;
        try {
            // Let hunger handlers veto the cost before spending stamina. Never debit a stale food level.
            FoodLevelChangeEvent hunger = new FoodLevelChangeEvent(player, after);
            player.getServer().getPluginManager().callEvent(hunger);
            boolean cancelled = hunger.isCancelled();
            int amount = cancelled ? 0 : hunger.getFoodLevel();
            var decision1194 = BloodGate.SweatLash_punch_decision1.observe(BloodRules.grove_hunger(cancelled, amount, after, false, 0, before, 0) < 0);
            if (decision1194.probe == 2) decision1194 = decision1194.observe(gathering());
            if (decision1194.accept()) {
                remove(); return;
            }
            int food = player.getFoodLevel();
            double drift = food == before ? player.getEyeLocation().distanceSquared(eye) : 0;
            var decision1195 = BloodGate.SweatLash_punch_decision2.observe(BloodRules.grove_hunger(false, amount, after, true, food, before, drift) != 1);
            if (decision1195.probe == 2) decision1195 = decision1195.observe(Stamina.spend(this, false));
            if (decision1195.accept()) { remove(); return; }
            launched = getCurrentTick();
            origin = eye;
            direction = eye.getDirection();
            head = eye.clone();
            player.setFoodLevel(after);
            player.setSaturation(Math.min(player.getSaturation(), after));
            bPlayer.addCooldown(this);
            if (!isRemoved()) {
                ChatUtil.castStarted(this);
                playWaterbendingSound(eye);
            }
        } finally {
            paying = false;
        }
    }

    private void gather() {
        if (!gathering()) { remove(); return; }
        long age = getRunningTicks();
        int drops = BloodRules.grove_gather(age, charge, stroke);
        if (drops < 0) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location hand = GeneralMethods.getMainHandLocation(player);
        Location arm = eye.clone().add(hand.toVector().subtract(eye.toVector()).multiply(.55));
        if (!SurfaceMark.clear(this, eye, arm)) return;
        double spread = stroke[0];
        world.spawnParticle(Particle.SPLASH, arm, drops, spread, spread, spread, .003);
        if (stroke[1] != 0) world.spawnParticle(Particle.DRIPPING_WATER, arm, 1, .04, .04, .04, 0);
        if (stroke[2] != 0) playWaterbendingSound(arm);
    }

    @Override public void progress() {
        long now = getCurrentTick();
        long age = BloodRules.finalafloat_stage(paying, launched, now, STROKE_TICKS);
        if (age == 0) return;
        if (age == -2) { gather(); return; }
        var gate2500 = BloodGate.SweatLash_progress_gate1.observe(age < 0);
        if (gate2500.probe == 2) gate2500 = gate2500.observe(player.getWorld() != world);
        if (gate2500.probe == 3) gate2500 = gate2500.observe(CastChecks.maintain(this, false));
        if (gate2500.probe == 4) gate2500 = gate2500.observe(CastChecks.permitted(this, origin));
        if (gate2500.accept()) { remove(); return; }

        double reach = EffectTravel.reach(age, speed, range);
        double clear = BlockSource.openReach(origin, direction, reach);
        int sweep = BloodRules.finalafloat_stroke(clear, head.distanceSquared(origin), reach, range, age, STROKE_TICKS,
                direction.getX(), direction.getY(), direction.getZ(), origin.getX(), origin.getY(), origin.getZ(), steps);
        if (sweep == 0) { remove(); return; }
        for (int i = 0; i < Math.abs(sweep); i++) {
            Location next = origin.clone();
            next.setX(steps[3*i]);
            next.setY(steps[3*i+1]);
            next.setZ(steps[3*i+2]);
            var gate2501 = BloodGate.SweatLash_progress_gate2.observe(SurfaceMark.clear(this, head, next));
            if (gate2501.probe == 2) gate2501 = gate2501.observe(AirShield.blocksAttack(this, head, next));
            if (gate2501.probe == 3) gate2501 = gate2501.observe(ContactFields.intercept(this, next, ElementalPart.WATER_SHOT, direction));
            if (gate2501.probe == 4) gate2501 = gate2501.observe(isRemoved());
            if (gate2501.accept()) {
                remove(); return;
            }
            Location previous = head;
            head = next;
            world.spawnParticle(Particle.FALLING_WATER, head, 1, .02, .02, .02, 0);
            for (var candidate : ProjectileContact.between(this, previous, head, WIDTH)) {
                if (!(candidate instanceof LivingEntity target) || !eligible(target)) continue;
                repel(target);
                remove();
                return;
            }
        }
        world.spawnParticle(Particle.SPLASH, head, 3, .05, .05, .05, .005);
        if (sweep < 0) remove();
    }

    private boolean eligible(LivingEntity target) {
        var policy = BloodGate.SweatLash_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.enemy(this, target);
                case 2 -> target.hasMetadata("BendingMovementImmunity");
                case 3 -> ProjectileContact.overlapsSphere(origin, range, target.getBoundingBox());
                case 4 -> player.hasLineOfSight(target);
                case 5 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void repel(LivingEntity target) {
        Location before = target.getLocation();
        Location caster = player.getLocation();
        if (!BloodRules.finalafloat_repel(before.getX(), before.getZ(), caster.getX(), caster.getZ(),
                direction.getX(), direction.getZ(), push, stroke)) return;
        double driftLimit = stroke[2];
        Vector impulse = new Vector(stroke[0], 0, stroke[1]);
        if (!CastChecks.canMove(this, target, impulse)) return;
        GeneralMethods.trySetVelocity(this, target, impulse.clone(), (actor, actual) ->
                actor == target && BloodRules.flood_impulse(actual.getX(), actual.getY(), actual.getZ(),
                        impulse.getX(), impulse.getZ(), push) && target.getWorld() == world && eligible(target)
                        && before.distanceSquared(target.getLocation()) < driftLimit && CastChecks.canMove(this, target, actual));
    }

    @Override public String getName() { return "SweatLash"; }
    @Override public Location getLocation() { return head != null ? head.clone() : player == null ? null : player.getEyeLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.SweatLash.consumesSustainedStamina; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SweatLash.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SweatLash.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SweatLash.isCollidable; }
}
