package com.projectsevenhavens.waterbending;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class SurgeWall extends WaterAbility {

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, Player> WALL_BLOCKS = new ConcurrentHashMap<>();
	public static final List<TempBlock> SOURCE_BLOCKS = new ArrayList<>();

	private boolean progressing;
	private boolean settingUp;
	private boolean forming;
	private boolean frozen;
	private boolean solidifyLava;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long obsidianDuration;
	@Attribute("Wall" + Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute("Wall" + Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location targetDestination;
	private ArrayList<Location> locations;
	private Vector firstDirection;
	private Vector targetDirection;
	private Map<Block, TempBlock> tempBlocks = new HashMap<>();

	private boolean portable, returnableWater;
    private long activatedAt;
    private Block gatheringOrigin;

    public SurgeWall(final Player player) {
        this(player, null);
    }

    private SurgeWall(final Player player, Block portableOrigin) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		this.interval = getConfig().getLong("Abilities.Water.Surge.Wall.Interval");
		this.cooldown = getConfig().getLong("Abilities.Water.Surge.Wall.Cooldown");
		this.duration = getConfig().getLong("Abilities.Water.Surge.Wall.Duration");
		this.range = getConfig().getDouble("Abilities.Water.Surge.Wall.Range");
		this.radius = getConfig().getDouble("Abilities.Water.Surge.Wall.Radius");
		this.selectRange = getConfig().getDouble("Abilities.Water.Surge.Wall.SelectRange");
		this.solidifyLava = getConfig().getBoolean("Abilities.Water.Surge.Wall.SolidifyLava.Enabled");
		this.obsidianDuration = getConfig().getLong("Abilities.Water.Surge.Wall.SolidifyLava.Duration");
		this.locations = new ArrayList<>();

		if (portableOrigin != null) {
            if (!WaterSourceVolume.selectPortable(this)) return;
            portable = true;
            sourceBlock = portableOrigin;
            time = System.currentTimeMillis();
            focusBlock();
            start(false);
            return;
        }

        SurgeWave wave = SurgeWave.active(player);
		if (wave != null && !wave.isProgressing() && !this.bPlayer.isOnCooldown("SurgeWave")) {
			wave.moveWater();
			return;
		}

        final SurgeWall wall = getAbility(player, SurgeWall.class);
        if (wall != null) {
            if (wall.progressing) wall.freezeThaw();
            return;
        }
        if (wave != null || bPlayer.isOnCooldown("SurgeWall")) return;
        // Punch selects a wall regardless of whether the supply is terrain or portable.
        if (!WaterSourceVolume.hasRecovered(this) && prepare()) {
            start(false);
            time = System.currentTimeMillis();
            return;
        }
        if (shortSupply) return;
        if (WaterReturn.hasPortableWater(player) || WaterSourceVolume.hasRecovered(this)) {
            Location eye = GeneralMethods.getBendingEye(player);
            Block block = eye.clone().add(eye.getDirection()).getBlock();
            if (block.isPassable() && !RegionProtection.isRegionProtected(this, block.getLocation())
                    && WaterSourceVolume.selectPortable(this)) {
                portable = true;
                sourceBlock = block;
                focusBlock();
                start(false);
                time = System.currentTimeMillis();
            }
        } else WaterSourceVolume.missingSource(this, selectRange);
    }

    private boolean shortSupply;

    private void freezeThaw() {
        if (isRemoved() || !this.progressing || !this.forming || !player.isOnline() || player.isDead()
                || !player.isSneaking() || this.location == null || this.location.getWorld() != player.getWorld()
                || !this.getName().equals(this.bPlayer.getBoundAbilityName())
                || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.canIcebend()) return;

        this.frozen = !this.frozen;
        for (final Block block : List.copyOf(this.tempBlocks.keySet())) {
            if (isRemoved()) return;
            updateWallMaterial(block);
        }
    }

    private boolean mayEditWallCell(final Block block) {
        final var world = block.getWorld();
        return world == player.getWorld() && block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
                && world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && !RegionProtection.isRegionProtected(this, block.getLocation());
    }

    private void updateWallMaterial(final Block block) {
        if (isRemoved() || WALL_BLOCKS.get(block) != this.player || !mayEditWallCell(block)) return;
        final TempBlock owned = this.tempBlocks.get(block);
        if (owned == null || TempBlock.get(block) != owned || !block.getBlockData().equals(owned.getBlockData())) return;
        final Material oldMaterial = owned.getBlockData().getMaterial();
        if (oldMaterial != Material.WATER && oldMaterial != Material.ICE) return;
        final Material wanted = this.frozen ? Material.ICE : Material.WATER;
        if (oldMaterial == wanted) return;
		if (this.frozen && occupied(block)) return;

        // Change the visible owned lease without discarding its original terrain snapshot.
        owned.setCanSuffocate(false);
        owned.setType(wanted.createBlockData());
        if (this.frozen && TempBlock.get(block) == owned && block.getType() == wanted) {
            playIcebendingSound(block.getLocation());
        }
    }

	public boolean prepare() {
		this.cancelPrevious();
		final Block block = BlockSource.getWaterSourceBlock(this.player, this.selectRange, ClickType.LEFT_CLICK, true, true, this.bPlayer.canPlantbend());

		shortSupply = block != null && !WaterSourceVolume.canSelect(this, block, WaterSourceVolume.RING_UNITS);
		if (block != null && !shortSupply) {
			this.sourceBlock = block;
			this.focusBlock();
			return true;
		}
		return false;
	}

	private void cancelPrevious() {
		final SurgeWall oldWave = getAbility(this.player, SurgeWall.class);
		if (oldWave != null) {
			if (oldWave.progressing) {
				oldWave.removeWater(oldWave.sourceBlock);
			} else {
				oldWave.remove();
			}
		}
	}

	private int ownerSlot;
	private long lastFrame;

	int ownerSlot() {
		return ownerSlot;
	}
	private WaterSourceVolume.Selection selected;

	private void focusBlock() {
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
		this.location = this.sourceBlock.getLocation();
	}

	private boolean sourceAvailable() {
		return sourceBlock != null && sourceBlock.getWorld() == player.getWorld()
				&& sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4)
				&& selected != null && selected.matches(sourceBlock) && getRunningTicks() < 1200
				&& !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
				&& (portable ? WaterSourceVolume.available(this)
					: WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS));
	}

	public void moveWater() {
		if (!isStarted() || isRemoved() || progressing || !bPlayer.canBendIgnoreBindsCooldowns(this) || sourceBlock == null || sourceBlock.getWorld() != player.getWorld()) return;
        if (!sourceAvailable()) { remove(); return; }
        targetDestination = GeneralMethods.getTargetedLocation(player, range, false, false, Material.WATER, Material.ICE);
        if (targetDestination.distanceSquared(location) <= 1 || RegionProtection.isRegionProtected(this, sourceBlock.getLocation())) return;
        boolean paid;
        if (!portable) {
            paid = WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS, () -> Stamina.spend(this, false));
        } else {
            paid = WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false));
        }
		if (!paid || isRemoved()) { if (!isRemoved()) remove(); return; }
        returnableWater = true;
		progressing = true;
		bPlayer.addCooldown("SurgeWall", cooldown);
		if (isRemoved()) return;
        activatedAt = getCurrentTick();
        settingUp = true;
        gatheringOrigin = sourceBlock;
        location = sourceBlock.getLocation().add(.5, .5, .5);
        firstDestination = location.clone();
        firstDestination.setY(targetDestination.getY());
    }

    @Override
    public boolean consumesSustainedStamina() {
        return progressing;
    }

    private Location getToEyeLevel() {
		final Location loc = this.sourceBlock.getLocation().clone();
		loc.setY(this.targetDestination.getY());
		return loc;
	}

	private Vector getDirection(final Location location, final Location destination) {
		double x1, y1, z1;
		double x0, y0, z0;

		x1 = destination.getX();
		y1 = destination.getY();
		z1 = destination.getZ();

		x0 = location.getX();
		y0 = location.getY();
		z0 = location.getZ();

		return new Vector(x1 - x0, y1 - y0, z1 - z0);
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (progressing && this.duration > 0 && getCurrentTick() - activatedAt >= Math.max(1L, Math.round(this.duration / 50.0))) {
			release();
			return;
		} else if (!this.progressing && !sourceAvailable()) {
			remove();
			return;
		}

		if (location == null || location.getWorld() != player.getWorld()) { remove(); return; }
		if (getRunningTicks() - lastFrame >= Math.max(1L, (long) Math.ceil(interval / 50d))) {
			lastFrame = getRunningTicks();
			this.time = System.currentTimeMillis();
			final boolean matchesName = this.bPlayer.getBoundAbilityName().equals(this.getName());

			if (!matchesName) {
				this.remove();
				return;
			} else if (this.progressing && !this.player.isSneaking()) {
				release();
				return;
			} else if (!this.progressing) {
				// Punching a source while already crouched produces no new sneak-down event.
				if (player.isSneaking() && bPlayer.canCurrentlyBendWithWeapons() && !bPlayer.isOnCooldown("SurgeWall")) {
					moveWater();
					return;
				}
				this.sourceBlock.getWorld().spawnParticle(Particle.SMOKE, this.sourceBlock.getLocation().add(0.5, 0.5, 0.5), 1, 0, 0, 0, 0, null, true);
				return;
			}

			if (this.forming) {
				this.locations.clear();
				if ((new Random()).nextInt(7) == 0) {
					playWaterbendingSound(this.location);
				}

				final ArrayList<Block> blocks = new ArrayList<Block>();
				final Location targetLoc = GeneralMethods.getTargetedLocation(this.player, (int) this.range, false, false, Material.WATER, Material.ICE);
				this.location = targetLoc.clone();
				final Vector eyeDir = GeneralMethods.getBendingEye(this.player).getDirection();
				Vector vector;
				Block block;
				for (double i = 0; i <= Math.min(6, this.radius); i += 0.5) {
					for (double angle = 0; angle < 360; angle += 10) {
						vector = GeneralMethods.getOrthogonalVector(eyeDir.clone(), angle, i);
						block = targetLoc.clone().add(vector).getBlock();

						if (blocks.contains(block) || !mayEditWallCell(block)) {
							continue;
						} else if (WALL_BLOCKS.get(block) == player) {
							updateWallMaterial(block);
							if (isRemoved()) return;
							TempBlock owned = tempBlocks.get(block);
							if (owned == null || !owned.isExposed()) continue;
							blocks.add(block);
							this.locations.add(block.getLocation());
						} else if (!WALL_BLOCKS.containsKey(block) && !TempBlock.isTempBlock(block) && (ElementalAbility.isAir(block.getType()) || FireAbility.isFire(block.getType()) || this.isWaterbendable(block)) && this.isTransparent(block)) {
							if (!isWater(block) || frozen) {
								if (!this.addWallBlock(block)) continue;
								WALL_BLOCKS.put(block, this.player);
							} else if (isWater(block) && !frozen) {
								block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(.5, .5, .5), 1, ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), 0, null, true);
							}
							blocks.add(block);
							this.locations.add(block.getLocation());
							FireBlast.removeFireBlastsAroundPoint(block.getLocation(), 2);
						}
					}
				}

				for (Block previous : List.copyOf(tempBlocks.keySet())) {
					if (!blocks.contains(previous)) finalRemoveWater(previous);
				}
				if (solidifyLava) {
					for (Block current : blocks) {
						if (isRemoved()) return;
						coolAdjacent(this, current, obsidianDuration);
					}
				}

				return;
			}

			if (location.distanceSquared(firstDestination) < .25) settingUp = false;
            Location goal = settingUp ? firstDestination : targetDestination;
            Vector step = goal.toVector().subtract(location.toVector());
            if (step.lengthSquared() > 1) step.normalize();
            Location next = location.clone().add(step);
            for (int i = 0; i <= 10; i++) {
                Location cell = location.clone().add(step.clone().multiply(i / 10d));
				if (!mayEditWallCell(cell.getBlock()) || RegionProtection.isRegionProtected(this, cell)) {
                    remove();
                    return;
                }
                if (!cell.getBlock().isPassable() && !com.projectsevenhavens.waterbending.plant.PlantRegrowth.extracted(this, cell.getBlock())
                        && (!cell.getBlock().equals(gatheringOrigin) || selected == null || !selected.matches(gatheringOrigin))) {
                    release();
                    return;
                }
            }
            location = next;
            next.getWorld().spawnParticle(Particle.SPLASH, next, 4, .16, .16, .16, 0);
            if (location.distanceSquared(targetDestination) < 1) forming = true;
        }
    }

	static boolean occupied(Block block) {
		var bounds = org.bukkit.util.BoundingBox.of(block);
		return !block.getWorld().getNearbyEntities(bounds, entity -> entity instanceof org.bukkit.entity.LivingEntity
				&& entity.getBoundingBox().overlaps(bounds)).isEmpty();
	}

	private static final List<BlockFace> CONTACT_FACES = List.of(BlockFace.NORTH, BlockFace.SOUTH,
			BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);

	static void coolAdjacent(WaterAbility owner, Block cell, long duration) {
		var world = cell.getWorld();
		for (BlockFace face : CONTACT_FACES) {
			if (owner.isRemoved() || owner.getPlayer().getWorld() != world) return;
			Block lava = cell.getRelative(face);
			if (lava.getY() < world.getMinHeight() || lava.getY() >= world.getMaxHeight()
					|| !world.isChunkLoaded(lava.getX() >> 4, lava.getZ() >> 4) || TempBlock.isTempBlock(lava)
					|| lava.getType() != Material.LAVA || RegionProtection.isRegionProtected(owner, lava.getLocation())) continue;
			Material solid = ((Levelled) lava.getBlockData()).getLevel() == 0 ? Material.OBSIDIAN : Material.COBBLESTONE;
			TempBlock cooled = new TempBlock(lava, solid.createBlockData(), owner).setBendableSource(false);
			if (!cooled.isExposed() || owner.isRemoved()) {
				WaterSourceVolume.releaseLayer(cooled);
				continue;
			}
			cooled.setRevertTime(duration);
			world.playSound(lava.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, .2f, 1);
		}
	}

	private boolean addWallBlock(final Block block) {
        if (isRemoved() || !mayEditWallCell(block) || TempBlock.isTempBlock(block)) return false;
        final Material wanted = this.frozen ? Material.ICE : Material.WATER;
		if (block.getState() instanceof org.bukkit.block.TileState || frozen && occupied(block)) return false;
		final TempBlock wall = new TempBlock(block, wanted.createBlockData(), this).setCanSuffocate(false).setBendableSource(false);
		if (isRemoved() || !wall.isExposed()) {
			WaterSourceVolume.releaseLayer(wall);
			return false;
		}
        this.tempBlocks.put(block, wall);
        return true;
    }

	@Override
	public void remove() {
		if (isRemoved()) return;
		returnableWater = false;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		for (Block block : List.copyOf(tempBlocks.keySet())) finalRemoveWater(block);
    }

	private void removeWater(final Block block) {
		if (block != null) {
			if (AFFECTED_BLOCKS.containsKey(block)) {
				if (!GeneralMethods.isAdjacentToThreeOrMoreSources(block)) {
					TempBlock tb = tempBlocks.get(block);
					if (tb != null) {
						tb.revertBlock();
					}
				}
				AFFECTED_BLOCKS.remove(block);
			}
		}
	}

	private void finalRemoveWater(final Block block) {
		TempBlock owned = tempBlocks.remove(block);
		if (owned == null) return;
		WALL_BLOCKS.remove(block, player);
		AFFECTED_BLOCKS.remove(block, block);
		WaterSourceVolume.releaseLayer(owned);
	}

	private void addWater(final Block block) {
		if (RegionProtection.isRegionProtected(this, block.getLocation())) {
			return;
		} else if (!TempBlock.isTempBlock(block)) {
			tempBlocks.put(block, new TempBlock(block, Material.WATER));
			AFFECTED_BLOCKS.put(block, block);
		}
	}

	@Override
	public boolean allowBreakPlants() {
		return false;
	}

	//TODO Remove this method and use instance based methods instead of static ones
	public static void form(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

        SurgeWall wall = getAbility(player, SurgeWall.class);
        SurgeWave wave = SurgeWave.active(player);
        if (wave != null) {
            if (wave.isProgressing() && !wave.isFreezing() && bPlayer.canIcebend()) wave.setFreezing(true);
            return;
        }
        if (wall != null) {
            if (!wall.progressing) wall.moveWater();
            return;
        }
        if (!bPlayer.isOnCooldown("SurgeWave")) new SurgeWave(player);
	}

	public static void removeAllCleanup() {
        for (SurgeWall wall : java.util.List.copyOf(getAbilities(SurgeWall.class))) {
            for (var entry : java.util.List.copyOf(wall.tempBlocks.entrySet())) {
                WaterSourceVolume.releaseLayer(entry.getValue());
            }
            wall.tempBlocks.clear();
        }
        AFFECTED_BLOCKS.clear();
        WALL_BLOCKS.clear();
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final SurgeWall wall = getAbility(player, SurgeWall.class);
		if (wall != null) {
			if (wall.sourceBlock == null) {
				return false;
			} else if (wall.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	/** Normal release or expiry completes one paid draw. Slot loss and cancellation only remove it. */
	public void release() {
		if (!progressing || isRemoved()) return;
		try {
			if (!returnableWater) return;
			returnableWater = false;
			if (ownerSlot == player.getInventory().getHeldItemSlot() + 1
					&& getName().equals(bPlayer.getBoundAbilityName()) && bPlayer.canBendIgnoreBindsCooldowns(this)) {
				WaterSourceVolume.recallSurge(this, selected, portable, location);
			}
		} finally {
			remove();
		}
	}

    @Override
	public String getName() {
		return "Surge";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public List<Location> getLocations() {
		return this.locations;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isForming() {
		return this.forming;
	}

	public void setForming(final boolean forming) {
		this.forming = forming;
	}

	public boolean isFrozen() {
		return this.frozen;
	}

	public void setFrozen(final boolean frozen) {
		this.frozen = frozen;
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

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Vector getFirstDirection() {
		return this.firstDirection;
	}

	public void setFirstDirection(final Vector firstDirection) {
		this.firstDirection = firstDirection;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

	public static Map<Block, Player> getWallBlocks() {
		return WALL_BLOCKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
