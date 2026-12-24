package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.interaction.EffectTravel;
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
	private int currentAnimationStep;
	private int stepCounter;
	private int totalStepCount;
	private long time;
	private long lastAttackTick = Long.MIN_VALUE;
	// Each sector follows its rendered arm. A missing arm never joins a punch already in progress.
	private record Arm(TempBlock root, TempBlock joint, TempBlock tip, Location base, Vector direction) {}
	private record Frame(Location center, Arm[] arms, double sectorCosine) {}
	private Frame frame;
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
			if (oldOctopus.formed) {
				oldOctopus.attack();
				return;
			} else if (oldOctopus.sourceSelected) {
				oldOctopus.remove();
			} else return;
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
		this.currentAnimationStep = 1;
		this.stepCounter = 0;
		this.totalStepCount = 3;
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
		this.blocks = new ArrayList<TempBlock>();
		this.newBlocks = new ArrayList<TempBlock>();

		this.time = System.currentTimeMillis();

        borrowedRecovered = com.projectsevenhavens.waterbending.util.WaterSourceVolume.hasRecovered(this);
		if (supplied == null && !borrowedRecovered) {
            recalculateAttributes();
            sourceBlock = WaterSourceVolume.followUp(this,
                    BlockSource.getWaterSourceBlock(player, selectRange, ClickType.LEFT_CLICK, true, true, bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
        }
        if (sourceBlock == null) {
            Location eye = GeneralMethods.getBendingEye(player);
            Location at = supplied != null ? supplied.getLocation() : eye.clone().add(eye.getDirection());
            if (!loaded(at) || !at.getBlock().getType().isAir() || TempBlock.isTempBlock(at.getBlock())
                    || GeneralMethods.isRegionProtectedFromBuild(this, at)
                    || !WaterSourceVolume.selectPortable(this)) {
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
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();

	static void slotChanged(Player player, int newSlot) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		if (form != null && !form.supplied() && form.ownerSlot != newSlot) form.remove();
	}

	static void bindingChanged(Player player, int slot) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		if (form != null && form.ownerSlot == slot) form.remove();
	}

	static void release(Player player) {
		OctopusForm form = getAbility(player, OctopusForm.class);
		if (form != null && !form.sourceSelected) form.remove();
	}

	private boolean ownsForm() {
		return !isRemoved() && player.isOnline() && !player.isDead() && sourceBlock != null
				&& player.getWorld() == sourceBlock.getWorld()
				&& getName().equalsIgnoreCase(bPlayer.getAbilities().get(ownerSlot))
				&& bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
	}

	private boolean selectionValid() {
		return selected != null && selected.matches(sourceBlock) && getRunningTicks() < 1200
				&& sourceBlock.getLocation().distanceSquared(player.getLocation()) <= selectRange * selectRange
				&& !GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())
				&& (portable ? WaterSourceVolume.available(this) : isSource(player, sourceBlock));
	}

    private boolean supplied() { return borrowedBottle || forming || formed; }

    @Override public boolean consumesSustainedStamina() { return supplied(); }

    @Override public boolean isCollidable() { return supplied(); }

    private boolean pay() {
        return !isRemoved() && com.projectsevenhavens.ability.util.Stamina.spend(this, false);
    }

	private void incrementStep() {
		if (this.sourceSelected) {
			this.sourceSelected = false;
			this.settingUp = true;
		} else if (this.settingUp) {
			this.settingUp = false;
			this.forming = true;
		} else if (this.forming) {
			this.forming = false;
			this.formed = true;
		}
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
        if (!sourceSelected || sourceBlock == null || sourceBlock.getWorld() != player.getWorld()) return;
		if (!ownsForm() || !selectionValid()) { remove(); return; }
        if (!portable) {
            if (!WaterSourceVolume.canSelect(this, sourceBlock, WaterSourceVolume.RING_UNITS)) remove();
            else if (!isRemoved()) incrementStep();
            return;
        }
        if (!WaterSourceVolume.usePortable(this, this::pay)) { remove(); return; }
        if (isRemoved()) return;
        borrowedBottle = true;
        incrementStep();
		source = new TempBlock(sourceBlock, GeneralMethods.getWaterData(0), this).setBendableSource(false);
		if (isRemoved() || !source.isExposed()) {
			WaterSourceVolume.releaseLayer(source);
			if (!isRemoved()) remove();
		}
    }

    private void gather() {
        Location center = player.getLocation();
        // Begin the base on the side where the incoming water touches the ring.
        double bearing = Math.round(Math.toDegrees(Math.atan2(sourceBlock.getZ() + .5 - center.getZ(),
                sourceBlock.getX() + .5 - center.getX())));
        double phi = Math.toRadians(bearing);
        center.setY(center.getBlockY() + .5);
        Location entry = center.add(radius * Math.cos(phi), 0, radius * Math.sin(phi));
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
		if (visible == null || !striking.isEmpty() || !canStrike() || now == lastAttackTick || bPlayer.isOnCooldown("OctopusAttack")
				|| !Double.isFinite(attackRange) || attackRange <= 0) return;
		for (int i = 0; i < visible.arms.length; i++) {
			if (connected(visible.arms[i])) striking.set(i);
		}
		if (striking.isEmpty() || isRemoved()) return;
		strikeHits.clear();
		this.lastAttackTick = now;
		this.bPlayer.addCooldown("OctopusAttack", this.usageCooldown);
	}

	private boolean exposed(TempBlock layer) {
		return layer.isExposed() && layer.getBlock().getType() == Material.WATER
				&& CastChecks.permitted(this, layer.getLocation());
	}

	private boolean connected(Arm arm) {
		if (arm == null || !exposed(arm.root) || !exposed(arm.joint) || !exposed(arm.tip)) return false;
		Location middle = arm.joint.getLocation().add(.5, .5, .5);
		return SourceExit.clear(this, arm.root.getLocation().add(.5, .5, .5), middle, 0)
				&& SourceExit.clear(this, middle, arm.tip.getLocation().add(.5, .5, .5), 0);
	}

	private void advanceStrike() {
		Frame visible = frame;
		if (visible == null || !canStrike() || !Double.isFinite(attackRange) || attackRange <= 0) { striking.clear(); return; }
		double reach = EffectTravel.reach(getCurrentTick() - lastAttackTick, WaterPace.ATTACK.scale(1.0), Math.min(attackRange, 16));
		if (reach == 0) return;
		Location chest = visible.center.clone().add(0, 1, 0);
		for (int i = striking.nextSetBit(0); i >= 0 && strikeHeld(visible.center); i = striking.nextSetBit(i + 1)) {
			Arm arm = i < visible.arms.length ? visible.arms[i] : null;
			if (!connected(arm)) { striking.clear(i); continue; }
			Location front = arm.base.clone().add(arm.direction.clone().multiply(reach));
			if (!BlockSource.clearAim(chest, arm.direction, chest.distance(arm.base), null)
					|| !SourceExit.clear(this, arm.base, front, 0) || AirShield.blocksAttack(this, player.getEyeLocation(), arm.base)) {
				striking.clear(i);
				continue;
			}
			front.getWorld().spawnParticle(Particle.SPLASH, front, 3, .1, .1, .1, .02);
			affect(visible, arm, reach);
		}
		if (reach >= Math.min(attackRange, 16)) striking.clear();
	}

	private boolean strikeHeld(final Location origin) {
		return this.isStarted() && !this.isRemoved() && this.formed && this.player.isOnline() && !this.player.isDead()
				&& this.player.isSneaking() && this.player.getWorld() == origin.getWorld()
				&& getAbility(this.player, OctopusForm.class) == this;
	}

	private boolean canStrike() {
		return this.sourceBlock != null && this.strikeHeld(this.sourceBlock.getLocation())
				&& (this.duration <= 0 || getRunningTicks() * 50L <= this.duration)
				&& ownsForm();
	}

	private double facingAngle() {
        Vector direction = GeneralMethods.getBendingEye(player).getDirection();
        return Math.toDegrees(Math.atan2(direction.getZ(), direction.getX()));
    }

	private boolean mayStrikeTarget(final LivingEntity living) {
		if (living == this.player || !living.isValid() || living.isDead() || living.isInvulnerable()
				|| living.hasMetadata("BendingImmunity") || !AirWallImpact.allowed(this, living)) return false;
		if (living instanceof Player victim) {
			return victim.getGameMode() != GameMode.CREATIVE && victim.getGameMode() != GameMode.SPECTATOR
					&& this.player.canSee(victim);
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
		if (x * arm.direction.getX() + z * arm.direction.getZ() < Math.hypot(x, z) * visible.sectorCosine - 1e-8) return false;
		Location base = arm.base;
		Location contact = new Location(base.getWorld(), Math.clamp(base.getX(), box.getMinX(), box.getMaxX()),
				Math.clamp(base.getY(), box.getMinY(), box.getMaxY()), Math.clamp(base.getZ(), box.getMinZ(), box.getMaxZ()));
		double distanceSquared = contact.distanceSquared(base);
		return distanceSquared <= reach * reach && (distanceSquared < .0002 || SourceExit.clear(this, base, contact, 0));
	}

	private void affect(Frame visible, Arm arm, double reach) {
		Location location = arm.base, origin = visible.center;
		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, location, reach)) {
			if (!this.strikeHeld(origin)) return;
			if (!(entity instanceof LivingEntity living) || strikeHits.contains(living.getUniqueId()) || !this.mayStrikeTarget(living)
					|| !loaded(living.getLocation()) || !inReach(visible, arm, living, reach)) continue;
			if (!connected(arm)) return;
			strikeHits.add(living.getUniqueId());

			if (!DamageHandler.damageEntityConfirmed(living, this.damage, this)) continue;
			if (!this.strikeHeld(origin) || !this.mayStrikeTarget(living) || !connected(arm)) continue;
			final double knock = Math.min(4, this.knockback);
			if (Double.isFinite(knock) && !living.isInsideVehicle()) {
				final Vector push = GeneralMethods.getDirection(origin, location).setY(0);
				if (push.lengthSquared() < 1e-10) continue;
				push.normalize().multiply(knock);
				final Location destination = living.getLocation().add(push);
				if (loaded(destination) && !GeneralMethods.isRegionProtectedFromBuild(this, destination)) {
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
		return false;
	}

	@Override
	public void progress() {
		if (!ownsForm() || !Double.isFinite(angleIncrement) || angleIncrement <= 0
				|| !Double.isFinite(radius) || radius <= 0) {
			this.remove();
			return;
		} else if (!this.player.isSneaking() && !this.sourceSelected) {
			this.remove();
			return;
		} else if (this.duration > 0 && getRunningTicks() * 50L > this.duration) {
			if (supplied()) this.bPlayer.addCooldown(this);
			this.remove();
			return;
		} else if (!supplied() && !selectionValid()) {
			this.remove();
			return;
		}

		// Shared terrain travel advances every tick, independently of the form's attack cadence.
		if (settingUp && !portable) {
			gather();
			return;
		}

		final Random random = new Random();

		if (cadence.due(getRunningTicks(), interval, WaterPace.ATTACK)) {
			this.time = System.currentTimeMillis();
			final Location location = this.player.getLocation();

			if (this.sourceSelected) {
				if (player.isSneaking()) form();
				else playFocusWaterEffect(player, selected);
			} else if (this.settingUp) {
				if (!loaded(sourceLocation) || GeneralMethods.isRegionProtectedFromBuild(this, sourceLocation)
						|| source == null || !source.isExposed()) {
					remove();
					return;
				}
				if (sourceBlock.getY() == location.getBlockY()
						&& sourceLocation.toVector().subtract(location.toVector()).setY(0).lengthSquared() <= radius * radius) {
					incrementStep();
					WaterSourceVolume.releaseLayer(source);
					source = null;
					startAngle = 0;
					angle = 0;
				} else {
					Vector step = sourceBlock.getY() != location.getBlockY()
							? new Vector(0, Integer.signum(location.getBlockY() - sourceBlock.getY()), 0)
							: location.toVector().subtract(sourceLocation.toVector()).setY(0);
					if (step.lengthSquared() > 1) step.normalize();
					if (step.lengthSquared() < 1e-10 || !advanceSource(step)) { remove(); return; }
				}
			} else if (this.forming) {
				if (this.angle - this.startAngle >= 360) {
					this.currentFormHeight += 1;
				} else {
					this.angle += 20;
				}

				if (random.nextInt(4) == 0) {
					playWaterbendingSound(this.player.getLocation());
				}

				this.formOctopus();
				if (this.currentFormHeight == 2) {
					this.incrementStep();
				}
			} else if (this.formed) {
				if (random.nextInt(7) == 0) {
					playWaterbendingSound(this.player.getLocation());
				}

				this.stepCounter += 1;
				if (this.stepCounter % this.totalStepCount == 0) {
					this.currentAnimationStep += 1;
				}
				if (this.currentAnimationStep > 8) {
					this.currentAnimationStep = 1;
				}
				this.formOctopus();
			} else {
				this.remove();
				return;
			}
		}
		if (!striking.isEmpty() && !isRemoved()) advanceStrike();
	}

	private boolean advanceSource(Vector step) {
		for (int i = 1; i <= 10; i++) {
			Location point = sourceLocation.clone().add(step.clone().multiply(i / 10d));
			if (!loaded(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
			Block cell = point.getBlock();
			if (!cell.equals(sourceBlock) && (!cell.isPassable() || TempBlock.isTempBlock(cell)
					|| cell.getState() instanceof org.bukkit.block.TileState)) return false;
		}
		sourceLocation.add(step);
		Block next = sourceLocation.getBlock();
		if (next.equals(sourceBlock)) return true;
		WaterSourceVolume.releaseLayer(source);
		if (!contactWater(next) || TempBlock.isTempBlock(next)) return false;
		sourceBlock = next;
		source = new TempBlock(next, GeneralMethods.getWaterData(0), this).setBendableSource(false);
		return source.isExposed();
	}

	private void formOctopus() {
		final Location location = this.player.getLocation();
		frame = null;
		this.newBlocks.clear();
		final ArrayList<Block> doneBlocks = new ArrayList<Block>();

		for (double theta = this.startAngle; theta < this.angle; theta += 10) {
			final double rtheta = Math.toRadians(theta);
			final Block block = location.clone().add(new Vector(this.radius * Math.cos(rtheta), 0, this.radius * Math.sin(rtheta))).getBlock();
			if (!doneBlocks.contains(block)) {
				this.addBaseWater(block);
				doneBlocks.add(block);
			}
		}
		for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) this.freezeBelow(location.clone().add(x, 0, z).getBlock());
        }

		final double tentacleAngle = facingAngle() + this.angleIncrement / 2;
		int astep = this.currentAnimationStep;
		int points = (int) Math.min(360, Math.ceil(360 / this.angleIncrement));
		Arm[] arms = new Arm[points];
		for (int arm = 0; arm < points; arm++) {
			double tangle = tentacleAngle + arm * this.angleIncrement;
			astep += 1;
			final double phi = Math.toRadians(tangle);
			Vector direction = new Vector(Math.cos(phi), 0, Math.sin(phi));
			Location base = location.clone().add(direction.clone().multiply(radius));
			// A ten-degree ring sample can skip the exact cell at the foot of an arm.
			if (currentFormHeight >= 1 && loaded(base) && !doneBlocks.contains(base.getBlock())) {
				addBaseWater(base.getBlock());
				doneBlocks.add(base.getBlock());
			}
			arms[arm] = tentacle(base, direction, astep);
			if (isRemoved()) return;
		}

		for (final TempBlock block : this.blocks) {
			if (!this.newBlocks.contains(block)) {
				WaterSourceVolume.releaseLayer(block);
			}
		}

		this.blocks.clear();
		this.blocks.addAll(this.newBlocks);

		if (this.blocks.isEmpty() && this.currentFormHeight >= 2) {
			this.remove();
		} else if (currentFormHeight >= 2 && !isRemoved()) {
			frame = new Frame(location, arms, Math.cos(Math.toRadians(Math.min(360, angleIncrement) / 2)));
		}
	}

	private Arm tentacle(Location base, Vector direction, int animationstep) {
		// Anchor to this frame's ring, including a newly placed root after the player moved.
		// A blocked or covered root suppresses only its own arm.
		if (currentFormHeight < 1 || !loaded(base)) return null;
		TempBlock root = TempBlock.get(base.getBlock());
		if (root == null || !this.newBlocks.contains(root) || !root.isExposed()) return null;

		animationstep = 1 + (animationstep - 1) % 8;
		Location strikeBase = base.clone().add(0, 1, 0);
		int bend = animationstep >= 3 && animationstep <= 7 ? 1 : 0;
		TempBlock joint = addWater(strikeBase.clone().add(direction.clone().multiply(bend)).getBlock());
		if (joint == null || currentFormHeight < 2) return null;
		int curl = switch (animationstep) {
			case 1 -> -1;
			case 4, 6 -> 1;
			case 5 -> 2;
			default -> 0;
		};
		TempBlock tip = addWater(base.clone().add(0, 2, 0).add(direction.clone().multiply(curl)).getBlock());
		return tip == null ? null : new Arm(root, joint, tip, strikeBase, direction);
	}

	private TempBlock addWater(final Block block) {
		if (isRemoved() || !loaded(block.getLocation()) || selected != null && selected.matchesIce(block)
				|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
				|| block.getState() instanceof org.bukkit.block.TileState) return null;

		if ((isFire(block) || isAir(block.getType()) || block.getType() == Material.LAVA) && !contactWater(block)) return null;
		if (TempBlock.isTempBlock(block)) {
			final TempBlock tblock = TempBlock.get(block);
			if (this.blocks.contains(tblock) && !this.newBlocks.contains(tblock) && tblock.isExposed()) {
				this.newBlocks.add(tblock);
			}
			return this.newBlocks.contains(tblock) && tblock.isExposed() ? tblock : null;
		} else if (this.isWaterbendable(this.player, block) || FireAbility.isFire(block.getType()) || isAir(block.getType())) {
			if (isWater(block) && !TempBlock.isTempBlock(block)) {
				block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(0.5, 0.5, 0.5), 5, Math.random(), Math.random(), Math.random(), 0, null, true);
			}
			TempBlock water = new TempBlock(block, GeneralMethods.getWaterData(0), this).setBendableSource(false);
			if (water.isExposed() && !isRemoved()) {
				this.newBlocks.add(water);
				return water;
			}
			WaterSourceVolume.releaseLayer(water);
		}
		return null;
	}

	private void addBaseWater(final Block block) {
		this.freezeBelow(block);
		this.addWater(block);
	}

	private void freezeBelow(final Block block) {
        if (isRemoved() || footing.size() >= 512 || !Reaction.COLD_FREEZES_WATER.enabled()) return;
		final Block toFreeze = block.getRelative(BlockFace.DOWN);
		if (bPlayer.canIcebend() && loaded(toFreeze.getLocation()) && isWater(toFreeze) && !TempBlock.isTempBlock(toFreeze)
				&& !(toFreeze.getState() instanceof org.bukkit.block.TileState)) {
			if (!GeneralMethods.isRegionProtectedFromBuild(this, toFreeze.getLocation()) && toFreeze.getWorld().getNearbyEntities(
                    toFreeze.getLocation().add(.5, .5, .5), .5, .5, .5, entity -> entity instanceof LivingEntity).isEmpty()) {
                if (isRemoved() || !isWater(toFreeze) || TempBlock.isTempBlock(toFreeze)) return;
                var ice = new TempBlock(toFreeze, Material.ICE.createBlockData(), this).setCanSuffocate(false)
                    .surface(ElementalPart.ICE, null);
                if (ice.isExposed() && !isRemoved()) footing.add(ice);
                else WaterSourceVolume.releaseLayer(ice);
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
		frame = null;
		striking.clear();
		strikeHits.clear();
        com.projectsevenhavens.waterbending.util.WaterSourceVolume.releasePortable(this);
		super.remove();
        for (TempBlock ice : footing) {
            if (!ice.isReverted()) ice.setRevertTime(TempBlock.terrainRecoveryTime());
        }
        footing.clear();
		this.returnWater();

		WaterSourceVolume.releaseLayer(this.source);
		for (final TempBlock block : this.blocks) WaterSourceVolume.releaseLayer(block);
		for (final TempBlock block : this.newBlocks) WaterSourceVolume.releaseLayer(block);

	}

	private void returnWater() {
        if (!borrowedBottle || sourceBlock == null || sourceBlock.getWorld() != player.getWorld()) return;
        borrowedBottle = false;
        if (borrowedRecovered || !WaterReturn.canRefill(player)) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.recover(this, () -> true);
            return;
        }
		if (this.source != null) {
			WaterSourceVolume.releaseLayer(this.source);
			new WaterReturn(this.player, this.source.getLocation().getBlock());
			this.source = null;
		} else {
			final Location location = this.player.getLocation();
			final double rtheta = Math.toRadians(this.startAngle);
			final Block block = location.clone().add(new Vector(this.radius * Math.cos(rtheta), 0, this.radius * Math.sin(rtheta))).getBlock();
			new WaterReturn(this.player, block);
		}
	}

	@Override
	public Location getLocation() {
		if (!portable && !sourceSelected && sourceLocation != null) return sourceLocation.clone();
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
