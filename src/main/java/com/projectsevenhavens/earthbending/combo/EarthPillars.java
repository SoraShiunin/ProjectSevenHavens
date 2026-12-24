package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;

import java.util.List;


import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.Material;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.DamageHandler;

public class EarthPillars extends EarthAbility implements ComboAbility {

	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	private boolean damaging;
	private boolean moveTerrain;
	private boolean blockDisplays;
	private static final int HEIGHT = 3;
	private final List<Pillar> pillars = new ArrayList<>();
	private boolean firstTime = true;
	private long nextStep;
	private long released;
	private long finishedAt = -1;
	private org.bukkit.World castWorld;
	private Location center;
	private Block support;
	private BlockData admitted;
	private TempBlock supportLayer;
	private boolean progressing;

	@Override
	public boolean consumesSustainedStamina() { return !firstTime && finishedAt < 0; }

	private final class Pillar {
		private final DisplayMotion motion = new DisplayMotion();
		private final Block floor;
		private final LivingEntity target;
		private final BlockData cover;
		private final List<BlockData> source = new ArrayList<>();
		private final java.util.Map<Block, TempBlock> borrowed = new java.util.HashMap<>();
		private final List<TempBlock> changes = new ArrayList<>();
		private int steps;
		private int waits;
		private boolean finished;
		private long launched = -1;
		private final Location impact;
		private BlockDisplay display;

		private Pillar(Block floor, LivingEntity target) {
			this.floor = floor;
			impact = floor.getLocation().add(.5, 1.08, .5);
			this.target = target;
			Block above = floor.getRelative(BlockFace.UP);
			this.cover = above.getType() == Material.SNOW ? above.getBlockData() : null;
			for (int depth = 0; depth < (moveTerrain ? HEIGHT : 1); depth++) {
				Block block = floor.getRelative(0, -depth, 0);
				if (EarthLayers.settledSource(block)) borrowed.put(block, TempBlock.get(block));
				if (!canEdit(block) || !isEarthbendable(block)) break;
				source.add(block.getBlockData());
			}
		}

		private boolean openFront(Block block) {
			if (steps == 0 && cover != null)
				return block.equals(floor.getRelative(BlockFace.UP)) && EarthLayers.openSurface(EarthPillars.this, block)
						&& cover.equals(block.getBlockData());
			return block.getType().isAir();
		}

		private boolean ready() {
			Block above = floor.getRelative(BlockFace.UP);
			return !source.isEmpty() && validTarget(target) && canEdit(above)
					&& (moveTerrain ? openFront(above) : EarthLayers.openSurface(EarthPillars.this, above))
					&& intact() && atTargetFloor(target, floor);
		}

		private boolean intact() {
			for (int offset = 0; offset < source.size(); offset++) {
				Block from = floor.getRelative(0, steps - offset, 0);
				if (!canEdit(from) || !from.getBlockData().equals(steps == 0 ? source.get(offset) : harden(source.get(offset)))) return false;
			}
			return !isRemoved();
		}

		private void launch() {
			if (launched >= 0 || finished || firstTime) return;
			double reach = EffectTravel.reach(getRunningTicks() - released, .95, 64);
			if (reach == 0) return;
			Location front = EffectTravel.tip(center, impact, reach);
			if (!loaded(front) || GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, front) || isRemoved()) {
				finished = true;
				return;
			}
			castWorld.spawnParticle(Particle.BLOCK, front, 4, .11, .08, .11, .015, admitted);
			if (front.distanceSquared(impact) > .000001) return;
			launched = getRunningTicks();
			// A veto or a move during either event also cancels this target's physical column.
			finished = !supported() || !ready()
					|| damaging && damage > 0 && !DamageHandler.damageEntityConfirmed(target, damage, EarthPillars.this)
					|| !supported() || !ready()
					|| knockup > 0 && !lift(target, Math.min(3, knockup), this, null);
		}

		private void animate() {
			if (finished || isRemoved() || launched < 0) return;
			long age = getRunningTicks() - launched + 1;
			if (age >= 30) { finished = true; revert(); return; }
			Location base = floor.getLocation().add(.5, 1, .5);
			double height = 1.6 * Math.min(1, age / 6.0) * Math.min(1, (30 - age) / 8.0);
			Location top = base.clone().add(0, height, 0);
			if (!loaded(base) || !loaded(top) || GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, base)
					|| GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, top) || isRemoved()) {
				finished = true;
				revert();
				return;
			}
			if (!blockDisplays) {
				if (age % 2 == 0) castWorld.spawnParticle(Particle.BLOCK, top, 5, .3, .1, .3, 0, source.getFirst());
				return;
			}
			if (display != null && display.isValid() && age % DisplayMotion.TICKS != 0) return;
			if (display == null) {
				display = DisplaySpawn.pending(base.clone().subtract(.375, 0, .375));
				if (isRemoved() || !display.isValid()) {
					display.remove();
					finished = true;
					return;
				}
				display.setPersistent(false);
				display.setBlock(source.getFirst());
				display.setInterpolationDuration(DisplayMotion.TICKS);
			}
			if (!display.isValid()) { finished = true; return; }
			float h = (float) Math.max(.05, height);
			if (!motion.pose(0, display, base.add(0, h / 2, 0), .75f, h, .75f, null)) return;
			var transform = display.getTransformation();
			transform.getScale().set(.75f, h, .75f);
			DisplayMotion.transform(display, transform);
		}

		private void rise() {
			if (finished || launched < 0) return;
			Block destination = floor.getRelative(0, steps + 1, 0);
			if (!canEdit(destination) || !openFront(destination) || !intact()) {
				finished = true;
				return;
			}
			var occupants = destination.getWorld().getNearbyEntities(BoundingBox.of(destination), entity -> entity instanceof LivingEntity);
			if (!occupants.isEmpty()) {
				if (++waits > 20 || occupants.stream().anyMatch(entity -> !(entity instanceof LivingEntity living)
						|| !canLift(living, .75))) {
					finished = true;
					return;
				}
				for (Entity entity : occupants) {
					if (!lift((LivingEntity) entity, .75, this, destination)) {
						finished = true;
						break;
					}
				}
				return;
			}
			waits = 0;
			for (int offset = 0; offset < source.size(); offset++) {
				Block next = destination.getRelative(0, -offset, 0);
				BlockData data = harden(source.get(offset));
				TempBlock prior = TempBlock.get(next);
				if (!canEdit(next) || (!next.getBlockData().equals(data) || prior != null && borrowed.get(next) == prior)
						&& !EarthLayers.shift(EarthPillars.this, next, data, changes, prior)) {
					finished = true;
					revert();
					return;
				}
			}
			Block tail = floor.getRelative(0, steps - source.size() + 1, 0);
			if (!canEdit(tail) || !EarthLayers.shift(EarthPillars.this, tail, Material.AIR.createBlockData(), changes, TempBlock.get(tail))) {
				finished = true;
				revert();
				return;
			}
			destination.getWorld().spawnParticle(Particle.BLOCK, destination.getLocation().add(.5, .5, .5),
					10, .45, .1, .45, source.getFirst());
			destination.getWorld().playSound(destination.getLocation(), org.bukkit.Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			if (++steps >= source.size()) {
				finished = true;
				// Only expose the final solid column, never an intermediate step hidden below another lease.
				for (TempBlock layer : List.copyOf(changes)) {
					Block cell = layer.getBlock();
					if (TempBlock.get(cell) != layer && changes.contains(TempBlock.get(cell))) {
						EarthLayers.retire(layer);
						changes.remove(layer);
					} else if (cell.getY() > floor.getY() && layer.isExposed() && cell.getType().isSolid()) {
						EarthLayers.settled(layer);
					}
				}
			}
		}

		private boolean canEdit(Block block) {
			if (!dryCell(block)) return false;
			TempBlock layer = TempBlock.get(block);
			return layer == null ? !borrowed.containsKey(block) && !TempBlock.hasRecoveryRecord(block)
					: changes.contains(layer) && layer.isExposed() || borrowed.get(block) == layer && EarthLayers.settledSource(block);
		}

		private void revert() {
			if (display != null) {
				display.remove();
				display = null;
			}
			EarthLayers.rollback(changes);
		}
	}

	public EarthPillars(final Player player, final boolean fall) {
		super(player);
		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)) return;
		castWorld = player.getWorld();
		center = player.getLocation();
		Location below = center.clone().subtract(0, 1, 0);
		if (!loaded(below) || !loaded(center)) return;
		support = below.getBlock();
		supportLayer = TempBlock.get(support);
		admitted = support.getBlockData();
		if (!supported()) return;
		double threshold = getConfig().getDouble("Abilities.Earth.EarthPillars.FallThreshold");
		if (fall && player.getFallDistance() < threshold) return;
		moveTerrain = getConfig().getBoolean("Abilities.Earth.EarthPillars.MoveTerrain", false);
		blockDisplays = getConfig().getBoolean("Abilities.Earth.EarthPillars.BlockDisplays", true);
		radius = fall && moveTerrain ? threshold : getConfig().getDouble("Abilities.Earth.EarthPillars.Radius");
		damage = getConfig().getDouble("Abilities.Earth.EarthPillars.Damage.Value");
		knockup = getConfig().getDouble("Abilities.Earth.EarthPillars.Knockup");
		damaging = fall && moveTerrain || getConfig().getBoolean("Abilities.Earth.EarthPillars.Damage.Enabled");
		if (fall && moveTerrain) {
			damage *= knockup;
			knockup += player.getFallDistance() / 100;
		}
		if (!moveTerrain) center = support.getLocation().add(.5, 1, .5);
		start(false);
		if (isStarted() && !isRemoved() && !supported()) remove();
	}

	private boolean activeCaster() {
		return !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& bPlayer == BendingPlayer.getBendingPlayer(player);
	}

	private boolean dryCell(Block block) {
		Location at = block.getLocation();
		return activeCaster() && at.getWorld() == castWorld && loaded(at)
				&& castWorld.getWorldBorder().isInside(at.clone().add(.5, .5, .5))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, at) && activeCaster() && loaded(at)
				&& !getMovedEarth().containsKey(block) && !getPreventEarthbendingBlocks().contains(block)
				&& !(block.getState() instanceof TileState) && !block.isLiquid() && !isWater(block.getBlockData());
	}

	// Input, start listeners and the first progress tick can all observe different terrain.
	private boolean supported() {
		if (!activeCaster() || !loaded(center) || !dryCell(support) || !isEarthbendable(support)) return false;
		return dryCell(support.getRelative(BlockFace.UP)) && sameSupport();
	}

	private boolean sameSupport() {
		if (!activeCaster() || !loaded(center)) return false;
		Block above = support.getRelative(BlockFace.UP);
		return EarthLayers.openSurface(this, above) && !above.isLiquid() && !isWater(above.getBlockData())
				&& !TempBlock.isTempBlock(above) && !TempBlock.hasRecoveryRecord(above)
				&& (supportLayer == null ? !TempBlock.isTempBlock(support) && !TempBlock.hasRecoveryRecord(support)
						: TempBlock.get(support) == supportLayer && EarthLayers.settledSource(support))
				&& admitted.equals(support.getBlockData()) && (!firstTime || player.getLocation().getBlock().equals(above));
	}

	private boolean atTargetFloor(LivingEntity target, Block floor) {
		Location feet = target.getLocation();
		double range = Math.clamp(radius, 0, moveTerrain ? 32 : 16);
		return activeCaster() && feet.getWorld() == castWorld && loaded(feet) && target.isOnGround()
				&& feet.distanceSquared(center) <= range * range && feet.getBlock().getRelative(BlockFace.DOWN).equals(floor);
	}

	private boolean validTarget(LivingEntity target) {
		if (!activeCaster() || target == player || !target.isValid() || target.isDead() || target.isInvulnerable()
				|| target.hasMetadata("BendingImmunity") || target.getWorld() != castWorld
				|| !loaded(target.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		if (target instanceof Player other && (!player.canSee(other) || other.getGameMode() == GameMode.CREATIVE
				|| other.getGameMode() == GameMode.SPECTATOR || !target.getWorld().getPVP()
				|| Commands.invincible.contains(target.getName()))) return false;
		return activeCaster() && target.getWorld() == castWorld && !BendingBoardManager.isTeammate(player, target);
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean canLift(final LivingEntity target, final double lift) {
		if (!Double.isFinite(lift) || lift <= 0 || lift > 3 || !validTarget(target) || target.isInsideVehicle()
				|| target.hasMetadata("BendingMovementImmunity") || MovementHandler.isStopped(target)) return false;
		// Check the whole rider, including headroom and the far side of a chunk boundary.
		var box = target.getBoundingBox();
		if (box.getWidthX() > 8 || box.getWidthZ() > 8 || box.getHeight() > 16) return false;
		int bottom = (int) Math.floor(box.getMinY() + 1e-7);
		int top = (int) Math.floor(box.getMaxY() + lift - 1e-7);
		if (bottom < castWorld.getMinHeight() || top >= castWorld.getMaxHeight()) return false;
		for (int x = (int) Math.floor(box.getMinX() + 1e-7); x <= Math.floor(box.getMaxX() - 1e-7); x++) {
			for (int z = (int) Math.floor(box.getMinZ() + 1e-7); z <= Math.floor(box.getMaxZ() - 1e-7); z++) {
				if (!castWorld.isChunkLoaded(x >> 4, z >> 4)) return false;
				for (int y = bottom; y <= top; y++) {
					Block cell = castWorld.getBlockAt(x, y, z);
					if (!EarthLayers.clearAtFeet(this, cell, box.getMinY()) || !castWorld.getWorldBorder().isInside(cell.getLocation().add(.5, .5, .5))
							|| GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) return false;
				}
			}
		}
		return activeCaster() && target.getWorld() == castWorld && target.getBoundingBox().equals(box);
	}

	public void affect(final LivingEntity target) {
		for (Pillar pillar : List.copyOf(pillars)) if (pillar.target == target) pillar.launch();
	}

	private boolean lift(LivingEntity target, double speed, Pillar pillar, Block destination) {
		if (!canLift(target, speed)) return false;
		Location from = target.getLocation();
		return GeneralMethods.trySetVelocity(this, target, new Vector(0, speed, 0), (affected, velocity) ->
				affected == target && velocity.getX() == 0 && velocity.getZ() == 0 && velocity.getY() <= speed
				&& canLift(target, velocity.getY())
				&& (destination == null ? supported() && pillar.ready()
						: pillar.intact() && pillar.canEdit(destination) && pillar.openFront(destination)
						&& target.getBoundingBox().overlaps(BoundingBox.of(destination)))
				&& activeCaster() && target.getWorld() == castWorld && from.distanceSquared(target.getLocation()) < 1e-8);
	}

	private static BlockData harden(BlockData source) {
		return switch (source.getMaterial()) {
			case SAND -> Material.SANDSTONE.createBlockData();
			case RED_SAND -> Material.RED_SANDSTONE.createBlockData();
			case GRAVEL -> Material.STONE.createBlockData();
			default -> {
				String name = source.getMaterial().name();
				Material concrete = name.endsWith("_CONCRETE_POWDER") ? Material.getMaterial(name.replace("_POWDER", "")) : null;
				yield concrete != null ? concrete.createBlockData() : source;
			}
		};
	}

	@Override
	public void progress() {
		if (progressing || !isStarted() || isRemoved()) return;
		progressing = true;
		try {
			advance();
		} finally {
			progressing = false;
		}
	}

	private void advance() {
		if (!activeCaster() || (finishedAt < 0 && !bPlayer.canBendIgnoreBindsCooldowns(this))) {
			remove();
			return;
		}
		long now = getRunningTicks() * 50L;
		if (firstTime) {
			if (!supported() || !Double.isFinite(radius) || radius <= 0) { remove(); return; }
			var columns = new java.util.HashSet<Block>();
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, Math.clamp(radius, 0, moveTerrain ? 32 : 16))) {
				if (!(entity instanceof LivingEntity target) || !target.isOnGround() || !validTarget(target)) continue;
				Block floor = target.getLocation().getBlock().getRelative(BlockFace.DOWN);
				if (!atTargetFloor(target, floor) || moveTerrain && columns.contains(floor)) continue;
				Pillar pillar = new Pillar(floor, target);
				if (pillar.ready()) {
					pillars.add(pillar);
					columns.add(floor);
				}
				if (pillars.size() >= 32) break;
			}
			// Bend and region hooks can change either end of the cast during candidate selection.
			if (pillars.isEmpty() || !bPlayer.canBendIgnoreBinds(this) || !supported()) { remove(); return; }
			for (Pillar pillar : List.copyOf(pillars)) if (!pillar.ready()) pillars.remove(pillar);
			if (pillars.isEmpty() || !sameSupport() || bPlayer.isOnCooldown(this) || !Stamina.spend(this, false)) {
				remove();
				return;
			}
			released = getRunningTicks();
			firstTime = false;
			if (!moveTerrain) {
				finishedAt = now;
				bPlayer.addCooldown(this);
				if (!supported()) { remove(); return; }
				castWorld.playSound(center, org.bukkit.Sound.BLOCK_STONE_BREAK, .8f, .7f);
				castWorld.spawnParticle(Particle.BLOCK, center, 12, .4, .4, .4, 0, admitted);
			}
			// A vetoed hit must never be followed by the physical pillar's displacement.
		}
		if (!moveTerrain || finishedAt < 0) {
			for (Pillar pillar : List.copyOf(pillars)) {
				if (isRemoved()) return;
				pillar.launch();
			}
		}
		if (!moveTerrain) {
			for (Pillar pillar : List.copyOf(pillars)) pillar.animate();
			if (pillars.stream().allMatch(pillar -> pillar.finished)) remove();
			return;
		}
		if (finishedAt >= 0) {
			if (now - finishedAt >= Math.max(50, getConfig().getLong("Abilities.Earth.EarthPillars.Duration", 120000))) remove();
			return;
		}
		if (now < nextStep) return;
		double speed = Math.max(.1, getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed", 10));
		nextStep = now + Math.max(50, Math.round(1000 / speed));
		for (Pillar pillar : List.copyOf(pillars)) {
			pillar.rise();
			if (isRemoved()) return;
		}
		if (pillars.stream().allMatch(pillar -> pillar.finished)) {
			finishedAt = now;
			bPlayer.addCooldown(this);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		while (!pillars.isEmpty()) pillars.removeLast().revert();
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
	public long getCooldown() {
		return getConfig().getLong("Abilities.Earth.EarthPillars.Cooldown");
	}

	@Override
	public String getName() {
		return "EarthPillars";
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new EarthPillars(player, false);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Earth.EarthPillars.Combination"));
	}
}
