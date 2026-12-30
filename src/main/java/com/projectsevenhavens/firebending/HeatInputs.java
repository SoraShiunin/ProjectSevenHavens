package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.firebending.combo.Evaporate;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.WildsInput;

public final class HeatInputs implements WildsInput {
    private final Map<Block, Harvest> pending = new LinkedHashMap<>();

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        int tool = switch (name) {
            case "ChiReading" -> 1;
            case "InnerWarmth" -> 2;
            case "SuperHeat" -> 3;
            case "HeatRelay" -> 4;
            case "FlameWelding" -> 5;
            default -> 0;
        };
        if (tool == 0) return false;
        switch (BloodRules.heat_tool_input(tool, action == Action.SNEAK_DOWN, action == Action.SNEAK_UP,
                action == Action.PUNCH, target != null)) {
            case -1 -> { return end(player, ChiReading.class); }
            case -2 -> { return end(player, InnerWarmth.class); }
            case -3 -> { return end(player, SuperHeat.class); }
            case 1 -> new ChiReading(player);
            case 2 -> new InnerWarmth(player);
            case 3 -> new SuperHeat(player);
            case 4 -> new HeatRelay(player);
            case 5 -> { if (!end(player, FlameWelding.class)) new FlameWelding(player); }
            case 6 -> {
                HeatRelay relay = CoreAbility.getAbility(player, HeatRelay.class);
                var gate1328 = BloodGate.HeatInputs_handle_gate1.observe(relay == null);
                if (gate1328.probe == 2) gate1328 = gate1328.observe(relay.selectDestination(block));
                if (gate1328.accept()) return false;
                if (block != null) BlockSource.reserveMiningClick(player, block);
            }
            default -> { return false; }
        }
        return true;
    }

    private static final class InventoryChecks {
        static final int[] ORDER = new int[6];
        static final int COUNT = BloodRules.heated_inventory(ORDER);
    }

    static boolean inventoryReady(Player player) {
        if (!Bukkit.isPrimaryThread()) return false;
        for (int i = 0; i < InventoryChecks.COUNT; i++) {
            boolean allowed = switch (InventoryChecks.ORDER[i]) {
                case 1 -> player.isOnline();
                case 2 -> !player.isDead();
                case 3 -> !player.isHandRaised();
                case 4 -> player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
                case 5 -> player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
                case 6 -> player.getItemOnCursor().getType().isAir();
                default -> false;
            };
            if (!allowed) return false;
        }
        return InventoryChecks.COUNT > 0;
    }

    private static boolean end(Player player, Class<? extends CoreAbility> type) {
        var cast = CoreAbility.getAbility(player, type);
        if (cast == null) return false;
        cast.remove();
        return true;
    }

    private static void endSelected(Player player) {
        endTools(player, false);
    }

    private static void endTools(Player player, boolean leaving) {
        int[] order = new int[6];
        int count = BloodRules.heated_end(leaving, order);
        for (int i = 0; i < count; i++) {
            Class<? extends CoreAbility> type = switch (order[i]) {
                case 1 -> ChiReading.class;
                case 2 -> InnerWarmth.class;
                case 3 -> SuperHeat.class;
                case 4 -> HeatRelay.class;
                case 5 -> FlameWelding.class;
                case 6 -> Evaporate.class;
                default -> throw new IllegalStateException("Unknown heat technique");
            };
            end(player, type);
        }
    }

    @Override public void leave(Player player) {
        endTools(player, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedHand(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) endSelected(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedMode(PlayerGameModeChangeEvent event) { end(event.getPlayer(), FlameWelding.class); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleported(PlayerTeleportEvent event) { end(event.getPlayer(), FlameWelding.class); }

    @EventHandler public void joined(PlayerJoinEvent event) {
        // Spigot persists attribute modifiers, even when a server was interrupted mid-swing.
        FlameWelding.clearSpeed(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(BlockDamageEvent event) {
        FlameWelding tool = CoreAbility.getAbility(event.getPlayer(), FlameWelding.class);
        if (tool != null) tool.begin(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void abort(BlockDamageAbortEvent event) {
        FlameWelding tool = CoreAbility.getAbility(event.getPlayer(), FlameWelding.class);
        if (tool != null) tool.abort(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void endSwing(BlockBreakEvent event) {
        FlameWelding tool = CoreAbility.getAbility(event.getPlayer(), FlameWelding.class);
        if (tool != null) tool.abort(event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void harvest(BlockBreakEvent event) {
        FlameWelding tool = CoreAbility.getAbility(event.getPlayer(), FlameWelding.class);
        Block cell = event.getBlock();
        var gate1329 = BloodGate.HeatInputs_harvest_gate1.observe(tool == null);
        if (gate1329.probe == 2) gate1329 = gate1329.observe(event.isDropItems());
        if (gate1329.probe == 3) gate1329 = gate1329.observe(tool.harvesting(cell));
        if (gate1329.accept()) return;
        var pick = new ItemStack(Material.IRON_PICKAXE);
        boolean correct = cell.getBlockData().requiresCorrectToolForDrops();
        var decision712 = BloodGate.HeatInputs_harvest_decision1.observe(correct);
        if (decision712.probe == 2) decision712 = decision712.observe(cell.isPreferredTool(pick));
        boolean preferred = decision712.accept();
        var decision713 = BloodGate.HeatInputs_harvest_decision2.observe(preferred);
        if (decision713.probe == 2) decision713 = decision713.observe(Boolean.TRUE.equals(cell.getWorld().getGameRuleValue(GameRule.BLOCK_DROPS)));
        boolean dropsEnabled = decision713.accept();
        int harvest = BloodRules.heat_harvest(correct, preferred, dropsEnabled, pending.size(),
                dropsEnabled && pending.containsKey(cell));
        var gate1330 = BloodGate.HeatInputs_harvest_gate2.observe(harvest < 0);
        if (gate1330.probe == 2) gate1330 = gate1330.observe(tool.payForBlock());
        if (gate1330.accept()) {
            event.setCancelled(true);
            tool.abort(cell);
            return;
        }
        if (harvest == 0) return;
        BlockState before = cell.getState();
        // Container and other tile drops remain entirely native. Never copy a tile's data into loot.
        if (before instanceof TileState) return;
        var drops = cell.getDrops(pick, event.getPlayer()).stream().map(ItemStack::clone).toList();
        if (drops.isEmpty()) return;
        event.setDropItems(false);
        pending.put(cell, new Harvest(event, before, drops));
    }

    private record Harvest(BlockBreakEvent event, BlockState before, List<ItemStack> drops) {
        void finish() {
            Block cell = event.getBlock();
            var point = cell.getLocation().add(.5, .5, .5);
            boolean cancelled = event.isCancelled();
            int[] checks = new int[4];
            int count = BloodRules.heated_drops(cancelled, !cancelled && event.isDropItems(), checks);
            if (count == 0) return;
            for (int i = 0; i < count; i++) {
                boolean allowed = switch (checks[i]) {
                    case 1 -> BlockSource.loaded(point);
                    case 2 -> cell.getType().isAir() || cell.isLiquid();
                    case 3 -> !TempBlock.ownsForEdit(cell);
                    case 4 -> Boolean.TRUE.equals(cell.getWorld().getGameRuleValue(GameRule.BLOCK_DROPS));
                    default -> false;
                };
                if (!allowed) return;
            }
            // Deliver the normal cancellable drop decision before adding any item entity to the world.
            var items = new ArrayList<Item>();
            for (ItemStack drop : drops) {
                Item item = cell.getWorld().createEntity(point, Item.class);
                item.setItemStack(drop);
                items.add(item);
            }
            List<Item> originals = List.copyOf(items);
            var dropEvent = new BlockDropItemEvent(cell, before, event.getPlayer(), items);
            Bukkit.getPluginManager().callEvent(dropEvent);
            var gate1331 = BloodGate.HeatInputs_finish_gate1.observe(dropEvent.isCancelled());
            if (gate1331.probe == 2) gate1331 = gate1331.observe(BlockSource.loaded(point));
            if (gate1331.accept()) return;
            for (Item item : originals) {
                var effectGate229 = BloodGate.HeatInputs_finish_effect1.observe(items.contains(item));
                if (effectGate229.probe == 2) effectGate229 = effectGate229.observe(item.isInWorld());
                if (effectGate229.probe == 3) effectGate229 = effectGate229.observe(item.isDead());
                if (effectGate229.accept()) cell.getWorld().addEntity(item);
            }
        }
    }

    @Override public void tick() {
        if (pending.isEmpty()) return;
        var completed = List.copyOf(pending.values());
        pending.clear();
        for (Harvest harvest : completed) harvest.finish();
    }

    @Override public void clear() {
        pending.clear();
        for (FlameWelding cast : List.copyOf(CoreAbility.getAbilities(FlameWelding.class))) cast.remove();
    }
}
