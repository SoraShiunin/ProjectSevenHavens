package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.airbending.AirShield;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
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
	private int distanceTravelled;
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
		this.iceDamage = getConfig().getInt("Abilities.Water.WaterArms.Freeze.Damage");
		this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Freeze");
		this.direction = player.getEyeLocation().getDirection();

		this.createInstance();
	}

	private void createInstance() {
		this.waterArms = getAbility(this.player, WaterArms.class);
		if (!this.ownsArms() || this.waterArms.getMaxIceBlasts() <= 0 || !Double.isFinite(this.iceRange)
				|| this.iceRange <= 0) return;

		final Arm previous = this.waterArms.getActiveArm();
		final Arm preferred = previous == Arm.LEFT ? Arm.RIGHT : Arm.LEFT;
		if (!this.chooseOrigin(preferred) && !this.chooseOrigin(previous)) return;

		this.armReserved = true;
		this.setArmBusy(true);
		this.start();
		if (!this.isStarted() || this.isRemoved()) {
			this.releaseArm();
			return;
		}
		if (!this.ownsArms() || this.waterArms.getMaxIceBlasts() <= 0 || !this.bPlayer.canIcebend()
				|| !this.player.hasPermission("bending.ability.WaterArms.Freeze")
				|| !this.canPlaceBlock(this.location.getBlock()) || AirShield.blocksAttack(this, this.location)) {
			this.remove();
			return;
		}

		this.committed = true;
		this.waterArms.setActiveArm(this.arm);
		this.waterArms.setMaxIceBlasts(this.waterArms.getMaxIceBlasts() - 1);
		if (this.usageCooldownEnabled) this.bPlayer.addCooldown(this.arm == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT", this.usageCooldown);
		if (this.ownsArms()) ActionBar.sendActionBar(Element.WATER.getSubColor() + "Ice Blasts Left: " + this.waterArms.getMaxIceBlasts(), this.player);
	}

	private boolean chooseOrigin(final Arm side) {
		if (side == null) return false;
		final boolean left = side == Arm.LEFT;
		if (left ? this.waterArms.getLeftArmConsumed() || this.waterArms.isLeftArmCooldown() || this.bPlayer.isOnCooldown("WaterArms_LEFT")
				: this.waterArms.getRightArmConsumed() || this.waterArms.isRightArmCooldown() || this.bPlayer.isOnCooldown("WaterArms_RIGHT")) return false;
		final Location origin = (left ? this.waterArms.getLeftArmEnd() : this.waterArms.getRightArmEnd())
				.add(this.player.getLocation().getDirection());
		if (!this.canPlaceBlock(origin.getBlock()) || AirShield.blocksAttack(this, origin)) return false;
		final Location aimed = GeneralMethods.getTargetedLocation(this.player, this.iceRange, Material.WATER, Material.ICE, Material.PACKED_ICE);
		if (aimed == null || aimed.getWorld() != origin.getWorld()) return false;
		final Vector aim = GeneralMethods.getDirection(origin, aimed);
		if (!Double.isFinite(aim.lengthSquared()) || aim.lengthSquared() < 1e-8) return false;
		this.arm = side;
		this.location = origin;
		this.direction = aim.normalize();
		return true;
	}

	private boolean ownsArms() {
		return this.waterArms != null && !this.waterArms.isRemoved() && this.waterArms.hasFormedFreezeArms()
				&& getAbility(this.player, WaterArms.class) == this.waterArms;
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
				|| this.distanceTravelled > this.iceRange) {
			this.remove();
			return;
		}

		if (this.getRunningTicks() >= 4) this.releaseArm();

		if (!this.canPlaceBlock(this.location.getBlock()) || AirShield.blocksAttack(this, this.location)) {
			this.remove();
			return;
		}
		this.progressIce();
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

	private void progressIce() {
		this.location.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, this.location, 5, Math.random(), Math.random(), Math.random(), 0.05, null, true);
		new TempBlock(this.location.getBlock(), Material.ICE.createBlockData(), this).setCanSuffocate(false).setRevertTime(10);

		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this.location, 2.5)) {
			if (entity instanceof LivingEntity && entity.getEntityId() != this.player.getEntityId() && !(entity instanceof ArmorStand)) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
					continue;
				}
				DamageHandler.damageEntity(entity, this.iceDamage, this);
				final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 40, 2);
				new TempPotionEffect((LivingEntity) entity, effect);
				this.remove();
				return;
			}
		}

		for (int i = 0; i < 2; i++) {
            Location next = this.location.clone().add(this.direction);
            if (AirShield.blocksAttack(this, this.location, next)) {
                remove();
                return;
            }
            this.location = next;
			if (!this.canPlaceBlock(this.location.getBlock()) || AirShield.blocksAttack(this, this.location)) {
				return;
			}
			this.distanceTravelled++;
		}
	}

	@Override
	public void remove() {
		if (this.isRemoved()) return;
		this.releaseArm();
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
		return this.distanceTravelled;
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

}
