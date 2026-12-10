package com.projectsevenhavens.spirit.ability.light;

import java.util.UUID;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public final class Lumen extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.Lumen.";
    private final double range;
    private final long cooldown;
    private UUID selected;
    private boolean explicit;

    /** Pass the exact entity for a Bukkit melee event, or null for a generic swing. */
    public static boolean punch(Player caster, LivingEntity actual) {
        Lumen pending = getAbility(caster, Lumen.class);
        if (pending != null) {
            if (actual != null && !pending.explicit && pending.valid(actual, true)) {
                pending.selected = actual.getUniqueId();
                pending.explicit = true;
            }
            return pending.explicit && actual != null && actual.getUniqueId().equals(pending.selected);
        }
        Lumen started = new Lumen(caster, actual);
        return started.isStarted() && actual != null;
    }

    public Lumen(Player player) { this(player, null); }

    private Lumen(Player player, LivingEntity actual) {
        super(player);
        var config = SpiritModule.getConfig();
        range = finite(config.getDouble(PATH + "Range", 3), 0.1, 5, 3);
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 2500), 0, 60000);
        if (bPlayer == null || !bPlayer.canBend(this)) return;
        LivingEntity target = actual != null ? actual : aim();
        explicit = actual != null;
        if (!valid(target, explicit)) return;
        selected = target.getUniqueId();
        start(false);
    }

    private LivingEntity aim() {
        Location eye = player.getEyeLocation();
        Vector start = eye.toVector(), direction = eye.getDirection().normalize();
        LivingEntity best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (!(entity instanceof LivingEntity living) || !valid(living, false)) continue;
            Vector center = living.getBoundingBox().getCenter();
            Vector delta = center.clone().subtract(start);
            double distance = delta.length();
            if (distance > range || distance >= bestDistance) continue;
            Vector nearest = start.clone().add(direction.clone().multiply(Math.clamp(delta.dot(direction), 0, range)));
            if (nearest.distance(center) > Math.max(.8, living.getBoundingBox().getWidthX() / 2)) continue;
            best = living;
            bestDistance = distance;
        }
        return best;
    }

    private boolean valid(LivingEntity target, boolean actual) {
        if (target == null || target == player || target instanceof ArmorStand || !target.isValid() || target.isDead()
                || target.getWorld() != player.getWorld() || target.isInvulnerable()
                || target.hasMetadata("BendingImmunity") || DamageHandler.isReceivingDamage(target)) return false;
        if (target instanceof Player recipient) {
            var team = player.getScoreboard().getEntryTeam(player.getName());
            if (!recipient.isOnline() || !player.canSee(recipient) || !player.getWorld().getPVP()
                    || Commands.invincible.contains(recipient.getName()) || (team != null && team.hasEntry(recipient.getName())))
                return false;
        }
        Location eye = player.getEyeLocation();
        var box = target.getBoundingBox();
        Vector point = actual ? new Vector(Math.clamp(eye.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(eye.getY(), box.getMinY(), box.getMaxY()), Math.clamp(eye.getZ(), box.getMinZ(), box.getMaxZ())) : box.getCenter();
        Vector ray = point.clone().subtract(eye.toVector());
        double length = ray.length();
        return length <= range && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, point.toLocation(target.getWorld()))
                && (length <= .05 || target.getWorld().rayTraceBlocks(eye, ray.normalize(), length - .05,
                    FluidCollisionMode.NEVER, true) == null);
    }

    @Override public void progress() {
        var entity = selected == null ? null : Bukkit.getEntity(selected);
        if (!(entity instanceof LivingEntity target) || !bPlayer.canBend(this) || !valid(target, explicit)
                || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
            remove();
            return;
        }
        bPlayer.addCooldown(this);
        if (!valid(target, explicit)) { remove(); return; }
        var config = SpiritModule.getConfig();
        double damage = finite(config.getDouble(PATH + "MobDamage", 10), 0, 200, 10);
        if (target instanceof Player recipient) {
            float saturation = recipient.getSaturation();
            if (!Float.isFinite(saturation) || saturation < 0 || saturation > 20) { remove(); return; }
            recipient.setSaturation(0);
            recipient.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 160, 0));
            damage = finite(config.getDouble(PATH + "PlayerDamage", 3), 0, 200, 3)
                    + saturation * finite(config.getDouble(PATH + "SaturationMultiplier", .5), 0, 2, .5);
        }
        double health = target.getHealth();
        double absorption = target.getAbsorptionAmount();
        if (damage > 0) DamageHandler.damageEntity(target, damage, this);
        boolean accepted = damage <= 0 || target.getHealth() < health || target.getAbsorptionAmount() < absorption;
        if (accepted && !target.isDead() && valid(target, explicit)) {
            int converted = 0;
            PotionEffectType[] types = {PotionEffectType.REGENERATION, PotionEffectType.HEALTH_BOOST, PotionEffectType.ABSORPTION};
            Particle[] particles = {Particle.PORTAL, Particle.WHITE_ASH, Particle.WITCH};
            Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            for (int i = 0; i < types.length; i++) {
                if (!target.hasPotionEffect(types[i])) continue;
                target.removePotionEffect(types[i]);
                if (!target.hasPotionEffect(types[i])) {
                    converted++;
                    center.getWorld().spawnParticle(particles[i], center, 12, .4, .4, .4, .01);
                }
            }
            if (converted > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, Math.min(2, converted - 1)));
            center.getWorld().spawnParticle(Particle.END_ROD, center, 24, .4, .4, .4, .01);
            center.getWorld().playSound(center, Sound.ENTITY_ALLAY_HURT, 1, 2);
        }
        remove();
    }

    private static double finite(double value, double minimum, double maximum, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, minimum, maximum) : fallback;
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Lumen"; }
    @Override public String getAbilityType() { return SpiritAbility.OFFENSE; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public String getDescription() { return "Disrupt a nearby creature's vitality. Against players, drain their saturation to boost damage. A landed hit converts regeneration, extra health, and absorption into brief Wither."; }
    @Override public String getInstructions() { return "Punch a nearby target."; }
}
