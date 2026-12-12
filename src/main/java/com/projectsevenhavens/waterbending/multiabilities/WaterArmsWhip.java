package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.HashMap;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms.Arm;

public class WaterArmsWhip extends WaterAbility {

	/**
	 * Whip Enum value for deciding what ability should be executed.
	 */
	public static enum Whip {
		PULL, PUNCH, GRAPPLE, GRAB;
	}

	private static final HashMap<LivingEntity, WaterArmsWhip> GRABBED_ENTITIES = new HashMap<LivingEntity, WaterArmsWhip>();

	private boolean reverting;
    private final java.util.Set<java.util.UUID> touched = new java.util.HashSet<>();
    private boolean closing;
	private boolean reserved;
	private boolean committed;
	private ArmAnchor grapple;
    private Location grabHold;
    private double grabDistance;
    private long grabbedTick;
	private boolean hasDamaged;
	private boolean grappled;
	private boolean grabbed;
	private boolean grappleRespectRegions;
	private boolean usageCooldownEnabled;
	@Attribute("WhipLength")
	private int whipLength;
	private int whipLengthWeak;
	private int whipLengthNight;
	private int whipLengthFullMoon;
	@Attribute("InitialLength")
	private int initLength;
	@Attribute("PunchLength")
	private int punchLength;
	private int punchLengthNight;
	private int punchLengthFullMoon;
	private int activeLength;
	@Attribute("WhipSpeed")
	private int whipSpeed;
	@Attribute("GrabDuration")
	private long grabDuration;
	@Attribute(Attribute.COOLDOWN)
	private long usageCooldown;
	private long time;
	private double pullMultiplier;
	@Attribute("PunchDamage")
	private double punchDamage;
	private double playerHealth;
	private Arm arm;
	private Whip ability;
	private LivingEntity grabbedEntity;
	private Location end;
	private WaterArms waterArms;

	public WaterArmsWhip(final Player player, final Whip ability) {
		super(player);

		this.ability = ability;
		this.reverting = false;
		this.hasDamaged = false;
		this.grappled = false;
		this.grabbed = false;
		this.grappleRespectRegions = getConfig().getBoolean("Abilities.Water.WaterArms.Whip.Grapple.RespectRegions");
		this.usageCooldownEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Enabled");
		this.whipLength = getConfig().getInt("Abilities.Water.WaterArms.Whip.MaxLength");
		this.whipLengthWeak = getConfig().getInt("Abilities.Water.WaterArms.Whip.MaxLengthWeak");
		this.whipLengthNight = getConfig().getInt("Abilities.Water.WaterArms.Whip.NightAugments.MaxLength.Normal");
		this.whipLengthFullMoon = getConfig().getInt("Abilities.Water.WaterArms.Whip.NightAugments.MaxLength.FullMoon");
		this.initLength = getConfig().getInt("Abilities.Water.WaterArms.Arms.InitialLength");
		this.punchLength = getConfig().getInt("Abilities.Water.WaterArms.Whip.Punch.MaxLength");
		this.punchLengthNight = getConfig().getInt("Abilities.Water.WaterArms.Whip.Punch.NightAugments.MaxLength.Normal");
		this.punchLengthFullMoon = getConfig().getInt("Abilities.Water.WaterArms.Whip.Punch.NightAugments.MaxLength.FullMoon");
		this.activeLength = this.initLength;
		this.whipSpeed = 1;
		this.grabDuration = getConfig().getLong("Abilities.Water.WaterArms.Whip.Grab.Duration");
		this.pullMultiplier = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Pull.Multiplier");
		this.punchDamage = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Punch.Damage");

		switch (ability) {
			case PULL:
				this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Pull");
				break;
			case PUNCH:
				this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Punch");
				break;
			case GRAPPLE:
				this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Grapple");
				break;
			case GRAB:
				this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Grab");
				break;
			default:
				this.usageCooldown = 200;

		}
        // A held target belongs to its original arm until released, thrown or interrupted.
        if (ability == Whip.GRAB && getAbilities(player, WaterArmsWhip.class).stream().anyMatch(w -> w.grabbed)) return;

		if (this.ability.equals(Whip.PUNCH)) {
			this.whipLength = this.punchLength;
		}
		this.createInstance();
	}

	private void createInstance() {
		waterArms = getAbility(player, WaterArms.class);
		if (!ownsArm() || waterArms.exhausted()) return;
		if (!waterArms.isFullSource()) whipLength = whipLengthWeak;
		if (whipLength <= 0) return;
		int slot = player.getInventory().getHeldItemSlot();
		arm = waterArms.availableHand(ability != Whip.GRAPPLE);
		if (arm == null) return;
		waterArms.setBusy(arm, true);
		reserved = true;
		start(false);
		if (!isStarted() || !ownsArm() || waterArms.exhausted() || player.getInventory().getHeldItemSlot() != slot
				|| !player.hasPermission("bending.ability.WaterArms." + ability.name())
				|| !bPlayer.canBendIgnoreBindsCooldowns(waterArms)
				|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			if (!isRemoved()) remove();
			return;
		}
		committed = true;
		time = System.currentTimeMillis() + grabDuration;
		playerHealth = player.getHealth();
		waterArms.setActiveArm(arm);
		waterArms.setMaxUses(waterArms.getMaxUses() - 1);
		if (ability == Whip.GRAPPLE) {
			grapple = ArmAnchor.aim(waterArms, false, whipLength);
			activeLength = 0;
		}
		if (usageCooldownEnabled) bPlayer.addCooldown("WaterArms_" + arm.name(), usageCooldown);
	}

	@Override
	public void progress() {
		if (!ownsArm()) {
			this.remove();
			return;
		} else if (this.player.isDead() || !this.player.isOnline()) {
			this.remove();
			return;
		}
		if (!MultiAbilityManager.hasMultiAbilityBound(this.player, "WaterArms")) {
			this.remove();
			return;
		}

		if (ability == Whip.GRAPPLE && grapple != null) {
			if (!grapple.valid(waterArms, arm)) {
				remove();
				return;
			}
			activeLength += Math.max(1, whipSpeed);
			if (grapple.render(waterArms, arm, activeLength)) {
				grappled = waterArms.latchGrapple(arm, grapple);
				if (grappled) reserved = false; // The anchor owns the hand until detached.
				remove();
			}
			return;
		}
		if (this.activeLength < this.whipLength && !this.reverting) {
			this.activeLength += this.whipSpeed;
		} else if (this.activeLength > this.initLength) {
			if (!this.grabbed) {
				this.activeLength -= this.whipSpeed;
			}
		} else {
			this.remove();
			return;
		}

		if (this.activeLength >= this.whipLength && !this.grabbed) {
			this.reverting = true;
		}

		if (this.grabbed && !canKeepGrab()) releaseGrab();

		this.end = null;
		this.useArm();
		if (this.grabbed && !isRemoved()) {
			if (this.end == null) releaseGrab();
			else this.dragEntity(this.end);
		}
	}

	private boolean ownsArm() {
		return !closing && !isRemoved() && waterArms != null && !waterArms.isRemoved()
				&& getAbility(player, WaterArms.class) == waterArms && waterArms.hasFormedFreezeArms();
	}

	private boolean legalTarget(LivingEntity target) {
		if (!ownsArm() || target == null || target == player || !target.isValid() || target.isDead()
				|| target instanceof org.bukkit.entity.ArmorStand || target.hasMetadata("BendingImmunity")
				|| target.getWorld() != player.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return false;
		if (target instanceof Player other) {
			return other.isOnline() && player.canSee(other) && player.getWorld().getPVP()
					&& other.getGameMode() != org.bukkit.GameMode.SPECTATOR && other.getGameMode() != org.bukkit.GameMode.CREATIVE
					&& !Commands.invincible.contains(other.getName()) && !BendingBoardManager.isTeammate(player, other);
		}
		return true;
	}

	private boolean move(LivingEntity target, Vector velocity) {
		return ownsArm() && (target == player || legalTarget(target)) &&
				GeneralMethods.trySetVelocity(this, target, velocity, (entity, actual) ->
						entity == target && ownsArm() && (target == player || legalTarget(target))
								&& waterArms.allowedMovement(target, actual));
	}

	private boolean canKeepGrab() {
		return grabbed && legalTarget(grabbedEntity) && GRABBED_ENTITIES.get(grabbedEntity) == this
				&& player.getHealth() >= playerHealth
				&& getCurrentTick() - grabbedTick <= Math.clamp(Math.round(grabDuration / 50.0), 0L, 1200L)
				&& player.getEyeLocation().distanceSquared(grabbedEntity.getEyeLocation()) <= (double) whipLength * whipLength
				&& !GeneralMethods.isObstructed(player.getEyeLocation(), grabbedEntity.getEyeLocation());
	}

	private void releaseGrab() {
		if (grabbedEntity != null) GRABBED_ENTITIES.remove(grabbedEntity, this);
		grabbed = false;
		reverting = true;
	}

	private boolean canPlaceBlock(final Block block) {
		if (!isTransparent(this.player, block) && !(isWater(block) && TempBlock.isTempBlock(block))) {
			return false;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
				|| TempBlock.isTempBlock(block) && TempBlock.get(block).getAbility().orElse(null) != waterArms) {
			return false;
		}
		return true;
	}

	private void useArm() {
		if (this.arm == Arm.LEFT ? this.waterArms.displayLeftArm() : this.waterArms.displayRightArm()) {
			Location l1 = null;

			if (this.arm.equals(Arm.LEFT)) {
				l1 = this.waterArms.getLeftArmEnd().clone();
			} else {
				l1 = this.waterArms.getRightArmEnd().clone();
			}

			final Vector dir = this.player.getLocation().getDirection().clone();
			for (int i = 1; i <= this.activeLength && ownsArm(); i++) {
				final Location l2 = l1.clone().add(dir.normalize().multiply(i));

                if (!loaded(l2) || GeneralMethods.isRegionProtectedFromBuild(this, l2) || AirShield.blocksAttack(this, l2)) {
                    this.releaseGrab();
                    this.reverting = true;
                    break;
                }
                if (!this.canPlaceBlock(l2.getBlock())) {
					if (l2.getBlock().getType() != Material.BARRIER) {
						this.grappled = true;
					}
					this.reverting = true;
					this.performAction(l2);
					break;
				}

				final int j = Math.clamp((int) Math.ceil(8 / Math.cbrt(i)), 1, 7);
				this.waterArms.addToArm(l2.getBlock(), this.arm);
				this.waterArms.addBlock(l2.getBlock(), GeneralMethods.getWaterData(j), 40);

				if (i == this.activeLength) {
					this.end = l2.clone();
					if (this.arm == Arm.LEFT) {
						this.end = GeneralMethods.getRightSide(this.end, 1);
					} else {
						this.end = GeneralMethods.getLeftSide(this.end, 1);
					}

                    if (!loaded(this.end) || GeneralMethods.isRegionProtectedFromBuild(this, this.end) || AirShield.blocksAttack(this, this.end)) {
                        this.releaseGrab();
                        this.reverting = true;
                        break;
                    }
                    if (!this.canPlaceBlock(this.end.getBlock())) {
						if (this.end.getBlock().getType() != Material.BARRIER) {
							this.grappled = true;
						}
						this.reverting = true;
						this.performAction(this.end);
						break;
					}

					this.waterArms.addToArm(this.end.getBlock(), this.arm);
					this.waterArms.addBlock(this.end.getBlock(), GeneralMethods.getWaterData(5), 40);
					this.performAction(this.end);
				} else {
					this.performAction(l2);
				}
			}
		}
	}

	private boolean loaded(Location point) {
        return point.getWorld() == player.getWorld() && point.getBlockY() >= point.getWorld().getMinHeight()
                && point.getBlockY() < point.getWorld().getMaxHeight()
                && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

	private void performAction(final Location location) {
		if (!ownsArm()) return;
		if (ability == Whip.GRAPPLE) return;
		if (grabbedEntity != null || reverting && grappled) return;
		final Location root = arm == Arm.LEFT ? waterArms.getLeftArmEnd() : waterArms.getRightArmEnd();
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(location, 2)) {
			if (!(entity instanceof LivingEntity target) || touched.contains(target.getUniqueId()) || !legalTarget(target)) continue;
			Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
			if (GeneralMethods.isRegionProtectedFromBuild(this, center) || GeneralMethods.isObstructed(location, center)) continue;
			touched.add(target.getUniqueId());
			switch (ability) {
				case PULL -> move(target, root.toVector().subtract(target.getLocation().toVector()).multiply(pullMultiplier));
				case PUNCH -> {
					if (DamageHandler.damageEntityConfirmed(target, punchDamage, this)) {
						hasDamaged = true;
						move(target, target.getLocation().toVector().subtract(root.toVector()).multiply(.15));
					}
				}
				case GRAB -> {
					if (GRABBED_ENTITIES.putIfAbsent(target, this) != null) continue;
					grabbedEntity = target;
					grabbed = true;
					reverting = true;
					grabbedTick = getCurrentTick();
					playerHealth = player.getHealth();
					grabHold = center;
					grabDistance = Math.max(1, player.getEyeLocation().distance(center));
					return;
				}
				default -> { }
			}
			if (!ownsArm()) return;
		}
	}

	private void dragEntity(final Location location) {
		if (!canKeepGrab() || grabHold == null) {
			releaseGrab();
			return;
		}
		if (player.getInventory().getHeldItemSlot() == 3) {
			Location eye = player.getEyeLocation();
			grabHold = eye.clone().add(eye.getDirection().multiply(grabDistance));
		}
		Vector pull = grabHold.toVector().subtract(grabbedEntity.getBoundingBox().getCenter());
		if (move(grabbedEntity, pull.lengthSquared() > .25 ? pull.normalize().multiply(.65) : new Vector())
				&& canKeepGrab()) grabbedEntity.setFallDistance(0);
	}

	static void throwHeldTarget(Player player) {
        WaterArmsWhip whip = getAbilities(player, WaterArmsWhip.class).stream()
                .filter(w -> w.grabbed && w.ownsArm()).findFirst().orElse(null);
        if (whip == null || !whip.grabbed || whip.grabbedEntity == null) return;
        LivingEntity target = whip.grabbedEntity;
        boolean eligible = whip.canKeepGrab();
        whip.releaseGrab();
        if (eligible) whip.move(target, player.getEyeLocation().getDirection().multiply(1.2));
    }
	public static void checkValidEntities() {
		GRABBED_ENTITIES.entrySet().removeIf(entry -> !entry.getValue().ownsArm() || !entry.getValue().grabbed || entry.getValue().grabbedEntity != entry.getKey());
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		releaseGrab();
		if (reserved) {
			reserved = false;
			waterArms.setBusy(arm, false);
		}
		if (committed && waterArms.hasFormedFreezeArms() && player.isOnline()) {
			if (hasDamaged) {
				waterArms.setMaxPunches(Math.max(0, waterArms.getMaxPunches() - 1));
				ActionBar.sendActionBar(Element.WATER.getSubColor() + "Punches Left: " + waterArms.getMaxPunches(), player);
			} else {
				ActionBar.sendActionBar(Element.WATER.getSubColor() + "Uses Left: " + waterArms.getMaxUses(), player);
			}
		}
		super.remove();
	}

	public static void progressAllCleanup() {
		checkValidEntities();
	}

	public static void removeAllCleanup() {
		GRABBED_ENTITIES.clear();
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

	@Override
	public String getName() {
		return "WaterArmsWhip";
	}

	@Override
	public Location getLocation() {
		return this.end;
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

	public boolean isReverting() {
		return this.reverting;
	}

	public void setReverting(final boolean reverting) {
		this.reverting = reverting;
	}

	public boolean isHasDamaged() {
		return this.hasDamaged;
	}

	public void setHasDamaged(final boolean hasDamaged) {
		this.hasDamaged = hasDamaged;
	}

	public boolean isGrappled() {
		return this.grappled;
	}

	public void setGrappled(final boolean grappled) {
		this.grappled = grappled;
	}

	public boolean isGrabbed() {
		return this.grabbed;
	}

	public void setGrabbed(final boolean grabbed) {
		this.grabbed = grabbed;
	}

	public boolean isGrappleRespectRegions() {
		return this.grappleRespectRegions;
	}

	public void setGrappleRespectRegions(final boolean grappleRespectRegions) {
		this.grappleRespectRegions = grappleRespectRegions;
	}

	public boolean isUsageCooldownEnabled() {
		return this.usageCooldownEnabled;
	}

	public void setUsageCooldownEnabled(final boolean usageCooldownEnabled) {
		this.usageCooldownEnabled = usageCooldownEnabled;
	}

	public int getWhipLength() {
		return this.whipLength;
	}

	public void setWhipLength(final int whipLength) {
		this.whipLength = whipLength;
	}

	public int getWhipLengthWeak() {
		return this.whipLengthWeak;
	}

	public void setWhipLengthWeak(final int whipLengthWeak) {
		this.whipLengthWeak = whipLengthWeak;
	}

	public int getWhipLengthNight() {
		return this.whipLengthNight;
	}

	public void setWhipLengthNight(final int whipLengthNight) {
		this.whipLengthNight = whipLengthNight;
	}

	public int getWhipLengthFullMoon() {
		return this.whipLengthFullMoon;
	}

	public void setWhipLengthFullMoon(final int whipLengthFullMoon) {
		this.whipLengthFullMoon = whipLengthFullMoon;
	}

	public int getInitLength() {
		return this.initLength;
	}

	public void setInitLength(final int initLength) {
		this.initLength = initLength;
	}

	public int getPunchLength() {
		return this.punchLength;
	}

	public void setPunchLength(final int punchLength) {
		this.punchLength = punchLength;
	}

	public int getPunchLengthNight() {
		return this.punchLengthNight;
	}

	public void setPunchLengthNight(final int punchLengthNight) {
		this.punchLengthNight = punchLengthNight;
	}

	public int getPunchLengthFullMoon() {
		return this.punchLengthFullMoon;
	}

	public void setPunchLengthFullMoon(final int punchLengthFullMoon) {
		this.punchLengthFullMoon = punchLengthFullMoon;
	}

	public int getActiveLength() {
		return this.activeLength;
	}

	public void setActiveLength(final int activeLength) {
		this.activeLength = activeLength;
	}

	public int getWhipSpeed() {
		return this.whipSpeed;
	}

	public void setWhipSpeed(final int whipSpeed) {
		this.whipSpeed = whipSpeed;
	}

	public long getGrabDuration() {
		return this.grabDuration;
	}

	public void setGrabDuration(final long grabDuration) {
		this.grabDuration = grabDuration;
	}

	public long getUsageCooldown() {
		return this.usageCooldown;
	}

	public void setUsageCooldown(final long usageCooldown) {
		this.usageCooldown = usageCooldown;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public double getPullMultiplier() {
		return this.pullMultiplier;
	}

	public void setPullMultiplier(final double pullMultiplier) {
		this.pullMultiplier = pullMultiplier;
	}

	public double getPunchDamage() {
		return this.punchDamage;
	}

	public void setPunchDamage(final double punchDamage) {
		this.punchDamage = punchDamage;
	}

	public double getPlayerHealth() {
		return this.playerHealth;
	}

	public void setPlayerHealth(final double playerHealth) {
		this.playerHealth = playerHealth;
	}

	public Arm getArm() {
		return this.arm;
	}

	public void setArm(final Arm arm) {
		this.arm = arm;
	}

	public Whip getAbility() {
		return this.ability;
	}

	public void setAbility(final Whip ability) {
		this.ability = ability;
	}

	public LivingEntity getGrabbedEntity() {
		return this.grabbedEntity;
	}

	public void setGrabbedEntity(final LivingEntity grabbedEntity) {
		this.grabbedEntity = grabbedEntity;
	}

	public Location getEnd() {
		return this.end;
	}

	public void setEnd(final Location end) {
		this.end = end;
	}

	public WaterArms getWaterArms() {
		return this.waterArms;
	}

	public void setWaterArms(final WaterArms waterArms) {
		this.waterArms = waterArms;
	}

	public static HashMap<LivingEntity, WaterArmsWhip> getGrabbedEntities() {
		return GRABBED_ENTITIES;
	}

}
