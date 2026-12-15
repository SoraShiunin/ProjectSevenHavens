package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

/** A physical strike or an actual arrow/trident hit. Switching hands in flight is immaterial. */
public final class WeaponProspector extends ChiAbility implements PassiveAbility {
    public WeaponProspector(Player player) { super(player); }

    public static double outgoing(EntityDamageByEntityEvent event, LivingEntity target) {
        Player attacker;
        if (event.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player shooter) {
            attacker = shooter;
        } else if (event.getCause() == DamageCause.ENTITY_ATTACK && event.getDamager() instanceof Player player
                && trainedWeapon(player.getInventory().getItemInMainHand().getType())) {
            attacker = player;
        } else return 1;

        var passive = getAbility(WeaponProspector.class);
        if (!TrainingInputs.available(attacker, passive) || !Wilds.hostile(passive, attacker, target)) return 1;
        return Math.clamp(Wilds.number(passive, "weapon-damage-factor", 1.2), 0, 4);
    }

    private static boolean trainedWeapon(Material material) {
        String name = material.name();
        return name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("_SPEAR")
                || material == Material.MACE || material == Material.BOW || material == Material.CROSSBOW
                || material == Material.TRIDENT;
    }

    @Override public String getName() { return "WeaponProspector"; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public long getCooldown() { return 0; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
