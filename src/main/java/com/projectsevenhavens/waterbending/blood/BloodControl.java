package com.projectsevenhavens.waterbending.blood;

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
    private int savedSlot;
    private Object overlay;
    private long nextAction, lastAdd = -1, nextScan;
    private boolean fighting, used, closing, dispatching;
    private Mode lastMode;
    private BloodStruggle contest;

    public BloodControl(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (MultiAbilityManager.hasMultiAbilityBound(player) || !canExit()) return;
            world = player.getWorld();
            range = Math.clamp(Wilds.number(this, "range", 16), 1, 64);
            savedSlot = bPlayer.getCurrentSlot() + 1;
            start(false);
            if (!CastChecks.active(this) || !bPlayer.canBend(this) || !CastChecks.bound(this, savedSlot)
                    || MultiAbilityManager.hasMultiAbilityBound(player)) { remove(); return; }
            MultiAbilityManager.bindMultiAbility(player, getName());
            if (!MultiAbilityManager.hasMultiAbilityBound(player, getName())) { remove(); return; }
            overlay = MultiAbilityManager.getSessionToken(player);
            if (!active() || !Stamina.spend(this, false)) { remove(); return; }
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
        return !closing && overlay != null && player.getWorld() == world && canExit()
                && MultiAbilityManager.getSessionToken(player) == overlay && CastChecks.bound(this, savedSlot)
                && CastChecks.maintain(this, false) && MultiAbilityManager.getSessionToken(player) == overlay;
    }

    private Mode mode() { return MODES[bPlayer.getCurrentSlot()]; }

    private boolean enabled(Mode mode) {
        return mode == Mode.Exit || Wilds.flag(this, "mode-" + mode.key, true)
                && player.hasPermission("bending.ability.BloodControl." + mode.name());
    }

    boolean mapping() {
        return !closing && !isRemoved() && player.getWorld() == world && mode() == Mode.Mapping
                && enabled(Mode.Mapping) && overlay == MultiAbilityManager.getSessionToken(player);
    }

    boolean sense(LivingEntity body) {
        BloodControl owner = OWNERS.get(body.getUniqueId());
        return (owner == null || owner == this) && !Bloodbending.isBloodbent(body) && BloodTargets.eligible(this, body);
    }

    static BloodControl owner(Entity body) {
        BloodControl owner = body == null ? null : OWNERS.get(body.getUniqueId());
        if (owner == null) return null;
        Hold hold = owner.holds.get(body.getUniqueId());
        return hold != null && hold.body == body ? owner : null;
    }

    public static boolean held(Entity body) { return owner(body) != null; }

    boolean struggling(Player target) { return contest != null && contest.victim == target; }

    public static boolean compelled(LivingEntity body, LivingEntity target) {
        BloodControl owner = owner(body);
        return owner != null && owner.formation.compelled(body, target);
    }

    public static boolean resist(Player victim) {
        BloodControl owner = owner(victim);
        if (owner == null || owner.contest == null || owner.contest.victim != victim) return false;
        owner.contest.update(true);
        return true;
    }

    public static void releaseBody(Entity body) {
        BloodControl owner = owner(body);
        if (owner != null) owner.release(body);
    }

    private boolean controllable(LivingEntity body) {
        return !body.isInsideVehicle() && !body.hasMetadata("BendingMovementImmunity")
                && !MovementHandler.isStopped(body) && sense(body);
    }

    boolean valid(Hold hold) {
        return hold != null && holds.get(hold.body.getUniqueId()) == hold && !closing && !isRemoved()
                && player.getWorld() == world && getCurrentTick() - hold.acquired < 12000
                && controllable(hold.body) && BloodTargets.reachable(this, hold.body, range + .45);
    }

    private void release(Entity body) {
        var hold = holds.remove(body.getUniqueId());
        if (hold == null || !OWNERS.remove(body.getUniqueId(), this)) return;
        if (contest != null && contest.victim == body) contest = null;
        if (body instanceof Player target && target.isOnline() && !target.isDead()) {
            ChatUtil.sendActionBar(UiColors.POSITIVE + "Released from BloodControl", target);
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
        if (action != Mode.Add && getCurrentTick() < nextAction || !active() || action != mode() || !enabled(action)) return false;
        double amount = Math.clamp(Wilds.number(this, action.key + "-cost", fallback), 0, 100);
        if (!Stamina.spendAmount(this, amount)) { remove(); return false; }
        if (action != Mode.Add) nextAction = getCurrentTick() + Wilds.ticks(this, "action-cooldown", 10);
        used = true;
        return true;
    }

    private void add() {
        if (lastAdd == getCurrentTick() || holds.size() + incoming.size() >= Math.clamp(Wilds.ticks(this, "targets", 8), 1, 8)
                || OWNERS.size() >= 128) return;
        lastAdd = getCurrentTick();
        LivingEntity target = BloodTargets.select(this, range, body -> !held(body) && !incoming.containsKey(body) && controllable(body));
        if (target == null || !CastChecks.canMove(this, target, new Vector())) return;
        incoming.put(target, new BloodTargets.Pulse(this));
    }

    private void advancePulses() {
        for (LivingEntity target : List.copyOf(incoming.keySet())) {
            var pulse = incoming.get(target);
            if (pulse == null || !active()) return;
            if (mode() != Mode.Add || contest != null || !enabled(Mode.Add) || !controllable(target)
                    || held(target) || !pulse.advance(this, target, range + .45)) incoming.remove(target);
            else if (pulse.arrived() && incoming.remove(target, pulse) && OWNERS.size() < 128) capture(target);
        }
    }

    private void capture(LivingEntity target) {
        // An addon may veto or redirect the arresting impulse. Only a valid original body costs stamina.
        Location from = target.getLocation();
        if (!GeneralMethods.trySetVelocity(this, target, new Vector(), (actual, velocity) ->
                actual == target && target.getWorld() == from.getWorld() && target.getLocation().distanceSquared(from) < .000001
                && CastChecks.canMove(this, target, velocity) && controllable(target)
                && BloodTargets.reachable(this, target, range + .45) && !held(target) && pay(Mode.Add, 10))) return;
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
        if (selected == Mode.Exit) { remove(); return; }
        if (contest != null || !enabled(selected)) return;
        if (selected == Mode.Add) {
            add();
        } else if (getCurrentTick() >= nextAction) {
            var group = holds.values().stream().filter(this::valid).toList();
            if (group.isEmpty()) return;
            switch (selected) {
                case Fight -> { if (pay(selected, 20)) fighting = !fighting; }
                case Hurt -> {
                    if (!pay(selected, 30)) return;
                    double amount = Math.clamp(Wilds.number(this, "hurt-damage", 2), 0, 1_000_000);
                    for (Hold hold : group) if (amount > 0 && valid(hold)) {
                        DamageHandler.damageEntityConfirmed(hold.body, amount, this);
                    }
                }
                case Weaken -> { if (pay(selected, 30)) weaken(group); }
                case PassOut -> passOut(group);
                case Kill -> kill();
                default -> { return; }
            }
        }
        if (!closing) hud();
    }

    private void weaken(List<Hold> group) {
        int duration = Math.clamp(Wilds.ticks(this, "weaken-duration", 200), 1, 12000);
        int amplifier = Math.clamp(Wilds.ticks(this, "weaken-level", 0), 0, 9);
        for (Hold hold : group) {
            for (var type : List.of(PotionEffectType.WEAKNESS, PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE)) {
                if (!valid(hold)) break;
                var effect = hold.body.getPotionEffect(type);
                if (effect == null || effect.getAmplifier() < amplifier
                        || effect.getAmplifier() == amplifier && !effect.isInfinite() && effect.getDuration() < duration) {
                    hold.body.addPotionEffect(new PotionEffect(type, duration, amplifier));
                }
            }
        }
    }

    private void passOut(List<Hold> group) {
        int hunger = Math.clamp(Wilds.ticks(this, "hunger-cost", 4), 0, 20);
        int floor = Math.clamp(Wilds.ticks(this, "hunger-floor", 2), 0, 20);
        double health = Math.max(0, Wilds.number(this, "health-cost", 2));
        if (player.getHealth() <= health || player.getFoodLevel() < hunger
                || hunger > 0 && player.getGameMode() == GameMode.CREATIVE) return;
        boolean paid = false;
        for (Hold hold : group) {
            if (!(hold.body instanceof Player victim) || victim.getFoodLevel() <= floor || !valid(hold)) continue;
            var target = new Food(victim, victim.getFoodLevel() - floor);
            if (!target.approve() || !target.current() || !active() || !valid(hold)) continue;
            if (!paid) {
                Food caster = new Food(player, hunger);
                if (caster.before() < hunger || !caster.approve() || !active() || !valid(hold)
                        || !caster.current() || !target.current() || player.getHealth() <= health
                        || !pay(Mode.PassOut, 50)) return;
                if (health > 0) player.setHealth(player.getHealth() - health);
                caster.apply();
                paid = true;
            }
            target.apply();
        }
    }

    private void kill() {
        var target = BloodTargets.select(this, range, body -> owner(body) == this);
        if (target == null || !valid(holds.get(target.getUniqueId())) || !pay(Mode.Kill, 100)) return;
        if (player.getFoodLevel() <= 3) { collapse(); return; }
        if (target instanceof Player victim) {
            fighting = false;
            contest = new BloodStruggle(this, victim);
            contest.begin();
        } else {
            double damage = Math.clamp(Wilds.number(this, "mob-damage", 24), 0, 1_000_000);
            if (damage > 0) DamageHandler.damageEntityConfirmed(target, damage, this);
            var cost = new Food(player, Math.clamp(Wilds.ticks(this, "mob-food-cost", 4), 0, 20));
            if (active() && cost.approve() && active() && cost.current()) cost.apply();
            if (active() && player.getFoodLevel() <= 3) collapse();
        }
    }

    private void collapse() {
        BloodInputs.collapse(this, Math.clamp(Wilds.ticks(this, "collapse-duration", 100), 1, 1200));
        remove();
    }

    boolean valid(BloodStruggle struggle) {
        return contest == struggle && enabled(Mode.Kill) && active() && valid(holds.get(struggle.victim.getUniqueId()));
    }

    void finish(BloodStruggle struggle, BloodStruggle.Outcome outcome) {
        if (contest != struggle) return;
        Player victim = struggle.victim;
        boolean expired = outcome == BloodStruggle.Outcome.EXPIRED && valid(struggle);
        contest = null;
        if (outcome == BloodStruggle.Outcome.EXHAUSTED) {
            collapse();
            return;
        }
        boolean hit = false;
        if (expired) {
            double damage = Math.clamp(Wilds.number(this, "player-damage", 1000), 0, 1_000_000);
            // Never set the target's health or retry a blocked hit. Both damage hooks and totems still apply.
            hit = damage > 0 && DamageHandler.damageEntityConfirmed(victim, damage, this);
        }
        release(victim);
        String result = hit ? "Blood struggle hit" : outcome == BloodStruggle.Outcome.ESCAPED
                ? "Blood struggle escaped" : "Blood struggle ended";
        if (victim.isOnline() && !victim.isDead()) ChatUtil.sendActionBar(UiColors.TEXT + result, victim);
        if (player.isOnline()) ChatUtil.sendActionBar(UiColors.TEXT + result, player);
    }

    @Override public void progress() {
        int duration = Wilds.ticks(this, "duration", 0);
        if (!active() || duration > 0 && getRunningTicks() >= duration) { remove(); return; }
        if (!incoming.isEmpty()) advancePulses();
        if (closing || isRemoved()) return;
        for (Hold hold : List.copyOf(holds.values())) if (!valid(hold)) release(hold.body);
        if (!holds.isEmpty() && !Stamina.spendAmount(this, Math.clamp(Wilds.number(this, "active-stamina", 50), 0, 50) / 20)) {
            remove();
            return;
        }
        if (mapping()) {
            if (getCurrentTick() >= nextScan) {
                if (!Stamina.spendAmount(this, Math.clamp(Wilds.number(this, "mapping-stamina", 10), 0, 20) / 2)) {
                    remove();
                    return;
                }
                nextScan = getCurrentTick() + 10;
                map.scan(this, range);
            }
            if (getRunningTicks() % 2 == 0) map.track(this, range);
        } else if (map.size() > 0) map.clear();

        boolean guiding = mode() == Mode.Control && enabled(Mode.Control) && player.isSneaking();
        if (!holds.isEmpty()) formation.advance(List.copyOf(holds.values()), range, guiding,
                !guiding && contest == null && fighting && enabled(Mode.Fight));
        if (contest != null) contest.update(false);
        else if (!closing && (mode() != lastMode || getRunningTicks() % 10 == 0)) hud();
    }

    private void hud() {
        if (contest != null || closing) return;
        Mode selected = lastMode = mode();
        String hint = !enabled(selected) ? "Mode unavailable" : switch (selected) {
            case Add -> "Punch a target to add";
            case Fight -> fighting ? "Fighting · Punch to stop" : "Punch to start fighting";
            case Hurt -> "Punch to hurt the group";
            case Weaken -> "Punch to weaken the group";
            case Control -> player.isSneaking() ? "Guiding targets" : "Hold sneak to guide";
            case Mapping -> "Sensed " + map.size();
            case PassOut -> "Punch to drain hunger";
            case Kill -> "Punch a selected target";
            case Exit -> "Punch to release targets";
        };
        ChatUtil.sendActionBar(getElement().getColor() + getName() + UiColors.DOT + UiColors.TITLE + selected
                + UiColors.DOT + UiColors.TEXT + "Targets " + holds.size() + UiColors.DOT + UiColors.TEXT + hint, player);
    }

    public void switched(int nextSlot) {
        if (nextSlot != Mode.Mapping.ordinal()) map.clear();
        if (nextSlot != Mode.Add.ordinal()) incoming.clear();
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        incoming.clear();
        try {
            map.clear();
            for (Hold hold : List.copyOf(holds.values())) release(hold.body);
            if (overlay != null && MultiAbilityManager.getSessionToken(player) == overlay) {
                if (player.isOnline() && !BloodInputs.held(player)) ChatUtil.sendActionBar("", player);
                MultiAbilityManager.unbindMultiAbility(player);
            }
            if (used) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    @Override public String getName() { return "BloodControl"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() {
        int usedTicks = Wilds.ticks(this, "used-cooldown", 60);
        return usedTicks == 60 ? Wilds.cooldown(this, 3000L) : usedTicks * 50L;
    }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
