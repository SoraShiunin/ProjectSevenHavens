package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;

public class AcrobatStance extends ChiAbility implements StanceAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.SPEED)
	private int speed;
	@Attribute("Jump")
	private int jump;
	@Attribute("ChiBlockBoost")
	private double chiBlockBoost;
	@Attribute("ParalyzeDodgeBoost")
	private double paralyzeDodgeBoost;
	private final StanceEffects effects = new StanceEffects();

	public AcrobatStance(final Player player) {
		super(player);
		final StanceAbility stance = this.bPlayer == null ? null : this.bPlayer.getStance();
		if (stance instanceof AcrobatStance active) {
			active.remove();
			return;
		}
		if (bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.AcrobatStance.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.AcrobatStance.Duration");
		int levelOffset = getConfig().getBoolean("Abilities.Chi.AcrobatStance.LegacyPotionLevels", false) ? 1 : 0;
		this.speed = getConfig().getInt("Abilities.Chi.AcrobatStance.Speed") - levelOffset;
		this.jump = getConfig().getInt("Abilities.Chi.AcrobatStance.Jump") - levelOffset;
		this.chiBlockBoost = getConfig().getDouble("Abilities.Chi.AcrobatStance.ChiBlockBoost");
		this.paralyzeDodgeBoost = getConfig().getDouble("Abilities.Chi.AcrobatStance.ParalyzeChanceDecrease");

		this.start();
		if (!isStarted() || isRemoved()) return;
		if (stance instanceof CoreAbility previous) previous.remove();
		this.bPlayer.setStance(this);
		player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 0.5F, 2F);
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBinds(this) || !this.bPlayer.hasElement(Element.CHI)) {
			this.remove();
			return;
		} else if (this.duration != 0 && System.currentTimeMillis() > this.getStartTime() + this.duration) {
			this.remove();
			return;
		}

		effects.maintain(player, PotionEffectType.SPEED, Math.clamp(speed, 0, 10));
		effects.maintain(player, PotionEffectType.JUMP_BOOST, Math.clamp(jump, 0, 10));
	}

	@Override
	public void remove() {
		if (player != null) effects.clear(player);
		super.remove();
		if (bPlayer == null || bPlayer.getStance() != this) return;
		this.bPlayer.addCooldown(this);
		this.bPlayer.setStance(null);
		this.player.playSound(this.player.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.5F, 2F);


	}

	@Override
	public String getName() {
		return "AcrobatStance";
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
		return true;
	}

	@Override
	public String getStanceName() {
		return this.getName();
	}

	/**
	 * Gets the speed boost of the stance
	 * @return the speed
	 */
	public int getSpeed() {
		return this.speed;
	}

	/**
	 * Sets the speed boost of the stance
	 * @param speed the speed to set
	 */
	public void setSpeed(final int speed) {
		this.speed = speed;
	}

	/**
	 * Gets the jump boost of the stance
	 * @return the jump
	 */
	public int getJump() {
		return this.jump;
	}

	/**
	 * Sets the jump boost of the stance
	 * @param jump the jump to set
	 */
	public void setJump(final int jump) {
		this.jump = jump;
	}

	/**
	 * Gets the duration of the stance
	 * @return the duration
	 */
	public long getDuration() {
		return this.duration;
	}

	/**
	 * Sets the duration of the stance
	 * @param duration the duration to set
	 */
	public void setDuration(final long duration) {
		this.duration = duration;
	}

	/**
	 * Gets the chi block boost of the stance
	 * @return the chiBlockBoost
	 */
	public double getChiBlockBoost() {
		return this.chiBlockBoost;
	}

	/**
	 * Sets the chi block boost of the stance
	 * @param chiBlockBoost the chiBlockBoost to set
	 */
	public void setChiBlockBoost(final double chiBlockBoost) {
		this.chiBlockBoost = chiBlockBoost;
	}

	/**
	 * Gets the paralyze dodge boost of the stance
	 * @return the paralyzeDodgeBoost
	 */
	public double getParalyzeDodgeBoost() {
		return this.paralyzeDodgeBoost;
	}

	/**
	 * Sets the paralyze dodge boost of the stance
	 * @param paralyzeDodgeBoost the paralyzeDodgeBoost to set
	 */
	public void setParalyzeDodgeBoost(final double paralyzeDodgeBoost) {
		this.paralyzeDodgeBoost = paralyzeDodgeBoost;
	}
}
