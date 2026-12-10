package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.FootRestraint;

public class Paralyze extends ChiAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	private Entity target;
	private FootRestraint hold;
	private long heldAt;

	public Paralyze(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, Paralyze.class)) {
			return;
		}
		this.target = targetentity;
		if (!canReachMeleeTarget(this.target, Math.clamp(getConfig().getDouble("Abilities.Chi.Paralyze.Range", 3), 0, 8))
				|| !canRestrain()) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.Paralyze.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.Paralyze.Duration");
		this.start();
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !canAffectTarget(target) || !canRestrain()
				|| target.getLocation().distanceSquared(player.getLocation()) > 128 * 128) {
			remove();
			return;
		}
		long holdTicks = Math.clamp(duration / 50, 1, 600);
		if (hold == null) {
			if (!bPlayer.canBendIgnoreBinds(this)) {
				remove();
				return;
			}
			Runnable releaseChi = target instanceof Player victim ? ChiPassive.blockChiFor(victim, holdTicks * 50) : () -> {};
			hold = FootRestraint.apply((LivingEntity) target, releaseChi);
			if (hold == null) {
				releaseChi.run();
				remove();
				return;
			}
			heldAt = getRunningTicks();
			bPlayer.addCooldown(this);
			if (!(target instanceof Player)) target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);
		} else if (getRunningTicks() - heldAt >= holdTicks || !hold.progress()) {
			remove();
		}
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public void remove() {
		if (hold != null) hold.close();
		super.remove();
	}

	@Override
	public String getName() {
		return "Paralyze";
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
}
