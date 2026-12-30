package checks;

import java.util.List;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.light.Alleviate;
import com.projectsevenhavens.spirit.ability.light.Enlightenment;
import com.projectsevenhavens.spirit.ability.light.LightSoar;
import com.projectsevenhavens.spirit.ability.lightspirit.passive.Afterglow;
import com.projectsevenhavens.spirit.listeners.SpiritReactions;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Light Spirit gestures, passive damage reactions and timed grants in the Wilds arena. */
final class LightStateChecks {
    private static final String LIGHT = "Spirits.Abilities.Spirits.LightSpirit.";

    static void plan(WildsCheck q) {
        agility(q);
        body(q);
        reaction(q);
        afterglow(q);
        alleviate(q);
        enlightenment(q);
    }

    private static void light(WildsCheck q, String ability) {
        // Exclude the competing fall passives and the Dark Spirit damage reaction.
        for (Player p : List.of(q.one, q.two)) {
            var profile = q.bp(p);
            profile.getSubElements().clear();
            profile.getElements().clear();
            profile.getElements().add(SpiritElement.LIGHT);
            q.permission(p, "bending.lightspirit.passive", true);
            q.permission(p, "bending.ability." + ability, true);
            SpiritReactions.leave(p);
        }
    }

    private static void effect(WildsCheck q, Player player, PotionEffectType type, int amplifier) {
        var current = player.getPotionEffect(type);
        q.require(current != null && current.getAmplifier() == amplifier && current.getDuration() > 0,
                "expected " + type + " amplifier " + amplifier + ", got " + current);
    }

    private static void agility(WildsCheck q) {
        q.group("LightAgility dash");
        q.once("solid wall rejects dash before payment", () -> {
            light(q, "LightAgility");
            q.bind("LightAgility");
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            q.put(q.b(7, 1, 5), Material.STONE);
            q.put(q.b(7, 2, 5), Material.STONE);
            q.punch(q.one);
            q.require(!q.live("LightAgility") && !q.bp(q.one).isOnCooldown("LightDash")
                    && Stamina.remaining(q.one) == Stamina.maximum() && Math.abs(q.one.getVelocity().getZ()) < .01,
                    "blocked dash moved or charged the caster");
        });
        q.once("clear dash moves forward and retires with its own cooldown", () -> {
            q.put(q.b(7, 1, 5), Material.AIR);
            q.put(q.b(7, 2, 5), Material.AIR);
            q.punch(q.one);
            q.require(q.one.getVelocity().getZ() > .5 && !q.live("LightAgility")
                    && q.bp(q.one).isOnCooldown("LightDash") && !q.bp(q.one).isOnCooldown("LightSoar"),
                    "dash velocity or cooldown mismatch " + q.one.getVelocity());
        });

        q.group("LightAgility soar");
        q.once("hold sneak to launch", () -> {
            light(q, "LightAgility");
            q.bind("LightAgility");
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            q.sneak(q.one, true);
            q.active(LightSoar.class);
        });
        q.until("forward flight grants resistance", 5, () -> {
            q.active(LightSoar.class);
            if (!q.one.hasPotionEffect(PotionEffectType.RESISTANCE)) return false;
            effect(q, q.one, PotionEffectType.RESISTANCE, 0);
            q.require(q.one.getVelocity().getZ() > .1 && !q.bp(q.one).isOnCooldown("LightSoar"),
                    "soar did not sustain forward motion");
            return true;
        });
        q.once("release removes owned resistance and closes only soar", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("LightAgility") && !q.one.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && q.bp(q.one).isOnCooldown("LightSoar") && !q.bp(q.one).isOnCooldown("LightDash"),
                    "soar release left its motion or resistance active, or set the wrong cooldown");
        });
    }

    private static void damage(WildsCheck q, DamageCause cause, DamageType source, double expected) {
        var event = new EntityDamageEvent(q.one, cause, DamageSource.builder(source).build(), 8);
        Bukkit.getPluginManager().callEvent(event);
        q.require(!event.isCancelled() && Math.abs(event.getDamage() - expected) < .001,
                cause + " damage=" + event.getDamage() + " cancelled=" + event.isCancelled());
    }

    private static void body(WildsCheck q) {
        q.group("EphemeralBody");
        q.once("separate fall and magic modifiers respect passive permission", () -> {
            light(q, "EphemeralBody");
            q.edit(LIGHT + "Passive.EphemeralBody.FallDamageModifier", .5);
            q.edit(LIGHT + "Passive.EphemeralBody.MagicDamageModifier", .25);
            damage(q, DamageCause.FALL, DamageType.FALL, 4);
            damage(q, DamageCause.MAGIC, DamageType.MAGIC, 2);
            q.permission(q.one, "bending.ability.EphemeralBody", false);
            damage(q, DamageCause.FALL, DamageType.FALL, 8);
            damage(q, DamageCause.MAGIC, DamageType.MAGIC, 8);
        });
    }

    private static void reaction(WildsCheck q) {
        q.group("WishfulThinking");
        q.once("hit below minimum loses health without triggering a wish", () -> {
            light(q, "WishfulThinking");
            String path = LIGHT + "Passive.WishfulThinking.";
            q.edit(path + "Chance", 100);
            q.edit(path + "MinimumHit", 2);
            q.edit(path + "EffectAmplifier", 1);
            q.edit(path + "EffectDuration", 3);
            q.edit(path + "ProcIntervalTicks", 40);
            q.one.damage(1);
            q.require(q.one.getHealth() == 19, "small hit failed to settle");
        });
        q.waitTicks(3);
        q.once("qualifying hit queues a deferred reaction", () -> {
            q.require(!q.one.hasPotionEffect(PotionEffectType.REGENERATION), "subthreshold hit triggered a wish");
            // Spigot 26.3 subtracts the last hit during its damage cooldown independently of invulnerability.
            q.one.setNoDamageTicks(0);
            q.one.setLastDamage(0);
            q.one.damage(4);
            q.require(q.one.getHealth() == 15, "qualifying hit expected 19 -> 15, got " + q.one.getHealth());
            q.require(!q.one.hasPotionEffect(PotionEffectType.REGENERATION), "wish must wait for damage settlement");
        });
        q.until("regeneration lands once and the cast ends", 6, () -> {
            if (!q.one.hasPotionEffect(PotionEffectType.REGENERATION)) return false;
            effect(q, q.one, PotionEffectType.REGENERATION, 1);
            q.require(!q.live("WishfulThinking"), "wish remained active after granting regeneration");
            return true;
        });
        q.once("second qualifying hit within interval", () -> {
            q.one.removePotionEffect(PotionEffectType.REGENERATION);
            q.one.setNoDamageTicks(0);
            q.one.setLastDamage(0);
            double before = q.one.getHealth();
            q.one.damage(4);
            q.require(q.one.getHealth() == before - 4, "repeat hit expected 4 damage, got " + (before - q.one.getHealth()));
        });
        q.waitTicks(3);
        q.once("interval prevents immediate reapplication", () -> {
            q.require(!q.one.hasPotionEffect(PotionEffectType.REGENERATION), "wish ignored its proc interval");
            SpiritReactions.leave(q.one);
        });
    }

    private static void afterglow(WildsCheck q) {
        q.group("Afterglow");
        q.once("start the scheduled residue away from both players", () -> {
            light(q, "Afterglow");
            q.edit(LIGHT + "Passive.Afterglow.HealAmount", 26);
            q.edit(LIGHT + "Passive.Afterglow.Duration", 1000);
            q.two.setHealth(12);
            // Wilds requires both sessions to remain alive. Start the same residue the death handler creates.
            new Afterglow(q.one, q.at(7.5, 1.5, 8.5));
            q.active(Afterglow.class);
        });
        q.waitTicks(2);
        q.once("unclaimed pulse waits for a nearby light spirit", () -> {
            q.active(Afterglow.class);
            q.require(q.two.getHealth() == 12, "distant recipient healed");
            q.face(q.two, q.at(7.5, 1, 8.5), null);
        });
        q.until("one successful heal consumes the residue", 4, () -> {
            if (q.live("Afterglow")) return false;
            q.require(q.two.getHealth() == 14, "afterglow health=" + q.two.getHealth());
            return true;
        });
        q.waitTicks(2);
        q.once("no more pulses after consumption", () ->
                q.require(q.two.getHealth() == 14 && !q.live("Afterglow"), "afterglow pulsed again"));
    }

    private static void alleviate(WildsCheck q) {
        q.group("Alleviate self");
        q.once("charge without a recipient in the aim line", () -> {
            light(q, "Alleviate");
            q.bind("Alleviate");
            q.edit(LIGHT + "Alleviate.Self.ChargeTime", 150);
            q.one.setHealth(14);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 0));
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 120, 0));
            q.sneak(q.one, true);
            q.active(Alleviate.class);
            q.require(q.one.hasPotionEffect(PotionEffectType.WEAKNESS)
                    && !q.one.hasPotionEffect(PotionEffectType.REGENERATION), "self cast skipped its charge");
        });
        q.until("cleanse only harmful effects and grant self blessings", 8, () -> {
            q.active(Alleviate.class);
            if (!q.one.hasPotionEffect(PotionEffectType.REGENERATION)) return false;
            q.require(!q.one.hasPotionEffect(PotionEffectType.WEAKNESS)
                    && q.one.hasPotionEffect(PotionEffectType.WATER_BREATHING)
                    && q.one.hasPotionEffect(PotionEffectType.NIGHT_VISION)
                    && q.one.getHealth() >= 14 && !q.bp(q.one).isOnCooldown("Alleviate"),
                    "incorrect self cleanse, health cost or cooldown");
            return true;
        });
        q.once("release clears petals and starts cooldown", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Alleviate") && q.bp(q.one).isOnCooldown("Alleviate") && q.displays() == 0,
                    "Alleviate did not close on release");
        });

        q.group("Alleviate transfer");
        q.once("target an injured player with exactly one affordable heal", () -> {
            light(q, "Alleviate");
            q.bind("Alleviate");
            q.edit(LIGHT + "Alleviate.Self.ChargeTime", 50);
            q.edit(LIGHT + "Alleviate.Others.Healing", 3);
            q.edit(LIGHT + "Alleviate.Others.SelfDamage", 2);
            q.edit(LIGHT + "Alleviate.Others.HealInterval", 150);
            q.one.setHealth(4);
            q.two.setHealth(10);
            q.two.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 0));
            q.face(q.two, q.at(7.5, 1, 8), null);
            q.aim(q.one, q.two.getBoundingBox().getCenter().toLocation(q.world));
            q.sneak(q.one, true);
            q.active(Alleviate.class);
            q.require(q.one.getHealth() == 4 && q.two.getHealth() == 10, "transfer skipped travel");
        });
        q.until("first heal debits caster down to two and cleanses target", 16, () -> {
            q.active(Alleviate.class);
            if (q.two.getHealth() == 10) return false;
            q.require(q.one.getHealth() == 2 && q.two.getHealth() == 13
                    && !q.two.hasPotionEffect(PotionEffectType.WEAKNESS)
                    && q.two.hasPotionEffect(PotionEffectType.REGENERATION),
                    "transfer health=" + q.one.getHealth() + "/" + q.two.getHealth());
            return true;
        });
        q.until("unaffordable follow-up closes the channel", 8, () -> {
            if (q.live("Alleviate")) return false;
            q.require(q.one.getHealth() == 2 && q.two.getHealth() < 16 && q.bp(q.one).isOnCooldown("Alleviate"),
                    "repeat transfer exceeded health reserve or was free");
            q.sneak(q.one, false);
            return true;
        });
    }

    private static void enlightenment(WildsCheck q) {
        q.group("Enlightenment early release");
        q.once("sneak starts preparation", () -> {
            light(q, "Enlightenment");
            q.bind("Enlightenment");
            q.sneak(q.one, true);
            q.require(Enlightenment.isPreparing(q.one), "no preparation");
        });
        q.once("release before charge is free and grants no blessing", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Enlightenment") && !q.bp(q.one).isOnCooldown("Enlightenment")
                    && !q.one.hasPotionEffect(PotionEffectType.GLOWING) && q.displays() == 0
                    && Stamina.remaining(q.one) == Stamina.maximum(), "early release committed or leaked");
        });

        q.group("Enlightenment blessing");
        q.once("charge beside another light spirit", () -> {
            light(q, "Enlightenment");
            q.bind("Enlightenment");
            q.edit(LIGHT + "Enlightenment.ChargeTime", .15);
            q.edit(LIGHT + "Enlightenment.EffectAmplifier", 2);
            q.edit(LIGHT + "Enlightenment.EnlightenRadius", 5);
            q.edit(LIGHT + "Enlightenment.Forcefield.Enabled", false);
            q.face(q.two, q.at(7.5, 1, 7.5), null);
            q.sneak(q.one, true);
            q.active(Enlightenment.class);
        });
        q.waitTicks(4);
        q.once("release grants distinct caster and companion levels", () -> {
            q.require(Enlightenment.isPreparing(q.one) && q.displays() > 0
                    && !q.one.hasPotionEffect(PotionEffectType.GLOWING)
                    && !q.two.hasPotionEffect(PotionEffectType.GLOWING), "blessing committed before release");
            q.sneak(q.one, false);
            effect(q, q.one, PotionEffectType.GLOWING, 3);
            effect(q, q.two, PotionEffectType.GLOWING, 1);
            q.require(!Enlightenment.isPreparing(q.one) && q.bp(q.one).isOnCooldown("Enlightenment")
                    && q.displays() == 0, "blessing left charge rays or skipped cooldown");
        });
    }
}
