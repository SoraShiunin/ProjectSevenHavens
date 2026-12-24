package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.SandAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Full-sized loose sand erupts from an intact line. One punch redirects the surviving bodies. */
public final class SandSurge extends SandAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final double STEP = .75, HALF = .5, SELECT_RANGE = 10;
    private static final ElementalPart SHOT =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.LAUNCHED);
    private static final Set<String> SMALL = Set.of("EarthBlast", "FireBlast", "AirBlast", "AirSwipe", "WaterManipulation");
    // Both SurgeWave and SurgeWall expose the shared public name "Surge".
    private static final Set<String> LARGE = Set.of("EarthSmash", "Lightning", "Torrent", "Surge", "SurgeWave", "SurgeWall");
    private static final double DISPERSION_RADIUS = 2.5;

    private static final class Grain {
        final BlockDisplay display;
        final DisplayMotion travel = new DisplayMotion();
        Location point;
        Vector velocity;
        double traveled;

        Grain(BlockDisplay display, Location point, Vector velocity) {
            this.display = display;
            this.point = point;
            this.velocity = velocity;
        }
    }

    private final List<Grain> pieces = new ArrayList<>();
    private final Set<UUID> touched = new HashSet<>();
    private final Set<UUID> confirmed = new HashSet<>();
    private int width, height, blindness, duration, slot;
    private double riseSpeed, collisionRadius;
    @Attribute(Attribute.SPEED) private double throwSpeed;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private Block source;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private long launched = -1;

    public SandSurge(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (getAbilities(SandSurge.class).size() >= 32) return;
            slot = bPlayer.getCurrentSlot() + 1;
            width = Math.clamp(Wilds.ticks(this, "width", 4), 1, 8);
            height = Math.clamp(Wilds.ticks(this, "height", 5), 1, 8);
            riseSpeed = Math.clamp(Wilds.number(this, "rise-speed", .7) - .15, .1, 4);
            throwSpeed = Math.clamp(Wilds.number(this, "throw-speed", .8), .1, 4);
            range = Math.clamp(Wilds.number(this, "range", 24), .1, 128);
            damage = Math.clamp(Wilds.number(this, "damage", 2), 0, 1000);
            blindness = Math.clamp(Wilds.ticks(this, "blindness", 75), 0, 2400);
            collisionRadius = Math.clamp(Wilds.number(this, "collision-radius", 1), .01, 4);
            duration = Math.clamp(Wilds.ticks(this, "barrier-duration", 200), 1, 2400);
            cooldown = Wilds.cooldown(this, 1000);
            source = EarthAim.resolve(this, SELECT_RANGE, 64, this::usable);
            if (source == null || !usable(source)) return;
            var line = plan();
            if (!line.containsKey(source)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!erupt(line) || !CastChecks.pay(this)) { remove(); return; }
            DynamicSources.remember(this, source, line.get(source).data().getMaterial());
            bPlayer.addCooldown(this);
            if (!isRemoved()) sound();
        });
    }

    private void sound() {
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 1, 1);
    }

    private boolean usable(Block block) {
        if (!BlockSource.loaded(block.getLocation()) || block.getWorld() != player.getWorld()
                || block.getType() != Material.SAND && block.getType() != Material.RED_SAND
                || !EarthColumnGuard.canCaptureDrySource(this, block)
                || !DynamicSources.visibleEarth(player.getEyeLocation(), block, SELECT_RANGE + 1)) return false;
        Location start = SourceExit.outside(block, BlockFace.UP, HALF);
        return CastChecks.permitted(this, start) && EarthColumnGuard.canReadRisingCell(this, start.getBlock())
                && start.getBlock().isPassable() && AirMovementRoute.clear(this, start, new Vector(0, .04, 0), HALF);
    }

    private Map<Block, EarthLayers.Source> plan() {
        Vector look = CastChecks.horizontal(player);
        Vector across = new Vector(Math.round(-look.getZ() * 4) / 4.0, 0, Math.round(look.getX() * 4) / 4.0);
        Map<Block, EarthLayers.Source> line = new LinkedHashMap<>();
        for (int i = 0; i < width; i++) {
            Location column = source.getLocation().add(.5, .5, .5).add(across.clone().multiply(i - width / 2));
            for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                Location at = column.clone().add(0, dy, 0);
                if (!BlockSource.loaded(at) || !usable(at.getBlock())) continue;
                Block cell = at.getBlock();
                line.putIfAbsent(cell, new EarthLayers.Source(cell));
                break;
            }
        }
        return line;
    }

    private boolean erupt(Map<Block, EarthLayers.Source> line) {
        var random = new SplittableRandom(player.getUniqueId().getLeastSignificantBits() ^ getStartTick());
        for (var entry : line.entrySet()) {
            Block cell = entry.getKey();
            if (!usable(cell) || !entry.getValue().matches(cell)) return false;
            for (int level = height - 1; level >= 0; level--) {
                Vector motion = new Vector(random.nextDouble(-1, 1), level, random.nextDouble(-1, 1));
                if (motion.lengthSquared() < .000001) motion.setY(1);
                Location at = SourceExit.outside(cell, BlockFace.UP, HALF);
                var display = ShellInputs.display(this, at, entry.getValue().data(), 1);
                if (display == null) return false;
                pieces.add(new Grain(display, at, motion.normalize().multiply(riseSpeed)));
            }
        }
        // Spawn callbacks can remove a piece, change a donor or cancel the whole cast.
        return source.equals(EarthAim.resolve(this, SELECT_RANGE, 64, this::usable))
                && line.entrySet().stream().allMatch(e -> usable(e.getKey()) && e.getValue().matches(e.getKey()))
                && !pieces.isEmpty() && pieces.stream().allMatch(g -> g.display.isValid());
    }

    boolean launch() {
        if (launched >= 0 || pieces.isEmpty() || !CastChecks.maintain(this, true)) return false;
        Vector motion = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(throwSpeed, .1, 4));
        if (!Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() < .000001) return false;
        for (Grain piece : pieces) piece.velocity = motion.clone();
        launched = getRunningTicks();
        sound();
        return true;
    }

    private void hit(Location from, Location to) {
        double extent = ProjectileContact.radius(collisionRadius, HALF);
        for (var body : ProjectileContact.between(this, from, to, extent)) {
            if (isRemoved()) return;
            if (!(body instanceof LivingEntity living)) continue;
            UUID id = living.getUniqueId();
            // A veto spends this tick's attempt. Only real hits count across the rise and throw.
            if (confirmed.contains(id) || !touched.add(id) || !Wilds.hostile(this, living)
                    || !DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
            confirmed.add(id);
            if (!isRemoved() && blindness > 0
                    && Wilds.hostile(this, living) && ProjectileContact.touches(from, to, extent, living.getBoundingBox())
                    && !living.hasPotionEffect(PotionEffectType.BLINDNESS))
                living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindness, 1));
        }
    }

    private boolean advance(Grain piece) {
        if (!piece.display.isValid() || !CastChecks.permitted(this, piece.point)
                || !GeneralMethods.projectileClear(piece.point.getWorld(), piece.point.toVector(), HALF)) return false;
        // Apply the shared earth attack pace to both displacement and gravity.
        Vector delta = piece.velocity.clone().multiply(STEP);
        if (launched >= 0 && delta.length() > range - piece.traveled)
            delta.normalize().multiply(Math.max(0, range - piece.traveled));
        int samples = Math.max(1, (int) Math.ceil(delta.length() / .18));
        Vector step = delta.multiply(1.0 / samples);
        Location from = piece.point, end = from;
        boolean clear = true;
        for (int n = 0; n < samples; n++) {
            if (!AirMovementRoute.clear(this, end, step, HALF)) { clear = false; break; }
            Location next = end.clone().add(step);
            if (AirShield.blocksAttack(this, end, next) || reactAt(next, SHOT, step)
                    || isRemoved() || !pieces.contains(piece)) return false;
            end = next;
        }
        boolean draw = displayMotion.due() && piece.travel.position(0, piece.display, end);
        if (end == from || !MovingBlock.move(this, piece.display, end, draw) || !pieces.contains(piece)
                || !GeneralMethods.projectileClear(end.getWorld(), end.toVector(), HALF)) return false;
        piece.point = end;
        if (launched >= 0) piece.traveled += from.distance(end);
        piece.velocity.setY(piece.velocity.getY() - .04 * STEP).multiply(Math.pow(.98, STEP));
        hit(from, end);
        if (!isRemoved() && (piece.display.getEntityId() + getRunningTicks()) % 3 == 0)
            end.getWorld().spawnParticle(Particle.BLOCK, end, 1, .25, .25, .25, 0, piece.display.getBlock());
        return clear && piece.traveled + .000001 < range;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || pieces.isEmpty() || getRunningTicks() >= 2400
                || (launched < 0 ? !CastChecks.bound(this, slot) || getRunningTicks() >= duration
                        : getRunningTicks() - launched >= 200)) { remove(); return; }
        touched.clear();
        for (var grain : List.copyOf(pieces)) {
            if (isRemoved()) return;
            if (pieces.contains(grain) && !advance(grain)) retire(grain);
        }
        if (pieces.isEmpty()) remove();
    }

    private void retire(Grain piece) {
        if (pieces.remove(piece)) piece.display.remove();
    }

    boolean contacts(CoreAbility other, Location at, Location incoming) {
        // Shatter and other contact fields validate their own directional range.
        if (other == null) return true;
        boolean heavy = LARGE.contains(other.getName());
        // A FireBurst child is a moving FireBlast even though it reports the parent name.
        if (!heavy && !(other instanceof FireBlast) && !SMALL.contains(other.getName())) return true;
        if (at == null || incoming == null || at.getWorld() != incoming.getWorld()
                || !Wilds.hostile(this, other.getPlayer()) || !CastChecks.permitted(this, at)
                || !CastChecks.permitted(this, incoming)) return false;
        Vector line = incoming.toVector().subtract(at.toVector());
        double length = line.length();
        double limit = heavy ? DISPERSION_RADIUS : collisionRadius;
        return length <= limit && (length < .001 || BlockSource.clearAim(at, line.normalize(), length,
                layer -> layer.getAbility().orElse(null) == other && layer.isExposed()));
    }

    @Override public void handleCollision(Collision collision) {
        Location point = collision.getLocationSecond();
        if (point != null && LARGE.contains(collision.getAbilitySecond().getName())) {
            for (Grain piece : List.copyOf(pieces)) {
                if (piece.point.getWorld() == point.getWorld()
                        && piece.point.distanceSquared(point) <= DISPERSION_RADIUS * DISPERSION_RADIUS
                        && contacts(collision.getAbilitySecond(), piece.point, point)) retire(piece);
            }
        } else if (collision.isRemovingFirst()) {
            for (Grain piece : List.copyOf(pieces))
                if (piece.point.equals(collision.getLocationFirst())) retire(piece);
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (Grain piece : pieces) piece.display.remove();
            pieces.clear();
        }
    }

    @Override public Block getSourceBlock() { return source; }
    @Override public boolean isCollidable() { return isStarted() && !isRemoved() && !pieces.isEmpty(); }
    // Broad phase includes heavy attacks. The collision event applies the exact per-family radius.
    @Override public double getCollisionRadius() { return Math.max(DISPERSION_RADIUS, collisionRadius); }
    @Override public List<Location> getLocations() {
        return pieces == null ? List.of() : pieces.stream().filter(piece -> piece.display.isValid())
                .map(piece -> piece.point.clone()).toList();
    }
    @Override public Location getLocation() {
        return pieces == null || pieces.isEmpty() ? null : pieces.getFirst().point.clone();
    }
    @Override public ElementalPart elementAt(Location point) { return SHOT; }
    @Override public String getName() { return "SandSurge"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
