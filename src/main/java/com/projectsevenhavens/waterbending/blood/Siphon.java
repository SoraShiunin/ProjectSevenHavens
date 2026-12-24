package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A confirmed hit sends one stream back. Healing starts only when it reaches the caster. */
public final class Siphon extends BloodAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private LivingEntity target;
    private World world;
    private int duration;
    private double range, damage;
    private BloodTargets.Pulse outbound;
    private EffectTravel.Flight returning;
    private Location source;
    private long drainedAt;

    public Siphon(Player player) { this(player, null); }

    public Siphon(Player player, Entity contact) {
        super(player);
        if (bPlayer == null || hasAbility(player, Siphon.class) || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this)) return;
            world = player.getWorld();
            range = Math.clamp(Wilds.number(this, "range", 6), 1, 24);
            duration = Math.clamp(Wilds.ticks(this, "duration", 34), 1, 200);
            damage = Math.clamp(Wilds.number(this, "damage", 3), 0, 1_000_000);
            target = contact == null ? BloodTargets.focus(this, range)
                    : contact instanceof LivingEntity living ? living : null;
            if (!(damage > 0) || target == null || !validTarget()) return;
            start(false);
            if (!CastChecks.active(this) || !bPlayer.canBendIgnoreBinds(this) || !validTarget()
                    || contact == null && BloodTargets.focus(this, range) != target
                    || !CastChecks.active(this) || !Stamina.spend(this, false)) { remove(); return; }
            ChatUtil.castStarted(this);
            bPlayer.addCooldown(this);
            if (contact == null) outbound = new BloodTargets.Pulse(this);
            else drain();
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private void drain() {
        outbound = null;
        source = BloodTargets.center(target);
        if (!CastChecks.maintain(this, false) || !validTarget()
                || !DamageHandler.damageEntityConfirmed(target, damage, this)
                || !CastChecks.active(this) || player.getWorld() != world) { remove(); return; }
        drainedAt = getRunningTicks();
        returning = new EffectTravel.Flight(source, Math.max(.35, range / Math.max(1, duration - 2)));
    }

    private boolean validTarget() {
        return player.getWorld() == world && BloodTargets.eligible(this, target)
                && BloodTargets.reachable(this, target, range);
    }

    @Override public void progress() {
        if (player.getWorld() != world || !CastChecks.maintain(this, false)) { remove(); return; }
        if (outbound != null) {
            if (!validTarget() || !outbound.advance(this, target, range)) { remove(); return; }
            if (outbound.arrived()) drain();
            return;
        }
        Location to = player.getLocation().add(0, 1, 0);
        if (returning == null || getRunningTicks() - drainedAt > duration
                || source.distanceSquared(to) > range * range * 9 || !returning.advance(this, to)) { remove(); return; }
        Location head = returning.head();
        world.spawnParticle(Particle.SPLASH, head, 3, .035, .035, .035, 0);
        Vector direction = head.toVector().subtract(source.toVector());
        double length = direction.length();
        if (length > .001 && BloodTargets.clear(this, source, head)) {
            direction.multiply(1 / length);
            for (double d = .3; d < length; d += Math.max(.3, length / 32)) {
                if (ThreadLocalRandom.current().nextDouble() < .7) {
                    Location point = source.clone().add(direction.clone().multiply(d));
                    world.spawnParticle(Particle.FALLING_WATER, point, 1, .025, .025, .025, 0);
                }
            }
        }
        if (!returning.arrived()) return;
        returning = null;
        int ticks = Math.clamp(Wilds.ticks(this, "regeneration", 70), 1, 1200);
        int level = Math.clamp(Wilds.ticks(this, "regeneration-level", 3), 1, 5);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, level - 1));
        remove();
    }

    @Override public Siphon createNewComboInstance(Player player) { return new Siphon(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Siphon"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000L); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
