package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.util.UiColors;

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
	private int grabReach;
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
	private final long[] cadence = {19, -1};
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

	private static final String[] USAGE_KEYS = {"Pull", "Punch", "Grapple", "Grab"};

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
		this.whipSpeed = getConfig().getInt("Abilities.Water.WaterArms.Whip.Speed", BloodTuning.Read_Water_WaterArms_Whip_Speed);
		this.punchPush = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Punch.Push", BloodTuning.Read_Water_WaterArms_Whip_Punch_Push);
		this.grabDuration = getConfig().getLong("Abilities.Water.WaterArms.Whip.Grab.Duration");
		this.pullMultiplier = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Pull.Multiplier");
		this.punchDamage = getConfig().getDouble("Abilities.Water.WaterArms.Whip.Punch.Damage");

		usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown."
				+ USAGE_KEYS[ability.ordinal()]);
		this.createInstance();
	}

	private void createInstance() {
		waterArms = WaterArms.active(player);
		var decision1402 = BloodGate.WaterArmsWhip_createInstance_decision1.observe(ownsArm());
		if (decision1402.probe == 2) decision1402 = decision1402.observe(waterArms.exhausted());
		boolean available = decision1402.accept();
		whipLength = BloodRules.arms_reach(ability.ordinal(), whipLength, punchLength, whipLengthWeak,
				available && !waterArms.isFullSource());
		var gate2956 = BloodGate.WaterArmsWhip_createInstance_gate1.observe(available);
		if (gate2956.probe == 2) gate2956 = gate2956.observe(whipLength <= 0);
		if (gate2956.accept()) return;
		int slot = player.getInventory().getHeldItemSlot();
		arm = waterArms.availableHand(false);
		if (arm == null) return;
		waterArms.setBusy(arm, true);
		reserved = true;
		start(false);
		var gate2957 = BloodGate.WaterArmsWhip_createInstance_gate2.observe(isStarted());
		if (gate2957.probe == 2) gate2957 = gate2957.observe(ownsArm());
		if (gate2957.probe == 3) gate2957 = gate2957.observe(waterArms.exhausted());
		if (gate2957.probe == 4) gate2957 = gate2957.observe(player.getInventory().getHeldItemSlot() != slot);
		if (gate2957.probe == 5) gate2957 = gate2957.observe(player.hasPermission("bending.ability.WaterArms." + ability.name()));
		if (gate2957.probe == 6) gate2957 = gate2957.observe(bPlayer.canBendIgnoreBindsCooldowns(waterArms));
		if (gate2957.probe == 7) gate2957 = gate2957.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (gate2957.accept()) {
			if (!isRemoved()) remove();
			return;
		}
		committed = true;
		int[] draw = new int[5];
		time = BloodRules.limbs_commit(whipLength, initLength, whipSpeed, ability == Whip.GRAB,
				waterArms.getMaxUses(), System.currentTimeMillis(), grabDuration, draw);
		whipLength = draw[0];
		initLength = activeLength = draw[1];
		whipSpeed = draw[2];
		grabReach = draw[3];
		playerHealth = player.getHealth();
		waterArms.setActiveArm(arm);
		waterArms.setMaxUses(draw[4]);
		if (ability == Whip.GRAPPLE) {
			grapple = ArmAnchor.aim(waterArms, false, whipLength);
			end = waterArms.shoulder(arm);
		}
		if (usageCooldownEnabled) bPlayer.addCooldown("WaterArms_" + arm.name(), usageCooldown);
	}

	@Override
	public void progress() {
		var decision1403 = BloodGate.WaterArmsWhip_progress_decision1.observe(ownsArm());
		if (decision1403.probe == 2) decision1403 = decision1403.observe(player.isDead());
		if (decision1403.probe == 3) decision1403 = decision1403.observe(player.isOnline());
		if (decision1403.probe == 4) decision1403 = decision1403.observe(MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms"));
		if (decision1403.probe == 5) decision1403 = decision1403.observe(player.hasPermission("bending.ability.WaterArms." + ability.name()));
		boolean valid = decision1403.accept();
		int[] frame = new int[2];
		int action = BloodRules.arms_whip(valid, grabbed, valid ? ability.ordinal() : -1,
				activeLength, initLength, whipLength, grabReach, whipSpeed, reverting, cadence, frame);
		if (action == 2) {
			end = heldEnd();
			if (end == null) remove();
			else dragEntity(end);
			return;
		}
		if (action == 0) {
			remove();
			return;
		}
		activeLength = frame[0];
		reverting = frame[1] != 0;
		useArm();
	}

	private boolean ownsArm() {
		var policy = BloodGate.WaterArmsWhip_ownsArm;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> closing;
		        case 2 -> isRemoved();
		        case 3 -> waterArms != null;
		        case 4 -> waterArms.isRemoved();
		        case 5 -> WaterArms.active(player) == waterArms;
		        case 6 -> waterArms.hasFormedFreezeArms();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean legalTarget(LivingEntity target) {
		var gate2958 = BloodGate.WaterArmsWhip_legalTarget_gate1.observe(ownsArm());
		if (gate2958.probe == 2) gate2958 = gate2958.observe(target == null);
		if (gate2958.probe == 3) gate2958 = gate2958.observe(target == player);
		if (gate2958.probe == 4) gate2958 = gate2958.observe(target.isValid());
		if (gate2958.probe == 5) gate2958 = gate2958.observe(target.isDead());
		if (gate2958.probe == 6) gate2958 = gate2958.observe(target instanceof org.bukkit.entity.ArmorStand);
		if (gate2958.probe == 7) gate2958 = gate2958.observe(target.hasMetadata("BendingImmunity"));
		if (gate2958.probe == 8) gate2958 = gate2958.observe(target.isInvulnerable());
		if (gate2958.probe == 9) gate2958 = gate2958.observe(BendingBoardManager.isTeammate(player, target));
		if (gate2958.probe == 10) gate2958 = gate2958.observe(target.getWorld() != player.getWorld());
		if (gate2958.probe == 11) gate2958 = gate2958.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
		if (gate2958.probe == 12) gate2958 = gate2958.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (gate2958.accept()) return false;
		if (target instanceof Player other) {
			var decision1404 = BloodGate.WaterArmsWhip_legalTarget_decision1.observe(other.isOnline());
			if (decision1404.probe == 2) decision1404 = decision1404.observe(player.canSee(other));
			if (decision1404.probe == 3) decision1404 = decision1404.observe(player.getWorld().getPVP());
			if (decision1404.probe == 4) decision1404 = decision1404.observe(other.getGameMode() != org.bukkit.GameMode.SPECTATOR);
			if (decision1404.probe == 5) decision1404 = decision1404.observe(other.getGameMode() != org.bukkit.GameMode.CREATIVE);
			if (decision1404.probe == 6) decision1404 = decision1404.observe(Commands.invincible.contains(other.getName()));
			return decision1404.accept();
		}
		return true;
	}

	private boolean move(LivingEntity target, Vector velocity) {
		return ownsArm() && (target == player || legalTarget(target)) &&
				GeneralMethods.trySetVelocity(this, target, velocity, (entity, actual) ->
						entity == target && ownsArm() && (target == player || legalTarget(target))
								&& waterArms.allowedMovement(target, actual)
								&& (ability != Whip.GRAB || target == grabbedEntity && heldEnd() != null));
	}

	private boolean canReachGrab(Location root, Location center) {
		var decision1405 = BloodGate.WaterArmsWhip_canReachGrab_decision1.observe(grabReach > 0);
		if (decision1405.probe == 2) decision1405 = decision1405.observe(root.getWorld() == center.getWorld());
		if (decision1405.probe == 3) decision1405 = decision1405.observe(BloodRules.arms_can_grab(grabReach, root.distanceSquared(center)));
		if (decision1405.probe == 4) decision1405 = decision1405.observe(ArmAnchor.clear(waterArms, root, center));
		if (decision1405.probe == 5) decision1405 = decision1405.observe(ownsArm());
		return decision1405.accept();
	}

	// Both the arm renderer and the whip can progress first. Always sample the current target.
	Location heldEnd() {
		var decision1406 = BloodGate.WaterArmsWhip_heldEnd_decision1.observe(grabbed);
		if (decision1406.probe == 2) decision1406 = decision1406.observe(player.isOnline());
		if (decision1406.probe == 3) decision1406 = decision1406.observe(player.isDead());
		if (decision1406.probe == 4) decision1406 = decision1406.observe(player.hasPermission("bending.ability.WaterArms.Grab"));
		if (decision1406.probe == 5) decision1406 = decision1406.observe(legalTarget(grabbedEntity));
		if (decision1406.probe == 6) decision1406 = decision1406.observe(GRABBED_ENTITIES.get(grabbedEntity) != this);
		if (decision1406.probe == 7) decision1406 = decision1406.observe(BloodRules.limbs_hold(player.getHealth(), playerHealth, getCurrentTick(), grabbedTick, grabDuration));
		if (decision1406.accept()) return null;
		Location center = grabbedEntity.getBoundingBox().getCenter().toLocation(grabbedEntity.getWorld());
		return canReachGrab(waterArms.shoulder(arm), center) ? center : null;
	}

	private static Location limitReach(Location root, Location point, double reach) {
		double[] goal = {point.getX(), point.getY(), point.getZ()};
		if (!BloodRules.limbs_grab(root.getX(), root.getY(), root.getZ(), reach, false, 0, 0, 0, 0, goal)) return point;
		Location capped = root.clone();
		capped.setX(goal[0]);
		capped.setY(goal[1]);
		capped.setZ(goal[2]);
		return capped;
	}

	private void releaseGrab() {
		var effectGate563 = BloodGate.WaterArmsWhip_releaseGrab_effect1.observe(waterArms != null);
		if (effectGate563.probe == 2) effectGate563 = effectGate563.observe(waterArms.focusedGrab == this);
		if (effectGate563.accept()) waterArms.focusedGrab = null;
		if (grabbedEntity != null) GRABBED_ENTITIES.remove(grabbedEntity, this);
		grabbedEntity = null;
		grabHold = null;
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
		boolean grappling = ability == Whip.GRAPPLE;
		boolean anchored = grapple != null;
		int length = activeLength;
		final int batch = 64;
		double[] path = new double[1 + batch * 3];
		int samples = BloodRules.limbs_sweep(direction.getX(), direction.getY(), direction.getZ(),
				length, anchored, grappling, 1, path);
		if (samples < 0) {
			remove();
			return;
		}
		double reach = path[0];
		for (int i = 1; i <= samples && ownsArm(); i++) {
			int at = (i - 1) % batch * 3 + 1;
			var effectGate564 = BloodGate.WaterArmsWhip_useArm_effect1.observe(at == 1);
			if (effectGate564.probe == 2) effectGate564 = effectGate564.observe(i > 1);
			if (effectGate564.accept()) BloodRules.limbs_sweep(direction.getX(), direction.getY(), direction.getZ(),
					length, anchored, grappling, i, path);
			Location next = root.clone();
			var liveBranch762 = BloodGate.WaterArmsWhip_useArm_branch1.observe(grapple == null);
			if (liveBranch762.probe == 2) liveBranch762 = liveBranch762.observe(i == samples);
			if (liveBranch762.accept()) {
				next.setX(player.getLocation().getX());
				next.setZ(player.getLocation().getZ());
			}
			next.add(path[at], path[at + 1], path[at + 2]);
			// Returning the tip to the crosshair adds a sideways offset from the shoulder.
			var liveBranch763 = BloodGate.WaterArmsWhip_useArm_branch2.observe(ability == Whip.GRAB);
			if (liveBranch763.probe == 2) liveBranch763 = liveBranch763.observe(i == samples);
			if (liveBranch763.accept()) next = limitReach(root, next, reach);
			var gate2959 = BloodGate.WaterArmsWhip_useArm_gate1.observe(loaded(next));
			if (gate2959.probe == 2) gate2959 = gate2959.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
			if (gate2959.probe == 3) gate2959 = gate2959.observe(ownsArm());
			if (gate2959.accept()) {
				remove();
				return;
			}
			var gate2960 = BloodGate.WaterArmsWhip_useArm_gate2.observe(next.getBlock().isPassable());
			if (gate2960.probe == 2) gate2960 = gate2960.observe(next.getBlock().getType() != Material.WATER);
			if (gate2960.accept()) {
				int action = BloodRules.lances_grapple(BloodRules.LANCES_OP_WALL, grappling, false, 0);
				if (action == BloodRules.LANCES_OP_ATTACH) {
					var contact = ArmAnchor.contact(waterArms, end, next, whipLength);
					var decision1407 = BloodGate.WaterArmsWhip_useArm_decision1.observe(contact != null);
					if (decision1407.probe == 2) decision1407 = decision1407.observe(waterArms.latchGrapple(arm, contact));
					boolean latched = decision1407.accept();
					action = BloodRules.lances_grapple(action, true, latched, 0);
				}
				if (action == BloodRules.LANCES_OP_KEEP) {
					grappled = true;
					reserved = false;
					remove();
					return;
				}
				if (action == BloodRules.LANCES_OP_RETRACT) reverting = true;
				break;
			}
			if (!ArmAnchor.clear(waterArms, end, next)) {
				remove();
				return;
			}
			var gate2961 = BloodGate.WaterArmsWhip_useArm_gate3.observe(reactAt(next));
			if (gate2961.probe == 2) gate2961 = gate2961.observe(ownsArm());
			if (gate2961.accept()) return;
			end = next;
		}
		if (grapple == null) return;
		int action = BloodRules.lances_grapple(0, true, false, end.distanceSquared(grapple.point()));
		if (action == BloodRules.LANCES_OP_ATTACH) {
			grappled = waterArms.latchGrapple(arm, grapple);
			int result = BloodRules.lances_grapple(action, false, grappled, 0);
			if (result == BloodRules.LANCES_OP_KEEP) reserved = false;
			remove();
		}
	}

	private boolean loaded(Location point) {
		var world = point.getWorld();
		if (world != player.getWorld()) return false;
		long cell = BloodRules.healingtide_cell(point.getBlockX(), point.getBlockY(), point.getBlockZ(),
				world.getMinHeight(), world.getMaxHeight());
		return cell != Integer.MAX_VALUE && world.isChunkLoaded((int) (cell >> 32), (int) cell);
    }

	void contactArm(ArmFrame frame, List<Block> cells) {
		var gate2962 = BloodGate.WaterArmsWhip_contactArm_gate1.observe(ability == Whip.GRAPPLE);
		if (gate2962.probe == 2) gate2962 = gate2962.observe(grabbed);
		if (gate2962.probe == 3) gate2962 = gate2962.observe(end == null);
		if (gate2962.probe == 4) gate2962 = gate2962.observe(ownsArm());
		if (gate2962.probe == 5) gate2962 = gate2962.observe(player.hasPermission("bending.ability.WaterArms." + ability.name()));
		if (gate2962.accept()) return;
		touched.clear();
		Location root = waterArms.shoulder(arm);
		for (Block cell : List.copyOf(cells)) {
			var gate2963 = BloodGate.WaterArmsWhip_contactArm_gate2.observe(grabbed);
			if (gate2963.probe == 2) gate2963 = gate2963.observe(ownsArm());
			if (gate2963.accept()) return;
			var effectGate565 = BloodGate.WaterArmsWhip_contactArm_effect1.observe(frame.contains(cell));
			if (effectGate565.probe == 2) effectGate565 = effectGate565.observe(cell.getType() == Material.WATER);
			if (effectGate565.accept()) performAction(cell, root);
		}
	}

	private void performAction(Block cell, Location root) {
		Location location = cell.getLocation().add(.5, .5, .5);
		for (Entity entity : ProjectileContact.inBlock(this, cell, .5)) {
			if (!(entity instanceof LivingEntity target)) continue;
			var liveBranch764 = BloodGate.WaterArmsWhip_performAction_branch1.observe(touched.contains(target.getUniqueId()));
			if (liveBranch764.probe == 2) liveBranch764 = liveBranch764.observe(legalTarget(target));
			if (liveBranch764.accept()) continue;
			Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
			var gate2964 = BloodGate.WaterArmsWhip_performAction_gate1.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
			if (gate2964.probe == 2) gate2964 = gate2964.observe(ArmAnchor.clear(waterArms, location, center));
			if (gate2964.probe == 3) gate2964 = gate2964.observe(ownsArm());
			if (gate2964.accept()) continue;
			touched.add(target.getUniqueId());
			int action = BloodRules.arms_contact(ability.ordinal(), 0);
			if (action == BloodRules.ARMS_OP_DAMAGE) {
				boolean hit = DamageHandler.damageEntityConfirmed(target, punchDamage, this);
				action = BloodRules.arms_contact(Whip.PUNCH.ordinal(), hit ? 1 : -1);
			}
			switch (action) {
				case 1 -> impulse(target, root, true, pullMultiplier);
				case 2 -> {
					hasDamaged = true;
					impulse(target, root, false, punchPush);
				}
				case BloodRules.ARMS_OP_HOLD -> {
					var gate2965 = BloodGate.WaterArmsWhip_performAction_gate2.observe(canReachGrab(root, center));
					if (gate2965.probe == 2) gate2965 = gate2965.observe(GRABBED_ENTITIES.putIfAbsent(target, this) != null);
					if (gate2965.accept()) continue;
					grabbedEntity = target;
					waterArms.focusedGrab = this;
					end = center;
					grabbed = true;
					reverting = true;
					grabbedTick = getCurrentTick();
					playerHealth = player.getHealth();
					grabHold = center;
					grabDistance = BloodRules.lances_distance(Whip.GRAB.ordinal(), player.getEyeLocation().distanceSquared(center));
					return;
				}
				default -> { }
			}
			if (!ownsArm()) return;
		}
	}

	private void impulse(LivingEntity target, Location root, boolean pull, double amount) {
		Location at = target.getLocation();
		double[] motion = new double[3];
		BloodRules.aqua_impulse(pull, false, amount, root.getX(), root.getY(), root.getZ(),
				at.getX(), at.getY(), at.getZ(), motion);
		move(target, new Vector(motion[0], motion[1], motion[2]));
	}

	private void dragEntity(Location center) {
		boolean ownsFocus = waterArms.focusedGrab == this;
		boolean focused = BloodRules.lances_drag(0, ownsFocus ? player.getInventory().getHeldItemSlot() : -1,
				ownsFocus, false) == BloodRules.LANCES_OP_MOVE;
		Location origin = focused ? GeneralMethods.getBendingEye(player) : grabHold;
		Vector direction = focused ? origin.getDirection() : new Vector();
		Location root = waterArms.shoulder(arm);
		double[] pull = {origin.getX(), origin.getY(), origin.getZ(), 0, 0, 0};
		BloodRules.aqua_drag(focused, grabDistance, direction.getX(), direction.getY(), direction.getZ(),
				root.getX(), root.getY(), root.getZ(), grabReach, center.getX(), center.getY(), center.getZ(), pull);
		if (focused) {
			grabHold = origin.clone();
			grabHold.setX(pull[3]);
			grabHold.setY(pull[4]);
			grabHold.setZ(pull[5]);
		}
		boolean moved = move(grabbedEntity, new Vector(pull[0], pull[1], pull[2]));
		switch (BloodRules.lances_drag(BloodRules.LANCES_OP_MOVE, -1, heldEnd() != null, moved)) {
			case BloodRules.LANCES_OP_END -> remove();
			case BloodRules.LANCES_OP_RELEASE -> grabbedEntity.setFallDistance(0);
		}
	}

	static void throwHeldTarget(Player player) {
		WaterArms arms = WaterArms.active(player);
		WaterArmsWhip whip = arms == null ? null : arms.focusedGrab;
		if (whip == null) return;
		// Consume the input once, but retain ownership through the velocity event for its final validity check.
		arms.focusedGrab = null;
		try {
			if (whip.heldEnd() != null) {
				Vector aim = GeneralMethods.getBendingEye(player).getDirection();
				double[] motion = new double[3];
				BloodRules.aqua_impulse(false, true, 0, aim.getX(), aim.getY(), aim.getZ(), 0, 0, 0, motion);
				whip.move(whip.grabbedEntity, new Vector(motion[0], motion[1], motion[2]));
			}
		} finally {
			whip.remove();
		}
	}
	public static void checkValidEntities() {
		GRABBED_ENTITIES.entrySet().removeIf(entry -> !entry.getValue().ownsArm() || !entry.getValue().grabbed || entry.getValue().grabbedEntity != entry.getKey());
	}

	@Override
	public void remove() {
		var gate2966 = BloodGate.WaterArmsWhip_remove_gate1.observe(closing);
		if (gate2966.probe == 2) gate2966 = gate2966.observe(isRemoved());
		if (gate2966.accept()) return;
		closing = true;
		releaseGrab();
		if (reserved) {
			reserved = false;
			waterArms.setBusy(arm, false);
		}
		var decision1408 = BloodGate.WaterArmsWhip_remove_decision1.observe(committed);
		if (decision1408.probe == 2) decision1408 = decision1408.observe(waterArms.hasFormedFreezeArms());
		if (decision1408.probe == 3) decision1408 = decision1408.observe(player.isOnline());
		boolean valid = decision1408.accept();
		int[] count = new int[1];
		int feedback = BloodRules.arms_whip_result(valid, hasDamaged, valid ? waterArms.getMaxPunches() : 0,
				valid ? waterArms.getMaxUses() : 0, count);
		if (feedback != 0) {
			if (feedback == 2) waterArms.setMaxPunches(count[0]);
			String message = feedback == 2 ? "Punches Left: " : "Uses Left: ";
			ActionBar.sendActionBar(Element.WATER.getColor() + message + UiColors.TITLE + count[0], player);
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
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsWhip.isHiddenAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsWhip.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsWhip.isHarmlessAbility;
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
		var effectGate566 = BloodGate.WaterArmsWhip_setGrabbed_effect1.observe(grabbed);
		if (effectGate566.probe == 2) effectGate566 = effectGate566.observe(this.grabbed);
		if (effectGate566.accept()) remove();
		else this.grabbed = grabbed;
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
		return grabReach > 0 ? grabReach : whipLength;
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
