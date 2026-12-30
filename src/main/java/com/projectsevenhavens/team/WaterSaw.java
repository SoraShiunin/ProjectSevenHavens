package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterPace;

/** A narrow jet fed at the point where two streams meet. The second bender directs it. */
public final class WaterSaw extends CooperativeMove {
    private static final int MAX_SPANS = BloodTuning.Constant_WaterSaw_MAX_SPANS;
    private static final double[] PROFILE = new double[12];
    private static final int[] GATES = new int[44];
    private static final int BLADE_SPANS = BloodRules.teamwork_nozzle(MAX_SPANS, Math.PI, PROFILE, GATES);
    // Reserve three of the original 27 pieces for the incoming stream.
    private final BeamRope jet = new BeamRope(this, BLADE_SPANS, null);
    private final BeamRope intake = new BeamRope(this, 1, null);
    private final SawSupply supply = new SawSupply(this);
    private boolean primed;
    private float yaw;
    private Location nozzle, tip, bladeRoot;
    private double reach;
    private final double[] plannedStep = new double[13];
    // 18 blocks at no more than .32 per step, with a second point for each guard probe.
    private final double[] tracePoints = new double[6 * 57];
    private int cuts;

    public WaterSaw(Player player) { super(player); }

    private boolean permitted(Location at) {
        int op = 1;
        while (op > 0) {
            boolean passed = switch (op) {
                case 1 -> CastChecks.permitted(this, at);
                case 2 -> solo();
                case 3 -> RegionProtection.isRegionProtected(partner(), at, this);
                case 4 -> isRemoved();
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    @Override protected boolean prepare() {
        nozzle = contact();
        tip = nozzle.clone();
        return open();
    }

    private boolean open() {
        int op = 5;
        while (op > 0) {
            boolean passed = switch (op) {
                case 5 -> permitted(nozzle);
                case 6 -> nozzle.getBlock().isPassable();
                case 7 -> nozzle.getBlock().getType() == Material.LAVA;
                case 8 -> player.getLocation().distanceSquared(nozzle) <= PROFILE[1];
                case 9 -> partner().getLocation().distanceSquared(nozzle) <= PROFILE[1];
                case 10 -> AirShield.blocksAttack(this, nozzle);
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    @Override protected boolean activate() {
        Location end = arrival();
        int op = 11;
        while (op > 0) {
            boolean passed = switch (op) {
                case 11 -> open();
                case 12 -> permitted(end);
                case 13 -> AirShield.blocksAttack(this, end, nozzle);
                case 14 -> AirMovementRoute.clear(this, partner(), end, nozzle.toVector().subtract(end.toVector()), PROFILE[3]);
                case 15 -> supply.start(nozzle);
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean feedState(int op, int tick) {
        while (op > 0) {
            boolean passed = switch (op) {
                case 16 -> open();
                case 17 -> supply.sustain(nozzle, tick);
                case 18 -> primed;
                case 19 -> isRemoved();
                case 20 -> { remove(); yield true; }
                case 21 -> { drawIntake(tick); yield true; }
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    @Override protected void advance(int tick) {
        int[] schedule = new int[11];
        int end = BloodRules.breach_saw(tick, schedule);
        if (end < 0) { remove(); return; }
        for (int i = 5; i < end; i++) {
            switch (schedule[i]) {
                case 1 -> { if (!feedState(16, tick)) return; }
                case 2 -> { if (!feedState(21, tick)) return; }
                case 3 -> { if (!trace(schedule)) return; }
                case 4 -> { drawJet(tick); if (isRemoved()) return; }
                case 5 -> tip.getWorld().spawnParticle(Particle.SPLASH, tip, 3, .11, .11, .11, .02);
                case 6 -> strike();
            }
        }
    }

    private boolean trace(int[] schedule) {
        Location aim = BlockSource.projectileAim(partner(), PROFILE[0], PROFILE[2],
                target -> !(target instanceof ArmorStand) && enemy(target));
        var gate2294 = BloodGate.WaterSaw_trace_gate1.observe(aim == null);
        if (gate2294.probe == 2) gate2294 = gate2294.observe(aim.getWorld() != nozzle.getWorld());
        if (gate2294.probe == 3) gate2294 = gate2294.observe(isRemoved());
        if (gate2294.accept()) { remove(); return false; }
        if (schedule[1] != 0) WaterAbility.playWaterbendingSound(nozzle);
        if (schedule[2] != 0) nozzle.getWorld().spawnParticle(Particle.SPLASH, nozzle, 3, .09, .09, .09, .02);
        int samples = BloodRules.linked_jet(aim.getX(), aim.getY(), aim.getZ(), tip.getX(), tip.getY(), tip.getZ(),
                nozzle.getX(), nozzle.getY(), nozzle.getZ(), WaterPace.ATTACK.scale(PROFILE[4]), plannedStep, tracePoints);
        reach = plannedStep[3];
        tip = nozzle.clone();
        if (samples < 0) { jet.clear(); return false; }
        Vector step = new Vector(plannedStep[0], plannedStep[1], plannedStep[2]);
        for (int i = 0; i < samples; i++) {
            Location next = point(tip, tracePoints, 6*i);
            var gate2295 = BloodGate.WaterSaw_trace_gate2.observe(permitted(next));
            if (gate2295.probe == 2) gate2295 = gate2295.observe(GeneralMethods.crossesClosedCorner(tip, next));
            if (gate2295.probe == 3) gate2295 = gate2295.observe(AirMovementRoute.permitted(this, partner(), tip, step));
            if (gate2295.probe == 4) gate2295 = gate2295.observe(AirShield.blocksAttack(this, tip, next));
            if (gate2295.accept()) break;
            if (!AirMovementRoute.clear(this, partner(), tip, step, plannedStep[8])) {
                // A grazing collision or protected corner stops the jet without cutting behind it.
                Vector unit = new Vector(plannedStep[4], plannedStep[5], plannedStep[6]);
                Location probe = point(next, tracePoints, 6*i + 3);
                var gate2296 = BloodGate.WaterSaw_trace_gate3.observe(permitted(probe));
                if (gate2296.probe == 2) gate2296 = gate2296.observe(GeneralMethods.crossesClosedCorner(tip, probe));
                if (gate2296.probe == 3) gate2296 = gate2296.observe(AirShield.blocksAttack(this, tip, probe));
                if (gate2296.accept()) break;
                var hit = tip.getWorld().rayTraceBlocks(tip, unit, plannedStep[7],
                        FluidCollisionMode.NEVER, true);
                var gate2297 = BloodGate.WaterSaw_trace_gate4.observe(hit != null);
                if (gate2297.probe == 2) gate2297 = gate2297.observe(hit.getHitBlock() != null);
                if (gate2297.accept()) {
                    Vector position = hit.getHitPosition();
                    int priorCuts = cuts;
                    int action = BloodRules.finalflowfront_contact(position.getX(), position.getY(), position.getZ(),
                            tip.getX(), tip.getY(), tip.getZ(), priorCuts, schedule[0], plannedStep);
                    if ((action & 1) != 0) {
                        Vector approach = new Vector(plannedStep[10], plannedStep[11], plannedStep[12]);
                        if (!AirMovementRoute.clear(this, partner(), tip, approach, plannedStep[8])) break;
                        tip.add(approach);
                    }
                    // A protection hook in clear() may have spent another cut.
                    var liveBranch656 = BloodGate.WaterSaw_trace_branch1.observe((action & 2) != 0);
                    if (liveBranch656.probe == 2) liveBranch656 = liveBranch656.observe(cuts == priorCuts);
                    if (liveBranch656.probe == 3) liveBranch656 = liveBranch656.observe(cuts < schedule[0]);
                    if (liveBranch656.accept()) cut(hit.getHitBlock());
                }
                break;
            }
            var gate2298 = BloodGate.WaterSaw_trace_gate5.observe(next.getBlock().getType() == Material.LAVA);
            if (gate2298.probe == 2) gate2298 = gate2298.observe(ContactFields.intercept(this, next, ElementalPart.WATER_SHOT, step));
            if (gate2298.probe == 3) gate2298 = gate2298.observe(isRemoved());
            if (gate2298.accept()) break;
            tip = next;
        }
        if (isRemoved()) return false;
        reach = tip.distance(nozzle);
        return true;
    }

    private static Location point(Location base, double[] coords, int i) {
        Location result = base.clone();
        result.setX(coords[i]);
        result.setY(coords[i + 1]);
        result.setZ(coords[i + 2]);
        return result;
    }

    private void drawIntake(int tick) {
        Location start = supply.origin();
        double[] linePlan = new double[22];
        int segments = BloodRules.finalflowfront_intake(start.getX(), start.getY(), start.getZ(),
                nozzle.getX(), nozzle.getY(), nozzle.getZ(), tick, Math.PI, linePlan);
        if (segments == 0) {
            intake.clear();
            primed = true;
            return;
        }
        // Fill once before the blade extends. Successive draws keep the line pressurized.
        for (int i = 0; i < segments; i++) linePlan[i] = Math.cos(linePlan[i]);
        primed = BloodRules.linked_intake(linePlan[21], primed, primed ? 0 : WaterPace.ATTACK.scale(PROFILE[4]), tick,
                start.getX(), start.getY(), start.getZ(), linePlan[18], linePlan[19], linePlan[20], linePlan);
        Quaternionf frame = new Quaternionf().rotationTo(0, 0, 1,
                (float) linePlan[6], (float) linePlan[7], (float) linePlan[8]);
        intake.begin();
        Location from = start;
        for (int i = 0; i < segments && !isRemoved(); i++) {
            Location to = point(start, linePlan, 9 + i * 3);
            // A pressure pulse runs from the pool to the nozzle without a second strand.
            float width = (float) linePlan[i + 3];
            intake.ribbon(from, to, Material.BLUE_ICE, width, width, frame);
            from = to;
        }
        intake.end();
    }

    private void drawJet(int tick) {
        double[] bladePlan = new double[4 + 3 * MAX_SPANS];
        int spans = BloodRules.breach_blade(reach, BLADE_SPANS, Math.sin(tick * Math.PI / 6), bladePlan);
        if (spans == 0) { jet.clear(); return; }
        int links = (int) bladePlan[0];
        Vector axis = tip.toVector().subtract(nozzle.toVector()).normalize();
        double horizontal = Math.hypot(axis.getX(), axis.getZ());
        double[] linksPlan = new double[4 * Math.max(1, links)];
        int framePlan = BloodRules.flowing_frame(spans, links, horizontal, tick, Math.PI, linksPlan);
        if ((framePlan & 256) != 0) yaw = (float) Math.atan2(axis.getX(), axis.getZ());
        Quaternionf frame = new Quaternionf().rotationY(yaw).rotateX((float) -Math.atan2(axis.getY(), horizontal));
        jet.begin(framePlan & 255);
        Location root = nozzle;
        for (int i = 0; i < links; i++) {
            linksPlan[4*i] = Math.sin(linksPlan[4*i]);
            linksPlan[4*i+1] = Math.sin(linksPlan[4*i+1]);
        }
        double[] points = new double[MAX_SPANS * 3 * 6];
        int end = BloodRules.linked_blade(nozzle.getX(), nozzle.getY(), nozzle.getZ(),
                tip.getX(), tip.getY(), tip.getZ(), axis.getX(), axis.getY(), axis.getZ(),
                horizontal, Math.sin(yaw), Math.cos(yaw), bladePlan, linksPlan, points);
        int p = 0;
        for (; p < links * 5 && !isRemoved(); p += 5) {
            Location next = point(nozzle, points, p);
            float bend = (float) Math.atan2(points[p + 3], points[p + 4]);
            jet.ribbon(root, next, Material.BLUE_ICE, (float) PROFILE[7], (float) PROFILE[7], new Quaternionf(frame).rotateX(-bend));
            root = next;
        }
        if (isRemoved()) return;
        bladeRoot = root;
        jet.ribbon(point(root, points, p), point(tip, points, p + 3), Material.BLUE_ICE, (float) PROFILE[8], (float) PROFILE[11], frame);

        Quaternionf tooth = new Quaternionf(frame).rotateX((float) PROFILE[10]);
        for (p += 6; p < end && !isRemoved(); p += 6) {
            jet.ribbon(point(root, points, p), point(root, points, p + 3),
                    Material.PACKED_ICE, (float) PROFILE[9], (float) bladePlan[30], tooth);
        }
        jet.end();
    }

    @Override protected void cleanup() {
        if (supply != null) supply.close();
        if (intake != null) intake.close();
        if (jet != null) jet.close();
    }

    private void strike() {
        long plan = BloodRules.flowing_strike(reach);
        if (plan == 0) return;
        candidates: for (var body : ProjectileContact.between(this, bladeRoot, tip, PROFILE[5])) {
            if (!(body instanceof LivingEntity target)) continue;
            Location center = null;
            for (long checks = plan; checks != 0; checks >>>= 4) {
                switch ((int) (checks & 15)) {
                    case 1 -> { var liveBranch657 = BloodGate.WaterSaw_strike_branch1.observe(target instanceof ArmorStand);
                    if (liveBranch657.probe == 2) liveBranch657 = liveBranch657.observe(enemy(target));
                    if (liveBranch657.accept()) continue candidates; }
                    case 2 -> {
                        center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
                        if (!permitted(center)) continue candidates;
                    }
                    case 3 -> { if (!SurfaceMark.clear(this, nozzle, center)) continue candidates; }
                    case 4 -> { if (AirShield.blocksAttack(this, nozzle, center)) continue candidates; }
                    case 5 -> { if (isRemoved()) continue candidates; }
                    case 6 -> {
                        DamageHandler.damageEntityConfirmed(target, PROFILE[6], this);
                        return;
                    }
                }
            }
        }
    }

    private boolean editable(Block cell) {
        // Restrict excavation to simple terrain, away from occupants and unstable cover.
        var liveBranch658 = BloodGate.WaterSaw_editable_branch1.observe(permitted(cell.getLocation().add(.5, .5, .5)));
        if (liveBranch658.probe == 2) liveBranch658 = liveBranch658.observe(PermanentTerrain.available(this, cell));
        if (liveBranch658.accept()) return false;
        if (!BloodRules.breach_soil(cell.getType().name().chars().toArray(), false)) return false;
        if (cell.getY() + 1 >= cell.getWorld().getMaxHeight()) return false;
        Block above = cell.getRelative(BlockFace.UP);
        boolean gravity = above.getType().hasGravity();
        var decision1078 = BloodGate.WaterSaw_editable_decision1.observe(gravity);
        if (decision1078.probe == 2) decision1078 = decision1078.observe(above.getType().isAir());
        boolean air = decision1078.accept();
        var decision1079 = BloodGate.WaterSaw_editable_decision2.observe(gravity);
        if (decision1079.probe == 2) decision1079 = decision1079.observe(air);
        if (decision1079.probe == 3) decision1079 = decision1079.observe(above.isPassable());
        boolean passable = decision1079.accept();
        double clearance = BloodRules.flowing_cover_cell(gravity, air, passable,
                !gravity && !air && !passable && above.isLiquid());
        if (clearance == 0) return false;
        return cell.getWorld().getNearbyEntities(BoundingBox.of(cell).expand(0, 0, 0, 0, clearance, 0),
                entity -> entity instanceof LivingEntity).isEmpty();
    }

    private boolean allowed(Block cell, Player actor) {
        var event = new BlockBreakEvent(cell, actor);
        event.setDropItems(false);
        event.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(event);
        var decision1080 = BloodGate.WaterSaw_allowed_decision1.observe(event.isCancelled());
        if (decision1080.probe == 2) decision1080 = decision1080.observe(maintained());
        return decision1080.accept();
    }

    private void cut(Block cell) {
        Location center = cell.getLocation().add(.5, .5, .5);
        var gate2299 = BloodGate.WaterSaw_cut_gate1.observe(permitted(center));
        if (gate2299.probe == 2) gate2299 = gate2299.observe(AirShield.blocksAttack(this, tip, center));
        if (gate2299.accept()) return;
        var before = cell.getBlockData();
        TempBlock layer = TempBlock.get(cell);
        if (layer != null) {
            // Only retire a published hostile wall through its owner. Never excavate its underlying state.
            var part = layer.surface();
            var owner = layer.getAbility().orElse(null);
            boolean settled = part.state() == ElementalPart.State.SETTLED;
            int checks = BloodRules.finalflowfront_wall(settled, part == ElementalPart.ICE,
                    settled && part != ElementalPart.ICE && part.solidEarth());
            if (checks == 0) return;
            for (; checks != 0; checks >>>= 4) {
                boolean allowed = switch (checks & 15) {
                    case BloodRules.FINALFLOWFRONT_OP_FRACTURE -> Reaction.EARTH_FRACTURE.enabled();
                    case BloodRules.FINALFLOWFRONT_OP_HOSTILE -> owner != null && owner.getPlayer() != null && enemy(owner.getPlayer());
                    case BloodRules.FINALFLOWFRONT_OP_SITE -> permitted(center);
                    case BloodRules.FINALFLOWFRONT_OP_SURFACE -> TempBlock.get(cell) == layer && layer.releaseSurface(part);
                    default -> throw new IllegalStateException("Unknown saw surface action");
                };
                if (!allowed) return;
            }
        } else {
            int[] checks = new int[5];
            int count = BloodRules.breach_dig(solo(), checks);
            for (int i = 0; i < count; i++) {
                boolean passed = switch (checks[i]) {
                    case 1 -> editable(cell);
                    case 2 -> allowed(cell, player);
                    case 3 -> editable(cell) && before.equals(cell.getBlockData());
                    case 4 -> allowed(cell, partner());
                    default -> false;
                };
                if (!passed) return;
            }
            var hole = new TempBlock(cell, Material.AIR.createBlockData(), TempBlock.terrainRecoveryTime(), this)
                    .setCanSuffocate(false);
            if (!hole.isExposed()) return;
        }
        cuts++;
        cell.getWorld().spawnParticle(Particle.BLOCK, tip, 12, .15, .15, .15, .04, before);
    }

    @Override public Location getLocation() { return tip == null ? super.getLocation() : tip.clone(); }
}
