package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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

	private static final String[] MODES = {"Pull", "Punch", "Grapple", "Grab", "Freeze", "Spear", "Cling", "Ending"};
	private static final Whip[] WHIPS = Whip.values();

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
            var gate2926 = BloodGate.WaterArms_WaterArms_gate1.observe(oldArms.hasFormedFreezeArms());
            if (gate2926.probe == 2) gate2926 = gate2926.observe(oldArms.bPlayer.canBendIgnoreBindsCooldowns(oldArms));
            if (gate2926.probe == 3) gate2926 = gate2926.observe(GeneralMethods.isRegionProtectedFromBuild(oldArms, player.getLocation()));
            if (gate2926.accept()) return;
			boolean sneak = player.isSneaking();
			int modeSlot = BloodRules.aqua_input(sneak, sneak ? 0 : player.getInventory().getHeldItemSlot(),
					oldArms.maxUses, oldArms.maxPunches, oldArms.maxIceBlasts,
					oldArms.leftArmConsumed, oldArms.rightArmConsumed);
			if (modeSlot == -2) {
				oldArms.prepareCancel();
			} else {
				if (modeSlot < 0) return;
				// Retire our solid tips before tracing a shot or switching straight to a whip.
				oldArms.frame.thawTips();
				var decision1378 = BloodGate.WaterArms_WaterArms_decision1.observe(modeSlot < MODES.length);
				if (decision1378.probe == 2) decision1378 = decision1378.observe(player.hasPermission("bending.ability.WaterArms." + MODES[modeSlot]));
				boolean permitted = decision1378.accept();
				var decision1379 = BloodGate.WaterArms_WaterArms_decision2.observe(permitted);
				if (decision1379.probe == 2) decision1379 = decision1379.observe(modeSlot == 4);
				if (decision1379.probe == 3) decision1379 = decision1379.observe(modeSlot == 5);
				if (decision1379.probe == 4) decision1379 = decision1379.observe(bPlayer.canIcebend());
				boolean ice = decision1379.accept();
				int mode = BloodRules.arms_mode(modeSlot, permitted, ice);
				switch (mode) {
					case 0, 1, 2, 3 -> new WaterArmsWhip(player, WHIPS[mode]);
					case BloodRules.ARMS_OP_FREEZE -> new WaterArmsFreeze(player);
					case BloodRules.ARMS_OP_SPEAR -> new WaterArmsSpear(player, ice);
					case BloodRules.ARMS_OP_CLING -> oldArms.attachCling();
					case BloodRules.ARMS_OP_FINISH -> oldArms.finishLoadout();
				}
			}
			return;
		}

		var liveBranch754 = BloodGate.WaterArms_open_branch1.observe(bPlayer == null);
		if (liveBranch754.probe == 2) liveBranch754 = liveBranch754.observe(STARTING.add(player.getUniqueId()));
		if (liveBranch754.accept()) return;
		try {
			var gate2927 = BloodGate.WaterArms_WaterArms_gate2.observe(bPlayer.canBend(this));
			if (gate2927.probe == 2) gate2927 = gate2927.observe(MultiAbilityManager.hasMultiAbilityBound(player));
			if (gate2927.accept()) return;
			borrowedRecovered = WaterSourceVolume.hasRecovered(this);
			int phase = BloodRules.limbcast_source(0, borrowedRecovered, canUsePlantSource);
			while (true) {
				switch (phase) {
					case BloodRules.LIMBCAST_OP_SEARCH -> {
						selectedSource = WaterSourceVolume.followUp(this,
								com.projectsevenhavens.util.BlockSource.recentWater(player, sourceGrabRange, canUsePlantSource),
								sourceGrabRange, WaterSourceVolume.LARGE_DRAW_UNITS, cell -> canUsePlantSource || !isPlantSource(cell.getType()));
						phase = BloodRules.limbcast_source(phase, selectedSource != null, canUsePlantSource);
					}
					case BloodRules.LIMBCAST_OP_PORTABLE ->
							phase = BloodRules.limbcast_source(phase, WaterSourceVolume.selectPortable(this), canUsePlantSource);
					case BloodRules.LIMBCAST_OP_VERIFY -> {
						selectedSourceData = WaterSourceVolume.Selection.capture(selectedSource);
						var decision1380 = BloodGate.WaterArms_WaterArms_decision3.observe(GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation()));
						if (decision1380.probe == 2) decision1380 = decision1380.observe(WaterSourceVolume.canSelect(this, selectedSource, WaterSourceVolume.LARGE_DRAW_UNITS));
						if (decision1380.probe == 3) decision1380 = decision1380.observe(selectedSourceData.matches(selectedSource));
						boolean valid = decision1380.accept();
						phase = BloodRules.limbcast_source(phase, valid, canUsePlantSource);
					}
					case BloodRules.LIMBCAST_OP_MISSING -> { WaterSourceVolume.missingSource(this, sourceGrabRange); return; }
					case BloodRules.LIMBCAST_OP_SHORT -> { WaterSourceVolume.shortDraw(this, null); return; }
					case BloodRules.LIMBCAST_OP_START -> { start(false); return; }
					default -> { return; }
				}
			}
		} finally {
			STARTING.remove(player.getUniqueId());
			if (!isStarted()) WaterSourceVolume.releasePortable(this);
		}
    }

	/** A prior pair of launched spears retains its owner, never the active hotbar. */
	public static WaterArms active(Player player) {
		for (WaterArms arms : getAbilities(player, WaterArms.class)) {
			var gate2928 = BloodGate.WaterArms_active_gate1.observe(arms.player == player);
			if (gate2928.probe == 2) gate2928 = gate2928.observe(arms.detached);
			if (gate2928.probe == 3) gate2928 = gate2928.observe(arms.isRemoved());
			if (gate2928.accept()) return arms;
		}
		return null;
	}

	private void beginRecovery() {
		var gate2929 = BloodGate.WaterArms_beginRecovery_gate1.observe(recoveryStarted);
		if (gate2929.probe == 2) gate2929 = gate2929.observe(committed);
		if (gate2929.probe == 3) gate2929 = gate2929.observe(player.isOnline());
		if (gate2929.probe == 4) gate2929 = gate2929.observe(bPlayer != BendingPlayer.getBendingPlayer(player));
		if (gate2929.accept()) return;
		recoveryStarted = true;
		bPlayer.addCooldown("WaterArms", cooldown);
	}

	public static void bindingChanged(Player player, int slot) {
		WaterArms arms = active(player);
		if (arms != null) arms.checkBinding(true, slot);
	}

	public static void slotChanged(Player player, int newSlot) {
		WaterArms arms = active(player);
		if (arms != null) arms.checkBinding(false, newSlot);
	}

	private void checkBinding(boolean edit, int slot) {
		switch (BloodRules.limbcast_binding(edit, boundSlot, slot, detached, formed)) {
			case 1 -> remove();
			case 2 -> { if (!MultiAbilityManager.hasMultiAbilityBound(player)) remove(); }
		}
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
		var gate2930 = BloodGate.WaterArms_pay_gate1.observe(committed);
		if (gate2930.probe == 2) gate2930 = gate2930.observe(ownsGathering(true));
		if (gate2930.probe == 3) gate2930 = gate2930.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate2930.probe == 4) gate2930 = gate2930.observe(bPlayer.hasElement(Element.WATER));
		if (gate2930.probe == 5) gate2930 = gate2930.observe(bPlayer.isToggled());
		if (gate2930.probe == 6) gate2930 = gate2930.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (gate2930.accept()) return false;
		var gate2931 = BloodGate.WaterArms_pay_gate2.observe(selectedSource != null);
		if (gate2931.probe == 2) gate2931 = gate2931.observe(loaded(selectedSource.getLocation()));
		if (gate2931.probe == 3) gate2931 = gate2931.observe(GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation()));
		if (gate2931.probe == 4) gate2931 = gate2931.observe(finite);
		if (gate2931.probe == 5) gate2931 = gate2931.observe(selectedSourceData.matches(selectedSource));
		if (gate2931.accept()) return false;
		var decision1381 = BloodGate.WaterArms_pay_decision1.observe(ownsGathering(true));
		if (decision1381.probe == 2) decision1381 = decision1381.observe(Stamina.spend(this, false));
		if (decision1381.probe == 3) decision1381 = decision1381.observe(ownsGathering(true));
		return decision1381.accept();
	}

	@Override public boolean consumesSustainedStamina() {
		var policy = BloodGate.WaterArms_consumesSustainedStamina;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> committed;
		        case 2 -> leftArmConsumed;
		        case 3 -> rightArmConsumed;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean draw() {
		var gate2932 = BloodGate.WaterArms_draw_gate1.observe(committed);
		if (gate2932.probe == 2) gate2932 = gate2932.observe(ownsGathering(true));
		if (gate2932.probe == 3) gate2932 = gate2932.observe(supplyAvailable());
		if (gate2932.accept()) return false;
		boolean selected = selectedSource != null;
		var decision1382 = BloodGate.WaterArms_draw_decision1.observe(selected);
		if (decision1382.probe == 2) decision1382 = decision1382.observe(WaterSourceVolume.isFinite(this, selectedSource));
		boolean finite = decision1382.accept();
		var decision1383 = BloodGate.WaterArms_draw_decision2.observe(selected);
		if (decision1383.probe == 2) decision1383 = decision1383.observe(isPlantSource(selectedSource.getType()));
		boolean plant = decision1383.accept();
		int[] plan = new int[3];
		boolean worldSource = BloodRules.arms_draw(selected, finite, plant, selected && !plant && isSnow(selectedSource),
				borrowedRecovered, plan);
		fullSource = plan[0] != 0;
		if (worldSource) {
			committed = WaterSourceVolume.draw(this, selectedSource, WaterSourceVolume.LARGE_DRAW_UNITS, () -> pay(plan[1] != 0));
		} else {
			committed = WaterSourceVolume.usePortable(this, () -> pay(false));
			var decision1384 = BloodGate.WaterArms_draw_decision3.observe(committed);
			if (decision1384.probe == 2) decision1384 = decision1384.observe(plan[2] != 0);
			borrowedBottle = decision1384.accept();
		}
		var decision1385 = BloodGate.WaterArms_draw_decision4.observe(committed);
		if (decision1385.probe == 2) decision1385 = decision1385.observe(ownsGathering(true));
		return decision1385.accept();
	}

	private boolean ownsOverlay() {
		var original = MultiAbilityManager.playerAbilities.get(player);
		var decision1386 = BloodGate.WaterArms_ownsOverlay_decision1.observe(overlay != null);
		if (decision1386.probe == 2) decision1386 = decision1386.observe(overlay == MultiAbilityManager.getSessionToken(player));
		if (decision1386.probe == 3) decision1386 = decision1386.observe(original != null);
		if (decision1386.probe == 4) decision1386 = decision1386.observe(getName().equalsIgnoreCase(original.get(boundSlot + 1)));
		if (decision1386.probe == 5) decision1386 = decision1386.observe(MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms"));
		return decision1386.accept();
	}

	private void releaseOverlay() {
		Object installed = overlay;
		overlay = null;
		var gate2933 = BloodGate.WaterArms_releaseOverlay_gate1.observe(installed != null);
		if (gate2933.probe == 2) gate2933 = gate2933.observe(installed == MultiAbilityManager.getSessionToken(player));
		if (gate2933.accept()) {
			MultiAbilityManager.unbindMultiAbility(player);
			var effectGate552 = BloodGate.WaterArms_releaseOverlay_effect1.observe(formed);
			if (effectGate552.probe == 2) effectGate552 = effectGate552.observe(committed);
			if (effectGate552.probe == 3) effectGate552 = effectGate552.observe(selectedSourceData != null);
			if (effectGate552.probe == 4) effectGate552 = effectGate552.observe(MultiAbilityManager.hasMultiAbilityBound(player));
			if (effectGate552.accept())
				DynamicSources.restoredDraw(this, boundSlot, selectedSourceData.source(), selectedSourceData.data().getMaterial());
		}
	}

	/** Both spears keep their effects, but the second launch ends mode input immediately. */
	void detachSpentArms() {
		retirePair(true);
	}

	boolean hasFormedFreezeArms() {
		var policy = BloodGate.WaterArms_hasFormedFreezeArms;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> formed;
		        case 2 -> isRemoved();
		        case 3 -> this.world == player.getWorld();
		        case 4 -> getAbilities(player, WaterArms.class).contains(this);
		        case 5 -> detached;
		        case 6 -> ownsOverlay();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public void progress() {
		var gate2934 = BloodGate.WaterArms_progress_gate1.observe(gathering);
		if (gate2934.probe == 2) gate2934 = gate2934.observe(isRemoved());
		if (gate2934.accept()) return;
		if (!formed) {
			gathering = true;
			try {
				progressGathering();
			} finally {
				gathering = false;
			}
			// Render the first arm frame now, before a finite draw's drying pause.
			var liveBranch755 = BloodGate.WaterArms_progress_branch1.observe(formed);
			if (liveBranch755.probe == 2) liveBranch755 = liveBranch755.observe(isRemoved());
			if (liveBranch755.accept()) return;
		}
		var decision1387 = BloodGate.WaterArms_progress_decision1.observe(world.equals(player.getWorld()));
		if (decision1387.probe == 2) decision1387 = decision1387.observe(bPlayer == BendingPlayer.getBendingPlayer(player));
		if (decision1387.probe == 3) decision1387 = decision1387.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision1387.probe == 4) decision1387 = decision1387.observe(bPlayer.hasElement(Element.WATER));
		if (decision1387.probe == 5) decision1387 = decision1387.observe(bPlayer.isToggled());
		if (decision1387.probe == 6) decision1387 = decision1387.observe(detached);
		if (decision1387.probe == 7) decision1387 = decision1387.observe(ownsOverlay());
		boolean valid = decision1387.accept();
		int action = BloodRules.arms_tick(valid, maxUses, maxPunches, maxIceBlasts,
				leftArmConsumed, rightArmConsumed, !anchors.isEmpty(), cooldownLeft || cooldownRight);
		if (action == BloodRules.ARMS_OP_PROJECTILES) {
			action = BloodRules.arms_remaining(WaterArmsFreeze.hasLaunchedShot(this) || WaterArmsSpear.inFlight(this),
					leftArmConsumed, rightArmConsumed);
		}
		if (action != BloodRules.ARMS_OP_RENDER) {
			if (action == BloodRules.ARMS_OP_DETACH) detachSpentArms();
			else remove();
			return;
		}
		selectedSlot = player.getInventory().getHeldItemSlot();
		int[] tasks = new int[7];
		int count = BloodRules.limbcast_frame(selectedSlot,
				selectedSlot == 7 && player.hasPermission("bending.ability.WaterArms.Ending"), tasks);
		if (count == 0) { finishLoadout(); return; }
		moving = false;
		for (int i = 0; i < count; i++) {
			switch (tasks[i]) {
				case BloodRules.LIMBCAST_OP_LEFT_ANCHOR, BloodRules.LIMBCAST_OP_RIGHT_ANCHOR -> {
					Arm hand = tasks[i] == BloodRules.LIMBCAST_OP_LEFT_ANCHOR ? Arm.LEFT : Arm.RIGHT;
					ArmAnchor anchor = anchors.get(hand);
					var effectGate553 = BloodGate.WaterArms_progress_effect1.observe(anchor != null);
					if (effectGate553.probe == 2) effectGate553 = effectGate553.observe(anchor.tick(this, hand));
					if (effectGate553.probe == 3) effectGate553 = effectGate553.observe(anchors.remove(hand, anchor));
					if (effectGate553.accept()) setBusy(hand, false);
					if (isRemoved()) return;
				}
				case BloodRules.LIMBCAST_OP_LEFT_ARM -> displayLeftArm();
				case BloodRules.LIMBCAST_OP_RIGHT_ARM -> displayRightArm();
				case BloodRules.LIMBCAST_OP_FLUSH -> {
					frame.flush(this, this);
					if (isRemoved()) return;
				}
				case BloodRules.LIMBCAST_OP_CONTACTS -> {
					for (var whip : List.copyOf(getAbilities(player, WaterArmsWhip.class))) {
						if (whip.getWaterArms() == this) whip.contactArm(frame, whip.getArm() == Arm.LEFT ? left : right);
						if (isRemoved()) return;
					}
				}
				case BloodRules.LIMBCAST_OP_LIGHTNING -> { if (lightningEnabled) checkIfZapped(); }
			}
		}
	}

	private void progressGathering() {
		Location goal = player.getLocation().add(0, 1.2, 0);
		var decision1388 = BloodGate.WaterArms_progressGathering_decision1.observe(ownsGathering(false));
		if (decision1388.probe == 2) decision1388 = decision1388.observe(bPlayer.canBend(this));
		if (decision1388.probe == 3) decision1388 = decision1388.observe(bPlayer.hasElement(Element.WATER));
		if (decision1388.probe == 4) decision1388 = decision1388.observe(bPlayer.isToggled());
		if (decision1388.probe == 5) decision1388 = decision1388.observe(loaded(goal));
		if (decision1388.probe == 6) decision1388 = decision1388.observe(GeneralMethods.isRegionProtectedFromBuild(this, goal));
		boolean valid = decision1388.accept();
		int phase = BloodRules.arms_gather(0, valid, valid ? getRunningTicks() : 0, false, false, 0);
		boolean binding = false;
		try {
			while (true) {
				switch (phase) {
					case 0 -> { return; }
					case BloodRules.ARMS_OP_SUPPLY ->
							phase = BloodRules.arms_gather(phase, supplyAvailable(), 0, selectedSource != null, false, 0);
					case BloodRules.ARMS_OP_APPROACH -> {
						Location start = selectedSource.getLocation().add(.5, 1.1, .5);
						var status = WaterIntake.step(this, selectedSource, start, goal, true);
						phase = BloodRules.arms_gather(phase, status != WaterIntake.Status.BLOCKED, 0, true,
								status == WaterIntake.Status.MOVING, 0);
					}
					case BloodRules.ARMS_OP_OVERLAY -> {
						if (!ownsGathering(false)) { remove(); return; }
						binding = true;
						MultiAbilityManager.bindMultiAbility(player, "WaterArms");
						overlay = MultiAbilityManager.getSessionToken(player);
						var decision1389 = BloodGate.WaterArms_progressGathering_decision2.observe(ownsGathering(true));
						if (decision1389.probe == 2) decision1389 = decision1389.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
						if (decision1389.probe == 3) decision1389 = decision1389.observe(bPlayer.hasElement(Element.WATER));
						if (decision1389.probe == 4) decision1389 = decision1389.observe(bPlayer.isToggled());
						if (decision1389.probe == 5) decision1389 = decision1389.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
						if (decision1389.probe == 6) decision1389 = decision1389.observe(ownsGathering(true));
						boolean allowed = decision1389.accept();
						Location feet = allowed ? player.getLocation() : null;
						var effectGate554 = BloodGate.WaterArms_progressGathering_effect1.observe(allowed);
						if (effectGate554.probe == 2) effectGate554 = effectGate554.observe(feet.getWorld() == null);
						if (effectGate554.probe == 3) effectGate554 = effectGate554.observe(feet.getWorld() != goal.getWorld());
						if (effectGate554.accept()) allowed = false;
						double shift = allowed ? BloodRules.limbcast_shift(feet.getX(), feet.getY(), feet.getZ(),
								goal.getX(), goal.getY(), goal.getZ()) : 0;
						phase = BloodRules.arms_gather(phase, allowed, 0, false, false, shift);
					}
					case BloodRules.ARMS_OP_DRAW -> phase = BloodRules.arms_gather(phase, draw(), 0, false, false, 0);
					case BloodRules.ARMS_OP_FORM -> {
						formed = true;
						com.projectsevenhavens.util.ChatUtil.castStarted(this);
						world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH, .6F, 1F);
						return;
					}
					default -> { remove(); return; }
				}
			}
		} finally {
			var effectGate555 = BloodGate.WaterArms_progressGathering_effect2.observe(binding);
			if (effectGate555.probe == 2) effectGate555 = effectGate555.observe(formed);
			if (effectGate555.accept()) releaseOverlay();
		}
	}

	private boolean supplyAvailable() {
		if (selectedSource == null) return WaterSourceVolume.available(this);
		var gate2935 = BloodGate.WaterArms_supplyAvailable_gate1.observe(loaded(selectedSource.getLocation()));
		if (gate2935.probe == 2) gate2935 = gate2935.observe(GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation()));
		if (gate2935.probe == 3) gate2935 = gate2935.observe(selectedSourceData.matches(selectedSource));
		if (gate2935.probe == 4) gate2935 = gate2935.observe(isSource(player, selectedSource));
		if (gate2935.accept()) return false;
		Location eye = player.getEyeLocation();
		Location source = selectedSource.getLocation();
		if (eye.getWorld() == null || eye.getWorld() != source.getWorld()) return false;
		return BloodRules.limbcast_reach(eye.getX(), eye.getY(), eye.getZ(),
				source.getX(), source.getY(), source.getZ(), sourceGrabRange);
	}

	@Override public boolean isCollidable() { return hasFormedFreezeArms(); }

    boolean exhausted() {
		return (BloodRules.frost_arms(maxUses, maxPunches, maxIceBlasts, leftArmConsumed, rightArmConsumed, false, false) & 2) != 0;
	}

	private record ArmPose(Location base, double[] coordinates) {
		Location at(int index) {
			Location result = base.clone();
			result.setX(coordinates[index]);
			result.setY(coordinates[index + 1]);
			result.setZ(coordinates[index + 2]);
			return result;
		}
	}

	private ArmPose pose(Arm hand) {
		Location base = GeneralMethods.getBendingPosition(player);
		float angle = (float) Math.toRadians(base.getYaw());
		var look = base.getDirection();
		double[] coordinates = new double[9];
		BloodRules.limbs_pose(base.getX(), base.getY(), base.getZ(), Math.cos(angle), Math.sin(angle),
				look.getX(), look.getY(), look.getZ(), hand == Arm.LEFT, initLength, coordinates);
		return new ArmPose(base, coordinates);
	}

	Location shoulder(Arm hand) {
		return pose(hand).at(0);
	}

	void setBusy(Arm hand, boolean busy) {
		if (hand == Arm.LEFT) cooldownLeft = busy;
		else cooldownRight = busy;
	}

	void reserveShot(Arm hand) {
		commitHand(hand, BloodRules.ARMS_OP_FREEZE);
	}

	void commitHand(Arm hand, int mode) {
		int[] state = new int[4];
		long ready = BloodRules.arms_commit(mode, hand == Arm.LEFT, getCurrentTick(), maxUses, maxIceBlasts,
				leftArmConsumed, rightArmConsumed, state);
		if (mode == BloodRules.ARMS_OP_FREEZE) readyAt.put(hand, ready);
		activeArm = hand;
		leftArmConsumed = state[2] != 0;
		rightArmConsumed = state[3] != 0;
		maxUses = state[0];
		maxIceBlasts = state[1];
	}

	boolean free(Arm hand) {
		return BloodRules.arms_ready(getCurrentTick(), readyAt.getOrDefault(hand, 0L), hand == Arm.LEFT,
				leftArmConsumed, rightArmConsumed, cooldownLeft, cooldownRight)
				&& !bPlayer.isOnCooldown(hand == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT");
	}

	Arm availableHand(boolean needsArmEnd) {
		return chooseHand(false, needsArmEnd);
	}

	private Arm chooseHand(boolean legacy, boolean needsArmEnd) {
		int[] order = new int[2];
		int mode = BloodRules.limbcast_order(activeArm == null ? -1 : activeArm.ordinal(), legacy, needsArmEnd, order);
		for (int side : order) {
			Arm hand = side == 1 ? Arm.LEFT : side == 0 ? Arm.RIGHT : null;
			if (mode == 2) {
				var liveBranch756 = BloodGate.WaterArms_chooseHand_branch1.observe(activeArm.equals(hand));
				if (liveBranch756.probe == 2) liveBranch756 = liveBranch756.observe(hand == Arm.LEFT ? displayLeftArm() : displayRightArm());
				if (liveBranch756.accept()) switchActiveArm();
			} else {
				var liveBranch757 = BloodGate.WaterArms_chooseHand_branch2.observe(free(hand));
				if (liveBranch757.probe == 2) liveBranch757 = liveBranch757.observe(mode == 0);
				if (liveBranch757.probe == 3) liveBranch757 = liveBranch757.observe(hand == Arm.LEFT ? displayLeftArm() : displayRightArm());
				if (liveBranch757.accept()) {
				return hand;
			}
			}
		}
		return mode == 2 ? getActiveArm() : null;
	}

	private void attachCling() {
		if (exhausted()) return;
		Arm hand = availableHand(false);
		if (hand == null) return;
		var anchor = ArmAnchor.aim(this, true, getConfig().getDouble("Abilities.Water.WaterArms.Whip.MaxLength", BloodTuning.Read_Water_WaterArms_Whip_MaxLength));
		var gate2936 = BloodGate.WaterArms_attachCling_gate1.observe(anchor == null);
		if (gate2936.probe == 2) gate2936 = gate2936.observe(anchor.valid(this, hand));
		if (gate2936.probe == 3) gate2936 = gate2936.observe(free(hand));
		if (gate2936.probe == 4) gate2936 = gate2936.observe(exhausted());
		if (gate2936.accept()) return;
		anchors.put(hand, anchor);
		commitHand(hand, BloodRules.ARMS_OP_CLING);
		setBusy(hand, true);
	}

	boolean latchGrapple(Arm hand, ArmAnchor anchor) {
		var policy = BloodGate.WaterArms_latchGrapple;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> hasFormedFreezeArms();
		        case 2 -> anchor.valid(this, hand);
		        case 3 -> anchors.putIfAbsent(hand, anchor) == null;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	boolean loaded(Location at) {
        return at.getWorld() == world && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    boolean allowedMovement(org.bukkit.entity.LivingEntity subject, org.bukkit.util.Vector motion) {
        double[] path = new double[29 * 3];
        int samples = BloodRules.limbs_track(motion.getX(), motion.getY(), motion.getZ(), true, 0, path);
        var gate2937 = BloodGate.WaterArms_allowedMovement_gate1.observe(samples < 0);
        if (gate2937.probe == 2) gate2937 = gate2937.observe(subject.getWorld() != world);
        if (gate2937.probe == 3) gate2937 = gate2937.observe(subject.isValid());
        if (gate2937.probe == 4) gate2937 = gate2937.observe(subject.isDead());
        if (gate2937.probe == 5) gate2937 = gate2937.observe(isRemoved());
        if (gate2937.probe == 6) gate2937 = gate2937.observe(hasFormedFreezeArms());
        if (gate2937.accept()) return false;
        Location from = subject.getLocation();
        int limit = BloodRules.limbcast_route(from.getX(), from.getY(), from.getZ(), samples, path);
        if (limit < 0) return false;
        for (int i = 0; i < limit; i += 3) {
            Location feet = from.clone();
            feet.setX(path[i]);
            feet.setY(path[i + 1]);
            feet.setZ(path[i + 2]);
            Location head = feet.clone().add(0, subject.getEyeHeight(), 0);
            var gate2938 = BloodGate.WaterArms_allowedMovement_gate2.observe(loaded(feet));
            if (gate2938.probe == 2) gate2938 = gate2938.observe(loaded(head));
            if (gate2938.probe == 3) gate2938 = gate2938.observe(GeneralMethods.isRegionProtectedFromBuild(this, feet));
            if (gate2938.probe == 4) gate2938 = gate2938.observe(GeneralMethods.isRegionProtectedFromBuild(this, head));
            if (gate2938.accept()) return false;
            var gate2939 = BloodGate.WaterArms_allowedMovement_gate3.observe(i > 0);
            if (gate2939.probe == 2) gate2939 = gate2939.observe(feet.getBlock().isPassable());
            if (gate2939.probe == 3) gate2939 = gate2939.observe(head.getBlock().isPassable());
            if (gate2939.accept()) return false;
        }
        return true;
    }

	private boolean canSurrender() {
		var decision1390 = BloodGate.WaterArms_canSurrender_decision1.observe(isRemoved());
		if (decision1390.probe == 2) decision1390 = decision1390.observe(hasFormedFreezeArms());
		if (decision1390.probe == 3) decision1390 = decision1390.observe(BloodRules.arms_surrender(borrowedRecovered, borrowedBottle, !anchors.isEmpty(), leftArmConsumed, rightArmConsumed));
		if (decision1390.probe == 4) decision1390 = decision1390.observe(hasAbility(player, WaterArmsWhip.class));
		if (decision1390.probe == 5) decision1390 = decision1390.observe(hasAbility(player, WaterArmsFreeze.class));
		if (decision1390.probe == 6) decision1390 = decision1390.observe(hasAbility(player, WaterArmsSpear.class));
		return decision1390.accept();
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
		var policy = BloodGate.WaterArms_ownsIceTip;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> frame.contains(block);
		        case 2 -> block.getType() == Material.ICE;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean iceMode() {
		int slot = selectedSlot;
		int checks = BloodRules.limbcast_ice(slot, freezeSlot);
		var decision1391 = BloodGate.WaterArms_iceMode_decision1.observe((checks & 1) != 0);
		if (decision1391.probe == 2) decision1391 = decision1391.observe(player.hasPermission("bending.ability.WaterArms.Freeze"));
		boolean permitted = decision1391.accept();
		var effectGate556 = BloodGate.WaterArms_iceMode_effect1.observe(permitted);
		if (effectGate556.probe == 2) effectGate556 = effectGate556.observe(slot != selectedSlot);
		if (effectGate556.accept()) checks = BloodRules.limbcast_ice(selectedSlot, freezeSlot);
		var decision1392 = BloodGate.WaterArms_iceMode_decision2.observe(permitted);
		if (decision1392.probe == 2) decision1392 = decision1392.observe((checks & 2) != 0);
		if (decision1392.probe == 3) decision1392 = decision1392.observe(player.hasPermission("bending.ability.WaterArms.Spear"));
		if (decision1392.probe == 4) decision1392 = decision1392.observe(bPlayer.canIcebend());
		return decision1392.accept();
	}

	private boolean display(Arm hand) {
		List<Block> blocks = hand == Arm.LEFT ? left : right;
		blocks.clear();
		var liveBranch758 = BloodGate.WaterArms_display_branch1.observe(hasFormedFreezeArms());
		if (liveBranch758.probe == 2) liveBranch758 = liveBranch758.observe(hand == Arm.LEFT ? leftArmConsumed : rightArmConsumed);
		if (liveBranch758.accept()) return false;
		ArmPose pose = pose(hand);
		Location root = pose.at(0);
		if (!loaded(root)) return false;
		Location elbow = pose.at(3);
		Location tip = pose.at(6);
		var anchor = anchors.get(hand);
		boolean tether = false;
		if (anchor != null) tip = anchor.point();
		else for (var whip : getAbilities(player, WaterArmsWhip.class)) {
			var gate2940 = BloodGate.WaterArms_display_gate1.observe(whip.getWaterArms() != this);
			if (gate2940.probe == 2) gate2940 = gate2940.observe(whip.getArm() != hand);
			if (gate2940.probe == 3) gate2940 = gate2940.observe(whip.isRemoved());
			if (gate2940.probe == 4) gate2940 = gate2940.observe(whip.getEnd() == null);
			if (gate2940.accept()) continue;
			if (whip.isGrabbed()) {
				tether = true;
				tip = whip.heldEnd();
				break;
			}
			tip = whip.getEnd();
		}
		int[] plan = new int[3];
		int count = BloodRules.limbcast_shape(tether, tip != null, plan);
		for (int i = 0; i < count; i++) {
			switch (plan[i]) {
				case BloodRules.LIMBCAST_OP_TETHER -> {
					frame.line(this, this, root, tip, Material.WATER, blocks);
					return true;
				}
				case BloodRules.LIMBCAST_OP_ELBOW -> {
					if (!loaded(tip) || !loaded(elbow)) return false;
					frame.add(this, root.getBlock(), GeneralMethods.getWaterData(3));
					frame.line(this, this, elbow, tip, Material.WATER, blocks);
				}
				case BloodRules.ARMS_OP_FREEZE -> { var liveBranch759 = BloodGate.WaterArms_display_branch2.observe(iceMode());
				if (liveBranch759.probe == 2) liveBranch759 = liveBranch759.observe(free(hand));
				if (liveBranch759.accept()) frame.freezeTip(tip.getBlock()); }
				case BloodRules.ARMS_OP_CHECK -> {
					var decision1393 = BloodGate.WaterArms_display_decision1.observe(GeneralMethods.isRegionProtectedFromBuild(this, tip));
					if (decision1393.probe == 2) decision1393 = decision1393.observe(ArmAnchor.clear(this, root, elbow));
					if (decision1393.probe == 3) decision1393 = decision1393.observe(ArmAnchor.clear(this, elbow, tip));
					return decision1393.accept();
				}
			}
		}
		return false;
	}

	public void addBlock(final Block block, final BlockData data, final long revertTime) {
		var effectGate557 = BloodGate.WaterArms_addBlock_effect1.observe(hasFormedFreezeArms());
		if (effectGate557.probe == 2) effectGate557 = effectGate557.observe(loaded(block.getLocation()));
		if (effectGate557.accept()) frame.add(this, block, data);
	}

	public Location getRightArmEnd() {
		return pose(Arm.RIGHT).at(6);
	}

	/**
	 * Returns the location of the tip of the left arm assuming it is fully
	 * extended. Use the displayLeftArm() check to see if it is fully extended.
	 *
	 * @return location of the tip of the left arm
	 */
	public Location getLeftArmEnd() {
		return pose(Arm.LEFT).at(6);
	}

	private void checkIfZapped() {
		if (!getAbilities(Lightning.class).isEmpty()) checkBolts(List.copyOf(getAbilities(Lightning.class)));
		var effectGate558 = BloodGate.WaterArms_checkIfZapped_effect1.observe(isRemoved());
		if (effectGate558.probe == 2) effectGate558 = effectGate558.observe(getAbilities(LightningSpan.class).isEmpty());
		if (effectGate558.accept()) checkBolts(List.copyOf(getAbilities(LightningSpan.class)));
	}

	private void checkBolts(List<? extends Lightning> bolts) {
		for (Lightning lightning : bolts) {
			Player attacker = lightning.getPlayer();
			var gate2941 = BloodGate.WaterArms_checkBolts_gate1.observe(attacker == null);
			if (gate2941.probe == 2) gate2941 = gate2941.observe(attacker == player);
			if (gate2941.probe == 3) gate2941 = gate2941.observe(attacker.getWorld() != world);
			if (gate2941.probe == 4) gate2941 = gate2941.observe(lightning.isRemoved());
			if (gate2941.probe == 5) gate2941 = gate2941.observe(world.getPVP());
			if (gate2941.probe == 6) gate2941 = gate2941.observe(attacker.canSee(player));
			if (gate2941.probe == 7) gate2941 = gate2941.observe(com.projectsevenhavens.board.BendingBoardManager.isTeammate(attacker, player));
			if (gate2941.probe == 8) gate2941 = gate2941.observe(GeneralMethods.isRegionProtectedFromBuild(lightning, player.getLocation()));
			if (gate2941.accept()) continue;
			for (var arc : lightning.getArcs()) {
				for (Location point : arc.getPoints()) {
					var gate2942 = BloodGate.WaterArms_checkBolts_gate2.observe(loaded(point));
					if (gate2942.probe == 2) gate2942 = gate2942.observe(frame.contains(point.getBlock()));
					if (gate2942.probe == 3) gate2942 = gate2942.observe(GeneralMethods.isRegionProtectedFromBuild(lightning, point));
					if (gate2942.accept()) continue;
					double[] effects = new double[2];
					int sparks = BloodRules.limbcast_strike(lightningKill, lightningDamage, effects);
					if (DamageHandler.damageEntityConfirmed(player, effects[0], lightning)) {
						world.spawnParticle(Particle.ELECTRIC_SPARK, point, sparks, effects[1], effects[1], effects[1], 0);
						remove();
					}
					return;
				}
			}
		}
	}

	@Override
	public void remove() {
		retirePair(false);
	}

	private void retirePair(boolean detachOnly) {
		int exit = BloodRules.limbcast_exit(detachOnly, formed, detached, isRemoved(), leftArmConsumed, rightArmConsumed);
		if (exit == 0) return;
		if (exit == 2) {
			detached = true;
		} else {
			WaterSourceVolume.releasePortable(this);
			anchors.clear();
			super.remove();
		}
		frame.clear();
		if (exit == 1) {
			for (var whip : List.copyOf(getAbilities(player, WaterArmsWhip.class))) if (whip.getWaterArms() == this) whip.remove();
			for (var shot : List.copyOf(getAbilities(player, WaterArmsFreeze.class))) if (shot.belongsTo(this)) shot.remove();
			for (var spear : List.copyOf(getAbilities(player, WaterArmsSpear.class))) if (spear.getWaterArms() == this) spear.remove();
		}
		releaseOverlay();
		beginRecovery();
		// Only the deliberate Ending mode can surrender an unspent portable draw.
		if (exit == 1) borrowedBottle = borrowedRecovered = false;
	}

	public void prepareCancel() {
		long[] window = new long[1];
		int action = BloodRules.aqua_cancel(getCurrentTick(), sneakPunchUntil, false, 0, 0,
				player.getInventory().getHeldItemSlot(), window);
		if (action < 0) {
			remove();
			return;
		}
		sneakPunchUntil = window[0];
		lastClickTime = System.currentTimeMillis();
		var effectGate559 = BloodGate.WaterArms_prepareCancel_effect1.observe(action == 1);
		if (effectGate559.probe == 2) effectGate559 = effectGate559.observe(player.hasPermission("bending.ability.WaterArms.Grab"));
		if (effectGate559.accept())
			WaterArmsWhip.throwHeldTarget(player);
	}

	public static void progressAllCleanup() {
		WaterArmsWhip.progressAllCleanup();
	}

	public static void removeAllCleanup() {
		WaterArmsSpear.clearLayers();
		WaterArmsWhip.removeAllCleanup();
	}

	public static boolean isUnbreakable(final Block block) {
		return BloodRules.limbcast_unbreakable(block.getType().getBlastResistance());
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
		return chooseHand(true, true);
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
		return com.projectsevenhavens.util.BloodCatalog.WaterArms.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArms.isHarmlessAbility;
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
		long[] window = new long[1];
		BloodRules.aqua_cancel(getCurrentTick(), sneakPunchUntil, true, System.currentTimeMillis(), lastClickTime, 0, window);
		sneakPunchUntil = window[0];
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

		if (!BloodRules.limbcast_brightness(brightness)) {
			throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
		}

		LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return hasFormedFreezeArms() ? ElementalPart.WATER : ElementalPart.NONE;
    }
}
