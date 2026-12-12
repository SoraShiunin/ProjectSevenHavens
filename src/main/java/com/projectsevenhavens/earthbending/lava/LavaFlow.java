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
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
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
		if (this.bPlayer == null || !this.bPlayer.canLavabend()) {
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

		// A second Sneak press retires the held/released pool, even during recovery.
		for (LavaFlow flow : getAbilities(player, LavaFlow.class)) {
			if (flow.isRemoved()) continue;
			if (flow.type == AbilityType.SHIFT) {
				if (type == AbilityType.SHIFT) {
					if (flow.ageTicks > 1 || flow.removing) flow.removeSlowly();
					return;
				}
				if (!flow.removing) return;
			} else if (!flow.paid) return; // Do not queue unpaid clicks during the melt delay.
		}
		if (this.bPlayer.isOnCooldown("LavaFlow")) return;

		final Block source;
		TempBlock passive = null;
		if (type == AbilityType.SHIFT) {
			source = loadedBlock(player.getLocation().subtract(0, 1, 0));
			if (source == null || TempBlock.isTempBlock(source)) return;
		} else {
			this.recalculateAttributes();
			source = BlockSource.aimed(player, this.clickRange);
			if (source == null || !BlockSource.permitted(player, source)) return;
			if (DensityShift.isPassiveSand(source)) passive = TempBlock.get(source);
			this.makeLava = !isLava(source);
			if (passive == null && TempBlock.isTempBlock(source)
					&& (this.makeLava || !isLavaFlowBlock(TEMP_LAVA_BLOCKS, source))) return;
		}
		if ((passive == null && !this.isEarthbendable(source)) || source.getState() instanceof org.bukkit.block.TileState
				|| GeneralMethods.isRegionProtectedFromBuild(this, source.getLocation())) return;
		this.origin = source.getLocation();
		this.start(false);
		if (passive != null && isStarted() && !isRemoved()) {
			// Start listeners can veto the cast or replace the selected layer.
			var original = passive.getState().getBlockData();
			if (!BlockSource.permitted(player, source) || isRemoved() || TempBlock.get(source) != passive
					|| !DensityShift.isPassiveSand(source)) {
				remove();
				return;
			}
			DensityShift.revertSand(source);
			if (!BlockSource.loaded(source.getLocation()) || TempBlock.isTempBlock(source)
					|| !source.getBlockData().equals(original) || !isEarthbendable(source)) remove();
		}
	}

	@Override
	public void progress() {
		if (isRemoved() || removing) return;
		final boolean radial = type == AbilityType.SHIFT;
		final long age = ++ageTicks;
		final long lifetime = ticks(radial ? shiftRemoveDelay : makeLava ? clickLavaCleanupDelay : clickLandCleanupDelay);
		if (age > lifetime || radial && shiftCounter > 0 || !player.isOnline() || player.isDead()
				|| player.getWorld() != world || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			removeSlowly();
			return;
		}
		if (radial && !player.isSneaking()) {
			releaseRadial();
			return;
		}
		if (radial) {
			double limit = Math.clamp(shiftMaxRadius, 0, 20);
			currentRadius = Math.clamp(currentRadius + shiftFlowSpeed, 0, limit);
			shiftIsFinished = currentRadius >= limit;
		} else if (clickIsFinished) return;

		final double radius = radial ? currentRadius : Math.clamp(makeLava ? clickLavaRadius : clickLandRadius, 0, 20);
		final int extent = (int) Math.ceil(radius);
		final long delay = radial ? 0 : ticks(makeLava ? clickLavaDelay : clickLandDelay);
		final double front = .5 + Math.max(0, age - delay) * .5;
		final var random = java.util.concurrent.ThreadLocalRandom.current();
		boolean pending = false;
		for (int x = -extent; x <= extent; x++) {
			for (int z = -extent; z <= extent; z++) {
				if (isRemoved() || removing) return;
				// The platform is centred on the foundation cell, independently of sub-block player position.
				double distance = x * x + z * z;
				if (distance >= radius * radius || radial && distance <= shiftPlatformRadius * shiftPlatformRadius) continue;
				Block cell = loadedSurface(origin.clone().add(x, 0, z));
				if (cell == null || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) continue;
				if (age < delay || !radial && makeLava && distance > front * front) {
					pending = true;
					if (random.nextDouble() < particleDensity / 5)
						world.spawnParticle(Particle.LAVA, cell.getLocation().add(.5, 1, .5), 1, .3, .3, .3, 0);
				} else if (radial) {
					if (!isLava(cell) && (distance < shiftPlatformRadius * 4 || connected(cell))) createLava(cell);
				} else if (makeLava && !isLava(cell)) {
					pending = true;
					if (random.nextDouble() < lavaCreateSpeed) createLava(cell);
				} else if (!makeLava && isLava(cell)) {
					pending = true;
					if (random.nextDouble() < landCreateSpeed) removeLava(cell);
				}
			}
		}
		if (!radial) clickIsFinished = !pending;
	}

	private boolean connected(Block cell) {
		for (BlockFace face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
			Block neighbor = loadedBlock(cell.getLocation().add(face.getModX(), 0, face.getModZ()));
			if (neighbor != null && isLava(neighbor)) return true;
		}
		return false;
	}
	private static long ticks(double milliseconds) {
		return Math.max(0, (long) Math.ceil(milliseconds / 50.0));
	}

	private static Block loadedBlock(Location point) {
		return BlockSource.loaded(point) ? point.getBlock() : null;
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
		for (int n = 0; n < 2 && (isPlant(top) || top.getType() == Material.SNOW); n++) {
			top = loadedBlock(top.getLocation().subtract(0, 1, 0));
			if (top == null) return null;
		}
		return top.getType().isSolid() || top.isLiquid() ? top : null;
	}

	private boolean commitChange() {
		if (paid) return true;
		paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		if (paid && type == AbilityType.CLICK) bPlayer.addCooldown("LavaFlow", makeLava ? clickLavaCooldown : clickLandCooldown);
		if (!paid) removeSlowly();
		return paid && !isRemoved() && !removing;
	}

	private boolean editable(Block cell) {
		return cell != null && cell.getWorld() == world && loadedBlock(cell.getLocation()) != null
				&& !TempBlock.isTempBlock(cell) && !EarthAbility.getMovedEarth().containsKey(cell)
				&& !(cell.getState() instanceof org.bukkit.block.TileState)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
				&& !isRemoved() && !removing && player.isOnline() && !player.isDead() && player.getWorld() == world;
	}

	private void track(TempBlock layer, Map<Block, TempBlock> index) {
		Block cell = layer.getBlock();
		index.put(cell, layer);
		affectedBlocks.add(layer);
		layer.setRevertTask((Runnable) () -> {
			index.remove(cell, layer);
			affectedBlocks.remove(layer);
		});
	}

	public void createLava(final Block block) {
		if (naturalCells >= 1024 || !editable(block) || !block.getType().isSolid()
				|| !(isEarth(block) || isSand(block) || isMetal(block))) return;

		// Payment and protection hooks may replace the floor or its cover before the first write.
		List<org.bukkit.block.BlockState> before = new ArrayList<>(3);
		before.add(block.getState());
		Block above = loadedBlock(block.getLocation().add(0, 1, 0));
		if (above == null) return;
		if (isPlant(above) || above.getType() == Material.SNOW) {
			if (!editable(above)) return;
			before.add(above.getState());
			Block upper = loadedBlock(above.getLocation().add(0, 1, 0));
			if (upper != null && isPlant(upper)) {
				if (!editable(upper)) return;
				before.add(upper.getState());
			}
		}
		if (affectedBlocks.size() + before.size() > 1024 || !commitChange()) return;
		for (var state : before) {
			if (!editable(state.getBlock()) || !state.getBlock().getBlockData().equals(state.getBlockData())) return;
		}

		List<TempBlock> changes = new ArrayList<>(before.size());
		boolean installed = false;
		try {
			for (int index = before.size() - 1; index >= 0; index--) {
				var state = before.get(index);
				Block cell = state.getBlock();
				if (!editable(cell)) return;
				var expected = state.getBlockData();
				// Clearing snow updates the snowy property of the supporting block.
				if (index == 0 && before.size() > 1 && before.get(1).getType() == Material.SNOW
						&& expected instanceof org.bukkit.block.data.Snowable snowable) snowable.setSnowy(false);
				if (!cell.getBlockData().equals(expected)) return;
				if (index == 0 && allowNaturalFlow) {
					block.setBlockData(GeneralMethods.getLavaData(0), true);
					if (block.getType() != Material.LAVA) return;
					naturalCells++;
				} else {
					TempBlock change = new TempBlock(cell, index == 0 ? GeneralMethods.getLavaData(0) : Material.AIR.createBlockData(), this);
					changes.add(change);
					if (isRemoved() || removing || !change.isExposed()) return;
				}
			}
			// Oldest cells retire first. Within a column restore the floor before its cover.
			for (TempBlock change : changes.reversed())
				track(change, change.getBlock().equals(block) ? TEMP_LAVA_BLOCKS : TEMP_AIR_BLOCKS);
			installed = true;
		} finally {
			if (!installed) for (TempBlock change : changes.reversed()) change.revertBlock();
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
			if (TEMP_LAVA_BLOCKS.get(testBlock) != exposed || !exposed.isExposed() || !observed.equals(exposed.getBlockData())
					|| !(exposed.getAbility().orElse(null) instanceof LavaFlow flow)
					|| !flow.affectedBlocks.contains(exposed)) return;
			original = flow;
		}

		// Adding the click cooldown can call other plugins before the terrain changes.
		if (!commitChange() || !canSolidify(testBlock) || TempBlock.get(testBlock) != exposed
				|| !testBlock.getBlockData().equals(observed)) return;
		if (original != null) {
			if (TEMP_LAVA_BLOCKS.get(testBlock) == exposed && exposed.isExposed() && original.affectedBlocks.contains(exposed)) {
				original.restore(exposed);
			}
			return;
		}
		if (isLavaFlowBlock(testBlock)) return;
		final TempBlock cooled = new TempBlock(testBlock, this.revertMaterial.createBlockData(), this);
		if (isRemoved() || removing || !cooled.isExposed()) {
			cooled.revertBlock();
			return;
		}
		track(cooled, TEMP_LAND_BLOCKS);
	}

	private boolean canSolidify(final Block block) {
		return !isRemoved() && !this.removing && block != null && block.getWorld() == this.world
				&& player.isOnline() && !player.isDead() && player.getWorld() == this.world
				&& bPlayer.canBendIgnoreBindsCooldowns(this) && loadedBlock(block.getLocation()) != null
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
				&& !isRemoved() && !removing && !EarthAbility.getMovedEarth().containsKey(block) && isLava(block);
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
                    if (y < victim.getWorld().getMinHeight() || y >= victim.getWorld().getMaxHeight()
                            || !victim.getWorld().isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block cell = victim.getWorld().getBlockAt(x, y, z);
                    TempBlock lease = TEMP_LAVA_BLOCKS.get(cell);
                    if (lease != null && lease.isExposed() && cell.getType() == Material.LAVA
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
        if (victim.equals(player) || victim.isInvulnerable() || victim.hasMetadata("BendingImmunity")
                || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())
                || victim instanceof Player target && (!target.getWorld().getPVP() || !target.isOnline() || !player.canSee(target)
                || target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR
                || com.projectsevenhavens.command.Commands.invincible.contains(target.getName()))) {
            event.setCancelled(true);
            return;
        }
        if (BendingBoardManager.isTeammate(player, victim)) {
            event.setCancelled(true);
            return;
        }
        long now = getCurrentTick();
        lastContact.values().removeIf(tick -> now - tick >= 20);
        if (lastContact.putIfAbsent(victim.getUniqueId(), now) != null) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(Math.max(0, getConfig().getDouble("Abilities.Earth.LavaFlow.LavaDamage", 4)));
        new com.projectsevenhavens.firebending.util.FireDamageTimer(victim, player, this, true);
    }
	private static boolean isLavaFlowBlock(final Map<Block, TempBlock> map, final Block block) {
		TempBlock layer = map.get(block);
		return layer != null && layer.isExposed();
	}

	public static boolean removeBlock(final Block block) {
		TempBlock exposed = TempBlock.get(block);
		if (exposed == null || !exposed.isExposed() || !(exposed.getAbility().orElse(null) instanceof LavaFlow owner)
				|| !owner.affectedBlocks.contains(exposed)) return false;
		owner.restore(exposed);
		return true;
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
                    TempBlock cell = affectedBlocks.getFirst();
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
		return this.type == AbilityType.CLICK ? (this.makeLava ? this.clickLavaCooldown : this.clickLandCooldown) : this.shiftCooldown;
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
