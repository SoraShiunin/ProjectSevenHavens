package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private final double[] limits = new double[5], pose = new double[6];
    private BlockData data;

    public FlameWelding(Player player) {
        super(player);
        haste = BloodRules.finalburning_weld(Wilds.ticks(this, "haste", BloodTuning.Wilds_FlameWelding_Haste),
                Wilds.number(this, "harvest-cost", BloodTuning.Wilds_FlameWelding_HarvestCost), limits);
        harvestCost = limits[0];
        CastChecks.open(this, () -> {
            if (!eligible()) {
                ChatUtil.sendActionBar("Use an empty hand in Survival with your inventory closed.", player);
                return;
            }
            start(false);
            var effectGate226 = BloodGate.FlameWelding_FlameWelding_effect1.observe(CastChecks.active(this));
            if (effectGate226.probe == 2) effectGate226 = effectGate226.observe(eligible());
            if (effectGate226.probe == 3) effectGate226 = effectGate226.observe(commit());
            if (effectGate226.accept()) remove();
            else BendingBoardManager.updateBoard(player, getName(), false, 0);
        });
    }

    private boolean eligible() {
        var policy = BloodGate.FlameWelding_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getGameMode() == GameMode.SURVIVAL;
                case 2 -> player.getInventory().getItemInMainHand().getType().isAir();
                case 3 -> HeatInputs.inventoryReady(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean permitted(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        var decision701 = BloodGate.FlameWelding_permitted_decision1.observe(CastChecks.maintain(this, true));
        if (decision701.probe == 2) decision701 = decision701.observe(eligible());
        if (decision701.probe == 3) decision701 = decision701.observe(CastChecks.permitted(this, center));
        if (decision701.probe == 4) decision701 = decision701.observe(player.getEyeLocation().distanceSquared(center) <= limits[2]);
        if (decision701.probe == 5) decision701 = decision701.observe(TempBlock.ownsForEdit(block));
        if (decision701.probe == 6) decision701 = decision701.observe(TempBlock.isTempBlock(block));
        if (decision701.probe == 7) decision701 = decision701.observe(TempBlock.hasRecoveryRecord(block));
        return decision701.accept();
    }

    void begin(Block block) {
        stopMining();
        var gate1296 = BloodGate.FlameWelding_begin_gate1.observe(permitted(block));
        if (gate1296.probe == 2) gate1296 = gate1296.observe(block.getState() instanceof org.bukkit.block.TileState);
        if (gate1296.probe == 3) gate1296 = gate1296.observe(block.equals(player.getTargetBlockExact((int) limits[1])));
        if (gate1296.accept()) return;
        mining = block;
        data = block.getBlockData();
        if (!Tag.MINEABLE_PICKAXE.isTagged(block.getType())) return;
        var attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) return;
        // Iron's speed is six. Correct tools use a 30-tick divisor rather than the bare hand's 100.
        boolean correct = data.requiresCorrectToolForDrops() && data.isPreferredTool(new ItemStack(Material.IRON_PICKAXE));
        double adjustment = limits[correct ? 4 : 3];
        attribute.addModifier(new AttributeModifier(SPEED, adjustment, AttributeModifier.Operation.MULTIPLY_SCALAR_1,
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
        var policy = BloodGate.FlameWelding_harvesting;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block.equals(mining);
                case 2 -> permitted(block);
                case 3 -> block.getBlockData().equals(data);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean payForBlock() {
        stopMining();
        var decision702 = BloodGate.FlameWelding_payForBlock_decision1.observe(Stamina.spendAmount(this, harvestCost));
        if (decision702.probe == 2) decision702 = decision702.observe(CastChecks.active(this));
        return decision702.accept();
    }

    @Override public void progress() {
        var decision703 = BloodGate.FlameWelding_progress_decision1.observe(CastChecks.maintain(this, true));
        if (decision703.probe == 2) decision703 = decision703.observe(eligible());
        boolean live = decision703.accept();
        boolean miningNow = mining != null;
        var decision704 = BloodGate.FlameWelding_progress_decision2.observe(live);
        if (decision704.probe == 2) decision704 = decision704.observe(miningNow);
        if (decision704.probe == 3) decision704 = decision704.observe(harvesting(mining));
        if (decision704.probe == 4) decision704 = decision704.observe(mining.equals(player.getTargetBlockExact((int) limits[1])));
        boolean same = decision704.accept();
        int action = BloodRules.blazejet_weld(live, miningNow, same, false, 0);
        if (action < 0) { remove(); return; }
        if (action == 1) stopMining();
        effects.maintain(player, PotionEffectType.HASTE, haste);
        if (isRemoved()) return;
        action = BloodRules.blazejet_weld(true, mining != null, same, true, getRunningTicks());
        if (action == 0) return;
        Vector forward = CastChecks.horizontal(player);
        BloodRules.blazejet_hands(forward.getX(), forward.getY(), forward.getZ(), pose);
        Vector side = new Vector(pose[3], 0, pose[4]);
        Location hands = GeneralMethods.getBendingEye(player).add(pose[0], pose[1], pose[2]).subtract(0, pose[5], 0);
        Particle particle = action == 2 ? flame() : Particle.SOUL_FIRE_FLAME;
        hands.getWorld().spawnParticle(particle, hands.clone().add(side), 2, .035, .06, .035, 0);
        hands.getWorld().spawnParticle(particle, hands.subtract(side), 2, .035, .06, .035, 0);
    }

    @Override public void remove() {
        var gate1297 = BloodGate.FlameWelding_remove_gate1.observe(isRemoved());
        if (gate1297.probe == 2) gate1297 = gate1297.observe(player == null);
        if (gate1297.accept()) return;
        stopMining();
        super.remove();
        effects.clear(player);
        if (isStarted()) BendingBoardManager.updateBoard(player, getName(), false, 0);
    }

    @Override public String getMovePreviewWithoutCooldownTimer(Player viewer, boolean forceCooldown) {
        String label = super.getMovePreviewWithoutCooldownTimer(viewer, forceCooldown);
        var active = getAbility(viewer, FlameWelding.class);
        var liveBranch457 = BloodGate.FlameWelding_getMovePreviewWithoutCooldownTimer_branch1.observe(active == null);
        if (liveBranch457.probe == 2) liveBranch457 = liveBranch457.observe(active.isRemoved());
        if (liveBranch457.accept()) return label;
        return label.replace(getName(), ChatColor.BOLD.toString() + ChatColor.UNDERLINE + getName());
    }

    @Override public String getName() { return "FlameWelding"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, BloodTuning.Wilds_FlameWelding_Cooldown); }
}
