package com.projectsevenhavens.firebending;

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
        charge = Wilds.ticks(this, "charge", 30);
        duration = Wilds.ticks(this, "duration", 100);
        range = Math.clamp(Wilds.number(this, "range", 8), 0, 24);
        CastChecks.open(this, () -> {
            Location eye = GeneralMethods.getBendingEye(player);
            double distance = BlockSource.openReach(eye, eye.getDirection(), range);
            if (distance <= 0) return;
            var hit = eye.getWorld().rayTraceEntities(eye, eye.getDirection(), distance, .4,
                    entity -> entity instanceof LivingEntity living && observable(living));
            if (hit != null && hit.getHitEntity() instanceof LivingEntity living) {
                target = living;
                spark = new EffectTravel.Flight(eye, 1);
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
        double limit = target == null ? range : range + 1;
        var ray = center.toVector().subtract(eye.toVector());
        return ray.lengthSquared() <= limit * limit && CastChecks.permitted(this, center)
                && (ray.lengthSquared() < .000001 || BlockSource.clearAim(eye, ray.clone().normalize(), ray.length(), null));
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true) || !player.isSneaking() || !observable(target)) {
            remove();
            return;
        }
        long age = getRunningTicks();
        if (readAt < 0) {
            if (!spark.deliver(this, target, flame())) return;
            if (age < charge) {
                double angle = age * .35;
                Location point = target.getLocation().add(Math.cos(angle) * .45, 1, Math.sin(angle) * .45);
                ember(point);
                if (age % 4 == 0 && !isRemoved()) {
                    player.spawnParticle(flame(), point, 1, 0, 0, 0, 0);
                    ChatUtil.sendActionBar("Examining chi " + (age * 100 / charge) + "%", player);
                }
                return;
            }
            retireEmber();
            if (!commit() || !observable(target)) {
                remove();
                return;
            }
            readAt = age;
            report();
        }
        if ((age - readAt) % 4 == 0) {
            var maximum = target.getAttribute(Attribute.MAX_HEALTH);
            if (maximum != null) ChatUtil.sendActionBar(String.format(Locale.ROOT, "Health: %.1f / %.1f",
                    target.getHealth(), maximum.getValue()), player);
        }
        if (age - readAt >= duration) remove();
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

    @Override public boolean isHarmlessAbility() { return true; }
    @Override public String getName() { return "ChiReading"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 3000); }
}
