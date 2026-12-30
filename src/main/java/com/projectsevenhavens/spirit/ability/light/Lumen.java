package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.UUID;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public final class Lumen extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.Lumen.";
    private final double range;
    private final double[] raySettings = new double[3];
    private final org.bukkit.World castWorld;
    private final long cooldown;
    private UUID selected;
    private boolean explicit;
    private EffectTravel.Flight light;

    /** Contact, even when denied, supersedes any provisional aim from this same swing. */
    public static void discardAim(Player caster) {
        Lumen pending = getAbility(caster, Lumen.class);
        var effectGate340 = BloodGate.Lumen_discardAim_effect1.observe(pending != null);
        if (effectGate340.probe == 2) effectGate340 = effectGate340.observe(BloodRules.finalflarelight_contact(true, pending.explicit, false, pending.getStartTick(), getCurrentTick()) < 0);
        if (effectGate340.accept()) pending.remove();
    }

    /** Pass the exact entity for a Bukkit melee event, or null for a generic swing. */
    public static boolean punch(Player caster, LivingEntity actual) {
        Lumen pending = getAbility(caster, Lumen.class);
        if (pending != null) {
            int contact = BloodRules.finalflarelight_contact(false, pending.explicit, actual != null, 0, 0);
            if (contact == 0) return false;
            if (contact == 1) {
                if (!pending.valid(actual, true)) {
                    pending.remove();
                    return false;
                }
                pending.selected = actual.getUniqueId();
                pending.explicit = true;
            }
            return actual.getUniqueId().equals(pending.selected);
        }
        Lumen started = new Lumen(caster, actual);
        var decision900 = BloodGate.Lumen_punch_decision1.observe(started.isStarted());
        if (decision900.probe == 2) decision900 = decision900.observe(started.isRemoved());
        if (decision900.probe == 3) decision900 = decision900.observe(actual != null);
        return decision900.accept();
    }

    public Lumen(Player player) { this(player, null); }

    private Lumen(Player player, LivingEntity actual) {
        super(player);
        castWorld = this.player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        cooldown = BloodRules.day_lumen_settings(config.getDouble(PATH + "Range", BloodTuning.Read_Lumen_Range),
                config.getLong(PATH + "Cooldown", BloodTuning.Read_Lumen_Cooldown), raySettings);
        range = raySettings[0];
        var gate1869 = BloodGate.Lumen_Lumen_gate1.observe(bPlayer == null);
        if (gate1869.probe == 2) gate1869 = gate1869.observe(bPlayer.canBend(this));
        if (gate1869.accept()) return;
        LivingEntity target = actual != null ? actual : aim();
        explicit = actual != null;
        if (!valid(target, explicit)) return;
        selected = target.getUniqueId();
        if (!explicit) light = new EffectTravel.Flight(player.getEyeLocation(), 1);
        beginSelection();
    }

    private LivingEntity aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), direction = eye.getDirection().normalize();
        LivingEntity best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        double[] ray = new double[3];
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (!(entity instanceof LivingEntity living) || living == player) continue;
            var bounds = living.getBoundingBox().expand(raySettings[1]);
            var hit = bounds.rayTrace(start, direction, range);
            var gate1870 = BloodGate.Lumen_aim_gate1.observe(hit == null);
            if (gate1870.probe == 2) gate1870 = gate1870.observe(bounds.contains(start));
            if (gate1870.accept()) continue;
            boolean inside = bounds.contains(start);
            Vector contact = inside ? start : hit.getHitPosition();
            double distance = BloodRules.finalflarelight_aim(start.getX(), start.getY(), start.getZ(),
                    contact.getX(), contact.getY(), contact.getZ(), inside, bestDistance, ray);
            var gate1871 = BloodGate.Lumen_aim_gate2.observe(distance < 0);
            if (gate1871.probe == 2) gate1871 = gate1871.observe(valid(living, false));
            if (gate1871.probe == 3) gate1871 = gate1871.observe(AirMovementRoute.clear(this, eye, new Vector(ray[0], ray[1], ray[2]), raySettings[2]));
            if (gate1871.accept()) continue;
            best = living;
            bestDistance = distance;
        }
        return best;
    }

    private boolean valid(LivingEntity target, boolean actual) {
        var gate1872 = BloodGate.Lumen_valid_gate1.observe(isRemoved());
        if (gate1872.probe == 2) gate1872 = gate1872.observe(player.isOnline());
        if (gate1872.probe == 3) gate1872 = gate1872.observe(player.isDead());
        if (gate1872.probe == 4) gate1872 = gate1872.observe(player.getWorld() != castWorld);
        if (gate1872.probe == 5) gate1872 = gate1872.observe(target == null);
        if (gate1872.probe == 6) gate1872 = gate1872.observe(target == player);
        if (gate1872.probe == 7) gate1872 = gate1872.observe(target instanceof ArmorStand);
        if (gate1872.probe == 8) gate1872 = gate1872.observe(target.isValid());
        if (gate1872.probe == 9) gate1872 = gate1872.observe(target.isDead());
        if (gate1872.probe == 10) gate1872 = gate1872.observe(target.getWorld() != player.getWorld());
        if (gate1872.probe == 11) gate1872 = gate1872.observe(target.isInvulnerable());
        if (gate1872.probe == 12) gate1872 = gate1872.observe(target.hasMetadata("BendingImmunity"));
        if (gate1872.probe == 13) gate1872 = gate1872.observe(DamageHandler.isReceivingDamage(target));
        if (gate1872.accept()) return false;
        if (target instanceof Player recipient) {
            var liveBranch572 = BloodGate.Lumen_valid_branch1.observe(recipient.getGameMode() == GameMode.CREATIVE);
            if (liveBranch572.probe == 2) liveBranch572 = liveBranch572.observe(recipient.getGameMode() == GameMode.SPECTATOR);
            if (liveBranch572.probe == 3) liveBranch572 = liveBranch572.observe(recipient.isOnline());
            if (liveBranch572.probe == 4) liveBranch572 = liveBranch572.observe(player.canSee(recipient));
            if (liveBranch572.probe == 5) liveBranch572 = liveBranch572.observe(player.getWorld().getPVP());
            if (liveBranch572.probe == 6) liveBranch572 = liveBranch572.observe(Commands.invincible.contains(recipient.getName()));
            if (liveBranch572.probe == 7) liveBranch572 = liveBranch572.observe(BendingBoardManager.isTeammate(player, recipient));
            if (liveBranch572.accept())
                return false;
        }
        Location eye = player.getEyeLocation();
        var box = target.getBoundingBox();
        if (!actual) box.expand(raySettings[1]);
        double[] motion = new double[3];
        if (!BloodRules.halo_lumen_ray(eye.getX(), eye.getY(), eye.getZ(), box.getMinX(), box.getMinY(),
                box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), range, motion)) return false;
        Vector ray = new Vector(motion[0], motion[1], motion[2]);
        var decision901 = BloodGate.Lumen_valid_decision1.observe(Methods.canHarm(this, target));
        if (decision901.probe == 2) decision901 = decision901.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (decision901.probe == 3) decision901 = decision901.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye));
        if (decision901.probe == 4) decision901 = decision901.observe(AirMovementRoute.clear(this, eye, ray, raySettings[2]));
        return decision901.accept();
    }

    @Override public void progress() {
        var entity = selected == null ? null : Bukkit.getEntity(selected);
        if (!(entity instanceof LivingEntity target) || !bPlayer.canBend(this) || !valid(target, explicit)) {
            remove();
            return;
        }
        long sequence = BloodRules.astral_delivery(explicit, target instanceof Player,
                target instanceof Player p ? p.getSaturation() : 0F);
        for (; sequence != 0; sequence >>>= 4) {
            switch ((int) (sequence & 15)) {
                case BloodRules.ASTRAL_OP_BEAM -> { if (!light.deliver(this, target, Particle.END_ROD)) return; }
                case BloodRules.ASTRAL_OP_COST -> {
                    if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
                }
                case BloodRules.ASTRAL_OP_LOCK -> bPlayer.addCooldown(this);
                case BloodRules.ASTRAL_OP_RECHECK -> { if (!valid(target, explicit)) { remove(); return; } }
                case BloodRules.ASTRAL_OP_END -> { remove(); return; }
                default -> throw new IllegalStateException("Unknown Lumen action");
            }
        }
        var config = SpiritModule.getConfig();
        int[] plan = new int[8];
        double damage = BloodRules.finalflarelight_strike(config.getDouble(PATH + "MobDamage", BloodTuning.Read_Lumen_MobDamage),
                target instanceof Player, target instanceof Player p ? p.getSaturation() : 0F, plan);
        if (damage < 0) { remove(); return; }
        if (target instanceof Player recipient) {
            float saturation = recipient.getSaturation();
            recipient.setSaturation(0);
            recipient.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, plan[0], plan[1]));
            damage = BloodRules.finalflarelight_drain(config.getDouble(PATH + "PlayerDamage", BloodTuning.Read_Lumen_PlayerDamage), saturation,
                    config.getDouble(PATH + "SaturationMultiplier", BloodTuning.Read_Lumen_SaturationMultiplier), plan);
        }
        if (!valid(target, explicit)) { remove(); return; }
        var decision902 = BloodGate.Lumen_progress_decision1.observe(plan[7] == 0);
        if (decision902.probe == 2) decision902 = decision902.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
        boolean accepted = decision902.accept();
        var gate1873 = BloodGate.Lumen_progress_gate1.observe(accepted);
        if (gate1873.probe == 2) gate1873 = gate1873.observe(target.isDead());
        if (gate1873.probe == 3) gate1873 = gate1873.observe(valid(target, explicit));
        if (gate1873.accept()) {
            PotionEffectType[] types = {PotionEffectType.REGENERATION, PotionEffectType.HEALTH_BOOST, PotionEffectType.ABSORPTION};
            Particle[] particles = {Particle.PORTAL, Particle.WHITE_ASH, Particle.WITCH};
            Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            for (int cursor = 2; cursor < 5; cursor++) {
                int i = plan[cursor];
                if (!target.hasPotionEffect(types[i])) continue;
                target.removePotionEffect(types[i]);
                if (!valid(target, explicit)) { remove(); return; }
                if (!target.hasPotionEffect(types[i])) {
                    plan[cursor] = -1;
                    center.getWorld().spawnParticle(particles[i], center, plan[5], .4, .4, .4, .01);
                }
            }
            int[] wither = new int[2];
            if (BloodRules.day_conversion(plan, wither)) target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, wither[0], wither[1]));
            center.getWorld().spawnParticle(Particle.END_ROD, center, plan[6], .4, .4, .4, .01);
            center.getWorld().playSound(center, Sound.ENTITY_ALLAY_HURT, 1, 2);
        }
        remove();
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Lumen"; }
    @Override public String getAbilityType() { return SpiritAbility.OFFENSE; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Lumen.isSneakAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Lumen.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Lumen.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Lumen.isIgniteAbility; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_Lumen_Enabled); }
    @Override public String getDescription() { return "Disrupt a nearby creature's vitality. Against players, drain their saturation to boost damage. A landed hit converts regeneration, extra health, and absorption into brief Wither."; }
    @Override public String getInstructions() { return "Punch a nearby target. For RadiantCorruption, punch twice with Lumen, then tap Sneak."; }
}
