package checks;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Snowable;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.Collapse;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;

/** Synchronous column transactions within EarthCheck's private arena. No input or expiry clock simulation. */
final class ColumnChecks {
    private ColumnChecks() {}

    static void run(Player player, Block selected) {
        Block bottom = selected.getRelative(BlockFace.DOWN);
        Block next = selected.getRelative(BlockFace.UP);
        Block top = next.getRelative(BlockFace.UP);
        var cells = List.of(bottom, selected, next, top);
        require(EarthAbility.isEarthRevertOn(), "expected reversible terrain");
        for (Block cell : cells) require(cell.getType().isAir() && !TempBlock.isTempBlock(cell)
                && !TempBlock.owns(cell), "column fixture occupied");
        var original = cells.stream().map(Block::getBlockData).toList();
        var owners = new ArrayList<EarthAbility>();
        try {
            double initial = Stamina.remaining(player);
            bottom.setType(Material.DIRT, false);
            selected.setType(Material.STONE, false);
            var stale = new RaiseEarth(player, selected.getLocation(), 2);
            owners.add(stale);
            require(stale.isStarted() && stale.getDistance() == 2, "short raise capture");
            bottom.setType(Material.STONE, false);
            stale.progress();
            require(stale.isRemoved() && Stamina.remaining(player) == initial && next.getType().isAir()
                    && bottom.getType() == Material.STONE && cells.stream().noneMatch(TempBlock::isTempBlock),
                    "changed source consumed stamina or moved");

            bottom.setType(Material.DIRT, false);
            var raise = new RaiseEarth(player, selected.getLocation(), 2);
            owners.add(raise);
            require(raise.isStarted() && Stamina.remaining(player) == initial, "premature raise payment");
            raise.progress();
            require(!raise.isRemoved() && bottom.getType().isAir() && selected.getType() == Material.DIRT
                    && next.getType() == Material.STONE, "first upward shift");
            require(layer(bottom, raise).getRevertTime() == 0, "raise duration started before last shift");
            var overlap = new Collapse(player, selected.getLocation());
            owners.add(overlap);
            require(!overlap.isStarted() && layer(selected, raise).isExposed(), "borrowed a foreign mass");
            raise.setTime(-raise.getInterval());
            raise.progress();
            require(raise.isRemoved() && selected.getType().isAir() && next.getType() == Material.DIRT
                    && top.getType() == Material.STONE, "second upward shift");
            paidOnce(player, initial, "RaiseEarth");
            for (Block cell : cells) require(layer(cell, raise).getRevertTime() > 0, "missing post-raise deadline");
            for (Block cell : cells) layer(cell, raise).revertBlock();
            require(bottom.getType() == Material.DIRT && selected.getType() == Material.STONE
                    && next.getType().isAir() && top.getType().isAir(), "raise restoration");

            initial = Stamina.remaining(player);
            bottom.setType(Material.AIR, false);
            selected.setType(Material.AIR, false);
            next.setType(Material.DIRT, false);
            top.setType(Material.STONE, false);
            var collapse = new Collapse(player, next.getLocation());
            owners.add(collapse);
            require(collapse.isStarted() && collapse.getDistance() == 2 && Stamina.remaining(player) == initial,
                    "collapse capture or premature payment");
            collapse.progress();
            require(!collapse.isRemoved() && selected.getType() == Material.DIRT && next.getType() == Material.STONE
                    && top.getType().isAir() && layer(top, collapse).getRevertTime() == 0, "first downward shift");
            collapse.setTime(-10000);
            collapse.progress();
            require(collapse.isRemoved() && bottom.getType() == Material.DIRT && selected.getType() == Material.STONE
                    && next.getType().isAir(), "second downward shift");
            paidOnce(player, initial, "Collapse");
            for (Block cell : cells) require(layer(cell, collapse).getRevertTime() > 0, "missing post-collapse deadline");
            TempBlock displaced = layer(bottom, collapse);
            bottom.setType(Material.GOLD_BLOCK, false);
            displaced.revertBlock();
            for (Block cell : List.of(selected, next, top)) layer(cell, collapse).revertBlock();
            require(bottom.getType() == Material.GOLD_BLOCK && selected.getType().isAir()
                    && next.getType() == Material.DIRT && top.getType() == Material.STONE
                    && cells.stream().noneMatch(TempBlock::isTempBlock), "collapse overwrote an edit or leaked a layer");
        } finally {
            for (EarthAbility owner : owners) if (!owner.isRemoved()) owner.remove();
            for (int i = 0; i < cells.size(); i++) {
                Block cell = cells.get(i);
                var stack = TempBlock.getAll(cell);
                if (stack != null) for (TempBlock layer : List.copyOf(stack))
                    if (owners.contains(layer.getAbility().orElse(null))) layer.revertBlock();
                if (!TempBlock.isTempBlock(cell)) cell.setBlockData(original.get(i), false);
            }
        }
    }

    private static TempBlock layer(Block cell, EarthAbility owner) {
        TempBlock layer = TempBlock.get(cell);
        require(layer != null && layer.isExposed() && layer.getAbility().orElse(null) == owner
                && TempBlock.getAll(cell).size() == 1 && !EarthAbility.getMovedEarth().containsKey(cell),
                "wrong column ownership at " + cell.getY());
        return layer;
    }

    static void checkCoveredCollapse(Player player, Collapse cast, Block ground, BlockData original, double initial) {
        Block lower = ground.getRelative(0, -1, 0);
        boolean snowy = original instanceof Snowable turf && turf.isSnowy();
        require(cast.isRemoved() && lower.equals(cast.getLocation().getBlock()) && ground.getType().isAir()
                && (snowy ? lower.getType() == original.getMaterial() : original.equals(lower.getBlockData())),
                "covered collapse did not lower the selected grass block");
        if (snowy) {
            Block cover = ground.getRelative(BlockFace.UP);
            require(cover.getType().isAir() && layer(cover, cast).getRevertTime() > 0
                    && TempBlock.hasRecoveryRecord(cover), "collapse left floating snow or lost its restoration");
        }
        require(layer(ground, cast).getRevertTime() > 0 && layer(lower, cast).getRevertTime() > 0,
                "covered collapse lacks a restoration deadline");
        require(com.projectsevenhavens.BendingPlayer.getBendingPlayer(player).isOnCooldown("CollapsePillar"),
                "covered collapse missing cooldown");
        paidOnce(player, initial, "Collapse");
    }

    /** Exercise the two directions with a real player, before any movement or physics tick. */
    static void snow(JavaPlugin plugin, Player player, Block ground) {
        Block lower = ground.getRelative(BlockFace.DOWN);
        Block cover = ground.getRelative(BlockFace.UP);
        Block ceiling = cover.getRelative(BlockFace.UP, 3);
        var cells = List.of(lower, ground, cover, cover.getRelative(BlockFace.UP),
                cover.getRelative(BlockFace.UP, 2), ceiling);
        for (Block cell : cells) require(cell.getType().isAir() && !TempBlock.isTempBlock(cell)
                && !TempBlock.hasRecoveryRecord(cell) && !EarthAbility.getMovedEarth().containsKey(cell),
                "snow fixture occupied");
        var original = cells.stream().map(Block::getBlockData).toList();
        var turf = (Snowable) Material.GRASS_BLOCK.createBlockData();
        turf.setSnowy(true);
        var snow = (Snow) Material.SNOW.createBlockData();
        snow.setLayers(8);
        var start = player.getLocation();
        var velocity = player.getVelocity();
        var owners = new ArrayList<EarthAbility>();
        var loot = new Listener() {
            int drops;
            @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
            public void spawned(ItemSpawnEvent event) {
                var at = event.getLocation();
                if (at.getWorld() == ground.getWorld() && Math.abs(at.getX() - ground.getX() - .5) < 1.5
                        && Math.abs(at.getZ() - ground.getZ() - .5) < 1.5 && Math.abs(at.getY() - ground.getY()) < 5)
                    drops++;
            }
        };
        require(EarthAbility.isEarthRevertOn(), "snow fixture requires reversible terrain");
        Bukkit.getPluginManager().registerEvents(loot, plugin);
        try {
            ground.setBlockData(turf, false);
            cover.setBlockData(snow, false);
            double before = Stamina.remaining(player);
            var registered = RegionProtection.getActiveProtections().get(plugin);
            require(registered != null, "missing EarthCheck protection callback");
            int[] denies = {0};
            RegionProtection.registerRegionProtection(plugin, (caster, at, ability) -> {
                if (caster == player && cover.equals(at.getBlock())) {
                    denies[0]++;
                    return true;
                }
                return registered.isRegionProtected(caster, at, ability);
            });
            try {
                var denied = new Collapse(player, ground.getLocation());
                owners.add(denied);
                if (denied.isStarted() && !denied.isRemoved()) denied.progress();
                require(denies[0] > 0 && (!denied.isStarted() || denied.isRemoved()) && lower.getType().isAir()
                        && turf.equals(ground.getBlockData()) && snow.equals(cover.getBlockData())
                        && Stamina.remaining(player) == before && cells.stream().noneMatch(TempBlock::isTempBlock),
                        "collapse bypassed protected snow or spent stamina");
            } finally {
                RegionProtection.registerRegionProtection(plugin, registered);
            }

            // Snow between a hanging column and the floor is an obstruction, not its top cover.
            cover.setType(Material.AIR, false);
            ground.setType(Material.STONE, false);
            lower.setBlockData(snow, false);
            var blocked = new Collapse(player, ground.getLocation());
            owners.add(blocked);
            if (blocked.isStarted() && !blocked.isRemoved()) blocked.progress();
            require((!blocked.isStarted() || blocked.isRemoved()) && ground.getType() == Material.STONE
                    && snow.equals(lower.getBlockData()) && Stamina.remaining(player) == before
                    && cells.stream().noneMatch(TempBlock::isTempBlock), "collapse tunneled into thick snow");
            lower.setType(Material.AIR, false);

            // Six layers put the feet 5/8 of a block up. The ceiling clears a standing rider but blocks a lift.
            snow.setLayers(6);
            ground.setBlockData(turf, false);
            cover.setBlockData(snow, false);
            ceiling.setType(Material.GLASS, false);
            require(player.teleport(cover.getLocation().add(.5, 5.0 / 8, .5)), "place rider on snow");
            player.setVelocity(new Vector());
            var cramped = new RaiseEarth(player, ground.getLocation(), 1);
            owners.add(cramped);
            if (cramped.isStarted() && !cramped.isRemoved()) cramped.progress();
            require((!cramped.isStarted() || cramped.isRemoved()) && Stamina.remaining(player) == before
                    && player.getVelocity().lengthSquared() < 1e-8 && snow.equals(cover.getBlockData())
                    && turf.equals(ground.getBlockData()) && cells.stream().noneMatch(TempBlock::isTempBlock),
                    "raised rider through ceiling or paid before finding headroom");
            ceiling.setType(Material.AIR, false);
            var rise = new RaiseEarth(player, ground.getLocation(), 1);
            owners.add(rise);
            require(rise.isStarted() && Stamina.remaining(player) == before, "snowy rider capture or prepayment");
            rise.progress();
            require(!rise.isRemoved() && Math.abs(player.getVelocity().getY() - .75) < 1e-6
                    && turf.equals(ground.getBlockData()) && snow.equals(cover.getBlockData())
                    && cells.stream().noneMatch(TempBlock::isTempBlock), "failed to lift before replacing snow");
            paidOnce(player, before, "RaiseEarth");
            require(player.teleport(start), "clear rider from snowy column");
            player.setVelocity(velocity);
            rise.setTime(-rise.getInterval());
            rise.progress();
            require(rise.isRemoved() && ground.getType().isAir() && cover.getType() == Material.GRASS_BLOCK,
                    "column did not rise after rider cleared");
            paidOnce(player, before, "RaiseEarth");
            layer(ground, rise).revertBlock();
            layer(cover, rise).revertBlock();
            require(turf.equals(ground.getBlockData()) && snow.equals(cover.getBlockData())
                    && cells.stream().noneMatch(TempBlock::isTempBlock) && cells.stream().noneMatch(TempBlock::hasRecoveryRecord),
                    "rider column lost snowy state, thickness or recovery ownership");

            permanentSnow(player, ground, cells, owners);
            require(loot.drops == 0, "snow column spawned loot");
        } finally {
            HandlerList.unregisterAll(loot);
            if (player.getWorld() != start.getWorld() || player.getLocation().distanceSquared(start) > 1e-6)
                player.teleport(start);
            player.setVelocity(velocity);
            for (EarthAbility owner : owners) if (!owner.isRemoved()) owner.remove();
            for (int i = 0; i < cells.size(); i++) {
                Block cell = cells.get(i);
                TempBlock layer = TempBlock.get(cell);
                if (layer != null && owners.contains(layer.getAbility().orElse(null))) layer.revertBlock();
                if (!TempBlock.isTempBlock(cell)) cell.setBlockData(original.get(i), false);
            }
        }
    }

    private static void permanentSnow(Player player, Block ground, List<Block> cells, List<EarthAbility> owners) {
        Block lower = ground.getRelative(BlockFace.DOWN), cover = ground.getRelative(BlockFace.UP);
        BlockData turf = ground.getBlockData(), snow = cover.getBlockData();
        String key = "Properties.Earth.RevertEarthbending";
        var config = ConfigManager.getConfig();
        Object saved = config.contains(key, true) ? config.get(key) : null;
        try {
            config.set(key, false);
            require(!EarthAbility.isEarthRevertOn(), "permanent terrain setting not applied");
            double before = Stamina.remaining(player);
            var down = new Collapse(player, ground.getLocation());
            owners.add(down);
            require(down.isStarted(), "permanent snow collapse did not start");
            down.progress();
            paidOnce(player, before, "Collapse");
            require(down.isRemoved() && lower.getType() == Material.GRASS_BLOCK && ground.getType().isAir()
                    && cover.getType().isAir() && cells.stream().noneMatch(TempBlock::isTempBlock)
                    && cells.stream().noneMatch(TempBlock::hasRecoveryRecord), "permanent collapse left snow or a lease");

            EarthAbility.revertBlock(lower);
            lower.setType(Material.AIR, false);
            ground.setBlockData(turf, false);
            cover.setBlockData(snow, false);
            before = Stamina.remaining(player);
            var up = new RaiseEarth(player, ground.getLocation(), 1);
            owners.add(up);
            require(up.isStarted(), "permanent snow raise did not start");
            up.progress();
            paidOnce(player, before, "RaiseEarth");
            require(up.isRemoved() && ground.getType().isAir() && cover.getType() == Material.GRASS_BLOCK
                    && cover.getRelative(BlockFace.UP).getType().isAir() && cells.stream().noneMatch(TempBlock::isTempBlock)
                    && cells.stream().noneMatch(TempBlock::hasRecoveryRecord), "permanent raise moved snow or left a lease");
        } finally {
            try {
                // With reversion disabled this retires only the isolated fixture's legacy move entries.
                if (!EarthAbility.isEarthRevertOn()) for (Block cell : cells) EarthAbility.revertBlock(cell);
            } finally {
                config.set(key, saved);
            }
        }
    }

    static void paidOnce(Player player, double initial, String name) {
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities." + name + ".Activation");
        require(cost > 0 && Math.abs(initial - Stamina.remaining(player) - cost) < 1e-6, name + " payment");
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException(reason);
    }
}
