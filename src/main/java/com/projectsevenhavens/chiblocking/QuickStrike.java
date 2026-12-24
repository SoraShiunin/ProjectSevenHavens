package com.projectsevenhavens.chiblocking;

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
	private boolean closing;
	private double range;
	private long chiDuration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;

	public QuickStrike(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		if (bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, QuickStrike.class) || hasAbility(player, RapidPunch.class)) {
			return;
		}
		this.damage = getConfig().getDouble("Abilities.Chi.QuickStrike.Damage");
		this.cooldown = getConfig().getLong("Abilities.Chi.QuickStrike.Cooldown");
		this.blockChance = getConfig().getInt("Abilities.Chi.QuickStrike.ChiBlockChance");
		this.range = configuredRange();
		this.chiDuration = getConfig().getLong("Abilities.Chi.QuickStrike.ChiDuration");
		if (!Double.isFinite(damage) || damage <= 0 || !canAffectTarget(targetentity)
				|| !ChiContact.reachable(player, targetentity, meleeRange(range), false)) return;
		this.target = targetentity;
		this.reservedTarget = targetentity;
		this.castWorld = player.getWorld();
		this.start();
		this.committed = isStarted() && !isRemoved();
	}

	private static double configuredRange() {
		return Math.clamp(getConfig().getDouble("Abilities.Chi.QuickStrike.Range", 3), 0, 8);
	}

	/** Only an in-range hit on the exposed launch patch can replace a normal block punch. */
	public static boolean strikeRidge(Player actor, Block clicked) {
		if (actor == null || clicked == null || actor.getWorld() != clicked.getWorld() || !actor.isOnline()
				|| actor.isDead() || TeamLinks.partner(actor.getUniqueId()) == null
				|| hasAbility(actor, QuickStrike.class) || hasAbility(actor, RapidPunch.class)) return false;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
		if (profile == null || profile.getPlayer() != actor || !(profile.getBoundAbility() instanceof QuickStrike strike)
				|| !strike.isEnabled() || !profile.canCurrentlyBendWithWeapons() || BendingListener.useBlocked(actor)
				|| BendingListener.spiritInputReserved(actor, strike.getName()) || !profile.canBend(strike)) return false;
		double reach = Math.clamp(AvatarState.referenceValue(profile, "Range", configuredRange()), 0, 8);
		if (!clicked.equals(BlockSource.aimed(actor, reach))
				|| RegionProtection.isRegionProtected(actor, clicked.getLocation(), strike)) return false;
		Location eye = GeneralMethods.getBendingEye(actor);
		var hit = clicked.rayTrace(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER);
		if (hit == null || hit.getHitBlockFace() != BlockFace.UP
				|| !TeamContact.strike(actor, hit.getHitPosition().toLocation(actor.getWorld()))) return false;
		long base = getConfig().getLong("Abilities.Chi.QuickStrike.Cooldown");
		profile.addCooldown(strike, Math.round(AvatarState.referenceValue(profile, "Cooldown", base)));
		return true;
	}

	@Override
	public void progress() {
		if (closing || resolving || isRemoved()) return;
		resolving = true;
		try {
			if (!committed || !Double.isFinite(damage) || damage <= 0 || !player.isOnline() || player.getWorld() != castWorld
					|| target != reservedTarget || !bPlayer.canBendIgnoreBinds(this)
					|| !canAffectTarget(reservedTarget) || !ChiContact.reachable(player, reservedTarget, meleeRange(range), true)
					|| isRemoved() || target != reservedTarget || player.getWorld() != castWorld) return;
			final LivingEntity victim = (LivingEntity) reservedTarget;
			final Location feet = TeamLinks.partner(player.getUniqueId()) == null ? null : victim.getLocation();
			if (!DamageHandler.damageEntityConfirmed(victim, damage, this)
					|| isRemoved() || target != victim || player.getWorld() != castWorld) return;
			if (victim instanceof Player hitPlayer && canAffectTarget(hitPlayer)
					&& ChiPassive.willAbilityChiBlock(player, hitPlayer, blockChance, meleeRange(range))
					&& !isRemoved() && target == victim && player.getWorld() == castWorld && hitPlayer.getWorld() == castWorld) {
				ChiPassive.blockChi(hitPlayer, chiDuration);
			}
			if (feet != null && !isRemoved() && target == victim && player.getWorld() == castWorld)
				TeamContact.sample(this, feet);
		} finally {
			resolving = false;
			remove();
		}
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		final boolean recover = committed;
		committed = false;
		try {
			if (recover) bPlayer.addCooldown(this);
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
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
