package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.BloodTuning;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A three-column fissure. The cast ends at the far bank, but each open cell still identifies its own crack. */
public final class Crevice extends EarthAbility implements ComboAbility {
    private static final int CAP = BloodTuning.Constant_Crevice_CAP;
    private static final Set<UUID> OPENING = new HashSet<>();
    private record Column(int x, int z) {}
    private final Set<Column> columns = new HashSet<>();
    private final Set<TempBlock> opened = new LinkedHashSet<>();
    private Location cursor;
    private Vector forward;
    private int turn, interval, pace, steps, spent;
    private boolean paid, closing;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute("Depth") private int depth;

    public Crevice(Player player) {
        super(player);
        var decision359 = BloodGate.Crevice_Crevice_decision1.observe(bPlayer == null);
        if (decision359.probe == 2) decision359 = decision359.observe(hasAbility(player, Crevice.class));
        if (decision359.probe == 3) decision359 = decision359.observe(BloodTuning.Quota_CreviceCasts.admit(getAbilities(Crevice.class).size()));
        if (decision359.probe == 4) decision359 = decision359.observe(OPENING.add(player.getUniqueId()));
        if (decision359.accept()) return;
        try {
            if (bPlayer.canBendIgnoreBinds(this)) begin();
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private void begin() {
        var source = exposed(EarthAim.target(player, 6));
        if (source == null) return;
        cursor = source.block().getLocation().add(.5, 0, .5);
        forward = CastChecks.horizontal(player);
        interval = Math.clamp(Wilds.ticks(this, "interval", BloodTuning.Wilds_Crevice_Interval), BloodTuning.Rule_Crevice_Bounds_interval_Min, BloodTuning.Rule_Crevice_Bounds_interval_Max);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Crevice_Cooldown);
        range = Wilds.number(this, "range", BloodTuning.Wilds_Crevice_Range);
        depth = bPlayer.isAvatarState() ? Wilds.ticks(this, "avatar-depth", BloodTuning.Wilds_Crevice_AvatarDepth) : Wilds.ticks(this, "depth", BloodTuning.Wilds_Crevice_Depth);
        start(false);
        if (!CastChecks.active(this)) return;
        var effectGate87 = BloodGate.Crevice_begin_effect1.observe(source.matches(this));
        if (effectGate87.probe == 2) effectGate87 = effectGate87.observe(source.block().equals(EarthAim.target(player, 6)));
        if (effectGate87.probe == 3) effectGate87 = effectGate87.observe(advance(source));
        if (effectGate87.accept()) remove();
    }

    private TunnelCut.Source exposed(Block block) {
        if (!TempBlock.loaded(block) || block.getY() + 1 >= block.getWorld().getMaxHeight()) return null;
        Block above = block.getRelative(0, 1, 0);
        var gate558 = BloodGate.Crevice_exposed_gate1.observe(EarthColumnGuard.canReadRisingCell(this, above));
        if (gate558.probe == 2) gate558 = gate558.observe(EarthLayers.openSurface(this, above));
        if (gate558.accept()) return null;
        return TunnelCut.select(this, block);
    }

    private final int[] groundOffsets = new int[3];

    private TunnelCut.Source ground() {
        for (int dy : groundOffsets) {
            Location next = cursor.clone().add(0, dy, 0);
            if (!EarthAim.loaded(next)) return null;
            Block cell = next.getBlock();
            var effectGate88 = BloodGate.Crevice_ground_effect1.observe(TunnelCut.dry(this, cell));
            if (effectGate88.probe == 2) effectGate88 = effectGate88.observe(cell.getType() != org.bukkit.Material.SNOW);
            if (effectGate88.accept())
                return exposed(cell);
        }
        return null;
    }

    private boolean pay() {
        var gate559 = BloodGate.Crevice_pay_gate1.observe(CastChecks.active(this));
        if (gate559.probe == 2) gate559 = gate559.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate559.probe == 3) gate559 = gate559.observe(CastChecks.active(this));
        if (gate559.probe == 4) gate559 = gate559.observe(Stamina.spend(this, false));
        if (gate559.probe == 5) gate559 = gate559.observe(CastChecks.active(this));
        if (gate559.accept()) return false;
        paid = true;
        ChatUtil.castStarted(this);
        return true;
    }

    private boolean advance(TunnelCut.Source middle) {
        var random = ThreadLocalRandom.current();
        double[] rotated = new double[6];
        int[] lanes = new int[12];
        turn = BloodRules.finaldigging_crack(turn, random.nextBoolean(), forward.getX(), forward.getZ(),
                Math.cos(Math.toRadians(40)), Math.sin(Math.toRadians(40)), rotated, lanes);
        System.arraycopy(lanes, 9, groundOffsets, 0, groundOffsets.length);
        Vector heading = new Vector(rotated[0], forward.getY(), rotated[1]);
        Column current = new Column(cursor.getBlockX(), cursor.getBlockZ());
        if (!columns.contains(current)) {
            if (middle == null) middle = ground();
            if (middle == null) return false;
            Block base = middle.block();
            cursor.setY(base.getY());
            List<TunnelCut.Source> plan = new ArrayList<>();
            for (int p = 0; p < 9; p += 3) {
                Block top = base.getRelative(lanes[p], 0, lanes[p + 1]);
                Column key = new Column(top.getX(), top.getZ());
                if (columns.contains(key)) continue;
                var source = p == 0 ? middle : exposed(top);
                if (source == null) continue;
                int height = BloodRules.deep_depth(depth, random.nextInt(-1, lanes[p + 2]), CAP - spent - plan.size());
                for (int down = 0; down < height; down++) {
                    var next = down == 0 ? source : TunnelCut.select(this, top.getRelative(0, -down, 0));
                    if (next == null) break;
                    plan.add(next);
                }
                columns.add(key);
            }
            if (plan.isEmpty()) return false;
            try (var cut = new TunnelCut(this)) {
                for (var source : plan) if (!cut.open(source)) return false;
                var gate560 = BloodGate.Crevice_advance_gate1.observe(cut.intact());
                if (gate560.probe == 2) gate560 = gate560.observe(paid);
                if (gate560.probe == 3) gate560 = gate560.observe(pay());
                if (gate560.probe == 4) gate560 = gate560.observe(cut.intact());
                if (gate560.accept()) return false;
                spent += cut.count();
                cut.commit(opened);
            }
            if (steps == (int) rotated[2]) bPlayer.addCooldown(this);
            if (!CastChecks.active(this)) return false;
            Location at = base.getLocation().add(.5, 1.1, .5);
            at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .6f, .6f);
            at.getWorld().spawnParticle(Particle.BLOCK, at, 4, .25, .15, .25, 0, middle.before().data());
            influence(this, plan.stream().map(TunnelCut.Source::block).filter(b -> b.getY() == base.getY()).toList(), rotated[5]);
        }
        Location next = cursor.clone().add(heading);
        var gate561 = BloodGate.Crevice_advance_gate2.observe(EarthAim.loaded(next));
        if (gate561.probe == 2) gate561 = gate561.observe(GeneralMethods.crossesClosedCorner(cursor, next));
        if (gate561.accept()) {
            steps = (int) rotated[3];
            return true;
        }
        cursor = next;
        steps += (int) rotated[4];
        return true;
    }

    /** Apply velocity only to bodies touching a real opening. All fall damage remains vanilla. */
    private void influence(EarthAbility action, List<Block> cells, double lift) {
        var gate562 = BloodGate.Crevice_influence_gate1.observe(cells.isEmpty());
        if (gate562.probe == 2) gate562 = gate562.observe(CastChecks.active(action));
        if (gate562.accept()) return;
        int[] positions = new int[cells.size() * 3];
        int p = 0;
        for (Block cell : cells) {
            positions[p++] = cell.getX();
            positions[p++] = cell.getY();
            positions[p++] = cell.getZ();
        }
        double[] plan = new double[10];
        int remaining = BloodRules.earthform_gap(positions, lift, plan);
        if (remaining == 0) return;
        var bounds = new BoundingBox(plan[0], plan[1], plan[2], plan[3], plan[4], plan[5]);
        int[] indices = new int[cells.size()];
        for (var entity : cells.getFirst().getWorld().getNearbyEntities(bounds)) {
            if (!(entity instanceof LivingEntity victim) || !Wilds.hostile(action, victim)) continue;
            var body = victim.getBoundingBox().expand(0, plan[6], 0);
            int count = BloodRules.earthform_touches(positions, body.getMinX(), body.getMinY(), body.getMinZ(),
                    body.getMaxX(), body.getMaxY(), body.getMaxZ(), indices);
            for (int i = 0; i < count; i++) {
                var layer = TempBlock.get(cells.get(indices[i]));
                var gate563 = BloodGate.Crevice_influence_gate2.observe(layer == null);
                if (gate563.probe == 2) gate563 = gate563.observe(opened.contains(layer));
                if (gate563.probe == 3) gate563 = gate563.observe(layer.isExposed());
                if (gate563.accept()) continue;
                CastChecks.move(action, victim, new Vector(plan[7], plan[8], plan[9]));
                if (--remaining == 0) return;
                break;
            }
        }
    }

    @Override public void progress() {
        var gate564 = BloodGate.Crevice_progress_gate1.observe(closing);
        if (gate564.probe == 2) gate564 = gate564.observe(CastChecks.maintain(this, false));
        if (gate564.accept()) { remove(); return; }
        int[] clock = new int[1];
        int action = com.projectsevenhavens.util.BloodRules.lands_crack(steps, range, spent, CAP, interval, pace, clock);
        var gate565 = BloodGate.Crevice_progress_gate2.observe(action < 0);
        if (gate565.probe == 2) gate565 = gate565.observe(CastChecks.permitted(this, cursor));
        if (gate565.accept()) { remove(); return; }
        pace = clock[0];
        if (action == 0) return;
        if (!advance(null)) remove();
    }

    private static Crevice crackAt(Location at) {
        if (!EarthAim.loaded(at)) return null;
        TempBlock layer = TempBlock.get(at.getBlock());
        return layer != null && layer.isExposed() && layer.getAbility().orElse(null) instanceof Crevice crack
                && !crack.closing && crack.opened.contains(layer) ? crack : null;
    }

    /** A short, genuine Shockwave tap can pick either the exposed gap itself or its visible bank. */
    static boolean closeNearby(Shockwave wave) {
        Player player = wave.getPlayer();
        if (!wave.charging()) return false;
        double[] limit = new double[1];
        long checks = BloodRules.finaldigging_tap(wave.getRunningTicks(), limit);
        if (checks == 0) return false;
        for (; checks != 0; checks >>>= 4) {
            boolean accepted = switch ((int) (checks & 15)) {
                case BloodRules.FINALDIGGING_OP_ACTIVE -> CastChecks.active(wave);
                case BloodRules.FINALDIGGING_OP_SLOT -> wave.castSlot == wave.getBendingPlayer().getCurrentSlot() + 1;
                case BloodRules.FINALDIGGING_OP_WEAPONS -> wave.getBendingPlayer().canCurrentlyBendWithWeapons();
                case BloodRules.FINALDIGGING_OP_BEND -> wave.getBendingPlayer().canBend(wave);
                default -> false;
            };
            if (!accepted) return false;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        Vector look = eye.getDirection();
        double reach = BlockSource.openReach(eye, look, limit[0]);
        double[] points = new double[52 * 3];
        int end = com.projectsevenhavens.util.BloodRules.lands_gap(eye.getX(), eye.getY(), eye.getZ(),
                look.getX(), look.getY(), look.getZ(), reach, points);
        for (int p = 0; p < end; p += 3) {
            Location point = eye.clone();
            point.setX(points[p]);
            point.setY(points[p+1]);
            point.setZ(points[p+2]);
            var gate566 = BloodGate.Crevice_closeNearby_gate1.observe(CastChecks.permitted(wave, point));
            if (gate566.probe == 2) gate566 = gate566.observe(point.getBlock().isLiquid());
            if (gate566.accept()) return false;
            Crevice crack = crackAt(point);
            if (crack != null) return crack.close(wave);
        }
        Block aim = BlockSource.aimed(player, limit[0]);
        var liveBranch283 = BloodGate.Crevice_closeNearby_branch1.observe(aim == null);
        if (liveBranch283.probe == 2) liveBranch283 = liveBranch283.observe(CastChecks.permitted(wave, aim.getLocation()));
        if (liveBranch283.accept()) return false;
        int[] bank = new int[5 * 5 * 5 * 4];
        int used = com.projectsevenhavens.util.BloodRules.lands_bank(bank);
        int nearest = Integer.MAX_VALUE;
        Crevice best = null;
        for (int p = 0; p < used; p += 4) {
            int distance = bank[p+3];
            if (distance >= nearest) continue;
            Location cell = aim.getLocation().add(bank[p] + .5, bank[p+1] + .5, bank[p+2] + .5);
            Crevice crack = crackAt(cell);
            var liveBranch284 = BloodGate.Crevice_closeNearby_branch2.observe(crack != null);
            if (liveBranch284.probe == 2) liveBranch284 = liveBranch284.observe(visibleBank(wave, eye, cell));
            if (liveBranch284.accept()) {
                best = crack;
                nearest = distance;
            }
        }
        return best != null && best.close(wave);
    }

    private static boolean visibleBank(Shockwave wave, Location eye, Location cell) {
        double[] ray = new double[5];
        int route = BloodRules.finaldigging_lip(cell.getX(), cell.getY(), cell.getZ(), eye.getX(), eye.getY(), eye.getZ(), ray);
        if (route == 0) return false;
        Location lip = cell.clone();
        lip.setY(ray[0]);
        var decision360 = BloodGate.Crevice_visibleBank_decision1.observe(CastChecks.permitted(wave, lip));
        if (decision360.probe == 2) decision360 = decision360.observe(route == 1);
        if (decision360.probe == 3) decision360 = decision360.observe(BlockSource.clearAim(eye, new Vector(ray[1], ray[2], ray[3]), ray[4], null));
        return decision360.accept();
    }

    private boolean close(Shockwave wave) {
        // Authorize every outstanding cell under the closer's own permissions, even for another caster's crack.
        var cells = opened.stream().filter(TempBlock::isExposed).toList();
        for (TempBlock layer : cells)
            {
                var liveBranch285 = BloodGate.Crevice_close_branch1.observe(layer.isExposed());
                if (liveBranch285.probe == 2) liveBranch285 = liveBranch285.observe(CastChecks.permitted(wave, layer.getLocation()));
                if (liveBranch285.accept()) return false;
            }
        var gate567 = BloodGate.Crevice_close_gate1.observe(closing);
        if (gate567.probe == 2) gate567 = gate567.observe(cells.isEmpty());
        if (gate567.probe == 3) gate567 = gate567.observe(CastChecks.active(wave));
        if (gate567.probe == 4) gate567 = gate567.observe(wave.charging());
        if (gate567.accept()) return false;
        closing = true;
        if (!isRemoved()) remove();
        long[] delays = new long[cells.size()];
        int count = BloodRules.deep_close(delays);
        for (int i = 0; i < count; i++) {
            TempBlock layer = cells.get(i);
            if (!layer.isExposed()) continue;
            // Keep the normal occupied-cell deferral and never extend an earlier terrain deadline.
            long delay = delays[i];
            if (layer.getRevertTime() > System.currentTimeMillis() + delay) layer.setRevertTime(delay);
        }
        influence(wave, cells.stream().map(TempBlock::getBlock).toList(), .7);
        return true;
    }

    @Override public Object createNewComboInstance(Player player) { return new Crevice(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Crevice"; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Crevice.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Crevice.isHarmlessAbility; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return cursor == null ? null : cursor.clone(); }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Crevice.consumesSustainedStamina; }
}
