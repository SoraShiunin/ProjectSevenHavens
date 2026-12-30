package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var gate3082 = BloodGate.WaterSourceGrabber_progress_gate1.observe(this.state == AnimationState.FAILED);
		if (gate3082.probe == 2) gate3082 = gate3082.observe(this.state == AnimationState.FINISHED);
		if (gate3082.accept()) {
			return;
		} else {
			var liveBranch813 = BloodGate.WaterSourceGrabber_progress_branch1.observe(player.isOnline());
			if (liveBranch813.probe == 2) liveBranch813 = liveBranch813.observe(player.isDead());
			if (liveBranch813.probe == 3) liveBranch813 = liveBranch813.observe(allowed(currentLoc));
			if (liveBranch813.accept()) {
			remove();
			return;
		}
		}

		boolean rising = state == AnimationState.RISING;
		revertBlocks();
		Location target;
		if (rising) target = player.getEyeLocation();
		else {
			target = player.getTargetBlock((HashSet<Material>) null, 2).getLocation();
			target.setY(player.getEyeLocation().getY());
		}
		double[] movement = new double[3];
		int action = BloodRules.liquid_grab(rising, currentLoc.getX(), currentLoc.getY(), currentLoc.getZ(),
				target.getX(), target.getY(), target.getZ(), animimationSpeed, movement);
		if (action == BloodRules.LIQUID_OP_ARRIVE) {
			state = AnimationState.FINISHED;
			return;
		}
		currentLoc.add(movement[0], movement[1], movement[2]);
		if (!allowed(currentLoc)) { remove(); return; }
		Block block = currentLoc.getBlock();
		if (!passable(block)) { remove(); return; }
		createBlock(block, data);
		switch (BloodRules.liquid_finished(rising, action == BloodRules.LIQUID_OP_TURN,
				rising ? 0 : currentLoc.distanceSquared(target))) {
			case BloodRules.LIQUID_OP_TURN -> state = AnimationState.TOWARD;
			case BloodRules.LIQUID_OP_ARRIVE -> {
				state = AnimationState.FINISHED;
				revertBlocks();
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
		var policy = BloodGate.WaterSourceGrabber_allowed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> at.getWorld() == player.getWorld();
		        case 2 -> at.getBlockY() >= player.getWorld().getMinHeight();
		        case 3 -> at.getBlockY() < player.getWorld().getMaxHeight();
		        case 4 -> player.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
		        case 5 -> RegionProtection.isRegionProtected(player, at, "IceBullet");
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean passable(Block block) {
		var policy = BloodGate.WaterSourceGrabber_passable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> TempBlock.isTempBlock(block);
		        case 2 -> block.getState() instanceof org.bukkit.block.TileState;
		        case 3 -> WaterAbility.isWaterbendable(player, "IceBullet", block);
		        case 4 -> ElementalAbility.isAir(block.getType());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
