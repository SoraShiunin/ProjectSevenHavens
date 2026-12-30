package checks;

import java.util.List;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.light.Orb;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Exercise bound inputs, travel, live contacts and the three stationary Light recipes. */
final class LightCastChecks {
    private static final String LIGHT = "Spirits.Abilities.Spirits.LightSpirit.";
    private final WildsCheck q;
    private Cow cow;
    private Creeper monster;
    private double before;

    private LightCastChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var light = new LightCastChecks(q);
        light.lumen();
        light.orb();
        light.safeguard();
        light.corruption();
        light.rejuvenate();
        light.sanctuary();
    }

    private void bind(String name) {
        q.bp(q.one).addElement(SpiritElement.LIGHT);
        q.permission(q.one, "bending.ability." + name, true);
        q.bind(name);
        before = Stamina.remaining(q.one);
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void spent(double expected) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < .001, "Light stamina debit " + actual + " expected " + expected);
    }

    private boolean effect(LivingEntity recipient, PotionEffectType type, int amplifier) {
        var current = recipient.getPotionEffect(type);
        return current != null && current.getAmplifier() == amplifier;
    }

    private void lumen() {
        q.group("Lumen lost target");
        q.once("lock a nearby opponent without charging on selection", () -> {
            bind("Lumen");
            q.face(q.two, q.at(7.5, 1, 7), null);
            q.punch(q.one);
            q.active("Lumen");
            spent(0);
            q.require(!cooling("Lumen"), "selection started recovery");
        });
        q.once("leave range before the light arrives", () -> {
            q.active("Lumen");
            q.face(q.two, q.at(7.5, 1, 12), null);
        });
        q.until("invalid lock ends", 4, () -> !q.live("Lumen"));
        q.once("no payment or drain on lost target", () -> {
            spent(0);
            q.require(!cooling("Lumen") && q.hits("Lumen", q.two) == 0 && q.two.getHealth() == 20
                    && q.two.getSaturation() > 0 && !q.two.hasPotionEffect(PotionEffectType.HUNGER), "lost lock landed");
        });

        q.group("Lumen");
        q.once("aim through two bodies", () -> {
            bind("Lumen");
            q.edit(LIGHT + "Lumen.Range", 5);
            cow = q.spawn(q.at(7.5, 1.5, 8.5), Cow.class);
            cow.setAI(false);
            q.face(q.two, q.at(7.5, 1, 7), null);
            q.two.setSaturation(4.5F);
            q.two.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 189, 0));
            q.punch(q.one);
            q.active("Lumen");
            spent(0);
        });
        q.until("nearest body takes the travelling hit", 7, () -> !q.live("Lumen"));
        q.once("convert regeneration and debit once", () -> {
            spent(20);
            q.require(cooling("Lumen") && q.hits("Lumen", q.two) == 1 && q.hits("Lumen", cow) == 0
                    && cow.isValid() && q.two.getHealth() < 20 && q.two.getSaturation() == 0
                    && effect(q.two, PotionEffectType.HUNGER, 0) && effect(q.two, PotionEffectType.WITHER, 0)
                    && !q.two.hasPotionEffect(PotionEffectType.REGENERATION), "Lumen contact or conversion");
        });
    }

    private void orb() {
        q.group("Orb");
        q.once("begin a grounded placement", () -> {
            bind("Orb");
            q.edit(LIGHT + "Orb.ChargeTime", 300);
            q.edit(LIGHT + "Orb.WarmUpTime", 200);
            q.edit(LIGHT + "Orb.PlaceRange", 4);
            q.edit(LIGHT + "Orb.RequireGround", true);
            q.sneak(q.one, true);
            q.require(Orb.isPreparing(q.one), "no orb preparation");
        });
        q.once("early release discards preview for free", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Orb") && !cooling("Orb") && q.displays() == 0, "early orb survived");
            spent(0);
        });
        q.once("hold a second orb", () -> q.sneak(q.one, true));
        q.until("charged preview stays unpaid", 10, () -> {
            spent(0);
            return q.active("Orb").getRunningTicks() >= 6 && Orb.isPreparing(q.one) && q.displays() > 0;
        });
        q.once("release plants one trap above stone", () -> {
            q.sneak(q.one, false);
            var center = q.active("Orb").getLocation();
            q.require(!Orb.isPreparing(q.one) && !cooling("Orb") && center != null
                    && center.distanceSquared(q.at(7.5, 1.35, 8.5)) < .001, "grounded placement " + center);
            spent(32);
            q.face(q.two, q.at(7.5, 1, 9.7), null);
            cow = q.spawn(q.at(6.5, 1, 8.5), Cow.class);
            cow.setAI(false);
            q.protect(cow.getLocation().getBlock());
        });
        q.once("warmup blocks immediate contact", () -> {
            q.active("Orb");
            q.require(q.two.getHealth() == 20 && q.hits("Orb", q.two) == 0, "orb skipped warmup");
        });
        q.until("expanding shell damages and disorients", 14, () -> q.two.getHealth() < 20
                && q.two.hasPotionEffect(PotionEffectType.BLINDNESS) && q.two.hasPotionEffect(PotionEffectType.NAUSEA));
        q.until("burst finishes", 20, () -> !q.live("Orb"));
        q.once("each body at most once and protected body untouched", () -> {
            q.require(cooling("Orb") && q.hits("Orb", q.two) == 1 && q.hits("Orb", cow) == 0
                    && !cow.hasPotionEffect(PotionEffectType.BLINDNESS) && !cow.hasPotionEffect(PotionEffectType.NAUSEA),
                    "orb repeated contact, missed recovery or crossed protection");
        });
    }

    private void safeguard() {
        var ailments = List.of(PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
                PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
                PotionEffectType.UNLUCK, PotionEffectType.WITHER);
        q.group("Safeguard");
        q.once("protect an existing resistance grant and cleanse ailments", () -> {
            bind("Safeguard");
            q.edit(LIGHT + "Safeguard.Duration", 450);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 2));
            for (var type : ailments) q.require(q.one.addPotionEffect(new PotionEffect(type, 193, 0)), "missing " + type);
            q.sneak(q.one, true);
            q.active("Safeguard");
            spent(80);
        });
        q.once("release and change the bind", () -> {
            q.sneak(q.one, false);
            q.bind("Lumen");
        });
        q.until("guard persists independently of selection", 4, () -> {
            q.active("Safeguard");
            return !cooling("Safeguard") && ailments.stream().noneMatch(q.one::hasPotionEffect)
                    && effect(q.one, PotionEffectType.RESISTANCE, 2) && effect(q.one, PotionEffectType.WATER_BREATHING, 1)
                    && effect(q.one, PotionEffectType.INVISIBILITY, 0) && effect(q.one, PotionEffectType.GLOWING, 0)
                    && effect(q.one, PotionEffectType.FIRE_RESISTANCE, 0);
        });
        q.until("guard expires", 12, () -> !q.live("Safeguard"));
        q.once("only owned effects end at recovery", () -> q.require(cooling("Safeguard")
                && effect(q.one, PotionEffectType.RESISTANCE, 2) && !q.one.hasPotionEffect(PotionEffectType.WATER_BREATHING)
                && !q.one.hasPotionEffect(PotionEffectType.GLOWING) && !q.one.hasPotionEffect(PotionEffectType.INVISIBILITY)
                && !q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE), "guard effect ownership"));
    }

    private void field(String name, String input) {
        q.group(name);
        q.once("first empty punch with " + input, () -> {
            bind(input);
            q.permission(q.one, "bending.ability." + name, true);
            q.edit(LIGHT + "Combo." + name + ".EffectInterval", 1);
            q.edit(LIGHT + "Combo." + name + ".Duration", 350);
            q.punch(q.one);
        });
        q.once("second empty punch", () -> q.punch(q.one));
        q.once("press sneak without completing the field", () -> {
            q.sneak(q.one, true);
            q.require(!q.live(name) && !cooling(name), "premature field");
        });
        q.once("release completes " + name, () -> {
            q.sneak(q.one, false);
            q.active(name);
            q.require(cooling(name) && !q.live(input), "field admission or precursor cleanup");
            spent(60);
        });
    }

    private void corruption() {
        field("RadiantCorruption", "Lumen");
        q.once("enter the outer part of the growing circle", () -> {
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.two.setSaturation(4);
            q.two.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 189, 1));
        });
        q.until("drain and convert the recipient without touching the caster", 6, () -> {
            if (q.hits("RadiantCorruption", q.two) == 0) return false;
            q.require(q.two.getSaturation() == 0 && q.two.getHealth() < 20
                    && effect(q.two, PotionEffectType.HUNGER, 4) && effect(q.two, PotionEffectType.WITHER, 1)
                    && !q.two.hasPotionEffect(PotionEffectType.REGENERATION) && q.one.getHealth() == 20
                    && q.one.getSaturation() > 0, "radiant field conversion");
            return true;
        });
        q.until("radiant field expires", 9, () -> !q.live("RadiantCorruption"));
    }

    private void rejuvenate() {
        field("Rejuvenate", "Alleviate");
        q.once("put a friend and a Dark-only player on opposite sides", () -> {
            q.bp(q.two).addElement(SpiritElement.DARK);
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            cow = q.spawn(q.at(7.5, 1, 2.5), Cow.class);
            cow.setAI(false);
        });
        q.until("regenerate caster and cow but damage Dark-only player", 6, () ->
                effect(q.one, PotionEffectType.REGENERATION, 0) && effect(cow, PotionEffectType.REGENERATION, 0)
                && q.hits("Rejuvenate", cow) == 0 && q.hits("Rejuvenate", q.two) > 0 && q.two.getHealth() < 20
                && !q.two.hasPotionEffect(PotionEffectType.REGENERATION));
        q.until("healing field expires", 9, () -> !q.live("Rejuvenate"));
    }

    private void sanctuary() {
        q.group("Sanctuary");
        q.once("start the Alleviate tap", () -> {
            bind("Alleviate");
            q.permission(q.one, "bending.ability.Sanctuary", true);
            q.permission(q.one, "bending.ability.Shelter", true);
            q.bp(q.one).getAbilities().put(2, "Shelter");
            q.edit(LIGHT + "Combo.Sanctuary.Duration", 550);
            q.sneak(q.one, true);
        });
        q.once("release Alleviate", () -> q.sneak(q.one, false));
        q.once("hold Alleviate again", () -> q.sneak(q.one, true));
        q.once("release on Shelter to start the wave", () -> {
            q.slot(q.one, 2);
            q.sneak(q.one, false);
            q.active("Sanctuary");
            q.require(cooling("Sanctuary") && !q.live("Alleviate") && !q.live("Shelter"), "wave admission");
            spent(60);
            q.bp(q.two).addElement(SpiritElement.LIGHT);
            q.bp(q.two).addElement(SpiritElement.DARK);
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.two.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 200, 0));
            monster = q.spawn(q.at(7.5, 1, 2.5), Creeper.class);
            monster.setAI(false);
        });
        q.once("contacts cannot run ahead of the visible wave", () -> q.require(
                !q.two.hasPotionEffect(PotionEffectType.RESISTANCE) && q.two.hasPotionEffect(PotionEffectType.WEAKNESS)
                && q.hits("Sanctuary", monster) == 0, "premature sanctuary contact"));
        q.until("Light wins over Dark and the monster takes damage", 9, () ->
                effect(q.two, PotionEffectType.RESISTANCE, 1) && !q.two.hasPotionEffect(PotionEffectType.WEAKNESS)
                && q.two.getHealth() == 20 && q.hits("Sanctuary", q.two) == 0
                && q.hits("Sanctuary", monster) > 0 && monster.getHealth() < 20);
        q.until("wave expires", 10, () -> !q.live("Sanctuary"));
    }
}
