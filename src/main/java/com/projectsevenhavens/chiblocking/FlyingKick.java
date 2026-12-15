package com.projectsevenhavens.chiblocking;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A single launch with one contact per opponent along the player's actual flight. */
public final class FlyingKick extends ChiAbility implements ComboAbility {
    private final Set<UUID> hit = new HashSet<>();
    private final World world;
    @Attribute(Attribute.DAMAGE) private double damage;
    private boolean launched;

    public FlyingKick(Player player) {
        super(player);
        world = player.getWorld();
        if (bPlayer == null || hasAbility(player, FlyingKick.class) || hasAbility(player, RapidPunch.class)
                || !bPlayer.canBendIgnoreBinds(this) || !grounded()) return;
        Location origin = player.getLocation();
        damage = Wilds.number(this, "damage", 2);
        double speed = Math.clamp(AvatarState.referenceValue(bPlayer, "Power", Wilds.number(this, "launch", 1.85)), 0, 5);
        Vector motion = GeneralMethods.getBendingEye(player).getDirection().add(new Vector(0, .25485, 0))
                .normalize().multiply(speed);
        if (speed <= 0 || damage <= 0 || !CastChecks.canMove(this, player, motion)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!Double.isFinite(damage) || damage <= 0 || !GeneralMethods.tryDirectMotion(this, player, motion, (body, adjusted) ->
                body == player && adjusted.lengthSquared() > 1e-8 && grounded()
                && bPlayer.canBendIgnoreBinds(this) && CastChecks.canMove(this, player, adjusted)
                && CastChecks.active(this) && player.getWorld() == world
                && player.getLocation().distanceSquared(origin) < 1e-6 && Stamina.spend(this, false))) {
            remove();
            return;
        }
        launched = true;
        ChatUtil.castStarted(this);
    }

    private boolean grounded() {
        return player.getWorld() == world && player.isOnGround() && !player.isFlying() && !player.isGliding()
                && !player.isInsideVehicle() && !player.getLocation().getBlock().isLiquid();
    }

    public static boolean launchedThisTick(Player player) {
        FlyingKick leap = getAbility(player, FlyingKick.class);
        return leap != null && leap.launched && !leap.isRemoved() && leap.getRunningTicks() == 0;
    }

    @Override public void progress() {
        Location feet = player.getLocation();
        Location under = feet.clone().subtract(0, .1, 0);
        if (!launched || !Double.isFinite(damage) || damage <= 0 || player.getWorld() != world || getRunningTicks() > 2400
                || player.isInsideVehicle() || player.isFlying() || player.isGliding()
                || !BlockSource.loaded(under) || getRunningTicks() > 8 && !under.getBlock().getType().isAir()
                || !CastChecks.maintain(this, false)) {
            remove();
            return;
        }
        world.spawnParticle(Particle.ENCHANTED_HIT, feet, 3, .2, .2, .2, 0);
        Location chest = feet.clone().add(0, 1, 0);
        // Bukkit tests the two-block cube against entity bounding boxes, including tall targets.
        int checked = 0;
        for (var body : world.getNearbyEntities(feet, 2, 2, 2)) {
            if (++checked > 128 || hit.size() >= 128 || !CastChecks.active(this) || player.getWorld() != world
                    || player.getLocation().distanceSquared(feet) > .000001) break;
            if (!(body instanceof LivingEntity victim) || hit.contains(body.getUniqueId())
                    || !Wilds.hostile(this, victim) || !CastChecks.active(this)
                    || victim.getWorld() != world || player.getWorld() != world
                    || !ChiContact.visible(chest, victim.getBoundingBox().getCenter())) continue;
            hit.add(victim.getUniqueId());
            DamageHandler.damageEntityConfirmed(victim, damage, this);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (launched) bPlayer.addCooldown(this);
    }

    @Override public FlyingKick createNewComboInstance(Player player) { return new FlyingKick(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "FlyingKick"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 4000); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
