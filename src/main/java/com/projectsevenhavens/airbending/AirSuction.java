package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Color;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.waterbending.WaterSpout;

public class AirSuction extends AirAbility {

	private final List<Block> affectedDoors = new ArrayList<>();

	private static final int[] PULL = new int[84];
    private static final int RELEASE = BloodRules.vaporair_pull(PULL);
    private boolean progressing;
	private int flightTicks;
	private int particleCount;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.KNOCKBACK + "Others")
	private double pushFactorForOthers;
	private Random random;
	private Location location;
	private Location previous;
	private Location origin;
	private Vector direction;
	private boolean canAffectSelf;
	private int preparedSlot;
    private final double[] envelope = new double[5];
    private final java.util.Set<java.util.UUID> damaged = new java.util.HashSet<>();

	public AirSuction(final Player player) {
        this(player, true);
    }

    private AirSuction(final Player player, boolean selectOrigin) {
		super(player);

		var gate225 = BloodGate.AirSuction_AirSuction_gate1.observe(this.bPlayer == null);
		if (gate225.probe == 2) gate225 = gate225.observe(this.bPlayer.canBend(this));
		if (gate225.accept()) {
			return;
		} else {
			var liveBranch39 = BloodGate.AirSuction_open_branch1.observe(loaded(player.getEyeLocation()));
			if (liveBranch39.probe == 2) liveBranch39 = liveBranch39.observe(player.getEyeLocation().getBlock().isLiquid());
			if (liveBranch39.accept()) {
			return;
		} else if (hasAbility(player, WaterSpout.class)) {
			return;
		}
		}

		for (AirSuction suc : List.copyOf(getAbilities(player, AirSuction.class))) {
			var gate226 = BloodGate.AirSuction_AirSuction_gate2.observe(suc.isProgressing());
			if (gate226.probe == 2) gate226 = gate226.observe(suc.isRemoved());
			if (gate226.accept()) continue;
			if (!suc.ownsSelection()) {
				suc.remove();
				continue;
			}
			final Location loc = suc.getTargetLocation();
			if (!RegionProtection.isRegionProtected(player, loc, this.getName())) suc.setOrigin(loc);
			return;
		}

		this.progressing = false;
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
		this.particleCount = getConfig().getInt("Abilities.Air.AirSuction.Particles");
		this.speed = getConfig().getDouble("Abilities.Air.AirSuction.Speed");
        double[] limits = {getConfig().getDouble("Abilities.Air.AirSuction.Range"), getConfig().getDouble("Abilities.Air.AirSuction.Radius"), speed};
        BloodRules.finalduration_pull_open(limits, envelope);
        range = limits[0];
        radius = limits[1];
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirSuction.Push.Self");
		this.pushFactorForOthers = getConfig().getDouble("Abilities.Air.AirSuction.Push.Others");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSuction.Cooldown");
		this.random = new Random();
		this.origin = selectOrigin ? this.getTargetLocation() : player.getEyeLocation();
		this.canAffectSelf = selectOrigin;

		if (RegionProtection.isRegionProtected(player, this.origin, this.getName())) {
			return;
		}

		this.location = null;

		this.start(false);
	}

	private static boolean loaded(Location at) {
		return AirMovementRoute.loaded(at);
	}

	static void selectionChanged(Player player, int slot, boolean rebinding) {
		for (var selected : java.util.List.copyOf(getAbilities(player, AirSuction.class))) {
			if (BloodRules.gale_cancel(selected.isProgressing(), selected.preparedSlot, slot, rebinding)) selected.remove();
		}
	}

	private boolean ownsSelection() {
		var decision143 = BloodGate.AirSuction_ownsSelection_decision1.observe(this.origin != null);
		if (decision143.probe == 2) decision143 = decision143.observe(loaded(this.origin));
		if (decision143.probe == 3) decision143 = decision143.observe(this.origin.getWorld() == player.getWorld());
		if (decision143.probe == 4) decision143 = decision143.observe(BloodRules.gale_selection(true, getRunningTicks(), 0, origin.distanceSquared(player.getEyeLocation()), range));
		if (decision143.probe == 5) decision143 = decision143.observe(RegionProtection.isRegionProtected(this, origin));
		if (decision143.probe == 6) decision143 = decision143.observe(this.preparedSlot == player.getInventory().getHeldItemSlot() + 1);
		if (decision143.probe == 7) decision143 = decision143.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot)));
		return decision143.accept();
	}

	private boolean eligibleTarget(Entity entity) {
		return entity.isValid() && !entity.isDead() && !entity.hasMetadata("BendingImmunity") && (entity instanceof LivingEntity living && AirWallImpact.allowed(this, living)
				|| entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock);
	}

	private boolean permitsPullContact(Entity target, Location struckAt) {
		final var world = struckAt.getWorld();
		var gate227 = BloodGate.AirSuction_permitsPullContact_gate1.observe(world == null);
		if (gate227.probe == 2) gate227 = gate227.observe(this.progressing);
		if (gate227.probe == 3) gate227 = gate227.observe(this.isRemoved());
		if (gate227.probe == 4) gate227 = gate227.observe(this.location == null);
		if (gate227.probe == 5) gate227 = gate227.observe(this.player.isOnline());
		if (gate227.probe == 6) gate227 = gate227.observe(this.player.isDead());
		if (gate227.probe == 7) gate227 = gate227.observe(this.player.getWorld() != world);
		if (gate227.probe == 8) gate227 = gate227.observe(this.location.getWorld() != world);
		if (gate227.probe == 9) gate227 = gate227.observe(target.getWorld() != world);
		if (gate227.probe == 10) gate227 = gate227.observe(target.isValid());
		if (gate227.probe == 11) gate227 = gate227.observe(target.isDead());
		if (gate227.probe == 12) gate227 = gate227.observe(target.getLocation().distanceSquared(struckAt) > envelope[4]);
		if (gate227.probe == 13) gate227 = gate227.observe(loaded(struckAt));
		if (gate227.probe == 14) gate227 = gate227.observe(world.getWorldBorder().isInside(struckAt));
		if (gate227.probe == 15) gate227 = gate227.observe(RegionProtection.isRegionProtected(this, struckAt));
		if (gate227.accept()) return false;
		return (target == this.player ? this.canAffectSelf : eligibleTarget(target))
				&& (!(target instanceof Player pulled) || !Commands.invincible.contains(pulled.getName()));
	}

	private boolean permitsPullRoute(Entity target, Location struckAt, Vector impulse) {
		var policy = BloodGate.AirSuction_permitsPullRoute;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> permitsPullContact(target, struckAt);
		        case 2 -> AirMovementRoute.permitsImpulse(this, target, impulse);
		        case 3 -> target instanceof LivingEntity;
		        case 4 -> AirMovementRoute.loose(this, target, impulse);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private Location aimed(double reach) {
		return AirMovementRoute.aimGust(player, getName(), reach);
	}

	private boolean validPullSpan(Location start) {
		if (start.getWorld() != origin.getWorld()) return false;
		double distanceSquared = start.distanceSquared(origin);
		return BloodRules.gale_span(true, true, distanceSquared, range);
	}

	private void advanceLocation() {
		playAirbendingParticles(this.location, this.particleCount, 0.275F, 0.275F, 0.275F);
		if (this.random.nextInt(4) == 0) {
			playAirbendingSound(this.location);
		}
		double[] path = new double[4 + 40 * 3];
        double dx = direction.getX(), dy = direction.getY(), dz = direction.getZ();
        int samples = BloodRules.sky_stream(location.getX(), location.getY(), location.getZ(),
                dx, dy, dz, speed, 0, false, 0, 0, path);
        for (int i = 0, k = 4; i < samples; i++, k += 3) {
            var gate228 = BloodGate.AirSuction_advanceLocation_gate1.observe(i > 0);
            if (gate228.probe == 2) gate228 = gate228.observe(location.getX() != path[k-3]);
            if (gate228.probe == 3) gate228 = gate228.observe(location.getY() != path[k-2]);
            if (gate228.probe == 4) gate228 = gate228.observe(location.getZ() != path[k-1]);
            if (gate228.probe == 5) gate228 = gate228.observe(dx != direction.getX());
            if (gate228.probe == 6) gate228 = gate228.observe(dy != direction.getY());
            if (gate228.probe == 7) gate228 = gate228.observe(dz != direction.getZ());
            if (gate228.accept()) {
                dx = direction.getX();
                dy = direction.getY();
                dz = direction.getZ();
                BloodRules.sky_stream(location.getX(), location.getY(), location.getZ(),
                        dx, dy, dz, 0, 0, false, samples, i, path);
                k = 4;
            }
            Location next = this.location.clone();
            next.setX(path[k]);
            next.setY(path[k+1]);
            next.setZ(path[k+2]);
            var gate229 = BloodGate.AirSuction_advanceLocation_gate2.observe(loaded(next));
            if (gate229.probe == 2) gate229 = gate229.observe(next.distanceSquared(this.origin) <= envelope[3]);
            if (gate229.probe == 3) gate229 = gate229.observe(AirShield.blocksAttack(this, this.location, next));
            if (gate229.probe == 4) gate229 = gate229.observe(RegionProtection.isRegionProtected(player, next, getName()));
            if (gate229.accept()) {
                remove();
                return;
            }
            final Block block = next.getBlock();
            var liveBranch40 = BloodGate.AirSuction_advanceLocation_branch1.observe(getConfig().getBoolean("Abilities.Air.AirSuction.CanOpenDoors", BloodTuning.Read_Air_AirSuction_CanOpenDoors));
            if (liveBranch40.probe == 2) liveBranch40 = liveBranch40.observe(Arrays.asList(AirBlast.DOORS).contains(block.getType()));
            if (liveBranch40.probe == 3) liveBranch40 = liveBranch40.observe(Arrays.asList(AirBlast.TDOORS).contains(block.getType()));
            if (liveBranch40.probe == 4) liveBranch40 = liveBranch40.observe(this.affectedDoors.contains(block));
            if (liveBranch40.accept()) AirMechanisms.activate(this, block, affectedDoors, true, false, false);
            boolean removed = isRemoved();
            var decision144 = BloodGate.AirSuction_advanceLocation_decision1.observe(removed);
            if (decision144.probe == 2) decision144 = decision144.observe(block.isLiquid());
            boolean liquid = decision144.accept();
            var decision145 = BloodGate.AirSuction_advanceLocation_decision2.observe(removed);
            if (decision145.probe == 2) decision145 = decision145.observe(liquid);
            if (decision145.probe == 3) decision145 = decision145.observe(block.isPassable());
            boolean passable = decision145.accept();
            if (!BloodRules.gale_pull_cell(removed, liquid, passable, !removed && !liquid && !passable && affectedDoors.contains(block))) {
                remove();
                return;
            }
            if (next.getWorld().rayTraceBlocks(this.location, direction, path[0],
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
            if (reactAt(next, direction)) { remove(); return; }
            this.location = next;
        }
    }

    	private Location getTargetLocation() {
		return aimed(BloodRules.finalduration_aim(range, getSelectRange(), envelope));
	}

	@Override
	public void progress() {
		var gate230 = BloodGate.AirSuction_progress_gate1.observe(this.player.isDead());
		if (gate230.probe == 2) gate230 = gate230.observe(this.player.isOnline());
		if (gate230.accept()) {
			this.remove();
			return;
		}

        int[] limits = new int[3];
        int phase = BloodRules.gale_tick(true, progressing, flightTicks, speed, radius,
                new double[2], limits);
        flightTicks = limits[1];
        if (phase == GALE_OP_REMOVE) { remove(); return; }
        if (phase == GALE_OP_FLY) {
            var gate231 = BloodGate.AirSuction_progress_gate2.observe(this.player.getWorld() != this.location.getWorld());
            if (gate231.probe == 2) gate231 = gate231.observe(loaded(this.location));
            if (gate231.probe == 3) gate231 = gate231.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
            if (gate231.probe == 4) gate231 = gate231.observe(AirShield.blocksAttack(this, this.location));
            if (gate231.probe == 5) gate231 = gate231.observe(RegionProtection.isRegionProtected(this.player, this.location, "AirSuction"));
            if (gate231.accept()) {
				this.remove();
				return;
			} else if (!validPullSpan(location)) {
				this.remove();
				return;
			}

            double[] contact = new double[3];
            int visited = 0;
			for (final Entity entity : AirMovementRoute.gustTargets(player, previous, location, radius)) {
				if (++visited > limits[0]) break;
				var gate232 = BloodGate.AirSuction_progress_gate3.observe(entity != player);
				if (gate232.probe == 2) gate232 = gate232.observe(eligibleTarget(entity));
				if (gate232.accept()) continue;
				var gate233 = BloodGate.AirSuction_progress_gate4.observe(GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
				if (gate233.probe == 2) gate233 = gate233.observe(entity instanceof Player);
				if (gate233.probe == 3) gate233 = gate233.observe(Commands.invincible.contains(((Player) entity).getName()));
				if (gate233.accept()) {
					continue;
				}
                Location feet = entity.getLocation();
                if (!BloodRules.gale_contact(entity == player, canAffectSelf, radius,
                        location.getX(), location.getY(), location.getZ(), feet.getX(), feet.getY(), feet.getZ(), contact)) continue;
                Vector path = new Vector(contact[0], contact[1], contact[2]);
				if (!AirMovementRoute.clear(this, this.location, path, envelope[2])) continue;
                boolean sameWorld = location.getWorld().equals(origin.getWorld());
                double knockback = BloodRules.gale_force(true, entity.getEntityId() == player.getEntityId(), canAffectSelf,
                        pushFactor, pushFactorForOthers, sameWorld, sameWorld ? location.distance(origin) : 0, range,
                        false, direction.lengthSquared());
                if (knockback == 0) continue;
                Vector momentum = entity.getVelocity();
                double[] impulse = {direction.getX(), direction.getY(), direction.getZ()};
                int plan = BloodRules.gale_motion(true, entity instanceof LivingEntity, entity == player, false, 0,
                        damaged.size(), momentum.getX(), momentum.getY(), momentum.getZ(), knockback, impulse);
                Vector push = new Vector(impulse[0], impulse[1], impulse[2]);
				var gate234 = BloodGate.AirSuction_progress_gate5.observe(entity instanceof LivingEntity);
				if (gate234.probe == 2) gate234 = gate234.observe(AirMovementRoute.loose(this, entity, push));
				if (gate234.accept()) continue;
				final Location struckAt = entity.getLocation();
				if (!permitsPullContact(entity, struckAt)) continue;
				if ((plan & GALE_OP_TRACK) != 0 && entity instanceof LivingEntity living) {
					double damage = getConfig().getDouble("Abilities.Air.AirSuction.Damage", BloodTuning.Read_Air_AirSuction_Damage);
					plan = BloodRules.finalduration_pull_hit(plan, damage, damaged.size(), limits[2]);
					var gate235 = BloodGate.AirSuction_progress_gate6.observe((plan & GALE_OP_DAMAGE) != 0);
					if (gate235.probe == 2) gate235 = gate235.observe(damaged.add(living.getUniqueId()));
					if (gate235.accept()) {
						com.projectsevenhavens.util.DamageHandler.damageEntity(living, damage, this);
						if (isRemoved()) return;
						if (!permitsPullContact(entity, struckAt)) continue;
					}
				}
				final boolean moved = GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
						affected == entity && permitsPullRoute(affected, struckAt, actual));
				if (isRemoved()) return;
				if (!permitsPullContact(entity, struckAt)) continue;
				if (moved) {
					if ((plan & GALE_OP_TRACK) != 0 && entity instanceof LivingEntity living) AirWallImpact.track(this, living, living.getVelocity(), 0);
                    if ((plan & GALE_OP_RESET) != 0) entity.setFallDistance(0);
				}

				var gate236 = BloodGate.AirSuction_progress_gate7.observe((plan & GALE_OP_EXTINGUISH) != 0);
				if (gate236.probe == 2) gate236 = gate236.observe(entity.getFireTicks() > 0);
				if (gate236.accept()) {
					entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
					entity.setFireTicks(0);
				}
				breakBreathbendingHold(entity);
			}

			previous = location;
			this.advanceLocation();
		} else {
			var gate237 = BloodGate.AirSuction_progress_gate8.observe(bPlayer == null);
			if (gate237.probe == 2) gate237 = gate237.observe(player.isDead());
			if (gate237.probe == 3) gate237 = gate237.observe(player.isOnline());
			if (gate237.accept()) {
				return;
			} else if (!origin.getWorld().equals(player.getWorld())) {
				remove();
				return;
			} else {
				var liveBranch41 = BloodGate.AirSuction_progress_branch1.observe(ownsSelection());
				if (liveBranch41.probe == 2) liveBranch41 = liveBranch41.observe(bPlayer.canBendIgnoreCooldowns(this));
				if (liveBranch41.accept()) {
				remove();
				return;
			}
			}

			playAirbendingParticles(this.origin, getConfig().getInt("Abilities.Air.AirSuction.SelectParticles", BloodTuning.Read_Air_AirSuction_SelectParticles), 0.5, 0.5, 0.5);
		}
	}

    // A listener can revise the range between the scan and the final check.
    private double pullReachSquared() {
        if (range != envelope[0]) BloodRules.finalduration_aim(range, 0, envelope);
        return envelope[1];
    }

    public void shoot() {
        Location eye = null, target = null;
        int op = RELEASE, action = 0;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> progressing;
                case 2 -> isRemoved();
                case 3 -> AirInput.gustLimitReached();
                case 4 -> loaded(eye = GeneralMethods.getBendingEye(player));
                case 5 -> eye.getBlock().isLiquid();
                case 6 -> bPlayer.canBend(this);
                case 7, 20 -> ownsSelection();
                case 8 -> origin.getBlock().isLiquid();
                case 9 -> origin.getBlock().isPassable();
                case 10 -> loaded(target = pullTarget(eye));
                case 11 -> loaded(origin);
                case 12 -> target.getWorld() == origin.getWorld();
                case 13 -> origin.distanceSquared(eye) > pullReachSquared();
                case 14 -> RegionProtection.isRegionProtected(player, origin, getName());
                case 15 -> RegionProtection.isRegionProtected(player, target, getName());
                case 16 -> {
                    action = BloodRules.gale_release(validPullSpan(target), canAffectSelf);
                    yield action == GALE_OP_PAY;
                }
                case 17 -> action == GALE_OP_FAIL;
                case 41 -> {
                    player.spawnParticle(Particle.DUST, origin, 8, .14, .14, .14, 0,
                            new Particle.DustOptions(Color.RED, 1F));
                    yield true;
                }
                case 18 -> com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                case 19, 22 -> isRemoved();
                case 21 -> {
                    location = target.clone();
                    double[] aim = new double[3];
                    BloodRules.gale_direction(location.getX(), location.getY(), location.getZ(),
                            origin.getX(), origin.getY(), origin.getZ(), aim);
                    direction = new Vector(aim[0], aim[1], aim[2]);
                    progressing = true;
                    com.projectsevenhavens.util.ChatUtil.castStarted(this);
                    yield true;
                }
                case 23 -> { bPlayer.addCooldown(this); yield true; }
                default -> throw new IllegalStateException("Unknown suction release step");
            };
            op = PULL[op * 2 + (result ? 1 : 0)];
        }
        if (op == -1) remove();
    }

    private Location pullTarget(Location eye) {
        Location target = aimed(range);
        Vector ray = eye.getDirection();
        double nearest = Double.POSITIVE_INFINITY;
        double[] path = new double[4];
        for (Entity candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            org.bukkit.util.BoundingBox bounds = null;
            int op = 24;
            while (op > 0) {
                boolean result = switch (op) {
                    case 24 -> candidate == player;
                    case 25 -> eligibleTarget(candidate);
                    case 26 -> candidate.getLocation().distanceSquared(eye) > pullReachSquared();
                    case 27 -> {
                        bounds = candidate.getBoundingBox();
                        yield bounds.contains(eye.toVector());
                    }
                    case 28 -> bounds.rayTrace(eye.toVector(), ray, range) != null;
                    case 29 -> {
                        Vector center = bounds.getCenter();
                        yield BloodRules.gale_candidate(eye.getX(), eye.getY(), eye.getZ(),
                                center.getX(), center.getY(), center.getZ(), nearest, path);
                    }
                    case 30 -> AirMovementRoute.clear(this, eye, new Vector(path[0], path[1], path[2]), envelope[2]);
                    case 31 -> {
                        target = candidate.getLocation();
                        nearest = path[3];
                        yield true;
                    }
                    default -> throw new IllegalStateException("Unknown suction target step");
                };
                op = PULL[op * 2 + (result ? 1 : 0)];
            }
        }
        return target;
    }

    public static void shoot(final Player player) {
        java.util.Iterator<AirSuction> selections = null;
        AirSuction selected = null;
        int op = 32;
        while (op > 0) {
            boolean result = switch (op) {
                case 32 -> AirInput.gustLimitReached();
                case 33 -> {
                    if (selections == null) selections = List.copyOf(getAbilities(player, AirSuction.class)).iterator();
                    yield selections.hasNext();
                }
                case 34 -> {
                    selected = selections.next();
                    yield selected.isRemoved();
                }
                case 35 -> selected.isProgressing();
                case 36 -> selected.ownsSelection();
                case 37 -> {
                    selected = new AirSuction(player, false);
                    selected.setOrigin(player.getEyeLocation().clone());
                    selected.setCanEffectSelf(false);
                    yield true;
                }
                case 38 -> selected.isStarted();
                case 39 -> selected.getOrigin() != null;
                case 40 -> { selected.shoot(); yield true; }
                default -> throw new IllegalStateException("Unknown suction selection step");
            };
            op = PULL[op * 2 + (result ? 1 : 0)];
        }
        if (op == -1) selected.remove();
    }

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAirSuctionsAroundPoint(final Location location, final double radius) {
		if (location == null || !location.isWorldLoaded()) return false;
		boolean removed = false;
		for (final AirSuction airSuction : getAbilities(AirSuction.class)) {
			final Location airSuctionlocation = airSuction.location;
			if (!airSuction.isRemoved() && airSuctionlocation != null && airSuctionlocation.isWorldLoaded()
					&& location.getWorld() == airSuctionlocation.getWorld()
					&& BloodRules.trace_distance(location.distanceSquared(airSuctionlocation), radius, true)) {
				airSuction.remove();
				removed = true;
			}
		}
		return removed;
	}

	@Override
	public String getName() {
		return "AirSuction";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSuction.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSuction.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		var policy = BloodGate.AirSuction_isCollidable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> progressing;
		        case 2 -> location != null;
		        case 3 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public int getParticleCount() {
		return this.particleCount;
	}

	public void setParticleCount(final int particleCount) {
		this.particleCount = particleCount;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public void setLocation(final Location location) {
		this.location = location;
		previous = null;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	@Override public boolean allowsSelfContact() { return canAffectSelf; }

	public void setCanEffectSelf(final boolean affect) {
		this.canAffectSelf = affect;
	}

	public static int getSelectParticles() {
		return getConfig().getInt("Abilities.Air.AirSuction.SelectParticles");
	}

	public static double getSelectRange() {
		return getConfig().getDouble("Abilities.Air.AirSuction.SelectRange");
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isProgressing() ? ElementalPart.AIR_SHOT : ElementalPart.NONE;
    }
}
