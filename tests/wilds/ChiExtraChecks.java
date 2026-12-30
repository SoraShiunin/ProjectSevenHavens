package checks;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.QuickStrike;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.chiblocking.SwiftKick;
import com.projectsevenhavens.chiblocking.passive.ChiAgility;
import com.projectsevenhavens.event.AbilityEndEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Drive the Chi contact, projectile, sprint, landing and exhaustion paths in the Wilds arena. */
final class ChiExtraChecks {
    private final WildsCheck q;
    private Smokescreen smoke;
    private Snowball shot;

    private ChiExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var chi = new ChiExtraChecks(q);
        chi.quickStrike();
        chi.swiftKick();
        chi.smokescreen();
        chi.acrobatics();
        chi.agility();
        chi.saturation();
    }

    private void chiOnly() {
        // Avoid competing Air sprint, hunger and landing effects and Spirit fall modifiers.
        var profile = q.bp(q.one);
        profile.getSubElements().clear();
        profile.getElements().clear();
        profile.getElements().add(Element.CHI);
    }

    private void spent(double cost) {
        double actual = Stamina.maximum() - Stamina.remaining(q.one);
        q.require(Math.abs(actual - cost) < .001, "Chi debit " + actual + " expected " + cost);
    }

    private void readyStrike() {
        q.bind("QuickStrike");
        q.permission(q.two, "bending.ability.KyoshiArts", false);
        q.face(q.two, q.at(7.5, 1, 6.5), null);
        q.aim(q.one, q.two.getBoundingBox().getCenter().toLocation(q.world));
        q.edit("Abilities.Chi.QuickStrike.ChiBlockChance", 100);
        q.edit("Abilities.Chi.QuickStrike.ChiDuration", 400L);
        q.edit("Abilities.Chi.QuickStrike.Damage", 3.0);
        q.edit("Abilities.Chi.QuickStrike.Cooldown", 5000L);
        q.edit("Stamina.Abilities.QuickStrike.Activation", 13.0);
    }

    private void noStrike() {
        q.require(!q.live("QuickStrike") && !q.bp(q.one).isOnCooldown("QuickStrike")
                && q.two.getHealth() == 20 && q.hits("QuickStrike", q.two) == 0
                && !q.bp(q.two).isChiBlocked(), "uncommitted strike had effects");
        spent(0);
    }

    private void quickStrike() {
        q.group("QuickStrike deferred aim");
        q.once("slot change discards pending punch", () -> {
            readyStrike();
            q.punch(q.one);
            noStrike();
            q.slot(q.one, 2);
        });
        q.waitTicks(2);
        q.once("veto the next aimed start", () -> {
            noStrike();
            q.slot(q.one, 1);
            q.veto("QuickStrike");
            q.punch(q.one);
        });
        q.waitTicks(2);
        q.once("unclaimed swing queues without immediate damage", () -> {
            noStrike();
            q.veto(null);
            q.punch(q.one);
            noStrike();
        });
        q.until("aim lands once and applies the configured block", 5, () -> {
            if (q.hits("QuickStrike", q.two) == 0) return false;
            q.require(q.two.getHealth() == 17 && q.hits("QuickStrike", q.two) == 1
                    && q.bp(q.two).isChiBlocked() && q.bp(q.one).isOnCooldown("QuickStrike")
                    && !q.live("QuickStrike"), "aimed strike hp=" + q.two.getHealth());
            spent(13);
            return true;
        });
        q.until("short chi block releases", 12, () -> !q.bp(q.two).isChiBlocked());

        q.group("QuickStrike contact");
        q.once("native contact reserves the hit before the matching swing", () -> {
            readyStrike();
            q.two.damage(1, q.one);
            var cast = q.active(QuickStrike.class);
            q.punch(q.one);
            q.require(q.active(QuickStrike.class) == cast && cast.getTarget() == q.two
                    && q.two.getHealth() == 20, "melee not replaced or wrong victim");
            spent(13);
            // Obstruct the reserved target before progress rechecks its center.
            for (int y = 1; y <= 3; y++) q.put(q.b(7, y, 5), Material.STONE);
        });
        q.until("blocked follow-up retires", 4, () -> !q.live("QuickStrike"));
        q.once("no hit or block through stone and no second debit", () -> {
            q.require(q.two.getHealth() == 20 && q.hits("QuickStrike", q.two) == 0
                    && !q.bp(q.two).isChiBlocked() && q.bp(q.one).isOnCooldown("QuickStrike"),
                    "blocked contact caused damage or skipped recovery");
            spent(13);
        });
    }

    private void swiftKick() {
        q.group("SwiftKick");
        q.once("line up a standalone kick without the FlyingKick hold", () -> {
            q.bind("SwiftKick");
            q.permission(q.two, "bending.ability.KyoshiArts", false);
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.aim(q.one, q.two.getBoundingBox().getCenter().toLocation(q.world));
            q.edit("Abilities.Chi.SwiftKick.Damage", 3.0);
            q.edit("Abilities.Chi.SwiftKick.Range", 3.0);
            q.edit("Abilities.Chi.SwiftKick.ChiBlockChance", 100);
            q.edit("Abilities.Chi.SwiftKick.ChiDuration", 400L);
            q.edit("Abilities.Chi.SwiftKick.ExtraKnockback", true);
            q.edit("Abilities.Chi.SwiftKick.Cooldown", 5000L);
            q.edit("Stamina.Abilities.SwiftKick.Activation", 15.0);
        });
        q.until("grounded", 12, () -> q.one.isOnGround());
        q.once("ordinary grounded swing", () -> q.punch(q.one));
        q.waitTicks(2);
        q.once("no deferred kick on the ground", () -> {
            q.require(!q.live("SwiftKick") && !q.bp(q.one).isOnCooldown("SwiftKick")
                    && q.two.getHealth() == 20 && q.hits("SwiftKick", q.two) == 0, "ground kick fired");
            spent(0);
            q.face(q.one, q.at(7.5, 2, 4.5), null);
        });
        q.until("airborne contact replaces melee and resolves immediately", 12, () -> {
            if (q.one.isOnGround()) return false;
            // SwiftKick starts and ends inside the native attack callback, before the next stage.
            var observed = new Listener() {
                SwiftKick cast;
                int starts, ends;

                @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
                public void start(AbilityStartEvent event) {
                    if (event.getAbility() instanceof SwiftKick kick && kick.getPlayer() == q.one) {
                        cast = kick;
                        starts++;
                    }
                }

                @EventHandler(priority = EventPriority.MONITOR)
                public void end(AbilityEndEvent event) {
                    if (event.getAbility() == cast) ends++;
                }
            };
            Bukkit.getPluginManager().registerEvents(observed, q);
            try {
                q.two.damage(1, q.one);
                q.punch(q.one);
            } finally {
                HandlerList.unregisterAll(observed);
            }
            q.require(observed.starts == 1 && observed.ends == 1 && observed.cast.getTarget() == q.two
                    && observed.cast.isRemoved() && !q.live("SwiftKick") && !q.live("FlyingKick"),
                    "SwiftKick lifecycle " + observed.starts + "/" + observed.ends);
            q.require(q.two.getHealth() == 17 && q.hits("SwiftKick", q.two) == 1
                    && q.two.getVelocity().getZ() > .5 && q.bp(q.two).isChiBlocked()
                    && q.bp(q.one).isOnCooldown("SwiftKick"),
                    "kick hp=" + q.two.getHealth() + " velocity=" + q.two.getVelocity());
            spent(15);
            return true;
        });
        q.until("kick block expires without a second hit", 12, () -> {
            q.require(q.hits("SwiftKick", q.two) == 1 && !q.live("SwiftKick") && q.two.getHealth() == 17,
                    "matching swing repeated the kick");
            return !q.bp(q.two).isChiBlocked();
        });
    }

    private void smokescreen() {
        q.group("Smokescreen");
        q.once("veto launch without payment", () -> {
            q.bind("Smokescreen");
            q.edit("Abilities.Chi.Smokescreen.Duration", 1);
            q.edit("Abilities.Chi.Smokescreen.Radius", 3.0);
            q.edit("Stamina.Abilities.Smokescreen.Activation", 17.0);
            q.face(q.two, q.at(9, 1, 10.5), null);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 4; y++) q.put(q.b(x, y, 11), Material.STONE);
            q.veto("Smokescreen");
            q.punch(q.one);
            q.require(!q.live("Smokescreen") && !q.bp(q.one).isOnCooldown("Smokescreen")
                    && Smokescreen.getSnowballs().isEmpty(), "vetoed smoke launched");
            spent(0);
        });
        q.once("punch starts a throw", () -> {
            q.veto(null);
            q.punch(q.one);
            smoke = q.active(Smokescreen.class);
            spent(17);
        });
        q.until("snowball leaves caster and owns the impact", 4, () -> {
            for (var ball : q.world.getEntitiesByClass(Snowball.class)) {
                if (Smokescreen.getSnowballs().get(ball.getEntityId()) == smoke) shot = ball;
            }
            if (shot == null) return false;
            q.require(shot.isValid() && !shot.isPersistent() && q.one.equals(shot.getShooter())
                    && shot.getVelocity().getZ() > 0 && !q.live("Smokescreen")
                    && q.bp(q.one).isOnCooldown("Smokescreen"), "invalid smoke projectile or recovery");
            var denied = new ProjectileHitEvent(shot, q.two);
            denied.setCancelled(true);
            Bukkit.getPluginManager().callEvent(denied);
            q.require(Smokescreen.getSnowballs().get(shot.getEntityId()) == smoke
                    && !q.two.hasPotionEffect(PotionEffectType.BLINDNESS), "cancelled impact consumed smoke");
            return true;
        });
        q.until("wall impact blinds the nearby player", 10, () -> {
            var effect = q.two.getPotionEffect(PotionEffectType.BLINDNESS);
            if (effect == null) return false;
            q.require(effect.getAmplifier() == 2 && effect.getDuration() >= 18 && effect.getDuration() <= 20
                    && Smokescreen.getBlindedToAbility().get(q.two.getName()) == smoke
                    && !Smokescreen.getSnowballs().containsKey(shot.getEntityId())
                    && !q.one.hasPotionEffect(PotionEffectType.BLINDNESS) && q.two.getHealth() == 20,
                    "wrong smoke effect, ownership or radius");
            spent(17);
            return true;
        });
        q.until("blindness and impact ownership expire", 25, () -> !shot.isValid()
                && !q.two.hasPotionEffect(PotionEffectType.BLINDNESS)
                && !Smokescreen.getBlindedTimes().containsKey(q.two.getName())
                && !Smokescreen.getBlindedToAbility().containsKey(q.two.getName()) && q.displays() == 0);
    }

    private void fall(boolean veto, double expected, boolean cancelled) {
        var event = new EntityDamageEvent(q.one, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), 8);
        event.setCancelled(veto);
        Bukkit.getPluginManager().callEvent(event);
        q.require(event.isCancelled() == cancelled && Math.abs(event.getDamage() - expected) < .001,
                "fall damage=" + event.getDamage() + " cancelled=" + event.isCancelled());
    }

    private void acrobatics() {
        q.group("Acrobatics");
        q.once("quarter reduction applies once to accepted falls", () -> {
            chiOnly();
            q.edit("Abilities.Chi.Passive.Acrobatics.FallReductionFactor", .25);
            fall(true, 8, true);
            fall(false, 6, false);
        });
        q.once("full reduction cancels, permission denial restores damage", () -> {
            q.edit("Abilities.Chi.Passive.Acrobatics.FallReductionFactor", 1.0);
            fall(false, 0, true);
            q.permission(q.one, "bending.ability.Acrobatics", false);
            fall(false, 8, false);
            spent(0);
        });
    }

    private boolean unboosted() {
        return !q.one.hasPotionEffect(PotionEffectType.JUMP_BOOST) && !q.one.hasPotionEffect(PotionEffectType.SPEED);
    }

    private void agility() {
        q.group("ChiAgility");
        q.once("register on foot", () -> {
            chiOnly();
            q.edit("Abilities.Chi.Passive.ChiAgility.JumpPower", 3);
            q.edit("Abilities.Chi.Passive.ChiAgility.SpeedPower", 2);
            PassiveManager.registerPassives(q.one);
            q.active(ChiAgility.class);
        });
        q.once("walking is unboosted, then sprint", () -> {
            q.require(unboosted(), "standing still gained sprint effects");
            q.one.setSprinting(true);
        });
        q.until("sprint applies independent one-based powers", 4, () -> {
            var jump = q.one.getPotionEffect(PotionEffectType.JUMP_BOOST);
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            return jump != null && jump.getAmplifier() == 2 && speed != null && speed.getAmplifier() == 1;
        });
        q.once("stronger external speed", () ->
                q.one.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 4)));
        q.once("preserve stronger speed, release sprint", () -> {
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            q.require(speed != null && speed.getAmplifier() == 4, "overwrote stronger speed");
            q.one.removePotionEffect(PotionEffectType.SPEED);
            q.one.setSprinting(false);
        });
        q.until("sprint release lets remaining boost expire", 12, this::unboosted);
        q.once("permission veto while sprinting", () -> {
            q.permission(q.one, "bending.ability.ChiAgility", false);
            q.one.setSprinting(true);
        });
        q.once("denied sprint gives no boost", () -> {
            q.require(unboosted(), "denied sprint refreshed effects");
            q.one.setSprinting(false);
            spent(0);
        });
    }

    private void exhaustion(float amount, boolean veto, float expected) {
        var event = new EntityExhaustionEvent(q.one, EntityExhaustionEvent.ExhaustionReason.SPRINT, amount);
        event.setCancelled(veto);
        Bukkit.getPluginManager().callEvent(event);
        q.require(event.isCancelled() == veto && Math.abs(event.getExhaustion() - expected) < .0001,
                "exhaustion=" + event.getExhaustion() + " expected " + expected);
    }

    private void saturation() {
        q.group("ChiSaturation");
        q.once("scale only accepted positive exhaustion", () -> {
            chiOnly();
            q.edit("Abilities.Chi.Passive.ChiSaturation.ExhaustionFactor", .25);
            exhaustion(2, false, .5f);
            exhaustion(2, true, 2);
            exhaustion(-1, false, -1);
        });
        q.once("permission denial restores ordinary hunger", () -> {
            q.permission(q.one, "bending.ability.ChiSaturation", false);
            exhaustion(2, false, 2);
            spent(0);
        });
    }
}
