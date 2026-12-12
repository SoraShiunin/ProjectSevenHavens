package com.projectsevenhavens.chiblocking;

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
		if (bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.WarriorStance.Cooldown");
		this.duration = getConfig().getLong("Abilities.Chi.WarriorStance.Duration");
		this.strength = getConfig().getInt("Abilities.Chi.WarriorStance.Strength") - 1;
		this.resistance = getConfig().getInt("Abilities.Chi.WarriorStance.Resistance"); //intended to be negative

		this.outgoingDamage = safeMultiplier(getConfig().getDouble("Abilities.Chi.WarriorStance.OutgoingDamageMultiplier", 1.5), 1.5);
		this.incomingDamage = safeMultiplier(getConfig().getDouble("Abilities.Chi.WarriorStance.IncomingDamageMultiplier", 1.2), 1.2);
		this.usePotionEffects = getConfig().getBoolean("Abilities.Chi.WarriorStance.UsePotionEffects");
		this.referenceBuffs = !usePotionEffects && getConfig().getBoolean("Abilities.Chi.WarriorStance.ReferenceBuffsEnabled", false);
		this.damageMultipliers = !usePotionEffects && getConfig().getBoolean("Abilities.Chi.WarriorStance.DamageMultipliersEnabled", true);
		if (referenceBuffs) {
			this.strength = getConfig().getInt("Abilities.Chi.WarriorStance.StrengthLevel", 1) - 1;
			this.resistance = getConfig().getInt("Abilities.Chi.WarriorStance.ResistanceLevel", 1) - 1;
		}
		this.castWorld = player.getWorld();
		this.start(false);
		if (!isStarted() || isRemoved()) return;
		if (player.getWorld() != castWorld || !bPlayer.enterStance(stance, this)) { remove(); return; }
		selected = true;
		if (stance instanceof CoreAbility previous) previous.remove();
		if (!canMaintainStance()) { remove(); return; }
		player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 0.5F, 2F);
	}

	@Override
	public void progress() {
		if (!canMaintainStance()) {
			this.remove();
			return;
		}

		if (referenceBuffs) {
			if (strength >= 0) effects.maintain(player, PotionEffectType.STRENGTH, Math.min(15, strength));
			if (resistance >= 0) effects.maintain(player, PotionEffectType.RESISTANCE, Math.min(15, resistance));
			return;
		}
		if (!usePotionEffects) return;
		if (!this.player.hasPotionEffect(PotionEffectType.RESISTANCE) || this.player.getPotionEffect(PotionEffectType.RESISTANCE).getAmplifier() > this.resistance || (this.player.getPotionEffect(PotionEffectType.RESISTANCE).getAmplifier() == this.resistance && this.player.getPotionEffect(PotionEffectType.RESISTANCE).getDuration() == 1)) { //special case for negative resistance
			this.player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 10, this.resistance, true, false), true);
		}
		if (!this.player.hasPotionEffect(PotionEffectType.STRENGTH) || this.player.getPotionEffect(PotionEffectType.STRENGTH).getAmplifier() < this.strength || (this.player.getPotionEffect(PotionEffectType.STRENGTH).getAmplifier() == this.strength && this.player.getPotionEffect(PotionEffectType.STRENGTH).getDuration() == 1)) {
			this.player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 10, this.strength, true, false), true);
		}
	}

	@Override
	public void remove() {
		if (ending || isRemoved()) return;
		ending = true;
		try {
			if (player != null) effects.clear(player);
		} finally {
			super.remove();
			if (selected && bPlayer != null) {
				bPlayer.endStance(this);
				bPlayer.addCooldown(this);
				if (player.getWorld() == castWorld) {
					player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.5F, 2F);
				}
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

	// Damage can arrive before the next ability tick after losing access or leaving the world.
	public double damageMultiplier(boolean outgoing) {
		return !damageMultipliers || !canMaintainStance() ? 1 : outgoing ? outgoingDamage : incomingDamage;
	}

	private boolean canMaintainStance() {
		return !ending && isStarted() && !isRemoved() && player != null && bPlayer != null && bPlayer.getStance() == this
				&& player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& (duration == 0 || getRunningTicks() < CastTiming.ticksFromMillis(duration))
				&& bPlayer.hasElement(Element.CHI) && bPlayer.canBendIgnoreBinds(this);
	}

	private static double safeMultiplier(double configured, double fallback) {
		return Double.isFinite(configured) ? Math.max(0, configured) : fallback;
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
