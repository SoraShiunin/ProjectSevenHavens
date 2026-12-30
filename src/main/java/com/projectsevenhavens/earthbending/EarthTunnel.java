package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

public class EarthTunnel extends EarthAbility {

	private static final Set<String> IGNORED_BLOCKS = new HashSet<String>();
	
	private long interval;
	private long boostUntil;
	private long nextDrillTick;
	private long pausedAt = -1;
	private int aimGrace;
	private Location lastCut;
	private double pausedReach;
	private BlockData cutDust;
	private int boost;
	@Attribute(Attribute.SPEED)
	private int blocksPerInterval;
	private long time;
	@Attribute("Depth")
	private double depth;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long revertTime;
	private double radius;
	private double angle;
	@Attribute(Attribute.RADIUS)
	private double maxRadius;
	@Attribute(Attribute.RANGE)
	private double range;
	private double radiusIncrement;
	private boolean revert;
	private boolean dropLootIfNotRevert;
	private Block block;
	private Location origin;
	private Location location;
	private Vector direction;
	private final double[] axes = new double[12];
	private final Set<Block> examined = new HashSet<>();
	private boolean committed;
	final int castSlot;

	public EarthTunnel(final Player player) {
		this(player, false);
	}

	public static void punch(Player player) {
		EarthTunnel active = getAbility(player, EarthTunnel.class);
		if (active != null) active.burst();
		else new EarthTunnel(player, true);
	}

	private EarthTunnel(final Player player, boolean punch) {
		super(player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		var decision479 = BloodGate.EarthTunnel_EarthTunnel_decision1.observe(bPlayer == null);
		if (decision479.probe == 2) decision479 = decision479.observe(hasAbility(player, EarthTunnel.class));
		if (decision479.probe == 3) decision479 = decision479.observe(BloodTuning.Quota_EarthTunnelCasts.admit(getAbilities(EarthTunnel.class).size()));
		if (decision479.accept()) return;

		this.cooldown = getConfig().getLong("Abilities.Earth.EarthTunnel.Cooldown");
		double maximum = getConfig().getDouble("Abilities.Earth.EarthTunnel.MaxRadius");
		double reach = getConfig().getDouble("Abilities.Earth.EarthTunnel.Range");
		double initial = getConfig().getDouble("Abilities.Earth.EarthTunnel.Radius");
		this.interval = getConfig().getLong("Abilities.Earth.EarthTunnel.Interval");
		double[] dial = new double[3];
		this.aimGrace = BloodRules.tunnels_setup(maximum, reach, initial, punch, punch ? 0 :
				getConfig().getInt("Abilities.Earth.EarthTunnel.AimGraceTicks", BloodTuning.Read_Earth_EarthTunnel_AimGraceTicks), dial);
		this.maxRadius = dial[0];
		this.range = dial[1];
		this.radius = dial[2];
		this.blocksPerInterval = getConfig().getInt("Abilities.Earth.EarthTunnel.BlocksPerInterval");
		this.revert = getConfig().getBoolean("Abilities.Earth.EarthTunnel.Revert");
		this.dropLootIfNotRevert = getConfig().getBoolean("Abilities.Earth.EarthTunnel.DropLootIfNotRevert");
		this.revertTime = getConfig().getLong("Abilities.Earth.EarthTunnel.RevertCheckTime");

		this.time = System.currentTimeMillis();

		this.location = GeneralMethods.getBendingEye(player).clone();
		var gate772 = BloodGate.EarthTunnel_EarthTunnel_gate1.observe(this.bPlayer.canBend(this));
		if (gate772.probe == 2) gate772 = gate772.observe(EarthAim.loaded(location));
		if (gate772.probe == 3) gate772 = gate772.observe(Double.isFinite(range));
		if (gate772.probe == 4) gate772 = gate772.observe(Double.isFinite(radius));
		if (gate772.probe == 5) gate772 = gate772.observe(Double.isFinite(maxRadius));
		if (gate772.accept()) return;
		Block hit = BlockSource.aimed(player, range);
		this.block = BlockSource.earthGround(player, hit, range);
		if (hit != null && block == null) return;
		this.origin = block == null ? location.clone() : block.getLocation();
		Vector look = this.location.getDirection();
		BloodRules.deep_basis(look.getX(), look.getY(), look.getZ(), axes);
		this.direction = new Vector(axes[3], axes[4], axes[5]);
		this.depth = 0;
		if (block != null) {
			var gate773 = BloodGate.EarthTunnel_EarthTunnel_gate2.observe(block.isPassable());
			if (gate773.probe == 2) gate773 = gate773.observe(mayExcavate(block));
			if (gate773.accept()) return;
			if (GeneralMethods.isRegionProtectedFromBuild(this, origin)) return;
			this.depth = BloodRules.tunnels_reach(this.origin.clone().add(.5, .5, .5).distance(this.location), false);
		}
		this.angle = 0;

		this.radiusIncrement = this.radius;

		var gate774 = BloodGate.EarthTunnel_EarthTunnel_gate3.observe(punch);
		if (gate774.probe == 2) gate774 = gate774.observe(hasBurstTarget());
		if (gate774.accept()) return;
		this.start(false);
		var gate775 = BloodGate.EarthTunnel_EarthTunnel_gate4.observe(punch);
		if (gate775.probe == 2) gate775 = gate775.observe(isStarted());
		if (gate775.probe == 3) gate775 = gate775.observe(isRemoved());
		if (gate775.accept()) {
			burst();
			var effectGate130 = BloodGate.EarthTunnel_EarthTunnel_effect1.observe(player.isSneaking());
			if (effectGate130.probe == 2) effectGate130 = effectGate130.observe(isRemoved());
			if (effectGate130.accept()) remove();
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		return BloodGate.EarthTunnel_consumesSustainedStamina.observe(committed).accept();
	}

	@Override
	public void progress() {
		var gate776 = BloodGate.EarthTunnel_progress_gate1.observe(EarthInput.bound(player, castSlot, getName()));
		if (gate776.probe == 2) gate776 = gate776.observe(this.bPlayer.canBendIgnoreBinds(this));
		if (gate776.probe == 3) gate776 = gate776.observe(player.isSneaking());
		if (gate776.probe == 4) gate776 = gate776.observe(player.getWorld() != location.getWorld());
		if (gate776.accept()) {
			finishDrill();
			return;
		}

		long tick = getRunningTicks();
		long boosted = boostUntil, period = interval;
		int power = boost;
		int aim = checkAim(false);
		var gate777 = BloodGate.EarthTunnel_progress_gate2.observe(aim < 0);
		if (gate777.probe == 2) gate777 = gate777.observe(aim == 0);
		if (gate777.probe == 3) gate777 = gate777.observe(routeOpen());
		if (gate777.accept()) { finishDrill(); return; }
		long[] clock = new long[6];
		int phase = BloodRules.tunnels_step(tick, boosted, power, period, aim == 1, aimGrace,
				pausedAt, nextDrillTick, blocksPerInterval, clock);
		var gate778 = BloodGate.EarthTunnel_progress_gate3.observe(phase < 0);
		if (gate778.probe == 2) gate778 = gate778.observe(clock[5] != 0);
		if (gate778.probe == 3) gate778 = gate778.observe(routeOpen());
		if (gate778.accept()) { finishDrill(); return; }
		pausedAt = clock[1];
		var effectGate131 = BloodGate.EarthTunnel_progress_effect1.observe(phase == 2);
		if (effectGate131.probe == 2) effectGate131 = effectGate131.observe(lastCut != null);
		if (effectGate131.probe == 3) effectGate131 = effectGate131.observe(com.projectsevenhavens.interaction.SurfaceMark.clear(this, GeneralMethods.getBendingEye(player), lastCut));
		if (effectGate131.accept()) lastCut.getWorld().spawnParticle(org.bukkit.Particle.BLOCK,
				lastCut, 5, .12, .09, .12, .015, cutDust);
		nextDrillTick = clock[0];
		if (phase != 3) return;
		time = System.currentTimeMillis();
		int limit = (int) clock[2];
		for (int scanned = 0, removed = 0; scanned < clock[3] && removed < limit; scanned++) {
			if (examined.size() >= clock[4]) {
				finishDrill();
				return;
			}
			Block cell = nextCell();
			if (cell == null || !loaded(cell)) {
				finishDrill();
				return;
			}
			var gate779 = BloodGate.EarthTunnel_progress_gate4.observe(examined.add(cell));
			if (gate779.probe == 2) gate779 = gate779.observe(shouldIgnoreBlock(cell));
			if (gate779.probe == 3) gate779 = gate779.observe(TempBlock.isTempBlock(cell));
			if (gate779.probe == 4) gate779 = gate779.observe(revert);
			if (gate779.probe == 5) gate779 = gate779.observe(EarthLayers.settledSource(cell));
			if (gate779.accept()) continue;
			if (cell.getType() == Material.SNOW) {
				cell = BlockSource.earthGround(player, cell, range);
				if (cell == null) { finishDrill(); return; }
				if (!examined.add(cell)) continue;
			} else if (cell.isPassable()) continue;
			if (!mayExcavate(cell)) {
				finishDrill();
				return;
			}
			final var expected = new EarthLayers.Source(cell);
			final var snow = EarthLayers.snowOver(this, cell);
			var gate780 = BloodGate.EarthTunnel_progress_gate5.observe(snow == null);
			if (gate780.probe == 2) gate780 = gate780.observe(commitExcavation());
			if (gate780.accept()) {
				finishDrill();
				return;
			}
			if (excavate(cell, expected, snow)) {
				lastCut = cell.getLocation().add(.5, .5, .5);
				cutDust = expected.data();
				removed++;
			}
		}
	}

	private int checkAim(boolean burst) {
		long paused = pausedAt;
		int grace = aimGrace;
		var effectGate132 = BloodGate.EarthTunnel_checkAim_effect1.observe(burst);
		if (effectGate132.probe == 2) effectGate132 = effectGate132.observe(paused >= 0);
		if (effectGate132.probe == 3) effectGate132 = effectGate132.observe(grace <= 0);
		if (effectGate132.accept())
			return BloodRules.tunnels_aim(0, 0, 0, 0, 0, 0, 0, grace, paused, true);
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		return BloodRules.tunnels_aim(look.getX(), look.getY(), look.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), Math.cos(Math.toRadians(20)),
				burst ? grace : aimGrace, paused, burst);
	}

	private boolean routeOpen() {
		var gate781 = BloodGate.EarthTunnel_routeOpen_gate1.observe(EarthAim.loaded(location));
		if (gate781.probe == 2) gate781 = gate781.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
		if (gate781.accept()) return false;
		double limit = 0;
		int plan = BloodRules.deepcave_route(lastCut != null, block != null);
		for (; plan != 0; plan >>>= 4) switch (plan & 15) {
			case 1 -> { if (!mayExcavate(block)) return false; }
			case 2 -> {
				var gate782 = BloodGate.EarthTunnel_routeOpen_gate2.observe(lastCut != null);
				if (gate782.probe == 2) gate782 = gate782.observe(EarthAim.loaded(lastCut));
				if (gate782.probe == 3) gate782 = gate782.observe(lastCut.getBlock().isPassable());
				if (gate782.probe == 4) gate782 = gate782.observe(GeneralMethods.isRegionProtectedFromBuild(this, lastCut));
				if (gate782.accept()) return false;
			}
			// A spiral side cut can be hidden behind uncut earth. Preserve the open drill axis.
			case 3 -> limit = lastCut == null ? origin.distance(location) : lastCut.distance(location);
		}
		double[] ray = new double[3];
		int probe = routeProbe(limit, false, ray);
		if (probe == 0) {
			pausedReach = BlockSource.openReach(location, direction, ray[0]);
			probe = routeProbe(limit, true, ray);
		}
		var decision480 = BloodGate.EarthTunnel_routeOpen_decision1.observe(probe == 1);
		if (decision480.probe == 2) decision480 = decision480.observe(probe == 2);
		if (decision480.probe == 3) decision480 = decision480.observe(com.projectsevenhavens.interaction.SurfaceMark.clear(this, location, location.clone().add(ray[0], ray[1], ray[2])));
		return decision480.accept();
	}

	private int routeProbe(double limit, boolean sampled, double[] ray) {
		return BloodRules.tunnels_route(range, limit, pausedAt, sampled, pausedReach,
				direction.getX(), direction.getY(), direction.getZ(), ray);
	}

	private final double[] drillPath = new double[18 * 6], drillTrig = new double[18 * 2];
	private int sample, endSample;
	private double pathIncrement, pathMaximum, pathReach;

	private Block nextCell() {
		// Externally adjusted casts discard the unconsumed portion of a revolution.
		var liveBranch318 = BloodGate.EarthTunnel_nextCell_branch1.observe(sample >= endSample);
		if (liveBranch318.probe == 2) liveBranch318 = liveBranch318.observe(range != pathReach);
		if (liveBranch318.probe == 3) liveBranch318 = liveBranch318.observe(angle != drillPath[sample - 3]);
		if (liveBranch318.probe == 4) liveBranch318 = liveBranch318.observe(radius != drillPath[sample - 2]);
		if (liveBranch318.probe == 5) liveBranch318 = liveBranch318.observe(depth != drillPath[sample - 1]);
		if (liveBranch318.probe == 6) liveBranch318 = liveBranch318.observe(radiusIncrement != pathIncrement);
		if (liveBranch318.probe == 7) liveBranch318 = liveBranch318.observe(maxRadius != pathMaximum);
		if (liveBranch318.probe == 8) liveBranch318 = liveBranch318.observe(location.getX() != axes[0]);
		if (liveBranch318.probe == 9) liveBranch318 = liveBranch318.observe(location.getY() != axes[1]);
		if (liveBranch318.probe == 10) liveBranch318 = liveBranch318.observe(location.getZ() != axes[2]);
		if (liveBranch318.probe == 11) liveBranch318 = liveBranch318.observe(direction.getX() != axes[3]);
		if (liveBranch318.probe == 12) liveBranch318 = liveBranch318.observe(direction.getY() != axes[4]);
		if (liveBranch318.probe == 13) liveBranch318 = liveBranch318.observe(direction.getZ() != axes[5]);
		if (liveBranch318.accept()) {
			double theta = angle;
			for (int i = 0; i < drillTrig.length; i += 2, theta += 20) {
				double radians = Math.toRadians(theta);
				drillTrig[i] = Math.cos(radians);
				drillTrig[i + 1] = Math.sin(radians);
			}
			pathIncrement = radiusIncrement;
			pathMaximum = maxRadius;
			pathReach = range;
			axes[0] = location.getX();
			axes[1] = location.getY();
			axes[2] = location.getZ();
			axes[3] = direction.getX();
			axes[4] = direction.getY();
			axes[5] = direction.getZ();
			endSample = BloodRules.finalquake_drill(angle, radius, depth, pathIncrement, pathMaximum, pathReach, drillTrig, axes, drillPath);
			sample = 0;
			if (endSample == 0) return null;
		}
		Location next = location.clone();
		next.setX(drillPath[sample]);
		next.setY(drillPath[sample + 1]);
		next.setZ(drillPath[sample + 2]);
		angle = drillPath[sample + 3];
		radius = drillPath[sample + 4];
		depth = drillPath[sample + 5];
		sample += 6;
		return EarthAim.loaded(next) ? next.getBlock() : null;
	}

	private boolean commitExcavation() {
		if (!committed) committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		return committed;
	}

	private boolean excavate(final Block cell, final EarthLayers.Source source, EarthLayers.SnowCover snow) {
		var gate783 = BloodGate.EarthTunnel_excavate_gate1.observe(isRemoved());
		if (gate783.probe == 2) gate783 = gate783.observe(cell.getWorld() != player.getWorld());
		if (gate783.probe == 3) gate783 = gate783.observe(cell.getWorld() != location.getWorld());
		if (gate783.probe == 4) gate783 = gate783.observe(mayExcavate(cell));
		if (gate783.probe == 5) gate783 = gate783.observe(isRemoved());
		if (gate783.probe == 6) gate783 = gate783.observe(cell.getWorld() != player.getWorld());
		if (gate783.probe == 7) gate783 = gate783.observe(loaded(cell));
		if (gate783.probe == 8) gate783 = gate783.observe(source.matches(cell));
		if (gate783.accept()) return false;
		BlockData expected = source.data();
		final long duration = BloodRules.tunnels_cut(revert, revertTime, dropLootIfNotRevert);
		if (duration <= 0) {
			if (!snow.clearPermanently(this)) return false;
			if (duration < 0) return cell.breakNaturally() && !cell.getBlockData().equals(expected);
			cell.setType(Material.AIR);
			return !cell.getBlockData().equals(expected);
		}

		final BlockData air = Material.AIR.createBlockData();
		var changes = new ArrayList<TempBlock>(2);
		boolean complete = false;
		try {
			var gate784 = BloodGate.EarthTunnel_excavate_gate2.observe(snow.borrow(this, changes));
			if (gate784.probe == 2) gate784 = gate784.observe(mayExcavate(cell));
			if (gate784.probe == 3) gate784 = gate784.observe(source.take(this, cell, changes));
			if (gate784.accept()) return false;
			for (TempBlock lease : changes.reversed()) lease.setRevertTime(duration);
			complete = true;
		} finally {
			if (!complete) EarthLayers.rollback(changes);
		}
		var gate785 = BloodGate.EarthTunnel_excavate_gate3.observe(isRemoved());
		if (gate785.probe == 2) gate785 = gate785.observe(cell.getWorld() != player.getWorld());
		if (gate785.accept()) return true;

		final Block cover = cell.getRelative(BlockFace.UP);
		final Block upper = cover.getRelative(BlockFace.UP);
		var gate786 = BloodGate.EarthTunnel_excavate_gate4.observe(loaded(cover));
		if (gate786.probe == 2) gate786 = gate786.observe(isPlant(cover));
		if (gate786.probe == 3) gate786 = gate786.observe(TempBlock.isTempBlock(cover));
		if (gate786.probe == 4) gate786 = gate786.observe(GeneralMethods.isRegionProtectedFromBuild(this, cover.getLocation()));
		if (gate786.accept()) {
			var liveBranch319 = BloodGate.EarthTunnel_excavate_branch1.observe(loaded(upper));
			if (liveBranch319.probe == 2) liveBranch319 = liveBranch319.observe(upper.getType() == Material.TALL_GRASS);
			if (liveBranch319.probe == 3) liveBranch319 = liveBranch319.observe(TempBlock.isTempBlock(upper));
			if (liveBranch319.probe == 4) liveBranch319 = liveBranch319.observe(GeneralMethods.isRegionProtectedFromBuild(this, upper.getLocation()));
			if (liveBranch319.accept())
				new TempBlock(upper, air, duration, this);
			new TempBlock(cover, air, duration, this);
		}
		return true;
	}

	void finishDrill() {
		if (isRemoved()) return;
		if (committed) bPlayer.addCooldown(this);
		remove();
	}

	private Block burstTarget() {
		return EarthAim.target(player, BloodRules.tunnels_reach(range, true));
	}

	private static boolean loaded(Block block) {
		return EarthAim.loaded(block.getLocation());
	}

	private boolean mayExcavate(Block cell) {
		var policy = BloodGate.EarthTunnel_mayExcavate;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loaded(cell);
		        case 2 -> isEarthbendable(cell);
		        case 3 -> shouldIgnoreBlock(cell);
		        case 4 -> cell.isLiquid();
		        case 5 -> cell.getState() instanceof org.bukkit.block.TileState;
		        case 6 -> EarthColumnGuard.unclaimed(cell);
		        case 7 -> revert;
		        case 8 -> EarthLayers.settledSource(cell);
		        case 9 -> GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean hasBurstTarget() {
		Block hit = burstTarget();
		var decision481 = BloodGate.EarthTunnel_hasBurstTarget_decision1.observe(hit != null);
		if (decision481.probe == 2) decision481 = decision481.observe(mayExcavate(hit));
		if (decision481.probe == 3) decision481 = decision481.observe(bPlayer.isOnCooldown("EarthTunnel Burst"));
		return decision481.accept();
	}

	private record Excavation(Block cell, EarthLayers.Source before, EarthLayers.SnowCover snow) {}

	private void burst() {
		if (checkAim(true) < 0) return;
		var gate787 = BloodGate.EarthTunnel_burst_gate1.observe(isRemoved());
		if (gate787.probe == 2) gate787 = gate787.observe(player.getWorld() != location.getWorld());
		if (gate787.probe == 3) gate787 = gate787.observe(bPlayer.canBend(this));
		if (gate787.probe == 4) gate787 = gate787.observe(bPlayer.isOnCooldown("EarthTunnel Burst"));
		if (gate787.accept()) return;
		final Block hit = burstTarget();
		var gate788 = BloodGate.EarthTunnel_burst_gate2.observe(hit == null);
		if (gate788.probe == 2) gate788 = gate788.observe(mayExcavate(hit));
		if (gate788.accept()) return;
		final Vector look = GeneralMethods.getBendingEye(player).getDirection();
		int[] offsets = new int[12];
		int used = com.projectsevenhavens.util.BloodRules.soil_burst(look.getX(), look.getY(), look.getZ(), offsets);
		final var plan = new ArrayList<Excavation>(4);
		for (int i = 0; i < used; i += 3) {
			final Block cell = hit.getRelative(offsets[i], offsets[i + 1], offsets[i + 2]);
			if (mayExcavate(cell)) {
				var snow = EarthLayers.snowOver(this, cell);
				if (snow != null) plan.add(new Excavation(cell, new EarthLayers.Source(cell), snow));
			}
		}
		int cost = BloodRules.deep_burst_cost(plan.size(), committed);
		// PSH stores Burst as the complete repeat cost. An opening punch pays two more activations.
		var liveBranch320 = BloodGate.EarthTunnel_burst_branch1.observe(cost == 0);
		if (liveBranch320.probe == 2) liveBranch320 = liveBranch320.observe(commitExcavation());
		if (liveBranch320.probe == 3) liveBranch320 = liveBranch320.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(
				this, cost == 1 ? "Burst" : "Activation", cost));
		if (liveBranch320.accept()) return;
		final var debris = new ExplosionDebris(this, hit.getLocation().add(.5, .5, .5), hit.getType());
		boolean changed = false;
		for (Excavation step : plan) {
			final Block cell = step.cell();
			final BlockData old = step.before().data();
			if (!excavate(cell, step.before(), step.snow())) continue;
			debris.changed(cell, old);
			changed = true;
			var effectGate133 = BloodGate.EarthTunnel_burst_effect1.observe(isRemoved());
			if (effectGate133.probe == 2) effectGate133 = effectGate133.observe(loaded(cell));
			if (effectGate133.accept()) cell.getWorld().spawnParticle(org.bukkit.Particle.BLOCK,
					cell.getLocation().add(.5, .5, .5), 12, .3, .3, .3, old);
		}
		var gate789 = BloodGate.EarthTunnel_burst_gate3.observe(changed);
		if (gate789.probe == 2) gate789 = gate789.observe(isRemoved());
		if (gate789.probe == 3) gate789 = gate789.observe(player.getWorld() != location.getWorld());
		if (gate789.accept()) return;
		final long tick = getRunningTicks();
		long[] clock = new long[2];
		boost = BloodRules.rocks_burst(tick, boostUntil, boost, clock);
		boostUntil = clock[0];
		nextDrillTick = clock[1];
		debris.emit();
		bPlayer.addCooldown("EarthTunnel Burst", getConfig().getLong("Abilities.Earth.EarthTunnel.BurstCooldown", BloodTuning.Read_Earth_EarthTunnel_BurstCooldown));
	}

	private static boolean shouldIgnoreBlock(final Block block) {
		Material type = block.getType();
		var decision482 = BloodGate.EarthTunnel_shouldIgnoreBlock_decision1.observe(TunnelCut.restriction(type) != 0);
		if (decision482.probe == 2) decision482 = decision482.observe(IGNORED_BLOCKS.contains(type.name()));
		return decision482.accept();
	}

	@Override
	public String getName() {
		return "EarthTunnel";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthTunnel.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthTunnel.isHarmlessAbility;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public double getDepth() {
		return this.depth;
	}

	public void setDepth(final double depth) {
		this.depth = depth;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadiusIncrement() {
		return this.radiusIncrement;
	}

	public void setRadiusIncrement(final double radiusIncrement) {
		this.radiusIncrement = radiusIncrement;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public static void clearBendableMaterials() {
		IGNORED_BLOCKS.clear();
	}

	public static void setupBendableMaterials() {
		addTags(IGNORED_BLOCKS, getConfig().getStringList("Abilities.Earth.EarthTunnel.IgnoredBlocks"));
	}

	static {
		setupBendableMaterials();
	}
}
