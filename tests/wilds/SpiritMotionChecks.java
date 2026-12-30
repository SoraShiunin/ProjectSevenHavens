package checks;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.Soar;
import com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Neutral Spirit movement, flight recipes and passive event handling. */
final class SpiritMotionChecks {
    private static final String NEUTRAL = "Spirits.Abilities.Spirits.Neutral.";
    private final WildsCheck q;

    private SpiritMotionChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var spirit = new SpiritMotionChecks(q);
        spirit.agility();
        spirit.floating();
        spirit.levitation();
        spirit.phase();
        spirit.skyrocket();
        spirit.passives();
    }

    private void neutral(String... abilities) {
        // Exclude the other landing passives and the aligned Spirit damage reductions.
        var profile = q.bp(q.one);
        profile.getElements().clear();
        profile.getSubElements().clear();
        profile.getElements().add(SpiritElement.NEUTRAL);
        q.permission(q.one, "bending.spirit.passive", true);
        for (String name : abilities) q.permission(q.one, "bending.ability." + name, true);
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void flightEnded(String name) {
        q.require(!q.live(name) && !q.one.isFlying() && !q.one.getAllowFlight()
                && Math.abs(q.one.getFlySpeed() - .16f) < .001, name + " leaked flight or speed");
        q.require(cooling(name), name + " failed to enter recovery");
    }

    private void agility() {
        q.group("Agility");
        q.once("solid wall denies dash without charging", () -> {
            neutral("Agility");
            q.bind("Agility");
            q.edit(NEUTRAL + "Agility.Dash.Distance", 2.0);
            q.put(q.b(7, 2, 5), Material.STONE);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            q.require(!q.live("Agility") && !cooling("Dash") && Stamina.remaining(q.one) == before,
                    "blocked dash committed");
            q.put(q.b(7, 2, 5), Material.AIR);
        });
        q.once("punch opens dash", () -> {
            q.punch(q.one);
            q.active(Dash.class);
        });
        q.until("dash grants speed and forward lift", 4, () -> {
            if (q.live("Agility")) return false;
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            var motion = q.one.getVelocity();
            q.require(speed != null && speed.getAmplifier() == 7 && motion.getZ() > 1 && motion.getY() > 0,
                    "dash motion " + motion + " speed " + speed);
            q.require(cooling("Dash") && !cooling("Soar"), "dash recovery leaked to soar");
            return true;
        });
        q.once("soar while dash recovers", () -> {
            q.one.setVelocity(new Vector());
            q.sneak(q.one, true);
            q.active(Soar.class);
        });
        q.until("steer soar across arena", 5, () -> {
            q.active(Soar.class);
            if (q.one.getVelocity().getZ() <= .1) return false;
            q.aim(q.one, q.one.getEyeLocation().add(4, 0, 0));
            return true;
        });
        q.until("release stops the redirected soar", 5, () -> {
            q.active(Soar.class);
            if (q.one.getVelocity().getX() <= .1) return false;
            q.sneak(q.one, false);
            q.require(!q.live("Agility") && cooling("Soar"), "soar remained after release");
            return true;
        });
    }

    private void floating() {
        q.group("Float");
        q.once("punch begins timed lift", () -> {
            neutral("Float");
            q.edit(NEUTRAL + "Float.FloatPower", 2);
            q.edit(NEUTRAL + "Float.FloatDuration", 200L);
            q.bind("Float");
            q.punch(q.one);
            q.active("Float");
        });
        q.until("levitation buff belongs to a single cast", 3, () -> {
            var cast = q.active("Float");
            var lift = q.one.getPotionEffect(PotionEffectType.LEVITATION);
            if (lift == null) return false;
            q.require(lift.getAmplifier() == 2 && !cooling("Float"), "wrong lift " + lift);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            q.require(q.active("Float") == cast && Stamina.remaining(q.one) == before, "duplicate Float");
            return true;
        });
        q.until("expiry releases lift and starts cooldown", 8, () -> {
            if (q.live("Float")) return false;
            q.require(!q.one.hasPotionEffect(PotionEffectType.LEVITATION) && cooling("Float"), "Float cleanup");
            return true;
        });
    }

    private void levitation() {
        q.group("Levitation");
        q.once("punch Agility", () -> {
            neutral("Agility", "Vanish", "Levitation");
            q.one.setFlySpeed(.16f);
            q.edit(NEUTRAL + "Combo.Levitation.AllowedHealthLoss", 2.0);
            q.edit(NEUTRAL + "Combo.Levitation.Cooldown", 3000L);
            q.bind(q.one, "Vanish", 2);
            q.bind("Agility");
            q.punch(q.one);
        });
        q.once("hold Agility", () -> q.sneak(q.one, true));
        q.once("Vanish punch lifts and grants flight", () -> {
            q.slot(q.one, 2);
            double y = q.one.getLocation().getY();
            q.punch(q.one);
            q.active("Levitation");
            q.require(q.one.getAllowFlight() && q.one.isFlying() && !q.live("Agility")
                    && Math.abs(q.one.getLocation().getY() - y - .3) < .001, "missing lift or flight");
            q.sneak(q.one, false);
            q.one.setHealth(18);
        });
        q.once("exact health threshold retains flight", () -> {
            q.active("Levitation");
            q.require(q.one.isFlying() && !cooling("Levitation"), "flight ended at allowed loss");
            q.one.setHealth(17);
        });
        q.until("excess damage restores flight settings", 4, () -> {
            if (q.live("Levitation")) return false;
            flightEnded("Levitation");
            return true;
        });
    }

    private void phase() {
        q.group("Phase");
        q.once("first Vanish punch", () -> {
            neutral("Vanish", "Possess", "Phase");
            q.one.setFlySpeed(.16f);
            q.edit(NEUTRAL + "Combo.Phase.CooldownMultiplier", 10.0);
            q.bind(q.one, "Possess", 2);
            q.bind("Vanish");
            q.require(q.two.canSee(q.one), "caster already hidden");
            q.punch(q.one);
        });
        q.once("second Vanish punch", () -> q.punch(q.one));
        q.once("Possess punch conceals caster and grants flight", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
            q.active("Phase");
            q.require(!q.two.canSee(q.one) && q.one.getAllowFlight() && q.one.isFlying()
                    && q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)
                    && q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "missing Phase protection");
        });
        q.once("sneak reveals caster and releases flight", () -> {
            q.active("Phase");
            q.sneak(q.one, true);
            flightEnded("Phase");
            // Phase deliberately leaves a short vanilla invisibility pulse on exit.
            q.require(q.two.canSee(q.one) && !q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)
                    && !q.live("Possess"), "Phase exit leaked concealment or dispatched Possess");
            q.sneak(q.one, false);
        });
    }

    private void skyrocket() {
        q.group("Skyrocket");
        q.once("first Agility2 press", () -> {
            neutral("Agility2", "Skyrocket", "SpiritualBody");
            q.face(q.one, q.at(7.5, 6, 4.5), null);
            q.edit(NEUTRAL + "Passive.SpiritualBody.FallDamageModifier", 1.0);
            q.edit(NEUTRAL + "Combo.Skyrocket.Speed", 1.5);
            q.bind("Agility2");
            q.sneak(q.one, true);
        });
        q.once("release first tap", () -> q.sneak(q.one, false));
        q.once("second Agility2 press", () -> q.sneak(q.one, true));
        q.once("release second tap", () -> q.sneak(q.one, false));
        q.once("punch launches vertically and protects from falls", () -> {
            q.one.setVelocity(new Vector());
            q.punch(q.one);
            q.active(Skyrocket.class);
            var motion = q.one.getVelocity();
            q.require(motion.getY() > 1 && Math.abs(motion.getZ()) < .001 && fall().isCancelled(),
                    "launch or fall protection " + motion);
        });
        q.once("punch requests early dive", () -> q.punch(q.one));
        q.until("dive follows aim before automatic descent", 5, () -> {
            var cast = q.active(Skyrocket.class);
            var motion = q.one.getVelocity();
            if (motion.getY() >= -1) return false;
            q.require(motion.getZ() > .1 && !cooling("Skyrocket"), "dive motion " + motion);
            cast.remove();
            q.require(!Skyrocket.flying(q.one) && cooling("Skyrocket") && !fall().isCancelled(),
                    "aborted dive leaked fall immunity or missed recovery");
            return true;
        });
    }

    private EntityDamageEvent fall() {
        var event = new EntityDamageEvent(q.one, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), 8);
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }

    private int experience(int amount) {
        var event = new PlayerExpChangeEvent(q.one, amount);
        Bukkit.getPluginManager().callEvent(event);
        return event.getAmount();
    }

    private void passives() {
        q.group("EnergyVeil");
        q.once("XP scales with health and full-health bonus", () -> {
            neutral("EnergyVeil");
            q.edit(NEUTRAL + "Passive.EnergyVeil.experienceMultiplier", 1.0);
            q.edit(NEUTRAL + "Passive.EnergyVeil.healthDivider", 1.0);
            q.edit(NEUTRAL + "Passive.EnergyVeil.maxHPBonus", .5);
            int full = experience(11);
            q.one.setHealth(10);
            int half = experience(11);
            q.require(full == 27 && half == 16 && experience(-7) == -7, "XP full=" + full + " half=" + half);
            var veil = CoreAbility.getAbility("EnergyVeil");
            q.bp(q.one).setIndividualPassive(veil, false);
            try {
                q.require(experience(11) == 11, "disabled veil altered XP");
            } finally {
                q.bp(q.one).setIndividualPassive(veil, true);
            }
        });
        q.group("SpiritualBody");
        q.once("fall immunity, partial reduction and disabled passive", () -> {
            neutral("SpiritualBody");
            String modifier = NEUTRAL + "Passive.SpiritualBody.FallDamageModifier";
            q.edit(modifier, 0.0);
            q.require(fall().isCancelled(), "zero factor did not cancel fall");
            q.edit(modifier, .25);
            var reduced = fall();
            q.require(!reduced.isCancelled() && reduced.getDamage() == 2, "fall damage " + reduced.getDamage());
            var body = CoreAbility.getAbility("SpiritualBody");
            q.bp(q.one).setIndividualPassive(body, false);
            try {
                var ordinary = fall();
                q.require(!ordinary.isCancelled() && ordinary.getDamage() == 8, "disabled body altered fall");
            } finally {
                q.bp(q.one).setIndividualPassive(body, true);
            }
        });
    }
}
