package checks;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.Collapse;
import com.projectsevenhavens.earthbending.RaiseEarth;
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

    private static void paidOnce(Player player, double initial, String name) {
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities." + name + ".Activation");
        require(cost > 0 && Math.abs(initial - Stamina.remaining(player) - cost) < 1e-6, name + " payment");
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException(reason);
    }
}
