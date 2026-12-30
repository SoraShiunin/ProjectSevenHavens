package checks;

import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Husk;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.waterbending.BloodInputs;

/** Real hotbar, swing and sneak events from the isolated two-player Wilds arena. */
final class BloodChecks {
    private static final String CONTROL = "BloodControl";
    private static final String WATER = "Abilities.Water.";
    private final WildsCheck q;
    private Cow cow, other;
    private Mob original;
    private Map<Integer, String> saved;
    private LivingEntity pending;
    private double beforeAdd;

    private BloodChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new BloodChecks(q);
        checks.control();
        checks.fight();
        checks.struggle();
        checks.rip();
        checks.siphon();
        checks.land(false);
        checks.land(true);
    }

    private Cow cow(double x, double z) {
        Cow body = q.spawn(q.at(x, 1, z), Cow.class);
        body.setAI(false);
        return body;
    }

    private void aim(LivingEntity body) {
        q.aim(q.one, body.getBoundingBox().getCenter().toLocation(q.world));
    }

    private void spent(double before, double expected, String action) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < 1e-6, action + " cost " + actual + ", expected " + expected);
    }

    private void denied(String name) {
        String permission = "bending.ability." + name;
        q.permission(q.one, permission, false);
        q.require(!q.one.hasPermission(permission), "permission still granted " + name);
        double before = Stamina.remaining(q.one);
        q.sneak(q.one, true);
        q.require(!q.live(name), name + " started without permission");
        q.sneak(q.one, false);
        q.require(!q.bp(q.one).isOnCooldown(name), name + " denied cast entered recovery");
        spent(before, 0, name + " denied");
        q.permission(q.one, permission, true);
    }

    private void add(LivingEntity target) {
        q.bind(q.one, CONTROL, 4);
        saved = Map.copyOf(q.bp(q.one).savedBinds());
        aim(target);
        double before = Stamina.remaining(q.one);
        q.sneak(q.one, true);
        q.active(CONTROL);
        q.require(MultiAbilityManager.hasMultiAbilityBound(q.one, CONTROL)
                && q.one.getInventory().getHeldItemSlot() == 0 && q.bp(q.one).getAbilities().size() == 9,
                "expected Add selected on the nine-slot overlay");
        spent(before, 0, "opening BloodControl");
        launchAdd(target);
    }

    private void launchAdd(LivingEntity target) {
        pending = target;
        beforeAdd = Stamina.remaining(q.one);
        q.punch(q.one);
        q.require(!BloodInputs.held(target), "Add captured before the pulse travelled");
        spent(beforeAdd, 0, "Add launch");
    }

    private void awaitAdd(boolean releaseSneak) {
        q.until("Add captures and pays on pulse arrival", 8, () -> {
            q.active(CONTROL);
            if (!BloodInputs.held(pending)) {
                spent(beforeAdd, 0, "Add in flight");
                return false;
            }
            // progress() captures before charging the first tick of active upkeep.
            spent(beforeAdd, 10 + 50.0 / 20, "Add plus first hold tick");
            if (releaseSneak) q.sneak(q.one, false);
            return true;
        });
    }

    private void exit(LivingEntity target) {
        q.slot(q.one, 9);
        q.punch(q.one);
        q.require(!q.live(CONTROL) && !BloodInputs.held(target) && !MultiAbilityManager.hasMultiAbilityBound(q.one)
                && saved.equals(q.bp(q.one).getAbilities()) && q.one.getInventory().getHeldItemSlot() == 3
                && q.bp(q.one).isOnCooldown(CONTROL) && q.displays() == 0, "Exit left a hold, overlay or marker");
    }

    private void control() {
        q.group(CONTROL);
        q.once("permission and veto leave the underlying bar intact", () -> {
            q.bind(q.one, CONTROL, 4);
            denied(CONTROL);
            q.veto(CONTROL);
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            q.veto(null);
            q.require(!q.live(CONTROL) && !MultiAbilityManager.hasMultiAbilityBound(q.one)
                    && CONTROL.equals(q.bp(q.one).getAbilities().get(4)), "vetoed overlay changed the binding");
        });
        q.once("Add one body", () -> {
            q.edit(WATER + CONTROL + ".ActionCooldown", 1);
            cow = cow(7.5, 8.5);
            add(cow);
        });
        awaitAdd(true);
        q.once("Hurt denied independently of Add", () -> {
            q.slot(q.one, 3);
            q.permission(q.one, "bending.ability.BloodControl.Hurt", false);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            spent(before, 0, "denied Hurt");
            q.require(BloodInputs.held(cow) && cow.getHealth() == 10, "denied Hurt changed the body");
            q.permission(q.one, "bending.ability.BloodControl.Hurt", true);
        });
        q.once("Hurt once", () -> {
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            spent(before, 30, "Hurt");
            q.require(cow.getHealth() == 8 && q.hits(CONTROL, cow) == 1, "Hurt health " + cow.getHealth());
        });
        q.once("Weaken the held group", () -> {
            q.slot(q.one, 4);
            q.punch(q.one);
            q.require(cow.hasPotionEffect(PotionEffectType.WEAKNESS) && cow.hasPotionEffect(PotionEffectType.SLOWNESS)
                    && cow.hasPotionEffect(PotionEffectType.MINING_FATIGUE), "missing Weaken effects");
            q.slot(q.one, 6);
        });
        q.until("Mapping shows a private silhouette", 6, () -> q.world.getNearbyEntities(cow.getLocation(), 1, 2, 1)
                .stream().anyMatch(e -> e instanceof BlockDisplay marker && marker.isValid()
                        && marker.getBlock().getMaterial() == Material.RED_STAINED_GLASS && !marker.isPersistent()
                        && marker.isGlowing() && q.one.canSee(marker) && !q.two.canSee(marker) && !cow.isGlowing()));
        q.once("Control clears Mapping and guides in the new direction", () -> {
            q.slot(q.one, 5);
            q.require(q.displays() == 0, "Mapping survived the slot change");
            q.aim(q.one, q.at(12, 3, 10));
            q.sneak(q.one, true);
        });
        q.until("guided body moves toward the right", 8, () -> BloodInputs.held(cow)
                && (cow.getVelocity().getX() > .05 || cow.getLocation().getX() > 7.6));
        q.once("Exit releases and restores slot four", () -> {
            q.sneak(q.one, false);
            exit(cow);
        });
    }

    private void fight() {
        q.group("BloodControl-fight");
        q.once("Add a fighter beside a second body", () -> {
            q.edit(WATER + CONTROL + ".ActionCooldown", 1);
            cow = cow(7.5, 8.5);
            other = cow(8.9, 8.5);
            add(cow);
        });
        awaitAdd(true);
        q.once("Fight", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
        });
        q.until("only the unheld neighbor takes a strike", 6, () ->
                other.getHealth() == 8 && q.hits(CONTROL, other) == 1 && cow.getHealth() == 10 && !BloodInputs.held(other));
        q.once("Kill a mob and pay hunger", () -> {
            q.slot(q.one, 8);
            aim(cow);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            spent(before, 100, "mob Kill");
            q.require(cow.isDead() && !BloodInputs.held(cow) && q.one.getFoodLevel() == 16,
                    "mob death, ownership or food cost");
        });
        q.once("close after mob death", () -> exit(cow));
    }

    private void swing() {
        Bukkit.getPluginManager().callEvent(new PlayerAnimationEvent(q.two, PlayerAnimationType.ARM_SWING));
    }

    private void struggle() {
        q.group("BloodControl-resistance");
        q.once("select a susceptible player", () -> {
            q.bp(q.two).getSubElements().remove(Element.BLOOD);
            q.require(q.bp(q.two).canBeBloodbent(), "target still immune to bloodbending");
            q.face(q.two, q.at(7.5, 1, 8.5), q.one.getEyeLocation());
            q.edit(WATER + CONTROL + ".ActionCooldown", 1);
            // Even a broken resistance path must not kill a client. The lethal case above uses a cow.
            q.edit(WATER + CONTROL + ".PlayerDamage", 1);
        });
        q.once("capture player", () -> add(q.two));
        awaitAdd(true);
        q.once("start the struggle", () -> {
            q.slot(q.one, 8);
            aim(q.two);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            spent(before, 100, "struggle");
        });
        q.until("escape on the twelfth accepted swing", 23, () -> {
            if (q.elapsed % 2 != 0) return false;
            int count = 1 + q.elapsed / 2;
            swing();
            if (count == 1) swing(); // A second packet in this tick cannot advance resistance.
            q.require(BloodInputs.held(q.two) == (count < 12), "unexpected hold after swing " + count);
            q.require(q.two.getFoodLevel() == 20 - count / 3, "victim food after swing " + count);
            return count == 12;
        });
        q.once("four shared food costs and one second of caster upkeep", () -> {
            q.require(q.two.getHealth() == 20 && q.hits(CONTROL, q.two) == 0 && q.one.getFoodLevel() == 15
                    && q.two.getFoodLevel() == 16, "escape health/food " + q.two.getHealth() + "/"
                    + q.one.getFoodLevel() + "/" + q.two.getFoodLevel());
            q.slot(q.one, 1);
            aim(q.two);
            launchAdd(q.two);
        });
        awaitAdd(false);
        q.once("PassOut pays the caster and respects the food floor", () -> {
            q.slot(q.one, 7);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            spent(before, 50, "PassOut");
            q.require(q.one.getHealth() == 18 && q.one.getFoodLevel() == 11 && q.two.getFoodLevel() == 2,
                    "PassOut health/food " + q.one.getHealth() + "/" + q.one.getFoodLevel() + "/" + q.two.getFoodLevel());
        });
        q.once("release player on Exit", () -> exit(q.two));
    }

    private void rip() {
        q.group("BloodRip");
        q.once("denied and premature charges are free", () -> {
            cow = cow(7.5, 8.5);
            q.edit(WATER + "BloodRip.Charge", 16);
            q.edit(WATER + "BloodRip.CanKill", 0);
            q.bind("BloodRip");
            aim(cow);
            denied("BloodRip");
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active("BloodRip");
            q.sneak(q.one, false);
            spent(before, 0, "early BloodRip");
            q.require(!q.live("BloodRip") && !q.bp(q.one).isOnCooldown("BloodRip"), "early release committed");
        });
        q.once("focus on one body", () -> {
            aim(cow);
            q.sneak(q.one, true);
            q.active("BloodRip");
        });
        q.until("visible charge", 5, () -> {
            q.require(q.live("BloodRip"), "charge ended before display, sneaking=" + q.one.isSneaking());
            int visible = q.displays();
            q.require(q.elapsed < 4 || visible == 1, "expected one charge display, got " + visible);
            return visible == 1;
        });
        q.once("break focus", () -> q.aim(q.one, q.at(3, 2, 4)));
        q.until("lost focus clears the charge", 4, () -> !q.live("BloodRip") && q.displays() == 0);
        q.once("focus again", () -> {
            q.sneak(q.one, false);
            q.require(cow.getHealth() == 10 && !q.bp(q.one).isOnCooldown("BloodRip"), "lost focus struck the target");
            aim(cow);
            q.sneak(q.one, true);
            q.active("BloodRip");
        });
        q.waitTicks(6);
        q.once("committed nonlethal strike", () -> {
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            spent(before, 40, "BloodRip");
            q.require(q.live("BloodRip") && cow.getHealth() == 10 && q.hits("BloodRip", cow) == 0
                    && q.displays() == 0 && q.bp(q.one).isOnCooldown("BloodRip"),
                    "release did not launch a paid travelling shot");
        });
        q.until("nonlethal impact ends the shot", 9, () -> {
            if (q.live("BloodRip")) {
                q.require(cow.getHealth() == 10 && q.hits("BloodRip", cow) == 0, "hit before arrival");
                return false;
            }
            q.require(cow.getHealth() == 1 && q.hits("BloodRip", cow) == 1 && q.displays() == 0,
                    "nonlethal impact health " + cow.getHealth());
            return true;
        });
    }

    private void firstPunch() {
        cow = cow(7.5, 8.5);
        q.bind("HealingWaters");
        q.bp(q.one).getAbilities().put(2, "Bloodbending");
        aim(cow);
        q.punch(q.one);
        q.require(!q.live("Siphon") && cow.getHealth() == 10, "incomplete combo drained a body");
    }

    private void secondPunch() {
        q.slot(q.one, 2);
        q.punch(q.one);
    }

    private void launchSiphon() {
        double before = Stamina.remaining(q.one);
        secondPunch();
        spent(before, 15, "Siphon");
        q.require(q.live("Siphon") && q.bp(q.one).isOnCooldown("Siphon") && cow.getHealth() == 10
                && q.hits("Siphon", cow) == 0 && !q.one.hasPotionEffect(PotionEffectType.REGENERATION),
                "expected a paid outbound pulse before damage or healing");
    }

    private void siphon() {
        q.group("Siphon-denied");
        q.once("HealingWaters without combo permission", () -> {
            q.permission(q.one, "bending.ability.Siphon", false);
            firstPunch();
        });
        q.once("Bloodbending cannot complete denied combo", () -> {
            double before = Stamina.remaining(q.one);
            secondPunch();
            spent(before, 0, "denied Siphon");
            q.require(!q.live("Siphon") && !q.bp(q.one).isOnCooldown("Siphon") && cow.getHealth() == 10
                    && !q.one.hasPotionEffect(PotionEffectType.REGENERATION), "denied combo produced an effect");
        });
        q.group("Siphon-veto");
        q.once("HealingWaters before damage veto", this::firstPunch);
        var veto = new Listener() {
            boolean seen;
            Cow target;
            @EventHandler(priority = EventPriority.HIGHEST)
            public void damage(AbilityDamageEntityEvent event) {
                if (event.getEntity() == target && event.getAbility().getName().equals("Siphon")) {
                    seen = true;
                    event.setCancelled(true);
                }
            }
        };
        q.once("send the pulse toward the vetoed cow", () -> {
            veto.target = cow;
            Bukkit.getPluginManager().registerEvents(veto, q);
            // Even a failed launch or timeout must retire the listener.
            Bukkit.getScheduler().runTaskLater(q, () -> HandlerList.unregisterAll(veto), 10L);
            launchSiphon();
        });
        q.until("vetoed damage grants no regeneration", 8, () -> {
            q.require(cow.getHealth() == 10 && q.hits("Siphon", cow) == 0
                    && !q.one.hasPotionEffect(PotionEffectType.REGENERATION), "vetoed drain had an effect");
            q.require(veto.seen || q.live("Siphon"), "stream ended before the damage hook");
            return veto.seen;
        });
        q.until("vetoed stream stops", 3, () -> {
            q.require(cow.getHealth() == 10 && !q.one.hasPotionEffect(PotionEffectType.REGENERATION),
                    "unconfirmed drain granted regeneration");
            return !q.live("Siphon");
        });
        q.group("Siphon");
        q.once("HealingWaters punch", () -> {
            q.edit(WATER + "Siphon.Duration", 4);
            firstPunch();
        });
        q.once("Bloodbending punch launches Siphon", this::launchSiphon);
        q.until("outbound hit starts a return without healing yet", 8, () -> {
            q.require(q.live("Siphon") && !q.one.hasPotionEffect(PotionEffectType.REGENERATION),
                    "missing stream or premature regeneration");
            if (q.hits("Siphon", cow) == 0) {
                q.require(cow.getHealth() == 10, "damage before Siphon contact");
                return false;
            }
            q.require(cow.getHealth() == 7 && q.hits("Siphon", cow) == 1, "wrong drain on contact");
            return true;
        });
        q.until("return stream grants regeneration and ends without another drain", 8, () -> {
            q.require(cow.getHealth() == 7 && q.hits("Siphon", cow) == 1, "unexpected second drain");
            var regen = q.one.getPotionEffect(PotionEffectType.REGENERATION);
            if (q.live("Siphon")) {
                q.require(regen == null, "regeneration before return");
                return false;
            }
            q.require(regen != null && regen.getAmplifier() == 2
                    && regen.getDuration() == 70 && q.bp(q.one).isOnCooldown("Siphon"), "missing hit, recovery or regeneration");
            return true;
        });
    }

    private void land(boolean purity) {
        String name = purity ? "LandPurity" : "LandCorruption";
        String reverse = purity ? "LandCorruption" : "LandPurity";
        var from = purity ? SpiritElement.DARK : SpiritElement.LIGHT;
        var to = purity ? SpiritElement.LIGHT : SpiritElement.DARK;
        q.group(name);
        q.once("only operators with the ability permission can begin", () -> {
            q.edit(WATER + name + ".Charge", 3);
            q.edit(WATER + reverse + ".Charge", 3);
            q.bind(name);
            denied(name);
            double before = Stamina.remaining(q.one);
            q.require(q.one.isOp(), "expected isolated operator");
            try {
                q.one.setOp(false);
                q.require(!q.one.isOp() && q.one.hasPermission("bending.ability." + name), "non-op permission fixture");
                q.require(!q.bp(q.one).canBindPreview(CoreAbility.getAbility(name)), "non-operator could bind " + name);
                q.sneak(q.one, true);
                q.require(!q.live(name), "non-operator started " + name);
                q.sneak(q.one, false);
            } finally { q.one.setOp(true); }
            spent(before, 0, "non-operator");
        });
        q.once("prepare spirit, replaceable mob, tagged mob and distant mob", () -> {
            var recipient = q.bp(q.two);
            recipient.addElement(from);
            saved = purity ? Map.of(2, "Strike", 8, "Sap") : Map.of(2, "Lumen", 8, "LightBarrier");
            recipient.applySavedBinds(saved);
            q.face(q.two, q.at(7.5, 1, 8.5), q.one.getEyeLocation());
            Location site = q.at(10.5, 1, 5.5);
            original = purity ? q.spawn(site, Husk.class) : q.spawn(site, Chicken.class);
            original.setAI(false);
            original.setCanPickupItems(false);
            if (original.getEquipment() != null) original.getEquipment().clear();
            cow = cow(4.5, 5.5);
            q.require(cow.addScoreboardTag("wilds-preserve"), "unable to tag fallback mob");
            other = cow(7.5, 11.5);
        });
        q.once("early release leaves recipients unchanged", () -> {
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active(name);
            q.sneak(q.one, false);
            spent(before, 0, "early " + name);
            q.require(!q.live(name) && !q.bp(q.one).isOnCooldown(name) && !q.bp(q.two).spiritSwitch().active()
                    && original.isValid() && cow.getHealth() == 10, "early release affected recipients");
        });
        q.once("charge around the caster", () -> q.sneak(q.one, true));
        q.waitTicks(5);
        q.once("convert area once and equip the automatic preset", () -> {
            q.require(q.live(name) && q.displays() == 3, "expected three marked recipients, displays=" + q.displays());
            double before = Stamina.remaining(q.one);
            Location site = original.getLocation();
            q.sneak(q.one, false);
            var replacements = q.world.getNearbyEntities(site, .5, .5, .5).stream()
                    .filter(e -> e.isValid() && (purity ? e instanceof Chicken : e instanceof Husk)).toList();
            try {
                q.require(!original.isValid() && replacements.size() == 1, "wrong replacement count " + replacements.size());
            } finally { replacements.forEach(e -> e.remove()); }
            spent(before, purity ? 24 : 32, name);
            q.require(!q.live(name) && q.displays() == 0 && q.bp(q.one).isOnCooldown(name), "incomplete area cleanup");
            q.require(other.isValid() && other.getHealth() == 10 && !other.hasPotionEffect(PotionEffectType.SPEED),
                    "area leaked outside the five-block radius");
            q.require(cow.isValid() && (purity ? cow.hasPotionEffect(PotionEffectType.REGENERATION)
                    && cow.hasPotionEffect(PotionEffectType.SPEED) && cow.hasPotionEffect(PotionEffectType.HASTE)
                    : cow.getHealth() == 6 && cow.hasPotionEffect(PotionEffectType.SLOWNESS)), "tagged mob fallback");
            var target = q.bp(q.two);
            List<String> preset = Preset.externalPresets.get(purity ? "lightspiritpurify" : "darkspiritcorrupt");
            q.require(target.spiritSwitch().active() && target.hasElement(to) && !target.hasElement(from)
                    && target.hasElement(Element.WATER) && preset != null && preset.size() == 9
                    && target.savedBinds().size() == 9, "temporary polarity or preset " + target.savedBinds());
            for (int i = 0; i < 9; i++) {
                q.require(preset.get(i).equals(target.savedBinds().get(i + 1)), "automatic preset slot " + (i + 1));
            }
            cow.remove();
            other.remove();
        });
        q.once("charge the opposite conversion", () -> {
            q.bind(reverse);
            q.sneak(q.one, true);
            q.active(reverse);
        });
        q.waitTicks(5);
        q.once("opposite conversion restores the original sparse bindings", () -> {
            q.sneak(q.one, false);
            var target = q.bp(q.two);
            q.require(!target.spiritSwitch().active() && target.hasElement(from) && !target.hasElement(to)
                    && target.savedBinds().equals(saved) && !q.live(reverse) && q.displays() == 0,
                    "failed to recover original spirit and slots " + target.savedBinds());
        });
    }
}
