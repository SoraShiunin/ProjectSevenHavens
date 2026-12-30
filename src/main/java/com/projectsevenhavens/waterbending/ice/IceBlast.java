package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.util.ProjectileContact;


import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;

public class IceBlast extends IceAbility {
	private final DisplayMotion displayMotion = new DisplayMotion();

	private static final int PREPARATION_TICKS = BloodTuning.Constant_IceBlast_PREPARATION_TICKS;
	private static final double SHARD_RADIUS = BloodTuning.Constant_IceBlast_SHARD_RADIUS;
	private boolean prepared;
	private int preparedSlot;
	private WaterSourceVolume.Selection selection;
	private boolean launching;
	private boolean committed;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
	private boolean settingUp;
	private boolean progressing;
	private boolean lifting;
	private byte data;
	private long time;
	private final long[] flightClock = new long[1];
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	private long interval;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double collisionRadius;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location liftAim;
	private Location destination;
	private boolean allowSnow;
	public TempBlock source;
	private BlockDisplay display;
	private double traveled;

	public IceBlast(final Player player) {
		super(player);

		this.data = 0;
		this.interval = getConfig().getLong("Abilities.Water.IceBlast.Interval");
		this.collisionRadius = getConfig().getDouble("Abilities.Water.IceBlast.CollisionRadius");
		this.deflectRange = getConfig().getDouble("Abilities.Water.IceBlast.DeflectRange");
		this.range = getConfig().getDouble("Abilities.Water.IceBlast.Range");
		this.damage = getConfig().getInt("Abilities.Water.IceBlast.Damage");
		this.cooldown = getConfig().getInt("Abilities.Water.IceBlast.Cooldown");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceBlast.SlowCooldown");
		this.allowSnow = getConfig().getBoolean("Abilities.Water.IceBlast.AllowSnow");

		var gate2793 = BloodGate.IceBlast_IceBlast_gate1.observe(bPlayer == null);
		if (gate2793.probe == 2) gate2793 = gate2793.observe(this.bPlayer.canBend(this));
		if (gate2793.probe == 3) gate2793 = gate2793.observe(this.bPlayer.canIcebend());
		if (gate2793.accept()) {
			return;
		}

		block(player);
		// IceBlast stays with its caster even in flight. Another sneak cannot replace the selection or start a second shot.
		var liveBranch721 = BloodGate.IceBlast_open_branch1.observe(hasAbility(player, IceBlast.class));
		if (liveBranch721.probe == 2) liveBranch721 = liveBranch721.observe(STARTING.contains(player.getUniqueId()));
		if (liveBranch721.accept()) return;
		double reach = getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", BloodTuning.Read_Water_IceBlast_SelectRange);
		final Block sourceBlock = WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(player, reach,
				ClickType.SHIFT_DOWN, false, true, false, this.allowSnow, false), reach, 2,
				cell -> isIcebendable(cell) || allowSnow && isSnow(cell));

		if (sourceBlock == null) {
			WaterSourceVolume.shortDraw(this, null);
			return;
		} else {
			var liveBranch722 = BloodGate.IceBlast_open_branch2.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
			if (liveBranch722.probe == 2) liveBranch722 = liveBranch722.observe(WaterSourceVolume.isIceMaterial(sourceBlock.getType()));
			if (liveBranch722.probe == 3) liveBranch722 = liveBranch722.observe(WaterSourceVolume.canSelect(this, sourceBlock, 2));
			if (liveBranch722.accept()) {
			return;
		} else {
			this.prepare(sourceBlock);
		}
		}
	}

	private void prepare(final Block block) {
		this.sourceBlock = block;
		this.selection = WaterSourceVolume.Selection.capture(block);
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.location = block.getLocation().add(.5, .5, .5);
		this.prepared = true;

		var gate2794 = BloodGate.IceBlast_prepare_gate1.observe(getAbilities(this.player, IceBlast.class).isEmpty());
		if (gate2794.probe == 2) gate2794 = gate2794.observe(STARTING.add(player.getUniqueId()));
		if (gate2794.accept()) {
			try {
				this.start(false);
				var gate2795 = BloodGate.IceBlast_prepare_gate2.observe(isStarted());
				if (gate2795.probe == 2) gate2795 = gate2795.observe(isRemoved());
				if (gate2795.probe == 3) gate2795 = gate2795.observe(prepared);
				if (gate2795.accept()) {
					if (readySource()) playFocusWaterEffect(player, selection);
					else remove();
				}
			} finally {
				STARTING.remove(player.getUniqueId());
			}
		}
	}

	private void showIce() {
		var decision1334 = BloodGate.IceBlast_showIce_decision1.observe(isRemoved());
		if (decision1334.probe == 2) decision1334 = decision1334.observe(getConfig().getBoolean("Abilities.Water.IceBlast.BlockDisplays", BloodTuning.Read_Water_IceBlast_BlockDisplays));
		if (decision1334.accept()) return;
		final BlockDisplay preview = DisplaySpawn.block(location.clone().subtract(SHARD_RADIUS, SHARD_RADIUS, SHARD_RADIUS), entity -> {
			entity.setPersistent(false);
			entity.setBlock(Material.BLUE_ICE.createBlockData());
			entity.setTeleportDuration(DisplayMotion.TICKS);
			var transform = entity.getTransformation();
			transform.getScale().set((float) (2 * SHARD_RADIUS));
			entity.setTransformation(transform);
		});
		// An entity spawn listener can end this cast before spawn returns.
		var liveBranch723 = BloodGate.IceBlast_showIce_branch1.observe(isRemoved());
		if (liveBranch723.probe == 2) liveBranch723 = liveBranch723.observe(preview.isValid());
		if (liveBranch723.accept()) preview.remove();
		else display = preview;
	}

	private void moveIce() {
		final BlockDisplay shard = display;
		var gate2796 = BloodGate.IceBlast_moveIce_gate1.observe(shard != null);
		if (gate2796.probe == 2) gate2796 = gate2796.observe(shard.isValid());
		if (gate2796.probe == 3) gate2796 = gate2796.observe(displayMotion.due());
		if (gate2796.probe == 4) gate2796 = gate2796.observe(displayMotion.position(0, shard, location));
		if (gate2796.probe == 5) gate2796 = gate2796.observe(shard.teleport(location.clone().subtract(SHARD_RADIUS, SHARD_RADIUS, SHARD_RADIUS)));
		if (gate2796.accept()) {
			display = null;
			shard.remove();
		}
	}

	private static void block(final Player player) {
		for (final IceBlast iceBlast : getAbilities(IceBlast.class)) {
			if (!iceBlast.location.getWorld().equals(player.getWorld())) {
				continue;
			} else if (!iceBlast.isCollidable()) {
				continue;
			} else if (iceBlast.getPlayer().equals(player)) {
				continue;
			} else {
				var liveBranch724 = BloodGate.IceBlast_block_branch1.observe(isLoaded(iceBlast.location));
				if (liveBranch724.probe == 2) liveBranch724 = liveBranch724.observe(GeneralMethods.isRegionProtectedFromBuild(iceBlast, iceBlast.location));
				if (liveBranch724.probe == 3) liveBranch724 = liveBranch724.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, iceBlast.location, iceBlast));
				if (liveBranch724.probe == 4) liveBranch724 = liveBranch724.observe(player.getWorld().getPVP());
				if (liveBranch724.probe == 5) liveBranch724 = liveBranch724.observe(BendingBoardManager.isTeammate(player, iceBlast.player));
				if (liveBranch724.accept()) {
				continue;
			}
			}

			final Location location = GeneralMethods.getBendingEye(player);
			final Vector vector = location.getDirection();
			final Location mloc = iceBlast.location;

			double[] ray = new double[4];
			var liveBranch725 = BloodGate.IceBlast_block_branch2.observe(BloodRules.hail_block(mloc.getX(), mloc.getY(), mloc.getZ(), location.getX(), location.getY(),
					location.getZ(), vector.getX(), vector.getY(), vector.getZ(), iceBlast.range, iceBlast.deflectRange, ray));
			if (liveBranch725.probe == 2) liveBranch725 = liveBranch725.observe(location.getWorld().rayTraceBlocks(location, new Vector(ray[0], ray[1], ray[2]), ray[3],
							org.bukkit.FluidCollisionMode.NEVER, true) == null);
			if (liveBranch725.accept()) iceBlast.remove();
		}
	}

	public static void activate(final Player player) {
		final IceBlast ice = getAbility(player, IceBlast.class);
		var gate2797 = BloodGate.IceBlast_activate_gate1.observe(ice == null);
		if (gate2797.probe == 2) gate2797 = gate2797.observe(ice.isRemoved());
		if (gate2797.probe == 3) gate2797 = gate2797.observe(ice.player.getWorld() != ice.location.getWorld());
		if (gate2797.probe == 4) gate2797 = gate2797.observe(ice.bPlayer.canBendIgnoreCooldowns(ice));
		if (gate2797.accept()) return;
		int[] choices = new int[2];
		int mode = BloodRules.frostpath_input(ice.prepared, ice.progressing, ice.lifting, ice.preparedSlot, choices);
		if (mode == BloodRules.FROSTPATH_OP_CHECK) mode = choices[ice.bPlayer.isOnCooldown("IceBlast") ? 1 : 0];
		if (mode == BloodRules.FROSTPATH_OP_LAUNCH) ice.throwIce();
		else {
			var liveBranch726 = BloodGate.IceBlast_activate_branch1.observe(mode == BloodRules.FROSTPATH_OP_TURN);
			if (liveBranch726.probe == 2) liveBranch726 = liveBranch726.observe(mode == BloodRules.FROSTPATH_OP_LIFT_TURN);
			if (liveBranch726.accept()) {
			final Location steerFrom = mode == BloodRules.FROSTPATH_OP_LIFT_TURN ? ice.firstDestination : ice.location;
			final Location aim = ice.aimLocation();
			var gate2798 = BloodGate.IceBlast_activate_gate2.observe(aim == null);
			if (gate2798.probe == 2) gate2798 = gate2798.observe(steerFrom == null);
			if (gate2798.probe == 3) gate2798 = gate2798.observe(ice.isRemoved());
			if (gate2798.probe == 4) gate2798 = gate2798.observe(steerFrom.getWorld() != aim.getWorld());
			if (gate2798.accept()) return;
			double[] course = new double[3];
			int action = BloodRules.sleet_steer(aim.getX() - steerFrom.getX(), aim.getY() - steerFrom.getY(),
					aim.getZ() - steerFrom.getZ(), ice.range, ice.lifting, course);
			if (action == 0) return;
			if (action == 2) ice.liftAim = aim;
			ice.destination = steerFrom.clone().add(course[0], course[1], course[2]);
			ice.settingUp = false;
		}
		}
	}

	private Location aimLocation() {
		return BlockSource.projectileAim(player, range, .9, this::hostile);
	}

	@Override
	public void remove() {
		int[] plan = new int[8];
		int end = BloodRules.spearcast_retire(isRemoved(), committed, plan);
		if (end == 0) return;
		prepared = plan[0] != 0;
		progressing = plan[1] != 0;
		lifting = plan[2] != 0;
		// Hold the single-shot slot through cleanup and the cancellable cooldown event.
		final boolean guard = plan[3] != 0 && STARTING.add(player.getUniqueId());
		try {
			for (int i = 4; i < end; i++) {
				switch (plan[i]) {
					case BloodRules.SPEARCAST_OP_DISPOSE -> super.remove();
					case BloodRules.SPEARCAST_OP_DISPLAY -> {
						if (display != null) { display.remove(); display = null; }
					}
					case BloodRules.SPEARCAST_OP_SOURCE -> {
						if (source != null) { WaterSourceVolume.releaseLayer(source); source = null; }
					}
					case BloodRules.SPEARCAST_OP_COOLDOWN -> bPlayer.addCooldown(this);
				}
			}
		} finally {
			if (guard) STARTING.remove(player.getUniqueId());
		}
	}

	private boolean hostile(LivingEntity target) {
		var gate2799 = BloodGate.IceBlast_hostile_gate1.observe(isRemoved());
		if (gate2799.probe == 2) gate2799 = gate2799.observe(target == player);
		if (gate2799.probe == 3) gate2799 = gate2799.observe(target.isValid());
		if (gate2799.probe == 4) gate2799 = gate2799.observe(target.isDead());
		if (gate2799.probe == 5) gate2799 = gate2799.observe(target.isInvulnerable());
		if (gate2799.probe == 6) gate2799 = gate2799.observe(target.getWorld() != location.getWorld());
		if (gate2799.probe == 7) gate2799 = gate2799.observe(target instanceof org.bukkit.entity.ArmorStand);
		if (gate2799.probe == 8) gate2799 = gate2799.observe(target.hasMetadata("BendingImmunity"));
		if (gate2799.probe == 9) gate2799 = gate2799.observe(BendingBoardManager.isTeammate(player, target));
		if (gate2799.probe == 10) gate2799 = gate2799.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
		if (gate2799.accept()) return false;
		return !(target instanceof Player other) || other.isOnline() && other.getWorld().getPVP() && player.canSee(other)
				&& other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
	}

	private boolean affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return false;
		if (!hostile(entity)) return true;
		boolean human = entity instanceof Player;
		BendingPlayer victim = human ? BendingPlayer.getBendingPlayer((Player) entity) : null;
		boolean eligible = victim != null && victim.canBeSlowed();
		int[] slow = new int[2];
		int action = BloodRules.sleet_slow(true, human, eligible, 0, 0, slow);
		if (action != 0) {
			new TempPotionEffect(entity, new PotionEffect(PotionEffectType.SLOWNESS, slow[0], slow[1]));
			if (action == 2) victim.slow(this.slowCooldown);
		}
		AirAbility.breakBreathbendingHold(entity);

        location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 8, .25, .25, .25, 0);
        location.getWorld().spawnParticle(Particle.BLOCK, location, 8, .25, .25, .25, 0,
                Material.BLUE_ICE.createBlockData());
		return true;
    }
	public static void slotChanged(Player player, int slot) {
		IceBlast cast = getAbility(player, IceBlast.class);
		var effectGate531 = BloodGate.IceBlast_slotChanged_effect1.observe(cast != null);
		if (effectGate531.probe == 2) effectGate531 = effectGate531.observe(BloodRules.waterfall_control(1, cast.prepared, cast.progressing, cast.lifting, slot, cast.preparedSlot) < 0);
		if (effectGate531.accept()) cast.remove();
	}

	public static void bindingChanged(Player player, int slot) {
		IceBlast cast = getAbility(player, IceBlast.class);
		var effectGate532 = BloodGate.IceBlast_bindingChanged_effect1.observe(cast != null);
		if (effectGate532.probe == 2) effectGate532 = effectGate532.observe(BloodRules.waterfall_control(2, cast.prepared, cast.progressing, cast.lifting, slot, cast.preparedSlot) < 0);
		if (effectGate532.accept()) cast.remove();
	}

	private boolean readySource() {
		var policy = BloodGate.IceBlast_readySource;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> getRunningTicks() <= PREPARATION_TICKS;
		        case 3 -> bPlayer.canIcebend();
		        case 4 -> sourceBlock != null;
		        case 5 -> sourceBlock.getWorld() == player.getWorld();
		        case 6 -> player.getInventory().getHeldItemSlot() == preparedSlot;
		        case 7 -> getName().equalsIgnoreCase(bPlayer.getBoundAbilityName());
		        case 8 -> isLoaded(sourceBlock.getLocation());
		        case 9 -> selection != null;
		        case 10 -> selection.matches(sourceBlock);
		        case 11 -> isSource(player, sourceBlock);
		        case 12 -> isIce(sourceBlock);
		        case 13 -> allowSnow;
		        case 14 -> isSnow(sourceBlock);
		        case 15 -> GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void throwIce() {
		var gate2800 = BloodGate.IceBlast_throwIce_gate1.observe(prepared);
		if (gate2800.probe == 2) gate2800 = gate2800.observe(launching);
		if (gate2800.probe == 3) gate2800 = gate2800.observe(isRemoved());
		if (gate2800.accept()) return;
		launching = true;
		try {
			launchPrepared();
		} finally {
			launching = false;
		}
	}

	private void launchPrepared() {
		var gate2801 = BloodGate.IceBlast_launchPrepared_gate1.observe(readySource());
		if (gate2801.probe == 2) gate2801 = gate2801.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2801.accept()) {
			remove();
			return;
		}

		this.destination = aimLocation();
		if (!readySource()) {
			remove();
			return;
		}
		if (this.destination == null || this.destination.getWorld() != this.sourceBlock.getWorld()) return;

		final Location sourceCenter = this.sourceBlock.getLocation().add(.5, .5, .5);
		double[] flight = new double[3];
		int route = BloodRules.frostpath_launch(sourceCenter.getY(),
				destination.getX() - sourceCenter.getX(), destination.getY(), destination.getZ() - sourceCenter.getZ(),
				getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", BloodTuning.Read_Water_IceBlast_SelectRange), flight);
		this.firstDestination = sourceCenter.clone().add(0, flight[0], 0);
		boolean paid = false;
		launch:
		for (; route != 0; route >>>= 4) {
			switch (route & 15) {
				case BloodRules.FROSTPATH_OP_CLEAR -> {
					if (!canLiftThrough(sourceCenter.clone().add(0, flight[1], 0), firstDestination)) break launch;
				}
				case BloodRules.FROSTPATH_OP_DRAW -> paid = WaterSourceVolume.draw(this, sourceBlock, (int) flight[2],
						() -> !isRemoved() && prepared && com.projectsevenhavens.ability.util.Stamina.spend(this, false));
			}
		}
		int[] flightState = new int[6];
		if (BloodRules.sleet_launch(false, false, paid, paid && isRemoved(), flightState) < 0) { remove(); return; }
		this.committed = flightState[4] != 0;
		this.liftAim = this.destination;
		BloodRules.hail_course(destination.getX() - firstDestination.getX(), destination.getY() - firstDestination.getY(),
				destination.getZ() - firstDestination.getZ(), range, false, false, flight);
		destination = firstDestination.clone().add(flight[0], flight[1], flight[2]);
		this.progressing = flightState[1] != 0;
		this.lifting = flightState[2] != 0;
		this.settingUp = flightState[3] != 0;
		this.prepared = flightState[0] != 0;
		this.location = sourceCenter;
		showIce();
	}

	private static boolean isLoaded(final Location at) {
		final var world = at.getWorld();
		return world != null && Double.isFinite(at.getY()) && at.getBlockY() >= world.getMinHeight()
				&& at.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean canLiftThrough(final Location from, final Location to) {
		if (to == null || !isLoaded(from) || !isLoaded(to) || from.getWorld() != to.getWorld()) return false;
		double[] samples = new double[Math.clamp((long) to.getBlockY() - from.getBlockY() + 2, BloodTuning.Rule_IceBlast_Bounds_Column_Min, BloodTuning.Rule_IceBlast_Bounds_Column_Max)];
		int count = BloodRules.winter_column(from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ(),
				from.getY(), to.getY(), from.getBlockY(), to.getBlockY(), samples);
		if (count < 0) return false;
		final Location cell = from.clone();
		for (int i = 1; i <= count; i++) {
			cell.setY(samples[i]);
			var gate2802 = BloodGate.IceBlast_canLiftThrough_gate1.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell));
			if (gate2802.probe == 2) gate2802 = gate2802.observe(cell.getBlock().isPassable());
			if (gate2802.accept()) return false;
		}
		final double height = samples[0];
		var decision1335 = BloodGate.IceBlast_canLiftThrough_decision1.observe(height == 0);
		if (decision1335.probe == 2) decision1335 = decision1335.observe(from.getWorld().rayTraceBlocks(from, new Vector(0, 1, 0), height, org.bukkit.FluidCollisionMode.NEVER, true) == null);
		return decision1335.accept();
	}

	private void progressLift() {
		if (this.firstDestination == null) { remove(); return; }
		double[] delta = new double[3];
		int stage = BloodRules.hail_lift(false, location.getY(), firstDestination.getY(),
				liftAim.getX() - location.getX(), liftAim.getY(), liftAim.getZ() - location.getZ(), range, delta);
		if (stage < 0) { remove(); return; }
		if (stage == 2) {
			destination = location.clone().add(delta[0], delta[1], delta[2]);
			this.lifting = false;
			location.getWorld().playSound(location, Sound.BLOCK_GLASS_BREAK, .55f, 1.4f);
			return;
		}
		final Location next = this.location.clone().add(0, delta[0], 0);
		// The still-intact reusable source is the only solid cell the first upward step may leave.
		final Location from = selection.matchesIce(location.getBlock()) ? location.clone().add(0, .55, 0) : location;
		var gate2803 = BloodGate.IceBlast_progressLift_gate1.observe(canLiftThrough(from, next));
		if (gate2803.probe == 2) gate2803 = gate2803.observe(isRemoved());
		if (gate2803.accept()) { remove(); return; }
		this.location = next;
		moveIce();
		var liveBranch727 = BloodGate.IceBlast_progressLift_branch1.observe(display == null);
		if (liveBranch727.probe == 2) liveBranch727 = liveBranch727.observe(isRemoved());
		if (liveBranch727.accept()) next.getWorld().spawnParticle(Particle.SNOWFLAKE, next, 4, .1, .1, .1, 0);
	}

	@Override
	public void progress() {
		var gate2804 = BloodGate.IceBlast_progress_gate1.observe(isRemoved());
		if (gate2804.probe == 2) gate2804 = gate2804.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2804.probe == 3) gate2804 = gate2804.observe(player.getWorld().equals(location.getWorld()));
		if (gate2804.probe == 4) gate2804 = gate2804.observe(isLoaded(location));
		if (gate2804.accept()) {
			this.remove();
			return;
		}

		int phase = BloodRules.waterfall_clock(prepared, !prepared || readySource(), getRunningTicks(), lifting,
				progressing, getCurrentTick(), time, interval, flightClock);
		if (phase < 0) { remove(); return; }
		if (phase == 0) return;
		if (phase == 1) { playFocusWaterEffect(player, selection); return; }
		if (phase == 2) { progressLift(); return; }
		this.time = flightClock[0];
		if (phase == 4) {
			double[] plan = new double[14 + 3 * 20];
			double speed = getConfig().getDouble("Abilities.Water.IceBlast.Speed", BloodTuning.Read_Water_IceBlast_Speed);
			double before = traveled, plannedRange = range;
			int samples = BloodRules.frostpath_flight(location.getX(), location.getY(), location.getZ(),
					destination.getX(), destination.getY(), destination.getZ(), speed, plannedRange, before, plan);
			if (samples < 0) { remove(); return; }
			Vector direction = new Vector(plan[2], plan[3], plan[4]);
			for (int i = 0; i < samples; i++) {
				int p = 9 + 3*i;
				var effectGate533 = BloodGate.IceBlast_progress_effect1.observe(location.getX() != plan[p]);
				if (effectGate533.probe == 2) effectGate533 = effectGate533.observe(location.getY() != plan[p+1]);
				if (effectGate533.probe == 3) effectGate533 = effectGate533.observe(location.getZ() != plan[p+2]);
				if (effectGate533.accept())
					BloodRules.waterfall_samples(location.getX(), location.getY(), location.getZ(), i, samples, plan);
				Location next = location.clone();
				next.setX(plan[p+3]);
				next.setY(plan[p+4]);
				next.setZ(plan[p+5]);
				Location previous = null;
				for (int route = (int) plan[73]; route != 0; route >>>= 4) {
					switch (route & 15) {
						case BloodRules.FROSTPATH_OP_PROTECTION -> {
							var gate2805 = BloodGate.IceBlast_progress_gate2.observe(isLoaded(next));
							if (gate2805.probe == 2) gate2805 = gate2805.observe(next.getWorld().getWorldBorder().isInside(next));
							if (gate2805.probe == 3) gate2805 = gate2805.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
							if (gate2805.probe == 4) gate2805 = gate2805.observe(AirShield.blocksAttack(this, location, next));
							if (gate2805.accept()) {
								breakImpact(null); remove(); return;
							}
						}
						case BloodRules.FROSTPATH_OP_TERRAIN -> {
							var impact = location.getWorld().rayTraceBlocks(location, direction, plan[1], org.bukkit.FluidCollisionMode.NEVER, true);
							if (impact != null) {
								breakImpact(impact);
								remove(); return;
							}
						}
						case BloodRules.FROSTPATH_OP_REACT -> { if (reactAt(next, direction)) { remove(); return; } }
						case BloodRules.FROSTPATH_OP_MOVE -> { previous = location; location = next; }
						case BloodRules.FROSTPATH_OP_CONTACT -> {
							for (Entity entity : ProjectileContact.between(this, previous, next, ProjectileContact.radius(collisionRadius, SHARD_RADIUS))) {
								if (!(entity instanceof LivingEntity living) || !hostile(living)) continue;
								Vector line = living.getEyeLocation().toVector().subtract(location.toVector());
								double[] ray = new double[4];
								var decision1336 = BloodGate.IceBlast_progress_decision1.observe(BloodRules.sleet_sight(line.getX(), line.getY(), line.getZ(), ray));
								if (decision1336.probe == 2) decision1336 = decision1336.observe(location.getWorld().rayTraceBlocks(location, new Vector(ray[0], ray[1], ray[2]), ray[3], org.bukkit.FluidCollisionMode.NEVER, true) != null);
								if (decision1336.accept()) continue;
								var decision1337 = BloodGate.IceBlast_progress_decision2.observe(affect(living));
								if (decision1337.probe == 2) decision1337 = decision1337.observe(hostile(living));
								boolean pushable = decision1337.accept();
								double strength = pushable ? getConfig().getDouble("Abilities.Water.IceBlast.Push", BloodTuning.Read_Water_IceBlast_Push) : 0;
								double[] impulse = new double[3];
								int response = BloodRules.sleet_impact(false, committed, false, pushable,
										direction.getX(), direction.getY(), direction.getZ(), strength, impulse);
								if (response == 3) {
									Vector push = new Vector(impulse[0], impulse[1], impulse[2]);
									GeneralMethods.trySetVelocity(this, living, push, (victim, applied) ->
											victim == living && hostile(living) && !living.hasMetadata("BendingMovementImmunity")
													&& Double.isFinite(applied.lengthSquared()) && isLoaded(living.getLocation().add(applied))
													&& !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation().add(applied)));
								}
								remove(); return;
							}
						}
					}
				}
			}
			// Attack hooks may have advanced the cast recursively.
			if (before != traveled) BloodRules.finalchilling_distance(traveled, plan[0], plannedRange, plan);
			traveled = plan[8];
			moveIce();
			if (isRemoved()) return;
			location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 4, .1, .1, .1, 0);
			var effectGate534 = BloodGate.IceBlast_progress_effect2.observe(range != plannedRange);
			if (effectGate534.probe == 2) effectGate534 = effectGate534.observe(traveled != plan[8]);
			if (effectGate534.accept())
				BloodRules.finalchilling_distance(traveled, 0, range, plan);
			if (plan[72] != 0) remove();
		}
	}

	private void breakImpact(org.bukkit.util.RayTraceResult hit) {
		double[] effect = new double[3];
		int response = BloodRules.sleet_impact(true, committed, hit != null, false, 0, 0, 0, 0, effect);
		breakParticles((int) effect[0]);
		if (response != 2) return;
		Block face = hit.getHitBlock();
		var effectGate535 = BloodGate.IceBlast_breakImpact_effect1.observe(face != null);
		if (effectGate535.probe == 2) effectGate535 = effectGate535.observe(face.getType().isSolid());
		if (effectGate535.probe == 3) effectGate535 = effectGate535.observe(CastChecks.permitted(this, face.getLocation()));
		if (effectGate535.accept())
			ExplosionDebris.burst(this, location, Material.BLUE_ICE);
	}

	public void breakParticles(final int amount) {
		final ItemStack ice = new ItemStack(Material.ICE);
		final ItemStack snowball = new ItemStack(Material.SNOWBALL);
		for (int x = 0; x < amount; x++) {
			this.location.getWorld().spawnParticle(Particle.ITEM, this.location, 2, Math.random(), Math.random(), Math.random(), 0, ice, true);
			this.location.getWorld().spawnParticle(Particle.ITEM, this.location, 2, Math.random(), Math.random(), Math.random(), 0, snowball, true);
		}
		this.location.getWorld().playSound(this.location, Sound.BLOCK_GLASS_BREAK, 5, 1.3f);
	}

	@Override
	public String getName() {
		return "IceBlast";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceBlast.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceBlast.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		var policy = BloodGate.IceBlast_isCollidable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.progressing;
		        case 2 -> this.lifting;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPrepared() {
		return this.prepared;
	}

	public void setPrepared(final boolean prepared) {
		this.prepared = prepared;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public byte getData() {
		return this.data;
	}

	public void setData(final byte data) {
		this.data = data;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}
	
	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing && !lifting ? ElementalPart.ICE_SHOT : ElementalPart.NONE;
    }
}
