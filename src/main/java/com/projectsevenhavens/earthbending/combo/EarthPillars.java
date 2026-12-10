package com.projectsevenhavens.earthbending.combo;

import java.util.ArrayList;

import java.util.List;


import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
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
	private static final int HEIGHT = 3;
	private final List<Pillar> pillars = new ArrayList<>();
	private boolean firstTime = true;
	private long nextStep;
	private long finishedAt = -1;
	private org.bukkit.World castWorld;

	private final class Pillar {
		private final Block floor;
		private final LivingEntity target;
		private final List<BlockData> source = new ArrayList<>();
		private final List<TempBlock> changes = new ArrayList<>();
		private int steps;
		private int waits;
		private boolean finished;

		private Pillar(Block floor, LivingEntity target) {
			this.floor = floor;
			this.target = target;
			for (int depth = 0; depth < HEIGHT; depth++) {
				Block block = floor.getRelative(0, -depth, 0);
				if (!isEarthbendable(block) || !canEdit(block)) break;
				source.add(block.getBlockData());
			}
		}

		private boolean ready() {
			return !source.isEmpty() && canEdit(floor.getRelative(BlockFace.UP))
					&& floor.getRelative(BlockFace.UP).getType().isAir();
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
				if (++waits > 20 || occupants.stream().anyMatch(entity -> !(entity instanceof LivingEntity living) || !validTarget(living)
						|| !living.getEyeLocation().clone().add(0, 1, 0).getBlock().isPassable())) {
					finished = true;
					return;
				}
				occupants.forEach(entity -> GeneralMethods.setVelocity(EarthPillars.this, entity, new Vector(0, .75, 0)));
				return;
			}
			waits = 0;
			for (int offset = 0; offset < source.size(); offset++) {
				Block from = floor.getRelative(0, steps - offset, 0);
				if (!canEdit(from)) { finished = true; return; }
			}
			for (int offset = 0; offset < source.size(); offset++) {
				Block next = destination.getRelative(0, -offset, 0);
				BlockData data = harden(source.get(offset));
				if (!next.getBlockData().equals(data)) changes.add(new TempBlock(next, data, EarthPillars.this));
			}
			Block tail = floor.getRelative(0, steps - source.size() + 1, 0);
			changes.add(new TempBlock(tail, Material.AIR.createBlockData(), EarthPillars.this));
			destination.getWorld().spawnParticle(Particle.BLOCK, destination.getLocation().add(.5, .5, .5),
					10, .45, .1, .45, source.getFirst());
			destination.getWorld().playSound(destination.getLocation(), org.bukkit.Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			if (++steps >= source.size()) {
				finished = true;
				if (validTarget(target) && target.getWorld() == destination.getWorld()
						&& target.getLocation().distanceSquared(destination.getLocation().add(.5, 1, .5)) <= 9) affect(target);
			}
		}

		private boolean canEdit(Block block) {
			return block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight()
					&& block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
					&& !(block.getState() instanceof TileState) && !block.isLiquid()
					&& (!TempBlock.isTempBlock(block) || changes.contains(TempBlock.get(block)))
					&& !GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, block.getLocation());
		}

		private void revert() {
			for (int i = changes.size() - 1; i >= 0; i--) changes.get(i).revertBlock();
			changes.clear();
		}
	}

	public EarthPillars(final Player player, final boolean fall) {
		super(player);
		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)
				|| !isEarthbendable(player.getLocation().getBlock().getRelative(BlockFace.DOWN))) return;
		double threshold = getConfig().getDouble("Abilities.Earth.EarthPillars.FallThreshold");
		if (fall && player.getFallDistance() < threshold) return;
		radius = fall ? threshold : getConfig().getDouble("Abilities.Earth.EarthPillars.Radius");
		damage = getConfig().getDouble("Abilities.Earth.EarthPillars.Damage.Value");
		knockup = getConfig().getDouble("Abilities.Earth.EarthPillars.Knockup");
		damaging = fall || getConfig().getBoolean("Abilities.Earth.EarthPillars.Damage.Enabled");
		if (fall) {
			damage *= knockup;
			knockup += player.getFallDistance() / 100;
		}
		castWorld = player.getWorld();
		start(false);
	}

	private boolean validTarget(LivingEntity target) {
		if (target == player || !target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
				|| GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		if (target instanceof Player && (!target.getWorld().getPVP() || Commands.invincible.contains(target.getName()))) return false;
		var team = player.getScoreboard().getEntryTeam(player.getName());
		return team == null || !team.hasEntry(target instanceof Player ? target.getName() : target.getUniqueId().toString());
	}

	public void affect(final LivingEntity target) {
		if (!validTarget(target)) return;
		if (damaging && damage > 0) {
			double health = target.getHealth() + target.getAbsorptionAmount();
			DamageHandler.damageEntity(target, damage, this);
			if (target.getHealth() + target.getAbsorptionAmount() >= health) return;
		}
		GeneralMethods.setVelocity(this, target, new Vector(0, Math.clamp(knockup, 0, 3), 0));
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
		if (player.getWorld() != castWorld) { remove(); return; }
		long now = System.currentTimeMillis();
		if (firstTime) {
			var columns = new java.util.HashSet<Block>();
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(player.getLocation(), Math.clamp(radius, 0, 32))) {
				if (!(entity instanceof LivingEntity target) || !target.isOnGround() || !validTarget(target)) continue;
				Block floor = target.getLocation().getBlock().getRelative(BlockFace.DOWN);
				if (!columns.add(floor)) continue;
				Pillar pillar = new Pillar(floor, target);
				if (pillar.ready()) pillars.add(pillar);
				if (pillars.size() >= 128) break;
			}
			if (pillars.isEmpty() || bPlayer.isOnCooldown(this) || !Stamina.spend(this, false)) {
				remove();
				return;
			}
			firstTime = false;
		}
		if (finishedAt >= 0) {
			if (now - finishedAt >= Math.max(50, getConfig().getLong("Abilities.Earth.EarthPillars.Duration", 300000))) remove();
			return;
		}
		if (now < nextStep) return;
		double speed = Math.max(.1, getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed", 10));
		nextStep = now + Math.max(50, Math.round(1000 / speed));
		for (Pillar pillar : pillars) pillar.rise();
		if (pillars.stream().allMatch(pillar -> pillar.finished)) {
			finishedAt = now;
			bPlayer.addCooldown(this);
		}
	}

	@Override
	public void remove() {
		for (Pillar pillar : pillars) pillar.revert();
		pillars.clear();
		super.remove();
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
