package com.projectsevenhavens.ability;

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

	protected boolean canReachMeleeTarget(org.bukkit.entity.Entity target, double range) {
		if (!canAffectTarget(target) || !player.hasLineOfSight(target)) return false;
		org.bukkit.util.BoundingBox box = target.getBoundingBox();
		org.bukkit.Location eye = player.getEyeLocation();
		double dx = Math.max(0, Math.max(box.getMinX() - eye.getX(), eye.getX() - box.getMaxX()));
		double dy = Math.max(0, Math.max(box.getMinY() - eye.getY(), eye.getY() - box.getMaxY()));
		double dz = Math.max(0, Math.max(box.getMinZ() - eye.getZ(), eye.getZ() - box.getMaxZ()));
		return dx * dx + dy * dy + dz * dz <= range * range;
	}

	protected boolean canAffectTarget(org.bukkit.entity.Entity target) {
		if (!(target instanceof org.bukkit.entity.LivingEntity) || !target.isValid() || target.isDead()
				|| target.equals(player) || !target.getWorld().equals(player.getWorld()) || target.hasMetadata("BendingImmunity")
				|| com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
				|| com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		if (!(target instanceof Player victim)) return true;
		var team = player.getScoreboard().getEntryTeam(player.getName());
		return player.getWorld().getPVP() && (team == null || !team.hasEntry(victim.getName()))
				&& victim.getGameMode() != org.bukkit.GameMode.CREATIVE && victim.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !com.projectsevenhavens.command.Commands.invincible.contains(victim.getName());
	}
}
