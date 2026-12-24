package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.firebending.lightning.LightningSpan;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip.Whip;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.util.DynamicSources;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class WaterArms extends WaterAbility {

	/**
	 * Arm Enum value for deciding which arm is being used.
	 */
	public enum Arm {
		RIGHT, LEFT;
	}

	private boolean cooldownLeft;
	private boolean cooldownRight;
	private boolean borrowedBottle;
    private boolean borrowedRecovered;
    private Block selectedSource;
	private WaterSourceVolume.Selection selectedSourceData;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
	private boolean gathering;
	private boolean committed;
	private Object overlay;
    private boolean formed;
    private final java.util.EnumMap<Arm, ArmAnchor> anchors = new java.util.EnumMap<>(Arm.class);

	private boolean fullSource; // used to determine whip length in WaterArmsWhip.
	private boolean leftArmConsumed;
	private boolean rightArmConsumed;
	@Attribute("CanUsePlantSource")
	private boolean canUsePlantSource;
	@Attribute("CanLightningStrikeArms")
	private boolean lightningEnabled;
	@Attribute("LightningOneHitKO")
	private boolean lightningKill;
	private int lengthReduction;
	@Attribute("InitialLength")
	private int initLength;
	@Attribute(Attribute.SELECT_RANGE)
	private int sourceGrabRange;
	@Attribute("MaxPunches")
	private int maxPunches;
	@Attribute("MaxIceBlasts")
	private int maxIceBlasts;
	@Attribute("MaxUses") @DayNightFactor
	private int maxUses;
	private int selectedSlot;
	private int freezeSlot;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long sneakPunchUntil;
	private long lastClickTime; // Legacy API timestamp. The cancellation window uses server ticks.
	private final int boundSlot;
	@Attribute("LightningDamage")
	private double lightningDamage;
	private World world;
	private String sneakMsg;
	private Arm activeArm;
	private List<Block> right, left;
	private final ArmFrame frame = new ArmFrame();
	private boolean detached;
	private boolean recoveryStarted;
	private final java.util.EnumMap<Arm, Long> readyAt = new java.util.EnumMap<>(Arm.class);
	WaterArmsWhip focusedGrab;
	boolean moving;

	public WaterArms(final Player player) {
		super(player);
		boundSlot = player.getInventory().getHeldItemSlot();

		this.fullSource = true;
		this.leftArmConsumed = false;
		this.rightArmConsumed = false;
		this.canUsePlantSource = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.AllowPlantSource");
		this.lightningEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Lightning.Enabled");
		this.lightningKill = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Lightning.KillUser");
		this.initLength = getConfig().getInt("Abilities.Water.WaterArms.Arms.InitialLength");
		this.sourceGrabRange = getConfig().getInt("Abilities.Water.WaterArms.Arms.SourceGrabRange");
		this.maxPunches = getConfig().getInt("Abilities.Water.WaterArms.Arms.MaxAttacks");
		this.maxIceBlasts = getConfig().getInt("Abilities.Water.WaterArms.Arms.MaxIceShots");
		this.maxUses = getConfig().getInt("Abilities.Water.WaterArms.Arms.MaxAlternateUsage");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldown");
		this.lightningDamage = getConfig().getDouble("Abilities.Water.WaterArms.Arms.Lightning.Damage");
		this.sneakMsg = ConfigManager.languageConfig.get().getString("Abilities.Water.WaterArms.SneakMessage");
		this.lengthReduction = 0;
		this.selectedSlot = 0;
		this.freezeSlot = 4;
		this.world = player.getWorld();
		this.activeArm = Arm.RIGHT;
		this.right = new ArrayList<>();
		this.left = new ArrayList<>();
		

		final WaterArms oldArms = active(player);

		if (oldArms != null) {
            if (!oldArms.hasFormedFreezeArms() || !oldArms.bPlayer.canBendIgnoreBindsCooldowns(oldArms)
                    || GeneralMethods.isRegionProtectedFromBuild(oldArms, player.getLocation())) return;
			if (player.isSneaking()) {
				oldArms.prepareCancel();
			} else {
				final int modeSlot = player.getInventory().getHeldItemSlot();
				if (oldArms.exhausted() && modeSlot != 7) return;
				// Retire our solid tips before tracing a shot or switching straight to a whip.
				oldArms.frame.thawTips();
				switch (modeSlot) {
					case 0:
						if (player.hasPermission("bending.ability.WaterArms.Pull")) {
							new WaterArmsWhip(player, Whip.PULL);
						}
						break;
					case 1:
						if (player.hasPermission("bending.ability.WaterArms.Punch")) {
							new WaterArmsWhip(player, Whip.PUNCH);
						}
						break;
					case 2:
						if (player.hasPermission("bending.ability.WaterArms.Grapple")) {
							new WaterArmsWhip(player, Whip.GRAPPLE);
						}
						break;
					case 3:
						if (player.hasPermission("bending.ability.WaterArms.Grab")) {
							new WaterArmsWhip(player, Whip.GRAB);
						}
						break;
					case 4:
						if (player.hasPermission("bending.ability.WaterArms.Freeze") && this.bPlayer.canIcebend()) {
							new WaterArmsFreeze(player);
						}
						break;
					case 5:
						if (player.hasPermission("bending.ability.WaterArms.Spear")) {
							if (this.bPlayer.canIcebend()) {
								new WaterArmsSpear(player, true);
							} else {
								new WaterArmsSpear(player, false);
							}
						}
						break;
                    case 6:
                        if (player.hasPermission("bending.ability.WaterArms.Cling")) oldArms.attachCling();
                        break;
                    case 7:
                        if (player.hasPermission("bending.ability.WaterArms.Ending")) oldArms.finishLoadout();
                        break;
					default:
						break;
				}
			}
			return;
		}

		if (bPlayer == null || !STARTING.add(player.getUniqueId())) return;
		try {
			if (!bPlayer.canBend(this) || MultiAbilityManager.hasMultiAbilityBound(player)) return;
			borrowedRecovered = WaterSourceVolume.hasRecovered(this);
			selectedSource = borrowedRecovered ? null : WaterSourceVolume.followUp(this,
					com.projectsevenhavens.util.BlockSource.recentWater(player, sourceGrabRange, canUsePlantSource),
					sourceGrabRange, WaterSourceVolume.LARGE_DRAW_UNITS, cell -> canUsePlantSource || !isPlantSource(cell.getType()));
			if (selectedSource == null) {
				if (!WaterSourceVolume.selectPortable(this)) {
					if (canUsePlantSource) WaterSourceVolume.missingSource(this, sourceGrabRange);
					else WaterSourceVolume.shortDraw(this, null);
					return;
				}
			} else {
				selectedSourceData = WaterSourceVolume.Selection.capture(selectedSource);
				if (GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation())
						|| !WaterSourceVolume.canSelect(this, selectedSource, WaterSourceVolume.LARGE_DRAW_UNITS)
						|| !selectedSourceData.matches(selectedSource)) return;
			}
			start(false);
		} finally {
			STARTING.remove(player.getUniqueId());
			if (!isStarted()) WaterSourceVolume.releasePortable(this);
		}
    }

	/** A prior pair of launched spears retains its owner, never the active hotbar. */
	public static WaterArms active(Player player) {
		for (WaterArms arms : getAbilities(player, WaterArms.class)) {
			if (arms.player == player && !arms.detached && !arms.isRemoved()) return arms;
		}
		return null;
	}

	private void beginRecovery() {
		if (recoveryStarted || !committed || !player.isOnline() || bPlayer != BendingPlayer.getBendingPlayer(player)) return;
		recoveryStarted = true;
		bPlayer.addCooldown("WaterArms", cooldown);
	}

	public static void bindingChanged(Player player, int slot) {
        WaterArms arms = active(player);
		if (arms != null && !arms.detached && arms.boundSlot + 1 == slot) arms.remove();
    }

	public static void slotChanged(Player player, int newSlot) {
		WaterArms arms = active(player);
		if (arms != null && !arms.formed && arms.boundSlot != newSlot
				&& !MultiAbilityManager.hasMultiAbilityBound(player)) arms.remove();
	}

	private boolean ownsGathering(boolean withOverlay) {
		return !isRemoved() && !formed && player.isOnline() && !player.isDead() && player.getWorld() == world
				&& bPlayer == BendingPlayer.getBendingPlayer(player) && active(player) == this
				&& (withOverlay ? ownsOverlay() : !MultiAbilityManager.hasMultiAbilityBound(player)
						&& player.getInventory().getHeldItemSlot() == boundSlot
						&& getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()));
	}

	// PlantRegrowth has staged the dried cells before invoking this callback. It
	// verifies their state and rolls back the entire draw if payment is refused.
	private boolean pay(boolean finite) {
		if (committed || !ownsGathering(true) || !bPlayer.canBendIgnoreBinds(this)
				|| !bPlayer.hasElement(Element.WATER) || !bPlayer.isToggled()
				|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return false;
		if (selectedSource != null && (!loaded(selectedSource.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation())
				|| !finite && !selectedSourceData.matches(selectedSource))) return false;
		return ownsGathering(true) && Stamina.spend(this, false) && ownsGathering(true);
	}

	@Override public boolean consumesSustainedStamina() { return committed && !(leftArmConsumed && rightArmConsumed); }

	private boolean draw() {
		if (committed || !ownsGathering(true) || !supplyAvailable()) return false;
		if (selectedSource == null) {
			fullSource = false;
			committed = WaterSourceVolume.usePortable(this, () -> pay(false));
			borrowedBottle = committed && !borrowedRecovered;
		} else {
			boolean finite = WaterSourceVolume.isFinite(this, selectedSource);
			fullSource = !(isPlantSource(selectedSource.getType()) || isSnow(selectedSource));
			committed = WaterSourceVolume.draw(this, selectedSource, WaterSourceVolume.LARGE_DRAW_UNITS, () -> pay(finite));
		}
		return committed && ownsGathering(true);
	}

	private boolean ownsOverlay() {
		var original = MultiAbilityManager.playerAbilities.get(player);
		return overlay != null && overlay == MultiAbilityManager.getSessionToken(player)
				&& original != null && getName().equalsIgnoreCase(original.get(boundSlot + 1))
				&& MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms");
	}

	private void releaseOverlay() {
		Object installed = overlay;
		overlay = null;
		if (installed != null && installed == MultiAbilityManager.getSessionToken(player)) {
			MultiAbilityManager.unbindMultiAbility(player);
			if (formed && committed && selectedSourceData != null && !MultiAbilityManager.hasMultiAbilityBound(player))
				DynamicSources.restoredDraw(this, boundSlot, selectedSourceData.source(), selectedSourceData.data().getMaterial());
		}
	}

	/** Both spears keep their effects, but the second launch ends mode input immediately. */
	void detachSpentArms() {
		if (!formed || detached || isRemoved() || !leftArmConsumed || !rightArmConsumed) return;
		detached = true;
		frame.clear();
		releaseOverlay();
		beginRecovery();
	}

	boolean hasFormedFreezeArms() {
		return formed && !isRemoved() && this.world == player.getWorld() && getAbilities(player, WaterArms.class).contains(this)
				&& (detached || ownsOverlay());
	}

	@Override
	public void progress() {
		if (gathering || isRemoved()) return;
		if (!formed) {
			gathering = true;
			try {
				progressGathering();
			} finally {
				gathering = false;
			}
			// Render the first arm frame now, before a finite draw's drying pause.
			if (!formed || isRemoved()) return;
		}
		if (!this.world.equals(this.player.getWorld()) || bPlayer != BendingPlayer.getBendingPlayer(player)
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.hasElement(Element.WATER)) {
			this.remove();
			return;
		} else if (!this.bPlayer.isToggled()) {
			this.remove();
			return;
		} else if (!detached && !ownsOverlay()) {
			this.remove();
			return;
		} else if (exhausted() && anchors.isEmpty() && !cooldownLeft && !cooldownRight
				&& !WaterArmsFreeze.hasLaunchedShot(this) && !WaterArmsSpear.inFlight(this)) {
			this.remove();
			return;
		}

		if (leftArmConsumed && rightArmConsumed) {
			detachSpentArms();
			return;
		}
        this.selectedSlot = this.player.getInventory().getHeldItemSlot();
        if (selectedSlot == 7 && player.hasPermission("bending.ability.WaterArms.Ending")) {
            finishLoadout();
            return;
        }
        moving = false;
		for (Arm hand : new Arm[] {Arm.LEFT, Arm.RIGHT}) {
			var anchor = anchors.get(hand);
			if (anchor != null && !anchor.tick(this, hand) && anchors.remove(hand, anchor)) setBusy(hand, false);
			if (isRemoved()) return;
		}
		displayLeftArm();
		displayRightArm();
		frame.flush(this, this);

		if (isRemoved()) return;
		// Resolve each whip against its own visible elbow-to-tip cells, after failed placements are known.
		for (var whip : List.copyOf(getAbilities(player, WaterArmsWhip.class))) {
			if (whip.getWaterArms() == this) whip.contactArm(frame, whip.getArm() == Arm.LEFT ? left : right);
			if (isRemoved()) return;
		}
		if (this.lightningEnabled) {
			this.checkIfZapped();
		}
	}

	private void progressGathering() {
		Location goal = player.getLocation().add(0, 1.2, 0);
		if (!ownsGathering(false) || !bPlayer.canBend(this) || !bPlayer.hasElement(Element.WATER)
				|| !bPlayer.isToggled() || !loaded(goal) || GeneralMethods.isRegionProtectedFromBuild(this, goal)
				|| getRunningTicks() > 200 || !supplyAvailable()) {
			remove();
			return;
		}
		// Bottles and recovered portions are already in hand.
		if (selectedSource != null) {
			// Start just above the source so a long, shallow pull clears the bank of a pool.
			Location start = selectedSource.getLocation().add(.5, 1.1, .5);
			var status = WaterIntake.step(this, selectedSource, start, goal, true);
			if (status == WaterIntake.Status.MOVING) return;
			if (status == WaterIntake.Status.BLOCKED) {
				remove();
				return;
			}
		}
		if (!ownsGathering(false)) {
			remove();
			return;
		}

		// A veto at arrival must leave even a finite patch and the player's stamina untouched.
		try {
			MultiAbilityManager.bindMultiAbility(player, "WaterArms");
			overlay = MultiAbilityManager.getSessionToken(player);
			if (!ownsGathering(true) || !bPlayer.canBendIgnoreBindsCooldowns(this)
					|| !bPlayer.hasElement(Element.WATER) || !bPlayer.isToggled()
					|| GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
					|| !ownsGathering(true) || player.getLocation().add(0, 1.2, 0).distanceSquared(goal) > .25
					|| !draw()) {
				remove();
				return;
			}
			formed = true;
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH, .6F, 1F);
		} finally {
			if (!formed) releaseOverlay();
		}
	}

	private boolean supplyAvailable() {
		if (selectedSource == null) return WaterSourceVolume.available(this);
		return loaded(selectedSource.getLocation()) && !GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation())
				&& selectedSourceData.matches(selectedSource) && isSource(player, selectedSource)
				&& player.getEyeLocation().distanceSquared(selectedSource.getLocation().add(.5, .5, .5)) <= (double) sourceGrabRange * sourceGrabRange;
	}

	@Override public boolean isCollidable() { return hasFormedFreezeArms(); }

    boolean exhausted() {
		return maxUses <= 0 || maxPunches <= 0 || maxIceBlasts <= 0 || leftArmConsumed && rightArmConsumed;
	}

	Location shoulder(Arm hand) {
		return (hand == Arm.LEFT ? GeneralMethods.getLeftSide(GeneralMethods.getBendingPosition(player), 1)
				: GeneralMethods.getRightSide(GeneralMethods.getBendingPosition(player), 1)).add(0, 1.5, 0);
	}

	void setBusy(Arm hand, boolean busy) {
		if (hand == Arm.LEFT) cooldownLeft = busy;
		else cooldownRight = busy;
	}

	void reserveShot(Arm hand) {
		readyAt.put(hand, getCurrentTick() + 4);
	}

	boolean free(Arm hand) {
		if (getCurrentTick() < readyAt.getOrDefault(hand, 0L)) return false;
		return hand == Arm.LEFT ? !leftArmConsumed && !cooldownLeft && !bPlayer.isOnCooldown("WaterArms_LEFT")
				: !rightArmConsumed && !cooldownRight && !bPlayer.isOnCooldown("WaterArms_RIGHT");
	}

	Arm availableHand(boolean needsArmEnd) {
		Arm preferred = activeArm == Arm.LEFT ? Arm.RIGHT : Arm.LEFT;
		for (Arm hand : new Arm[] { preferred, activeArm }) {
			if (free(hand) && (!needsArmEnd || (hand == Arm.LEFT ? displayLeftArm() : displayRightArm()))) return hand;
		}
		return null;
	}

	private void attachCling() {
		if (exhausted()) return;
		Arm hand = availableHand(false);
		if (hand == null) return;
		var anchor = ArmAnchor.aim(this, true, getConfig().getDouble("Abilities.Water.WaterArms.Whip.MaxLength", 12));
		if (anchor == null || !anchor.valid(this, hand) || !free(hand) || exhausted()) return;
		anchors.put(hand, anchor);
		activeArm = hand;
		setBusy(hand, true);
		maxUses--;
	}

	boolean latchGrapple(Arm hand, ArmAnchor anchor) {
		return hasFormedFreezeArms() && anchor.valid(this, hand) && anchors.putIfAbsent(hand, anchor) == null;
	}

	boolean loaded(Location at) {
        return at.getWorld() == world && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    boolean allowedMovement(org.bukkit.entity.LivingEntity subject, org.bukkit.util.Vector motion) {
        if (!Double.isFinite(motion.lengthSquared()) || subject.getWorld() != world || !subject.isValid()
                || subject.isDead() || motion.lengthSquared() > 49 || isRemoved() || !hasFormedFreezeArms()) return false;
        Location from = subject.getLocation();
        int samples = Math.max(1, (int) Math.ceil(motion.length() * 4));
        for (int i = 0; i <= samples; i++) {
            Location feet = from.clone().add(motion.clone().multiply(i / (double) samples));
            Location head = feet.clone().add(0, subject.getEyeHeight(), 0);
            if (!loaded(feet) || !loaded(head) || GeneralMethods.isRegionProtectedFromBuild(this, feet)
                    || GeneralMethods.isRegionProtectedFromBuild(this, head)) return false;
            if (i > 0 && (!feet.getBlock().isPassable() || !head.getBlock().isPassable())) return false;
        }
        return true;
    }

	private boolean canSurrender() {
		return !isRemoved() && hasFormedFreezeArms() && (borrowedRecovered || borrowedBottle)
				&& anchors.isEmpty() && !leftArmConsumed && !rightArmConsumed
				&& !hasAbility(player, WaterArmsWhip.class) && !hasAbility(player, WaterArmsFreeze.class)
				&& !hasAbility(player, WaterArmsSpear.class);
	}

	private void finishLoadout() {
		if (canSurrender()) {
			WaterSourceVolume.recover(this, () -> {
				if (!canSurrender()) return false;
				borrowedBottle = borrowedRecovered = false;
				return true;
			});
		}
		remove();
	}
    public boolean displayRightArm() {
		return display(Arm.RIGHT);
	}

	public boolean displayLeftArm() {
		return display(Arm.LEFT);
	}

	boolean ownsIceTip(Block block) {
		return frame.contains(block) && block.getType() == Material.ICE;
	}

	private boolean iceMode() {
		return (selectedSlot == freezeSlot && player.hasPermission("bending.ability.WaterArms.Freeze")
				|| selectedSlot == 5 && player.hasPermission("bending.ability.WaterArms.Spear")) && bPlayer.canIcebend();
	}

	private boolean display(Arm hand) {
		List<Block> blocks = hand == Arm.LEFT ? left : right;
		blocks.clear();
		if (!hasFormedFreezeArms() || (hand == Arm.LEFT ? leftArmConsumed : rightArmConsumed)) return false;
		Location root = shoulder(hand);
		if (!loaded(root)) return false;
		Location elbow = (hand == Arm.LEFT ? GeneralMethods.getLeftSide(GeneralMethods.getBendingPosition(player), 2)
				: GeneralMethods.getRightSide(GeneralMethods.getBendingPosition(player), 2)).add(0, 1.5, 0);
		Location tip = hand == Arm.LEFT ? getLeftArmEnd() : getRightArmEnd();
		var anchor = anchors.get(hand);
		if (anchor != null) tip = anchor.point();
		else for (var whip : getAbilities(player, WaterArmsWhip.class)) {
			if (whip.getWaterArms() == this && whip.getArm() == hand && !whip.isRemoved() && whip.getEnd() != null)
				tip = whip.getEnd();
		}
		if (!loaded(tip) || !loaded(elbow)) return false;
		frame.add(this, root.getBlock(), GeneralMethods.getWaterData(3));
		frame.line(this, this, elbow, tip, Material.WATER, blocks);
		if (iceMode() && free(hand)) frame.freezeTip(tip.getBlock());
		return !GeneralMethods.isRegionProtectedFromBuild(this, tip)
				&& ArmAnchor.clear(this, root, elbow) && ArmAnchor.clear(this, elbow, tip);
	}

	public void addBlock(final Block block, final BlockData data, final long revertTime) {
		if (hasFormedFreezeArms() && loaded(block.getLocation())) frame.add(this, block, data);
	}

	public Location getRightArmEnd() {
		final Location r1 = GeneralMethods.getRightSide(GeneralMethods.getBendingPosition(this.player), 2).add(0, 1.5, 0);
		return r1.clone().add(GeneralMethods.getBendingPosition(this.player).getDirection().normalize().multiply(Math.clamp(this.initLength, 1, 16)));
	}

	/**
	 * Returns the location of the tip of the left arm assuming it is fully
	 * extended. Use the displayLeftArm() check to see if it is fully extended.
	 *
	 * @return location of the tip of the left arm
	 */
	public Location getLeftArmEnd() {
		final Location l1 = GeneralMethods.getLeftSide(GeneralMethods.getBendingPosition(this.player), 2).add(0, 1.5, 0);
		return l1.clone().add(GeneralMethods.getBendingPosition(this.player).getDirection().normalize().multiply(Math.clamp(this.initLength, 1, 16)));
	}

	private void checkIfZapped() {
		if (!getAbilities(Lightning.class).isEmpty()) checkBolts(List.copyOf(getAbilities(Lightning.class)));
		if (!isRemoved() && !getAbilities(LightningSpan.class).isEmpty()) checkBolts(List.copyOf(getAbilities(LightningSpan.class)));
	}

	private void checkBolts(List<? extends Lightning> bolts) {
		for (Lightning lightning : bolts) {
			Player attacker = lightning.getPlayer();
			if (attacker == null || attacker == player || attacker.getWorld() != world || lightning.isRemoved()
					|| !world.getPVP() || !attacker.canSee(player)
					|| com.projectsevenhavens.board.BendingBoardManager.isTeammate(attacker, player)
					|| GeneralMethods.isRegionProtectedFromBuild(lightning, player.getLocation())) continue;
			for (var arc : lightning.getArcs()) {
				for (Location point : arc.getPoints()) {
					if (!loaded(point) || !frame.contains(point.getBlock())
							|| GeneralMethods.isRegionProtectedFromBuild(lightning, point)) continue;
					if (DamageHandler.damageEntityConfirmed(player, lightningKill ? 60 : lightningDamage, lightning)) {
						world.spawnParticle(Particle.ELECTRIC_SPARK, point, 12, .2, .2, .2, 0);
						remove();
					}
					return;
				}
			}
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		WaterSourceVolume.releasePortable(this);
		anchors.clear();
		super.remove();
		frame.clear();
		for (var whip : List.copyOf(getAbilities(player, WaterArmsWhip.class))) if (whip.getWaterArms() == this) whip.remove();
		for (var shot : List.copyOf(getAbilities(player, WaterArmsFreeze.class))) if (shot.belongsTo(this)) shot.remove();
		for (var spear : List.copyOf(getAbilities(player, WaterArmsSpear.class))) if (spear.getWaterArms() == this) spear.remove();
		releaseOverlay();
		beginRecovery();
		// Only the deliberate Ending mode can surrender an unspent portable draw.
		borrowedBottle = borrowedRecovered = false;
	}

	public void prepareCancel() {
		if (getCurrentTick() < sneakPunchUntil) {
			this.remove();
		} else {
			sneakPunchUntil = getCurrentTick() + 10;
			lastClickTime = System.currentTimeMillis();
			if (player.getInventory().getHeldItemSlot() == 3 && player.hasPermission("bending.ability.WaterArms.Grab"))
				WaterArmsWhip.throwHeldTarget(player);
		}
	}

	public static void progressAllCleanup() {
		WaterArmsWhip.progressAllCleanup();
	}

	public static void removeAllCleanup() {
		WaterArmsSpear.clearLayers();
		WaterArmsWhip.removeAllCleanup();
	}

	public static boolean isUnbreakable(final Block block) {
		if (block.getType().getBlastResistance() >= 9.0F) {
			return true;
		}
		return false;
	}

	public void displayBoundMsg(final int slot) {
		final String name = this.bPlayer.getAbilities().get(slot);
		if (name != null) {
			this.player.sendMessage(this.getElement().getColor() + this.sneakMsg + " " + UiColors.LINK + name);
		}
	}

	/**
	 * Returns the active arm of the player.
	 *
	 * @return {@link Arm} of the player
	 */
	public Arm getActiveArm() {
		return this.activeArm;
	}

	/**
	 * Switches the active arm of a player.
	 */
	public void switchActiveArm() {
		if (this.activeArm.equals(Arm.RIGHT)) {
			this.activeArm = Arm.LEFT;
		} else {
			this.activeArm = Arm.RIGHT;
		}
	}

	/**
	 * Switches to the most suitable arm for the player.
	 *
	 * @return the {@link Arm} that was swapped to
	 */
	public Arm switchPreferredArm() {
		this.switchActiveArm();
		if (this.activeArm.equals(Arm.LEFT)) {
			if (!this.displayLeftArm()) {
				this.switchActiveArm();
			}
		}
		if (this.activeArm.equals(Arm.RIGHT)) {
			if (!this.displayRightArm()) {
				this.switchActiveArm();
			}
		}
		return this.getActiveArm();
	}

	public boolean canDisplayActiveArm() {
		switch (this.activeArm) {
			case LEFT:
				return this.displayLeftArm();
			case RIGHT:
				return this.displayRightArm();
			default:
				return false;
		}
	}

	public Location getActiveArmEnd() {
		switch (this.activeArm) {
			case LEFT:
				return this.getLeftArmEnd();
			case RIGHT:
				return this.getRightArmEnd();
			default:
				return null;
		}
	}

	public Boolean isFullSource() {
		return this.fullSource;
	}

	public boolean getLeftArmConsumed() {
		return this.leftArmConsumed;
	}

	public void setLeftArmConsumed(final boolean consumed) {
		this.leftArmConsumed = consumed;
	}

	public boolean getRightArmConsumed() {
		return this.rightArmConsumed;
	}

	public void setRightArmConsumed(final boolean consumed) {
		this.rightArmConsumed = consumed;
	}

	public Integer getLengthReduction() {
		return this.lengthReduction;
	}

	public void setLengthReduction(final int lengthReduction) {
		this.lengthReduction = lengthReduction;
	}

	public Integer getMaxPunches() {
		return this.maxPunches;
	}

	public void setMaxPunches(final int maxPunches) {
		this.maxPunches = maxPunches;
	}

	public Integer getMaxUses() {
		return this.maxUses;
	}

	public void setMaxUses(final int maxUses) {
		this.maxUses = maxUses;
	}

	public Integer getMaxIceBlasts() {
		return this.maxIceBlasts;
	}

	public void setMaxIceBlasts(final int maxIceBlasts) {
		this.maxIceBlasts = maxIceBlasts;
	}

	public boolean canLightningDamage() {
		return this.lightningEnabled;
	}

	public void setCanLightningDamage(final boolean lightningEnabled) {
		this.lightningEnabled = lightningEnabled;
	}

	public double getLightningDamage() {
		return this.lightningDamage;
	}

	public void setLightningDamage(final double lightningDamage) {
		this.lightningDamage = lightningDamage;
	}

	public boolean isLeftArmCooldown() {
		return this.cooldownLeft;
	}

	public void setLeftArmCooldown(final boolean cooldown) {
		this.cooldownLeft = cooldown;
	}

	public boolean isRightArmCooldown() {
		return this.cooldownRight;
	}

	public void setRightArmCooldown(final boolean cooldown) {
		this.cooldownRight = cooldown;
	}

	public void setActiveArmCooldown(final boolean cooldown) {
		switch (this.activeArm) {
			case LEFT:
				this.setLeftArmCooldown(cooldown);
				return;
			case RIGHT:
				this.setRightArmCooldown(cooldown);
				return;
			default:
				break;
		}
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	@Override
	public String getName() {
		return "WaterArms";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public boolean isCanUsePlantSource() {
		return this.canUsePlantSource;
	}

	public void setCanUsePlantSource(final boolean canUsePlantSource) {
		this.canUsePlantSource = canUsePlantSource;
	}

	public boolean isLightningEnabled() {
		return this.lightningEnabled;
	}

	public void setLightningEnabled(final boolean lightningEnabled) {
		this.lightningEnabled = lightningEnabled;
	}

	public boolean isLightningKill() {
		return this.lightningKill;
	}

	public void setLightningKill(final boolean lightningKill) {
		this.lightningKill = lightningKill;
	}

	public int getInitLength() {
		return this.initLength;
	}

	public void setInitLength(final int initLength) {
		this.initLength = initLength;
	}

	public int getSourceGrabRange() {
		return this.sourceGrabRange;
	}

	public void setSourceGrabRange(final int sourceGrabRange) {
		this.sourceGrabRange = sourceGrabRange;
	}

	public int getSelectedSlot() {
		return this.selectedSlot;
	}

	public void setSelectedSlot(final int selectedSlot) {
		this.selectedSlot = selectedSlot;
	}

	public int getFreezeSlot() {
		return this.freezeSlot;
	}

	public void setFreezeSlot(final int freezeSlot) {
		this.freezeSlot = freezeSlot;
	}

	public long getLastClickTime() {
		return this.lastClickTime;
	}

	public void setLastClickTime(final long lastClickTime) {
		this.lastClickTime = lastClickTime;
		long elapsed = Math.clamp(System.currentTimeMillis() - lastClickTime, 0L, 500L);
		sneakPunchUntil = getCurrentTick() + (500 - elapsed + 49) / 50;
	}

	public World getWorld() {
		return this.world;
	}

	public void setWorld(final World world) {
		this.world = world;
	}

	public String getSneakMsg() {
		return this.sneakMsg;
	}

	public void setSneakMsg(final String sneakMsg) {
		this.sneakMsg = sneakMsg;
	}

	public void setFullSource(final boolean fullSource) {
		this.fullSource = fullSource;
	}

	public void setActiveArm(final Arm activeArm) {
		this.activeArm = activeArm;
	}

	public void addToArm(final Block block, final Arm arm) {
		if (arm.equals(Arm.LEFT)) {
			this.left.add(block);
		} else {
			this.right.add(block);
		}
	}

	public void emitLight(final Location location) {
		if (!getConfig().getBoolean("Properties.Fire.DynamicLight.Enabled")) return;

		int brightness = getConfig().getInt("Properties.Fire.DynamicLight.Brightness");
		long keepAlive = getConfig().getLong("Properties.Fire.DynamicLight.KeepAlive");

		if (brightness < 1 || brightness > 15) {
			throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
		}

		LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return hasFormedFreezeArms() ? ElementalPart.WATER : ElementalPart.NONE;
    }
}
