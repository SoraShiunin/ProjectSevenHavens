package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirWallImpact;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterReturn;

public class OctopusForm extends WaterAbility {

	private boolean sourceSelected;
	private boolean settingUp;
	private boolean forming;
	private boolean formed;
	@Attribute(Attribute.SELECT_RANGE) @DayNightFactor
	private double selectRange;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private final int[] shape = new int[26];
	private final int footingCount = BloodRules.cephalopod_setup(shape);
	private int currentAnimationStep;
	private int stepCounter;
	private int totalStepCount;
	private long time;
	private long lastAttackTick = Long.MIN_VALUE;
	// Each sector follows its rendered arm. A missing arm never joins a punch already in progress.
	private record Arm(TempBlock root, TempBlock joint, TempBlock tip, Location base, Vector direction) {}
	private record Frame(Location center, Arm[] arms, double sectorCosine) {}
	private Frame frame;
	private final double[] joints = new double[360 * 3];
	private double[] limbOffsets = new double[0];
	private final BitSet striking = new BitSet();
	private final Set<UUID> strikeHits = new HashSet<>();
	@Attribute("FormInterval") @DayNightFactor(invert = true)
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	@Attribute(Attribute.RANGE)
	private double attackRange;
	@Attribute("Usage" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long usageCooldown;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	private double startAngle;
	private double angle;
	private double currentFormHeight;
	private int armParts;
	@Attribute("AngleIncrement")
	private double angleIncrement;
	private Block sourceBlock;
	private TempBlock source;
	private Location sourceLocation;
	private ArrayList<TempBlock> blocks;
	private ArrayList<TempBlock> newBlocks;
	// Footing remains owned through the cast. Only its exit starts the 1,000 tick thaw.
	private final ArrayList<TempBlock> footing = new ArrayList<>();
	

	public OctopusForm(final Player player) {
        this(player, null);
    }

    private OctopusForm(final Player player, final Block supplied) {
		super(player);

		final OctopusForm oldOctopus = getAbility(player, OctopusForm.class);
		if (oldOctopus != null) {
			switch (oldOctopus.control(0, 0)) {
				case 1 -> { oldOctopus.attack(); return; }
				case -1 -> oldOctopus.remove();
				default -> { return; }
			}
		}

		if (!this.bPlayer.canBend(this)) {
			if (oldOctopus != null) {
				oldOctopus.remove();
			}
			return;
		}

		this.sourceSelected = false;
		this.settingUp = false;
		this.forming = false;
		this.formed = false;
		this.currentAnimationStep = shape[0];
		this.stepCounter = shape[1];
		this.totalStepCount = shape[2];
		this.selectRange = getConfig().getDouble("Abilities.Water.OctopusForm.Range");
		this.damage = getConfig().getDouble("Abilities.Water.OctopusForm.Damage");
		this.interval = getConfig().getLong("Abilities.Water.OctopusForm.FormDelay");
		this.attackRange = getConfig().getDouble("Abilities.Water.OctopusForm.AttackRange");
		this.usageCooldown = getConfig().getLong("Abilities.Water.OctopusForm.UsageCooldown");
		this.knockback = getConfig().getDouble("Abilities.Water.OctopusForm.Knockback");
		this.radius = getConfig().getDouble("Abilities.Water.OctopusForm.Radius");
		this.cooldown = getConfig().getLong("Abilities.Water.OctopusForm.Cooldown");
		this.duration = getConfig().getLong("Abilities.Water.OctopusForm.Duration");
		this.angleIncrement = getConfig().getDouble("Abilities.Water.OctopusForm.AngleIncrement");
		this.currentFormHeight = 0;
		this.armParts = 0;
		this.blocks = new ArrayList<TempBlock>();
		this.newBlocks = new ArrayList<TempBlock>();

		this.time = System.currentTimeMillis();

        borrowedRecovered = com.projectsevenhavens.waterbending.util.WaterSourceVolume.hasRecovered(this);
		var liveBranch765 = BloodGate.OctopusForm_open_branch1.observe(supplied == null);
		if (liveBranch765.probe == 2) liveBranch765 = liveBranch765.observe(borrowedRecovered);
		if (liveBranch765.accept()) {
            recalculateAttributes();
            sourceBlock = WaterSourceVolume.followUp(this,
                    BlockSource.getWaterSourceBlock(player, selectRange, ClickType.LEFT_CLICK, true, true, bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
        }
        if (sourceBlock == null) {
            Location eye = GeneralMethods.getBendingEye(player);
            Location at = supplied != null ? supplied.getLocation() : eye.clone().add(eye.getDirection());
            var gate2423 = BloodGate.OctopusForm_OctopusForm_gate1.observe(loaded(at));
            if (gate2423.probe == 2) gate2423 = gate2423.observe(at.getBlock().getType().isAir());
            if (gate2423.probe == 3) gate2423 = gate2423.observe(TempBlock.isTempBlock(at.getBlock()));
            if (gate2423.probe == 4) gate2423 = gate2423.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate2423.probe == 5) gate2423 = gate2423.observe(WaterSourceVolume.selectPortable(this));
            if (gate2423.accept()) {
                if (supplied == null) WaterSourceVolume.explainPlantAccess(this, selectRange);
                return;
            }
            portable = true;
            sourceBlock = at.getBlock();
        }

		if (this.sourceBlock != null) {
			this.sourceLocation = this.sourceBlock.getLocation();
			this.sourceSelected = true;
			this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
			this.ownerSlot = player.getInventory().getHeldItemSlot() + 1;
			this.start(false);
		}
	}

    private boolean borrowedBottle;
    private boolean borrowedRecovered;
	private WaterSourceVolume.Selection selected;
	private int ownerSlot;
	private final long[] formClock = {19, -1};

	private int control(int event, int slot) {
		return BloodRules.tentacle_control(event, sourceSelected, supplied(), formed, ownerSlot, slot);
	}

	static void slotChanged(Player player, int newSlot) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		var effectGate464 = BloodGate.OctopusForm_slotChanged_effect1.observe(form != null);
		if (effectGate464.probe == 2) effectGate464 = effectGate464.observe(form.control(1, newSlot) < 0);
		if (effectGate464.accept()) form.remove();
	}

	static void bindingChanged(Player player, int slot) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		var effectGate465 = BloodGate.OctopusForm_bindingChanged_effect1.observe(form != null);
		if (effectGate465.probe == 2) effectGate465 = effectGate465.observe(form.control(2, slot) < 0);
		if (effectGate465.accept()) form.remove();
	}

	static void release(Player player) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		var liveBranch766 = BloodGate.OctopusForm_release_branch1.observe(form != null);
		if (liveBranch766.probe == 2) liveBranch766 = liveBranch766.observe(form.control(3, 0) < 0);
		if (liveBranch766.accept()) form.remove();
	}

	private boolean ownsForm() {
		var policy = BloodGate.OctopusForm_ownsForm;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> player.isOnline();
		        case 3 -> player.isDead();
		        case 4 -> sourceBlock != null;
		        case 5 -> player.getWorld() == sourceBlock.getWorld();
		        case 6 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(ownerSlot));
		        case 7 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        case 8 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean selectionValid() {
		var gate2424 = BloodGate.OctopusForm_selectionValid_gate1.observe(selected == null);
		if (gate2424.probe == 2) gate2424 = gate2424.observe(selected.matches(sourceBlock));
		if (gate2424.probe == 3) gate2424 = gate2424.observe(getRunningTicks() >= shape[6]);
		if (gate2424.accept()) return false;
		int check = BloodRules.cephalopod_select(sourceBlock.getLocation().distanceSquared(player.getLocation()), selectRange, portable);
		var gate2425 = BloodGate.OctopusForm_selectionValid_gate2.observe(check == 0);
		if (gate2425.probe == 2) gate2425 = gate2425.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
		if (gate2425.accept()) return false;
		return check == 1 ? WaterSourceVolume.available(this) : isSource(player, sourceBlock);
	}

    private boolean supplied() {
        var policy = BloodGate.OctopusForm_supplied;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> borrowedBottle;
                case 2 -> forming;
                case 3 -> formed;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.OctopusForm_consumesSustainedStamina.observe(supplied()).accept(); }

    @Override public boolean isCollidable() { return supplied(); }

    private boolean pay() {
        var policy = BloodGate.OctopusForm_pay;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

	private void incrementStep() {
		applyStep(BloodRules.tide_step(sourceSelected, settingUp, forming, formed));
	}

	private void applyStep(int next) {
		sourceSelected = false;
		settingUp = (next & 1) != 0;
		forming = (next & 2) != 0;
		formed = (next & 4) != 0;
	}

	public static void form(final Player player) {
		final OctopusForm oldForm = getAbility(player, OctopusForm.class);

		if (oldForm != null) {
			oldForm.form();
        } else {
            Location eye = GeneralMethods.getBendingEye(player);
            Location at = eye.clone().add(eye.getDirection());
            if (!loaded(at)) return;
            Block block = at.getBlock();
            OctopusForm form = new OctopusForm(player, block);
            if (!form.isStarted()) return;
            form.form();
        }
    }

    private boolean portable;

    private void form() {
        var gate2426 = BloodGate.OctopusForm_form_gate1.observe(sourceSelected);
        if (gate2426.probe == 2) gate2426 = gate2426.observe(sourceBlock == null);
        if (gate2426.probe == 3) gate2426 = gate2426.observe(sourceBlock.getWorld() != player.getWorld());
        if (gate2426.accept()) return;
		var gate2427 = BloodGate.OctopusForm_form_gate2.observe(ownsForm());
		if (gate2427.probe == 2) gate2427 = gate2427.observe(selectionValid());
		if (gate2427.accept()) { remove(); return; }
        boolean carried = portable;
        boolean accepted = carried ? WaterSourceVolume.usePortable(this, () -> portableCellClear() && pay())
                : WaterSourceVolume.canSelect(this, sourceBlock, WaterSourceVolume.RING_UNITS);
        int next = BloodRules.tentacle_commit(carried, accepted, isRemoved(), sourceSelected, settingUp, forming, formed);
        if (next < 0) { remove(); return; }
        if (next == 0) return;
        if ((next & 16) != 0) borrowedBottle = true;
        applyStep(next);
        if ((next & 16) == 0) return;
        // The payment and protection hooks can change the cell after selection.
        if (!portableCellClear()) { remove(); return; }
		source = new TempBlock(sourceBlock, GeneralMethods.getWaterData(0), this).setBendableSource(false);
		var gate2428 = BloodGate.OctopusForm_form_gate3.observe(isRemoved());
		if (gate2428.probe == 2) gate2428 = gate2428.observe(source.isExposed());
		if (gate2428.accept()) {
			WaterSourceVolume.releaseLayer(source);
			if (!isRemoved()) remove();
		}
    }

    private boolean portableCellClear() {
        return !isRemoved() && selected != null && selected.matches(sourceBlock)
                && selected.layer() == null && selected.data().getMaterial().isAir();
    }

    private Location ringPosition(Location center, double radians) {
        double[] offset = {Math.cos(radians), Math.sin(radians), 0, 0};
        BloodRules.cephalopod_rim(radius, 1, offset);
        return center.add(offset[2], 0, offset[3]);
    }

    private void gather() {
        Location center = player.getLocation();
        // Begin the base on the side where the incoming water touches the ring.
        double bearing = Math.round(Math.toDegrees(Math.atan2(sourceBlock.getZ() + .5 - center.getZ(),
                sourceBlock.getX() + .5 - center.getX())));
        double phi = Math.toRadians(bearing);
        center.setY(center.getBlockY() + .5);
        Location entry = ringPosition(center, phi);
        switch (WaterIntake.step(this, sourceBlock, entry)) {
            case BLOCKED -> remove();
            case MOVING -> sourceLocation = WaterIntake.head(this);
            case ARRIVED -> {
                if (isRemoved() || !selectionValid()
                        || !WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS,
                            () -> bPlayer.canBend(this) && CastChecks.permitted(this, entry) && CastChecks.active(this)
                                && player.isSneaking() && player.getInventory().getHeldItemSlot() + 1 == ownerSlot && pay())
                        || isRemoved()) { remove(); return; }
                incrementStep();
                sourceLocation = entry;
                angle = startAngle = bearing;
                // Seed the actual rim while any newly drained plant cells finish drying.
                addWater(entry.getBlock());
                blocks.addAll(newBlocks);
                newBlocks.clear();
            }
        }
    }

	private void attack() {
		final long now = getCurrentTick();
		Frame visible = frame;
		var gate2429 = BloodGate.OctopusForm_attack_gate1.observe(visible == null);
		if (gate2429.probe == 2) gate2429 = gate2429.observe(striking.isEmpty());
		if (gate2429.probe == 3) gate2429 = gate2429.observe(canStrike());
		if (gate2429.accept()) return;
		var decision1161 = BloodGate.OctopusForm_attack_decision1.observe(now != lastAttackTick);
		if (decision1161.probe == 2) decision1161 = decision1161.observe(bPlayer.isOnCooldown("OctopusAttack"));
		boolean cooling = decision1161.accept();
		if (!BloodRules.tentacle_attack(now, lastAttackTick, cooling, attackRange)) return;
		for (int i = 0; i < visible.arms.length; i++) {
			if (connected(visible.arms[i])) striking.set(i);
		}
		var gate2430 = BloodGate.OctopusForm_attack_gate2.observe(striking.isEmpty());
		if (gate2430.probe == 2) gate2430 = gate2430.observe(isRemoved());
		if (gate2430.accept()) return;
		strikeHits.clear();
		this.lastAttackTick = now;
		this.bPlayer.addCooldown("OctopusAttack", this.usageCooldown);
	}

	private boolean exposed(TempBlock layer) {
		var policy = BloodGate.OctopusForm_exposed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> layer.isExposed();
		        case 2 -> layer.getBlock().getType() == Material.WATER;
		        case 3 -> CastChecks.permitted(this, layer.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean connected(Arm arm) {
		var gate2431 = BloodGate.OctopusForm_connected_gate1.observe(arm == null);
		if (gate2431.probe == 2) gate2431 = gate2431.observe(exposed(arm.root));
		if (gate2431.probe == 3) gate2431 = gate2431.observe(exposed(arm.joint));
		if (gate2431.probe == 4) gate2431 = gate2431.observe(exposed(arm.tip));
		if (gate2431.accept()) return false;
		Location middle = arm.joint.getLocation().add(.5, .5, .5);
		var decision1162 = BloodGate.OctopusForm_connected_decision1.observe(SourceExit.clear(this, arm.root.getLocation().add(.5, .5, .5), middle, 0));
		if (decision1162.probe == 2) decision1162 = decision1162.observe(SourceExit.clear(this, middle, arm.tip.getLocation().add(.5, .5, .5), 0));
		return decision1162.accept();
	}

	private void advanceStrike() {
		Frame visible = frame;
		var liveBranch767 = BloodGate.OctopusForm_advanceStrike_branch1.observe(visible == null);
		if (liveBranch767.probe == 2) liveBranch767 = liveBranch767.observe(canStrike());
		if (liveBranch767.accept()) { striking.clear(); return; }
		double[] fronts = new double[visible.arms.length * 2];
		for (int i = 0; i < visible.arms.length; i++) {
			Arm arm = visible.arms[i];
			if (arm == null) continue;
			fronts[i*2] = arm.direction.getX();
			fronts[i*2+1] = arm.direction.getZ();
		}
		double reach = BloodRules.tentacle_strike(getCurrentTick(), lastAttackTick, attackRange, fronts);
		if (reach < 0) { striking.clear(); return; }
		if (reach == 0) return;
		Location chest = visible.center.clone().add(0, 1, 0);
		for (int i = striking.nextSetBit(0); i >= 0 && strikeHeld(visible.center); i = striking.nextSetBit(i + 1)) {
			Arm arm = i < visible.arms.length ? visible.arms[i] : null;
			if (!connected(arm)) { striking.clear(i); continue; }
			Location front = arm.base.clone().add(fronts[2*i], 0, fronts[2*i+1]);
			var gate2432 = BloodGate.OctopusForm_advanceStrike_gate1.observe(BlockSource.clearAim(chest, arm.direction, chest.distance(arm.base), null));
			if (gate2432.probe == 2) gate2432 = gate2432.observe(SourceExit.clear(this, arm.base, front, 0));
			if (gate2432.probe == 3) gate2432 = gate2432.observe(AirShield.blocksAttack(this, player.getEyeLocation(), arm.base));
			if (gate2432.accept()) {
				striking.clear(i);
				continue;
			}
			front.getWorld().spawnParticle(Particle.SPLASH, front, 3, .1, .1, .1, .02);
			affect(visible, arm, reach);
		}
		if (!BloodRules.cephalopod_strike(true, reach, attackRange, 0, 0)) striking.clear();
	}

	private boolean strikeHeld(final Location origin) {
		var policy = BloodGate.OctopusForm_strikeHeld;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.isStarted();
		        case 2 -> this.isRemoved();
		        case 3 -> this.formed;
		        case 4 -> this.player.isOnline();
		        case 5 -> this.player.isDead();
		        case 6 -> this.player.isSneaking();
		        case 7 -> this.player.getWorld() == origin.getWorld();
		        case 8 -> getAbility(this.player, OctopusForm.class) == this;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean canStrike() {
		return this.sourceBlock != null && this.strikeHeld(this.sourceBlock.getLocation())
				&& BloodRules.cephalopod_strike(false, 0, 0, duration > 0 ? getRunningTicks() : 0, duration)
				&& ownsForm();
	}

	private double facingAngle() {
        Vector direction = GeneralMethods.getBendingEye(player).getDirection();
        return Math.toDegrees(Math.atan2(direction.getZ(), direction.getX()));
    }

	private boolean mayStrikeTarget(final LivingEntity living) {
		var gate2433 = BloodGate.OctopusForm_mayStrikeTarget_gate1.observe(living == this.player);
		if (gate2433.probe == 2) gate2433 = gate2433.observe(living.isValid());
		if (gate2433.probe == 3) gate2433 = gate2433.observe(living.isDead());
		if (gate2433.probe == 4) gate2433 = gate2433.observe(living.isInvulnerable());
		if (gate2433.probe == 5) gate2433 = gate2433.observe(living.hasMetadata("BendingImmunity"));
		if (gate2433.probe == 6) gate2433 = gate2433.observe(AirWallImpact.allowed(this, living));
		if (gate2433.accept()) return false;
		if (living instanceof Player victim) {
			var decision1163 = BloodGate.OctopusForm_mayStrikeTarget_decision1.observe(victim.getGameMode() != GameMode.CREATIVE);
			if (decision1163.probe == 2) decision1163 = decision1163.observe(victim.getGameMode() != GameMode.SPECTATOR);
			if (decision1163.probe == 3) decision1163 = decision1163.observe(this.player.canSee(victim));
			return decision1163.accept();
		}
		return true;
	}

	private static boolean loaded(final Location point) {
		final var world = point.getWorld();
		return point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private boolean inReach(Frame visible, Arm arm, LivingEntity target, double reach) {
		// Adjacent arms cannot strike into a hole in the ring, even where their broad-phase boxes overlap.
		var box = target.getBoundingBox();
		double x = box.getCenterX() - visible.center.getX(), z = box.getCenterZ() - visible.center.getZ();
		Location base = arm.base;
		double[] boxData = {base.getX(), base.getY(), base.getZ(), box.getMinX(), box.getMinY(), box.getMinZ(),
				box.getMaxX(), box.getMaxY(), box.getMaxZ()};
		int contact = BloodRules.torrent_contact(x, z, arm.direction.getX(), arm.direction.getZ(),
				Math.hypot(x, z), visible.sectorCosine, reach, boxData);
		var decision1164 = BloodGate.OctopusForm_inReach_decision1.observe(contact == 1);
		if (decision1164.probe == 2) decision1164 = decision1164.observe(contact == 2);
		if (decision1164.probe == 3) decision1164 = decision1164.observe(SourceExit.clear(this, base, new Location(base.getWorld(), boxData[0], boxData[1], boxData[2]), 0));
		return decision1164.accept();
	}

	private void affect(Frame visible, Arm arm, double reach) {
		Location location = arm.base, origin = visible.center;
		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, location, reach)) {
			if (!this.strikeHeld(origin)) return;
			if (!(entity instanceof LivingEntity living)) continue;
			var liveBranch768 = BloodGate.OctopusForm_affect_branch1.observe(strikeHits.contains(living.getUniqueId()));
			if (liveBranch768.probe == 2) liveBranch768 = liveBranch768.observe(this.mayStrikeTarget(living));
			if (liveBranch768.probe == 3) liveBranch768 = liveBranch768.observe(loaded(living.getLocation()));
			if (liveBranch768.probe == 4) liveBranch768 = liveBranch768.observe(inReach(visible, arm, living, reach));
			if (liveBranch768.accept()) continue;
			if (!connected(arm)) return;
			strikeHits.add(living.getUniqueId());

			if (!DamageHandler.damageEntityConfirmed(living, this.damage, this)) continue;
			var gate2434 = BloodGate.OctopusForm_affect_gate1.observe(this.strikeHeld(origin));
			if (gate2434.probe == 2) gate2434 = gate2434.observe(this.mayStrikeTarget(living));
			if (gate2434.probe == 3) gate2434 = gate2434.observe(connected(arm));
			if (gate2434.accept()) continue;
			double[] impulse = new double[2];
			int action = BloodRules.tide_strike_motion(location.getX() - origin.getX(), location.getZ() - origin.getZ(),
					knockback, living.isInsideVehicle(), impulse);
			if (action < 0) continue;
			if (action == 1) {
				final Vector push = new Vector(impulse[0], 0, impulse[1]);
				final Location destination = living.getLocation().add(push);
				var gate2435 = BloodGate.OctopusForm_affect_gate2.observe(loaded(destination));
				if (gate2435.probe == 2) gate2435 = gate2435.observe(GeneralMethods.isRegionProtectedFromBuild(this, destination));
				if (gate2435.accept()) {
					GeneralMethods.trySetVelocity(this, living, push, (target, actual) ->
							target == living && strikeHeld(origin) && mayStrikeTarget(living)
							&& Double.isFinite(actual.lengthSquared()) && loaded(living.getLocation().add(actual))
							&& !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation().add(actual)));
				}
			}
			AirAbility.breakBreathbendingHold(living);
		}
	}

	@Override
	public boolean allowBreakPlants() {
		return com.projectsevenhavens.util.BloodCatalog.OctopusForm.allowBreakPlants;
	}

	@Override
	public void progress() {
		if (!ownsForm()) { remove(); return; }
		int state = BloodRules.torrent_octopus_state(angleIncrement, radius, player.isSneaking(), sourceSelected,
				duration, getRunningTicks(), supplied());
		if (state != 0) {
			if (state == 1) this.bPlayer.addCooldown(this);
			this.remove();
			return;
		} else {
			var liveBranch769 = BloodGate.OctopusForm_progress_branch1.observe(supplied());
			if (liveBranch769.probe == 2) liveBranch769 = liveBranch769.observe(selectionValid());
			if (liveBranch769.accept()) {
			this.remove();
			return;
		}
		}

		// Shared terrain travel advances every tick, independently of the form's attack cadence.
		double[] pose = new double[5];
		int action = BloodRules.finalingress_pose(settingUp, portable, sourceSelected, forming, formed,
				getRunningTicks(), interval, startAngle, angle, currentFormHeight, stepCounter, totalStepCount,
				currentAnimationStep, formClock, pose);
		if (action == 1) { gather(); return; }
		final Random random = new Random();
		if (action != 0) {
			this.time = System.currentTimeMillis();
			final Location location = this.player.getLocation();

			if (action == 2) {
				if (BloodGate.OctopusForm_sneakEdge.observe(player.isSneaking()).accept()) form();
				else playFocusWaterEffect(player, selected);
			} else if (action == 3) {
				var gate2436 = BloodGate.OctopusForm_progress_gate1.observe(loaded(sourceLocation));
				if (gate2436.probe == 2) gate2436 = gate2436.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceLocation));
				if (gate2436.probe == 3) gate2436 = gate2436.observe(source == null);
				if (gate2436.probe == 4) gate2436 = gate2436.observe(source.isExposed());
				if (gate2436.accept()) {
					remove();
					return;
				}
				double[] delta = new double[3];
				int result = BloodRules.torrent_octopus_source(location.getX() - sourceLocation.getX(),
						location.getZ() - sourceLocation.getZ(), location.getBlockY() - sourceBlock.getY(), radius, delta);
				if (result == 1) {
					incrementStep();
					WaterSourceVolume.releaseLayer(source);
					source = null;
					startAngle = 0;
					angle = 0;
				} else {
					var gate2437 = BloodGate.OctopusForm_progress_gate2.observe(result < 0);
					if (gate2437.probe == 2) gate2437 = gate2437.observe(advanceSource(new Vector(delta[0], delta[1], delta[2])));
					if (gate2437.accept()) { remove(); return; }
				}
			} else {
				var liveBranch770 = BloodGate.OctopusForm_progress_branch2.observe(action == 4);
				if (liveBranch770.probe == 2) liveBranch770 = liveBranch770.observe(action == 5);
				if (liveBranch770.accept()) {
				angle = pose[0];
				currentFormHeight = pose[1];
				armParts = (int) pose[4];
				stepCounter = (int) pose[2];
				currentAnimationStep = (int) pose[3];
				if (random.nextInt(shape[forming ? 3 : 4]) == 0) playWaterbendingSound(player.getLocation());
				formOctopus();
				if (action == 5) incrementStep();
			} else {
				this.remove();
				return;
			}
			}
		}
		var effectGate466 = BloodGate.OctopusForm_progress_effect1.observe(striking.isEmpty());
		if (effectGate466.probe == 2) effectGate466 = effectGate466.observe(isRemoved());
		if (effectGate466.accept()) advanceStrike();
	}

	private boolean advanceSource(Vector step) {
		double[] path = new double[30];
		BloodRules.tide_lift_path(step.getX(), step.getY(), step.getZ(), path);
		for (int i = 0; i < path.length; i += 3) {
			Location point = sourceLocation.clone().add(path[i], path[i + 1], path[i + 2]);
			var gate2438 = BloodGate.OctopusForm_advanceSource_gate1.observe(loaded(point));
			if (gate2438.probe == 2) gate2438 = gate2438.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
			if (gate2438.accept() || isRemoved() || !loaded(point)) return false;
			Block cell = point.getBlock();
			var gate2439 = BloodGate.OctopusForm_advanceSource_gate2.observe(cell.equals(sourceBlock));
			if (gate2439.probe == 2) gate2439 = gate2439.observe(cell.isPassable());
			if (gate2439.probe == 3) gate2439 = gate2439.observe(TempBlock.isTempBlock(cell));
			if (gate2439.probe == 4) gate2439 = gate2439.observe(cell.getState() instanceof org.bukkit.block.TileState);
			if (gate2439.accept()) return false;
		}
		sourceLocation.add(step);
		Block next = sourceLocation.getBlock();
		if (next.equals(sourceBlock)) return true;
		WaterSourceVolume.releaseLayer(source);
		var gate2440 = BloodGate.OctopusForm_advanceSource_gate3.observe(contactWater(next));
		if (gate2440.probe == 2) gate2440 = gate2440.observe(TempBlock.isTempBlock(next));
		if (gate2440.accept() || isRemoved() || !next.isPassable()) return false;
		sourceBlock = next;
		source = new TempBlock(next, GeneralMethods.getWaterData(0), this).setBendableSource(false);
		if (!isRemoved() && source.isExposed()) return true;
		WaterSourceVolume.releaseLayer(source);
		return false;
	}

	private void formOctopus() {
		final Location location = this.player.getLocation();
		frame = null;
		this.newBlocks.clear();
		final ArrayList<Block> doneBlocks = new ArrayList<Block>();

		double[] bearings = new double[37];
		double[] rim = new double[(bearings.length - 1) * 4];
		for (double at = startAngle; at < angle; at = bearings[bearings.length-1]) {
			int count = BloodRules.tentacle_arc(at, angle, shape[7], bearings);
			for (int i = 0; i < count; i++) {
				double phi = Math.toRadians(bearings[i]);
				rim[4*i] = Math.cos(phi);
				rim[4*i+1] = Math.sin(phi);
			}
			double sampledRadius = radius;
			BloodRules.cephalopod_rim(sampledRadius, count, rim);
			for (int i = 0; i < count && bearings[i] < angle; i++) {
				if (sampledRadius != radius) BloodRules.cephalopod_rim(sampledRadius = radius, count, rim);
				Block block = location.clone().add(rim[4*i+2], 0, rim[4*i+3]).getBlock();
				if (!doneBlocks.contains(block)) {
					addBaseWater(block);
					doneBlocks.add(block);
				}
			}
		}
		for (int p = 8; p < 8 + 2 * footingCount; p += 2) {
			freezeBelow(location.clone().add(shape[p], 0, shape[p + 1]).getBlock());
		}

		int points = BloodRules.torrent_arms(facingAngle(), angleIncrement, currentAnimationStep, joints);
		Arm[] arms = new Arm[points];
		if (limbOffsets.length != points * 8) limbOffsets = new double[points * 8];
		for (int arm = 0; arm < points; arm++) {
			double phi = Math.toRadians(joints[arm * 3]);
			limbOffsets[8*arm] = Math.cos(phi);
			limbOffsets[8*arm + 1] = Math.sin(phi);
		}
		double plannedRadius = radius;
		if (points > 0) BloodRules.tentacle_limbs(plannedRadius, joints, limbOffsets);
		for (int arm = 0; arm < points; arm++) {
			if (plannedRadius != radius) BloodRules.tentacle_limbs(plannedRadius = radius, joints, limbOffsets);
			int offset = 8*arm;
			Vector direction = new Vector(limbOffsets[offset], 0, limbOffsets[offset+1]);
			Location base = location.clone().add(limbOffsets[offset+2], 0, limbOffsets[offset+3]);
			// A ten-degree ring sample can skip the exact cell at the foot of an arm.
			var liveBranch771 = BloodGate.OctopusForm_formOctopus_branch1.observe((armParts & 1) != 0);
			if (liveBranch771.probe == 2) liveBranch771 = liveBranch771.observe(loaded(base));
			if (liveBranch771.probe == 3) liveBranch771 = liveBranch771.observe(doneBlocks.contains(base.getBlock()));
			if (liveBranch771.accept()) {
				addBaseWater(base.getBlock());
				doneBlocks.add(base.getBlock());
			}
			arms[arm] = tentacle(base, direction, arm);
			if (isRemoved()) return;
		}

		for (final TempBlock block : this.blocks) {
			if (!this.newBlocks.contains(block)) {
				WaterSourceVolume.releaseLayer(block);
			}
		}

		this.blocks.clear();
		this.blocks.addAll(this.newBlocks);

		switch (BloodRules.cephalopod_frame(currentFormHeight, blocks.isEmpty(), isRemoved(), angleIncrement, rim)) {
			case -1 -> remove();
			case 1 -> frame = new Frame(location, arms, Math.cos(Math.toRadians(rim[0])));
		}
	}

	private static final int[] FORM = new int[22];
	private static final int RELEASE_ORDER = BloodRules.spouting_form(FORM);

	private Arm tentacle(Location base, Vector direction, int arm) {
		// Anchor to this frame's ring, including a newly placed root after the player moved.
		// A blocked or covered root suppresses only its own arm.
		int jointHeight = FORM[6 + armParts];
		var gate2441 = BloodGate.OctopusForm_tentacle_gate1.observe(jointHeight == 0);
		if (gate2441.probe == 2) gate2441 = gate2441.observe(loaded(base));
		if (gate2441.accept()) return null;
		TempBlock root = TempBlock.get(base.getBlock());
		var gate2442 = BloodGate.OctopusForm_tentacle_gate2.observe(root == null);
		if (gate2442.probe == 2) gate2442 = gate2442.observe(this.newBlocks.contains(root));
		if (gate2442.probe == 3) gate2442 = gate2442.observe(root.isExposed());
		if (gate2442.accept()) return null;

		int offset = 8*arm;
		double tipX = limbOffsets[offset+6], tipZ = limbOffsets[offset+7];
		Location strikeBase = base.clone().add(0, jointHeight, 0);
		TempBlock joint = addWater(strikeBase.clone().add(limbOffsets[offset+4], 0, limbOffsets[offset+5]).getBlock());
		if (joint == null) return null;
		int tipHeight = FORM[14 + armParts];
		if (tipHeight == 0) return null;
		TempBlock tip = addWater(base.clone().add(0, tipHeight, 0).add(tipX, 0, tipZ).getBlock());
		return tip == null ? null : new Arm(root, joint, tip, strikeBase, direction);
	}

	private TempBlock addWater(final Block block) {
		var gate2443 = BloodGate.OctopusForm_addWater_gate1.observe(isRemoved());
		if (gate2443.probe == 2) gate2443 = gate2443.observe(loaded(block.getLocation()));
		if (gate2443.probe == 3) gate2443 = gate2443.observe(selected != null);
		if (gate2443.probe == 4) gate2443 = gate2443.observe(selected.matchesIce(block));
		if (gate2443.probe == 5) gate2443 = gate2443.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
		if (gate2443.probe == 6) gate2443 = gate2443.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate2443.accept()) return null;

		var decision1165 = BloodGate.OctopusForm_addWater_decision1.observe(isFire(block));
		if (decision1165.probe == 2) decision1165 = decision1165.observe(isAir(block.getType()));
		if (decision1165.probe == 3) decision1165 = decision1165.observe(block.getType() == Material.LAVA);
		boolean reactive = decision1165.accept();
		int plan = FORM[reactive ? 1 : 0];
		while (plan != 0) {
			int operation = plan & 15;
			plan >>>= 4;
			switch (operation) {
				case BloodRules.SPOUTING_OP_TOUCH -> { if (!contactWater(block)) return null; }
				case BloodRules.SPOUTING_OP_RESOLVE -> plan = FORM[TempBlock.isTempBlock(block) ? 3 : 2];
				case BloodRules.SPOUTING_OP_REUSE -> {
					TempBlock layer = TempBlock.get(block);
					var effectGate467 = BloodGate.OctopusForm_addWater_effect1.observe(blocks.contains(layer));
					if (effectGate467.probe == 2) effectGate467 = effectGate467.observe(newBlocks.contains(layer));
					if (effectGate467.probe == 3) effectGate467 = effectGate467.observe(layer.isExposed());
					if (effectGate467.accept()) newBlocks.add(layer);
					return newBlocks.contains(layer) && layer.isExposed() ? layer : null;
				}
				case BloodRules.SPOUTING_OP_BENDABLE -> {
					var gate2444 = BloodGate.OctopusForm_addWater_gate2.observe(isWaterbendable(player, block));
					if (gate2444.probe == 2) gate2444 = gate2444.observe(FireAbility.isFire(block.getType()));
					if (gate2444.probe == 3) gate2444 = gate2444.observe(isAir(block.getType()));
					if (gate2444.accept()) return null;
				}
				case BloodRules.SPOUTING_OP_BUBBLE -> {
					var gate2445 = BloodGate.OctopusForm_addWater_gate3.observe(isWater(block));
					if (gate2445.probe == 2) gate2445 = gate2445.observe(TempBlock.isTempBlock(block));
					if (gate2445.accept()) {
						block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(0.5, 0.5, 0.5), 5, Math.random(), Math.random(), Math.random(), 0, null, true);
					}
				}
				case BloodRules.SPOUTING_OP_CREATE -> {
					TempBlock water = new TempBlock(block, GeneralMethods.getWaterData(0), this).setBendableSource(false);
					var gate2446 = BloodGate.OctopusForm_addWater_gate4.observe(water.isExposed());
					if (gate2446.probe == 2) gate2446 = gate2446.observe(isRemoved());
					if (gate2446.accept()) {
						newBlocks.add(water);
						return water;
					}
					WaterSourceVolume.releaseLayer(water);
				}
				default -> throw new IllegalStateException("Unknown OctopusForm water operation");
			}
		}
		return null;
	}

	private void addBaseWater(final Block block) {
		this.freezeBelow(block);
		this.addWater(block);
	}

	private void freezeBelow(final Block block) {
        var gate2447 = BloodGate.OctopusForm_freezeBelow_gate1.observe(isRemoved());
        if (gate2447.probe == 2) gate2447 = gate2447.observe(footing.size() >= shape[5]);
        if (gate2447.probe == 3) gate2447 = gate2447.observe(Reaction.COLD_FREEZES_WATER.enabled());
        if (gate2447.accept()) return;
		final Block toFreeze = block.getRelative(BlockFace.DOWN);
		for (int stage = 4; stage <= 5; stage++) {
			for (int plan = FORM[stage]; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.SPOUTING_OP_ICE -> { if (!bPlayer.canIcebend()) return; }
					case BloodRules.SPOUTING_OP_LOADED -> { if (!loaded(toFreeze.getLocation())) return; }
					case BloodRules.SPOUTING_OP_WET -> { if (!isWater(toFreeze)) return; }
					case BloodRules.SPOUTING_OP_UNCLAIMED -> { if (TempBlock.isTempBlock(toFreeze)) return; }
					case BloodRules.SPOUTING_OP_TILE -> { if (toFreeze.getState() instanceof org.bukkit.block.TileState) return; }
					case BloodRules.SPOUTING_OP_PROTECT -> { if (GeneralMethods.isRegionProtectedFromBuild(this, toFreeze.getLocation())) return; }
					case BloodRules.SPOUTING_OP_VACANT -> {
						if (!toFreeze.getWorld().getNearbyEntities(toFreeze.getLocation().add(.5, .5, .5), .5, .5, .5,
								entity -> entity instanceof LivingEntity).isEmpty()) return;
					}
					case BloodRules.SPOUTING_OP_RECHECK -> { if (isRemoved()) return; }
					case BloodRules.SPOUTING_OP_FREEZE -> {
						var ice = new TempBlock(toFreeze, Material.ICE.createBlockData(), this).setCanSuffocate(false)
								.surface(ElementalPart.ICE, null);
						var effectGate468 = BloodGate.OctopusForm_freezeBelow_effect1.observe(ice.isExposed());
						if (effectGate468.probe == 2) effectGate468 = effectGate468.observe(isRemoved());
						if (effectGate468.accept()) footing.add(ice);
						else WaterSourceVolume.releaseLayer(ice);
					}
					default -> throw new IllegalStateException("Unknown OctopusForm footing operation");
				}
			}
		}
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final OctopusForm form = getAbility(player, OctopusForm.class);
		if (form != null) {
			if (form.sourceBlock == null) {
				return false;
			} else if (form.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		for (int plan = RELEASE_ORDER; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.SPOUTING_OP_RESET -> {
					frame = null;
					striking.clear();
					strikeHits.clear();
				}
				case BloodRules.SPOUTING_OP_PORTABLE -> WaterSourceVolume.releasePortable(this);
				case BloodRules.SPOUTING_OP_RETIRE -> super.remove();
				case BloodRules.SPOUTING_OP_THAW -> {
					for (TempBlock ice : footing) {
						if (!ice.isReverted()) ice.setRevertTime(TempBlock.terrainRecoveryTime());
					}
					footing.clear();
				}
				case BloodRules.SPOUTING_OP_REFUND -> returnWater();
				case BloodRules.SPOUTING_OP_SOURCE -> WaterSourceVolume.releaseLayer(source);
				case BloodRules.SPOUTING_OP_PREVIOUS -> {
					for (TempBlock layer : blocks) WaterSourceVolume.releaseLayer(layer);
				}
				case BloodRules.SPOUTING_OP_CURRENT -> {
					for (TempBlock layer : newBlocks) WaterSourceVolume.releaseLayer(layer);
				}
				default -> throw new IllegalStateException("Unknown OctopusForm release operation");
			}
		}
	}

	private void returnWater() {
        var gate2448 = BloodGate.OctopusForm_returnWater_gate1.observe(borrowedBottle);
        if (gate2448.probe == 2) gate2448 = gate2448.observe(sourceBlock == null);
        if (gate2448.probe == 3) gate2448 = gate2448.observe(sourceBlock.getWorld() != player.getWorld());
        if (gate2448.accept()) return;
        borrowedBottle = false;
        int refund = BloodRules.tentacle_refund(borrowedRecovered, !borrowedRecovered && WaterReturn.canRefill(player), source != null, true);
        if (refund == 1) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.recover(this, () -> true);
            return;
        }
		if (refund == 3) {
			WaterSourceVolume.releaseLayer(this.source);
			new WaterReturn(this.player, this.source.getLocation().getBlock());
			this.source = null;
		} else {
			final Location location = this.player.getLocation();
			final double rtheta = Math.toRadians(this.startAngle);
			final Block block = ringPosition(location.clone(), rtheta).getBlock();
			new WaterReturn(this.player, block);
		}
	}

	@Override
	public Location getLocation() {
		var gate2449 = BloodGate.OctopusForm_getLocation_gate1.observe(portable);
		if (gate2449.probe == 2) gate2449 = gate2449.observe(sourceSelected);
		if (gate2449.probe == 3) gate2449 = gate2449.observe(sourceLocation != null);
		if (gate2449.accept()) return sourceLocation.clone();
		if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		} else if (this.sourceLocation != null) {
			return this.sourceLocation;
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public String getName() {
		return "OctopusForm";
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.OctopusForm.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.OctopusForm.isHarmlessAbility;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public boolean isSourceSelected() {
		return this.sourceSelected;
	}

	public void setSourceSelected(final boolean sourceSelected) {
		this.sourceSelected = sourceSelected;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isForming() {
		return this.forming;
	}

	public void setForming(final boolean forming) {
		this.forming = forming;
	}

	public boolean isFormed() {
		return this.formed;
	}

	public void setFormed(final boolean formed) {
		this.formed = formed;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public int getCurrentAnimationStep() {
		return this.currentAnimationStep;
	}

	public void setCurrentAnimationStep(final int currentAnimationStep) {
		this.currentAnimationStep = currentAnimationStep;
	}

	public int getStepCounter() {
		return this.stepCounter;
	}

	public void setStepCounter(final int stepCounter) {
		this.stepCounter = stepCounter;
	}

	public int getTotalStepCount() {
		return this.totalStepCount;
	}

	public void setTotalStepCount(final int totalStepCount) {
		this.totalStepCount = totalStepCount;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getAttackRange() {
		return this.attackRange;
	}

	public void setAttackRange(final double attackRange) {
		this.attackRange = attackRange;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getStartAngle() {
		return this.startAngle;
	}

	public void setStartAngle(final double startAngle) {
		this.startAngle = startAngle;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getCurrentFormHeight() {
		return this.currentFormHeight;
	}

	public void setCurrentFormHeight(final double currentFormHeight) {
		this.currentFormHeight = currentFormHeight;
		this.armParts = BloodRules.finalingress_height(currentFormHeight);
	}

	public double getAngleIncrement() {
		return this.angleIncrement;
	}

	public void setAngleIncrement(final double angleIncrement) {
		this.angleIncrement = angleIncrement;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public Location getSourceLocation() {
		return this.sourceLocation;
	}

	public void setSourceLocation(final Location sourceLocation) {
		this.sourceLocation = sourceLocation;
	}

	public ArrayList<TempBlock> getBlocks() {
		return this.blocks;
	}

	public ArrayList<TempBlock> getNewBlocks() {
		return this.newBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return formed ? ElementalPart.WATER : ElementalPart.NONE;
    }
}
