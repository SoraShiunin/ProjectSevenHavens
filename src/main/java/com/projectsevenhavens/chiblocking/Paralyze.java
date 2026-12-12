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
	private Runnable releaseChi;
	private boolean holdReleased;
	private boolean resolving;
	private boolean recoveryStarted;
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
		if (closing || resolving || isRemoved() || !isStarted()) return;
		resolving = true;
		try {
			advanceHold();
		} finally {
			resolving = false;
		}
	}

	private void advanceHold() {
		if (!this.canMaintain()) {
			this.remove();
			return;
		}

		if (this.hold == null) {
			final LivingEntity victim = (LivingEntity) this.target;
			final long ticks = Math.clamp(CastTiming.ticksFromMillis(this.duration), 1, 600);
			final FootRestraint acquired = FootRestraint.apply(victim, this, this::releaseHeldChi);
			if (acquired == null || !canMaintain()) {
				if (acquired != null) acquired.close();
				this.remove();
				return;
			}
			this.hold = acquired;
			this.holdTicks = ticks;
			this.heldAt = this.getRunningTicks();
			if (victim instanceof Player targetPlayer) {
				final Runnable cleanup = ChiPassive.blockChiFor(targetPlayer, ticks * 50);
				if (this.hold != acquired || !canMaintain()) {
					cleanup.run();
					remove();
					return;
				}
				this.releaseChi = cleanup;
			} else {
				victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);
			}
			beginRecovery();
			if (!canMaintain()) remove();
		} else if (this.getRunningTicks() - this.heldAt >= this.holdTicks || !this.hold.progress()) {
			this.remove();
		}
	}

	private void releaseHeldChi() {
		holdReleased = true;
		final Runnable cleanup = releaseChi;
		releaseChi = null;
		if (cleanup != null) cleanup.run();
	}

	// Begin on the first successful hold, or on termination if the paid contact failed before then.
	private void beginRecovery() {
		if (recoveryStarted || !isStarted()) return;
		recoveryStarted = true;
		bPlayer.addCooldown(this);
	}

	private boolean canMaintain() {
		final Entity victim = heldTarget;
		return !closing && !holdReleased && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& target == victim && bPlayer.canBendIgnoreBindsCooldowns(this) && canAffectTarget(victim)
				&& target == victim && victim.getWorld() == castWorld && player.getWorld() == castWorld
				&& canRestrain() && victim.getLocation().distanceSquared(player.getLocation()) <= 128 * 128
				&& !closing && !holdReleased && !isRemoved();
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && !target.hasMetadata("BendingMovementImmunity")
				&& (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public void remove() {
		if (this.closing || this.isRemoved()) return;
		this.closing = true;
		final FootRestraint released = this.hold;
		this.hold = null;
		this.heldTarget = null;
		try {
			if (released != null) released.close();
		} finally {
			try {
				beginRecovery();
			} finally {
				super.remove();
			}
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
