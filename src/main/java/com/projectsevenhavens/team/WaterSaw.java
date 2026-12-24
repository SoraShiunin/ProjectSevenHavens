package com.projectsevenhavens.team;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterPace;

/** A narrow jet fed at the point where two streams meet. The second bender directs it. */
public final class WaterSaw extends CooperativeMove {
    private static final int MAX_REACH = 18;
    private static final int MAX_SPANS = MAX_REACH / 2;
    // Reserve three of the original 27 pieces for the incoming stream.
    private final BeamRope jet = new BeamRope(this, MAX_SPANS - 1, null);
    private final BeamRope intake = new BeamRope(this, 1, null);
    private final SawSupply supply = new SawSupply(this);
    private boolean primed;
    private float yaw;
    private Location nozzle, tip, bladeRoot;
    private double reach;
    private int cuts;

    public WaterSaw(Player player) { super(player); }

    private boolean permitted(Location at) {
        return CastChecks.permitted(this, at) && (solo() || !RegionProtection.isRegionProtected(partner(), at, this))
                && !isRemoved();
    }

    @Override protected boolean prepare() {
        nozzle = contact();
        tip = nozzle.clone();
        return open();
    }

    private boolean open() {
        return permitted(nozzle) && nozzle.getBlock().isPassable() && nozzle.getBlock().getType() != Material.LAVA
                && player.getLocation().distanceSquared(nozzle) <= 24 * 24
                && partner().getLocation().distanceSquared(nozzle) <= 24 * 24 && !AirShield.blocksAttack(this, nozzle);
    }

    @Override protected boolean activate() {
        Location end = arrival();
        return open() && permitted(end) && !AirShield.blocksAttack(this, end, nozzle)
                && AirMovementRoute.clear(this, partner(), end, nozzle.toVector().subtract(end.toVector()), .025)
                && supply.start(nozzle);
    }

    @Override protected void advance(int tick) {
        if (tick > 120 || !open() || !supply.sustain(nozzle, tick)) { remove(); return; }
        drawIntake(tick);
        if (!primed || isRemoved()) return;
        Location aim = BlockSource.projectileAim(partner(), 24, .5,
                target -> !(target instanceof ArmorStand) && enemy(target));
        if (aim == null || aim.getWorld() != nozzle.getWorld() || isRemoved()) { remove(); return; }
        if (tick % 16 == 1) WaterAbility.playWaterbendingSound(nozzle);
        if (tick % 4 == 1) nozzle.getWorld().spawnParticle(Particle.SPLASH, nozzle, 3, .09, .09, .09, .02);
        Vector line = aim.toVector().subtract(nozzle.toVector());
        // Steering and extending share one travel budget. Still trace from the nozzle for obstructions.
        if (line.lengthSquared() > MAX_REACH * MAX_REACH) line.normalize().multiply(MAX_REACH);
        Vector previous = tip.toVector().subtract(nozzle.toVector());
        Vector change = line.clone().subtract(previous);
        double speed = WaterPace.ATTACK.scale(1.5);
        if (change.lengthSquared() > speed * speed) line = previous.add(change.normalize().multiply(speed));
        reach = line.length();
        tip = nozzle.clone();
        if (reach < .001) { jet.clear(); return; }
        int samples = (int) Math.ceil(reach / .32);
        Vector step = line.normalize().multiply(reach / samples);
        for (int i = 0; i < samples; i++) {
            Location next = tip.clone().add(step);
            if (!permitted(next) || GeneralMethods.crossesClosedCorner(tip, next)
                    || !AirMovementRoute.permitted(this, partner(), tip, step) || AirShield.blocksAttack(this, tip, next)) break;
            if (!AirMovementRoute.clear(this, partner(), tip, step, .015)) {
                // A grazing collision or protected corner stops the jet without cutting behind it.
                Vector unit = step.clone().normalize();
                Location probe = next.clone().add(unit.clone().multiply(.016));
                if (!permitted(probe) || GeneralMethods.crossesClosedCorner(tip, probe)
                        || AirShield.blocksAttack(this, tip, probe)) break;
                var hit = tip.getWorld().rayTraceBlocks(tip, unit, step.length() + .016,
                        FluidCollisionMode.NEVER, true);
                if (hit != null && hit.getHitBlock() != null) {
                    double gap = hit.getHitPosition().distance(tip.toVector()) - .016;
                    if (gap > 0) {
                        Vector approach = unit.multiply(gap);
                        if (!AirMovementRoute.clear(this, partner(), tip, approach, .015)) break;
                        tip.add(approach);
                    }
                    if (tick % 5 == 0 && cuts < 16) cut(hit.getHitBlock());
                }
                break;
            }
            if (next.getBlock().getType() == Material.LAVA
                    || ContactFields.intercept(this, next, ElementalPart.WATER_SHOT, step) || isRemoved()) break;
            tip = next;
        }
        if (isRemoved()) return;
        reach = tip.distance(nozzle);
        drawJet(tick);
        if (isRemoved()) return;
        if (tick % 3 == 1) tip.getWorld().spawnParticle(Particle.SPLASH, tip, 3, .11, .11, .11, .02);
        if (tick % 10 == 0 && reach > 0) strike();
    }

    private void drawIntake(int tick) {
        Location start = supply.origin();
        Vector path = nozzle.toVector().subtract(start.toVector());
        double distance = path.length();
        if (distance < .001) {
            intake.clear();
            primed = true;
            return;
        }
        // Fill once before the blade extends. Successive draws keep the line pressurized.
        double filled = primed ? distance : Math.min(distance, WaterPace.ATTACK.scale(1.5) * tick);
        primed = filled >= distance;
        path.multiply(1 / distance);
        Quaternionf frame = new Quaternionf().rotationTo(0, 0, 1,
                (float) path.getX(), (float) path.getY(), (float) path.getZ());
        intake.begin();
        Location from = start;
        for (int i = 0; i < 3 && !isRemoved(); i++) {
            Location to = start.clone().add(path.clone().multiply(filled * (i + 1) / 3));
            // A pressure pulse runs from the pool to the nozzle without a second strand.
            float width = .155f - .023f * i + .037f * (float) Math.cos((tick - i * 3) * Math.PI / 6);
            intake.ribbon(from, to, Material.BLUE_ICE, width, width, frame);
            from = to;
        }
        intake.end();
    }

    private void drawJet(int tick) {
        if (reach < .001) { jet.clear(); return; }
        int spans = Math.min(MAX_SPANS - 1, (int) Math.ceil(reach / 2));
        int links = spans / 2;
        int teeth = spans * 3 - links - 1;
        double blade = links == 0 ? reach : Math.min(reach * .78, teeth * .34 + .45);
        double feed = reach - blade;
        Vector axis = tip.toVector().subtract(nozzle.toVector()).normalize();
        double horizontal = Math.hypot(axis.getX(), axis.getZ());
        if (horizontal > .001) yaw = (float) Math.atan2(axis.getX(), axis.getZ());
        Quaternionf frame = new Quaternionf().rotationY(yaw).rotateX((float) -Math.atan2(axis.getY(), horizontal));
        Vector up = new Vector(-Math.sin(yaw) * axis.getY(), horizontal, -Math.cos(yaw) * axis.getY());
        double stroke = Math.sin(tick * Math.PI / 6);
        jet.begin(spans);
        Location root = nozzle;
        double lift = 0;
        for (int i = 1; i <= links && !isRemoved(); i++) {
            double t = (double) i / links;
            double nextLift = .085 * Math.sin(Math.PI * t) * Math.sin(tick * Math.PI / 6 - t * Math.PI);
            Location end = nozzle.clone().add(axis.clone().multiply(feed * t)).add(up.clone().multiply(nextLift));
            float bend = (float) Math.atan2(nextLift - lift, feed / links);
            jet.ribbon(root, end, Material.BLUE_ICE, .09f, .09f, new Quaternionf(frame).rotateX(-bend));
            root = end;
            lift = nextLift;
        }
        if (isRemoved()) return;
        bladeRoot = root;
        Vector back = up.clone().multiply(.05);
        jet.ribbon(root.clone().add(back), tip.clone().add(back), Material.BLUE_ICE, .085f, .16f, frame);

        // Half-bury diamonds in the spine. All teeth slide together, reversing every six ticks.
        // Reserve room at both ends so the stroke never overruns the traced contact.
        double scale = Math.min(1, blade / (teeth * .34 + .45));
        double margin = .395 * scale;
        Quaternionf tooth = new Quaternionf(frame).rotateX((float) (Math.PI / 4));
        Vector half = axis.clone().subtract(up).multiply(.075 * scale);
        for (int i = 0; i < teeth && !isRemoved(); i++) {
            double along = margin + (blade - 2 * margin) * i / (teeth - 1) + .24 * scale * stroke;
            Location at = root.clone().add(axis.clone().multiply(along)).subtract(up.clone().multiply(.044 * scale));
            jet.ribbon(at.clone().subtract(half), at.add(half), Material.PACKED_ICE, .075f, (float) (.21 * scale), tooth);
        }
        jet.end();
    }

    @Override protected void cleanup() {
        if (supply != null) supply.close();
        if (intake != null) intake.close();
        if (jet != null) jet.close();
    }

    private void strike() {
        for (var body : ProjectileContact.between(this, bladeRoot, tip, .16)) {
            if (!(body instanceof LivingEntity target) || target instanceof ArmorStand || !enemy(target)) continue;
            Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            if (!permitted(center) || !SurfaceMark.clear(this, nozzle, center)
                    || AirShield.blocksAttack(this, nozzle, center) || isRemoved()) continue;
            DamageHandler.damageEntityConfirmed(target, 3, this);
            break;
        }
    }

    private boolean editable(Block cell) {
        // Restrict excavation to simple terrain, away from occupants and unstable cover.
        if (!permitted(cell.getLocation().add(.5, .5, .5)) || !PermanentTerrain.available(this, cell)) return false;
        switch (cell.getType()) {
            case DIRT, GRASS_BLOCK, COARSE_DIRT, STONE, COBBLESTONE, ANDESITE, DIORITE, GRANITE,
                    DEEPSLATE, TUFF, CLAY, SANDSTONE, RED_SANDSTONE, TERRACOTTA, PACKED_ICE, SNOW_BLOCK -> {}
            default -> { return false; }
        }
        if (cell.getY() + 1 >= cell.getWorld().getMaxHeight()) return false;
        Block above = cell.getRelative(BlockFace.UP);
        if (above.getType().hasGravity() || !above.getType().isAir() && (above.isPassable() || above.isLiquid())) return false;
        return cell.getWorld().getNearbyEntities(BoundingBox.of(cell).expand(0, 0, 0, 0, 1, 0),
                entity -> entity instanceof LivingEntity).isEmpty();
    }

    private boolean allowed(Block cell, Player actor) {
        var event = new BlockBreakEvent(cell, actor);
        event.setDropItems(false);
        event.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && maintained();
    }

    private void cut(Block cell) {
        Location center = cell.getLocation().add(.5, .5, .5);
        if (!permitted(center) || AirShield.blocksAttack(this, tip, center)) return;
        var before = cell.getBlockData();
        TempBlock layer = TempBlock.get(cell);
        if (layer != null) {
            // Only retire a published hostile wall through its owner. Never excavate its underlying state.
            var part = layer.surface();
            var owner = layer.getAbility().orElse(null);
            if (part.state() != ElementalPart.State.SETTLED || !(part == ElementalPart.ICE
                    || part.solidEarth() && Reaction.EARTH_FRACTURE.enabled())
                    || owner == null || owner.getPlayer() == null || !enemy(owner.getPlayer())
                    || !permitted(center) || TempBlock.get(cell) != layer || !layer.releaseSurface(part)) return;
        } else {
            if (!editable(cell) || !allowed(cell, player) || !editable(cell) || !before.equals(cell.getBlockData())
                    || !solo() && !allowed(cell, partner()) || !editable(cell) || !before.equals(cell.getBlockData())) return;
            var hole = new TempBlock(cell, Material.AIR.createBlockData(), TempBlock.terrainRecoveryTime(), this)
                    .setCanSuffocate(false);
            if (!hole.isExposed()) return;
        }
        cuts++;
        cell.getWorld().spawnParticle(Particle.BLOCK, tip, 12, .15, .15, .15, .04, before);
    }

    @Override public Location getLocation() { return tip == null ? super.getLocation() : tip.clone(); }
}
