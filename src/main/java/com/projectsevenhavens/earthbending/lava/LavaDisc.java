package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A thin horizontal disc. Its facing can change on every tick of an outward or returning flight. */
public final class LavaDisc extends LavaCast {
    private static final double HALF_HEIGHT = .06;
    private static final int PARTS = 16;
    private static int models;
    private final Map<UUID, Integer> struck = new HashMap<>();
    private SpiritDisplayParts model;
    private Source selected;
    private Location point;
    private double radius, range, speed, travelled, selectRange;
    private int age, formation, recalls, flight, lifetime, maxFlight, melted;
    private boolean flying, returning;

    public LavaDisc(Player player) {
        super(player);
        CastChecks.open(this, this::prepare);
    }

    private void prepare() {
        if (!bPlayer.canLavabend()) return;
        selectRange = number("select-range", 4, 1, 16);
        range = number("range", 20, 1, 64);
        speed = number("speed", 1, .1, 2) * .75;
        radius = number("radius", .8, .3, 2);
        formation = ticks("formation", 20, 200);
        lifetime = ticks("lifetime", 400, 1200);
        maxFlight = ticks("flight-duration", 20, 400);
        Block face = BlockSource.aimed(player, selectRange);
        Block chosen = face != null ? BlockSource.earthGround(player, face, selectRange)
                : DynamicSources.next(this, selectRange, 32, cell -> exit(source(cell, true, false, false)) != null);
        selected = source(chosen, true, false, false);
        point = exit(selected);
        if (point == null) return;
        start(false);
        if (!maintain(true) || !validSource()) {
            remove();
            return;
        }
        if (models < 24) {
            models++;
            model = new SpiritDisplayParts(PARTS);
        }
        draw();
    }

    private Location exit(Source source) {
        if (source == null) return null;
        Block cover = source.cover().isEmpty() ? null : source.cover().getFirst().block();
        Location preview = SourceExit.lift(this, source.block(), cover, hand(), .08, .08);
        if (preview == null || preview.getBlockY() <= source.block().getY() || cover != null) return preview;
        // The entire exit was checked. Begin visibly at the surface before rising to the hand.
        return SourceExit.outside(source.block(), BlockFace.UP, .08);
    }

    private boolean validSource() {
        return selected.matches() && selected.equals(source(selected.block(), true, false, false))
                && DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), selected.block(), selectRange + .875);
    }

    private Location hand() {
        Location eye = GeneralMethods.getBendingEye(player);
        Location grip = eye.clone().add(eye.getDirection().multiply(1.6)).subtract(0, .25, 0);
        grip.setY(Math.max(player.getLocation().getY() + .2, grip.getY()));
        return grip;
    }

    void release() {
        if (isRemoved() || flying) return;
        if (!paid() || !maintain(true)) { remove(); return; }
        flying = true;
        returning = false;
        flight = 0;
        travelled = 0;
        point.getWorld().playSound(point, Sound.ENTITY_BLAZE_SHOOT, .38f, 1.1f);
    }

    void recall() {
        if (!flying || returning || recalls >= Math.min(8, Wilds.ticks(this, "recalls", 3)) || !maintain(true)) return;
        returning = true;
        recalls++;
        point.getWorld().playSound(point, Sound.BLOCK_LAVA_POP, .6f, 1.65f);
    }

    @Override public void progress() {
        if (!maintain(true) || ++age > lifetime || point.getWorld() != player.getWorld()
                || !CastChecks.permitted(this, point) || point.distanceSquared(player.getLocation()) > (range + 3) * (range + 3)) {
            remove();
            return;
        }
        if (!flying) {
            if (!player.isSneaking() || !paid() && (!validSource() || age > 200)) { remove(); return; }
            Location hand = hand();
            Vector step = hand.toVector().subtract(point.toVector());
            if (!paid() && step.lengthSquared() > .45 * .45) step.normalize().multiply(.45);
            if (step.lengthSquared() > 36 || !sweep(step, false)) { remove(); return; }
            if (!paid() && age >= formation && point.distanceSquared(hand) < .16) {
                if (!validSource() || take(selected, Material.AIR.createBlockData(), true) == null) {
                    remove();
                    return;
                }
                point.getWorld().playSound(point, Sound.BLOCK_LAVA_POP, .6f, 1.45f);
            }
        } else {
            if (!returning && (travelled >= range || flight * .75 >= maxFlight)) { remove(); return; }
            Location eye = GeneralMethods.getBendingEye(player);
            Location goal = returning ? hand() : eye.clone().add(eye.getDirection().multiply(range));
            Vector step = goal.toVector().subtract(point.toVector());
            double next = Math.min(speed, returning ? step.length() : range - travelled);
            if (step.lengthSquared() > .000001) step.normalize().multiply(next);
            if (!sweep(step, true)) { remove(); return; }
            travelled += next;
            flight++;
            if (returning && point.distanceSquared(goal) < .2) {
                flying = returning = false;
                if (!player.isSneaking()) release();
            }
        }
        if (!isRemoved()) draw();
    }

    private double size() { return paid() ? radius : Math.max(.08, radius * Math.min(1, (double) age / formation)); }

    /** Sample more finely than the thickness, including the first frame and the entire return. */
    private boolean sweep(Vector step, boolean attack) {
        int count = Math.max(1, (int) Math.ceil(step.length() / .1));
        Vector delta = step.clone().multiply(1d / count);
        List<Entity> targets = attack ? new ArrayList<>(ProjectileContact.between(this, point, point.clone().add(step), radius))
                : List.of();
        for (int i = 0; i < count; i++) {
            Location next = point.clone().add(delta);
            if (!clear(next, attack, delta) || isRemoved()) return false;
            if (attack && (reactAt(next, SHOT, delta) || hit(next, targets))) return false;
            point = next;
        }
        return !isRemoved();
    }

    private static boolean overlap(Location at, BoundingBox box, double radius) {
        if (box.getMaxY() <= at.getY() - HALF_HEIGHT || box.getMinY() >= at.getY() + HALF_HEIGHT) return false;
        double dx = at.getX() - Math.clamp(at.getX(), box.getMinX(), box.getMaxX());
        double dz = at.getZ() - Math.clamp(at.getZ(), box.getMinZ(), box.getMaxZ());
        return dx * dx + dz * dz < radius * radius;
    }

    private boolean clear(Location at, boolean attack, Vector direction) {
        if (!CastChecks.permitted(this, at)) return false;
        double r = size();
        List<Source> changes = null;
        for (int x = Location.locToBlock(at.getX() - r); x <= at.getX() + r; x++) {
            for (int z = Location.locToBlock(at.getZ() - r); z <= at.getZ() + r; z++) {
                for (int y = Location.locToBlock(at.getY() - HALF_HEIGHT); y <= at.getY() + HALF_HEIGHT; y++) {
                    BoundingBox box = new BoundingBox(x, y, z, x + 1, y + 1, z + 1);
                    if (!overlap(at, box, r)) continue;
                    Location sample = new Location(at.getWorld(), Math.clamp(at.getX(), x + .001, x + .999),
                            Math.clamp(at.getY(), y + .001, y + .999), Math.clamp(at.getZ(), z + .001, z + .999));
                    if (!CastChecks.permitted(this, sample)) return false;
                    Block cell = sample.getBlock();
                    if (attack && !cell.equals(at.getBlock()) && reactAt(sample, SHOT, direction)) return false;
                    if (isWater(cell.getBlockData())) {
                        if (attack) hiss(sample);
                        return false;
                    }
                    if (cell.isPassable() || cell.getType() == Material.LAVA || cell.getType() == Material.MAGMA_BLOCK) continue;
                    if (!attack) return false;
                    Source ground = source(cell, false, false, false);
                    if (ground == null) return false;
                    if (changes == null) changes = new ArrayList<>();
                    changes.add(ground);
                }
            }
        }
        if (changes == null) return true;
        for (Source terrain : changes) {
            if (++melted > 256) return false;
            TempBlock magma = take(terrain, Material.MAGMA_BLOCK.createBlockData(), false);
            if (magma == null) return false;
            // Occupied solid cells are rejected by TempBlock. Leave normal floor contact
            // enabled so LavaInputs can attribute a hit while the trail is active.
            magma.setCanSuffocate(true).surface(ElementalPart.LAVA_FIELD, null);
        }
        return true;
    }

    private boolean hit(Location next, List<Entity> targets) {
        for (var iterator = targets.iterator(); iterator.hasNext();) {
            if (!(iterator.next() instanceof LivingEntity target) || target == player || target.getWorld() != next.getWorld()
                    || age - struck.getOrDefault(target.getUniqueId(), -100) < 10) continue;
            BoundingBox body = target.getBoundingBox();
            if (!overlap(next, body, radius)) continue;
            var ray = new Vector(Math.clamp(next.getX(), body.getMinX(), body.getMaxX()) - next.getX(),
                    Math.clamp(next.getY(), body.getMinY(), body.getMaxY()) - next.getY(),
                    Math.clamp(next.getZ(), body.getMinZ(), body.getMaxZ()) - next.getZ());
            double distance = ray.length();
            if (distance > .001 && !BlockSource.clearAim(next, ray.normalize(), distance, null)) continue;
            // Even a vetoed hit must receive only one damage event during this frame.
            iterator.remove();
            if (!Wilds.hostile(this, target)) continue;
            if (isRemoved()) return true;
            if (DamageHandler.damageEntityConfirmed(target, number("damage", 4, 0, 100), this)) {
                struck.put(target.getUniqueId(), age);
                next.getWorld().spawnParticle(Particle.LAVA, next, 3, .15, .05, .15, 0);
                if (!Wilds.flag(this, "continue-on-hit", false)) return true;
            }
        }
        return isRemoved();
    }

    /** Twelve thin molten slices and four inlaid embers, all rotated about the same center. */
    private void draw() {
        double r = size();
        float spin = age * .35f;
        if (model != null) {
            Location center = new Location(point.getWorld(), point.getX(), point.getY(), point.getZ());
            for (int i = 0; i < PARTS; i++) {
                if (!model.due(i)) continue;
                boolean ember = i >= 12;
                double z = ember ? r * .42 : (i - 5.5) * r / 6;
                float length = (float) (ember ? .22 * r : 2 * Math.sqrt(r * r - z * z));
                Vector3f scale = new Vector3f(length, ember ? .12f : .115f, (float) (ember ? r * .45 : r / 6));
                Quaternionf rotation = new Quaternionf().rotateY(spin + (ember ? (float) ((i - 12) * Math.PI / 2) : 0));
                var material = ember ? Material.SHROOMLIGHT : Material.MAGMA_BLOCK;
                var pivot = rotation.transform(new Vector3f(0, 0, (float) z));
                if (!model.offsetPose(i, center, pivot, material, scale.x, scale.y, scale.z, rotation)) continue;
                var display = model.place(i, center, material);
                if (display == null || isRemoved()) { closeModel(); break; }
                if (display.getTeleportDuration() == 0) {
                    display.setGravity(false);
                    display.setInvulnerable(true);
                    DisplayMotion.smooth(display);
                    display.setBrightness(new Display.Brightness(15, 13));
                    display.setShadowRadius(0);
                }
                var offset = new Vector3f(scale).mul(-.5f).add(0, 0, (float) z);
                DisplayMotion.transform(display, new Transformation(rotation.transform(offset), rotation, scale, new Quaternionf()));
            }
        }
        if (isRemoved()) return;
        int sparks = model == null ? 10 : age % 4 == 0 ? 1 : 0;
        for (int i = 0; i < sparks; i++) {
            double angle = spin + i * Math.PI * 2 / sparks;
            point.getWorld().spawnParticle(Particle.FLAME, point.clone().add(r * Math.cos(angle), 0, r * Math.sin(angle)), 1, 0, 0, 0, 0);
        }
    }

    private void closeModel() {
        if (model == null) return;
        var current = model;
        model = null;
        models--;
        current.close();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        closeModel();
        if (paid()) bPlayer.addCooldown(this);
    }

    @Override double contactDamage(Block block) { return number("trail-damage", 4, 0, 100); }
    @Override public ElementalPart elementAt(Location at) { return flying ? SHOT : ElementalPart.LAVA_FIELD; }
    @Override public boolean isCollidable() { return flying && !isRemoved(); }
    @Override public double getCollisionRadius() { return radius; }
    @Override public boolean consumesSustainedStamina() { return paid(); }
    @Override public String getName() { return "LavaDisc"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 2000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public Location getLocation() { return point == null ? null : point.clone(); }
    @Override public Block getSourceBlock() { return selected == null ? null : selected.block(); }
}
