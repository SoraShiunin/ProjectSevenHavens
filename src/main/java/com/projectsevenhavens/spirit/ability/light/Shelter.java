package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** A protective shell forms when its light reaches the selected recipient. */
public final class Shelter extends LightAbility {
    private static final String CONFIG = "Abilities.Spirits.LightSpirit.Shelter.";
    private static final int CAP = 128;
    public enum ShelterType { CLICK, SHIFT }

    private final Map<UUID,Long> lifted = new HashMap<>(), struck = new HashMap<>();
    private final java.util.Set<UUID> intercepted = new java.util.HashSet<>();
    private final SpiritShards shell = new SpiritShards(12);
    private final World castWorld;
    private final int castSlot;
    private boolean self, committed, knockedOut, blockArrows, removeIfFar, removeOnDamage, retargeting;
    private UUID recipient;
    private Location center;
    private EffectTravel.Flight light;
    private long formed;
    private double push, removeRange, hostileDamage, darkDamage, allDamage;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DURATION) private long duration;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private long retargetAt, retargetDelay;
    private int retargets;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Shelter cast = getAbility(player, Shelter.class);
        if (cast != null && !cast.isRemoved() && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        Shelter cast = getAbility(player, Shelter.class);
        if (cast != null && !cast.isRemoved() && cast.self) cast.remove();
    }

    public static void punch(Player player) {
        Shelter active = getAbility(player, Shelter.class);
        if (active == null) new Shelter(player, ShelterType.CLICK);
        else active.retarget();
    }

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public Shelter(Player player, ShelterType type) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        self = type == ShelterType.SHIFT;
        if (bPlayer == null || !bPlayer.canBend(this) || bPlayer.isOnCooldown(recovery())
                || hasAbility(player, Shelter.class) || getAbilities(Shelter.class).size() >= 256) return;
        var cfg = SpiritModule.getConfig();
        String mode = self ? "Self." : "Others.";
        range = finite(cfg.getDouble(CONFIG + "Others.Range", 5), .1, 16, 5);
        duration = Math.clamp(cfg.getLong(CONFIG + "Duration", 3000), 50, 60_000);
        cooldown = Math.clamp(cfg.getLong(CONFIG + mode + "Cooldown", self ? 5200 : 10000), 0, 60_000);
        retargetDelay = Math.clamp(cfg.getLong(CONFIG + "Others.ClickDelay", 2000), 0, 60_000) / 50;
        radius = finite(cfg.getDouble(CONFIG + mode + "Radius", 3), .1, 12, 3);
        push = finite(cfg.getDouble(CONFIG + mode + "KnockbackPower", 1), 0, 2, 1);
        removeRange = finite(cfg.getDouble(CONFIG + "RemoveIfFarAway.Range", 5), .1, 64, 5);
        removeIfFar = cfg.getBoolean(CONFIG + "RemoveIfFarAway.Enabled", false);
        removeOnDamage = cfg.getBoolean(CONFIG + "RemoveOnDamage", false);
        blockArrows = cfg.getBoolean(CONFIG + mode + "BlockArrows", true);
        hostileDamage = finite(cfg.getDouble(CONFIG + "HostileMobDamage", 1), 0, 200, 1);
        darkDamage = finite(cfg.getDouble(CONFIG + "DarkSpiritDamage", 0), 0, 200, 0);
        allDamage = finite(cfg.getDouble(CONFIG + "DamageAll", 0), 0, 200, 0);
        LivingEntity selected = self ? player : aim();
        if (selected == null || !locate(selected)) return;
        recipient = selected.getUniqueId();
        var id = player.getUniqueId();
        if (getAbilities(Shelter.class).size() + opening.size() >= 256 || !opening.add(id)) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        if (!isStarted() || isRemoved()) return;
        if (!ownsCast() || !bPlayer.canBendIgnoreBindsCooldowns(this) || !locate(selected)) {
            remove();
            return;
        }
        if (!self) light = new EffectTravel.Flight(player.getEyeLocation(), 1);
        committed = true;
        retargetAt = retargetDelay;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .1f, 2f);
    }

    private static double finite(double n, double min, double max, double fallback) {
        return Double.isFinite(n) ? Math.clamp(n, min, max) : fallback;
    }

    private String recovery() { return self ? "ShelterSelf" : "ShelterOthers"; }

    private boolean ownsCast() {
        if (isRemoved() || !player.isOnline() || player.isDead() || bPlayer == null || castWorld == null || player.getWorld() != castWorld) return false;
        // A temporary multi-ability overlay is not a change to the remembered underlying hotbar bind.
        final Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(player);
        final Map<Integer, String> binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean allowed(Location at) {
        return at.getWorld() == castWorld && player.getWorld() == castWorld
                && at.getBlockY() >= castWorld.getMinHeight() && at.getBlockY() < castWorld.getMaxHeight()
                && castWorld.getWorldBorder().isInside(at) && castWorld.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    private static boolean npc(Entity entity) { return entity.hasMetadata("NPC") || entity.hasMetadata("citizens_npc"); }

    private boolean locate(LivingEntity target) {
        if (!LightRecipients.eligible(player, target) || !allowed(target.getLocation())
                || target.getLocation().distanceSquared(player.getLocation()) > 64 * 64) return false;
        Location at = self ? player.getLocation().add(0, 1, 0)
                : target.getBoundingBox().getCenter().toLocation(target.getWorld());
        if (!allowed(at) || !self && removeIfFar && at.distanceSquared(player.getLocation()) > removeRange * removeRange) return false;
        center = at;
        return true;
    }

    /** Resolve contact before a spell can hit and disappear between scheduled collision passes. */
    public static boolean blocksAttack(SpiritAbility attack, Location point) {
        return blocksAttack(attack, point, true);
    }

    public static boolean blocksAttack(SpiritAbility attack, Location point, boolean impact) {
        for (Shelter shelter : getAbilities(Shelter.class)) {
            Player defender = shelter.getPlayer();
            if (defender == attack.getPlayer() || defender.getWorld() != point.getWorld() || shelter.isRemoved()) continue;
            Location center = shelter.center;
            double radius = shelter.getCollisionRadius();
            if (center == null || center.getWorld() != point.getWorld()
                    || center.distanceSquared(point) > radius * radius
                    || GeneralMethods.isRegionProtectedFromBuild(shelter, defender.getLocation())
                    || !shelter.protects(point)) continue;
            if (impact && !attack.isRemoved() && !GeneralMethods.isRegionProtectedFromBuild(attack, point)) {
                point.getWorld().spawnParticle(Particle.FIREWORK, point, 8, .1, .1, .1, 0);
            }
            return true;
        }
        return attack.isRemoved();
    }

    /** Read the live recipient position for a barrier contact between ordinary progress calls. */
    public boolean protects(Location at) {
        if (at == null || light != null || !committed || knockedOut || recipient == null || !ownsCast()
                || self && !player.isSneaking() || getRunningTicks() >= Math.clamp(duration, 50, 60_000) / 50
                || !allowed(at) || !bPlayer.canBendIgnoreBindsCooldowns(this)) return false;
        Entity current = Bukkit.getEntity(recipient);
        if (!(current instanceof LivingEntity living) || !locate(living)) return false;
        double size = shellSize();
        return committed && !isRemoved() && !knockedOut && center.distanceSquared(at) <= size * size;
    }

    private LivingEntity aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), delta = eye.getDirection().multiply(finite(range, .1, 16, 5));
        double closest = range * range;
        LivingEntity best = null;
        int scanned = 0;
        for (var candidate : player.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (++scanned > CAP) break;
            if (!(candidate instanceof LivingEntity living) || living == player || !LightRecipients.eligible(player, living)
                    || !allowed(living.getLocation())) continue;
            Vector spot = living.getBoundingBox().getCenter();
            double d = spot.distanceSquared(start);
            double precision = Math.max(.8, living.getBoundingBox().getWidthX() / 2);
            if (d > closest || segmentDistanceSquared(start, delta, spot) >= precision * precision) continue;
            var at = spot.toLocation(eye.getWorld());
            if (!allowed(at) || !clear(eye, at)) continue;
            best = living;
            closest = d;
        }
        return best;
    }

    static double segmentDistanceSquared(Vector start, Vector step, Vector point) {
        Vector ab = point.clone().subtract(start);
        double length = step.lengthSquared();
        if (length <= 1e-10) return ab.lengthSquared();
        double t = Math.clamp(ab.dot(step) / length, 0, 1);
        return ab.subtract(step.clone().multiply(t)).lengthSquared();
    }

    static boolean approaching(Vector start, Vector velocity, Vector center, double radius) {
        return velocity.dot(center.clone().subtract(start)) > 0
                && segmentDistanceSquared(start, velocity, center) <= radius * radius;
    }

    private void retarget() {
        if (retargeting || light != null || self || !committed || knockedOut || getRunningTicks() < retargetAt || retargets >= 16
                || getRunningTicks() >= Math.clamp(duration, 50, 60_000) / 50) return;
        retargeting = true;
        try {
            if (!ownsCast() || !bPlayer.canBendIgnoreBindsCooldowns(this)) return;
            var target = aim();
            if (target == null || target.getUniqueId().equals(recipient) || !locate(target)
                    || !committed || knockedOut || !ownsCast()) return;
            recipient = target.getUniqueId();
            light = new EffectTravel.Flight(player.getEyeLocation(), 1);
            retargetAt = getRunningTicks() + retargetDelay;
            retargets++;
            shell.clear();
        } finally {
            retargeting = false;
        }
    }

    @Override public void progress() {
        long age = getRunningTicks();
        Entity target = recipient == null ? null : Bukkit.getEntity(recipient);
        if (!committed || knockedOut || !player.isOnline() || player.isDead() || self && !player.isSneaking()
                || age >= Math.clamp(duration, 50, 60_000) / 50 || !ownsCast() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !(target instanceof LivingEntity living) || !locate(living)) {
            remove();
            return;
        }
        if (light != null) {
            if (center.distanceSquared(player.getEyeLocation()) > (range + 1) * (range + 1)) { remove(); return; }
            if (!light.deliver(this, center, Particle.END_ROD)) return;
            light = null;
            formed = age;
        }
        double size = shellSize();
        if (size <= 0) return;
        if (age == formed || age % 2 == 0) draw(size, age);
        if (isRemoved() || !committed) return;
        if (blockArrows) catchArrows(target, size);
        int scanned = 0;
        for (Entity near : center.getWorld().getNearbyEntities(center, size + 2, size + 2, size + 2,
                entity -> entity instanceof LivingEntity)) {
            if (++scanned > CAP) break;
            if (isRemoved() || !committed) return;
            if (near == player || near.getUniqueId().equals(recipient)) continue;
            if (near instanceof LivingEntity inside) affect(inside, size, age);
        }
    }

    private void draw(double radius, long age) {
        // Thin facets follow the surface of the ward. The gold crown turns the other way.
        float scale = (float) Math.min(1, radius / 2);
        for (int i = 0; i < 12 && !isRemoved(); i++) {
            boolean crown = i >= 8;
            double angle = crown ? (i - 8) * Math.PI / 2 - age * .035 : i * Math.PI / 4 + age * .025;
            double elevation = crown ? Math.PI / 4 : .12 * Math.sin(age * .12 + i * Math.PI / 2);
            double ring = radius * Math.cos(elevation);
            var point = center.clone().add(ring * Math.cos(angle), radius * Math.sin(elevation), ring * Math.sin(angle));
            if (!allowed(point)) shell.hide(i);
            else shell.place(i, point, crown ? SpiritPalette.LIGHT.accent : SpiritPalette.LIGHT.core,
                    .055f * scale, (crown ? .65f : .85f) * scale, .22f * scale, -angle, elevation);
        }
        for (int i = 0; i < 16 && !isRemoved(); i++) {
            double y = 1 - 2 * (i + .5) / 16;
            double ring = Math.sqrt(1 - y * y), angle = i * 2.3999632297 + age * .12;
            var point = center.clone().add(radius * ring * Math.cos(angle), radius * y, radius * ring * Math.sin(angle));
            if (allowed(point)) Methods.displaySpellInstantParticle(point, 1, 0, 0, 0, 0);
        }
    }

    private void catchArrows(Entity target, double size) {
        double extent = size + 2;
        int scanned = 0;
        for (Entity near : center.getWorld().getNearbyEntities(center, extent, extent, extent,
                entity -> entity instanceof AbstractArrow
                        && (entity.getType() == EntityType.ARROW || entity.getType() == EntityType.SPECTRAL_ARROW))) {
            if (++scanned > CAP || isRemoved()) break;
            if (near instanceof AbstractArrow arrow) intercept(arrow, target, size);
        }
    }

    private void intercept(AbstractArrow arrow, Entity target, double size) {
        if (intercepted.size() >= CAP || intercepted.contains(arrow.getUniqueId())
                || !arrow.isValid() || arrow.isDead() || arrow.isInBlock()) return;
        Location at = arrow.getLocation();
        if (!allowed(at) || arrow.getShooter() == player || arrow.getShooter() == target
                || !approaching(at.toVector(), arrow.getVelocity(), center.toVector(), size)) return;
        if (arrow.getShooter() instanceof Player shooter) {
            if (!player.getWorld().getPVP() || BendingBoardManager.isTeammate(player, shooter)) return;
        }
        if (!committed || !ownsCast() || !intercepted.add(arrow.getUniqueId())) return;
        at.getWorld().spawnParticle(Particle.FIREWORK, at, 8, .1, .1, .1, .1);
        arrow.remove();
    }

    private void affect(LivingEntity target, double size, long tick) {
        var at = target.getBoundingBox().getCenter().toLocation(center.getWorld());
        if (target instanceof Player other && (!other.isOnline() || !player.canSee(other)
                || other.getGameMode() == org.bukkit.GameMode.SPECTATOR || other.getGameMode() == org.bukkit.GameMode.CREATIVE)) return;
        if (target instanceof ArmorStand || npc(target) || target.isInvulnerable()
                || target.hasMetadata("BendingImmunity") || at.distanceSquared(center) > size * size
                || !allowed(at) || !Methods.canTargetOpponent(player, target, this) || !clear(center, at)) return;
        Vector outward = at.toVector().subtract(center.toVector());
        if (outward.lengthSquared() <= 1e-10) outward.setY(1);
        if (!target.hasMetadata("BendingMovementImmunity")) {
            Vector velocity = outward.normalize().multiply(push).add(new Vector(0, .1, 0));
            boolean moved = GeneralMethods.trySetVelocity(this, target, velocity, (affected, actual) ->
                    affected == target && committed && ownsCast() && !target.hasMetadata("BendingMovementImmunity")
                    && Methods.canTargetOpponent(player, target, this)
                    && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, target.getLocation(), actual));
            if (moved && due(lifted, target.getUniqueId(), tick)) target.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 60, 1));
        }
        if (!committed || !ownsCast() || !Methods.canTargetOpponent(player, target, this)) return;
        double damage = allDamage + (SpiritFieldTargets.monster(target) ? hostileDamage : 0);
        if (target instanceof Player other) {
            var profile = BendingPlayer.getBendingPlayer(other);
            if (profile != null && profile.hasElement(SpiritElement.DARK)) damage += darkDamage;
        }
        if (damage > 0 && due(struck, target.getUniqueId(), tick)) DamageHandler.damageEntity(target, damage, this);
    }

    private static boolean due(Map<UUID,Long> seen, UUID id, long tick) {
        if (seen.getOrDefault(id, 0L) > tick || !seen.containsKey(id) && seen.size() >= CAP) return false;
        seen.put(id, tick + 20);
        return true;
    }

    private boolean clear(Location begin, Location end) {
        Vector step = end.toVector().subtract(begin.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, begin, step, .1);
    }

    @Override public void remove() {
        shell.close();
        if (committed) { committed = false; bPlayer.addCooldown(recovery(), cooldown, false); }
        super.remove();
    }
    @Override public long getCooldown() { return cooldown; }
    private double shellSize() {
        return light != null ? 0 : EffectTravel.reach(getRunningTicks() - formed + 1, 1, finite(radius, .1, 12, 3));
    }

    @Override public Location getLocation() { return light != null ? light.head() : center == null ? null : center.clone(); }
    @Override public double getCollisionRadius() { return shellSize(); }
    @Override public boolean isCollidable() { return light == null && committed && !isRemoved(); }
    @Override public String getName() { return "Shelter"; }
    @Override public String getAbilityType() { return DEFENSE; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }

    public static final class DamageWatch implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDamage(EntityDamageEvent event) {
            if (event.getFinalDamage() <= 0) return;
            for (Shelter shelter : getAbilities(Shelter.class)) {
                if (shelter.committed && shelter.light == null && shelter.removeOnDamage
                        && event.getEntity().getUniqueId().equals(shelter.recipient)) shelter.knockedOut = true;
            }
        }
    }
}
