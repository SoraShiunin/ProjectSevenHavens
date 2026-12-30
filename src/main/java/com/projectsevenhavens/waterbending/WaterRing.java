package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Four independent portions. A portion can leave the reserve exactly once, by guard or launch. */
public final class WaterRing extends WaterAbility implements ContactFields.Receiver {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Water.WaterRing.";
    private static final double ORBIT = BloodTuning.Constant_WaterRing_ORBIT;
    // Guard, search, scan budget, clearance, contact radii, aim, wave and intake heights.
    private final double[] shape = new double[9];
    private static final double SHOT_RADIUS = BloodTuning.Constant_WaterRing_SHOT_RADIUS;
    private static final double SHOT_STEP = BloodTuning.Constant_WaterRing_SHOT_STEP;
    private static final org.bukkit.block.data.BlockData WATER = Material.WATER.createBlockData(data ->
            ((org.bukkit.block.data.Levelled) data).setLevel(1));
    private final Map<Block, TempBlock> cells = new HashMap<>(4);

    private final class Portion implements ContactFields.Receiver {
        final int side;
        Block anchor;
        BlockDisplay display;

        Portion(int side) { this.side = side; }
        Location point;
        Vector heading;
        double distance;
        boolean frozen;

        void hideIce() {
            if (display != null) display.remove();
            display = null;
        }

        boolean visibleGuard() {
            if (frozen) return display != null && display.isValid() && display.getWorld() == point.getWorld()
                    && display.getBlock().getMaterial() == Material.BLUE_ICE;
            var gate2605 = BloodGate.WaterRing_visibleGuard_gate1.observe(anchor == null);
            if (gate2605.probe == 2) gate2605 = gate2605.observe(anchor.equals(point.getBlock()));
            if (gate2605.accept()) return false;
            TempBlock layer = cells.get(anchor);
            var decision1244 = BloodGate.WaterRing_visibleGuard_decision1.observe(layer != null);
            if (decision1244.probe == 2) decision1244 = decision1244.observe(layer.surface() == ElementalPart.LIQUID_GUARD);
            if (decision1244.probe == 3) decision1244 = decision1244.observe(empty(anchor));
            return decision1244.accept();
        }

        @Override public ElementalPart material(CoreAbility cast, Location point) {
            return frozen ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
        }

        @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
            var gate2606 = BloodGate.WaterRing_accepts_gate1.observe(busy);
            if (gate2606.probe == 2) gate2606 = gate2606.observe(shots.contains(this));
            if (gate2606.probe == 3) gate2606 = gate2606.observe(point == null);
            if (gate2606.probe == 4) gate2606 = gate2606.observe(CastChecks.permitted(WaterRing.this, point));
            if (gate2606.accept()) return false;
            int action = BloodRules.sea_reaction(false, false, frozen, !frozen, false,
                    rule == Reaction.HEAT_THAWS_ICE, rule == Reaction.COLD_FREEZES_WATER, false);
            var decision1245 = BloodGate.WaterRing_accepts_decision1.observe(action != 0);
            if (decision1245.probe == 2) decision1245 = decision1245.observe(action != 3);
            if (decision1245.probe == 3) decision1245 = decision1245.observe(bPlayer.canIcebend());
            return decision1245.accept();
        }

        @Override public boolean receive(Reaction rule, CoreAbility source, Location where) {
            if (!accepts(rule, source, where)) return false;
            frozen = rule == Reaction.COLD_FREEZES_WATER;
            render(this, 0);
            updateWater();
            return true;
        }
    }
    private final List<Portion> reserve = new ArrayList<>(4);
    private final List<Portion> shots = new ArrayList<>(4);
    private final Set<UUID> deflected = new HashSet<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute("IceDamage") private double iceDamage;
    private Location center;
    private WaterSourceVolume.Selection selected;
    private int duration, slot;
    private boolean frozen, paid, formed, busy;
    private long formedAt;
    private long fired = -1;

    public static void toggle(Player player) {
        WaterRing ring = getAbility(player, WaterRing.class);
        if (ring == null) new WaterRing(player);
        else ring.dismiss();
    }

    public WaterRing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            cooldown = BloodRules.orbit_setup(getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_WaterRing_Cooldown), ORBIT, shape);
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_WaterRing_Duration_Millis, BloodTuning.Limit_WaterRing_Duration_Cap);
            reach = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_WaterRing_SelectRange_Initial, BloodTuning.Limit_WaterRing_SelectRange_Min, BloodTuning.Limit_WaterRing_SelectRange_Max);
            range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_WaterRing_Range_Initial, BloodTuning.Limit_WaterRing_Range_Min, BloodTuning.Limit_WaterRing_Range_Max);
            speed = CastChecks.number(CONFIG + "Speed", BloodTuning.Limit_WaterRing_Speed_Initial, BloodTuning.Limit_WaterRing_Speed_Min, BloodTuning.Limit_WaterRing_Speed_Max);
            damage = CastChecks.number(CONFIG + "Damage", BloodTuning.Limit_WaterRing_Damage_Initial, BloodTuning.Limit_WaterRing_Damage_Min, BloodTuning.Limit_WaterRing_Damage_Max);
            iceDamage = CastChecks.number(CONFIG + "IceDamage", BloodTuning.Limit_WaterRing_IceDamage_Initial, BloodTuning.Limit_WaterRing_IceDamage_Min, BloodTuning.Limit_WaterRing_IceDamage_Max);
            slot = bPlayer.getCurrentSlot() + 1;
            center = chest();
            Block source = WaterSourceVolume.followUp(this, BlockSource.recentWater(player, reach, true),
                    reach, WaterSourceVolume.RING_UNITS);
            if (source == null) { WaterSourceVolume.missingSource(this, reach); return; }
            if (!WaterSourceVolume.canSelect(this, source, WaterSourceVolume.RING_UNITS)) return;
            selected = WaterSourceVolume.Selection.capture(source);
            start(false);
            if (CastChecks.active(this)) gather();
        });
    }

    private Location chest() { return player.getLocation().add(0, BloodRules.orbit_chest(player.getHeight()), 0); }

    private void gather() {
        center = chest();
        Block source = selected.source();
        var decision1246 = BloodGate.WaterRing_gather_decision1.observe(CastChecks.maintain(this, true));
        if (decision1246.probe == 2) decision1246 = decision1246.observe(CastChecks.bound(this, slot));
        if (decision1246.probe == 3) decision1246 = decision1246.observe(bPlayer.getCurrentSlot() + 1 == slot);
        if (decision1246.probe == 4) decision1246 = decision1246.observe(CastChecks.permitted(this, center));
        if (decision1246.probe == 5) decision1246 = decision1246.observe(CastChecks.permitted(this, source.getLocation()));
        if (decision1246.probe == 6) decision1246 = decision1246.observe(selected.matches(source));
        if (decision1246.probe == 7) decision1246 = decision1246.observe(isSource(player, source));
        boolean valid = decision1246.accept();
        double distance2 = valid ? player.getEyeLocation().distanceSquared(source.getLocation().add(.5, .5, .5)) : 0;
        if (!BloodRules.orbit_source(valid, distance2, reach)) {
            remove();
            return;
        }
        Location rim = nearRim(source);
        if (rim == null) { remove(); return; }
        var status = WaterIntake.step(this, source, rim);
        boolean arrived = status == WaterIntake.Status.ARRIVED;
        int phase = BloodRules.spray_supply(status == WaterIntake.Status.MOVING, false, arrived,
                arrived && selected.matches(source));
        if (phase == 1) {
            // Finite cells roll back on a lost binding or a failed stamina debit.
            boolean finite = WaterSourceVolume.isFinite(this, source);
            boolean drawn = WaterSourceVolume.draw(this, source, WaterSourceVolume.RING_UNITS,
                    () -> (finite || selected.matches(source)) && CastChecks.bound(this, slot) && CastChecks.pay(this));
            phase = BloodRules.spray_supply(false, true, drawn, drawn && CastChecks.active(this));
        }
        if (phase == -1) remove();
        if (phase != 2) return;
        paid = true;
        selected = null;
        bPlayer.addCooldown(this);
        if (!isRemoved()) playWaterbendingSound(source.getLocation());
        if (!com.projectsevenhavens.waterbending.plant.PlantRegrowth.drying(this)) form();
    }

    // Preview the unoccupied rim without creating a guard, a shot or any reserve water.
    private Location nearRim(Block source) {
        var taken = new HashSet<Block>(4);
        Location feet = player.getLocation();
        Location from = source.getLocation().add(.5, shape[8], .5);
        Location[] rim = new Location[4];
        double[] points = new double[12];
        for (int side = 0; side < rim.length; side++) {
            Location point = liquidAnchor(feet, side, null, taken);
            if (point == null) return null;
            taken.add(point.getBlock());
            rim[side] = point;
            points[3 * side] = point.getX();
            points[3 * side + 1] = point.getY();
            points[3 * side + 2] = point.getZ();
        }
        int nearest = BloodRules.spray_rim(from.getX(), from.getY(), from.getZ(), points);
        return nearest < 0 ? null : rim[nearest];
    }

    private void form() {
        int count = BloodRules.orbit_form(formed, paid, isRemoved());
        if (count == 0) return;
        formed = true;
        formedAt = getRunningTicks();
        for (int i = 0; i < count; i++) reserve.add(new Portion(i));
        if (!orbit()) { remove(); return; }
        publish();
    }

    private void publish() {
        updateWater();
        if (isRemoved()) return;
        ContactFields.forget(this);
        if (!reserve.isEmpty()) ContactFields.attach(this, this, List.of(center), shape[0]);
        for (Portion shot : shots) ContactFields.attach(this, shot, List.of(shot.point), shape[4]);
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        return reserve == null || reserve.isEmpty() ? ElementalPart.NONE : frozen ? ElementalPart.ICE_GUARD : ElementalPart.LIQUID_GUARD;
    }

    private boolean orbit() {
        center = chest();
        if (!frozen) {
            liquidOrbit();
            return !isRemoved();
        }
        int n = 0, count = reserve.size();
        double[] angles = new double[4];
        BloodRules.spray_angles(getRunningTicks(), Math.PI, count, true, angles);
        for (Portion p : List.copyOf(reserve)) {
            // A protection hook may have spent another portion.
            if (count != reserve.size()) {
                count = reserve.size();
                BloodRules.spray_angles(getRunningTicks(), Math.PI, count, true, angles);
            }
            double theta = angles[n++];
            double[] offsets = new double[3 + 4 * (int) (ORBIT / .25)];
            int end = BloodRules.whirl_orbit(Math.cos(theta), shape[7] * Math.sin(2 * theta), Math.sin(theta), ORBIT, offsets);
            Location point = null;
            for (int i = 3; i < end; i += 4) {
                Location candidate = center.clone().add(offsets[i], offsets[i + 1], offsets[i + 2]);
                var gate2607 = BloodGate.WaterRing_orbit_gate1.observe(CastChecks.permitted(this, candidate));
                if (gate2607.probe == 2) gate2607 = gate2607.observe(GeneralMethods.projectileClear(candidate.getWorld(), candidate.toVector(), shape[3]));
                if (gate2607.probe == 3) gate2607 = gate2607.observe(BlockSource.clearAim(center, new Vector(offsets[0], offsets[1], offsets[2]), offsets[i + 3], null));
                if (gate2607.accept()) {
                    point = candidate;
                    break;
                }
            }
            if (isRemoved()) return false;
            p.point = point;
            if (point == null) p.hideIce();
            else render(p, theta);
        }
        return true;
    }

    // Real water changes in whole cells. Keep each guard on the same side of the rider and
    // move the spray instead of replacing all four blocks as the angle crosses a grid line.
    private void liquidOrbit() {
        var taken = new HashSet<Block>();
        double[] angles = new double[4];
        BloodRules.spray_angles(getRunningTicks(), Math.PI, reserve.size(), false, angles);
        double[] offsets = new double[3 * angles.length];
        for (int i = 0; i < angles.length; i++) {
            offsets[i * 3] = Math.cos(angles[i]);
            offsets[i * 3 + 1] = Math.sin(2 * angles[i]);
            offsets[i * 3 + 2] = Math.sin(angles[i]);
        }
        BloodRules.orbit_spray(ORBIT, shape[7], offsets);
        Location feet = player.getLocation();
        for (Portion p : List.copyOf(reserve)) {
            if (isRemoved()) return;
            Location anchor = liquidAnchor(feet, p.side, p.anchor, taken);
            p.anchor = anchor == null ? null : anchor.getBlock();
            p.point = anchor;
            p.hideIce();
            if (p.anchor == null) continue;
            taken.add(p.anchor);
            int side = 3 * p.side;
            var spray = center.clone().add(offsets[side], offsets[side + 1], offsets[side + 2]);
            var effectGate494 = BloodGate.WaterRing_liquidOrbit_effect1.observe(CastChecks.permitted(this, spray));
            if (effectGate494.probe == 2) effectGate494 = effectGate494.observe(spray.getBlock().isPassable());
            if (effectGate494.accept())
                spray.getWorld().spawnParticle(Particle.SPLASH, spray, 2, .11,.11,.11,.01);
        }
    }

    private Location liquidAnchor(Location feet, int side, Block previous, Set<Block> taken) {
        int y = BloodRules.orbit_row(feet.getY());
        double[] points = new double[12];
        boolean retain = BloodRules.whirl_anchors(feet.getX(), feet.getZ(), ORBIT, player.getWidth(), side,
                previous != null && previous.getWorld() == feet.getWorld() && previous.getY() == y,
                previous == null ? 0 : previous.getX(), previous == null ? 0 : previous.getZ(), points);
        Location anchor = retain ? waterPoint(previous.getX(), y, previous.getZ(), points[10], points[11], taken) : null;
        for (int i = 0; i < 10 && anchor == null; i += 2) {
            double ax = points[i], az = points[i + 1];
            anchor = waterPoint(Location.locToBlock(ax), y, Location.locToBlock(az), ax, az, taken);
        }
        return anchor;
    }

    private Location waterPoint(int x, int y, int z, double desiredX, double desiredZ, Set<Block> taken) {
        Location point = new Location(center.getWorld(), desiredX, BloodRules.orbit_level(center.getY(), y), desiredZ);
        if (!CastChecks.permitted(this, point)) return null;
        Block block = point.getBlock();
        if (taken.contains(block)) return null;
        TempBlock current = cells.get(block);
        // The stream can already occupy its destination cell on the last approach tick.
        var liveBranch831 = BloodGate.WaterRing_waterPoint_branch1.observe(paid);
        if (liveBranch831.probe == 2) liveBranch831 = liveBranch831.observe(current == null);
        if (liveBranch831.accept()) {
            TempBlock incoming = TempBlock.get(block);
            var effectGate495 = BloodGate.WaterRing_waterPoint_effect1.observe(incoming != null);
            if (effectGate495.probe == 2) effectGate495 = effectGate495.observe(incoming.getAbility().orElse(null) == this);
            if (effectGate495.accept()) current = incoming;
        }
        if (current != null ? !current.isExposed() : !block.getType().isAir()
                || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return null;
        double[] ray = new double[4];
        var decision1247 = BloodGate.WaterRing_waterPoint_decision1.observe(BloodRules.orbit_ray(center.getX(), center.getY(), center.getZ(), point.getX(), point.getY(), point.getZ(), shape[0], false, ray));
        if (decision1247.probe == 2) decision1247 = decision1247.observe(empty(block));
        if (decision1247.probe == 3) decision1247 = decision1247.observe(BlockSource.clearAim(center, new Vector(ray[0], ray[1], ray[2]), ray[3], null));
        if (decision1247.accept()) return null;
        return point;
    }

    private static boolean empty(Block cell) {
        return cell.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(cell),
                entity -> entity instanceof LivingEntity).isEmpty();
    }

    // Liquid portions occupy real, non-source water. Diff the union of cells, so two crossing
    // portions cannot erase each other's water or bury a player edit under a new layer.
    private void updateWater() {
        Map<Block, ElementalPart> wanted = new HashMap<>(4);
        for (Portion p : reserve) requestWater(p, ElementalPart.LIQUID_GUARD, wanted);
        for (Portion p : shots) requestWater(p, ElementalPart.WATER_SHOT, wanted);
        // Install the next cells before releasing the trailing ones. Leave untouched layers in place.
        for (var entry : wanted.entrySet()) {
            Block block = entry.getKey();
            TempBlock current = cells.get(block);
            boolean exposed = current != null && current.isExposed();
            var decision1248 = BloodGate.WaterRing_updateWater_decision1.observe(exposed);
            if (decision1248.probe == 2) decision1248 = decision1248.observe(CastChecks.permitted(this, block.getLocation()));
            if (decision1248.probe == 3) decision1248 = decision1248.observe(block.getType().isAir());
            if (decision1248.probe == 4) decision1248 = decision1248.observe(TempBlock.isTempBlock(block));
            if (decision1248.probe == 5) decision1248 = decision1248.observe(TempBlock.hasRecoveryRecord(block));
            boolean available = decision1248.accept();
            int action = BloodRules.orbit_layer(false, true, exposed, available);
            if (action == 1) current.surface(entry.getValue(), null);
            if (action != 2) continue;
            TempBlock layer = new TempBlock(block, WATER, this).setBendableSource(false).surface(entry.getValue(), null);
            var effectGate496 = BloodGate.WaterRing_updateWater_effect1.observe(isRemoved());
            if (effectGate496.probe == 2) effectGate496 = effectGate496.observe(layer.isExposed());
            if (effectGate496.accept()) cells.put(block, layer);
            else WaterSourceVolume.releaseLayer(layer);
        }
        for (var entry : List.copyOf(cells.entrySet())) {
            Block block = entry.getKey();
            TempBlock current = entry.getValue();
            boolean keep = wanted.containsKey(block);
            if (BloodRules.orbit_layer(true, keep, keep && current.isExposed(), false) != -1) continue;
            cells.remove(block);
            WaterSourceVolume.releaseLayer(current);
        }
    }

    private void requestWater(Portion p, ElementalPart part, Map<Block, ElementalPart> wanted) {
        var gate2608 = BloodGate.WaterRing_requestWater_gate1.observe(p.frozen);
        if (gate2608.probe == 2) gate2608 = gate2608.observe(p.point == null);
        if (gate2608.probe == 3) gate2608 = gate2608.observe(CastChecks.permitted(this, p.point));
        if (gate2608.accept()) return;
        Block block = p.point.getBlock();
        // Leave the caster's body, other players and existing terrain alone, even at a tight turn.
        if (!BloodRules.orbit_request(empty(block), part == ElementalPart.LIQUID_GUARD, p.anchor != null)) return;
        wanted.put(block, part);
    }

    private void render(Portion p, double theta) {
        boolean shot = p.heading != null;
        if (p.frozen) {
            boolean spawn = p.display == null || !p.display.isValid();
            double[] pose = new double[5];
            boolean draw = BloodRules.orbit_pose(shot, spawn, displayMotion.due(), theta,
                    shot ? 0 : Math.sin(theta * 2), shot ? p.heading.getY() : 0, pose);
            float width = (float) pose[0], depth = (float) pose[1];
            Quaternionf angle = null;
            if (draw) {
                angle = shot ? new Quaternionf().rotateY((float) Math.atan2(p.heading.getX(), p.heading.getZ()))
                        .rotateX((float) -Math.asin(pose[2]))
                        : new Quaternionf().rotateY((float) pose[2]).rotateZ((float) pose[3]);
                angle.rotateZ((float) pose[4]);
                draw = displayMotion.pose(p.side, p.display, p.point, width, width, depth, angle);
            }
            if (spawn) p.display = MovingBlock.spawn(this, p.point, Material.BLUE_ICE.createBlockData(), .3f);
            else if (!MovingBlock.move(this, p.display, p.point, draw)) p.hideIce();
            var effectGate497 = BloodGate.WaterRing_render_effect1.observe(draw);
            if (effectGate497.probe == 2) effectGate497 = effectGate497.observe(p.display != null);
            if (effectGate497.accept()) MovingBlock.pose(p.display, width, width, depth, angle);
        } else p.hideIce();
        if (!isRemoved()) p.point.getWorld().spawnParticle(p.frozen ? Particle.SNOWFLAKE : Particle.SPLASH, p.point, shot ? 5 : 2,
                .11,.11,.11,.01);
    }

    public static void punch(Player player) {
        WaterRing ring = getAbility(player, WaterRing.class);
        var liveBranch832 = BloodGate.WaterRing_punch_branch1.observe(ring != null);
        if (liveBranch832.probe == 2) liveBranch832 = liveBranch832.observe(ring.busy);
        if (liveBranch832.accept()) ring.launch();
    }

    private void launch() {
        var decision1249 = BloodGate.WaterRing_launch_decision1.observe(BloodRules.orbit_fire(fired, getRunningTicks(), reserve.size()));
        if (decision1249.probe == 2) decision1249 = decision1249.observe(CastChecks.maintain(this, true));
        if (decision1249.probe == 3) decision1249 = decision1249.observe(CastChecks.bound(this, slot));
        if (decision1249.probe == 4) decision1249 = decision1249.observe(frozen);
        if (decision1249.probe == 5) decision1249 = decision1249.observe(bPlayer.canIcebend());
        if (decision1249.accept()) return;
        busy = true;
        try {
            Location aim = BlockSource.projectileAim(player, BloodRules.orbit_aim(range), shape[6], target -> CastChecks.enemy(this, target));
            var gate2609 = BloodGate.WaterRing_launch_gate1.observe(aim == null);
            if (gate2609.probe == 2) gate2609 = gate2609.observe(isRemoved());
            if (gate2609.probe == 3) gate2609 = gate2609.observe(reserve.isEmpty());
            if (gate2609.accept()) return;
            Portion p = launchPortion(aim);
            var liveBranch833 = BloodGate.WaterRing_launch_branch1.observe(p == null);
            if (liveBranch833.probe == 2) liveBranch833 = liveBranch833.observe(reserve.remove(p));
            if (liveBranch833.accept()) return;
            double[] ray = new double[4];
            BloodRules.orbit_ray(p.point.getX(), p.point.getY(), p.point.getZ(), aim.getX(), aim.getY(), aim.getZ(),
                    shape[0], true, ray);
            p.heading = new Vector(ray[0], ray[1], ray[2]);
            shots.add(p);
            fired = getRunningTicks();
            publish();
            if (p.frozen) playIcebendingSound(p.point);
            else playWaterbendingSound(p.point);
        } finally { busy = false; }
    }

    private List<Portion> closest(Location aim, boolean blocking) {
        var candidates = new ArrayList<>(reserve);
        if (!blocking) candidates.removeIf(p -> p.point == null || p.point.getWorld() != aim.getWorld());
        if (candidates.size() < 2) return candidates;
        double[] distances = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            Location point = candidates.get(i).point;
            distances[i] = (point == null ? center : point).distanceSquared(aim);
        }
        int[] order = new int[candidates.size()];
        int count = BloodRules.whirl_rank(distances, order);
        var ranked = new ArrayList<Portion>(count);
        for (int i = 0; i < count; i++) ranked.add(candidates.get(order[i]));
        return ranked;
    }

    private Portion launchPortion(Location aim) {
        for (Portion p : closest(aim, false)) {
            var gate2610 = BloodGate.WaterRing_launchPortion_gate1.observe(clearDeparture(p.point, aim));
            if (gate2610.probe == 2) gate2610 = gate2610.observe(p.visibleGuard());
            if (gate2610.accept()) return p;
        }
        return null;
    }

    // Check only the first block of travel. Shield, entity and elemental contacts belong to advance().
    private boolean clearDeparture(Location from, Location aim) {
        double[] path = new double[1 + 4 * (int) Math.ceil(1 / SHOT_STEP)];
        int end = BloodRules.spray_departure(from.getX(), from.getY(), from.getZ(),
                aim.getX(), aim.getY(), aim.getZ(), SHOT_STEP, path);
        var gate2611 = BloodGate.WaterRing_clearDeparture_gate1.observe(end < 0);
        if (gate2611.probe == 2) gate2611 = gate2611.observe(CastChecks.permitted(this, from));
        if (gate2611.probe == 3) gate2611 = gate2611.observe(GeneralMethods.projectileClear(from, SHOT_RADIUS));
        if (gate2611.accept()) return false;
        Location next = from.clone();
        for (int i = 1; i < end; i += 4) {
            next.setX(path[i]);
            next.setY(path[i + 1]);
            next.setZ(path[i + 2]);
            var gate2612 = BloodGate.WaterRing_clearDeparture_gate2.observe(CastChecks.permitted(this, next));
            if (gate2612.probe == 2) gate2612 = gate2612.observe(GeneralMethods.projectileClear(next, SHOT_RADIUS));
            if (gate2612.accept()) return false;
        }
        return true;
    }

    private boolean advance(Portion p) {
        double[] path = new double[1 + 4 * (int) Math.ceil(4 / SHOT_STEP)];
        int end = BloodRules.spray_flight(p.point.getX(), p.point.getY(), p.point.getZ(),
                p.heading.getX(), p.heading.getY(), p.heading.getZ(), speed, range, p.distance, SHOT_STEP, path);
        if (end <= 0) return false;
        for (int i = 1; i < end; i += 4) {
            Location next = p.point.clone();
            next.setX(path[i]);
            next.setY(path[i + 1]);
            next.setZ(path[i + 2]);
            var gate2613 = BloodGate.WaterRing_advance_gate1.observe(CastChecks.permitted(this, next));
            if (gate2613.probe == 2) gate2613 = gate2613.observe(AirShield.blocksAttack(this, p.point, next));
            if (gate2613.probe == 3) gate2613 = gate2613.observe(isRemoved());
            if (gate2613.accept()) return false;
            var part = p.frozen ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
            if (!GeneralMethods.projectileClear(next, SHOT_RADIUS)) return false;
            if (reactAt(next, part, p.heading)) return false;
            var gate2614 = BloodGate.WaterRing_advance_gate2.observe(isRemoved());
            if (gate2614.probe == 2) gate2614 = gate2614.observe(GeneralMethods.projectileClear(next, SHOT_RADIUS));
            if (gate2614.accept()) return false;
            var impact = next.getWorld().rayTraceEntities(p.point, p.heading, path[0], shape[5],
                    entity -> entity instanceof LivingEntity living && CastChecks.enemy(this, living));
            p.point = next;
            p.distance = path[i + 3];
            if (impact != null && impact.getHitEntity() instanceof LivingEntity target) {
                var effectGate498 = BloodGate.WaterRing_advance_effect1.observe(isRemoved());
                if (effectGate498.probe == 2) effectGate498 = effectGate498.observe(CastChecks.enemy(this, target));
                if (effectGate498.accept())
                    DamageHandler.damageEntityConfirmed(target, BloodRules.orbit_hit(p.frozen, iceDamage, damage), this);
                return false;
            }
        }
        render(p, 0);
        return true;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
        var gate2615 = BloodGate.WaterRing_accepts_gate2.observe(busy);
        if (gate2615.probe == 2) gate2615 = gate2615.observe(reserve.isEmpty());
        if (gate2615.probe == 3) gate2615 = gate2615.observe(CastChecks.bound(this, slot));
        if (gate2615.probe == 4) gate2615 = gate2615.observe(CastChecks.maintain(this, false));
        if (gate2615.accept()) return false;
        int reaction = BloodRules.sea_reaction(true, false, frozen, !frozen,
                false, rule == Reaction.HEAT_THAWS_ICE, rule == Reaction.COLD_FREEZES_WATER, rule == Reaction.WATER_INTERCEPTION);
        var decision1250 = BloodGate.WaterRing_accepts_decision2.observe(reaction != 0);
        if (decision1250.probe == 2) decision1250 = decision1250.observe(reaction != 3);
        if (decision1250.probe == 3) decision1250 = decision1250.observe(bPlayer.canIcebend());
        return decision1250.accept();
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location point) {
        int effect = BloodRules.spray_guard(reserve.size(), busy, isRemoved(),
                rule == Reaction.WATER_INTERCEPTION, rule == Reaction.COLD_FREEZES_WATER);
        if (effect == 0) return false;
        if (effect == 1) block(point);
        else {
            frozen = effect == 3;
            for (Portion p : reserve) p.frozen = frozen;
            if (!orbit()) return false;
            updateWater();
            if (frozen) playIcebendingSound(center);
            else playWaterbendingSound(center);
        }
        return true;
    }

    private void block(Location point) {
        // The defensive field still covers the rider while a displaced portion waits for space.
        var nearest = closest(point, true);
        Portion p = nearest.isEmpty() ? null : nearest.getFirst();
        var liveBranch834 = BloodGate.WaterRing_block_branch1.observe(p == null);
        if (liveBranch834.probe == 2) liveBranch834 = liveBranch834.observe(reserve.remove(p));
        if (liveBranch834.accept()) return;
        p.hideIce();
        point.getWorld().spawnParticle(p.frozen ? Particle.SNOWFLAKE : Particle.SPLASH, point, 18, .24,.24,.24,.035);
        publish();
        settle(true, false);
    }

    private void interceptObjects() {
        if (!Reaction.WATER_INTERCEPTION.enabled()) return;
        int budget = (int) shape[2];
        for (var object : center.getWorld().getNearbyEntities(center, shape[1], shape[1], shape[1], PhysicalObjects::missile)) {
            var liveBranch835 = BloodGate.WaterRing_interceptObjects_branch1.observe(reserve.isEmpty());
            if (liveBranch835.probe == 2) liveBranch835 = liveBranch835.observe(isRemoved());
            if (liveBranch835.probe == 3) liveBranch835 = liveBranch835.observe(--budget < 0);
            if (liveBranch835.accept()) return;
            if (!(object instanceof Projectile shot)) continue;
            var liveBranch836 = BloodGate.WaterRing_interceptObjects_branch2.observe(deflected.contains(shot.getUniqueId()));
            if (liveBranch836.probe == 2) liveBranch836 = liveBranch836.observe(AirWallImpact.opposingProjectile(this, shot));
            if (liveBranch836.accept()) continue;
            Location at = shot.getLocation();
            Vector out = at.toVector().subtract(center.toVector());
            Vector travel = shot.getVelocity();
            double[] motion = new double[10];
            double crossing = BloodRules.sea_guard(out.getX(), out.getY(), out.getZ(),
                    travel.getX(), travel.getY(), travel.getZ(), shape[0], motion);
            var gate2616 = BloodGate.WaterRing_interceptObjects_gate1.observe(crossing == -2);
            if (gate2616.probe == 2) gate2616 = gate2616.observe(CastChecks.permitted(this, at));
            if (gate2616.probe == 3) gate2616 = gate2616.observe(crossing < 0);
            if (gate2616.accept()) continue;
            var gate2617 = BloodGate.WaterRing_interceptObjects_gate2.observe(crossing > 0);
            if (gate2617.probe == 2) gate2617 = gate2617.observe(CastChecks.canMove(this, shot, new Vector(motion[0], motion[1], motion[2])));
            if (gate2617.accept()) continue;
            if (!BlockSource.clearAim(center, new Vector(motion[3], motion[4], motion[5]), motion[6], null)) continue;
            busy = true;
            try {
                Vector redirect = new Vector(motion[7], motion[8], motion[9]);
                if (GeneralMethods.trySetVelocity(this, shot, redirect, (actual, velocity) ->
                        actual == shot && PhysicalObjects.missile(shot) && AirWallImpact.opposingProjectile(this, shot)
                        && CastChecks.permitted(this, at) && shot.getLocation().equals(at) && shot.getVelocity().equals(travel)
                        && !reserve.isEmpty() && CastChecks.active(this) && Reaction.WATER_INTERCEPTION.enabled()
                        && BloodRules.orbit_outgoing(velocity.getX(), velocity.getY(), velocity.getZ(),
                                redirect.getX(), redirect.getY(), redirect.getZ()) && CastChecks.canMove(this, shot, velocity))) {
                    deflected.add(shot.getUniqueId());
                    block(at);
                }
            } finally { busy = false; }
        }
    }

    @Override public void progress() {
        boolean drawn = paid;
        var decision1251 = BloodGate.WaterRing_progress_decision1.observe(drawn);
        if (decision1251.probe == 2) decision1251 = decision1251.observe(CastChecks.maintain(this, false));
        if (decision1251.probe == 3) decision1251 = decision1251.observe(CastChecks.permitted(this, center));
        boolean active = decision1251.accept();
        var decision1252 = BloodGate.WaterRing_progress_decision2.observe(active);
        if (decision1252.probe == 2) decision1252 = decision1252.observe(formed);
        if (decision1252.probe == 3) decision1252 = decision1252.observe(reserve.isEmpty());
        boolean guarding = decision1252.accept();
        var decision1253 = BloodGate.WaterRing_progress_decision3.observe(guarding);
        if (decision1253.probe == 2) decision1253 = decision1253.observe(CastChecks.bound(this, slot));
        boolean bound = decision1253.accept();
        int phase = BloodRules.spray_ring(drawn, active, formed, guarding, bound,
                getRunningTicks(), formedAt, duration, frozen);
        switch (phase) {
            case -1 -> { remove(); return; }
            case 0 -> { gather(); return; }
            case 1 -> { form(); return; }
            case 3 -> dismiss();
            case 4 -> { if (!bPlayer.canIcebend()) dismiss(); }
        }
        // Dismissal can publish live shots. Read the reserve again after callbacks.
        if (!reserve.isEmpty()) {
            if (!orbit()) { remove(); return; }
            interceptObjects();
        }
        for (Portion p : List.copyOf(shots)) {
            var liveBranch837 = BloodGate.WaterRing_progress_branch1.observe(isRemoved());
            if (liveBranch837.probe == 2) liveBranch837 = liveBranch837.observe(advance(p));
            if (liveBranch837.accept()) retire(p);
        }
        settle(false, isRemoved());
    }

    private void settle(boolean published, boolean removed) {
        switch (BloodRules.orbit_finish(reserve.size(), shots.size(), published, removed)) {
            case -1 -> remove();
            case 1 -> publish();
        }
    }

    private void retire(Portion p) {
        if (shots.remove(p)) p.hideIce();
    }

    public void dismiss() {
        for (Portion p : reserve) p.hideIce();
        reserve.clear();
        settle(false, false);
    }

    @Override public void remove() {
        int cleanup = BloodRules.surgebank_close(false, true, isRemoved(), false);
        if (cleanup == 0) return;
        try {
            super.remove();
        } finally {
            for (; cleanup != 0; cleanup >>>= 4) {
                switch (cleanup & 15) {
                    case BloodRules.SURGEBANK_OP_RESERVE -> {
                        for (Portion p : reserve) p.hideIce();
                        reserve.clear();
                    }
                    case BloodRules.SURGEBANK_OP_SHOTS -> {
                        for (Portion shot : List.copyOf(shots)) retire(shot);
                    }
                    case BloodRules.SURGEBANK_OP_LAYERS -> {
                        for (TempBlock cell : List.copyOf(cells.values())) WaterSourceVolume.releaseLayer(cell);
                        cells.clear();
                    }
                }
            }
        }
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst()) return;
        for (Portion shot : List.copyOf(shots)) if (shot.point.equals(collision.getLocationFirst())) retire(shot);
        settle(false, false);
    }

    @Override public ElementalPart elementAt(Location point) {
        if (shots != null) for (Portion p : shots) if (p.point.equals(point)) return p.material(this, point);
        return material(this, point);
    }
    public int remaining() { return reserve == null ? 0 : reserve.size(); }
    public boolean isFrozen() { return frozen; }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.WaterRing_consumesSustainedStamina.observe(remaining() > 0).accept(); }
    @Override public String getName() { return "WaterRing"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public List<Location> getLocations() { return shots == null ? List.of() : shots.stream().map(p -> p.point.clone()).toList(); }
    @Override public boolean isCollidable() {
        var policy = BloodGate.WaterRing_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> shots != null;
                case 2 -> shots.isEmpty();
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.WaterRing.getCollisionRadius; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WaterRing.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WaterRing.isHarmlessAbility; }
}
