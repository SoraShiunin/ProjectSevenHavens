package com.projectsevenhavens.spirit.utilities;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** Finite Wish absorption. All entry points run on the server thread. */
public final class WishShield {
    private static final Map<Player, WishShield> ACTIVE = new IdentityHashMap<>();
    private static final PotionEffectType TYPE = PotionEffectType.ABSORPTION;
    private static final double EPSILON = .00001;
    private static boolean clearing;

    private final Player owner;
    private final World world;
    private final String ability;
    private final PotionEffect grant;
    private final long expires;
    private final int appliedAt;
    private boolean opening = true;
    private boolean observed;
    private boolean interrupted;
    private boolean closed;
    private double remaining;

    private WishShield(CoreAbility cast, double amount, long duration) {
        owner = cast.getPlayer();
        world = owner.getWorld();
        ability = cast.getName();
        int ticks = Math.clamp(duration, 1, 12000);
        int amplifier = Math.clamp((int) Math.ceil(amount / 4) - 1, 0, 15);
        // Spigot derives the icon flag from particles in both the potion event and the live snapshot.
        grant = new PotionEffect(TYPE, ticks, amplifier, false, false);
        expires = CoreAbility.getCurrentTick() + ticks;
        appliedAt = owner.getTicksLived();
    }

    /** Never borrow or extend an existing pool, even when it is smaller than the reward. */
    public static void install(CoreAbility cast, double amount, long duration) {
        Player target = cast.getPlayer();
        if (clearing || cast.isRemoved() || !Double.isFinite(amount) || amount <= 0 || amount > 1000
                || ACTIVE.size() >= 2048 || ACTIVE.containsKey(target)
                || target.hasPotionEffect(TYPE) || target.getAbsorptionAmount() != 0) return;
        WishShield shield = new WishShield(cast, amount, duration);
        ACTIVE.put(target, shield);
        boolean installed = false;
        try {
            if (!target.addPotionEffect(shield.grant) || !shield.observed || shield.interrupted
                    || !shield.grant.equals(target.getPotionEffect(TYPE))) return;
            shield.opening = false;
            shield.remaining = target.getAbsorptionAmount();
            if (!Double.isFinite(shield.remaining) || shield.remaining > (shield.grant.getAmplifier() + 1) * 4 + EPSILON) return;
            if (cast.isRemoved() || !shield.allowed() || shield.closed || shield.remaining <= 0) {
                shield.close();
                return;
            }
            if (!shield.owns()) return;
            // Only reduce the absorption granted by vanilla. Never create an attribute modifier.
            double desired = Math.min(amount, target.getAbsorptionAmount());
            if (desired < target.getAbsorptionAmount()) target.setAbsorptionAmount(desired);
            shield.remaining = target.getAbsorptionAmount();
            installed = true;
        } finally {
            shield.opening = false;
            if (!installed) ACTIVE.remove(target, shield);
        }
    }

    /** Called at MONITOR after cancellation checks. Bukkit exposes snapshots instead of effect identity. */
    public static void potionChanged(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player target) || !TYPE.equals(event.getModifiedType())) return;
        WishShield shield = ACTIVE.get(target);
        if (shield == null || event.getAction() == EntityPotionEffectEvent.Action.CHANGED && !event.isOverride()) return;
        if (shield.opening && !shield.observed && event.getOldEffect() == null && shield.grant.equals(event.getNewEffect())) {
            shield.observed = true;
            return;
        }
        shield.interrupted = true;
        if (!shield.opening) ACTIVE.remove(target, shield);
    }

    private boolean allowed() {
        if (!owner.isOnline() || !owner.isValid() || owner.isDead() || owner.getWorld() != world) return false;
        var point = owner.getLocation();
        return point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point) && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(owner, ability, point);
    }

    private boolean owns() {
        if (interrupted || owner.getAbsorptionAmount() > remaining + EPSILON) return false;
        var current = owner.getPotionEffect(TYPE);
        int expected = grant.getDuration() - (owner.getTicksLived() - appliedAt);
        return current != null && !current.isInfinite() && !current.isAmbient() && !current.hasParticles()
                && current.hasIcon() == grant.hasIcon()
                && current.getAmplifier() == grant.getAmplifier() && Math.abs(current.getDuration() - expected) <= 1;
    }

    public static void tick() {
        for (var shield : List.copyOf(ACTIVE.values())) {
            if (shield.opening || shield.closed) continue;
            if (CoreAbility.getCurrentTick() >= shield.expires || !shield.allowed() || !shield.owns()) shield.close();
            else shield.remaining = shield.owner.getAbsorptionAmount();
        }
    }

    private void close() {
        closed = true;
        if (!opening && ACTIVE.remove(owner, this) && owns()) owner.removePotionEffect(TYPE);
    }

    public static void release(Player player) {
        var shield = ACTIVE.get(player);
        if (shield != null) shield.close();
    }

    public static void clear() {
        if (clearing) return;
        clearing = true;
        try {
            for (var shield : List.copyOf(ACTIVE.values())) shield.close();
        } finally {
            clearing = false;
        }
    }
}
