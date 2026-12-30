package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** An arch rooted in the individual exposed surfaces along its width. Gaps stay open. */
public final class IceWall extends IceAbility {
    private static final int UNITS = WaterSourceVolume.finiteUnits(10);
    private final Map<Block, TempBlock> pieces = new LinkedHashMap<>();
    private final List<List<Selection>> columns = new ArrayList<>();
    private final long[] cadence = {19, -1, -1};
    private int[] surfaceSteps;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double reach;
    private int duration, row, top;
    private Location origin;
    private Vector normal;
    private FrostShards shards;
    private boolean shattering;
    private long warnedAt = -1;

    public static void sneak(Player player) {
        IceWall wall = getAbility(player, IceWall.class);
        if (wall == null) new IceWall(player);
        else {
            var liveBranch736 = BloodGate.IceWall_sneak_branch1.observe(wall.ready());
            if (liveBranch736.probe == 2) liveBranch736 = liveBranch736.observe(CastChecks.maintain(wall, true));
            if (liveBranch736.probe == 3) liveBranch736 = liveBranch736.observe(wall.bPlayer.canIcebend());
            if (liveBranch736.accept()) {
            Block target = BlockSource.aimed(player, wall.reach);
            if (wall.owns(target)) wall.shatter(wall);
        }
        }
    }

    public IceWall(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canIcebend()) return;
            reach = BloodRules.coldfront_reach(Wilds.number(this, "select-range", BloodTuning.Wilds_IceWall_SelectRange));
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_IceWall_Damage);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_IceWall_Cooldown);
            duration = BloodRules.coldfront_duration(Wilds.ticks(this, "duration", BloodTuning.Wilds_IceWall_Duration));
            Block target = BlockSource.aimed(player, reach);
            TempBlock layer = target == null ? null : TempBlock.get(target);
            if (layer != null && layer.getAbility().orElse(null) instanceof IceWall other) {
                // A different bender pays for the shatter and owns the resulting projectiles.
                openWall(player, other, target, target, null);
                return;
            }
            // Only a paid earlier draw can supply an empty-air follow-up. Never relocate an explicit aim.
            Block source = target != null ? target : WaterSourceVolume.followUp(this, null, reach, UNITS, this::base);
            var gate2875 = BloodGate.IceWall_IceWall_gate1.observe(source == null);
            if (gate2875.probe == 2) gate2875 = gate2875.observe(base(source));
            if (gate2875.accept()) { WaterSourceVolume.shortDraw(this, source); return; }
            openWall(player, null, target, source, Selection.capture(source));
        });
    }

    private void openWall(Player player, IceWall other, Block target, Block source, Selection selected) {
        origin = source.getLocation().add(.5, .5, .5);
        int[] actions = new int[11];
        int count = BloodRules.coldfront_open(other != null, target != null, actions);
        boolean began = false;
        for (int i = 0; i < count; i++) {
            boolean ok = switch (actions[i]) {
                case BloodRules.COLDFRONT_OP_SELECT -> WaterSourceVolume.canSelect(this, source, UNITS);
                case BloodRules.COLDFRONT_OP_PERMIT -> canShatter(other, target);
                case BloodRules.COLDFRONT_OP_BEGIN -> {
                    start(false);
                    began = CastChecks.active(this);
                    yield began;
                }
                case BloodRules.COLDFRONT_OP_NORMAL -> { normal = CastChecks.horizontal(player); yield true; }
                case BloodRules.COLDFRONT_OP_MATCH -> selected.matches(source);
                case BloodRules.COLDFRONT_OP_BASE -> base(source);
                case BloodRules.COLDFRONT_OP_AIM -> source.equals(BlockSource.aimed(player, reach));
                case BloodRules.COLDFRONT_OP_FOLLOW -> source.equals(WaterSourceVolume.followUp(this, null, reach, UNITS, this::base));
                case BloodRules.COLDFRONT_OP_SHAPE -> plan(source);
                case BloodRules.COLDFRONT_OP_DRAW -> WaterSourceVolume.draw(this, source, UNITS, () -> CastChecks.pay(this));
                case BloodRules.COLDFRONT_OP_PAY -> CastChecks.pay(this);
                case BloodRules.COLDFRONT_OP_COOL -> { bPlayer.addCooldown(this); yield true; }
                case BloodRules.COLDFRONT_OP_GROW -> {
                    var effectGate539 = BloodGate.IceWall_openWall_effect1.observe(isRemoved());
                    if (effectGate539.probe == 2) effectGate539 = effectGate539.observe(PlantRegrowth.drying(this));
                    if (effectGate539.probe == 3) effectGate539 = effectGate539.observe(wallPhase(true, false, getRunningTicks()) == 2);
                    if (effectGate539.accept()) grow();
                    yield true;
                }
                case BloodRules.COLDFRONT_OP_BREAK -> {
                    var liveBranch737 = BloodGate.IceWall_openWall_branch1.observe(isRemoved());
                    if (liveBranch737.probe == 2) liveBranch737 = liveBranch737.observe(canShatter(other, target));
                    if (liveBranch737.accept()) yield false;
                    shatter(other);
                    yield true;
                }
                default -> throw new IllegalStateException("Unknown IceWall action");
            };
            if (!ok) {
                if (began) remove();
                return;
            }
        }
    }

    private boolean ready() {
        return BloodRules.coldfront_ready(isRemoved(), shattering, top, row, pieces.isEmpty());
    }

    private boolean owns(Block cell) {
        var liveBranch738 = BloodGate.IceWall_owns_branch1.observe(cell == null);
        if (liveBranch738.probe == 2) liveBranch738 = liveBranch738.observe(CastChecks.permitted(this, cell.getLocation()));
        if (liveBranch738.accept()) return false;
        TempBlock layer = pieces.get(cell);
        var decision1365 = BloodGate.IceWall_owns_decision1.observe(layer != null);
        if (decision1365.probe == 2) decision1365 = decision1365.observe(layer.isExposed());
        if (decision1365.probe == 3) decision1365 = decision1365.observe(layer.getAbility().orElse(null) == this);
        return decision1365.accept();
    }

    private boolean canShatter(IceWall other, Block target) {
        var policy = BloodGate.IceWall_canShatter;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> other.ready();
                case 2 -> other.owns(target);
                case 3 -> CastChecks.permitted(this, target.getLocation());
                case 4 -> Wilds.hostile(this, other.player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean available(Block block) {
        var policy = BloodGate.IceWall_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, block.getLocation());
                case 2 -> TempBlock.isTempBlock(block);
                case 3 -> TempBlock.hasRecoveryRecord(block);
                case 4 -> TempBlock.ownsForEdit(block);
                case 5 -> TempBlock.occupied(block, Material.ICE.createBlockData());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean sourceType(Material type) {
        var policy = BloodGate.IceWall_sourceType;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> WaterSourceVolume.isIceMaterial(type);
                case 2 -> isSnow(type);
                case 3 -> type == Material.WATER;
                case 4 -> type == Material.BUBBLE_COLUMN;
                case 5 -> Reaction.COLD_FREEZES_WATER.enabled();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean base(Block block) {
        var policy = BloodGate.IceWall_base;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> available(block);
                case 2 -> sourceType(block.getType());
                case 3 -> isSource(player, block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Only walk down through air or up a continuous source column, never through an intervening roof. */
    private Block surface(Block center, int dx, int dz, int depth) {
        Location point = center.getLocation().add(dx, 0, dz);
        if (!BlockSource.loaded(point)) return null;
        Block block = point.getBlock();
        if (depth <= 0) return null;
        var liveBranch739 = BloodGate.IceWall_surface_branch1.observe(surfaceSteps == null);
        if (liveBranch739.probe == 2) liveBranch739 = liveBranch739.observe(surfaceSteps.length != 1 + 2 * depth);
        if (liveBranch739.accept()) {
            surfaceSteps = new int[1 + 2 * depth];
            BloodRules.icefloor_surface(depth, surfaceSteps);
        }
        int[] steps = surfaceSteps;
        for (int i = 1; i < steps.length; i++) {
            var effectGate540 = BloodGate.IceWall_surface_effect1.observe(steps[i] < 0);
            if (effectGate540.probe == 2) effectGate540 = effectGate540.observe(block.getType().isAir());
            if (effectGate540.accept()) i = steps[0];
            var gate2876 = BloodGate.IceWall_surface_gate1.observe(steps[i] > 0);
            if (gate2876.probe == 2) gate2876 = gate2876.observe(sourceType(block.getType()));
            if (gate2876.accept()) return null;
            if (!BlockSource.loaded(point.add(0, steps[i], 0))) return null;
            Block next = point.getBlock();
            var gate2877 = BloodGate.IceWall_surface_gate2.observe(steps[i] > 0);
            if (gate2877.probe == 2) gate2877 = gate2877.observe(next.getType().isAir());
            if (gate2877.accept()) return base(block) ? block : null;
            block = next;
        }
        return null;
    }

    private boolean plan(Block source) {
        double[] angles = new double[24];
        int[] shape = new int[2];
        int width = BloodRules.coldfront_arch(Wilds.ticks(this, "width", BloodTuning.Wilds_IceWall_Width), Math.PI, angles, shape);
        int minimum = Wilds.ticks(this, "minimum-height", BloodTuning.Wilds_IceWall_MinimumHeight);
        int height = Wilds.ticks(this, "height", BloodTuning.Wilds_IceWall_Height);
        double[] profile = new double[width];
        for (int i = 0; i < width; i++) profile[i] = Math.cos(angles[i]);
        int[] layout = new int[width * 3];
        double visibility = BloodRules.skating_arch(normal.getX(), normal.getZ(), minimum, height, reach, profile, layout);
        if (visibility < 0) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        boolean anchored = false;
        for (int i = 0; i < width; i++) {
            int cellOffset = i * 3;
            Block base = surface(source, layout[cellOffset], layout[cellOffset + 1], shape[1]);
            boolean center = i == shape[0];
            var gate2878 = BloodGate.IceWall_plan_gate1.observe(base == null);
            if (gate2878.probe == 2) gate2878 = gate2878.observe(center);
            if (gate2878.probe == 3) gate2878 = gate2878.observe(DynamicSources.visible(eye, base, visibility));
            if (gate2878.accept()) continue;
            int rise = layout[cellOffset + 2];
            List<Selection> column = new ArrayList<>();
            column.add(Selection.capture(base));
            for (int dy = 1; dy <= rise; dy++) {
                Location cell = base.getLocation().add(0, dy, 0);
                var gate2879 = BloodGate.IceWall_plan_gate2.observe(BlockSource.loaded(cell));
                if (gate2879.probe == 2) gate2879 = gate2879.observe(available(cell.getBlock()));
                if (gate2879.probe == 3) gate2879 = gate2879.observe(cell.getBlock().getType().isAir());
                if (gate2879.accept()) break;
                column.add(Selection.capture(cell.getBlock()));
            }
            int accepted = BloodRules.coldfront_column(column.size(), top, center);
            if (accepted == 0) continue;
            if (accepted < 0) anchored = true;
            columns.add(column);
            top = Math.abs(accepted);
        }
        var decision1366 = BloodGate.IceWall_plan_decision1.observe(anchored);
        if (decision1366.probe == 2) decision1366 = decision1366.observe(isRemoved());
        return decision1366.accept();
    }

    private void grow() {
        Location sound = null;
        int[] gates = new int[3];
        int plannedRow = row;
        int count = BloodRules.coldfront_rise(plannedRow, gates);
        growth:
        for (var column : List.copyOf(columns)) {
            if (isRemoved()) return;
            if (row >= column.size()) continue;
            Selection selected = column.get(row);
            Block block = selected.source();
            if (row != plannedRow) count = BloodRules.coldfront_rise(plannedRow = row, gates);
            boolean spent = gates[0] == BloodRules.COLDFRONT_OP_SPENT
                    && WaterSourceVolume.isIceMaterial(selected.data().getMaterial())
                    && CastChecks.permitted(this, block.getLocation()) && WaterSourceVolume.spentIce(this, block)
                    && !TempBlock.occupied(block, Material.ICE.createBlockData());
            for (int i = 0; i < count; i++) {
                if (row != plannedRow) count = BloodRules.coldfront_rise(plannedRow = row, gates);
                if (gates[i] == BloodRules.COLDFRONT_OP_SPENT) continue;
                var liveBranch740 = BloodGate.IceWall_grow_branch1.observe(spent);
                if (liveBranch740.probe == 2) liveBranch740 = liveBranch740.observe(gates[i] == BloodRules.COLDFRONT_OP_CLEAR);
                if (liveBranch740.accept()) break;
                boolean ok = switch (gates[i]) {
                    case BloodRules.COLDFRONT_OP_SUPPORT -> owns(column.get(row - 1).source());
                    case BloodRules.COLDFRONT_OP_CLEAR -> available(block);
                    case BloodRules.COLDFRONT_OP_EXTRACTED -> selected.matches(block) || row == plannedRow && PlantRegrowth.extracted(this, block);
                    case BloodRules.COLDFRONT_OP_UNCHANGED -> selected.matches(block);
                    default -> throw new IllegalStateException("Unknown IceWall growth check");
                };
                if (!ok) {
                    columns.remove(column);
                    continue growth;
                }
            }
            TempBlock piece = new TempBlock(block, Material.ICE.createBlockData(), this)
                    .setBendableSource(false).setCanSuffocate(false).surface(ElementalPart.ICE, null);
            var gate2880 = BloodGate.IceWall_grow_gate1.observe(piece.isExposed());
            if (gate2880.probe == 2) gate2880 = gate2880.observe(isRemoved());
            if (gate2880.accept()) {
                WaterSourceVolume.releaseLayer(piece);
                columns.remove(column);
                continue;
            }
            pieces.put(block, piece);
            sound = block.getLocation().add(.5, .5, .5);
            sound.getWorld().spawnParticle(Particle.SNOWFLAKE, sound, 2, .26, .32, .26, .02);
        }
        row++;
        if (sound != null) sound.getWorld().playSound(sound, Sound.BLOCK_GLASS_PLACE, .55f, 1.15f);
        if (row >= top) columns.clear();
    }

    private int wallPhase(boolean opening, boolean advanced, long age) {
        return BloodRules.skating_wall(opening, advanced, row, top, pieces.isEmpty(), !isRemoved() && !shattering,
                age, duration, warnedAt, cadence);
    }

    @Override public void progress() {
        var gate2881 = BloodGate.IceWall_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate2881.probe == 2) gate2881 = gate2881.observe(bPlayer.canIcebend());
        if (gate2881.accept()) { remove(); return; }
        if (shards != null) {
            shards.progress();
            if (!shards.flying()) remove();
            return;
        }
        for (var piece : List.copyOf(pieces.values())) {
            var gate2882 = BloodGate.IceWall_progress_gate2.observe(piece.isExposed());
            if (gate2882.probe == 2) gate2882 = gate2882.observe(CastChecks.permitted(this, piece.getLocation()));
            if (gate2882.accept()) {
                pieces.remove(piece.getBlock());
                WaterSourceVolume.releaseLayer(piece);
            }
        }
        long age = getRunningTicks();
        boolean advanced = false;
        while (true) {
            int action = BloodRules.icefloor_wall(advanced, row, top, pieces.isEmpty(), !isRemoved() && !shattering,
                    age, duration, warnedAt, cadence);
            switch (action) {
                case BloodRules.ICEFLOOR_OP_RETIRE -> remove();
                case BloodRules.ICEFLOOR_OP_SHATTER -> shatter(this);
                case BloodRules.ICEFLOOR_OP_GROW -> { grow(); advanced = true; continue; }
                case BloodRules.ICEFLOOR_OP_CREAK -> { warnedAt = cadence[2]; warnBurst(true); }
                case BloodRules.ICEFLOOR_OP_ECHO -> warnBurst(false);
            }
            return;
        }
    }

    /** Sample the surviving arch again for each pulse. Keep flakes just outside the ice on both sides. */
    private void warnBurst(boolean first) {
        List<Block> cells = List.copyOf(pieces.keySet());
        int[] indices = new int[7];
        double[] offsets = new double[6];
        int samples = BloodRules.skating_warning(cells.size(), normal.getX(), normal.getZ(), first, indices, offsets);
        var decision1367 = BloodGate.IceWall_warnBurst_decision1.observe(first);
        if (decision1367.probe == 2) decision1367 = decision1367.observe(getConfig().getBoolean("Properties.Water.PlaySound"));
        boolean creak = decision1367.accept();
        for (int i = 0; i < samples && ready(); i++) {
            Block cell = cells.get(indices[i]);
            if (!owns(cell)) continue;
            Location center = cell.getLocation().add(.5, .5, .5);
            for (int side = 0; side < 4; side += 2) {
                Location face = center.clone().add(offsets[side], 0, offsets[side + 1]);
                var gate2883 = BloodGate.IceWall_warnBurst_gate1.observe(CastChecks.permitted(this, face));
                if (gate2883.probe == 2) gate2883 = gate2883.observe(face.getBlock().isPassable());
                if (gate2883.accept()) continue;
                face.getWorld().spawnParticle(Particle.SNOWFLAKE, face, indices[6],
                        offsets[4], .035, offsets[5], .003);
                if (creak) {
                    face.getWorld().playSound(face, Sound.BLOCK_GLASS_HIT, .65f, .55f);
                    creak = false;
                }
            }
        }
    }

    private void restore() {
        columns.clear();
        for (TempBlock piece : List.copyOf(pieces.values())) WaterSourceVolume.releaseLayer(piece);
        pieces.clear();
    }

    private void shatter(IceWall wall) {
        if (!wall.ready()) return;
        wall.shattering = shattering = true;
        normal = wall.normal;
        List<Location> cells = new ArrayList<>();
        for (var piece : List.copyOf(wall.pieces.values())) {
            var effectGate541 = BloodGate.IceWall_shatter_effect1.observe(wall.owns(piece.getBlock()));
            if (effectGate541.probe == 2) effectGate541 = effectGate541.observe(CastChecks.permitted(this, piece.getLocation()));
            if (effectGate541.accept())
                cells.add(piece.getLocation().add(.5, .5, .5));
        }
        // Release the exact layers before tracing fragments, so the former wall cannot shield its own burst.
        wall.restore();
        if (wall != this) wall.remove();
        if (isRemoved()) return;
        cells.removeIf(at -> !CastChecks.permitted(this, at) || !at.getBlock().getType().isAir());
        double[] burst = new double[3];
        int midpoint = BloodRules.coldfront_burst(cells.size(), FrostShards.WALL_LIMIT, burst);
        var gate2884 = BloodGate.IceWall_shatter_gate1.observe(midpoint < 0);
        if (gate2884.probe == 2) gate2884 = gate2884.observe(isRemoved());
        if (gate2884.accept()) { remove(); return; }
        origin.getWorld().playSound(origin, Sound.BLOCK_GLASS_BREAK, .9f, 1.65f);
        shards = new FrostShards(this, false, damage, 0);
        scatter(cells, burst[0], (int) burst[1], (int) burst[2]);
        if (!shards.flying()) { remove(); return; }
        // One burst in a released wall cell, separate from the damaging projectiles.
        Location center = cells.get(midpoint);
        var liveBranch741 = BloodGate.IceWall_shatter_branch1.observe(CastChecks.permitted(this, center));
        if (liveBranch741.probe == 2) liveBranch741 = liveBranch741.observe(center.getBlock().getType().isAir());
        if (liveBranch741.probe == 3) liveBranch741 = liveBranch741.observe(AirShield.blocksAttack(this, center));
        if (liveBranch741.accept()) ExplosionDebris.burst(this, center, Material.ICE);
    }

    private void scatter(List<Location> cells, double distance, int scanLimit, int limit) {
        int count = 0, examined = 0;
        BoundingBox bounds = BoundingBox.of(cells.getFirst(), cells.getFirst());
        double[] positions = new double[cells.size() * 3];
        int pos = 0;
        for (Location cell : cells) {
            bounds.union(cell);
            positions[pos++] = cell.getX();
            positions[pos++] = cell.getY();
            positions[pos++] = cell.getZ();
        }
        double[] rays = new double[cells.size() * 4], directions = new double[cells.size() * 3];
        int[] ids = new int[Math.max(cells.size(), limit)];
        // Nearby bodies get a real fragment from an exposed face, never an instant area hit.
        for (var entity : origin.getWorld().getNearbyEntities(bounds.expand(distance), GeneralMethods.getLivingEntityFilter())) {
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch742 = BloodGate.IceWall_scatter_branch1.observe(++examined > scanLimit);
            if (liveBranch742.probe == 2) liveBranch742 = liveBranch742.observe(isRemoved());
            if (liveBranch742.accept()) break;
            if (!Wilds.hostile(this, target)) continue;
            Vector center = target.getBoundingBox().getCenter();
            int nearest = -1;
            double best = Double.POSITIVE_INFINITY;
            int faces = BloodRules.skating_faces(center.getX(), center.getY(), center.getZ(), positions, rays, ids, directions);
            for (int i = 0; i < faces; i++) {
                int p = i * 4;
                if (rays[p] > best) continue;
                Location at = cells.get(ids[i]);
                Vector path = new Vector(rays[p + 1], rays[p + 2], rays[p + 3]);
                if (!WaterSpout.clearTravelPath(at, path, FrostShards.WALL_RADIUS)) continue;
                nearest = i;
                best = rays[p];
            }
            if (nearest < 0) continue;
            int k = nearest * 3;
            Vector direction = new Vector(directions[k], directions[k + 1], directions[k + 2]);
            shards.launch(count++, cells.get(ids[nearest]), direction, distance);
            var gate2885 = BloodGate.IceWall_scatter_gate1.observe(count == limit);
            if (gate2885.probe == 2) gate2885 = gate2885.observe(isRemoved());
            if (gate2885.accept()) return;
        }
        double[] angles = new double[limit * 3], vectors = new double[limit * 3];
        int space = BloodRules.coldfront_fan(count, limit, angles);
        for (int i = 0; i < space; i++) {
            double angle = angles[i * 3];
            double yaw = Math.sin(angle) * angles[i * 3 + 1];
            angles[i * 3] = Math.cos(yaw);
            angles[i * 3 + 1] = Math.sin(yaw);
            angles[i * 3 + 2] = Math.cos(angle);
        }
        int extra = BloodRules.winter_scatter(cells.size(), space, normal.getX(), normal.getZ(), angles, ids, vectors);
        for (int i = 0; i < extra && !isRemoved(); i++) {
            Location at = cells.get(ids[i]);
            Vector direction = new Vector(vectors[i * 3], vectors[i * 3 + 1], vectors[i * 3 + 2]);
            shards.launch(count++, at, direction, distance);
            at.getWorld().spawnParticle(Particle.BLOCK, at, 4, .25, .25, .25, .03, Material.PACKED_ICE.createBlockData());
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (shards != null) shards.close();
        restore();
    }

    @Override public String getName() { return "IceWall"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.IceWall.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.IceWall.isHarmlessAbility; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public boolean isCollidable() {
        var policy = BloodGate.IceWall_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> shards != null;
                case 2 -> shards.flying();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return FrostShards.WALL_RADIUS; }
    @Override public List<Location> getLocations() { return shards == null ? List.of() : shards.heads(); }
    @Override public ElementalPart elementAt(Location point) {
        return shards == null ? ElementalPart.ICE : ElementalPart.ICE_SHOT;
    }
    @Override public void handleCollision(Collision collision) {
        if (isCollidable()) {
            shards.collide(collision);
            if (!shards.flying()) remove();
        }
    }
}
