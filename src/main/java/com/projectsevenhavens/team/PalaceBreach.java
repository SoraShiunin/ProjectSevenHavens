package com.projectsevenhavens.team;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;

/** The two pillars launch a moving rampart. The underlying RaiseEarth leases remain independent. */
public final class PalaceBreach extends CooperativeMove {
    private static final double SPEED = .27;
    // Keep each slab's silhouette stable as the wall moves. The center breaks through first.
    private record Slab(float crest, float depth, float lean) {}
    private static final Slab[] FRONT = {
        new Slab(2.12f, 1.06f, .04f), new Slab(2.69f, 1.22f, .13f),
        new Slab(2.26f, 1.10f, .06f), new Slab(2.75f, 1.28f, .15f),
        new Slab(2.15f, 1.16f, .03f), new Slab(2.56f, 1.20f, .10f),
        new Slab(2.23f, 1.04f, .07f)
    };
    private TeamFront wall;
    private RaiseEarth first, second;
    private final Set<UUID> moved = new HashSet<>();

    public PalaceBreach(Player player) { super(player); }

    @Override protected boolean prepare() {
        if (!(openerCast() instanceof RaiseEarth left) || !(finisherCast() instanceof RaiseEarth right)
                || left.sameConstruction(right)) return false;
        first = left;
        second = right;
        wall = new TeamFront(this, CastChecks.horizontal(player), 3);
        return wall.allowed(contact()) && wall.allowed(arrival());
    }

    @Override protected boolean activate() {
        // A solo trail can outlive its ridge. Require both real, distinct cells before payment.
        return !contact().getBlock().equals(arrival().getBlock())
                && first.liveRaisedCell(contact().getBlock()) && second.liveRaisedCell(arrival().getBlock())
                && wall.abovePillar() && wall.step(0, 5);
    }

    @Override protected void advance(int tick) {
        moved.clear();
        if (tick > 64 || !wall.step(SPEED, 5) || !wall.spread((lane, base) -> raise(lane, base, tick))) {
            remove();
            return;
        }
        Location center = wall.center();
        if (tick % 6 == 1) center.getWorld().playSound(center, Sound.BLOCK_STONE_BREAK, .9f, .52f);
    }

    private boolean supports(Block floor) {
        if (first.liveRaisedCell(floor) || second.liveRaisedCell(floor)) return true;
        TempBlock layer = TempBlock.get(floor);
        if (layer != null) return layer.isExposed() && EarthLayers.settledSource(floor);
        return !TempBlock.owns(floor) && !TempBlock.hasRecoveryRecord(floor)
                && (!EarthAbility.isEarthRevertOn() || !EarthAbility.getMovedEarth().containsKey(floor));
    }

    private boolean raise(int lane, Location base, int tick) {
        Location under = base.clone().subtract(0, .24, 0);
        if (!wall.allowed(under)) return false;
        Block floor = under.getBlock();
        if (!floor.getType().isSolid() || !EarthAbility.isEarthbendable(player, getName(), floor)
                || !solo() && !EarthAbility.isEarthbendable(partner(), getName(), floor)
                || !supports(floor)) return false;
        var terrain = floor.getBlockData();
        Material stone = terrain.getMaterial();
        Slab slab = FRONT[lane + FRONT.length / 2];
        float rise = Math.min(.55f + tick * .32f, lane % 2 == 0 ? 2.75f : 2.3f);
        float height = Math.clamp(rise - .055f * Math.abs(lane), .55f, slab.crest());
        Location chest = base.clone().add(0, height / 2, 0);
        Shape shape = new Shape(wall.motion(1), slab, height);
        double crest = height / 2 + shape.extentY();
        if (!wall.column(lane, base, terrain, (float) crest, slab.depth(), slab.lean(), height)) return false;
        if (reactAt(chest, ElementalPart.earth(stone, ElementalPart.State.LAUNCHED), wall.motion(SPEED))
                || isRemoved()) return false;
        base.getWorld().spawnParticle(Particle.BLOCK, base, 5, .42, .24, .38, .06, terrain);
        carry(player, base, crest);
        if (!solo()) carry(partner(), base, crest);
        for (var entity : base.getWorld().getNearbyEntities(shape.bounds(chest), GeneralMethods.getContactFilter(this))) {
            if (isRemoved() || moved.size() >= 24) break;
            if (!(entity instanceof LivingEntity victim) || moved.contains(victim.getUniqueId())
                    || !shape.touches(chest, victim.getBoundingBox()) || !wall.reaches(chest, victim)) continue;
            Location before = victim.getLocation();
            moved.add(victim.getUniqueId());
            GeneralMethods.trySetVelocity(this, victim, wall.motion(.68).setY(.22),
                    (actual, push) -> actual == victim && enemy(victim) && safe(victim, before, push));
        }
        return !isRemoved();
    }

    // Half-edges of TeamFront's 1.03-wide display after yaw and lean.
    private static final class Shape {
        private final Vector across, up, deep;

        Shape(Vector forward, Slab slab, float height) {
            double c = Math.cos(slab.lean()), s = Math.sin(slab.lean());
            across = new Vector(forward.getZ(), 0, -forward.getX()).multiply(.515);
            up = forward.clone().multiply(s).setY(c).multiply(height / 2);
            deep = forward.clone().multiply(c).setY(-s).multiply(slab.depth() / 2);
        }

        double extentY() { return up.getY() - deep.getY(); }

        BoundingBox bounds(Location center) {
            return BoundingBox.of(center,
                    Math.abs(across.getX()) + Math.abs(up.getX()) + Math.abs(deep.getX()), extentY(),
                    Math.abs(across.getZ()) + Math.abs(up.getZ()) + Math.abs(deep.getZ()));
        }

        // The nearby query checks the three world axes. Check the slab faces and edge
        // cross products as well so empty corners of a tilted pillar cannot shove anyone.
        boolean touches(Location center, BoundingBox body) {
            Vector delta = body.getCenter().subtract(center.toVector());
            Vector half = body.getMax().subtract(body.getMin()).multiply(.5);
            for (Vector edge : new Vector[]{across, up, deep}) {
                double x = edge.getX(), y = edge.getY(), z = edge.getZ();
                if (separate(delta, half, edge) || separate(delta, half, new Vector(0, z, -y))
                        || separate(delta, half, new Vector(-z, 0, x))
                        || separate(delta, half, new Vector(y, -x, 0))) return false;
            }
            return true;
        }

        private boolean separate(Vector delta, Vector half, Vector axis) {
            if (axis.lengthSquared() < 1e-12) return false;
            double radius = Math.abs(axis.dot(across)) + Math.abs(axis.dot(up)) + Math.abs(axis.dot(deep))
                    + Math.abs(axis.getX()) * half.getX() + Math.abs(axis.getY()) * half.getY()
                    + Math.abs(axis.getZ()) * half.getZ();
            return Math.abs(delta.dot(axis)) >= radius;
        }
    }

    private void carry(Player caster, Location base, double height) {
        if (moved.contains(caster.getUniqueId()) || caster.getWorld() != base.getWorld()
                || caster.isFlying() || caster.isGliding() || caster.isInsideVehicle()) return;
        Location feet = caster.getLocation();
        Vector offset = feet.toVector().subtract(base.toVector());
        double depth = offset.dot(wall.motion(1));
        double lateral = offset.clone().setY(0).lengthSquared() - depth * depth;
        if (depth < -2.6 || depth > 1 || lateral > .65 || offset.getY() < -.45 || offset.getY() > height + 1
                || !wall.clear(base.clone().add(0, .3, 0), feet.clone().add(0, .35, 0))) return;
        // Correct a little each tick. No teleports, flight grants or resets of pre-existing fall distance.
        Vector velocity = wall.motion(Math.clamp(SPEED - depth * .2, .12, .62))
                .setY(Math.clamp((height - offset.getY()) * .42, -.14, .44));
        moved.add(caster.getUniqueId());
        GeneralMethods.tryDirectMotion(this, caster, velocity,
                (actual, motion) -> actual == caster && maintained() && safe(caster, feet, motion));
    }

    private boolean safe(LivingEntity actor, Location before, Vector motion) {
        return actor.getWorld() == before.getWorld() && actor.getLocation().distanceSquared(before) < .000001
                && CastChecks.canMove(this, actor, motion)
                && AirMovementRoute.permitted(this, partner(), before, motion) && !isRemoved();
    }

    @Override protected void cleanup() {
        if (wall != null) wall.close();
    }

    @Override public Location getLocation() { return wall == null ? super.getLocation() : wall.center(); }
}
