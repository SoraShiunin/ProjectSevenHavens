package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterPace;

/** A second punch by the air partner fixes the cloud in place and releases its water. */
public final class Cloudburst extends StormCloud {
    private static final Vector DROP = new Vector(0, -WaterPace.ATTACK.scale(.3), 0);
    private final List<Location> rain = new ArrayList<>();
    private boolean steering;
    private int falling;

    public Cloudburst(Player player) { super(player); }

    @Override protected ElementalPart charge() { return ElementalPart.AIR_SHOT; }

    @Override protected boolean acceptsPunch(Player actor) {
        var policy = BloodGate.Cloudburst_acceptsPunch;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> steering;
                case 2 -> actor == partner();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override protected void trigger(Player actor) {
        if (!permitted(cloud)) { remove(); return; }
        steering = false;
        WaterAbility.playWaterbendingSound(cloud);
        rain.add(cloud.clone());
        double[] rays = new double[12 * 4];
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * i / 6;
            rays[4 * i] = Math.cos(angle);
            rays[4 * i + 2] = Math.sin(angle);
        }
        int count = BloodRules.joint_rays(2, rays);
        for (int i = 0; i < count; i++) {
            Location start = cloud.clone().add(rays[4 * i], 0, rays[4 * i + 2]);
            var effectGate424 = BloodGate.Cloudburst_trigger_effect1.observe(permitted(start));
            if (effectGate424.probe == 2) effectGate424 = effectGate424.observe(AirMovementRoute.clear(this, partner(), cloud, start.toVector().subtract(cloud.toVector()), .05));
            if (effectGate424.probe == 3) effectGate424 = effectGate424.observe(AirShield.blocksAttack(this, cloud, start));
            if (effectGate424.accept())
                rain.add(start);
        }
    }

    @Override protected void storm(int age) {
        int[] next = new int[5];
        int end = BloodRules.clouds_burst(age, steering, falling, next);
        for (int i = 1; i < end; i++) {
            switch (next[i]) {
                case 1 -> {
                    steering = true;
                    ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT,
                            "Look to steer · Punch to release rain"), partner());
                }
                case 2 -> { if (steering) { steer(); return; } }
                case 3 -> {
                    rain.removeIf(front -> !fall(front));
                    if (!rain.isEmpty()) falling = next[0];
                }
                case 4 -> remove();
                case 5 -> { if (rain.isEmpty()) remove(); }
            }
        }
    }

    private boolean fall(Location front) {
        if (!permitted(front)) return false;
        Location from = front.clone();
        int outcome = 23;
        double[] samples = new double[33];
        int steps = BloodRules.clouds_drop(front.getX(), front.getY(), front.getZ(),
                DROP.getX(), DROP.getY(), DROP.getZ(), samples);
        for (int n = 0; n < steps * 4; n += 4) {
            Location next = front.clone();
            next.setX(samples[n]);
            next.setY(samples[n + 1]);
            next.setZ(samples[n + 2]);
            var gate2222 = BloodGate.Cloudburst_fall_gate1.observe(permitted(next));
            if (gate2222.probe == 2) gate2222 = gate2222.observe(AirMovementRoute.clear(this, partner(), front, DROP, samples[21]));
            if (gate2222.probe == 3) gate2222 = gate2222.observe(AirShield.blocksAttack(this, front, next));
            if (gate2222.probe == 4) gate2222 = gate2222.observe(reactAt(next, ElementalPart.WATER_SHOT, DROP));
            if (gate2222.probe == 5) gate2222 = gate2222.observe(next.getBlock().isLiquid());
            if (gate2222.accept()) {
                break;
            }
            front.setX(samples[n]);
            front.setY(samples[n + 1]);
            front.setZ(samples[n + 2]);
            outcome += 2;
            if (samples[n + 3] != 0) front.getWorld().spawnParticle(Particle.RAIN, front, (int) samples[n + 3], .11, .13, .11, 0);
        }
        if (isRemoved()) return false;
        boolean stopped = samples[outcome + 1] == 0;
        front.getWorld().spawnParticle(stopped ? Particle.SPLASH : Particle.FALLING_WATER, front,
                (int) samples[outcome], .14, .06, .14, .02);
        if (!from.equals(front)) hit(from, front, samples[22], samples[20]);
        var decision1046 = BloodGate.Cloudburst_fall_decision1.observe(stopped);
        if (decision1046.probe == 2) decision1046 = decision1046.observe(isRemoved());
        return decision1046.accept();
    }
}
