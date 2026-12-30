package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.DamageHandler;

public class RapidPunch extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("Hits")
	private int punches;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private int numPunches;
	private long intervalTicks;
	private long nextStrike;
	private final long[] schedule = new long[1];
	private final int[] accepted = new int[2];
	private final double[] cue = new double[1];
	private double range;
	private double chiChance;
	private long chiDuration;
	private Entity target;
	private LivingEntity contact;
	private World castWorld;
	private boolean resolving;
	private final long[] gates = new long[4];
	private static final int IDENTITY = 0, CHI = 1, FEEDBACK = 2, MAINTENANCE = 3;

	public RapidPunch(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		for (long plan = BloodRules.pummel_open(true, bPlayer != null, gates); plan != 0; plan >>>= 4) {
			boolean proceed = switch ((int) (plan & 15)) {
				case BloodRules.PUMMEL_OP_ACCESS -> bPlayer.canBend(this);
				case BloodRules.PUMMEL_OP_RAPID_FREE -> !hasAbility(sourceplayer, RapidPunch.class);
				case BloodRules.PUMMEL_OP_CONFIGURE -> configureContact();
				case BloodRules.PUMMEL_OP_ELIGIBLE -> canAffectTarget(targetentity);
				case BloodRules.PUMMEL_OP_REACH -> ChiContact.reachable(player, targetentity, meleeRange(range), false);
				case BloodRules.PUMMEL_OP_RESERVE -> {
					target = targetentity;
					contact = (LivingEntity) targetentity;
					castWorld = player.getWorld();
					yield true;
				}
				case BloodRules.PUMMEL_OP_START -> { start(); yield true; }
				case BloodRules.PUMMEL_OP_RECOVER -> {
					var effectGate79 = BloodGate.RapidPunch_RapidPunch_effect1.observe(isStarted());
					if (effectGate79.probe == 2) effectGate79 = effectGate79.observe(isRemoved());
					if (effectGate79.accept()) bPlayer.addCooldown(this);
					yield true;
				}
				default -> false;
			};
			if (!proceed) return;
		}
	}

	private boolean configureContact() {
		this.damage = getConfig().getDouble("Abilities.Chi.RapidPunch.Damage");
		this.punches = getConfig().getInt("Abilities.Chi.RapidPunch.Punches");
		this.cooldown = getConfig().getLong("Abilities.Chi.RapidPunch.Cooldown");
		long interval = getConfig().getLong("Abilities.Chi.RapidPunch.Interval");
		double[] reach = {getConfig().getDouble("Abilities.Chi.RapidPunch.Range", BloodTuning.Read_Chi_RapidPunch_Range)};
		this.intervalTicks = BloodRules.knife_barrage_open(damage, reach[0], interval, reach);
		this.range = reach[0];
		this.chiChance = getConfig().getDouble("Abilities.Chi.RapidPunch.ChiChance", BloodTuning.Read_Chi_RapidPunch_ChiChance);
		this.chiDuration = getConfig().getLong("Abilities.Chi.RapidPunch.ChiDuration", BloodTuning.Read_Chi_RapidPunch_ChiDuration);
		return intervalTicks != 0;
	}

	@Override
	public void progress() {
		var gate499 = BloodGate.RapidPunch_progress_gate1.observe(resolving);
		if (gate499.probe == 2) gate499 = gate499.observe(isRemoved());
		if (gate499.probe == 3) gate499 = gate499.observe(isStarted());
		if (gate499.accept()) return;
		resolving = true;
		try {
			if (!checkContact(gates[MAINTENANCE])) {
				if (!isRemoved()) remove();
				return;
			}
			long plan = BloodRules.ninja_barrage(punches, numPunches, getRunningTicks(), nextStrike, intervalTicks, schedule);
			Location impact = null;
			while (plan != 0) {
				int gate = (int) (plan & 15);
				plan >>>= 4;
				switch (gate) {
					case BloodRules.NINJA_OP_REACH -> {
						if (!ChiContact.reachable(player, contact, meleeRange(range), true)) {
							if (!isRemoved()) remove();
							return;
						}
					}
					case BloodRules.NINJA_OP_SWING -> {
						nextStrike = schedule[0];
						player.swingMainHand();
					}
					case BloodRules.NINJA_OP_OWNS -> {
						if (!ownsContact()) {
							if (!isRemoved()) remove();
							return;
						}
					}
					case BloodRules.NINJA_OP_HIT -> {
						impact = impactPoint();
						if (!DamageHandler.rapidDamage(contact, damage, this)) {
							if (!isRemoved()) remove();
							return;
						}
						plan = BloodRules.ninja_accepted(punches, numPunches, contact instanceof Player, accepted, cue);
						numPunches = accepted[0];
					}
					case BloodRules.NINJA_OP_FEEDBACK -> {
						if (checkContact(gates[FEEDBACK])) {
							castWorld.spawnParticle(Particle.CRIT, impact, 5, .055, .065, .055, .075);
							castWorld.playSound(impact, Sound.ENTITY_PLAYER_ATTACK_WEAK, SoundCategory.PLAYERS, .58f, (float) cue[0]);
							ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE,
									numPunches + "/" + accepted[1] + " hits"), player);
						}
					}
					case BloodRules.NINJA_OP_ROLL -> checkContact(gates[CHI]);
					case BloodRules.NINJA_OP_LIMIT -> {
						if (BloodRules.ninja_finish(numPunches, accepted[1], isRemoved())) remove();
					}
					case BloodRules.NINJA_OP_REMOVE -> { if (!isRemoved()) remove(); }
					default -> { return; }
				}
			}
		} finally {
			resolving = false;
		}
	}

	/** Alternate the points of contact on the target's near side, including low and moving targets. */
	private Location impactPoint() {
		var bounds = contact.getBoundingBox();
		var point = bounds.getCenter();
		var eye = player.getEyeLocation();
		double[] hit = new double[3];
		BloodRules.chi_impact(point.getX(), point.getY(), point.getZ(), eye.getX(), eye.getZ(),
				bounds.getWidthX(), bounds.getWidthZ(), bounds.getHeight(), numPunches, hit);
		return new Location(castWorld, hit[0], hit[1], hit[2]);
	}

	private boolean ownsContact() {
		return checkContact(gates[IDENTITY]);
	}

	private boolean checkContact(long plan) {
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			boolean pass = switch ((int) (plan & 15)) {
				case BloodRules.PUMMEL_OP_PRESENT -> !isRemoved();
				case BloodRules.PUMMEL_OP_ONLINE -> player.isOnline();
				case BloodRules.PUMMEL_OP_ACTOR -> player.isOnline() && !player.isDead();
				case BloodRules.PUMMEL_OP_WORLD -> player.getWorld() == castWorld;
				case BloodRules.PUMMEL_OP_LOCKED -> target == contact;
				case BloodRules.PUMMEL_OP_ELIGIBLE -> canAffectTarget(contact);
				case BloodRules.PUMMEL_OP_VICTIM -> contact.getWorld() == castWorld;
				case BloodRules.PUMMEL_OP_POWER -> BloodRules.ninja_ready(damage);
				case BloodRules.PUMMEL_OP_MAINTAIN -> bPlayer.canBendIgnoreBindsCooldowns(this);
				case BloodRules.PUMMEL_OP_ROLL -> ChiPassive.willAbilityChiBlock(player, (Player) contact, chiChance, meleeRange(range));
				case BloodRules.PUMMEL_OP_BLOCK -> { ChiPassive.blockChi((Player) contact, chiDuration); yield true; }
				default -> false;
			};
			if (!pass) return false;
		}
		return true;
	}

	@Override
	public String getName() {
		return "RapidPunch";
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
		return com.projectsevenhavens.util.BloodCatalog.RapidPunch.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.RapidPunch.isHarmlessAbility;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public int getPunches() {
		return this.punches;
	}

	public void setPunches(final int punches) {
		this.punches = punches;
	}

	public int getNumPunches() {
		return this.numPunches;
	}

	public void setNumPunches(final int numPunches) {
		this.numPunches = numPunches;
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
