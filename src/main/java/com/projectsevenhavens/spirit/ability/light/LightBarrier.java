package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.Comparator;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffectType;

public final class LightBarrier extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightBarrier.";
    private static final List<PotionEffectType> GRANTS = List.of(PotionEffectType.NIGHT_VISION,
            PotionEffectType.DOLPHINS_GRACE, PotionEffectType.GLOWING, PotionEffectType.SPEED, PotionEffectType.RESISTANCE);
    // Keep the precise player instance for releasing shared grants even during logout.
    private final Set<Player> recipients = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean committed;
    private boolean closing;
    private long begun;
    private long cooldown;
    private World world;
    private final int castSlot;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        LightBarrier cast = getAbility(player, LightBarrier.class);
        if (cast != null && !cast.isRemoved() && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        LightBarrier cast = getAbility(player, LightBarrier.class);
        if (cast != null && !cast.isRemoved() && !cast.committed) cast.advance(true);
    }

    public LightBarrier(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        if (bPlayer == null || !hasRoom() || hasAbility(player, LightBarrier.class) || Enlightenment.isPreparing(player) || !bPlayer.canBend(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        cooldown = SpiritModule.getConfig().getLong(PATH + "Cooldown", 21000);
        world = player.getWorld();
        if (!LightBarrier.reserve(player)) return;
        try {
            start(false);
        } finally {
            LightBarrier.unreserve(player);
        }
    }

    // Cover both variants during cancellable start callbacks, before CoreAbility registers the instance.
    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    static boolean reserve(Player player) {
        return hasRoom() && opening.add(player.getUniqueId());
    }

    static void unreserve(Player player) { opening.remove(player.getUniqueId()); }

    static boolean hasRoom() {
        return opening.size() + getAbilities(LightBarrier.class).size() + getAbilities(Enlightenment.class).size() < 256;
    }

    static boolean allowed(LightAbility cast, Location point) {
        World world = point.getWorld();
        return world == cast.getPlayer().getWorld() && point.getBlockY() >= world.getMinHeight()
                && point.getBlockY() < world.getMaxHeight() && world.getWorldBorder().isInside(point)
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(cast, point);
    }

    static boolean eligible(LightAbility cast, Player target) {
        Player owner = cast.getPlayer();
        if (cast.isRemoved() || !LightRecipients.eligible(owner, target) || !allowed(cast, target.getLocation())) return false;
        var profile = BendingPlayer.getBendingPlayer(target);
        return profile != null && !profile.isChiBlocked() && (target == owner || profile.hasElement(SpiritElement.LIGHT)
                || profile.hasElement(SpiritElement.NEUTRAL) && (cast instanceof LightBarrier || !profile.hasElement(SpiritElement.DARK)));
    }

    static java.util.List<Player> companions(LightAbility cast, double radius) {
        Player owner = cast.getPlayer();
        boolean barrier = cast instanceof LightBarrier;
        Location origin = barrier ? owner.getEyeLocation() : owner.getLocation();
        Location from = owner.getEyeLocation().add(0, barrier ? .2 : 0, 0);
        if (!Double.isFinite(radius) || radius <= 0 || !allowed(cast, from)) return java.util.List.of();
        return owner.getWorld().getNearbyEntities(origin, radius, radius, radius).stream()
                .filter(Player.class::isInstance).map(Player.class::cast)
                .filter(target -> target != owner && eligible(cast, target))
                .filter(target -> {
                    var center = target.getBoundingBox().getCenter();
                    var selection = barrier ? center : target.getLocation().toVector();
                    return origin.toVector().distanceSquared(selection) <= radius * radius
                            && AirMovementRoute.clear(cast, from, center.subtract(from.toVector()), .05);
                }).sorted(Comparator.comparingDouble(target -> origin.toVector().distanceSquared(target.getBoundingBox().getCenter())))
                .limit(8).toList();
    }

    private static boolean hostile(LightAbility cast, LivingEntity target) {
        Player owner = cast.getPlayer();
        if (cast.isRemoved() || !owner.isOnline() || owner.isDead() || target.isInvulnerable()
                || target.hasMetadata("BendingImmunity") || !Methods.canTargetOpponent(owner, target, cast)) return false;
        if (target instanceof Player other) {
            var profile = BendingPlayer.getBendingPlayer(other);
            return other.isOnline() && owner.canSee(other) && other.getGameMode() != GameMode.SPECTATOR
                    && other.getGameMode() != GameMode.CREATIVE && profile != null && profile.hasElement(SpiritElement.DARK);
        }
        return com.projectsevenhavens.spirit.utilities.SpiritFieldTargets.monster(target);
    }

    static void field(LightAbility cast, Location center, double radius, double damage, double repel, boolean strike) {
        if (!Double.isFinite(radius) || !allowed(cast, center)) return;
        boolean fixed = cast instanceof LightBarrier;
        int count = fixed ? 24 : 48;
        for (int i = 0; i < count; i++) {
            double y = 1 - 2 * (i + .5) / count, angle = i * 2.399963229728653;
            double ring = Math.sqrt(1 - y * y);
            Location point = center.clone().add(radius * ring * Math.cos(angle), radius * y, radius * ring * Math.sin(angle));
            if (!allowed(cast, point)) continue;
            if (fixed) LightMotes.glow(point, cast.getRunningTicks(), 1, .02);
            else Methods.displaySpellInstantParticle(point, 1, 0, 0, 0, 0);
        }
        double reach = radius + (fixed ? 0 : 1.85);
        Location from = center.clone().add(0, .2, 0);
        var nearby = center.getWorld().getNearbyEntities(center, reach, reach, reach).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(target -> hostile(cast, target))
                .sorted(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center))).toList();
        int checked = 0;
        for (LivingEntity target : nearby) {
            if (checked >= 64 || cast.isRemoved() || !allowed(cast, center)) return;
            if (!hostile(cast, target)) continue;
            var at = target.getBoundingBox().getCenter();
            double distance = at.distance(center.toVector());
            if (distance > reach || !fixed && distance < radius - 1.85
                    || !AirMovementRoute.clear(cast, from, at.clone().subtract(from.toVector()), .05)) continue;
            checked++;
            var delta = fixed ? at.subtract(center.toVector()).setY(0)
                    : target.getLocation().subtract(center).add(0, .5, 0).toVector();
            if (fixed) push(cast, target, delta, repel);
            if (!strike || !hostile(cast, target) || !Double.isFinite(damage)) continue;
            boolean hit = damage <= 0 || DamageHandler.damageEntityConfirmed(target, damage, cast);
            if (!fixed && hit) push(cast, target, delta, repel);
        }
    }

    private static void push(LightAbility cast, LivingEntity target, org.bukkit.util.Vector offset, double repel) {
        if (!Double.isFinite(repel) || repel <= 0 || offset.lengthSquared() < 1e-8 || !hostile(cast, target)
                || target.hasMetadata("BendingMovementImmunity")) return;
        GeneralMethods.trySetVelocity(cast, target, offset.normalize().multiply(Math.min(3, repel)),
                (affected, actual) -> affected == target && hostile(cast, target) && !target.hasMetadata("BendingMovementImmunity")
                        && AirMovementRoute.permitted(cast, target.getLocation(), actual));
    }

    public static boolean isPreparing(Player player) {
        final LightBarrier session = getAbility(player, LightBarrier.class);
        return session != null && session.isStarted() && !session.isRemoved() && !session.committed;
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public boolean consumesSustainedStamina() { return committed; }
    @Override public void progress() { advance(false); }

    private void advance(boolean releasing) {
        if (closing || player.getWorld() != world || !eligible(this, player) || !ownsBlessing()
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        var config = SpiritModule.getConfig();
        long age = getRunningTicks();
        if (!committed) {
            if (age > 200) { remove(); return; }
            int charge = Math.clamp(config.getInt(PATH + "ChargeTicks", 40), 1, 200);
            if (!releasing && player.isSneaking()) {
                if (age % 4 == 0 && allowed(this, player.getEyeLocation())) LightMotes.glow(player.getEyeLocation(), age, 3, .25);
                return;
            }
            if (age < charge || !Stamina.spend(this, false)) { remove(); return; }
            committed = true;
            begun = age;
            recipients.add(player);
            double radius = Math.clamp(config.getDouble(PATH + "ShareRadius", 1.5), 0, 8);
            recipients.addAll(companions(this, radius));
            world.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, .3F, 1F);
            Methods.spawnParticle(Particle.BLOCK, player.getEyeLocation(), 8, .25F, .25F, .25F, 0F,
                    org.bukkit.Material.GLOWSTONE.createBlockData());
        }
        if (age - begun >= Math.clamp(config.getInt(PATH + "DurationTicks", 280), 1, 2400)) { remove(); return; }
        for (Player target : List.copyOf(recipients)) {
            if (closing) return;
            if (!eligible(this, target)) drop(target);
        }
        if (closing || !recipients.contains(player)) { remove(); return; }
        int bonus = Math.min(Math.clamp(config.getInt(PATH + "CompanionLevelCap", 3), 0, 8), recipients.size() - 1);
        int speed = Math.clamp((long) config.getInt(PATH + "EffectLevel", 3) + bonus, 0, 16);
        int resistance = Math.clamp(config.getInt(PATH + "ResistanceLevel", 2), 0, 16);
        for (Player target : List.copyOf(recipients)) {
            for (var type : GRANTS) {
                if (closing || !recipients.contains(target) || !eligible(this, target)) break;
                int level = type == PotionEffectType.RESISTANCE ? resistance
                        : type == PotionEffectType.SPEED ? speed : Math.max(1, speed);
                if (level == 0) SpiritBuffs.release(target, this, type);
                else SpiritBuffs.maintain(target, this, type, level - 1);
            }
        }
        if (!releasing && !closing && age % 5 == 0 && config.getBoolean(PATH + "DarkField", true)) {
            field(this, player.getLocation().add(0, 1, 0), setting("FieldRadius", 4, 0, 12),
                    setting("Damage", 3, 0, 200), setting("Repel", .3, 0, 3), age % 20 == 0);
        }
    }

    private static double setting(String key, double fallback, double min, double max) {
        double value = SpiritModule.getConfig().getDouble(PATH + key, fallback);
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    /** Disconnect, death and world changes can also end a grant from someone else's barrier. */
    public static void unshare(Player target) {
        for (LightBarrier barrier : List.copyOf(getAbilities(LightBarrier.class))) {
            if (barrier.player != target) barrier.drop(target);
        }
    }

    private void drop(Player target) {
        if (!recipients.remove(target)) return;
        for (var type : GRANTS) SpiritBuffs.release(target, this, type);
    }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        try {
            for (Player target : List.copyOf(recipients)) drop(target);
            if (committed) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    public static final class DamageListener implements Listener {
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onAbilityDamage(AbilityDamageEntityEvent event) {
            if (event.getAbility().getElement() != SpiritElement.LIGHT || event.getAbility() instanceof LightBarrier
                    || event.getSource() == null || event.getDamage() <= 0) return;
            Player source = event.getSource();
            double multiplier = 1;
            for (LightBarrier barrier : List.copyOf(getAbilities(LightBarrier.class))) {
                if (barrier.committed && !barrier.closing && barrier.recipients.contains(source)
                        && barrier.player.getWorld() == barrier.world && eligible(barrier, barrier.player) && eligible(barrier, source)) {
                    int company = 0;
                    for (Player companion : List.copyOf(barrier.recipients)) {
                        if (companion != barrier.player && eligible(barrier, companion)) company++;
                    }
                    if (barrier.closing || !barrier.recipients.contains(source)) continue;
                    multiplier *= setting("DamageMultiplier", 1.25, 1, 4)
                            + Math.min(setting("CompanionDamageCap", .75, 0, 2),
                                    company * setting("CompanionDamageStep", .15, 0, 1));
                }
            }
            // The native damage attribute is capped after applying all eligible providers.
            if (multiplier > 1 && Double.isFinite(event.getDamage()))
                event.setDamage(Math.min(1e9, event.getDamage() * multiplier));
        }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player.getLocation(); }
    @Override public String getName() { return "LightBarrier"; }
    @Override public String getAbilityType() { return SpiritAbility.DEFENSE; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public String getDescription() { return "Share protective and mobility effects with nearby Spirits and strengthen their Light Spirit damage. A defensive aura repels nearby monsters and hostile Dark Spirits."; }
    @Override public String getInstructions() { return "Hold sneak to charge, then release near ally Spirits to share the barrier. It follows you until it expires."; }
}
