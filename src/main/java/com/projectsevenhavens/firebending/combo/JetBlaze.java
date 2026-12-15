package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;

public class JetBlaze extends FireAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.FIRE_TICK)
	private double fireTicks;
	private ArrayList<LivingEntity> affectedEntities;
	private final java.util.Map<java.util.UUID, Integer> lastHit = new java.util.HashMap<>();
	private int age;
	@Attribute(Attribute.DURATION)
	private long duration;

	private FireJet fireJet;
	public JetBlaze(final Player player) {
		super(player);

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBinds(this)
				|| CoreAbility.hasAbility(player, JetBlaze.class)) {
			return;
		}

		this.affectedEntities = new ArrayList<>();

		this.damage = getConfig().getDouble("Abilities.Fire.JetBlaze.Damage");
		this.duration = getConfig().getLong("Abilities.Fire.JetBlaze.Duration");
		this.speed = getConfig().getDouble("Abilities.Fire.JetBlaze.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.JetBlaze.Cooldown");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.JetBlaze.FireTicks");

		start(false);
		if (!isStarted() || isRemoved()) return;
		fireJet = FireJet.claimCombo(this, speed, duration, this::wakeAfterMovement);
		if (fireJet == null) {
			remove();
			return;
		}
		final Location center = player.getLocation().add(0, .4, 0);
		player.getWorld().spawnParticle(Particle.EXPLOSION, center, 1);
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 1, 0.5F);
		ExplosionDebris.burst(this, center, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new JetBlaze(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.JetBlaze.Combination"));
	}

	@Override
	public void progress() {
		if (this.fireJet == null || !this.fireJet.hasCombo(this) || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			remove();
		}
	}

	private void wakeAfterMovement() {
		if (isRemoved() || fireJet == null || !fireJet.hasCombo(this)) return;
		final Location feet = this.player.getLocation();
		final Location tail = feet.clone().subtract(this.player.getEyeLocation().getDirection().multiply(0.5)).add(0, 0.5, 0);
		if (com.projectsevenhavens.airbending.AirMovementRoute.clear(this, feet,
		        tail.toVector().subtract(feet.toVector()), .05) && reactAt(tail)) return;
		playFirebendingParticles(tail, 8, 0.25, 0.25, 0.25);
		this.age++;
		lastHit.values().removeIf(tick -> age - tick >= 10);
		feet.getWorld().spawnParticle(Particle.LARGE_SMOKE, tail, 3, 0.25, 0.25, 0.25, 0);
		for (var entity : feet.getWorld().getNearbyEntities(feet, 2, 2, 2)) {
			if (!fireJet.hasCombo(this)) return;
			if (!(entity instanceof LivingEntity target) || !canAffectTarget(this, target)
					|| age - lastHit.getOrDefault(target.getUniqueId(), -10) < 10
					|| com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
					|| !player.hasLineOfSight(target)
					|| com.projectsevenhavens.firebending.FireShield.isWithinShield(target.getLocation(), player)
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, target.getLocation())) continue;
			var center = target.getBoundingBox().getCenter().toLocation(feet.getWorld());
			if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(),
					center.toVector().subtract(player.getEyeLocation().toVector()), .1)
					|| com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, center)
					|| com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player)
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center)) continue;
			if (target instanceof Player && (!player.getWorld().getPVP()
					|| com.projectsevenhavens.command.Commands.invincible.contains(target.getName()))) continue;
			if (BendingBoardManager.isTeammate(player, target)) continue;
			double healthBefore = target.getHealth() + target.getAbsorptionAmount();
			com.projectsevenhavens.util.DamageHandler.damageEntity(target, damage, this);
			if (!fireJet.hasCombo(this)) return;
			if (!canAffectTarget(this, target) || target.getWorld() != feet.getWorld()
					|| target.getBoundingBox().getCenter().distanceSquared(center.toVector()) > .000001
					|| target.getHealth() + target.getAbsorptionAmount() >= healthBefore
					|| com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) continue;
			lastHit.put(target.getUniqueId(), age);
			if (!affectedEntities.contains(target)) affectedEntities.add(target);
			if (fireTicks > 0) {
				com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, target,
						Math.clamp((int) (fireTicks * 20), 1, 1200));
			}
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (fireJet != null) {
			fireJet.releaseCombo(this);
			bPlayer.addCooldown(getName(), cooldown);
		}
		super.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "JetBlaze";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public ArrayList<LivingEntity> getAffectedEntities() {
		return this.affectedEntities;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
