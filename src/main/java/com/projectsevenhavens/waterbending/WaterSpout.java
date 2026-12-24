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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.team.CloudBending;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;

public class WaterSpout extends WaterAbility {

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<Block, Block>();
	private static final Map<Block, TempBlock> COLUMN_LAYERS = new ConcurrentHashMap<>();
	private boolean flightHeld;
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
	private World castWorld;
	private int preparedSlot;
	private double rotation;
	@Attribute(Attribute.HEIGHT) @DayNightFactor(factor = 1.3F)
	private double height;
	private double maxHeight;
	private double targetY;
	private Block base;
	private TempBlock baseBlock;
	// Match the bounded contact history, including a solo trace after the column closes.
	private final java.util.LinkedHashMap<Block, WaterSourceVolume.Selection> cloudSupports = new java.util.LinkedHashMap<>();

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

		this.canBendOnPackedIce = isIce(Material.PACKED_ICE);
		this.useParticles = getConfig().getBoolean("Abilities.Water.WaterSpout.Particles");
		this.useBlockSpiral = getConfig().getBoolean("Abilities.Water.WaterSpout.BlockSpiral");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterSpout.Cooldown");
		this.height = Math.clamp(getConfig().getDouble("Abilities.Water.WaterSpout.Height"), 1, 24);
		this.interval = getConfig().getLong("Abilities.Water.WaterSpout.Interval");
		this.duration = getConfig().getLong("Abilities.Water.WaterSpout.Duration");

		this.canSpoutHop = getConfig().getBoolean("Abilities.Water.WaterSpout.SpoutHop.Enabled");
		this.spoutHopPower = getConfig().getDouble("Abilities.Water.WaterSpout.SpoutHop.Power");
		this.spoutHopCooldown = getConfig().getLong("Abilities.Water.WaterSpout.SpoutHop.Cooldown");

		this.maxHeight = this.height;
		this.targetY = player.getLocation().getY();
		this.recalculateAttributes();
		if (bPlayer == null || !bPlayer.canBend(this)) return;
        final WaterSpoutWave wave = new WaterSpoutWave(player, WaterSpoutWave.AbilityType.CLICK);
		if (wave.isStarted() && !wave.isRemoved()) return;
		if (!wave.isStarted() && wave.isRemoved()) return; // A cancelled start cannot fall through to flight.
		Block support = findColumnSupport(player.getLocation().getBlock());
		if (support == null) {
			wave.explainWaveMiss(this);
			return;
		}
		var selection = WaterSourceVolume.Selection.capture(support);
		this.castWorld = player.getWorld();
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
		this.start(false);
		if (!isStarted() || isRemoved()) return;
		if (player.getWorld() != castWorld || !bPlayer.canBend(this)
				|| !selection.matches(findColumnSupport(player.getLocation().getBlock()))
				|| isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)
				|| spoutableWaterHeight(player.getLocation()) == -1 || isRemoved()) {
			remove();
			return;
		}
		this.flightHandler.createInstance(player, this.getName());
		flightHeld = true;
		player.setAllowFlight(true);
	}

	static void bindingChanged(Player player, int editedSlot) {
		WaterSpout spout = getAbility(player, WaterSpout.class);
		if (spout != null && (editedSlot == -1 || spout.preparedSlot == editedSlot)) spout.remove();
	}

	private void hop() {
		if (player.isSneaking() && !bPlayer.isOnCooldown("SpoutHop") && canSpoutHop && Double.isFinite(spoutHopPower)) {
			Location eye = GeneralMethods.getBendingEye(player);
			Location feet = player.getLocation();
			Vector push = eye.getDirection().multiply(WaterPace.UTILITY.scale(Math.clamp(spoutHopPower, 0, 3)));
			if (push.lengthSquared() > 0
					&& !GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(push))
					&& !GeneralMethods.isRegionProtectedFromBuild(this, eye.clone().add(push))
					&& clearTravelPath(eye, push, .3)
					&& clearTravelPath(feet.clone().add(0, .31, 0), push, .25)) {
				if (GeneralMethods.tryDirectMotion(this, player, push, (entity, actual) ->
						entity == player && player.getWorld() == castWorld && player.isOnline() && !player.isDead()
						&& Double.isFinite(actual.lengthSquared())
						&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(actual))
						&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation().add(actual))
						&& clearTravelPath(player.getEyeLocation(), actual, .3)
						&& clearTravelPath(player.getLocation().add(0, .31, 0), actual, .25))) {
					bPlayer.addCooldown("SpoutHop", spoutHopCooldown);
				}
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
		this.rotation += WaterPace.UTILITY.scale(.4);
		int i = 0;

		while (height + .4 < maxHeight) {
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
        if (!loadedColumnCell(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
                || block.getState() instanceof org.bukkit.block.TileState) return false;
        if (!blocks.contains(TempBlock.get(block)) && !contactWater(block)) return false;
        TempBlock existing = TempBlock.get(block);
        if (existing != null && blocks.contains(existing) && block.getBlockData().equals(existing.getBlockData())) {
            needed.add(block);
            return true;
        }
        if (existing != null || !block.isPassable()) return false;
        if (block.isLiquid()) return isWater(block);
        if (blocks.size() >= 128) return false;
		TempBlock layer = new TempBlock(block, data, this).setBendableSource(false);
		if (isRemoved() || !layer.isExposed()) {
			WaterSourceVolume.releaseLayer(layer);
			return false;
		}
		blocks.add(layer);
		COLUMN_LAYERS.put(block, layer);
        AFFECTED_BLOCKS.put(block, block);
        needed.add(block);
        return true;
    }

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline() || this.player.getWorld() != castWorld
				|| !getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot))
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (this.duration > 0 && getRunningTicks() >= CastTiming.ticksFromMillis(this.duration)) {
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
					releaseColumnLayer(temp);
                    return true;
                });
				if (!moveColumn()) { remove(); return; }
				if (TeamLinks.partner(player.getUniqueId()) != null) {
					// The temporary water sitting over snow is not a renewable source.
					var supply = baseBlock != null && baseBlock.getBlock().equals(base) && baseBlock.isExposed()
							? new WaterSourceVolume.Selection(base, baseBlock.getState().getBlockData(), null)
							: WaterSourceVolume.Selection.capture(base);
					for (TempBlock layer : blocks) {
						if (!layer.isExposed()) continue;
						Block cell = layer.getBlock();
						cloudSupports.putLast(cell, supply);
						if (cloudSupports.size() > 160) cloudSupports.pollFirstEntry();
						TeamContact.sample(this, cell.getLocation().add(.5, .5, .5));
					}
				}
			} else {
				this.bPlayer.addCooldown(this);
				this.remove();
				return;
			}
		}
	}

	public WaterSourceVolume.Selection cloudSupport(Block contact) {
		return cloudSupports.get(contact);
	}

	private void releaseColumnLayer(TempBlock layer) {
		Block cell = layer.getBlock();
		if (COLUMN_LAYERS.remove(cell, layer)) AFFECTED_BLOCKS.remove(cell);
		WaterSourceVolume.releaseLayer(layer);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		this.revertBaseBlock();
		for (final TempBlock tb : this.blocks) releaseColumnLayer(tb);
		this.blocks.clear();
		if (flightHeld) {
			this.flightHandler.removeInstance(this.player, this.getName());
			var cloud = getAbility(player, CloudBending.class);
			if (cloud != null && cloud.takesColumn(this) && base != null && player.getWorld() == castWorld
					&& !player.isFlying() && !player.isGliding() && !player.isOnGround()
					&& !player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
				double drop = player.getLocation().getY() - base.getY();
				if (drop > 3) player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,
						Math.clamp((int) Math.ceil(drop * 8) + 10, 1, 200), 0, true, false, false));
			}
		}
		flightHeld = false;
	}

	public void revertBaseBlock() {
		WaterSourceVolume.releaseLayer(this.baseBlock);
		this.baseBlock = null;
	}

	private boolean moveColumn() {
		Location feet = GeneralMethods.getBendingPosition(player);
		double surface = base.getY() + 1;
		var input = player.getCurrentInput();
		targetY = Math.clamp(targetY + WaterPace.UTILITY.scale((input.isJump() ? .25 : 0) - (input.isSneak() ? .25 : 0)),
				surface + .15, surface + Math.max(.15, height));
		int forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
		int left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
		double yaw = Math.toRadians(feet.getYaw());
		Vector motion = new Vector(left * Math.cos(yaw) - forward * Math.sin(yaw), 0,
				forward * Math.cos(yaw) + left * Math.sin(yaw));
		if (motion.lengthSquared() > 0) {
			motion.normalize().multiply(WaterPace.UTILITY.scale(.2));
			Block next = feet.clone().add(motion).getBlock();
		if ((next.getX() != base.getX() || next.getZ() != base.getZ()) && findColumnSupport(next) == null) motion.zero();
		}
		motion.setY(WaterPace.UTILITY.scale(Math.clamp((targetY - feet.getY()) * .5, -.4, .4)));
		if (GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(motion))) return false;
        if (!clearTravelPath(player.getEyeLocation(), motion, .3)
                || !clearTravelPath(feet.clone().add(0, .31, 0), motion, .25)) return false;
		player.setAllowFlight(true);
		player.setFlying(true);
		return GeneralMethods.tryDirectMotion(this, player, motion, (target, actual) ->
				target == player && !isRemoved() && player.getWorld() == castWorld
				&& Double.isFinite(actual.lengthSquared())
				&& clearTravelPath(player.getEyeLocation(), actual, .3)
				&& clearTravelPath(player.getLocation().add(0, .31, 0), actual, .25)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(actual)));
	}

    public static boolean clearTravelPath(Location eye, Vector movement, double radius) {
		return clearTravelPath(eye, movement, radius, null);
	}

	static boolean clearTravelPath(Location eye, Vector movement, double radius, WaterManipulation gathering) {
		return clearProjectilePath(eye, movement, radius, gathering == null ? null : block ->
				gathering.canLiftThrough(block) && !GeneralMethods.isRegionProtectedFromBuild(gathering, block.getLocation()));
	}

	/** Use the same swept collision shapes for a cast that may cross its own formation. */
	public static boolean clearProjectilePath(Location eye, Vector movement, double radius,
			java.util.function.Predicate<Block> mayCross) {
		if (eye == null || movement == null || !Double.isFinite(movement.lengthSquared())
				|| movement.lengthSquared() > 128 * 128 || !Double.isFinite(radius) || radius < 0 || radius > 8) return false;
		var world = eye.getWorld();
		if (world == null || !Double.isFinite(eye.getX()) || !Double.isFinite(eye.getY())
				|| !Double.isFinite(eye.getZ()) || !world.getWorldBorder().isInside(eye)
				|| !world.getWorldBorder().isInside(eye.clone().add(movement))) return false;
		int steps = (int) Math.ceil(movement.length() / .2);
        for (int step = 1; step <= steps; step++) {
            Vector point = eye.toVector().add(movement.clone().multiply((double) step / steps));
			BoundingBox box = BoundingBox.of(point, radius, radius, radius);
			if (box.getMinY() < world.getMinHeight() || box.getMaxY() >= world.getMaxHeight()) return false;
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()) - 1); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
						if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))
								&& (mayCross == null || !mayCross.test(block))) return false;
                    }
                }
            }
        }
        return true;
    }

	private boolean loadedColumnCell(final Block block) {
		final var world = block.getWorld();
		return world == player.getWorld() && block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	private Block findColumnSupport(final Block start) {
		for (int i = 0; i < this.height + 5; i++) {
			final Block cell = start.getRelative(0, -i, 0);
			if (!loadedColumnCell(cell) || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) return null;
			final TempBlock exposed = TempBlock.get(cell);
			if (exposed != null && this.blocks.contains(exposed) && cell.getBlockData().equals(exposed.getBlockData())) continue;
			if (cell.getState() instanceof org.bukkit.block.TileState) return null;
			if (isColumnSupport(cell, exposed)) return cell;
			if (!cell.isPassable() && (!isPlant(cell) || !this.bPlayer.canPlantbend())) return null;
		}
		return null;
	}

	private boolean isColumnSupport(final Block cell, final TempBlock exposed) {
		// A column needs a continuous supply. The separate wave pays for a finite draw.
		return (cell.getType() != Material.PACKED_ICE || this.canBendOnPackedIce)
				&& (!WaterSourceVolume.isIceMaterial(cell.getType()) || WaterSourceVolume.reusableIce(cell))
				&& (exposed == null || exposed.isExposed() && (exposed == this.baseBlock || isBendableWaterTempBlock(exposed)))
				&& (isWater(cell) || isSnow(cell) && bPlayer.canIcebend() || this.isIcebendable(cell));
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
            double phase = angle * WaterPace.UTILITY.scale(.3) + y * 3;
            Location point = new Location(block.getWorld(), feet.getX() + Math.cos(phase) * .3, y,
                    feet.getZ() + Math.sin(phase) * .3);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) {
                block.getWorld().spawnParticle(Particle.SPLASH, point, 1, .015, .015, .015, 0);
            }
        }
    }

    private double spoutableWaterHeight(final Location location) {
        this.maxHeight = this.height + 5;
        final Block support = findColumnSupport(location.getBlock());
        if (support == null) return -1;

        if (this.baseBlock != null && !this.baseBlock.getBlock().equals(support)) revertBaseBlock();
        if (!loadedColumnCell(support) || GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation())
                || support.getState() instanceof org.bukkit.block.TileState) return -1;
        final TempBlock exposed = TempBlock.get(support);
        if (!isColumnSupport(support, exposed)) return -1;

        if (exposed == null && !isWater(support) && !WaterSourceVolume.isIceMaterial(support.getType())) {
            final TempBlock baseWater = new TempBlock(support, Material.WATER.createBlockData(), this).setBendableSource(false);
			if (!baseWater.isExposed() || isRemoved()) {
				WaterSourceVolume.releaseLayer(baseWater);
				return -1;
			}
            this.baseBlock = baseWater;
        }
        this.base = support;
        return Math.min(location.getBlockY() - support.getY(), this.height);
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


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WATER;
    }
}
