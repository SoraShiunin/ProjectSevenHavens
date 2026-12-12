package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.World;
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
	private LivingEntity contact;
	private World castWorld;
	private boolean resolving;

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
				|| !canAffectTarget(targetentity) || !ChiContact.reachable(player, targetentity, range, false)) return;
		this.target = targetentity;
		this.contact = (LivingEntity) targetentity;
		this.castWorld = player.getWorld();
		this.start();
		if (isStarted() && !isRemoved()) {
			this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public void progress() {
		if (resolving || isRemoved() || !isStarted()) return;
		resolving = true;
		try {
			if (!ownsContact() || !Double.isFinite(damage) || damage <= 0
					|| !bPlayer.canBendIgnoreBindsCooldowns(this) || numPunches >= Math.clamp(punches, 1, 32)
					|| !ChiContact.reachable(player, contact, range, true)) {
				if (!isRemoved()) remove();
				return;
			}
			if (getRunningTicks() < nextStrike) return;
			nextStrike = getRunningTicks() + intervalTicks;
			player.swingMainHand();
			if (!ownsContact() || !ChiContact.reachable(player, contact, range, true)) {
				if (!isRemoved()) remove();
				return;
			}
			int previousImmunity = contact.getNoDamageTicks();
			boolean hit;
			contact.setNoDamageTicks(0);
			try {
				hit = DamageHandler.damageEntityConfirmed(contact, damage, this);
			} finally {
				if (contact.isValid() && !contact.isDead()) contact.setNoDamageTicks(previousImmunity);
			}
			if (!hit || !ownsContact()) {
				if (!isRemoved()) remove();
				return;
			}
			if (contact instanceof Player victim && ChiPassive.willAbilityChiBlock(player, victim, chiChance)) {
				ChiPassive.blockChi(victim, chiDuration);
			}
			if (++numPunches >= Math.clamp(punches, 1, 32) && !isRemoved()) remove();
		} finally {
			resolving = false;
		}
	}

	private boolean ownsContact() {
		return !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& target == contact && canAffectTarget(contact) && !isRemoved() && target == contact
				&& player.getWorld() == castWorld && contact.getWorld() == castWorld;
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
