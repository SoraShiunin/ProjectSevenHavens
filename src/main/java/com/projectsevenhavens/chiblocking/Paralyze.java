package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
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
		var gate487 = BloodGate.Paralyze_Paralyze_gate1.observe(bPlayer == null);
		if (gate487.probe == 2) gate487 = gate487.observe(this.bPlayer.canBend(this));
		if (gate487.probe == 3) gate487 = gate487.observe(hasAbility(player, Paralyze.class));
		if (gate487.accept()) {
			return;
		}
		this.target = targetentity;
		var decision324 = BloodGate.Paralyze_Paralyze_decision1.observe(canAffectTarget(targetentity));
		if (decision324.probe == 2) decision324 = decision324.observe(ChiContact.reachable(player, targetentity, meleeRange(getConfig().getDouble("Abilities.Chi.Paralyze.Range", BloodTuning.Read_Chi_Paralyze_Range)), false));
		if (decision324.probe == 3) decision324 = decision324.observe(canRestrain());
		if (decision324.accept()) {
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
		var gate488 = BloodGate.Paralyze_progress_gate1.observe(closing);
		if (gate488.probe == 2) gate488 = gate488.observe(resolving);
		if (gate488.probe == 3) gate488 = gate488.observe(isRemoved());
		if (gate488.probe == 4) gate488 = gate488.observe(isStarted());
		if (gate488.accept()) return;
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

		long[] lease = new long[2];
		long plan = BloodRules.ninja_paralyze(hold != null, getRunningTicks(), heldAt, holdTicks, duration,
				target instanceof Player, lease);
		LivingEntity victim = null;
		FootRestraint acquired = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.NINJA_OP_ACQUIRE -> {
					victim = (LivingEntity) target;
					acquired = FootRestraint.apply(victim, this, this::releaseHeldChi);
					var liveBranch120 = BloodGate.Paralyze_advanceHold_branch1.observe(acquired == null);
					if (liveBranch120.probe == 2) liveBranch120 = liveBranch120.observe(canMaintain());
					if (liveBranch120.accept()) {
						if (acquired != null) acquired.close();
						remove();
						return;
					}
					hold = acquired;
					holdTicks = lease[0];
					heldAt = getRunningTicks();
				}
				case BloodRules.NINJA_OP_LOCK -> {
					Runnable cleanup = ChiPassive.blockChiFor((Player) victim, lease[1]);
					var gate489 = BloodGate.Paralyze_advanceHold_gate1.observe(hold != acquired);
					if (gate489.probe == 2) gate489 = gate489.observe(canMaintain());
					if (gate489.accept()) {
						cleanup.run();
						remove();
						return;
					}
					releaseChi = cleanup;
				}
				case BloodRules.NINJA_OP_SOUND -> victim.getWorld().playSound(
						victim.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);
				case BloodRules.NINJA_OP_RECOVERY -> beginRecovery();
				case BloodRules.NINJA_OP_VALIDATE -> { if (!canMaintain()) remove(); }
				case BloodRules.NINJA_OP_PROGRESS -> { if (!hold.progress()) remove(); }
				case BloodRules.NINJA_OP_REMOVE -> remove();
				default -> { return; }
			}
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
		var gate490 = BloodGate.Paralyze_beginRecovery_gate1.observe(recoveryStarted);
		if (gate490.probe == 2) gate490 = gate490.observe(isStarted());
		if (gate490.accept()) return;
		recoveryStarted = true;
		bPlayer.addCooldown(this);
	}

	private boolean canMaintain() {
		final Entity victim = heldTarget;
		long plan = BloodRules.ninja_maintain(!closing && !holdReleased && !isRemoved() && player.isOnline()
				&& !player.isDead() && player.getWorld() == castWorld, target == victim);
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			boolean valid = switch ((int) (plan & 15)) {
				case BloodRules.NINJA_OP_AUTHORIZED -> bPlayer.canBendIgnoreBindsCooldowns(this);
				case BloodRules.NINJA_OP_AFFECT -> canAffectTarget(victim);
				case BloodRules.NINJA_OP_IDENTITY -> target == victim && victim.getWorld() == castWorld && player.getWorld() == castWorld;
				case BloodRules.NINJA_OP_RESTRAIN -> canRestrain();
				case BloodRules.NINJA_OP_PROXIMITY -> BloodRules.martial_hold_valid(
						victim.getLocation().distanceSquared(player.getLocation()), closing, isRemoved(), holdReleased);
				default -> false;
			};
			if (!valid) return false;
		}
		return true;
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && !target.hasMetadata("BendingMovementImmunity")
				&& (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public void remove() {
		var gate491 = BloodGate.Paralyze_remove_gate1.observe(this.closing);
		if (gate491.probe == 2) gate491 = gate491.observe(this.isRemoved());
		if (gate491.accept()) return;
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
		return com.projectsevenhavens.util.BloodCatalog.Paralyze.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Paralyze.isHarmlessAbility;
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
