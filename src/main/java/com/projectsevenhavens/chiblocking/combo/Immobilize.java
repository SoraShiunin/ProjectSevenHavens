package com.projectsevenhavens.chiblocking.combo;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import org.bukkit.Location;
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

	public Immobilize(final Player player) {
		this(player, findContact(player));
	}

	public Immobilize(final Player player, Entity target) {
		super(player);

		this.cooldown = getConfig().getLong("Abilities.Chi.Immobilize.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.Immobilize.ParalyzeDuration");
		this.target = target;
		if (bPlayer == null || !this.bPlayer.canBendIgnoreBinds(this) || !canReachMeleeTarget(target, getRange()) || !canRestrain()) return;
		start();
		if (!isStarted() || isRemoved()) return;
		Runnable releaseChi = target instanceof Player victim
				? ChiPassive.blockChiFor(victim, Math.clamp(duration / 50, 1, 600) * 50) : () -> {};
		hold = FootRestraint.apply((LivingEntity) target, releaseChi);
		if (hold == null) {
			releaseChi.run();
			remove();
			return;
		}
		bPlayer.addCooldown(this);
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

	@Override
	public void progress() {
		if (hold == null || !player.isOnline() || player.isDead() || !canAffectTarget(target) || !canRestrain()
				|| target.getLocation().distanceSquared(player.getLocation()) > 128 * 128
				|| getRunningTicks() >= Math.clamp(duration / 50, 1, 600) || !hold.progress()) remove();
	}

	@Override
	public void remove() {
		if (hold != null) hold.close();
		super.remove();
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
