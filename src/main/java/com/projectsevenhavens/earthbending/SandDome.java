package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.SandAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary sand screen. Only a paid hardening creates physical blocks. */
public final class SandDome extends SandAbility {
    private static final int[] BANDS = {16, 13, 10, 7, 3, 1};
    private static final ElementalPart SCREEN =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.FIELD);
    // The sample stays intact. The temporary sandstone can be shattered, never mined or borrowed.
    private static final ElementalPart HARDENED =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.SETTLED);
    private final List<TempBlock> shell = new ArrayList<>();
    private boolean committed, hardening, hardened, collapsing;
    private record Exit(TempBlock bottom, TempBlock top, BlockFace inward, long ready) {}
    private Exit exit;
    private boolean opened;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.CHARGE_DURATION) private int formation;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double height, hardenCost;
    private int collapse, collapseTick, slot;
    private Location center;
    private BlockData sand;

    public SandDome(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            Block deposit = findSand();
            if (deposit == null || getAbilities(SandDome.class).size() >= 24) return;
            slot = bPlayer.getCurrentSlot() + 1;
            center = player.getLocation().getBlock().getLocation().add(.5, 0, .5);
            radius = Math.clamp(Wilds.number(this, "radius", 3), 1, 8);
            formation = Math.clamp(Wilds.ticks(this, "formation", 16), 1, 1200);
            collapse = Math.clamp(Wilds.ticks(this, "collapse", 24), 1, 1200);
            hardenCost = Math.max(0, Wilds.number(this, "harden-cost", 20));
            cooldown = Wilds.cooldown(this, 2500);
            sand = deposit.getBlockData();
            start(false);
            if (!CastChecks.active(this)) return;
            radius = Math.clamp(radius, 1, 8);
            formation = Math.clamp(formation, 1, 1200);
            if (!render() || !inside() || !available(deposit) || !deposit.getBlockData().equals(sand)
                    || !CastChecks.pay(this)) { remove(); return; }
            committed = true;
            center.getWorld().playSound(center, Sound.BLOCK_SAND_BREAK, .65f, .8f);
        });
    }

    private boolean available(Block block) {
        if (!BlockSource.loaded(block.getLocation()) || block.getWorld() != player.getWorld()) return false;
        return (block.getType() == Material.SAND || block.getType() == Material.RED_SAND)
                && EarthColumnGuard.canCaptureDrySource(this, block)
                && DynamicSources.visibleEarth(player.getEyeLocation(), block, 6);
    }

    private Block findSand() {
        Location feet = player.getLocation();
        for (int ring = 0; ring <= 3; ring++) for (int x = -ring; x <= ring; x++)
            for (int z = -ring; z <= ring; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                for (int y = 0; y >= -2; y--) {
                    Location at = feet.clone().add(x, y, z);
                    if (BlockSource.loaded(at) && available(at.getBlock())) return at.getBlock();
                }
            }
        return null;
    }

    private boolean inside() {
        return CastChecks.permitted(this, center) && player.getLocation().distanceSquared(center) <= radius * radius;
    }

    private boolean exposed(Location point) {
        if (!CastChecks.permitted(this, point)) return false;
        Location eye = center.clone().add(0, .8, 0);
        Vector ray = point.toVector().subtract(eye.toVector());
        return ray.lengthSquared() < .001 || BlockSource.clearAim(eye, ray.clone().normalize(), ray.length(), null);
    }

    private boolean render() {
        boolean charging = getRunningTicks() < formation;
        double rise = Math.min(1, (getRunningTicks() + 1.0) / formation);
        int index = 0, visible = 0;
        for (int band = 0; band < BANDS.length; band++) {
            double latitude = band * Math.PI / (2 * (BANDS.length - 1));
            double r = radius * Math.cos(latitude), h = Math.max(.13, radius * Math.sin(latitude) * rise);
            for (int step = 0; step < BANDS[band]; step++, index++) {
                double angle = (step + .5 * band) * 2 * Math.PI / BANDS[band] + getRunningTicks() * .018;
                Location point = center.clone().add(r * Math.cos(angle), h, r * Math.sin(angle));
                if (!exposed(point) || !point.getBlock().isPassable()) continue;
                if (charging) {
                    if ((index + getRunningTicks() / 2) % 6 == 0) dust(point, .08);
                } else if ((getRunningTicks() == formation || getRunningTicks() % 2 == 0)
                        && (index + getRunningTicks()) % 4 == 0) dust(point, .13);
                visible++;
            }
        }
        return visible > 0;
    }

    private void dust(Location point, double spread) {
        if (CastChecks.permitted(this, point))
            point.getWorld().spawnParticle(Particle.BLOCK, point, 1, spread, spread, spread, .01, sand);
    }

    private boolean safe(Block block) {
        return EarthColumnGuard.canReadRisingCell(this, block) && block.getType().isAir()
                && EarthColumnGuard.occupants(block).isEmpty();
    }

    private List<Block> candidates() {
        List<Block> cells = new ArrayList<>();
        int extent = (int) Math.ceil(radius);
        for (int y = 0; y <= extent; y++) for (int x = -extent; x <= extent; x++)
            for (int z = -extent; z <= extent; z++) {
                if (Math.abs(Math.sqrt(x*x + y*y + z*z) - radius) > .45) continue;
                Location point = center.clone().add(x, y + .5, z);
                if (exposed(point) && safe(point.getBlock())) cells.add(point.getBlock());
            }
        return cells;
    }

    void harden() {
        if (!committed || hardening || collapsing || !player.isSneaking() || getRunningTicks() < formation
                || !CastChecks.maintain(this, true) || !CastChecks.bound(this, slot) || !inside()) return;
        if (hardened) {
            if (!opened && exit == null) markExit();
            return;
        }
        hardening = true;
        List<TempBlock> staged = new ArrayList<>();
        try {
            var cells = candidates();
            var data = (sand.getMaterial() == Material.RED_SAND ? Material.RED_SANDSTONE : Material.SANDSTONE)
                    .createBlockData();
            int count = Math.min(256, cells.size());
            for (int n = 0; n < count; n++) {
                // Spread the block budget over the entire surface for unusually large radii.
                Block cell = cells.get(n * cells.size() / count);
                if (safe(cell) && !EarthLayers.place(this, cell, data, staged)) return;
            }
            if (staged.isEmpty() || collapsing || !CastChecks.maintain(this, true) || !inside()
                    || !player.isSneaking() || !staged.stream().allMatch(TempBlock::isExposed)
                    || !Stamina.spendAmount(this, hardenCost) || isRemoved()) return;
            for (TempBlock layer : staged) layer.surface(HARDENED, null);
            shell.addAll(staged);
            staged.clear();
            hardened = true;
            center.getWorld().playSound(center, Sound.BLOCK_STONE_PLACE, .8f, .8f);
        } finally {
            hardening = false;
            EarthLayers.rollback(staged);
        }
    }

    private boolean touches(BoundingBox box) {
        if (box.getMaxY() < center.getY() - .5 || !ProjectileContact.overlapsSphere(center, radius + .2, box))
            return false;
        // The entire body must not lie inside the dome. Check the far corner above the floor.
        Vector middle = box.getCenter().subtract(center.toVector());
        double x = Math.abs(middle.getX()) + box.getWidthX() * .5;
        double y = Math.max(0, box.getMaxY() - center.getY());
        double z = Math.abs(middle.getZ()) + box.getWidthZ() * .5;
        return x*x + y*y + z*z >= (radius - .2) * (radius - .2);
    }

    private void deflect(Projectile shot) {
        Location anchor = center.clone().add(0, .1, 0);
        if (!ShellInputs.incoming(this, shot, anchor, radius, true)) return;
        Vector away = shot.getLocation().toVector().subtract(anchor.toVector()).normalize().multiply(.25).setY(-.12);
        GeneralMethods.trySetVelocity(this, shot, away, (target, velocity) ->
                target == shot && !collapsing && !hardened && velocity.dot(away) > 0
                        && ShellInputs.incoming(this, shot, anchor, radius, true)
                        && CastChecks.canMove(this, shot, velocity));
    }

    private void repel() {
        int budget = 128;
        double reach = radius + 5;
        for (var target : center.getWorld().getNearbyEntities(center, reach, reach, reach,
                e -> e != player && (e instanceof LivingEntity || e instanceof Projectile))) {
            if (isRemoved() || collapsing || --budget < 0) return;
            if (target instanceof Projectile shot) {
                deflect(shot);
            } else if (target instanceof LivingEntity living) {
                var box = target.getBoundingBox();
                Vector delta = box.getCenter().subtract(center.toVector());
                if (delta.lengthSquared() < .001 || !touches(box) || !Wilds.hostile(this, living)
                        || !exposed(box.getCenter().toLocation(center.getWorld()))) continue;
                Vector push = delta.normalize().multiply(.28).setY(.08);
                if (!CastChecks.canMove(this, living, push)) continue;
                GeneralMethods.trySetVelocity(this, living, push, (actual, velocity) -> actual == living
                        && !collapsing && !hardened && CastChecks.active(this) && Wilds.hostile(this, living)
                        && box.equals(living.getBoundingBox()) && CastChecks.canMove(this, living, velocity));
            }
        }
    }

    private void markExit() {
        Block hit = BlockSource.aimed(player, radius + 1);
        if (hit == null || hit.getY() < center.getBlockY() || hit.getY() > center.getBlockY() + 1) return;
        Location eye = GeneralMethods.getBendingEye(player);
        var ray = hit.rayTrace(eye, eye.getDirection(), radius + 1, FluidCollisionMode.NEVER);
        if (ray == null || ray.getHitBlockFace() == null || ray.getHitBlockFace().getModY() != 0) return;
        Block low = hit.getRelative(0, center.getBlockY() - hit.getY(), 0);
        var candidate = new Exit(TempBlock.get(low), TempBlock.get(low.getRelative(BlockFace.UP)),
                ray.getHitBlockFace(), getRunningTicks() + 6);
        if (validExit(candidate)) {
            exit = candidate;
            warnExit();
        }
    }

    private boolean releasable(TempBlock layer) {
        if (layer == null || !shell.contains(layer) || layer.getAbility().orElse(null) != this) return false;
        Block block = layer.getBlock();
        return CastChecks.permitted(this, block.getLocation()) && layer.isExposed()
                && TempBlock.getAll(block).size() == 1 && layer.getState().getType().isAir();
    }

    private boolean validExit(Exit gap) {
        if (!releasable(gap.bottom()) || !releasable(gap.top())) return false;
        Block low = gap.bottom().getBlock();
        Block floor = low.getRelative(BlockFace.DOWN);
        if (!CastChecks.permitted(this, floor.getLocation()) || !floor.getType().isSolid()
                || Math.abs(GeneralMethods.collisionTop(floor, low.getLocation().add(.5, 0, .5)) - low.getY()) > .001)
            return false;
        for (BlockFace face : List.of(gap.inward(), gap.inward().getOppositeFace())) {
            Location side = low.getLocation().add(.5 + face.getModX(), 0, .5 + face.getModZ());
            if (!CastChecks.permitted(this, side) || !side.getBlock().isPassable()
                    || !CastChecks.permitted(this, side.add(0, 1, 0)) || !side.getBlock().isPassable()) return false;
        }
        return true;
    }

    private void warnExit() {
        double y = .2 + (exit.ready() - getRunningTicks()) * .27;
        for (int side : new int[]{-1, 1}) {
            Location point = exit.bottom().getBlock().getLocation().add(.5 + .55 * side * exit.inward().getModX(),
                    y, .5 + .55 * side * exit.inward().getModZ());
            dust(point, .12);
        }
    }

    private void progressExit() {
        if (!validExit(exit)) { exit = null; return; }
        if (getRunningTicks() < exit.ready()) { warnExit(); return; }
        Exit gap = exit;
        exit = null;
        opened = true;
        for (TempBlock layer : List.of(gap.top(), gap.bottom())) {
            if (shell.remove(layer)) EarthLayers.retire(layer);
        }
    }

    void collapse() {
        if (collapsing || !committed || isRemoved()) return;
        collapsing = true;
        exit = null;
        height = radius * Math.min(1, getRunningTicks() / (double) formation);
        bPlayer.addCooldown(this);
    }

    private void dissolve() {
        double ceiling = height * (1 - ++collapseTick / (double) collapse);
        for (int i = shell.size() - 1; i >= 0; i--) {
            TempBlock layer = shell.get(i);
            if (layer.getBlock().getY() + .5 - center.getY() > ceiling) EarthLayers.retire(shell.remove(i));
            if (isRemoved()) return;
        }
        if (collapseTick >= collapse) { remove(); return; }
        double r = Math.sqrt(Math.max(0, radius * radius - ceiling * ceiling));
        for (int i = 0; i < 18; i++) {
            double angle = i * Math.PI / 9 + collapseTick * .04;
            dust(center.clone().add(r * Math.cos(angle), ceiling, r * Math.sin(angle)), .035);
        }
    }

    @Override public void progress() {
        if (!committed || !CastChecks.maintain(this, false) || !CastChecks.permitted(this, center)) {
            remove();
            return;
        }
        radius = Math.clamp(radius, 1, 8);
        formation = Math.clamp(formation, 1, 1200);
        if (!player.isSneaking() || !inside() || !CastChecks.bound(this, slot) || getRunningTicks() >= 1200)
            collapse();
        if (isRemoved()) return;
        if (collapsing) dissolve();
        else if (exit != null) progressExit();
        else if (!hardened) {
            long sinceFormation = getRunningTicks() - formation;
            if ((getRunningTicks() % 2 == 0 || sinceFormation >= 0 && sinceFormation % 3 == 0)
                    && !render()) { remove(); return; }
            if (getRunningTicks() >= formation) repel();
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            EarthLayers.rollback(shell);
            if (committed && !collapsing) bPlayer.addCooldown(this);
        }
    }

    public boolean isHardened() { return hardened && !isRemoved(); }
    @Override public boolean consumesSustainedStamina() { return committed && !collapsing; }
    @Override public ElementalPart elementAt(Location point) { return hardened ? HARDENED : SCREEN; }
    @Override public String getName() { return "SandDome"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
