package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** Three strips hinge around their far upper edge. Only the settled face becomes shared cover. */
public final class EarthFold extends EarthAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Earth.EarthFold.";
    private static final int ROTATION_TICKS = 8;
    private record Tile(Block from, Block to, BlockData data, TempBlock prior, double arm) {}
    private final List<Tile> tiles = new ArrayList<>(9);
    private final List<BlockDisplay> displays = new ArrayList<>(9);
    private final List<TempBlock> changes = new ArrayList<>(18);
    private final Set<Entity> riders = new LinkedHashSet<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.KNOCKBACK) private double launch;
    private int duration, frame;
    private Location origin;
    private Vector forward;
    private boolean settled;

    public EarthFold(Player player) {
        super(player);
        if (!player.isSneaking()) return;
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 5000));
            duration = CastChecks.ticks(CONFIG + "Duration", 120000, 12000);
            reach = CastChecks.number(CONFIG + "SelectRange", 6, 2, 16);
            launch = CastChecks.number(CONFIG + "Launch", .75, .1, 1.5);
            Block anchor = BlockSource.earthTarget(player, reach);
            if (anchor == null || anchor.getY() >= player.getLocation().getBlockY()) return;
            Vector look = CastChecks.horizontal(player);
            forward = Math.abs(look.getX()) > Math.abs(look.getZ())
                    ? new Vector(Math.signum(look.getX()), 0, 0) : new Vector(0, 0, Math.signum(look.getZ()));
            origin = anchor.getLocation().add(.5, .5, .5);
            if (!plan(anchor)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!prepare(anchor)) { remove(); return; }
            bPlayer.addCooldown(this);
            if (!isRemoved()) playEarthbendingSound(origin);
        });
    }

    private boolean plan(Block anchor) {
        Vector across = new Vector(-forward.getZ(), 0, forward.getX());
        for (int w = -1; w <= 1; w++) for (int row = 0; row < 3; row++) {
            Location column = anchor.getLocation().add(across.clone().multiply(w));
            Location from = column.clone().add(forward.clone().multiply(row));
            Location to = column.add(forward.clone().multiply(2)).add(0, 3 - row, 0);
            if (!BlockSource.loaded(from) || !BlockSource.loaded(to)) return false;
            Block block = from.getBlock();
            if (!validSource(block)) return false;
            tiles.add(new Tile(block, to.getBlock(), block.getBlockData(), TempBlock.get(block), 2.5 - row));
        }
        return room(true);
    }

    private boolean validSource(Block block) {
        return EarthColumnGuard.canReadDryCell(this, block) && block.getType().isSolid()
                && EarthPatch.canSelect(player, getName(), block);
    }

    private boolean room(boolean collect) {
        if (collect) riders.clear();
        for (Tile tile : tiles) {
            for (int dy = 1; dy <= 3; dy++) {
                Location at = tile.from.getLocation().add(0, dy, 0);
                if (!BlockSource.loaded(at)) return false;
                Block space = at.getBlock();
                if (!EarthColumnGuard.canReadRisingCell(this, space) || !clear(space)) return false;
                if (collect && dy == 1) {
                    riders.addAll(EarthColumnGuard.occupants(space));
                    if (riders.size() > 32) return false;
                }
            }
        }
        if (collect) for (Entity rider : riders) {
            if (Math.abs(rider.getBoundingBox().getMinY() - (origin.getY() + .5)) > .1
                    || !EarthColumnGuard.canLift(this, rider) || !CastChecks.canMove(this, rider, impulse())) return false;
        }
        return !isRemoved();
    }

    private boolean clear(Block space) {
        Material m = space.getType();
        return m.isAir() || m == Material.SHORT_GRASS || m == Material.FERN || m == Material.DEAD_BUSH;
    }

    private Vector impulse() {
        return forward.clone().multiply(.38).setY(Math.clamp(launch, .1, 1.5));
    }

    private boolean prepare(Block anchor) {
        if (!anchor.equals(BlockSource.earthTarget(player, reach)) || !room(true)) return false;
        for (Tile tile : tiles) {
            if (!validSource(tile.from) || !tile.data.equals(tile.from.getBlockData()) || TempBlock.get(tile.from) != tile.prior) return false;
            BlockDisplay display = MovingBlock.spawn(this, tile.from.getLocation().add(.5,.5,.5), tile.data, .98f);
            if (display == null) return false;
            displays.add(display);
        }
        if (!room(true)) return false;
        var occupants = new LinkedHashSet<>(riders);
        return GeneralMethods.tryLiftGroup(this, occupants, impulse(),
                (rider, lift) -> EarthColumnGuard.canLift(this, rider) && CastChecks.canMove(this, rider, lift),
                () -> {
                    // Event callbacks can replace a source, enter the strip or cancel the entire cast.
                    if (!CastChecks.active(this) || !anchor.equals(BlockSource.earthTarget(player, reach))
                            || !room(true) || !riders.equals(occupants)) return false;
                    riders.clear();
                    for (Tile tile : tiles) {
                        if (!validSource(tile.from)
                                || !EarthLayers.borrow(this, tile.from, tile.data, tile.prior, changes)) return false;
                    }
                    return CastChecks.pay(this);
                });
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !CastChecks.permitted(this, origin)
                || getRunningTicks() >= duration + ROTATION_TICKS) { remove(); return; }
        if (settled) return;
        if (!room(false) || changes.size() != tiles.size() || !changes.stream().allMatch(TempBlock::isExposed)) {
            remove();
            return;
        }
        if (frame < ROTATION_TICKS) {
            boolean draw = displayMotion.due();
            double fraction = ++frame / (double) ROTATION_TICKS;
            double theta = Math.PI * .5 * fraction * (2 - fraction);
            double cos = Math.cos(theta), sin = Math.sin(theta);
            var tilt = new Quaternionf().rotationAxis((float) theta, (float) forward.getZ(), 0, (float) -forward.getX());
            for (int n = 0; n < tiles.size(); n++) {
                Tile tile = tiles.get(n);
                Location center = tile.from.getLocation().add(.5,.5,.5)
                        .add(forward.clone().multiply(tile.arm * (1 - cos) - .5 * sin))
                        .add(0, .5 * (1 - cos) + tile.arm * sin, 0);
                BlockDisplay display = displays.get(n);
                boolean publish = draw && displayMotion.pose(n, display, center, .98f, .98f, .98f, tilt);
                if (!MovingBlock.move(this, display, center, publish)) { remove(); return; }
                if (publish) MovingBlock.pose(display, .98f, .98f, .98f, tilt);
            }
            return;
        }
        for (Tile tile : tiles) {
            if (!EarthColumnGuard.occupants(tile.to).isEmpty()) {
                if (++frame > ROTATION_TICKS + 8) remove();
                return;
            }
        }
        for (Tile tile : tiles) {
            if (!EarthColumnGuard.canReadRisingCell(this, tile.to) || !clear(tile.to)
                    || !EarthLayers.place(this, tile.to, tile.data, changes)) { remove(); return; }
        }
        for (int i = tiles.size(); i < changes.size(); i++) EarthLayers.settled(changes.get(i));
        settled = true;
        retireDisplays();
        playEarthbendingSound(tiles.getFirst().to.getLocation());
        for (Tile tile : tiles) origin.getWorld().spawnParticle(Particle.BLOCK, tile.to.getLocation().add(.5,.5,.5),
                4, .45, .45, .45, .02, tile.data);
    }

    private void retireDisplays() {
        for (BlockDisplay display : displays) display.remove();
        displays.clear();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            riders.clear();
            retireDisplays();
            EarthLayers.rollback(changes);
        }
    }

    // The chosen sheet carries its riders, including a player deliberately standing on it.
    @Override public boolean allowsSelfContact() { return true; }

    public boolean isSettled() { return settled && !isRemoved(); }
    @Override public String getName() { return "EarthFold"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
