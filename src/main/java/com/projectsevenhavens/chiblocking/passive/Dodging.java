package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private static final java.util.Map<org.bukkit.event.entity.EntityDamageEvent.DamageCause, Boolean> DODGEABLE =
            new java.util.concurrent.ConcurrentHashMap<>();

    public Dodging(Player player) {
        super(player);
    }

    public static void defend(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        long checks = BloodRules.dodge_open(victim.isSneaking());
        if (checks == 0) return;
        for (; checks != 0; checks >>>= 4) {
            boolean blocked = switch ((int) (checks & 15)) {
                case BloodRules.DODGE_OP_DEAD -> victim.isDead();
                case BloodRules.DODGE_OP_CANCELLED -> event.isCancelled();
                case BloodRules.DODGE_OP_DAMAGE -> BloodRules.dodge_blocked(event.getDamage());
                case BloodRules.DODGE_OP_FAKE -> GeneralMethods.isFakeEvent(event);
                default -> throw new IllegalStateException("Unknown dodge check");
            };
            if (blocked) return;
        }
        var direct = event.getDamager();
        boolean self = direct == victim;
        boolean projectile = direct instanceof Projectile;
        boolean ownShot = BloodRules.dodge_check_shooter(self, projectile) && ((Projectile) direct).getShooter() == victim;
        long plan = BloodRules.dodge_attack(self, direct instanceof LivingEntity, projectile, ownShot, direct instanceof Player);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DODGE_OP_ROLL -> { if (!roll(event, victim)) return; }
                case BloodRules.DODGE_OP_CANCEL -> event.setCancelled(true);
                case BloodRules.DODGE_OP_VICTIM -> ChatUtil.sendActionBar(UiColors.POSITIVE + "Dodged", victim);
                case BloodRules.DODGE_OP_VISIBLE -> { if (!((Player) direct).canSee(victim)) return; }
                case BloodRules.DODGE_OP_ATTACKER -> ChatUtil.sendActionBar(UiColors.LINK + victim.getName() + " dodged", (Player) direct);
                default -> throw new IllegalStateException("Unknown dodge action");
            }
        }
    }

    private static boolean roll(EntityDamageByEntityEvent event, Player victim) {
        if (!DODGEABLE.computeIfAbsent(event.getCause(),
                cause -> BloodRules.martial_dodgeable(cause.name().chars().toArray()))) return false;
        var passive = getAbility(Dodging.class);
        var profile = BendingPlayer.getBendingPlayer(victim);
        var decision349 = BloodGate.Dodging_defend_decision1.observe(profile == null);
        if (decision349.probe == 2) decision349 = decision349.observe(PassiveManager.hasPassive(victim, passive));
        if (decision349.probe == 3) decision349 = decision349.observe(profile.canUsePassive(passive));
        if (decision349.probe == 4) decision349 = decision349.observe(BloodRules.martial_dodge(ThreadLocalRandom.current().nextDouble(), Wilds.number(passive, "chance", BloodTuning.Wilds_Dodging_Chance)));
        return !decision349.accept();
    }

    @Override public void progress() { }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.Dodging.isProgressable; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.Dodging.isInstantiable; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Dodging.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Dodging.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Dodging.isSneakAbility; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Dodging"; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.Dodging.getCooldown; }
}
