package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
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
	private double range;
	private long chiDuration;

	public SwiftKick(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, SwiftKick.class)) {
			return;
		}
		this.damage = getConfig().getDouble("Abilities.Chi.SwiftKick.Damage");
		this.blockChance = getConfig().getInt("Abilities.Chi.SwiftKick.ChiBlockChance");
		this.cooldown = getConfig().getInt("Abilities.Chi.SwiftKick.Cooldown");
		this.range = Math.max(0, Math.min(8, getConfig().getDouble("Abilities.Chi.SwiftKick.Range", 3)));
		this.chiDuration = getConfig().getLong("Abilities.Chi.SwiftKick.ChiDuration");
		if (!canReachMeleeTarget(targetentity, range) || !hasAirBelow()) return;
		this.target = targetentity;
		this.start();
	}

	@Override
	public void progress() {
		if (!bPlayer.canBendIgnoreBinds(this) || !canReachMeleeTarget(target, range) || !hasAirBelow()) {
			this.remove();
			return;
		}
		LivingEntity victim = (LivingEntity) target;
		double previousHealth = victim.getHealth() + victim.getAbsorptionAmount();
		DamageHandler.damageEntity(target, damage, this);
		if (victim.getHealth() + victim.getAbsorptionAmount() < previousHealth) {
			if (getConfig().getBoolean("Abilities.Chi.SwiftKick.ExtraKnockback", false)) {
				target.getWorld().playSound(target.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, .5f, 1f);
				com.projectsevenhavens.GeneralMethods.setVelocity(this, target, player.getEyeLocation().getDirection().multiply(.7));
			}
			if (target instanceof Player hitPlayer && ChiPassive.willAbilityChiBlock(player, hitPlayer, blockChance)) {
				ChiPassive.blockChi(hitPlayer, chiDuration);
			}
		}
		this.bPlayer.addCooldown(this);
		this.remove();
	}

	private boolean hasAirBelow() {
		return player.getLocation().subtract(0, .5, 0).getBlock().getType().isAir();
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
		return true;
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
