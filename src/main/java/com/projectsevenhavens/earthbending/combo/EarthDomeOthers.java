package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.EarthDome;

import java.util.ArrayList;

public class EarthDomeOthers extends EarthAbility implements ComboAbility {

	private Vector direction;
	private double range;
	@Attribute(Attribute.RANGE)
	private double maxRange;
	private Location loc;

	public EarthDomeOthers(final Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)) {
			return;
		}

		this.loc = player.getLocation().clone();

		if (RegionProtection.isRegionProtected(player, this.loc) ||
			!isEarthbendable(this.loc.getBlock().getRelative(BlockFace.DOWN))) {
			return;
		}

		this.range = 0;
		this.direction = this.loc.getDirection().setY(0);
		this.maxRange = Math.clamp(getConfig().getDouble("Abilities.Earth.EarthDome.Range"), 1, 64);
		if (direction.lengthSquared() < 1E-8 || bPlayer.isOnCooldown("EarthDome")) return;
		this.start(false);
		if (!isStarted() || isRemoved()) return;
		if (!com.projectsevenhavens.ability.util.Stamina.spendCombo(player, "EarthDomeOthers")) {
			remove(false);
			return;
		}
		bPlayer.addCooldown("EarthDome", getConfig().getLong("Abilities.Earth.EarthDome.Cooldown"));
	}

	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || this.player.getWorld() != this.loc.getWorld()) {
			this.remove(false);
			return;
		}
		if (this.range >= this.maxRange) {
			this.remove(false);
			return;
		}
		if (GeneralMethods.isRegionProtectedFromBuild(this.player, this.loc)) {
			this.remove(false);
			return;
		}

		this.range++;
		this.loc.add(this.direction.normalize());
		Block top = null;
		for (int offset : new int[]{0, 1, 2, -1, -2, -3, -4}) {
			Block floor = loc.getBlock().getRelative(0, offset, 0);
			if (isEarthbendable(floor) && !GeneralMethods.isRegionProtectedFromBuild(this, floor.getLocation())
					&& floor.getRelative(BlockFace.UP).isPassable() && !floor.getRelative(BlockFace.UP).isLiquid()) {
				top = floor;
				break;
			}
		}
		if (top == null || GeneralMethods.isRegionProtectedFromBuild(this, top.getRelative(BlockFace.UP).getLocation())) {
			remove(false);
			return;
		}

		this.loc.setY(top.getY() + 1);

		this.loc.getWorld().spawnParticle(Particle.CRIT, this.loc, 9, 0.4, 0, 0.4, 0.001, null, true);
		this.loc.getWorld().spawnParticle(Particle.BLOCK, this.loc, 7, 0.2, 0.1, 0.2, 0.001, this.loc.getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);

		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this.loc, 2)) {
			if (!(entity instanceof LivingEntity) || entity.getEntityId() == this.player.getEntityId() || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || entity instanceof Player && com.projectsevenhavens.command.Commands.invincible.contains(entity.getName())) {
				continue;
			}

			final var team = player.getScoreboard().getEntryTeam(player.getName());
			if (entity instanceof Player && !player.getWorld().getPVP()
					|| team != null && team.hasEntry(entity instanceof Player ? entity.getName() : entity.getUniqueId().toString())) continue;
			new EarthDome(this.player, entity.getLocation().clone().subtract(0, 1, 0), true);
			this.remove(false);
			return;
		}
	}

	public void remove(final boolean cooldown) {
		super.remove();
		if (cooldown) {
			this.bPlayer.addCooldown("EarthDome", getConfig().getLong("Abilities.Earth.EarthDome.Cooldown"));
		}
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public String getName() {
		return "EarthDomeOthers";
	}

	@Override
	public Location getLocation() {
		return this.loc != null ? this.loc : null;
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

	/**
	 * Accessor Method to get the instructions for using this combo.
	 *
	 * @param player
	 * @return The steps for the combo.
	 */
	@Override
	public Object createNewComboInstance(Player player) {
		return new EarthDomeOthers(player);
	}

	/**
	 * Returns the list of abilities which constitute the combo.
	 *
	 * @return An ArrayList containing the combo's steps.
	 */
	@Override
	public ArrayList<ComboManager.AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Earth.EarthDome.Combination.Others"));
	}
}
