package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.event.block.BlockBreakEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.interaction.ElementalPart.Effect;
import com.projectsevenhavens.interaction.ElementalPart.Matter;
import com.projectsevenhavens.interaction.ElementalPart.State;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** Physical contact at one verified block. No neighborhood search, chunk loads or cast-pair dispatch. */
public final class TerrainReactions {
    private TerrainReactions() {}
    private static final Set<TempBlock> TRANSIENT = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Block> EXTINGUISHING = new java.util.HashSet<>();

    public static boolean touch(CoreAbility cast, Location point) {
        return touch(cast, point, cast.elementAt(point));
    }

    public static boolean touch(CoreAbility cast, Location point, ElementalPart part) {
        var gate1600 = BloodGate.TerrainReactions_touch_gate1.observe(part == ElementalPart.NONE);
        if (gate1600.probe == 2) gate1600 = gate1600.observe(BlockSource.loaded(point));
        if (gate1600.accept()) return false;
        Block block = point.getBlock();
        Material type = block.getType();
        if (type.isAir()) return false;
        int reaction = BloodRules.contact_terrain(ElementalAbility.isFire(type),
                type == Material.LAVA, (part.has(Effect.HEAT) || part.has(Effect.THAW)) && frozen(type),
                type == Material.WATER, part.has(Effect.WET), part.has(Effect.GUST), part.has(Effect.ABSORB),
                part.has(Effect.HEAT), part.has(Effect.THAW), part.has(Effect.COLD));
        Reaction rule = ElementalPart.contactRule(reaction);
        if (rule == null) return false;
        return switch (rule) {
            case WATER_COOLS_LAVA -> cool(cast, block, TempBlock.terrainRecoveryTime());
            case HEAT_THAWS_ICE -> thaw(cast, block);
            case COLD_FREEZES_WATER -> freeze(cast, block, rule);
            default -> consumeFlame(cast, block, rule);
        };
    }

    private static boolean freeze(CoreAbility cast, Block block, Reaction rule) {
        var current = TempBlock.get(block);
        if (current != null && !current.isExposedThaw()) return freezeHeld(cast, block, () -> true);
        if (!rule.enabled() || (current == null && !pristine(block)) || !(block.getBlockData() instanceof Levelled level)) return false;
        int phase = BloodRules.react_phase(false, false, level.getLevel(), false, false);
        var decision818 = BloodGate.TerrainReactions_freeze_decision1.observe(phase == 1);
        if (decision818.probe == 2) decision818 = decision818.observe(temporary(cast, block, Material.ICE, ElementalPart.ICE, TempBlock.terrainRecoveryTime()));
        return decision818.accept();
    }

    public static boolean consumeFlame(CoreAbility cast, Block block, Reaction rule) {
        var gate1601 = BloodGate.TerrainReactions_consumeFlame_gate1.observe(rule.enabled());
        if (gate1601.probe == 2) gate1601 = gate1601.observe(BlockSource.loaded(block.getLocation()));
        if (gate1601.probe == 3) gate1601 = gate1601.observe(ElementalAbility.isFire(block));
        if (gate1601.probe == 4) gate1601 = gate1601.observe(EXTINGUISHING.add(block));
        if (gate1601.accept()) return false;
        try {
            var layer = TempBlock.get(block);
            var data = block.getBlockData();
            int[] actions = new int[12];
            int count = BloodRules.responses_flame(layer != null, rule == Reaction.WATER_EXTINGUISHES_FIRE, actions);
            if (count < 0) throw new IllegalStateException("Invalid flame plan");
            Location before = null;
            for (int i = 0; i < count; i++) {
                boolean passed = switch (actions[i]) {
                    case BloodRules.RESPONSES_OP_PERMIT -> CastChecks.permitted(cast, block.getLocation());
                    case BloodRules.RESPONSES_OP_SNAPSHOT -> TempBlock.get(block) == layer && data.equals(block.getBlockData());
                    case BloodRules.RESPONSES_OP_ENABLED -> rule.enabled();
                    case BloodRules.RESPONSES_OP_EXTINGUISH -> TempBlock.extinguishFire(block);
                    case BloodRules.RESPONSES_OP_PRISTINE -> pristine(block);
                    case BloodRules.RESPONSES_OP_BREAK -> {
                        before = cast.getPlayer().getLocation();
                        var event = new BlockBreakEvent(block, cast.getPlayer());
                        event.setDropItems(false);
                        event.setExpToDrop(0);
                        Bukkit.getPluginManager().callEvent(event);
                        yield !event.isCancelled() && cast.getPlayer().isOnline();
                    }
                    case BloodRules.RESPONSES_OP_STILL -> before.getWorld() == cast.getPlayer().getWorld()
                            && CastChecks.stationary(before, cast.getPlayer().getLocation(), false);
                    case BloodRules.RESPONSES_OP_DATA -> data.equals(block.getBlockData());
                    case BloodRules.RESPONSES_OP_AIR -> { block.setType(Material.AIR, false); yield true; }
                    case BloodRules.RESPONSES_OP_STEAM -> { steam(block); yield true; }
                    default -> throw new IllegalStateException("Unknown flame action");
                };
                if (!passed) return false;
            }
            return true;
        } finally {
            EXTINGUISHING.remove(block);
        }
    }

    private static boolean pristine(Block block) {
        var policy = BloodGate.TerrainReactions_pristine;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.isTempBlock(block);
                case 2 -> TempBlock.hasRecoveryRecord(block);
                case 3 -> TempBlock.owns(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean cool(CoreAbility cast, Block block, long millis) {
        if (!Reaction.WATER_COOLS_LAVA.enabled() || !BlockSource.loaded(block.getLocation())
                || block.getType() != Material.LAVA || !(block.getBlockData() instanceof Levelled level)) return false;
        TempBlock layer = TempBlock.get(block);
        int phase = BloodRules.responses_cooling(layer != null, layer != null && layer.surface().matter() == Matter.LAVA,
                layer == null && pristine(block), level.getLevel());
        if (phase == 0) return false;
        Material stone = phase == 4 ? Material.OBSIDIAN : Material.COBBLESTONE;
        if (!temporary(cast, block, stone, ElementalPart.earth(stone, State.SETTLED), millis)) return false;
        steam(block);
        return true;
    }

    private static void steam(Block block) {
        block.getWorld().spawnParticle(Particle.CLOUD, block.getLocation().add(.5,.8,.5), 6, .2,.2,.2,.035);
        block.getWorld().playSound(block.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, .25f, 1.4f);
    }

    /** Settled terrain is shared. Only explicitly published held material can change under its caster. */
    public static boolean canChange(org.bukkit.entity.Player actor, TempBlock layer) {
        var part = layer.surface();
        int access = BloodRules.responses_surface(part == ElementalPart.NONE, part.state() == State.HELD);
        if (access != 2) return access == 1;
        var owner = layer.getAbility().orElse(null);
        var gate1602 = BloodGate.TerrainReactions_canChange_gate1.observe(owner == null);
        if (gate1602.probe == 2) gate1602 = gate1602.observe(CastChecks.active(owner));
        if (gate1602.probe == 3) gate1602 = gate1602.observe(CastChecks.permitted(owner, layer.getBlock().getLocation()));
        if (gate1602.accept()) return false;
        var other = owner.getPlayer();
        for (long plan = BloodRules.surfaces_validate(actor == other, true); plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.SURFACES_OP_PVP -> actor.getWorld() == other.getWorld() && actor.getWorld().getPVP();
                case BloodRules.SURFACES_OP_OUTGOING -> !com.projectsevenhavens.board.BendingBoardManager.isTeammate(actor, other);
                case BloodRules.SURFACES_OP_INCOMING -> !com.projectsevenhavens.board.BendingBoardManager.isTeammate(other, actor);
                default -> throw new IllegalStateException("Unknown terrain guard");
            };
            if (!allowed) return false;
        }
        return true;
    }

    public static boolean freezeHeld(CoreAbility cast, Block block, java.util.function.BooleanSupplier payment) {
        var gate1603 = BloodGate.TerrainReactions_freezeHeld_gate1.observe(Reaction.COLD_FREEZES_WATER.enabled());
        if (gate1603.probe == 2) gate1603 = gate1603.observe(CastChecks.active(cast));
        if (gate1603.probe == 3) gate1603 = gate1603.observe(CastChecks.permitted(cast, block.getLocation()));
        if (gate1603.accept()) return false;
        var layer = TempBlock.get(block);
        var ice = Material.ICE.createBlockData();
        int[] actions = new int[9];
        int count = BloodRules.responses_freeze(layer != null && layer.surface() == ElementalPart.HELD_WATER, actions);
        for (int i = 0; i < count; i++) {
            boolean passed = switch (actions[i]) {
                case BloodRules.RESPONSES_OP_OWNER -> canChange(cast.getPlayer(), layer);
                case BloodRules.RESPONSES_OP_FREE -> !TempBlock.occupied(block, ice);
                case BloodRules.RESPONSES_OP_PAY -> payment.getAsBoolean();
                case BloodRules.RESPONSES_OP_ACTIVE -> CastChecks.active(cast);
                case BloodRules.RESPONSES_OP_ENABLED -> Reaction.COLD_FREEZES_WATER.enabled();
                case BloodRules.RESPONSES_OP_PERMIT -> CastChecks.permitted(cast, block.getLocation());
                case BloodRules.RESPONSES_OP_RELEASE -> layer.releaseSurface(ElementalPart.HELD_WATER);
                default -> throw new IllegalStateException("Unknown freezing action");
            };
            if (!passed) return false;
        }
        return count != 0;
    }

    /** Release an explicitly exposed lease through the producer, leaving any lower layers alone. */
    public static boolean releaseIce(TempBlock layer) {
        var liveBranch524 = BloodGate.TerrainReactions_releaseIce_branch1.observe(layer == null);
        if (liveBranch524.probe == 2) liveBranch524 = liveBranch524.observe(Reaction.HEAT_THAWS_ICE.enabled());
        if (liveBranch524.accept()) return false;
        ElementalPart surface = layer.surface();
        var decision819 = BloodGate.TerrainReactions_releaseIce_decision1.observe(surface.matter() == Matter.ICE);
        if (decision819.probe == 2) decision819 = decision819.observe(layer.releaseSurface(surface));
        return decision819.accept();
    }

    public static boolean snow(Material type) {
        var policy = BloodGate.TerrainReactions_snow;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> type == Material.SNOW;
                case 2 -> type == Material.SNOW_BLOCK;
                case 3 -> type == Material.POWDER_SNOW;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean frozen(Material type) {
        var policy = BloodGate.TerrainReactions_frozen;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> snow(type);
                case 2 -> ElementalAbility.isIce(type);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean thaw(CoreAbility cast, Block block) {
        var gate1604 = BloodGate.TerrainReactions_thaw_gate1.observe(Reaction.HEAT_THAWS_ICE.enabled());
        if (gate1604.probe == 2) gate1604 = gate1604.observe(BlockSource.loaded(block.getLocation()));
        if (gate1604.probe == 3) gate1604 = gate1604.observe(frozen(block.getType()));
        if (gate1604.probe == 4) gate1604 = gate1604.observe(CastChecks.permitted(cast, block.getLocation()));
        if (gate1604.accept()) return false;
        TempBlock layer = TempBlock.get(block);
        if (layer != null) {
            boolean coating = snow(block.getType());
            var gate1605 = BloodGate.TerrainReactions_thaw_gate2.observe(canChange(cast.getPlayer(), layer));
            if (gate1605.probe == 2) gate1605 = gate1605.observe(releaseIce(layer));
            if (gate1605.accept()) return false;
            // FrostBreath may have added a layer over natural snow. Respect any other owner.
            var liveBranch525 = BloodGate.TerrainReactions_thaw_branch1.observe(coating);
            if (liveBranch525.probe == 2) liveBranch525 = liveBranch525.observe(snow(block.getType()));
            if (liveBranch525.probe == 3) liveBranch525 = liveBranch525.observe(pristine(block));
            if (liveBranch525.accept()) return true;
        }
        Material type = block.getType();
        var gate1606 = BloodGate.TerrainReactions_thaw_gate3.observe(pristine(block));
        if (gate1606.probe == 2) gate1606 = gate1606.observe(frozen(type));
        if (gate1606.accept()) return false;
        boolean coating = snow(type);
        boolean dry = BloodRules.react_phase(false, true, 0, coating,
                !coating && block.getWorld().getEnvironment() == World.Environment.NETHER) == 2;
        return temporary(cast, block, dry ? Material.AIR : Material.WATER,
                dry ? ElementalPart.NONE : ElementalPart.WATER, TempBlock.terrainRecoveryTime());
    }

    private static boolean temporary(CoreAbility cast, Block cell, Material after, ElementalPart part, long millis) {
        long lifetime = BloodRules.responses_lease(TRANSIENT.size(), millis);
        var gate1607 = BloodGate.TerrainReactions_temporary_gate1.observe(lifetime == 0);
        if (gate1607.probe == 2) gate1607 = gate1607.observe(cast.isRemoved());
        if (gate1607.probe == 3) gate1607 = gate1607.observe(CastChecks.active(cast));
        if (gate1607.accept()) return false;
        var before = cell.getBlockData();
        var previous = TempBlock.get(cell);
        var gate1608 = BloodGate.TerrainReactions_temporary_gate2.observe(CastChecks.permitted(cast, cell.getLocation()));
        if (gate1608.probe == 2) gate1608 = gate1608.observe(before.equals(cell.getBlockData()));
        if (gate1608.probe == 3) gate1608 = gate1608.observe(TempBlock.get(cell) != previous);
        if (gate1608.probe == 4) gate1608 = gate1608.observe(previous != null);
        if (gate1608.probe == 5) gate1608 = gate1608.observe(previous.isExposed());
        if (gate1608.probe == 6) gate1608 = gate1608.observe(TempBlock.occupied(cell, after.createBlockData()));
        if (gate1608.accept()) return false;
        // Only a wet thaw produces water here. Keep this lease distinct from held or cosmetic water.
        var layer = after == Material.WATER ? TempBlock.thawedWater(cell, lifetime, cast)
                : new TempBlock(cell, after.createBlockData(), cast);
        layer.setCanSuffocate(false).surface(part, null);
        var gate1609 = BloodGate.TerrainReactions_temporary_gate3.observe(layer.isExposed());
        if (gate1609.probe == 2) gate1609 = gate1609.observe(cast.isRemoved());
        if (gate1609.accept()) {
            if (!layer.isReverted()) layer.revertBlock();
            return false;
        }
        TRANSIENT.add(layer);
        layer.setRevertTask(() -> TRANSIENT.remove(layer));
        if (after != Material.WATER) layer.setRevertTime(lifetime);
        return true;
    }
}
