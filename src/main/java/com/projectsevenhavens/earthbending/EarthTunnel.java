package com.projectsevenhavens.earthbending;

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
	private Vector right;
	private Vector up;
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
		if (bPlayer == null || hasAbility(player, EarthTunnel.class) || getAbilities(EarthTunnel.class).size() >= 128) return;

		this.cooldown = getConfig().getLong("Abilities.Earth.EarthTunnel.Cooldown");
		this.maxRadius = Math.clamp(getConfig().getDouble("Abilities.Earth.EarthTunnel.MaxRadius"), .05, 4);
		this.range = Math.clamp(getConfig().getDouble("Abilities.Earth.EarthTunnel.Range"), 1, 128);
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Earth.EarthTunnel.Radius"), .05, maxRadius);
		this.interval = getConfig().getLong("Abilities.Earth.EarthTunnel.Interval");
		this.aimGrace = punch ? 0 : Math.clamp(getConfig().getInt("Abilities.Earth.EarthTunnel.AimGraceTicks", 6), 0, 40);
		this.blocksPerInterval = getConfig().getInt("Abilities.Earth.EarthTunnel.BlocksPerInterval");
		this.revert = getConfig().getBoolean("Abilities.Earth.EarthTunnel.Revert");
		this.dropLootIfNotRevert = getConfig().getBoolean("Abilities.Earth.EarthTunnel.DropLootIfNotRevert");
		this.revertTime = getConfig().getLong("Abilities.Earth.EarthTunnel.RevertCheckTime");

		this.time = System.currentTimeMillis();

		this.location = GeneralMethods.getBendingEye(player).clone();
		if (!this.bPlayer.canBend(this) || !EarthAim.loaded(location) || !Double.isFinite(range)
				|| !Double.isFinite(radius) || !Double.isFinite(maxRadius)) return;
		Block hit = BlockSource.aimed(player, range);
		this.block = BlockSource.earthGround(player, hit, range);
		if (hit != null && block == null) return;
		this.origin = block == null ? location.clone() : block.getLocation();
		this.direction = this.location.getDirection().clone().normalize();
		final Vector axis = Math.abs(direction.getY()) > .95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
		this.right = direction.clone().crossProduct(axis).normalize();
		this.up = right.clone().crossProduct(direction).normalize();
		this.depth = 0;
		if (block != null) {
			if (!block.isPassable() && !mayExcavate(block)) return;
			if (GeneralMethods.isRegionProtectedFromBuild(this, origin)) return;
			this.depth = Math.max(0, this.origin.clone().add(.5, .5, .5).distance(this.location) - 1);
		}
		this.angle = 0;

		this.radiusIncrement = this.radius;

		if (punch && !hasBurstTarget()) return;
		this.start(false);
		if (punch && isStarted() && !isRemoved()) {
			burst();
			if (!player.isSneaking() && !isRemoved()) remove();
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		return committed;
	}

	@Override
	public void progress() {
		if (!EarthInput.bound(player, castSlot, getName()) || !this.bPlayer.canBendIgnoreBinds(this)
				|| !player.isSneaking() || player.getWorld() != location.getWorld()) {
			finishDrill();
			return;
		}

		long tick = getRunningTicks();
		int activeBoost = tick < boostUntil ? boost : 0;
		long spacing = Math.max(1L, Math.round(interval / (50.0 * (1 + activeBoost))));
		if (!aimed()) {
			if (aimGrace == 0 || !routeOpen() || pausedAt >= 0 && tick - pausedAt >= aimGrace) {
				finishDrill();
				return;
			}
			if (pausedAt < 0) {
				pausedAt = tick;
				if (lastCut != null && com.projectsevenhavens.interaction.SurfaceMark.clear(this,
						GeneralMethods.getBendingEye(player), lastCut)) lastCut.getWorld().spawnParticle(org.bukkit.Particle.BLOCK,
						lastCut, 5, .12, .09, .12, .015, cutDust);
			}
			if (tick >= nextDrillTick) nextDrillTick = tick + spacing;
			return;
		}
		if (pausedAt >= 0) {
			if (tick - pausedAt > aimGrace || !routeOpen()) { finishDrill(); return; }
			pausedAt = -1;
		}
		if (tick < nextDrillTick) return;
		nextDrillTick = tick + spacing;
		time = System.currentTimeMillis();
		int limit = Math.clamp(blocksPerInterval + 2 * activeBoost, 1, 16);
		for (int scanned = 0, removed = 0; scanned < 512 && removed < limit; scanned++) {
			if (depth > range || examined.size() >= 8192) {
				finishDrill();
				return;
			}
			Block cell = nextCell();
			if (cell == null || !loaded(cell)) {
				finishDrill();
				return;
			}
			if (!examined.add(cell) || shouldIgnoreBlock(cell) || TempBlock.isTempBlock(cell)
					&& !(revert && EarthLayers.settledSource(cell))) continue;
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
			if (snow == null || !commitExcavation()) {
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

	private boolean aimed() {
		return GeneralMethods.getBendingEye(player).getDirection().dot(direction) >= Math.cos(Math.toRadians(20));
	}

	private boolean routeOpen() {
		if (!EarthAim.loaded(location) || GeneralMethods.isRegionProtectedFromBuild(this, location)) return false;
		if (lastCut == null && block != null && !mayExcavate(block)) return false;
		if (lastCut != null && (!EarthAim.loaded(lastCut) || !lastCut.getBlock().isPassable()
				|| GeneralMethods.isRegionProtectedFromBuild(this, lastCut))) return false;
		// The last cut may be on the side of the spiral, hidden behind uncut earth.
		// Preserve the open part of the original drill axis, independently of the dust cue.
		double limit = lastCut == null ? origin.distance(location) : lastCut.distance(location);
		if (pausedAt < 0) pausedReach = BlockSource.openReach(location, direction, Math.min(range, limit));
		return pausedReach <= .001 || com.projectsevenhavens.interaction.SurfaceMark.clear(this, location,
				location.clone().add(direction.clone().multiply(pausedReach)));
	}

	private Block nextCell() {
		double radians = Math.toRadians(angle);
		Location next = location.clone().add(direction.clone().multiply(depth))
				.add(right.clone().multiply(Math.cos(radians) * radius))
				.add(up.clone().multiply(Math.sin(radians) * radius));
		angle += 20;
		if (angle >= 360) {
			angle = 0;
			radius += Math.max(.05, radiusIncrement);
			if (radius > maxRadius + .0001) {
				radius = Math.max(.05, radiusIncrement);
				depth += .5;
			}
		}
		return EarthAim.loaded(next) ? next.getBlock() : null;
	}

	private boolean commitExcavation() {
		if (!committed) committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		return committed;
	}

	private boolean excavate(final Block cell, final EarthLayers.Source source, EarthLayers.SnowCover snow) {
		if (isRemoved() || cell.getWorld() != player.getWorld() || cell.getWorld() != location.getWorld()
				|| !mayExcavate(cell) || isRemoved() || cell.getWorld() != player.getWorld()
				|| !loaded(cell) || !source.matches(cell)) return false;
		BlockData expected = source.data();
		if (!revert) {
			if (!snow.clearPermanently(this)) return false;
			if (dropLootIfNotRevert) return cell.breakNaturally() && !cell.getBlockData().equals(expected);
			cell.setType(Material.AIR);
			return !cell.getBlockData().equals(expected);
		}

		final long duration = Math.clamp(revertTime, 50, 600000);
		final BlockData air = Material.AIR.createBlockData();
		var changes = new ArrayList<TempBlock>(2);
		boolean complete = false;
		try {
			if (!snow.borrow(this, changes) || !mayExcavate(cell) || !source.take(this, cell, changes)) return false;
			for (TempBlock lease : changes.reversed()) lease.setRevertTime(duration);
			complete = true;
		} finally {
			if (!complete) EarthLayers.rollback(changes);
		}
		if (isRemoved() || cell.getWorld() != player.getWorld()) return true;

		final Block cover = cell.getRelative(BlockFace.UP);
		final Block upper = cover.getRelative(BlockFace.UP);
		if (loaded(cover) && isPlant(cover) && !TempBlock.isTempBlock(cover)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, cover.getLocation())) {
			if (loaded(upper) && upper.getType() == Material.TALL_GRASS && !TempBlock.isTempBlock(upper)
					&& !GeneralMethods.isRegionProtectedFromBuild(this, upper.getLocation()))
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
		return EarthAim.target(player, Math.clamp(range, 1, 8));
	}

	private static boolean loaded(Block block) {
		return EarthAim.loaded(block.getLocation());
	}

	private boolean mayExcavate(Block cell) {
		return loaded(cell) && isEarthbendable(cell) && !shouldIgnoreBlock(cell)
				&& !cell.isLiquid() && !(cell.getState() instanceof org.bukkit.block.TileState)
				&& (EarthColumnGuard.unclaimed(cell) || revert && EarthLayers.settledSource(cell))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation());
	}

	private boolean hasBurstTarget() {
		Block hit = burstTarget();
		return hit != null && mayExcavate(hit) && !bPlayer.isOnCooldown("EarthTunnel Burst");
	}

	private record Excavation(Block cell, EarthLayers.Source before, EarthLayers.SnowCover snow) {}

	private void burst() {
		if (pausedAt >= 0 || aimGrace > 0 && !aimed()) return;
		if (isRemoved() || player.getWorld() != location.getWorld() || !bPlayer.canBend(this)
				|| bPlayer.isOnCooldown("EarthTunnel Burst")) return;
		final Block hit = burstTarget();
		if (hit == null || !mayExcavate(hit)) return;
		final Vector look = GeneralMethods.getBendingEye(player).getDirection();
		final boolean horizontal = Math.abs(look.getY()) > .75;
		final boolean acrossX = Math.abs(look.getZ()) >= Math.abs(look.getX());
		final var plan = new ArrayList<Excavation>(4);
		for (int a = 0; a < 2; a++) {
			for (int b = 0; b < 2; b++) {
				final Block cell = hit.getRelative(horizontal || acrossX ? a : 0, horizontal ? 0 : b, horizontal ? b : acrossX ? 0 : a);
				if (mayExcavate(cell)) {
					var snow = EarthLayers.snowOver(this, cell);
					if (snow != null) plan.add(new Excavation(cell, new EarthLayers.Source(cell), snow));
				}
			}
		}
		boolean alreadyCommitted = committed;
		// PSH stores Burst as the complete repeat cost. An opening punch pays two more activations.
		if (plan.isEmpty() || !commitExcavation() || !com.projectsevenhavens.ability.util.Stamina.spendForAction(
				this, alreadyCommitted ? "Burst" : "Activation", alreadyCommitted ? 1 : 2)) return;
		final var debris = new ExplosionDebris(this, hit.getLocation().add(.5, .5, .5), hit.getType());
		boolean changed = false;
		for (Excavation step : plan) {
			final Block cell = step.cell();
			final BlockData old = step.before().data();
			if (!excavate(cell, step.before(), step.snow())) continue;
			debris.changed(cell, old);
			changed = true;
			if (!isRemoved() && loaded(cell)) cell.getWorld().spawnParticle(org.bukkit.Particle.BLOCK,
					cell.getLocation().add(.5, .5, .5), 12, .3, .3, .3, old);
		}
		if (!changed || isRemoved() || player.getWorld() != location.getWorld()) return;
		final long tick = getRunningTicks();
		boost = tick < boostUntil ? Math.min(4, boost + 1) : 1;
		boostUntil = tick + 24;
		nextDrillTick = tick;
		debris.emit();
		bPlayer.addCooldown("EarthTunnel Burst", getConfig().getLong("Abilities.Earth.EarthTunnel.BurstCooldown", 150));
	}

	private static boolean shouldIgnoreBlock(final Block block) {
		String name = block.getType().name();
		return name.endsWith("_ORE") || name.equals("ANCIENT_DEBRIS") || name.equals("GILDED_BLACKSTONE")
				|| name.equals("BEDROCK") || name.equals("BARRIER") || name.equals("STRUCTURE_BLOCK")
				|| name.equals("JIGSAW") || IGNORED_BLOCKS.contains(name);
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
