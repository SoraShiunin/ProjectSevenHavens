package com.projectsevenhavens.earthbending.combo;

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
	private long finishedAt = -1;
	private org.bukkit.World castWorld;

	@Override
	public boolean consumesSustainedStamina() { return finishedAt < 0; }

	private final class Pillar {
		private final Block floor;
		private final LivingEntity target;
		private final List<BlockData> source = new ArrayList<>();
		private final List<TempBlock> changes = new ArrayList<>();
		private int steps;
		private int waits;
		private boolean finished;
		private BlockDisplay display;

		private Pillar(Block floor, LivingEntity target) {
			this.floor = floor;
			this.target = target;
			for (int depth = 0; depth < (moveTerrain ? HEIGHT : 1); depth++) {
				Block block = floor.getRelative(0, -depth, 0);
				if (!canEdit(block) || !isEarthbendable(block)) break;
				source.add(block.getBlockData());
			}
		}

		private boolean ready() {
			Block above = floor.getRelative(BlockFace.UP);
			return !source.isEmpty() && canEdit(above)
					&& (moveTerrain ? above.getType().isAir() : above.isPassable());
		}

		private void animate(long age) {
			if (finished || isRemoved()) return;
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
			if (display == null) {
				display = castWorld.spawn(base.subtract(.375, 0, .375), BlockDisplay.class);
				if (isRemoved() || !display.isValid()) {
					display.remove();
					finished = true;
					return;
				}
				display.setPersistent(false);
				display.setBlock(source.getFirst());
				display.setInterpolationDuration(1);
			}
			if (!display.isValid()) { finished = true; return; }
			var transform = display.getTransformation();
			transform.getScale().set(.75f, (float) Math.max(.05, height), .75f);
			display.setInterpolationDelay(0);
			display.setTransformation(transform);
		}

		private void rise() {
			if (finished) return;
			Block destination = floor.getRelative(0, steps + 1, 0);
			if (!canEdit(destination) || !destination.getType().isAir()) {
				finished = true;
				return;
			}
			var occupants = destination.getWorld().getNearbyEntities(BoundingBox.of(destination), entity -> entity instanceof LivingEntity);
			if (!occupants.isEmpty()) {
				if (++waits > 20 || occupants.stream().anyMatch(entity -> !(entity instanceof LivingEntity living)
						|| !canLiftOccupant(living))) {
					finished = true;
					return;
				}
				for (Entity entity : occupants) lift((LivingEntity) entity, .75);
				return;
			}
			waits = 0;
			for (int offset = 0; offset < source.size(); offset++) {
				Block from = floor.getRelative(0, steps - offset, 0);
				if (!canEdit(from) || !from.getBlockData().equals(steps == 0 ? source.get(offset) : harden(source.get(offset)))) {
					finished = true;
					return;
				}
			}
			for (int offset = 0; offset < source.size(); offset++) {
				Block next = destination.getRelative(0, -offset, 0);
				BlockData data = harden(source.get(offset));
				if (!canEdit(next) || !next.getBlockData().equals(data) && !EarthLayers.place(EarthPillars.this, next, data, changes)) {
					finished = true;
					revert();
					return;
				}
			}
			Block tail = floor.getRelative(0, steps - source.size() + 1, 0);
			if (!canEdit(tail) || !EarthLayers.place(EarthPillars.this, tail, Material.AIR.createBlockData(), changes)) {
				finished = true;
				revert();
				return;
			}
			destination.getWorld().spawnParticle(Particle.BLOCK, destination.getLocation().add(.5, .5, .5),
					10, .45, .1, .45, source.getFirst());
			destination.getWorld().playSound(destination.getLocation(), org.bukkit.Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			if (++steps >= source.size()) finished = true;
		}

		private boolean canEdit(Block block) {
			return !isRemoved() && block.getWorld() == player.getWorld() && loaded(block.getLocation())
					&& !(block.getState() instanceof TileState) && !block.isLiquid()
					&& !(block.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())
					&& (!TempBlock.isTempBlock(block) || changes.contains(TempBlock.get(block)) && TempBlock.get(block).isExposed())
					&& !GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, block.getLocation());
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
		final Location feet = player.getLocation();
		final Location support = feet.clone().subtract(0, 1, 0);
		if (!loaded(support) || !loaded(feet) || !isEarthbendable(support.getBlock()) || support.getBlock().isLiquid()
				|| TempBlock.isTempBlock(support.getBlock()) || support.getBlock().getState() instanceof TileState
				|| !feet.getBlock().isPassable() || feet.getBlock().isLiquid()
				|| GeneralMethods.isRegionProtectedFromBuild(this, support)) return;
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
		castWorld = player.getWorld();
		start(false);
	}

	private boolean validTarget(LivingEntity target) {
		if (isRemoved() || target == player || !target.isValid() || target.isDead() || target.isInvulnerable()
				|| target.hasMetadata("BendingImmunity") || target.getWorld() != player.getWorld()
				|| !loaded(target.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		if (target instanceof Player other && (!player.canSee(other) || other.getGameMode() == GameMode.CREATIVE
				|| other.getGameMode() == GameMode.SPECTATOR || !target.getWorld().getPVP()
				|| Commands.invincible.contains(target.getName()))) return false;
		return !BendingBoardManager.isTeammate(player, target);
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean canLiftOccupant(final LivingEntity living) {
		if (!this.canLift(living, .75)) return false;
		final Location headroom = living.getEyeLocation().add(0, 1, 0);
		return loaded(headroom) && headroom.getBlock().isPassable();
	}

	private boolean canLift(final LivingEntity target, final double lift) {
		if (!Double.isFinite(lift) || lift <= 0 || !this.validTarget(target)) return false;
		final Location feet = target.getLocation();
		final int steps = Math.max(1, (int) Math.ceil(lift / .2));
		for (int step = 1; step <= steps; ++step) {
			final Location cell = feet.clone().add(0, lift * step / steps, 0);
			if (!loaded(cell) || GeneralMethods.isRegionProtectedFromBuild(this, cell)) return false;
		}
		return true;
	}

	public void affect(final LivingEntity target) {
		launch(target);
	}

	private boolean launch(LivingEntity target) {
		if (!validTarget(target) || damaging && damage > 0 && !DamageHandler.damageEntityConfirmed(target, damage, this)) return false;
		if (!validTarget(target)) return false;
		lift(target, Math.clamp(knockup, 0, 3));
		return true;
	}

	private void lift(LivingEntity target, double speed) {
		if (!canLift(target, speed)) return;
		GeneralMethods.trySetVelocity(this, target, new Vector(0, speed, 0), (affected, velocity) ->
				affected == target && velocity.getX() == 0 && velocity.getZ() == 0 && canLift(target, velocity.getY()));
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
		if (player.getWorld() != castWorld || (finishedAt < 0 && !bPlayer.canBendIgnoreBindsCooldowns(this))) {
			remove();
			return;
		}
		long now = getRunningTicks() * 50L;
		if (firstTime) {
			var columns = new java.util.HashSet<Block>();
			Location center = player.getLocation();
			if (!moveTerrain) center = center.getBlock().getLocation().add(.5, 0, .5);
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(center, Math.clamp(radius, 0, moveTerrain ? 32 : 16))) {
				if (!(entity instanceof LivingEntity target) || !target.isOnGround() || !validTarget(target)) continue;
				Block floor = target.getLocation().getBlock().getRelative(BlockFace.DOWN);
				if (moveTerrain && !columns.add(floor)) continue;
				Pillar pillar = new Pillar(floor, target);
				if (pillar.ready()) pillars.add(pillar);
				if (pillars.size() >= 32) break;
			}
			if (pillars.isEmpty() || bPlayer.isOnCooldown(this) || !Stamina.spend(this, false)) {
				remove();
				return;
			}
			firstTime = false;
			if (!moveTerrain) {
				finishedAt = now;
				bPlayer.addCooldown(this);
				if (isRemoved()) return;
				castWorld.playSound(center, org.bukkit.Sound.BLOCK_STONE_BREAK, .8f, .7f);
				castWorld.spawnParticle(Particle.BLOCK, center, 12, .4, .4, .4, 0,
						center.getBlock().getRelative(BlockFace.DOWN).getBlockData());
			}
			// A vetoed hit must never be followed by the physical pillar's displacement.
			for (Pillar pillar : List.copyOf(pillars)) {
				if (isRemoved()) return;
				if (!launch(pillar.target)) pillar.finished = true;
			}
			if (isRemoved()) return;
		}
		if (!moveTerrain) {
			long age = (now - finishedAt) / 50;
			if (age >= 30) { remove(); return; }
			for (Pillar pillar : List.copyOf(pillars)) pillar.animate(age);
			return;
		}
		if (finishedAt >= 0) {
			if (now - finishedAt >= Math.max(50, getConfig().getLong("Abilities.Earth.EarthPillars.Duration", 300000))) remove();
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
