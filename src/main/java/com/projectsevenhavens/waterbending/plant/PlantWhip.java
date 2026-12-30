package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** A held shoot hardens into a physical trail. Only a paid hit with the trap armed seeds a dome. */
public final class PlantWhip extends PlantAbility implements ContactFields.Receiver {
    private static final List<BlockFace> FACES = List.of(BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.EAST, BlockFace.WEST, BlockFace.DOWN);
    private static final ElementalPart TIP = ElementalPart.of(ElementalPart.Matter.PLANT, ElementalPart.State.LAUNCHED);
    private static final int UNITS = WaterSourceVolume.finiteUnits(2);
    private enum Phase { SELECTING, FLYING, SETTLED }
    private record Leaf(TempBlock layer, long until, boolean dome) {}
    private final Map<Block, Leaf> leaves = new LinkedHashMap<>();
    private final ArrayDeque<Location> shell = new ArrayDeque<>();
    private final Set<UUID> hits = new HashSet<>();
    private final PlantVisuals visuals = new PlantVisuals(this, 7);
    private final long[] clocks = {19, -1, 0}; // attack credit, cadence tick, trap expiry
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int duration, domeRadius, domeDuration, slot;
    private final int[] limits = new int[8];
    private double distance;
    private boolean armed, paying, dirty;
    private Phase phase = Phase.SELECTING;
    private Material foliage;
    private WaterSourceVolume.Selection root;
    private Location point, target, center;
    private long turnUntil;
    private Location turnOrigin;
    private double[] turnTrail;
    private int turnPoints;

    static PlantWhip held(Player player) {
        for (var cast : getAbilities(player, PlantWhip.class))
            {
                var liveBranch782 = BloodGate.PlantWhip_held_branch1.observe(cast.getPlayer() == player);
                if (liveBranch782.probe == 2) liveBranch782 = liveBranch782.observe(cast.isRemoved());
                if (liveBranch782.probe == 3) liveBranch782 = liveBranch782.observe(cast.phase != Phase.SETTLED);
                if (liveBranch782.accept()) return cast;
            }
        return null;
    }

    public PlantWhip(Player player) {
        super(player);
        PlantInputs.open(this, () -> {
            if (held(player) != null) return;
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_PlantWhip_Cooldown);
            double selectionRange = Wilds.number(this, "select-range", BloodTuning.Wilds_PlantWhip_SelectRange);
            range = Wilds.number(this, "range", BloodTuning.Wilds_PlantWhip_Range);
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_PlantWhip_Speed);
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_PlantWhip_Damage);
            radius = Wilds.number(this, "radius", BloodTuning.Wilds_PlantWhip_Radius);
            limits[0] = Wilds.ticks(this, "duration", BloodTuning.Wilds_PlantWhip_Duration);
            limits[1] = (int) Wilds.number(this, "dome-radius", BloodTuning.Wilds_PlantWhip_DomeRadius);
            limits[2] = Wilds.ticks(this, "dome-duration", BloodTuning.Wilds_PlantWhip_DomeDuration);
            reach = BloodRules.reeds_whip(selectionRange, limits);
            duration = limits[0];
            domeRadius = limits[1];
            domeDuration = limits[2];
            slot = bPlayer.getCurrentSlot() + 1;
            Block block = getPlantSourceBlock(player, reach, false);
            var gate3007 = BloodGate.PlantWhip_PlantWhip_gate1.observe(block == null);
            if (gate3007.probe == 2) gate3007 = gate3007.observe(DynamicSources.armed(player, getName()));
            if (gate3007.accept()) {
                Location toward = aim();
                block = DynamicSources.next(this, reach, limits[7], b -> isPlantSource(b.getType())
                        && PlantInputs.natural(this, b) && WaterSourceVolume.canDraw(this, b, UNITS)
                        && exit(b, toward) != null);
            }
            var gate3008 = BloodGate.PlantWhip_PlantWhip_gate2.observe(PlantInputs.natural(this, block));
            if (gate3008.probe == 2) gate3008 = gate3008.observe(WaterSourceVolume.canSelect(this, block, UNITS));
            if (gate3008.accept()) return;
            root = WaterSourceVolume.Selection.capture(block);
            foliage = leavesFor(block.getType());
            point = middle(block);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!ready()) { remove(); return; }
            SourceFocus.water(player, block, block.getType());
            ChatUtil.castStarted(this);
        });
    }

    // Publication and lookup share the same tip and face order. Keep the
    // center offset separate to preserve world-coordinate rounding.
    private static final int[] PROBES = new int[Phase.values().length];
    private static final double[] SURFACE = new double[19];
    private static final double FIELD_RADIUS = BloodRules.growvine_contacts(PROBES, SURFACE);

    private static Location middle(Block cell) {
        return cell.getLocation().add(SURFACE[18], SURFACE[18], SURFACE[18]);
    }

    private static Material leavesFor(Material source) {
        return switch (BloodRules.growvine_species(source.name().chars().toArray())) {
            case 0 -> Material.OAK_LEAVES;
            case 1 -> Material.AZALEA_LEAVES;
            case 2 -> Material.MANGROVE_LEAVES;
            case 3 -> Material.JUNGLE_LEAVES;
            case 4 -> Material.SPRUCE_LEAVES;
            case 5 -> Material.DARK_OAK_LEAVES;
            case 6 -> Material.PALE_OAK_LEAVES;
            case 7 -> Material.BIRCH_LEAVES;
            case 8 -> Material.ACACIA_LEAVES;
            case 9 -> Material.CHERRY_LEAVES;
            default -> throw new IllegalStateException("Unknown vine foliage");
        };
    }

    private boolean ready() {
        var decision1429 = BloodGate.PlantWhip_ready_decision1.observe(root != null);
        if (decision1429.probe == 2) decision1429 = decision1429.observe(bPlayer.canPlantbend());
        if (decision1429.probe == 3) decision1429 = decision1429.observe(CastChecks.bound(this, slot));
        if (decision1429.probe == 4) decision1429 = decision1429.observe(bPlayer.getCurrentSlot() + 1 == slot);
        if (decision1429.probe == 5) decision1429 = decision1429.observe(root.matches(root.source()));
        if (decision1429.probe == 6) decision1429 = decision1429.observe(DynamicSources.visible(GeneralMethods.getBendingEye(player), root.source(), BloodRules.reeds_aim(reach, true)));
        if (decision1429.probe == 7) decision1429 = decision1429.observe(PlantInputs.natural(this, root.source()));
        if (decision1429.probe == 8) decision1429 = decision1429.observe(WaterSourceVolume.canDraw(this, root.source(), UNITS));
        return decision1429.accept();
    }

    private Location aim() {
        return BlockSource.projectileAim(player, BloodRules.reeds_aim(reach, false), .5,
                subject -> subject != player && Wilds.hostile(this, subject), this::owns);
    }

    /** A matching plant is reusable. Begin outside its exposed face, never inside a log. */
    private Location exit(Block cell, Location toward) {
        var gate3009 = BloodGate.PlantWhip_exit_gate1.observe(toward == null);
        if (gate3009.probe == 2) gate3009 = gate3009.observe(toward.getWorld() != cell.getWorld());
        if (gate3009.probe == 3) gate3009 = gate3009.observe(isRemoved());
        if (gate3009.accept()) return null;
        Vector direction = toward.toVector().subtract(middle(cell).toVector());
        int[] after = new int[FACES.size()];
        int choices = BloodRules.ivy_exit(direction.getX(), direction.getY(), direction.getZ(), after);
        Location result = null;
        while (choices != 0) {
            int i = Integer.numberOfTrailingZeros(choices);
            choices &= choices - 1;
            BlockFace face = FACES.get(i);
            Location candidate = SourceExit.outside(cell, face, 0);
            var gate3010 = BloodGate.PlantWhip_exit_gate2.observe(CastChecks.permitted(this, candidate));
            if (gate3010.probe == 2) gate3010 = gate3010.observe(open(candidate.getBlock()));
            if (gate3010.probe == 3) gate3010 = gate3010.observe(AirShield.blocksAttack(this, candidate));
            if (gate3010.accept()) {
                choices = after[i];
                result = candidate;
            }
        }
        return result;
    }

    void punch() {
        var gate3011 = BloodGate.PlantWhip_punch_gate1.observe(paying);
        if (gate3011.probe == 2) gate3011 = gate3011.observe(phase == Phase.SETTLED);
        if (gate3011.probe == 3) gate3011 = gate3011.observe(player.isSneaking());
        if (gate3011.probe == 4) gate3011 = gate3011.observe(CastChecks.maintain(this, true));
        if (gate3011.probe == 5) gate3011 = gate3011.observe(CastChecks.bound(this, slot));
        if (gate3011.accept()) return;
        double[] input = new double[2];
        int gesture = BloodRules.reeds_gesture(phase.ordinal(), bPlayer.getCurrentSlot() + 1,
                slot, getRunningTicks(), armed, input);
        if (gesture == 0) return;
        if (gesture == 4) {
            Location toward = aim();
            var liveBranch783 = BloodGate.PlantWhip_punch_branch1.observe(toward == null);
            if (liveBranch783.probe == 2) liveBranch783 = liveBranch783.observe(CastChecks.permitted(this, toward));
            if (liveBranch783.accept()) return;
            Vector current = target.toVector().subtract(point.toVector());
            Vector next = toward.toVector().subtract(point.toVector());
            double[] trail = new double[18];
            trail[0] = next.getX();
            trail[1] = next.getY();
            trail[2] = next.getZ();
            int points = BloodRules.ivy_turn(current.getX(), current.getY(), current.getZ(), range, distance, trail);
            if (points <= 0) return;
            Location first = point.clone().add(trail[0], trail[1], trail[2]);
            var gate3012 = BloodGate.PlantWhip_punch_gate2.observe(route(point, first));
            if (gate3012.probe == 2) gate3012 = gate3012.observe(open(first.getBlock()));
            if (gate3012.accept()) return;
            target = toward.clone();
            armed = true;
            turnOrigin = point.clone();
            turnTrail = trail;
            turnPoints = points;
            turnUntil = getRunningTicks() + (long) input[0];
            showTurn();
            point.getWorld().playSound(point, Sound.BLOCK_VINE_PLACE, .85f, 1.45f);
            return;
        }
        paying = true;
        try {
            if (!ready()) { remove(); return; }
            Location toward = aim();
            Location start = exit(root.source(), toward);
            var gate3013 = BloodGate.PlantWhip_punch_gate3.observe(start == null);
            if (gate3013.probe == 2) gate3013 = gate3013.observe(start.distanceSquared(toward) < input[1]);
            if (gate3013.accept()) return;
            boolean paid = WaterSourceVolume.draw(this, root.source(), UNITS, () -> ready() && player.isSneaking()
                    && open(start.getBlock()) && CastChecks.pay(this));
            int action = BloodRules.reeds_launch(0, paid, paid && CastChecks.active(this), phase.ordinal(), isRemoved());
            while (action != 0) {
                switch (action) {
                    case -1 -> { remove(); return; }
                    case 1 -> {
                        phase = Phase.values()[action];
                        point = start;
                        target = toward;
                        dirty = true;
                        bPlayer.addCooldown(this);
                    }
                    case 2 -> showTip();
                    case 3 -> { point.getWorld().playSound(point, Sound.BLOCK_VINE_PLACE, .8f, .8f); return; }
                    default -> throw new IllegalStateException("Unknown launch step");
                }
                action = BloodRules.reeds_launch(action, paid, true, phase.ordinal(), isRemoved());
            }
        } finally { paying = false; }
    }

    void release() {
        int next = BloodRules.reeds_release(phase.ordinal(), false, leaves.size(), shell.size());
        if (next == 0) return;
        phase = Phase.values()[next];
        dirty = true;
        visuals.close();
        if (BloodRules.reeds_release(phase.ordinal(), true, leaves.size(), shell.size()) < 0) remove();
    }

    @Override public void progress() {
        var gate3014 = BloodGate.PlantWhip_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate3014.probe == 2) gate3014 = gate3014.observe(bPlayer.canPlantbend());
        if (gate3014.probe == 3) gate3014 = gate3014.observe(CastChecks.bound(this, slot));
        if (gate3014.accept()) {
            remove();
            return;
        }
        boolean sneak = player.isSneaking();
        int slotNow = bPlayer.getCurrentSlot() + 1;
        int stage = 0;
        while (true) {
            stage = BloodRules.finalpetals_whip(stage, phase.ordinal(), isRemoved(), sneak, slotNow, slot, getRunningTicks(),
                    armed, turnUntil, leaves.size(), shell.size(), dirty, clocks[2]);
            switch (stage) {
                case 0 -> { return; }
                case 1 -> { remove(); return; }
                case 2 -> release();
                case 3, 4 -> {
                    if (!ready()) remove();
                    else if (stage == 4) SourceFocus.water(player, root.source(), root.data().getMaterial());
                    return;
                }
                case 5 -> retire();
                case 6 -> travel();
                case 7 -> { showTurn(); travel(); }
                case 8 -> growDome();
                case 10 -> { shell.clear(); stage = 8; }
                case 9 -> { publish(); return; }
                default -> throw new IllegalStateException("Unknown PlantWhip frame action");
            }
        }
    }

    private boolean owns(TempBlock layer) {
        Leaf leaf = leaves.get(layer.getBlock());
        var decision1430 = BloodGate.PlantWhip_owns_decision1.observe(leaf != null);
        if (decision1430.probe == 2) decision1430 = decision1430.observe(leaf.layer == layer);
        if (decision1430.probe == 3) decision1430 = decision1430.observe(layer.isExposed());
        return decision1430.accept();
    }

    private boolean open(Block cell) {
        Leaf leaf = leaves.get(cell);
        if (leaf != null) return leaf.layer.isExposed();
        if (!PlantInputs.natural(this, cell)) return false;
        Material type = cell.getType();
        var decision1431 = BloodGate.PlantWhip_open_decision1.observe(type.isAir());
        if (decision1431.probe == 2) decision1431 = decision1431.observe(type == Material.WATER);
        if (decision1431.probe == 3) decision1431 = decision1431.observe(BlockSource.groundCover(type));
        if (decision1431.probe == 4) decision1431 = decision1431.observe(cell.isPassable());
        return decision1431.accept();
    }

    private boolean route(Location from, Location to) {
        var gate3015 = BloodGate.PlantWhip_route_gate1.observe(CastChecks.permitted(this, to));
        if (gate3015.probe == 2) gate3015 = gate3015.observe(AirMovementRoute.permitted(this, from, to.toVector().subtract(from.toVector())));
        if (gate3015.probe == 3) gate3015 = gate3015.observe(AirShield.blocksAttack(this, from, to));
        if (gate3015.accept()) return false;
        double[] line = {to.getX()-from.getX(), to.getY()-from.getY(), to.getZ()-from.getZ(), 0};
        int probes = BloodRules.reeds_route(line);
        var decision1432 = BloodGate.PlantWhip_route_decision1.observe(probes == 0);
        if (decision1432.probe == 2) decision1432 = decision1432.observe(BlockSource.clearAim(from, new Vector(line[0], line[1], line[2]), line[3], this::owns));
        if (decision1432.probe == 3) decision1432 = decision1432.observe(probes == 2);
        if (decision1432.probe == 4) decision1432 = decision1432.observe(GeneralMethods.crossesClosedCorner(from, to));
        if (decision1432.probe == 5) decision1432 = decision1432.observe(isRemoved());
        return decision1432.accept();
    }

    private void showTurn() {
        Location previous = turnOrigin;
        for (int i = 3; i < turnPoints * 3; i += 3) {
            Location next = turnOrigin.clone().add(turnTrail[i], turnTrail[i+1], turnTrail[i+2]);
            var gate3016 = BloodGate.PlantWhip_showTurn_gate1.observe(route(previous, next));
            if (gate3016.probe == 2) gate3016 = gate3016.observe(open(next.getBlock()));
            if (gate3016.accept()) break;
            next.getWorld().spawnParticle(Particle.BLOCK, next, 1, .045, .045, .045, .005, foliage.createBlockData());
            previous = next;
        }
    }

    private void travel() {
        var gate3017 = BloodGate.PlantWhip_travel_gate1.observe(CastChecks.permitted(this, point));
        if (gate3017.probe == 2) gate3017 = gate3017.observe(open(point.getBlock()));
        if (gate3017.accept()) { release(); return; }
        Vector direction = target.toVector().subtract(point.toVector());
        double[] plan = new double[5];
        int samples = BloodRules.ivy_flight(direction.getX(), direction.getY(), direction.getZ(), range, speed, distance, plan);
        if (samples == 0) { release(); return; }
        Vector delta = new Vector(plan[2], plan[3], plan[4]);
        double[] accepted = new double[3];
        for (int i = 0; i < samples && phase == Phase.FLYING && !isRemoved(); i++) {
            Location at = point.clone().add(delta);
            if (!CastChecks.permitted(this, at)) { release(); return; }
            boolean clear = open(at.getBlock());
            if (!clear) {
                int path = BloodRules.ivy_cross(at.getBlock().getType().isSolid(), point.getBlockY(), at.getBlockY(), accepted);
                if (path < 0) { release(); return; }
                Location corner = point.clone().add(accepted[0], accepted[1], accepted[2]);
                at.add(accepted[0], accepted[1], accepted[2]);
                var gate3018 = BloodGate.PlantWhip_travel_gate2.observe(CastChecks.permitted(this, at));
                if (gate3018.probe == 2) gate3018 = gate3018.observe(open(at.getBlock()));
                if (gate3018.probe == 3) gate3018 = gate3018.observe(route(point, corner));
                if (gate3018.probe == 4) gate3018 = gate3018.observe(route(corner, at));
                if (gate3018.accept()) { release(); return; }
            } else if (!route(point, at)) { release(); return; }
            var gate3019 = BloodGate.PlantWhip_travel_gate3.observe(reactAt(at, TIP, delta));
            if (gate3019.probe == 2) gate3019 = gate3019.observe(CastChecks.active(this));
            if (gate3019.accept()) { release(); return; }
            Block prior = point.getBlock();
            point = at;
            int contact = BloodRules.ivy_contact(i, !prior.equals(at.getBlock()), distance, plan[1], plan[0], 0, accepted);
            distance = accepted[0];
            if (contact == 2) {
                dirty = true;
                if (!grow(prior, false)) { release(); return; }
            }
            if (contact != 0) contact(at.getBlock());
        }
        var gate3020 = BloodGate.PlantWhip_travel_gate4.observe(phase != Phase.FLYING);
        if (gate3020.probe == 2) gate3020 = gate3020.observe(isRemoved());
        if (gate3020.accept()) return;
        showTip();
        if (BloodRules.ivy_contact(-1, false, distance, 0, plan[0], point.distanceSquared(target), accepted) == 3) {
            grow(point.getBlock(), false);
            release();
        }
    }

    private void contact(Block cell) {
        for (var entity : ProjectileContact.inBlock(this, cell, radius)) {
            if (!(entity instanceof LivingEntity victim)) continue;
            var liveBranch784 = BloodGate.PlantWhip_contact_branch1.observe(hits.contains(entity.getUniqueId()));
            if (liveBranch784.probe == 2) liveBranch784 = liveBranch784.observe(Wilds.hostile(this, victim));
            if (liveBranch784.accept()) continue;
            boolean confirmed = DamageHandler.damageEntityConfirmed(victim, Math.max(0, damage), this);
            boolean flying = phase == Phase.FLYING;
            int strike = BloodRules.reeds_strike(confirmed, flying, confirmed ? flying && CastChecks.active(this) : !isRemoved());
            if (strike < 0) return;
            if (strike == 0) continue;
            hits.add(victim.getUniqueId());
            Location impact = middle(cell);
            impact.getWorld().spawnParticle(Particle.BLOCK, impact, 9, .27, .27, .27, .02, foliage.createBlockData());
            impact.getWorld().playSound(impact, Sound.BLOCK_VINE_HIT, .85f, armed ? .75f : 1.15f);
            boolean trap = armed;
            var decision1433 = BloodGate.PlantWhip_contact_decision1.observe(trap);
            if (decision1433.probe == 2) decision1433 = decision1433.observe(victim.hasMetadata("BendingMovementImmunity"));
            boolean immune = decision1433.accept();
            var decision1434 = BloodGate.PlantWhip_contact_decision2.observe(trap);
            if (decision1434.probe == 2) decision1434 = decision1434.observe(immune);
            if (decision1434.probe == 3) decision1434 = decision1434.observe(Wilds.hostile(this, victim));
            if (decision1434.probe == 4) decision1434 = decision1434.observe(ProjectileContact.touches(impact, impact, getCollisionRadius(), victim.getBoundingBox()));
            boolean touches = decision1434.accept();
            int hit = BloodRules.ivy_hit(trap, immune, touches, hits.size());
            if (hit == 2) planDome(victim.getLocation());
            if (hit != 0) { release(); return; }
        }
    }

    private void showTip() {
        Location tip = middle(point.getBlock());
        var liveBranch785 = BloodGate.PlantWhip_showTip_branch1.observe(visuals.bud(tip, armed ? Material.FLOWERING_AZALEA_LEAVES : foliage, 1));
        if (liveBranch785.probe == 2) liveBranch785 = liveBranch785.observe(isRemoved());
        if (liveBranch785.accept())
            tip.getWorld().spawnParticle(Particle.BLOCK, tip, 6, .32, .32, .32, .01, foliage.createBlockData());
        double[] geometry = new double[49];
        int blades = BloodRules.reeds_tip(target.getX()-point.getX(), target.getY()-point.getY(),
                target.getZ()-point.getZ(), getRunningTicks(), Math.PI, geometry);
        if (blades > 0) {
            Vector axis = new Vector(geometry[0], geometry[1], geometry[2]);
            Vector side = new Vector(geometry[3], geometry[4], geometry[5]);
            for (int i = 0; i < blades; i++) {
                Vector edge = side.clone().rotateAroundAxis(axis, geometry[6+i]);
                geometry[9+3*i] = edge.getX();
                geometry[10+3*i] = edge.getY();
                geometry[11+3*i] = edge.getZ();
            }
            int leaves = BloodRules.reeds_leaves(tip.getX(), tip.getY(), tip.getZ(), geometry);
            for (int i = 0; i < leaves; i++) {
                int k = 18 + 9*i;
                Location base = new Location(tip.getWorld(), geometry[k], geometry[k+1], geometry[k+2]);
                Location end = new Location(tip.getWorld(), geometry[k+3], geometry[k+4], geometry[k+5]);
                visuals.stem(base, end, (float) geometry[45]);
                visuals.leaf(end, new Vector(geometry[k+6], geometry[k+7], geometry[k+8]), geometry[46], geometry[47], geometry[48],
                        armed ? Material.FLOWERING_AZALEA_LEAVES : foliage);
            }
        }
        visuals.endFrame();
    }

    private void planDome(Location feet) {
        center = middle(feet.getBlock());
        int[] cells = new int[limits[3]];
        int used = BloodRules.ivy_trap(domeRadius, getRunningTicks(), domeDuration, cells, clocks);
        if (used < 0) throw new IllegalStateException("Invalid PlantWhip shell");
        for (int i = 0; i < used; i += 3)
            shell.add(center.clone().add(cells[i], cells[i+1], cells[i+2]));
    }

    private void growDome() {
        long now = getRunningTicks();
        boolean allowed = CastChecks.permitted(this, center);
        int budget = BloodRules.ivy_dome(now, shell.size(), allowed, clocks);
        if (budget < 0) { shell.clear(); return; }
        while (budget-- > 0 && !shell.isEmpty() && !isRemoved()) {
            Location at = shell.removeFirst();
            if (route(center, at)) grow(at.getBlock(), true);
        }
    }

    private boolean grow(Block cell, boolean dome) {
        var gate3021 = BloodGate.PlantWhip_grow_gate1.observe(leaves.size() >= limits[4]);
        if (gate3021.probe == 2) gate3021 = gate3021.observe(CastChecks.permitted(this, middle(cell)));
        if (gate3021.probe == 3) gate3021 = gate3021.observe(open(cell));
        if (gate3021.accept()) return false;
        Leaf existing = leaves.get(cell);
        long[] lease = new long[1];
        int placement = BloodRules.ivy_leaf(dome, existing != null,
                existing == null && cell.getBlockData() instanceof Bisected,
                false, getRunningTicks(), clocks[2], duration, leaves.size(), lease);
        if (placement == 0) return true;
        if (placement == 1) {
            leaves.put(cell, new Leaf(existing.layer, clocks[2], true));
            return true;
        }
        Material tree = foliage == Material.AZALEA_LEAVES && ThreadLocalRandom.current().nextInt(limits[6]) == 0
                ? Material.FLOWERING_AZALEA_LEAVES : foliage;
        Leaves data = (Leaves) tree.createBlockData();
        data.setPersistent(true);
        if (TempBlock.occupied(cell, data)) return true;
        TempBlock layer = new TempBlock(cell, data, this).setCanSuffocate(false).surface(ElementalPart.VINE, null);
        var gate3022 = BloodGate.PlantWhip_grow_gate2.observe(layer.isExposed());
        if (gate3022.probe == 2) gate3022 = gate3022.observe(isRemoved());
        if (gate3022.accept()) { WaterSourceVolume.releaseLayer(layer); return false; }
        int cue = BloodRules.ivy_leaf(dome, false, false, true, getRunningTicks(), clocks[2], duration, leaves.size(), lease);
        leaves.put(cell, new Leaf(layer, lease[0], dome));
        dirty = true;
        Location at = middle(cell);
        at.getWorld().spawnParticle(Particle.BLOCK, at, 3, .24, .24, .24, .01, data);
        if (cue == 3)
            at.getWorld().playSound(at, Sound.BLOCK_GRASS_PLACE, .38f, 1.05f);
        return true;
    }

    private void retire() {
        if (leaves.isEmpty()) return;
        var entries = List.copyOf(leaves.entrySet());
        int[] flags = new int[entries.size()];
        long[] due = new long[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            Leaf leaf = entries.get(i).getValue();
            flags[i] = leaf.dome ? 1 : 0;
            due[i] = leaf.until;
        }
        if (!BloodRules.ivy_retire(getRunningTicks(), due, flags)) throw new IllegalStateException("Incomplete leaf schedule");
        boolean broken = false;
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            Leaf leaf = entry.getValue();
            var gate3023 = BloodGate.PlantWhip_retire_gate1.observe(flags[i] != 0);
            if (gate3023.probe == 2) gate3023 = gate3023.observe(leaf.layer.isExposed());
            if (gate3023.probe == 3) gate3023 = gate3023.observe(CastChecks.permitted(this, entry.getKey().getLocation()));
            if (gate3023.accept()) continue;
            if (flags[i] == 2) broken = true;
            if (leaves.remove(entry.getKey(), leaf)) WaterSourceVolume.releaseLayer(leaf.layer);
            dirty = true;
        }
        // The standard TempBlock break listener suppresses vanilla drops and retires the hit leaf.
        if (broken) remove();
    }

    private void publish() {
        dirty = false;
        ContactFields.forget(this);
        var points = new ArrayList<Location>();
        int probes = PROBES[phase.ordinal()];
        if ((probes & 1) != 0) points.add(middle(point.getBlock()));
        for (var entry : leaves.entrySet()) {
            if (!entry.getValue().layer.isExposed()) continue;
            // Keep each exposed face outside the solid leaf and suppress internal seams.
            for (int faces = probes >>> 1; faces != 0; faces &= faces - 1) {
                int i = 3 * Integer.numberOfTrailingZeros(faces);
                Location at = middle(entry.getKey()).add(SURFACE[i], SURFACE[i+1], SURFACE[i+2]);
                if (BlockSource.loaded(at) && !leaves.containsKey(at.getBlock())) points.add(at);
            }
            if (points.size() >= limits[5]) {
                ContactFields.attach(this, this, points, FIELD_RADIUS);
                points.clear();
            }
        }
        ContactFields.attach(this, this, points, FIELD_RADIUS);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var policy = BloodGate.PlantWhip_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> reaction == Reaction.HEAT_BURNS_PLANTS;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public ElementalPart material(CoreAbility cast, Location at) {
        if (!BlockSource.loaded(at)) return ElementalPart.NONE;
        int probes = PROBES[phase.ordinal()];
        var gate3024 = BloodGate.PlantWhip_material_gate1.observe((probes & 1) != 0);
        if (gate3024.probe == 2) gate3024 = gate3024.observe(at.getBlock().equals(point.getBlock()));
        if (gate3024.accept()) return TIP;
        for (int faces = probes >>> 1; faces != 0; faces &= faces - 1) {
            BlockFace face = FACES.get(Integer.numberOfTrailingZeros(faces));
            Leaf leaf = leaves.get(at.getBlock().getRelative(face));
            var liveBranch786 = BloodGate.PlantWhip_material_branch1.observe(leaf != null);
            if (liveBranch786.probe == 2) liveBranch786 = liveBranch786.observe(leaf.layer.isExposed());
            if (liveBranch786.accept()) return ElementalPart.VINE;
        }
        return ElementalPart.NONE;
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 8, .2, .2, .2, .025);
        where.getWorld().playSound(where, Sound.BLOCK_FIRE_EXTINGUISH, .5f, 1.45f);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        phase = Phase.SETTLED;
        try { super.remove(); } finally {
            visuals.close();
            shell.clear();
            for (Leaf leaf : leaves.values()) WaterSourceVolume.releaseLayer(leaf.layer);
            leaves.clear();
        }
    }

    @Override public ElementalPart elementAt(Location at) {
        return phase == Phase.FLYING ? TIP : phase == Phase.SETTLED ? ElementalPart.VINE : ElementalPart.NONE;
    }
    @Override public boolean isCollidable() {
        var policy = BloodGate.PlantWhip_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> phase == Phase.FLYING;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return ProjectileContact.radius(radius, .5); }
    @Override public boolean consumesSustainedStamina() { return BloodGate.PlantWhip_consumesSustainedStamina.observe(phase == Phase.FLYING).accept(); }
    @Override public Block getSourceBlock() { return root == null ? null : root.source(); }
    @Override public Location getLocation() { return point == null ? null : middle(point.getBlock()); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getName() { return "PlantWhip"; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.PlantWhip.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.PlantWhip.isHarmlessAbility; }
}
