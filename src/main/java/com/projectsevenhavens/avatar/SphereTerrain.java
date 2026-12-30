package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.util.BoundingBox;

/** Shared per-sphere terrain budget. Timed edits recover through the normal TempBlock journal. */
final class SphereTerrain {
    private static final Material[] TRAIL = { Material.WATER, Material.SOUL_FIRE, Material.FIRE };
    private final ElementSphere owner;
    private int changed;

    SphereTerrain(ElementSphere owner) { this.owner = owner; }

    /** Short water trails never act as new sources or overwrite a neighboring layer. */
    TempBlock trail(Block block, boolean water, boolean blue) {
        int[] plan = new int[3];
        long lifetime = BloodRules.force_trail(changed, water, blue, plan);
        var gate422 = BloodGate.SphereTerrain_trail_gate1.observe(lifetime == 0);
        if (gate422.probe == 2) gate422 = gate422.observe(block.getType().isAir());
        if (gate422.probe == 3) gate422 = gate422.observe(PermanentTerrain.available(owner, block));
        if (gate422.accept()) return null;
        if (!clearForTrail(block, plan[1] != 0)) return null;
        var data = TRAIL[plan[0]].createBlockData();
        if (data instanceof Levelled level) level.setLevel(plan[2]);
        var event = new EntityChangeBlockEvent(owner.getPlayer(), block, data.clone());
        Bukkit.getPluginManager().callEvent(event);
        var gate424 = BloodGate.SphereTerrain_trail_gate3.observe(event.isCancelled());
        if (gate424.probe == 2) gate424 = gate424.observe(event.getBlockData().equals(data));
        if (gate424.probe == 3) gate424 = gate424.observe(CastChecks.active(owner));
        if (gate424.probe == 4) gate424 = gate424.observe(PermanentTerrain.available(owner, block));
        if (gate424.probe == 5) gate424 = gate424.observe(block.getType().isAir());
        if (gate424.accept()) return null;
        // A listener can move an occupant or remove the floor without editing the trail cell.
        if (!clearForTrail(block, plan[1] != 0)) return null;
        var layer = new TempBlock(block, data, lifetime, owner).setBendableSource(false)
                .surface(plan[0] == 0 ? ElementalPart.WATER_SHOT : ElementalPart.FLAME, null);
        if (!layer.isExposed()) return null;
        changed++;
        return layer;
    }

    private static boolean clearForTrail(Block block, boolean needsFloor) {
        var gate423 = BloodGate.SphereTerrain_trail_gate2.observe(needsFloor);
        if (gate423.probe == 2) gate423 = gate423.observe(block.getY() <= block.getWorld().getMinHeight());
        if (gate423.probe == 3) gate423 = gate423.observe(block.getRelative(BlockFace.DOWN).getType().isSolid());
        if (gate423.accept()) return false;
        return block.getWorld().getNearbyEntities(BoundingBox.of(block), entity -> entity instanceof LivingEntity).isEmpty();
    }

    private boolean editable(Block cell, boolean stream) {
        if (!PermanentTerrain.available(owner, cell)) return false;
        Material type = cell.getType();
        boolean solid = type.isSolid();
        var decision294 = BloodGate.SphereTerrain_editable_decision1.observe(solid);
        if (decision294.probe == 2) decision294 = decision294.observe(cell.isPassable());
        boolean passable = decision294.accept();
        var decision295 = BloodGate.SphereTerrain_editable_decision2.observe(solid);
        if (decision295.probe == 2) decision295 = decision295.observe(passable);
        if (decision295.probe == 3) decision295 = decision295.observe(type.hasGravity());
        boolean gravity = decision295.accept();
        var decision296 = BloodGate.SphereTerrain_editable_decision3.observe(type == Material.REINFORCED_DEEPSLATE);
        if (decision296.probe == 2) decision296 = decision296.observe(type == Material.END_PORTAL_FRAME);
        boolean protectedKind = decision296.accept();
        var decision297 = BloodGate.SphereTerrain_editable_decision4.observe(solid);
        if (decision297.probe == 2) decision297 = decision297.observe(passable);
        if (decision297.probe == 3) decision297 = decision297.observe(gravity);
        if (decision297.probe == 4) decision297 = decision297.observe(protectedKind);
        boolean inspect = decision297.accept();
        var decision298 = BloodGate.SphereTerrain_editable_decision5.observe(inspect);
        if (decision298.probe == 2) decision298 = decision298.observe(cell.getBlockData() instanceof Bisected);
        if (decision298.probe == 3) decision298 = decision298.observe(cell.getBlockData() instanceof Bed);
        boolean split = decision298.accept();
        boolean soaked = inspect && !split && cell.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged();
        int policy = BloodRules.force_material(stream, solid, passable, gravity, protectedKind, split, soaked);
        var gate425 = BloodGate.SphereTerrain_editable_gate1.observe(policy == 0);
        if (gate425.probe == 2) gate425 = gate425.observe(policy == 2);
        if (gate425.probe == 3) gate425 = gate425.observe(EarthAbility.isEarthbendable(owner.getPlayer(), owner.getName(), cell));
        if (gate425.accept()) return false;
        if (cell.getY() + 1 < cell.getWorld().getMaxHeight()) {
            Block cover = cell.getRelative(BlockFace.UP);
            var gate426 = BloodGate.SphereTerrain_editable_gate2.observe(cover.getType().hasGravity());
            if (gate426.probe == 2) gate426 = gate426.observe(cover.getType().isAir());
            if (gate426.probe == 3) gate426 = gate426.observe(cover.isPassable());
            if (gate426.probe == 4) gate426 = gate426.observe(cover.isLiquid());
            if (gate426.accept()) return false;
        }
        // Never open the floor supporting a teammate, protected player or immune occupant.
        BoundingBox box = BoundingBox.of(cell).expand(0, 0, 0, 0, 1, 0);
        for (var entity : cell.getWorld().getNearbyEntities(box, entity -> entity instanceof LivingEntity)) {
            if (entity instanceof LivingEntity living) {
                var liveBranch87 = BloodGate.SphereTerrain_editable_branch1.observe(living != owner.getPlayer());
                if (liveBranch87.probe == 2) liveBranch87 = liveBranch87.observe(Wilds.hostile(owner, living));
                if (liveBranch87.probe == 3) liveBranch87 = liveBranch87.observe(AvatarContact.movable(living));
                if (liveBranch87.accept()) return false;
            }
        }
        return true;
    }

    /** Excavate outward in sight order. An unbreakable, protected or vetoed cell remains cover. */
    void crater(Location contact, Location surface, int radius, boolean stream, ExplosionDebris debris) {
        int[] layout = new int[3];
        int capacity = BloodRules.finalkeeper_crater(changed, radius, stream, layout);
        var gate427 = BloodGate.SphereTerrain_crater_gate1.observe(capacity == 0);
        if (gate427.probe == 2) gate427 = gate427.observe(CastChecks.permitted(owner, contact));
        if (gate427.probe == 3) gate427 = gate427.observe(CastChecks.permitted(owner, surface));
        if (gate427.accept()) return;
        int duration = Wilds.ticks(owner, layout[0] != 0 ? "stream-crater-duration" : "earth-crater-duration", layout[1]);
        List<Location> cells = new ArrayList<>();
        Location center = surface.getBlock().getLocation().add(.5, .5, .5);
        int[] offsets = new int[3 * capacity];
        int[] order = new int[1 + 2 * capacity];
        double[] points = new double[offsets.length];
        long lifetime = BloodRules.force_excavate(radius, duration, center.getX(), center.getY(), center.getZ(),
                contact.getX(), contact.getY(), contact.getZ(), offsets, new double[capacity], order, points);
        if (lifetime <= 0) return;
        for (int i = 0; i < order[0] * 3; i += 3) {
            Location point = new Location(center.getWorld(), points[i], points[i + 1], points[i + 2]);
            var effectGate65 = BloodGate.SphereTerrain_crater_effect1.observe(BlockSource.loaded(point));
            if (effectGate65.probe == 2) effectGate65 = effectGate65.observe(point.getBlock().getType().isSolid());
            if (effectGate65.accept()) cells.add(point);
        }
        for (Location point : cells) {
            var gate428 = BloodGate.SphereTerrain_crater_gate2.observe(changed >= layout[2]);
            if (gate428.probe == 2) gate428 = gate428.observe(CastChecks.active(owner));
            if (gate428.accept()) break;
            if (!accessible(contact, point, stream)) continue;
            Block cell = point.getBlock();
            var before = cell.getBlockData();
            var event = new BlockBreakEvent(cell, owner.getPlayer());
            event.setDropItems(false);
            event.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(event);
            var gate429 = BloodGate.SphereTerrain_crater_gate3.observe(event.isCancelled());
            if (gate429.probe == 2) gate429 = gate429.observe(CastChecks.active(owner));
            if (gate429.probe == 3) gate429 = gate429.observe(accessible(contact, point, stream));
            if (gate429.probe == 4) gate429 = gate429.observe(before.equals(cell.getBlockData()));
            if (gate429.accept()) continue;
            var hole = new TempBlock(cell, Material.AIR.createBlockData(), lifetime, owner);
            hole.setCanSuffocate(false);
            if (hole.isExposed()) {
                debris.changed(cell, before);
                changed++;
            }
        }
    }

    private boolean accessible(Location contact, Location point, boolean stream) {
        var gate430 = BloodGate.SphereTerrain_accessible_gate1.observe(BlockSource.loaded(point));
        if (gate430.probe == 2) gate430 = gate430.observe(editable(point.getBlock(), stream));
        if (gate430.accept()) return false;
        double[] direction = new double[6];
        double length = BloodRules.force_sight(contact.getX(), contact.getY(), contact.getZ(),
                point.getX(), point.getY(), point.getZ(), direction);
        var ray = new org.bukkit.util.Vector(direction[3], direction[4], direction[5]);
        var gate431 = BloodGate.SphereTerrain_accessible_gate2.observe(AirMovementRoute.permitted(owner, contact, ray));
        if (gate431.probe == 2) gate431 = gate431.observe(GeneralMethods.checkDiagonalWall(contact, ray));
        if (gate431.probe == 3) gate431 = gate431.observe(AirShield.blocksAttack(owner, contact, point));
        if (gate431.accept()) return false;
        if (length == 0) return true;
        var unit = new org.bukkit.util.Vector(direction[0], direction[1], direction[2]);
        var first = point.getWorld().rayTraceBlocks(contact, unit, length, FluidCollisionMode.ALWAYS, true);
        var decision299 = BloodGate.SphereTerrain_accessible_decision1.observe(first == null);
        if (decision299.probe == 2) decision299 = decision299.observe(point.getBlock().equals(first.getHitBlock()));
        return decision299.accept();
    }
}
