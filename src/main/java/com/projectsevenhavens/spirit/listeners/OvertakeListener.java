package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;

public final class OvertakeListener implements Listener {
    // Source kinds are unrelated, mob target, melee, projectile. The upper
    // four entries apply when the recipient is a living entity.
    private final int[] sources = new int[8];

    public OvertakeListener() {
        BloodRules.darkdrive_sources(sources);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        var actor = event.getEntity();
        if (!(actor instanceof Mob mob)) return;
        var target = event.getTarget();
        var liveBranch611 = BloodGate.OvertakeListener_target_branch1.observe(sources[target == null ? 1 : 5] == 1);
        if (liveBranch611.probe == 2) liveBranch611 = liveBranch611.observe(Overtake.permits(mob, target));
        if (liveBranch611.accept()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) return;
        var actor = event.getDamager();
        int kind = actor instanceof Mob ? 2 : actor instanceof Projectile ? 3 : 0;
        Mob mob = null;
        for (int plan = sources[4 + kind]; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.DARKDRIVE_OP_DIRECT -> mob = (Mob) actor;
                case BloodRules.DARKDRIVE_OP_SHOOTER ->
                        mob = ((Projectile) actor).getShooter() instanceof Mob source ? source : null;
                case BloodRules.DARKDRIVE_OP_VETO -> {
                    var liveBranch612 = BloodGate.OvertakeListener_damage_branch1.observe(mob != null);
                    if (liveBranch612.probe == 2) liveBranch612 = liveBranch612.observe(Overtake.permits(mob, victim));
                    if (liveBranch612.accept()) event.setCancelled(true);
                }
                default -> throw new IllegalStateException("Unknown Overtake damage source");
            }
        }
    }
}