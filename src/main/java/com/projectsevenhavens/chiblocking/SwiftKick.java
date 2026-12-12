package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.DamageHandler;

public class SwiftKick extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("ChiBlockChance")
	private int blockChance;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Entity target;
	private Entity contact;
	private World castWorld;
	private boolean resolving, closing;
	private double range;
	private long chiDuration;

	public SwiftKick(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, SwiftKick.class)
				|| hasAbility(player, RapidPunch.class) || player.isOnGround()) {
			return;
		}
		this.damage = getConfig().getDouble("Abilities.Chi.SwiftKick.Damage");
		this.blockChance = getConfig().getInt("Abilities.Chi.SwiftKick.ChiBlockChance");
		this.cooldown = getConfig().getLong("Abilities.Chi.SwiftKick.Cooldown");
		this.range = Math.max(0, Math.min(8, getConfig().getDouble("Abilities.Chi.SwiftKick.Range", 3)));
		this.chiDuration = getConfig().getLong("Abilities.Chi.SwiftKick.ChiDuration");
		if (!Double.isFinite(damage) || damage <= 0 || !canAffectTarget(targetentity)
				|| !ChiContact.reachable(player, targetentity, range, false)) return;
		this.target = targetentity;
		this.contact = targetentity;
		this.castWorld = player.getWorld();
		this.start();
		// Resolve in the accepted attack, before landing can invalidate the airborne input.
		if (isStarted() && !isRemoved()) progress();
	}

	@Override
	public void progress() {
		if (!isStarted() || isRemoved() || resolving || closing) return;
		resolving = true;
		try {
			if (!Double.isFinite(damage) || damage <= 0 || !bPlayer.canBendIgnoreBinds(this)
					|| !ownsContact() || !ChiContact.reachable(player, contact, range, false)) return;
			LivingEntity victim = (LivingEntity) contact;
			if (!DamageHandler.damageEntityConfirmed(victim, damage, this) || !ownsContact()) return;
			victim.getWorld().playSound(victim.getBoundingBox().getCenter().toLocation(castWorld),
					org.bukkit.Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, .5f, 1f);
			if (getConfig().getBoolean("Abilities.Chi.SwiftKick.ExtraKnockback", false)) {
				GeneralMethods.trySetVelocity(this, victim, GeneralMethods.getBendingEye(player).getDirection().multiply(.7),
						(affected, velocity) -> {
							if (affected != victim || !Double.isFinite(velocity.lengthSquared()) || !ownsContact()) return false;
							Location end = victim.getLocation().add(velocity);
							return end.getBlockY() >= castWorld.getMinHeight() && end.getBlockY() < castWorld.getMaxHeight()
									&& castWorld.isChunkLoaded(end.getBlockX() >> 4, end.getBlockZ() >> 4)
									&& castWorld.getWorldBorder().isInside(end)
									&& !GeneralMethods.isRegionProtectedFromBuild(this, end) && ownsContact();
						});
			}
			if (victim instanceof Player hitPlayer && ownsContact()
					&& ChiPassive.willAbilityChiBlock(player, hitPlayer, blockChance, range) && ownsContact()) {
				ChiPassive.blockChi(hitPlayer, chiDuration);
			}
		} finally {
			remove();
		}
	}

	private boolean ownsContact() {
		return !closing && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& target == contact && canAffectTarget(contact) && !isRemoved() && target == contact
				&& player.getWorld() == castWorld && contact.getWorld() == castWorld;
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		try {
			if (isStarted()) bPlayer.addCooldown(this);
		} finally {
			super.remove();
		}
	}

	@Override
	public String getName() {
		return "SwiftKick";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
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

	public int getBlockChance() {
		return this.blockChance;
	}

	public void setBlockChance(final int blockChance) {
		this.blockChance = blockChance;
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
