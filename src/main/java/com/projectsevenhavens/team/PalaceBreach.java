package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;

/** The two pillars launch a moving rampart. The underlying RaiseEarth leases remain independent. */
public final class PalaceBreach extends CooperativeMove {
    private static final double SPEED = BloodTuning.Constant_PalaceBreach_SPEED;
    // Keep each slab's silhouette stable as the wall moves. The center breaks through first.
    private record Slab(float crest, float depth, float lean) {}
    private static final int[] GATES = new int[84];
    private static final Slab[] FRONT;
    static {
        double[] lanes = new double[21];
        int radius = BloodRules.splitrock_wall(lanes, GATES);
        if (radius <= 0) throw new IllegalStateException("Missing rampart plan");
        FRONT = new Slab[2 * radius + 1];
        for (int i = 0; i < FRONT.length; i++) {
            FRONT[i] = new Slab((float) lanes[3*i], (float) lanes[3*i+1], (float) lanes[3*i+2]);
        }
    }
    private final double[] frame = new double[9];
    private TeamFront wall;
    private RaiseEarth first, second;
    private final Set<UUID> moved = new HashSet<>();

    public PalaceBreach(Player player) { super(player); }

    @Override protected boolean prepare() {
        if (!(openerCast() instanceof RaiseEarth left) || !(finisherCast() instanceof RaiseEarth right)
                || left.sameConstruction(right)) return false;
        first = left;
        second = right;
        wall = new TeamFront(this, CastChecks.horizontal(player), FRONT.length / 2);
        var decision1056 = BloodGate.PalaceBreach_prepare_decision1.observe(wall.allowed(contact()));
        if (decision1056.probe == 2) decision1056 = decision1056.observe(wall.allowed(arrival()));
        return decision1056.accept();
    }

    @Override protected boolean activate() {
        // A solo trail can outlive its ridge. Require both real, distinct cells before payment.
        BloodRules.thrones_advance(-1, SPEED, frame);
        int op = 1;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> contact().getBlock().equals(arrival().getBlock());
                case 2 -> first.liveRaisedCell(contact().getBlock());
                case 3 -> second.liveRaisedCell(arrival().getBlock());
                case 4 -> wall.abovePillar();
                case 5 -> wall.step(frame[0], frame[1]);
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    @Override protected void advance(int tick) {
        moved.clear();
        int action = BloodRules.thrones_advance(tick, SPEED, frame);
        if (action == 0 || !wall.step(frame[0], frame[1]) || !wall.spread((lane, base) -> raise(lane, base, tick))) {
            remove();
            return;
        }
        Location center = wall.center();
        if (action == 2) center.getWorld().playSound(center, Sound.BLOCK_STONE_BREAK, .9f, .52f);
    }

    private boolean supports(Block floor) {
        TempBlock layer = null;
        int op = 6;
        while (op > 0) {
            boolean result = switch (op) {
                case 6 -> floor.getType().isSolid();
                case 7 -> EarthAbility.isEarthbendable(player, getName(), floor);
                case 8 -> solo();
                case 9 -> EarthAbility.isEarthbendable(partner(), getName(), floor);
                case 10 -> first.liveRaisedCell(floor);
                case 11 -> second.liveRaisedCell(floor);
                case 12 -> (layer = TempBlock.get(floor)) != null;
                case 13 -> layer.isExposed();
                case 14 -> EarthLayers.settledSource(floor);
                case 15 -> TempBlock.owns(floor);
                case 16 -> TempBlock.hasRecoveryRecord(floor);
                case 17 -> EarthAbility.isEarthRevertOn();
                case 18 -> EarthAbility.getMovedEarth().containsKey(floor);
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean raise(int lane, Location base, int tick) {
        Location under = base.clone().subtract(0, frame[2], 0);
        Block floor = null;
        org.bukkit.block.data.BlockData terrain = null;
        Material stone = null;
        Shape shape = null;
        Location chest = null;
        double crest = 0;
        int stage = 30;
        while (stage > 0) {
            boolean result = switch (stage) {
                case 30 -> wall.allowed(under);
                case 31 -> supports(floor = under.getBlock());
                case 32 -> {
                    terrain = floor.getBlockData();
                    stone = terrain.getMaterial();
                    Slab slab = FRONT[lane + FRONT.length / 2];
                    shape = new Shape(wall.motion(1), slab, tick, lane);
                    float height = shape.height;
                    chest = base.clone().add(0, shape.centerY(), 0);
                    crest = shape.crest();
                    yield wall.column(lane, base, terrain, (float) crest, slab.depth(), slab.lean(), height);
                }
                case 33 -> reactAt(chest, ElementalPart.earth(stone, ElementalPart.State.LAUNCHED), wall.motion(SPEED));
                case 34 -> isRemoved();
                case 35 -> {
                    base.getWorld().spawnParticle(Particle.BLOCK, base, 5, .42, .24, .38, .06, terrain);
                    yield true;
                }
                case 36 -> { carry(player, base, crest); yield true; }
                case 37 -> solo();
                case 38 -> { carry(partner(), base, crest); yield true; }
                default -> throw new IllegalStateException("Unknown rampart action");
            };
            stage = GATES[stage * 2 + (result ? 1 : 0)];
        }
        if (stage == 0) return false;
        for (var entity : base.getWorld().getNearbyEntities(shape.bounds(chest), GeneralMethods.getContactFilter(this))) {
            LivingEntity victim = entity instanceof LivingEntity living ? living : null;
            int op = 19;
            while (op > 0) {
                boolean result = switch (op) {
                    case 19 -> isRemoved();
                    case 20 -> moved.size() >= frame[3];
                    case 21 -> victim != null;
                    case 22 -> moved.contains(victim.getUniqueId());
                    case 23 -> shape.touches(chest, victim.getBoundingBox());
                    case 24 -> wall.reaches(chest, victim);
                    default -> throw new IllegalStateException("Unknown team move check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == -2) break;
            if (op == 0) continue;
            Location before = victim.getLocation();
            moved.add(victim.getUniqueId());
            GeneralMethods.trySetVelocity(this, victim, wall.motion(frame[4]).setY(frame[5]),
                    (actual, push) -> {
                        int check = 39;
                        while (check > 0) {
                            boolean allowed = switch (check) {
                                case 39 -> actual == victim;
                                case 40 -> enemy(victim);
                                case 41 -> safe(victim, before, push);
                                default -> throw new IllegalStateException("Unknown rampart push check");
                            };
                            check = GATES[check * 2 + (allowed ? 1 : 0)];
                        }
                        return check == -1;
                    });
        }
        return !isRemoved();
    }

    // Half-edges of TeamFront's 1.03-wide display after yaw and lean.
    private static final class Shape {
        private final float height;
        private final double[] edges = new double[14];

        Shape(Vector forward, Slab slab, int tick, int lane) {
            height = BloodRules.thrones_column(tick, lane, slab.crest(), slab.depth(), forward.getX(),
                    forward.getZ(), Math.cos(slab.lean()), Math.sin(slab.lean()), edges);
        }

        double centerY() { return edges[12]; }
        double crest() { return edges[13]; }

        BoundingBox bounds(Location center) {
            return BoundingBox.of(center, edges[9], edges[10], edges[11]);
        }

        // The nearby query checks the three world axes. Check the slab faces and edge
        // cross products as well so empty corners of a tilted pillar cannot shove anyone.
        boolean touches(Location center, BoundingBox body) {
            Vector midpoint = body.getCenter();
            return BloodRules.finalresonance_slab(edges, center.getX(), center.getY(), center.getZ(), new double[] {
                    midpoint.getX(), midpoint.getY(), midpoint.getZ(), body.getMinX(), body.getMinY(), body.getMinZ(),
                    body.getMaxX(), body.getMaxY(), body.getMaxZ()});
        }
    }

    private void carry(Player caster, Location base, double height) {
        int op = 25;
        while (op > 0) {
            boolean result = switch (op) {
                case 25 -> moved.contains(caster.getUniqueId());
                case 26 -> caster.getWorld() == base.getWorld();
                case 27 -> caster.isFlying();
                case 28 -> caster.isGliding();
                case 29 -> caster.isInsideVehicle();
                default -> throw new IllegalStateException("Unknown team move check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        if (op == 0) return;
        Location feet = caster.getLocation();
        Vector offset = feet.toVector().subtract(base.toVector());
        Vector forward = wall.motion(1);
        double[] correction = new double[2];
        var decision1057 = BloodGate.PalaceBreach_carry_decision1.observe(BloodRules.team_carry(offset.getX(), offset.getY(), offset.getZ(), forward.getX(), forward.getZ(), height, SPEED, correction));
        if (decision1057.probe == 2) decision1057 = decision1057.observe(wall.clear(base.clone().add(0, frame[6], 0), feet.clone().add(0, frame[7], 0)));
        if (decision1057.accept()) return;
        // Correct a little each tick. No teleports, flight grants or resets of pre-existing fall distance.
        Vector velocity = wall.motion(correction[0]).setY(correction[1]);
        moved.add(caster.getUniqueId());
        GeneralMethods.tryDirectMotion(this, caster, velocity,
                (actual, motion) -> actual == caster && maintained() && safe(caster, feet, motion));
    }

    private boolean safe(LivingEntity actor, Location before, Vector motion) {
        var policy = BloodGate.PalaceBreach_safe;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> actor.getWorld() == before.getWorld();
                case 2 -> actor.getLocation().distanceSquared(before) < frame[8];
                case 3 -> CastChecks.canMove(this, actor, motion);
                case 4 -> AirMovementRoute.permitted(this, partner(), before, motion);
                case 5 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override protected void cleanup() {
        if (wall != null) wall.close();
    }

    @Override public Location getLocation() { return wall == null ? super.getLocation() : wall.center(); }
}
