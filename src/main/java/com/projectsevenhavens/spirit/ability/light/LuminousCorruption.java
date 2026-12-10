package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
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
	private long saturationMultiplier;
	private Entity target;

    
	public LuminousCorruption(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (!this.bPlayer.canBend(this)) {
			return;
		}
		this.target = targetentity;
		if (!(this.target instanceof LivingEntity)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LuminousCorruption.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LuminousCorruption.Duration");
        this.luminouscorruptionMobDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LuminousCorruption.luminouscorruptionMobDamage");
        this.playerDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LuminousCorruption.playerDamage");
        this.saturationMultiplier = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LuminousCorruption.saturationMultiplier");
		this.start();
	}

	@Override
	public void progress() {
		if (target instanceof LivingEntity living && living != player && living.isValid() && !living.isDead()
                && living.getWorld() == player.getWorld() && bPlayer.canBend(this)
                && player.hasLineOfSight(living) && !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) {
            if (living instanceof Player recipient) {
                var team = player.getScoreboard().getEntryTeam(player.getName());
                if (Commands.invincible.contains(recipient.getName()) || !player.getWorld().getPVP()
                        || (team != null && team.hasEntry(recipient.getName()))) {
                    remove();
                    return;
                }
            }
            disrupt(living);
            bPlayer.addCooldown(this);
        }
        remove();
    }

    private void disrupt(LivingEntity living) {
        double damage = luminouscorruptionMobDamage;
        if (living instanceof HumanEntity human) {
            int saturation = Math.clamp((int) human.getSaturation(), 0, 20);
            human.setSaturation(0);
            living.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,
                    (int) Math.clamp(duration, 1, 600) * 20, saturation));
            damage = playerDamage + saturationMultiplier * saturation;
        }
        if (damage > 0) DamageHandler.damageEntity(living, damage, this);
        long ticks = 0;
        int amplifier = 0;
        for (PotionEffectType type : new PotionEffectType[]{PotionEffectType.ABSORPTION,
                PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION}) {
            PotionEffect effect = living.getPotionEffect(type);
            if (effect == null) continue;
            ticks += Math.max(0, effect.getDuration());
            amplifier += Math.max(0, effect.getAmplifier());
            Particle particle = type == PotionEffectType.ABSORPTION ? Particle.WITCH
                    : type == PotionEffectType.HEALTH_BOOST ? Particle.WHITE_ASH : Particle.PORTAL;
            living.getWorld().spawnParticle(particle, living.getLocation(), particle == Particle.WITCH ? 20 : 35,
                    .16, 1.16, .16, .1);
            living.removePotionEffect(type);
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
		this.target = target;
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
