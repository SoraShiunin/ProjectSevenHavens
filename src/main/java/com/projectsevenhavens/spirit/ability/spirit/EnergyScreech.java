package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Hold Sneak to sustain the Wilds' directional spirit screech. */
public final class EnergyScreech extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.EnergyScreech.";
    private long cooldown;
    private double range, cosine, damage;
    private int pulse, experience;
    private long age;
    private boolean committed;
    private int castSlot;
    private org.bukkit.World castWorld;

    /** Called only by the rising-edge sneak event, whose player state may not yet be updated. */
    public EnergyScreech(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, EnergyScreech.class)
                || hasAbility(player, Sap.class)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        var cfg = SpiritModule.getConfig();
        range = finite(cfg.getDouble(CONFIG + "Range", 8), 8, 1, 24);
        cosine = Math.cos(Math.toRadians(finite(cfg.getDouble(CONFIG + "ConeAngle", 30), 30, 5, 60)));
        damage = finite(cfg.getDouble(CONFIG + "Damage", 1), 1, 0, 100);
        cooldown = Math.max(0, cfg.getLong(CONFIG + "Cooldown", 2000));
        pulse = Math.clamp(cfg.getInt(CONFIG + "PulseTicks", 20), 1, 1200);
        experience = Math.clamp(cfg.getInt(CONFIG + "Experience", 1), 0, 20);
        castWorld = player.getWorld();
        castSlot = bPlayer.getCurrentSlot() + 1;
        committed = beginChannel(() -> true, () -> bPlayer.canBend(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()) && ownsChannel());
    }

    private static double finite(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    private boolean ownsChannel() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return player.getWorld() == castWorld && bPlayer.getCurrentSlot() + 1 == castSlot
                && getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean canContinue() {
        return committed && !isRemoved() && player.isOnline() && !player.isDead() && player.isSneaking()
                && ownsChannel() && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    @Override public void progress() {
        if (!canContinue()) {
            remove();
            return;
        }
        var eye = GeneralMethods.getBendingEye(player);
        var direction = eye.getDirection().normalize();
        long tick = getRunningTicks();
        double front = EffectTravel.reach(tick, 1.35, range);
        if (front <= 0) return;
        if (front < range || age % 3 == 0) {
            for (int n = 1; n <= 8; n++) {
                var point = eye.clone().add(direction.clone().multiply(n * front / 8));
                if (!visible(eye, point)) break;
                double spread = n * .06;
                castWorld.spawnParticle(Particle.END_ROD, point, 2, spread, spread, spread, 0);
            }
        }
        if (front < range || age++ % pulse != 0) return;
        castWorld.playSound(eye, Sound.ENTITY_ALLAY_HURT, .5f, .7f);
        for (var entity : castWorld.getNearbyEntities(eye, range, range, range)) {
            if (!canContinue()) { remove(); return; }
            if (!(entity instanceof LivingEntity living) || living instanceof ArmorStand
                    || !(living instanceof Player) && BendingBoardManager.isTeammate(player, living)
                    || !Methods.canHarm(this, living)) continue;
            var center = living.getBoundingBox().getCenter().toLocation(castWorld);
            var delta = center.toVector().subtract(eye.toVector());
            if (!Cone.includes(direction, delta, range, cosine) || !visible(eye, center) || damage <= 0) continue;
            if (!DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
            if (!canContinue()) {
                remove();
                return;
            }
            if (experience > 0 && living instanceof Player target && !target.isDead()
                    && target.getWorld() == castWorld && target.isOnline()
                    && target.getGameMode() != GameMode.SPECTATOR
                    && !MultiAbilityManager.hasMultiAbilityBound(target) && Methods.canHarm(this, target)) {
                int removable = Math.min(experience, spendableExperience(target));
                if (removable > 0) {
                    target.giveExp(-removable);
                    target.setTotalExperience(spendableExperience(target));
                }
            }
        }
    }

    private static int spendableExperience(Player target) {
        long level = Math.clamp(target.getLevel(), 0, 21864);
        long base = level <= 16 ? level * (level + 6)
                : level <= 31 ? (5 * level * level - 81 * level + 720) / 2
                : (9 * level * level - 325 * level + 4440) / 2;
        long progress = Math.round(target.getExp() * target.getExpToLevel());
        return (int) Math.clamp(base + progress, 0, Integer.MAX_VALUE);
    }

    private boolean visible(Location from, Location target) {
        Vector delta = target.toVector().subtract(from.toVector());
        return AirMovementRoute.clear(this, from, delta, .05);
    }

    static final class Cone {
        static boolean includes(Vector axis, Vector delta, double range, double cosine) {
            double lengthSquared = delta.lengthSquared();
            return lengthSquared > 1e-12 && lengthSquared <= range * range
                    && axis.dot(delta) >= Math.sqrt(lengthSquared) * cosine;
        }
    }

    @Override public void remove() {
        if (committed) {
            committed = false;
            bPlayer.addCooldown(this);
        }
        super.remove();
    }
    @Override public boolean consumesSustainedStamina() { return committed; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", true); }
    @Override public String getName() { return "EnergyScreech"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
