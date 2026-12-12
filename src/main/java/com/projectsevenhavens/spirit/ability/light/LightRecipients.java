package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Nearby blessings and healing projectiles use the same living recipients. */
final class LightRecipients {
    private LightRecipients() {}

    static boolean eligible(Player owner, LivingEntity target) {
        if (target == null || !target.isValid() || target.isDead() || target instanceof ArmorStand
                || target.getWorld() != owner.getWorld() || target.hasMetadata("NPC") || target.hasMetadata("citizens_npc"))
            return false;
        if (target instanceof Player other && (!other.isOnline() || other.getGameMode() == GameMode.SPECTATOR
                || other != owner && other.getGameMode() == GameMode.CREATIVE)) return false;
        return owner == target || owner.canSee(target);
    }
}
