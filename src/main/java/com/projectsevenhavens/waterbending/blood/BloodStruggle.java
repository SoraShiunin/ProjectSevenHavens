package com.projectsevenhavens.waterbending.blood;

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
            this(player, player.getFoodLevel(), Math.max(0, player.getFoodLevel() - cost), player.getSaturation());
        }

        boolean approve() {
            if (before == after) return true;
            if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return false;
            var event = new FoodLevelChangeEvent(player, after);
            player.getServer().getPluginManager().callEvent(event);
            return !event.isCancelled() && event.getFoodLevel() == after;
        }

        boolean current() {
            return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                    && (before == after || player.getGameMode() != GameMode.CREATIVE) && player.getFoodLevel() == before
                    && player.getSaturation() == saturation;
        }

        void apply() {
            player.setFoodLevel(after);
            player.setSaturation(Math.min(saturation, after));
        }
    }

    private final BloodControl owner;
    private final Player caster;
    final Player victim;
    private final int required, interval, foodEvery;
    private final long deadline;
    private long nextHunger, nextPunch;
    private int count;
    private boolean processing;

    BloodStruggle(BloodControl owner, Player victim) {
        this.owner = owner;
        this.caster = owner.getPlayer();
        this.victim = victim;
        required = Math.clamp(Wilds.ticks(owner, "resist-clicks", 12), 1, 100);
        interval = Math.clamp(Wilds.ticks(owner, "resist-interval", 2), 1, 20);
        foodEvery = Math.clamp(Wilds.ticks(owner, "clicks-per-food", 3), 1, 100);
        long now = CoreAbility.getCurrentTick();
        deadline = now + Math.clamp(Wilds.ticks(owner, "struggle-duration", 100), 10, 1200);
        nextHunger = now + 20;
    }

    void begin() {
        victim.sendMessage(UiColors.NEGATIVE + "BloodControl · Kill! " + UiColors.TEXT + "Punch " + required
                + " times in " + secondsLeft() + " to escape. Every " + foodEvery + " punches costs each player 1 food.");
        show();
    }

    private String secondsLeft() {
        long tenths = Math.max(0, deadline - CoreAbility.getCurrentTick() + 1) / 2;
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
            if (now >= nextHunger) {
                nextHunger = now + 20;
                Food cost = new Food(caster, 1);
                if (!cost.approve() || !owner.valid(this) || !cost.current()) {
                    owner.finish(this, Outcome.CANCELLED);
                    return;
                }
                cost.apply();
            }
            if (caster.getFoodLevel() <= 3) { owner.finish(this, Outcome.EXHAUSTED); return; }
            if (now >= deadline) { owner.finish(this, Outcome.EXPIRED); return; }
            if (!punch) {
                if ((deadline - now) % 4 == 0) show();
                return;
            }
            if (now < nextPunch) return;
            nextPunch = now + interval;
            if ((count + 1) % foodEvery == 0) {
                Food source = new Food(caster, 1);
                Food target = new Food(victim, 1);
                if (!source.approve() || !target.approve() || !owner.valid(this)
                        || !source.current() || !target.current()) return;
                source.apply();
                target.apply();
            }
            count++;
            if (caster.getFoodLevel() <= 3) owner.finish(this, Outcome.EXHAUSTED);
            else if (count >= required) owner.finish(this, Outcome.ESCAPED);
            else show();
        } finally {
            processing = false;
        }
    }
}
