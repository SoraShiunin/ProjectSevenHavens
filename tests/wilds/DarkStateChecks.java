package checks;

import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.dark.DarkSoar;
import com.projectsevenhavens.spirit.listeners.SpiritReactions;

/** Exercise dark inputs, stance ownership and reactive passives in the disposable arena. */
final class DarkStateChecks {
    private static final String DARK = "Spirits.Abilities.Spirits.DarkSpirit.";
    private static final String AURA = DARK + "Passive.SinisterAura.";
    private final WildsCheck q;
    private double before;
    private Cow victim, distant;
    private Creeper hostile;
    private double attack, movement, jump;

    private DarkStateChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var dark = new DarkStateChecks(q);
        dark.berserker();
        dark.agility();
        dark.hunt();
        dark.malice();
        dark.predator();
        dark.body();
        dark.aura();
    }

    private void dark() {
        // Keep unrelated chi, fall protection and spirit reactions out of these measurements.
        for (var p : List.of(q.one, q.two)) {
            q.bp(p).getElements().clear();
            q.bp(p).getSubElements().clear();
        }
        q.bp(q.one).getElements().add(SpiritElement.DARK);
        q.permission(q.one, "bending.darkspirit.passive", true);
        q.permission(q.one, "bending.ability.DarkAlliance", false);
        q.edit(AURA + "Chance", 0);
    }

    private boolean cooling(String key) { return q.bp(q.one).isOnCooldown(key); }
    private double stamina() { return Stamina.remaining(q.one); }

    private void near(double actual, double expected, String label) {
        q.require(Math.abs(actual - expected) < .001, label + " " + actual + " expected " + expected);
    }

    private Cow cow(double x, double z) {
        Cow target = q.spawn(q.at(x, 1, z), Cow.class);
        target.setAI(false);
        return target;
    }

    private void strike(Cow target, double expected) {
        target.setNoDamageTicks(0);
        target.setLastDamage(0);
        double initial = target.getHealth();
        target.damage(2, q.one);
        near(initial - target.getHealth(), expected, "native melee damage");
    }

    private void berserker() {
        q.group("Berserker");
        q.once("refuse sacrifice below half health", () -> {
            dark();
            q.bind("Berserker");
            q.edit(DARK + "Berserker.DurationTicks", 8);
            q.one.setHealth(9);
            before = stamina();
            q.punch(q.one);
            q.require(!q.live("Berserker") && !cooling("Berserker") && q.one.getHealth() == 9, "unsafe sacrifice");
            near(stamina(), before, "refused cast stamina");
        });
        q.once("cancel start before health, stamina and shards", () -> {
            q.one.setHealth(20);
            q.veto("Berserker");
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live("Berserker") && !cooling("Berserker") && q.one.getHealth() == 20
                    && !q.one.hasPotionEffect(PotionEffectType.STRENGTH) && q.displays() == 0, "vetoed surge");
            near(stamina(), before, "vetoed cast stamina");
        });
        q.once("sacrifice fifteen health for a timed surge", () -> {
            q.punch(q.one);
            q.active("Berserker");
            near(q.one.getHealth(), 5, "retained health");
            near(before - stamina(), 20, "activation cost");
            q.require(!cooling("Berserker") && q.one.hasPotionEffect(PotionEffectType.STRENGTH)
                    && q.one.getAbsorptionAmount() > 0 && q.displays() == 23, "missing burst or premature recovery");
        });
        q.once("melee gains the actual sacrifice multiplier", () -> {
            q.slot(q.one, 2);
            q.active("Berserker");
            strike(cow(7.5, 6.5), 5);
        });
        q.until("timed surge expires", 12, () -> !q.live("Berserker"));
        q.once("recovery clears bursts and outgoing bonus", () -> {
            q.require(cooling("Berserker") && q.displays() == 0, "missing cooldown or leaked shards");
            strike(cow(9.5, 4.5), 2);
        });
    }

    private void agility() {
        q.group("DarkAgility");
        q.once("veto dash before movement or debit", () -> {
            dark();
            q.edit(DARK + "DarkAgility.DarkSoar.Duration", 2000);
            q.bind("DarkAgility");
            before = stamina();
            q.veto("DarkAgility");
            q.punch(q.one);
            q.veto(null);
            q.require(!cooling("DarkDash") && !q.live("DarkAgility"), "vetoed dash started");
            near(q.one.getVelocity().getZ(), 0, "vetoed motion");
            near(stamina(), before, "vetoed dash stamina");
        });
        q.once("punch dashes south and cools only dash", () -> {
            q.punch(q.one);
            q.require(q.one.getVelocity().getZ() > .9 && !q.live("DarkAgility")
                    && cooling("DarkDash") && !cooling("DarkSoar") && !cooling("DarkAgility"),
                    "dash " + q.one.getVelocity());
            near(before - stamina(), 20, "dash debit");
            q.one.setVelocity(new Vector());
        });
        q.once("dash recovery refuses a repeat", () -> {
            before = stamina();
            q.punch(q.one);
            near(q.one.getVelocity().getZ(), 0, "repeat dash");
            near(stamina(), before, "repeat dash stamina");
        });
        q.once("sneak still starts soar during dash recovery", () -> {
            q.require(cooling("DarkDash"), "dash recovery expired early");
            q.sneak(q.one, true);
            q.active(DarkSoar.class);
            q.require(!cooling("DarkSoar"), "early soar cooldown");
        });
        q.until("forward flight", 5, () -> q.one.getVelocity().getZ() > .6);
        q.once("steer east", () -> q.aim(q.one, q.one.getEyeLocation().add(4, 0, 0)));
        q.until("soar follows new aim", 5, () -> {
            q.active(DarkSoar.class);
            return q.one.getVelocity().getX() > .6 && Math.abs(q.one.getVelocity().getZ()) < .05;
        });
        q.once("release sneak", () -> q.sneak(q.one, false));
        q.until("release starts independent soar recovery", 4,
                () -> !q.live("DarkAgility") && cooling("DarkSoar") && !cooling("DarkAgility"));
    }

    private double value(Attribute type) { return q.one.getAttribute(type).getValue(); }

    private void physical(double multiplier) {
        near(value(Attribute.ATTACK_DAMAGE), attack * multiplier, "attack");
        near(value(Attribute.MOVEMENT_SPEED), movement * multiplier, "speed");
        near(value(Attribute.JUMP_STRENGTH), jump * multiplier, "jump");
    }

    private void hunt() {
        q.group("HuntStance");
        q.once("gain three physical boosts and triple action cost", () -> {
            dark();
            q.bind("HuntStance");
            attack = value(Attribute.ATTACK_DAMAGE);
            movement = value(Attribute.MOVEMENT_SPEED);
            jump = value(Attribute.JUMP_STRENGTH);
            q.punch(q.one);
            var stance = q.active("HuntStance");
            q.require(q.bp(q.one).getStance() == stance, "hunt ownership");
            physical(1.4);
            before = stamina();
            q.require(Stamina.spendAmount(stance, 3), "refused hunt payment");
            near(before - stamina(), 9, "hunt debit");
        });
        q.once("vetoed replacement retains Hunt and its modifiers", () -> {
            q.bind(q.one, "PredatorStance", 2);
            q.veto("PredatorStance");
            before = stamina();
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live("PredatorStance") && !cooling("PredatorStance") && !cooling("HuntStance")
                    && q.bp(q.one).getStance() == q.active("HuntStance"), "veto displaced Hunt");
            near(stamina(), before, "replacement veto stamina");
            physical(1.4);
        });
        q.once("replacement restores attributes and ordinary action cost", () -> {
            q.punch(q.one);
            var replacement = q.active("PredatorStance");
            q.require(q.bp(q.one).getStance() == replacement && !q.live("HuntStance") && cooling("HuntStance"),
                    "previous stance survived replacement");
            physical(1);
            before = stamina();
            q.require(Stamina.spendAmount(replacement, 3), "refused ordinary payment");
            near(before - stamina(), 3, "ordinary debit");
        });
        q.once("removing original bind ends the new stance", () -> {
            q.bp(q.one).applySavedBinds(Map.of(1, "HuntStance"));
            q.require(!q.live("PredatorStance") && q.bp(q.one).getStance() == null && cooling("PredatorStance"),
                    "predator survived unbind");
            physical(1);
        });
    }

    private void malice() {
        q.group("MaliceStance");
        q.once("deter only mobs targeting the caster", () -> {
            dark();
            q.bind("MaliceStance");
            hostile = q.spawn(q.at(7.5, 1, 7.5), Creeper.class);
            Creeper other = q.spawn(q.at(10.5, 1, 6.5), Creeper.class);
            hostile.setAI(false);
            other.setAI(false);
            hostile.setTarget(q.one);
            other.setTarget(q.two);
            q.require(hostile.getTarget() == q.one && other.getTarget() == q.two, "missing initial targets");
            q.punch(q.one);
            q.require(q.bp(q.one).getStance() == q.active("MaliceStance")
                    && hostile.getTarget() == null && other.getTarget() == q.two, "deter changed wrong targets");
        });
        q.until("lit, temporary dark shards", 4, () -> q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && !d.isPersistent() && d.getBrightness() != null
                        && d.getScoreboardTags().contains("psh_malice_shard")).count() >= 2);
        q.once("retarget between pulses", () -> {
            hostile.setTarget(q.one);
            q.require(hostile.getTarget() == q.one, "retarget refused before pulse");
        });
        q.once("no early deterrence", () -> q.require(hostile.getTarget() == q.one, "premature pulse"));
        q.until("next pulse clears target", 11, () -> {
            q.active("MaliceStance");
            return hostile.getTarget() == null;
        });
        q.once("punch releases shards and stance", () -> {
            q.punch(q.one);
            q.require(!q.live("MaliceStance") && q.bp(q.one).getStance() == null && q.displays() == 0,
                    "malice residue");
        });
    }

    private void predator() {
        q.group("PredatorStance");
        q.once("enter stance with missing hunger", () -> {
            dark();
            q.bind("PredatorStance");
            q.one.setSaturation(0);
            q.one.setFoodLevel(13);
            q.edit(DARK + "PredatorStance.FeedIntervalTicks", 4);
            q.edit(DARK + "PredatorStance.Hunger", 2);
            q.punch(q.one);
            q.require(q.bp(q.one).getStance() == q.active("PredatorStance"), "predator ownership");
            // Keep the stance active without generating a second bound punch on native contact.
            q.slot(q.one, 2);
        });
        q.once("food veto leaves health damage intact and preserves the next feed", () -> {
            var veto = new Listener() {
                boolean seen;
                @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
                public void food(FoodLevelChangeEvent event) {
                    if (event.getEntity() != q.one) return;
                    seen = event.getFoodLevel() == 15;
                    event.setCancelled(true);
                }
            };
            Bukkit.getPluginManager().registerEvents(veto, q);
            try { strike(cow(7.5, 6.5), 2); }
            finally { HandlerList.unregisterAll(veto); }
            q.require(veto.seen && q.one.getFoodLevel() == 13, "food event skipped or veto ignored");
            strike(cow(9.5, 4.5), 2);
            q.require(q.one.getFoodLevel() == 15, "veto consumed interval");
        });
        q.once("second eligible hit inside interval cannot feed", () -> {
            strike(cow(5.5, 4.5), 2);
            q.require(q.one.getFoodLevel() == 15, "duplicate feed");
        });
        q.waitTicks(3);
        q.once("feed again after interval, cap at full", () -> {
            q.one.setFoodLevel(19);
            strike(cow(7.5, 2.5), 2);
            q.require(q.one.getFoodLevel() == 20, "failed to refill");
        });
        q.once("toggle off starts recovery", () -> {
            q.slot(q.one, 1);
            q.punch(q.one);
            q.require(!q.live("PredatorStance") && cooling("PredatorStance")
                    && q.bp(q.one).getStance() == null, "predator exit");
        });
    }

    private void hit(double base, double expected) {
        q.one.setNoDamageTicks(0);
        q.one.setLastDamage(0);
        double initial = q.one.getHealth();
        q.one.damage(base, q.two);
        near(initial - q.one.getHealth(), expected, "damage taken");
    }

    private void fall(double expected) {
        var fall = new EntityDamageEvent(q.one, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), 4);
        Bukkit.getPluginManager().callEvent(fall);
        q.require(!fall.isCancelled(), "unexpected fall immunity");
        near(fall.getDamage(), expected, "fall damage");
    }

    private void body() {
        q.group("EtherealBody");
        q.once("distinct fall and living melee reductions", () -> {
            dark();
            q.edit(DARK + "Passive.EtherealBody.FallDamageModifier", .25);
            q.edit(DARK + "Passive.EtherealBody.AttackDamageModifier", .5);
            q.face(q.two, q.at(7.5, 1, 6.5), q.one.getEyeLocation());
            fall(1);
            hit(4, 2);
        });
        q.once("permission denial restores both damage paths", () -> {
            q.permission(q.one, "bending.ability.EtherealBody", false);
            fall(4);
            hit(4, 4);
        });
    }

    private static final List<PotionEffectType> CURSES = List.of(PotionEffectType.SLOWNESS,
            PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
            PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA);

    private boolean clean(LivingEntity target) {
        return CURSES.stream().noneMatch(target::hasPotionEffect);
    }

    private void aura() {
        q.group("SinisterAura");
        q.once("subthreshold damage cannot trigger the wave", () -> {
            dark();
            SpiritReactions.leave(q.one);
            q.permission(q.one, "bending.ability.EtherealBody", false);
            q.edit(AURA + "Chance", 100);
            q.edit(AURA + "MinimumHit", 2);
            q.edit(AURA + "Cooldown", 1000);
            q.edit(AURA + "Range", 3);
            q.edit(AURA + "ExpansionSpeed", .5);
            q.face(q.two, q.at(7.5, 1, 6.5), q.one.getEyeLocation());
            victim = cow(9.5, 4.5);
            distant = cow(7.5, 12.5);
            hit(1, 1);
        });
        q.waitTicks(2);
        q.once("confirmed threshold hit schedules a deferred reaction", () -> {
            q.require(!q.live("SinisterAura") && clean(victim), "weak hit triggered aura");
            hit(2, 2);
            q.require(!q.live("SinisterAura"), "reaction before damage settlement");
        });
        q.until("wave starts", 4, () -> q.live("SinisterAura"));
        q.until("dark wave debuffs nearby opponent", 6,
                () -> CURSES.stream().allMatch(victim::hasPotionEffect));
        q.until("expansion terminates", 8, () -> !q.live("SinisterAura"));
        q.once("exclude caster and distant mob, then strike during recovery", () -> {
            q.require(clean(q.one) && clean(distant) && CURSES.stream().allMatch(victim::hasPotionEffect),
                    "incorrect aura targets");
            hit(2, 2);
        });
        q.waitTicks(2);
        q.once("reaction timer blocks a second wave", () -> {
            q.require(!q.live("SinisterAura"), "reaction ignored cooldown");
            SpiritReactions.leave(q.one);
        });
    }
}
