package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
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

		if (bPlayer == null || EarthDome.atCapacity() || !bPlayer.canBendIgnoreBinds(this)) {
			return;
		}

		this.loc = GeneralMethods.getBendingPosition(player).clone();

		final Location source = this.loc.clone().subtract(0, 1, 0);
		final BlockData expected = openingState(source);
		if (expected == null) return;

		this.range = 0;
		this.direction = this.loc.getDirection().setY(0);
		this.maxRange = Math.clamp(getConfig().getDouble("Abilities.Earth.EarthDome.Range"), 1, 64);
		if (!Double.isFinite(this.maxRange) || direction.lengthSquared() < 1E-8 || bPlayer.isOnCooldown("EarthDome")) return;
		this.direction.normalize();
		this.start(false);
		if (!isStarted() || isRemoved()) return;
		if (bPlayer.isOnCooldown("EarthDome") || !bPlayer.canBendIgnoreBinds(this)
				|| !expected.equals(openingState(source))
				|| !com.projectsevenhavens.ability.util.Stamina.spendCombo(player, "EarthDomeOthers")) {
			remove(false);
			return;
		}
		bPlayer.addCooldown("EarthDome", getConfig().getLong("Abilities.Earth.EarthDome.Cooldown"));
	}

	private BlockData openingState(final Location source) {
		final var world = source.getWorld();
		final Location feet = player.getLocation();
		if (!player.isOnline() || player.isDead() || world == null || feet.getWorld() != world
				|| feet.getBlockX() != source.getBlockX() || feet.getBlockY() - 1 != source.getBlockY()
				|| feet.getBlockZ() != source.getBlockZ() || !world.getWorldBorder().isInside(source)
				|| source.getBlockY() < world.getMinHeight() || source.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(source.getBlockX() >> 4, source.getBlockZ() >> 4)
				|| RegionProtection.isRegionProtected(player, feet)
				|| GeneralMethods.isRegionProtectedFromBuild(this, source)) return null;
		final Block block = source.getBlock();
		final BlockData data = block.getBlockData();
		if (block.isLiquid() || data instanceof Waterlogged wet && wet.isWaterlogged()
				|| block.getState() instanceof TileState || !isEarthbendable(block)) return null;
		return TempBlock.isTempBlock(block) ? null : data;
	}

	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || this.player.getWorld() != this.loc.getWorld()
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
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
		Location previous = loc.clone();
		this.loc.add(this.direction);
		final Block top = EarthDome.terrainSupport(this, this.loc);
		if (top == null) {
			remove(false);
			return;
		}

		this.loc.setY(top.getY() + 1);

		this.loc.getWorld().spawnParticle(Particle.CRIT, this.loc, 9, 0.4, 0, 0.4, 0.001, null, true);
		this.loc.getWorld().spawnParticle(Particle.BLOCK, this.loc, 7, 0.2, 0.1, 0.2, 0.001, top.getBlockData(), true);

		int examined = 0;
		for (final Entity entity : ProjectileContact.between(this, previous, loc, .4)) {
			if (++examined > 128) break;
			if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead() || living.isInvulnerable()
					|| entity.hasMetadata("BendingImmunity") || entity.equals(this.player)
					|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) continue;
			if (entity instanceof Player target && (!player.getWorld().getPVP() || !player.canSee(target) || target.getGameMode() == GameMode.CREATIVE
					|| target.getGameMode() == GameMode.SPECTATOR || com.projectsevenhavens.command.Commands.invincible.contains(target.getName()))) continue;
			if (BendingBoardManager.isTeammate(player, entity)) continue;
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
