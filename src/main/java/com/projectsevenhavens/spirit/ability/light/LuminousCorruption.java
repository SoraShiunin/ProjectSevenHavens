package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class LuminousCorruption extends LightAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.DAMAGE)
	private double luminouscorruptionMobDamage;
	@Attribute(Attribute.DAMAGE)
	private double playerDamage;
	private double saturationMultiplier;
	private final org.bukkit.World castWorld;
	private Entity target;

    
	public LuminousCorruption(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		castWorld = player == null ? null : player.getWorld();
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, LuminousCorruption.class)) {
			return;
		}
		this.target = targetentity;
		if (!(this.target instanceof LivingEntity living) || !permitted(living)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LuminousCorruption.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LuminousCorruption.Duration");
        this.luminouscorruptionMobDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LuminousCorruption.luminouscorruptionMobDamage");
        this.playerDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LuminousCorruption.playerDamage");
        this.saturationMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LuminousCorruption.saturationMultiplier");
		this.start(false);
	}

	private boolean permitted(LivingEntity victim) {
		return !isRemoved() && player.getWorld() == castWorld && player.isOnline() && !player.isDead()
				&& !(victim instanceof org.bukkit.entity.ArmorStand) && !victim.isInvulnerable()
				&& !victim.hasMetadata("BendingImmunity")
				&& (!(victim instanceof Player other) || other.isOnline() && player.canSee(other)
						&& other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR)
				&& com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, victim, this)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
				&& com.projectsevenhavens.chiblocking.ChiContact.reachable(player, victim, 3, false);
	}

	@Override
	public void progress() {
		if (target instanceof LivingEntity living && bPlayer.canBend(this) && permitted(living)
				&& com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
			bPlayer.addCooldown(this);
			if (permitted(living)) disrupt(living);
		}
		remove();
	}

    private void disrupt(LivingEntity living) {
        double damage = luminouscorruptionMobDamage;
        if (living instanceof Player human) {
            float raw = human.getSaturation();
            double saturation = Float.isFinite(raw) ? Math.clamp(raw, 0f, 20f) : 0;
            human.setSaturation(0);
            living.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,
                    (int) Math.clamp(duration, 1, 600) * 20, (int) saturation));
            damage = playerDamage + saturationMultiplier * saturation;
        }
        if (!permitted(living) || !Double.isFinite(damage) || damage < 0) return;
        double before = living.getHealth() + living.getAbsorptionAmount();
        if (damage > 0) DamageHandler.damageEntity(living, damage, this);
        if (!permitted(living) || damage > 0 && living.getHealth() + living.getAbsorptionAmount() >= before) return;
        long ticks = 0;
        int amplifier = 0;
        for (PotionEffectType type : new PotionEffectType[]{PotionEffectType.ABSORPTION,
                PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION}) {
            PotionEffect effect = living.getPotionEffect(type);
            if (effect == null) continue;
            living.removePotionEffect(type);
            if (!permitted(living)) return;
            if (living.hasPotionEffect(type)) continue;
            ticks += Math.max(0, effect.getDuration());
            amplifier += Math.max(0, effect.getAmplifier());
            Particle particle = type == PotionEffectType.ABSORPTION ? Particle.WITCH
                    : type == PotionEffectType.HEALTH_BOOST ? Particle.WHITE_ASH : Particle.PORTAL;
            living.getWorld().spawnParticle(particle, living.getLocation(), particle == Particle.WITCH ? 20 : 35,
                    .16, 1.16, .16, .1);
        }
        if (ticks > 0) living.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,
                (int) Math.min(72000, ticks), Math.min(254, amplifier)));
        living.getWorld().spawnParticle(Particle.END_ROD, living.getLocation(), 35, .16, 1.16, .16, .15);
        living.getWorld().playSound(living.getLocation(), Sound.ENTITY_ALLAY_HURT, 2, 2);
    }

    @Override
	public String getName() {
		return "LuminousCorruption";
	}

	@Override
	public Location getLocation() {
		return this.target != null ? this.target.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		if (!isStarted()) this.target = target;
	}

	public long getDuration() {
		return this.duration;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public String getAbilityType() {
		// TODO Auto-generated method stub
		return OFFENSE;
	}
}
