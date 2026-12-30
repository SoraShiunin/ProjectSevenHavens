package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;

public class QuickStrike extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("ChiBlockChance")
	private int blockChance;
	private Entity target;
	private Entity reservedTarget;
	private World castWorld;
	private boolean committed;
	private boolean resolving;
	private final long[] gates = new long[4];
	private static final int IDENTITY = 0, CHI = 1, TEAM_SAMPLE = 2;
	private boolean closing;
	private double range;
	private long chiDuration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;

	public QuickStrike(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		for (long plan = BloodRules.pummel_open(false, bPlayer != null, gates); plan != 0; plan >>>= 4) {
			boolean proceed = switch ((int) (plan & 15)) {
				case BloodRules.PUMMEL_OP_ACCESS -> bPlayer.canBend(this);
				case BloodRules.PUMMEL_OP_QUICK_FREE -> !hasAbility(player, QuickStrike.class);
				case BloodRules.PUMMEL_OP_RAPID_FREE -> !hasAbility(player, RapidPunch.class);
				case BloodRules.PUMMEL_OP_CONFIGURE -> configureContact();
				case BloodRules.PUMMEL_OP_ELIGIBLE -> canAffectTarget(targetentity);
				case BloodRules.PUMMEL_OP_REACH -> ChiContact.reachable(player, targetentity, meleeRange(range), false);
				case BloodRules.PUMMEL_OP_RESERVE -> {
					target = targetentity;
					reservedTarget = targetentity;
					castWorld = player.getWorld();
					yield true;
				}
				case BloodRules.PUMMEL_OP_START -> { start(); yield true; }
				case BloodRules.PUMMEL_OP_COMMIT -> { committed = isStarted() && !isRemoved(); yield true; }
				default -> false;
			};
			if (!proceed) return;
		}
	}

	private boolean configureContact() {
		this.damage = getConfig().getDouble("Abilities.Chi.QuickStrike.Damage");
		this.cooldown = getConfig().getLong("Abilities.Chi.QuickStrike.Cooldown");
		this.blockChance = getConfig().getInt("Abilities.Chi.QuickStrike.ChiBlockChance");
		this.range = configuredRange();
		this.chiDuration = getConfig().getLong("Abilities.Chi.QuickStrike.ChiDuration");
		return BloodRules.ninja_ready(damage);
	}

	private static double configuredRange() {
		return BloodRules.ninja_reach(getConfig().getDouble("Abilities.Chi.QuickStrike.Range", BloodTuning.Read_Chi_QuickStrike_Range));
	}

	/** Only an in-range hit on the exposed launch patch can replace a normal block punch. */
	public static boolean strikeRidge(Player actor, Block clicked) {
		if (actor == null || clicked == null) return false;
		long entry = BloodRules.pummel_ridge(actor.getWorld() == clicked.getWorld());
		if (entry == 0) return false;
		for (; entry != 0; entry >>>= 4) {
			boolean proceed = switch ((int) (entry & 15)) {
				case BloodRules.PUMMEL_OP_ALIVE -> actor.isOnline() && !actor.isDead();
				case BloodRules.PUMMEL_OP_LINK -> TeamLinks.partner(actor.getUniqueId()) != null;
				case BloodRules.PUMMEL_OP_QUICK_FREE -> !hasAbility(actor, QuickStrike.class);
				case BloodRules.PUMMEL_OP_RAPID_FREE -> !hasAbility(actor, RapidPunch.class);
				default -> false;
			};
			if (!proceed) return false;
		}
		BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
		if (profile == null || profile.getPlayer() != actor || !(profile.getBoundAbility() instanceof QuickStrike strike)) return false;
		long plan = BloodRules.ninja_ridge(strike.isEnabled());
		if (plan == 0) return false;
		double reach = 0;
		for (; plan != 0; plan >>>= 4) {
			boolean allowed = switch ((int) (plan & 15)) {
				case BloodRules.NINJA_OP_WEAPON -> profile.canCurrentlyBendWithWeapons();
				case BloodRules.NINJA_OP_INPUT -> !BendingListener.useBlocked(actor);
				case BloodRules.NINJA_OP_SPIRIT -> !BendingListener.spiritInputReserved(actor, strike.getName());
				case BloodRules.NINJA_OP_BEND -> profile.canBend(strike);
				case BloodRules.NINJA_OP_AIM -> {
					reach = BloodRules.ninja_reach(AvatarState.referenceValue(profile, "Range", configuredRange()));
					yield clicked.equals(BlockSource.aimed(actor, reach));
				}
				case BloodRules.NINJA_OP_REGION -> !RegionProtection.isRegionProtected(actor, clicked.getLocation(), strike);
				case BloodRules.NINJA_OP_RIDGE -> {
					Location eye = GeneralMethods.getBendingEye(actor);
					var hit = clicked.rayTrace(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER);
					yield hit != null && hit.getHitBlockFace() == BlockFace.UP
							&& TeamContact.strike(actor, hit.getHitPosition().toLocation(actor.getWorld()));
				}
				case BloodRules.NINJA_OP_COOLDOWN -> {
					long base = getConfig().getLong("Abilities.Chi.QuickStrike.Cooldown");
					profile.addCooldown(strike, BloodRules.pummel_recovery(AvatarState.referenceValue(profile, "Cooldown", base)));
					yield true;
				}
				default -> false;
			};
			if (!allowed) return false;
		}
		return true;
	}

	@Override
	public void progress() {
		var gate498 = BloodGate.QuickStrike_progress_gate1.observe(closing);
		if (gate498.probe == 2) gate498 = gate498.observe(resolving);
		if (gate498.probe == 3) gate498 = gate498.observe(isRemoved());
		if (gate498.accept()) return;
		resolving = true;
		try {
			if (player == null) return;
			long plan = BloodRules.fists_quick(committed, damage, player.isOnline(), player.getWorld() == castWorld,
					target == reservedTarget, reservedTarget instanceof Player);
			Location feet = null;
			for (; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case BloodRules.FISTS_OP_BEND -> {
						if (!bPlayer.canBendIgnoreBinds(this)) return;
					}
					case BloodRules.FISTS_OP_ELIGIBLE -> {
						if (!canAffectTarget(reservedTarget)) return;
					}
					case BloodRules.FISTS_OP_DISTANCE -> {
						if (!ChiContact.reachable(player, reservedTarget, meleeRange(range), true)) return;
					}
					case BloodRules.FISTS_OP_IDENTITY -> {
						if (!checkReservation(gates[IDENTITY], null)) return;
					}
					case BloodRules.FISTS_OP_CAPTURE -> {
						if (TeamLinks.partner(player.getUniqueId()) != null) feet = reservedTarget.getLocation();
					}
					case BloodRules.FISTS_OP_DAMAGE -> {
						if (!DamageHandler.damageEntityConfirmed((LivingEntity) reservedTarget, damage, this)) return;
					}
					case BloodRules.FISTS_OP_CHI -> checkReservation(gates[CHI], null);
					case BloodRules.FISTS_OP_SAMPLE -> {
						if (checkReservation(gates[TEAM_SAMPLE], feet)) TeamContact.sample(this, feet);
					}
					default -> { return; }
				}
			}
		} finally {
			resolving = false;
			remove();
		}
	}

	private boolean checkReservation(long plan, Location feet) {
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			boolean pass = switch ((int) (plan & 15)) {
				case BloodRules.PUMMEL_OP_FEET -> feet != null;
				case BloodRules.PUMMEL_OP_PRESENT -> !isRemoved();
				case BloodRules.PUMMEL_OP_LOCKED -> target == reservedTarget;
				case BloodRules.PUMMEL_OP_WORLD -> player.getWorld() == castWorld;
				case BloodRules.PUMMEL_OP_VICTIM -> reservedTarget.getWorld() == castWorld;
				case BloodRules.PUMMEL_OP_ELIGIBLE -> canAffectTarget(reservedTarget);
				case BloodRules.PUMMEL_OP_ROLL -> ChiPassive.willAbilityChiBlock(player, (Player) reservedTarget, blockChance, meleeRange(range));
				case BloodRules.PUMMEL_OP_BLOCK -> { ChiPassive.blockChi((Player) reservedTarget, chiDuration); yield true; }
				default -> false;
			};
			if (!pass) return false;
		}
		return true;
	}

	@Override
	public void remove() {
		long plan = BloodRules.pummel_close(closing, !closing && isRemoved(), committed);
		if (plan == 0) return;
		try {
			for (; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case BloodRules.PUMMEL_OP_DISARM -> { closing = true; committed = false; }
					case BloodRules.PUMMEL_OP_RECOVER -> bPlayer.addCooldown(this);
					default -> { return; }
				}
			}
		} finally {
			super.remove();
		}
	}

	@Override
	public String getName() {
		return "QuickStrike";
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
		return com.projectsevenhavens.util.BloodCatalog.QuickStrike.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.QuickStrike.isHarmlessAbility;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public int getBlockChance() {
		return this.blockChance;
	}

	public void setBlockChance(final int blockChance) {
		this.blockChance = blockChance;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		this.target = target;
	}
}
