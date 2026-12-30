package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private final int[] schedule = new int[12];
    private final double[] ring = new double[20 + 16];
    private static final Vector DOWN = new Vector(0, -1, 0);
    private final Lightning.CloudStrike[] strikes = new Lightning.CloudStrike[3];

    public Thunderstorm(Player player) { super(player); }

    @Override protected ElementalPart charge() { return ElementalPart.ELECTRIC; }

    @Override protected boolean intercepted(Location at) {
        var policy = BloodGate.Thunderstorm_intercepted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> FireShield.isWithinShield(at, partner());
                case 2 -> Lightning.catchAt(this, at, this::enemy);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override protected void storm(int age) {
        int end = BloodRules.clouds_strikes(age, strikes.length, Math.PI, schedule, ring);
        int index = schedule[0];
        boolean active = false;
        for (int n = 4; n < end; n++) {
            int op = schedule[n];
            switch (op) {
                case 1 -> ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT,
                        "Aim strike " + (index + 1) + " of " + strikes.length), partner());
                case 2 -> steer();
                case 3 -> {
                    strikes[index] = new Lightning.CloudStrike(this, partner(), this::permitted, this::enemy);
                    FireAbility.playLightningbendingChargingSound(cloud);
                }
                case 4 -> strikes[index].warn(cloud);
                case 5 -> { if (!isRemoved()) warn(schedule[1]); }
                case 6 -> strikes[index].launch(cloud);
                case 7 -> { if (!active) remove(); }
                default -> {
                    int i = op - 8;
                    Lightning.CloudStrike strike = strikes[i];
                    var gate2275 = BloodGate.Thunderstorm_storm_gate1.observe(isRemoved());
                    if (gate2275.probe == 2) gate2275 = gate2275.observe(strike == null);
                    if (gate2275.accept()) continue;
                    if (strike.advance()) active = true;
                    else {
                        strikes[i] = null;
                        strike.close();
                    }
                }
            }
        }
    }

    @Override protected void cleanup() {
        super.cleanup();
        if (strikes == null) return;
        for (Lightning.CloudStrike strike : strikes) if (strike != null) strike.close();
    }

    private void warn(int tick) {
        Location mark = cloud.clone();
        for (int i = 0; i < 20; i += 2) {
            double angle = ring[i];
            ring[i] = Math.cos(angle);
            ring[i + 1] = Math.sin(angle);
        }
        int end = BloodRules.clouds_warning(mark.getY(), tick, ring);
        for (int i = 20; i < end; i++) {
            Location next = mark.clone();
            next.setY(ring[i]);
            var gate2276 = BloodGate.Thunderstorm_warn_gate1.observe(permitted(next));
            if (gate2276.probe == 2) gate2276 = gate2276.observe(next.getBlock().isPassable());
            if (gate2276.probe == 3) gate2276 = gate2276.observe(next.getBlock().isLiquid());
            if (gate2276.probe == 4) gate2276 = gate2276.observe(BlockSource.clearAim(mark, DOWN, 1, null));
            if (gate2276.probe == 5) gate2276 = gate2276.observe(AirShield.blocksAttack(this, mark, next));
            if (gate2276.accept()) break;
            mark = next;
        }
        for (int i = 0; i < 20; i += 2) {
            Location rim = mark.clone().add(ring[i], 0, ring[i + 1]);
            var effectGate436 = BloodGate.Thunderstorm_warn_effect1.observe(permitted(rim));
            if (effectGate436.probe == 2) effectGate436 = effectGate436.observe(rim.getBlock().isPassable());
            if (effectGate436.accept())
                rim.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, rim, 2, .02, .08, .02, .01);
        }
    }
}
