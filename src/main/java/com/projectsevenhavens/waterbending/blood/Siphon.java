package com.projectsevenhavens.waterbending.blood;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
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

/** One confirmed hit grants one regeneration effect. The returning stream is purely visual. */
public final class Siphon extends BloodAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private static final Particle.DustOptions BLUE = new Particle.DustOptions(Color.fromRGB(0x2c55db), 1);
    private LivingEntity target;
    private World world;
    private int duration;
    private double range, length = .3;
    private boolean landed;

    public Siphon(Player player) { this(player, null); }

    public Siphon(Player player, Entity contact) {
        super(player);
        if (bPlayer == null || hasAbility(player, Siphon.class) || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this)) return;
            world = player.getWorld();
            range = Math.clamp(Wilds.number(this, "range", 6), 1, 24);
            duration = Math.clamp(Wilds.ticks(this, "duration", 34), 1, 200);
            double damage = Math.clamp(Wilds.number(this, "damage", 3), 0, 1_000_000);
            target = contact == null ? BloodTargets.focus(this, range)
                    : contact instanceof LivingEntity living ? living : null;
            if (!(damage > 0) || target == null || !validTarget()) return;
            start(false);
            if (!CastChecks.active(this) || !bPlayer.canBendIgnoreBinds(this) || !validTarget()
                    || contact == null && BloodTargets.focus(this, range) != target
                    || !CastChecks.active(this) || !Stamina.spend(this, false)) { remove(); return; }
            ChatUtil.castStarted(this);
            bPlayer.addCooldown(this);
            if (!CastChecks.maintain(this, false) || !validTarget()
                    || !DamageHandler.damageEntityConfirmed(target, damage, this)) return;
            if (!CastChecks.maintain(this, false) || player.getWorld() != world) return;
            landed = true;
            int ticks = Math.clamp(Wilds.ticks(this, "regeneration", 70), 1, 1200);
            int level = Math.clamp(Wilds.ticks(this, "regeneration-level", 3), 1, 5);
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, level - 1));
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean validTarget() {
        return player.getWorld() == world && BloodTargets.eligible(this, target)
                && BloodTargets.reachable(this, target, range);
    }

    @Override public void progress() {
        if (!landed || getRunningTicks() > duration || !CastChecks.active(this)
                || player.getWorld() != world || !BloodTargets.eligible(this, target)) { remove(); return; }
        Location from = target.getLocation().add(0, 1, 0);
        Location to = player.getLocation().add(0, 1, 0);
        Vector direction = to.toVector().subtract(from.toVector());
        double distance = direction.length();
        if (distance > range * 3 || !BloodTargets.clear(this, from, to)) { remove(); return; }
        if (distance < .001) return;
        direction.multiply(1 / distance);
        length = Math.min(distance, length + .2);
        for (double d = .3; d < length; d += Math.max(.3, length / 32)) {
            if (ThreadLocalRandom.current().nextDouble() < .7) {
                Location point = from.clone().add(direction.clone().multiply(d));
                world.spawnParticle(Particle.DUST, point, 2, .025, .025, .025, 0, BLUE);
            }
        }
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
