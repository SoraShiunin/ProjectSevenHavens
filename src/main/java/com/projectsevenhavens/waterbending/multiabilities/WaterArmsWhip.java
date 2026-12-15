package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;


import java.util.HashMap;
import java.util.List;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.Material;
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
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
	@Attribute("WhipSpeed")
	private int whipSpeed;
	@Attribute("GrabDuration")
	private long grabDuration;
	@Attribute(Attribute.COOLDOWN)
	private long usageCooldown;
	private long time;
	private double pullMultiplier;
	private double punchPush;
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
		this.whipSpeed = getConfig().getInt("Abilities.Water.WaterArms.Whip.Speed", 1);
		this.punchPush = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Punch.Push", .15);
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
		if (this.ability.equals(Whip.PUNCH)) {
			this.whipLength = this.punchLength;
		}
		this.createInstance();
	}

	private void createInstance() {
		waterArms = WaterArms.active(player);
		if (!ownsArm() || waterArms.exhausted()) return;
		if (!waterArms.isFullSource()) whipLength = whipLengthWeak;
		if (whipLength <= 0) return;
		int slot = player.getInventory().getHeldItemSlot();
		arm = waterArms.availableHand(false);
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
		whipLength = Math.clamp(whipLength, 1, 64);
		initLength = Math.clamp(initLength, 1, Math.min(16, whipLength));
		whipSpeed = Math.clamp(whipSpeed, 1, 8);
		activeLength = initLength;
		time = System.currentTimeMillis() + grabDuration;
		playerHealth = player.getHealth();
		waterArms.setActiveArm(arm);
		waterArms.setMaxUses(waterArms.getMaxUses() - 1);
		if (ability == Whip.GRAPPLE) {
			grapple = ArmAnchor.aim(waterArms, false, whipLength);
			end = waterArms.shoulder(arm);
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

		if (!player.hasPermission("bending.ability.WaterArms." + ability.name())) {
			remove();
			return;
		}
		if (grabbed) {
			if (!canKeepGrab()) remove();
			else {
				end = grabbedEntity.getBoundingBox().getCenter().toLocation(player.getWorld());
				dragEntity(end);
			}
			return;
		}
		int step = cadence.budget(whipSpeed, ability == Whip.GRAPPLE ? WaterPace.UTILITY : WaterPace.ATTACK);
		if (!reverting && activeLength < whipLength) activeLength = Math.min(whipLength, activeLength + step);
		else if (activeLength > initLength) activeLength = Math.max(initLength, activeLength - step);
		else {
			remove();
			return;
		}
		if (activeLength >= whipLength) reverting = true;
		useArm();
	}

	private boolean ownsArm() {
		return !closing && !isRemoved() && waterArms != null && !waterArms.isRemoved()
				&& WaterArms.active(player) == waterArms && waterArms.hasFormedFreezeArms();
	}

	private boolean legalTarget(LivingEntity target) {
		if (!ownsArm() || target == null || target == player || !target.isValid() || target.isDead()
				|| target instanceof org.bukkit.entity.ArmorStand || target.hasMetadata("BendingImmunity")
				|| target.isInvulnerable() || BendingBoardManager.isTeammate(player, target)
				|| target.getWorld() != player.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return false;
		if (target instanceof Player other) {
			return other.isOnline() && player.canSee(other) && player.getWorld().getPVP()
					&& other.getGameMode() != org.bukkit.GameMode.SPECTATOR && other.getGameMode() != org.bukkit.GameMode.CREATIVE
					&& !Commands.invincible.contains(other.getName());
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
				&& waterArms.shoulder(arm).distance(grabbedEntity.getBoundingBox().getCenter().toLocation(player.getWorld()))
						<= getConfig().getDouble("Abilities.Water.WaterArms.Whip.MaxLength", 12)
				&& ArmAnchor.clear(waterArms, waterArms.shoulder(arm), grabbedEntity.getBoundingBox().getCenter().toLocation(player.getWorld()));
	}

	private void releaseGrab() {
		if (waterArms != null && waterArms.focusedGrab == this) waterArms.focusedGrab = null;
		if (grabbedEntity != null) GRABBED_ENTITIES.remove(grabbedEntity, this);
		grabbed = false;
		reverting = true;
	}

	private void useArm() {
		Location root = waterArms.shoulder(arm);
		if (!loaded(root)) {
			remove();
			return;
		}
		end = root;
		Vector direction = grapple == null ? GeneralMethods.getBendingEye(player).getDirection()
				: grapple.point().toVector().subtract(root.toVector());
		if (direction.lengthSquared() < 1e-8) {
			remove();
			return;
		}
		double reach = grapple == null ? activeLength : Math.min(activeLength, direction.length());
		direction.normalize();
		boolean grappling = ability == Whip.GRAPPLE;
		int samples = grappling ? (int) Math.ceil(reach * 5) : activeLength;
		for (int i = 1; i <= samples && ownsArm(); i++) {
			double distance = Math.min(reach, grappling ? i * .2 : i);
			Location next = root.clone();
			if (grapple == null && i == samples) {
				next.setX(player.getLocation().getX());
				next.setZ(player.getLocation().getZ());
			}
			next.add(direction.clone().multiply(distance));
			if (!loaded(next) || GeneralMethods.isRegionProtectedFromBuild(this, next) || !ownsArm()) {
				remove();
				return;
			}
			if (!next.getBlock().isPassable() && next.getBlock().getType() != Material.WATER) {
				if (grappling) {
					var contact = ArmAnchor.contact(waterArms, end, next, whipLength);
					if (contact != null && waterArms.latchGrapple(arm, contact)) {
						grappled = true;
						reserved = false;
						remove();
						return;
					}
				}
				reverting = true;
				break;
			}
			if (!ArmAnchor.clear(waterArms, end, next)) {
				remove();
				return;
			}
			if (reactAt(next) || !ownsArm()) return;
			end = next;
		}
		if (grapple != null && end.distanceSquared(grapple.point()) < 1e-6) {
			grappled = waterArms.latchGrapple(arm, grapple);
			if (grappled) reserved = false;
			remove();
		}
	}

	private boolean loaded(Location point) {
        return point.getWorld() == player.getWorld() && point.getBlockY() >= point.getWorld().getMinHeight()
                && point.getBlockY() < point.getWorld().getMaxHeight()
                && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

	void contactArm(ArmFrame frame, List<Block> cells) {
		if (ability == Whip.GRAPPLE || grabbed || end == null || !ownsArm()
				|| !player.hasPermission("bending.ability.WaterArms." + ability.name())) return;
		touched.clear();
		Location root = waterArms.shoulder(arm);
		for (Block cell : List.copyOf(cells)) {
			if (grabbed || !ownsArm()) return;
			if (frame.contains(cell) && cell.getType() == Material.WATER) performAction(cell, root);
		}
	}

	private void performAction(Block cell, Location root) {
		Location location = cell.getLocation().add(.5, .5, .5);
		for (Entity entity : ProjectileContact.inBlock(this, cell, .5)) {
			if (!(entity instanceof LivingEntity target) || touched.contains(target.getUniqueId()) || !legalTarget(target)) continue;
			Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
			if (GeneralMethods.isRegionProtectedFromBuild(this, center) || !ArmAnchor.clear(waterArms, location, center)
					|| !ownsArm()) continue;
			touched.add(target.getUniqueId());
			switch (ability) {
				case PULL -> move(target, root.toVector().subtract(target.getLocation().toVector()).multiply(WaterPace.ATTACK.scale(pullMultiplier)));
				case PUNCH -> {
					if (DamageHandler.damageEntityConfirmed(target, punchDamage, this)) {
						hasDamaged = true;
						move(target, target.getLocation().toVector().subtract(root.toVector()).multiply(punchPush));
					}
				}
				case GRAB -> {
					if (GRABBED_ENTITIES.putIfAbsent(target, this) != null) continue;
					grabbedEntity = target;
					waterArms.focusedGrab = this;
					end = center;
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
		if (waterArms.focusedGrab == this && player.getInventory().getHeldItemSlot() == 3) {
			Location eye = GeneralMethods.getBendingEye(player);
			grabHold = eye.clone().add(eye.getDirection().multiply(grabDistance));
		}
		Vector pull = grabHold.toVector().subtract(grabbedEntity.getBoundingBox().getCenter());
		if (move(grabbedEntity, pull.lengthSquared() > .25 ? pull.normalize().multiply(WaterPace.ATTACK.scale(.65)) : new Vector())
				&& canKeepGrab()) grabbedEntity.setFallDistance(0);
	}

	static void throwHeldTarget(Player player) {
        WaterArms arms = WaterArms.active(player);
        WaterArmsWhip whip = arms == null ? null : arms.focusedGrab;
        if (whip == null || !whip.grabbed || whip.grabbedEntity == null) return;
        LivingEntity target = whip.grabbedEntity;
        boolean eligible = whip.canKeepGrab();
        whip.releaseGrab();
        if (eligible) whip.move(target, GeneralMethods.getBendingEye(player).getDirection().multiply(WaterPace.ATTACK.scale(1.2)));
        whip.remove();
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
				ActionBar.sendActionBar(Element.WATER.getColor() + "Punches Left: " + UiColors.TITLE + waterArms.getMaxPunches(), player);
			} else {
				ActionBar.sendActionBar(Element.WATER.getColor() + "Uses Left: " + UiColors.TITLE + waterArms.getMaxUses(), player);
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


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WATER;
    }
}
