package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
		var gate1157 = BloodGate.BlazeCast_open_gate1.observe(bPlayer == null);
		if (gate1157.probe == 2) gate1157 = gate1157.observe(Double.isFinite(step));
		if (gate1157.probe == 3) gate1157 = gate1157.observe(step <= 0);
		if (gate1157.probe == 4) gate1157 = gate1157.observe(hasAbility(player, getClass()));
		if (gate1157.accept()) return;
		// The parent isn't in CoreAbility's registry during hooks and the start event.
		Admission admission = new Admission(player.getUniqueId(), cooldownKey);
		if (!STARTING.add(admission)) return;
		boolean admitted = false;
		try {
			var gate1158 = BloodGate.BlazeCast_open_gate2.observe(bPlayer.canBend(this));
			if (gate1158.probe == 2) gate1158 = gate1158.observe(bPlayer.isOnCooldown(cooldownKey));
			if (gate1158.accept()) return;
			Vector aim = GeneralMethods.getBendingEye(player).getDirection().setY(0);
			if (aim.lengthSquared() < .000001) return;
			aim.normalize();
			start(false);
			var gate1159 = BloodGate.BlazeCast_open_gate3.observe(isStarted());
			if (gate1159.probe == 2) gate1159 = gate1159.observe(isRemoved());
			if (gate1159.accept()) return;

			// Ground, fire and build permission at each cell are resolved when the step is due.
			double[] directions = new double[180];
			int branches = BloodRules.fire_blaze_fan(first, limit, step, directions);
			for (int index = 0; index < branches && !isRemoved(); index++) {
				double degrees = directions[index];
				Vector direction = aim.clone().rotateAroundY(-Math.toRadians(degrees));
				BlazeArc branch = new BlazeArc(player, origin, direction, getRange(), this);
				var gate1160 = BloodGate.BlazeCast_open_gate4.observe(branch.isStarted());
				if (gate1160.probe == 2) gate1160 = gate1160.observe(branch.isRemoved());
				if (gate1160.accept()) continue;
				if (isRemoved()) branch.remove();
				else pending.add(branch);
			}
			if (pending.isEmpty()) return;
			ChatUtil.castStarted(this);
			admitted = true;
		} finally {
			opening = false;
			STARTING.remove(admission);
			var effectGate201 = BloodGate.BlazeCast_open_effect1.observe(isStarted());
			if (effectGate201.probe == 2) effectGate201 = effectGate201.observe(admitted);
			if (effectGate201.probe == 3) effectGate201 = effectGate201.observe(pending.isEmpty());
			if (effectGate201.accept()) remove();
		}
	}

	final boolean ready() {
		var policy = BloodGate.BlazeCast_ready;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> opening;
		        case 2 -> paying;
		        case 3 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	final boolean commit(BlazeArc branch) {
		var gate1161 = BloodGate.BlazeCast_commit_gate1.observe(ready());
		if (gate1161.probe == 2) gate1161 = gate1161.observe(pending.contains(branch));
		if (gate1161.accept()) return false;
		paying = true;
		try {
			var gate1162 = BloodGate.BlazeCast_commit_gate2.observe(BendingPlayer.getBendingPlayer(player) != bPlayer);
			if (gate1162.probe == 2) gate1162 = gate1162.observe(bPlayer.isOnCooldown(cooldownKey));
			if (gate1162.probe == 3) gate1162 = gate1162.observe(Stamina.spend(this, false));
			if (gate1162.accept()) return false;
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
		var effectGate202 = BloodGate.BlazeCast_discard_effect1.observe(pending.remove(branch));
		if (effectGate202.probe == 2) effectGate202 = effectGate202.observe(pending.isEmpty());
		if (effectGate202.probe == 3) effectGate202 = effectGate202.observe(ready());
		if (effectGate202.accept()) remove();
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
		return com.projectsevenhavens.util.BloodCatalog.BlazeCast.consumesSustainedStamina;
	}

	@Override
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.BlazeCast.isCollidable;
	}
}
