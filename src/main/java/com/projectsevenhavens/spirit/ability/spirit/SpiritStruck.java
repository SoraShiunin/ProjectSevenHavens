package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class SpiritStruck extends SpiritAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.DAMAGE)
	private long mobDamage;
	private Entity target;
	private final org.bukkit.World castWorld;
	private FootRestraint hold;
	private long expires;
	private boolean committed;
	private boolean closing;

	public SpiritStruck(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		castWorld = player == null ? null : player.getWorld();
		target = targetentity;
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, SpiritStruck.class)
				|| !(target instanceof LivingEntity living) || !permitted(living)
				|| MovementHandler.isStopped(living) || !ChiContact.reachable(player, living, 3, false)) return;
		var config = SpiritModule.getConfig();
		cooldown = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.Cooldown");
		duration = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.Duration");
		mobDamage = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.MobDamage");
		start(false);
	}

	private boolean permitted(LivingEntity victim) {
		if (isRemoved() || closing || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| victim.getWorld() != castWorld || victim instanceof ArmorStand || victim.isInvulnerable()
				|| victim.isInsideVehicle() || victim.hasMetadata("BendingImmunity")
				|| victim instanceof Player other && (!other.isOnline() || !player.canSee(other)
						|| other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)
				|| !Methods.canTargetOpponent(player, victim, this)) return false;
		Location center = victim.getBoundingBox().getCenter().toLocation(castWorld);
		return player.getLocation().distanceSquared(victim.getLocation()) <= 128 * 128
				&& !GeneralMethods.isRegionProtectedFromBuild(this, center)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
	}

	@Override
	public void progress() {
		if (!(target instanceof LivingEntity living) || !bPlayer.canBendIgnoreBindsCooldowns(this) || !permitted(living)) {
			remove();
			return;
		}
		if (hold != null) {
			if (getRunningTicks() >= expires || !hold.progress()) remove();
			return;
		}
		// The confirmed punch already checked melee reach. Follow the same entity after knockback.
		Location eye = player.getEyeLocation();
		if (committed || MovementHandler.isStopped(living)
				|| !AirMovementRoute.permitted(this, eye, living.getBoundingBox().getCenter().subtract(eye.toVector()))
				|| !ChiContact.reachable(player, living, 128, true)
				|| !Stamina.spend(this, false)) {
			remove();
			return;
		}
		committed = true;
		if (!permitted(living)) { remove(); return; }
		hold = FootRestraint.apply(living, () -> {});
		if (hold == null) { remove(); return; }
		expires = getRunningTicks() + Math.clamp(Math.round(duration / 50.0), 1L, 600L);
		if (!(living instanceof Player)) {
			double before = living.getHealth() + living.getAbsorptionAmount();
			DamageHandler.damageEntity(living, mobDamage, this);
			if (!permitted(living) || living.getHealth() + living.getAbsorptionAmount() >= before) {
				remove();
				return;
			}
		}
		if (living instanceof Mob mob) mob.setTarget(null);
		if (living instanceof Player victim && Suffocate.isChannelingSphere(victim)) Suffocate.remove(victim);
		if (!permitted(living)) { remove(); return; }
		double ratio = player.getHealth() / Math.max(1, player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
		boolean high = ratio >= 2.0 / 3;
		int strength = high ? 3 : 1;
		if (!affect(living, PotionEffectType.DARKNESS, 20, 1)
				|| !affect(living, PotionEffectType.SLOWNESS, 100, strength)
				|| !affect(living, PotionEffectType.MINING_FATIGUE, 100, strength)
				|| high && !affect(living, PotionEffectType.WEAKNESS, 100, 1)) return;
		if (ratio >= .5) affect(living, PotionEffectType.WITHER, 20, 1);
		else {
			player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 1));
			player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 100, 1));
		}
		if (!permitted(living)) { remove(); return; }
		Location center = living.getBoundingBox().getCenter().toLocation(castWorld);
		castWorld.playSound(center, Sound.ENTITY_ALLAY_HURT, 2, 0);
		castWorld.spawnParticle(Particle.SONIC_BOOM, center, 2, .2, .2, .2, 0);
		if (ratio >= .5) castWorld.spawnParticle(Particle.PORTAL, center, high ? 10 : 2, .3, .3, .3, 0);
		if (high) castWorld.spawnParticle(Particle.ENCHANTED_HIT, center, 10, .3, .3, .3, 0);
	}

	private boolean affect(LivingEntity victim, PotionEffectType type, int ticks, int level) {
		victim.addPotionEffect(new PotionEffect(type, ticks, level));
		if (permitted(victim)) return true;
		remove();
		return false;
	}

	@Override
	public boolean consumesSustainedStamina() { return false; }

	@Override
	public void remove() {
		if (isRemoved() || closing) return;
		closing = true;
		try {
			if (hold != null) hold.close();
		} finally {
			super.remove();
			if (committed) bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "SpiritStruck";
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
		return SpiritAbility.OFFENSE;
	}
}
