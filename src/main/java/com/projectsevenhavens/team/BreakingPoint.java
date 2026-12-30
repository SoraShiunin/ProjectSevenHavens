package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.chiblocking.FlyingKick;
import com.projectsevenhavens.chiblocking.RapidPunch;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** The struck Catapult scar sends a ridge to the Chi rider, who controls the airborne kick. */
public final class BreakingPoint extends CooperativeMove {
    private static final double FOOT_RADIUS = BloodTuning.Constant_BreakingPoint_FOOT_RADIUS;
    private static final double[] LIMITS = new double[10];
    private static final int[] GATES = new int[186];
    private static final int SAMPLES = BloodRules.splitrock_ridge(FOOT_RADIUS, LIMITS, GATES);
    static {
        if (SAMPLES <= 0) throw new IllegalStateException("Missing ridge plan");
    }
    private final Set<UUID> hit = new HashSet<>();
    private final DisplayMotion motion = new DisplayMotion();
    private BlockDisplay ridge;
    private List<Location> path;
    private int cursor;
    private Location front, lastFoot;
    private BendingPlayer rider;
    private CoreAbility kick;
    private double speed, damage;
    private enum RiderEvent { ADVANCE, GROUND, LAUNCHED, PUNCH, PRESS, KICK, RELEASE }
    private final int[] mode = new int[5];
    private final int[] input = new int[7];

    private int riderEvent(RiderEvent event, int tick, boolean grounded, boolean partnerInput, int[] plan) {
        return BloodRules.dance_rider(event.ordinal(), tick, cursor, path == null ? 0 : path.size(),
                grounded, partnerInput, mode, plan);
    }

    public BreakingPoint(Player player) {
        super(player);
    }

    @Override protected boolean prepare() {
        // The Catapult player has already left the ground and may be far from takeoff.
        front = contact();
        return ground(front) != null;
    }

    @Override protected boolean activate() {
        Player chi = partner();
        rider = BendingPlayer.getBendingPlayer(chi);
        kick = getAbility(FlyingKick.class);
        var gate2216 = BloodGate.BreakingPoint_activate_gate1.observe(rider == null);
        if (gate2216.probe == 2) gate2216 = gate2216.observe(kick == null);
        if (gate2216.probe == 3) gate2216 = gate2216.observe(canKick());
        if (gate2216.accept()) {
            hint(chi, "FlyingKick must be ready");
            return false;
        }
        double[] stats = new double[2];
        if (!BloodRules.dance_kick(AvatarState.referenceValue(rider, "Power", Wilds.number(kick, "launch", BloodTuning.Wilds_BreakingPoint_Launch)),
                AvatarState.referenceValue(rider, "Damage", Wilds.number(kick, "damage", BloodTuning.Wilds_BreakingPoint_Damage)), stats)) return false;
        speed = stats[0];
        damage = stats[1];
        int op = 54;
        while (op > 0) {
            boolean result = switch (op) {
                case 54 -> SurfaceMark.grounded(chi);
                case 55 -> plan(front, chi.getLocation());
                case 56 -> CastChecks.canMove(this, chi, lift(chi));
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        if (op == 0) {
            hint(chi, "Stand on connected earth with room to launch");
            return false;
        }
        return true;
    }

    private void hint(Player recipient, String message) {
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT, message), recipient);
    }

    private boolean canKick() {
        Player chi = rider.getPlayer();
        int op = 11;
        while (op > 0) {
            boolean result = switch (op) {
                case 11 -> isRemoved();
                case 12 -> BendingPlayer.getBendingPlayer(chi) == rider;
                case 13 -> hasAbility(chi, FlyingKick.class);
                case 14 -> hasAbility(chi, RapidPunch.class);
                case 15 -> rider.canBendIgnoreBinds(kick);
                case 16 -> isRemoved();
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    /** Check the full lane before payment. Recheck each surface when the wave actually reaches it. */
    private boolean plan(Location start, Location goal) {
        int op = 57;
        while (op > 0) {
            boolean result = switch (op) {
                case 57 -> goal.getWorld() == start.getWorld();
                case 58 -> start.distanceSquared(goal) > LIMITS[0];
                case 59 -> ground(start) != null;
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        if (op == 0) return false;
        // A 32-block span needs at most 92 samples.
        double[] points = new double[2 * SAMPLES];
        double[] cell = new double[4];
        int samples = BloodRules.finalresonance_lane(start.getX(), start.getY(), start.getZ(),
                goal.getX(), goal.getZ(), points, cell);
        if (samples == 0) return false;
        path = new ArrayList<>(samples + 1);
        path.add(start);
        Location previous = start;
        int probe = 1;
        while (probe > 0) {
            Location next = start.clone();
            next.setX(cell[0]);
            next.setZ(cell[2]);
            for (int y = (int) cell[1]; y >= (int) cell[3]; y--) {
                next.setY(y);
                if (!allowed(next)) return false;
                double top = GeneralMethods.collisionTop(next.getBlock(), next);
                if (!Double.isFinite(top)) continue;
                next.setY(top);
                break;
            }
            probe = BloodRules.dance_probe(path.size(), samples, previous.getY(), next.getY(), points, cell);
            op = 60;
            while (op > 0) {
                boolean result = switch (op) {
                    case 60 -> probe < 0;
                    case 61 -> ground(next) != null;
                    case 62 -> GeneralMethods.crossesClosedCorner(previous, next);
                    default -> throw new IllegalStateException("Unknown team contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == 0) return false;
            path.add(next);
            previous = next;
        }
        return previous.distanceSquared(goal) < LIMITS[1];
    }

    private boolean allowed(Location at) {
        Player chi = partner();
        int op = 63;
        while (op > 0) {
            boolean result = switch (op) {
                case 63 -> CastChecks.permitted(this, at);
                case 64 -> chi == null;
                case 65 -> chi == player;
                case 66 -> chi.getWorld() == at.getWorld();
                case 67 -> RegionProtection.isRegionProtected(chi, at, this);
                case 68 -> isRemoved();
                case 69 -> BlockSource.loaded(at);
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private Block ground(Location feet) {
        Location under = feet.clone().subtract(0, LIMITS[2], 0);
        Block floor = null, above = null;
        int op = 70;
        while (op > 0) {
            boolean result = switch (op) {
                case 70 -> allowed(feet);
                case 71 -> allowed(under);
                case 72 -> {
                    floor = under.getBlock();
                    above = feet.getBlock();
                    yield true;
                }
                case 1 -> floor.getType().isSolid();
                case 2 -> EarthAbility.isWater(floor.getBlockData());
                case 3 -> above.isLiquid();
                case 4 -> above.equals(floor);
                case 5 -> above.isPassable();
                case 6 -> Math.abs(GeneralMethods.collisionTop(floor, feet) - feet.getY()) > LIMITS[3];
                case 7 -> TempBlock.isTempBlock(floor);
                case 8 -> TempBlock.hasRecoveryRecord(floor);
                case 9 -> EarthLayers.settledSource(floor);
                case 10 -> EarthAbility.isEarthbendable(player, getName(), floor);
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1 ? floor : null;
    }

    private static void rubble(Location at, Block floor, int count, double height) {
        at.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(0, height, 0), count,
                .25, height * .5, .25, .02, floor.getBlockData());
    }

    /** A tilted slice of local earth rides the crest. It never replaces a real block. */
    private void crest(Block floor) {
        boolean arrived = false;
        Location center = null;
        Vector direction = null;
        int op = 73;
        while (op > 0) {
            boolean result = switch (op) {
                case 73 -> (arrived = cursor == path.size());
                case 74 -> allowed(center = front.clone().add(0, LIMITS[5], 0));
                case 75 -> allowed(center = front.clone().add(0, LIMITS[4], 0));
                case 76 -> ridge == null;
                case 77 -> (ridge = MovingBlock.spawn(this, center, floor.getBlockData(), .6f)) != null;
                case 78 -> {
                    direction = path.getLast().toVector().subtract(path.getFirst().toVector());
                    yield direction.lengthSquared() < LIMITS[6];
                }
                case 79 -> { direction = CastChecks.horizontal(partner()); yield true; }
                case 80 -> {
                    float yaw = (float) Math.atan2(direction.getX(), direction.getZ());
                    MovingBlock.pose(ridge, 1.15f, .52f, .9f, new Quaternionf().rotationY(yaw).rotateX(-.42f));
                    motion.launched();
                    yield true;
                }
                case 81 -> arrived;
                case 82 -> motion.due();
                case 83 -> MovingBlock.move(this, ridge, center);
                case 84 -> { ridge.setBlock(floor.getBlockData()); yield true; }
                case 85 -> { clearRidge(); yield true; }
                default -> throw new IllegalStateException("Unknown ridge display action");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
    }

    private void clearRidge() {
        if (ridge != null) ridge.remove();
        ridge = null;
    }

    private enum Step {
        HINT, STATION, RUBBLE, SOUND, CREST, CHECK, LAUNCH, REMOVE, CLEAR, MOBILE, READY,
        GROUND, SWEEP, PROMPT, LAND, GRACE
    }
    private static final Step[] STEPS = Step.values();

    @Override protected void advance(int tick) {
        Player chi = partner();
        // Keep this frame local. Protection and velocity events can reenter a move.
        int[] plan = new int[18];
        int end = BloodRules.splitrock_tick(tick, cursor, path == null ? 0 : path.size(), mode, plan);
        Block floor = null;
        int at = 7;
        while (at < end) {
            switch (STEPS[plan[at++]]) {
                case HINT -> hint(chi, "Stay on the ridge and face the launch direction");
                case STATION -> {
                    front = path.get(cursor++);
                    floor = ground(front);
                    if (floor == null) { remove(); return; }
                }
                case RUBBLE -> rubble(front, floor, 10, .2);
                case SOUND -> front.getWorld().playSound(front, Sound.BLOCK_STONE_HIT, .7f, .8f);
                case CREST -> crest(floor);
                case CHECK -> { if (isRemoved()) return; }
                case LAUNCH -> launch(chi);
                case REMOVE -> { remove(); return; }
                case CLEAR -> clearRidge();
                case MOBILE -> { if (!mobile(chi)) { remove(); return; } }
                case READY -> { if (!rider.canBendIgnoreBindsCooldowns(kick)) { remove(); return; } }
                case GROUND -> {
                    boolean grounded = chi.isOnGround();
                    end = BloodRules.splitrock_landing(tick, cursor, path == null ? 0 : path.size(), grounded, mode, plan);
                    at = 7;
                }
                case SWEEP -> sweep(chi);
                case PROMPT -> prompt(chi);
                case LAND -> { if (chi.isOnGround()) remove(); }
                case GRACE -> chi.isOnGround();
            }
        }
    }

    private boolean mobile(Player chi) {
        int op = 47;
        while (op > 0) {
            boolean result = switch (op) {
                case 47 -> chi.getWorld() == front.getWorld();
                case 48 -> chi.isFlying();
                case 49 -> chi.isGliding();
                case 50 -> chi.isInsideVehicle();
                case 51 -> chi.isSwimming();
                case 52 -> chi.isInWater();
                case 53 -> chi.isClimbing();
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        var decision1042 = BloodGate.BreakingPoint_mobile_decision1.observe(op == -1);
        if (decision1042.probe == 2) decision1042 = decision1042.observe(allowed(chi.getLocation()));
        return decision1042.accept();
    }

    private static Vector lift(Player chi) {
        return impulseVector(CastChecks.horizontal(chi), 0, true);
    }

    private static Vector impulseVector(Vector direction, double speed, boolean rising) {
        double[] horizontal = new double[2];
        double y = BloodRules.joint_kick(direction.getX(), direction.getY(), direction.getZ(), speed, rising, horizontal);
        return new Vector(horizontal[0], y, horizontal[1]);
    }

    private boolean overPad(Player chi, Location feet) {
        var box = chi.getBoundingBox();
        return BloodRules.united_pad(front.getX(), front.getY(), front.getZ(), feet.getY(),
                box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
    }

    private void launch(Player chi) {
        Location feet = chi.getLocation();
        int op = 17;
        while (op > 0) {
            boolean result = switch (op) {
                case 17 -> SurfaceMark.grounded(chi);
                case 18 -> feet.getWorld() == front.getWorld();
                case 19 -> overPad(chi, feet);
                case 20 -> ground(feet) != null;
                case 21 -> canKick();
                case 22 -> impulse(chi, lift(chi), true);
                case 86 -> isRemoved();
                case 87 -> { hint(chi, "Launch missed · stay on the ridge with a clear path"); yield true; }
                case 88 -> { remove(); yield true; }
                case 89 -> { riderEvent(RiderEvent.LAUNCHED, 0, false, false, input); yield true; }
                case 90 -> { rubble(front, front.clone().subtract(0, LIMITS[2], 0).getBlock(), 32, .45); yield true; }
                case 91 -> { front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, 1, .7f); yield true; }
                case 92 -> { prompt(chi); yield true; }
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
    }

    private void prompt(Player chi) {
        hint(chi, "Aim and punch in the air for FlyingKick");
    }

    private boolean impulse(Player chi, Vector velocity, boolean rising) {
        Location origin = chi.getLocation();
        return CastChecks.canMove(this, chi, velocity) && GeneralMethods.tryDirectMotion(this, chi, velocity,
                (body, adjusted) -> {
                    int op = 23;
                    while (op > 0) {
                        boolean result = switch (op) {
                            case 23 -> body == chi;
                            case 24 -> adjusted.lengthSquared() > LIMITS[7];
                            case 25 -> canKick();
                            case 26 -> mobile(chi);
                            case 27 -> rising;
                            case 28 -> adjusted.getY() > 0;
                            case 29 -> SurfaceMark.grounded(chi);
                            case 30 -> ground(front) != null;
                            case 31 -> ground(origin) != null;
                            case 32 -> chi.isOnGround();
                            case 33 -> CastChecks.canMove(this, chi, adjusted);
                            case 34 -> CastChecks.active(this);
                            case 35 -> chi.getWorld() == origin.getWorld();
                            case 36 -> chi.getLocation().distanceSquared(origin) < LIMITS[8];
                            default -> throw new IllegalStateException("Unknown team move check");
                        };
                        op = GATES[op * 2 + (result ? 1 : 0)];
                    }
                    return op == -1;
                });
    }

    @Override protected boolean acceptsPunch(Player actor) { return BloodGate.BreakingPoint_acceptsPunch.observe(riderEvent(RiderEvent.PUNCH, 0, actor != null && actor.isOnGround(), actor == partner(), input) != 0).accept();
    }

    @Override protected void trigger(Player actor) {
        riderEvent(RiderEvent.PRESS, 0, false, false, input);
        try {
            var gate2217 = BloodGate.BreakingPoint_trigger_gate1.observe(mobile(actor));
            if (gate2217.probe == 2) gate2217 = gate2217.observe(canKick());
            if (gate2217.accept()) return;
            // The player supplies the aim. Limit upward lift so the kick cannot become a second catapult.
            Vector kickMotion = impulseVector(GeneralMethods.getBendingEye(actor).getDirection(), speed, false);
            if (!impulse(actor, kickMotion, false)) {
                if (!isRemoved()) hint(actor, "Path blocked · aim again and punch");
                return;
            }
            riderEvent(RiderEvent.KICK, 0, false, false, input);
            lastFoot = foot(actor);
            actor.getWorld().playSound(lastFoot, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.25f);
            hint(actor, "FlyingKick!");
        } finally {
            riderEvent(RiderEvent.RELEASE, 0, false, false, input);
        }
    }

    private static Location foot(Player chi) {
        return chi.getLocation().add(0, LIMITS[9], 0);
    }

    /** Only the visible foot trail deals damage, including the final segment on landing. */
    private void sweep(Player chi) {
        Location from = lastFoot;
        Location to = foot(chi);
        Vector travel = to.toVector().subtract(from.toVector());
        int priorHits = hit.size();
        double[] trail = new double[62];
        int samples = BloodRules.dance_foot(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), priorHits, trail);
        var gate2218 = BloodGate.BreakingPoint_sweep_gate1.observe(samples < 0);
        if (gate2218.probe == 2) gate2218 = gate2218.observe(AirMovementRoute.clear(this, chi, from, travel, FOOT_RADIUS));
        if (gate2218.accept()) {
            remove();
            return;
        }
        lastFoot = to;
        for (int i = 0; i < samples * 3; i += 3) {
            Location at = from.clone();
            at.setX(trail[i]);
            at.setY(trail[i + 1]);
            at.setZ(trail[i + 2]);
            at.getWorld().spawnParticle(Particle.ENCHANTED_HIT, at, 4, .17, .17, .17, 0);
        }
        for (var body : ProjectileContact.between(this, from, to, FOOT_RADIUS)) {
            LivingEntity victim = body instanceof LivingEntity living ? living : null;
            int op = 37;
            while (op > 0) {
                boolean result = switch (op) {
                    case 37 -> isRemoved();
                    case 38 -> hit.size() - priorHits >= trail[60];
                    case 39 -> chi.getWorld() == to.getWorld();
                    case 40 -> foot(chi).distanceSquared(to) > trail[61];
                    case 41 -> victim != null;
                    case 42 -> hit.contains(body.getUniqueId());
                    case 43 -> enemy(victim);
                    case 44 -> Wilds.hostile(kick, chi, victim);
                    case 45 -> isRemoved();
                    case 46 -> ProjectileContact.touches(from, to, FOOT_RADIUS, victim.getBoundingBox());
                    default -> throw new IllegalStateException("Unknown team move check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == -2) return;
            if (op == 0) continue;
            hit.add(victim.getUniqueId());
            DamageHandler.damageEntity(victim, chi, damage, this);
        }
    }

    @Override protected void cleanup() {
        clearRidge();
        var gate2219 = BloodGate.BreakingPoint_cleanup_gate1.observe(mode != null);
        if (gate2219.probe == 2) gate2219 = gate2219.observe(mode[2] != 0);
        if (gate2219.probe == 3) gate2219 = gate2219.observe(BendingPlayer.getBendingPlayer(rider.getPlayer()) == rider);
        if (gate2219.accept()) {
            rider.addCooldown(kick, Math.round(AvatarState.referenceValue(rider, "Cooldown", Wilds.cooldown(kick, BloodTuning.Wilds_BreakingPoint_Cooldown))));
        }
    }

    @Override public Location getLocation() {
        var gate2220 = BloodGate.BreakingPoint_getLocation_gate1.observe(mode != null);
        if (gate2220.probe == 2) gate2220 = gate2220.observe(mode[0] != 0);
        if (gate2220.accept()) return rider.getPlayer().getLocation();
        if (front != null) return front.clone();
        return partner() == null ? super.getLocation() : contact();
    }
}
