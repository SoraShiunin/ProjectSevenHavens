package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeamCharge;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.waterbending.SurgeWall;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.projectsevenhavens.GeneralMethods;

public final class SpiritBeam {
    private static final int MAX_OWNERS = 256;
    private static final int MAX_RECENT_HITS = 128;
    private static final int REHIT_TICKS = 10;
    private static final List<Class<? extends SpiritAbility>> STAGES =
            List.of(LightBeamCharge.class, DarkBeamCharge.class, LightBeam.class, DarkBeam.class);
    private static final Map<UUID, SpiritAbility> starting = new HashMap<>();
    private static final Set<SpiritBeam> pending = new LinkedHashSet<>();
    private final SpiritAbility ability;
    private final CastOrigin castOrigin;
    private final boolean dark;
    private final List<BlockDisplay> layers = new ArrayList<>();
    private final Map<UUID, Integer> hits = new HashMap<>();
    private Location start, end;
    private Vector aim;
    private double damage, width, reach;
    private int age;

    public interface Held {
        CastOrigin beamOrigin();
    }

    /** One original slot and world survive the handoff from charge to beam. */
    public static final class CastOrigin {
        private final World world;
        private final int slot;
        private boolean cancelled;

        public CastOrigin(World world, int slot) {
            this.world = world;
            this.slot = slot;
        }

        public World world() { return world; }
        public int slot() { return slot; }

        public static CastOrigin take(Player player) {
            return player == null ? null : new CastOrigin(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        public boolean owns(SpiritAbility cast, String abilityName) {
            final Player owner = cast.getPlayer();
            final var bending = cast.getBendingPlayer();
            if (cancelled || owner == null || bending == null || owner.getWorld() != world) return false;
            Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(owner);
            return abilityName.equalsIgnoreCase((saved == null ? bending.getAbilities() : saved).get(slot));
        }
    }

    /** Light and dark preparations and their released beams share the same held-input lane. */
    public static boolean hasCast(Player player) {
        return heldBeam(player) != null;
    }

    public static boolean reserves(Player player, String boundName) {
        String held = heldBeam(player);
        return held != null && !held.equalsIgnoreCase(boundName);
    }

    public static void release(Player player) {
        interrupt(player, 0, null);
    }

    /** The binding event precedes the change to the profile's bind map. */
    public static void bindingChanged(Player player, int slot, String replacement) {
        if (slot >= 1 && slot <= 9) interrupt(player, slot, replacement);
    }

    private static void interrupt(Player player, int slot, String replacement) {
        SpiritAbility active = heldStage(player);
        if (active == null) return;
        CastOrigin origin = active instanceof Held held ? held.beamOrigin() : null;
        if (slot != 0 && (origin == null || origin.slot() != slot || parentName(active).equalsIgnoreCase(replacement))) return;
        if (origin != null) origin.cancelled = true;
        if (active.isStarted() && !active.isRemoved()) active.remove();
    }

    private static String heldBeam(Player player) {
        var stage = heldStage(player);
        return stage == null ? null : parentName(stage);
    }

    private static String parentName(SpiritAbility cast) {
        return cast instanceof DarkBeam || cast instanceof DarkBeamCharge ? "DarkBeam" : "LightBeam";
    }

    private static SpiritAbility heldStage(Player player) {
        if (player == null) return null;
        var opening = starting.get(player.getUniqueId());
        if (opening != null) return opening;
        for (var type : STAGES) {
            var stage = CoreAbility.getAbility(player, type);
            if (stage != null && !stage.isRemoved()) return stage;
        }
        return null;
    }

    /** Reserve capacity across synchronous start events, before CoreAbility registers the instance. */
    public static void startIfAvailable(SpiritAbility cast, Runnable start) {
        Player player = cast.getPlayer();
        if (player == null || hasCast(player)) return;
        Set<UUID> owners = new HashSet<>(starting.keySet());
        for (var type : STAGES) {
            for (var stage : CoreAbility.getAbilities(type)) {
                if (!stage.isRemoved()) owners.add(stage.getPlayer().getUniqueId());
            }
        }
        if (owners.size() >= MAX_OWNERS) return;
        UUID owner = player.getUniqueId();
        starting.put(owner, cast);
        try {
            start.run();
            CastOrigin origin = cast instanceof Held held ? held.beamOrigin() : null;
            if (cast.isStarted() && !cast.isRemoved() && origin != null && !origin.owns(cast, parentName(cast))) cast.remove();
        } finally {
            starting.remove(owner);
        }
    }

    /** The normal window includes tick 200. Allow one second to punch even with a long custom charge. */
    public static boolean preparationExpired(long age, long chargeTicks) {
        return age > Math.max(200L, chargeTicks + 20L);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark) {
        this(ability, dark, null);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark, CastOrigin castOrigin) {
        this.ability = ability;
        this.dark = dark;
        this.castOrigin = castOrigin;
    }

    public boolean retainsOrigin() {
        return castOrigin == null || castOrigin.owns(ability, ability.getName());
    }

    public CastOrigin origin() { return castOrigin; }

    public void advance(double range, double damage, double width) {
        var player = ability.getPlayer();
        Location eye = player.getEyeLocation();
        this.aim = eye.getDirection();
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        ++age;
        this.reach = Double.isFinite(range) ? Math.clamp(range, 0, 64) * Math.min(1, age / 4.0) : 0;
        this.damage = Double.isFinite(damage) ? Math.max(0, damage) : 0;
        this.width = Double.isFinite(width) ? Math.clamp(width, .15, 3) : .65;
        pending.add(this);
    }

    /** Wait for moving barriers to progress before sampling this tick's beam. */
    private void trace() {
        Location eye = ability.getPlayer().getEyeLocation();
        aim = eye.getDirection();
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        if (!AirMovementRoute.permitted(ability, eye, new Vector())) {
            ability.remove();
            return;
        }
        if (!visible(eye, start, .08)) {
            start = eye;
            end = eye.clone();
            return;
        }
        if (blocked(start, true)) return;
        for (double d = .25; d <= reach; d += .25) {
            if (!ready()) return;
            Location next = start.clone().add(aim.clone().multiply(d));
            if (!visible(end, next, .08) || blocked(next, true)) break;
            end = next;
        }
    }

    /** Resolve all current opposing volumes before any beam renders or damages a target. */
    public static void resolvePending() {
        if (pending.isEmpty()) return;
        final var frame = List.copyOf(pending);
        pending.clear();
        for (SpiritBeam beam : frame) {
            try {
                if (beam.readyToResolve()) beam.trace();
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
        for (int i = 0; i < frame.size(); i++) {
            final SpiritBeam first = frame.get(i);
            try {
                if (!first.readyToResolve()) continue;
                for (int j = i + 1; j < frame.size(); j++) {
                    final SpiritBeam second = frame.get(j);
                    if (second.ready() && first.clash(second)) break;
                }
            } catch (RuntimeException failure) {
                first.fail(failure);
            }
        }
        for (SpiritBeam beam : frame) {
            try {
                if (beam.readyToResolve()) beam.displayAndHit();
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private boolean ready() {
        var player = ability.getPlayer();
        return aim != null && start != null && end != null && ability.isStarted() && !ability.isRemoved()
                && player != null && player.isOnline() && !player.isDead() && player.isSneaking()
                && player.getWorld().equals(start.getWorld());
    }

    private boolean readyToResolve() {
        var bending = ability.getBendingPlayer();
        // A permission hook may itself interrupt the cast or change its slot.
        if (ready() && retainsOrigin() && bending != null && (dark ? bending.canBendIgnoreBinds(ability)
                : bending.canBendIgnoreBindsCooldowns(ability)) && ready() && retainsOrigin()) return true;
        if (ability.isStarted() && !ability.isRemoved()) ability.remove();
        return false;
    }

    /** Project onto each finite beam. A beam stopped at its origin can still clash at that point. */
    private Location contact(SpiritBeam other) {
        Vector offset = other.start.toVector().subtract(start.toVector());
        double length = start.distance(end);
        double otherLength = other.start.distance(other.end);
        double along = offset.dot(aim);
        double across = offset.dot(other.aim);
        double cosine = aim.dot(other.aim);
        double denominator = 1 - cosine * cosine;
        double first = denominator * length * length * otherLength * otherLength < 1e-9
                ? 0 : Math.clamp((along - cosine * across) / denominator, 0, length);
        double second = Math.clamp(cosine * first - across, 0, otherLength);
        first = Math.clamp(along + cosine * second, 0, length);
        Vector a = aim.clone().multiply(first);
        Vector b = offset.add(other.aim.clone().multiply(second));
        return a.distanceSquared(b) > .55 * .55 ? null : start.clone().add(a.midpoint(b));
    }

    private boolean clash(SpiritBeam other) {
        if (dark == other.dark || !start.getWorld().equals(other.start.getWorld())
                || !org.bukkit.util.BoundingBox.of(start, end).expand(.55)
                        .overlaps(org.bukkit.util.BoundingBox.of(other.start, other.end))) return false;
        Location impact = contact(other);
        if (impact == null || !other.readyToResolve()) return false;
        if (!AirMovementRoute.permitted(ability, impact, new Vector())
                || !AirMovementRoute.permitted(other.ability, impact, new Vector())
                || !ready() || !other.ready()) return false;
        impact.getWorld().spawnParticle(Particle.FLASH, impact, 1, org.bukkit.Color.WHITE);
        impact.getWorld().spawnParticle(Particle.END_ROD, impact, 20, .5, .5, .5, 0);
        // Retire both frames before invoking either ability's normal cleanup/cooldown.
        this.aim = null;
        other.aim = null;
        try {
            ability.remove();
        } finally {
            other.ability.remove();
        }
        return true;
    }

    private void fail(RuntimeException failure) {
        org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to resolve " + ability.getName(), failure);
        try {
            ability.remove();
        } catch (RuntimeException cleanup) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to remove " + ability.getName(), cleanup);
        } finally {
            close();
        }
    }

    private void displayAndHit() {
        var player = ability.getPlayer();
        double length = start.distance(end);
        if (length == 0) {
            clearDisplays();
            return;
        }
        render(length, aim, width);
        if (!readyToResolve() || damage <= 0) return;
        hits.values().removeIf(hit -> hit <= age);
        if (hits.size() >= MAX_RECENT_HITS) return;
        var bounds = org.bukkit.util.BoundingBox.of(start, end).expand(.8);
        Set<UUID> attempted = new HashSet<>();
        for (var entity : start.getWorld().getNearbyEntities(bounds)) {
            if (!ready() || hits.size() >= MAX_RECENT_HITS) return;
            if (!(entity instanceof LivingEntity living) || hits.containsKey(living.getUniqueId())
                    || !opponent(player, living)) continue;
            var box = living.getBoundingBox().expand(.8);
            if (!box.contains(start.toVector()) && box.rayTrace(start.toVector(), aim, length) == null) continue;
            Location center = living.getBoundingBox().getCenter().toLocation(living.getWorld());
            if (!visible(start, center, .05) || blocked(center, false)
                    || !attempted.add(living.getUniqueId())) continue;
            if (!readyToResolve()) return;
            if (!stillAtContact(player, living, center)) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(living, damage, ability);
            if (!readyToResolve()) return;
            if (living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            hits.put(living.getUniqueId(), age + REHIT_TICKS);
            if (dark) {
                for (var effect : List.copyOf(living.getActivePotionEffects())) {
                    if (!readyToResolve() || !stillAtContact(player, living, center)) break;
                    // Potion listeners may replace a different effect while an earlier one is being removed.
                    if (!effect.equals(living.getPotionEffect(effect.getType()))) continue;
                    living.removePotionEffect(effect.getType());
                }
            }
        }
    }

    private boolean stillAtContact(Player player, LivingEntity target, Location center) {
        return opponent(player, target) && AirMovementRoute.permitted(ability, target.getLocation(), new Vector())
                && ready() && retainsOrigin() && target.getWorld() == center.getWorld()
                && target.getBoundingBox().getCenter().distanceSquared(center.toVector()) <= .01;
    }

    private boolean opponent(Player player, LivingEntity target) {
        return Methods.canHarm(ability, target)
                && !GeneralMethods.isRegionProtectedFromBuild(ability, player.getLocation());
    }

    private boolean visible(Location from, Location to, double width) {
        return from.getWorld().equals(to.getWorld())
                && !GeneralMethods.isRegionProtectedFromBuild(ability, to)
                && AirMovementRoute.clear(ability, from, to.toVector().subtract(from.toVector()), width);
    }

    private boolean blocked(Location point, boolean impact) {
        if (AirShield.blocksAttack(ability, point)) return true;
        for (Shelter shelter : CoreAbility.getAbilities(Shelter.class)) {
            Player defender = shelter.getPlayer();
            if (defender == ability.getPlayer() || defender.getWorld() != point.getWorld() || shelter.isRemoved()) continue;
            Location center = shelter.getLocation();
            double radius = shelter.getCollisionRadius();
            if (center == null || center.getWorld() != point.getWorld()
                    || center.distanceSquared(point) > radius * radius
                    || GeneralMethods.isRegionProtectedFromBuild(shelter, defender.getLocation())
                    || !shelter.protects(point)) continue;
            if (impact) point.getWorld().spawnParticle(Particle.FIREWORK, point, 8, .1, .1, .1, 0);
            return true;
        }
        for (SurgeWall wall : CoreAbility.getAbilities(SurgeWall.class)) {
            Player defender = wall.getPlayer();
            if (defender == ability.getPlayer() || defender.getWorld() != point.getWorld()
                    || !defender.isOnline() || defender.isDead() || !defender.isSneaking()
                    || wall.isRemoved() || !wall.isProgressing() || !wall.isForming() || wall.isFrozen()) continue;
            Location center = wall.getLocation();
            if (center == null || center.getWorld() != point.getWorld()) continue;
            Vector offset = point.toVector().subtract(center.toVector());
            double depth = offset.dot(defender.getEyeLocation().getDirection());
            if (Math.abs(depth) >= 1 || offset.lengthSquared() - depth * depth > wall.getRadius() * wall.getRadius()
                    || GeneralMethods.isRegionProtectedFromBuild(wall, defender.getLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(wall, point)) continue;
            if (nearWater(wall, point)) return true;
        }
        return false;
    }

    /** A formed Surge disc only intercepts near its own water. Frozen cells use the ordinary terrain check. */
    private static boolean nearWater(SurgeWall wall, Location point) {
        World world = point.getWorld();
        var cells = SurgeWall.getWallBlocks();
        if (cells.isEmpty()) return false;
        for (int x = point.getBlockX() - 2; x <= point.getBlockX() + 2; x++) {
            double dx = point.getX() - (x + .5);
            for (int z = point.getBlockZ() - 2; z <= point.getBlockZ() + 2; z++) {
                double dz = point.getZ() - (z + .5);
                double horizontal = dx * dx + dz * dz;
                if (horizontal > 1.6 * 1.6 || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = point.getBlockY() - 2; y <= point.getBlockY() + 2; y++) {
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
                    double dy = point.getY() - (y + .5);
                    if (horizontal + dy * dy > 1.6 * 1.6) continue;
                    var block = world.getBlockAt(x, y, z);
                    if (cells.get(block) == wall.getPlayer() && block.getType() == Material.WATER) return true;
                }
            }
        }
        return false;
    }

    private void render(double length, Vector direction, double width) {
        Material[] palette = dark ? new Material[]{Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.OBSIDIAN}
                : new Material[]{Material.LIGHT_BLUE_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Material.WHITE_CONCRETE};
        for (int i = 0; i < 3; i++) {
            if (!ready()) return;
            if (layers.size() <= i) {
                Material material = palette[i];
                BlockDisplay layer = start.getWorld().spawn(start, BlockDisplay.class, display -> {
                    display.setPersistent(false);
                    display.setBlock(material.createBlockData());
                    display.setGravity(false);
                    display.setInvulnerable(true);
                });
                if (!ready()) {
                    layer.remove();
                    return;
                }
                layers.add(layer);
            }
            BlockDisplay layer = layers.get(i);
            Location anchor = start.clone();
            anchor.setYaw(0);
            anchor.setPitch(0);
            if (!layer.isValid() || !layer.teleport(anchor) || !ready() || !layer.isValid()
                    || layer.getWorld() != anchor.getWorld() || layer.getLocation().distanceSquared(anchor) > .01) {
                if (!ability.isRemoved()) ability.remove();
                return;
            }
            float w = (float)(width * (i == 0 ? 1 : i == 1 ? .68 : .23) * (1 + .035 * Math.sin(age * .3)));
            Quaternionf rotation = new Quaternionf().rotationTo(new Vector3f(0,0,1), new Vector3f((float) direction.getX(), (float) direction.getY(), (float) direction.getZ()))
                    .rotateZ((float)(age * .035 + (i == 1 ? Math.PI / 4 : 0)));
            layer.setTransformation(new Transformation(rotation.transform(new Vector3f(-w/2,-w/2,0)), rotation,
                    new Vector3f(w,w,(float)length), new Quaternionf()));
        }
    }

    public Location getLocation() {
        return end != null ? end.clone() : ability.getPlayer() == null ? null : ability.getPlayer().getLocation();
    }

    public void close() {
        pending.remove(this);
        aim = null;
        hits.clear();
        clearDisplays();
    }

    private void clearDisplays() {
        final var displays = List.copyOf(layers);
        layers.clear();
        for (BlockDisplay layer : displays) {
            try {
                layer.remove();
            } catch (RuntimeException cleanup) {
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Unable to remove a Spirit Beam display", cleanup);
            }
        }
    }
}
