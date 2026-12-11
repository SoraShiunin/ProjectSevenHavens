package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.DamageHandler;

public class RapidPunch extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("Hits")
	private int punches;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private int numPunches;
	private long intervalTicks;
	private long nextStrike;
	private double range;
	private double chiChance;
	private long chiDuration;
	private Entity target;

	public RapidPunch(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(sourceplayer, RapidPunch.class)) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Chi.RapidPunch.Damage");
		this.punches = getConfig().getInt("Abilities.Chi.RapidPunch.Punches");
		this.cooldown = getConfig().getLong("Abilities.Chi.RapidPunch.Cooldown");
		this.intervalTicks = (Math.clamp(getConfig().getLong("Abilities.Chi.RapidPunch.Interval"), 50, 60000) + 49) / 50;
		this.range = Math.max(0, Math.min(8, getConfig().getDouble("Abilities.Chi.RapidPunch.Range", 3)));
		this.chiChance = getConfig().getDouble("Abilities.Chi.RapidPunch.ChiChance", 100);
		this.chiDuration = getConfig().getLong("Abilities.Chi.RapidPunch.ChiDuration", 800);
		if (!Double.isFinite(this.damage) || this.damage <= 0 || !Double.isFinite(this.range)
				|| !canReachMeleeTarget(targetentity, range)) return;
		this.target = targetentity;
		this.start();
		if (isStarted() && !isRemoved()) {
			this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !Double.isFinite(this.damage) || this.damage <= 0
				|| !bPlayer.canBendIgnoreBindsCooldowns(this) || this.numPunches >= Math.clamp(this.punches, 1, 32)
				|| !canReachMeleeTarget(this.target, range)) {
			this.remove();
			return;
		}

		if (getRunningTicks() >= nextStrike) {
			final LivingEntity lt = (LivingEntity) this.target;
			nextStrike = getRunningTicks() + intervalTicks;
			player.swingMainHand();
			double health = lt.getHealth() + lt.getAbsorptionAmount();
			int previousImmunity = lt.getNoDamageTicks();
			lt.setNoDamageTicks(0);
			try {
				DamageHandler.damageEntity(this.target, this.damage, this);
			} finally {
				if (lt.isValid() && !lt.isDead()) lt.setNoDamageTicks(previousImmunity);
			}
			if (lt.getHealth() + lt.getAbsorptionAmount() >= health) {
				remove();
				return;
			}

			if (target instanceof Player victim && ChiPassive.willAbilityChiBlock(player, victim, chiChance)) {
				ChiPassive.blockChi(victim, chiDuration);
			}

			this.numPunches++;
		}
	}

	@Override
	public String getName() {
		return "RapidPunch";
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

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public int getPunches() {
		return this.punches;
	}

	public void setPunches(final int punches) {
		this.punches = punches;
	}

	public int getNumPunches() {
		return this.numPunches;
	}

	public void setNumPunches(final int numPunches) {
		this.numPunches = numPunches;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		this.target = target;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
