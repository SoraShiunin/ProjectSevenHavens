package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final double[] thawPlan = new double[2];
	private EffectTravel.ToBlock cooling;
	private Block coolingTarget;

	public HeatControl(final Player player, final HeatControlType heatControlType) {
		super(player);
		castWorld = player == null ? null : player.getWorld();
		var decision705 = BloodGate.HeatControl_HeatControl_decision1.observe(bPlayer == null);
		if (decision705.probe == 2) decision705 = decision705.observe(bPlayer.canBend(this));
		if (decision705.probe == 3) decision705 = decision705.observe(hasAbility(player, HeatControl.class));
		if (decision705.probe == 4) decision705 = decision705.observe(BloodRules.flamefront_open(true, getAbilities(HeatControl.class).size()));
		if (decision705.accept()) return;

		this.heatControlType = heatControlType;
		this.setFields();

		if (heatControlType == null) return;
		var gate1298 = BloodGate.HeatControl_HeatControl_gate1.observe(heatControlType == HeatControlType.SOLIDIFY);
		if (gate1298.probe == 2) gate1298 = gate1298.observe(bPlayer.canBend(this));
		if (gate1298.accept()) return;
		boolean available = switch (heatControlType) {
			case COOK -> canCookStack(player.getInventory().getItemInMainHand());
			case EXTINGUISH -> !bPlayer.isOnCooldown(getName() + "Extinguish");
			case MELT -> bPlayer.canBend(this);
			case SOLIDIFY -> getLavaBlock(player, solidifyRange) != null;
		};
		switch (BloodRules.oven_start(heatControlType.ordinal(), available)) {
			case 0, 3 -> start(false);
			case 1 -> {
				start(false);
				var effectGate227 = BloodGate.HeatControl_HeatControl_effect1.observe(isStarted());
				if (effectGate227.probe == 2) effectGate227 = effectGate227.observe(isRemoved());
				if (effectGate227.probe == 3) effectGate227 = effectGate227.observe(player.getWorld() == castWorld);
				if (effectGate227.probe == 4) effectGate227 = effectGate227.observe(bPlayer.canBend(this));
				if (effectGate227.accept()) extinguishNearby();
			}
			case 2 -> {
				start(false);
				var gate1299 = BloodGate.HeatControl_HeatControl_gate2.observe(isStarted());
				if (gate1299.probe == 2) gate1299 = gate1299.observe(isRemoved());
				if (gate1299.accept()) return;
				var gate1300 = BloodGate.HeatControl_HeatControl_gate3.observe(ContactFields.aim(this, 0, ElementalPart.FLAME, this::commit));
				if (gate1300.probe == 2) gate1300 = gate1300.observe(isRemoved());
				if (gate1300.accept()) { remove(); return; }
				heat = new ThermalPulse(this, BloodRules.flamefront_limit(2, meltRange));
			}
			case 4 -> { remove(); new HeatControl(player, HeatControlType.SOLIDIFY); }
			case 5 -> remove();
			case 6 -> { remove(); new HeatControl(player, HeatControlType.EXTINGUISH); }
		}

	}

	public void setFields() {
		if (this.heatControlType == HeatControlType.COOK) {
			this.lastCookTick = this.isStarted() ? this.getRunningTicks() : 0L;
			this.cookInterval = getConfig().getLong("Abilities.Fire.HeatControl.Cook.Interval");
		} else if (this.heatControlType == HeatControlType.EXTINGUISH) {
			this.extinguishCooldown = getConfig().getLong("Abilities.Fire.HeatControl.Extinguish.Cooldown");
			this.extinguishRadius = BloodRules.flamefront_limit(1, getConfig().getDouble("Abilities.Fire.HeatControl.Extinguish.Radius"));
		} else if (this.heatControlType == HeatControlType.MELT) {
			this.meltRange = getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Range");
			this.meltRadius = getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Radius");
		} else if (this.heatControlType == HeatControlType.SOLIDIFY) {
			this.solidifyRadius = 1;
			this.lastSolidifyTick = -1;
			this.solidifyMaxRadius = BloodRules.flamefront_limit(3, getConfig().getDouble("Abilities.Fire.HeatControl.Solidify.MaxRadius"));
			this.solidifyRange = getConfig().getDouble("Abilities.Fire.HeatControl.Solidify.Range");
			this.solidifyRevert = getConfig().getBoolean("Abilities.Fire.HeatControl.Solidify.Revert");
			this.solidifyRevertTime = getConfig().getLong("Abilities.Fire.HeatControl.Solidify.RevertTime");
			this.randy = new Random();
		}
	}

	@Override
	public void progress() {

		var gate1301 = BloodGate.HeatControl_progress_gate1.observe(player.isOnline());
		if (gate1301.probe == 2) gate1301 = gate1301.observe(player.isDead());
		if (gate1301.probe == 3) gate1301 = gate1301.observe(player.getWorld() != castWorld);
		if (gate1301.probe == 4) gate1301 = gate1301.observe(this.bPlayer.canBend(this));
		if (gate1301.accept()) {
			remove();
			return;
		}
		boolean cooking = heatControlType == HeatControlType.COOK;
		var decision706 = BloodGate.HeatControl_progress_decision1.observe(cooking);
		if (decision706.probe == 2) decision706 = decision706.observe(heatControlType == HeatControlType.SOLIDIFY);
		if (decision706.probe == 3) decision706 = decision706.observe(player.isSneaking());
		boolean held = decision706.accept();
		long tick = getRunningTicks();
		int phase = BloodRules.flamefront_heat(heatControlType == null ? -1 : heatControlType.ordinal(), committed, tick,
				held, cooking && held && canCookStack(player.getInventory().getItemInMainHand()),
				lastCookTick, cookInterval, heat != null, solidifyRadius, solidifyMaxRadius, cooledCells);
		if (phase < 0) { remove(); return; }
		if (phase == 1) {
			displayCookParticles();
		} else if (phase == 2) {
			lastCookTick = tick;
			cook();
		} else if (phase == 3) {
			var result = heat.advance(this, ElementalPart.FLAME, this::commit);
			int impact = BloodRules.oven_impact(result.ordinal(), meltRadius, thawPlan);
			if (impact == 0) return;
			try {
				if (impact == 1) meltAimed(heat.surface().getLocation());
				else if (impact == 2) meltAimed(heat.head());
			} finally { remove(); }

		} else if (phase == 4) {
			this.extinguishNearby();
			if (BloodRules.flamefront_release(this.player.isSneaking(), getRunningTicks(), extinguishRadius)) remove();

		} else if (phase == 5) {
			solidifying = true;
			final Location targetLocation = aimedThawCenter(player, BloodRules.finalcoal_lava_range(this.solidifyRange, false), false);
			var decision707 = BloodGate.HeatControl_progress_decision2.observe(targetLocation != null);
			if (decision707.probe == 2) decision707 = decision707.observe(targetLocation.getBlock().equals(coolingTarget));
			boolean same = decision707.accept();
			int flight = BloodRules.oven_flight(targetLocation != null, same, same && cooling.arrived(), false);
			if (flight < 0) { coolingTarget = null; return; }
			if (flight == 1) {
				coolingTarget = targetLocation.getBlock();
				cooling = new EffectTravel.ToBlock(this, coolingTarget, 1);
				flight = BloodRules.oven_flight(true, true, cooling.arrived(), false);
			}
			if (flight == 2) {
				if (!cooling.advance(this)) { coolingTarget = null; return; }
				castWorld.spawnParticle(Particle.CLOUD, cooling.head(), 2, .04, .04, .04, .002);
				if (BloodRules.oven_flight(true, true, cooling.arrived(), true) == 0) return;
			}

			this.resetLocation(targetLocation.getBlock().getLocation());
			final List<Location> area = new ArrayList<>();
			int r = this.solidifyRadius;
			int side = 2 * r + 1;
			int[] offsets = new int[3 * side * side * side];
			int count = BloodRules.fire_open_sphere(r, offsets);
			for (int i = 0; i < count; i += 3)
				area.add(solidifyLocation.clone().add(offsets[i], offsets[i + 2], offsets[i + 1]));
			this.solidify(area);
		}

	}

	private void extinguishNearby() {
		if (player.getFireTicks() > 0) {
			var gate1302 = BloodGate.HeatControl_extinguishNearby_gate1.observe(commit());
			if (gate1302.probe == 2) gate1302 = gate1302.observe(isRemoved());
			if (gate1302.probe == 3) gate1302 = gate1302.observe(player.getWorld() != castWorld);
			if (gate1302.accept()) { remove(); return; }
			player.setFireTicks(0);
		}
		if (!Double.isFinite(this.extinguishRadius)) return;
		final Location center = this.player.getLocation();
		final World world = center.getWorld();
		int[] cells = new int[4 + 3 * 256], bounds = new int[6];
		final double radius = BloodRules.oven_wave(getRunningTicks(), extinguishRadius, center.getX(),
				center.getY(), center.getZ(), world.getMinHeight(), world.getMaxHeight(), cells, bounds);
		if (radius <= 0) return;
		int minY = bounds[0], minZ = bounds[1], maxX = bounds[2], maxY = bounds[3], maxZ = bounds[4];
		int changed = 0;
		while (cells[3] == 0) {
			int end = BloodRules.blaze_cells(center.getX(), center.getY(), center.getZ(), radius,
					minY, minZ, maxX, maxY, maxZ, cells);
			for (int i = 4; i < end; i += 3) {
				int x = cells[i], y = cells[i+1], z = cells[i+2];
				if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
				final Block block = world.getBlockAt(x, y, z);
				final Material material = block.getType();
				final boolean fire = isFire(material);
				var gate1303 = BloodGate.HeatControl_extinguishNearby_gate2.observe(fire);
				if (gate1303.probe == 2) gate1303 = gate1303.observe(material != Material.WET_SPONGE);
				if (gate1303.probe == 3) gate1303 = gate1303.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
				if (gate1303.accept()) continue;
				final TempBlock temporary = TempBlock.get(block);
				if (temporary == null && TempBlock.hasRecoveryRecord(block)) continue;
				if (fire) {
					// Only retire the exposed fire lease, not an unrelated layer at this coordinate.
					var liveBranch458 = BloodGate.HeatControl_extinguishNearby_branch1.observe(temporary != null);
					if (liveBranch458.probe == 2) liveBranch458 = liveBranch458.observe(sameFlame(block, temporary));
					if (liveBranch458.accept()) continue;
					var gate1304 = BloodGate.HeatControl_extinguishNearby_gate3.observe(commit());
					if (gate1304.probe == 2) gate1304 = gate1304.observe(isRemoved());
					if (gate1304.probe == 3) gate1304 = gate1304.observe(player.getWorld() != world);
					if (gate1304.accept()) { remove(); return; }
					var gate1305 = BloodGate.HeatControl_extinguishNearby_gate4.observe(TempBlock.get(block) != temporary);
					if (gate1305.probe == 2) gate1305 = gate1305.observe(block.getType() != material);
					if (gate1305.probe == 3) gate1305 = gate1305.observe(temporary != null);
					if (gate1305.probe == 4) gate1305 = gate1305.observe(sameFlame(block, temporary));
					if (gate1305.probe == 5) gate1305 = gate1305.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
					if (gate1305.accept() || (temporary == null && TempBlock.hasRecoveryRecord(block))) continue;
					if (temporary == null) block.setType(Material.AIR);
					else {
						var liveBranch459 = BloodGate.HeatControl_extinguishNearby_branch2.observe(TempBlock.extinguishFire(block));
						if (liveBranch459.probe == 2) liveBranch459 = liveBranch459.observe(sameFlame(block, temporary));
						if (liveBranch459.accept()) {
						// A temporary flame over vegetation restores the plant, never bare air.
						temporary.revertBlock();
					}
					}
					world.spawnParticle(Particle.SMOKE, block.getLocation().add(.5, .5, .5), 3, .1, .1, .1, 0);
				} else {
					var gate1306 = BloodGate.HeatControl_extinguishNearby_gate5.observe(temporary != null);
					if (gate1306.probe == 2) gate1306 = gate1306.observe(canDrySponge(block));
					if (gate1306.accept()) continue;
					var gate1307 = BloodGate.HeatControl_extinguishNearby_gate6.observe(commit());
					if (gate1307.probe == 2) gate1307 = gate1307.observe(isRemoved());
					if (gate1307.probe == 3) gate1307 = gate1307.observe(player.getWorld() != world);
					if (gate1307.accept()) { remove(); return; }
					var gate1308 = BloodGate.HeatControl_extinguishNearby_gate7.observe(TempBlock.isTempBlock(block));
					if (gate1308.probe == 2) gate1308 = gate1308.observe(block.getType() != Material.WET_SPONGE);
					if (gate1308.probe == 3) gate1308 = gate1308.observe(canDrySponge(block));
					if (gate1308.accept()) continue;
					dryWetBlocks(block, this, ThreadLocalRandom.current().nextInt(5) == 0);
				}
				if (++changed >= bounds[5]) return;
			}
		}
	}

	private void meltAimed(Location center) {
		var gate1309 = BloodGate.HeatControl_meltAimed_gate1.observe(Double.isFinite(meltRadius));
		if (gate1309.probe == 2) gate1309 = gate1309.observe(Reaction.HEAT_THAWS_ICE.enabled());
		if (gate1309.probe == 3) gate1309 = gate1309.observe(isRemoved());
		if (gate1309.accept()) return;
		final World world = center.getWorld();
		final double radius = thawPlan[0];
		int[] cells = new int[4 + 3 * 256], bounds = new int[5];
		if (!BloodRules.flamefront_bounds(center.getBlockX(), center.getBlockY(), center.getBlockZ(),
				(int) thawPlan[1], cells, bounds)) return;
		int minY = bounds[0], minZ = bounds[1], maxX = bounds[2], maxY = bounds[3], maxZ = bounds[4];
		while (cells[3] == 0) {
			int end = BloodRules.blaze_cells(center.getX(), center.getY(), center.getZ(), radius,
					minY, minZ, maxX, maxY, maxZ, cells);
			for (int i = 4; i < end; i += 3) {
				int x = cells[i], y = cells[i+1], z = cells[i+2];
				if (!canReadThaw(world, x, y, z)) continue;
				final Block block = world.getBlockAt(x, y, z);
				var gate1310 = BloodGate.HeatControl_meltAimed_gate2.observe(TerrainReactions.frozen(block.getType()));
				if (gate1310.probe == 2) gate1310 = gate1310.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
				if (gate1310.accept()) continue;
				final TempBlock layer = TempBlock.get(block);
				var gate1311 = BloodGate.HeatControl_meltAimed_gate3.observe(layer != null);
				if (gate1311.probe == 2) gate1311 = gate1311.observe(layer.surface().matter() != ElementalPart.Matter.ICE);
				if (gate1311.probe == 3) gate1311 = gate1311.observe(TerrainReactions.canChange(player, layer));
				if (gate1311.accept()) continue;
				if (layer == null && !canMeltUnclaimed(block)) continue;
				final var before = block.getBlockData();
				if (!commit()) return;
				var gate1312 = BloodGate.HeatControl_meltAimed_gate4.observe(player.isOnline());
				if (gate1312.probe == 2) gate1312 = gate1312.observe(player.isDead());
				if (gate1312.probe == 3) gate1312 = gate1312.observe(player.getWorld() != world);
				if (gate1312.accept()) return;
				var gate1313 = BloodGate.HeatControl_meltAimed_gate5.observe(canReadThaw(world, x, y, z));
				if (gate1313.probe == 2) gate1313 = gate1313.observe(before.equals(block.getBlockData()));
				if (gate1313.probe == 3) gate1313 = gate1313.observe(TempBlock.get(block) != layer);
				if (gate1313.probe == 4) gate1313 = gate1313.observe(layer != null);
				if (gate1313.probe == 5) gate1313 = gate1313.observe(layer.isExposed());
				if (gate1313.probe == 6) gate1313 = gate1313.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
				if (gate1313.accept()) continue;
				melt(player, block);
			}
		}
	}

	/** Melting can center on empty space. Cooling always requires a real block under the crosshair. */
	private static Location aimedThawCenter(final Player player, final double range, final boolean allowMiss) {
		var gate1314 = BloodGate.HeatControl_aimedThawCenter_gate1.observe(range < 0);
		if (gate1314.probe == 2) gate1314 = gate1314.observe(Double.isFinite(range));
		if (gate1314.accept()) return null;
		final Location eye = GeneralMethods.getBendingEye(player);
		final World world = eye.getWorld();
		if (!canReadThaw(world, eye.getBlockX(), eye.getBlockY(), eye.getBlockZ())) return null;
		if (range == 0) return allowMiss ? eye : null;
		final Vector direction = eye.getDirection();
		int reached = -1;
		double[] ray = new double[128 * 4];
		int end = BloodRules.blaze_aim(eye.getX(), eye.getY(), eye.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), range, ray);
		int[] probes = new int[end / 4 * 5];
		for (int i = 0, k = 0; i < end; i += 4, k += 5) {
			probes[k] = Location.locToBlock(ray[i+1]);
			probes[k+1] = Location.locToBlock(ray[i+2]);
			probes[k+2] = Location.locToBlock(ray[i+3]);
		}
		int limit = BloodRules.finalcoal_thaw(eye.getBlockX(), eye.getBlockZ(),
				world.getMinHeight(), world.getMaxHeight(), range, allowMiss, ray, probes);
		for (int k = 0, i = 0; k < limit; k += 5, i += 4) {
			int cx = probes[k], cz = probes[k+1];
			var gate1315 = BloodGate.HeatControl_aimedThawCenter_gate2.observe(world.isChunkLoaded(cx, cz));
			if (gate1315.probe == 2) gate1315 = gate1315.observe(probes[k+2] != 0);
			if (gate1315.probe == 3) gate1315 = gate1315.observe(world.isChunkLoaded(probes[k+3], cz));
			if (gate1315.probe == 4) gate1315 = gate1315.observe(world.isChunkLoaded(cx, probes[k+4]));
			if (gate1315.accept()) break;
			reached = i;
		}
		if (reached < 0) return null;
		final var hit = world.rayTraceBlocks(eye, direction, ray[reached], FluidCollisionMode.ALWAYS, false);
		var gate1316 = BloodGate.HeatControl_aimedThawCenter_gate3.observe(hit != null);
		if (gate1316.probe == 2) gate1316 = gate1316.observe(hit.getHitBlock() != null);
		if (gate1316.accept()) return hit.getHitBlock().getLocation();
		return ray[reached + 1] != 0 ? eye.clone().add(direction.multiply(range)) : null;
	}

	private static boolean canReadThaw(final World world, final int x, final int y, final int z) {
		var policy = BloodGate.HeatControl_canReadThaw;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> y >= world.getMinHeight();
		        case 2 -> y < world.getMaxHeight();
		        case 3 -> world.isChunkLoaded(x >> 4, z >> 4);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean canDrySponge(final Block block) {
		final World world = block.getWorld();
		int[] cells = new int[18];
		int end = BloodRules.flamefront_sponge(block.getX(), block.getY(), block.getZ(),
				world.getMinHeight(), world.getMaxHeight(), cells);
		for (int i = 0; i < end; i += 3) {
			int x = cells[i], y = cells[i+1], z = cells[i+2];
			// Don't load neighboring chunks to decide whether this sponge touches water.
			var liveBranch460 = BloodGate.HeatControl_canDrySponge_branch1.observe(world.isChunkLoaded(x >> 4, z >> 4));
			if (liveBranch460.probe == 2) liveBranch460 = liveBranch460.observe(isWater(world.getBlockAt(x, y, z)));
			if (liveBranch460.accept()) return false;
		}
		return true;
	}

	@Override
	public void remove() {
		clearCookingWarning();
		if (BloodRules.flamefront_recover(isRemoved(), committed, heatControlType == HeatControlType.EXTINGUISH)) {
			bPlayer.addCooldown(getName() + "Extinguish", extinguishCooldown);
		}
		super.remove();
	}
	private boolean commit() {
		var policy = BloodGate.HeatControl_commit;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> committed;
		        case 2 -> debit(false);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean debit(boolean cooking) {
		int actions = BloodRules.oven_debit(committed, cooking);
		if ((actions & 1) != 0) committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		var decision708 = BloodGate.HeatControl_debit_decision1.observe(committed);
		if (decision708.probe == 2) decision708 = decision708.observe((actions & 2) == 0);
		if (decision708.probe == 3) decision708 = decision708.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Cell"));
		return decision708.accept();
	}

	private boolean payForCooking() {
		return debit(true);
	}

	private void cook() {
		final var inventory = this.player.getInventory();
		final int held = inventory.getHeldItemSlot();
		final ItemStack[] seen = inventory.getStorageContents();
		final ItemStack input = seen[held];
		if (!canCookStack(input)) return;

		final ItemStack cooked = this.getCooked(input);
		final int capacity = Math.min(inventory.getMaxStackSize(), cooked.getMaxStackSize());
		var gate1317 = BloodGate.HeatControl_cook_gate1.observe(cooked.getType().isAir());
		if (gate1317.probe == 2) gate1317 = gate1317.observe(capacity < 1);
		if (gate1317.accept()) return;
		int[] slots = new int[seen.length], additions = new int[seen.length];
		for (int i = 0; i < seen.length; ++i) {
			ItemStack stack = seen[i];
			var effectGate228 = BloodGate.HeatControl_cook_effect1.observe(i != held);
			if (effectGate228.probe == 2) effectGate228 = effectGate228.observe(stack != null);
			if (effectGate228.probe == 3) effectGate228 = effectGate228.observe(stack.getType().isAir());
			if (effectGate228.probe == 4) effectGate228 = effectGate228.observe(stack.getAmount() > 0);
			if (effectGate228.accept())
				slots[i] = stack.getAmount() < capacity && stack.isSimilar(cooked) ? stack.getAmount() : -1;
		}
		int remaining = BloodRules.flamefront_cook(held, input.getAmount(), capacity, blockedOutput == cooked.getType(), slots, additions);
		if (remaining < 0) {
			if (remaining == -1) {
				blockedOutput = cooked.getType();
				String name = blockedOutput == Material.COOKED_BEEF ? "steak"
						: blockedOutput.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
				ChatUtil.sendActionBar(UiColors.WARNING + "No space for " + name + ".", player);
			}
			return;
		}

		final ItemStack[] planned = seen.clone();
		planned[held] = remaining == 0 ? null : input.clone();
		if (remaining > 0) planned[held].setAmount(remaining);
		for (int i = 0; i < planned.length; ++i) {
			if (additions[i] == 0) continue;
			planned[i] = additions[i] < 0 ? cooked : planned[i].clone();
			planned[i].setAmount(Math.abs(additions[i]));
		}

		var gate1318 = BloodGate.HeatControl_cook_gate2.observe(inventory.getHeldItemSlot() != held);
		if (gate1318.probe == 2) gate1318 = gate1318.observe(Arrays.equals(seen, inventory.getStorageContents()));
		if (gate1318.accept()) return;
		clearCookingWarning();
		if (!payForCooking()) {
			remove();
			return;
		}
		var gate1319 = BloodGate.HeatControl_cook_gate3.observe(inventory.getHeldItemSlot() != held);
		if (gate1319.probe == 2) gate1319 = gate1319.observe(Arrays.equals(seen, inventory.getStorageContents()));
		if (gate1319.accept()) return;
		inventory.setStorageContents(planned);
	}

	private void clearCookingWarning() {
		if (blockedOutput == null) return;
		blockedOutput = null;
		if (player.isOnline()) ChatUtil.sendActionBar("", player);
	}

	private static boolean canCookStack(final ItemStack stack) {
		var decision709 = BloodGate.HeatControl_canCookStack_decision1.observe(stack != null);
		if (decision709.probe == 2) decision709 = decision709.observe(isCookable(stack.getType()));
		if (decision709.probe == 3) decision709 = decision709.observe(BloodRules.flamefront_stack(stack.getAmount(), stack.getMaxStackSize()));
		if (decision709.probe == 4) decision709 = decision709.observe(stack.hasItemMeta());
		return decision709.accept();
	}

	private static final Material[] PRODUCTS = {
		Material.BAKED_POTATO, Material.COOKED_BEEF, Material.COOKED_CHICKEN, Material.COOKED_COD,
		Material.COOKED_MUTTON, Material.COOKED_PORKCHOP, Material.COOKED_RABBIT, Material.COOKED_SALMON,
		Material.DRIED_KELP, Material.POPPED_CHORUS_FRUIT, Material.SOUL_TORCH, Material.SPONGE, Material.TORCH
	};

	private ItemStack getCooked(final ItemStack is) {
		Material input = is.getType();
		int product = BloodRules.oven_recipe(Arrays.asList(COOKABLE_MATERIALS).indexOf(input),
				input == Material.STICK && bPlayer.canUseSubElement(SubElement.BLUE_FIRE));
		return new ItemStack(product < 0 ? Material.AIR : PRODUCTS[product]);
	}

	public void displayCookParticles() {
		int display = BloodRules.flamefront_smoke(blockedOutput != null, getRunningTicks());
		if (display != 2) {
			if (display == 1) {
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
		var gate1320 = BloodGate.HeatControl_canBurn_gate1.observe(passive == null);
		if (gate1320.probe == 2) gate1320 = gate1320.observe(passive.isEnabled());
		if (gate1320.probe == 3) gate1320 = gate1320.observe(bPlayer.canBendPassive(passive));
		if (gate1320.probe == 4) gate1320 = gate1320.observe(bPlayer.canUsePassive(passive));
		if (gate1320.accept()) {
			return true;
		}
		FireJet jet = getAbility(player, FireJet.class);
		int burn = BloodRules.blaze_immunity("HeatControl".equalsIgnoreCase(bPlayer.getBoundAbilityName()),
				jet != null && jet.isFlying(), player.getFireTicks());
		if (burn != 0) player.setFireTicks(burn);
		return burn >= 0;
	}

	private static boolean canMeltUnclaimed(final Block block) {
		if (TempBlock.hasRecoveryRecord(block)) return false;
		var gate1322 = BloodGate.HeatControl_melt_gate2.observe(TerrainReactions.frozen(block.getType()));
		if (gate1322.probe == 2) gate1322 = gate1322.observe(TempBlock.isTempBlock(block));
		if (gate1322.probe == 3) gate1322 = gate1322.observe(WaterManipulation.canPhysicsChange(block));
		return gate1322.accept();
	}

	public static void melt(final Player player, final Block block) {
		var gate1321 = BloodGate.HeatControl_melt_gate1.observe(Reaction.HEAT_THAWS_ICE.enabled());
		if (gate1321.probe == 2) gate1321 = gate1321.observe(player.getWorld() != block.getWorld());
		if (gate1321.probe == 3) gate1321 = gate1321.observe(TempBlock.loaded(block));
		if (gate1321.probe == 4) gate1321 = gate1321.observe(RegionProtection.isRegionProtected(player, block.getLocation(), "HeatControl"));
		if (gate1321.accept()) return;
		TempBlock layer = TempBlock.get(block);
		if (layer != null) {
			if (TerrainReactions.canChange(player, layer)) TerrainReactions.releaseIce(layer);
			return;
		}
		if (canMeltUnclaimed(block)) {
			long[] clock = new long[1];
			int thawing = BloodRules.flamefront_thaw(TerrainReactions.snow(block.getType()),
					block.getWorld().getEnvironment() == World.Environment.NETHER,
					com.projectsevenhavens.waterbending.util.IceOrigin.isNatural(block),
					getConfig().getLong("Abilities.Fire.HeatControl.Melt.RevertTime", BloodTuning.Read_Fire_HeatControl_Melt_RevertTime), clock);
			TempBlock thaw = thawing == 0 ? new TempBlock(block, Material.AIR.createBlockData(), clock[0])
					: TempBlock.thawedWater(block, clock[0], null);
			var gate1323 = BloodGate.HeatControl_melt_gate3.observe(thaw.isExposed());
			if (gate1323.probe == 2) gate1323 = gate1323.observe(thawing != 2);
			if (gate1323.accept()) return;
			MELTED_BLOCKS.put(block, thaw);
			thaw.setRevertTask((Runnable) () -> MELTED_BLOCKS.remove(block, thaw));
		}
	}

	/** Region callbacks can replace a candidate or cover its lava layer before we use it. */
	private boolean canSolidify(final Block block, final TempBlock previous) {
		if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| block.getWorld() != castWorld || !TempBlock.loaded(block) || !isLava(block)
				|| TempBlock.get(block) != previous) return false;
		var liveBranch461 = BloodGate.HeatControl_solidify_branch1.observe(previous != null);
		if (liveBranch461.probe == 2) liveBranch461 = liveBranch461.observe(previous.isExposed());
		if (liveBranch461.accept()) return false;
		return previous == null ? !TempBlock.hasRecoveryRecord(block) : LavaFlow.isLavaFlowBlock(block);
	}

	public void solidify(final List<Location> area) {
		var decision710 = BloodGate.HeatControl_solidify_decision1.observe(BloodRules.oven_cool(0, getRunningTicks(), lastSolidifyTick, solidifyRadius, cooledCells) < 0);
		if (decision710.probe == 2) decision710 = decision710.observe(isRemoved());
		if (decision710.probe == 3) decision710 = decision710.observe(player.getWorld() != castWorld);
		if (decision710.accept()) return;
		lastSolidifyTick = getRunningTicks();

		final List<Block> lava = new ArrayList<Block>();
		for (final Location l : area) {
			var gate1324 = BloodGate.HeatControl_solidify_gate1.observe(l.getWorld() == castWorld);
			if (gate1324.probe == 2) gate1324 = gate1324.observe(canReadThaw(castWorld, l.getBlockX(), l.getBlockY(), l.getBlockZ()));
			if (gate1324.probe == 3) gate1324 = gate1324.observe(isLava(l.getBlock()));
			if (gate1324.probe == 4) gate1324 = gate1324.observe(RegionProtection.isRegionProtected(this, l));
			if (gate1324.probe == 5) gate1324 = gate1324.observe(TempBlock.isTempBlock(l.getBlock()));
			if (gate1324.probe == 6) gate1324 = gate1324.observe(LavaFlow.isLavaFlowBlock(l.getBlock()));
			if (gate1324.accept() && (TempBlock.isTempBlock(l.getBlock()) || !TempBlock.hasRecoveryRecord(l.getBlock()))) {
				lava.add(l.getBlock());
			}
		}

		if (lava.size() == 0) {
			solidifyRadius = BloodRules.oven_cool(1, getRunningTicks(), lastSolidifyTick, solidifyRadius, cooledCells);
			return;
		}

		final Block b = lava.get(this.randy.nextInt(lava.size()));
		final TempBlock previous = TempBlock.get(b);
		if (!canSolidify(b, previous)) return;
		final var originalLava = b.getBlockData().clone();
		final var magma = Material.MAGMA_BLOCK.createBlockData();
		if (TempBlock.occupied(b, magma)) return;
		if (!commit()) { remove(); return; }
		var gate1325 = BloodGate.HeatControl_solidify_gate2.observe(isRemoved());
		if (gate1325.probe == 2) gate1325 = gate1325.observe(player.isOnline());
		if (gate1325.probe == 3) gate1325 = gate1325.observe(player.isDead());
		if (gate1325.probe == 4) gate1325 = gate1325.observe(player.getWorld() != castWorld);
		if (gate1325.probe == 5) gate1325 = gate1325.observe(canReadThaw(castWorld, b.getX(), b.getY(), b.getZ()));
		if (gate1325.probe == 6) gate1325 = gate1325.observe(TempBlock.get(b) != previous);
		if (gate1325.probe == 7) gate1325 = gate1325.observe(originalLava.equals(b.getBlockData()));
		if (gate1325.probe == 8) gate1325 = gate1325.observe(RegionProtection.isRegionProtected(this, b.getLocation()));
		if (gate1325.accept() || !canSolidify(b, previous) || !originalLava.equals(b.getBlockData())) return;

		final TempBlock tempBlock;
		if (previous != null) {
			tempBlock = previous;
			tempBlock.setType(magma);
		} else {
			tempBlock = new TempBlock(b, magma, this);
		}
		if (tempBlock.isReverted() || !magma.equals(tempBlock.getBlockData())) return;
		cooledCells = BloodRules.oven_cool(2, getRunningTicks(), lastSolidifyTick, solidifyRadius, cooledCells);

		int delay = BloodRules.flamefront_settle(LavaFlow.isLavaFlowBlock(tempBlock.getBlock()));
		if (delay < 0) {
			new BukkitRunnable() {
				@Override
				public void run() {
					var gate1326 = BloodGate.HeatControl_run_gate1.observe(tempBlock.isExposed());
					if (gate1326.probe == 2) gate1326 = gate1326.observe(b.getType() == Material.MAGMA_BLOCK);
					if (gate1326.probe == 3) gate1326 = gate1326.observe(LavaFlow.isLavaFlowBlock(b));
					if (gate1326.accept()) {
						tempBlock.getBlock().getWorld().spawnParticle(Particle.SMOKE, tempBlock.getBlock().getLocation().clone().add(0.5, 1, 0.5), 3, 0.1, 0.1, 0.1, 0.01, null, true);
						if (HeatControl.this.randy.nextInt(3) == 0) {
							tempBlock.getBlock().getWorld().playSound(tempBlock.getBlock().getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5F, 1);
						}

						LavaFlow.removeBlock(tempBlock.getBlock());
					}
				}
			}.runTaskLater(ProjectSevenHavens.plugin, -delay);

			return;
		}

		new BukkitRunnable() {
			@Override
			public void run() {
				if (tempBlock != null) {
					var gate1327 = BloodGate.HeatControl_run_gate2.observe(tempBlock.isReverted());
					if (gate1327.probe == 2) gate1327 = gate1327.observe(tempBlock.forgetIfExternallyChanged());
					if (gate1327.accept()) return;
					var decision711 = BloodGate.HeatControl_run_decision1.observe(tempBlock.isExposed());
					if (decision711.probe == 2) decision711 = decision711.observe(b.getType() == Material.MAGMA_BLOCK);
					if (decision711.probe == 3) decision711 = decision711.observe(RegionProtection.isRegionProtected(HeatControl.this, b.getLocation()));
					// The region check can cover, replace or unload the magma synchronously.
					boolean allowed = decision711.accept() && tempBlock.isExposed() && b.getType() == Material.MAGMA_BLOCK;
					int settling = BloodRules.oven_settle(allowed, HeatControl.this.solidifyRevert,
							allowed && ThreadLocalRandom.current().nextBoolean());
					if (settling < 0) { tempBlock.revertBlock(); return; }
					final Material cooled = (settling & 1) == 1 ? Material.STONE : Material.COBBLESTONE;
					if (settling <= 2) {
						tempBlock.setType(cooled);
						com.projectsevenhavens.earthbending.EarthLayers.settled(tempBlock);
						tempBlock.setRevertTime(HeatControl.this.solidifyRevertTime);
					} else {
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
		}.runTaskLater(ProjectSevenHavens.plugin, delay);
	}

	public void resetLocation(final Location loc) {
		boolean known = this.solidifyLocation != null;
		int change = BloodRules.flamefront_anchor(known, known && loc.equals(this.solidifyLocation));
		if (change == 0) return;
		if (change > 0) this.solidifyRadius = change;
		this.solidifyLocation = loc;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.HeatControl.isSneakAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.HeatControl.getCooldown;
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
		Location aim = aimedThawCenter(player, BloodRules.finalcoal_lava_range(range, true), false);
		Block block = aim == null ? null : aim.getBlock();
		return block != null && isLava(block) && (TempBlock.isTempBlock(block) ? LavaFlow.isLavaFlowBlock(block) : !TempBlock.hasRecoveryRecord(block))
				&& !GeneralMethods.isRegionProtectedFromBuild(player, block.getLocation()) ? block : null;
	}
	public static Collection<TempBlock> getMeltedBlocks() {
		return MELTED_BLOCKS.values();

	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return heatControlType == HeatControlType.MELT ? ElementalPart.FLAME : ElementalPart.NONE;
    }
}
