package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.BloodInputs;
import com.projectsevenhavens.waterbending.blood.BloodStruggle.Food;
import com.projectsevenhavens.wilds.Wilds;

/** One bar owns one ordered formation. A body can belong to at most one controller. */
public final class BloodControl extends BloodAbility implements MultiAbility {
    private enum Mode {
        Add, Fight, Hurt, Weaken, Control, Mapping, PassOut, Kill, Exit;
        final String key = name().toLowerCase(Locale.ROOT);
    }

    private static final Mode[] MODES = Mode.values();
    private static final Map<UUID, BloodControl> OWNERS = new HashMap<>();

    static final class Hold {
        final LivingEntity body, previous;
        final long acquired = getCurrentTick();
        Location anchor;
        boolean clearedTarget;

        Hold(LivingEntity body) {
            this.body = body;
            anchor = body.getLocation();
            previous = body instanceof Mob mob ? mob.getTarget() : null;
        }
    }

    private final Map<UUID, Hold> holds = new LinkedHashMap<>();
    private final Map<LivingEntity, BloodTargets.Pulse> incoming = new LinkedHashMap<>();
    private final BloodMap map = new BloodMap();
    private final BloodFormation formation = new BloodFormation(this);
    private World world;
    private double range;
    private record Policy(double paddedRange, double captureTolerance, int add, int passOut, int kill) {}
    private Policy policy;
    private int savedSlot;
    private Object overlay;
    private long nextAction, lastAdd = -1, nextScan;
    private boolean fighting, used, closing, dispatching;
    private Mode lastMode;
    private BloodStruggle contest;

    public BloodControl(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate2659 = BloodGate.BloodControl_BloodControl_gate1.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate2659.probe == 2) gate2659 = gate2659.observe(canExit());
            if (gate2659.accept()) return;
            world = player.getWorld();
            range = BloodRules.heal_limits(Wilds.number(this, "range", BloodTuning.Wilds_BloodControl_Range), true);
            double[] measures = new double[2];
            int[] fees = new int[3];
            savedSlot = BloodRules.veins_bar(bPlayer.getCurrentSlot(), range, measures, fees);
            policy = new Policy(measures[0], measures[1], fees[0], fees[1], fees[2]);
            start(false);
            var gate2660 = BloodGate.BloodControl_BloodControl_gate2.observe(CastChecks.active(this));
            if (gate2660.probe == 2) gate2660 = gate2660.observe(bPlayer.canBend(this));
            if (gate2660.probe == 3) gate2660 = gate2660.observe(CastChecks.bound(this, savedSlot));
            if (gate2660.probe == 4) gate2660 = gate2660.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate2660.accept()) { remove(); return; }
            MultiAbilityManager.bindMultiAbility(player, getName());
            if (!MultiAbilityManager.hasMultiAbilityBound(player, getName())) { remove(); return; }
            overlay = MultiAbilityManager.getSessionToken(player);
            var gate2661 = BloodGate.BloodControl_BloodControl_gate3.observe(active());
            if (gate2661.probe == 2) gate2661 = gate2661.observe(Stamina.spend(this, false));
            if (gate2661.accept()) { remove(); return; }
            ChatUtil.castStarted(this);
            hud();
        });
    }

    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() {
        var entries = new ArrayList<MultiAbilityInfoSub>();
        for (Mode mode : MODES) entries.add(new MultiAbilityInfoSub(mode.name(), Element.BLOOD));
        return entries;
    }

    // The slot manager enforces this permission before it lets the player select Exit.
    private boolean canExit() { return player.hasPermission("bending.ability.BloodControl.Exit"); }

    private boolean active() {
        var policy = BloodGate.BloodControl_active;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> overlay != null;
                case 3 -> player.getWorld() == world;
                case 4 -> canExit();
                case 5 -> MultiAbilityManager.getSessionToken(player) == overlay;
                case 6 -> CastChecks.bound(this, savedSlot);
                case 7 -> CastChecks.maintain(this, false);
                case 8 -> MultiAbilityManager.getSessionToken(player) == overlay;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Mode mode() { return MODES[bPlayer.getCurrentSlot()]; }

    private boolean enabled(Mode mode) {
        var decision1268 = BloodGate.BloodControl_enabled_decision1.observe(mode == Mode.Exit);
        if (decision1268.probe == 2) decision1268 = decision1268.observe(Wilds.flag(this, "mode-" + mode.key, BloodTuning.Wilds_BloodControl_Mode_mode_key));
        if (decision1268.probe == 3) decision1268 = decision1268.observe(player.hasPermission("bending.ability.BloodControl." + mode.name()));
        return decision1268.accept();
    }

    boolean mapping() {
        var policy = BloodGate.BloodControl_mapping;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> player.getWorld() == world;
                case 4 -> mode() == Mode.Mapping;
                case 5 -> enabled(Mode.Mapping);
                case 6 -> overlay == MultiAbilityManager.getSessionToken(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean sense(LivingEntity body) {
        BloodControl owner = OWNERS.get(body.getUniqueId());
        var decision1269 = BloodGate.BloodControl_sense_decision1.observe(owner == null);
        if (decision1269.probe == 2) decision1269 = decision1269.observe(owner == this);
        if (decision1269.probe == 3) decision1269 = decision1269.observe(Bloodbending.isBloodbent(body));
        if (decision1269.probe == 4) decision1269 = decision1269.observe(BloodTargets.eligible(this, body));
        return decision1269.accept();
    }

    static BloodControl owner(Entity body) {
        BloodControl owner = body == null ? null : OWNERS.get(body.getUniqueId());
        if (owner == null) return null;
        Hold hold = owner.holds.get(body.getUniqueId());
        return hold != null && hold.body == body ? owner : null;
    }

    public static boolean held(Entity body) { return owner(body) != null; }

    boolean struggling(Player target) {
        var policy = BloodGate.BloodControl_struggling;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> contest != null;
                case 2 -> contest.victim == target;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean compelled(LivingEntity body, LivingEntity target) {
        BloodControl owner = owner(body);
        var decision1270 = BloodGate.BloodControl_compelled_decision1.observe(owner != null);
        if (decision1270.probe == 2) decision1270 = decision1270.observe(owner.formation.compelled(body, target));
        return decision1270.accept();
    }

    public static boolean resist(Player victim) {
        BloodControl owner = owner(victim);
        var gate2662 = BloodGate.BloodControl_resist_gate1.observe(owner == null);
        if (gate2662.probe == 2) gate2662 = gate2662.observe(owner.contest == null);
        if (gate2662.probe == 3) gate2662 = gate2662.observe(owner.contest.victim != victim);
        if (gate2662.accept()) return false;
        owner.contest.update(true);
        return true;
    }

    public static void releaseBody(Entity body) {
        BloodControl owner = owner(body);
        if (owner != null) owner.release(body);
    }

    private boolean controllable(LivingEntity body) {
        var policy = BloodGate.BloodControl_controllable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> body.isInsideVehicle();
                case 2 -> body.hasMetadata("BendingMovementImmunity");
                case 3 -> MovementHandler.isStopped(body);
                case 4 -> sense(body);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean valid(Hold hold) {
        var decision1271 = BloodGate.BloodControl_valid_decision1.observe(hold != null);
        if (decision1271.probe == 2) decision1271 = decision1271.observe(BloodRules.heal_valid(holds.get(hold.body.getUniqueId()) == hold, closing, isRemoved(), player.getWorld() == world, getCurrentTick(), hold.acquired));
        if (decision1271.probe == 3) decision1271 = decision1271.observe(controllable(hold.body));
        if (decision1271.probe == 4) decision1271 = decision1271.observe(BloodTargets.reachable(this, hold.body, policy.paddedRange()));
        return decision1271.accept();
    }

    private void release(Entity body) {
        var hold = holds.remove(body.getUniqueId());
        var liveBranch689 = BloodGate.BloodControl_release_branch1.observe(hold == null);
        if (liveBranch689.probe == 2) liveBranch689 = liveBranch689.observe(OWNERS.remove(body.getUniqueId(), this));
        if (liveBranch689.accept()) return;
        var liveBranch690 = BloodGate.BloodControl_release_branch2.observe(contest != null);
        if (liveBranch690.probe == 2) liveBranch690 = liveBranch690.observe(contest.victim == body);
        if (liveBranch690.accept()) contest = null;
        if (body instanceof Player target) {
            var liveBranch691 = BloodGate.BloodControl_release_branch3.observe(target.isOnline());
            if (liveBranch691.probe == 2) liveBranch691 = liveBranch691.observe(target.isDead());
            if (liveBranch691.accept()) {
            ChatUtil.sendActionBar(UiColors.POSITIVE + "Released from BloodControl", target);
        }
        }
        if (hold.clearedTarget && body instanceof Mob mob && mob.isValid() && !mob.isDead() && mob.getTarget() == null
                && hold.previous != null && hold.previous.isValid() && !hold.previous.isDead()
                && hold.previous.getWorld() == mob.getWorld()) {
            try {
                mob.setTarget(hold.previous);
            } catch (RuntimeException failure) {
                // A failed native target restore must not strand the other holds or the caster's bar.
                ProjectSevenHavens.log.log(java.util.logging.Level.WARNING,
                        "Could not restore a released BloodControl mob target", failure);
            }
        }
    }

    private boolean pay(Mode action, int fallback) {
        int debit = BloodRules.finalhemostasis_debit(action.ordinal(), getCurrentTick(), nextAction);
        var gate2663 = BloodGate.BloodControl_pay_gate1.observe(debit < 0);
        if (gate2663.probe == 2) gate2663 = gate2663.observe(active());
        if (gate2663.probe == 3) gate2663 = gate2663.observe(action != mode());
        if (gate2663.probe == 4) gate2663 = gate2663.observe(enabled(action));
        if (gate2663.accept()) return false;
        double amount = BloodRules.heal_amount(Wilds.number(this, action.key + "-cost", fallback), false);
        if (!Stamina.spendAmount(this, amount)) { remove(); return false; }
        long[] state = new long[1];
        boolean timed = debit == 1;
        fighting = BloodRules.veins_paid(action.ordinal(), timed ? getCurrentTick() : 0, nextAction,
                timed ? Wilds.ticks(this, "action-cooldown", BloodTuning.Wilds_BloodControl_ActionCooldown) : 0,
                fighting, state);
        nextAction = state[0];
        used = true;
        return true;
    }

    private void add() {
        if (!BloodRules.plant_capture(lastAdd, getCurrentTick(), holds.size(), incoming.size(),
                Wilds.ticks(this, "targets", BloodTuning.Wilds_BloodControl_Targets), OWNERS.size())) return;
        lastAdd = getCurrentTick();
        LivingEntity target = BloodTargets.select(this, range, body -> !held(body) && !incoming.containsKey(body) && controllable(body));
        var gate2664 = BloodGate.BloodControl_add_gate1.observe(target == null);
        if (gate2664.probe == 2) gate2664 = gate2664.observe(CastChecks.canMove(this, target, new Vector()));
        if (gate2664.accept()) return;
        incoming.put(target, new BloodTargets.Pulse(this));
    }

    private void advancePulses() {
        for (LivingEntity target : List.copyOf(incoming.keySet())) {
            var pulse = incoming.get(target);
            var liveBranch692 = BloodGate.BloodControl_advancePulses_branch1.observe(pulse == null);
            if (liveBranch692.probe == 2) liveBranch692 = liveBranch692.observe(active());
            if (liveBranch692.accept()) return;
            var decision1272 = BloodGate.BloodControl_advancePulses_decision1.observe(mode() == Mode.Add);
            if (decision1272.probe == 2) decision1272 = decision1272.observe(contest == null);
            if (decision1272.probe == 3) decision1272 = decision1272.observe(enabled(Mode.Add));
            if (decision1272.probe == 4) decision1272 = decision1272.observe(controllable(target));
            if (decision1272.probe == 5) decision1272 = decision1272.observe(held(target));
            if (decision1272.probe == 6) decision1272 = decision1272.observe(pulse.advance(this, target, policy.paddedRange()));
            boolean advanced = decision1272.accept();
            int action = BloodRules.plasma_capture(advanced, advanced && pulse.arrived(), true, OWNERS.size());
            if (action < 0) incoming.remove(target);
            else {
                var liveBranch693 = BloodGate.BloodControl_advancePulses_branch2.observe(action > 0);
                if (liveBranch693.probe == 2) liveBranch693 = liveBranch693.observe(incoming.remove(target, pulse));
                if (liveBranch693.probe == 3) liveBranch693 = liveBranch693.observe(action == 1);
                if (liveBranch693.accept()) capture(target);
            }
        }
    }

    private void capture(LivingEntity target) {
        // An addon may veto or redirect the arresting impulse. Only a valid original body costs stamina.
        Location from = target.getLocation();
        if (!GeneralMethods.trySetVelocity(this, target, new Vector(), (actual, velocity) ->
                actual == target && target.getWorld() == from.getWorld() && target.getLocation().distanceSquared(from) < policy.captureTolerance()
                && CastChecks.canMove(this, target, velocity) && controllable(target)
                && BloodTargets.reachable(this, target, policy.paddedRange()) && !held(target) && pay(Mode.Add, policy.add()))) return;
        var hold = new Hold(target);
        OWNERS.put(target.getUniqueId(), this);
        holds.put(target.getUniqueId(), hold);
        HorizontalVelocityTracker.remove(target);
        AirAbility.breakBreathbendingHold(target);
    }

    public void punch() {
        if (dispatching) return;
        dispatching = true;
        try {
            dispatch();
        } finally {
            dispatching = false;
        }
    }

    private void dispatch() {
        if (!active()) { remove(); return; }
        Mode selected = mode();
        int[] fee = new int[2];
        int plan = BloodRules.finalhemostasis_dispatch(selected.ordinal(), contest != null,
                contest == null && enabled(selected), getCurrentTick(), nextAction, fee);
        List<Hold> group = List.of();
        while (plan != 0) {
            int operation = plan & 15;
            plan >>>= 4;
            switch (operation) {
                case BloodRules.VEINS_OP_CLOSE -> remove();
                case BloodRules.VEINS_OP_ADD -> add();
                case BloodRules.VEINS_OP_GROUP -> {
                    group = holds.values().stream().filter(this::valid).toList();
                    if (group.isEmpty()) return;
                }
                case BloodRules.VEINS_OP_PAY -> {
                    if (!pay(selected, fee[0])) plan = fee[1];
                }
                case BloodRules.VEINS_OP_HURT -> {
                    double[] hit = new double[1];
                    if (BloodRules.finalhemostasis_damage(Wilds.number(this, "hurt-damage",
                            BloodTuning.Wilds_BloodControl_HurtDamage), hit)) {
                        for (Hold hold : group) if (valid(hold)) DamageHandler.damageEntityConfirmed(hold.body, hit[0], this);
                    }
                }
                case BloodRules.VEINS_OP_WEAKEN -> weaken(group);
                case BloodRules.VEINS_OP_DRAIN -> passOut(group);
                case BloodRules.VEINS_OP_KILL -> kill();
                case BloodRules.VEINS_OP_HUD -> { if (!closing) hud(); }
                default -> throw new IllegalStateException("Unknown BloodControl operation");
            }
        }
    }

    private void weaken(List<Hold> group) {
        int[] options = new int[2];
        int order = BloodRules.finalhemostasis_weaken(Wilds.ticks(this, "weaken-duration", BloodTuning.Wilds_BloodControl_WeakenDuration), Wilds.ticks(this, "weaken-level", BloodTuning.Wilds_BloodControl_WeakenLevel), options);
        int duration = options[0], amplifier = options[1];
        for (Hold hold : group) {
            for (int plan = order; plan != 0; plan >>>= 4) {
                var type = switch (plan & 15) {
                    case BloodRules.FINALHEMOSTASIS_OP_WEAKNESS -> PotionEffectType.WEAKNESS;
                    case BloodRules.FINALHEMOSTASIS_OP_SLOW -> PotionEffectType.SLOWNESS;
                    case BloodRules.FINALHEMOSTASIS_OP_FATIGUE -> PotionEffectType.MINING_FATIGUE;
                    default -> throw new IllegalStateException("Unknown BloodControl weakening effect");
                };
                if (!valid(hold)) break;
                var effect = hold.body.getPotionEffect(type);
                if (BloodRules.heal_replace(effect != null, effect == null ? 0 : effect.getAmplifier(),
                        effect != null && effect.isInfinite(), effect == null ? 0 : effect.getDuration(), amplifier, duration)) {
                    hold.body.addPotionEffect(new PotionEffect(type, duration, amplifier));
                }
            }
        }
    }

    private void passOut(List<Hold> group) {
        int[] fees = new int[2];
        int requested = Wilds.ticks(this, "hunger-cost", BloodTuning.Wilds_BloodControl_HungerCost);
        int minimum = Wilds.ticks(this, "hunger-floor", BloodTuning.Wilds_BloodControl_HungerFloor);
        double configured = Wilds.number(this, "health-cost", BloodTuning.Wilds_BloodControl_HealthCost);
        double[] health = new double[2];
        int food = player.getFoodLevel();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        double current = player.getHealth();
        if (!BloodRules.finalhemostasis_drain(requested, minimum, food, creative, current, configured, health, fees)) return;
        int hunger = fees[0], floor = fees[1];
        boolean paid = false;
        int[] cost = new int[1];
        victims: for (Hold hold : group) {
            if (!(hold.body instanceof Player victim)) continue;
            int debit = BloodRules.heal_drain(victim.getFoodLevel(), floor, paid);
            var gate2665 = BloodGate.BloodControl_passOut_gate1.observe(debit == 0);
            if (gate2665.probe == 2) gate2665 = gate2665.observe(valid(hold));
            if (gate2665.accept()) continue;
            int plan = BloodRules.veins_drain(debit, victim.getFoodLevel(), floor, health[0], cost);
            Food target = new Food(victim, cost[0]);
            Food caster = null;
            for (; plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.VEINS_OP_VICTIM -> {
                        var gate2666 = BloodGate.BloodControl_passOut_gate2.observe(target.approve());
                        if (gate2666.probe == 2) gate2666 = gate2666.observe(target.current());
                        if (gate2666.probe == 3) gate2666 = gate2666.observe(active());
                        if (gate2666.probe == 4) gate2666 = gate2666.observe(valid(hold));
                        if (gate2666.accept()) continue victims;
                    }
                    case BloodRules.VEINS_OP_CASTER -> {
                        caster = new Food(player, hunger);
                        var decision1273 = BloodGate.BloodControl_passOut_decision1.observe(caster.before() < hunger);
                        if (decision1273.probe == 2) decision1273 = decision1273.observe(caster.approve());
                        if (decision1273.probe == 3) decision1273 = decision1273.observe(active());
                        if (decision1273.probe == 4) decision1273 = decision1273.observe(valid(hold));
                        if (decision1273.probe == 5) decision1273 = decision1273.observe(caster.current());
                        if (decision1273.probe == 6) decision1273 = decision1273.observe(target.current());
                        if (decision1273.probe == 7) decision1273 = decision1273.observe(BloodRules.veins_health(player.getHealth(), configured, health));
                        if (decision1273.probe == 8) decision1273 = decision1273.observe(pay(Mode.PassOut, policy.passOut()));
                        if (decision1273.accept()) return;
                    }
                    case BloodRules.VEINS_OP_HEALTH -> {
                        BloodRules.veins_health(player.getHealth(), configured, health);
                        player.setHealth(health[1]);
                    }
                    case BloodRules.VEINS_OP_SOURCE -> { caster.apply(); paid = true; }
                    case BloodRules.VEINS_OP_TARGET -> target.apply();
                    default -> throw new IllegalStateException("Unknown hunger operation");
                }
            }
        }
    }

    private void kill() {
        var target = BloodTargets.select(this, range, body -> owner(body) == this);
        var gate2667 = BloodGate.BloodControl_kill_gate1.observe(target == null);
        if (gate2667.probe == 2) gate2667 = gate2667.observe(valid(holds.get(target.getUniqueId())));
        if (gate2667.probe == 3) gate2667 = gate2667.observe(pay(Mode.Kill, policy.kill()));
        if (gate2667.accept()) return;
        int order = BloodRules.finalhemostasis_kill(player.getFoodLevel(), target instanceof Player, false);
        for (int plan = order; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.VEINS_OP_COLLAPSE -> collapse();
                case BloodRules.VEINS_OP_STRUGGLE -> {
                    fighting = false;
                    contest = new BloodStruggle(this, (Player) target);
                    contest.begin();
                }
                case BloodRules.VEINS_OP_DAMAGE -> {
                    double[] hit = new double[1];
                    if (BloodRules.finalhemostasis_damage(Wilds.number(this, "mob-damage",
                            BloodTuning.Wilds_BloodControl_MobDamage), hit)) DamageHandler.damageEntityConfirmed(target, hit[0], this);
                }
                case BloodRules.VEINS_OP_FOOD -> {
                    var cost = new Food(player, BloodRules.heal_cost(Wilds.ticks(this, "mob-food-cost",
                            BloodTuning.Wilds_BloodControl_MobFoodCost), false));
                    var effectGate506 = BloodGate.BloodControl_kill_effect1.observe(active());
                    if (effectGate506.probe == 2) effectGate506 = effectGate506.observe(cost.approve());
                    if (effectGate506.probe == 3) effectGate506 = effectGate506.observe(active());
                    if (effectGate506.probe == 4) effectGate506 = effectGate506.observe(cost.current());
                    if (effectGate506.accept()) cost.apply();
                }
                case BloodRules.VEINS_OP_CHECK -> {
                    var effectGate507 = BloodGate.BloodControl_kill_effect2.observe(active());
                    if (effectGate507.probe == 2) effectGate507 = effectGate507.observe(BloodRules.finalhemostasis_kill(player.getFoodLevel(), false, true) == BloodRules.VEINS_OP_COLLAPSE);
                    if (effectGate507.accept()) collapse();
                }
                default -> throw new IllegalStateException("Unknown kill operation");
            }
        }
    }

    private void collapse() {
        BloodInputs.collapse(this, BloodRules.heal_cost(Wilds.ticks(this, "collapse-duration", BloodTuning.Wilds_BloodControl_CollapseDuration), true));
        remove();
    }

    boolean valid(BloodStruggle struggle) {
        var policy = BloodGate.BloodControl_valid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> contest == struggle;
                case 2 -> enabled(Mode.Kill);
                case 3 -> active();
                case 4 -> valid(holds.get(struggle.victim.getUniqueId()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void finish(BloodStruggle struggle, BloodStruggle.Outcome outcome) {
        if (contest != struggle) return;
        Player victim = struggle.victim;
        var decision1274 = BloodGate.BloodControl_finish_decision1.observe(outcome == BloodStruggle.Outcome.EXPIRED);
        if (decision1274.probe == 2) decision1274 = decision1274.observe(valid(struggle));
        boolean expired = decision1274.accept();
        contest = null;
        int verdict = BloodRules.heal_verdict(outcome == BloodStruggle.Outcome.EXHAUSTED, expired,
                outcome == BloodStruggle.Outcome.ESCAPED);
        boolean hit = false;
        for (int plan = BloodRules.veins_verdict(verdict, true); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.VEINS_OP_COLLAPSE -> { collapse(); return; }
                case BloodRules.VEINS_OP_DAMAGE -> {
                    double[] damage = new double[1];
                    // A veto or totem ends the attempt without a retry.
                    hit = BloodRules.finalhemostasis_damage(Wilds.number(this, "player-damage",
                            BloodTuning.Wilds_BloodControl_PlayerDamage), damage)
                            && DamageHandler.damageEntityConfirmed(victim, damage[0], this);
                }
                case BloodRules.VEINS_OP_RELEASE -> release(victim);
                default -> throw new IllegalStateException("Unknown struggle outcome");
            }
        }
        String result = hit ? "Blood struggle hit" : verdict == 2
                ? "Blood struggle escaped" : "Blood struggle ended";
        var effectGate508 = BloodGate.BloodControl_finish_effect1.observe(victim.isOnline());
        if (effectGate508.probe == 2) effectGate508 = effectGate508.observe(victim.isDead());
        if (effectGate508.accept()) ChatUtil.sendActionBar(UiColors.TEXT + result, victim);
        if (player.isOnline()) ChatUtil.sendActionBar(UiColors.TEXT + result, player);
    }

    @Override public void progress() {
        int duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_BloodControl_Duration);
        int stage = BloodRules.heal_tick(active(), getRunningTicks(), duration, !incoming.isEmpty());
        if (stage < 0) { remove(); return; }
        if (stage == 1) advancePulses();
        var gate2668 = BloodGate.BloodControl_progress_gate1.observe(closing);
        if (gate2668.probe == 2) gate2668 = gate2668.observe(isRemoved());
        if (gate2668.accept()) return;
        for (Hold hold : List.copyOf(holds.values())) if (!valid(hold)) release(hold.body);
        long[] state = new long[2];
        int phase = BloodRules.plasma_control(0, true, !holds.isEmpty(), false, 0, 0, 0, false, state);
        while (phase != BloodRules.PLASMA_OP_FORMATION) {
            switch (phase) {
                case BloodRules.PLASMA_OP_DEBIT -> {
                    boolean paid = Stamina.spendAmount(this, BloodRules.heal_rate(Wilds.number(this,
                            "active-stamina", BloodTuning.Wilds_BloodControl_ActiveStamina), false));
                    phase = BloodRules.plasma_control(phase, paid, false, false, 0, 0, 0, false, state);
                }
                case BloodRules.PLASMA_OP_MAPPING -> phase = BloodRules.plasma_control(phase, true, false,
                        mapping(), getCurrentTick(), nextScan, getRunningTicks(), map.size() > 0, state);
                case BloodRules.PLASMA_OP_SCAN -> {
                    boolean paid = Stamina.spendAmount(this, BloodRules.heal_rate(Wilds.number(this,
                            "mapping-stamina", BloodTuning.Wilds_BloodControl_MappingStamina), true));
                    phase = BloodRules.plasma_control(phase, paid, false, false,
                            paid ? getCurrentTick() : 0, 0, 0, false, state);
                    if (paid) {
                        nextScan = state[1];
                        map.scan(this, range);
                    }
                }
                case BloodRules.PLASMA_OP_CLEAR -> { map.clear(); phase = BloodRules.PLASMA_OP_FORMATION; }
                case BloodRules.PLASMA_OP_TRACK -> { map.track(this, range); phase = BloodRules.PLASMA_OP_FORMATION; }
                default -> { remove(); return; }
            }
        }

        boolean control = mode() == Mode.Control;
        int order = BloodRules.seed_formation_mode(control, control && enabled(Mode.Control),
                player.isSneaking(), contest != null, fighting);
        if (!holds.isEmpty()) formation.advance(List.copyOf(holds.values()), range, order == 1,
                order == 2 && enabled(Mode.Fight));
        switch (BloodRules.heal_hud(contest != null, closing, contest == null && !closing && mode() != lastMode, getRunningTicks())) {
            case 1 -> contest.update(false);
            case 2 -> hud();
        }
    }

    private void hud() {
        var liveBranch694 = BloodGate.BloodControl_hud_branch1.observe(contest != null);
        if (liveBranch694.probe == 2) liveBranch694 = liveBranch694.observe(closing);
        if (liveBranch694.accept()) return;
        Mode selected = lastMode = mode();
        boolean allowed = enabled(selected);
        String hint = switch (BloodRules.plasma_hint(selected.ordinal(), allowed, fighting,
                allowed && selected == Mode.Control && player.isSneaking())) {
            case 0 -> "Punch a target to add";
            case 1 -> "Punch to start fighting";
            case 2 -> "Punch to hurt the group";
            case 3 -> "Punch to weaken the group";
            case 4 -> "Hold sneak to guide";
            case 5 -> "Sensed " + map.size();
            case 6 -> "Punch to drain hunger";
            case 7 -> "Punch a selected target";
            case 8 -> "Punch to release targets";
            case 9 -> "Fighting · Punch to stop";
            case 10 -> "Guiding targets";
            default -> "Mode unavailable";
        };
        ChatUtil.sendActionBar(getElement().getColor() + getName() + UiColors.DOT + UiColors.TITLE + selected
                + UiColors.DOT + UiColors.TEXT + "Targets " + holds.size() + UiColors.DOT + UiColors.TEXT + hint, player);
    }

    public void switched(int nextSlot) {
        int reset = BloodRules.heal_switch(nextSlot);
        if ((reset & 1) != 0) map.clear();
        if ((reset & 2) != 0) incoming.clear();
    }

    @Override public void remove() {
        var gate2669 = BloodGate.BloodControl_remove_gate1.observe(closing);
        if (gate2669.probe == 2) gate2669 = gate2669.observe(isRemoved());
        if (gate2669.accept()) return;
        closing = true;
        incoming.clear();
        try {
            map.clear();
            for (Hold hold : List.copyOf(holds.values())) release(hold.body);
            var gate2670 = BloodGate.BloodControl_remove_gate2.observe(overlay != null);
            if (gate2670.probe == 2) gate2670 = gate2670.observe(MultiAbilityManager.getSessionToken(player) == overlay);
            if (gate2670.accept()) {
                var effectGate509 = BloodGate.BloodControl_remove_effect1.observe(player.isOnline());
                if (effectGate509.probe == 2) effectGate509 = effectGate509.observe(BloodInputs.held(player));
                if (effectGate509.accept()) ChatUtil.sendActionBar("", player);
                MultiAbilityManager.unbindMultiAbility(player);
            }
            if (BloodRules.veins_close(true, used, false, false)) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    @Override public String getName() { return "BloodControl"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() {
        int usedTicks = Wilds.ticks(this, "used-cooldown", BloodTuning.Wilds_BloodControl_UsedCooldown);
        long millis = BloodRules.plasma_cooldown(usedTicks);
        return millis == -1 ? Wilds.cooldown(this, BloodTuning.Wilds_BloodControl_Cooldown) : millis;
    }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.BloodControl.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.BloodControl.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.BloodControl.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.BloodControl.consumesSustainedStamina; }
}
