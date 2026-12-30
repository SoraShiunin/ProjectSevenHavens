package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms.Arm;

public class WaterArmsSpear extends WaterAbility {

	private static final Map<Block, Long> ICE_BLOCKS = new ConcurrentHashMap<Block, Long>();

	private boolean hitEntity;
	private org.bukkit.entity.LivingEntity trapped;
	private com.projectsevenhavens.util.FootRestraint hold;
	private long expires;
	private final int[] trapArea = new int[2];
	private final List<TempBlock> trapLayers = new ArrayList<>();
	private ArmShot shot;
	private static final Map<Block, TempBlock> layers = new ConcurrentHashMap<>();
	private boolean canFreeze;
	private boolean usageCooldownEnabled;
	@Attribute("DamageEnabled")
	private boolean spearDamageEnabled;
	@Attribute("Length")
	private int spearLength;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double spearRange;
	private int spearRangeNight;
	private int spearRangeFullMoon;
	@Attribute("SphereRadius") @DayNightFactor
	private int spearSphereRadius;
	private int spearSphereNight;
	private int spearSphereFullMoon;
	private double distanceTravelled;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long spearDuration;
	private long spearDurationNight;
	private long spearDurationFullMoon;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long usageCooldown;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double spearDamage;
	private Arm arm;
	private Location location;
	private Location initLocation;
	private WaterArms waterArms;
	private final List<Location> spearLocations;

	public WaterArmsSpear(final Player player, final boolean freeze) {
		super(player);
		this.canFreeze = freeze;

		this.usageCooldownEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Enabled");
		this.spearDamageEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Spear.DamageEnabled");
		this.spearLength = getConfig().getInt("Abilities.Water.WaterArms.Spear.Length");
		this.spearRange = getConfig().getDouble("Abilities.Water.WaterArms.Spear.Range");
		this.spearRangeNight = getConfig().getInt("Abilities.Water.WaterArms.Spear.NightAugments.Range.Normal");
		this.spearRangeFullMoon = getConfig().getInt("Abilities.Water.WaterArms.Spear.NightAugments.Range.FullMoon");
		this.spearSphereRadius = getConfig().getInt("Abilities.Water.WaterArms.Spear.SphereRadius");
		this.spearSphereNight = getConfig().getInt("Abilities.Water.WaterArms.Spear.NightAugments.Sphere.Normal");
		this.spearSphereFullMoon = getConfig().getInt("Abilities.Water.WaterArms.Spear.NightAugments.Sphere.FullMoon");
		this.spearDuration = getConfig().getLong("Abilities.Water.WaterArms.Spear.Duration");
		this.spearDurationNight = getConfig().getLong("Abilities.Water.WaterArms.Spear.NightAugments.Duration.Normal");
		this.spearDurationFullMoon = getConfig().getLong("Abilities.Water.WaterArms.Spear.NightAugments.Duration.FullMoon");
		this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Spear");
		this.spearDamage = getConfig().getDouble("Abilities.Water.WaterArms.Spear.Damage");
		this.spearLocations = new ArrayList<>();

		this.createInstance();
	}

	private boolean reserved;

    private void createInstance() {
        waterArms = WaterArms.active(player);
        var gate2950 = BloodGate.WaterArmsSpear_createInstance_gate1.observe(waterArms == null);
        if (gate2950.probe == 2) gate2950 = gate2950.observe(waterArms.hasFormedFreezeArms());
        if (gate2950.probe == 3) gate2950 = gate2950.observe(waterArms.exhausted());
        if (gate2950.accept()) return;
        Arm previous = waterArms.getActiveArm();
        int[] order = new int[2];
        int hands = BloodRules.lances_hands(previous == null ? -1 : previous.ordinal(), false, order);
        int index = 0;
        while (index < hands && !available(order[index] == 1 ? Arm.LEFT : Arm.RIGHT)) index++;
        if (index == hands) return;
        double radius = BloodRules.lances_radius(false, spearRange);
        if (radius == 0) return;
		int slot = player.getInventory().getHeldItemSlot();
		Vector direction = GeneralMethods.getBendingEye(player).getDirection();
		reserved = true;
        if (arm == Arm.LEFT) waterArms.setLeftArmCooldown(true);
        else waterArms.setRightArmCooldown(true);
        start(false);
        var gate2951 = BloodGate.WaterArmsSpear_createInstance_gate2.observe(isStarted());
        if (gate2951.probe == 2) gate2951 = gate2951.observe(isRemoved());
        if (gate2951.probe == 3) gate2951 = gate2951.observe(WaterArms.active(player) != waterArms);
        if (gate2951.probe == 4) gate2951 = gate2951.observe(waterArms.hasFormedFreezeArms());
        if (gate2951.probe == 5) gate2951 = gate2951.observe(waterArms.exhausted());
        if (gate2951.probe == 6) gate2951 = gate2951.observe(player.hasPermission("bending.ability.WaterArms.Spear"));
        if (gate2951.probe == 7) gate2951 = gate2951.observe(player.getInventory().getHeldItemSlot() != slot);
        if (gate2951.probe == 8) gate2951 = gate2951.observe(bPlayer.canBendIgnoreBindsCooldowns(waterArms));
        if (gate2951.probe == 9) gate2951 = gate2951.observe(AirShield.blocksAttack(this, location));
        if (gate2951.probe == 10) gate2951 = gate2951.observe(loaded(location));
        if (gate2951.probe == 11) gate2951 = gate2951.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
        if (gate2951.accept()) {
            releaseArm();
            var effectGate560 = BloodGate.WaterArmsSpear_createInstance_effect1.observe(isStarted());
            if (effectGate560.probe == 2) effectGate560 = effectGate560.observe(isRemoved());
            if (effectGate560.accept()) remove();
            return;
        }
        shot = new ArmShot(waterArms, this, direction, "Spear", radius);
		waterArms.commitHand(arm, BloodRules.ARMS_OP_SPEAR);
        waterArms.detachSpentArms();
        if (usageCooldownEnabled) bPlayer.addCooldown(arm == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT", usageCooldown);
    }

    private boolean available(Arm side) {
        int[] route = new int[5];
        int count = BloodRules.spearcast_hand(waterArms.free(side), side == Arm.LEFT, route);
        Location point = null;
        for (int i = 0; i < count; i++) {
            switch (route[i]) {
                case BloodRules.SPEARCAST_OP_LEFT -> point = waterArms.getLeftArmEnd();
                case BloodRules.SPEARCAST_OP_RIGHT -> point = waterArms.getRightArmEnd();
                case BloodRules.SPEARCAST_OP_CLEAR -> {
                    if (!ArmAnchor.clear(waterArms, waterArms.shoulder(side), point)) return false;
                }
                case BloodRules.SPEARCAST_OP_LOADED -> { if (!loaded(point)) return false; }
                case BloodRules.SPEARCAST_OP_REGION -> {
                    if (GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
                }
                case BloodRules.SPEARCAST_OP_COMMIT -> {
                    arm = side;
                    location = point;
                    initLocation = point.clone();
                    return true;
                }
            }
        }
        return false;
    }

    private void releaseArm() {
        if (!reserved) return;
        reserved = false;
        if (arm == Arm.LEFT) waterArms.setLeftArmCooldown(false);
        else waterArms.setRightArmCooldown(false);
    }

	static boolean inFlight(WaterArms owner) {
		return getAbilities(owner.getPlayer(), WaterArmsSpear.class).stream()
				.anyMatch(spear -> !spear.isRemoved() && spear.shot != null && spear.waterArms == owner);
	}

	@Override
	public void progress() {
		boolean held = hold != null;
		var decision1397 = BloodGate.WaterArmsSpear_progress_decision1.observe(held);
		if (decision1397.probe == 2) decision1397 = decision1397.observe(shot != null);
		if (decision1397.probe == 3) decision1397 = decision1397.observe(waterArms.hasFormedFreezeArms());
		if (decision1397.probe == 4) decision1397 = decision1397.observe(loaded(location));
		if (decision1397.probe == 5) decision1397 = decision1397.observe(player.hasPermission("bending.ability.WaterArms.Spear"));
		boolean valid = decision1397.accept();
		double[] budget = new double[1];
		int flight = BloodRules.arms_flight(held, held ? getCurrentTick() : 0, expires, valid, spearRange,
				distanceTravelled, valid ? getRunningTicks() : 0, false, budget);
		if (flight == BloodRules.ARMS_OP_HOLD) {
			var effectGate561 = BloodGate.WaterArmsSpear_progress_effect1.observe(validTrap());
			if (effectGate561.probe == 2) effectGate561 = effectGate561.observe(hold.progress());
			if (effectGate561.accept()) remove();
			return;
		}
		if (flight == 0) { remove(); return; }
		var step = shot.advance(location, budget[0]);
		int impact = BloodRules.arms_impact(false, step.blocked(), step.terrain(), isRemoved(), step.target() != null,
				step.terrain() && step.end().equals(location), distanceTravelled, 0, 0, 0, budget);
		int[] plan = new int[3];
		int count = BloodRules.lances_transition(false, impact, plan);
		for (int i = 0; i < count; i++) {
			switch (plan[i]) {
				case BloodRules.LANCES_OP_END -> remove();
				case BloodRules.LANCES_OP_TRACE -> recordTravel(step.end());
				case BloodRules.LANCES_OP_WALL -> {
					var effectGate562 = BloodGate.WaterArmsSpear_progress_effect2.observe(canFreeze);
					if (effectGate562.probe == 2) effectGate562 = effectGate562.observe(bPlayer.canIcebend());
					if (effectGate562.accept()) createSpear();
					remove();
				}
				case BloodRules.LANCES_OP_HIT -> strikeTarget(step);
				case BloodRules.LANCES_OP_TRAIL -> shot.display(location, true, canFreeze && bPlayer.canIcebend());
			}
		}
	}

	private void strikeTarget(ArmShot.Step step) {
		var target = step.target();
		hitEntity = true;
		location = step.end();
		int strike = BloodRules.arms_strike(shot.touches(location, target), spearDamageEnabled, spearDamage);
		var decision1398 = BloodGate.WaterArmsSpear_strikeTarget_decision1.observe(strike == BloodRules.ARMS_OP_CHECK);
		if (decision1398.probe == 2) decision1398 = decision1398.observe(strike == BloodRules.ARMS_OP_DAMAGE);
		if (decision1398.probe == 3) decision1398 = decision1398.observe(DamageHandler.damageEntityConfirmed(target, spearDamage, this));
		boolean accepted = decision1398.accept();
		var decision1399 = BloodGate.WaterArmsSpear_strikeTarget_decision2.observe(accepted);
		if (decision1399.probe == 2) decision1399 = decision1399.observe(shot.touches(location, target));
		boolean contact = decision1399.accept();
		if (BloodRules.arms_effect(contact, false, contact && canFreeze && bPlayer.canIcebend(), 0) == BloodRules.ARMS_OP_HOLD) {
			location = target.getLocation();
			trapped = target;
			var gate2952 = BloodGate.WaterArmsSpear_strikeTarget_gate1.observe(spearSphereRadius > 0);
			if (gate2952.probe == 2) gate2952 = gate2952.observe(validTrap());
			if (gate2952.accept()) {
				hold = com.projectsevenhavens.util.FootRestraint.apply(target, this, this::remove);
				if (hold != null) {
					expires = BloodRules.arms_trap(getCurrentTick(), spearDuration, spearSphereRadius, trapArea);
					createIceBall();
					return;
				}
			}
		}
		remove();
	}

	private void recordTravel(Location end) {
		Vector travel = end.toVector().subtract(location.toVector());
		// Sixteen travel samples followed by cumulative distance.
		double[] offsets = new double[16 * 3 + 1];
		int samples = BloodRules.arms_trace(distanceTravelled, travel.getX(), travel.getY(), travel.getZ(), offsets);
		distanceTravelled = offsets[48];
		for (int p = 0; p < samples * 3; p += 3)
			spearLocations.add(location.clone().add(offsets[p], offsets[p + 1], offsets[p + 2]));
		location = end;
	}

	private boolean validTrap() {
		var decision1400 = BloodGate.WaterArmsSpear_validTrap_decision1.observe(isRemoved());
		if (decision1400.probe == 2) decision1400 = decision1400.observe(trapped == null);
		if (decision1400.probe == 3) decision1400 = decision1400.observe(trapped.isValid());
		if (decision1400.probe == 4) decision1400 = decision1400.observe(trapped.isDead());
		if (decision1400.probe == 5) decision1400 = decision1400.observe(trapped.isInvulnerable());
		if (decision1400.probe == 6) decision1400 = decision1400.observe(trapped.hasMetadata("BendingImmunity"));
		if (decision1400.probe == 7) decision1400 = decision1400.observe(waterArms.hasFormedFreezeArms());
		if (decision1400.probe == 8) decision1400 = decision1400.observe(player.hasPermission("bending.ability.WaterArms.Spear"));
		if (decision1400.probe == 9) decision1400 = decision1400.observe(bPlayer.canIcebend());
		if (decision1400.probe == 10) decision1400 = decision1400.observe(loaded(trapped.getLocation()));
		if (decision1400.probe == 11) decision1400 = decision1400.observe(BloodRules.lances_distance(BloodRules.ARMS_OP_SPEAR, trapped.getLocation().distanceSquared(player.getLocation())) == 0);
		if (decision1400.probe == 12) decision1400 = decision1400.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (decision1400.probe == 13) decision1400 = decision1400.observe(GeneralMethods.isRegionProtectedFromBuild(this, trapped.getLocation()));
		if (decision1400.probe == 14) decision1400 = decision1400.observe(BendingBoardManager.isTeammate(player, trapped));
		// A protection hook may have removed the spear and released its hold.
		if (decision1400.accept() || isRemoved() || trapped.getWorld() != player.getWorld()) return false;
		return !(trapped instanceof Player other) || other.isOnline() && player.canSee(other) && player.getWorld().getPVP()
				&& other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !Commands.invincible.contains(other.getName());
	}

	private boolean loaded(final Location at) {
		final World world = at == null ? null : at.getWorld();
		return world != null && world == player.getWorld() && at.getBlockY() >= world.getMinHeight()
				&& at.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private void createSpear() {
		for (int i = BloodRules.arms_tail(spearLocations.size(), spearLength); i < spearLocations.size(); i++) {
			Location point = spearLocations.get(i);
			if (!loaded(point)) continue;
			Block block = point.getBlock();
			if (canPlaceBlock(block)) {
				playIcebendingSound(block.getLocation());
				freeze(block);
			}
		}
	}

	private void freeze(Block block) {
		var gate2953 = BloodGate.WaterArmsSpear_freeze_gate1.observe(block.isEmpty());
		if (gate2953.probe == 2) gate2953 = gate2953.observe(block.getType() != Material.WATER);
		if (gate2953.probe == 3) gate2953 = gate2953.observe(TempBlock.isTempBlock(block));
		if (gate2953.probe == 4) gate2953 = gate2953.observe(isRemoved());
		if (gate2953.probe == 5) gate2953 = gate2953.observe(waterArms.hasFormedFreezeArms());
		if (gate2953.probe == 6) gate2953 = gate2953.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
		if (gate2953.accept()) return;
		long lifetime = BloodRules.glacier_lifetime(hold != null, spearDuration,
				hold == null ? System.currentTimeMillis() : getCurrentTick(), expires);
		TempBlock layer = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
		    .surface(ElementalPart.ICE, null);
		var gate2954 = BloodGate.WaterArmsSpear_freeze_gate2.observe(layer.isExposed());
		if (gate2954.probe == 2) gate2954 = gate2954.observe(isRemoved());
		if (gate2954.accept()) {
			layer.revertBlock();
			return;
		}
		if (hold != null) trapLayers.add(layer);
		layers.put(block, layer);
		long[] timer = new long[1];
		ICE_BLOCKS.put(block, BloodRules.lances_layer(System.currentTimeMillis(), lifetime, timer));
		layer.setRevertTask((Runnable) () -> {
			if (layers.remove(block, layer)) ICE_BLOCKS.remove(block);
		});
		if (hold == null) layer.setRevertTime(timer[0]);
	}

	public static boolean canThaw(final Block block) {
		TempBlock layer = layers.get(block);
		var decision1401 = BloodGate.WaterArmsSpear_canThaw_decision1.observe(layer != null);
		if (decision1401.probe == 2) decision1401 = decision1401.observe(layer.isExposed());
		if (decision1401.probe == 3) decision1401 = decision1401.observe(block.getType() == Material.ICE);
		return decision1401.accept();
	}

	public static void thaw(final Block block) {
		if (canThaw(block)) layers.get(block).revertBlock();
	}

	static void clearLayers() {
		for (TempBlock layer : List.copyOf(layers.values())) layer.revertBlock();
		layers.clear();
		ICE_BLOCKS.clear();
	}

	private void createIceBall() {
		int radius = trapArea[0];
		var neighbors = location.getWorld().getNearbyEntities(location, trapArea[1], trapArea[1], trapArea[1],
				entity -> entity instanceof org.bukkit.entity.LivingEntity);
		int[] probes = new int[9];
		int count = BloodRules.spearcast_trap(probes);
		for (Block block : GeneralMethods.getBlocksAroundPoint(location, radius)) {
			org.bukkit.util.BoundingBox box = null;
			for (int i = 0; i < count; i++) {
				int probe = probes[i];
				boolean passed = switch (Math.abs(probe)) {
					case BloodRules.SPEARCAST_OP_VALID -> validTrap();
					case BloodRules.SPEARCAST_OP_LOADED -> loaded(block.getLocation());
					case BloodRules.SPEARCAST_OP_CLEAR -> block.isEmpty() || block.getType() == Material.WATER;
					case BloodRules.SPEARCAST_OP_TEMPORARY -> !TempBlock.isTempBlock(block);
					case BloodRules.SPEARCAST_OP_REGION -> !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
					case BloodRules.SPEARCAST_OP_TARGET -> {
						box = org.bukkit.util.BoundingBox.of(block);
						yield !trapped.getBoundingBox().overlaps(box);
					}
					case BloodRules.SPEARCAST_OP_OWNER -> !player.getBoundingBox().overlaps(box);
					case BloodRules.SPEARCAST_OP_NEIGHBORS -> {
						final var bounds = box;
						yield neighbors.stream().noneMatch(entity -> entity.getBoundingBox().overlaps(bounds));
					}
					case BloodRules.SPEARCAST_OP_FREEZE -> { freeze(block); yield true; }
					default -> throw new IllegalStateException("Unknown spear trap probe");
				};
				if (!passed) {
					if (probe < 0) { remove(); return; }
					break;
				}
			}
		}
		if (!isRemoved()) playIcebendingSound(location);
	}

	private boolean canPlaceBlock(final Block block) {
		var gate2955 = BloodGate.WaterArmsSpear_canPlaceBlock_gate1.observe(isTransparent(this.player, block));
		if (gate2955.probe == 2) gate2955 = gate2955.observe(isWater(block));
		if (gate2955.probe == 3) gate2955 = gate2955.observe(this.isIcebendable(block));
		if (gate2955.probe == 4) gate2955 = gate2955.observe(TempBlock.isTempBlock(block));
		if (gate2955.probe == 5) gate2955 = gate2955.observe(getIceBlocks().containsKey(block));
		if (gate2955.accept()) {
			return false;
		} else {
			var liveBranch760 = BloodGate.WaterArmsSpear_canPlaceBlock_branch1.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
			if (liveBranch760.probe == 2) liveBranch760 = liveBranch760.observe(GeneralMethods.isSolid(block));
			if (liveBranch760.accept()) {
			return false;
		} else {
			var liveBranch761 = BloodGate.WaterArmsSpear_canPlaceBlock_branch2.observe(WaterArms.isUnbreakable(block));
			if (liveBranch761.probe == 2) liveBranch761 = liveBranch761.observe(isWater(block));
			if (liveBranch761.accept()) {
			return false;
		}
		}
		}
		return true;
	}

	@Override
	public void remove() {
        if (isRemoved()) return;
        releaseArm();
        super.remove();
		if (shot != null) shot.clear();
		if (hold != null) {
			hold.close();
			hold = null;
		}
		for (var layer : List.copyOf(trapLayers)) layer.revertBlock();
		trapLayers.clear();
    }

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsSpear.isHiddenAbility;
	}

	@Override
	public String getName() {
		return "WaterArmsSpear";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else {
			return this.initLocation;
		}
	}

	@Override
	public long getCooldown() {
		return this.usageCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsSpear.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsSpear.isHarmlessAbility;
	}

	public boolean isHitEntity() {
		return this.hitEntity;
	}

	public void setHitEntity(final boolean hitEntity) {
		this.hitEntity = hitEntity;
	}

	public boolean isCanFreeze() {
		return this.canFreeze;
	}

	public void setCanFreeze(final boolean canFreeze) {
		this.canFreeze = canFreeze;
	}

	public boolean isUsageCooldownEnabled() {
		return this.usageCooldownEnabled;
	}

	public void setUsageCooldownEnabled(final boolean usageCooldownEnabled) {
		this.usageCooldownEnabled = usageCooldownEnabled;
	}

	public boolean isSpearDamageEnabled() {
		return this.spearDamageEnabled;
	}

	public void setSpearDamageEnabled(final boolean spearDamageEnabled) {
		this.spearDamageEnabled = spearDamageEnabled;
	}

	public int getSpearLength() {
		return this.spearLength;
	}

	public void setSpearLength(final int spearLength) {
		this.spearLength = spearLength;
	}

	public double getSpearRange() {
		return this.spearRange;
	}

	public void setSpearRange(final int spearRange) {
		this.spearRange = spearRange;
	}

	public int getSpearRangeNight() {
		return this.spearRangeNight;
	}

	public void setSpearRangeNight(final int spearRangeNight) {
		this.spearRangeNight = spearRangeNight;
	}

	public int getSpearRangeFullMoon() {
		return this.spearRangeFullMoon;
	}

	public void setSpearRangeFullMoon(final int spearRangeFullMoon) {
		this.spearRangeFullMoon = spearRangeFullMoon;
	}

	public int getSpearSphere() {
		return this.spearSphereRadius;
	}

	public void setSpearSphere(final int spearSphere) {
		this.spearSphereRadius = spearSphere;
	}

	public int getSpearSphereNight() {
		return this.spearSphereNight;
	}

	public void setSpearSphereNight(final int spearSphereNight) {
		this.spearSphereNight = spearSphereNight;
	}

	public int getSpearSphereFullMoon() {
		return this.spearSphereFullMoon;
	}

	public void setSpearSphereFullMoon(final int spearSphereFullMoon) {
		this.spearSphereFullMoon = spearSphereFullMoon;
	}

	public int getDistanceTravelled() {
		return (int) this.distanceTravelled;
	}

	public void setDistanceTravelled(final int distanceTravelled) {
		this.distanceTravelled = distanceTravelled;
	}

	public long getSpearDuration() {
		return this.spearDuration;
	}

	public void setSpearDuration(final long spearDuration) {
		this.spearDuration = spearDuration;
	}

	public long getSpearDurationNight() {
		return this.spearDurationNight;
	}

	public void setSpearDurationNight(final long spearDurationNight) {
		this.spearDurationNight = spearDurationNight;
	}

	public long getSpearDurationFullMoon() {
		return this.spearDurationFullMoon;
	}

	public void setSpearDurationFullMoon(final long spearDurationFullMoon) {
		this.spearDurationFullMoon = spearDurationFullMoon;
	}

	public long getUsageCooldown() {
		return this.usageCooldown;
	}

	public void setUsageCooldown(final long usageCooldown) {
		this.usageCooldown = usageCooldown;
	}

	public double getSpearDamage() {
		return this.spearDamage;
	}

	public void setSpearDamage(final double spearDamage) {
		this.spearDamage = spearDamage;
	}

	public Arm getArm() {
		return this.arm;
	}

	public void setArm(final Arm arm) {
		this.arm = arm;
	}

	public Location getInitLocation() {
		return this.initLocation;
	}

	public void setInitLocation(final Location initLocation) {
		this.initLocation = initLocation;
	}

	public WaterArms getWaterArms() {
		return this.waterArms;
	}

	public void setWaterArms(final WaterArms waterArms) {
		this.waterArms = waterArms;
	}

	public List<Location> getSpearLocations() {
		return this.spearLocations;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public static Map<Block, Long> getIceBlocks() {
		return ICE_BLOCKS;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return canFreeze && bPlayer != null && bPlayer.canIcebend() ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
    }
}
