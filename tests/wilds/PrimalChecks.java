package checks;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.primal.CallingRift2;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;

final class PrimalChecks {
    private static final String PATH = "Spirits.Abilities.Spirits.Primal.";
    private final WildsCheck q;

    private PrimalChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new PrimalChecks(q);
        checks.exchange();
        checks.rift();
        checks.chargedRift();
        checks.tether("PrimalDarkTether", PotionEffectType.WITHER);
        checks.tether("PrimalLightTether", PotionEffectType.REGENERATION);
    }

    private void select(String name) {
        for (var element : List.of(SpiritElement.NEUTRAL, SpiritElement.LIGHT, SpiritElement.DARK, SpiritElement.PRIMAL)) {
            if (!q.bp(q.one).getElements().contains(element)) q.bp(q.one).addElement(element);
        }
        q.permission(q.one, "bending.ability." + name, true);
        q.edit(PATH + name + ".Cooldown", 30000);
        q.bind(name);
    }

    private void exchange() {
        String name = "Exchange";
        q.group(name);
        q.once("leave a partial diamond stack alone", () -> {
            select(name);
            var inv = q.one.getInventory();
            inv.setItemInMainHand(new ItemStack(Material.DIAMOND_ORE, 63));
            q.punch(q.one);
            q.require(new ItemStack(Material.DIAMOND_ORE, 63).equals(inv.getItemInMainHand())
                    && !q.live(name) && !q.bp(q.one).isOnCooldown(name)
                    && Stamina.remaining(q.one) == Stamina.maximum(), "paid or changed partial stack");
        });
        q.once("abort if another listener changes the offhand before payment", () -> {
            var inv = q.one.getInventory();
            inv.setItemInMainHand(new ItemStack(Material.DIAMOND_ORE, 64));
            var hook = new Listener() {
                @EventHandler public void start(AbilityStartEvent event) {
                    if (name.equals(event.getAbility().getName()) && event.getAbility().getPlayer() == q.one)
                        inv.setItemInOffHand(new ItemStack(Material.FEATHER));
                }
            };
            Bukkit.getPluginManager().registerEvents(hook, q);
            try { q.punch(q.one); }
            finally { HandlerList.unregisterAll(hook); }
            q.require(inv.getItemInOffHand().getType() == Material.FEATHER, "start hook never reached");
            q.require(new ItemStack(Material.DIAMOND_ORE, 64).equals(inv.getItemInMainHand())
                    && !q.live(name) && !q.bp(q.one).isOnCooldown(name)
                    && Stamina.remaining(q.one) == Stamina.maximum(), "stale snapshot committed or charged");
        });
        q.once("only the selected full stack becomes one star", () -> {
            var inv = q.one.getInventory();
            inv.setItem(1, new ItemStack(Material.DIAMOND_ORE, 64));
            q.punch(q.one);
            q.require(new ItemStack(Material.NETHER_STAR).equals(inv.getItemInMainHand())
                    && new ItemStack(Material.DIAMOND_ORE, 64).equals(inv.getItem(1))
                    && inv.getItemInOffHand().getType() == Material.FEATHER, "wrong slot, amount or offhand");
            q.require(q.bp(q.one).isOnCooldown(name) && !q.live(name), "exchange did not finalize");
        });
        q.once("cooldown prevents a second transaction", () -> {
            var inv = q.one.getInventory();
            inv.setItemInMainHand(new ItemStack(Material.IRON_ORE, 7));
            q.punch(q.one);
            q.require(new ItemStack(Material.IRON_ORE, 7).equals(inv.getItemInMainHand()), "ignored cooldown");
        });
        q.group("Exchange iron");
        q.once("iron to gold preserves count", () -> {
            select(name);
            var inv = q.one.getInventory();
            inv.setItemInMainHand(new ItemStack(Material.IRON_ORE, 7));
            q.punch(q.one);
            q.require(new ItemStack(Material.GOLD_ORE, 7).equals(inv.getItemInMainHand())
                    && q.bp(q.one).isOnCooldown(name) && !q.live(name), "iron conversion failed");
        });
    }

    private void rift() {
        String name = "CallingRift";
        String path = PATH + name + ".";
        CallingRift[] cast = new CallingRift[1];
        Wither[] summon = new Wither[1];
        q.group(name);
        q.once("cost cannot consume the last heart", () -> {
            select(name);
            q.edit(path + "SelfDamage", 4);
            q.edit(path + "Amount", 1);
            q.edit(path + "Duration", 200);
            q.edit(path + "AttackRadius", 7);
            q.edit(path + "AttackYRadius", 5);
            q.one.setHealth(4);
            q.punch(q.one);
            q.require(!q.live(name) && q.one.getHealth() == 4 && !q.bp(q.one).isOnCooldown(name)
                    && Stamina.remaining(q.one) == Stamina.maximum(), "unaffordable rift charged");
        });
        q.once("open one light rift", () -> {
            q.one.setHealth(20);
            q.punch(q.one);
            cast[0] = q.active(CallingRift.class);
            q.require(q.one.getHealth() == 16 && q.bp(q.one).isOnCooldown(name), "wrong rift cost");
        });
        q.until("light terror is leased to this cast", 6, () -> {
            var entity = cast[0].SpiritSummon;
            if (entity == null) return false;
            q.require(entity instanceof Wither && entity.isValid() && !entity.isPersistent()
                    && SpiritSummons.marked(entity) && CallingRift.forSummon(entity) == cast[0], "invalid light terror");
            summon[0] = (Wither) entity;
            return true;
        });
        q.until("natural expiry releases terror and owner", 24, () -> !q.live(name)
                && !summon[0].isValid() && cast[0].SpiritSummon == null && CallingRift.forSummon(summon[0]) == null);
    }

    private <T extends Mob> T summoned(Class<T> type) {
        var mobs = q.world.getEntitiesByClass(type).stream()
                .filter(mob -> mob.isValid() && SpiritSummons.marked(mob)).toList();
        q.require(mobs.size() <= 1, "duplicate " + type.getSimpleName() + " summons");
        return mobs.isEmpty() ? null : mobs.getFirst();
    }

    private Cow cow(double x, double z) {
        Cow cow = q.spawn(q.at(x, 1, z), Cow.class);
        cow.setAdult();
        cow.setAI(false);
        return cow;
    }

    private void chargedRift() {
        String name = "CallingRift2";
        String path = PATH + name + ".";
        Warden[] warden = new Warden[1];
        q.group(name);
        q.once("large rift requires three quarters health", () -> {
            select(name);
            q.edit(path + "HealthCost", 4.0);
            q.edit(path + "PortalChargeTicks", 5);
            q.edit(path + "DurationTicks", 8);
            q.edit(path + "Range", 10.0);
            q.one.setHealth(14);
            q.sneak(q.one, true);
            q.require(!q.live(name) && q.one.getHealth() == 14 && !q.bp(q.one).isOnCooldown(name)
                    && Stamina.remaining(q.one) == Stamina.maximum(), "underfunded large rift opened");
        });
        q.once("release failed input", () -> q.sneak(q.one, false));
        q.once("large rift charges sixty percent up front", () -> {
            q.one.setHealth(20);
            q.sneak(q.one, true);
            q.active(CallingRift2.class);
            q.require(q.one.getHealth() == 8 && q.bp(q.one).isOnCooldown(name)
                    && summoned(Warden.class) == null, "wrong large cost or premature warden");
        });
        q.once("portal appears before warden", () -> {
            q.sneak(q.one, false);
            q.require(q.live(name) && q.displays() > 0 && summoned(Warden.class) == null, "wrong charge sequence");
        });
        q.until("portal releases one temporary warden", 10, () -> {
            warden[0] = summoned(Warden.class);
            if (warden[0] == null) return false;
            q.require(!warden[0].isPersistent() && q.live(name) && q.one.getHealth() == 8, "invalid paid warden");
            return true;
        });
        q.until("warden and portal expire together", 26, () ->
                !q.live(name) && !warden[0].isValid() && q.displays() == 0);

        q.group("CallingRift2 focus");
        Cow[] target = new Cow[1];
        q.once("uncharged punch opens the smaller terror immediately", () -> {
            select(name);
            q.edit(path + "HealthCost", 4.0);
            q.edit(path + "PortalChargeTicks", 0);
            q.edit(path + "DurationTicks", 30);
            q.edit(path + "Range", 10.0);
            q.edit(path + "SmallDamage", 3.0);
            target[0] = cow(7.5, 10.5);
            q.aim(q.one, target[0].getBoundingBox().getCenter().toLocation(q.world));
            q.punch(q.one);
            q.active(CallingRift2.class);
            q.require(q.one.getHealth() == 16 && summoned(Wither.class) != null, "small rift did not open");
        });
        q.until("only focused target may take the configured strike", 8, () -> {
            var cast = q.active(CallingRift2.class);
            var terror = summoned(Wither.class);
            if (terror == null || !SpiritSummons.focused(cast, terror, target[0])) return false;
            cast.strike(q.two, 9);
            q.require(q.hits(name, q.two) == 0, "unfocused player hit");
            double before = target[0].getHealth();
            cast.strike(target[0], 9);
            q.require(q.hits(name, target[0]) == 1 && target[0].getHealth() == before - 3, "wrong attributed damage");
            cast.remove();
            q.require(!q.live(name) && !terror.isValid() && !SpiritSummons.focused(cast, terror, target[0]),
                    "removed rift retained focus or terror");
            return true;
        });
    }

    private void tether(String name, PotionEffectType effect) {
        String path = PATH + name + ".";
        Cow[] pair = new Cow[2];
        q.group(name);
        q.once("start preparing area links without applying effects", () -> {
            select(name);
            q.edit(path + "ChargeTime", 200);
            q.edit(path + "Range", 6.0);
            q.edit(path + "SelectionRange", 4.0);
            q.face(q.two, q.at(7.5, 1, 7.5), null);
            pair[0] = cow(10.5, 4.5);
            pair[1] = cow(2, 4.5); // Inside retention range but outside initial selection.
            q.sneak(q.one, true);
            q.active(name);
            q.require(TetherAbility.reserves(q.one, "AirBlast") && !TetherAbility.hasIncoming(q.two)
                    && !q.two.hasPotionEffect(effect) && !pair[0].hasPotionEffect(effect), "early area grant");
        });
        q.once("early release discards unpaid links", () -> {
            q.sneak(q.one, false);
            q.require(!q.live(name) && !TetherAbility.reserves(q.one, "AirBlast")
                    && !q.bp(q.one).isOnCooldown(name) && Stamina.remaining(q.one) == Stamina.maximum(),
                    "aborted charge retained a reservation or cost");
        });
        q.once("hold through charge and extension", () -> {
            q.sneak(q.one, true);
            q.active(name);
        });
        q.until("player and nearest cow receive effect only after connection", 32, () -> {
            var cast = q.active(name);
            if (TetherAbility.sourceOf(name, q.two) != cast || !q.two.hasPotionEffect(effect)
                    || !pair[0].hasPotionEffect(effect)) return false;
            q.require(!q.one.hasPotionEffect(effect) && !pair[1].hasPotionEffect(effect), "caster or distant cow affected");
            q.require(q.bp(q.one).isOnCooldown(name) && !TetherAbility.reserves(q.one, "AirBlast")
                    && TetherAbility.healthPartners(q.two).isEmpty() && q.displays() > 0, "wrong connected state");
            return true;
        });
        q.once("release retains established links", () -> {
            q.sneak(q.one, false);
            q.require(TetherAbility.sourceOf(name, q.two) == q.active(name), "release detached paid tether");
            q.face(q.two, q.at(7.5, 1, 14.5), null);
        });
        q.until("only out-of-range player detaches", 6, () -> !TetherAbility.hasIncoming(q.two)
                && q.live(name) && pair[0].hasPotionEffect(effect));
        q.waitTicks(11);
        q.once("tap again after retarget lock to dismiss remaining link", () -> {
            q.require(q.live(name) && !pair[1].hasPotionEffect(effect), "lost valid link or gained unselected cow");
            q.sneak(q.one, true);
            q.require(!q.live(name) && !TetherAbility.hasIncoming(q.two)
                    && !TetherAbility.reserves(q.one, "AirBlast"), "tether survived disconnect");
        });
        q.until("no remaining strands", 12, () -> q.displays() == 0);
    }
}
