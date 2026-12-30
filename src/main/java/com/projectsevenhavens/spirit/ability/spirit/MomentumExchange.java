package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Select two opponents and exchange their current movement, not their positions. */
public final class MomentumExchange extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.MomentumExchange.";
    private World world;
    private LivingEntity first;
    private boolean resolving;
    private double range, maxSpeed, maxVertical;
    private int timeout;
    private long cooldown;

    private MomentumExchange(Player player) {
        super(player);
        var gate1992 = BloodGate.MomentumExchange_MomentumExchange_gate1.observe(bPlayer == null);
        if (gate1992.probe == 2) gate1992 = gate1992.observe(bPlayer.canBend(this));
        if (gate1992.probe == 3) gate1992 = gate1992.observe(canSelect());
        if (gate1992.accept()) return;
        var cfg = SpiritModule.getConfig();
        world = player.getWorld();
        double[] limits = new double[4];
        cooldown = BloodRules.ghosts_momentum_settings(cfg.getDouble(CONFIG + "Range", BloodTuning.Read_MomentumExchange_Range),
                cfg.getDouble(CONFIG + "MaximumSpeed", BloodTuning.Read_MomentumExchange_MaximumSpeed), cfg.getDouble(CONFIG + "MaximumVertical", BloodTuning.Read_MomentumExchange_MaximumVertical),
                cfg.getInt(CONFIG + "SelectionTimeoutTicks", BloodTuning.Read_MomentumExchange_SelectionTimeoutTicks), cfg.getLong(CONFIG + "Cooldown", BloodTuning.Read_MomentumExchange_Cooldown), limits);
        range = limits[0];
        maxSpeed = limits[1];
        maxVertical = limits[2];
        timeout = (int) limits[3];
        LivingEntity target = aimedTarget();
        if (target == null) return;
        first = target;
        var effectGate368 = BloodGate.MomentumExchange_MomentumExchange_effect1.observe(beginSelection());
        if (effectGate368.probe == 2) effectGate368 = effectGate368.observe(live());
        if (effectGate368.accept()) remove();
    }

    public static void punch(Player player) {
        var active = getAbility(player, MomentumExchange.class);
        if (active == null) new MomentumExchange(player);
        else active.finish();
    }

    public static void cancel(Player player) {
        var active = getAbility(player, MomentumExchange.class);
        if (active != null) active.remove();
    }

    private boolean canSelect() {
        return selectedAtOrigin(world == null ? player.getWorld() : world)
                && SpiritRelocation.allowed(this, player.getLocation());
    }

    private boolean valid(LivingEntity target, Location eye) {
        var decision948 = BloodGate.MomentumExchange_valid_decision1.observe(SpiritRelocation.opponent(this, target));
        if (decision948.probe == 2) decision948 = decision948.observe(com.projectsevenhavens.util.MovementHandler.isStopped(target));
        if (decision948.probe == 3) decision948 = decision948.observe(com.projectsevenhavens.waterbending.blood.Bloodbending.isBloodbent(target));
        if (decision948.accept()) return false;
        var center = target.getBoundingBox().getCenter().toLocation(world);
        var delta = center.toVector().subtract(eye.toVector());
        var decision949 = BloodGate.MomentumExchange_valid_decision2.observe(delta.lengthSquared() <= range * range);
        if (decision949.probe == 2) decision949 = decision949.observe(SpiritRelocation.allowed(this, center));
        if (decision949.probe == 3) decision949 = decision949.observe(AirMovementRoute.clear(this, eye, delta, .1));
        return decision949.accept();
    }

    private LivingEntity aimedTarget() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector axis = eye.getDirection().normalize();
        LivingEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var candidate : world.getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living)) continue;
            var liveBranch591 = BloodGate.MomentumExchange_aimedTarget_branch1.observe(living.equals(player));
            if (liveBranch591.probe == 2) liveBranch591 = liveBranch591.observe(first != null);
            if (liveBranch591.probe == 3) liveBranch591 = liveBranch591.observe(living.getUniqueId().equals(first.getUniqueId()));
            if (liveBranch591.accept()) continue;
            var center = living.getBoundingBox().getCenter().subtract(eye.toVector());
            double distance = center.lengthSquared();
            var decision950 = BloodGate.MomentumExchange_aimedTarget_decision1.observe(BloodRules.ghosts_momentum(center.getX(), center.getY(), center.getZ(), axis.getX(), axis.getY(), axis.getZ(), range, living.getBoundingBox().getWidthX(), nearestDistance));
            if (decision950.probe == 2) decision950 = decision950.observe(valid(living, eye));
            if (decision950.accept()) continue;
            nearest = living;
            nearestDistance = distance;
        }
        return nearest;
    }

    private int selection() {
        if (!canSelect()) return 0;
        int phase = BloodRules.finalselfward_selection(getRunningTicks(), timeout);
        return phase != 0 && bPlayer.canBend(this) && valid(first, player.getEyeLocation())
                && !isRemoved() && getAbility(player, MomentumExchange.class) == this ? phase : 0;
    }

    private boolean live() {
        return selection() != 0;
    }

    @Override public void progress() {
        int phase = selection();
        if (phase == 0) {
            remove();
            return;
        }
        if (phase == 2) {
            var cue = first.getLocation().add(0, first.getHeight() + .2, 0);
            if (SpiritRelocation.allowed(this, cue)) player.spawnParticle(Particle.END_ROD, cue, 1, 0, 0, 0, 0);
        }
    }

    private void finish() {
        if (resolving) return;
        resolving = true;
        boolean attempted = false;
        try {
            boolean prepared = live();
            LivingEntity second = prepared ? aimedTarget() : null;
            int[] steps = new int[18];
            double[] trail = new double[6];
            int count = BloodRules.connected_exchange(prepared, second != null, steps, trail);
            Vector toFirst = null, toSecond = null;
            AbilityVelocityAffectEntityEvent moveOne = null, moveTwo = null;
            for (int i = 0; i < count; i++) {
                switch (steps[i]) {
                    case BloodRules.CONNECTED_OP_END -> { remove(); return; }
                    case BloodRules.CONNECTED_OP_SNAPSHOT -> {
                        attempted = true;
                        toFirst = Motion.bound(second.getVelocity(), maxSpeed, maxVertical);
                        toSecond = Motion.bound(first.getVelocity(), maxSpeed, maxVertical);
                    }
                    case BloodRules.CONNECTED_OP_FIRST_ROUTE -> { if (!impulse(first, toFirst)) return; }
                    case BloodRules.CONNECTED_OP_SECOND_ROUTE -> { if (!impulse(second, toSecond)) return; }
                    case BloodRules.CONNECTED_OP_FIRST_HOOK -> {
                        moveOne = new AbilityVelocityAffectEntityEvent(this, first, toFirst);
                        moveTwo = new AbilityVelocityAffectEntityEvent(this, second, toSecond);
                        Bukkit.getPluginManager().callEvent(moveOne);
                    }
                    case BloodRules.CONNECTED_OP_FIRST_RESULT -> {
                        var gate1993 = BloodGate.MomentumExchange_finish_gate1.observe(moveOne.isCancelled());
                        if (gate1993.probe == 2) gate1993 = gate1993.observe(moveOne.getAffected() != first);
                        if (gate1993.probe == 3) gate1993 = gate1993.observe(finiteMotion(moveOne.getVelocity()));
                        if (gate1993.accept()) return;
                    }
                    case BloodRules.CONNECTED_OP_PAIR -> { var liveBranch592 = BloodGate.MomentumExchange_finish_branch1.observe(live());
                    if (liveBranch592.probe == 2) liveBranch592 = liveBranch592.observe(valid(second, player.getEyeLocation()));
                    if (liveBranch592.accept()) return; }
                    case BloodRules.CONNECTED_OP_PRESENT -> { if (isRemoved()) return; }
                    case BloodRules.CONNECTED_OP_SECOND_HOOK -> Bukkit.getPluginManager().callEvent(moveTwo);
                    case BloodRules.CONNECTED_OP_BOTH_RESULTS -> {
                        var gate1994 = BloodGate.MomentumExchange_finish_gate2.observe(moveOne.isCancelled());
                        if (gate1994.probe == 2) gate1994 = gate1994.observe(moveTwo.isCancelled());
                        if (gate1994.probe == 3) gate1994 = gate1994.observe(moveOne.getAffected() != first);
                        if (gate1994.probe == 4) gate1994 = gate1994.observe(moveTwo.getAffected() != second);
                        if (gate1994.probe == 5) gate1994 = gate1994.observe(finiteMotion(moveOne.getVelocity()));
                        if (gate1994.probe == 6) gate1994 = gate1994.observe(finiteMotion(moveTwo.getVelocity()));
                        if (gate1994.accept()) return;
                    }
                    case BloodRules.CONNECTED_OP_BOUND -> {
                        toFirst = Motion.bound(moveOne.getVelocity(), maxSpeed, maxVertical);
                        toSecond = Motion.bound(moveTwo.getVelocity(), maxSpeed, maxVertical);
                    }
                    case BloodRules.CONNECTED_OP_PAY -> { if (!Stamina.spend(this, false)) return; }
                    case BloodRules.CONNECTED_OP_APPLY -> {
                        first.setVelocity(toFirst);
                        second.setVelocity(toSecond);
                    }
                    case BloodRules.CONNECTED_OP_COOLDOWN -> bPlayer.addCooldown(this);
                    case BloodRules.CONNECTED_OP_DRAW -> {
                        if (first.getWorld() != world || second.getWorld() != world) return;
                        var origin = first.getLocation().add(0, 1, 0);
                        var delta = second.getLocation().add(0, 1, 0).subtract(origin).toVector();
                        for (double fraction : trail) {
                            var point = origin.clone().add(delta.clone().multiply(fraction));
                            if (SpiritRelocation.allowed(this, point)) world.spawnParticle(Particle.ENCHANT, point, 1, 0, 0, 0, 0);
                        }
                    }
                    default -> throw new IllegalStateException("Unknown exchange action");
                }
            }
        } finally {
            resolving = false;
            var effectGate369 = BloodGate.MomentumExchange_finish_effect1.observe(attempted);
            if (effectGate369.probe == 2) effectGate369 = effectGate369.observe(isRemoved());
            if (effectGate369.accept()) remove();
        }
    }

    private static boolean finiteMotion(Vector velocity) {
        var policy = BloodGate.MomentumExchange_finiteMotion;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> velocity != null;
                case 2 -> Double.isFinite(velocity.lengthSquared());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean impulse(LivingEntity target, Vector velocity) {
        var policy = BloodGate.MomentumExchange_impulse;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> finiteMotion(velocity);
                case 2 -> SpiritRelocation.opponent(this, target);
                case 3 -> AirMovementRoute.permitted(this, target.getLocation(), velocity);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static final class Motion {
        static boolean aimed(Vector axis, Vector center, double range, double width) {
            return BloodRules.spirit_aim(center.getX(), center.getY(), center.getZ(),
                    axis.getX(), axis.getY(), axis.getZ(), range, width);
        }

        static Vector bound(Vector original, double maximum, double vertical) {
            double[] v = {original.getX(), original.getY(), original.getZ()};
            BloodRules.spirit_momentum(maximum, vertical, v);
            return original.clone().setX(v[0]).setY(v[1]).setZ(v[2]);
        }
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.MomentumExchange.consumesSustainedStamina; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_MomentumExchange_Enabled); }
    @Override public String getName() { return "MomentumExchange"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.MomentumExchange.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.MomentumExchange.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.MomentumExchange.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.MomentumExchange.isIgniteAbility; }
}
