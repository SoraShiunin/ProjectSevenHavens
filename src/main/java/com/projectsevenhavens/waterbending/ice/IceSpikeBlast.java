package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;


import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.Random;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.ability.util.Stamina;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;
import com.projectsevenhavens.waterbending.util.WaterReturn;

public class IceSpikeBlast extends IceAbility {

	private boolean prepared;
	private boolean settingUp;
	private boolean progressing;
	private byte data;
	@Attribute("SlowPotency")
	private int slowPotency;
	@Attribute("Slow" + Attribute.DURATION) @DayNightFactor
	private int slowDuration;
	private long time;
	private final long[] cadence = {19, -1, 0};
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double collisionRadius;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private boolean portableSource;
	private int preparedSlot;
	private WaterSourceVolume.Selection selected;
	private boolean paidForIntercept;
	private boolean launching;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    private Player portableOwner;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location destination;
	private TempBlock source;
	private Material sourceType;

	public IceSpikeBlast(final Player player) {
        this(player, null);
    }

    private IceSpikeBlast(final Player player, Block portableOrigin) {
		super(player);

		var gate2831 = BloodGate.IceSpikeBlast_IceSpikeBlast_gate1.observe(bPlayer == null);
		if (gate2831.probe == 2) gate2831 = gate2831.observe(bPlayer.canBend(this));
		if (gate2831.probe == 3) gate2831 = gate2831.observe(bPlayer.canIcebend());
		if (gate2831.accept()) return;

		this.data = 0;
		this.interval = getConfig().getLong("Abilities.Water.IceSpike.Blast.Interval");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceSpike.Blast.SlowCooldown");
		this.collisionRadius = getConfig().getDouble("Abilities.Water.IceSpike.Blast.CollisionRadius");
		this.deflectRange = getConfig().getDouble("Abilities.Water.IceSpike.Blast.DeflectRange");
		this.range = getConfig().getDouble("Abilities.Water.IceSpike.Blast.Range");
		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Blast.Damage");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Blast.Cooldown");
		this.slowPotency = getConfig().getInt("Abilities.Water.IceSpike.Blast.SlowPotency");
		this.slowDuration = getConfig().getInt("Abilities.Water.IceSpike.Blast.SlowDuration");

		if (portableOrigin == null) paidForIntercept = intercept(player, true);
		var gate2832 = BloodGate.IceSpikeBlast_IceSpikeBlast_gate2.observe(bPlayer.isOnCooldown("IceSpikeBlast"));
		if (gate2832.probe == 2) gate2832 = gate2832.observe(Stamina.exhausted(player));
		if (gate2832.accept()) return;

        boolean recovered = WaterSourceVolume.hasRecovered(this);
        int[] actions = new int[4];
        int count = BloodRules.coldfront_sources(portableOrigin != null, recovered, paidForIntercept, actions);
        for (int i = 0; i < count; i++) {
            switch (actions[i]) {
                case BloodRules.COLDFRONT_OP_MUZZLE -> {
                    Location eye = GeneralMethods.getBendingEye(player);
                    Location at = eye.clone().add(eye.getDirection());
                    if (at.getBlockY() < at.getWorld().getMinHeight() || at.getBlockY() >= at.getWorld().getMaxHeight()
                            || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
                    portableOrigin = at.getBlock();
                }
                case BloodRules.COLDFRONT_OP_BOTTLE -> {
                    var gate2833 = BloodGate.IceSpikeBlast_IceSpikeBlast_gate3.observe(portableOrigin.getType().isAir());
                    if (gate2833.probe == 2) gate2833 = gate2833.observe(TempBlock.isTempBlock(portableOrigin));
                    if (gate2833.probe == 3) gate2833 = gate2833.observe(RegionProtection.isRegionProtected(this, portableOrigin.getLocation()));
                    if (gate2833.probe == 4) gate2833 = gate2833.observe(WaterSourceVolume.selectPortable(this));
                    if (gate2833.accept()) return;
                    portableSource = true;
                    prepare(portableOrigin);
                }
                case BloodRules.COLDFRONT_OP_RECENT -> sourceBlock = WaterSourceVolume.followUp(this,
                        BlockSource.recentWater(player, range, bPlayer.canPlantbend()), range, 3);
                case BloodRules.COLDFRONT_OP_FIND_ICE -> {
                    if (sourceBlock == null) sourceBlock = getIceSourceBlock(player, range);
                }
                case BloodRules.COLDFRONT_OP_PREPARE -> {
                    if (sourceBlock == null) continue;
                    var gate2834 = BloodGate.IceSpikeBlast_IceSpikeBlast_gate4.observe(RegionProtection.isRegionProtected(this, sourceBlock.getLocation()));
                    if (gate2834.probe == 2) gate2834 = gate2834.observe(WaterSourceVolume.isIceMaterial(sourceBlock.getType()));
                    if (gate2834.probe == 3) gate2834 = gate2834.observe(WaterSourceVolume.canSelect(this, sourceBlock, 3));
                    if (gate2834.accept()) return;
                    prepare(sourceBlock);
                    return;
                }
                case BloodRules.COLDFRONT_OP_FIELD -> {
                    WaterSourceVolume.explainPlantAccess(this, range);
                    new IceSpikePillarField(player);
                }
                default -> throw new IllegalStateException("Unknown IceSpike source action");
            }
        }
	}

	private boolean affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return false;
		var gate2835 = BloodGate.IceSpikeBlast_affect_gate1.observe(isRemoved());
		if (gate2835.probe == 2) gate2835 = gate2835.observe(hostile(player, entity));
		if (gate2835.accept()) return true;
		boolean human = entity instanceof Player;
		BendingPlayer victim = human ? BendingPlayer.getBendingPlayer((Player) entity) : null;
		boolean eligible = victim != null && victim.canBeSlowed();
		int[] slow = new int[2];
		int action = BloodRules.sleet_slow(false, human, eligible, this.slowDuration, this.slowPotency, slow);
		if (action != 0) {
			new TempPotionEffect(entity, new PotionEffect(PotionEffectType.SLOWNESS, slow[0], slow[1]));
			if (action == 2) victim.slow(this.slowCooldown);
		}
		AirAbility.breakBreathbendingHold(entity);
		return true;
	}

	private void prepare(final Block block) {
		double[] center = new double[3];
		int[] route = new int[8];
		int count = BloodRules.spearcast_prepare(center, route);
		for (int i = 0; i < count; i++) {
			switch (route[i]) {
				case BloodRules.SPEARCAST_OP_REPLACE -> {
					for (IceSpikeBlast spike : getAbilities(player, IceSpikeBlast.class)) {
						if (spike.prepared == (route[5] != 0)) spike.remove();
					}
				}
				case BloodRules.SPEARCAST_OP_CAPTURE -> {
					sourceBlock = block;
					preparedSlot = player.getInventory().getHeldItemSlot();
					selected = WaterSourceVolume.Selection.capture(block);
				}
				case BloodRules.SPEARCAST_OP_MATERIAL -> sourceType = isIce(block) ? block.getType() : Material.ICE;
				case BloodRules.SPEARCAST_OP_ARM -> {
					location = sourceBlock.getLocation().add(center[0], center[1], center[2]);
					prepared = route[6] != 0;
				}
				case BloodRules.SPEARCAST_OP_START -> {
					if (!STARTING.add(player.getUniqueId())) {
						WaterSourceVolume.releasePortable(this);
						return;
					}
					try {
						start(route[7] != 0);
					} finally {
						STARTING.remove(player.getUniqueId());
						if (!isStarted()) WaterSourceVolume.releasePortable(this);
					}
				}
			}
		}
	}

	public static void slotChanged(Player owner, int slot) {
		for (IceSpikeBlast blast : getAbilities(owner, IceSpikeBlast.class)) {
			if (BloodRules.coldfront_slot(blast.prepared, blast.preparedSlot, slot, false)) blast.remove();
		}
	}

	public static void bindingChanged(Player owner, int slot) {
		for (IceSpikeBlast blast : getAbilities(owner, IceSpikeBlast.class)) {
			if (BloodRules.coldfront_slot(blast.prepared, blast.preparedSlot, slot, true)) blast.remove();
		}
	}

	private boolean readySource() {
		return !isRemoved() && selected != null && location != null && location.getWorld() == player.getWorld()
				&& player.getInventory().getHeldItemSlot() == preparedSlot && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& selected.matches(sourceBlock) && !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
				&& !isRemoved() && location.getWorld() == player.getWorld()
				&& BloodRules.coldfront_leash(player.getEyeLocation().distanceSquared(location), range) > 0
				&& (portableSource ? WaterSourceVolume.available(this) : isSource(player, sourceBlock));
	}

	@Override
	public void progress() {
		var gate2836 = BloodGate.IceSpikeBlast_progress_gate1.observe(this.location == null);
		if (gate2836.probe == 2) gate2836 = gate2836.observe(this.location.getWorld() != player.getWorld());
		if (gate2836.probe == 3) gate2836 = gate2836.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2836.accept() || isRemoved() || location.getWorld() != player.getWorld()) {
			this.remove();
			return;
		}
		boolean far = BloodRules.coldfront_leash(player.getEyeLocation().distanceSquared(location), range) < 0;
		boolean marked = prepared;
		var decision1343 = BloodGate.IceSpikeBlast_progress_decision1.observe(far);
		if (decision1343.probe == 2) decision1343 = decision1343.observe(marked);
		if (decision1343.probe == 3) decision1343 = decision1343.observe(readySource());
		boolean ready = decision1343.accept();
		long tick = getCurrentTick();
		int action = BloodRules.coldfront_clock(far, marked, ready, getRunningTicks(), progressing, tick, time, interval, cadence);
		if (action < 0) {
			remove();
			if (action == -2) returnWater();
			return;
		}
		if (action == 0) return;
		time = cadence[2];

		if (action == 2) {
			double[] delta = new double[3];
			int route = BloodRules.hail_spike(settingUp, location.getBlockY() == firstDestination.getBlockY(),
					destination.getX() - location.getX(), destination.getY() - location.getY(), destination.getZ() - location.getZ(),
					firstDestination.getX() - location.getX(), firstDestination.getY() - location.getY(),
					firstDestination.getZ() - location.getZ(), delta);
			var decision1344 = BloodGate.IceSpikeBlast_progress_decision2.observe(route == 1);
			if (decision1344.probe == 2) decision1344 = decision1344.observe(route == -1);
			settingUp = decision1344.accept();
			if (route <= 0) { remove(); returnWater(); return; }
            Location next = location.clone().add(delta[0], delta[1], delta[2]);
            if (!BlockSource.loaded(next) || !next.getWorld().getWorldBorder().isInside(next)) {
                remove();
                returnWater();
                return;
            }
            final Block block = next.getBlock();
            var gate2837 = BloodGate.IceSpikeBlast_progress_gate2.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
            if (gate2837.probe == 2) gate2837 = gate2837.observe(AirShield.blocksAttack(this, this.location, next));
            if (gate2837.probe == 3) gate2837 = gate2837.observe(isRemoved());
            if (gate2837.probe == 4) gate2837 = gate2837.observe(BlockSource.loaded(next));
            if (gate2837.accept()) {
                if (!isRemoved()) { remove(); returnWater(); }
                return;
            }
            TempBlock current = TempBlock.get(block);
            boolean returning = ownTrail(current);
            boolean same = block.equals(sourceBlock);
            var decision1345 = BloodGate.IceSpikeBlast_progress_decision3.observe(returning);
            if (decision1345.probe == 2) decision1345 = decision1345.observe(same);
            if (decision1345.probe == 3) decision1345 = decision1345.observe(source != null);
            boolean inspect = decision1345.accept();
            var decision1346 = BloodGate.IceSpikeBlast_progress_decision4.observe(inspect);
            if (decision1346.probe == 2) decision1346 = decision1346.observe(settingUp);
            if (decision1346.probe == 3) decision1346 = decision1346.observe(WaterSourceVolume.spentIce(this, block));
            boolean spent = decision1346.accept();
            var decision1347 = BloodGate.IceSpikeBlast_progress_decision5.observe(inspect);
            if (decision1347.probe == 2) decision1347 = decision1347.observe(spent);
            if (decision1347.probe == 3) decision1347 = decision1347.observe(current == null);
            boolean terrain = decision1347.accept();
            var decision1348 = BloodGate.IceSpikeBlast_progress_decision6.observe(terrain);
            if (decision1348.probe == 2) decision1348 = decision1348.observe(TempBlock.hasRecoveryRecord(block));
            boolean recovery = decision1348.accept();
            var decision1349 = BloodGate.IceSpikeBlast_progress_decision7.observe(terrain);
            if (decision1349.probe == 2) decision1349 = decision1349.observe(recovery);
            if (decision1349.probe == 3) decision1349 = decision1349.observe(block.isPassable());
            boolean passable = decision1349.accept();
            var decision1350 = BloodGate.IceSpikeBlast_progress_decision8.observe(passable);
            if (decision1350.probe == 2) decision1350 = decision1350.observe(block.isLiquid());
            boolean liquid = decision1350.accept();
            double[] motion = new double[5];
            int[] actions = new int[7];
            int count = BloodRules.coldfront_flight(returning, same, source != null, settingUp, spent, current != null,
                    recovery, passable, liquid, liquid && isWater(block), location.getX(), location.getY(),
                    location.getZ(), next.getX(), next.getY(), next.getZ(), motion, actions);
            for (int i = 0; i < count; i++) {
                switch (actions[i]) {
                    case BloodRules.COLDFRONT_OP_REFUND -> { remove(); returnWater(); return; }
                    case BloodRules.COLDFRONT_OP_REACT -> {
                        if (reactAt(next, new Vector(motion[0], motion[1], motion[2]))) { remove(); return; }
                    }
                    case BloodRules.COLDFRONT_OP_MOVE -> location = next;
                    case BloodRules.COLDFRONT_OP_REFRESH -> current.setRevertTime((long) motion[3]);
                    case BloodRules.COLDFRONT_OP_CONTACT -> {
                        for (final Entity entity : ProjectileContact.inBlock(this, block, collisionRadius)) {
                            if (isRemoved()) return;
                            if (entity instanceof LivingEntity living) {
                                var liveBranch732 = BloodGate.IceSpikeBlast_progress_branch1.observe(hostile(player, living));
                                if (liveBranch732.probe == 2) liveBranch732 = liveBranch732.observe(affect(living));
                                if (liveBranch732.accept()) {
                                progressing = false;
                                returnWater();
                                break;
                            }
                            }
                        }
                    }
                    case BloodRules.COLDFRONT_OP_SOUND -> {
                        if (isRemoved()) return;
                        if (new Random().nextInt((int) motion[4]) == 0) playIcebendingSound(location);
                    }
                    case BloodRules.COLDFRONT_OP_CONTINUE -> {
                        if (!progressing) { remove(); return; }
                        sourceBlock = block;
                    }
                    case BloodRules.COLDFRONT_OP_REUSE -> {
                        if (!ownTrail(current)) { remove(); return; }
                        source = current;
                    }
                    case BloodRules.COLDFRONT_OP_LAY -> source = new TempBlock(sourceBlock, sourceType.createBlockData(), this);
                    case BloodRules.COLDFRONT_OP_EXPOSE -> {
                        var gate2838 = BloodGate.IceSpikeBlast_progress_gate3.observe(isRemoved());
                        if (gate2838.probe == 2) gate2838 = gate2838.observe(source.isExposed());
                        if (gate2838.accept()) {
                            WaterSourceVolume.releaseLayer(source);
                            remove();
                            return;
                        }
                        source.setRevertTime((long) motion[3]);
                    }
                    default -> throw new IllegalStateException("Unknown IceSpike flight action");
                }
            }
		} else if (this.prepared) {
			if (this.sourceBlock != null) {
				playFocusWaterEffect(player, selected);
			}
		}
	}

    private boolean hostile(Player source, LivingEntity target) {
        var gate2839 = BloodGate.IceSpikeBlast_hostile_gate1.observe(target == source);
        if (gate2839.probe == 2) gate2839 = gate2839.observe(target.isDead());
        if (gate2839.probe == 3) gate2839 = gate2839.observe(target.isValid());
        if (gate2839.probe == 4) gate2839 = gate2839.observe(target.hasMetadata("BendingImmunity"));
        if (gate2839.probe == 5) gate2839 = gate2839.observe(target instanceof org.bukkit.entity.ArmorStand);
        if (gate2839.probe == 6) gate2839 = gate2839.observe(target.getWorld() != source.getWorld());
        if (gate2839.probe == 7) gate2839 = gate2839.observe(RegionProtection.isRegionProtected(this, target.getLocation()));
        if (gate2839.accept()) return false;
        if (!(target instanceof Player other)) return true;
        var decision1351 = BloodGate.IceSpikeBlast_hostile_decision1.observe(source.getWorld().getPVP());
        if (decision1351.probe == 2) decision1351 = decision1351.observe(source.canSee(other));
        if (decision1351.probe == 3) decision1351 = decision1351.observe(other.getGameMode() != org.bukkit.GameMode.CREATIVE);
        if (decision1351.probe == 4) decision1351 = decision1351.observe(other.getGameMode() != org.bukkit.GameMode.SPECTATOR);
        if (decision1351.probe == 5) decision1351 = decision1351.observe(BendingBoardManager.isTeammate(source, other));
        if (decision1351.probe == 6) decision1351 = decision1351.observe(com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
        return decision1351.accept();
    }

	private boolean ownTrail(TempBlock layer) {
		var policy = BloodGate.IceSpikeBlast_ownTrail;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> layer != null;
		        case 2 -> layer.getAbility().orElse(null) == this;
		        case 3 -> layer.isExposed();
		        case 4 -> layer.getBlock().getType() == sourceType;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean deflectable(Player other, boolean block) {
		boolean own = player.equals(other);
		int probe = BloodRules.coldfront_deflection(progressing, progressing && isRemoved(), block, own);
		var gate2840 = BloodGate.IceSpikeBlast_deflectable_gate1.observe(probe == 0);
		if (gate2840.probe == 2) gate2840 = gate2840.observe(other.getWorld() != location.getWorld());
		if (gate2840.probe == 3) gate2840 = gate2840.observe(BlockSource.loaded(location));
		if (gate2840.probe == 4) gate2840 = gate2840.observe(probe == 2);
		if (gate2840.probe == 5) gate2840 = gate2840.observe(hostile(other, player));
		if (gate2840.probe == 6) gate2840 = gate2840.observe(RegionProtection.isRegionProtected(other, location, getName()));
		if (gate2840.probe == 7) gate2840 = gate2840.observe(RegionProtection.isRegionProtected(this, location));
		if (gate2840.accept() || isRemoved() || other.getWorld() != location.getWorld()) return false;
		Location eye = GeneralMethods.getBendingEye(other);
		Vector path = location.toVector().subtract(eye.toVector());
		Vector look = eye.getDirection();
		double[] ray = new double[4];
		if (!BloodRules.sleet_deflect(path.getX(), path.getY(), path.getZ(), look.getX(), look.getY(), look.getZ(),
				range, deflectRange, ray)) return false;
		return BlockSource.clearAim(eye, new Vector(ray[0], ray[1], ray[2]), ray[3], this::ownTrail);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
        WaterSourceVolume.releasePortable(this);
		super.remove();
		if (this.source != null) {
			WaterSourceVolume.releaseLayer(this.source);
		}
		this.progressing = false;
	}

	private void returnWater() {
        Player owner = portableOwner;
        if (owner == null || location == null || owner.getWorld() != location.getWorld()) return;
        WaterSourceVolume.recover(this, owner, () -> {
            var gate2841 = BloodGate.IceSpikeBlast_returnWater_gate1.observe(portableOwner != owner);
            if (gate2841.probe == 2) gate2841 = gate2841.observe(!owner.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4));
            if (gate2841.probe == 3) gate2841 = gate2841.observe(RegionProtection.isRegionProtected(owner, location, this));
            if (gate2841.accept()) return false;
            portableOwner = null;
            return true;
        });
	}

	private void throwIce() {
		var gate2842 = BloodGate.IceSpikeBlast_throwIce_gate1.observe(prepared);
		if (gate2842.probe == 2) gate2842 = gate2842.observe(launching);
		if (gate2842.accept()) return;
		launching = true;
		try {
			launchPrepared();
		} finally {
			launching = false;
		}
	}

	private void launchPrepared() {
		var gate2843 = BloodGate.IceSpikeBlast_launchPrepared_gate1.observe(readySource());
		if (gate2843.probe == 2) gate2843 = gate2843.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2843.accept()) {
			remove();
			return;
		}

		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);
		if (!(target instanceof LivingEntity living)) {
			this.destination = GeneralMethods.getTargetedLocation(this.player, this.range, true, getTransparentMaterials());
		} else {
			this.destination = living.getLocation();
		}

		if (this.sourceBlock == null) {
			return;
		}
		this.location = this.sourceBlock.getLocation().add(.5, .5, .5);
		double[] lift = new double[1];
		int trajectory = BloodRules.glacier_spike(location.getX() - destination.getX(), location.getZ() - destination.getZ(),
				location.getY(), destination.getY(), lift);
		if (trajectory == 0) return;
		this.firstDestination = this.location.clone();
		this.firstDestination.setY(lift[0]);
		var gate2844 = BloodGate.IceSpikeBlast_launchPrepared_gate2.observe(trajectory == 1);
		if (gate2844.probe == 2) gate2844 = gate2844.observe(BlockSource.loaded(firstDestination));
		if (gate2844.accept()) return;
        this.destination = course(this.destination, firstDestination, false);
        java.util.function.BooleanSupplier spend = () -> switch (BloodRules.coldfront_debit(isRemoved(), prepared, paidForIntercept)) {
            case 0 -> true;
            case 1 -> Stamina.spend(this, false);
            default -> false;
        };
        boolean paid = portableSource
                ? sourceBlock.getType().isAir() && !TempBlock.isTempBlock(sourceBlock)
                    && !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
                    && WaterSourceVolume.usePortable(this, spend)
                : WaterSourceVolume.draw(this, sourceBlock, 3, spend);
        int[] state = new int[6];
        int action = BloodRules.sleet_launch(true, portableSource, paid, paid && isRemoved(), state);
        if (action < 0) remove();
        if (action <= 0) return;
        if (state[5] != 0) portableOwner = player;
        this.progressing = state[1] != 0;
        this.settingUp = state[3] != 0;
        this.prepared = state[0] != 0;
    }
	public static void activate(final Player player) {
		final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return;
		// A flight accepts the punch even if the aim misses. A prepared blast still gets the same input.
		boolean flight = hasFlight(player);
		int step = BloodRules.sleet_input(0, flight, false, false, false, false);
		IceSpikeBlast selected = null;
		while (step != 0) {
			switch (step) {
				case 1 -> step = BloodRules.sleet_input(step, flight, intercept(player, false), false, false, false);
				case 2 -> {
					for (IceSpikeBlast shot : getAbilities(player, IceSpikeBlast.class)) {
						if (shot.prepared) { selected = shot; break; }
					}
					step = BloodRules.sleet_input(step, flight, false, selected != null, false, false);
				}
				case 3 -> {
					if (!profile.isOnCooldown("IceSpikeBlast")) {
						selected.throwIce();
						if (selected.progressing) profile.addCooldown("IceSpikeBlast", selected.getCooldown());
					}
					return;
				}
				case 4 -> {
					if (profile.isOnCooldown("IceSpikePillar")) return;
					IceSpikePillar spike = new IceSpikePillar(player);
					step = BloodRules.sleet_input(step, flight, false, false, spike.isStarted(), spike.isRemoved());
				}
				case 5 -> {
					if (!profile.isOnCooldown("IceSpikeBlast")) waterBottle(player);
					return;
				}
				default -> { return; }
			}
		}
	}

	private static boolean hasFlight(Player player) {
		return getAbilities(player, IceSpikeBlast.class).stream()
				.anyMatch(shot -> shot.progressing && !shot.isRemoved());
	}

    private Location course(Location aim, Location from, boolean steering) {
        double[] delta = new double[3];
        BloodRules.hail_course(aim.getX() - from.getX(), aim.getY() - from.getY(), aim.getZ() - from.getZ(),
                range, steering, true, delta);
        return from.clone().add(delta[0], delta[1], delta[2]);
    }

	private static boolean intercept(Player player, boolean block) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var definition = getAbility("IceSpike");
		var gate2845 = BloodGate.IceSpikeBlast_intercept_gate1.observe(profile == null);
		if (gate2845.probe == 2) gate2845 = gate2845.observe(definition == null);
		if (gate2845.probe == 3) gate2845 = gate2845.observe(profile.canBendIgnoreCooldowns(definition));
		if (gate2845.probe == 4) gate2845 = gate2845.observe(profile.canIcebend());
		if (gate2845.accept()) return false;
		int[] interception = new int[2];
		for (IceSpikeBlast shot : java.util.List.copyOf(getAbilities(IceSpikeBlast.class))) {
			if (!shot.deflectable(player, block)) continue;
			Location aim = block ? null : BlockSource.projectileBlockAim(player, shot.range, shot::ownTrail);
			var gate2846 = BloodGate.IceSpikeBlast_intercept_gate2.observe(block);
			if (gate2846.probe == 2) gate2846 = gate2846.observe(aim == null);
			if (gate2846.accept()) continue;
			var decision1352 = BloodGate.IceSpikeBlast_intercept_decision1.observe(block);
			if (decision1352.probe == 2) decision1352 = decision1352.observe(BloodRules.coldfront_close(aim.distanceSquared(shot.location)));
			boolean close = decision1352.accept();
			int redirect = BloodRules.hail_redirect(block, close, !block && !close && aim.getBlock().equals(shot.sourceBlock),
					false, shot.getPlayer() != player, interception[0] != 0);
			if (redirect == 0) {
				aim = GeneralMethods.pointAhead(player, shot.range);
				redirect = BloodRules.hail_redirect(false, BloodRules.coldfront_close(aim.distanceSquared(shot.location)), false,
						true, shot.getPlayer() != player, interception[0] != 0);
			}
			if (redirect < 0) continue;
			boolean debit = redirect == 2;
			var decision1353 = BloodGate.IceSpikeBlast_intercept_decision2.observe(debit);
			if (decision1353.probe == 2) decision1353 = decision1353.observe(Stamina.spendCombo(player, "IceSpike"));
			boolean paid = decision1353.accept();
			int action = BloodRules.sleet_intercept(block, debit, paid, paid && shot.isRemoved(),
					shot.progressing, interception);
			if (action < 0) return true;
			if (action == 0) continue;
			if (action == 1) {
				shot.remove();
				shot.returnWater();
			} else {
				shot.destination = shot.course(aim, shot.location, true);
				shot.settingUp = false;
				shot.setPlayer(player);
			}
		}
		return interception[1] != 0;
	}

    private static void waterBottle(final Player player) {
        if (!WaterReturn.hasPortableWater(player)) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location muzzle = eye.clone();
        Vector look = eye.getDirection();
        double[] point = {muzzle.getX(), muzzle.getY(), muzzle.getZ(), look.getX(), look.getY(), look.getZ()};
        int[] probes = new int[8];
        int count = BloodRules.spearcast_bottle(point, probes);
        muzzle.setX(point[0]);
        muzzle.setY(point[1]);
        muzzle.setZ(point[2]);
        Block block = null;
        IceSpikeBlast blast = null;
        for (int i = 0; i < count; i++) {
            switch (probes[i]) {
                case BloodRules.SPEARCAST_OP_LOADED -> {
                    if (!BlockSource.loaded(muzzle)) return;
                    block = muzzle.getBlock();
                }
                case BloodRules.SPEARCAST_OP_AIR -> { if (!block.getType().isAir()) return; }
                case BloodRules.SPEARCAST_OP_EYE -> { if (!eye.getBlock().isPassable()) return; }
                case BloodRules.SPEARCAST_OP_REGION -> {
                    if (RegionProtection.isRegionProtected(player, block.getLocation(), "IceSpike")) return;
                }
                case BloodRules.SPEARCAST_OP_LAUNCH -> {
                    blast = new IceSpikeBlast(player, block);
                    if (!blast.isStarted()) return;
                }
                case BloodRules.SPEARCAST_OP_THROW -> {
                    blast.throwIce();
                    switch (probes[blast.progressing ? 7 : 6]) {
                        case BloodRules.SPEARCAST_OP_COOLDOWN -> blast.bPlayer.addCooldown("IceSpikeBlast", blast.getCooldown());
                        case BloodRules.SPEARCAST_OP_CANCEL -> blast.remove();
                    }
                }
            }
        }
    }
	@Override
	public String getName() {
		return "IceSpike";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikeBlast.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikeBlast.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return this.progressing;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPrepared() {
		return this.prepared;
	}

	public void setPrepared(final boolean prepared) {
		this.prepared = prepared;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public byte getData() {
		return this.data;
	}

	public void setData(final byte data) {
		this.data = data;
	}

	public int getSlowPotency() {
		return this.slowPotency;
	}

	public void setSlowPotency(final int slowPotency) {
		this.slowPotency = slowPotency;
	}

	public int getSlowDuration() {
		return this.slowDuration;
	}

	public void setSlowDuration(final int slowDuration) {
		this.slowDuration = slowDuration;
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

	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing ? ElementalPart.ICE_SHOT : ElementalPart.NONE;
    }
}
