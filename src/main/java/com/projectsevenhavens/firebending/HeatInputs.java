package com.projectsevenhavens.firebending;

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
        if (action == Action.PUNCH && name.equals("HeatRelay") && target == null) {
            HeatRelay relay = CoreAbility.getAbility(player, HeatRelay.class);
            if (relay == null || !relay.selectDestination(block)) return false;
            if (block != null) BlockSource.reserveMiningClick(player, block);
            return true;
        }
        if (action == Action.SNEAK_UP) {
            return switch (name) {
                case "ChiReading" -> end(player, ChiReading.class);
                case "InnerWarmth" -> end(player, InnerWarmth.class);
                case "SuperHeat" -> end(player, SuperHeat.class);
                default -> false;
            };
        }
        if (action != Action.SNEAK_DOWN) return false;
        switch (name) {
            case "ChiReading" -> new ChiReading(player);
            case "InnerWarmth" -> new InnerWarmth(player);
            case "SuperHeat" -> new SuperHeat(player);
            case "HeatRelay" -> new HeatRelay(player);
            case "FlameWelding" -> {
                if (!end(player, FlameWelding.class)) new FlameWelding(player);
            }
            default -> { return false; }
        }
        return true;
    }

    static boolean inventoryReady(Player player) {
        return Bukkit.isPrimaryThread() && player.isOnline() && !player.isDead() && !player.isHandRaised()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING
                && player.getItemOnCursor().getType().isAir();
    }

    private static boolean end(Player player, Class<? extends CoreAbility> type) {
        var cast = CoreAbility.getAbility(player, type);
        if (cast == null) return false;
        cast.remove();
        return true;
    }

    private static void endSelected(Player player) {
        end(player, FlameWelding.class);
        end(player, ChiReading.class);
        end(player, InnerWarmth.class);
        end(player, HeatRelay.class);
        end(player, SuperHeat.class);
    }

    @Override public void leave(Player player) {
        endSelected(player);
        end(player, Evaporate.class);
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
        if (tool == null || !event.isDropItems() || !tool.harvesting(cell)) return;
        var pick = new ItemStack(Material.IRON_PICKAXE);
        boolean iron = cell.getBlockData().requiresCorrectToolForDrops() && cell.isPreferredTool(pick)
                && Boolean.TRUE.equals(cell.getWorld().getGameRuleValue(GameRule.BLOCK_DROPS));
        if ((iron && (pending.size() >= 256 || pending.containsKey(cell))) || !tool.payForBlock()) {
            event.setCancelled(true);
            tool.abort(cell);
            return;
        }
        if (!iron) return;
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
            if (event.isCancelled() || event.isDropItems() || !BlockSource.loaded(point)
                    || !cell.getType().isAir() && !cell.isLiquid() || TempBlock.ownsForEdit(cell)
                    || !Boolean.TRUE.equals(cell.getWorld().getGameRuleValue(GameRule.BLOCK_DROPS))) return;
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
            if (dropEvent.isCancelled() || !BlockSource.loaded(point)) return;
            for (Item item : originals) {
                if (items.contains(item) && !item.isInWorld() && !item.isDead()) cell.getWorld().addEntity(item);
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
