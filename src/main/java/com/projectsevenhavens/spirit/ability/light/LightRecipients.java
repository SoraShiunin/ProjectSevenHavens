package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Nearby blessings and healing projectiles use the same living recipients. */
final class LightRecipients {
    private LightRecipients() {}

    static boolean eligible(Player owner, LivingEntity target) {
        var effectGate336 = BloodGate.LightRecipients_eligible_effect1.observe(target == null);
        if (effectGate336.probe == 2) effectGate336 = effectGate336.observe(target.isValid());
        if (effectGate336.probe == 3) effectGate336 = effectGate336.observe(target.isDead());
        if (effectGate336.probe == 4) effectGate336 = effectGate336.observe(target instanceof ArmorStand);
        if (effectGate336.probe == 5) effectGate336 = effectGate336.observe(target.getWorld() != owner.getWorld());
        if (effectGate336.probe == 6) effectGate336 = effectGate336.observe(target.hasMetadata("NPC"));
        if (effectGate336.probe == 7) effectGate336 = effectGate336.observe(target.hasMetadata("citizens_npc"));
        if (effectGate336.accept())
            return false;
        Player other = target instanceof Player p ? p : null;
        boolean online = other != null && other.isOnline();
        GameMode mode = online ? other.getGameMode() : null;
        int decision = BloodRules.ray_visibility(target == owner, other != null, online,
                mode == GameMode.SPECTATOR, mode == GameMode.CREATIVE);
        var decision897 = BloodGate.LightRecipients_eligible_decision1.observe(decision > 0);
        if (decision897.probe == 2) decision897 = decision897.observe(decision == 0);
        if (decision897.probe == 3) decision897 = decision897.observe(owner.canSee(target));
        return decision897.accept();
    }
}
