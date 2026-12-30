package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.Locale;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** Select once, then maintain sight of that same creature for a private, read-only scan. */
public final class ChiReading extends HeatTechnique {
    private final int charge;
    private final int duration;
    private final double range;
    private LivingEntity target;
    private long readAt = -1;
    private EffectTravel.Flight spark;

    public ChiReading(Player player) {
        super(player);
        charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_ChiReading_Charge);
        duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_ChiReading_Duration);
        double[] targeting = new double[2];
        range = BloodRules.finalchiread_targeting(Wilds.number(this, "range", BloodTuning.Wilds_ChiReading_Range),
                false, 0, targeting);
        CastChecks.open(this, () -> {
            Location eye = GeneralMethods.getBendingEye(player);
            double distance = BlockSource.openReach(eye, eye.getDirection(), range);
            if (distance <= 0) return;
            var hit = eye.getWorld().rayTraceEntities(eye, eye.getDirection(), distance, targeting[0],
                    entity -> entity instanceof LivingEntity living && observable(living));
            if (hit != null && hit.getHitEntity() instanceof LivingEntity living) {
                target = living;
                spark = new EffectTravel.Flight(eye, (int) targeting[1]);
                start(false);
            }
        });
    }

    private boolean observable(LivingEntity living) {
        if (living == player || living instanceof ArmorStand || living.isDead() || !living.isValid()
                || living.getWorld() != player.getWorld() || living.hasMetadata("BendingImmunity")
                || !player.canSee(living) || living instanceof Player other
                && (!other.isOnline() || other.getGameMode() == GameMode.SPECTATOR)) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        Location center = living.getBoundingBox().getCenter().toLocation(living.getWorld());
        var ray = center.toVector().subtract(eye.toVector());
        double[] line = new double[4];
        int sight = BloodRules.finalchiread_line(ray.getX(), ray.getY(), ray.getZ(), range, target != null, line);
        var gate1163 = BloodGate.ChiReading_observable_gate1.observe(sight < 0);
        if (gate1163.probe == 2) gate1163 = gate1163.observe(CastChecks.permitted(this, center));
        if (gate1163.accept()) return false;
        var decision639 = BloodGate.ChiReading_observable_decision1.observe(sight == 0);
        if (decision639.probe == 2) decision639 = decision639.observe(BlockSource.clearAim(eye, ray.setX(line[0]).setY(line[1]).setZ(line[2]), line[3], null));
        return decision639.accept();
    }

    @Override public void progress() {
        var gate1164 = BloodGate.ChiReading_progress_gate1.observe(CastChecks.maintain(this, true));
        if (gate1164.probe == 2) gate1164 = gate1164.observe(player.isSneaking());
        if (gate1164.probe == 3) gate1164 = gate1164.observe(observable(target));
        if (gate1164.accept()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        if (readAt < 0) {
            if (!spark.deliver(this, target, flame())) return;
            long percent = BloodRules.finalchiread_charge(age, charge);
            if (percent != -2) {
                double angle = age * .35;
                Location point = target.getLocation().add(Math.cos(angle) * .45, 1, Math.sin(angle) * .45);
                ember(point);
                var gate1165 = BloodGate.ChiReading_progress_gate2.observe(percent >= 0);
                if (gate1165.probe == 2) gate1165 = gate1165.observe(isRemoved());
                if (gate1165.accept()) {
                    player.spawnParticle(flame(), point, 1, 0, 0, 0, 0);
                    ChatUtil.sendActionBar("Examining chi " + percent + "%", player);
                }
                return;
            }
            retireEmber();
            var gate1166 = BloodGate.ChiReading_progress_gate3.observe(commit());
            if (gate1166.probe == 2) gate1166 = gate1166.observe(observable(target));
            if (gate1166.accept()) {
                remove();
                return;
            }
            readAt = age;
            report();
        }
        int scan = BloodRules.fire_scan(age, readAt, duration);
        if ((scan & 1) != 0) {
            var maximum = target.getAttribute(Attribute.MAX_HEALTH);
            if (maximum != null) ChatUtil.sendActionBar(String.format(Locale.ROOT, "Health: %.1f / %.1f",
                    target.getHealth(), maximum.getValue()), player);
        }
        if ((scan & 2) != 0) remove();
    }

    private void report() {
        player.sendMessage("ChiReading: " + target.getName());
        if (target instanceof Player other) {
            var profile = BendingPlayer.getBendingPlayer(other);
            if (profile != null) {
                var elements = new TreeSet<String>();
                profile.getElements().forEach(e -> elements.add(e.getName()));
                profile.getSubElements().forEach(e -> elements.add(e.getName()));
                if (!elements.isEmpty()) player.sendMessage("Elements: " + String.join(", ", elements));
            }
        }
        String effects = target.getActivePotionEffects().stream().map(ChiReading::describe)
                .sorted().collect(Collectors.joining(", "));
        player.sendMessage("Effects: " + (effects.isEmpty() ? "none." : effects));
    }

    private static String describe(PotionEffect effect) {
        String name = effect.getType().getKey().getKey().replace('_', ' ');
        String time = effect.isInfinite() ? "ongoing" : String.format(Locale.ROOT, "%.1fs", effect.getDuration() / 20d);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1) + " " + (effect.getAmplifier() + 1) + " (" + time + ")";
    }

    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.ChiReading.isHarmlessAbility; }
    @Override public String getName() { return "ChiReading"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.ChiReading.getCooldown); }
}
