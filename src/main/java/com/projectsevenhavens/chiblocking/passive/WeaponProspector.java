package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        Player shooter = event.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player p ? p : null;
        var decision350 = BloodGate.WeaponProspector_outgoing_decision1.observe(shooter == null);
        if (decision350.probe == 2) decision350 = decision350.observe(event.getCause() == DamageCause.ENTITY_ATTACK);
        boolean melee = decision350.accept();
        Player striker = melee && event.getDamager() instanceof Player p ? p : null;
        int source = BloodRules.stance_weapon(shooter != null, melee, striker != null,
                striker != null && trainedWeapon(striker.getInventory().getItemInMainHand().getType()));
        if (source == 0) return 1;
        Player attacker = source == 1 ? shooter : striker;

        var passive = getAbility(WeaponProspector.class);
        var gate533 = BloodGate.WeaponProspector_outgoing_gate1.observe(TrainingInputs.available(attacker, passive));
        if (gate533.probe == 2) gate533 = gate533.observe(Wilds.hostile(passive, attacker, target));
        if (gate533.accept()) return 1;
        return BloodRules.martial_factor(Wilds.number(passive, "weapon-damage-factor", BloodTuning.Wilds_WeaponProspector_WeaponDamageFactor), false);
    }

    private static final java.util.Map<Material, Boolean> TRAINED = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean trainedWeapon(Material material) {
        return TRAINED.computeIfAbsent(material, type -> BloodRules.martial_weapon(type.name().chars().toArray()));
    }

    @Override public String getName() { return "WeaponProspector"; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.WeaponProspector.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.WeaponProspector.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WeaponProspector.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WeaponProspector.isHarmlessAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.WeaponProspector.getCooldown; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
