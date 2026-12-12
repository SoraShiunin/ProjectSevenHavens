package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip.Whip;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
	private boolean binding;
    private Location gatheringWater;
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
	private Set<TempBlock> external;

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
		this.external = new HashSet<>();

		final WaterArms oldArms = getAbility(player, WaterArms.class);

		if (oldArms != null) {
            if (!oldArms.hasFormedFreezeArms() || !oldArms.bPlayer.canBendIgnoreBindsCooldowns(oldArms)
                    || GeneralMethods.isRegionProtectedFromBuild(oldArms, player.getLocation())) return;
			if (player.isSneaking()) {
				oldArms.prepareCancel();
			} else {
				final int modeSlot = player.getInventory().getHeldItemSlot();
				if (oldArms.exhausted() && modeSlot != 7) return;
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

		if (!this.bPlayer.canBend(this)) return;
        this.borrowedRecovered = com.projectsevenhavens.waterbending.util.WaterSourceVolume.hasRecovered(this);
        this.selectedSource = borrowedRecovered ? null : getWaterSourceBlock(player, sourceGrabRange, canUsePlantSource);
        if (selectedSource == null && !com.projectsevenhavens.waterbending.util.WaterSourceVolume.selectPortable(this)) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.shortDraw(this, null);
            return;
        }
        if (selectedSource == null) {
            gatheringWater = player.getEyeLocation();
        } else {
            if (GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation())) return;
			selectedSourceData = WaterSourceVolume.Selection.capture(selectedSource);
            gatheringWater = selectedSource.getLocation().add(.5, 1.1, .5);
        }
        start(false);
    }

    public static void bindingChanged(Player player, int slot) {
        WaterArms arms = getAbility(player, WaterArms.class);
        if (arms != null && arms.boundSlot + 1 == slot) arms.remove();
    }

    private boolean pay() {
		return !isRemoved() && player.getWorld() == world && ownsOverlay()
				&& com.projectsevenhavens.ability.util.Stamina.spend(this, false);
    }

    @Override public boolean consumesSustainedStamina() { return formed; }

    private boolean prepare() {
        final Block sourceBlock = selectedSource;
        if (sourceBlock != null) {
            boolean full = !(isPlant(sourceBlock) || isSnow(sourceBlock));
            if (!com.projectsevenhavens.waterbending.util.WaterSourceVolume.draw(this, sourceBlock,
                    com.projectsevenhavens.waterbending.util.WaterSourceVolume.LARGE_DRAW_UNITS, this::pay)) {
                return false;
            }
            this.fullSource = full;
            sourceBlock.getWorld().spawnParticle(Particle.LARGE_SMOKE, sourceBlock.getLocation().add(.5, .5, .5), 4, 0, 0, 0, 0);
            return true;
		}
        this.fullSource = false;
        boolean paid = com.projectsevenhavens.waterbending.util.WaterSourceVolume.usePortable(this, this::pay);
        this.borrowedBottle = paid && !borrowedRecovered;
        return paid;
    }

	private boolean ownsOverlay() {
		var original = MultiAbilityManager.playerAbilities.get(player);
		return original != null && getName().equalsIgnoreCase(original.get(boundSlot + 1))
				&& MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms");
	}

	boolean hasFormedFreezeArms() {
		return formed && !isRemoved() && this.world == player.getWorld() && getAbility(player, WaterArms.class) == this
				&& ownsOverlay();
	}

	@Override
	public void progress() {
		if (!this.world.equals(this.player.getWorld()) || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.hasElement(Element.WATER)) {
			this.remove();
			return;
		} else if (!this.bPlayer.isToggled()) {
			this.remove();
			return;
        } else if (!formed) {
            progressGathering();
            return;
		} else if (!ownsOverlay()) {
			this.remove();
			return;
		} else if (exhausted() && anchors.isEmpty() && !cooldownLeft && !cooldownRight
				&& !WaterArmsFreeze.hasLaunchedShot(this) && !WaterArmsSpear.inFlight(this)) {
			this.remove();
			return;
		}

        this.selectedSlot = this.player.getInventory().getHeldItemSlot();
        if (selectedSlot == 7 && player.hasPermission("bending.ability.WaterArms.Ending")) {
            finishLoadout();
            return;
        }
        for (Arm hand : Arm.values()) {
			var anchor = anchors.get(hand);
			if (anchor != null && !anchor.tick(this, hand) && anchors.remove(hand, anchor)) setBusy(hand, false);
			if (isRemoved()) return;
		}
		this.displayRightArm();
		this.displayLeftArm();

		if (this.lightningEnabled) {
			this.checkIfZapped();
		}
	}

    private void progressGathering() {
        if (player.getInventory().getHeldItemSlot() != boundSlot || !bPlayer.canBendIgnoreCooldowns(this)
                || selectedSource == null && !com.projectsevenhavens.waterbending.util.WaterSourceVolume.available(this)
                || selectedSource != null
                && (!world.isChunkLoaded(selectedSource.getX() >> 4, selectedSource.getZ() >> 4)
				|| !selectedSourceData.matches(selectedSource)
                || GeneralMethods.isRegionProtectedFromBuild(this, selectedSource.getLocation()))) {
            remove();
            return;
        }
        Location goal = player.getLocation().add(0, 1.2, 0);
        var delta = goal.toVector().subtract(gatheringWater.toVector());
        if (delta.lengthSquared() > .55 * .55) {
            Location next = gatheringWater.clone().add(delta.normalize().multiply(.55));
            if (!loaded(next) || GeneralMethods.isRegionProtectedFromBuild(this, next)
                    || GeneralMethods.isObstructed(gatheringWater, next)) {
                remove();
                return;
            }
            gatheringWater = next;
            world.spawnParticle(Particle.SPLASH, gatheringWater, 3, .15, .15, .15, 0);
            return;
        }
		if (binding) return;
		if (GeneralMethods.isRegionProtectedFromBuild(this, goal) || MultiAbilityManager.hasMultiAbilityBound(player)) {
			remove();
			return;
		}
		// The multi-bind event can be vetoed. Acquire the overlay before committing the draw.
		binding = true;
		try {
			MultiAbilityManager.bindMultiAbility(player, "WaterArms");
			if (isRemoved() || player.getWorld() != world || !MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms")
					|| !ownsOverlay() || !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
					|| selectedSource != null && !selectedSourceData.matches(selectedSource) || !prepare() || isRemoved()) {
				remove();
				return;
			}
			formed = true;
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH, .6F, 1F);
		} finally {
			binding = false;
			if (!formed && MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms")
					&& !hasAbility(player, WaterArms.class)) MultiAbilityManager.unbindMultiAbility(player);
		}
    }
    boolean exhausted() {
		return maxUses <= 0 || maxPunches <= 0 || maxIceBlasts <= 0 || leftArmConsumed && rightArmConsumed;
	}

	Location shoulder(Arm hand) {
		return hand == Arm.LEFT ? getLeftHandPos() : getRightHandPos();
	}

	void setBusy(Arm hand, boolean busy) {
		if (hand == Arm.LEFT) cooldownLeft = busy;
		else cooldownRight = busy;
	}

	private boolean free(Arm hand) {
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
    private boolean canPlaceBlock(final Block block) {
		if (!hasFormedFreezeArms() || !loaded(block.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
		TempBlock layer = TempBlock.get(block);
		return layer == null ? block.isEmpty() || block.getType() == Material.WATER
				: layer.getAbility().orElse(null) == this && layer.isExposed();
	}

	/**
	 * Displays the right arm. Returns false if the arm cannot be fully
	 * displayed.
	 *
	 * @return false If arm cannot be fully displayed
	 */
	public boolean displayRightArm() {
		final List<Block> newBlocks = new ArrayList<>();
		if (this.rightArmConsumed || anchors.containsKey(Arm.RIGHT)) {
			return false;
		}

		final Location r1 = GeneralMethods.getRightSide(this.player.getLocation(), 1).add(0, 1.5, 0);
		if (!this.canPlaceBlock(r1.getBlock())) {
			this.right.clear();
			return false;
		}

		if (!(this.getRightHandPos().getBlock().getLocation().equals(r1.getBlock().getLocation()))) {
			this.addBlock(r1.getBlock(), GeneralMethods.getWaterData(3), 100);
			newBlocks.add(r1.getBlock());
		}

		final Location r2 = GeneralMethods.getRightSide(this.player.getLocation(), 2).add(0, 1.5, 0);
		if (!this.canPlaceBlock(r2.getBlock()) || !this.canPlaceBlock(r1.getBlock())) {
			this.right.clear();
			this.right.addAll(newBlocks);
			return false;
		}

		this.addBlock(r2.getBlock(), Material.WATER.createBlockData(), 100);
		newBlocks.add(r2.getBlock());

		for (int j = 1; j <= this.initLength; j++) {
			final Location r3 = r2.clone().toVector().add(this.player.getLocation().clone().getDirection().multiply(j)).toLocation(this.player.getWorld());
			if (!this.canPlaceBlock(r3.getBlock()) || !this.canPlaceBlock(r2.getBlock()) || !this.canPlaceBlock(r1.getBlock())) {
				this.right.clear();
				this.right.addAll(newBlocks);
				return false;
			}

			newBlocks.add(r3.getBlock());
			if (j >= 1 && this.selectedSlot == this.freezeSlot && this.bPlayer.canIcebend()) {
				this.addBlock(r3.getBlock(), Material.ICE.createBlockData(), 100);
			} else {
				this.addBlock(r3.getBlock(), Material.WATER.createBlockData(), 100);
			}
		}

		this.right.clear();
		this.right.addAll(newBlocks);

		return true;
	}

	/**
	 * Displays the left arm. Returns false if the arm cannot be fully
	 * displayed.
	 *
	 * @return false If the arm cannot be fully displayed.
	 */
	public boolean displayLeftArm() {
		final List<Block> newBlocks = new ArrayList<>();
		if (this.leftArmConsumed || anchors.containsKey(Arm.LEFT)) {
			return false;
		}

		final Location l1 = GeneralMethods.getLeftSide(this.player.getLocation(), 1).add(0, 1.5, 0);
		if (!this.canPlaceBlock(l1.getBlock())) {
			this.left.clear();
			return false;
		}

		if (!(this.getLeftHandPos().getBlock().getLocation().equals(l1.getBlock().getLocation()))) {
			this.addBlock(l1.getBlock(), GeneralMethods.getWaterData(3), 100);
			newBlocks.add(l1.getBlock());
		}

		final Location l2 = GeneralMethods.getLeftSide(this.player.getLocation(), 2).add(0, 1.5, 0);
		if (!this.canPlaceBlock(l2.getBlock()) || !this.canPlaceBlock(l1.getBlock())) {
			this.left.clear();
			this.left.addAll(newBlocks);
			return false;
		}

		this.addBlock(l2.getBlock(), Material.WATER.createBlockData(), 100);
		newBlocks.add(l2.getBlock());

		for (int j = 1; j <= this.initLength; j++) {
			final Location l3 = l2.clone().toVector().add(this.player.getLocation().clone().getDirection().multiply(j)).toLocation(this.player.getWorld());
			if (!this.canPlaceBlock(l3.getBlock()) || !this.canPlaceBlock(l2.getBlock()) || !this.canPlaceBlock(l1.getBlock())) {
				this.left.clear();
				this.left.addAll(newBlocks);
				return false;
			}

			newBlocks.add(l3.getBlock());
			if (j >= 1 && this.selectedSlot == this.freezeSlot && this.bPlayer.canIcebend()) {
				this.addBlock(l3.getBlock(), Material.ICE.createBlockData(), 100);
			} else {
				this.addBlock(l3.getBlock(), Material.WATER.createBlockData(), 100);
			}
		}

		this.left.clear();
		this.left.addAll(newBlocks);

		return true;
	}

	public void addBlock(final Block b, final BlockData data, final long revertTime) {
		if (!canPlaceBlock(b)) return;
		TempBlock existing = TempBlock.get(b);
		if (existing != null) {
			if (!b.getBlockData().equals(data)) existing.setType(data);
			existing.setRevertTime(revertTime);
		} else if (b.isEmpty()) {
			new TempBlock(b, data, revertTime, this);
		}
	}

	/**
	 * Calculate roughly where the player's right hand is.
	 *
	 * @return location of right hand
	 */
	private Location getRightHandPos() {
		return GeneralMethods.getRightSide(this.player.getLocation(), .34).add(0, 1.5, 0);
	}

	/**
	 * Calculate roughly where the player's left hand is.
	 *
	 * @return location of left hand
	 */
	private Location getLeftHandPos() {
		return GeneralMethods.getLeftSide(this.player.getLocation(), .34).add(0, 1.5, 0);
	}

	/**
	 * Returns the location of the tip of the right arm, assuming it is fully
	 * extended. Use the displayRightArm() check to see if it is fully extended.
	 *
	 * @return location of the tip of the right arm
	 */
	public Location getRightArmEnd() {
		final Location r1 = GeneralMethods.getRightSide(this.player.getLocation(), 2).add(0, 1.5, 0);
		return r1.clone().add(this.player.getLocation().getDirection().normalize().multiply(this.initLength));
	}

	/**
	 * Returns the location of the tip of the left arm assuming it is fully
	 * extended. Use the displayLeftArm() check to see if it is fully extended.
	 *
	 * @return location of the tip of the left arm
	 */
	public Location getLeftArmEnd() {
		final Location l1 = GeneralMethods.getLeftSide(this.player.getLocation(), 2).add(0, 1.5, 0);
		return l1.clone().add(this.player.getLocation().getDirection().normalize().multiply(this.initLength));
	}

	private void checkIfZapped() {
		final List<Block> blocks = new ArrayList<>(this.right);
		blocks.addAll(this.left);
		for (final Lightning lightning : getAbilities(Lightning.class)) {
			for (final Lightning.Arc arc : lightning.getArcs()) {
				for (final Block arm : blocks) {
					for (final Location loc : arc.getPoints()) {
						if (arm.getLocation().getWorld().equals(loc.getWorld()) && loc.distance(arm.getLocation()) <= 2.5) {
							for (final Location l1 : getOffsetLocations(4, arm.getLocation(), 1.25)) {
								FireAbility.playLightningbendingParticle(l1);
								emitLight(l1);
							}
							if (this.lightningKill) {
								DamageHandler.damageEntity(this.player, 60D, lightning);
							} else {
								DamageHandler.damageEntity(this.player, this.lightningDamage, lightning);
							}
						}
					}
				}
			}
		}
	}

	private static List<Location> getOffsetLocations(final int amount, final Location location, final double offset) {
		final List<Location> locations = new ArrayList<Location>();
		for (int i = 0; i < amount; i++) {
			locations.add(location.clone().add((float) (Math.random() * offset), (float) (Math.random() * offset), (float) (Math.random() * offset)));
		}
		return locations;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		com.projectsevenhavens.waterbending.util.WaterSourceVolume.releasePortable(this);
		anchors.clear();
		super.remove();
        if (!formed) return;
		if (MultiAbilityManager.hasMultiAbilityBound(player, "WaterArms")) MultiAbilityManager.unbindMultiAbility(this.player);
		if (this.player.isOnline()) {
			this.bPlayer.addCooldown("WaterArms", this.cooldown);
		}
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
			this.player.sendMessage(this.getElement().getColor() + this.sneakMsg + " " + name);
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
}
