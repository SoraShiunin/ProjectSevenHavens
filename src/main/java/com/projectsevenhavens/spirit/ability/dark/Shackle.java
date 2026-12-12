package com.projectsevenhavens.spirit.ability.dark;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.MovementHandler;

/** The registered Wilds OriginalShackle: a through-cover tendril with a short foot restraint. */
public class Shackle extends DarkAbility {
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private static final String CONFIG = "Abilities.Spirits.DarkSpirit.Shackle.";
    private static final Map<UUID, Shackle> RESTRAINTS = new HashMap<>();

    private LivingEntity target;
    private Location location, origin;
    private Vector direction;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DURATION) private long duration;
    private long captured;
    private boolean closing;

    private final List<BlockDisplay> strand = new ArrayList<>();
    private final List<BlockDisplay> coil = new ArrayList<>();
    private double entryAngle;
    private int wrapTicks;
    private Vector previousBody;
    private Vector side = new Vector(1, 0, 0);
    private final Vector lag = new Vector();
    private final Vector swing = new Vector();
    private int currPoint;

    public Shackle(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Shackle.class) || getAbilities(Shackle.class).size() >= 256) return;
        var cfg = SpiritModule.getConfig();
        cooldown = Math.max(0, cfg.getLong(CONFIG + "Cooldown", 3500));
        duration = Math.clamp(cfg.getLong(CONFIG + "Duration", 1800), 50, 60000);
        range = cfg.getDouble(CONFIG + "Range", 16);
        radius = cfg.getDouble(CONFIG + "Radius", 2);
        if (!Double.isFinite(range) || !Double.isFinite(radius) || range <= 0 || radius <= 0) return;
        origin = player.getLocation().add(0, 1, 0);
        location = origin.clone();
        direction = GeneralMethods.getBendingPosition(player).getDirection().normalize();
        if (DarkInputs.begin(this, 256)) {
            player.getWorld().playSound(origin, Sound.ENTITY_ENDER_EYE_DEATH, 1, .5f);
        }
    }

    private boolean casterValid() {
        return binding.valid(this) && player.isOnline() && !player.isDead() && player.getWorld() == origin.getWorld()
                && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    private boolean eligible(LivingEntity victim, Location at) {
        return at != null && at.getWorld() == player.getWorld() && !victim.isInsideVehicle()
                && !victim.hasMetadata("BendingImmunity") && !victim.hasMetadata("BendingMovementImmunity")
                && !MovementHandler.isStopped(victim)
                && (!(victim instanceof Player p) || p.isOnline() && p.getGameMode() != GameMode.CREATIVE
                        && p.getGameMode() != GameMode.SPECTATOR)
                && DarkInputs.opponent(this, victim)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    @Override public void progress() {
        if (!casterValid() || getRunningTicks() > 1300) { remove(); return; }
        if (target == null) { advance(); return; }
        Location at = target.getLocation();
        if (!activeAt(at)) {
            if (getRunningTicks() - captured >= durationTicks() && target.isValid() && at.getWorld() == player.getWorld())
                at.getWorld().playSound(at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, .5f, 1.5f);
            remove();
            return;
        }
        Vector velocity = target.getVelocity();
        if (velocity.getX() != 0 || velocity.getZ() != 0 || velocity.getY() > 0) {
            GeneralMethods.trySetVelocity(this, target, new Vector(0, Math.min(0, velocity.getY()), 0),
                    (affected, actual) -> affected == target && actual.getX() == 0 && actual.getZ() == 0
                            && actual.getY() <= 0 && actual.getY() >= Math.min(0, velocity.getY())
                            && !closing && activeAt(target.getLocation()) && !closing);
        }
        if (closing) return;
        holdSpiral(at);
        drawTether(at, true);
    }

    private long durationTicks() { return Math.clamp(Math.round(duration / 50.0), 1, 1200); }

    private boolean activeAt(Location at) {
        return target != null && isStarted() && !isRemoved() && getRunningTicks() - captured < durationTicks()
                && RESTRAINTS.get(target.getUniqueId()) == this && casterValid() && eligible(target, at)
                && player.getLocation().distanceSquared(at) <= 128 * 128;
    }

    private void advance() {
        Location previous = location.clone();
        location.add(direction);
        if (origin.distanceSquared(location) > Math.pow(Math.min(48, range), 2)
                || !com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, location)
                || AirShield.blocksAttack(this, previous, location) || Shelter.blocksAttack(this, location)) { remove(); return; }
        drawTether(location, false);
        if (closing) return;
        blastSpiral(location);
        if (RESTRAINTS.size() >= 1024) return;
        double reach = Math.min(4, radius);
        target = location.getWorld().getNearbyEntities(location, reach, reach, reach,
                entity -> entity instanceof LivingEntity living && !RESTRAINTS.containsKey(living.getUniqueId())
                        && eligible(living, living.getLocation()))
                .stream().map(LivingEntity.class::cast)
                .min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(location.toVector())))
                .orElse(null);
        if (target == null || closing) return;
        if (RESTRAINTS.size() >= 1024 || RESTRAINTS.putIfAbsent(target.getUniqueId(), this) != null) {
            target = null;
            return;
        }
        captured = getRunningTicks();
        Vector incoming = origin.toVector().subtract(target.getBoundingBox().getCenter());
        entryAngle = Math.atan2(incoming.getZ(), incoming.getX());
        drawTether(target.getLocation(), true);
    }

    public static final class RestraintListener implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onMove(PlayerMoveEvent event) {
            if (event instanceof PlayerTeleportEvent || event.getTo() == null) return;
            Shackle effect = RESTRAINTS.get(event.getPlayer().getUniqueId());
            if (effect == null) return;
            Location from = event.getFrom(), to = event.getTo();
            if (from.getWorld() != to.getWorld() || !effect.activeAt(to)) { effect.remove(); return; }
            if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return;
            event.setTo(new Location(from.getWorld(), from.getX(), Math.min(from.getY(), to.getY()),
                    from.getZ(), to.getYaw(), to.getPitch()));
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void playerTeleport(PlayerTeleportEvent event) { release(event.getPlayer()); }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void entityTeleport(EntityTeleportEvent event) { release(event.getEntity()); }
        @EventHandler(priority = EventPriority.MONITOR)
        public void playerQuit(PlayerQuitEvent event) { release(event.getPlayer()); }

        private void release(Entity entity) {
            Shackle effect = RESTRAINTS.get(entity.getUniqueId());
            if (effect != null) effect.remove();
        }
    }
    private void drawTether(Location end, boolean captured) {
        Location body = player.getLocation().add(0, 1, 0);
        double height = captured ? Math.min(2, target.getHeight()) : 0;
        double width = captured ? Math.clamp(target.getWidth() * .65 + .08, .22, 3) : 0;
        Location base = end.clone().add(0, height * .15, 0);
        Location entry = base.clone().add(width * Math.cos(entryAngle), 0, width * Math.sin(entryAngle));
        Vector delta = entry.toVector().subtract(body.toVector());
        double length = delta.length();
        double growth = (getRunningTicks() + 1) * .45;
        if (length > growth) delta.multiply(growth / length);
        Vector bodyPosition = body.toVector();
        if (previousBody != null) {
            Vector movement = bodyPosition.clone().subtract(previousBody);
            if (movement.lengthSquared() > 25) {
                lag.zero();
                swing.zero();
            } else {
                swing.multiply(.72).subtract(lag.clone().multiply(.16)).subtract(movement.multiply(.55));
                lag.add(swing);
                if (lag.lengthSquared() > 1.21) lag.normalize().multiply(1.1);
            }
        }
        previousBody = bodyPosition;
        double visibleLength = delta.length();
        if (visibleLength > .00001) {
            Vector axis = delta.clone().multiply(1 / visibleLength);
            side.subtract(axis.clone().multiply(side.dot(axis)));
            if (side.lengthSquared() < .000001) {
                side = axis.crossProduct(Math.abs(axis.getY()) > .9 ? new Vector(0, 0, 1) : new Vector(0, 1, 0));
            }
            side.normalize();
        }
        double linkLength = Math.max(.45, visibleLength / 32);
        int pieces = Math.clamp((int) Math.ceil(visibleLength / linkLength), 1, 32);
        Location previous = body;
        for (int i = 0; i < pieces; i++) {
            double t = visibleLength > 0 ? Math.min(1, (i + 1) * linkLength / visibleLength) : 1;
            Location next = body.clone().add(delta.clone().multiply(t));
            if (i + 1 < pieces) {
                double envelope = Math.sin(Math.PI * t);
                double phase = t * 5 - getRunningTicks() * .09;
                next.add(side.clone().multiply(Math.sin(phase) * Math.min(.08, visibleLength * .025) * envelope))
                        .add(0, (Math.cos(phase) * .03 - Math.min(.8, visibleLength * .085)) * envelope, 0)
                        .add(lag.clone().multiply(envelope));
            }
            segment(strand, i, previous, next, .12f);
            if (closing) return;
            previous = next;
        }
        while (strand.size() > pieces) strand.remove(strand.size() - 1).remove();
        if (!captured || growth < length) return;
        double extent = Math.min(18, 1 + wrapTicks++ * 1.5);
        previous = entry;
        for (int i = 0; i < Math.ceil(extent); i++) {
            double t = Math.min(i + 1, extent) / 18;
            double angle = entryAngle + t * Math.PI * 3;
            Location next = base.clone().add(width * Math.cos(angle), height * .32 * t, width * Math.sin(angle));
            segment(coil, i, previous, next, .075f);
            previous = next;
        }
    }

    private void segment(java.util.List<org.bukkit.entity.BlockDisplay> pool, int i, Location from, Location to, float width) {
        Vector span = to.toVector().subtract(from.toVector());
        if (closing || span.lengthSquared() < .000001) return;
        if (!com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, from)
                || !com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, to)) {
            while (pool.size() > i) pool.removeLast().remove();
            return;
        }
        Location anchor = from.clone().setDirection(span);
        if (pool.size() < i) return;
        if (pool.size() == i) {
            var link = anchor.getWorld().spawn(anchor, org.bukkit.entity.BlockDisplay.class);
            if (closing) { link.remove(); return; }
            link.setPersistent(false);
            link.setBlock((i % 2 == 0 ? org.bukkit.Material.OBSIDIAN : org.bukkit.Material.CRYING_OBSIDIAN).createBlockData());
            pool.add(link);
        }
        var link = pool.get(i);
        link.teleport(anchor);
        if (closing) return;
        link.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-width / 2, -width / 2, 0),
                new org.joml.Quaternionf(), new org.joml.Vector3f(width, width, (float) span.length() + .025f),
                new org.joml.Quaternionf()));
    }
    private void blastSpiral(Location location) {
        for (int i = 0; i < 6; i++) {
            currPoint += 360 / 200;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x = 0.04 * (Math.PI * 4 - angle) * Math.cos(angle + i);
            double z = 0.04 * (Math.PI * 4 - angle) * Math.sin(angle + i);
            location.add(x, 0.1F, z);
            player.getWorld().spawnParticle(Particle.WITCH, location, 1, 0, 0, 0, 0);
            location.subtract(x, 0.1F, z);
        }
    }
    private void holdSpiral(Location location) {
        for (int t = 0; t < 2; t++) {
            currPoint += 360 / 30;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle2 = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x2 = 0.04 * (Math.PI * 5 - angle2) * Math.cos(angle2 + t);
            double z2 = 0.04 * (Math.PI * 5 - angle2) * Math.sin(angle2 + t);
            location.add(x2, 0.1F, z2);
            player.getWorld().spawnParticle(Particle.WITCH, location, 1, 0, 0, 0, 0);
            location.subtract(x2, 0.1F, z2);
        }
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        if (isStarted()) bPlayer.addCooldown(this);
        if (target != null) RESTRAINTS.remove(target.getUniqueId(), this);
        strand.forEach(Entity::remove);
        coil.forEach(Entity::remove);
        strand.clear();
        coil.clear();
        super.remove();
    }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return location == null ? player.getLocation() : location; }
    @Override public double getCollisionRadius() { return radius; }
    @Override public String getName() { return "Shackle"; }
    @Override public String getAbilityType() { return DEFENSE; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
}
