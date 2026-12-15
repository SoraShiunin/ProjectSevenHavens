package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Four independent portions. A portion can leave the reserve exactly once, by guard or launch. */
public final class WaterRing extends WaterAbility implements ContactFields.Receiver {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Water.WaterRing.";
    private static final double ORBIT = 2.2;
    private static final double GUARD = ORBIT + .35;
    private static final org.bukkit.block.data.BlockData WATER = Material.WATER.createBlockData(data ->
            ((org.bukkit.block.data.Levelled) data).setLevel(1));
    private final Map<Block, TempBlock> cells = new HashMap<>(4);

    private final class Portion implements ContactFields.Receiver {
        final int side;
        Block anchor;
        BlockDisplay display;

        Portion(int side) { this.side = side; }
        Location point;
        Vector heading;
        double distance;
        boolean frozen;

        void hideIce() {
            if (display != null) display.remove();
            display = null;
        }

        @Override public ElementalPart material(CoreAbility cast, Location point) {
            return frozen ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
        }

        @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
            return !busy && shots.contains(this) && point != null && CastChecks.permitted(WaterRing.this, point)
                    && (frozen ? rule == Reaction.HEAT_THAWS_ICE : rule == Reaction.COLD_FREEZES_WATER && bPlayer.canIcebend());
        }

        @Override public boolean receive(Reaction rule, CoreAbility source, Location where) {
            if (!accepts(rule, source, where)) return false;
            frozen = rule == Reaction.COLD_FREEZES_WATER;
            render(this, 0);
            updateWater();
            return true;
        }
    }
    private final List<Portion> reserve = new ArrayList<>(4);
    private final List<Portion> shots = new ArrayList<>(4);
    private final Set<UUID> deflected = new HashSet<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute("IceDamage") private double iceDamage;
    private Location center;
    private WaterSourceVolume.Selection selected;
    private int duration, slot;
    private boolean frozen, paid, formed, busy;
    private long formedAt;
    private long fired = -1;

    public static void toggle(Player player) {
        WaterRing ring = getAbility(player, WaterRing.class);
        if (ring == null) new WaterRing(player);
        else ring.dismiss();
    }

    public WaterRing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 4500));
            duration = CastChecks.ticks(CONFIG + "Duration", 12000, 1200);
            reach = CastChecks.number(CONFIG + "SelectRange", 16, 1, 32);
            range = CastChecks.number(CONFIG + "Range", 18, 1, 48);
            speed = CastChecks.number(CONFIG + "Speed", 1.35, .2, 4);
            damage = CastChecks.number(CONFIG + "Damage", 2.5, 0, 100);
            iceDamage = CastChecks.number(CONFIG + "IceDamage", 3.5, 0, 100);
            slot = bPlayer.getCurrentSlot() + 1;
            center = chest();
            Block source = WaterSourceVolume.followUp(this, BlockSource.recentWater(player, reach, true),
                    reach, WaterSourceVolume.RING_UNITS);
            if (source == null) { WaterSourceVolume.missingSource(this, reach); return; }
            if (!WaterSourceVolume.canSelect(this, source, WaterSourceVolume.RING_UNITS)) return;
            selected = WaterSourceVolume.Selection.capture(source);
            start(false);
            if (CastChecks.active(this)) gather();
        });
    }

    private Location chest() { return player.getLocation().add(0, Math.min(1.05, player.getHeight() * .6), 0); }

    private void gather() {
        center = chest();
        Block source = selected.source();
        if (!CastChecks.maintain(this, true) || !CastChecks.bound(this, slot) || bPlayer.getCurrentSlot() + 1 != slot
                || !CastChecks.permitted(this, center) || !CastChecks.permitted(this, source.getLocation())
                || !selected.matches(source) || !isSource(player, source)
                || player.getEyeLocation().distanceSquared(source.getLocation().add(.5, .5, .5)) > reach * reach) {
            remove();
            return;
        }
        Location rim = nearRim(source);
        if (rim == null) { remove(); return; }
        var status = WaterIntake.step(this, source, rim);
        if (status == WaterIntake.Status.MOVING) return;
        if (status != WaterIntake.Status.ARRIVED || !selected.matches(source)) { remove(); return; }
        // The intake has cleared. Only now may the draw dry finite cells. Its transaction
        // rolls those cells back if the binding or the stamina check fails.
        boolean finite = WaterSourceVolume.isFinite(this, source);
        if (!WaterSourceVolume.draw(this, source, WaterSourceVolume.RING_UNITS,
                () -> (finite || selected.matches(source)) && CastChecks.bound(this, slot)
                        && CastChecks.pay(this))) { remove(); return; }
        if (!CastChecks.active(this)) return;
        paid = true;
        selected = null;
        bPlayer.addCooldown(this);
        if (!isRemoved()) playWaterbendingSound(source.getLocation());
        if (!com.projectsevenhavens.waterbending.plant.PlantRegrowth.drying(this)) form();
    }

    // Preview the unoccupied rim without creating a guard, a shot or any reserve water.
    private Location nearRim(Block source) {
        var taken = new HashSet<Block>(4);
        Location feet = player.getLocation();
        Location from = source.getLocation().add(.5, .92, .5);
        Location nearest = null;
        for (int side = 0; side < 4; side++) {
            Location point = liquidAnchor(feet, side, null, taken);
            if (point == null) return null;
            taken.add(point.getBlock());
            if (nearest == null || from.distanceSquared(point) < from.distanceSquared(nearest)) nearest = point;
        }
        return nearest;
    }

    private void form() {
        if (formed || !paid || isRemoved()) return;
        formed = true;
        formedAt = getRunningTicks();
        for (int i = 0; i < 4; i++) reserve.add(new Portion(i));
        if (!orbit()) { remove(); return; }
        publish();
    }

    private void publish() {
        updateWater();
        if (isRemoved()) return;
        ContactFields.forget(this);
        if (!reserve.isEmpty()) ContactFields.attach(this, this, List.of(center), GUARD);
        for (Portion shot : shots) ContactFields.attach(this, shot, List.of(shot.point), .48);
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        return reserve == null || reserve.isEmpty() ? ElementalPart.NONE : frozen ? ElementalPart.ICE_GUARD : ElementalPart.LIQUID_GUARD;
    }

    private boolean orbit() {
        center = chest();
        if (!frozen) {
            liquidOrbit();
            return !isRemoved();
        }
        int n = 0;
        for (Portion p : List.copyOf(reserve)) {
            double theta = getRunningTicks() * WaterPace.UTILITY.scale(.165) + 2 * Math.PI * n++ / reserve.size();
            Vector radial = new Vector(Math.cos(theta), .14 * Math.sin(2 * theta), Math.sin(theta));
            Location point = center.clone();
            for (double d = ORBIT; d >= .25; d -= .25) {
                Location candidate = point.clone().add(radial.clone().multiply(d));
                if (CastChecks.permitted(this, candidate) && GeneralMethods.projectileClear(candidate.getWorld(), candidate.toVector(), .19)
                        && BlockSource.clearAim(point, radial.clone().normalize(), d * radial.length(), null)) {
                    point = candidate;
                    break;
                }
            }
            if (isRemoved()) return false;
            p.point = point;
            render(p, theta);
        }
        return true;
    }

    // Real water changes in whole cells. Keep each guard on the same side of the rider and
    // move the spray instead of replacing all four blocks as the angle crosses a grid line.
    private void liquidOrbit() {
        var taken = new HashSet<Block>();
        Location feet = player.getLocation();
        for (Portion p : List.copyOf(reserve)) {
            if (isRemoved()) return;
            Location anchor = liquidAnchor(feet, p.side, p.anchor, taken);
            p.anchor = anchor == null ? null : anchor.getBlock();
            p.point = anchor == null ? center.clone() : anchor;
            if (p.anchor != null) taken.add(p.anchor);
            p.hideIce();
            double theta = getRunningTicks() * WaterPace.UTILITY.scale(.165) + Math.PI * .5 * p.side;
            var spray = center.clone().add(ORBIT * Math.cos(theta), .14 * Math.sin(2 * theta), ORBIT * Math.sin(theta));
            if (CastChecks.permitted(this, spray) && spray.getBlock().isPassable())
                spray.getWorld().spawnParticle(Particle.SPLASH, spray, 2, .11,.11,.11,.01);
        }
    }

    private static final int[] OFFSETS = {0, 1, -1, 2, -2};

    private Location liquidAnchor(Location feet, int side, Block previous, Set<Block> taken) {
        int y = Location.locToBlock(feet.getY() + .10) + 1;
        double radius = ORBIT + Math.max(0, player.getWidth() / 2 - .3);
        int dx = side == 0 ? 1 : side == 2 ? -1 : 0;
        int dz = side == 1 ? 1 : side == 3 ? -1 : 0;
        double x = feet.getX() + dx * radius, z = feet.getZ() + dz * radius;
        Location anchor = null;
        // Keep a valid cell while walking near a boundary, even when the ideal point jitters.
        if (previous != null && previous.getWorld() == feet.getWorld() && previous.getY() == y
                && Math.abs(previous.getX() + .5 - x) <= .8 && Math.abs(previous.getZ() + .5 - z) <= .8)
            anchor = waterPoint(previous.getX(), y, previous.getZ(), x, z, taken);
        for (int offset : OFFSETS) {
            if (anchor != null) break;
            // Slide around the near edge of a blocked side, keeping the route out of the wall.
            double along = offset == 0 ? radius : Math.abs(offset) == 1 ? 1.55 : .75;
            double ax = feet.getX() + dx * along - dz * Math.signum(offset) * 1.05;
            double az = feet.getZ() + dz * along + dx * Math.signum(offset) * 1.05;
            anchor = waterPoint(Location.locToBlock(ax), y, Location.locToBlock(az), ax, az, taken);
        }
        return anchor;
    }

    private Location waterPoint(int x, int y, int z, double desiredX, double desiredZ, Set<Block> taken) {
        Location point = new Location(center.getWorld(), Math.clamp(desiredX, x + .2, x + .8),
                Math.clamp(center.getY(), y + .2, y + .8), Math.clamp(desiredZ, z + .2, z + .8));
        if (!CastChecks.permitted(this, point)) return null;
        Block block = point.getBlock();
        if (taken.contains(block)) return null;
        TempBlock current = cells.get(block);
        // The stream can already occupy its destination cell on the last approach tick.
        if (!paid && current == null) {
            TempBlock incoming = TempBlock.get(block);
            if (incoming != null && incoming.getAbility().orElse(null) == this) current = incoming;
        }
        if (current != null ? !current.isExposed() : !block.getType().isAir()
                || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return null;
        Vector delta = point.toVector().subtract(center.toVector());
        if (delta.lengthSquared() > GUARD * GUARD || !empty(block)
                || !BlockSource.clearAim(center, delta.clone().normalize(), delta.length(), null)) return null;
        return point;
    }

    private static boolean empty(Block cell) {
        return cell.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(cell),
                entity -> entity instanceof LivingEntity).isEmpty();
    }

    // Liquid portions occupy real, non-source water. Diff the union of cells, so two crossing
    // portions cannot erase each other's water or bury a player edit under a new layer.
    private void updateWater() {
        Map<Block, ElementalPart> wanted = new HashMap<>(4);
        for (Portion p : reserve) requestWater(p, ElementalPart.LIQUID_GUARD, wanted);
        for (Portion p : shots) requestWater(p, ElementalPart.WATER_SHOT, wanted);
        // Install the next cells before releasing the trailing ones. Leave untouched layers in place.
        for (var entry : wanted.entrySet()) {
            Block block = entry.getKey();
            TempBlock current = cells.get(block);
            if (current != null && current.isExposed()) {
                current.surface(entry.getValue(), null);
                continue;
            }
            if (!CastChecks.permitted(this, block.getLocation()) || !block.getType().isAir()
                    || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) continue;
            TempBlock layer = new TempBlock(block, WATER, this).setBendableSource(false).surface(entry.getValue(), null);
            if (!isRemoved() && layer.isExposed()) cells.put(block, layer);
            else WaterSourceVolume.releaseLayer(layer);
        }
        for (var entry : List.copyOf(cells.entrySet())) {
            Block block = entry.getKey();
            TempBlock current = entry.getValue();
            if (wanted.containsKey(block) && current.isExposed()) continue;
            cells.remove(block);
            WaterSourceVolume.releaseLayer(current);
        }
    }

    private void requestWater(Portion p, ElementalPart part, Map<Block, ElementalPart> wanted) {
        if (p.frozen || p.point == null || !CastChecks.permitted(this, p.point)) return;
        Block block = p.point.getBlock();
        // Leave the caster's body, other players and existing terrain alone, even at a tight turn.
        if (!empty(block) || part == ElementalPart.LIQUID_GUARD && p.anchor == null) return;
        wanted.put(block, part);
    }

    private void render(Portion p, double theta) {
        boolean shot = p.heading != null;
        if (p.frozen) {
            boolean spawn = p.display == null || !p.display.isValid();
            boolean draw = displayMotion.due() || spawn;
            float depth = shot ? .72f : .54f;
            Quaternionf angle = null;
            if (draw) {
                angle = shot ? new Quaternionf().rotateY((float) Math.atan2(p.heading.getX(), p.heading.getZ()))
                        .rotateX((float) -Math.asin(Math.clamp(p.heading.getY(), -1, 1)))
                        : new Quaternionf().rotateY((float) -theta).rotateZ((float) (Math.sin(theta * 2) * .28));
                angle.rotateZ(.7854f);
                draw = displayMotion.pose(p.side, p.display, p.point, .25f, .25f, depth, angle);
            }
            if (spawn) p.display = MovingBlock.spawn(this, p.point, Material.BLUE_ICE.createBlockData(), .3f);
            else if (!MovingBlock.move(this, p.display, p.point, draw)) p.hideIce();
            if (draw && p.display != null) MovingBlock.pose(p.display, .25f, .25f, depth, angle);
        } else p.hideIce();
        if (!isRemoved()) p.point.getWorld().spawnParticle(p.frozen ? Particle.SNOWFLAKE : Particle.SPLASH, p.point, shot ? 5 : 2,
                .11,.11,.11,.01);
    }

    public static void punch(Player player) {
        WaterRing ring = getAbility(player, WaterRing.class);
        if (ring != null && !ring.busy) ring.launch();
    }

    private void launch() {
        if (fired == getRunningTicks() || reserve.isEmpty() || !CastChecks.maintain(this, true)
                || !CastChecks.bound(this, slot) || frozen && !bPlayer.canIcebend()) return;
        busy = true;
        try {
            Location aim = BlockSource.projectileAim(player, Math.clamp(range, 1, 48), .55, target -> CastChecks.enemy(this, target));
            if (aim == null || isRemoved() || reserve.isEmpty()) return;
            Portion p = nearest(aim);
            Vector delta = aim.toVector().subtract(p.point.toVector());
            if (delta.lengthSquared() < .001 || !CastChecks.permitted(this, p.point)
                    || !GeneralMethods.projectileClear(p.point.getWorld(), p.point.toVector(), .16) || !reserve.remove(p)) return;
            p.heading = delta.normalize();
            shots.add(p);
            fired = getRunningTicks();
            publish();
            if (p.frozen) playIcebendingSound(p.point);
            else playWaterbendingSound(p.point);
        } finally { busy = false; }
    }

    private Portion nearest(Location where) {
        Portion best = reserve.getFirst();
        for (Portion p : reserve) if (p.point.distanceSquared(where) < best.point.distanceSquared(where)) best = p;
        return best;
    }

    private boolean advance(Portion p) {
        double travel = Math.min(WaterPace.ATTACK.scale(Math.clamp(speed, .2, 4)), Math.clamp(range, 1, 48) - p.distance);
        int samples = (int) Math.ceil(travel / .18);
        for (int step = 0; step < samples; step++) {
            double stride = travel / samples;
            Location next = p.point.clone().add(p.heading.clone().multiply(stride));
            if (!CastChecks.permitted(this, next) || AirShield.blocksAttack(this, p.point, next) || isRemoved()) return false;
            var part = p.frozen ? ElementalPart.ICE_SHOT : ElementalPart.WATER_SHOT;
            if (!GeneralMethods.projectileClear(next.getWorld(), next.toVector(), .16)) return false;
            if (reactAt(next, part, p.heading)) return false;
            if (isRemoved() || !GeneralMethods.projectileClear(next.getWorld(), next.toVector(), .16)) return false;
            var impact = next.getWorld().rayTraceEntities(p.point, p.heading, stride, .24,
                    entity -> entity instanceof LivingEntity living && CastChecks.enemy(this, living));
            p.point = next;
            p.distance += stride;
            if (impact != null && impact.getHitEntity() instanceof LivingEntity target) {
                if (!isRemoved() && CastChecks.enemy(this, target))
                    DamageHandler.damageEntityConfirmed(target, Math.clamp(p.frozen ? iceDamage : damage, 0, 100), this);
                return false;
            }
        }
        if (samples <= 0) return false;
        render(p, 0);
        return true;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
        if (busy || reserve.isEmpty() || !CastChecks.bound(this, slot) || !CastChecks.maintain(this, false)) return false;
        return switch (rule) {
            case COLD_FREEZES_WATER -> !frozen && bPlayer.canIcebend();
            case HEAT_THAWS_ICE -> frozen;
            case WATER_INTERCEPTION -> true;
            default -> false;
        };
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location point) {
        if (reserve.isEmpty() || busy || isRemoved()) return false;
        if (rule == Reaction.WATER_INTERCEPTION) block(point);
        else {
            frozen = rule == Reaction.COLD_FREEZES_WATER;
            for (Portion p : reserve) p.frozen = frozen;
            if (!orbit()) return false;
            updateWater();
            if (frozen) playIcebendingSound(center);
            else playWaterbendingSound(center);
        }
        return true;
    }

    private void block(Location point) {
        Portion p = nearest(point);
        if (!reserve.remove(p)) return;
        p.hideIce();
        point.getWorld().spawnParticle(p.frozen ? Particle.SNOWFLAKE : Particle.SPLASH, point, 18, .24,.24,.24,.035);
        publish();
        if (reserve.isEmpty() && shots.isEmpty()) remove();
    }

    private void interceptObjects() {
        if (!Reaction.WATER_INTERCEPTION.enabled()) return;
        int budget = 32;
        for (var object : center.getWorld().getNearbyEntities(center, GUARD + 5, GUARD + 5, GUARD + 5, PhysicalObjects::missile)) {
            if (reserve.isEmpty() || isRemoved() || --budget < 0) return;
            if (!(object instanceof Projectile shot) || deflected.contains(shot.getUniqueId())
                    || !AirWallImpact.opposingProjectile(this, shot)) continue;
            Location at = shot.getLocation();
            Vector out = at.toVector().subtract(center.toVector());
            Vector travel = shot.getVelocity();
            double approach = -out.dot(travel);
            if (out.lengthSquared() < .001 || !(approach > 0) || !CastChecks.permitted(this, at)) continue;
            // A fast arrow can cross the guard and reach the player between server ticks.
            if (out.lengthSquared() > GUARD * GUARD) {
                double speed2 = travel.lengthSquared();
                if (speed2 > 25 || speed2 < .000001) continue;
                Vector closest = out.clone().add(travel.clone().multiply(Math.min(1, approach / speed2)));
                if (closest.lengthSquared() > GUARD * GUARD
                        || !CastChecks.canMove(this, shot, travel.clone().multiply(Math.min(1, approach / speed2)))) continue;
            }
            if (!BlockSource.clearAim(center, out.clone().normalize(), out.length(), null)) continue;
            busy = true;
            try {
                Vector redirect = out.normalize().multiply(.34).setY(.2);
                if (GeneralMethods.trySetVelocity(this, shot, redirect, (actual, velocity) ->
                        actual == shot && PhysicalObjects.missile(shot) && AirWallImpact.opposingProjectile(this, shot)
                        && CastChecks.permitted(this, at) && shot.getLocation().equals(at) && shot.getVelocity().equals(travel)
                        && !reserve.isEmpty() && CastChecks.active(this) && Reaction.WATER_INTERCEPTION.enabled()
                        && velocity.dot(redirect) > 0 && CastChecks.canMove(this, shot, velocity))) {
                    deflected.add(shot.getUniqueId());
                    block(at);
                }
            } finally { busy = false; }
        }
    }

    @Override public void progress() {
        if (!paid) { gather(); return; }
        if (!CastChecks.maintain(this, false) || !CastChecks.permitted(this, center)) { remove(); return; }
        if (!formed) { form(); return; }
        if (!reserve.isEmpty() && (!CastChecks.bound(this, slot) || getRunningTicks() - formedAt >= duration || frozen && !bPlayer.canIcebend())) dismiss();
        if (!reserve.isEmpty()) {
            if (!orbit()) { remove(); return; }
            interceptObjects();
        }
        for (Portion p : List.copyOf(shots)) if (!isRemoved() && !advance(p)) retire(p);
        if (reserve.isEmpty() && shots.isEmpty()) remove();
        else if (!isRemoved()) publish();
    }

    private void retire(Portion p) {
        if (shots.remove(p)) p.hideIce();
    }

    public void dismiss() {
        for (Portion p : reserve) p.hideIce();
        reserve.clear();
        if (shots.isEmpty()) remove();
        else publish();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (Portion p : reserve) p.hideIce();
            reserve.clear();
            for (Portion shot : List.copyOf(shots)) retire(shot);
            for (TempBlock cell : List.copyOf(cells.values())) WaterSourceVolume.releaseLayer(cell);
            cells.clear();
        }
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst()) return;
        for (Portion shot : List.copyOf(shots)) if (shot.point.equals(collision.getLocationFirst())) retire(shot);
        if (reserve.isEmpty() && shots.isEmpty()) remove();
        else publish();
    }

    @Override public ElementalPart elementAt(Location point) {
        if (shots != null) for (Portion p : shots) if (p.point.equals(point)) return p.material(this, point);
        return material(this, point);
    }
    public int remaining() { return reserve == null ? 0 : reserve.size(); }
    public boolean isFrozen() { return frozen; }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() { return remaining() > 0; }
    @Override public String getName() { return "WaterRing"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public List<Location> getLocations() { return shots == null ? List.of() : shots.stream().map(p -> p.point.clone()).toList(); }
    @Override public boolean isCollidable() { return shots != null && !shots.isEmpty() && !isRemoved(); }
    @Override public double getCollisionRadius() { return .24; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
