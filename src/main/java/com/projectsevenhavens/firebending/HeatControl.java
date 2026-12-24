package com.projectsevenhavens.firebending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ThermalPulse;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.waterbending.WaterManipulation;

public class HeatControl extends FireAbility {

	public enum HeatControlType {
		COOK, EXTINGUISH, MELT, SOLIDIFY
	}

	private static final Material[] COOKABLE_MATERIALS = { Material.BEEF, Material.CHICKEN, Material.COD, Material.PORKCHOP, Material.POTATO, Material.RABBIT, Material.MUTTON, Material.SALMON, Material.KELP, Material.WET_SPONGE, Material.CHORUS_FRUIT, Material.STICK };

	private HeatControlType heatControlType;

	// HeatControl Cook variables.

	private long lastCookTick;
	private Material blockedOutput;
	@Attribute("CookDuration") @DayNightFactor(invert = true)
	private long cookInterval;

	// HeatControl Extinguish variables.
	@Attribute("Extinguish" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long extinguishCooldown;
	@Attribute("Extinguish" + Attribute.RADIUS) @DayNightFactor
	private double extinguishRadius;
	private static final List<BlockFace> SPONGE_NEIGHBORS = List.of(
			BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST);

	// HeatControl Melt variables.
	@Attribute("Melt" + Attribute.RANGE) @DayNightFactor
	private double meltRange;
	@Attribute("Melt" + Attribute.RADIUS) @DayNightFactor
	private double meltRadius;
	private static final Map<Block, TempBlock> MELTED_BLOCKS = new HashMap<>();

	// HeatControl Solidify variables.
	private int solidifyRadius;
	private long lastSolidifyTick = -1;
	private int cooledCells;
	private final World castWorld;
	private long solidifyRevertTime;
	@Attribute("Solidify" + Attribute.RADIUS) @DayNightFactor
	private double solidifyMaxRadius;
	@Attribute("Solidify" + Attribute.RANGE) @DayNightFactor
	private double solidifyRange;
	private boolean solidifyRevert;
	private boolean solidifying;
	private Location solidifyLocation;
	private Random randy;
    private boolean committed;
	private ThermalPulse heat;
	private EffectTravel.ToBlock cooling;
	private Block coolingTarget;

	public HeatControl(final Player player, final HeatControlType heatControlType) {
		super(player);
		castWorld = player == null ? null : player.getWorld();
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, HeatControl.class)
				|| getAbilities(HeatControl.class).size() >= 256) return;

		this.heatControlType = heatControlType;
		this.setFields();

		if (this.heatControlType == HeatControlType.COOK) {
			if (!canCookStack(player.getInventory().getItemInMainHand())) {
				this.remove();
				new HeatControl(player, HeatControlType.SOLIDIFY);
				return;
			}
			this.start(false);

		} else if (this.heatControlType == HeatControlType.EXTINGUISH) {
			if (this.bPlayer.isOnCooldown(this.getName() + "Extinguish")) {
				this.remove();
				return;
			}

			this.start(false);
			if (isStarted() && !isRemoved() && player.getWorld() == castWorld && bPlayer.canBend(this)) {
				// A tap can be released before the next progress tick.
				extinguishNearby();
			}

		} else if (this.heatControlType == HeatControlType.MELT) {
			if (!bPlayer.canBend(this)) return;
			start(false);
			if (!isStarted() || isRemoved()) return;
			if (ContactFields.aim(this, 0, ElementalPart.FLAME, this::commit) || isRemoved()) { remove(); return; }
			heat = new ThermalPulse(this, Math.min(32, meltRange));

		} else if (this.heatControlType == HeatControlType.SOLIDIFY) {
			if (!this.bPlayer.canBend(this)) {
				return;
			} else if (getLavaBlock(player, this.solidifyRange) == null) {
				this.remove();
				new HeatControl(player, HeatControlType.EXTINGUISH);
				return;
			}

			this.start(false);
		}

	}

	public void setFields() {
		if (this.heatControlType == HeatControlType.COOK) {
			this.lastCookTick = this.isStarted() ? this.getRunningTicks() : 0L;
			this.cookInterval = getConfig().getLong("Abilities.Fire.HeatControl.Cook.Interval");
		} else if (this.heatControlType == HeatControlType.EXTINGUISH) {
			this.extinguishCooldown = getConfig().getLong("Abilities.Fire.HeatControl.Extinguish.Cooldown");
			this.extinguishRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.HeatControl.Extinguish.Radius"), 0, 8);
		} else if (this.heatControlType == HeatControlType.MELT) {
			this.meltRange = getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Range");
			this.meltRadius = getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Radius");
		} else if (this.heatControlType == HeatControlType.SOLIDIFY) {
			this.solidifyRadius = 1;
			this.lastSolidifyTick = -1;
			this.solidifyMaxRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.HeatControl.Solidify.MaxRadius"), 1, 8);
			this.solidifyRange = getConfig().getDouble("Abilities.Fire.HeatControl.Solidify.Range");
			this.solidifyRevert = getConfig().getBoolean("Abilities.Fire.HeatControl.Solidify.Revert");
			this.solidifyRevertTime = getConfig().getLong("Abilities.Fire.HeatControl.Solidify.RevertTime");
			this.randy = new Random();
		}
	}

	@Override
	public void progress() {

		if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !this.bPlayer.canBend(this)
				|| !committed && getRunningTicks() > 2400) {
			this.remove();
			return;
		}

		if (this.heatControlType == HeatControlType.COOK) {

			if (!this.player.isSneaking()) {
				this.remove();
				return;
			}

			if (!canCookStack(this.player.getInventory().getItemInMainHand())) {
				this.remove();
				return;
			}

			final long tick = this.getRunningTicks();
			if (tick - this.lastCookTick > Math.max(1L, Math.round(this.cookInterval / 50.0))) {
				this.lastCookTick = tick;
				this.cook();
				return;
			}

			this.displayCookParticles();

		} else if (this.heatControlType == HeatControlType.MELT) {
			if (heat == null) { remove(); return; }
			var result = heat.advance(this, ElementalPart.FLAME, this::commit);
			if (result == ThermalPulse.Result.MOVING) return;
			try {
				if (result == ThermalPulse.Result.SURFACE) meltAimed(heat.surface().getLocation());
				else if (result == ThermalPulse.Result.MISS) meltAimed(heat.head());
			} finally { remove(); }

		} else if (this.heatControlType == HeatControlType.EXTINGUISH) {
			this.extinguishNearby();
			if (!this.player.isSneaking() && getRunningTicks() >= extinguishRadius) remove();

		} else if (this.heatControlType == HeatControlType.SOLIDIFY) {

			if (this.solidifyRadius >= this.solidifyMaxRadius || cooledCells >= 128) {
				this.remove();
				return;
			}

			if (!this.player.isSneaking()) {
				this.remove();
				return;
			}

			if (!this.solidifying) {
				this.solidifying = true;
			}

			final Location targetLocation = aimedThawCenter(player, Math.clamp(this.solidifyRange, 0, 32), false);
			if (targetLocation == null) { coolingTarget = null; return; }
			if (!targetLocation.getBlock().equals(coolingTarget)) {
				coolingTarget = targetLocation.getBlock();
				cooling = new EffectTravel.ToBlock(this, coolingTarget, 1);
			}
			if (!cooling.arrived()) {
				if (!cooling.advance(this)) { coolingTarget = null; return; }
				castWorld.spawnParticle(Particle.CLOUD, cooling.head(), 2, .04, .04, .04, .002);
				if (!cooling.arrived()) return;
			}

			this.resetLocation(targetLocation.getBlock().getLocation());
			final List<Location> area = new ArrayList<>();
			int r = this.solidifyRadius;
			for (int x = -r; x <= r; x++) {
				for (int z = -r; z <= r; z++) {
					for (int y = -r; y <= r; y++) {
						if (x*x + y*y + z*z < r*r) area.add(solidifyLocation.clone().add(x, y, z));
					}
				}
			}
			this.solidify(area);
		}

	}

	private void extinguishNearby() {
		if (player.getFireTicks() > 0) {
			if (!commit() || isRemoved() || player.getWorld() != castWorld) { remove(); return; }
			player.setFireTicks(0);
		}
		if (!Double.isFinite(this.extinguishRadius)) return;
		final Location center = this.player.getLocation();
		final World world = center.getWorld();
		final double radius = EffectTravel.reach(getRunningTicks(), 1, this.extinguishRadius);
		if (radius <= 0) return;
		final double rangeSquared = radius * radius;
		final Location min = center.clone().subtract(radius, radius, radius);
		final Location max = center.clone().add(radius, radius, radius);
		final int minY = Math.max(world.getMinHeight(), min.getBlockY());
		final int maxY = Math.min(world.getMaxHeight() - 1, max.getBlockY());
		int changed = 0;
		for (int x = min.getBlockX(); x <= max.getBlockX(); ++x) {
			for (int y = minY; y <= maxY; ++y) {
				for (int z = min.getBlockZ(); z <= max.getBlockZ(); ++z) {
					final double dx = x - center.getX();
					final double dy = y - center.getY();
					final double dz = z - center.getZ();
					if (dx * dx + dy * dy + dz * dz > rangeSquared || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
					final Block block = world.getBlockAt(x, y, z);
					final Material material = block.getType();
					final boolean fire = isFire(material);
					if ((!fire && material != Material.WET_SPONGE)
							|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) continue;
					final TempBlock temporary = TempBlock.get(block);
					if (fire) {
						// Only retire the exposed fire lease, not an unrelated layer at this coordinate.
						if (temporary != null && !sameFlame(block, temporary)) continue;
						if (!commit() || isRemoved() || player.getWorld() != world) { remove(); return; }
						if (TempBlock.get(block) != temporary || block.getType() != material
								|| temporary != null && !sameFlame(block, temporary)
								|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) continue;
						if (temporary == null) block.setType(Material.AIR);
						else if (!TempBlock.extinguishFire(block) && sameFlame(block, temporary)) {
							// A temporary flame over vegetation restores the plant, never bare air.
							temporary.revertBlock();
						}
						world.spawnParticle(Particle.SMOKE, block.getLocation().add(.5, .5, .5), 3, .1, .1, .1, 0);
					} else {
						if (temporary != null || !canDrySponge(block)) continue;
						if (!commit() || isRemoved() || player.getWorld() != world) { remove(); return; }
						if (TempBlock.isTempBlock(block) || block.getType() != Material.WET_SPONGE || !canDrySponge(block)) continue;
						dryWetBlocks(block, this, ThreadLocalRandom.current().nextInt(5) == 0);
					}
					if (++changed >= 128) return;
				}
			}
		}
	}

	private void meltAimed(Location center) {
		if (!Double.isFinite(meltRadius) || !Reaction.HEAT_THAWS_ICE.enabled() || isRemoved()) return;
		final World world = center.getWorld();
		final double radius = Math.clamp(meltRadius, 0, 6);
		final int extent = (int) Math.ceil(radius);
		for (int x = center.getBlockX() - extent; x <= center.getBlockX() + extent; x++) {
			for (int y = center.getBlockY() - extent; y <= center.getBlockY() + extent; y++) {
				for (int z = center.getBlockZ() - extent; z <= center.getBlockZ() + extent; z++) {
					final double dx = x - center.getX(), dy = y - center.getY(), dz = z - center.getZ();
					if (dx * dx + dy * dy + dz * dz > radius * radius || !canReadThaw(world, x, y, z)) continue;
					final Block block = world.getBlockAt(x, y, z);
					if (!TerrainReactions.frozen(block.getType()) || RegionProtection.isRegionProtected(this, block.getLocation())) continue;
					final TempBlock layer = TempBlock.get(block);
					if (layer != null && (layer.surface().matter() != ElementalPart.Matter.ICE
							|| !TerrainReactions.canChange(player, layer))) continue;
					final var before = block.getBlockData();
					if (!commit()) return;
					if (!player.isOnline() || player.isDead() || player.getWorld() != world) return;
					if (!canReadThaw(world, x, y, z) || !before.equals(block.getBlockData())
							|| TempBlock.get(block) != layer || layer != null && !layer.isExposed()
							|| RegionProtection.isRegionProtected(this, block.getLocation())) continue;
					melt(player, block);
				}
			}
		}
	}

	/** Melting can center on empty space. Cooling always requires a real block under the crosshair. */
	private static Location aimedThawCenter(final Player player, final double range, final boolean allowMiss) {
		if (!Double.isFinite(range)) return null;
		final Location eye = GeneralMethods.getBendingEye(player);
		final World world = eye.getWorld();
		if (!canReadThaw(world, eye.getBlockX(), eye.getBlockY(), eye.getBlockZ())) return null;
		if (range == 0) return allowMiss ? eye : null;
		final Vector direction = eye.getDirection();
		double reached = 0;
		int lastX = eye.getBlockX() >> 4, lastZ = eye.getBlockZ() >> 4;
		while (reached < range) {
			final double distance = Math.min(range, reached + .25);
			final Location sample = eye.clone().add(direction.clone().multiply(distance));
			final int x = sample.getBlockX(), z = sample.getBlockZ();
			final int chunkX = x >> 4, chunkZ = z >> 4;
			if (!canReadThaw(world, x, sample.getBlockY(), z) || chunkX != lastX && chunkZ != lastZ
					&& (!world.isChunkLoaded(lastX, chunkZ) || !world.isChunkLoaded(chunkX, lastZ))) break;
			lastX = chunkX;
			lastZ = chunkZ;
			reached = distance;
		}
		if (reached <= 0) return null;
		final var hit = world.rayTraceBlocks(eye, direction, reached, FluidCollisionMode.ALWAYS, false);
		if (hit != null && hit.getHitBlock() != null) return hit.getHitBlock().getLocation();
		return allowMiss && reached == range ? eye.clone().add(direction.multiply(range)) : null;
	}

	private static boolean canReadThaw(final World world, final int x, final int y, final int z) {
		return y >= world.getMinHeight() && y < world.getMaxHeight() && world.isChunkLoaded(x >> 4, z >> 4);
	}

	private static boolean canDrySponge(final Block block) {
		final World world = block.getWorld();
		for (final BlockFace face : SPONGE_NEIGHBORS) {
			final int y = block.getY() + face.getModY();
			if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
			final int x = block.getX() + face.getModX();
			final int z = block.getZ() + face.getModZ();
			// Don't load neighboring chunks to decide whether this sponge touches water.
			if (!world.isChunkLoaded(x >> 4, z >> 4) || isWater(world.getBlockAt(x, y, z))) return false;
		}
		return true;
	}

	@Override
	public void remove() {
		clearCookingWarning();
		if (!isRemoved() && committed && heatControlType == HeatControlType.EXTINGUISH) {
			bPlayer.addCooldown(getName() + "Extinguish", extinguishCooldown);
		}
		super.remove();
	}
	private boolean commit() {
		if (!committed) committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		return committed;
	}

	// Terrain shares one activation. Only cooking adds the configured Cell cost per item.
	private boolean payForCooking() {
		if (!commit()) return false;
		return com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Cell");
	}

	private void cook() {
		final var inventory = this.player.getInventory();
		final int held = inventory.getHeldItemSlot();
		final ItemStack[] seen = inventory.getStorageContents();
		final ItemStack input = seen[held];
		if (!canCookStack(input)) return;

		final ItemStack cooked = this.getCooked(input);
		final int capacity = Math.min(inventory.getMaxStackSize(), cooked.getMaxStackSize());
		if (cooked.getType().isAir() || capacity < 1) return;
		final ItemStack[] planned = seen.clone();
		if (input.getAmount() == 1) {
			planned[held] = null;
		} else {
			planned[held] = input.clone();
			planned[held].setAmount(input.getAmount() - 1);
		}

		int empty = -1;
		int merge = -1;
		for (int slot = 0; slot < planned.length; ++slot) {
			final ItemStack stack = planned[slot];
			if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
				if (empty < 0) empty = slot;
			} else if (stack.getAmount() < capacity && stack.isSimilar(cooked)) {
				merge = slot;
				break;
			}
		}
		if (merge >= 0) {
			planned[merge] = planned[merge].clone();
			planned[merge].setAmount(planned[merge].getAmount() + 1);
		} else if (empty >= 0) {
			planned[empty] = cooked;
		} else {
			if (blockedOutput != cooked.getType()) {
				blockedOutput = cooked.getType();
				String name = blockedOutput == Material.COOKED_BEEF ? "steak"
						: blockedOutput.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
				ChatUtil.sendActionBar(UiColors.WARNING + "No space for " + name + ".", player);
			}
			return;
		}

		if (inventory.getHeldItemSlot() != held || !Arrays.equals(seen, inventory.getStorageContents())) return;
		clearCookingWarning();
		if (!payForCooking()) {
			remove();
			return;
		}
		if (inventory.getHeldItemSlot() != held || !Arrays.equals(seen, inventory.getStorageContents())) return;
		inventory.setStorageContents(planned);
	}

	private void clearCookingWarning() {
		if (blockedOutput == null) return;
		blockedOutput = null;
		if (player.isOnline()) ChatUtil.sendActionBar("", player);
	}

	private static boolean canCookStack(final ItemStack stack) {
		return stack != null && isCookable(stack.getType()) && stack.getAmount() > 0
				&& stack.getAmount() <= stack.getMaxStackSize() && !stack.hasItemMeta();
	}

	private ItemStack getCooked(final ItemStack is) {
		ItemStack cooked = new ItemStack(Material.AIR);
		final Material material = is.getType();

		switch (material) {
			case BEEF:
				cooked = new ItemStack(Material.COOKED_BEEF);
				break;
			case COD:
				cooked = new ItemStack(Material.COOKED_COD);
				break;
			case CHICKEN:
				cooked = new ItemStack(Material.COOKED_CHICKEN);
				break;
			case PORKCHOP:
				cooked = new ItemStack(Material.COOKED_PORKCHOP);
				break;
			case POTATO:
				cooked = new ItemStack(Material.BAKED_POTATO);
				break;
			case MUTTON:
				cooked = new ItemStack(Material.COOKED_MUTTON);
				break;
			case RABBIT:
				cooked = new ItemStack(Material.COOKED_RABBIT);
				break;
			case SALMON:
				cooked = new ItemStack(Material.COOKED_SALMON);
				break;
			case KELP:
				cooked = new ItemStack(Material.DRIED_KELP);
				break;
			case CHORUS_FRUIT:
				cooked = new ItemStack(Material.POPPED_CHORUS_FRUIT);
				break;
			case WET_SPONGE:
				cooked = new ItemStack(Material.SPONGE);
				break;
			case STICK:
				cooked = bPlayer.canUseSubElement(SubElement.BLUE_FIRE) ? new ItemStack(Material.SOUL_TORCH) : new ItemStack(Material.TORCH);
			default:
				break;
		}

		return cooked;
	}

	public void displayCookParticles() {
		if (blockedOutput != null) {
			if (getRunningTicks() % 4 == 0) {
				Location ember = player.getLocation().add(0, .8, 0);
				ember.getWorld().spawnParticle(Particle.SMALL_FLAME, ember, 1, .12, .03, .12, .001);
			}
			return;
		}
		playFirebendingParticles(this.player.getLocation().clone().add(0, 1, 0), 3, 0.5, 0.5, 0.5);
		emitFirebendingLight(this.player.getLocation().clone().add(0, 1, 0));
		this.player.getWorld().spawnParticle(Particle.SMOKE, this.player.getLocation().clone().add(0, 1, 0), 2, 0.5, 0.5, 0.5, 0, null, true);
	}

	public static boolean isCookable(final Material material) {
		return Arrays.asList(COOKABLE_MATERIALS).contains(material);
	}

	public static boolean canBurn(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return true;
		}
		var passive = getAbility(HeatControl.class);
		if (passive == null || !passive.isEnabled() || !bPlayer.canBendPassive(passive) || !bPlayer.canUsePassive(passive)) {
			return true;
		}
		FireJet jet = getAbility(player, FireJet.class);
		if ("HeatControl".equalsIgnoreCase(bPlayer.getBoundAbilityName()) || jet != null && jet.isFlying()) {
			player.setFireTicks(-1);
			return false;
		} else if (player.getFireTicks() > 80) {
			player.setFireTicks(80);
		}
		return true;
	}

	public static void melt(final Player player, final Block block) {
		if (!Reaction.HEAT_THAWS_ICE.enabled() || player.getWorld() != block.getWorld() || !TempBlock.loaded(block)
				|| RegionProtection.isRegionProtected(player, block.getLocation(), "HeatControl")) return;
		TempBlock layer = TempBlock.get(block);
		if (layer != null) {
			if (TerrainReactions.canChange(player, layer)) TerrainReactions.releaseIce(layer);
			return;
		}
		if (TempBlock.hasRecoveryRecord(block)) return;

		if (TerrainReactions.frozen(block.getType()) && !TempBlock.isTempBlock(block) && WaterManipulation.canPhysicsChange(block)) {
			Material after = TerrainReactions.snow(block.getType()) ? Material.AIR : Material.WATER;
			boolean reusable = com.projectsevenhavens.waterbending.util.IceOrigin.isNatural(block);
			long lifetime = Math.clamp(getConfig().getLong("Abilities.Fire.HeatControl.Melt.RevertTime", 120000L), 50, 600000);
			TempBlock thaw = new TempBlock(block, after.createBlockData(), lifetime);
			if (!thaw.isExposed() || after.isAir() || !reusable) return;
			MELTED_BLOCKS.put(block, thaw);
			thaw.setRevertTask((Runnable) () -> MELTED_BLOCKS.remove(block, thaw));
		}
	}

	public void solidify(final List<Location> area) {
		if (lastSolidifyTick == getRunningTicks() || cooledCells >= 128 || isRemoved()
				|| player.getWorld() != castWorld) return;
		lastSolidifyTick = getRunningTicks();

		final List<Block> lava = new ArrayList<Block>();
		for (final Location l : area) {
			if (l.getWorld() == castWorld && canReadThaw(castWorld, l.getBlockX(), l.getBlockY(), l.getBlockZ())
					&& isLava(l.getBlock()) && !RegionProtection.isRegionProtected(this, l)
                    && (!TempBlock.isTempBlock(l.getBlock()) || LavaFlow.isLavaFlowBlock(l.getBlock()))) {
				lava.add(l.getBlock());
			}
		}

		if (lava.size() == 0) {
			this.solidifyRadius++;
			return;
		}

		final Block b = lava.get(this.randy.nextInt(lava.size()));
		final var originalLava = b.getBlockData().clone();

		final TempBlock previous = TempBlock.get(b);
		if (previous != null && !previous.isExposed()) return;
		if (!commit()) { remove(); return; }
		if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| !canReadThaw(castWorld, b.getX(), b.getY(), b.getZ()) || TempBlock.get(b) != previous
				|| !originalLava.equals(b.getBlockData()) || RegionProtection.isRegionProtected(this, b.getLocation())) return;
		cooledCells++;
		final Material tempRevertMaterial = Material.MAGMA_BLOCK;

		final TempBlock tempBlock;
		if (TempBlock.isTempBlock(b)) {
			tempBlock = TempBlock.get(b);
			tempBlock.setType(tempRevertMaterial);
		} else {
			tempBlock = new TempBlock(b, tempRevertMaterial.createBlockData(), this);
		}

		if (LavaFlow.isLavaFlowBlock(tempBlock.getBlock())) {
			new BukkitRunnable() {
				@Override
				public void run() {
					if (tempBlock.isExposed() && b.getType() == Material.MAGMA_BLOCK && LavaFlow.isLavaFlowBlock(b)) {
						tempBlock.getBlock().getWorld().spawnParticle(Particle.SMOKE, tempBlock.getBlock().getLocation().clone().add(0.5, 1, 0.5), 3, 0.1, 0.1, 0.1, 0.01, null, true);
						if (HeatControl.this.randy.nextInt(3) == 0) {
							tempBlock.getBlock().getWorld().playSound(tempBlock.getBlock().getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5F, 1);
						}

						LavaFlow.removeBlock(tempBlock.getBlock());
					}
				}
			}.runTaskLater(ProjectSevenHavens.plugin, 20);

			return;
		}

		new BukkitRunnable() {
			@Override
			public void run() {
				if (tempBlock != null) {
					if (tempBlock.isReverted() || tempBlock.forgetIfExternallyChanged()) return;
					if (!tempBlock.isExposed() || b.getType() != Material.MAGMA_BLOCK) {
						tempBlock.revertBlock();
						return;
					}
					if (RegionProtection.isRegionProtected(HeatControl.this, b.getLocation())) {
						tempBlock.revertBlock();
						return;
					}
					final boolean bool = ThreadLocalRandom.current().nextBoolean();
					if (HeatControl.this.solidifyRevert) {
						if (bool) {
							tempBlock.setType(Material.STONE);
						} else {
							tempBlock.setType(Material.COBBLESTONE);
						}
						com.projectsevenhavens.earthbending.EarthLayers.settled(tempBlock);
						tempBlock.setRevertTime(HeatControl.this.solidifyRevertTime);
					} else {
						final Material cooled = bool ? Material.STONE : Material.COBBLESTONE;
						if (!tempBlock.commitUnscheduledReplacement(originalLava, cooled.createBlockData())) {
							if (tempBlock.isExposed()) tempBlock.revertBlock();
							return;
						}
					}

					tempBlock.getBlock().getWorld().spawnParticle(Particle.SMOKE, tempBlock.getBlock().getLocation().clone().add(0.5, 1, 0.5), 3, 0.1, 0.1, 0.1, 0.01, null, true);
					if (HeatControl.this.randy.nextInt(3) == 0) {
						tempBlock.getBlock().getWorld().playSound(tempBlock.getBlock().getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5F, 1);
					}
				}
			}
		}.runTaskLater(ProjectSevenHavens.plugin, 20);
	}

	public void resetLocation(final Location loc) {
		if (this.solidifyLocation == null) {
			this.solidifyLocation = loc;
			return;
		}

		if (!loc.equals(this.solidifyLocation)) {
			this.solidifyRadius = 1;
			this.solidifyLocation = loc;
		}
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		if (this.heatControlType != null) {
			return this.heatControlType.equals(HeatControlType.COOK);
		} else {
			return false;
		}
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public String getName() {
		return "HeatControl";
	}

	@Override
	public Location getLocation() {
		if (heat != null) return heat.head();
		if (cooling != null && coolingTarget != null) return cooling.head();
		return this.player.getLocation();
	}

	public static Block getLavaBlock(final Player player, final double range) {
		if (range <= 0) return null;
		Location aim = aimedThawCenter(player, Math.clamp(range, 0, 32), false);
		Block block = aim == null ? null : aim.getBlock();
		return block != null && isLava(block) && (!TempBlock.isTempBlock(block) || LavaFlow.isLavaFlowBlock(block))
				&& !GeneralMethods.isRegionProtectedFromBuild(player, block.getLocation()) ? block : null;
	}
	public static Collection<TempBlock> getMeltedBlocks() {
		return MELTED_BLOCKS.values();

	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return heatControlType == HeatControlType.MELT ? ElementalPart.FLAME : ElementalPart.NONE;
    }
}
