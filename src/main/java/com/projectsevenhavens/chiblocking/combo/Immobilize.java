package com.projectsevenhavens.chiblocking.combo;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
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
		super(player);

		this.cooldown = getConfig().getLong("Abilities.Chi.Immobilize.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.Immobilize.ParalyzeDuration");
		this.target = target;
		if (bPlayer == null || hasAbility(player, Immobilize.class) || !this.bPlayer.canBendIgnoreBinds(this)
				|| !canReachMeleeTarget(target, getRange()) || !canRestrain()) return;
		this.castWorld = player.getWorld();
		start();
		if (!isStarted() || isRemoved()) return;
		if (this.target != target || !canMaintain() || !canReachMeleeTarget(target, getRange())
				|| getAbilities(player, Immobilize.class).stream().anyMatch(other -> other != this && other.hold != null)) {
			remove();
			return;
		}

		holdTicks = Math.clamp(duration / 50, 1, 600);
		final FootRestraint acquired = FootRestraint.apply((LivingEntity) target, this::releaseHeldChi);
		if (acquired == null || !canMaintain() || this.target != target) {
			if (acquired != null) acquired.close();
			remove();
			return;
		}
		this.hold = acquired;
		this.heldTarget = target;

		if (target instanceof Player victim) {
			final Runnable cleanup = ChiPassive.blockChiFor(victim, holdTicks * 50);
			if (holdReleased || isRemoved() || this.hold != acquired || !canMaintain()) {
				cleanup.run();
				remove();
				return;
			}
			this.releaseChi = cleanup;
		}
	}

	private static double getRange() {
		return Math.clamp(getConfig().getDouble("Abilities.Chi.Immobilize.Range", 5), 0, 8);
	}

	public static Entity findContact(Player player) {
		double range = getRange();
		if (player == null || !(range > 0)) return null;
		Location eye = player.getEyeLocation();
		var ray = eye.getWorld().rayTrace(eye, eye.getDirection(), range, org.bukkit.FluidCollisionMode.NEVER, true,
				.25, entity -> entity instanceof LivingEntity && entity != player);
		return ray == null ? null : ray.getHitEntity();
	}

	private boolean canRestrain() {
		return !target.isInsideVehicle() && (!(target instanceof Player victim) || ChiPassive.canReceiveChiBlock(victim));
	}

	@Override
	public String getName() {
		return "Immobilize";
	}

	private boolean canMaintain() {
		final Entity victim = target;
		return !closing && !isRemoved() && !holdReleased && player.isOnline() && !player.isDead()
				&& player.getWorld() == castWorld && (heldTarget == null || victim == heldTarget)
				&& bPlayer.canBendIgnoreBindsCooldowns(this) && canAffectTarget(victim) && target == victim
				&& canRestrain() && victim.getWorld() == castWorld && player.getWorld() == castWorld
				&& victim.getLocation().distanceSquared(player.getLocation()) <= 128 * 128
				&& !closing && !isRemoved() && !holdReleased;
	}

	@Override
	public void progress() {
		if (hold == null || !canMaintain() || getRunningTicks() >= holdTicks || !hold.progress()) remove();
	}

	private void releaseHeldChi() {
		holdReleased = true;
		final Runnable cleanup = this.releaseChi;
		this.releaseChi = null;
		if (cleanup != null) cleanup.run();
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
