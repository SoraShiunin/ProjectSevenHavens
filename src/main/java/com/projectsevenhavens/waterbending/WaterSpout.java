package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
		this.height = BloodRules.ritual_height(getConfig().getDouble("Abilities.Water.WaterSpout.Height"), 0, 0, 0);
		this.interval = getConfig().getLong("Abilities.Water.WaterSpout.Interval");
		this.duration = getConfig().getLong("Abilities.Water.WaterSpout.Duration");

		this.canSpoutHop = getConfig().getBoolean("Abilities.Water.WaterSpout.SpoutHop.Enabled");
		this.spoutHopPower = getConfig().getDouble("Abilities.Water.WaterSpout.SpoutHop.Power");
		this.spoutHopCooldown = getConfig().getLong("Abilities.Water.WaterSpout.SpoutHop.Cooldown");

		this.maxHeight = this.height;
		this.targetY = player.getLocation().getY();
		this.recalculateAttributes();
		var gate2618 = BloodGate.WaterSpout_WaterSpout_gate1.observe(bPlayer == null);
		if (gate2618.probe == 2) gate2618 = gate2618.observe(bPlayer.canBend(this));
		if (gate2618.accept()) return;
        final WaterSpoutWave wave = new WaterSpoutWave(player, WaterSpoutWave.AbilityType.CLICK);
		int action = BloodRules.spout_launch(0, wave.isStarted(), wave.isRemoved(), true);
		Block support = null;
		WaterSourceVolume.Selection selection = null;
		while (action != 0) {
			switch (action) {
				case BloodRules.SPOUT_OP_SUPPORT -> {
					support = findColumnSupport(player.getLocation().getBlock());
					action = BloodRules.spout_launch(action, false, false, support != null);
				}
				case BloodRules.SPOUT_OP_MISS -> { wave.explainWaveMiss(this); return; }
				case BloodRules.SPOUT_OP_START -> {
					selection = WaterSourceVolume.Selection.capture(support);
					castWorld = player.getWorld();
					preparedSlot = player.getInventory().getHeldItemSlot() + 1;
					start(false);
					action = BloodRules.spout_launch(action, isStarted(), isRemoved(), true);
				}
				case BloodRules.SPOUT_OP_VALIDATE -> {
					var decision1254 = BloodGate.WaterSpout_WaterSpout_decision1.observe(player.getWorld() == castWorld);
					if (decision1254.probe == 2) decision1254 = decision1254.observe(bPlayer.canBend(this));
					if (decision1254.probe == 3) decision1254 = decision1254.observe(selection.matches(findColumnSupport(player.getLocation().getBlock())));
					boolean valid = decision1254.accept();
					action = BloodRules.spout_launch(action, true, isRemoved(), valid);
				}
				case BloodRules.SPOUT_OP_SPEND -> action = BloodRules.spout_launch(action, true, false,
						com.projectsevenhavens.ability.util.Stamina.spend(this, false));
				case BloodRules.SPOUT_OP_BASE -> {
					boolean available = spoutableWaterHeight(player.getLocation()) != -1;
					action = BloodRules.spout_launch(action, true, isRemoved(), available);
				}
				case BloodRules.SPOUT_OP_FLY -> {
					flightHandler.createInstance(player, getName());
					flightHeld = true;
					player.setAllowFlight(true);
					return;
				}
				case BloodRules.SPOUT_OP_END -> { remove(); return; }
				default -> throw new IllegalStateException("Unknown column action " + action);
			}
		}
	}

	static void bindingChanged(Player player, int editedSlot) {
		WaterSpout spout = getAbility(player, WaterSpout.class);
		var effectGate499 = BloodGate.WaterSpout_bindingChanged_effect1.observe(spout != null);
		if (effectGate499.probe == 2) effectGate499 = effectGate499.observe(editedSlot == -1);
		if (effectGate499.probe == 3) effectGate499 = effectGate499.observe(spout.preparedSlot == editedSlot);
		if (effectGate499.accept()) spout.remove();
	}

	private void hop() {
		boolean sneak = player.isSneaking();
		double power = BloodRules.surge_hop(sneak, sneak && bPlayer.isOnCooldown("SpoutHop"), canSpoutHop, spoutHopPower);
		if (power >= 0) {
			Location eye = GeneralMethods.getBendingEye(player);
			Location feet = player.getLocation();
			Vector direction = eye.getDirection();
			double[] step = new double[6];
			boolean moving = BloodRules.ritual_push(direction.getX(), direction.getY(), direction.getZ(), power, step);
			Vector push = new Vector(step[0], step[1], step[2]);
			var gate2619 = BloodGate.WaterSpout_hop_gate1.observe(moving);
			if (gate2619.probe == 2) gate2619 = gate2619.observe(GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(push)));
			if (gate2619.probe == 3) gate2619 = gate2619.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye.clone().add(push)));
			if (gate2619.probe == 4) gate2619 = gate2619.observe(clearTravelPath(eye, push, step[3]));
			if (gate2619.probe == 5) gate2619 = gate2619.observe(clearTravelPath(feet.clone().add(0, step[4], 0), push, step[5]));
			if (gate2619.accept()) {
				if (GeneralMethods.tryDirectMotion(this, player, push, (entity, actual) ->
						entity == player && player.getWorld() == castWorld && player.isOnline() && !player.isDead()
						&& Double.isFinite(actual.lengthSquared())
						&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(actual))
						&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation().add(actual))
						&& clearTravelPath(player.getEyeLocation(), actual, step[3])
						&& clearTravelPath(player.getLocation().add(0, step[4], 0), actual, step[5]))) {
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

		double feet = player.getLocation().getY();
		double[] frame = new double[1 + 2 * (int)Math.ceil(Math.max(0, feet - location.getY()) / .4)];
		int end = BloodRules.surge_spiral(feet, location.getY(), rotation, Math.PI, frame);
		rotation = frame[0];
		for (int i = 1; i < end; i += 2) {
			Location loc = location.getBlock().getLocation().add(.5, .5, .5);
			loc.add(Math.cos(frame[i+1]), frame[i], Math.sin(frame[i+1]));
			maintainWater(loc.getBlock(), GeneralMethods.getWaterData(7), needed);
        }
    }

    private boolean maintainWater(Block block, org.bukkit.block.data.BlockData data, Set<Block> needed) {
        var gate2620 = BloodGate.WaterSpout_maintainWater_gate1.observe(loadedColumnCell(block));
        if (gate2620.probe == 2) gate2620 = gate2620.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
        if (gate2620.probe == 3) gate2620 = gate2620.observe(block.getState() instanceof org.bukkit.block.TileState);
        if (gate2620.accept()) return false;
        var gate2621 = BloodGate.WaterSpout_maintainWater_gate2.observe(blocks.contains(TempBlock.get(block)));
        if (gate2621.probe == 2) gate2621 = gate2621.observe(contactWater(block));
        if (gate2621.accept()) return false;
        TempBlock existing = TempBlock.get(block);
        var decision1255 = BloodGate.WaterSpout_maintainWater_decision1.observe(existing != null);
        if (decision1255.probe == 2) decision1255 = decision1255.observe(blocks.contains(existing));
        if (decision1255.probe == 3) decision1255 = decision1255.observe(block.getBlockData().equals(existing.getBlockData()));
        boolean matching = decision1255.accept();
        var decision1256 = BloodGate.WaterSpout_maintainWater_decision2.observe(existing == null);
        if (decision1256.probe == 2) decision1256 = decision1256.observe(block.isPassable());
        boolean passable = decision1256.accept();
        var decision1257 = BloodGate.WaterSpout_maintainWater_decision3.observe(passable);
        if (decision1257.probe == 2) decision1257 = decision1257.observe(block.isLiquid());
        boolean liquid = decision1257.accept();
        switch (BloodRules.ritual_layer(existing != null, matching, passable, liquid, liquid && isWater(block), blocks.size())) {
            case 1 -> { needed.add(block); return true; }
            case 2 -> { return true; }
            case 3 -> { /* install below */ }
            default -> { return false; }
        }
		TempBlock layer = new TempBlock(block, data, this).setBendableSource(false);
		var gate2622 = BloodGate.WaterSpout_maintainWater_gate3.observe(isRemoved());
		if (gate2622.probe == 2) gate2622 = gate2622.observe(layer.isExposed());
		if (gate2622.accept()) {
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
		var decision1258 = BloodGate.WaterSpout_progress_decision1.observe(player.isDead());
		if (decision1258.probe == 2) decision1258 = decision1258.observe(player.isOnline());
		if (decision1258.probe == 3) decision1258 = decision1258.observe(player.getWorld() == castWorld);
		if (decision1258.probe == 4) decision1258 = decision1258.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot)));
		if (decision1258.probe == 5) decision1258 = decision1258.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean valid = decision1258.accept();
		int lifetime = BloodRules.surge_lifetime(valid, false, true, getRunningTicks(), duration, 0);
		if (lifetime != 0) {
			if (lifetime > 0) bPlayer.addCooldown(this);
			remove();
			return;
		}
		this.player.setFallDistance(0);
		this.player.setSprinting(false);
		double[] cues = new double[2];
		if (BloodRules.ritual_cues((new Random()).nextInt(10), cues)) {
			playWaterbendingSound(this.player.getLocation());
		}

		final double height = spoutableWaterHeight(player.getLocation().clone().add(0, cues[0], 0));
		final Location location = height == -1 ? null : base.getLocation();
		int levels = location == null ? -1 : BloodRules.spout_levels(height,
				player.getLocation().getY(), location.getY(), maxHeight);
		if (levels < 0) {
			bPlayer.addCooldown(this);
			remove();
			return;
		}
		Set<Block> needed = new HashSet<>();
		for (int i = 1; i <= levels; i++) {
			Block block = location.clone().add(0, i, 0).getBlock();
			if (!maintainWater(block, Material.WATER.createBlockData(), needed)) { remove(); return; }
		}
		rotateParticles(base);
		displayWaterSpiral(location.clone().add(.5, 0, .5), needed);
		blocks.removeIf(temp -> {
			Block cell = temp.getBlock();
			var gate2623 = BloodGate.WaterSpout_progress_gate1.observe(needed.contains(cell));
			if (gate2623.probe == 2) gate2623 = gate2623.observe(TempBlock.get(cell) == temp);
			if (gate2623.accept()) return false;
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
				if (cloudSupports.size() > cues[1]) cloudSupports.pollFirstEntry();
				TeamContact.sample(this, cell.getLocation().add(.5, .5, .5));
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
			var gate2624 = BloodGate.WaterSpout_remove_gate1.observe(cloud != null);
			if (gate2624.probe == 2) gate2624 = gate2624.observe(cloud.takesColumn(this));
			if (gate2624.probe == 3) gate2624 = gate2624.observe(base != null);
			if (gate2624.probe == 4) gate2624 = gate2624.observe(player.getWorld() == castWorld);
			if (gate2624.probe == 5) gate2624 = gate2624.observe(player.isFlying());
			if (gate2624.probe == 6) gate2624 = gate2624.observe(player.isGliding());
			if (gate2624.probe == 7) gate2624 = gate2624.observe(player.isOnGround());
			if (gate2624.probe == 8) gate2624 = gate2624.observe(player.hasPotionEffect(PotionEffectType.SLOW_FALLING));
			if (gate2624.accept()) {
				int ticks = BloodRules.spout_descent(player.getLocation().getY(), base.getY());
				if (ticks > 0) player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,
						ticks, 0, true, false, false));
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
		int baseY = base.getY();
		var input = player.getCurrentInput();
		double yaw = Math.toRadians(feet.getYaw());
		double[] result = new double[7];
		boolean moving = BloodRules.finalsailing_column(targetY, feet.getY(), baseY, height,
				input.isJump(), input.isSneak(), input.isForward(), input.isBackward(), input.isLeft(), input.isRight(),
				Math.cos(yaw), Math.sin(yaw), WaterPace.UTILITY.scale(20), result);
		targetY = result[3];
		if (moving) {
			Block next = feet.clone().add(result[0], 0, result[2]).getBlock();
			var decision1259 = BloodGate.WaterSpout_moveColumn_decision1.observe(next.getX() == base.getX());
			if (decision1259.probe == 2) decision1259 = decision1259.observe(next.getZ() == base.getZ());
			if (decision1259.probe == 3) decision1259 = decision1259.observe(findColumnSupport(next) != null);
			boolean supported = decision1259.accept();
			BloodRules.ritual_steer(supported, result);
		}
		Vector motion = new Vector(result[0], result[1], result[2]);
		if (GeneralMethods.isRegionProtectedFromBuild(this, feet.clone().add(motion))) return false;
        var gate2625 = BloodGate.WaterSpout_moveColumn_gate1.observe(clearTravelPath(player.getEyeLocation(), motion, result[4]));
        if (gate2625.probe == 2) gate2625 = gate2625.observe(clearTravelPath(feet.clone().add(0, result[5], 0), motion, result[6]));
        if (gate2625.accept()) return false;
		if (!BloodRules.spout_live_column(flightHeld, isRemoved(), player.getWorld() == castWorld)) return false;
		player.setAllowFlight(true);
		player.setFlying(true);
		return GeneralMethods.tryDirectMotion(this, player, motion, (target, actual) ->
				target == player && !isRemoved() && player.getWorld() == castWorld
				&& Double.isFinite(actual.lengthSquared())
				&& clearTravelPath(player.getEyeLocation(), actual, result[4])
				&& clearTravelPath(player.getLocation().add(0, result[5], 0), actual, result[6])
				&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(actual))
				&& BloodRules.spout_live_column(flightHeld, isRemoved(), player.getWorld() == castWorld));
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
		if (eye == null || movement == null) return false;
		int steps = BloodRules.spout_sweep_steps(movement.lengthSquared(), radius);
		if (steps < 0) return false;
		var world = eye.getWorld();
		var gate2626 = BloodGate.WaterSpout_clearProjectilePath_gate1.observe(world == null);
		if (gate2626.probe == 2) gate2626 = gate2626.observe(Double.isFinite(eye.getX()));
		if (gate2626.probe == 3) gate2626 = gate2626.observe(Double.isFinite(eye.getY()));
		if (gate2626.probe == 4) gate2626 = gate2626.observe(Double.isFinite(eye.getZ()));
		if (gate2626.probe == 5) gate2626 = gate2626.observe(world.getWorldBorder().isInside(eye));
		if (gate2626.probe == 6) gate2626 = gate2626.observe(world.getWorldBorder().isInside(eye.clone().add(movement)));
		if (gate2626.accept()) return false;
		if (steps == 0) return true;
		// A separate batch per sweep keeps nested protection events independent.
		double[] bounds = new double[12 * steps];
		int end = BloodRules.surge_sweep(eye.getX(), eye.getY(), eye.getZ(),
				movement.getX(), movement.getY(), movement.getZ(), radius,
				world.getMinHeight(), world.getMaxHeight(), bounds);
		BoundingBox box = new BoundingBox(), local = new BoundingBox();
		for (int i = 0; i < end; i += 12) {
			box.resize(bounds[i], bounds[i+1], bounds[i+2], bounds[i+3], bounds[i+4], bounds[i+5]);
			int minY = (int)bounds[i+7], maxY = (int)bounds[i+10];
			for (int x = (int)bounds[i+6]; x <= (int)bounds[i+9]; x++) {
				for (int z = (int)bounds[i+8]; z <= (int)bounds[i+11]; z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = minY; y <= maxY; y++) {
						var gate2627 = BloodGate.WaterSpout_clearProjectilePath_gate2.observe(y < world.getMinHeight());
						if (gate2627.probe == 2) gate2627 = gate2627.observe(y >= world.getMaxHeight());
						if (gate2627.accept()) return false;
						var block = world.getBlockAt(x, y, z);
						var gate2628 = BloodGate.WaterSpout_clearProjectilePath_gate3.observe(block.getCollisionShape().overlaps(local.copy(box).shift(-x, -y, -z)));
						if (gate2628.probe == 2) gate2628 = gate2628.observe(mayCross == null);
						if (gate2628.probe == 3) gate2628 = gate2628.observe(mayCross.test(block));
						if (gate2628.accept()) return false;
					}
				}
			}
		}
		return end == bounds.length;
    }

	private boolean loadedColumnCell(final Block block) {
		final var world = block.getWorld();
		var decision1260 = BloodGate.WaterSpout_loadedColumnCell_decision1.observe(world == player.getWorld());
		if (decision1260.probe == 2) decision1260 = decision1260.observe(block.getY() >= world.getMinHeight());
		if (decision1260.probe == 3) decision1260 = decision1260.observe(block.getY() < world.getMaxHeight());
		if (decision1260.probe == 4) decision1260 = decision1260.observe(world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
		return decision1260.accept();
	}

	private Block findColumnSupport(final Block start) {
		double heightAtScan = this.height;
		double limit = BloodRules.ritual_height(heightAtScan, 1, 0, 0);
		for (int i = 0; ; i++) {
			// A protection callback can revise the live height during this scan.
			if (heightAtScan != this.height) {
				heightAtScan = this.height;
				limit = BloodRules.ritual_height(heightAtScan, 1, 0, 0);
			}
			if (!(i < limit)) return null;
			final Block cell = start.getRelative(0, -i, 0);
			var gate2629 = BloodGate.WaterSpout_findColumnSupport_gate1.observe(loadedColumnCell(cell));
			if (gate2629.probe == 2) gate2629 = gate2629.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation()));
			if (gate2629.accept()) return null;
			final TempBlock exposed = TempBlock.get(cell);
			var gate2630 = BloodGate.WaterSpout_findColumnSupport_gate2.observe(exposed != null);
			if (gate2630.probe == 2) gate2630 = gate2630.observe(this.blocks.contains(exposed));
			if (gate2630.probe == 3) gate2630 = gate2630.observe(cell.getBlockData().equals(exposed.getBlockData()));
			if (gate2630.accept()) continue;
			if (cell.getState() instanceof org.bukkit.block.TileState) return null;
			if (isColumnSupport(cell, exposed)) return cell;
			var gate2631 = BloodGate.WaterSpout_findColumnSupport_gate3.observe(cell.isPassable());
			if (gate2631.probe == 2) gate2631 = gate2631.observe(isPlant(cell));
			if (gate2631.probe == 3) gate2631 = gate2631.observe(this.bPlayer.canPlantbend());
			if (gate2631.accept()) return null;
		}
	}

	private boolean isColumnSupport(final Block cell, final TempBlock exposed) {
		// A column needs a continuous supply. The separate wave pays for a finite draw.
		var policy = BloodGate.WaterSpout_isColumnSupport;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> cell.getType() != Material.PACKED_ICE;
		        case 2 -> this.canBendOnPackedIce;
		        case 3 -> WaterSourceVolume.isIceMaterial(cell.getType());
		        case 4 -> WaterSourceVolume.reusableIce(cell);
		        case 5 -> exposed == null;
		        case 6 -> exposed.isExposed();
		        case 7 -> exposed == this.baseBlock;
		        case 8 -> isBendableWaterTempBlock(exposed);
		        case 9 -> isWater(cell);
		        case 10 -> isSnow(cell);
		        case 11 -> bPlayer.canIcebend();
		        case 12 -> this.isIcebendable(cell);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public void rotateParticles(final Block block) {
		int pulse = BloodRules.finalsailing_pulse(useParticles, getRunningTicks(), System.currentTimeMillis(), time, interval, angle);
		if (pulse == angle) return;
		time = System.currentTimeMillis();
		angle = pulse;
		Location feet = player.getLocation();
		double[] frame = new double[2 + 2 * 96];
		frame[0] = block.getY() + 1;
		int end;
		do {
			end = BloodRules.spout_spray(feet.getY(), frame);
			for (int i = 2; i < end; i += 2) {
				double phase = angle * frame[1] + frame[i+1];
				Location point = new Location(block.getWorld(), feet.getX() + Math.cos(phase) * .3, frame[i],
						feet.getZ() + Math.sin(phase) * .3);
				if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) {
					block.getWorld().spawnParticle(Particle.SPLASH, point, 1, .015, .015, .015, 0);
				}
			}
		} while (end == frame.length);
	}

    private double spoutableWaterHeight(final Location location) {
        this.maxHeight = BloodRules.ritual_height(this.height, 1, 0, 0);
        final Block support = findColumnSupport(location.getBlock());
        if (support == null) return -1;

        var effectGate500 = BloodGate.WaterSpout_spoutableWaterHeight_effect1.observe(this.baseBlock != null);
        if (effectGate500.probe == 2) effectGate500 = effectGate500.observe(this.baseBlock.getBlock().equals(support));
        if (effectGate500.accept()) revertBaseBlock();
        var gate2632 = BloodGate.WaterSpout_spoutableWaterHeight_gate1.observe(loadedColumnCell(support));
        if (gate2632.probe == 2) gate2632 = gate2632.observe(GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation()));
        if (gate2632.probe == 3) gate2632 = gate2632.observe(support.getState() instanceof org.bukkit.block.TileState);
        if (gate2632.accept()) return -1;
        final TempBlock exposed = TempBlock.get(support);
        if (!isColumnSupport(support, exposed)) return -1;

        var gate2633 = BloodGate.WaterSpout_spoutableWaterHeight_gate2.observe(exposed == null);
        if (gate2633.probe == 2) gate2633 = gate2633.observe(isWater(support));
        if (gate2633.probe == 3) gate2633 = gate2633.observe(WaterSourceVolume.isIceMaterial(support.getType()));
        if (gate2633.accept()) {
            final TempBlock baseWater = new TempBlock(support, Material.WATER.createBlockData(), this).setBendableSource(false);
			var gate2634 = BloodGate.WaterSpout_spoutableWaterHeight_gate3.observe(baseWater.isExposed());
			if (gate2634.probe == 2) gate2634 = gate2634.observe(isRemoved());
			if (gate2634.accept()) {
				WaterSourceVolume.releaseLayer(baseWater);
				return -1;
			}
            this.baseBlock = baseWater;
        }
        this.base = support;
        return BloodRules.ritual_height(this.height, 2, location.getBlockY(), support.getY());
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
				var decision1261 = BloodGate.WaterSpout_removeSpouts_decision1.observe(loc0.getWorld().equals(base.getWorld()));
				if (decision1261.probe == 2) decision1261 = decision1261.observe(BloodRules.sea_column(base.getBlockY(), top.getBlockY(), true, loc0.getX() - base.getX(), loc0.getY(), loc0.getZ() - base.getZ(), radius, new double[1]) == 1);
				if (decision1261.accept()) {
					removed = true;
					spout.remove();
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
		return com.projectsevenhavens.util.BloodCatalog.WaterSpout.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterSpout.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.WaterSpout.isCollidable;
	}

	@Override
	public List<Location> getLocations() {
		if (this.getBase() == null) {
			return new ArrayList<>();
		}
		final ArrayList<Location> locations = new ArrayList<>();
		final Location top = this.getLocation();
		final Location iterLoc = this.getBase().getLocation();
		if (iterLoc.getY() > top.getY()) return locations;
		double[] heights = new double[1 + (int) Math.floor((top.getY() - iterLoc.getY()) / 2)];
		int count = BloodRules.sea_column(iterLoc.getY(), top.getY(), false, 0, 0, 0, 0, heights);
		for (int i = 0; i < count; i++) {
			Location sample = iterLoc.clone();
			sample.setY(heights[i]);
			locations.add(sample);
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
