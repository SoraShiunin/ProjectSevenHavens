package checks;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.dark.combo.Nightmare;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import org.bukkit.Material;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** DarkSpirit attacks, field lifetimes and combo gestures in the disposable arena. */
final class DarkCastChecks {
    private static final String DARK = "Spirits.Abilities.Spirits.DarkSpirit.";
    private final WildsCheck q;
    private Cow bystander, outside;
    private Creeper hostile;
    private CaveSpider spider;
    private double before;

    private DarkCastChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var dark = new DarkCastChecks(q);
        dark.echoes();
        dark.nightmare();
        dark.overtake();
        dark.pandemonium();
        dark.corruption();
        dark.onslaught();
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }
    private double stamina() { return Stamina.remaining(q.one); }

    private void prepare(String first, String... others) {
        for (Player p : new Player[] { q.one, q.two }) {
            var profile = q.bp(p);
            profile.getElements().clear();
            profile.getSubElements().clear();
            if (profile.isToggledPassives()) profile.toggleAllPassives();
        }
        q.bp(q.one).getElements().add(SpiritElement.DARK);
        q.bind(first);
        for (int i = 0; i < others.length; i++) q.bp(q.one).getAbilities().put(i + 2, others[i]);
    }

    private Cow cow(double x, double z) {
        Cow target = q.spawn(q.at(x, 1, z), Cow.class);
        target.setAI(false);
        return target;
    }

    private void echoes() {
        q.group("Echoes");
        q.once("begin a short charge", () -> {
            prepare("Echoes");
            q.edit(DARK + "Echoes.ChargeTime", 200L);
            q.face(q.two, q.at(7.5, 1, 9.5), null);
            bystander = cow(10.5, 4.5);
            outside = cow(7.5, 16.5);
            q.protect(q.b(10, 1, 4));
            before = stamina();
            q.sneak(q.one, true);
            q.active("Echoes");
        });
        q.once("early release discards the charge", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Echoes") && !cooling("Echoes") && stamina() == before && q.displays() == 0,
                    "short Echoes charged, survived or leaked shards");
        });
        q.once("charge again", () -> q.sneak(q.one, true));
        q.until("ready charge stays free until release", 8, () -> {
            if (q.active("Echoes").getRunningTicks() < 5) return false;
            q.require(q.displays() > 0 && !cooling("Echoes") && stamina() == before, "Echoes charge state");
            q.sneak(q.one, false);
            q.require(q.live("Echoes") && cooling("Echoes") && Math.abs(before - stamina() - 40) < .001,
                    "Echoes release cost " + (before - stamina()));
            return true;
        });
        q.until("expanding rings darken the exposed opponent after travel", 21, () -> {
            q.active("Echoes");
            if (!q.two.hasPotionEffect(PotionEffectType.DARKNESS)) return false;
            q.require(q.elapsed >= 8 && q.displays() > 0, "Echoes reached five blocks too early or without rings");
            return true;
        });
        q.until("both rings expire without crossing protection or range", 35, () -> {
            q.require(!bystander.hasPotionEffect(PotionEffectType.DARKNESS)
                    && !outside.hasPotionEffect(PotionEffectType.DARKNESS)
                    && !q.one.hasPotionEffect(PotionEffectType.DARKNESS), "Echoes darkened an excluded target");
            return !q.live("Echoes") && q.displays() == 0;
        });
    }

    private void nightmare() {
        q.group("Nightmare");
        q.once("start the Nightmare recipe", () -> {
            prepare("Intoxicate", "Onslaught", "Shackle");
            q.edit(DARK + "Combo.Nightmare.CurseDuration", 400L);
            q.sneak(q.one, true);
        });
        q.once("release on Onslaught", () -> {
            q.slot(q.one, 2);
            q.sneak(q.one, false);
        });
        q.once("punch while standing", () -> {
            q.punch(q.one);
            q.require(!q.live("Onslaught"), "standing punch started a rush");
        });
        q.once("hold Shackle to send out the wave", () -> {
            q.face(q.two, q.at(7.5, 1, 7.5), null);
            bystander = cow(11.5, 4.5);
            q.put(q.b(9, 1, 4), Material.STONE);
            q.put(q.b(9, 2, 4), Material.STONE);
            q.slot(q.one, 3);
            q.sneak(q.one, true);
            q.require(q.active(Nightmare.class).holding() && q.two.getHealth() == 20, "Nightmare skipped travel");
        });
        q.until("wave hits once while held and leaves the blocked target untouched", 10, () -> {
            var wave = q.active(Nightmare.class);
            if (wave.getRunningTicks() < 7) return false;
            q.require(q.hits("Nightmare", q.two) == 1 && q.two.getHealth() < 20 && q.displays() > 0,
                    "Nightmare wave hits=" + q.hits("Nightmare", q.two) + " health=" + q.two.getHealth());
            q.require(!cooling("Nightmare") && !q.two.hasPotionEffect(PotionEffectType.BLINDNESS)
                    && q.hits("Nightmare", bystander) == 0, "Nightmare cursed early or hit through the wall");
            q.sneak(q.one, false);
            q.require(!wave.holding() && cooling("Nightmare") && q.displays() == 0, "Nightmare release");
            return true;
        });
        q.until("release curses the damaged opponent", 4, () -> {
            q.active("Nightmare");
            if (!q.two.hasPotionEffect(PotionEffectType.BLINDNESS)) return false;
            for (var effect : new PotionEffectType[] { PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA,
                    PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
                    PotionEffectType.UNLUCK }) {
                q.require(q.two.hasPotionEffect(effect) && !bystander.hasPotionEffect(effect), "Nightmare " + effect);
            }
            return true;
        });
        q.until("curse expires without another damage pulse", 10, () -> {
            q.require(q.hits("Nightmare", q.two) == 1 && q.hits("Nightmare", bystander) == 0, "Nightmare repeated");
            return !q.live("Nightmare");
        });
    }

    private void overtake() {
        q.group("Overtake");
        q.once("prepare one eligible mob with an existing target", () -> {
            prepare("MaliceStance", "DarkTether");
            q.edit(DARK + "Combo.Overtake.SelectionRange", 5.0);
            q.face(q.two, q.at(7.5, 1, 11.5), null);
            hostile = q.spawn(q.at(7.5, 1, 8.5), Creeper.class);
            hostile.setAI(false);
            bystander = cow(7.5, 15.5);
            hostile.setTarget(bystander);
            q.require(bystander.equals(hostile.getTarget()), "missing prior mob target");
            q.sneak(q.one, true);
        });
        q.once("first DarkTether swing", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
        });
        q.once("second DarkTether swing", () -> q.punch(q.one));
        q.once("release starts a travelling link", () -> {
            q.sneak(q.one, false);
            q.active("Overtake");
            q.require(Overtake.permits(hostile, q.one) && bystander.equals(hostile.getTarget()), "instant mob control");
            before = stamina();
        });
        q.until("tendril arrives and redirects the mob to the closer opponent", 16, () -> {
            q.active("Overtake");
            if (!q.two.equals(hostile.getTarget())) return false;
            q.require(!Overtake.permits(hostile, q.one) && Overtake.permits(hostile, q.two)
                    && q.displays() > 0 && stamina() < before && !cooling("Overtake"), "invalid Overtake link");
            return true;
        });
        q.once("repeat the MaliceStance hold", () -> {
            q.slot(q.one, 1);
            q.sneak(q.one, true);
        });
        q.once("swing DarkTether again", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
        });
        q.once("finish the second pair of swings", () -> q.punch(q.one));
        q.once("recast returns the old target and releases control", () -> {
            q.active("Overtake");
            q.sneak(q.one, false);
            q.require(!q.live("Overtake") && cooling("Overtake") && Overtake.permits(hostile, q.one)
                    && bystander.equals(hostile.getTarget()) && q.displays() == 0, "Overtake restoration failed");
        });
    }

    private void pandemonium() {
        q.group("Pandemonium");
        q.once("begin the Intoxicate double hold", () -> {
            prepare("Intoxicate", "Shackle");
            q.edit(DARK + "Combo.Pandemonium.Duration", 600L);
            q.sneak(q.one, true);
        });
        q.once("release Intoxicate", () -> q.sneak(q.one, false));
        q.once("hold Intoxicate again", () -> q.sneak(q.one, true));
        q.once("release on Shackle to seed the storm", () -> {
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            bystander = cow(11.5, 4.5);
            q.protect(q.b(11, 1, 4));
            q.slot(q.one, 2);
            q.sneak(q.one, false);
            q.active("Pandemonium");
            q.require(cooling("Pandemonium") && !q.two.hasPotionEffect(PotionEffectType.SLOWNESS),
                    "Pandemonium failed to commit or reached a distant opponent on cast");
        });
        q.until("storm pulls inward and slows on arrival", 11, () -> {
            q.active("Pandemonium");
            if (!q.two.hasPotionEffect(PotionEffectType.SLOWNESS)) return false;
            q.require(q.elapsed >= 3 && q.two.getVelocity().getZ() < -.01 && q.displays() > 0,
                    "Pandemonium arrival tick=" + q.elapsed + " velocity=" + q.two.getVelocity());
            return true;
        });
        q.until("storm clears and spares the protected bystander", 15, () -> {
            q.require(!bystander.hasPotionEffect(PotionEffectType.SLOWNESS)
                    && Math.abs(bystander.getVelocity().getX()) < .001, "protected target pulled or slowed");
            return !q.live("Pandemonium") && q.displays() == 0;
        });
    }

    private void corruption() {
        q.group("Corruption");
        q.once("hold a field on the platform with one guaranteed summon", () -> {
            prepare("Corruption");
            q.bp(q.two).getElements().add(SpiritElement.DARK);
            q.face(q.one, q.at(7.5, 1, 10.5), null);
            q.face(q.two, q.at(7.5, 1, 13.5), null);
            bystander = cow(10.5, 10.5);
            // Every possible spawn site lies on solid floor with open space above.
            q.edit(DARK + "Corruption.SpawnChance", 1.0);
            q.edit(DARK + "Corruption.SpiderTotal", 1);
            q.edit(DARK + "Corruption.LingerTicks", 2);
            q.edit(DARK + "Corruption.FadeTicks", 5);
            q.sneak(q.one, true);
            q.active("Corruption");
        });
        q.until("tiles grow before the first pulse", 6, () -> {
            q.active("Corruption");
            q.require(!bystander.hasPotionEffect(PotionEffectType.POISON)
                    && !q.two.hasPotionEffect(PotionEffectType.RESISTANCE), "Corruption pulsed before growth");
            return q.displays() > 0;
        });
        q.until("poison outsiders, strengthen dark spirits and summon a spider", 12, () -> {
            Corruption field = q.active(Corruption.class);
            if (!bystander.hasPotionEffect(PotionEffectType.POISON)) return false;
            q.require(!bystander.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && q.two.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && !q.two.hasPotionEffect(PotionEffectType.POISON), "Corruption pulse chose wrong side");
            q.require(field.darkSpirit instanceof CaveSpider && field.darkSpirit.isValid()
                    && Corruption.forSpider(field.darkSpirit) == field, "missing Corruption spider");
            spider = (CaveSpider) field.darkSpirit;
            q.require(!cooling("Corruption") && q.displays() > 0, "Corruption ended while held");
            q.sneak(q.one, false);
            q.require(cooling("Corruption") && q.live("Corruption") && q.displays() > 0, "Corruption skipped linger");
            return true;
        });
        q.until("summon retires before the last tiles fade", 5, () -> {
            if (spider.isValid()) return false;
            q.require(q.live("Corruption") && Corruption.forSpider(spider) == null && q.displays() > 0,
                    "Corruption summon outlasted the field");
            return true;
        });
        q.until("faded field leaves the original floor", 9, () -> !q.live("Corruption")
                && q.displays() == 0 && q.b(7, 0, 10).getType() == Material.STONE);
    }

    private void charge() {
        prepare("Onslaught");
        q.face(q.two, q.at(7.5, 1, 5.2), null);
        bystander = cow(9, 4.5);
        q.sneak(q.one, true);
        q.punch(q.one);
        q.active("Onslaught");
    }

    private void onslaught() {
        q.group("Onslaught configured speed");
        q.once("start parallel rushes at stock and half speed", () -> {
            prepare("Onslaught");
            q.bp(q.two).getElements().add(SpiritElement.DARK);
            q.bind(q.two, "Onslaught", 1);
            // Both players face +Z in separate clear lanes. Speed is captured at cast time.
            q.sneak(q.one, true);
            q.punch(q.one);
            q.active(q.one, "Onslaught");
            q.edit(DARK + "Onslaught.Speed", .215);
            q.sneak(q.two, true);
            q.punch(q.two);
            q.active(q.two, "Onslaught");
        });
        q.until("stock rush retains unit velocity and half speed moves half as fast", 4, () -> {
            q.active(q.one, "Onslaught");
            q.active(q.two, "Onslaught");
            double stock = q.one.getVelocity().getZ(), slow = q.two.getVelocity().getZ();
            if (stock == 0 && slow == 0) return false;
            q.require(Math.abs(stock - 1) < .001 && Math.abs(slow - .5) < .001,
                    "Onslaught velocities at 0.43 and 0.215 were " + stock + " and " + slow);
            q.sneak(q.one, false);
            q.sneak(q.two, false);
            return true;
        });

        q.group("Onslaught cancelled motion");
        q.once("veto the rush velocity", () -> {
            q.vetoVelocity(true);
            charge();
        });
        q.until("blocked rush cannot inflict contact damage", 4, () -> {
            q.require(q.hits("Onslaught", q.two) == 0 && q.two.getHealth() == 20
                    && !q.two.hasPotionEffect(PotionEffectType.POISON)
                    && !q.one.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && Math.abs(q.one.getVelocity().getZ()) < .001, "vetoed rush affected a participant");
            return !q.live("Onslaught") && cooling("Onslaught");
        });

        q.group("Onslaught");
        q.once("sneak and punch into body contact", this::charge);
        q.until("rush hits the overlapping body and spares the nearby cow", 5, () -> {
            q.active("Onslaught");
            if (q.hits("Onslaught", q.two) == 0) return false;
            q.require(q.two.getHealth() < 20 && q.two.hasPotionEffect(PotionEffectType.POISON)
                    && q.two.hasPotionEffect(PotionEffectType.SLOWNESS), "missing Onslaught contact effects");
            q.require(q.hits("Onslaught", bystander) == 0 && !bystander.hasPotionEffect(PotionEffectType.POISON),
                    "Onslaught hit a nonoverlapping target");
            q.require(q.one.getVelocity().getZ() > .1 && q.one.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && !cooling("Onslaught"), "Onslaught rush state, velocity=" + q.one.getVelocity());
            q.sneak(q.one, false);
            q.require(!q.live("Onslaught") && cooling("Onslaught"), "rush survived release");
            return true;
        });
        q.until("release clears the rush buff", 5, () -> !q.one.hasPotionEffect(PotionEffectType.RESISTANCE));
    }
}
