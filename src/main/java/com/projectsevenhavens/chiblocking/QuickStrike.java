package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.DamageHandler;

public class QuickStrike extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("ChiBlockChance")
	private int blockChance;
	private Entity target;
	private double range;
	private long chiDuration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;

	public QuickStrike(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, QuickStrike.class)) {
			return;
		}
		this.damage = getConfig().getDouble("Abilities.Chi.QuickStrike.Damage");
		this.cooldown = getConfig().getLong("Abilities.Chi.QuickStrike.Cooldown");
		this.blockChance = getConfig().getInt("Abilities.Chi.QuickStrike.ChiBlockChance");
		this.range = Math.max(0, Math.min(8, getConfig().getDouble("Abilities.Chi.QuickStrike.Range", 3)));
		this.chiDuration = getConfig().getLong("Abilities.Chi.QuickStrike.ChiDuration");
		if (!canReachMeleeTarget(targetentity, range)) return;
		this.target = targetentity;
		this.start();
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBinds(this)) {
			this.remove();
			return;
		}

		if (!canReachMeleeTarget(this.target, range)) {
			this.remove();
			return;
		}

		this.bPlayer.addCooldown(this);
		LivingEntity victim = (LivingEntity) target;
		double previousHealth = victim.getHealth() + victim.getAbsorptionAmount();
		DamageHandler.damageEntity(target, damage, this);
		if (victim.getHealth() + victim.getAbsorptionAmount() < previousHealth) {

			if (target instanceof Player hitPlayer && ChiPassive.willAbilityChiBlock(player, hitPlayer, blockChance)) {
				ChiPassive.blockChi(hitPlayer, chiDuration);
			}
		}

		this.remove();
	}

	@Override
	public String getName() {
		return "QuickStrike";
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
}
