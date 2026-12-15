package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.airbending.AirShield;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms.Arm;

public class WaterArmsFreeze extends IceAbility {

	private boolean cancelled;
	private boolean armReserved;
	private boolean committed;
	private boolean usageCooldownEnabled;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double iceRange;
	private double distanceTravelled;
	private ArmShot shot;
	
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double iceDamage;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long usageCooldown;
	private Arm arm;
	private Location location;
	private Vector direction;
	private WaterArms waterArms;

	public WaterArmsFreeze(final Player player) {
		super(player);
		if (player == null || this.bPlayer == null || !this.bPlayer.canIcebend()
				|| !player.hasPermission("bending.ability.WaterArms.Freeze")) return;

		this.usageCooldownEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Enabled");
		this.iceRange = getConfig().getDouble("Abilities.Water.WaterArms.Freeze.Range");
		this.iceDamage = getConfig().getDouble("Abilities.Water.WaterArms.Freeze.Damage");
		this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Freeze");
		this.direction = GeneralMethods.getBendingEye(player).getDirection();

		this.createInstance();
	}

	private void createInstance() {
		this.waterArms = WaterArms.active(this.player);
		if (!this.ownsArms() || this.waterArms.exhausted() || !Double.isFinite(this.iceRange)
				|| this.iceRange <= 0) return;

		final Arm previous = this.waterArms.getActiveArm();
		final Arm preferred = previous == Arm.LEFT ? Arm.RIGHT : Arm.LEFT;
		if (!this.chooseOrigin(preferred) && !this.chooseOrigin(previous)) return;

		this.armReserved = true;
		this.setArmBusy(true);
		final int slot = player.getInventory().getHeldItemSlot();
		this.start(false);
		if (!this.isStarted() || this.isRemoved()) {
			this.releaseArm();
			return;
		}
		if (!this.ownsArms() || this.waterArms.exhausted() || !this.bPlayer.canIcebend()
				|| player.getInventory().getHeldItemSlot() != slot || !bPlayer.canBendIgnoreBindsCooldowns(waterArms)
				|| !this.player.hasPermission("bending.ability.WaterArms.Freeze")
				|| !this.canPlaceBlock(this.location.getBlock()) || AirShield.blocksAttack(this, this.location)) {
			this.remove();
			return;
		}

		this.shot = new ArmShot(waterArms, this, direction, "Freeze", 2.5);
		this.committed = true;
		waterArms.reserveShot(arm);
		this.waterArms.setActiveArm(this.arm);
		this.waterArms.setMaxIceBlasts(this.waterArms.getMaxIceBlasts() - 1);
		if (this.usageCooldownEnabled) this.bPlayer.addCooldown(this.arm == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT", this.usageCooldown);
		if (this.ownsArms()) ActionBar.sendActionBar(Element.ICE.getColor() + "Ice Blasts Left: " + UiColors.TITLE + this.waterArms.getMaxIceBlasts(), this.player);
	}

	private boolean chooseOrigin(final Arm side) {
		if (side == null) return false;
		final boolean left = side == Arm.LEFT;
		if (!waterArms.free(side)) return false;
		final Location origin = left ? waterArms.getLeftArmEnd() : waterArms.getRightArmEnd();
		if (!ArmAnchor.clear(waterArms, waterArms.shoulder(side), origin)) return false;
		if (!waterArms.loaded(origin) || !this.canPlaceBlock(origin.getBlock()) || AirShield.blocksAttack(this, origin)) return false;
		final Vector aim = GeneralMethods.getBendingEye(this.player).getDirection();
		if (!Double.isFinite(aim.lengthSquared()) || aim.lengthSquared() < 1e-8) return false;
		this.arm = side;
		this.location = origin;
		this.direction = aim.normalize();
		return true;
	}

	boolean belongsTo(WaterArms owner) { return owner == waterArms; }

	private boolean ownsArms() {
		return this.waterArms != null && !this.waterArms.isRemoved() && this.waterArms.hasFormedFreezeArms();
	}

	private void setArmBusy(final boolean busy) {
		if (this.arm == Arm.LEFT) this.waterArms.setLeftArmCooldown(busy);
		else if (this.arm == Arm.RIGHT) this.waterArms.setRightArmCooldown(busy);
	}

	private void releaseArm() {
		if (!this.armReserved) return;
		this.armReserved = false;
		this.cancelled = true;
		if (this.ownsArms()) this.setArmBusy(false);
	}

	static boolean hasLaunchedShot(final WaterArms owner) {
		return getAbilities(owner.getPlayer(), WaterArmsFreeze.class).stream()
				.anyMatch(shot -> shot.committed && !shot.isRemoved() && shot.waterArms == owner);
	}

	@Override
	public void progress() {
		if (!this.committed || !this.ownsArms() || this.player.isDead() || !this.player.isOnline()
				|| this.location == null || this.location.getWorld() != this.player.getWorld()
				|| !bPlayer.canIcebend() || !player.hasPermission("bending.ability.WaterArms.Freeze")
				|| this.distanceTravelled >= Math.min(64, this.iceRange)) {
			this.remove();
			return;
		}

		if (this.getRunningTicks() >= 4) this.releaseArm();

		var step = shot.advance(location, Math.min(64, iceRange) - distanceTravelled);
		if (step.blocked() || step.terrain() || isRemoved()) {
			remove();
			return;
		}
		distanceTravelled += location.distance(step.end());
		location = step.end();
		var target = step.target();
		if (target != null) {
			if (shot.touches(location, target) && (iceDamage <= 0 || DamageHandler.damageEntityConfirmed(target, iceDamage, this))
					&& shot.touches(location, target)) {
				int ticks = Math.clamp(getConfig().getInt("Abilities.Water.WaterArms.Freeze.SlowDurationTicks", 40), 1, 1200);
				new TempPotionEffect(target, new PotionEffect(PotionEffectType.SLOWNESS, ticks, 2));
			}
			remove();
			return;
		}
		location.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, location, 5, .15, .15, .15, .05);
		shot.display(location, false, true);
	}

	private boolean canPlaceBlock(final Block block) {
		final var world = block.getWorld();
		if (world != this.player.getWorld() || block.getY() < world.getMinHeight() || block.getY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) return false;
		if (!isTransparent(this.player, block) && !((isWater(block)) && TempBlock.isTempBlock(block))) {
			return false;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
			return false;
		}
		return true;
	}

		@Override
	public void remove() {
		if (this.isRemoved()) return;
		this.releaseArm();
		if (shot != null) shot.clear();
		super.remove();
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

	@Override
	public String getName() {
		return "WaterArmsFreeze";
	}

	@Override
	public Location getLocation() {
		return this.location;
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

	public boolean isCancelled() {
		return this.cancelled;
	}

	public void setCancelled(final boolean cancelled) {
		this.cancelled = cancelled;
	}

	public boolean isUsageCooldownEnabled() {
		return this.usageCooldownEnabled;
	}

	public void setUsageCooldownEnabled(final boolean usageCooldownEnabled) {
		this.usageCooldownEnabled = usageCooldownEnabled;
	}

	public double getIceRange() {
		return this.iceRange;
	}

	public void setIceRange(final int iceRange) {
		this.iceRange = iceRange;
	}

	public int getDistanceTravelled() {
		return (int) this.distanceTravelled;
	}

	public void setDistanceTravelled(final int distanceTravelled) {
		this.distanceTravelled = distanceTravelled;
	}

	public double getIceDamage() {
		return this.iceDamage;
	}

	public void setIceDamage(final double iceDamage) {
		this.iceDamage = iceDamage;
	}

	public long getUsageCooldown() {
		return this.usageCooldown;
	}

	public void setUsageCooldown(final long usageCooldown) {
		this.usageCooldown = usageCooldown;
	}

	public Arm getArm() {
		return this.arm;
	}

	public void setArm(final Arm arm) {
		this.arm = arm;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
		if (shot != null) shot.redirect(direction);
	}

	public WaterArms getWaterArms() {
		return this.waterArms;
	}

	public void setWaterArms(final WaterArms waterArms) {
		this.waterArms = waterArms;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.ICE_SHOT;
    }
}
