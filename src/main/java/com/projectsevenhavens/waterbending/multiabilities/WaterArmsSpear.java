package com.projectsevenhavens.waterbending.multiabilities;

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
        if (waterArms == null || !waterArms.hasFormedFreezeArms() || waterArms.exhausted()) return;
        Arm preferred = waterArms.getActiveArm() == Arm.LEFT ? Arm.RIGHT : Arm.LEFT;
        if (!available(preferred) && !available(preferred == Arm.LEFT ? Arm.RIGHT : Arm.LEFT)) return;
        if (!Double.isFinite(spearRange) || spearRange <= 0) return;
		int slot = player.getInventory().getHeldItemSlot();
		Vector direction = GeneralMethods.getBendingEye(player).getDirection();
		reserved = true;
        if (arm == Arm.LEFT) waterArms.setLeftArmCooldown(true);
        else waterArms.setRightArmCooldown(true);
        start(false);
        if (!isStarted() || isRemoved() || WaterArms.active(player) != waterArms
                || !waterArms.hasFormedFreezeArms() || waterArms.exhausted()
                || !player.hasPermission("bending.ability.WaterArms.Spear") || player.getInventory().getHeldItemSlot() != slot
				|| !bPlayer.canBendIgnoreBindsCooldowns(waterArms) || AirShield.blocksAttack(this, location)
                || !loaded(location) || GeneralMethods.isRegionProtectedFromBuild(this, location)) {
            releaseArm();
            if (isStarted() && !isRemoved()) remove();
            return;
        }
        shot = new ArmShot(waterArms, this, direction, "Spear", 2);
		waterArms.setActiveArm(arm);
        if (arm == Arm.LEFT) waterArms.setLeftArmConsumed(true);
        else waterArms.setRightArmConsumed(true);
        waterArms.setMaxUses(waterArms.getMaxUses() - 1);
        waterArms.detachSpentArms();
        if (usageCooldownEnabled) bPlayer.addCooldown(arm == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT", usageCooldown);
    }

    private boolean available(Arm side) {
        boolean left = side == Arm.LEFT;
        if (!waterArms.free(side)) return false;
        Location point = left ? waterArms.getLeftArmEnd() : waterArms.getRightArmEnd();
        if (!ArmAnchor.clear(waterArms, waterArms.shoulder(side), point)) return false;
        if (!loaded(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
        arm = side;
        location = point;
        initLocation = point.clone();
        return true;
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
		if (hold != null) {
			if (getCurrentTick() >= expires || !validTrap() || !hold.progress()) remove();
			return;
		}
		if (shot == null || !waterArms.hasFormedFreezeArms() || !loaded(location)
				|| !player.hasPermission("bending.ability.WaterArms.Spear") || distanceTravelled >= Math.min(64, spearRange)) {
			remove();
			return;
		}
		var step = shot.advance(location, Math.min(64, spearRange) - distanceTravelled);
		if (step.blocked() || isRemoved()) {
			remove();
			return;
		}
		if (step.terrain()) {
			// Include the clear part of the impact tick, even on a first-step hit.
			if (!step.end().equals(location)) recordTravel(step.end());
			if (canFreeze && bPlayer.canIcebend()) createSpear();
			remove();
			return;
		}
		var target = step.target();
		if (target != null) {
			hitEntity = true;
			location = step.end();
			if (shot.touches(location, target) && (!spearDamageEnabled || spearDamage <= 0
					|| DamageHandler.damageEntityConfirmed(target, spearDamage, this))
					&& shot.touches(location, target) && canFreeze && bPlayer.canIcebend()) {
				location = target.getLocation();
				trapped = target;
				if (spearSphereRadius > 0 && validTrap()) {
					hold = com.projectsevenhavens.util.FootRestraint.apply(target, this, this::remove);
					if (hold != null) {
						expires = getCurrentTick() + Math.clamp(Math.round(spearDuration / 50.0), 1L, 1200L);
						createIceBall();
						return;
					}
				}
			}
			remove();
			return;
		}
		recordTravel(step.end());
		shot.display(location, true, canFreeze && bPlayer.canIcebend());
	}

	private void recordTravel(Location end) {
		Vector travel = end.toVector().subtract(location.toVector());
		distanceTravelled += travel.length();
		int samples = Math.max(1, (int) Math.ceil(travel.length() - .000001));
		for (int i = 1; i <= samples; ++i) {
			Location cell = location.clone().add(travel.clone().multiply(i / (double) samples));
			spearLocations.add(cell);
		}
		location = end;
	}

	private boolean validTrap() {
		if (isRemoved() || trapped == null || !trapped.isValid() || trapped.isDead() || trapped.isInvulnerable() || trapped.hasMetadata("BendingImmunity")
				|| !waterArms.hasFormedFreezeArms() || !player.hasPermission("bending.ability.WaterArms.Spear")
				|| !bPlayer.canIcebend() || !loaded(trapped.getLocation()) || trapped.getLocation().distanceSquared(player.getLocation()) > 48 * 48
				|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, trapped.getLocation())
				|| BendingBoardManager.isTeammate(player, trapped)) return false;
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
		for (int i = Math.max(0, this.spearLocations.size() - this.spearLength); i < this.spearLocations.size(); i++) {
			if (i >= 0) {
				final Location point = this.spearLocations.get(i);
				if (!loaded(point)) continue;
				final Block block = point.getBlock();
				if (this.canPlaceBlock(block)) {
					playIcebendingSound(block.getLocation());
					freeze(block);
				}
			}
		}
	}

	private void freeze(Block block) {
		if ((!block.isEmpty() && block.getType() != Material.WATER) || TempBlock.isTempBlock(block) || isRemoved()
				|| !waterArms.hasFormedFreezeArms() || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return;
		long lifetime = hold == null ? Math.clamp(spearDuration, 1L, Long.MAX_VALUE - System.currentTimeMillis() - 1000L)
				: Math.max(1L, expires - getCurrentTick()) * 50;
		TempBlock layer = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
		    .surface(ElementalPart.ICE, null);
		if (!layer.isExposed() || isRemoved()) {
			layer.revertBlock();
			return;
		}
		if (hold != null) trapLayers.add(layer);
		layers.put(block, layer);
		ICE_BLOCKS.put(block, System.currentTimeMillis() + lifetime);
		layer.setRevertTask((Runnable) () -> {
			if (layers.remove(block, layer)) ICE_BLOCKS.remove(block);
		});
		if (hold == null) layer.setRevertTime(Math.max(1L, lifetime));
	}

	public static boolean canThaw(final Block block) {
		TempBlock layer = layers.get(block);
		return layer != null && layer.isExposed() && block.getType() == Material.ICE;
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
		int radius = Math.clamp(spearSphereRadius, 1, 6);
		var neighbors = location.getWorld().getNearbyEntities(location, radius + 3, radius + 3, radius + 3,
				entity -> entity instanceof org.bukkit.entity.LivingEntity);
		for (Block block : GeneralMethods.getBlocksAroundPoint(location, radius)) {
			if (!validTrap()) {
				remove();
				return;
			}
			if (!loaded(block.getLocation()) || !block.isEmpty() && block.getType() != Material.WATER
					|| TempBlock.isTempBlock(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) continue;
			var box = org.bukkit.util.BoundingBox.of(block);
			if (trapped.getBoundingBox().overlaps(box) || player.getBoundingBox().overlaps(box)
					|| neighbors.stream().anyMatch(entity -> entity.getBoundingBox().overlaps(box))) continue;
			freeze(block);
		}
		if (!isRemoved()) playIcebendingSound(location);
	}

	private boolean canPlaceBlock(final Block block) {
		if (!isTransparent(this.player, block) && !((isWater(block) || this.isIcebendable(block)) && (TempBlock.isTempBlock(block) && !getIceBlocks().containsKey(block)))) {
			return false;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()) || GeneralMethods.isSolid(block)) {
			return false;
		} else if (WaterArms.isUnbreakable(block) && !isWater(block)) {
			return false;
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
		return true;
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
