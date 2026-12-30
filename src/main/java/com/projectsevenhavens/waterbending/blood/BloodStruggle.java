package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.FoodLevelChangeEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** A single server-tick deadline shared by the two HUDs and both resistance input paths. */
final class BloodStruggle {
    enum Outcome { ESCAPED, EXPIRED, EXHAUSTED, CANCELLED }

    /** Gather all participating food vetoes and check the snapshots before paying either party. */
    record Food(Player player, int before, int after, float saturation) {
        Food(Player player, int cost) {
            this(player, player.getFoodLevel(), BloodRules.plasma_food(player.getFoodLevel(), cost), player.getSaturation());
        }

        boolean approve() {
            if (before == after) return true;
            var gate2682 = BloodGate.BloodStruggle_approve_gate1.observe(player.getGameMode() == GameMode.CREATIVE);
            if (gate2682.probe == 2) gate2682 = gate2682.observe(player.getGameMode() == GameMode.SPECTATOR);
            if (gate2682.accept()) return false;
            var event = new FoodLevelChangeEvent(player, after);
            player.getServer().getPluginManager().callEvent(event);
            var decision1283 = BloodGate.BloodStruggle_approve_decision1.observe(event.isCancelled());
            if (decision1283.probe == 2) decision1283 = decision1283.observe(event.getFoodLevel() == after);
            return decision1283.accept();
        }

        boolean current() {
            var policy = BloodGate.BloodStruggle_current;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> player.isOnline();
                    case 2 -> player.isDead();
                    case 3 -> player.getGameMode() != GameMode.SPECTATOR;
                    case 4 -> before == after;
                    case 5 -> player.getGameMode() != GameMode.CREATIVE;
                    case 6 -> player.getFoodLevel() == before;
                    case 7 -> player.getSaturation() == saturation;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        void apply() {
            player.setFoodLevel(after);
            player.setSaturation(Math.min(saturation, after));
        }
    }

    private final BloodControl owner;
    private final Player caster;
    final Player victim;
    private final int required, interval, foodEvery, upkeep, punchCost;
    private final long deadline;
    private long nextHunger, nextPunch;
    private int count;
    private boolean processing;

    BloodStruggle(BloodControl owner, Player victim) {
        this.owner = owner;
        this.caster = owner.getPlayer();
        this.victim = victim;
        int[] options = {Wilds.ticks(owner, "resist-clicks", BloodTuning.Wilds_BloodStruggle_ResistClicks), Wilds.ticks(owner, "resist-interval", BloodTuning.Wilds_BloodStruggle_ResistInterval),
                Wilds.ticks(owner, "clicks-per-food", BloodTuning.Wilds_BloodStruggle_ClicksPerFood), 0, 0, 0};
        long now = CoreAbility.getCurrentTick();
        options[3] = Wilds.ticks(owner, "struggle-duration", BloodTuning.Wilds_BloodStruggle_StruggleDuration);
        long[] initial = new long[1];
        deadline = BloodRules.finalpulsewave_begin(now, options, initial);
        required = options[0];
        interval = options[1];
        foodEvery = options[2];
        nextHunger = initial[0];
        upkeep = options[4];
        punchCost = options[5];
    }

    void begin() {
        victim.sendMessage(UiColors.NEGATIVE + "BloodControl · Kill! " + UiColors.TEXT + "Punch " + required
                + " times in " + secondsLeft() + " to escape. Every " + foodEvery + " punches costs each player 1 food.");
        show();
    }

    private String secondsLeft() {
        long tenths = BloodRules.plasma_countdown(deadline, CoreAbility.getCurrentTick());
        return tenths / 10 + "." + tenths % 10 + "s";
    }

    private void show() {
        String progress = UiColors.TITLE + "" + count + "/" + required + UiColors.DOT + UiColors.WARNING + secondsLeft();
        ChatUtil.sendActionBar(UiColors.NEGATIVE + "Kill · Punch to escape! " + progress, victim);
        ChatUtil.sendActionBar(UiColors.NEGATIVE + "Kill · Resistance " + progress, caster);
    }

    void update(boolean punch) {
        if (processing) return;
        processing = true;
        try {
            if (!owner.valid(this)) { owner.finish(this, Outcome.CANCELLED); return; }
            long now = CoreAbility.getCurrentTick();
            long[] state = new long[1];
            int debit = BloodRules.finalpulsewave_debit(now, nextHunger, upkeep, state);
            if (debit != 0) {
                nextHunger = state[0];
                Food cost = new Food(caster, debit);
                var gate2683 = BloodGate.BloodStruggle_update_gate1.observe(cost.approve());
                if (gate2683.probe == 2) gate2683 = gate2683.observe(owner.valid(this));
                if (gate2683.probe == 3) gate2683 = gate2683.observe(cost.current());
                if (gate2683.accept()) {
                    owner.finish(this, Outcome.CANCELLED);
                    return;
                }
                cost.apply();
            }
            int action = BloodRules.plasma_resist(1, now, deadline, nextHunger, nextPunch, interval,
                    punch, caster.getFoodLevel(), count, foodEvery, required, state);
            switch (action) {
                case -2 -> { owner.finish(this, Outcome.EXHAUSTED); return; }
                case -1 -> { owner.finish(this, Outcome.EXPIRED); return; }
                case 0 -> { return; }
                case 1 -> { show(); return; }
                case 2, 3 -> nextPunch = state[0];
                default -> throw new IllegalStateException("Unknown resistance action");
            }
            if (action == 3) {
                Food source = new Food(caster, punchCost);
                Food target = new Food(victim, punchCost);
                var gate2684 = BloodGate.BloodStruggle_update_gate2.observe(source.approve());
                if (gate2684.probe == 2) gate2684 = gate2684.observe(target.approve());
                if (gate2684.probe == 3) gate2684 = gate2684.observe(owner.valid(this));
                if (gate2684.probe == 4) gate2684 = gate2684.observe(source.current());
                if (gate2684.probe == 5) gate2684 = gate2684.observe(target.current());
                if (gate2684.accept()) return;
                source.apply();
                target.apply();
            }
            action = BloodRules.plasma_resist(2, now, deadline, nextHunger, nextPunch, interval,
                    punch, caster.getFoodLevel(), count, foodEvery, required, state);
            count = (int) state[0];
            switch (action) {
                case -2 -> owner.finish(this, Outcome.EXHAUSTED);
                case 4 -> owner.finish(this, Outcome.ESCAPED);
                default -> show();
            }
        } finally {
            processing = false;
        }
    }
}
