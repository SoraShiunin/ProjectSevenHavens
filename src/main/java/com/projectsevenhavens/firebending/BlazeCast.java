package com.projectsevenhavens.firebending;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.ChatUtil;

/** Owns the unpaid branches of a single fan or ring until its first eligible step. */
abstract class BlazeCast extends FireAbility {
	private record Admission(UUID player, String cooldown) {}
	private static final Set<Admission> STARTING = new HashSet<>();

	private final Set<BlazeArc> pending = new HashSet<>();
	private final String cooldownKey;
	private boolean opening = true;
	private boolean paying;

	BlazeCast(Player player, String cooldownKey) {
		super(player);
		this.cooldownKey = cooldownKey;
	}

	public abstract double getRange();

	final void open(Location origin, double first, double limit, double step) {
		if (bPlayer == null || !Double.isFinite(step) || step <= 0 || hasAbility(player, getClass())) return;
		// The parent isn't in CoreAbility's registry during hooks and the start event.
		Admission admission = new Admission(player.getUniqueId(), cooldownKey);
		if (!STARTING.add(admission)) return;
		boolean admitted = false;
		try {
			if (!bPlayer.canBend(this) || bPlayer.isOnCooldown(cooldownKey)) return;
			Vector aim = GeneralMethods.getBendingEye(player).getDirection().setY(0);
			if (aim.lengthSquared() < .000001) return;
			aim.normalize();
			start(false);
			if (!isStarted() || isRemoved()) return;

			// Ground, fire and build permission at each cell are resolved when the step is due.
			for (int index = 0; index < 180 && !isRemoved(); index++) {
				double degrees = first + index * step;
				if (degrees >= limit) break;
				Vector direction = aim.clone().rotateAroundY(-Math.toRadians(degrees));
				BlazeArc branch = new BlazeArc(player, origin, direction, getRange(), this);
				if (!branch.isStarted() || branch.isRemoved()) continue;
				if (isRemoved()) branch.remove();
				else pending.add(branch);
			}
			if (pending.isEmpty()) return;
			ChatUtil.castStarted(this);
			admitted = true;
		} finally {
			opening = false;
			STARTING.remove(admission);
			if (isStarted() && (!admitted || pending.isEmpty())) remove();
		}
	}

	final boolean ready() {
		return !opening && !paying && !isRemoved();
	}

	final boolean commit(BlazeArc branch) {
		if (!ready() || !pending.contains(branch)) return false;
		paying = true;
		try {
			if (BendingPlayer.getBendingPlayer(player) != bPlayer || bPlayer.isOnCooldown(cooldownKey)
					|| !Stamina.spend(this, false)) return false;
			bPlayer.addCooldown(cooldownKey, getCooldown());
			// A synchronous listener can retire all or part of the cast during payment.
			for (BlazeArc survivor : pending) survivor.detach();
			pending.clear();
			return !branch.isRemoved();
		} finally {
			remove();
		}
	}

	final void discard(BlazeArc branch) {
		if (pending.remove(branch) && pending.isEmpty() && ready()) remove();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		for (BlazeArc branch : List.copyOf(pending)) branch.remove();
		pending.clear();
	}

	@Override
	public boolean consumesSustainedStamina() {
		return false;
	}

	@Override
	public boolean isCollidable() {
		return false;
	}
}
