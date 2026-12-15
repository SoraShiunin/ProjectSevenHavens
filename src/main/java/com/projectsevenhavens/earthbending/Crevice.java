package com.projectsevenhavens.earthbending;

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
    private static final int CAP = 1024;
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
        if (bPlayer == null || hasAbility(player, Crevice.class) || getAbilities(Crevice.class).size() >= 128
                || !OPENING.add(player.getUniqueId())) return;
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
        interval = Math.clamp(Wilds.ticks(this, "interval", 1), 1, 10);
        cooldown = Wilds.cooldown(this, 800);
        range = Wilds.number(this, "range", 17);
        depth = bPlayer.isAvatarState() ? Wilds.ticks(this, "avatar-depth", 30) : Wilds.ticks(this, "depth", 10);
        start(false);
        if (!CastChecks.active(this)) return;
        if (!source.matches(this) || !source.block().equals(EarthAim.target(player, 6)) || !advance(source)) remove();
    }

    private TunnelCut.Source exposed(Block block) {
        if (!TempBlock.loaded(block) || block.getY() + 1 >= block.getWorld().getMaxHeight()) return null;
        Block above = block.getRelative(0, 1, 0);
        if (!EarthColumnGuard.canReadRisingCell(this, above) || !EarthLayers.openSurface(this, above)) return null;
        return TunnelCut.select(this, block);
    }

    private TunnelCut.Source ground() {
        for (int dy = 1; dy >= -1; dy--) {
            Location next = cursor.clone().add(0, dy, 0);
            if (!EarthAim.loaded(next)) return null;
            Block cell = next.getBlock();
            if (!TunnelCut.dry(this, cell) && cell.getType() != org.bukkit.Material.SNOW)
                return exposed(cell);
        }
        return null;
    }

    private boolean pay() {
        if (!CastChecks.active(this) || !bPlayer.canBendIgnoreBinds(this) || !CastChecks.active(this)
                || !Stamina.spend(this, false) || !CastChecks.active(this)) return false;
        paid = true;
        ChatUtil.castStarted(this);
        return true;
    }

    private boolean advance(TunnelCut.Source middle) {
        var random = ThreadLocalRandom.current();
        turn = Math.clamp(turn + (random.nextBoolean() ? 40 : -40), -40, 40);
        Vector heading = forward.clone().rotateAroundY(Math.toRadians(turn));
        Column current = new Column(cursor.getBlockX(), cursor.getBlockZ());
        if (!columns.contains(current)) {
            if (middle == null) middle = ground();
            if (middle == null) return false;
            Block base = middle.block();
            cursor.setY(base.getY());
            int sideX = Math.abs(heading.getZ()) >= Math.abs(heading.getX()) ? 1 : 0;
            List<TunnelCut.Source> plan = new ArrayList<>();
            for (int lane : new int[] {0, -1, 1}) {
                Block top = base.getRelative(lane * sideX, 0, lane * (1 - sideX));
                Column key = new Column(top.getX(), top.getZ());
                if (columns.contains(key)) continue;
                var source = lane == 0 ? middle : exposed(top);
                if (source == null) continue;
                int height = Math.clamp((long) depth + random.nextInt(-1, lane == 0 ? 3 : 1), 1, 32);
                for (int down = 0; down < height && spent + plan.size() < CAP; down++) {
                    var next = down == 0 ? source : TunnelCut.select(this, top.getRelative(0, -down, 0));
                    if (next == null) break;
                    plan.add(next);
                }
                columns.add(key);
            }
            if (plan.isEmpty()) return false;
            try (var cut = new TunnelCut(this)) {
                for (var source : plan) if (!cut.open(source)) return false;
                if (!cut.intact() || !paid && !pay() || !cut.intact()) return false;
                spent += cut.count();
                cut.commit(opened);
            }
            if (steps == 0) bPlayer.addCooldown(this);
            if (!CastChecks.active(this)) return false;
            Location at = base.getLocation().add(.5, 1.1, .5);
            at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .6f, .6f);
            at.getWorld().spawnParticle(Particle.BLOCK, at, 4, .25, .15, .25, 0, middle.before().data());
            influence(this, plan.stream().map(TunnelCut.Source::block).filter(b -> b.getY() == base.getY()).toList(), -.75);
        }
        Location next = cursor.clone().add(heading);
        if (!EarthAim.loaded(next) || GeneralMethods.crossesClosedCorner(cursor, next)) {
            steps = 32;
            return true;
        }
        cursor = next;
        steps++;
        return true;
    }

    /** Apply velocity only to bodies touching a real opening. All fall damage remains vanilla. */
    private void influence(EarthAbility action, List<Block> cells, double lift) {
        if (cells.isEmpty() || !CastChecks.active(action)) return;
        BoundingBox bounds = BoundingBox.of(cells.getFirst());
        for (Block cell : cells) bounds.union(BoundingBox.of(cell));
        int touched = 0;
        for (var entity : cells.getFirst().getWorld().getNearbyEntities(bounds.expand(0, .08, 0))) {
            if (!(entity instanceof LivingEntity victim) || !Wilds.hostile(action, victim)) continue;
            var body = victim.getBoundingBox().expand(0, .08, 0);
            for (Block cell : cells) {
                if (!BoundingBox.of(cell).overlaps(body)) continue;
                var layer = TempBlock.get(cell);
                if (layer == null || !opened.contains(layer) || !layer.isExposed()) continue;
                CastChecks.move(action, victim, new Vector(0, lift, 0));
                if (++touched >= 64) return;
                break;
            }
        }
    }

    @Override public void progress() {
        if (closing || !CastChecks.maintain(this, false) || steps >= Math.clamp(range, 1, 32)
                || spent >= CAP || !CastChecks.permitted(this, cursor)) { remove(); return; }
        // Earth attack travel runs at 75%, without stretching the closure or cooldown clock.
        pace += 3;
        if (pace < 4 * interval) return;
        pace -= 4 * interval;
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
        if (!wave.charging() || wave.getRunningTicks() > 8 || !CastChecks.active(wave)
                || wave.castSlot != wave.getBendingPlayer().getCurrentSlot() + 1
                || !wave.getBendingPlayer().canCurrentlyBendWithWeapons() || !wave.getBendingPlayer().canBend(wave))
            return false;
        Location eye = GeneralMethods.getBendingEye(player);
        Vector look = eye.getDirection();
        double reach = BlockSource.openReach(eye, look, 10);
        for (double d = 0; d <= reach; d += .2) {
            Location point = eye.clone().add(look.clone().multiply(d));
            if (!CastChecks.permitted(wave, point) || point.getBlock().isLiquid()) return false;
            Crevice crack = crackAt(point);
            if (crack != null) return crack.close(wave);
        }
        Block aim = BlockSource.aimed(player, 10);
        if (aim == null || !CastChecks.permitted(wave, aim.getLocation())) return false;
        double nearest = 2.01 * 2.01;
        Crevice best = null;
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++) {
            double distance = x * x + y * y + z * z;
            if (distance >= nearest) continue;
            Location cell = aim.getLocation().add(x + .5, y + .5, z + .5);
            Crevice crack = crackAt(cell);
            if (crack != null && visibleBank(wave, eye, cell)) {
                best = crack;
                nearest = distance;
            }
        }
        return best != null && best.close(wave);
    }

    private static boolean visibleBank(Shockwave wave, Location eye, Location cell) {
        Location lip = cell.clone().add(0, .51, 0);
        Vector line = lip.toVector().subtract(eye.toVector());
        double distance = line.length();
        return distance <= 10 && CastChecks.permitted(wave, lip)
                && (distance < .001 || BlockSource.clearAim(eye, line.normalize(), distance, null));
    }

    private boolean close(Shockwave wave) {
        // Authorize every outstanding cell under the closer's own permissions, even for another caster's crack.
        var cells = opened.stream().filter(TempBlock::isExposed).toList();
        for (TempBlock layer : cells)
            if (!layer.isExposed() || !CastChecks.permitted(wave, layer.getLocation())) return false;
        if (closing || cells.isEmpty() || !CastChecks.active(wave) || !wave.charging()) return false;
        closing = true;
        if (!isRemoved()) remove();
        for (int i = 0; i < cells.size(); i++) {
            TempBlock layer = cells.get(i);
            if (!layer.isExposed()) continue;
            // Keep the normal occupied-cell deferral and never extend an earlier terrain deadline.
            long delay = (i / 30 + 1L) * 50;
            if (layer.getRevertTime() > System.currentTimeMillis() + delay) layer.setRevertTime(delay);
        }
        influence(wave, cells.stream().map(TempBlock::getBlock).toList(), .7);
        return true;
    }

    @Override public Object createNewComboInstance(Player player) { return new Crevice(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Crevice"; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return cursor == null ? null : cursor.clone(); }
    @Override public boolean consumesSustainedStamina() { return false; }
}
