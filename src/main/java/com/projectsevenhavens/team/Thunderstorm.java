package com.projectsevenhavens.team;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;

/** Three aimed discharges. Each warning fixes one column before the bolt begins to descend. */
public final class Thunderstorm extends StormCloud {
    private static final int AIM = 30, WARN = 12, CYCLE = AIM + WARN + 10;
    private static final Vector DOWN = new Vector(0, -1, 0);
    private final Lightning.CloudStrike[] strikes = new Lightning.CloudStrike[3];

    public Thunderstorm(Player player) { super(player); }

    @Override protected ElementalPart charge() { return ElementalPart.ELECTRIC; }

    @Override protected boolean intercepted(Location at) {
        return FireShield.isWithinShield(at, partner()) || Lightning.catchAt(this, at, this::enemy);
    }

    @Override protected void storm(int age) {
        int index = (age - 1) / CYCLE;
        int phase = (age - 1) % CYCLE;
        if (index < strikes.length) {
            if (phase < AIM) {
                if (phase == 0) {
                    ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT,
                            "Aim strike " + (index + 1) + " of 3"), partner());
                }
                steer();
            } else if (phase < AIM + WARN) {
                if (phase == AIM) {
                    strikes[index] = new Lightning.CloudStrike(this, partner(), this::permitted, this::enemy);
                    FireAbility.playLightningbendingChargingSound(cloud);
                }
                strikes[index].warn(cloud);
                if (!isRemoved() && (phase - AIM) % 3 == 0) warn(phase - AIM);
            } else if (phase == AIM + WARN) {
                strikes[index].launch(cloud);
            }
        }

        // A locked bolt continues independently of where the next strike is aimed.
        boolean active = false;
        for (int i = 0; i < strikes.length && !isRemoved(); i++) {
            Lightning.CloudStrike strike = strikes[i];
            if (strike == null || i == index && phase < AIM + WARN) continue;
            if (strike.advance()) active = true;
            else {
                strikes[i] = null;
                strike.close();
            }
        }
        if (age >= CYCLE * strikes.length && !active) remove();
    }

    @Override protected void cleanup() {
        super.cleanup();
        if (strikes == null) return;
        for (Lightning.CloudStrike strike : strikes) if (strike != null) strike.close();
    }

    private void warn(int tick) {
        Location mark = cloud.clone();
        for (int i = 0; i < 16; i++) {
            Location next = mark.clone().subtract(0, 1, 0);
            if (!permitted(next) || !next.getBlock().isPassable() || next.getBlock().isLiquid()
                    || !BlockSource.clearAim(mark, DOWN, 1, null)
                    || AirShield.blocksAttack(this, mark, next)) break;
            mark = next;
        }
        double radius = 1 - tick / 15d;
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.PI / 5 + tick * .2;
            Location rim = mark.clone().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
            if (permitted(rim) && rim.getBlock().isPassable())
                rim.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, rim, 2, .02, .08, .02, .01);
        }
    }
}
