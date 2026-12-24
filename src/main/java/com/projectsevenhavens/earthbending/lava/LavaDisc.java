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

/** A hand-raised molten disc. The thrown rim follows the aim and cuts on the outward pass. */
public final class LavaDisc extends LavaCast {
    private static final double HALF_HEIGHT = .10;
    private static final int RIM = 12;
    private static final int PARTS = RIM + 4;
    private static int models;
    private final Map<UUID, Integer> struck = new HashMap<>();
    private SpiritDisplayParts model;
    private Source selected;
    private Location point;
    private double radius, range, speed, travelled, selectRange;
    private int age, formation, recalls, flight, lifetime, maxFlight, melted;
    private boolean flying, returning, throwWhenReady;
    private float spin;
    private Vector wake;

    public LavaDisc(Player player) {
        super(player);
        CastChecks.open(this, this::prepare);
    }

    private void prepare() {
        if (!bPlayer.canLavabend()) return;
        selectRange = number("select-range", 6, 1, 16);
        range = number("range", 20, 1, 64);
        speed = number("speed", 1, .1, 2) * .75;
        radius = number("radius", .8, .3, 2);
        formation = ticks("formation", 12, 200);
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
        Location preview = SourceExit.lift(this, source.block(), cover, hand(), HALF_HEIGHT, HALF_HEIGHT);
        if (preview == null || preview.getBlockY() <= source.block().getY() || cover != null) return preview;
        // The entire exit was checked. Begin visibly at the surface before rising to the hand.
        return SourceExit.outside(source.block(), BlockFace.UP, HALF_HEIGHT);
    }

    private boolean validSource() {
        return selected.matches() && selected.equals(source(selected.block(), true, false, false))
                && DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), selected.block(), selectRange + .875);
    }

    private Location hand() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = CastChecks.horizontal(player);
        double side = player.getMainHand() == org.bukkit.inventory.MainHand.RIGHT ? .52 : -.52;
        Vector palm = new Vector(-forward.getZ(), 0, forward.getX()).multiply(side);
        // Keep the disc above the floor when looking down to select the source.
        return eye.clone().add(forward.multiply(1.38)).add(palm).add(0, -.45 + eye.getDirection().getY() * .14, 0);
    }

    void release() {
        if (isRemoved() || flying) return;
        if (!maintain(true)) { remove(); return; }
        if (!paid()) { throwWhenReady = true; return; }
        throwWhenReady = false;
        if (model != null) model.launched();
        flying = true;
        returning = false;
        flight = 0;
        travelled = 0;
        point.getWorld().playSound(point, Sound.ENTITY_BLAZE_SHOOT, .38f, 1.1f);
    }

    void recall() {
        if (!flying) { throwWhenReady = false; return; }
        if (returning || recalls >= Math.min(8, Wilds.ticks(this, "recalls", 3)) || !maintain(true)) return;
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
            if (!player.isSneaking() && !throwWhenReady || !paid() && (!validSource() || age > 200)) { remove(); return; }
            Location hand = hand();
            Vector step = hand.toVector().subtract(point.toVector());
            if (!paid() && step.lengthSquared() > .55 * .55) step.normalize().multiply(.55);
            if (step.lengthSquared() > 36 || !sweep(step, false)) { remove(); return; }
            if (!paid() && age >= formation && point.distanceSquared(hand) < .16) {
                if (!validSource() || take(selected, Material.AIR.createBlockData(), true) == null) {
                    remove();
                    return;
                }
                point.getWorld().playSound(point, Sound.BLOCK_LAVA_POP, .6f, 1.45f);
                point.getWorld().spawnParticle(Particle.FLAME, point, 9, radius * .32, .03, radius * .32, .025);
                if (throwWhenReady) release();
            }
        } else {
            if (!returning && (travelled >= range || flight * .75 >= maxFlight)) { remove(); return; }
            Location eye = GeneralMethods.getBendingEye(player);
            Location goal = returning ? hand() : eye.clone().add(eye.getDirection().multiply(range));
            Vector step = goal.toVector().subtract(point.toVector());
            double next = Math.min(speed, returning ? step.length() : range - travelled);
            if (step.lengthSquared() > .000001) step.normalize().multiply(next);
            wake = step.clone().multiply(-1);
            if (!sweep(step, true)) { remove(); return; }
            travelled += next;
            flight++;
            if (returning && point.distanceSquared(goal) < .000001) {
                flying = returning = false;
                wake = null;
                if (model != null) model.launched();
                if (!player.isSneaking()) release();
            }
        }
        if (!isRemoved()) draw();
    }

    private double size() {
        if (paid()) return radius;
        double growth = Math.min(1, (double) age / formation);
        return .08 + (radius - .08) * growth * growth * (3 - 2 * growth);
    }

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
                    // Retain the return's contacts and interactions, but never cut new terrain.
                    if (returning) { hiss(point); return false; }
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
                next.getWorld().spawnParticle(Particle.FLAME, next, 12, .18, .07, .18, .055);
                next.getWorld().playSound(next, Sound.BLOCK_LAVA_EXTINGUISH, .42f, 1.45f);
                if (!Wilds.flag(this, "continue-on-hit", false)) return true;
            }
        }
        return isRemoved();
    }

    /** Overlapping plates give the rim a continuous outline. The hot seams counter-rotate inside it. */
    private void draw() {
        float r = (float) size();
        spin += returning ? -.21f : flying ? .20f : paid() ? .135f : .07f + .065f * r / radius;
        if (model != null) {
            Location center = new Location(point.getWorld(), point.getX(), point.getY(), point.getZ());
            // Show the face to the wielder while held. Flatten it onto the collision plane on release.
            float lift = !flying && paid() ? .36f : 0;
            Quaternionf plane = new Quaternionf().rotateY((float) Math.toRadians(-player.getLocation().getYaw()))
                    .rotateX(-lift);
            if (flying || !paid()) plane.identity();
            for (int i = 0; i < PARTS; i++) {
                if (!model.due(i)) continue;
                if (!placePlate(i, center, plane, r)) { closeModel(); break; }
            }
        }
        if (isRemoved()) return;
        // A pair of short tangent wakes carries the direction of spin between display updates.
        int sparks = model == null ? 14 : flying || age % 3 == 0 ? 2 : 0;
        for (int i = 0; i < sparks; i++) {
            double angle = spin + i * Math.PI * 2 / sparks;
            double dx = Math.sin(angle), dz = Math.cos(angle);
            Location edge = point.clone().add(r * .89 * dx, .04, r * .89 * dz);
            if (flying && wake != null) edge.add(wake.clone().multiply(.5));
            if (!CastChecks.permitted(this, edge) || !edge.getBlock().isPassable()) continue;
            double drag = returning ? .035 : -.035;
            edge.getWorld().spawnParticle(Particle.FLAME, edge, 0, dz * drag, .012, -dx * drag, 1);
            if (flying && i == 0 && age % 3 == 0)
                edge.getWorld().spawnParticle(Particle.SMOKE, edge, 1, .045, .02, .045, .01);
        }
    }

    private boolean placePlate(int index, Location center, Quaternionf plane, float r) {
        boolean rim = index < RIM;
        int layer = index - RIM;
        float angle = rim ? spin + (float) (index * Math.PI * 2 / RIM)
                : -spin * .52f + layer * (float) Math.PI / 4;
        Quaternionf orbit = new Quaternionf(plane).rotateY(angle);
        Vector3f pivot = orbit.transform(new Vector3f(0, 0, rim ? r * .8f : 0));
        Quaternionf rotation = rim ? new Quaternionf(orbit).rotateY(.12f) : orbit;
        // Distinct surface heights avoid z-fighting between the molten layers.
        float width = r * (rim ? .5f : layer < 2 ? 1.30f : layer == 2 ? .82f : .46f);
        float height = Math.min(1, r / .7f) * (rim ? .132f + (index % 3) * .023f : .096f + layer * .031f);
        Vector3f scale = new Vector3f(width, height, rim ? r * .32f : width);
        Material material = rim ? (index % 3 == 0 ? Material.SHROOMLIGHT : Material.MAGMA_BLOCK)
                : switch (layer) {
                    case 0 -> Material.SMOOTH_BASALT;
                    case 1 -> Material.MAGMA_BLOCK;
                    case 2 -> Material.SHROOMLIGHT;
                    default -> Material.OCHRE_FROGLIGHT;
                };
        if (!model.offsetPose(index, center, pivot, material, scale.x, scale.y, scale.z, rotation)) return true;
        var display = model.place(index, center, material);
        if (display == null || isRemoved()) return false;
        if (display.getTeleportDuration() == 0) {
            display.setGravity(false);
            display.setInvulnerable(true);
            DisplayMotion.smooth(display);
            display.setBrightness(new Display.Brightness(rim ? 10 : 13, 6));
            display.setShadowRadius(0);
        }
        Vector3f translation = rotation.transform(new Vector3f(scale).mul(-.5f)).add(pivot);
        DisplayMotion.transform(display, new Transformation(translation, rotation, scale, new Quaternionf()));
        return true;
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
