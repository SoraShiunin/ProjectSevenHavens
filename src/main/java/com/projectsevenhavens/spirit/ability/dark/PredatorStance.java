package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.FoodLevelChangeEvent;

import com.projectsevenhavens.ability.CoreAbility;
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
        interval = Math.clamp(config.getLong(configPath() + "FeedIntervalTicks", BloodTuning.Rule_PredatorStance_FeedIntervalTicks_Default), BloodTuning.Rule_PredatorStance_Bounds_FeedIntervalTicks_Min, BloodTuning.Rule_PredatorStance_Bounds_FeedIntervalTicks_Max);
        hunger = Math.clamp(config.getInt(configPath() + "Hunger", BloodTuning.Rule_PredatorStance_Hunger_Default), BloodTuning.Rule_PredatorStance_Bounds_Hunger_Min, BloodTuning.Rule_PredatorStance_Bounds_Hunger_Max);
        toggle();
    }

    public void feed(LivingEntity victim) {
        long now = CoreAbility.getCurrentTick();
        var gate1712 = BloodGate.PredatorStance_feed_gate1.observe(feeding);
        if (gate1712.probe == 2) gate1712 = gate1712.observe(stillActive());
        if (gate1712.probe == 3) gate1712 = gate1712.observe(DarkInputs.opponent(this, victim));
        if (gate1712.accept()) return;
        int level = BloodRules.dark_feed(now, lastFed, lastFed == Long.MIN_VALUE, interval, player.getFoodLevel(), hunger);
        if (level < 0) return;
        var food = new FoodLevelChangeEvent(player, level);
        int before = player.getFoodLevel();
        feeding = true;
        try {
            player.getServer().getPluginManager().callEvent(food);
        } finally {
            feeding = false;
        }
        var gate1713 = BloodGate.PredatorStance_feed_gate2.observe(food.isCancelled());
        if (gate1713.probe == 2) gate1713 = gate1713.observe(stillActive());
        if (gate1713.probe == 3) gate1713 = gate1713.observe(player.getFoodLevel() != before);
        if (gate1713.probe == 4) gate1713 = gate1713.observe(food.getFoodLevel() <= before);
        if (gate1713.probe == 5) gate1713 = gate1713.observe(DarkInputs.opponent(this, victim));
        if (gate1713.accept()) return;
        player.setFoodLevel(Math.clamp(food.getFoodLevel(), BloodTuning.Rule_PredatorStance_Bounds_Hunger_Min, BloodTuning.Rule_PredatorStance_Bounds_Hunger_Max));
        lastFed = now;
        Location point = victim.getLocation().add(0, .5, 0);
        point.getWorld().spawnParticle(Particle.WITCH, point, 6, .2, .2, .2);
    }

    @Override public String getName() { return "PredatorStance"; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.PredatorStance.consumesSustainedStamina; }
}
