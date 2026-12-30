package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private final double[] wave = new double[32];
    private boolean committed;
    private int castSlot;
    private org.bukkit.World castWorld;

    /** Called only by the rising-edge sneak event, whose player state may not yet be updated. */
    public EnergyScreech(Player player) {
        super(player);
        var gate1986 = BloodGate.EnergyScreech_EnergyScreech_gate1.observe(bPlayer == null);
        if (gate1986.probe == 2) gate1986 = gate1986.observe(bPlayer.canBend(this));
        if (gate1986.probe == 3) gate1986 = gate1986.observe(hasAbility(player, EnergyScreech.class));
        if (gate1986.probe == 4) gate1986 = gate1986.observe(hasAbility(player, Sap.class));
        if (gate1986.probe == 5) gate1986 = gate1986.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1986.accept()) return;
        var cfg = SpiritModule.getConfig();
        cooldown = BloodRules.ghosts_channel(cfg.getDouble(CONFIG + "Range", BloodTuning.Read_EnergyScreech_Range), cfg.getDouble(CONFIG + "ConeAngle", BloodTuning.Read_EnergyScreech_ConeAngle),
                cfg.getDouble(CONFIG + "Damage", BloodTuning.Read_EnergyScreech_Damage), cfg.getInt(CONFIG + "PulseTicks", BloodTuning.Read_EnergyScreech_PulseTicks),
                cfg.getInt(CONFIG + "Experience", BloodTuning.Read_EnergyScreech_Experience), cfg.getLong(CONFIG + "Cooldown", BloodTuning.Read_EnergyScreech_Cooldown), wave);
        range = wave[0];
        cosine = Math.cos(Math.toRadians(wave[1]));
        damage = wave[2];
        pulse = (int) wave[3];
        experience = (int) wave[4];
        castWorld = player.getWorld();
        castSlot = bPlayer.getCurrentSlot() + 1;
        committed = beginChannel(() -> true, () -> bPlayer.canBend(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()) && ownsChannel());
    }

    private boolean ownsChannel() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision947 = BloodGate.EnergyScreech_ownsChannel_decision1.observe(player.getWorld() == castWorld);
        if (decision947.probe == 2) decision947 = decision947.observe(bPlayer.getCurrentSlot() + 1 == castSlot);
        if (decision947.probe == 3) decision947 = decision947.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        return decision947.accept();
    }

    private boolean canContinue() {
        var policy = BloodGate.EnergyScreech_canContinue;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> isRemoved();
                case 3 -> player.isOnline();
                case 4 -> player.isDead();
                case 5 -> player.isSneaking();
                case 6 -> ownsChannel();
                case 7 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 8 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        if (!canContinue()) {
            remove();
            return;
        }
        var eye = GeneralMethods.getBendingEye(player);
        var direction = eye.getDirection().normalize();
        int action = BloodRules.finalmarktime_screech(getRunningTicks(), range, age, pulse,
                direction.getX(), direction.getY(), direction.getZ(), wave);
        if ((action & 1) != 0) {
            for (int i = 0; i < wave.length; i += 4) {
                var point = eye.clone().add(wave[i], wave[i+1], wave[i+2]);
                if (!visible(eye, point)) break;
                double spread = wave[i + 3];
                castWorld.spawnParticle(Particle.END_ROD, point, 2, spread, spread, spread, 0);
            }
        }
        if ((action & 2) != 0) age++;
        if ((action & 4) == 0) return;
        castWorld.playSound(eye, Sound.ENTITY_ALLAY_HURT, .5f, .7f);
        for (var entity : castWorld.getNearbyEntities(eye, range, range, range)) {
            if (!canContinue()) { remove(); return; }
            if (!(entity instanceof LivingEntity living)) continue;
            var liveBranch590 = BloodGate.EnergyScreech_progress_branch1.observe(living instanceof ArmorStand);
            if (liveBranch590.probe == 2) liveBranch590 = liveBranch590.observe(living instanceof Player);
            if (liveBranch590.probe == 3) liveBranch590 = liveBranch590.observe(BendingBoardManager.isTeammate(player, living));
            if (liveBranch590.probe == 4) liveBranch590 = liveBranch590.observe(Methods.canHarm(this, living));
            if (liveBranch590.accept()) continue;
            var center = living.getBoundingBox().getCenter().toLocation(castWorld);
            var delta = center.toVector().subtract(eye.toVector());
            var gate1987 = BloodGate.EnergyScreech_progress_gate1.observe(Cone.includes(direction, delta, range, cosine));
            if (gate1987.probe == 2) gate1987 = gate1987.observe(visible(eye, center));
            if (gate1987.probe == 3) gate1987 = gate1987.observe(damage <= 0);
            if (gate1987.accept()) continue;
            if (!DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
            if (!canContinue()) {
                remove();
                return;
            }
            if (experience > 0 && living instanceof Player target && !target.isDead()
                    && target.getWorld() == castWorld && target.isOnline()
                    && target.getGameMode() != GameMode.SPECTATOR
                    && !MultiAbilityManager.hasMultiAbilityBound(target) && Methods.canHarm(this, target)) {
                int removable = BloodRules.finalmarktime_spend(experience, target.getLevel(),
                        Math.round(target.getExp() * target.getExpToLevel()));
                if (removable > 0) {
                    target.giveExp(-removable);
                    target.setTotalExperience(spendableExperience(target));
                }
            }
        }
    }

    private static int spendableExperience(Player target) {
        return BloodRules.spirit_experience(target.getLevel(), Math.round(target.getExp() * target.getExpToLevel()));
    }

    private boolean visible(Location from, Location target) {
        Vector delta = target.toVector().subtract(from.toVector());
        return AirMovementRoute.clear(this, from, delta, .05);
    }

    static final class Cone {
        static boolean includes(Vector axis, Vector delta, double range, double cosine) {
            return BloodRules.spirit_cone(delta.lengthSquared(), axis.dot(delta), range, cosine);
        }
    }

    @Override public void remove() {
        if (committed) {
            committed = false;
            bPlayer.addCooldown(this);
        }
        super.remove();
    }
    @Override public boolean consumesSustainedStamina() { return BloodGate.EnergyScreech_consumesSustainedStamina.observe(committed).accept(); }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_EnergyScreech_Enabled); }
    @Override public String getName() { return "EnergyScreech"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyScreech.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyScreech.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyScreech.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyScreech.isIgniteAbility; }
}
