package com.projectsevenhavens.waterbending.util;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.util.TempBlock;

public class WaterSourceGrabber {

	/*
	 * Using an initial WaterSource block, this class animates the block up to a
	 * specific height and then toward the players location.
	 */
	public static enum AnimationState {
		RISING, TOWARD, FINISHED, FAILED
	}

	private Player player;
	private BlockData data;
	private double animimationSpeed;
	private AnimationState state;
	private Material material;
	private Location currentLoc;
	private final Map<Block, TempBlock> affectedBlocks;

	public WaterSourceGrabber(final Player player, final Location origin) {
		this(player, origin, 1);
	}

	public WaterSourceGrabber(final Player player, final Location origin, final double animationSpeed) {
		this.player = player;
		this.animimationSpeed = animationSpeed;
		this.material = Material.WATER;
		this.data = Material.WATER.createBlockData();
		this.currentLoc = origin.clone();
		this.state = AnimationState.RISING;
		this.affectedBlocks = new ConcurrentHashMap<>();
	}

	public void progress() {
		if (this.state == AnimationState.FAILED || this.state == AnimationState.FINISHED) {
			return;
		} else if (!player.isOnline() || player.isDead() || !allowed(currentLoc)) {
			remove();
			return;
		} else if (this.state == AnimationState.RISING) {
			this.revertBlocks();
			final double locDiff = this.player.getEyeLocation().getY() - this.currentLoc.getY();
			this.currentLoc.add(0, Math.min(this.animimationSpeed, Math.abs(locDiff)) * Math.signum(locDiff), 0);
			if (!allowed(currentLoc)) { remove(); return; }
			final Block block = this.currentLoc.getBlock();

			if (!passable(block)) {
				this.remove();
				return;
			}

			this.createBlock(block, this.data);
			if (Math.abs(locDiff) < 1) {
				this.state = AnimationState.TOWARD;
			}
		} else {
			this.revertBlocks();
			final Location eyeLoc = this.player.getTargetBlock((HashSet<Material>) null, 2).getLocation();
			eyeLoc.setY(this.player.getEyeLocation().getY());
			final Vector vec = GeneralMethods.getDirection(this.currentLoc, eyeLoc);
			if (vec.lengthSquared() < .000001) {
				state = AnimationState.FINISHED;
				return;
			}
			this.currentLoc.add(vec.clone().normalize().multiply(Math.min(vec.length(), this.animimationSpeed)));
			if (!allowed(currentLoc)) { remove(); return; }

			final Block block = this.currentLoc.getBlock();
			if (!passable(block)) {
				this.remove();
				return;
			}

			this.createBlock(block, this.data);
			if (this.currentLoc.distanceSquared(eyeLoc) < 1.2) {
				this.state = AnimationState.FINISHED;
				this.revertBlocks();
			}
		}
	}

	public AnimationState getState() {
		return this.state;
	}

	public void remove() {
		this.state = AnimationState.FAILED;
		revertBlocks();
	}

	private boolean allowed(Location at) {
		return at.getWorld() == player.getWorld() && at.getBlockY() >= player.getWorld().getMinHeight()
				&& at.getBlockY() < player.getWorld().getMaxHeight()
				&& player.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(player, at, "IceBullet");
	}

	private boolean passable(Block block) {
		return !TempBlock.isTempBlock(block) && !(block.getState() instanceof org.bukkit.block.TileState)
				&& (WaterAbility.isWaterbendable(player, "IceBullet", block) || ElementalAbility.isAir(block.getType()));
	}

	public void revertBlocks() {
		final Iterator<Block> keys = this.affectedBlocks.keySet().iterator();
		while (keys.hasNext()) {
			final Block block = keys.next();
			TempBlock owned = this.affectedBlocks.get(block);
			WaterSourceVolume.releaseLayer(owned);
			this.affectedBlocks.remove(block);
		}
	}

	public void createBlock(final Block block, final Material mat) {
		this.createBlock(block, mat.createBlockData());
	}

	public void createBlock(final Block block, final BlockData data) {
		this.affectedBlocks.put(block, new TempBlock(block, data));
	}

	public Player getPlayer() {
		return this.player;
	}

	public void setPlayer(final Player player) {
		this.player = player;
	}

	public BlockData getData() {
		return this.data;
	}

	public void setData(final BlockData data) {
		this.data = data;
	}

	public double getAnimimationSpeed() {
		return this.animimationSpeed;
	}

	public void setAnimimationSpeed(final double animimationSpeed) {
		this.animimationSpeed = animimationSpeed;
	}

	public Material getMaterial() {
		return this.material;
	}

	public void setMaterial(final Material material) {
		this.material = material;
	}

	public Location getCurrentLoc() {
		return this.currentLoc;
	}

	public void setCurrentLoc(final Location currentLoc) {
		this.currentLoc = currentLoc;
	}

	public Map<Block, TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setState(final AnimationState state) {
		this.state = state;
	}

}
