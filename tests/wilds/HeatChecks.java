package checks;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Item;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.TempBlock;

/** Fire utility, inventory transactions and thrust through the ordinary input handlers. */
final class HeatChecks {
    static void plan(WildsCheck q) {
        reading(q);
        warmth(q);
        evaporate(q);
        welding(q);
        relay(q, Material.FURNACE, Material.SMOKER);
        relay(q, Material.BLAST_FURNACE, Material.FURNACE);
        smelting(q);
        jets(q);
        turbo(q);
        combustion(q);
    }

    private static void cost(WildsCheck q, double expected) {
        double used = Stamina.maximum() - Stamina.remaining(q.one);
        q.require(Math.abs(used - expected) < .0001, "stamina debit " + used + " expected " + expected);
    }

    private static void free(WildsCheck q, String name) {
        q.require(!q.live(name) && !q.bp(q.one).isOnCooldown(name), name + " active or cooling");
        cost(q, 0);
    }

    private static void tap(WildsCheck q) {
        q.sneak(q.one, true);
        q.sneak(q.one, false);
    }

    private static void reading(WildsCheck q) {
        q.group("ChiReading");
        q.once("acquire and charge", () -> {
            q.bind("ChiReading");
            // The one-block-per-tick spark must reach the target before the charge ember can orbit.
            q.edit("Abilities.Fire.ChiReading.Charge", 10);
            q.face(q.two, q.at(7.5, 1, 9.5), null);
            q.two.setHealth(12);
            q.two.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 200, 1));
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            q.sneak(q.one, true);
            q.active("ChiReading");
        });
        q.once("spark travels before the charge ember appears", () -> {
            q.active("ChiReading");
            q.require(q.displays() == 0, "charge ember arrived ahead of the spark");
            cost(q, 0);
        });
        q.until("occlude the selected target during the charge", 7, () -> {
            q.active("ChiReading");
            cost(q, 0);
            if (q.displays() == 0) return false;
            q.require(q.displays() == 1, "duplicate charge ember");
            q.put(q.b(7, 1, 7), Material.STONE);
            q.put(q.b(7, 2, 7), Material.STONE);
            return true;
        });
        q.once("sight lost before payment", () -> {
            free(q, "ChiReading");
            q.require(q.displays() == 0, "orphan scan ember");
            q.sneak(q.one, false);
            q.put(q.b(7, 1, 7), Material.AIR);
            q.put(q.b(7, 2, 7), Material.AIR);
        });
        q.once("scan the same player unobstructed", () -> {
            q.log("READ_BEGIN");
            q.sneak(q.one, true);
            q.active("ChiReading");
        });
        q.until("read health and effects without modifying either", 13, () -> {
            q.active("ChiReading");
            if (Stamina.remaining(q.one) == Stamina.maximum()) return false;
            cost(q, 6);
            var vision = q.two.getPotionEffect(PotionEffectType.NIGHT_VISION);
            q.require(q.two.getHealth() == 12 && vision != null && vision.getAmplifier() == 1
                    && q.displays() == 0, "changed target or retained charge");
            return true;
        });
        q.once("release paid scan", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("ChiReading") && q.bp(q.one).isOnCooldown("ChiReading"), "scan release");
            q.log("READ_END");
        });
    }

    private static void warmth(WildsCheck q) {
        q.group("InnerWarmth");
        q.once("start matched freeze clocks", () -> {
            q.bind("InnerWarmth");
            q.edit("Abilities.Fire.InnerWarmth.Charge", 4);
            q.one.setHealth(15);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 200, 0));
            q.one.setFreezeTicks(120);
            q.two.setFreezeTicks(120);
            q.sneak(q.one, true);
            q.active("InnerWarmth");
        });
        q.once("preparation leaves frost alone", () -> {
            q.require(q.displays() == 1 && q.one.getFreezeTicks() == q.two.getFreezeTicks(), "early thaw");
            cost(q, 0);
        });
        q.until("one measured thaw beyond vanilla decay", 7, () -> {
            q.active("InnerWarmth");
            int thaw = q.two.getFreezeTicks() - q.one.getFreezeTicks();
            if (thaw == 0) return false;
            q.require(thaw == 12 && q.one.getHealth() == 15 && q.one.hasPotionEffect(PotionEffectType.NIGHT_VISION)
                    && !q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE), "thaw=" + thaw + " or unrelated effect");
            cost(q, 8.15);
            q.sneak(q.one, false);
            return true;
        });
        q.once("release stops warming", () -> {
            q.require(!q.live("InnerWarmth") && q.bp(q.one).isOnCooldown("InnerWarmth") && q.displays() == 0
                    && q.two.getFreezeTicks() - q.one.getFreezeTicks() == 12, "thaw outlived release");
            cost(q, 8.15);
        });
    }

    private static void evaporate(WildsCheck q) {
        q.group("Evaporate");
        q.once("FireBlast tap", () -> {
            q.bind("FireBlast");
            q.bp(q.one).getAbilities().put(2, "HeatControl");
            q.put(q.b(5, 0, 9), Material.WATER);
            q.put(q.b(7, 0, 9), Material.WATER);
            q.put(q.b(9, 0, 9), Material.WATER);
            q.protect(q.b(9, 0, 9));
            q.face(q.two, q.at(6.5, 1, 9.5), null);
            tap(q);
        });
        q.once("FireBlast hold", () -> q.sneak(q.one, true));
        q.once("HeatControl release over water", () -> {
            q.slot(q.one, 2);
            q.top(q.one, q.b(7, 0, 9));
            q.sneak(q.one, false);
            q.active("Evaporate");
        });
        q.once("the spark travels before the field opens", () -> {
            q.active("Evaporate");
            q.require(q.b(7, 0, 9).getType() == Material.WATER, "pool dried before arrival");
            cost(q, 15);
        });
        q.until("the steam front reaches the selected surface first", 6, () -> {
            q.active("Evaporate");
            Block wet = q.b(7, 0, 9);
            if (!wet.getType().isAir()) return false;
            q.require(TempBlock.isTempBlock(wet) && q.b(5, 0, 9).getType() == Material.WATER
                    && q.b(9, 0, 9).getType() == Material.WATER && q.two.getHealth() == 20,
                    "steam skipped the first ring");
            return true;
        });
        q.once("only permitted water becomes temporary air on the second ring", () -> {
            Block wet = q.b(7, 0, 9);
            q.require(TempBlock.isTempBlock(wet) && q.b(5, 0, 9).getType().isAir()
                    && TempBlock.isTempBlock(q.b(5, 0, 9)) && q.b(9, 0, 9).getType() == Material.WATER
                    && !TempBlock.isTempBlock(q.b(9, 0, 9)) && q.two.getHealth() == 20, "unsafe evaporation");
            cost(q, 15);
            q.active("Evaporate").remove();
        });
        q.once("cancel restores original pool", () -> {
            q.require(!q.live("Evaporate") && q.bp(q.one).isOnCooldown("Evaporate"), "field cooldown");
            for (int x : new int[]{5, 7, 9}) {
                Block wet = q.b(x, 0, 9);
                q.require(!TempBlock.isTempBlock(wet) && wet.getType() == Material.WATER, "water lease leaked at " + x);
            }
        });
    }

    private static void welding(WildsCheck q) {
        q.group("FlameWelding");
        q.once("empty hand requirement and start veto", () -> {
            q.bind("FlameWelding");
            Block ore = q.b(7, 1, 8);
            q.put(ore, Material.IRON_ORE);
            q.aim(q.one, q.mid(ore));
            q.one.getInventory().setItemInMainHand(new ItemStack(Material.APPLE));
            tap(q);
            free(q, "FlameWelding");
            q.one.getInventory().setItemInMainHand(null);
            q.veto("FlameWelding");
            tap(q);
            free(q, "FlameWelding");
            q.veto(null);
        });
        q.once("toggle with bare hands", () -> {
            tap(q);
            q.active("FlameWelding");
            cost(q, 60);
        });
        q.once("begin, abort and mine iron with no tool item", () -> {
            Block ore = q.b(7, 1, 8);
            var haste = q.one.getPotionEffect(PotionEffectType.HASTE);
            var speed = q.one.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            q.require(haste != null && haste.getAmplifier() == 1 && q.one.getInventory().isEmpty(), "Haste II or hand");
            double normal = speed.getValue();
            var hand = q.one.getInventory().getItemInMainHand();
            var events = Bukkit.getPluginManager();
            q.protect(ore);
            events.callEvent(new BlockDamageEvent(q.one, ore, hand, false));
            q.require(speed.getValue() == normal, "mining speed on protected ore");
            q.protect(null);
            events.callEvent(new BlockDamageEvent(q.one, ore, hand, false));
            q.require(speed.getValue() > normal, "mining speed unchanged");
            events.callEvent(new BlockDamageAbortEvent(q.one, ore, hand));
            q.require(speed.getValue() == normal, "aborted swing retained speed");
            cost(q, 60);
            events.callEvent(new BlockDamageEvent(q.one, ore, hand, false));
            q.require(q.one.breakBlock(ore) && ore.getType().isAir(), "iron ore remained");
            q.require(speed.getValue() == normal, "speed leaked after break");
            cost(q, 63);
        });
        q.until("one legitimate raw iron drop", 5, () -> {
            var items = q.world.getNearbyEntities(q.mid(q.b(7, 1, 8)), 1.5, 1.5, 1.5).stream()
                    .filter(Item.class::isInstance).map(Item.class::cast).toList();
            if (items.isEmpty()) return false;
            boolean single = items.size() == 1 && items.getFirst().getItemStack().equals(new ItemStack(Material.RAW_IRON));
            items.forEach(q::remember);
            q.require(single && q.one.getInventory().isEmpty(), "unexpected loot or tool, drops=" + items.size());
            tap(q);
            q.require(!q.live("FlameWelding") && !q.one.hasPotionEffect(PotionEffectType.HASTE)
                    && q.bp(q.one).isOnCooldown("FlameWelding"), "mining toggle cleanup");
            return true;
        });
    }

    private static Furnace stove(WildsCheck q, int x) {
        return (Furnace) q.b(x, 1, 8).getState();
    }

    private static void relay(WildsCheck q, Material source, Material destination) {
        q.group("HeatRelay " + source + " to " + destination);
        q.once("light source and matching control with coal", () -> {
            q.bind("HeatRelay");
            q.edit("Abilities.Fire.HeatRelay.Charge", 4);
            q.edit("Abilities.Fire.HeatRelay.Energy", 401);
            for (int x : new int[]{3, 5}) {
                q.put(q.b(x, 1, 8), source);
                var inventory = stove(q, x).getInventory();
                inventory.setFuel(new ItemStack(Material.COAL));
                inventory.setSmelting(new ItemStack(Material.RAW_IRON));
            }
            q.put(q.b(9, 1, 8), destination);
        });
        q.until("select only a burning source", 8, () -> {
            if (stove(q, 5).getBurnTime() <= 0) return false;
            q.aim(q.one, q.mid(q.b(9, 1, 8)));
            tap(q);
            free(q, "HeatRelay");
            q.aim(q.one, q.mid(q.b(5, 1, 8)));
            tap(q);
            q.active("HeatRelay");
            return true;
        });
        q.once("punch a different furnace", () -> {
            q.aim(q.one, q.mid(q.b(9, 1, 8)));
            q.punch(q.one);
        });
        q.once("channel before payment", () -> {
            q.require(q.displays() == 1 && stove(q, 9).getBurnTime() == 0
                    && stove(q, 5).getBurnTime() == stove(q, 3).getBurnTime(), "early fuel movement");
            cost(q, 0);
        });
        if (source == Material.FURNACE) {
            q.once("cut the channel between both stoves", () -> q.put(q.b(7, 1, 8), Material.STONE));
            q.once("neither stove pays for a blocked transfer", () -> {
                free(q, "HeatRelay");
                q.require(q.displays() == 0 && stove(q, 9).getBurnTime() == 0
                        && stove(q, 5).getBurnTime() == stove(q, 3).getBurnTime(), "lost or minted fuel on interruption");
                q.put(q.b(7, 1, 8), Material.AIR);
                q.aim(q.one, q.mid(q.b(5, 1, 8)));
                tap(q);
                q.active("HeatRelay");
            });
            q.once("retry with clear line", () -> {
                q.aim(q.one, q.mid(q.b(9, 1, 8)));
                q.punch(q.one);
            });
        }
        q.until("transfer even units with no new fuel", 7, () -> {
            if (q.live("HeatRelay")) return false;
            // Both lit furnaces burn naturally. Subtract the control to isolate only the relay debit.
            int lost = stove(q, 3).getBurnTime() - stove(q, 5).getBurnTime();
            int gained = stove(q, 9).getBurnTime();
            q.require(lost * (source == Material.FURNACE ? 1 : 2) == 400
                    && gained * (destination == Material.FURNACE ? 1 : 2) == 400,
                    "fuel ticks debited=" + lost + " credited=" + gained);
            q.require(stove(q, 9).getInventory().isEmpty() && new ItemStack(Material.RAW_IRON)
                    .equals(stove(q, 5).getInventory().getSmelting()), "relay changed inventory");
            q.require(q.displays() == 0 && q.bp(q.one).isOnCooldown("HeatRelay"), "channel cleanup");
            cost(q, 9);
            for (int x : new int[]{3, 5}) stove(q, x).getInventory().clear();
            return true;
        });
    }

    private static void smelting(WildsCheck q) {
        q.group("SuperHeat");
        q.once("reject custom ore and a denied ordinary recipe", () -> {
            q.bind("SuperHeat");
            var inventory = q.one.getInventory();
            var ore = new ItemStack(Material.RAW_IRON, 2);
            var custom = ore.clone();
            var meta = custom.getItemMeta();
            meta.setDisplayName("Reserved sample");
            custom.setItemMeta(meta);
            inventory.setItemInMainHand(custom);
            q.sneak(q.one, true);
            free(q, "SuperHeat");
            q.require(inventory.getItemInMainHand().equals(custom), "custom input consumed");
            q.sneak(q.one, false);
            inventory.setItemInMainHand(ore);
            q.permission(q.one, "bending.ability.SuperHeat", false);
            q.sneak(q.one, true);
            free(q, "SuperHeat");
            q.sneak(q.one, false);
            q.permission(q.one, "bending.ability.SuperHeat", true);
        });
        q.once("no output space", () -> {
            var inventory = q.one.getInventory();
            for (int slot = 1; slot < inventory.getStorageContents().length; slot++)
                inventory.setItem(slot, new ItemStack(Material.COBBLESTONE, 64));
            q.sneak(q.one, true);
            q.active("SuperHeat");
        });
        q.once("refused transaction leaves both inputs", () -> {
            var inventory = q.one.getInventory();
            free(q, "SuperHeat");
            q.require(inventory.getItemInMainHand().equals(new ItemStack(Material.RAW_IRON, 2))
                    && !inventory.contains(Material.IRON_INGOT), "lost ore or forced output");
            q.sneak(q.one, false);
            inventory.setItem(3, new ItemStack(Material.IRON_INGOT, 62));
            q.sneak(q.one, true);
            q.active("SuperHeat");
        });
        q.once("one ingot in the matching stack", () -> {
            var inventory = q.one.getInventory();
            q.require(inventory.getItemInMainHand().equals(new ItemStack(Material.RAW_IRON))
                    && inventory.getItem(3).equals(new ItemStack(Material.IRON_INGOT, 63)), "first furnace recipe");
            cost(q, 3);
        });
        q.until("second paid recipe after six ticks", 9, () -> {
            var inventory = q.one.getInventory();
            if (q.elapsed < 5) {
                q.require(inventory.getItemInMainHand().getAmount() == 1 && inventory.getItem(3).getAmount() == 63,
                        "early repeat tick " + q.elapsed);
                return false;
            }
            q.require(inventory.getItemInMainHand().getType().isAir()
                    && inventory.getItem(3).equals(new ItemStack(Material.IRON_INGOT, 64)), "second recipe");
            cost(q, 3.6);
            q.sneak(q.one, false);
            q.require(!q.live("SuperHeat") && q.bp(q.one).isOnCooldown("SuperHeat"), "smelt release");
            return true;
        });
    }

    private static void flightBaseline(WildsCheck q, String name) {
        // Avoid unrelated Air, Earth and Water landing passives when probing the fall listener.
        q.bp(q.one).getElements().removeIf(element -> element != Element.FIRE);
        q.bind(name);
        assertFlight(q, false);
    }

    private static void assertFlight(WildsCheck q, boolean protectedFall) {
        var fall = new EntityDamageEvent(q.one, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), 3);
        Bukkit.getPluginManager().callEvent(fall);
        q.require(fall.isCancelled() == protectedFall && !q.one.getAllowFlight() && !q.one.isFlying()
                && !q.one.isGliding(), "fall cancelled=" + fall.isCancelled() + " allowFlight=" + q.one.getAllowFlight());
    }

    private static void jets(WildsCheck q) {
        q.group("Jets");
        q.once("blocked path and vetoed thrust", () -> {
            flightBaseline(q, "Jets");
            q.put(q.b(7, 1, 5), Material.STONE);
            tap(q);
            free(q, "Jets");
            q.put(q.b(7, 1, 5), Material.AIR);
            q.vetoVelocity(true);
            tap(q);
            q.vetoVelocity(false);
            free(q, "Jets");
            q.require(Math.abs(q.one.getVelocity().getZ()) < .001, "vetoed jet moved");
        });
        q.once("hold for low thrust", () -> {
            q.sneak(q.one, true);
            q.active("Jets");
            cost(q, 5);
            q.require(Math.abs(q.one.getVelocity().getZ() - .35) < .001, "jet velocity " + q.one.getVelocity());
            assertFlight(q, true);
        });
        q.once("release ends thrust and fall protection", () -> {
            q.active("Jets");
            cost(q, 5.05);
            q.sneak(q.one, false);
            q.require(!q.live("Jets") && q.bp(q.one).isOnCooldown("Jets"), "jet release");
            assertFlight(q, false);
        });
    }

    private static void turbo(WildsCheck q) {
        q.group("TurboJet");
        q.once("HeatControl hold", () -> {
            flightBaseline(q, "HeatControl");
            q.bp(q.one).getAbilities().put(2, "Jets");
            q.sneak(q.one, true);
        });
        q.once("Jets release produces a single lifted impulse", () -> {
            q.slot(q.one, 2);
            double prior = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            q.active("TurboJet");
            Vector velocity = q.one.getVelocity();
            q.require(velocity.distanceSquared(new Vector(0, .45, 1.5)) < .0001
                    && Math.abs(prior - Stamina.remaining(q.one) - 24) < .0001
                    && q.bp(q.one).isOnCooldown("TurboJet") && !q.live("Jets"), "hop velocity=" + velocity);
            assertFlight(q, false);
        });
        q.once("no lasting flight", () -> {
            q.require(!q.live("TurboJet") && !q.live("Jets"), "carrier survived hop");
            assertFlight(q, false);
        });
    }

    private static void combustion(WildsCheck q) {
        q.group("JetsCombustion");
        q.once("hold beside a wall", () -> {
            flightBaseline(q, "JetsCombustion");
            q.edit("Abilities.Fire.JetsCombustion.MinimumInterval", 3);
            q.edit("Abilities.Fire.JetsCombustion.BoostWindow", 6);
            q.put(q.b(7, 2, 6), Material.STONE);
            q.sneak(q.one, true);
            q.active("JetsCombustion");
        });
        q.once("blocked release cannot pay or propel", () -> {
            q.sneak(q.one, false);
            cost(q, 0);
            q.require(q.displays() == 0, "blocked boost produced debris");
            q.require(Math.abs(q.one.getVelocity().getZ()) < .001, "boost through wall");
            assertFlight(q, false);
        });
        q.once("arm in clear space", () -> {
            free(q, "JetsCombustion");
            q.put(q.b(7, 2, 6), Material.AIR);
            q.face(q.two, q.at(7.5, 1, 1.5), null);
            q.sneak(q.one, true);
            q.active("JetsCombustion");
        });
        q.once("paid boost and rear blast", () -> {
            q.sneak(q.one, false);
            cost(q, 40);
            var pieces = FireChecks.debris(q);
            q.require(pieces.stream().allMatch(FireChecks::tiny)
                    && pieces.stream().anyMatch(p -> p.getBlock().getMaterial() == Material.OCHRE_FROGLIGHT),
                    "boost did not emit small flash fragments");
            q.require(Math.abs(q.one.getVelocity().getZ() - 2.5) < .001 && q.two.getHealth() < 20
                    && q.hits("JetsCombustion", q.two) == 1,
                    "dash=" + q.one.getVelocity() + " rear health=" + q.two.getHealth());
            assertFlight(q, true);
            q.one.setVelocity(new Vector());
            assertFlight(q, false);
        });
        q.once("reject premature second release", () -> {
            tap(q);
            cost(q, 40);
            q.require(Math.abs(q.one.getVelocity().getZ()) < .001, "unarmed repeat");
        });
        q.waitTicks(2);
        q.once("rearm after interval", () -> q.sneak(q.one, true));
        q.once("secondary debit only", () -> {
            q.sneak(q.one, false);
            cost(q, 50);
            q.require(q.one.getVelocity().getZ() > 2.4 && !q.bp(q.one).isOnCooldown("JetsCombustion"), "repeat boost");
        });
        q.until("window expires with no fall protection", 10, () -> {
            if (q.live("JetsCombustion")) return false;
            q.require(q.bp(q.one).isOnCooldown("JetsCombustion"), "missing boost cooldown");
            assertFlight(q, false);
            return true;
        });
        q.until("boost debris retires", 8, () -> q.displays() == 0);
    }
}
