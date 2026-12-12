package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.Information;
import com.projectsevenhavens.util.TempBlock;

public class LavaFlow extends LavaAbility {

	public static enum AbilityType {
		SHIFT, CLICK
	}

	private static final Map<Block, TempBlock> TEMP_LAVA_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> TEMP_LAND_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> TEMP_AIR_BLOCKS = new ConcurrentHashMap<>();

	private final java.util.Map<java.util.UUID, Long> lastContact = new java.util.HashMap<>();
    private boolean removing;
	private boolean makeLava;
	private boolean paid;
	private int naturalCells;
	private boolean clickIsFinished;
	private boolean shiftIsFinished;
	private boolean allowNaturalFlow;
	private int shiftCounter;
	private int upwardFlow;
	private int downwardFlow;
	private long time;
	private long ageTicks;
	private long clickLavaDelay;
	private long clickLandDelay;
	@Attribute("Click" + Attribute.COOLDOWN)
	private long clickLavaCooldown;
	private long clickLandCooldown;
	@Attribute("Shift" + Attribute.COOLDOWN)
	private long shiftCooldown;
	private long clickLavaCleanupDelay;
	private long clickLandCleanupDelay;
	private double particleDensity;
	private double particleOffset;
	private double currentRadius;
	private double shiftPlatformRadius;
	@Attribute("Shift" + Attribute.RADIUS)
	private double shiftMaxRadius;
	@Attribute("Shift" + Attribute.SPEED)
	private double shiftFlowSpeed;
	private double shiftRemoveSpeed;
	private double shiftRemoveDelay;
	@Attribute(Attribute.RANGE)
	private double clickRange;
	@Attribute("Click" + Attribute.RADIUS)
	private double clickLavaRadius;
	private double clickLandRadius;
	@Attribute("ClickLava" + Attribute.SPEED)
	private double lavaCreateSpeed;
	@Attribute("ClickLand" + Attribute.SPEED)
	private double landCreateSpeed;
	private AbilityType type;
	private Location origin;
	private ArrayList<TempBlock> affectedBlocks;
	private ArrayList<BukkitRunnable> tasks;
	private Material revertMaterial;
	private World world;

	/**
	 * Creates a new LavaFlow ability and initializes all of the variables and
	 * cooldowns. The ability is not guaranteed to continue, it may be the case
	 * that the player doesn't have the correct permissions to bend this
	 * ability.
	 *
	 * @param player the player that bended the ability
	 * @param type either shift or sneak
	 */
	public LavaFlow(final Player player, final AbilityType type) {
		super(player);
		if (!this.bPlayer.canLavabend()) {
			return;
		}

		this.world = player.getWorld();
		this.time = System.currentTimeMillis();
		this.type = type;
		this.shiftCounter = 0;
		this.currentRadius = 0;
		this.particleOffset = 3;
		this.removing = false;
		this.makeLava = true;
		this.clickIsFinished = false;
		this.affectedBlocks = new ArrayList<TempBlock>();
		this.tasks = new ArrayList<BukkitRunnable>();
		this.revertMaterial = Material.matchMaterial(getConfig().getString("Abilities.Earth.LavaFlow.RevertMaterial", "COAL_ORE"));
		if (revertMaterial == null || !revertMaterial.isBlock()) revertMaterial = Material.COAL_ORE;

		this.shiftCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ShiftCooldown");
		this.shiftPlatformRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftPlatformRadius");
		this.shiftMaxRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftRadius");
		this.shiftFlowSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftFlowSpeed");
		this.shiftRemoveSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftRemoveSpeed");
		this.shiftRemoveDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ShiftCleanupDelay");
		this.particleDensity = getConfig().getDouble("Abilities.Earth.LavaFlow.ParticleDensity");
		this.clickRange = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRange");
		this.clickLavaRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRadius");
		this.clickLandRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRadius");
		this.clickLavaDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaStartDelay");
		this.clickLandDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandStartDelay");
		this.clickLavaCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaCooldown");
		this.clickLandCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandCooldown");
		this.clickLavaCleanupDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaCleanupDelay");
		this.clickLandCleanupDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandCleanupDelay");
		this.lavaCreateSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickLavaCreateSpeed");
		this.landCreateSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickLandCreateSpeed");
		this.upwardFlow = getConfig().getInt("Abilities.Earth.LavaFlow.UpwardFlow");
		this.downwardFlow = getConfig().getInt("Abilities.Earth.LavaFlow.DownwardFlow");
		this.allowNaturalFlow = getConfig().getBoolean("Abilities.Earth.LavaFlow.AllowNaturalFlow");

		if (type == AbilityType.SHIFT) {
			// Update the shift counter for all the player's LavaFlows.
			final ArrayList<LavaFlow> shiftFlows = LavaFlow.getLavaFlow(player, LavaFlow.AbilityType.SHIFT);
			if (shiftFlows.size() > 0 && !player.isSneaking()) {
				for (final LavaFlow lavaFlow : shiftFlows) {
					lavaFlow.shiftCounter++;
				}
			}

			if (this.bPlayer.isOnCooldown("LavaFlow")) {
				this.removeSlowly();
				return;
			}
			this.start(false);
		} else if (type == AbilityType.CLICK) {
			this.recalculateAttributes(); // Recalculate attributes for the click range
			final Block sourceBlock = BlockSource.getEarthOrLavaSourceBlock(player, this.clickRange, ClickType.LEFT_CLICK);
			if (sourceBlock == null) {
				this.removeSlowly();
				return;
			}

			
			this.origin = sourceBlock.getLocation();
			this.makeLava = !isLava(sourceBlock);
			if (this.bPlayer.isOnCooldown("LavaFlow")) {
				this.removeSlowly();
				return;
			}
			this.start(false);
		}
	}

	/**
	 * Progresses LavaFlow by 1 tick. This is the heart of the ability, it
	 * determines whether or not the LavaFlow type is Click/Sneaking, and it
	 * will remove the ability if any issues arise.
	 */
	@Override
	public void progress() {
		if (this.shiftCounter > 0 && this.type == AbilityType.SHIFT) {
			this.removeSlowly();
			return;
		} else if (this.removing) {
			return;
		} else if (this.player.isDead() || !this.player.isOnline() || this.player.getWorld() != this.world) {
			this.removeSlowly();
			return;
		}

		final var random = java.util.concurrent.ThreadLocalRandom.current();
		final long age = ++this.ageTicks;

		if (this.type == AbilityType.SHIFT) {
			if (age > ticks(this.shiftRemoveDelay)) {
				this.removeSlowly();
				return;
			}
			if (!this.player.isSneaking()) {
				releaseRadial();
				return;
			}

			if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
				this.removeSlowly();
				return;
			} else if (this.origin == null) {
				this.origin = this.player.getLocation().clone().add(0, -1, 0);
				final Block foundation = loadedBlock(this.origin);
				if (foundation == null || !this.isEarthbendable(foundation) || TempBlock.isTempBlock(foundation)
						|| foundation.getState() instanceof org.bukkit.block.TileState
						|| GeneralMethods.isRegionProtectedFromBuild(this, foundation.getLocation())) {
					this.removeSlowly();
					return;
				}
			}

			final double maxRadius = Math.clamp(this.shiftMaxRadius, 0, 20);
			this.currentRadius = Math.clamp(this.currentRadius + this.shiftFlowSpeed, 0, maxRadius);
			this.shiftIsFinished = this.currentRadius >= maxRadius;
			final int extent = (int) Math.ceil(this.currentRadius + Math.clamp(this.particleOffset, 0, 3));
			for (int x = -extent; x <= extent; x++) {
				for (int z = -extent; z <= extent; z++) {
					final Location loc = this.origin.clone().add(x, 0, z);
					final Block block = loadedSurface(loc);
					if (block == null) {
						continue;
					}

					final double dSquared = distanceSquaredXZ(block.getLocation(), this.origin);
					if (dSquared > Math.pow(this.shiftPlatformRadius, 2)) {
						if (dSquared < Math.pow(this.currentRadius, 2) && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
							if (dSquared < this.shiftPlatformRadius * 4 || this.getAdjacentLavaBlocks(block.getLocation()).size() > 0) {
								if (!isLava(block)) {
									if (isPlant(block) || isSnow(block)) {
										final Block lower = block.getRelative(BlockFace.DOWN);
										if (isPlant(lower) || isSnow(lower)) {
											final Block lower2 = lower.getRelative(BlockFace.DOWN);
											if (!isEarth(lower2) && !isSand(lower2) && !isMetal(lower2)) {
												continue;
											}
											this.createLava(lower2);
										} else {
											if (!isEarth(lower) && !isSand(lower) && !isMetal(lower)) {
												continue;
											}
											this.createLava(lower);
										}
									} else {
										if (!isEarth(block) && !isSand(block) && !isMetal(block)) {
											continue;
										}
										this.createLava(block);
									}
								}

							}
						} else if (Math.random() < this.particleDensity && dSquared < Math.pow(this.currentRadius + this.particleDensity, 2) && this.currentRadius + this.particleDensity < this.shiftMaxRadius && random.nextInt(3) == 0) {
							loc.getWorld().spawnParticle(Particle.LAVA, loc, 1, Math.random(), Math.random(), Math.random(), 0, null, true);
						}
					}
				}

			}
			if (!this.shiftIsFinished && random.nextInt(10) == 0) {
				this.player.getWorld().spawnParticle(Particle.LAVA, this.player.getLocation(), 1, Math.random(), Math.random(), Math.random(), 0, null, true);
			}
		} else if (this.type == AbilityType.CLICK) {
			/*
			 * The variable makeLava refers to whether or not the ability is
			 * trying to remove land in place of lava or if makeLava = false
			 * then lava is being replaced with land.
			 *
			 * Notice we have separate variables between both versions, because
			 * most of the time making lava will have longer delays and longer
			 * cooldowns.
			 */
			final long curTime = age;
			final long delay = ticks(this.makeLava ? this.clickLavaDelay : this.clickLandDelay);

			if (this.makeLava && curTime > ticks(this.clickLavaCleanupDelay)) {
				this.makeLava = false;
				this.removeSlowly();
				return;
			} else if (!this.makeLava && curTime > ticks(this.clickLandCleanupDelay)) {
				this.removeSlowly();
				return;
			} else if (!this.makeLava && curTime < delay) {
				return;
			} else if (this.makeLava && curTime < delay) {
				final int extent = (int) Math.ceil(Math.clamp(this.clickLavaRadius, 0, 20));
				for (int x = -extent; x <= extent; x++) {
					for (int z = -extent; z <= extent; z++) {
						final Location loc = this.origin.clone().add(x, 0, z);
						final Block tempBlock = loadedSurface(loc);
						if (tempBlock != null && !isWater(tempBlock)) {
							if (tempBlock != null && !isLava(tempBlock) && Math.random() < this.particleDensity && tempBlock.getLocation().distanceSquared(this.origin) <= Math.pow(this.clickLavaRadius, 2)) {
								if (random.nextInt(5) == 0) {
									loc.getWorld().spawnParticle(Particle.LAVA, loc, 1, Math.random(), Math.random(), Math.random(), 0, null, true);
								}
							}
						}
					}
				}
				return;
			}

			/*
			 * Start to create all of the lava, if all of the lava has been
			 * created then we are finished with this instance of LavaFlow, but
			 * we need to keep it running so that we can revert the blocks.
			 */
			if (!this.clickIsFinished) {
				this.clickIsFinished = true;
				final double radius = Math.clamp(this.makeLava ? this.clickLavaRadius : this.clickLandRadius, 0, 20);
				final int extent = (int) Math.ceil(radius);
				final double meltFront = .5 + Math.max(0, curTime - delay) * .5;
				for (int x = -extent; x <= extent; x++) {
					for (int z = -extent; z <= extent; z++) {
						final Location loc = this.origin.clone().add(x, 0, z);
						final Block tempBlock = loadedSurface(loc);

						if (tempBlock == null) continue;
						final double dSquared = x*x + z*z;
						if (this.makeLava && dSquared < radius * radius && dSquared > meltFront * meltFront) {
							this.clickIsFinished = false;
							continue;
						}
						if (dSquared < Math.pow(radius, 2) && !GeneralMethods.isRegionProtectedFromBuild(this, loc)) {
							if (this.makeLava && !isLava(tempBlock)) {
								this.clickIsFinished = false;
								if (Math.random() < this.lavaCreateSpeed) {
									if (!isLava(tempBlock) || isSnow(tempBlock)) {
										if (isPlant(tempBlock) || isSnow(tempBlock)) {
											final Block lower = tempBlock.getRelative(BlockFace.DOWN);
											if (isPlant(lower) || isSnow(lower)) {
												final Block lower2 = lower.getRelative(BlockFace.DOWN);
												if (!isEarth(lower2) && !isSand(lower2) && !isMetal(lower2)) {
													continue;
												}
												this.createLava(lower2);
											} else {
												if (!isEarth(lower) && !isSand(lower) && !isMetal(lower)) {
													continue;
												}
												this.createLava(lower);
											}
										} else {
											if (!isEarth(tempBlock) && !isSand(tempBlock) && !isMetal(tempBlock)) {
												continue;
											}
											this.createLava(tempBlock);
										}
									}
								} else {
									if (random.nextInt(4) == 0) {
										final Block block = loc.getBlock();
										final Block above = block.getRelative(BlockFace.UP);

										if ((isEarth(block) || isSand(block) || isMetal(block)) && !isWater(above)) {
											loc.getWorld().spawnParticle(Particle.LAVA, loc, 1, Math.random(), Math.random(), Math.random(), 0, null, true);
										}
									}
								}
							} else if (!this.makeLava && isLava(tempBlock)) {
								this.clickIsFinished = false;
								if (Math.random() < this.landCreateSpeed) {
									this.removeLava(tempBlock);
								}
							}
						}
					}
				}
				return;
			}
		}
	}

	/**
	 * Creates a LavaBlock and appends the TempBlock to our arraylist called
	 * TEMP_LAVA_BLOCKS.
	 *
	 * If ALLOW_NATURAL_FLOW is turned on then this method will remove the block
	 * from TempBlock.instances, which will allow the lava to flow naturally.
	 *
	 * @param block the block that will be turned to lava
	 */
	private static long ticks(double milliseconds) {
		return Math.max(0, (long) Math.ceil(milliseconds / 50.0));
	}

	private static Block loadedBlock(Location point) {
		final World world = point.getWorld();
		final int y = point.getBlockY();
		if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
				|| !world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) return null;
		return point.getBlock();
	}

	private Block loadedSurface(Location point) {
		Block top = loadedBlock(point);
		if (top == null) return null;
		final boolean searchDown = top.getType().isAir();
		final int limit = searchDown ? Math.clamp(this.downwardFlow, 0, 16) : Math.clamp(this.upwardFlow, 0, 8);
		for (int delta = 1; delta <= limit; delta++) {
			final Block next = loadedBlock(point.clone().add(0, searchDown ? -delta : delta, 0));
			if (next == null) return null;
			if (!searchDown && next.getType().isAir()) break;
			top = next;
			if (searchDown && !next.getType().isAir()) break;
		}
		return top.getType().isAir() || top.getY() < top.getWorld().getMinHeight() + 2
				|| top.getY() >= top.getWorld().getMaxHeight() - 3 ? null : top;
	}

	private boolean commitChange() {
		if (paid) return true;
		paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		if (paid && type == AbilityType.CLICK) bPlayer.addCooldown("LavaFlow", makeLava ? clickLavaCooldown : clickLandCooldown);
		if (!paid) removeSlowly();
		return paid;
	}

	public void createLava(final Block block) {
		if (isRemoved() || affectedBlocks.size() >= 1022 || naturalCells >= 1024 || TempBlock.isTempBlock(block)
				|| block.getState() instanceof org.bukkit.block.TileState || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return;
		if (isEarth(block) || isSand(block) || isMetal(block)) {
			if (EarthAbility.getMovedEarth().containsKey(block)) {
				final Information info = EarthAbility.getMovedEarth().get(block);
				if (!info.getBlock().equals(block)) {
					return;
				}
			}
            List<Block> cover = new ArrayList<>(2);
            Block above = block.getRelative(BlockFace.UP);
            if (isPlant(above) || isSnow(above)) {
                cover.add(above);
                Block upper = above.getRelative(BlockFace.UP);
                if (isPlant(upper)) cover.add(upper);
            }
            if (cover.stream().anyMatch(cell -> TempBlock.isTempBlock(cell)
                    || cell.getState() instanceof org.bukkit.block.TileState
                    || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) || !commitChange()) return;
            org.bukkit.block.BlockState before = block.getState();
            List<TempBlock> changes = new ArrayList<>(cover.size() + 1);
            boolean installed = false;
            try {
                for (Block cell : cover.reversed()) {
                    TempBlock cleared = new TempBlock(cell, Material.AIR.createBlockData(), this);
                    if (TempBlock.get(cell) != cleared) return;
                    changes.add(cleared);
                }
                if (allowNaturalFlow) {
                    block.setBlockData(GeneralMethods.getLavaData(0), true);
                    if (block.getType() != Material.LAVA) return;
                    naturalCells++;
                } else {
                    TempBlock lava = new TempBlock(block, GeneralMethods.getLavaData(0), this);
                    if (TempBlock.get(block) != lava) return;
                    changes.add(lava);
                    TEMP_LAVA_BLOCKS.put(block, lava);
                }
                for (TempBlock cell : changes) {
                    if (!cell.getBlock().equals(block)) TEMP_AIR_BLOCKS.put(cell.getBlock(), cell);
                }
                affectedBlocks.addAll(changes);
                installed = true;
            } finally {
                if (!installed) {
                    for (TempBlock change : changes.reversed()) change.revertBlock();
                    if (allowNaturalFlow) before.update(true, false);
                }
            }
		}
	}

	/**
	 * Removes a lava block if it is inside of our ArrayList of TempBlocks.
	 *
	 * @param testBlock the block to attempt to remove
	 */
	public void removeLava(final Block testBlock) {
		if (!canSolidify(testBlock) || affectedBlocks.size() >= 1024) return;

		final TempBlock exposed = TempBlock.get(testBlock);
		final var observed = testBlock.getBlockData();
		final LavaFlow original;
		if (exposed == null) {
			if (isLavaFlowBlock(testBlock)) return;
			original = null;
		} else {
			if (TEMP_LAVA_BLOCKS.get(testBlock) != exposed || !observed.equals(exposed.getBlockData())
					|| !(exposed.getAbility().orElse(null) instanceof LavaFlow flow)
					|| !flow.affectedBlocks.contains(exposed)) return;
			original = flow;
		}

		// Adding the click cooldown can call other plugins before the terrain changes.
		if (!commitChange() || !canSolidify(testBlock) || TempBlock.get(testBlock) != exposed
				|| !testBlock.getBlockData().equals(observed)) return;
		if (original != null) {
			if (TEMP_LAVA_BLOCKS.get(testBlock) == exposed && original.affectedBlocks.contains(exposed)) {
				original.restore(exposed);
			}
			return;
		}
		if (isLavaFlowBlock(testBlock)) return;
		final TempBlock cooled = new TempBlock(testBlock, this.revertMaterial.createBlockData(), this);
		if (TempBlock.get(testBlock) != cooled) return;
		this.affectedBlocks.add(cooled);
		TEMP_LAND_BLOCKS.put(testBlock, cooled);
	}

	private boolean canSolidify(final Block block) {
		return !isRemoved() && !this.removing && block != null && block.getWorld() == this.world
				&& player.isOnline() && !player.isDead() && player.getWorld() == this.world
				&& bPlayer.canBendIgnoreBindsCooldowns(this) && loadedBlock(block.getLocation()) != null
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()) && isLava(block);
	}

	public static boolean isLavaFlowBlock(final Block block) {
		return isLavaFlowBlock(TEMP_AIR_BLOCKS, block) || isLavaFlowBlock(TEMP_LAND_BLOCKS, block) || isLavaFlowBlock(TEMP_LAVA_BLOCKS, block);
	}

    /** Resolve native lava contact against the owned cells at the victim's hitbox. */
    public static boolean handleOwnedContact(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.LivingEntity victim)) return false;
        var box = victim.getBoundingBox();
        LavaFlow owner = null;
        for (int x = org.bukkit.util.NumberConversions.floor(box.getMinX()); x < box.getMaxX() && owner == null; x++) {
            for (int z = org.bukkit.util.NumberConversions.floor(box.getMinZ()); z < box.getMaxZ() && owner == null; z++) {
                for (int y = org.bukkit.util.NumberConversions.floor(box.getMinY()); y < box.getMaxY(); y++) {
                    if (y < victim.getWorld().getMinHeight() || y >= victim.getWorld().getMaxHeight()) continue;
                    Block cell = victim.getWorld().getBlockAt(x, y, z);
                    TempBlock lease = TEMP_LAVA_BLOCKS.get(cell);
                    if (lease != null && cell.getType() == Material.LAVA && TempBlock.get(cell) == lease
                            && lease.getAbility().orElse(null) instanceof LavaFlow flow) {
                        owner = flow;
                        break;
                    }
                }
            }
        }
        if (owner == null) return false;
        owner.applyOwnedContact(event, victim);
        return true;
    }

    private void applyOwnedContact(org.bukkit.event.entity.EntityDamageEvent event, org.bukkit.entity.LivingEntity victim) {
        if (victim.equals(player) || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())
                || victim instanceof Player target && (!target.getWorld().getPVP()
                || com.projectsevenhavens.command.Commands.invincible.contains(target.getName()))) {
            event.setCancelled(true);
            return;
        }
        if (BendingBoardManager.isTeammate(player, victim)) {
            event.setCancelled(true);
            return;
        }
        long now = System.currentTimeMillis();
        lastContact.values().removeIf(tick -> now - tick >= 1000);
        if (lastContact.putIfAbsent(victim.getUniqueId(), now) != null) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(Math.max(0, getConfig().getDouble("Abilities.Earth.LavaFlow.LavaDamage", 4)));
        new com.projectsevenhavens.firebending.util.FireDamageTimer(victim, player, this, true);
    }
	private static boolean isLavaFlowBlock(final Map<Block, TempBlock> map, final Block block) {
		return map.containsKey(block);
	}

	public static boolean removeBlock(final Block block) {
		return removeBlock(TEMP_AIR_BLOCKS, block) || removeBlock(TEMP_LAND_BLOCKS, block) || removeBlock(TEMP_LAVA_BLOCKS, block);
	}

	private static boolean removeBlock(final Map<Block, TempBlock> map, final Block block) {
		if (map.containsKey(block)) {
			final TempBlock tb = map.get(block);
			map.remove(block);

			for (final LavaFlow lavaflow : CoreAbility.getAbilities(LavaFlow.class)) {
				lavaflow.getAffectedBlocks().remove(tb);
			}

			tb.revertBlock();

			return true;
		}

		return false;
	}

	/**
	 * Causes this instance of LavaFlow to remove() after a specified amount of
	 * time. This is useful for causing the Shift version of the ability to
	 * automatically clean up over time.
	 */
	public void removeOnDelay() {
		final BukkitRunnable br = new BukkitRunnable() {
			@Override
			public void run() {
				LavaFlow.this.removeSlowly();
			}
		};
		br.runTaskLater(ProjectSevenHavens.plugin, Math.max(1L, ticks(this.shiftRemoveDelay) - ageTicks + 1));
		this.tasks.add(br);
	}

	public void releaseRadial() {
		if (type != AbilityType.SHIFT || isRemoved() || removing) return;
		if (affectedBlocks.isEmpty() && naturalCells == 0) {
			removeSlowly();
			return;
		}
		removing = true;
		removeOnDelay();
		if (paid) bPlayer.addCooldown("LavaFlow", shiftCooldown);
	}

	/**
	 * Removes this instance of LavaFlow, cleans up any blocks that are
	 * remaining in TEMP_LAVA_BLOCKS, and cancels any remaining tasks.
	 *
	 * This version of remove will create tasks that remove each lava block with
	 * an animation.
	 */
	public void removeSlowly() {
		if (isRemoved()) return;
		super.remove();
		for (BukkitRunnable task : tasks) task.cancel();
		tasks.clear();
        if (paid && type == AbilityType.SHIFT && !removing) bPlayer.addCooldown("LavaFlow", shiftCooldown);
        if (affectedBlocks.isEmpty()) return;
        double speed = Math.clamp(shiftRemoveSpeed, .01, 2);
        new BukkitRunnable() {
            private double cleanupCredit;

            @Override
            public void run() {
                cleanupCredit += speed;
                int count = Math.min(2, (int) cleanupCredit);
                cleanupCredit -= count;
                while (count-- > 0 && !affectedBlocks.isEmpty()) {
                    TempBlock cell = affectedBlocks.getLast();
                    restore(cell);
                    cell.getBlock().getWorld().spawnParticle(Particle.SMOKE, cell.getLocation().add(.5, 1, .5), 1, .15, .15, .15, 0);
                }
                if (affectedBlocks.isEmpty()) cancel();
            }
        }.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
    }
	private void restore(TempBlock temporary) {
		Block block = temporary.getBlock();
		boolean owned = TEMP_LAVA_BLOCKS.remove(block, temporary) | TEMP_LAND_BLOCKS.remove(block, temporary) | TEMP_AIR_BLOCKS.remove(block, temporary);
		affectedBlocks.remove(temporary);
		if (owned) temporary.revertBlock();
	}

	@Override
	public void remove() {
		super.remove();
		if (affectedBlocks != null) for (TempBlock temporary : new ArrayList<>(affectedBlocks)) restore(temporary);
		if (tasks != null) for (BukkitRunnable task : tasks) task.cancel();
	}

	public ArrayList<Block> getAdjacentLavaBlocks(final Location loc) {
		final ArrayList<Block> list = getAdjacentBlocks(loc);
		for (int i = 0; i < list.size(); i++) {
			final Block block = list.get(i);
			if (loadedBlock(block.getLocation()) == null || !isLava(block)) {
				list.remove(i);
				i--;
			}
		}
		return list;
	}

	/**
	 * Returns an ArrayList of all the surrounding blocks for loc, but it
	 * excludes the block that is contained at Loc.
	 *
	 * @param loc the middle block location
	 * @return a list of adjacent blocks
	 */
	public static ArrayList<Block> getAdjacentBlocks(final Location loc) {
		final ArrayList<Block> list = new ArrayList<Block>();
		final Block block = loc.getBlock();

		for (int x = -1; x <= 1; x++) {
			for (int y = -2; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (!(x == 0 && y == 0 && z == 0)) {
						list.add(block.getLocation().add(x, y, z).getBlock());
					}
				}
			}
		}
		return list;
	}

	/**
	 * Gets the distance between 2 locations but ignores their Y values. This
	 * was useful in allowing the flow of lava to look more natural and not be
	 * substantially shortened by the Y distance if it is flowing upward or
	 * downward.
	 *
	 * @param l1 the first location
	 * @param l2 the second location
	 * @return the distance squared between l1 and l2
	 */
	public static double distanceSquaredXZ(final Location l1, final Location l2) {
		final Location temp1 = l1.clone();
		final Location temp2 = l2.clone();
		temp1.setY(0);
		temp2.setY(0);
		return temp1.distanceSquared(temp2);
	}

	/**
	 * Returns all of the LavaFlows created by a specific player but filters the
	 * abilities based on shift or click.
	 *
	 * @param player the player that created the ability instance
	 * @param type the specific type of ability we are looking for
	 * @return a list of all the LavaFlow instances
	 */
	public static ArrayList<LavaFlow> getLavaFlow(final Player player, final AbilityType type) {
		final ArrayList<LavaFlow> list = new ArrayList<LavaFlow>();
		for (final LavaFlow lf : getAbilities(LavaFlow.class)) {
			if (lf.player != null && lf.player == player && lf.type != null && lf.type == type) {
				list.add(lf);
			}
		}
		return list;
	}

	public static Material getRevertMaterial() {
		Material m = Material.STONE;
		final LavaFlow lf = (LavaFlow) CoreAbility.getAbility("LavaFlow");
		m = lf.revertMaterial;
		return m;
	}

	public static Map<Block, TempBlock> getTempLandBlocks() {
		return TEMP_LAND_BLOCKS;
	}

	public static Map<Block, TempBlock> getTempLavaBlocks() {
		return TEMP_LAVA_BLOCKS;
	}

	@Override
	public String getName() {
		return "LavaFlow";
	}

	@Override
	public Location getLocation() {
		if (this.origin != null) {
			return this.origin;
		} else if (this.player != null) {
			return this.player.getLocation();
		}
		return null;
	}

	@Override
	public long getCooldown() {
		return this.type == AbilityType.CLICK ? this.clickLandCooldown : this.shiftCooldown;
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
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.affectedBlocks) {
			locations.add(tblock.getLocation());
		}
		return locations;
	}

	public boolean isRemoving() {
		return this.removing;
	}

	public void setRemoving(final boolean removing) {
		this.removing = removing;
	}

	public boolean isMakeLava() {
		return this.makeLava;
	}

	public void setMakeLava(final boolean makeLava) {
		this.makeLava = makeLava;
	}

	public boolean isClickIsFinished() {
		return this.clickIsFinished;
	}

	public void setClickIsFinished(final boolean clickIsFinished) {
		this.clickIsFinished = clickIsFinished;
	}

	public boolean isShiftIsFinished() {
		return this.shiftIsFinished;
	}

	public void setShiftIsFinished(final boolean shiftIsFinished) {
		this.shiftIsFinished = shiftIsFinished;
	}

	public boolean isAllowNaturalFlow() {
		return this.allowNaturalFlow;
	}

	public void setAllowNaturalFlow(final boolean allowNaturalFlow) {
		this.allowNaturalFlow = allowNaturalFlow;
	}

	public int getShiftCounter() {
		return this.shiftCounter;
	}

	public void setShiftCounter(final int shiftCounter) {
		this.shiftCounter = shiftCounter;
	}

	public int getUpwardFlow() {
		return this.upwardFlow;
	}

	public void setUpwardFlow(final int upwardFlow) {
		this.upwardFlow = upwardFlow;
	}

	public int getDownwardFlow() {
		return this.downwardFlow;
	}

	public void setDownwardFlow(final int downwardFlow) {
		this.downwardFlow = downwardFlow;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getClickLavaDelay() {
		return this.clickLavaDelay;
	}

	public void setClickLavaDelay(final long clickLavaDelay) {
		this.clickLavaDelay = clickLavaDelay;
	}

	public long getClickLandDelay() {
		return this.clickLandDelay;
	}

	public void setClickLandDelay(final long clickLandDelay) {
		this.clickLandDelay = clickLandDelay;
	}

	public long getClickLavaCooldown() {
		return this.clickLavaCooldown;
	}

	public void setClickLavaCooldown(final long clickLavaCooldown) {
		this.clickLavaCooldown = clickLavaCooldown;
	}

	public long getClickLandCooldown() {
		return this.clickLandCooldown;
	}

	public void setClickLandCooldown(final long clickLandCooldown) {
		this.clickLandCooldown = clickLandCooldown;
	}

	public long getShiftCooldown() {
		return this.shiftCooldown;
	}

	public void setShiftCooldown(final long shiftCooldown) {
		this.shiftCooldown = shiftCooldown;
	}

	public long getClickLavaCleanupDelay() {
		return this.clickLavaCleanupDelay;
	}

	public void setClickLavaCleanupDelay(final long clickLavaCleanupDelay) {
		this.clickLavaCleanupDelay = clickLavaCleanupDelay;
	}

	public long getClickLandCleanupDelay() {
		return this.clickLandCleanupDelay;
	}

	public void setClickLandCleanupDelay(final long clickLandCleanupDelay) {
		this.clickLandCleanupDelay = clickLandCleanupDelay;
	}

	public double getParticleDensity() {
		return this.particleDensity;
	}

	public void setParticleDensity(final double particleDensity) {
		this.particleDensity = particleDensity;
	}

	public double getParticleOffset() {
		return this.particleOffset;
	}

	public void setParticleOffset(final double particleOffset) {
		this.particleOffset = particleOffset;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public double getShiftPlatformRadius() {
		return this.shiftPlatformRadius;
	}

	public void setShiftPlatformRadius(final double shiftPlatformRadius) {
		this.shiftPlatformRadius = shiftPlatformRadius;
	}

	public double getShiftMaxRadius() {
		return this.shiftMaxRadius;
	}

	public void setShiftMaxRadius(final double shiftMaxRadius) {
		this.shiftMaxRadius = shiftMaxRadius;
	}

	public double getShiftFlowSpeed() {
		return this.shiftFlowSpeed;
	}

	public void setShiftFlowSpeed(final double shiftFlowSpeed) {
		this.shiftFlowSpeed = shiftFlowSpeed;
	}

	public double getShiftRemoveSpeed() {
		return this.shiftRemoveSpeed;
	}

	public void setShiftRemoveSpeed(final double shiftRemoveSpeed) {
		this.shiftRemoveSpeed = shiftRemoveSpeed;
	}

	public double getShiftRemoveDelay() {
		return this.shiftRemoveDelay;
	}

	public void setShiftRemoveDelay(final double shiftRemoveDelay) {
		this.shiftRemoveDelay = shiftRemoveDelay;
	}

	public double getClickRange() {
		return this.clickRange;
	}

	public void setClickRange(final double clickRange) {
		this.clickRange = clickRange;
	}

	public double getClickLavaRadius() {
		return this.clickLavaRadius;
	}

	public void setClickLavaRadius(final double clickLavaRadius) {
		this.clickLavaRadius = clickLavaRadius;
	}

	public double getClickLandRadius() {
		return this.clickLandRadius;
	}

	public void setClickLandRadius(final double clickLandRadius) {
		this.clickLandRadius = clickLandRadius;
	}

	public double getLavaCreateSpeed() {
		return this.lavaCreateSpeed;
	}

	public void setLavaCreateSpeed(final double lavaCreateSpeed) {
		this.lavaCreateSpeed = lavaCreateSpeed;
	}

	public double getLandCreateSpeed() {
		return this.landCreateSpeed;
	}

	public void setLandCreateSpeed(final double landCreateSpeed) {
		this.landCreateSpeed = landCreateSpeed;
	}

	public AbilityType getType() {
		return this.type;
	}

	public void setType(final AbilityType type) {
		this.type = type;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public ArrayList<TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

}
