package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.UiColors;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.util.ChatUtil;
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
				|| !canAffectTarget(targetentity) || !ChiContact.reachable(player, targetentity, meleeRange(range), false)) return;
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
					|| !ChiContact.reachable(player, contact, meleeRange(range), true)) {
				if (!isRemoved()) remove();
				return;
			}
			if (getRunningTicks() < nextStrike) return;
			nextStrike = getRunningTicks() + intervalTicks;
			player.swingMainHand();
			if (!ownsContact() || !ChiContact.reachable(player, contact, meleeRange(range), true)) {
				if (!isRemoved()) remove();
				return;
			}
			Location impact = impactPoint();
			if (!DamageHandler.rapidDamage(contact, damage, this)) {
				if (!isRemoved()) remove();
				return;
			}
			// Several native hits can share one hurt animation. Count only committed damage, including a final lethal hit.
			int total = Math.clamp(punches, 1, 32);
			++numPunches;
			if (!isRemoved() && player.isOnline() && player.getWorld() == castWorld) {
				// Vanilla coalesces hurt and arm animations faster than a swing. Punctuate each accepted strike.
				castWorld.spawnParticle(Particle.CRIT, impact, 5, .055, .065, .055, .075);
				castWorld.playSound(impact, Sound.ENTITY_PLAYER_ATTACK_WEAK, SoundCategory.PLAYERS,
						.58f, 1.12f + ((numPunches - 1) % 4) * .14f);
				ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE, numPunches + "/" + total + " hits"), player);
			}
			if (!ownsContact()) {
				if (!isRemoved()) remove();
				return;
			}
			if (contact instanceof Player victim && ChiPassive.willAbilityChiBlock(player, victim, chiChance, meleeRange(range))
					&& ownsContact()) {
				ChiPassive.blockChi(victim, chiDuration);
			}
			if (numPunches >= total && !isRemoved()) remove();
		} finally {
			resolving = false;
		}
	}

	/** Alternate the points of contact on the target's near side, including low and moving targets. */
	private Location impactPoint() {
		var bounds = contact.getBoundingBox();
		var point = bounds.getCenter();
		var toward = player.getEyeLocation().toVector().subtract(point).setY(0);
		if (toward.lengthSquared() > 1e-8) {
			double radius = Math.min(.7, Math.min(bounds.getWidthX(), bounds.getWidthZ()) * .5);
			toward.normalize();
			double offset = ((numPunches & 1) == 0 ? 1 : -1) * radius * .48;
			point.add(new org.bukkit.util.Vector(-toward.getZ() * offset, 0, toward.getX() * offset));
			point.add(toward.multiply(radius + .05));
		}
		return point.toLocation(castWorld).add(0, bounds.getHeight() * ((numPunches & 1) == 0 ? .18 : .05), 0);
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
