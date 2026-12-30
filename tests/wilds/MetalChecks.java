package checks;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.event.AbilityEndEvent;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;

/** Real survival inventory transactions, visible metal shots and temporary molten terrain. */
final class MetalChecks {
    static void plan(WildsCheck q) {
        ore(q);
        gloves(q);
        strips(q);
        boulder(q, true);
        boulder(q, false);
        shrapnel(q);
        weld(q);
        fissure(q);
        flux(q);
        disc(q);
        streams(q);
    }

    private static void debit(WildsCheck q, double expected) {
        double spent = Stamina.maximum() - Stamina.remaining(q.one);
        q.require(Math.abs(spent - expected) < .00001, "expected stamina debit " + expected + ", got " + spent);
    }

    private static int count(Player player, Material type) {
        int total = 0;
        for (var item : player.getInventory().getContents())
            if (item != null && item.getType() == type) total += item.getAmount();
        return total;
    }

    private static void noDrops(WildsCheck q) {
        q.require(q.world.getNearbyEntities(q.at(7.5, 3, 11), 8, 8, 12,
                e -> e instanceof Item && e.isValid()).isEmpty(), "recoverable item left in the arena");
    }

    private static ItemStack worn(Material type, int wear) {
        ItemStack item = new ItemStack(type);
        var meta = (Damageable) item.getItemMeta();
        meta.setDamage(wear);
        item.setItemMeta(meta);
        return item;
    }

    private static int wear(ItemStack item) {
        return ((Damageable) item.getItemMeta()).getDamage();
    }

    private static TempBlock layer(WildsCheck q, Block cell, String name, Material material) {
        TempBlock handle = TempBlock.get(cell);
        q.require(cell.getType() == material && handle != null && handle.isExposed()
                && handle.getAbility().filter(a -> name.equals(a.getName()) && a.getPlayer() == q.one).isPresent(),
                name + " expected owned " + material + " at " + cell.getLocation().toVector() + ", got " + cell.getType());
        return handle;
    }

    // Exercise the real recovery operation on the exact paid layer after the ability has ended.
    private static void restore(WildsCheck q, Block cell, String name, Material temporary, Material original) {
        TempBlock handle = layer(q, cell, name, temporary);
        long recovery = handle.getRevertTime() - System.currentTimeMillis();
        q.require(recovery > 110_000 && recovery <= 120_050 && TempBlock.hasRecoveryRecord(cell),
                name + " missing two-minute recovery, remaining ms=" + recovery);
        handle.revertBlock();
        q.require(cell.getType() == original && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell),
                name + " failed to restore " + original + ", found " + cell.getType());
    }

    private static void ore(WildsCheck q) {
        q.group("OrePull");
        q.once("excluded deposit and protected ore", () -> {
            q.bind("OrePull");
            Block cell = q.b(2, 2, 20);
            q.put(cell, Material.ANCIENT_DEBRIS);
            q.face(q.one, q.at(2.5, 1, 17.5), q.mid(cell));
            q.punch(q.one);
            q.require(cell.getType() == Material.ANCIENT_DEBRIS && q.one.getInventory().isEmpty(), "debris mined");
            q.put(cell, Material.IRON_ORE);
            q.protect(cell);
            q.punch(q.one);
            q.require(cell.getType() == Material.IRON_ORE && q.one.getInventory().isEmpty(), "protected ore mined");
            q.protect(null);
            debit(q, 0);
        });
        q.once("no room means no mining", () -> {
            var inventory = q.one.getInventory();
            for (int i = 0; i < inventory.getStorageContents().length; i++)
                inventory.setItem(i, new ItemStack(Material.STONE, 64));
            q.punch(q.one);
        });
        q.until("keep inventory full through the returning chip's delivery", 8, () -> {
            if (q.live("OrePull")) return false;
            q.require(q.b(2, 2, 20).getType() == Material.IRON_ORE && count(q.one, Material.RAW_IRON) == 0
                    && !q.bp(q.one).isOnCooldown("OrePull") && q.displays() == 0, "full inventory spent ore");
            debit(q, 0);
            noDrops(q);
            q.one.getInventory().clear();
            return true;
        });
        q.once("quick extraction starts a return flight before payment", () -> {
            q.punch(q.one);
            q.require(q.live("OrePull") && q.b(2, 2, 20).getType() == Material.IRON_ORE
                    && !q.bp(q.one).isOnCooldown("OrePull") && q.one.getInventory().isEmpty(), "premature extraction");
            debit(q, 0);
        });
        q.until("one payment and one reward even with a second miner", 8, () -> {
            if (q.live("OrePull")) return false;
            Block cell = q.b(2, 2, 20);
            q.require(cell.getType() == Material.STONE && !TempBlock.owns(cell) && q.bp(q.one).isOnCooldown("OrePull")
                    && count(q.one, Material.RAW_IRON) == 1 && q.displays() == 0, "quick extraction failed");
            debit(q, 9);
            q.bind(q.two, "OrePull", 1);
            q.face(q.two, q.at(5.5, 1, 20.5), q.mid(cell));
            q.punch(q.two);
            q.require(!q.live(q.two, "OrePull") && q.two.getInventory().isEmpty() && Stamina.remaining(q.two) == Stamina.maximum()
                    && cell.getType() == Material.STONE, "host paid out twice");
            noDrops(q);
            return true;
        });

        q.group("OrePull charge");
        q.once("start at deepslate", () -> {
            q.bind("OrePull");
            q.edit("Abilities.Earth.OrePull.Charge", 6);
            Block cell = q.b(12, 2, 20);
            q.put(cell, Material.DEEPSLATE_DIAMOND_ORE);
            q.face(q.one, q.at(12.5, 1, 17.5), q.mid(cell));
            q.sneak(q.one, true);
            q.require(q.live("OrePull"), "no charged extraction");
        });
        q.until("visible charge", 4, () -> q.displays() > 0);
        q.once("release early without a yield", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("OrePull") && q.displays() == 0 && !q.bp(q.one).isOnCooldown("OrePull")
                    && q.b(12, 2, 20).getType() == Material.DEEPSLATE_DIAMOND_ORE
                    && q.one.getInventory().isEmpty(), "cancelled extraction changed terrain or inventory");
            debit(q, 0);
        });
        q.once("retry rich extraction", () -> q.sneak(q.one, true));
        q.until("triple yield with original stone host", 10, () -> {
            if (q.live("OrePull")) return false;
            q.require(count(q.one, Material.DIAMOND) == 3 && q.b(12, 2, 20).getType() == Material.DEEPSLATE
                    && q.displays() == 0 && q.bp(q.one).isOnCooldown("OrePull"), "charged reward or host");
            debit(q, 9);
            noDrops(q);
            q.sneak(q.one, false);
            return true;
        });
    }

    private static void gloves(WildsCheck q) {
        q.group("MetalGloves");
        q.once("require a permitted paid throw", () -> {
            q.bind("MetalGloves");
            q.face(q.two, q.at(7.5, 1, 10.5), null);
            q.aim(q.one, q.at(7.5, 1.9, 10.5));
            q.punch(q.one);
            q.require(!q.live("MetalGloves") && q.displays() == 0, "free glove");
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_INGOT, 2));
            q.permission(q.one, "bending.ability.MetalGloves", false);
            q.punch(q.one);
            q.require(!q.live("MetalGloves") && count(q.one, Material.IRON_INGOT) == 2, "permission bypass");
            q.permission(q.one, "bending.ability.MetalGloves", true);
            debit(q, 0);
        });
        q.once("glove and cuff in flight", () -> {
            q.punch(q.one);
            q.require(q.active("MetalGloves").getLocations().size() == 1 && q.displays() == 2
                    && count(q.one, Material.IRON_INGOT) == 1, "wrong glove charge or visible parts");
            q.require(q.world.getEntitiesByClass(BlockDisplay.class).stream()
                    .allMatch(p -> q.one.getBoundingBox().contains(p.getLocation().toVector())),
                    "glove or cuff started away from caster");
            debit(q, 12);
        });
        q.once("throw delay blocks a second debit", () -> {
            q.punch(q.one);
            q.require(q.active("MetalGloves").getLocations().size() == 1 && count(q.one, Material.IRON_INGOT) == 1,
                    "repeated throw before recovery");
            debit(q, 12);
        });
        q.until("direct hit retires both pieces", 12, () -> q.two.getHealth() < 20
                && q.hits("MetalGloves", q.two) == 1 && q.displays() == 0);

        q.group("MetalGloves catch");
        q.once("launch before crouching", () -> {
            q.bind("MetalGloves");
            q.face(q.two, q.at(7.5, 1, 10.5), null);
            q.aim(q.one, q.at(7.5, 2.2, 10.5));
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_INGOT));
            q.punch(q.one);
            q.require(q.displays() == 2 && q.one.getInventory().isEmpty(), "missing paid glove");
        });
        q.once("hold before contact", () -> q.sneak(q.one, true));
        q.until("catch pulls without a damage event", 11, () -> {
            if (q.two.getVelocity().getZ() >= -.1) return false;
            q.require(q.hits("MetalGloves", q.two) == 0 && q.two.getHealth() == 20,
                    "catch also applied a strike");
            debit(q, 12);
            q.sneak(q.one, false);
            return true;
        });
        q.until("release removes caught glove", 3, () -> q.displays() == 0);

        q.group("MetalGloves counter");
        q.once("start opposing throw", () -> {
            q.bind("MetalGloves");
            q.bind(q.two, "MetalGloves", 1);
            q.face(q.two, q.at(7.5, 1, 10.5), q.at(7.5, 2, 4.5));
            q.aim(q.one, q.at(7.5, 2, 10.5));
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_INGOT));
            q.two.getInventory().setItem(9, new ItemStack(Material.IRON_INGOT));
            q.punch(q.one);
            q.require(q.displays() == 2, "missing incoming glove");
        });
        q.once("tap to shatter only the incoming glove", () -> {
            q.sneak(q.two, true);
            q.sneak(q.two, false);
            q.require(q.displays() == 0 && q.one.getInventory().isEmpty() && q.two.getInventory().isEmpty()
                    && q.two.getHealth() == 20 && Stamina.maximum() - Stamina.remaining(q.two) == 12,
                    "counter missed, refunded iron or charged incorrectly");
            debit(q, 12);
            noDrops(q);
        });
    }

    private static void strips(WildsCheck q) {
        q.group("MetalStrips");
        q.once("do not break the last armor piece", () -> {
            q.bind("MetalStrips");
            q.edit("Abilities.Earth.MetalStrips.MagnetRange", 5);
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            q.two.getInventory().setChestplate(worn(Material.LEATHER_CHESTPLATE, 7));
            q.aim(q.one, q.at(7.5, 2.1, 8.5));
            var fragile = worn(Material.IRON_BOOTS, Material.IRON_BOOTS.getMaxDurability() - 10);
            q.one.getInventory().setBoots(fragile);
            q.punch(q.one);
            q.require(!q.live("MetalStrips") && fragile.equals(q.one.getInventory().getBoots()), "broke fragile boots");
            debit(q, 0);
        });
        q.once("spend wear instead of absent ingots", () -> {
            q.one.getInventory().setBoots(worn(Material.IRON_BOOTS, 4));
            // The loopback client's position/rotation reply can arrive between punches.
            // Aim this paid shot at the chest independently of the fragile-boots probe.
            var chest = q.at(7.5, 2.1, 8.5);
            var eye = q.one.getEyeLocation();
            if (eye.getDirection().dot(chest.toVector().subtract(eye.toVector()).normalize()) < .99999)
                q.log("MetalStrips prior aim drift yaw=" + eye.getYaw() + " pitch=" + eye.getPitch());
            q.aim(q.one, chest);
            q.punch(q.one);
            q.require(wear(q.one.getInventory().getBoots()) == 14 && q.displays() == 1, "armor payment or strip");
            debit(q, 20);
        });
        q.until("wrap chest and apply fatigue", 16, () -> {
            if (TempArmor.covers(q.two, 2) && q.two.hasPotionEffect(PotionEffectType.MINING_FATIGUE)) return true;
            if (q.elapsed == 15) q.log("MetalStrips live=" + q.live("MetalStrips") + " displays=" + q.displays()
                    + " target=" + q.two.getLocation().toVector() + " covered slots="
                    + java.util.stream.IntStream.range(0, 4).filter(i -> TempArmor.covers(q.two, i)).boxed().toList()
                    + " fatigue=" + q.two.hasPotionEffect(PotionEffectType.MINING_FATIGUE));
            return false;
        });
        q.once("magnetize toward a different point", () -> {
            q.require(TempArmor.isBorrowed(q.two.getInventory().getChestplate()) && q.displays() == 4,
                    "missing borrowed armor or bands");
            q.aim(q.one, q.at(10.5, 2.8, 8.5));
            q.sneak(q.one, true);
        });
        q.until("sideways pull on the marked target", 4, () -> q.two.getVelocity().getX() > .1);
        q.once("remove bands and restore the exact original", () -> {
            q.sneak(q.one, false);
            q.active("MetalStrips").remove();
            q.require(q.displays() == 0 && !TempArmor.covers(q.two, 2) && q.bp(q.one).isOnCooldown("MetalStrips")
                    && worn(Material.LEATHER_CHESTPLATE, 7).equals(q.two.getInventory().getChestplate())
                    && count(q.two, Material.LEATHER_CHESTPLATE) == 1 && count(q.two, Material.IRON_CHESTPLATE) == 0
                    && wear(q.one.getInventory().getBoots()) == 14, "armor leaked, duplicated or refunded");
            noDrops(q);
        });
    }

    private static void boulder(WildsCheck q, boolean protectedPiece) {
        // The end event runs synchronously, before EarthSmash clears its current pieces.
        // Capture the removal site only if this lift ends before the strip can be fired.
        class LiftTrace implements Listener {
            EarthSmash expected;
            String ended;

            @EventHandler(priority = EventPriority.MONITOR)
            public void onEnd(AbilityEndEvent event) {
                if (event.getAbility() != expected) return;
                HandlerList.unregisterAll(this);
                var callers = StackWalker.getInstance().walk(frames -> frames
                        .filter(f -> f.getClassName().startsWith("com.projectsevenhavens."))
                        .filter(f -> !f.getMethodName().equals("remove") && !f.getMethodName().equals("transition"))
                        .limit(5).map(f -> f.getFileName() + ":" + f.getLineNumber()).toList());
                ended = "EarthSmash ended before lift state=" + expected.getState() + " age=" + expected.getRunningTicks()
                        + " frame=" + expected.getAnimationCounter() + " pieces=" + expected.getCurrentBlocks().size()
                        + " placed=" + expected.getAffectedBlocks().size() + " cooldown=" + q.bp(q.two).isOnCooldown("EarthSmash")
                        + " stamina=" + Stamina.remaining(q.two) + " at " + callers;
            }
        }
        var trace = new LiftTrace();
        q.group(protectedPiece ? "MetalStrips protected boulder" : "MetalStrips boulder");
        q.once("charge a real opposing EarthSmash", () -> {
            q.bind("MetalStrips");
            q.bind(q.two, "EarthSmash", 1);
            q.edit("Abilities.Earth.EarthSmash.ChargeTime", 150);
            q.face(q.two, q.at(7.5, 1, 16.5), null);
            q.top(q.two, q.b(7, 0, 10));
            q.sneak(q.two, true);
        });
        q.until("release when charged", 8, () -> {
            var smash = q.active(q.two, EarthSmash.class);
            if (smash.getRunningTicks() * 50L < smash.getChargeTime()) return false;
            trace.expected = smash;
            Bukkit.getPluginManager().registerEvents(trace, q);
            q.sneak(q.two, false);
            return true;
        });
        q.until("wait for exposed boulder", 15, () -> {
            q.require(trace.ended == null, trace.ended);
            var smash = q.active(q.two, EarthSmash.class);
            q.require(smash == trace.expected, "EarthSmash replaced during lift");
            if (smash.getState() != EarthSmash.State.LIFTED) return false;
            HandlerList.unregisterAll(trace);
            return true;
        });
        q.once("crouch to bind", () -> q.sneak(q.one, true));
        q.once("shoot nearest exposed piece with one iron nugget", () -> {
            var eye = q.one.getEyeLocation();
            Block near = q.active(q.two, EarthSmash.class).getAffectedBlocks().stream()
                    .filter(TempBlock::isExposed).map(TempBlock::getBlock)
                    .min(Comparator.comparingDouble(b -> q.mid(b).distanceSquared(eye))).orElseThrow();
            q.aim(q.one, q.mid(near));
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_NUGGET));
            q.punch(q.one);
            q.require(q.one.getInventory().isEmpty() && q.displays() == 1, "stone strip was not launched");
            debit(q, 20);
        });
        q.until("strip encircles the intact boulder", 14, () -> {
            if (q.displays() != 4 || !q.live(q.two, "EarthSmash")) return false;
            q.require(q.world.getEntitiesByClass(BlockDisplay.class).stream().filter(BlockDisplay::isValid)
                    .filter(p -> p.getBlock().getMaterial() == Material.IRON_BLOCK
                            && !p.getScoreboardTags().contains("psh.debris")).count() == 4, "burst before release");
            return true;
        });
        if (protectedPiece) {
            q.once("protect one outer piece after the strip lands", () -> {
                var smash = q.active(q.two, EarthSmash.class);
                var layers = List.copyOf(smash.getAffectedBlocks());
                Block center = smash.getLocation().getBlock();
                q.protect(layers.stream().map(TempBlock::getBlock).filter(b -> !b.equals(center)).findFirst().orElseThrow());
                q.sneak(q.one, false);
                q.require(q.displays() == 0 && q.active(q.two, EarthSmash.class) == smash
                        && layers.stream().allMatch(TempBlock::isExposed), "protected break left debris or displaced a piece");
                debit(q, 20);
                noDrops(q);
            });
            q.once("denied release stays quiet", () -> q.require(q.displays() == 0 && q.live(q.two, "EarthSmash"),
                    "delayed break or debris on protected boulder"));
            return;
        }

        var launched = new HashMap<BlockDisplay, Location>();
        q.once("release shatters the captured boulder only", () -> {
            var smash = q.active(q.two, EarthSmash.class);
            var pieces = smash.getAffectedBlocks().stream().map(TempBlock::getBlock).toList();
            Location origin = smash.getLocation().clone();
            Material accent = smash.getCurrentBlocks().getFirst().getType();
            q.sneak(q.one, false);
            q.require(!pieces.isEmpty() && !q.live(q.two, "EarthSmash")
                    && pieces.stream().allMatch(b -> b.getType().isAir() && !TempBlock.owns(b))
                    && q.b(7, 0, 7).getType() == Material.STONE, "boulder did not detach cleanly");
            // Only detached debris may outlive this release. The strip's four-piece ring must be gone.
            var chips = FireChecks.debris(q);
            q.require(chips.size() == 14 && chips.stream().allMatch(FireChecks::tiny)
                    && chips.stream().allMatch(p -> p.getLocation().distanceSquared(origin) < .001)
                    && chips.stream().anyMatch(p -> p.getBlock().getMaterial() == accent),
                    "expected one small burst at the boulder, got " + chips.size());
            chips.forEach(chip -> launched.put(chip, chip.getLocation()));
            debit(q, 20);
            noDrops(q);
        });
        q.until("chips fly outward and expire without a second burst", 12, () -> {
            if (q.displays() == 0) {
                q.require(q.elapsed >= 7 && launched.keySet().stream().noneMatch(BlockDisplay::isValid),
                        "chips disappeared before flight or survived cleanup");
                noDrops(q);
                return true;
            }
            var chips = FireChecks.debris(q);
            q.require(chips.stream().allMatch(launched::containsKey) && (q.elapsed >= 7 || chips.size() == 14),
                    "extra or prematurely retired debris after the break");
            if (q.elapsed == 2) q.require(chips.size() == 14 && chips.stream().allMatch(p ->
                    p.getLocation().distanceSquared(launched.get(p)) > .01), "boulder chips never moved");
            return false;
        });
    }

    private static void shrapnel(WildsCheck q) {
        q.group("Shrapnel");
        q.once("start veto keeps the nugget", () -> {
            q.bind("Shrapnel");
            q.face(q.two, q.at(7.5, 1, 9.5), null);
            q.aim(q.one, q.at(7.5, 2, 9.5));
            q.one.getInventory().setItem(9, new ItemStack(Material.GOLD_NUGGET));
            q.veto("Shrapnel");
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live("Shrapnel") && count(q.one, Material.GOLD_NUGGET) == 1
                    && q.displays() == 0 && !q.bp(q.one).isOnCooldown("Shrapnel"), "veto spent ammunition");
            debit(q, 0);
        });
        q.once("single shot consumes a gold nugget", () -> {
            q.punch(q.one);
            q.require(q.active("Shrapnel").getLocations().size() == 1 && q.displays() == 1
                    && q.one.getInventory().isEmpty() && q.bp(q.one).isOnCooldown("Shrapnel"), "single shot");
            debit(q, 16);
        });
        q.until("shard hit and cleanup", 8, () -> q.two.getHealth() < 20 && q.hits("Shrapnel", q.two) == 1
                && !q.live("Shrapnel") && q.displays() == 0);

        q.group("Shrapnel spread");
        q.once("no partial volley", () -> {
            q.bind("Shrapnel");
            q.face(q.two, q.at(7.5, 1, 11.5), null);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 3; y++) q.put(q.b(x, y, 9), Material.GLASS);
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_NUGGET, 2));
            q.one.getInventory().setItem(10, new ItemStack(Material.GOLD_NUGGET, 2));
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(!q.live("Shrapnel") && count(q.one, Material.IRON_NUGGET) == 2
                    && count(q.one, Material.GOLD_NUGGET) == 2 && q.displays() == 0, "partial spread paid");
            debit(q, 0);
        });
        q.once("five heads paid across mixed stacks", () -> {
            q.one.getInventory().setItem(10, new ItemStack(Material.GOLD_NUGGET, 4));
            q.punch(q.one);
            q.require(q.active("Shrapnel").getLocations().size() == 5 && q.displays() == 5
                    && count(q.one, Material.IRON_NUGGET) == 0 && count(q.one, Material.GOLD_NUGGET) == 1,
                    "spread size or ammunition debit");
            q.require(q.world.getEntitiesByClass(BlockDisplay.class).stream().allMatch(part -> {
                var scale = part.getTransformation().getScale();
                return scale.x() == .11f && scale.y() == .11f && scale.z() == .32f
                        && q.one.getBoundingBox().contains(part.getLocation().toVector());
            }), "Shrapnel must extend lengthwise from the caster without widening the hit profile");
            debit(q, 16);
        });
        q.once("diverging paths", () -> q.require(q.active("Shrapnel").getLocations().stream().distinct().count() == 5,
                "overlapping shards"));
        q.until("glass stops every shard", 6, () -> !q.live("Shrapnel"));
        q.once("no through-wall hit or recoverable projectiles", () -> {
            q.require(q.displays() == 0 && q.two.getHealth() == 20 && q.b(7, 2, 9).getType() == Material.GLASS
                    && count(q.one, Material.GOLD_NUGGET) == 1 && count(q.one, Material.IRON_NUGGET) == 0, "spread leaked");
            noDrops(q);
        });
    }

    private static void weld(WildsCheck q) {
        q.group("QuickWeld");
        q.once("no repair without plain iron", () -> {
            q.bind("QuickWeld");
            q.edit("Abilities.Earth.QuickWeld.Interval", 3);
            q.one.getInventory().setItemInMainHand(worn(Material.IRON_HELMET, 35));
            q.sneak(q.one, true);
            q.require(!q.live("QuickWeld") && wear(q.one.getInventory().getItemInMainHand()) == 35, "free repair");
            q.sneak(q.one, false);
            debit(q, 0);
        });
        q.once("begin welding", () -> {
            q.one.getInventory().setItem(9, new ItemStack(Material.IRON_INGOT, 3));
            q.sneak(q.one, true);
            q.require(q.live("QuickWeld"), "failed to start");
        });
        q.until("first pulse costs one ingot and activation", 3, () -> {
            if (count(q.one, Material.IRON_INGOT) == 3) return false;
            q.require(count(q.one, Material.IRON_INGOT) == 2 && wear(q.one.getInventory().getItemInMainHand()) == 10,
                    "wrong first pulse");
            debit(q, 6);
            return true;
        });
        q.until("next pulse stores unused repair on the same helmet", 6, () -> {
            if (count(q.one, Material.IRON_INGOT) == 2) return false;
            q.sneak(q.one, false);
            q.require(count(q.one, Material.IRON_INGOT) == 1 && count(q.one, Material.IRON_HELMET) == 1
                    && wear(q.one.getInventory().getItemInMainHand()) == 0 && q.bp(q.one).isOnCooldown("QuickWeld")
                    && !q.live("QuickWeld"), "second pulse or release");
            debit(q, 9);
            return true;
        });
        q.once("fifteen points of credit cannot be reused", () -> {
            var helmet = q.one.getInventory().getItemInMainHand();
            var hit = new PlayerItemDamageEvent(q.one, helmet, 17);
            Bukkit.getPluginManager().callEvent(hit);
            var again = new PlayerItemDamageEvent(q.one, helmet, 5);
            Bukkit.getPluginManager().callEvent(again);
            q.require(!hit.isCancelled() && !again.isCancelled() && hit.getDamage() == 2 && again.getDamage() == 5,
                    "remaining wear " + hit.getDamage() + " then " + again.getDamage());
        });
    }

    private static void fissure(WildsCheck q) {
        q.group("Fissure");
        q.once("veto leaves the line intact", () -> {
            q.bind("Fissure");
            q.edit("Abilities.Earth.Fissure.MaxWidth", 1);
            q.put(q.b(7, 0, 6), Material.DIRT);
            q.protect(q.b(7, 0, 8));
            q.veto("Fissure");
            q.punch(q.one);
            q.require(!q.live("Fissure") && !TempBlock.owns(q.b(7, 0, 6))
                    && !q.bp(q.one).isOnCooldown("Fissure"), "vetoed opening");
            q.veto(null);
            debit(q, 0);
        });
        q.once("survey before payment", () -> {
            q.punch(q.one);
            q.require(q.live("Fissure") && q.b(7, 0, 6).getType() == Material.DIRT, "survey disturbed earth");
            debit(q, 0);
        });
        q.until("shallow crack reaches the protection boundary", 9, () -> q.b(7, 0, 7).getType() == Material.LAVA);
        q.once("deny bucket extraction and tap to widen", () -> {
            Block pool = q.b(7, 0, 6);
            layer(q, pool, "Fissure", Material.LAVA);
            var fill = new PlayerBucketFillEvent(q.two, pool, pool, BlockFace.UP, Material.BUCKET,
                    new ItemStack(Material.LAVA_BUCKET), EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(fill);
            q.require(fill.isCancelled() && pool.getType() == Material.LAVA, "temporary lava available for collection");
            q.require(q.b(6, 0, 6).getType() == Material.STONE && q.b(8, 0, 6).getType() == Material.STONE
                    && q.bp(q.one).isOnCooldown("Fissure"), "premature widening or no cooldown");
            debit(q, 32);
            q.sneak(q.one, true);
            q.sneak(q.one, false);
        });
        q.until("expand both banks", 5, () -> q.b(6, 0, 7).getType() == Material.LAVA
                && q.b(8, 0, 7).getType() == Material.LAVA);
        q.once("full-width tap cools only the owned cells", () -> {
            q.top(q.one, q.b(7, 0, 6));
            q.sneak(q.one, true);
            q.require(!q.live("Fissure") && q.b(7, -1, 6).getType() == Material.STONE
                    && !TempBlock.owns(q.b(7, 0, 8)) && !TempBlock.owns(q.b(7, 0, 9)), "crossed boundary or dug too deep");
            for (int x = 6; x <= 8; x++) for (int z = 6; z <= 7; z++)
                layer(q, q.b(x, 0, z), "Fissure", Material.STONE);
            debit(q, 32);
            restore(q, q.b(7, 0, 6), "Fissure", Material.STONE, Material.DIRT);
        });
    }

    private static void flux(WildsCheck q) {
        q.group("LavaFlux");
        q.once("reject a protected first cell", () -> {
            q.bind("LavaFlux");
            q.edit("Abilities.Earth.LavaFlux.Range", 3);
            q.edit("Abilities.Earth.LavaFlux.Duration", 4);
            q.edit("Abilities.Earth.LavaFlux.Cleanup", 3);
            q.put(q.b(7, 0, 6), Material.DIRT);
            q.protect(q.b(7, 0, 6));
            q.punch(q.one);
            q.require(!q.live("LavaFlux") && !q.bp(q.one).isOnCooldown("LavaFlux")
                    && q.b(7, 0, 6).getType() == Material.DIRT, "protected wave");
            debit(q, 0);
        });
        q.once("launch with one lane protected downstream", () -> {
            q.protect(q.b(8, 0, 7));
            q.punch(q.one);
            q.require(q.live("LavaFlux"), "wave did not start");
        });
        q.until("three real crests and pools", 6, () -> {
            if (q.b(7, 0, 6).getType() != Material.LAVA) return false;
            for (int x = 6; x <= 8; x++) for (int y = 0; y <= 1; y++)
                layer(q, q.b(x, y, 6), "LavaFlux", Material.LAVA);
            q.require(q.bp(q.one).isOnCooldown("LavaFlux"), "wave never committed");
            debit(q, 28);
            return true;
        });
        q.until("reach last center row", 6, () -> q.b(7, 0, 8).getType() == Material.LAVA);
        q.once("side protection and external replacement", () -> {
            q.require(q.b(8, 0, 7).getType() == Material.STONE && !TempBlock.owns(q.b(8, 0, 7))
                    && q.b(8, 1, 7).getType().isAir(), "crossed protected bank");
            layer(q, q.b(6, 0, 7), "LavaFlux", Material.LAVA);
            q.put(q.b(6, 0, 7), Material.GLASS);
        });
        q.until("cooling completes", 12, () -> !q.live("LavaFlux"));
        q.once("retire crests and preserve intervening edits", () -> {
            for (int x = 6; x <= 8; x++) for (int z = 6; z <= 8; z++)
                q.require(q.b(x, 1, z).getType().isAir() && q.b(x, 0, z).getType() != Material.LAVA, "residual wave");
            q.require(q.b(6, 0, 7).getType() == Material.GLASS && !TempBlock.owns(q.b(6, 0, 7)), "edit overwritten");
            restore(q, q.b(7, 0, 6), "LavaFlux", Material.STONE, Material.DIRT);
            debit(q, 28);
        });
    }

    private static void disc(WildsCheck q) {
        q.group("LavaDisc queued release");
        q.once("select intact earth", () -> {
            q.bind("LavaDisc");
            q.edit("Abilities.Earth.LavaDisc.Formation", 6);
            q.top(q.one, q.b(7, 0, 6));
            q.sneak(q.one, true);
            q.require(!q.active("LavaDisc").isCollidable() && q.displays() > 0, "missing disc preparation");
        });
        q.once("early release queues a throw without a premature debit", () -> {
            q.sneak(q.one, false);
            q.require(!q.active("LavaDisc").isCollidable() && q.displays() > 0 && !q.bp(q.one).isOnCooldown("LavaDisc")
                    && q.b(7, 0, 6).getType() == Material.STONE && !TempBlock.owns(q.b(7, 0, 6)), "unpaid source spent");
            debit(q, 0);
            q.aim(q.one, q.at(7.5, 2.8, 17.5));
        });
        q.until("queued throw launches on paid formation without another input", 10, () -> {
            if (!q.active("LavaDisc").isCollidable()) return false;
            layer(q, q.b(7, 0, 6), "LavaDisc", Material.AIR);
            debit(q, 24);
            q.require(!q.bp(q.one).isOnCooldown("LavaDisc"), "premature disc cooldown");
            return true;
        });
        q.until("queued disc travels beyond the source", 7, () -> q.active("LavaDisc").getLocation().getZ() > 8);
        q.once("retire queued disc and recover its source", () -> {
            q.active("LavaDisc").remove();
            q.require(q.displays() == 0 && q.bp(q.one).isOnCooldown("LavaDisc"), "queued disc cleanup");
            restore(q, q.b(7, 0, 6), "LavaDisc", Material.AIR, Material.STONE);
            noDrops(q);
        });

        q.group("LavaDisc");
        q.once("interrupted unpaid preview releases the model and leaves the source", () -> {
            q.bind("LavaDisc");
            q.edit("Abilities.Earth.LavaDisc.Formation", 6);
            q.top(q.one, q.b(7, 0, 6));
            q.sneak(q.one, true);
            q.active("LavaDisc").remove();
            q.sneak(q.one, false);
            q.require(!q.live("LavaDisc") && q.displays() == 0 && !q.bp(q.one).isOnCooldown("LavaDisc")
                    && q.b(7, 0, 6).getType() == Material.STONE && !TempBlock.owns(q.b(7, 0, 6)), "unpaid source spent");
            debit(q, 0);
        });
        q.once("form at hand", () -> {
            q.top(q.one, q.b(7, 0, 6));
            q.sneak(q.one, true);
            q.aim(q.one, q.at(7.5, 2.8, 17.5));
        });
        q.until("one borrowed source on formation", 10, () -> {
            if (!q.b(7, 0, 6).getType().isAir()) return false;
            layer(q, q.b(7, 0, 6), "LavaDisc", Material.AIR);
            q.require(!q.active("LavaDisc").isCollidable() && q.displays() > 0, "held disc missing");
            debit(q, 24);
            q.sneak(q.one, false);
            q.require(q.active("LavaDisc").isCollidable(), "release failed");
            return true;
        });
        q.until("outbound disc", 7, () -> q.active("LavaDisc").getLocation().getZ() > 8);
        q.once("recall while in flight", () -> q.sneak(q.one, true));
        q.until("catch the same paid disc", 9, () -> {
            var cast = q.active("LavaDisc");
            if (cast.isCollidable()) return false;
            q.require(cast.getLocation().getZ() < 7 && q.displays() > 0 && !q.bp(q.one).isOnCooldown("LavaDisc"),
                    "did not return to hand");
            double cost = Stamina.maximum() - Stamina.remaining(q.one);
            q.require(cost > 24 && cost < 28, "upkeep or duplicate activation " + cost);
            return true;
        });
        q.once("launch again at earth", () -> {
            q.put(q.b(7, 2, 10), Material.STONE);
            q.sneak(q.one, false);
            q.require(q.active("LavaDisc").isCollidable(), "could not rethrow");
        });
        q.until("horizontal contact leaves temporary magma", 9, () -> q.b(7, 2, 10).getType() == Material.MAGMA_BLOCK);
        q.once("cleanup and recover source and trail", () -> {
            q.active("LavaDisc").remove();
            q.require(q.displays() == 0 && q.bp(q.one).isOnCooldown("LavaDisc"), "paid disc removal");
            restore(q, q.b(7, 2, 10), "LavaDisc", Material.MAGMA_BLOCK, Material.STONE);
            restore(q, q.b(7, 0, 6), "LavaDisc", Material.AIR, Material.STONE);
            noDrops(q);
        });
    }

    private static void streams(WildsCheck q) {
        q.group("LavaThrow");
        q.once("protected launch column", () -> {
            q.bind("LavaThrow");
            Block pool = q.b(7, 0, 6);
            q.put(pool, Material.LAVA);
            q.top(q.one, pool);
            q.protect(q.b(7, 2, 6));
            q.punch(q.one);
            q.require(!q.live("LavaThrow") && pool.getType() == Material.LAVA && !TempBlock.owns(pool)
                    && q.b(7, 1, 6).getType().isAir() && !q.bp(q.one).isOnCooldown("LavaThrow"), "blocked source spent");
            debit(q, 0);
            q.protect(null);
        });
        q.once("borrow the pool and lift one stream", () -> {
            Block pool = q.b(7, 0, 6);
            if (!pool.equals(BlockSource.aimed(q.one, 20)))
                q.log("LavaThrow prior aim drift yaw=" + q.one.getEyeLocation().getYaw()
                        + " pitch=" + q.one.getEyeLocation().getPitch());
            q.top(q.one, pool);
            q.punch(q.one);
            var cast = q.active("LavaThrow");
            layer(q, pool, "LavaThrow", Material.AIR);
            layer(q, q.b(7, 1, 6), "LavaThrow", Material.LAVA);
            layer(q, q.b(7, 2, 6), "LavaThrow", Material.LAVA);
            q.require(cast.getLocations().size() == 1, "wrong stream count");
            debit(q, 16);
        });
        q.once("cannot redraw from the wake", () -> {
            q.punch(q.one);
            var heads = q.active("LavaThrow").getLocations();
            q.require(heads.size() == 1 && heads.getFirst().getZ() > 6.5, "stream stalled or spent its own wake");
            debit(q, 16);
        });
        q.once("punch again from a distinct pool cell", () -> {
            Block next = q.b(9, 0, 6);
            q.put(next, Material.LAVA);
            q.top(q.one, next);
            q.punch(q.one);
            layer(q, next, "LavaThrow", Material.AIR);
            q.require(q.active("LavaThrow").getLocations().size() == 2, "second source did not launch");
            debit(q, 16);
        });
        q.once("cancel both streams without creating free sources", () -> {
            q.active("LavaThrow").remove();
            q.require(!q.live("LavaThrow") && q.bp(q.one).isOnCooldown("LavaThrow"), "paid salvo cleanup");
            for (int x = 6; x <= 11; x++) for (int z = 6; z <= 10; z++) for (int y = 1; y <= 2; y++)
                q.require(q.b(x, y, z).getType().isAir() && !TempBlock.owns(q.b(x, y, z)), "residual molten wake");
            restore(q, q.b(7, 0, 6), "LavaThrow", Material.AIR, Material.LAVA);
            restore(q, q.b(9, 0, 6), "LavaThrow", Material.AIR, Material.LAVA);
            debit(q, 16);
        });
    }
}
