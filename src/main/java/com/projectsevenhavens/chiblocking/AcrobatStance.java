package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.BendingPlayer;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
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
	private World castWorld;
	private boolean ending;
	private boolean selected;
	private boolean avatarActive;

	public AcrobatStance(final Player player) {
		super(player);
		final StanceAbility stance = this.bPlayer == null ? null : this.bPlayer.getStance();
		if (stance instanceof AcrobatStance active) {
			active.remove();
			return;
		}
		var gate435 = BloodGate.AcrobatStance_AcrobatStance_gate1.observe(bPlayer == null);
		if (gate435.probe == 2) gate435 = gate435.observe(this.bPlayer.canBend(this));
		if (gate435.accept()) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.AcrobatStance.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.AcrobatStance.Duration");
		boolean legacy = getConfig().getBoolean("Abilities.Chi.AcrobatStance.LegacyPotionLevels", BloodTuning.Read_Chi_AcrobatStance_LegacyPotionLevels);
		int[] levels = new int[2];
		BloodRules.fists_levels(getConfig().getInt("Abilities.Chi.AcrobatStance.Speed"),
				getConfig().getInt("Abilities.Chi.AcrobatStance.Jump"), legacy, levels);
		speed = levels[0];
		jump = levels[1];
		this.chiBlockBoost = getConfig().getDouble("Abilities.Chi.AcrobatStance.ChiBlockBoost");
		this.paralyzeDodgeBoost = getConfig().getDouble("Abilities.Chi.AcrobatStance.ParalyzeChanceDecrease");

		this.castWorld = this.player.getWorld();
		avatarActive = bPlayer.isAvatarState();
		this.start(false);
		var decision301 = BloodGate.AcrobatStance_AcrobatStance_decision1.observe(isStarted());
		if (decision301.probe == 2) decision301 = decision301.observe(isRemoved());
		boolean startedHere = decision301.accept();
		long actions = BloodRules.stance_entry(startedHere, startedHere && player.getWorld() == castWorld, stance instanceof CoreAbility);
		while (actions != 0) {
			switch ((int) (actions & 15)) {
				case BloodRules.STANCE_OP_ABORT -> { remove(); return; }
				case BloodRules.STANCE_OP_ENTER -> {
					if (!bPlayer.enterStance(stance, this)) { remove(); return; }
					selected = true;
				}
				case BloodRules.STANCE_OP_RELEASE -> ((CoreAbility) stance).remove();
				case BloodRules.STANCE_OP_CHECK -> { if (!canMaintainStance()) { remove(); return; } }
				case BloodRules.STANCE_OP_SOUND -> player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 0.5F, 2F);
			}
			actions >>>= 4;
		}
	}

	@Override
	public void progress() {
		var gate436 = BloodGate.AcrobatStance_progress_gate1.observe(ending);
		if (gate436.probe == 2) gate436 = gate436.observe(isRemoved());
		if (gate436.probe == 3) gate436 = gate436.observe(selected);
		if (gate436.probe == 4) gate436 = gate436.observe(avatarActive != bPlayer.isAvatarState());
		if (gate436.accept()) {
			// A stance can outlive Avatar State. Restore its original speed and duration on exit.
			avatarActive = bPlayer.isAvatarState();
			recalculateAttributes();
		}
		if (!this.canMaintainStance()) {
			this.remove();
			return;
		}

		long effectsPlan = BloodRules.stance_effects(true, false, false);
		while (effectsPlan != 0) {
			int action = (int) (effectsPlan & 15);
			boolean first = action == BloodRules.STANCE_OP_SPEED;
			int level = BloodRules.stance_level(true, first || !ending && !isRemoved(), first ? speed : jump);
			if (level >= 0) effects.maintain(player, first ? PotionEffectType.SPEED : PotionEffectType.JUMP_BOOST, level);
			effectsPlan >>>= 4;
		}
	}

	private boolean canMaintainStance() {
		var decision302 = BloodGate.AcrobatStance_canMaintainStance_decision1.observe(ending);
		if (decision302.probe == 2) decision302 = decision302.observe(isStarted());
		boolean started = decision302.accept();
		var decision303 = BloodGate.AcrobatStance_canMaintainStance_decision2.observe(started);
		if (decision303.probe == 2) decision303 = decision303.observe(isRemoved());
		boolean removed = decision303.accept();
		var decision304 = BloodGate.AcrobatStance_canMaintainStance_decision3.observe(started);
		if (decision304.probe == 2) decision304 = decision304.observe(removed);
		if (decision304.probe == 3) decision304 = decision304.observe(player != null);
		if (decision304.probe == 4) decision304 = decision304.observe(bPlayer != null);
		if (decision304.probe == 5) decision304 = decision304.observe(bPlayer.getStance() == this);
		boolean owner = decision304.accept();
		var decision305 = BloodGate.AcrobatStance_canMaintainStance_decision4.observe(owner);
		if (decision305.probe == 2) decision305 = decision305.observe(player.isOnline());
		boolean online = decision305.accept();
		var decision306 = BloodGate.AcrobatStance_canMaintainStance_decision5.observe(online);
		if (decision306.probe == 2) decision306 = decision306.observe(player.isDead());
		boolean dead = decision306.accept();
		var decision307 = BloodGate.AcrobatStance_canMaintainStance_decision6.observe(online);
		if (decision307.probe == 2) decision307 = decision307.observe(dead);
		if (decision307.probe == 3) decision307 = decision307.observe(player.getWorld() == castWorld);
		boolean sameWorld = decision307.accept();
		return BloodRules.stance_live(ending, started, removed, owner, online, dead, sameWorld,
				sameWorld ? getRunningTicks() : 0, duration, true)
				&& bPlayer.hasElement(Element.CHI) && bPlayer.canBendIgnoreBinds(this);
	}

	public static void worldChanged(final Player player) {
		final BendingPlayer owner = BendingPlayer.getBendingPlayer(player);
		if (owner != null && owner.getStance() instanceof AcrobatStance stance && stance.castWorld != player.getWorld()) {
			stance.remove();
		}
	}

	@Override
	public void remove() {
		long plan = BloodRules.jabcast_exit(ending, !ending && isRemoved(), player != null);
		if (plan == 0) return;
		ending = true;
		try {
			if ((plan & 15) == BloodRules.JABCAST_OP_CLEAR) effects.clear(player);
		} finally {
			super.remove();
			finishStance(plan >>> 4);
		}
	}

	private void finishStance(long plan) {
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.JABCAST_OP_SELECTED -> { var liveBranch112 = BloodGate.AcrobatStance_finishStance_branch1.observe(selected);
				if (liveBranch112.probe == 2) liveBranch112 = liveBranch112.observe(bPlayer == null);
				if (liveBranch112.accept()) return; }
				case BloodRules.JABCAST_OP_END -> bPlayer.endStance(this);
				case BloodRules.JABCAST_OP_RECOVER -> bPlayer.addCooldown(this);
				case BloodRules.JABCAST_OP_SOUND -> {
					if (player.getWorld() == castWorld)
						player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.5F, 2F);
				}
				default -> { return; }
			}
		}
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
		return com.projectsevenhavens.util.BloodCatalog.AcrobatStance.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AcrobatStance.isHarmlessAbility;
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

	/** Effective bonus for a combat contact, not just the configured attribute. */
	public double getActiveChiBlockBoost() {
		return BloodRules.stance_combat(true, canMaintainStance(), true, false, chiBlockBoost, 0);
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
