package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;

public class WarriorStance extends ChiAbility implements StanceAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute("Strength")
	private int strength;
	@Attribute("Resistance")
	private int resistance;
	private double outgoingDamage, incomingDamage;
	private boolean usePotionEffects;
	private boolean referenceBuffs, damageMultipliers;
	private org.bukkit.World castWorld;
	private final StanceEffects effects = new StanceEffects();
	private boolean ending;
	private boolean selected;

	public WarriorStance(final Player player) {
		super(player);
		final StanceAbility stance = this.bPlayer == null ? null : this.bPlayer.getStance();
		if (stance instanceof WarriorStance active) {
			active.remove();
			return;
		}
		var gate522 = BloodGate.WarriorStance_WarriorStance_gate1.observe(bPlayer == null);
		if (gate522.probe == 2) gate522 = gate522.observe(this.bPlayer.canBend(this));
		if (gate522.accept()) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.WarriorStance.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.WarriorStance.Duration");
		int power = getConfig().getInt("Abilities.Chi.WarriorStance.Strength");
		int armor = getConfig().getInt("Abilities.Chi.WarriorStance.Resistance");

		this.outgoingDamage = safeMultiplier(getConfig().getDouble("Abilities.Chi.WarriorStance.OutgoingDamageMultiplier", BloodTuning.Read_Chi_WarriorStance_OutgoingDamageMultiplier), 1.5);
		this.incomingDamage = safeMultiplier(getConfig().getDouble("Abilities.Chi.WarriorStance.IncomingDamageMultiplier", BloodTuning.Read_Chi_WarriorStance_IncomingDamageMultiplier), 1.2);
		this.usePotionEffects = getConfig().getBoolean("Abilities.Chi.WarriorStance.UsePotionEffects");
		this.referenceBuffs = !usePotionEffects && getConfig().getBoolean("Abilities.Chi.WarriorStance.ReferenceBuffsEnabled", BloodTuning.Read_Chi_WarriorStance_ReferenceBuffsEnabled);
		var decision334 = BloodGate.WarriorStance_WarriorStance_decision1.observe(usePotionEffects);
		if (decision334.probe == 2) decision334 = decision334.observe(getConfig().getBoolean("Abilities.Chi.WarriorStance.DamageMultipliersEnabled", BloodTuning.Read_Chi_WarriorStance_DamageMultipliersEnabled));
		boolean scale = decision334.accept();
		int[] profile = new int[2];
		damageMultipliers = BloodRules.fists_warrior(usePotionEffects, referenceBuffs, scale, power, armor,
				referenceBuffs ? getConfig().getInt("Abilities.Chi.WarriorStance.StrengthLevel", BloodTuning.Read_Chi_WarriorStance_StrengthLevel) : 0,
				referenceBuffs ? getConfig().getInt("Abilities.Chi.WarriorStance.ResistanceLevel", BloodTuning.Read_Chi_WarriorStance_ResistanceLevel) : 0, profile);
		strength = profile[0];
		resistance = profile[1];
		this.castWorld = player.getWorld();
		this.start(false);
		var decision335 = BloodGate.WarriorStance_WarriorStance_decision2.observe(isStarted());
		if (decision335.probe == 2) decision335 = decision335.observe(isRemoved());
		boolean startedHere = decision335.accept();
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
		if (!canMaintainStance()) {
			this.remove();
			return;
		}

		long actions = BloodRules.stance_effects(false, referenceBuffs, usePotionEffects);
		while (actions != 0 && !ending && !isRemoved()) {
			switch ((int) (actions & 15)) {
				case BloodRules.STANCE_OP_STRENGTH, BloodRules.STANCE_OP_RESIST -> {
					boolean first = (actions & 15) == BloodRules.STANCE_OP_STRENGTH;
					int level = BloodRules.stance_level(false, true, first ? strength : resistance);
					if (level >= 0) effects.maintain(player, first ? PotionEffectType.STRENGTH : PotionEffectType.RESISTANCE, level);
				}
				case BloodRules.STANCE_OP_ARMOR -> maintainLegacy(PotionEffectType.RESISTANCE, resistance, true);
				case BloodRules.STANCE_OP_POWER -> maintainLegacy(PotionEffectType.STRENGTH, strength, false);
			}
			actions >>>= 4;
		}
	}

	private void maintainLegacy(PotionEffectType type, int desired, boolean negative) {
		PotionEffect current = player.getPotionEffect(type);
		if (BloodRules.fists_buff(negative, current != null, current == null ? 0 : current.getAmplifier(),
				desired, current == null ? 0 : current.getDuration()))
			player.addPotionEffect(new PotionEffect(type, 10, desired, true, false), true);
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
				case BloodRules.JABCAST_OP_SELECTED -> { var liveBranch128 = BloodGate.WarriorStance_finishStance_branch1.observe(selected);
				if (liveBranch128.probe == 2) liveBranch128 = liveBranch128.observe(bPlayer == null);
				if (liveBranch128.accept()) return; }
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
		return "WarriorStance";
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
		return com.projectsevenhavens.util.BloodCatalog.WarriorStance.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WarriorStance.isHarmlessAbility;
	}

	@Override
	public String getStanceName() {
		return this.getName();
	}

	// Damage can arrive before the next ability tick after losing access or leaving the world.
	public double damageMultiplier(boolean outgoing) {
		return BloodRules.stance_combat(damageMultipliers, damageMultipliers && canMaintainStance(),
				false, outgoing, outgoingDamage, incomingDamage);
	}

	private boolean canMaintainStance() {
		var decision336 = BloodGate.WarriorStance_canMaintainStance_decision1.observe(ending);
		if (decision336.probe == 2) decision336 = decision336.observe(isStarted());
		boolean started = decision336.accept();
		var decision337 = BloodGate.WarriorStance_canMaintainStance_decision2.observe(started);
		if (decision337.probe == 2) decision337 = decision337.observe(isRemoved());
		boolean removed = decision337.accept();
		var decision338 = BloodGate.WarriorStance_canMaintainStance_decision3.observe(started);
		if (decision338.probe == 2) decision338 = decision338.observe(removed);
		if (decision338.probe == 3) decision338 = decision338.observe(player != null);
		if (decision338.probe == 4) decision338 = decision338.observe(bPlayer != null);
		if (decision338.probe == 5) decision338 = decision338.observe(bPlayer.getStance() == this);
		boolean owner = decision338.accept();
		var decision339 = BloodGate.WarriorStance_canMaintainStance_decision4.observe(owner);
		if (decision339.probe == 2) decision339 = decision339.observe(player.isOnline());
		boolean online = decision339.accept();
		var decision340 = BloodGate.WarriorStance_canMaintainStance_decision5.observe(online);
		if (decision340.probe == 2) decision340 = decision340.observe(player.isDead());
		boolean dead = decision340.accept();
		var decision341 = BloodGate.WarriorStance_canMaintainStance_decision6.observe(online);
		if (decision341.probe == 2) decision341 = decision341.observe(dead);
		if (decision341.probe == 3) decision341 = decision341.observe(player.getWorld() == castWorld);
		boolean sameWorld = decision341.accept();
		return BloodRules.stance_live(ending, started, removed, owner, online, dead, sameWorld,
				sameWorld ? getRunningTicks() : 0, duration, false)
				&& bPlayer.hasElement(Element.CHI) && bPlayer.canBendIgnoreBinds(this);
	}

	private static double safeMultiplier(double configured, double fallback) {
		return BloodRules.stance_multiplier(configured, fallback);
	}

	public int getStrength() {
		return this.strength;
	}

	public void setStrength(final int strength) {
		this.strength = strength;
	}

	public int getResistance() {
		return this.resistance;
	}

	public void setResistance(final int resistance) {
		this.resistance = resistance;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

}
