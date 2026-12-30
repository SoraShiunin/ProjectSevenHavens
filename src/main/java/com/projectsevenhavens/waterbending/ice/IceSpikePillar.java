package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;


import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

public class IceSpikePillar extends IceAbility {

	/** The list of blocks IceSpike uses */
	private final Map<Block, TempBlock> ice_blocks = new HashMap<Block, TempBlock>();

	@Attribute(Attribute.HEIGHT) @DayNightFactor
	private int height;
	private int progress;
	@Attribute("SlowPotency")
	private int slowPower;
	@Attribute("Slow" + Attribute.DURATION)
	private int slowDuration;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long time;
	private long removeTimestamp;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long interval;
	private final long[] cadence = {19, -1, 0};
	private final int[] columnState = new int[3];
	private final double[] castPlan = new double[1];
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	private Block source_block; // The block clicked on.
	private Block base_block; // The block at the bottom of the pillar.
	private Location origin;
	private Location location;
	@Attribute(Attribute.KNOCKUP)
	private double thrownForce;
	private Vector direction;
	private final Set<UUID> damaged;
	private int obstructedSteps;
	private boolean retracting;
	private boolean armed;
	private Location rippleStart;
	private long cueTick = -1;
	private Selection footing;
	protected boolean inField = false; // If it's part of a field or not.

	public IceSpikePillar(final Player player) {
		super(player);
		this.damaged = new HashSet<>();
		this.setFields();

		var decision1354 = BloodGate.IceSpikePillar_IceSpikePillar_decision1.observe(this.bPlayer == null);
		if (decision1354.probe == 2) decision1354 = decision1354.observe(BloodTuning.Quota_IceSpikePillarCasts.admit(getAbilities(IceSpikePillar.class).size()));
		if (decision1354.probe == 3) decision1354 = decision1354.observe(this.bPlayer.canBendIgnoreCooldowns(this));
		if (decision1354.probe == 4) decision1354 = decision1354.observe(this.bPlayer.isOnCooldown("IceSpikePillar"));
		if (decision1354.accept()) return;

		this.recalculateAttributes();
		final double reach = BloodRules.spear_cast(height, range, castPlan);
		if (reach <= 0) return;

		final Location eye = GeneralMethods.getBendingEye(player);
		final Vector look = eye.getDirection().normalize();
		LivingEntity closest = this.aimedVictim(eye, look, reach);
		Block base = closest == null ? null : closest.getLocation().getBlock().getRelative(BlockFace.DOWN);
		if (!this.canInstantiate(base)) {
			double loadedReach = loadedReach(eye, look, reach);
			if (loadedReach <= 0) return;
			var hit = eye.getWorld().rayTraceBlocks(eye, look, loadedReach, FluidCollisionMode.ALWAYS, false);
			base = hit == null ? null : hit.getHitBlock();
			if (!this.canInstantiate(base)) return;
		}
		this.source_block = base;
		this.origin = base.getLocation();
		this.location = this.origin.clone();
		arm(null);
		if (armed) this.bPlayer.addCooldown("IceSpikePillar", this.cooldown);
	}

	private LivingEntity aimedVictim(final Location eye, final Vector look, final double reach) {
		LivingEntity closest = null;
		double best = castPlan[0];
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, eye, reach)) {
			if (!(entity instanceof LivingEntity target) || !canAimAt(this, target)) continue;
			var body = target.getBoundingBox();
			var center = body.getCenter().toLocation(target.getWorld());
			Vector delta = center.toVector().subtract(eye.toVector());
			double[] ray = new double[5];
			var decision1355 = BloodGate.IceSpikePillar_aimedVictim_decision1.observe(BloodRules.sleet_aim(delta.getX(), delta.getY(), delta.getZ(), look.getX(), look.getY(), look.getZ(), reach, best, body.getWidthX(), ray));
			if (decision1355.probe == 2) decision1355 = decision1355.observe(loaded(center));
			if (decision1355.probe == 3) decision1355 = decision1355.observe(RegionProtection.isRegionProtected(this, center));
			if (decision1355.accept()) continue;
			double distance = ray[3];
			Vector direction = new Vector(ray[0], ray[1], ray[2]);
			var gate2847 = BloodGate.IceSpikePillar_aimedVictim_gate1.observe(loadedReach(eye, direction, distance) < distance);
			if (gate2847.probe == 2) gate2847 = gate2847.observe(eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true) != null);
			if (gate2847.accept()) continue;
			closest = target;
			best = ray[4];
		}
		return closest;
	}

	static boolean canAimAt(final IceAbility cast, final LivingEntity target) {
		final Player caster = cast.getPlayer();
		var gate2848 = BloodGate.IceSpikePillar_canAimAt_gate1.observe(target.equals(caster));
		if (gate2848.probe == 2) gate2848 = gate2848.observe(target instanceof org.bukkit.entity.ArmorStand);
		if (gate2848.probe == 3) gate2848 = gate2848.observe(target.isValid());
		if (gate2848.probe == 4) gate2848 = gate2848.observe(target.isDead());
		if (gate2848.probe == 5) gate2848 = gate2848.observe(target.getWorld() != caster.getWorld());
		if (gate2848.probe == 6) gate2848 = gate2848.observe(target.hasMetadata("BendingImmunity"));
		if (gate2848.probe == 7) gate2848 = gate2848.observe(loaded(target.getLocation()));
		if (gate2848.probe == 8) gate2848 = gate2848.observe(RegionProtection.isRegionProtected(cast, target.getLocation()));
		if (gate2848.accept()) return false;
		if (target instanceof Player other) {
			boolean pvp = caster.getWorld().getPVP();
			var decision1356 = BloodGate.IceSpikePillar_canAimAt_decision1.observe(pvp);
			if (decision1356.probe == 2) decision1356 = decision1356.observe(other.getGameMode() == GameMode.CREATIVE);
			boolean creative = decision1356.accept();
			var decision1357 = BloodGate.IceSpikePillar_canAimAt_decision2.observe(pvp);
			if (decision1357.probe == 2) decision1357 = decision1357.observe(creative);
			if (decision1357.probe == 3) decision1357 = decision1357.observe(other.getGameMode() == GameMode.SPECTATOR);
			boolean spectator = decision1357.accept();
			var decision1358 = BloodGate.IceSpikePillar_canAimAt_decision3.observe(pvp);
			if (decision1358.probe == 2) decision1358 = decision1358.observe(creative);
			if (decision1358.probe == 3) decision1358 = decision1358.observe(spectator);
			if (decision1358.probe == 4) decision1358 = decision1358.observe(Commands.invincible.contains(other.getName()));
			boolean invincible = decision1358.accept();
			if (!BloodRules.spear_target(pvp, creative, spectator, invincible)) return false;
		}
		return !BendingBoardManager.isTeammate(caster, target);
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static double loadedReach(final Location from, final Vector direction, final double reach) {
		if (!loaded(from)) return 0;
		double last = 0;
		if (!(reach > 0)) return 0;
		double[] samples = new double[4 * (int) Math.ceil(reach * 4)];
		int end = BloodRules.winter_ray(direction.getX(), direction.getY(), direction.getZ(), reach, samples);
		for (int p = 0; p < end; p += 4) {
			if (!loaded(from.clone().add(samples[p], samples[p + 1], samples[p + 2]))) break;
			last = samples[p + 3];
		}
		return last;
	}


	public IceSpikePillar(final Player player, final Location origin, final int damage, final double throwing, final long aoecooldown) {
		this(player, origin, damage, throwing, aoecooldown, null);
	}

	IceSpikePillar(IceSpikePillarField field, Location origin, double damage, double throwing, long cooldown) {
		this(field.getPlayer(), origin, damage, throwing, cooldown, field);
	}

	private IceSpikePillar(Player player, Location origin, double damage, double throwing, long aoecooldown, IceSpikePillarField field) {
		super(player);
		this.damaged = field == null ? new HashSet<>() : field.damaged;
		var decision1359 = BloodGate.IceSpikePillar_IceSpikePillar_decision2.observe(bPlayer == null);
		if (decision1359.probe == 2) decision1359 = decision1359.observe(origin == null);
		if (decision1359.probe == 3) decision1359 = decision1359.observe(loaded(origin));
		if (decision1359.probe == 4) decision1359 = decision1359.observe(BloodTuning.Quota_IceSpikePillarCasts.admit(getAbilities(IceSpikePillar.class).size()));
		if (decision1359.accept()) return;
		this.inField = field != null;
		this.setFields();

		this.cooldown = aoecooldown;
		this.player = player;
		this.origin = origin;
		this.damage = damage;
		this.thrownForce = throwing;
		this.location = origin.clone();
		this.source_block = this.location.getBlock();

		if (!this.canInstantiate(this.source_block)) return;
		arm(field);
	}

	private void arm(IceSpikePillarField field) {
		Selection selected = Selection.capture(source_block);
		start(false);
		var gate2849 = BloodGate.IceSpikePillar_arm_gate1.observe(isStarted());
		if (gate2849.probe == 2) gate2849 = gate2849.observe(isRemoved());
		if (gate2849.accept()) return;
		// A cancellable start can change the column or replace even an identical-looking layer.
		var liveBranch733 = BloodGate.IceSpikePillar_arm_branch1.observe(BloodTuning.Quota_IceSpikePillarCasts.retain(getAbilities(IceSpikePillar.class).size()));
		if (liveBranch733.probe == 2) liveBranch733 = liveBranch733.observe(canInstantiate(source_block));
		if (liveBranch733.probe == 3) liveBranch733 = liveBranch733.observe(selected.matches(source_block));
		if (liveBranch733.probe == 4) liveBranch733 = liveBranch733.observe(isRemoved());
		if (liveBranch733.accept()) {
			remove();
			return;
		}
		boolean paid = WaterSourceVolume.draw(this, source_block, 1, () -> field == null
				? !isRemoved() && selected.matches(source_block) && Stamina.spend(this, false)
				: field.commitPillar(this, selected));
		var gate2850 = BloodGate.IceSpikePillar_arm_gate2.observe(paid);
		if (gate2850.probe == 2) gate2850 = gate2850.observe(isRemoved());
		if (gate2850.probe == 3) gate2850 = gate2850.observe(selected.source().equals(source_block));
		if (gate2850.probe == 4) gate2850 = gate2850.observe(TempBlock.loaded(source_block));
		if (gate2850.accept()) {
			remove();
			return;
		}
		// A spent layer exposes its old terrain. The ripple may rise only over that exact footing.
		footing = Selection.capture(source_block);
		if (field == null) ChatUtil.castStarted(this);
		rippleStart = field == null ? player.getLocation() : field.getLocation();
		castPlan[0] = rippleStart.getY();
		this.time = BloodRules.spear_arm(getCurrentTick(), this.interval, castPlan);
		rippleStart.setY(castPlan[0]);
		this.armed = true;
	}

	private void setFields() {
		this.direction = new Vector(0, 1, 0);
		this.speed = getConfig().getDouble("Abilities.Water.IceSpike.Speed");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceSpike.SlowCooldown");
		this.slowPower = getConfig().getInt("Abilities.Water.IceSpike.SlowPower",
				getConfig().getInt("Abilities.Water.IceSpike.SlowPotency"));
		this.slowDuration = getConfig().getInt("Abilities.Water.IceSpike.SlowDuration");
		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Damage");
		this.range = getConfig().getDouble("Abilities.Water.IceSpike.Range");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Cooldown");
		this.height = getConfig().getInt("Abilities.Water.IceSpike.Height");
		this.thrownForce = getConfig().getDouble("Abilities.Water.IceSpike.Push");

		this.interval = BloodRules.sleet_interval(this.speed);
	}

	/**
	 * Reverts the block if it's part of IceSpike
	 *
	 * @param block The Block
	 * @return If the block was removed or not
	 */
	public static boolean revertBlock(final Block block) {
		for (final IceSpikePillar iceSpike : getAbilities(IceSpikePillar.class)) {
			if (iceSpike.ice_blocks.containsKey(block)) {
				WaterSourceVolume.releaseLayer(iceSpike.ice_blocks.remove(block));
				return true;
			}
		}
		return false;
	}

	private boolean canInstantiate(final Block base) {
		var policy = BloodGate.IceSpikePillar_canInstantiate;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> base != null;
		        case 2 -> loaded(base.getLocation());
		        case 3 -> this.isIcebendable(base.getType());
		        case 4 -> base.getType() != Material.POWDER_SNOW_CAULDRON;
		        case 5 -> WaterAbility.isSource(player, base);
		        case 6 -> clearColumn(base);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean clearColumn(final Block base) {
		var gate2851 = BloodGate.IceSpikePillar_clearColumn_gate1.observe(base == null);
		if (gate2851.probe == 2) gate2851 = gate2851.observe(this.height <= 0);
		if (gate2851.probe == 3) gate2851 = gate2851.observe(base.getWorld() != this.player.getWorld());
		if (gate2851.probe == 4) gate2851 = gate2851.observe(loaded(base.getLocation()));
		if (gate2851.probe == 5) gate2851 = gate2851.observe(RegionProtection.isRegionProtected(this, base.getLocation()));
		if (gate2851.probe == 6) gate2851 = gate2851.observe(base.getState() instanceof TileState);
		if (gate2851.accept()) return false;

		final Location eye = this.player.getEyeLocation();
		if (!BloodRules.spear_column(base.getX(), base.getZ(), eye.getBlockX(), eye.getBlockZ())) return false;
		for (int i = 1; i <= this.height; i++) {
			if (!this.canPlacePillarCell(base.getRelative(BlockFace.UP, i))) return false;
		}
		return true;
	}

	private boolean canPlacePillarCell(final Block cell) {
		final Location at = cell.getLocation();
		var decision1360 = BloodGate.IceSpikePillar_canPlacePillarCell_decision1.observe(cell.getWorld() == this.player.getWorld());
		if (decision1360.probe == 2) decision1360 = decision1360.observe(loaded(at));
		if (decision1360.probe == 3) decision1360 = decision1360.observe(RegionProtection.isRegionProtected(this, at));
		if (decision1360.probe == 4) decision1360 = decision1360.observe(cell.getType().isAir());
		if (decision1360.probe == 5) decision1360 = decision1360.observe(TempBlock.isTempBlock(cell));
		return decision1360.accept();
	}


	@Override
	public boolean consumesSustainedStamina() { return BloodGate.IceSpikePillar_consumesSustainedStamina.observe(inField).accept(); }

	@Override
	public void progress() {
		var gate2852 = BloodGate.IceSpikePillar_progress_gate1.observe(armed);
		if (gate2852.probe == 2) gate2852 = gate2852.observe(isRemoved());
		if (gate2852.accept()) return;
		var gate2853 = BloodGate.IceSpikePillar_progress_gate2.observe(origin == null);
		if (gate2853.probe == 2) gate2853 = gate2853.observe(player.getWorld() != origin.getWorld());
		if (gate2853.probe == 3) gate2853 = gate2853.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2853.accept()) {
			remove();
			return;
		}
		if (rippleStart != null) {
			Location base = origin.clone();
			double[] delta = new double[15];
			int phase = BloodRules.spear_ripple(getRunningTicks(), getCurrentTick(), inField, cueTick,
					base.getWorld() == rippleStart.getWorld(), rippleStart.getX(), rippleStart.getY(), rippleStart.getZ(),
					base.getX(), base.getY(), base.getZ(), delta);
			if (phase == 0) return;
			if (phase < 0) { remove(); return; }
			base.setX(delta[4]);
			base.setY(delta[5]);
			base.setZ(delta[6]);
			Location front = delta[3] != 0 ? base.clone() : rippleStart.clone();
			if (delta[3] == 0) {
				front.setX(delta[0]);
				front.setY(delta[1]);
				front.setZ(delta[2]);
			}
			var gate2854 = BloodGate.IceSpikePillar_progress_gate3.observe(loaded(front));
			if (gate2854.probe == 2) gate2854 = gate2854.observe(RegionProtection.isRegionProtected(this, front));
			if (gate2854.probe == 3) gate2854 = gate2854.observe(isRemoved());
			if (gate2854.accept()) { remove(); return; }
			front.getWorld().spawnParticle(Particle.SNOWFLAKE, front, (int) delta[7], delta[8], delta[9], delta[8], delta[10]);
			if (phase == 1) return;
			var gate2855 = BloodGate.IceSpikePillar_progress_gate4.observe(bPlayer.canIcebend());
			if (gate2855.probe == 2) gate2855 = gate2855.observe(clearColumn(source_block));
			if (gate2855.probe == 3) gate2855 = gate2855.observe(footing.matches(source_block));
			if (gate2855.accept()) { remove(); return; }
			// Warn on this exact cell, then revalidate its footing and headroom on the next tick.
			if (phase == 2) {
				cueTick = getCurrentTick();
				base.getWorld().spawnParticle(Particle.SNOWFLAKE, base, (int) delta[11], delta[12], delta[13], delta[12], delta[14]);
				return;
			}
			if (phase == 3) return;
			rippleStart = null;
			footing = null;
		}
		int step = BloodRules.sleet_column(getCurrentTick(), interval, removeTimestamp, duration, progress,
				height, retracting, cadence);
		if (step < 0) return;
		long now = cadence[2];
		time = now;
		switch (step) {
			case 1 -> {
				risePillar();
				removeTimestamp = now;
			}
			case 2 -> retracting = true;
			case 3 -> { if (!sinkPillar()) remove(); }
		}
	}

	/**
	 * Makes the pillar rise by 1 block.
	 *
	 * @return If the block was placed successfully.
	 */
	private boolean risePillar() {
		final Block affectedBlock = this.location.clone().add(this.direction).getBlock();

		if (BloodRules.spear_rise(0, this.canPlacePillarCell(affectedBlock), inField,
				obstructedSteps, progress, height, columnState) < 0) {
			retracting = true;
			return false;
		}

		Location base = affectedBlock.getLocation();
		if (reactAt(base.clone().add(.5, .5, .5))) return false;
		for (Entity en : ProjectileContact.inBlock(this, affectedBlock, .5)) {
			if (isRemoved()) return false;
			if (en instanceof LivingEntity living) {
				var liveBranch734 = BloodGate.IceSpikePillar_risePillar_branch1.observe(damaged.contains(living.getUniqueId()));
				if (liveBranch734.probe == 2) liveBranch734 = liveBranch734.observe(canAimAt(this, living));
				if (liveBranch734.accept()) affect(living);
			}
		}

        Location center = affectedBlock.getLocation().add(.5, .5, .5);
        boolean crowded = !center.getWorld().getNearbyEntities(center, .5, .5, .5,
                entity -> entity instanceof LivingEntity).isEmpty();
        int action = BloodRules.spear_rise(1, crowded, inField, obstructedSteps, progress, height, columnState);
        obstructedSteps = columnState[0];
        if (action < 0) retracting = true;
        if (action <= 0) return false;
        var gate2856 = BloodGate.IceSpikePillar_risePillar_gate1.observe(isRemoved());
        if (gate2856.probe == 2) gate2856 = gate2856.observe(this.canPlacePillarCell(affectedBlock));
        if (gate2856.accept()) return false;
        final TempBlock b = new TempBlock(affectedBlock, Material.ICE.createBlockData(), this).setCanSuffocate(false)
            .surface(ElementalPart.ICE, null);
		int sound = BloodRules.spear_rise(2, !isRemoved() && b.isExposed(), inField,
				obstructedSteps, progress, height, columnState);
		if (sound < 0) {
			WaterSourceVolume.releaseLayer(b);
			retracting = true;
			return false;
		}
		this.progress = columnState[1];
		this.location.add(this.direction);
		this.ice_blocks.put(affectedBlock, b);

		var gate2857 = BloodGate.IceSpikePillar_risePillar_gate2.observe(sound == 1);
		if (gate2857.probe == 2) gate2857 = gate2857.observe(new Random().nextInt(columnState[2]) == 0);
		if (gate2857.accept()) {
			playIcebendingSound(this.source_block.getLocation());
		}

		return true;
	}

	private void affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return;
		this.damaged.add(entity.getUniqueId());
		var gate2858 = BloodGate.IceSpikePillar_affect_gate1.observe(isRemoved());
		if (gate2858.probe == 2) gate2858 = gate2858.observe(canAimAt(this, entity));
		if (gate2858.accept()) return;
		GeneralMethods.setVelocity(this, entity, new Vector(0, this.thrownForce, 0));
		var gate2859 = BloodGate.IceSpikePillar_affect_gate2.observe(isRemoved());
		if (gate2859.probe == 2) gate2859 = gate2859.observe(canAimAt(this, entity));
		if (gate2859.accept()) return;

		boolean human = entity instanceof Player;
		BendingPlayer victim = human ? BendingPlayer.getBendingPlayer((Player) entity) : null;
		boolean eligible = victim != null && victim.canBeSlowed();
		int[] slow = new int[2];
		int action = BloodRules.sleet_slow(false, human, eligible, this.slowDuration, this.slowPower, slow);
		if (action != 0) {
			new TempPotionEffect(entity, new PotionEffect(PotionEffectType.SLOWNESS, slow[0], slow[1]));
			if (action == 2) victim.slow(this.slowCooldown);
		}
		AirAbility.breakBreathbendingHold(entity);
	}

	/**
	 * The reverse of risePillar(). Makes the pillar sink
	 *
	 * @return If the move should continue progressing.
	 */
    public boolean sinkPillar() {
        if (BloodRules.spear_rise(3, false, inField, obstructedSteps, progress, height, columnState) == 0) return false;
        TempBlock layer = ice_blocks.remove(location.getBlock());
        WaterSourceVolume.releaseLayer(layer);
        location.subtract(direction);
        boolean more = BloodRules.spear_rise(4, false, inField, obstructedSteps, progress, height, columnState) != 0;
        progress = columnState[1];
        return more;
    }
	@Override
	public void remove() {
		if (isRemoved()) return;
		armed = false;
		super.remove();
		for (TempBlock layer : new ArrayList<>(ice_blocks.values())) WaterSourceVolume.releaseLayer(layer);
		ice_blocks.clear();
	}

	@Override
	public String getName() {
		return "IceSpike";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikePillar.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikePillar.isHarmlessAbility;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public int getProgress() {
		return this.progress;
	}

	public void setProgress(final int progress) {
		this.progress = progress;
	}

	public int getSlowPower() {
		return this.slowPower;
	}

	public void setSlowPower(final int slowPower) {
		this.slowPower = slowPower;
	}

	public int getSlowDuration() {
		return this.slowDuration;
	}

	public void setSlowDuration(final int slowDuration) {
		this.slowDuration = slowDuration;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getRemoveTimestamp() {
		return this.removeTimestamp;
	}

	public void setRemoveTimestamp(final long removeTimestamp) {
		this.removeTimestamp = removeTimestamp;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Block getBlock() {
		return this.source_block;
	}

	public void setBlock(final Block block) {
		this.source_block = block;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public double getThrownForce() {
		return this.thrownForce;
	}

	public void setThrownForce(final double thrownForce) {
		this.thrownForce = thrownForce;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Map<Block, TempBlock> getIceBlocks() {
		return this.ice_blocks;
	}

	public Block getBaseBlock() {
		return this.base_block;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FROST;
    }
}
