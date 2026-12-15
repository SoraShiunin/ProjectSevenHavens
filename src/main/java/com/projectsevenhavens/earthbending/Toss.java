package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.Wilds;

/** A single ordinary impulse per grounded foe. Native falls and collisions remain in control. */
public final class Toss extends StoneCast implements ComboAbility {
    private record Throw(LivingEntity target, Location feet, Block floor, Vector velocity) {}
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RADIUS) private double radius;
    private final double reach;
    private final int limit, stepTicks;
    private final List<EarthColumnShift> ramps = new ArrayList<>();
    private final Set<Block> bases = new HashSet<>();
    private final EarthColumnShift.Cast cast = new EarthColumnShift.Cast(null, 0, true);
    private Block destination;
    private EarthLayers.Source snapshot;

    public Toss(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, 3000);
        radius = Wilds.number(this, "radius", 10);
        reach = Math.clamp(Wilds.number(this, "select-range", 15), 1, 32);
        limit = Wilds.flag(this, "limit-targets", false) ? Math.clamp(Wilds.ticks(this, "max-targets", 10), 1, 64) : 64;
        stepTicks = Math.max(1, (int) Math.round(20 / Math.clamp(Wilds.number(this, "speed", 10), 1, 20)));
        open(this::throwTargets);
    }

    private Block aim() {
        Block hit = BlockSource.aimed(player, reach);
        if (hit != null) return BlockSource.earthGround(player, hit, reach);
        // A level aim picks the first solid landing surface below the end of the sight line.
        Location point = BlockSource.projectileBlockAim(player, reach, null);
        if (point == null) return null;
        for (int down = 0; down < 128; down++, point.subtract(0, 1, 0)) {
            if (!CastChecks.permitted(this, point)) return null;
            Block cell = point.getBlock();
            if (cell.getType().isSolid()) return cell;
            if (cell.isLiquid() || !cell.isPassable()) return null;
        }
        return null;
    }

    private boolean landing() {
        if (destination == null || !EarthColumnGuard.canReadDryCell(this, destination)
                || !destination.getType().isSolid() || !snapshot.matches(destination)) return false;
        Block above = destination.getRelative(BlockFace.UP);
        return EarthColumnGuard.canReadDryCell(this, above) && EarthLayers.openSurface(this, above);
    }

    private Throw plan(LivingEntity target) {
        if (!Wilds.hostile(this, target)) return null;
        Location feet = target.getLocation();
        Block floor = contact(target);
        double reach = Math.clamp(radius, 1, 16);
        if (floor == null || !EarthColumnGuard.canCaptureDrySource(this, floor)
                || feet.distanceSquared(player.getLocation()) > reach * reach
                || !unobstructed(GeneralMethods.getBendingEye(player), feet.clone().add(0, target.getHeight() / 2, 0))) return null;
        Vector delta = origin.toVector().subtract(feet.toVector());
        delta.setY(delta.getY() < 4 ? 4 : delta.getY() + 1.5).multiply(.175);
        if (delta.lengthSquared() > 6.5 * 6.5) delta.normalize().multiply(6.5);
        if (!CastChecks.canMove(this, target, delta)) return null;
        return new Throw(target, feet, floor, delta);
    }

    private boolean launch(Throw action) {
        LivingEntity target = action.target;
        return GeneralMethods.trySetVelocity(this, target, action.velocity, (actual, velocity) -> {
            if (actual != target || velocity.getY() <= 0 || !CastChecks.active(this) || !landing() || !Wilds.hostile(this, target)
                    || target.getWorld() != action.feet.getWorld() || target.getLocation().distanceSquared(action.feet) > .000001
                    || !action.floor.equals(contact(target)) || !EarthColumnGuard.canCaptureDrySource(this, action.floor)
                    || !CastChecks.canMove(this, target, velocity)) return false;
            return committed ? CastChecks.maintain(this, false) : pay();
        });
    }

    private boolean throwTargets() {
        destination = aim();
        if (destination == null || !CastChecks.permitted(this, destination.getLocation())) return false;
        snapshot = new EarthLayers.Source(destination);
        if (!landing()) return false;
        origin = destination.getLocation().add(.5, 0, .5);
        start(false);
        if (!CastChecks.active(this) || !landing() || !destination.equals(aim())) return false;
        Location here = player.getLocation();
        double area = Math.clamp(radius, 1, 16);
        var candidates = here.getWorld().getNearbyEntities(here, area, area, area).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .sorted(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(here))).toList();
        int launched = 0;
        for (LivingEntity target : candidates) {
            if (isRemoved() || launched >= limit || !landing()) break;
            Throw action = plan(target);
            if (action == null || !launch(action)) continue;
            launched++;
            ramps(action);
        }
        if (!committed || isRemoved()) return false;
        bPlayer.addCooldown(this);
        return !isRemoved();
    }

    private void ramps(Throw action) {
        // Never delegate to the column mover's optional permanent excavation mode.
        if (!isEarthRevertOn()) return;
        Vector reverse = action.velocity.clone().setY(0);
        if (reverse.lengthSquared() < .001) return;
        reverse.normalize().multiply(-1);
        for (int step = 1; step <= 2; step++) {
            Location at = action.feet.clone().add(reverse.clone().multiply(step));
            at.setY(action.floor.getY());
            if (!CastChecks.permitted(this, at)) continue;
            Block ground = at.getBlock();
            if (!bases.add(ground)) continue;
            int depth = EarthColumnGuard.risingDepth(this, ground, step == 1 ? 2 : 1);
            if (!EarthColumnGuard.canShift(this, ground, BlockFace.UP, depth)) continue;
            ramps.add(new EarthColumnShift(this, ground, BlockFace.UP, depth, cast));
            sound(at, Sound.BLOCK_STONE_PLACE, .5f, .75f);
        }
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || ramps.isEmpty() || getRunningTicks() > 45L * stepTicks) {
            remove();
            return;
        }
        if (getRunningTicks() % stepTicks != 0) return;
        for (EarthColumnShift ramp : List.copyOf(ramps)) {
            if (isRemoved()) return;
            if (ramp.advance() == EarthColumnShift.Result.STOP || ramp.complete()) {
                ramps.remove(ramp);
                ramp.close();
            }
        }
        if (ramps.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally {
            for (EarthColumnShift ramp : ramps) ramp.close();
            ramps.clear();
        }
    }

    @Override public Object createNewComboInstance(Player player) { return new Toss(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Toss"; }
    @Override public long getCooldown() { return cooldown; }
}
