package com.projectsevenhavens.chiblocking.passive;

import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** A single roll on the incoming attack, before any melee contact is committed. */
public final class Dodging extends ChiAbility implements PassiveAbility {
    public Dodging(Player player) {
        super(player);
    }

    public static void defend(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !victim.isSneaking() || victim.isDead()
                || event.isCancelled() || event.getDamage() <= 0 || GeneralMethods.isFakeEvent(event)) return;
        var direct = event.getDamager();
        if (direct == victim || !(direct instanceof LivingEntity || direct instanceof Projectile)
                || direct instanceof Projectile shot && shot.getShooter() == victim) return;
        switch (event.getCause()) {
            case ENTITY_ATTACK, ENTITY_SWEEP_ATTACK, PROJECTILE, SONIC_BOOM -> { }
            default -> { return; }
        }
        var passive = getAbility(Dodging.class);
        var profile = BendingPlayer.getBendingPlayer(victim);
        if (profile == null || !PassiveManager.hasPassive(victim, passive) || !profile.canUsePassive(passive)
                || ThreadLocalRandom.current().nextDouble() >= Math.clamp(Wilds.number(passive, "chance", .15), 0, 1)) return;
        event.setCancelled(true);
        ChatUtil.sendActionBar(UiColors.POSITIVE + "Dodged", victim);
        if (direct instanceof Player attacker && attacker.canSee(victim))
            ChatUtil.sendActionBar(UiColors.LINK + victim.getName() + " dodged", attacker);
    }

    @Override public void progress() { }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Dodging"; }
    @Override public long getCooldown() { return 0; }
}
