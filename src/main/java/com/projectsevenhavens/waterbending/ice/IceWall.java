package com.projectsevenhavens.waterbending.ice;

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
import com.projectsevenhavens.waterbending.WaterPace;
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
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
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
        else if (wall.ready() && CastChecks.maintain(wall, true) && wall.bPlayer.canIcebend()) {
            Block target = BlockSource.aimed(player, wall.reach);
            if (wall.owns(target)) wall.shatter(wall);
        }
    }

    public IceWall(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canIcebend()) return;
            reach = Math.clamp(Wilds.number(this, "select-range", 6), 1, 64);
            damage = Wilds.number(this, "damage", .5);
            cooldown = Wilds.cooldown(this, 1500);
            duration = Math.clamp(Wilds.ticks(this, "duration", 84), 1, 2400);
            Block target = BlockSource.aimed(player, reach);
            TempBlock layer = target == null ? null : TempBlock.get(target);
            if (layer != null && layer.getAbility().orElse(null) instanceof IceWall other) {
                // A different bender pays for the shatter and owns the resulting projectiles.
                origin = target.getLocation().add(.5, .5, .5);
                if (!canShatter(other, target)) return;
                start(false);
                if (!CastChecks.active(this)) return;
                if (!target.equals(BlockSource.aimed(player, reach)) || !canShatter(other, target)
                        || !CastChecks.pay(this)) { remove(); return; }
                bPlayer.addCooldown(this);
                if (!isRemoved() && canShatter(other, target)) shatter(other);
                else remove();
                return;
            }
            // Only a paid earlier draw can supply an empty-air follow-up. Never relocate an explicit aim.
            Block source = target != null ? target : WaterSourceVolume.followUp(this, null, reach, UNITS, this::base);
            if (source == null || !base(source)) { WaterSourceVolume.shortDraw(this, source); return; }
            Selection selected = Selection.capture(source);
            origin = source.getLocation().add(.5, .5, .5);
            if (!WaterSourceVolume.canSelect(this, source, UNITS)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            normal = CastChecks.horizontal(player);
            if (!selected.matches(source) || !base(source) || !source.equals(target == null
                    ? WaterSourceVolume.followUp(this, null, reach, UNITS, this::base) : BlockSource.aimed(player, reach))
                    || !plan(source) || !selected.matches(source)
                    || !WaterSourceVolume.draw(this, source, UNITS, () -> CastChecks.pay(this))) {
                remove();
                return;
            }
            bPlayer.addCooldown(this);
            if (!isRemoved() && !PlantRegrowth.drying(this) && cadence.due(getRunningTicks(), 50, WaterPace.UTILITY)) grow();
        });
    }

    private boolean ready() { return !isRemoved() && !shattering && top > 0 && row >= top && !pieces.isEmpty(); }

    private boolean owns(Block cell) {
        if (cell == null || !CastChecks.permitted(this, cell.getLocation())) return false;
        TempBlock layer = pieces.get(cell);
        return layer != null && layer.isExposed() && layer.getAbility().orElse(null) == this;
    }

    private boolean canShatter(IceWall other, Block target) {
        return other.ready() && other.owns(target) && CastChecks.permitted(this, target.getLocation())
                && Wilds.hostile(this, other.player);
    }

    private boolean available(Block block) {
        return CastChecks.permitted(this, block.getLocation()) && !TempBlock.isTempBlock(block)
                && !TempBlock.hasRecoveryRecord(block) && !TempBlock.ownsForEdit(block)
                && !TempBlock.occupied(block, Material.ICE.createBlockData());
    }

    private static boolean sourceType(Material type) {
        return WaterSourceVolume.isIceMaterial(type) || isSnow(type)
                || (type == Material.WATER || type == Material.BUBBLE_COLUMN) && Reaction.COLD_FREEZES_WATER.enabled();
    }

    private boolean base(Block block) {
        return available(block) && sourceType(block.getType()) && isSource(player, block);
    }

    /** Only walk down through air or up a continuous source column, never through an intervening roof. */
    private Block surface(Block center, int dx, int dz) {
        Location point = center.getLocation().add(dx, 0, dz);
        if (!BlockSource.loaded(point)) return null;
        Block block = point.getBlock();
        for (int i = 0; i < 64 && block.getType().isAir(); i++) {
            if (!BlockSource.loaded(point.subtract(0, 1, 0))) return null;
            block = point.getBlock();
        }
        for (int i = 0; i < 64 && sourceType(block.getType()); i++) {
            if (!BlockSource.loaded(point.add(0, 1, 0))) return null;
            Block next = point.getBlock();
            if (next.getType().isAir()) return base(block) ? block : null;
            block = next;
        }
        return null;
    }

    private boolean plan(Block source) {
        int width = Math.clamp(Wilds.ticks(this, "width", 9), 2, 24);
        int halfWidth = width / 2;
        int minimum = Math.clamp(Wilds.ticks(this, "minimum-height", 3), 1, 24);
        int height = Math.clamp(Wilds.ticks(this, "height", 9), minimum, 24);
        double stride = Math.max(Math.abs(normal.getX()), Math.abs(normal.getZ()));
        Location eye = GeneralMethods.getBendingEye(player);
        boolean anchored = false;
        for (int i = -halfWidth; i < width - halfWidth; i++) {
            Block base = surface(source, (int) Math.round(-normal.getZ() * i / stride),
                    (int) Math.round(normal.getX() * i / stride));
            if (base == null || i != 0 && !DynamicSources.visible(eye, base, reach + width)) continue;
            int rise = minimum + (int) Math.round((height - minimum) * Math.cos(Math.PI * i / (2 * halfWidth)));
            List<Selection> column = new ArrayList<>();
            column.add(Selection.capture(base));
            for (int dy = 1; dy <= rise; dy++) {
                Location cell = base.getLocation().add(0, dy, 0);
                if (!BlockSource.loaded(cell) || !available(cell.getBlock()) || !cell.getBlock().getType().isAir()) break;
                column.add(Selection.capture(cell.getBlock()));
            }
            if (column.size() == 1) continue;
            if (i == 0) anchored = true;
            columns.add(column);
            top = Math.max(top, column.size());
        }
        return anchored && !isRemoved();
    }

    private void grow() {
        Location sound = null;
        for (var column : List.copyOf(columns)) {
            if (isRemoved()) return;
            if (row >= column.size()) continue;
            Selection selected = column.get(row);
            Block block = selected.source();
            boolean spent = row == 0 && WaterSourceVolume.isIceMaterial(selected.data().getMaterial())
                    && CastChecks.permitted(this, block.getLocation()) && WaterSourceVolume.spentIce(this, block)
                    && !TempBlock.occupied(block, Material.ICE.createBlockData());
            if (row > 0 && !owns(column.get(row - 1).source()) || !spent && (!available(block)
                    || !selected.matches(block) && !(row == 0 && PlantRegrowth.extracted(this, block)))) {
                columns.remove(column);
                continue;
            }
            TempBlock piece = new TempBlock(block, Material.ICE.createBlockData(), this)
                    .setBendableSource(false).setCanSuffocate(false).surface(ElementalPart.ICE, null);
            if (!piece.isExposed() || isRemoved()) {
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

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !bPlayer.canIcebend()) { remove(); return; }
        if (shards != null) {
            shards.progress();
            if (!shards.flying()) remove();
            return;
        }
        for (var piece : List.copyOf(pieces.values())) {
            if (!piece.isExposed() || !CastChecks.permitted(this, piece.getLocation())) {
                pieces.remove(piece.getBlock());
                WaterSourceVolume.releaseLayer(piece);
            }
        }
        if (pieces.isEmpty() && row != 0) { remove(); return; }
        long age = getRunningTicks();
        if (age >= duration) {
            if (ready()) shatter(this);
            else remove();
            return;
        }
        if (row < top && cadence.due(age, 50, WaterPace.UTILITY)) grow();
        if (duration - age <= 10 && ready()) {
            if (warnedAt < 0) {
                warnedAt = age;
                warnBurst(true);
            } else if (age - warnedAt == 5) warnBurst(false);
        }
    }

    /** Sample the surviving arch again for each pulse. Keep flakes just outside the ice on both sides. */
    private void warnBurst(boolean first) {
        List<Block> cells = List.copyOf(pieces.keySet());
        int samples = Math.min(6, cells.size());
        boolean acrossX = Math.abs(normal.getX()) >= Math.abs(normal.getZ());
        boolean creak = first && getConfig().getBoolean("Properties.Water.PlaySound");
        for (int i = 0; i < samples && ready(); i++) {
            Block cell = cells.get((2 * i + 1) * cells.size() / (2 * samples));
            if (!owns(cell)) continue;
            Location center = cell.getLocation().add(.5, .5, .5);
            for (int side = -1; side <= 1; side += 2) {
                Location face = center.clone().add(acrossX ? .54 * side : 0, 0, acrossX ? 0 : .54 * side);
                if (!CastChecks.permitted(this, face) || !face.getBlock().isPassable()) continue;
                face.getWorld().spawnParticle(Particle.SNOWFLAKE, face, first ? 4 : 2,
                        acrossX ? 0 : .2, .035, acrossX ? .2 : 0, .003);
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
            if (wall.owns(piece.getBlock()) && CastChecks.permitted(this, piece.getLocation()))
                cells.add(piece.getLocation().add(.5, .5, .5));
        }
        // Release the exact layers before tracing fragments, so the former wall cannot shield its own burst.
        wall.restore();
        if (wall != this) wall.remove();
        if (isRemoved()) return;
        cells.removeIf(at -> !CastChecks.permitted(this, at) || !at.getBlock().getType().isAir());
        if (cells.isEmpty() || isRemoved()) { remove(); return; }
        origin.getWorld().playSound(origin, Sound.BLOCK_GLASS_BREAK, .9f, 1.65f);
        shards = new FrostShards(this, false, damage, 0);
        scatter(cells);
        if (!shards.flying()) { remove(); return; }
        // One burst in a released wall cell, separate from the damaging projectiles.
        Location center = cells.get(cells.size() / 2);
        if (CastChecks.permitted(this, center) && center.getBlock().getType().isAir()
                && !AirShield.blocksAttack(this, center)) ExplosionDebris.burst(this, center, Material.ICE);
    }

    private void scatter(List<Location> cells) {
        int count = 0, examined = 0;
        BoundingBox bounds = BoundingBox.of(cells.getFirst(), cells.getFirst());
        cells.forEach(bounds::union);
        // Nearby bodies get a real fragment from an exposed face, never an instant area hit.
        for (var entity : origin.getWorld().getNearbyEntities(bounds.expand(2.5), GeneralMethods.getLivingEntityFilter())) {
            if (!(entity instanceof LivingEntity target)) continue;
            if (++examined > 128 || isRemoved()) break;
            if (!Wilds.hostile(this, target)) continue;
            Vector center = target.getBoundingBox().getCenter();
            Location nearest = null;
            double best = 6.25;
            for (Location at : cells) {
                double distance = center.distanceSquared(at.toVector());
                if (distance < .0001 || distance > best) continue;
                if (!WaterSpout.clearTravelPath(at, center.clone().subtract(at.toVector()), FrostShards.WALL_RADIUS)) continue;
                nearest = at;
                best = distance;
            }
            if (nearest == null) continue;
            shards.launch(count++, nearest, center.subtract(nearest.toVector()).normalize(), 2.5);
            if (count == FrostShards.WALL_LIMIT || isRemoved()) return;
        }
        int extra = Math.min(FrostShards.WALL_LIMIT - count, cells.size() * 2);
        for (int i = 0; i < extra && !isRemoved(); i++) {
            Location at = cells.get(i * cells.size() / extra);
            double angle = i * 2.399963;
            Vector direction = normal.clone().multiply(i % 2 == 0 ? 1 : -1)
                    .rotateAroundY(Math.sin(angle) * 1.1).setY(.55 * Math.cos(angle)).normalize();
            shards.launch(count++, at, direction, 2.5);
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
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public boolean isCollidable() { return shards != null && shards.flying(); }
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
