package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.FoodLevelChangeEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.spirit.SpiritModule;

/** Wilds SpiritHandover: real melee fills the player's food meter at a bounded interval. */
public final class PredatorStance extends WildsSpiritStance {
    private final long interval;
    private final int hunger;
    private long lastFed = Long.MIN_VALUE;
    private boolean feeding;

    public PredatorStance(Player player) {
        super(player);
        var config = SpiritModule.getConfig();
        interval = Math.clamp(config.getLong(configPath() + "FeedIntervalTicks", 20), 1, 1200);
        hunger = Math.clamp(config.getInt(configPath() + "Hunger", 1), 0, 20);
        toggle();
    }

    public void feed(LivingEntity victim) {
        long now = CoreAbility.getCurrentTick();
        if (feeding || !stillActive() || !DarkInputs.opponent(this, victim) || hunger == 0 || player.getFoodLevel() >= 20
                || lastFed != Long.MIN_VALUE && now - lastFed < interval
                || !FireAbility.canAffectTarget(this, victim)) return;
        var food = new FoodLevelChangeEvent(player, Math.min(20, player.getFoodLevel() + hunger));
        int before = player.getFoodLevel();
        feeding = true;
        try {
            player.getServer().getPluginManager().callEvent(food);
        } finally {
            feeding = false;
        }
        if (food.isCancelled() || !stillActive() || player.getFoodLevel() != before
                || food.getFoodLevel() <= before || !DarkInputs.opponent(this, victim)) return;
        player.setFoodLevel(Math.clamp(food.getFoodLevel(), 0, 20));
        lastFed = now;
        Location point = victim.getLocation().add(0, .5, 0);
        point.getWorld().spawnParticle(Particle.WITCH, point, 6, .2, .2, .2);
    }

    @Override public String getName() { return "PredatorStance"; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
