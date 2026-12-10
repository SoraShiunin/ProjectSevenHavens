package com.projectsevenhavens.spirit.ability.water;

import org.bukkit.entity.Player;
import com.projectsevenhavens.attribute.Attribute;

public class Corrupt extends SpiritConversion {
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.DURATION)
    private long duration;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Override
    protected void configure(double range, long duration, long cooldown) {
        this.range = range;
        this.duration = duration;
        this.cooldown = cooldown;
    }

    @Override protected double range() { return Math.clamp(range, 1, 32); }
    @Override protected long duration() { return duration; }
    @Override public long getCooldown() { return cooldown; }

    public Corrupt(Player player) {
        super(player, false);
        prepare(player);
    }

    @Override
    public String getName() {
        return "Corrupt";
    }
}