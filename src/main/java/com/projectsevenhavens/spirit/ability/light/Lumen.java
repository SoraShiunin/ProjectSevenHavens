package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.UUID;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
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
    private final org.bukkit.World castWorld;
    private final long cooldown;
    private UUID selected;
    private boolean explicit;
    private EffectTravel.Flight light;

    /** Contact, even when denied, supersedes any provisional aim from this same swing. */
    public static void discardAim(Player caster) {
        Lumen pending = getAbility(caster, Lumen.class);
        if (pending != null && !pending.explicit && pending.getStartTick() == getCurrentTick()) pending.remove();
    }

    /** Pass the exact entity for a Bukkit melee event, or null for a generic swing. */
    public static boolean punch(Player caster, LivingEntity actual) {
        Lumen pending = getAbility(caster, Lumen.class);
        if (pending != null) {
            if (actual != null && !pending.explicit) {
                if (!pending.valid(actual, true)) {
                    pending.remove();
                    return false;
                }
                pending.selected = actual.getUniqueId();
                pending.explicit = true;
            }
            return pending.explicit && actual != null && actual.getUniqueId().equals(pending.selected);
        }
        Lumen started = new Lumen(caster, actual);
        return started.isStarted() && !started.isRemoved() && actual != null;
    }

    public Lumen(Player player) { this(player, null); }

    private Lumen(Player player, LivingEntity actual) {
        super(player);
        castWorld = this.player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        range = finite(config.getDouble(PATH + "Range", 3), 0.1, 5, 3);
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 2500), 0, 60000);
        if (bPlayer == null || !bPlayer.canBend(this)) return;
        LivingEntity target = actual != null ? actual : aim();
        explicit = actual != null;
        if (!valid(target, explicit)) return;
        selected = target.getUniqueId();
        if (!explicit) light = new EffectTravel.Flight(player.getEyeLocation(), 1);
        beginSelection();
    }

    private LivingEntity aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), direction = eye.getDirection().normalize();
        LivingEntity best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (!(entity instanceof LivingEntity living) || living == player) continue;
            var bounds = living.getBoundingBox().expand(.1);
            var hit = bounds.rayTrace(start, direction, range);
            if (hit == null && !bounds.contains(start)) continue;
            Vector contact = bounds.contains(start) ? start.clone() : hit.getHitPosition();
            double distance = contact.distanceSquared(start);
            if (distance >= bestDistance || !valid(living, false)
                    || !AirMovementRoute.clear(this, eye, contact.subtract(start), .04)) continue;
            best = living;
            bestDistance = distance;
        }
        return best;
    }

    private boolean valid(LivingEntity target, boolean actual) {
        if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
                || target == null || target == player || target instanceof ArmorStand || !target.isValid() || target.isDead()
                || target.getWorld() != player.getWorld() || target.isInvulnerable()
                || target.hasMetadata("BendingImmunity") || DamageHandler.isReceivingDamage(target)) return false;
        if (target instanceof Player recipient) {
            if (recipient.getGameMode() == GameMode.CREATIVE || recipient.getGameMode() == GameMode.SPECTATOR
                    || !recipient.isOnline() || !player.canSee(recipient) || !player.getWorld().getPVP()
                    || Commands.invincible.contains(recipient.getName()) || BendingBoardManager.isTeammate(player, recipient))
                return false;
        }
        Location eye = player.getEyeLocation();
        var box = target.getBoundingBox();
        if (!actual) box.expand(.1);
        Vector point = new Vector(Math.clamp(eye.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(eye.getY(), box.getMinY(), box.getMaxY()), Math.clamp(eye.getZ(), box.getMinZ(), box.getMaxZ()));
        Vector ray = point.clone().subtract(eye.toVector());
        double length = ray.length();
        return length <= range && Methods.canHarm(this, target)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, eye)
                && AirMovementRoute.clear(this, eye, ray, .04);
    }

    @Override public void progress() {
        var entity = selected == null ? null : Bukkit.getEntity(selected);
        if (!(entity instanceof LivingEntity target) || !bPlayer.canBend(this) || !valid(target, explicit)
                || target instanceof Player p && !validSaturation(p)) {
            remove();
            return;
        }
        if (!explicit && !light.deliver(this, target, Particle.END_ROD)) return;
        if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
            remove();
            return;
        }
        bPlayer.addCooldown(this);
        if (!valid(target, explicit)) { remove(); return; }
        var config = SpiritModule.getConfig();
        double damage = finite(config.getDouble(PATH + "MobDamage", 10), 0, 200, 10);
        if (target instanceof Player recipient) {
            if (!validSaturation(recipient)) { remove(); return; }
            float saturation = recipient.getSaturation();
            recipient.setSaturation(0);
            recipient.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 160, 0));
            damage = finite(config.getDouble(PATH + "PlayerDamage", 3), 0, 200, 3)
                    + saturation * finite(config.getDouble(PATH + "SaturationMultiplier", .5), 0, 2, .5);
        }
        if (!valid(target, explicit)) { remove(); return; }
        boolean accepted = damage <= 0 || DamageHandler.damageEntityConfirmed(target, damage, this);
        if (accepted && !target.isDead() && valid(target, explicit)) {
            int converted = 0;
            PotionEffectType[] types = {PotionEffectType.REGENERATION, PotionEffectType.HEALTH_BOOST, PotionEffectType.ABSORPTION};
            Particle[] particles = {Particle.PORTAL, Particle.WHITE_ASH, Particle.WITCH};
            Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            for (int i = 0; i < types.length; i++) {
                if (!target.hasPotionEffect(types[i])) continue;
                target.removePotionEffect(types[i]);
                if (!valid(target, explicit)) { remove(); return; }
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

    private static boolean validSaturation(Player target) {
        float saturation = target.getSaturation();
        return Float.isFinite(saturation) && saturation >= 0 && saturation <= 20;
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
    @Override public String getInstructions() { return "Punch a nearby target. For RadiantCorruption, punch twice with Lumen, then tap Sneak."; }
}
