package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Onslaught extends DarkAbility {
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private boolean closing;
	
	private static String path = "Abilities.Spirits.DarkSpirit.Onslaught.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double speed;
	private double damage;
	private double duration;
	private int potionDuration;
	private int potionPower;
	private double hitRadius;
	private long poisonDuration;
	
	
	private Vector direction;

	public Onslaught(Player player) {
		super(player);
		if (bPlayer == null || getAbilities(Onslaught.class).size() >= 256 || !player.isSneaking() || !bPlayer.canBend(this) || hasAbility(player, Onslaught.class)) return;
		setFields();
		if (!DarkInputs.begin(this, 256)) return;
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, .5F);
		smoke(10, .1F);
	}

	private void smoke(int count, float speed) {
		Methods.spawnParticle(Particle.SMOKE, player.getLocation(), count, .2F, .8F, .2F, speed);
	}
    private void setFields() {
		cooldown = config.getLong(path + "Cooldown");
		speed = config.getDouble(path + "Speed");
		damage = config.getDouble(path + "Damage");
		duration = config.getDouble(path + "Duration");
		poisonDuration = config.getLong(path + "EffectDuration");
		potionPower = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 10);
		
		direction = GeneralMethods.getBendingPosition(player).getDirection();
		
		potionDuration = Math.clamp(poisonDuration, 1, 60) * 20;
		
		hitRadius = Math.clamp(config.getDouble(path + "Radius", 2), 0, 4);
    }
    
	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player == null ? null : player.getLocation();
	}

	@Override
	public String getName() {
		return "Onslaught";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		Vector velocity = direction.clone().multiply(speed);
		if (velocity.lengthSquared() > 0) velocity.normalize();
		if (!binding.valid(this) || !player.isOnline() || player.isDead() || !player.isSneaking()
				|| !Double.isFinite(speed) || speed <= 0 || !Double.isFinite(duration) || getRunningTicks() >= duration * 20
				|| !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
			remove();
			return;
		}
		if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
				affected == player && !closing && player.isOnline() && !player.isDead() && player.isSneaking()
						&& binding.valid(this) && bPlayer.canBendIgnoreBindsCooldowns(this)
						&& com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual) && !closing)) {
			remove();
			return;
		}
		smoke(5, .05F);
		Location chest = player.getLocation().add(0, 1, 0);
		Methods.spawnParticle(Particle.WITCH, chest, 5, .2F, .2F, .2F, 1F);
		Methods.spawnParticle(Particle.DRAGON_BREATH, chest, 5, 0F, 0F, 0F, .05F, 1F);
		if (isRemoved()) return;
		com.projectsevenhavens.spirit.ability.api.SpiritBuffs.maintain(player, this, PotionEffectType.RESISTANCE, 1);
		// The rush follows the caster's body and its smoke, including crouching and scale changes.
		var body = player.getBoundingBox().expand(.2);
		int checked = 0;
        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), hitRadius, hitRadius, hitRadius)) {
            if (isRemoved()) return;
			if (!(entity instanceof LivingEntity living) || living == player || !body.overlaps(living.getBoundingBox())) continue;
			if (++checked > 128) break;
			if (!DarkInputs.visibleOpponent(this, living, player.getEyeLocation())
					|| !DamageHandler.damageEntityConfirmed(living, damage, this)
					|| !binding.valid(this) || !DarkInputs.opponent(this, living)) continue;
			player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, .4F, .5F);
			Location impact = living.getLocation();
			Methods.spawnParticle(Particle.EXPLOSION, impact, 1);
			living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, potionDuration, potionPower));
			if (binding.valid(this) && DarkInputs.opponent(this, living))
				living.addPotionEffect(new PotionEffect(PotionEffectType.POISON, potionDuration, potionPower));
			if (!closing && !isRemoved() && binding.valid(this)) ExplosionDebris.burst(this, impact, SpiritPalette.DARK.core);
		}
	}

	@Override
	public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        com.projectsevenhavens.spirit.ability.api.SpiritBuffs.release(player, this, PotionEffectType.RESISTANCE);
		if (isStarted() && !isRemoved()) {
			bPlayer.addCooldown(this);
			if (player.isOnline()) smoke(10, .1F);
		}
		super.remove();
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }
	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
