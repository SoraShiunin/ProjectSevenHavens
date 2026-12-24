package com.projectsevenhavens.earthbending;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Travel to the visibly hit body zone or boulder. The magnet can move only those actual recipients. */
public final class MetalStrips extends MetalVolley {
    private final Map<UUID, MetalBands> marks = new LinkedHashMap<>();
    private final Map<EarthSmash, MetalModel> boulders = new LinkedHashMap<>();
    private long nextShot;
    private long lastInput;
    private boolean focusedHold;
    private MetalBands retrieval;
    private long retrieveUntil;
    private boolean arriving;
    private double range;
    private int duration;

    public MetalStrips(Player player) {
        super(player);
        focusedHold = player.isSneaking() && player.getCurrentInput().isBackward();
        range = Math.clamp(Wilds.number(this, "range", 16), 1, 64);
        duration = Math.clamp(Wilds.ticks(this, "strip-time", 200), 1, 1200);
        firstShot(this::fire);
    }

    public static void punch(Player player) {
        MetalStrips existing = getAbility(player, MetalStrips.class);
        if (existing == null) new MetalStrips(player);
        else existing.input(existing::fire);
    }

    private boolean fire() {
        if (shots.size() >= 12 || getRunningTicks() < nextShot) return false;
        MetalSupply supply = MetalSupply.strip(player, Math.clamp(Wilds.ticks(this, "armor-wear", 10), 1, 100));
        if (supply == null || !CastChecks.active(this)) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!launch(List.of(new Strip(eye)), supply, !paid, Wilds.number(this, "shot-cost", 1.6))) return false;
        lastInput = getRunningTicks();
        nextShot = lastInput + Math.clamp(Wilds.ticks(this, "shot-cooldown", 3), 0, 1200);
        eye.getWorld().playSound(eye, Sound.BLOCK_ANVIL_HIT, .25f, 1.5f);
        return true;
    }

    private final class Strip extends Head {
        private final boolean bindStone;

        Strip(Location eye) {
            super(eye, eye.getDirection(), MetalStrips.this.range,
                    Math.clamp(Wilds.number(MetalStrips.this, "speed", .9), .05, 3), Material.IRON_BLOCK, 1);
            bindStone = player.isSneaking();
        }

        @Override void draw(Location anchor) {
            if (!model.piece(0, anchor, material, direction, .07, .16, .5)) chips(2);
        }

        @Override boolean eligible(Entity entity) { return MetalStrips.this.eligible(entity); }

        @Override boolean hit(Entity target) {
            MetalBands existing = marks.get(target.getUniqueId());
            if (existing == null && marks.size() >= 16) return false;
            MetalBands bands = existing == null ? new MetalBands(MetalStrips.this, target) : existing;
            if (bands.add(at, duration) && live()) {
                marks.put(target.getUniqueId(), bands);
                chips(4);
            } else if (existing == null) bands.close();
            return false;
        }

        @Override void blocked(Location point) {
            if (bindStone && player.isSneaking() && boulders.size() < 8) bindBoulder(point);
            chips(4);
        }
    }

    boolean eligible(Entity target) {
        if (target == player || target.getWorld() != player.getWorld() || !target.isValid() || target.isDead()
                || target.hasMetadata("BendingMovementImmunity") || target.isInsideVehicle()
                || target.getLocation().distanceSquared(player.getLocation()) > (range + 8) * (range + 8)
                || !CastChecks.permitted(this, middle(target))) return false;
        if (target instanceof LivingEntity living) return !(living instanceof ArmorStand)
                && !MovementHandler.isStopped(living) && Wilds.hostile(this, living)
                && (!(target instanceof Player) || !Extraction.hasPending(target.getUniqueId()));
        if (target instanceof Item item && (TempArmor.isBorrowed(item.getItemStack()) || item.getPickupDelay() >= 32767
                || item.getOwner() != null && !item.getOwner().equals(player.getUniqueId()))) return false;
        return (target instanceof Item || target instanceof FallingBlock) && PhysicalObjects.loose(target);
    }

    private static Location middle(Entity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    /** Only the first obstructing, exposed EarthSmash cell can take a strip. No nearby terrain search. */
    private void bindBoulder(Location point) {
        BoundingBox tip = BoundingBox.of(point.toVector(), getCollisionRadius(), getCollisionRadius(), getCollisionRadius());
        double radius = Math.clamp(Wilds.number(this, "block-radius", 1.35), 0, 2);
        EarthSmash hit = null;
        for (int x = Location.locToBlock(tip.getMinX()); x <= Location.locToBlock(tip.getMaxX()); x++) {
            for (int y = Location.locToBlock(tip.getMinY()); y <= Location.locToBlock(tip.getMaxY()); y++) {
                for (int z = Location.locToBlock(tip.getMinZ()); z <= Location.locToBlock(tip.getMaxZ()); z++) {
                    Location center = new Location(point.getWorld(), x + .5, y + .5, z + .5);
                    if (!CastChecks.permitted(this, center)) return;
                    var cell = center.getBlock();
                    if (!cell.getCollisionShape().overlaps(tip.clone().shift(-x, -y, -z))) continue;
                    TempBlock layer = TempBlock.get(cell);
                    if (layer == null || !layer.isExposed() || !(layer.getAbility().orElse(null) instanceof EarthSmash smash)
                            || !smash.getAffectedBlocks().contains(layer) || hit != null && hit != smash
                            || point.distanceSquared(center) > radius * radius) return;
                    hit = smash;
                }
            }
        }
        if (hit != null && available(hit)) boulders.computeIfAbsent(hit, ignored -> new MetalModel(this, 4));
    }

    private boolean available(EarthSmash smash) {
        if (!CastChecks.active(this) || !CastChecks.active(smash) || smash.getLocation() == null
                || !CastChecks.permitted(this, smash.getLocation()) || smash.getAffectedBlocks().isEmpty()
                || smash.getLocation().distanceSquared(player.getEyeLocation()) > 32 * 32
                || smash.getPlayer() != player && !Wilds.hostile(this, smash.getPlayer())) return false;
        for (TempBlock piece : List.copyOf(smash.getAffectedBlocks())) {
            if (!CastChecks.permitted(this, piece.getLocation()) || !piece.isExposed()
                    || piece.getAbility().orElse(null) != smash) return false;
        }
        return !isRemoved() && !smash.isRemoved();
    }

    public void releaseBoulders() {
        for (EarthSmash smash : List.copyOf(boulders.keySet())) {
            MetalModel ring = boulders.remove(smash);
            if (ring == null) continue;
            ring.close();
            if (!CastChecks.maintain(this, true) || !available(smash)) continue;
            Location at = smash.getLocation().clone();
            if (!mayBreak(smash, at) || !available(smash) || !at.equals(smash.getLocation())) continue;
            // EarthSmash owns both the drawn pieces and the delayed recovery of its spent sources.
            Material material = smash.debrisMaterial();
            smash.remove();
            if (BlockSource.loaded(at)) {
                at.getWorld().spawnParticle(Particle.BLOCK, at, 20, .7, .7, .7, 0, Material.STONE.createBlockData());
                at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .9f, .8f);
                if (!isRemoved() && !AirShield.blocksAttack(this, at))
                    ExplosionDebris.burst(this, at, material);
            }
        }
    }

    void beginPull() {
        endPull();
        focusedHold = player.getCurrentInput().isBackward();
        if (!focusedHold || !CastChecks.maintain(this, true)) return;
        Location eye = GeneralMethods.getBendingEye(player);
        double nearest = 36;
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (!(bands.target instanceof Item) || !bands.valid()) continue;
            Location center = middle(bands.target);
            if (eye.distanceSquared(center) > 36 || !SourceExit.clear(this, eye, center, .04)) continue;
            var hit = bands.target.getBoundingBox().expand(.08).rayTrace(eye.toVector(), eye.getDirection(), 6);
            if (hit == null) continue;
            double distance = hit.getHitPosition().distanceSquared(eye.toVector());
            if (distance > nearest) continue;
            nearest = distance;
            retrieval = bands;
        }
        retrieveUntil = getRunningTicks() + 20;
    }

    void interruptFocus() {
        // Keep the hold reserved even when it misses or is interrupted. Never switch to the group pull.
        retrieval = null;
        arriving = false;
    }

    void endPull() {
        interruptFocus();
        focusedHold = false;
    }

    private boolean retrieve() {
        MetalBands mark = retrieval;
        if (mark == null || !mark.valid() || marks.get(mark.target.getUniqueId()) != mark) return false;
        Entity item = mark.target;
        Location start = middle(item), eye = GeneralMethods.getBendingEye(player);
        if (!SourceExit.clear(this, eye, start, .04)) return false;
        Vector approach = middle(player).toVector().subtract(start.toVector());
        double length = approach.length();
        if (arriving) {
            // End the last pull before ordinary item drag can carry it into the player's inventory.
            if (length <= 1.65 && item.getVelocity().dot(approach) > 0) {
                GeneralMethods.trySetVelocity(this, item, new Vector(), (actual, adjusted) ->
                        actual == item && adjusted.lengthSquared() == 0 && retrieval == mark && mark.valid()
                                && CastChecks.canMove(this, item, adjusted));
            }
            return false;
        }
        if (getRunningTicks() >= retrieveUntil || length <= 1.5 || length > 6.5) return false;
        double speed = Math.clamp(Wilds.number(this, "magnet-speed", .65), 0, 2);
        if (speed <= 0) return false;
        Vector unit = approach.multiply(1 / length);
        Location stop = start.clone().add(unit.clone().multiply(length - 1.5));
        Vector pull = unit.clone().multiply(Math.min(speed, length - 1.5));
        if (!SourceExit.clear(this, start, stop, .05) || !CastChecks.canMove(this, item, pull)
                || !GeneralMethods.trySetVelocity(this, item, pull.clone(), (actual, adjusted) ->
                    actual == item && adjusted.equals(pull) && retrieval == mark && mark.valid()
                    && start.distanceSquared(middle(item)) < .000001 && CastChecks.maintain(this, true)
                    && SourceExit.clear(this, GeneralMethods.getBendingEye(player), start, .04)
                    && CastChecks.canMove(this, item, adjusted)
                    && Stamina.spendAmount(this, Wilds.number(this, "magnet-cost", .04)))) return false;
        arriving = length - 1.5 <= speed + .001;
        lastInput = getRunningTicks();
        for (double d = .05; d < Math.min(1.25, length - 1.5); d += .28) {
            Location spark = start.clone().add(unit.clone().multiply(d));
            spark.getWorld().spawnParticle(Particle.CRIT, spark, 1, .015, .015, .015, .001);
        }
        return true;
    }

    private void magnetize() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        double reach = Math.clamp(Wilds.number(this, "magnet-range", 12), 0, 24);
        double radius = Math.clamp(Wilds.number(this, "magnet-radius", 6), 0, 24);
        double speed = Math.clamp(Wilds.number(this, "magnet-speed", .65), 0, 2);
        if (reach <= 0 || radius <= 0 || speed <= 0) return;
        Entity selected = null;
        Location destination = null;
        double nearest = reach * reach;
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (!bands.valid()) continue;
            Entity target = bands.target;
            Location center = middle(target);
            Vector delta = center.toVector().subtract(eye.toVector());
            double along = delta.dot(aim);
            double width = Math.max(.7, target.getWidth() / 2);
            if (along <= 0 || delta.lengthSquared() > nearest || delta.lengthSquared() - along * along >= width * width
                    || !SourceExit.clear(this, eye, center, .1)) continue;
            selected = target;
            destination = center;
            nearest = delta.lengthSquared();
        }
        if (destination == null) {
            var block = BlockSource.aimed(player, reach);
            destination = block == null ? eye.clone().add(aim.multiply(reach)) : block.getLocation().add(.5, 1.5, .5);
            if (!SourceExit.clear(this, eye, destination, .05)) return;
        }
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (!bands.valid() || bands.target == selected) continue;
            Entity target = bands.target;
            Location from = middle(target);
            Vector pull = destination.toVector().subtract(from.toVector());
            double distance = pull.length();
            if (distance < .01 || distance > radius || !SourceExit.clear(this, eye, from, .05)
                    || !SourceExit.clear(this, from, destination, .05)) continue;
            if (distance > speed) pull.multiply(speed / distance);
            if (!CastChecks.canMove(this, target, pull)) continue;
            GeneralMethods.trySetVelocity(this, target, pull, (actual, changed) -> actual == target
                    && changed.lengthSquared() > 0 && changed.lengthSquared() <= speed * speed + 1e-6
                    && bands.valid() && from.distanceSquared(middle(target)) < 1e-6
                    && CastChecks.canMove(this, target, changed) && CastChecks.active(this)
                    && Stamina.spendAmount(this, Wilds.number(this, "magnet-cost", .04)));
        }
    }

    @Override boolean advance() {
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (bands.valid()) bands.update();
            else if (marks.remove(bands.target.getUniqueId(), bands)) bands.close();
        }
        if (!player.isSneaking()) {
            endPull();
            releaseBoulders();
        }
        for (EarthSmash smash : List.copyOf(boulders.keySet())) {
            MetalModel ring = boulders.get(smash);
            if (ring == null) continue;
            if (!available(smash)) {
                boulders.remove(smash);
                ring.close();
            } else {
                Location center = smash.getLocation().getBlock().getLocation().add(.5, .5, .5);
                MetalBands.ring(ring, center, 3.08);
            }
        }
        if (focusedHold) {
            if (!CastChecks.maintain(this, true) || !retrieve()) interruptFocus();
        } else if (player.isSneaking() && !marks.isEmpty() && CastChecks.maintain(this, true)) {
            magnetize();
            lastInput = getRunningTicks();
        }
        return !shots.isEmpty() || !marks.isEmpty() || !boulders.isEmpty() || getRunningTicks() - lastInput < 40;
    }

    @Override void finish() {
        for (MetalBands bands : marks.values()) bands.close();
        marks.clear();
        for (MetalModel ring : boulders.values()) ring.close();
        boulders.clear();
        if (paid && getCooldown() > 0) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "MetalStrips"; }
    @Override public double getCollisionRadius() { return .035; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 3000); }
}
