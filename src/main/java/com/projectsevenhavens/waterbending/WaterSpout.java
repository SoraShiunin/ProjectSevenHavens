package com.projectsevenhavens.waterbending;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;

public class WaterSpout extends WaterAbility {

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<Block, Block>();
	private final List<TempBlock> blocks = new ArrayList<TempBlock>();

	@Attribute("CanBendOnPackedIce")
	private boolean canBendOnPackedIce;
	private boolean useParticles;
	private boolean useBlockSpiral;
    private int angle;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long startTime;
	private double rotation;
	@Attribute(Attribute.HEIGHT) @DayNightFactor(factor = 1.3F)
	private double height;
	private double maxHeight;
	private double targetY;
	private Block base;
	private TempBlock baseBlock;

	private boolean canSpoutHop;
	private double spoutHopPower;
	private long spoutHopCooldown;

	public WaterSpout(final Player player) {
		super(player);

		final WaterSpoutWave oldWave = getAbility(player, WaterSpoutWave.class);
		if (oldWave != null) { oldWave.remove(); return; }
		final WaterSpout oldSpout = getAbility(player, WaterSpout.class);
		if (oldSpout != null) {
			oldSpout.remove();
			oldSpout.hop();
			return;
		}

		this.canBendOnPackedIce = getConfig().getStringList("Properties.Water.IceBlocks").contains(Material.PACKED_ICE.toString());
		this.useParticles = getConfig().getBoolean("Abilities.Water.WaterSpout.Particles");
		this.useBlockSpiral = getConfig().getBoolean("Abilities.Water.WaterSpout.BlockSpiral");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterSpout.Cooldown");
		this.height = Math.clamp(getConfig().getDouble("Abilities.Water.WaterSpout.Height"), 1, 24);
		this.interval = getConfig().getLong("Abilities.Water.WaterSpout.Interval");
		this.duration = getConfig().getLong("Abilities.Water.WaterSpout.Duration");
		this.startTime = System.currentTimeMillis();

		this.canSpoutHop = getConfig().getBoolean("Abilities.Water.WaterSpout.SpoutHop.Enabled");
		this.spoutHopPower = getConfig().getDouble("Abilities.Water.WaterSpout.SpoutHop.Power");
		this.spoutHopCooldown = getConfig().getLong("Abilities.Water.WaterSpout.SpoutHop.Cooldown");

		this.maxHeight = this.height;
		this.targetY = player.getLocation().getY();
		this.recalculateAttributes();
		if (bPlayer == null || !bPlayer.canBend(this)) return;
        final WaterSpoutWave wave = new WaterSpoutWave(player, WaterSpoutWave.AbilityType.CLICK);
        if (wave.isStarted() && !wave.isRemoved()) return;
        if (!hasSupportBelow(player.getLocation().getBlock())) return;

        if (spoutableWaterHeight(player.getLocation()) == -1) return;
		this.flightHandler.createInstance(player, this.getName());
		player.setAllowFlight(true);
		this.start();
	}

	private void hop() {
		if (player.isSneaking() && !bPlayer.isOnCooldown("SpoutHop") && canSpoutHop && Double.isFinite(spoutHopPower)) {
			Location eye = player.getEyeLocation();
			Location feet = player.getLocation();
			Vector push = eye.getDirection().multiply(Math.clamp(spoutHopPower, 0, 3));
			if (push.lengthSquared() > 0
					&& !GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(push))
					&& !GeneralMethods.isRegionProtectedFromBuild(this, eye.clone().add(push))
					&& clearTravelPath(eye, push, .3)
					&& clearTravelPath(feet.clone().add(0, .31, 0), push, .25)) {
				GeneralMethods.setVelocity(this, player, push);
				bPlayer.addCooldown("SpoutHop", spoutHopCooldown);
			}
		}
		this.bPlayer.addCooldown(this);
	}

	private void displayWaterSpiral(final Location location, Set<Block> needed) {
		if (!this.useBlockSpiral) {
			return;
		}

		final double maxHeight = this.player.getLocation().getY() - location.getY() - .5;
		double height = 0;
		this.rotation += .4;
		int i = 0;

		while (height < maxHeight) {
			i += 20;
			height += .4;
			final double angle = (i * Math.PI / 180);
			final double x = 1 * Math.cos(angle + this.rotation);
			final double z = 1 * Math.sin(angle + this.rotation);

			final Location loc = location.clone().getBlock().getLocation().add(.5, .5, .5);
			loc.add(x, height, z);

			final Block block = loc.getBlock();
			maintainWater(block, GeneralMethods.getWaterData(7), needed);
        }
    }

    private boolean maintainWater(Block block, org.bukkit.block.data.BlockData data, Set<Block> needed) {
        if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
                || block.getState() instanceof org.bukkit.block.TileState) return false;
        TempBlock existing = TempBlock.get(block);
        if (existing != null && blocks.contains(existing)) {
            needed.add(block);
            return true;
        }
        if (existing != null || !block.isPassable()) return false;
        if (block.isLiquid()) return isWater(block);
        if (blocks.size() >= 128) return false;
        blocks.add(new TempBlock(block, data, this).setBendableSource(false));
        AFFECTED_BLOCKS.put(block, block);
        needed.add(block);
        return true;
    }

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (this.duration != 0 && System.currentTimeMillis() > this.startTime + this.duration) {
			this.bPlayer.addCooldown(this);
			this.remove();
			return;
		} else {
			this.player.setFallDistance(0);
			this.player.setSprinting(false);
			if ((new Random()).nextInt(10) == 0) {
				playWaterbendingSound(this.player.getLocation());
			}

			

			Location location = this.player.getLocation().clone().add(0, .2, 0);
			Block block = location.clone().getBlock();
			final double height = this.spoutableWaterHeight(location);

			if (height != -1) {
				location = this.base.getLocation();
				final double heightRemoveThreshold = 2;
				if (!this.isWithinMaxSpoutHeight(location, heightRemoveThreshold)) {
					this.bPlayer.addCooldown(this);
					this.remove();
					return;
				}
                Set<Block> needed = new HashSet<>();
                for (int i = 1; i <= height; i++) {
                    block = location.clone().add(0, i, 0).getBlock();
                    if (!maintainWater(block, Material.WATER.createBlockData(), needed)) { remove(); return; }

                }
                this.rotateParticles(base);
                this.displayWaterSpiral(location.clone().add(.5, 0, .5), needed);
                blocks.removeIf(temp -> {
                    Block cell = temp.getBlock();
                    if (needed.contains(cell) && TempBlock.get(cell) == temp) return false;
                    AFFECTED_BLOCKS.remove(cell);
                    temp.revertBlock();
                    return true;
                });
				if (!moveColumn()) { remove(); return; }
			} else {
				this.bPlayer.addCooldown(this);
				this.remove();
				return;
			}
		}
	}

	@Override
	public void remove() {
		super.remove();
		this.revertBaseBlock();
		for (final TempBlock tb : this.blocks) {
			AFFECTED_BLOCKS.remove(tb.getBlock());
			tb.revertBlock();
		}
		this.flightHandler.removeInstance(this.player, this.getName());
	}

	public void revertBaseBlock() {
		if (this.baseBlock != null) {
			this.baseBlock.revertBlock();
			this.baseBlock = null;
		}
	}

	private boolean moveColumn() {
		Location feet = player.getLocation();
		double surface = base.getY() + 1;
		var input = player.getCurrentInput();
		targetY = Math.clamp(targetY + (input.isJump() ? .25 : 0) - (input.isSneak() ? .25 : 0),
				surface + .15, surface + Math.max(.15, height));
		int forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
		int left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
		double yaw = Math.toRadians(feet.getYaw());
		Vector motion = new Vector(left * Math.cos(yaw) - forward * Math.sin(yaw), 0,
				forward * Math.cos(yaw) + left * Math.sin(yaw));
		if (motion.lengthSquared() > 0) {
			motion.normalize().multiply(.2);
			Block next = feet.clone().add(motion).getBlock();
			if ((next.getX() != base.getX() || next.getZ() != base.getZ()) && !hasSupportBelow(next)) motion.zero();
		}
		motion.setY(Math.clamp((targetY - feet.getY()) * .5, -.4, .4));
		if (GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(motion))) return false;
        if (!clearTravelPath(player.getEyeLocation(), motion, .3)
                || !clearTravelPath(feet.clone().add(0, .31, 0), motion, .25)) return false;
		player.setAllowFlight(true);
		player.setFlying(true);
		GeneralMethods.setVelocity(this, player, motion);
		return true;
	}

    public static boolean clearTravelPath(Location eye, Vector movement, double radius) {
        var world = eye.getWorld();
        int steps = (int) Math.ceil(movement.length() / .2);
        for (int step = 1; step <= steps; step++) {
            Vector point = eye.toVector().add(movement.clone().multiply((double) step / steps));
            BoundingBox box = BoundingBox.of(point, radius, radius, radius);
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
                        if (!block.isPassable() && block.getBoundingBox().overlaps(box)) return false;
                    }
                }
            }
        }
        return true;
    }

	private boolean hasSupportBelow(Block start) {
		for (int i = 0; i <= Math.min(Math.ceil(height + 5) - 1, start.getY() - start.getWorld().getMinHeight()); i++) {
			Block cell = start.getRelative(0, -i, 0);
			if (GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) return false;
			if (AFFECTED_BLOCKS.containsKey(cell)) continue;
            if (cell.getType() == Material.PACKED_ICE && !canBendOnPackedIce) return false;
			if ((!TempBlock.isTempBlock(cell) || isBendableWaterTempBlock(cell) || TempBlock.get(cell) == baseBlock)
                    && (isWater(cell) || isSnow(cell) || isIcebendable(cell))) return true;
			if (!cell.isPassable() && (!isPlant(cell) || !bPlayer.canPlantbend())) break;
		}
		return false;
	}

	private boolean isWithinMaxSpoutHeight(final Location baseBlockLocation, final double threshold) {
		if (baseBlockLocation == null) {
			return false;
		}
		final double playerHeight = this.player.getLocation().getY();
		if (playerHeight > baseBlockLocation.getY() + this.maxHeight + threshold) {
			return false;
		}
		return true;
	}

	public void rotateParticles(final Block block) {
        if (!useParticles || getRunningTicks() % 2 != 0 || System.currentTimeMillis() < time + interval) return;
        time = System.currentTimeMillis();
        angle += 2;
        Location feet = player.getLocation();
        for (double y = block.getY() + 1; y < feet.getY() + .15; y += .4) {
            double phase = angle * .3 + y * 3;
            Location point = new Location(block.getWorld(), feet.getX() + Math.cos(phase) * .3, y,
                    feet.getZ() + Math.sin(phase) * .3);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) {
                block.getWorld().spawnParticle(Particle.SPLASH, point, 1, .015, .015, .015, 0);
            }
        }
    }

    private double spoutableWaterHeight(final Location location) {
		double newHeight = this.height;

		this.maxHeight = newHeight + 5;
		Block blocki;

		for (int i = 0; i < this.maxHeight; i++) {

			blocki = location.clone().add(0, -i, 0).getBlock();
			if (GeneralMethods.isRegionProtectedFromBuild(this, blocki.getLocation())) {
				return -1;
			}

            TempBlock current = TempBlock.get(blocki);
            if (current != null && blocks.contains(current)) continue;
            if (blocki.getState() instanceof org.bukkit.block.TileState) return -1;
            if (current == null || current == baseBlock || isBendableWaterTempBlock(current)) {
                if (isWater(blocki) || this.isIcebendable(blocki) || isSnow(blocki)) {
                    if (blocki.getType() == Material.PACKED_ICE && !canBendOnPackedIce) return -1;
                    if (baseBlock != null && !baseBlock.getBlock().equals(blocki)) revertBaseBlock();
                    if (current == null && !isWater(blocki)) {
                        baseBlock = new TempBlock(blocki, Material.WATER.createBlockData(), this).setBendableSource(false);
                    }
                    base = blocki;
                    return Math.min(i, newHeight);
                }
            }
            if (!blocki.isPassable() && (!isPlant(blocki) || !bPlayer.canPlantbend())) return -1;
        }
        return -1;
    }

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeSpouts(final Location loc0, final double radius, final Player sourcePlayer) {
		boolean removed = false;
		for (final WaterSpout spout : getAbilities(WaterSpout.class)) {
			if (!spout.player.equals(sourcePlayer)) {
				final Location top = spout.getLocation();
				final Location base = spout.getBase().getLocation();
				final double dist = top.getBlockY() - base.getBlockY();
				for (double d = 0; d <= dist; d += 0.5) {
					final Location spoutLoc = base.clone().add(0, d, 0);
					if (loc0.getWorld().equals(spoutLoc.getWorld()) && loc0.distance(spoutLoc) <= radius) {
						removed = true;
						spout.remove();
					}
				}
			}
		}
		return removed;
	}

	@Override
	public String getName() {
		return "WaterSpout";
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
	public boolean isCollidable() {
		return true;
	}

	@Override
	public List<Location> getLocations() {
		if (this.getBase() == null) {
			return new ArrayList<>();
		}
		final ArrayList<Location> locations = new ArrayList<>();
		final Location top = this.getLocation();
		final Location iterLoc = this.getBase().getLocation();
		final double ySpacing = 2;
		while (iterLoc.getY() <= top.getY()) {
			locations.add(iterLoc.clone());
			iterLoc.add(0, ySpacing, 0);
		}
		return locations;
	}

	public boolean isCanBendOnPackedIce() {
		return this.canBendOnPackedIce;
	}

	public void setCanBendOnPackedIce(final boolean canBendOnPackedIce) {
		this.canBendOnPackedIce = canBendOnPackedIce;
	}

	public boolean isUseParticles() {
		return this.useParticles;
	}

	public void setUseParticles(final boolean useParticles) {
		this.useParticles = useParticles;
	}

	public boolean isUseBlockSpiral() {
		return this.useBlockSpiral;
	}

	public void setUseBlockSpiral(final boolean useBlockSpiral) {
		this.useBlockSpiral = useBlockSpiral;
	}

	public int getAngle() {
		return this.angle;
	}

	public void setAngle(final int angle) {
		this.angle = angle;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getRotation() {
		return this.rotation;
	}

	public void setRotation(final double rotation) {
		this.rotation = rotation;
	}

	public double getHeight() {
		return this.height;
	}

	public void setHeight(final double height) {
		this.height = height;
	}

	public Block getBase() {
		return this.base;
	}

	public void setBase(final Block base) {
		this.base = base;
	}

	public TempBlock getBaseBlock() {
		return this.baseBlock;
	}

	public void setBaseBlock(final TempBlock baseBlock) {
		this.baseBlock = baseBlock;
	}

	public boolean canSpoutHop() {
		return canSpoutHop;
	}

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

}
