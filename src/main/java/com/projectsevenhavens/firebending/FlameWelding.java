package com.projectsevenhavens.firebending;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Bare-hand mining. The reference pick is used for loot queries only, never equipped. */
public final class FlameWelding extends HeatTechnique {
    private static final NamespacedKey SPEED = new NamespacedKey("projectsevenhavens", "flame_welding_mining");
    private final StanceEffects effects = new StanceEffects(10);
    private final int haste;
    private final double harvestCost;
    private Block mining;
    private BlockData data;

    public FlameWelding(Player player) {
        super(player);
        haste = Math.clamp(Wilds.ticks(this, "haste", 2) - 1, 0, 4);
        harvestCost = Math.clamp(Wilds.number(this, "harvest-cost", 3), 0, 100);
        CastChecks.open(this, () -> {
            if (!eligible()) {
                ChatUtil.sendActionBar("Use an empty hand in Survival with your inventory closed.", player);
                return;
            }
            start(false);
            if (!CastChecks.active(this) || !eligible() || !commit()) remove();
            else BendingBoardManager.updateBoard(player, getName(), false, 0);
        });
    }

    private boolean eligible() {
        return player.getGameMode() == GameMode.SURVIVAL && player.getInventory().getItemInMainHand().getType().isAir()
                && HeatInputs.inventoryReady(player);
    }

    private boolean permitted(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        return CastChecks.maintain(this, true) && eligible() && CastChecks.permitted(this, center)
                && player.getEyeLocation().distanceSquared(center) <= 36 && !TempBlock.ownsForEdit(block)
                && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block);
    }

    void begin(Block block) {
        stopMining();
        if (!permitted(block) || block.getState() instanceof org.bukkit.block.TileState
                || !block.equals(player.getTargetBlockExact(6))) return;
        mining = block;
        data = block.getBlockData();
        if (!Tag.MINEABLE_PICKAXE.isTagged(block.getType())) return;
        var attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) return;
        // Iron's speed is six. Correct tools use a 30-tick divisor rather than the bare hand's 100.
        boolean correct = data.requiresCorrectToolForDrops() && data.isPreferredTool(new ItemStack(Material.IRON_PICKAXE));
        double factor = correct ? 6 * (100.0 / 30) : 6;
        attribute.addModifier(new AttributeModifier(SPEED, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                EquipmentSlotGroup.ANY));
    }

    static void clearSpeed(Player player) {
        var attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute != null) {
            for (AttributeModifier modifier : attribute.getModifiers()) {
                if (SPEED.equals(modifier.getKey())) attribute.removeModifier(modifier);
            }
        }
    }

    private void stopMining() {
        mining = null;
        data = null;
        clearSpeed(player);
    }

    void abort(Block block) {
        if (block.equals(mining)) stopMining();
    }

    boolean harvesting(Block block) {
        return block.equals(mining) && permitted(block) && block.getBlockData().equals(data);
    }

    boolean payForBlock() {
        stopMining();
        return Stamina.spendAmount(this, harvestCost) && CastChecks.active(this);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true) || !eligible()) {
            remove();
            return;
        }
        if (mining != null && (!harvesting(mining) || !mining.equals(player.getTargetBlockExact(6)))) stopMining();
        effects.maintain(player, PotionEffectType.HASTE, haste);
        if (isRemoved() || getRunningTicks() % 2 != 0) return;
        Vector forward = CastChecks.horizontal(player);
        Vector side = new Vector(-forward.getZ(), 0, forward.getX()).multiply(.28);
        Location hands = GeneralMethods.getBendingEye(player).add(forward.multiply(.5)).subtract(0, .6, 0);
        Particle particle = mining == null ? flame() : Particle.SOUL_FIRE_FLAME;
        hands.getWorld().spawnParticle(particle, hands.clone().add(side), 2, .035, .06, .035, 0);
        hands.getWorld().spawnParticle(particle, hands.subtract(side), 2, .035, .06, .035, 0);
    }

    @Override public void remove() {
        if (isRemoved() || player == null) return;
        stopMining();
        super.remove();
        effects.clear(player);
        if (isStarted()) BendingBoardManager.updateBoard(player, getName(), false, 0);
    }

    @Override public String getMovePreviewWithoutCooldownTimer(Player viewer, boolean forceCooldown) {
        String label = super.getMovePreviewWithoutCooldownTimer(viewer, forceCooldown);
        var active = getAbility(viewer, FlameWelding.class);
        if (active == null || active.isRemoved()) return label;
        return label.replace(getName(), ChatColor.BOLD.toString() + ChatColor.UNDERLINE + getName());
    }

    @Override public String getName() { return "FlameWelding"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
}
