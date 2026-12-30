package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import java.util.List;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.WildsInput;
import com.projectsevenhavens.util.BloodRules;

/** Player controls and native-world heat safeguards for the four temporary lava techniques. */
public final class LavaInputs implements WildsInput {
    @Override public void leave(Player player) {
        for (Class<? extends LavaCast> type : List.of(Fissure.class, LavaFlux.class, LavaDisc.class, LavaThrow.class)) {
            LavaCast active = CoreAbility.getAbility(player, type);
            if (active != null) active.remove();
        }
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        long plan = BloodRules.hotstone_input(name.chars().toArray(), action == Action.PUNCH,
                action == Action.SNEAK_DOWN, action == Action.SNEAK_UP);
        LavaCast active = switch ((int) (plan & 15)) {
            case BloodRules.HOTSTONE_OP_FISSURE -> CoreAbility.getAbility(player, Fissure.class);
            case BloodRules.HOTSTONE_OP_DISC -> CoreAbility.getAbility(player, LavaDisc.class);
            case BloodRules.HOTSTONE_OP_THROW -> CoreAbility.getAbility(player, LavaThrow.class);
            default -> null;
        };
        switch ((int) ((plan >>> (active == null ? 4 : 8)) & 15)) {
            case BloodRules.HOTSTONE_OP_FISSURE -> new Fissure(player);
            case BloodRules.HOTSTONE_OP_FLUX -> new LavaFlux(player);
            case BloodRules.HOTSTONE_OP_DISC -> new LavaDisc(player);
            case BloodRules.HOTSTONE_OP_THROW -> new LavaThrow(player);
            case BloodRules.HOTSTONE_OP_TAP -> ((Fissure) active).tap();
            case BloodRules.HOTSTONE_OP_RECALL -> ((LavaDisc) active).recall();
            case BloodRules.HOTSTONE_OP_RELEASE -> ((LavaDisc) active).release();
            case BloodRules.HOTSTONE_OP_STRIKE -> ((LavaThrow) active).punch();
            default -> { return false; }
        }
        return true;
    }

    private static TempBlock owned(Block cell, Material material) {
        if (cell == null) return null;
        TempBlock layer = TempBlock.get(cell);
        return layer != null && layer.getAbility().orElse(null) instanceof LavaCast
                && layer.getBlockData().getMaterial() == material && TempBlock.owns(cell) ? layer : null;
    }

    /** Vanilla lava contact can omit the damager block. Restrict fallback to the actual body. */
    private static TempBlock touching(Entity entity, Material material) {
        var box = entity.getBoundingBox();
        var world = entity.getWorld();
        int[] bounds = new int[6];
        if (!com.projectsevenhavens.util.BloodRules.shell_heat(box.getMinX(), box.getMinY(), box.getMinZ(),
                box.getMaxX(), box.getMaxY(), box.getMaxZ(), world.getMinHeight(), world.getMaxHeight(),
                material == Material.MAGMA_BLOCK, bounds)) return null;
        for (int x = bounds[0]; x < bounds[3]; x++) {
            for (int z = bounds[2]; z < bounds[5]; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = bounds[1]; y < bounds[4]; y++) {
                    TempBlock layer = owned(world.getBlockAt(x, y, z), material);
                    if (layer != null) return layer;
                }
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void heat(EntityDamageEvent event) {
        var cause = event.getCause();
        long plan = BloodRules.hotstone_heat(cause == EntityDamageEvent.DamageCause.LAVA,
                cause == EntityDamageEvent.DamageCause.HOT_FLOOR);
        Material material = null;
        TempBlock layer = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.HOTSTONE_OP_LAVA -> material = Material.LAVA;
                case BloodRules.HOTSTONE_OP_MAGMA -> material = Material.MAGMA_BLOCK;
                case BloodRules.HOTSTONE_OP_OWNER -> {
                    Block block = event instanceof EntityDamageByBlockEvent contact ? contact.getDamager() : null;
                    layer = block == null ? touching(event.getEntity(), material) : owned(block, material);
                    var liveBranch334 = BloodGate.LavaInputs_heat_branch1.observe(layer == null);
                    if (liveBranch334.probe == 2) liveBranch334 = liveBranch334.observe(GeneralMethods.isFakeEvent(event));
                    if (liveBranch334.accept()) return;
                }
                case BloodRules.HOTSTONE_OP_CANCEL -> event.setCancelled(true);
                case BloodRules.HOTSTONE_OP_CONTACT -> {
                    if (layer.isExposed() && event.getEntity() instanceof LivingEntity victim
                            && layer.getAbility().orElse(null) instanceof LavaCast cast)
                        cast.contact(victim, cast.contactDamage(layer.getBlock()));
                }
                default -> throw new IllegalStateException("Unknown heat operation");
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void combust(EntityCombustByBlockEvent event) {
        if ((event.getCombuster() == null ? touching(event.getEntity(), Material.LAVA)
                : owned(event.getCombuster(), Material.LAVA)) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ignition(BlockIgniteEvent event) {
        var effectGate179 = BloodGate.LavaInputs_ignition_effect1.observe(event.getCause() == BlockIgniteEvent.IgniteCause.LAVA);
        if (effectGate179.probe == 2) effectGate179 = effectGate179.observe(owned(event.getIgnitingBlock(), Material.LAVA) != null);
        if (effectGate179.accept()) event.setCancelled(true);
    }

    /** A later natural flow meets lava through the same cooling rule as a bent water shot. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void quench(BlockFromToEvent event) {
        if (event.getBlock().getType() != Material.WATER) return;
        TempBlock layer = owned(event.getToBlock(), Material.LAVA);
        if (layer == null) return;
        event.setCancelled(true);
        if (layer.isExposed() && layer.getAbility().orElse(null) instanceof LavaCast cast
                && CastChecks.permitted(cast, event.getBlock().getLocation()))
            TerrainReactions.cool(cast, layer.getBlock(), TempBlock.terrainRecoveryTime());
    }

    /** TempBlock already vetoes bucket and dispenser draws. A dripstone must not mint a bucket either. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drip(CauldronLevelChangeEvent event) {
        boolean natural = event.getReason() == CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL;
        int[] offsets = new int[24];
        int count = BloodRules.hotstone_drip(natural, natural && event.getNewState().getType() == Material.LAVA_CAULDRON, offsets);
        for (int i = 0; i < count; i++) {
            Block cell = LavaCast.offset(event.getBlock(), 0, offsets[i], 0);
            if (cell == null) return;
            if (cell.getType() == Material.LAVA) {
                if (owned(cell, Material.LAVA) != null) event.setCancelled(true);
                return;
            }
        }
    }
}
