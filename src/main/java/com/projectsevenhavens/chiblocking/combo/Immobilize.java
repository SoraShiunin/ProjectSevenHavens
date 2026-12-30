package com.projectsevenhavens.chiblocking.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.chiblocking.RapidPunch;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.ComboAbility;

import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;

public class Immobilize extends ChiAbility implements ComboAbility {

	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Entity target;
	private FootRestraint hold;
	private World castWorld;
	private Entity heldTarget;
	private Runnable releaseChi;
	private long holdTicks;
	private boolean holdReleased;
	private boolean closing;

	public Immobilize(final Player player) {
		this(player, findContact(player));
	}

	public Immobilize(final Player player, Entity target) {
		this(player, target, false);
	}

	private Immobilize(Player player, Entity target, boolean aimOnly) {
		super(player);

		var gate524 = BloodGate.Immobilize_Immobilize_gate1.observe(bPlayer == null);
		if (gate524.probe == 2) gate524 = gate524.observe(hasAbility(player, RapidPunch.class));
		if (gate524.accept()) return;
		if (aimOnly) {
			this.target = ChiContact.aimed(player, getRange(), this::canAffectTarget);
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.Immobilize.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.Immobilize.ParalyzeDuration");
		this.target = target;
		var gate525 = BloodGate.Immobilize_Immobilize_gate2.observe(hasAbility(player, Immobilize.class));
		if (gate525.probe == 2) gate525 = gate525.observe(this.bPlayer.canBendIgnoreBinds(this));
		if (gate525.probe == 3) gate525 = gate525.observe(canAffectTarget(target));
		if (gate525.probe == 4) gate525 = gate525.observe(ChiContact.reachable(player, target, getRange(), false));
		if (gate525.probe == 5) gate525 = gate525.observe(canRestrain());
		if (gate525.accept()) return;
		this.castWorld = player.getWorld();
		// A refused hold must not consume the combo's activation budget.
		start(false);
		long operations = BloodRules.stance_restrain(isStarted() && !isRemoved(), target instanceof Player);
		FootRestraint acquired = null;
		boolean committed = false;
		long[] timer = new long[1];
		while (operations != 0) {
			int operation = (int) (operations & 15);
			boolean accepted = switch (operation) {
				case BloodRules.STANCE_OP_IDENTITY -> this.target == target && bPlayer.canBendIgnoreBinds(this);
				case BloodRules.STANCE_OP_MAINTAIN -> canMaintain();
				case BloodRules.STANCE_OP_CONTACT -> ChiContact.reachable(player, target, getRange(), false);
				case BloodRules.STANCE_OP_UNIQUE -> getAbilities(player, Immobilize.class).stream().noneMatch(other -> other != this && other.hold != null);
				case BloodRules.STANCE_OP_AFFORD -> Stamina.canAffordActivation(player, this);
				case BloodRules.STANCE_OP_ACQUIRE -> {
					holdTicks = BloodRules.stance_hold_time(duration, timer);
					acquired = FootRestraint.apply((LivingEntity) target, this, this::releaseHeldChi);
					yield acquired != null;
				}
				case BloodRules.STANCE_OP_RETAIN -> canMaintain() && this.target == target;
				case BloodRules.STANCE_OP_LOCATE -> ChiContact.reachable(player, target, getRange(), false);
				case BloodRules.STANCE_OP_PAY -> Stamina.spend(this, false);
				case BloodRules.STANCE_OP_BIND -> {
					hold = acquired;
					heldTarget = target;
					committed = true;
					ChatUtil.castStarted(this);
					yield true;
				}
				case BloodRules.STANCE_OP_VERIFY -> canMaintain();
				case BloodRules.STANCE_OP_BLOCK -> {
					Runnable cleanup = ChiPassive.blockChiFor((Player) target, timer[0]);
					var gate526 = BloodGate.Immobilize_Immobilize_gate3.observe(holdReleased);
					if (gate526.probe == 2) gate526 = gate526.observe(isRemoved());
					if (gate526.probe == 3) gate526 = gate526.observe(hold != acquired);
					if (gate526.probe == 4) gate526 = gate526.observe(canMaintain());
					if (gate526.accept()) {
						cleanup.run();
						yield false;
					}
					releaseChi = cleanup;
					yield true;
				}
				default -> false;
			};
			if (!accepted) {
				// Exhaustion still fires its ordinary callback before removal.
				if (operation == BloodRules.STANCE_OP_AFFORD) Stamina.spend(this, false);
				var effectGate84 = BloodGate.Immobilize_Immobilize_effect1.observe(committed);
				if (effectGate84.probe == 2) effectGate84 = effectGate84.observe(acquired != null);
				if (effectGate84.accept()) acquired.close();
				remove();
				return;
			}
			operations >>>= 4;
		}
	}

	private double getRange() {
		return meleeRange(getConfig().getDouble("Abilities.Chi.Immobilize.Range", BloodTuning.Read_Chi_Immobilize_Range));
	}

	public static Entity findContact(Player player) {
		return player == null ? null : new Immobilize(player, null, true).target;
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && !target.hasMetadata("BendingMovementImmunity")
				&& (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public String getName() {
		return "Immobilize";
	}

	private boolean canMaintain() {
		final Entity victim = target;
		var decision342 = BloodGate.Immobilize_canMaintain_decision1.observe(closing);
		if (decision342.probe == 2) decision342 = decision342.observe(isRemoved());
		if (decision342.probe == 3) decision342 = decision342.observe(holdReleased);
		if (decision342.probe == 4) decision342 = decision342.observe(player.isOnline());
		if (decision342.probe == 5) decision342 = decision342.observe(player.isDead());
		if (decision342.probe == 6) decision342 = decision342.observe(player.getWorld() == castWorld);
		if (decision342.probe == 7) decision342 = decision342.observe(heldTarget == null);
		if (decision342.probe == 8) decision342 = decision342.observe(victim == heldTarget);
		if (decision342.probe == 9) decision342 = decision342.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision342.probe == 10) decision342 = decision342.observe(canAffectTarget(victim));
		if (decision342.probe == 11) decision342 = decision342.observe(target == victim);
		if (decision342.probe == 12) decision342 = decision342.observe(canRestrain());
		if (decision342.probe == 13) decision342 = decision342.observe(victim.getWorld() == castWorld);
		if (decision342.probe == 14) decision342 = decision342.observe(player.getWorld() == castWorld);
		if (decision342.probe == 15) decision342 = decision342.observe(BloodRules.martial_hold_valid(victim.getLocation().distanceSquared(player.getLocation()), closing, isRemoved(), holdReleased));
		return decision342.accept();
	}

	@Override
	public void progress() {
		var liveBranch115 = BloodGate.Immobilize_progress_branch1.observe(hold == null);
		if (liveBranch115.probe == 2) liveBranch115 = liveBranch115.observe(canMaintain());
		if (liveBranch115.probe == 3) liveBranch115 = liveBranch115.observe(BloodRules.martial_hold_phase(hold != null, false, getRunningTicks(), 0, holdTicks) == 0);
		if (liveBranch115.probe == 4) liveBranch115 = liveBranch115.observe(hold.progress());
		if (liveBranch115.accept()) remove();
	}

	private void releaseHeldChi() {
		holdReleased = true;
		final Runnable cleanup = this.releaseChi;
		this.releaseChi = null;
		if (cleanup != null) cleanup.run();
	}

	@Override
	public void remove() {
		var gate527 = BloodGate.Immobilize_remove_gate1.observe(closing);
		if (gate527.probe == 2) gate527 = gate527.observe(isRemoved());
		if (gate527.accept()) return;
		closing = true;
		final FootRestraint released = hold;
		hold = null;
		heldTarget = null;
		try {
			if (released != null) released.close();
		} finally {
			try {
				if (released != null) bPlayer.addCooldown(this);
			} finally {
				super.remove();
			}
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Immobilize.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Immobilize.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.target != null ? this.target.getLocation() : null;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new Immobilize(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Chi.Immobilize.Combination"));
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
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
