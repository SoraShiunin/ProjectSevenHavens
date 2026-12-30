package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.EarthDome;

import java.util.ArrayList;

public class EarthDomeOthers extends EarthAbility implements ComboAbility {

	private Vector direction;
	private double range;
	@Attribute(Attribute.RANGE)
	private double maxRange;
	private Location loc;

	public EarthDomeOthers(final Player player) {
		super(player);

		var gate992 = BloodGate.EarthDomeOthers_EarthDomeOthers_gate1.observe(bPlayer == null);
		if (gate992.probe == 2) gate992 = gate992.observe(EarthDome.atCapacity());
		if (gate992.probe == 3) gate992 = gate992.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate992.accept()) {
			return;
		}

		this.loc = GeneralMethods.getBendingPosition(player).clone();

		final Location source = this.loc.clone().subtract(0, 1, 0);
		final BlockData expected = openingState(source);
		if (expected == null) return;

		this.range = 0;
		this.direction = this.loc.getDirection().setY(0);
		double[] aim = new double[2];
		this.maxRange = BloodRules.sand_dome(getConfig().getDouble("Abilities.Earth.EarthDome.Range"),
				direction.getX(), direction.getZ(), direction.lengthSquared(), direction.length(), aim);
		var gate993 = BloodGate.EarthDomeOthers_EarthDomeOthers_gate2.observe(maxRange < 0);
		if (gate993.probe == 2) gate993 = gate993.observe(bPlayer.isOnCooldown("EarthDome"));
		if (gate993.accept()) return;
		this.direction.setX(aim[0]).setZ(aim[1]);
		this.start(false);
		boolean started = isStarted();
		int launch = BloodRules.barrier_launch(started, started && isRemoved());
		for (; launch != 0; launch >>>= 4) {
			boolean ok = switch (launch & 15) {
				case BloodRules.BARRIER_OP_COOLDOWN -> !bPlayer.isOnCooldown("EarthDome");
				case BloodRules.BARRIER_OP_PERMISSION -> bPlayer.canBendIgnoreBinds(this);
				case BloodRules.BARRIER_OP_SNAPSHOT -> expected.equals(openingState(source));
				case BloodRules.BARRIER_OP_PAY -> com.projectsevenhavens.ability.util.Stamina.spendCombo(player, "EarthDomeOthers");
				case BloodRules.BARRIER_OP_RECOVER -> {
					bPlayer.addCooldown("EarthDome", getConfig().getLong("Abilities.Earth.EarthDome.Cooldown"));
					yield true;
				}
				default -> throw new IllegalStateException("Unknown dome launch action");
			};
			if (!ok) { remove(false); return; }
		}
	}

	private BlockData openingState(final Location source) {
		final var world = source.getWorld();
		final Location feet = player.getLocation();
		var decision566 = BloodGate.EarthDomeOthers_openingState_decision1.observe(player.isOnline());
		if (decision566.probe == 2) decision566 = decision566.observe(player.isDead());
		if (decision566.probe == 3) decision566 = decision566.observe(world == null);
		if (decision566.probe == 4) decision566 = decision566.observe(feet.getWorld() != world);
		if (decision566.probe == 5) decision566 = decision566.observe(com.projectsevenhavens.util.BloodRules.soil_projection(feet.getBlockX(), feet.getBlockY(), feet.getBlockZ(), source.getBlockX(), source.getBlockY(), source.getBlockZ(), world.getMinHeight(), world.getMaxHeight()));
		if (decision566.probe == 6) decision566 = decision566.observe(world.getWorldBorder().isInside(source));
		if (decision566.probe == 7) decision566 = decision566.observe(!world.isChunkLoaded(source.getBlockX() >> 4, source.getBlockZ() >> 4));
		if (decision566.probe == 8) decision566 = decision566.observe(RegionProtection.isRegionProtected(player, feet));
		if (decision566.probe == 9) decision566 = decision566.observe(GeneralMethods.isRegionProtectedFromBuild(this, source));
		if (decision566.accept()) return null;
		final Block block = source.getBlock();
		final BlockData data = block.getBlockData();
		if (block.isLiquid() || data instanceof Waterlogged wet && wet.isWaterlogged()
				|| block.getState() instanceof TileState || !isEarthbendable(block)) return null;
		return TempBlock.isTempBlock(block) ? null : data;
	}

	@Override
	public void progress() {
		var gate994 = BloodGate.EarthDomeOthers_progress_gate1.observe(this.player.isOnline());
		if (gate994.probe == 2) gate994 = gate994.observe(this.player.isDead());
		if (gate994.probe == 3) gate994 = gate994.observe(this.player.getWorld() != this.loc.getWorld());
		if (gate994.probe == 4) gate994 = gate994.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate994.accept()) {
			this.remove(false);
			return;
		}
		int[] filters = new int[2];
		int limit = BloodRules.barrier_trail(range, maxRange, filters);
		var gate995 = BloodGate.EarthDomeOthers_progress_gate2.observe(limit == 0);
		if (gate995.probe == 2) gate995 = gate995.observe(GeneralMethods.isRegionProtectedFromBuild(this.player, this.loc));
		if (gate995.accept()) {
			this.remove(false);
			return;
		}

		double[] motion = new double[7];
		BloodRules.barrier_advance(range, loc.getX(), loc.getY(), loc.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), motion);
		this.range = motion[0];
		Location previous = loc.clone();
		this.loc.setX(motion[1]);
		this.loc.setY(motion[2]);
		this.loc.setZ(motion[3]);
		final Block top = EarthDome.terrainSupport(this, this.loc);
		if (top == null) {
			remove(false);
			return;
		}

		this.loc.setY(top.getY() + (int) motion[4]);

		this.loc.getWorld().spawnParticle(Particle.CRIT, this.loc, 9, 0.4, 0, 0.4, 0.001, null, true);
		this.loc.getWorld().spawnParticle(Particle.BLOCK, this.loc, 7, 0.2, 0.1, 0.2, 0.001, top.getBlockData(), true);

		int examined = 0;
		candidate: for (final Entity entity : ProjectileContact.between(this, previous, loc, motion[5])) {
			if (++examined > limit) break;
			Player target = entity instanceof Player p ? p : null;
			for (int checks = filters[target == null ? 0 : 1]; checks != 0; checks >>>= 4) {
				switch (checks & 15) {
					case BloodRules.BARRIER_OP_LIVING -> {
						if (!(entity instanceof LivingEntity living)) continue candidate;
						var liveBranch279 = BloodGate.EarthDomeOthers_progress_branch1.observe(living.isValid());
						if (liveBranch279.probe == 2) liveBranch279 = liveBranch279.observe(living.isDead());
						if (liveBranch279.probe == 3) liveBranch279 = liveBranch279.observe(living.isInvulnerable());
						if (liveBranch279.accept()) continue candidate;
					}
					case BloodRules.BARRIER_OP_IMMUNITY -> {
						var gate996 = BloodGate.EarthDomeOthers_progress_gate3.observe(entity.hasMetadata("BendingImmunity"));
						if (gate996.probe == 2) gate996 = gate996.observe(entity.equals(player));
						if (gate996.accept()) continue candidate;
					}
					case BloodRules.BARRIER_OP_REGION -> {
						if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) continue candidate;
					}
					case BloodRules.BARRIER_OP_PVP -> {
						var gate997 = BloodGate.EarthDomeOthers_progress_gate4.observe(player.getWorld().getPVP());
						if (gate997.probe == 2) gate997 = gate997.observe(player.canSee(target));
						if (gate997.accept()) continue candidate;
					}
					case BloodRules.BARRIER_OP_MODE -> {
						var gate998 = BloodGate.EarthDomeOthers_progress_gate5.observe(target.getGameMode() == GameMode.CREATIVE);
						if (gate998.probe == 2) gate998 = gate998.observe(target.getGameMode() == GameMode.SPECTATOR);
						if (gate998.probe == 3) gate998 = gate998.observe(com.projectsevenhavens.command.Commands.invincible.contains(target.getName()));
						if (gate998.accept()) continue candidate;
					}
					case BloodRules.BARRIER_OP_TEAM -> {
						if (BendingBoardManager.isTeammate(player, entity)) continue candidate;
					}
					case BloodRules.BARRIER_OP_RAISE -> {
						new EarthDome(player, entity.getLocation().clone().subtract(0, motion[6], 0), true);
						remove(false);
						return;
					}
					default -> throw new IllegalStateException("Unknown dome contact probe");
				}
			}
		}
	}

	public void remove(final boolean cooldown) {
		super.remove();
		if (cooldown) {
			this.bPlayer.addCooldown("EarthDome", getConfig().getLong("Abilities.Earth.EarthDome.Cooldown"));
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeOthers.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeOthers.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeOthers.getCooldown;
	}

	@Override
	public String getName() {
		return "EarthDomeOthers";
	}

	@Override
	public Location getLocation() {
		return this.loc != null ? this.loc : null;
	}

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeOthers.isHiddenAbility;
	}

	/**
	 * Accessor Method to get the instructions for using this combo.
	 *
	 * @param player
	 * @return The steps for the combo.
	 */
	@Override
	public Object createNewComboInstance(Player player) {
		return new EarthDomeOthers(player);
	}

	/**
	 * Returns the list of abilities which constitute the combo.
	 *
	 * @return An ArrayList containing the combo's steps.
	 */
	@Override
	public ArrayList<ComboManager.AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Earth.EarthDome.Combination.Others"));
	}
}
