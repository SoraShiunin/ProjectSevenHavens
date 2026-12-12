package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.util.CastTiming;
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
	private long holdTicks;
	private World castWorld;
	private Entity heldTarget;
	private boolean closing;

	public Paralyze(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, Paralyze.class)) {
			return;
		}
		this.target = targetentity;
		if (!canAffectTarget(targetentity) || !ChiContact.reachable(player, targetentity,
				meleeRange(getConfig().getDouble("Abilities.Chi.Paralyze.Range", 3)), false)
				|| !canRestrain()) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.Paralyze.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.Paralyze.Duration");
		this.castWorld = this.player.getWorld();
		this.heldTarget = targetentity;
		this.start();
	}

	@Override
	public void progress() {
		if (closing || isRemoved() || !isStarted()) return;
		if (!this.canMaintain()) {
			this.remove();
			return;
		}

		if (this.hold == null) {
			final LivingEntity victim = (LivingEntity) this.target;
			final long ticks = Math.clamp(CastTiming.ticksFromMillis(this.duration), 1, 600);
			final Runnable releaseChi = victim instanceof Player targetPlayer ? ChiPassive.blockChiFor(targetPlayer, ticks * 50) : () -> {};
			if (this.isRemoved() || this.target != victim || !this.canMaintain()) {
				releaseChi.run();
				this.remove();
				return;
			}
			final FootRestraint acquired = FootRestraint.apply(victim, this, releaseChi);
			if (acquired == null) {
				releaseChi.run();
				this.remove();
				return;
			}
			if (this.isRemoved() || this.target != victim || !this.canMaintain()) {
				acquired.close();
				this.remove();
				return;
			}
			this.hold = acquired;
			this.holdTicks = ticks;
			this.heldAt = this.getRunningTicks();
			if (!(victim instanceof Player)) victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);
		} else if (this.getRunningTicks() - this.heldAt >= this.holdTicks || !this.hold.progress()) {
			this.remove();
		}
	}

	private boolean canMaintain() {
		final Entity victim = heldTarget;
		return !closing && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& target == victim && bPlayer.canBendIgnoreBindsCooldowns(this) && canAffectTarget(victim)
				&& target == victim && victim.getWorld() == castWorld && player.getWorld() == castWorld
				&& canRestrain() && victim.getLocation().distanceSquared(player.getLocation()) <= 128 * 128
				&& !closing && !isRemoved();
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public void remove() {
		if (this.closing || this.isRemoved()) return;
		this.closing = true;
		final FootRestraint released = this.hold;
		this.hold = null;
		this.heldTarget = null;
		try {
			try {
				if (released != null) released.close();
			} finally {
				super.remove();
				if (released != null) this.bPlayer.addCooldown(this);
			}
		} finally {
			this.closing = false;
		}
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
