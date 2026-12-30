package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.airbending.AirShield;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.inventory.ItemStack;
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
		var gate2943 = BloodGate.WaterArmsFreeze_WaterArmsFreeze_gate1.observe(player == null);
		if (gate2943.probe == 2) gate2943 = gate2943.observe(this.bPlayer == null);
		if (gate2943.probe == 3) gate2943 = gate2943.observe(this.bPlayer.canIcebend());
		if (gate2943.probe == 4) gate2943 = gate2943.observe(player.hasPermission("bending.ability.WaterArms.Freeze"));
		if (gate2943.accept()) return;

		this.usageCooldownEnabled = getConfig().getBoolean("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Enabled");
		this.iceRange = getConfig().getDouble("Abilities.Water.WaterArms.Freeze.Range");
		this.iceDamage = getConfig().getDouble("Abilities.Water.WaterArms.Freeze.Damage");
		this.usageCooldown = getConfig().getLong("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Freeze");
		this.direction = GeneralMethods.getBendingEye(player).getDirection();

		this.createInstance();
	}

	private void createInstance() {
		this.waterArms = WaterArms.active(this.player);
		var gate2944 = BloodGate.WaterArmsFreeze_createInstance_gate1.observe(this.ownsArms());
		if (gate2944.probe == 2) gate2944 = gate2944.observe(this.waterArms.exhausted());
		if (gate2944.accept()) return;
		double radius = BloodRules.lances_radius(true, iceRange);
		if (radius == 0) return;
		final Arm previous = this.waterArms.getActiveArm();
		int[] order = new int[2];
		int hands = BloodRules.lances_hands(previous == null ? -1 : previous.ordinal(), true, order);
		int index = 0;
		while (index < hands && !chooseOrigin(order[index] == 1 ? Arm.LEFT : Arm.RIGHT)) index++;
		if (index == hands) return;

		this.armReserved = true;
		this.setArmBusy(true);
		final int slot = player.getInventory().getHeldItemSlot();
		this.start(false);
		var gate2945 = BloodGate.WaterArmsFreeze_createInstance_gate2.observe(this.isStarted());
		if (gate2945.probe == 2) gate2945 = gate2945.observe(this.isRemoved());
		if (gate2945.accept()) {
			this.releaseArm();
			return;
		}
		var gate2946 = BloodGate.WaterArmsFreeze_createInstance_gate3.observe(this.ownsArms());
		if (gate2946.probe == 2) gate2946 = gate2946.observe(this.waterArms.exhausted());
		if (gate2946.probe == 3) gate2946 = gate2946.observe(this.bPlayer.canIcebend());
		if (gate2946.probe == 4) gate2946 = gate2946.observe(player.getInventory().getHeldItemSlot() != slot);
		if (gate2946.probe == 5) gate2946 = gate2946.observe(bPlayer.canBendIgnoreBindsCooldowns(waterArms));
		if (gate2946.probe == 6) gate2946 = gate2946.observe(this.player.hasPermission("bending.ability.WaterArms.Freeze"));
		if (gate2946.probe == 7) gate2946 = gate2946.observe(this.canPlaceBlock(this.location.getBlock()));
		if (gate2946.probe == 8) gate2946 = gate2946.observe(AirShield.blocksAttack(this, this.location));
		if (gate2946.accept()) {
			this.remove();
			return;
		}

		this.shot = new ArmShot(waterArms, this, direction, "Freeze", radius);
		this.committed = true;
		waterArms.reserveShot(arm);
		if (this.usageCooldownEnabled) this.bPlayer.addCooldown(this.arm == Arm.LEFT ? "WaterArms_LEFT" : "WaterArms_RIGHT", this.usageCooldown);
		if (this.ownsArms()) ActionBar.sendActionBar(Element.ICE.getColor() + "Ice Blasts Left: " + UiColors.TITLE + this.waterArms.getMaxIceBlasts(), this.player);
	}

	private boolean chooseOrigin(final Arm side) {
		if (side == null) return false;
		final boolean left = side == Arm.LEFT;
		if (!waterArms.free(side)) return false;
		final Location origin = left ? waterArms.getLeftArmEnd() : waterArms.getRightArmEnd();
		if (!ArmAnchor.clear(waterArms, waterArms.shoulder(side), origin)) return false;
		var gate2947 = BloodGate.WaterArmsFreeze_chooseOrigin_gate1.observe(waterArms.loaded(origin));
		if (gate2947.probe == 2) gate2947 = gate2947.observe(this.canPlaceBlock(origin.getBlock()));
		if (gate2947.probe == 3) gate2947 = gate2947.observe(AirShield.blocksAttack(this, origin));
		if (gate2947.accept()) return false;
		final Vector aim = GeneralMethods.getBendingEye(this.player).getDirection();
		double[] unit = new double[3];
		if (!BloodRules.lances_aim(aim.getX(), aim.getY(), aim.getZ(), unit)) return false;
		this.arm = side;
		this.location = origin;
		this.direction = aim.setX(unit[0]).setY(unit[1]).setZ(unit[2]);
		return true;
	}

	boolean belongsTo(WaterArms owner) { return owner == waterArms; }

	private boolean ownsArms() {
		var policy = BloodGate.WaterArmsFreeze_ownsArms;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.waterArms != null;
		        case 2 -> this.waterArms.isRemoved();
		        case 3 -> this.waterArms.hasFormedFreezeArms();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		var decision1394 = BloodGate.WaterArmsFreeze_progress_decision1.observe(committed);
		if (decision1394.probe == 2) decision1394 = decision1394.observe(ownsArms());
		if (decision1394.probe == 3) decision1394 = decision1394.observe(player.isDead());
		if (decision1394.probe == 4) decision1394 = decision1394.observe(player.isOnline());
		if (decision1394.probe == 5) decision1394 = decision1394.observe(location != null);
		if (decision1394.probe == 6) decision1394 = decision1394.observe(location.getWorld() == player.getWorld());
		if (decision1394.probe == 7) decision1394 = decision1394.observe(bPlayer.canIcebend());
		if (decision1394.probe == 8) decision1394 = decision1394.observe(player.hasPermission("bending.ability.WaterArms.Freeze"));
		boolean valid = decision1394.accept();
		double[] budget = new double[1];
		int flight = BloodRules.arms_flight(false, 0, 0, valid, iceRange, distanceTravelled,
				valid ? getRunningTicks() : 0, true, budget);
		if (flight == 0) { remove(); return; }
		if (flight == 2) releaseArm();
		var step = shot.advance(location, budget[0]);
		boolean removed = isRemoved();
		Location from = removed || step.blocked() || step.terrain() ? step.end() : location;
		int[] plan = new int[5];
		double[] particles = new double[2];
		Location to = step.end();
		int count = BloodRules.finalafloat_freeze(step.blocked(), step.terrain(), removed, step.target() != null,
				distanceTravelled, from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
				budget, plan, particles);
		for (int i = 0; i < count; i++) {
			switch (plan[i]) {
				case BloodRules.LANCES_OP_END -> remove();
				case BloodRules.LANCES_OP_MOVE -> {
					distanceTravelled = budget[0];
					location = step.end();
				}
				case BloodRules.LANCES_OP_HIT -> strikeTarget(step.target(), plan[3]);
				case BloodRules.LANCES_OP_TRAIL -> {
					location.getWorld().spawnParticle(Particle.ITEM, location, plan[4],
							particles[0], particles[0], particles[0], particles[1], new ItemStack(Material.SNOWBALL));
					shot.display(location, false, true);
				}
			}
		}
	}

	private void strikeTarget(org.bukkit.entity.LivingEntity target, int strength) {
		int strike = BloodRules.arms_strike(shot.touches(location, target), true, iceDamage);
		var decision1395 = BloodGate.WaterArmsFreeze_strikeTarget_decision1.observe(strike == BloodRules.ARMS_OP_CHECK);
		if (decision1395.probe == 2) decision1395 = decision1395.observe(strike == BloodRules.ARMS_OP_DAMAGE);
		if (decision1395.probe == 3) decision1395 = decision1395.observe(DamageHandler.damageEntityConfirmed(target, iceDamage, this));
		boolean accepted = decision1395.accept();
		var decision1396 = BloodGate.WaterArmsFreeze_strikeTarget_decision2.observe(accepted);
		if (decision1396.probe == 2) decision1396 = decision1396.observe(shot.touches(location, target));
		boolean contact = decision1396.accept();
		int ticks = BloodRules.arms_effect(contact, true, true, contact
				? getConfig().getInt("Abilities.Water.WaterArms.Freeze.SlowDurationTicks", BloodTuning.Read_Water_WaterArms_Freeze_SlowDurationTicks) : 0);
		if (ticks > 0) new TempPotionEffect(target, new PotionEffect(PotionEffectType.SLOWNESS, ticks, strength));
		remove();
	}

	private boolean canPlaceBlock(final Block block) {
		final var world = block.getWorld();
		var gate2948 = BloodGate.WaterArmsFreeze_canPlaceBlock_gate1.observe(world != this.player.getWorld());
		if (gate2948.probe == 2) gate2948 = gate2948.observe(block.getY() < world.getMinHeight());
		if (gate2948.probe == 3) gate2948 = gate2948.observe(block.getY() >= world.getMaxHeight());
		if (gate2948.probe == 4) gate2948 = gate2948.observe(!world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
		if (gate2948.accept()) return false;
		var gate2949 = BloodGate.WaterArmsFreeze_canPlaceBlock_gate2.observe(isTransparent(this.player, block));
		if (gate2949.probe == 2) gate2949 = gate2949.observe(isWater(block));
		if (gate2949.probe == 3) gate2949 = gate2949.observe(TempBlock.isTempBlock(block));
		if (gate2949.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsFreeze.isHiddenAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsFreeze.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterArmsFreeze.isHarmlessAbility;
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
