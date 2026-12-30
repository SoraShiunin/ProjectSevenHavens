package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.avatar.AvatarState;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

public abstract class ChiAbility extends ElementalAbility {

	public ChiAbility(final Player player) {
		super(player);
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public Element getElement() {
		return Element.CHI;
	}

	protected double meleeRange(double configured) {
		return BloodRules.elementals_melee(AvatarState.referenceValue(bPlayer, "Range", configured));
	}

	protected boolean canReachMeleeTarget(org.bukkit.entity.Entity target, double range) {
		var gate54 = BloodGate.ChiAbility_canReachMeleeTarget_gate1.observe(canAffectTarget(target));
		if (gate54.probe == 2) gate54 = gate54.observe(player.hasLineOfSight(target));
		if (gate54.accept()) return false;
		org.bukkit.util.BoundingBox box = target.getBoundingBox();
		org.bukkit.Location eye = player.getEyeLocation();
		return BloodRules.element_reach(eye.getX(), eye.getY(), eye.getZ(),
				box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), range);
	}

	protected boolean canAffectTarget(org.bukkit.entity.Entity target) {
		if (!(target instanceof org.bukkit.entity.LivingEntity)) return false;
		var decision24 = BloodGate.ChiAbility_canAffectTarget_decision1.observe(BloodRules.elementals_target(target.equals(player), target.isValid(), target.isDead(), target.getWorld().equals(player.getWorld()), target.hasMetadata("BendingImmunity"), target.isInvulnerable()));
		if (decision24.probe == 2) decision24 = decision24.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (decision24.probe == 3) decision24 = decision24.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
		if (decision24.accept()) return false;
		if (!(target instanceof Player victim)) return true;
		boolean online = victim.isOnline();
		return BloodRules.element_pvp(online, online && player.canSee(victim), player.getWorld().getPVP(),
				BendingBoardManager.isTeammate(player, victim), victim.getGameMode() == org.bukkit.GameMode.SPECTATOR,
				victim.getGameMode() == org.bukkit.GameMode.CREATIVE,
				com.projectsevenhavens.command.Commands.invincible.contains(victim.getName()));
	}
}
