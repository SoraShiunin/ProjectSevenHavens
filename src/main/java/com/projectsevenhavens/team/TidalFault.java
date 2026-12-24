package com.projectsevenhavens.team;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.Ripple;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** The incoming water opens the fissure at the struck crest, following its outward heading. */
public final class TidalFault extends CooperativeMove {
    private static final int RANGE = 12, HEIGHT = 3, INTERVAL = 2, WARNING = 3;
    private record Segment(Block ground, Material type, Location joint) {}
    private record Spray(TempBlock layer, int until) {}

    private final List<Segment> fault = new ArrayList<>();
    private final List<BlockDisplay> seams = new ArrayList<>();
    private final ArrayDeque<Spray> spray = new ArrayDeque<>();
    private final Set<UUID> hit = new HashSet<>();
    private Location crest, origin, front;
    private int floodTick;

    public TidalFault(Player player) {
        super(player);
    }

    private boolean allowed(Location at) {
        Player water = partner();
        return CastChecks.permitted(this, at) && (water == null || water == player
                || water.getWorld() == at.getWorld() && !RegionProtection.isRegionProtected(water, at, this))
                && !isRemoved() && BlockSource.loaded(at);
    }

    private boolean ground(Block block) {
        Location center = block.getLocation().add(.5, 1, .5);
        return allowed(block.getLocation()) && allowed(center) && !TempBlock.isTempBlock(block)
                && !TempBlock.hasRecoveryRecord(block) && EarthAbility.isEarthbendable(player, getName(), block)
                && GeneralMethods.collisionTop(block, center) == center.getY();
    }

    private boolean open(Location from, Location to) {
        Vector travel = to.toVector().subtract(from.toVector());
        return allowed(from) && allowed(to) && !GeneralMethods.checkDiagonalWall(from, travel)
                && AirMovementRoute.clear(this, partner(), from, travel, .025)
                && !AirShield.blocksAttack(this, from, to);
    }

    // A terrain Shockwave retracts its own columns on handoff. Only project that wave's exposed layers.
    private TempBlock ripple(Block cell) {
        TempBlock layer = TempBlock.get(cell);
        return layer != null && openerCast() instanceof Shockwave wave
                && layer.getAbility().orElse(null) instanceof Ripple column && column.belongsTo(wave)
                && layer.isExposed() ? layer : null;
    }

    private Material floor(Block support) {
        TempBlock moving = ripple(support);
        if (moving == null) return ground(support) ? support.getType() : null;
        Material type = moving.getState().getType();
        return allowed(support.getLocation()) && type.isSolid() && EarthAbility.isEarthbendable(type, true, true, false)
                ? type : null;
    }

    // The incoming shot releases its own head and tail after the handoff. Never borrow another layer.
    private boolean exposed(Block above) {
        TempBlock moving = ripple(above);
        if (moving != null) return moving.getState().getType().isAir()
                || BlockSource.groundCover(moving.getState().getType());
        TempBlock layer = TempBlock.get(above);
        if (layer != null) return above.getType() == Material.WATER && layer.isExposed()
                && finisherCast() != null && layer.getAbility().orElse(null) == finisherCast();
        return available(above);
    }

    private boolean available(Block cell) {
        return (cell.getType().isAir() || BlockSource.groundCover(cell.getType())
                && cell.isPassable() && !ElementalAbility.isWater(cell.getBlockData()))
                && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    // Reserve both halves together, but only fill the upper cell when the rising front reaches it.
    private TempBlock flood(Block cell, BlockData before) {
        if (!available(cell) || !before.equals(cell.getBlockData())) return null;
        TempBlock companion = null;
        if (before instanceof Bisected lower) {
            if (lower.getHalf() != Bisected.Half.BOTTOM || cell.getY() + 1 >= cell.getWorld().getMaxHeight()) return null;
            Block upper = cell.getRelative(0, 1, 0);
            if (!allowed(upper.getLocation()) || !available(upper) || upper.getType() != cell.getType()
                    || !(upper.getBlockData() instanceof Bisected top) || top.getHalf() != Bisected.Half.TOP
                    || !available(cell) || !before.equals(cell.getBlockData())) return null;
            companion = new TempBlock(upper, Material.AIR.createBlockData(), this).setBendableSource(false);
            if (!companion.isExposed() || isRemoved() || !available(cell) || !before.equals(cell.getBlockData())) {
                WaterSourceVolume.releaseLayer(companion);
                return null;
            }
        }
        TempBlock layer = new TempBlock(cell, Material.WATER.createBlockData(), this).setBendableSource(false);
        if (!layer.isExposed() || isRemoved() || companion != null && !companion.isExposed()) {
            WaterSourceVolume.releaseLayer(layer);
            WaterSourceVolume.releaseLayer(companion);
            return null;
        }
        // Retire bottom then top together, also on early cancellation.
        int until = floodTick + (companion == null ? 5 : 6);
        spray.addLast(new Spray(layer, until));
        if (companion != null) spray.addLast(new Spray(companion, until));
        return layer;
    }

    @Override protected boolean prepare() {
        crest = contact();
        if (!allowed(crest) || ripple(crest.getBlock()) != null || !exposed(crest.getBlock())) return false;
        origin = crest.clone();
        origin.setY(crest.getBlockY() + .035);
        if (openerCast() instanceof Shockwave wave && wave.movesTerrain()) {
            // Either phase of a two-block crest can leave a trace above the restored ground.
            for (int drop = 0; drop < 2; drop++) {
                Location below = origin.clone().subtract(0, 1, 0);
                if (!allowed(below) || !exposed(below.getBlock())) break;
                origin = below;
            }
        }
        if (origin.getBlockY() <= origin.getWorld().getMinHeight()) return false;
        Vector direction = openerDirection().setY(0);
        if (direction.lengthSquared() < .000001) return false;
        direction.normalize();
        Vector bend = new Vector(-direction.getZ(), 0, direction.getX()).multiply(.17);
        Location next = origin.clone(), previous = origin;
        for (int step = 0; step < RANGE; step++, next.add(direction)) {
            if (!allowed(next)) break;
            Block support = next.getBlock().getRelative(0, -1, 0);
            if (!fault.isEmpty() && support.equals(fault.getLast().ground())) continue;
            Location joint = support.getLocation().add(.5, 1.035, .5);
            if (fault.size() % 2 == 0) joint.add(bend);
            else joint.subtract(bend);
            Material type = floor(support);
            if (type == null || !exposed(next.getBlock())) break;
            if (ripple(previous.getBlock()) != null || ripple(joint.getBlock()) != null) {
                // Solid columns still occupy these cells. Recheck the real path before each reveal.
                Vector path = joint.toVector().subtract(previous.toVector());
                if (!AirMovementRoute.permitted(this, partner(), previous, path)
                        || AirShield.blocksAttack(this, previous, joint)) break;
            } else if (!open(previous, joint)) break;
            fault.add(new Segment(support, type, joint));
            previous = joint;
        }
        return fault.size() >= 2 && !isRemoved();
    }

    private boolean intact(int index) {
        Segment part = fault.get(index);
        Location from = index == 0 ? origin : fault.get(index - 1).joint();
        return ground(part.ground()) && part.ground().getType() == part.type() && open(from, part.joint())
                && (index >= seams.size() || seams.get(index).isValid());
    }

    // Keep the ground itself intact. Recheck each section before drawing and again as the water arrives.
    private boolean reveal() {
        int index = seams.size();
        if (index == fault.size()) return true;
        if (!intact(index)) return false;
        Segment part = fault.get(index);
        Location from = index == 0 ? origin : fault.get(index - 1).joint();
        Vector span = part.joint().toVector().subtract(from.toVector());
        Location middle = from.clone().add(span.clone().multiply(.5));
        if (!allowed(middle)) return false;
        float yaw = (float) Math.atan2(span.getX(), span.getZ());
        // Sample after Shockwave retracts so the seam and chips share the restored surface.
        BlockData surface = part.ground().getBlockData();
        BlockDisplay seam = DisplaySpawn.block(middle, display -> {
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setBlock(surface);
            MovingBlock.pose(display, .24f, .055f, (float) span.length() + .09f, new Quaternionf().rotationY(yaw));
        });
        if (!seam.isValid() || isRemoved()) { seam.remove(); return false; }
        seams.add(seam);
        front = part.joint();
        front.getWorld().spawnParticle(Particle.BLOCK, front, 8, .22, .1, .22, .05, surface);
        if (index % 3 == 0) front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, .55f, .65f);
        return true;
    }

    @Override protected boolean activate() {
        if (!open(arrival(), crest) || !AirMovementRoute.permitted(this, partner(), crest,
                origin.toVector().subtract(crest.toVector())) || AirShield.blocksAttack(this, crest, origin)) return false;
        front = crest;
        return true;
    }

    @Override protected void advance(int tick) {
        if (seams.isEmpty()) {
            if (!open(crest, origin)) { remove(); return; }
            Location water = arrival();
            if (!allowed(water)) { remove(); return; }
            water.getWorld().spawnParticle(Particle.SPLASH, water, 16, .25, .18, .25, .05);
        }
        if (!reveal()) { remove(); return; }
        while (!spray.isEmpty() && spray.getFirst().until() <= floodTick)
            WaterSourceVolume.releaseLayer(spray.removeFirst().layer());
        for (Spray cell : spray) {
            if (!cell.layer().isExposed() || !allowed(cell.layer().getBlock().getLocation())) { remove(); return; }
        }
        for (int i = 0; i < fault.size(); i++) {
            int age = floodTick - i * INTERVAL;
            if (age < 0 || age >= WARNING + HEIGHT) continue;
            if (!intact(i)) { remove(); return; }
            Segment part = fault.get(i);
            if (age == 0) {
                front = part.joint();
                front.getWorld().spawnParticle(Particle.SPLASH, front, 10, .3, .1, .3, .04);
            }
            if (age < WARNING) {
                Location seep = part.joint().clone().add(0, .12 * (age + 1), 0);
                seep.getWorld().spawnParticle(Particle.FALLING_WATER, seep, 4, .12, .04, .12, 0);
            } else if (!erupt(part, age - WARNING)) { remove(); return; }
        }
        if (++floodTick >= (fault.size() - 1) * INTERVAL + WARNING + HEIGHT && spray.isEmpty()) remove();
    }

    /** The rising front visits every vertical cell. Only an exposed, owned water block can hit. */
    private boolean erupt(Segment part, int height) {
        Location at = part.ground().getLocation().add(.5, 1.5 + height, .5);
        Location below = at.clone().subtract(0, height == 0 ? .45 : 1, 0);
        if (!open(below, at)) return false;
        Block cell = at.getBlock();
        TempBlock reserved = TempBlock.get(cell);
        BlockData original = cell.getBlockData();
        if (reserved == null ? !available(cell) : reserved.getAbility().orElse(null) != this
                || !reserved.isExposed() || !original.getMaterial().isAir()) return false;
        at.getWorld().spawnParticle(Particle.SPLASH, at, 12, .32, .35, .32, .06);
        if (height == 0) at.getWorld().playSound(at, Sound.ENTITY_PLAYER_SPLASH, .45f, 1.15f);
        Vector rise = new Vector(0, 1, 0);
        if (reactAt(at, ElementalPart.WATER_SHOT, rise) || !allowed(at)) return false;
        TempBlock layer = reserved == null ? flood(cell, original) : reserved;
        if (reserved != null && reserved.isExposed()) reserved.setType(Material.WATER.createBlockData());
        if (layer == null || !layer.isExposed() || cell.getType() != Material.WATER || isRemoved()) return false;
        layer.setCanSuffocate(false).surface(ElementalPart.WATER_SHOT, ignored -> remove());
        for (var entity : ProjectileContact.inBlock(this, cell, .5)) {
            if (isRemoved() || hit.size() >= 16) break;
            if (!(entity instanceof LivingEntity victim) || hit.contains(victim.getUniqueId()) || !enemy(victim)) continue;
            Location center = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
            if (!allowed(center) || !SurfaceMark.clear(this, at, center)
                    || AirShield.blocksAttack(this, at, center)) continue;
            if (!layer.isExposed() || isRemoved()) return false;
            Location before = victim.getLocation();
            if (!DamageHandler.damageEntityConfirmed(victim, 4, this)) continue;
            hit.add(victim.getUniqueId());
            if (!layer.isExposed() || isRemoved()) return false;
            GeneralMethods.trySetVelocity(this, victim, new Vector(0, .85, 0), (actual, velocity) ->
                    actual == victim && !isRemoved() && enemy(victim) && victim.getWorld() == before.getWorld()
                            && victim.getLocation().distanceSquared(before) < .000001 && layer.isExposed()
                            && CastChecks.canMove(this, victim, velocity)
                            && AirMovementRoute.permitted(this, partner(), before, velocity));
        }
        return !isRemoved();
    }

    @Override protected void cleanup() {
        while (!spray.isEmpty()) WaterSourceVolume.releaseLayer(spray.removeFirst().layer());
        seams.forEach(BlockDisplay::remove);
        seams.clear();
    }

    @Override public Location getLocation() {
        return front != null ? front.clone() : player != null ? player.getLocation() : null;
    }
}
