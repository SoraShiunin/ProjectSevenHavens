package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Common ownership rules for molten terrain, source holes and their plant cover. */
abstract class LavaCast extends LavaAbility {
    static final ElementalPart SHOT = ElementalPart.earth(Material.LAVA, ElementalPart.State.LAUNCHED);
    private final Map<UUID, Long> heated = new HashMap<>();
    private boolean paid;
    private final int[] neighbors = new int[15];
    private int neighborCount;

    LavaCast(Player player) { super(player); }

    final double number(String key, double fallback, double min, double max) {
        return Math.clamp(Wilds.number(this, key, fallback), min, max);
    }

    final int ticks(String key, int fallback, int cap) {
        return Math.clamp(Wilds.ticks(this, key, fallback), 1, cap);
    }

    final boolean maintain(boolean bound) {
        var policy = BloodGate.LavaCast_maintain;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.maintain(this, bound);
                case 2 -> bPlayer.canLavabend();
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean paid() { return paid; }

    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LavaCast.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.LavaCast.isIgniteAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.LavaCast.consumesSustainedStamina; }

    static Location center(Block block) { return block.getLocation().add(.5, .5, .5); }

    static Block offset(Block base, int x, int y, int z) {
        Location at = base.getLocation().add(x, y, z);
        return BlockSource.loaded(at) ? at.getBlock() : null;
    }

    final boolean accessible(Block block) {
        var policy = BloodGate.LavaCast_accessible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block != null;
                case 2 -> CastChecks.permitted(this, center(block));
                case 3 -> getMovedEarth().containsKey(block);
                case 4 -> getPreventEarthbendingBlocks().contains(block);
                case 5 -> block.getState() instanceof TileState;
                case 6 -> isWater(block.getBlockData());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean unclaimed(Block block) {
        var policy = BloodGate.LavaCast_unclaimed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> accessible(block);
                case 2 -> TempBlock.isTempBlock(block);
                case 3 -> TempBlock.hasRecoveryRecord(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** A later cast may borrow settled terrain, never a flowing crest, wake or other moving layer. */
    final boolean ground(Block block, boolean lava, boolean metal) {
        var gate1018 = BloodGate.LavaCast_ground_gate1.observe(accessible(block));
        if (gate1018.probe == 2) gate1018 = gate1018.observe(isEarthbendable(block));
        if (gate1018.probe == 3) gate1018 = gate1018.observe(metal);
        if (gate1018.probe == 4) gate1018 = gate1018.observe(isMetal(block));
        if (gate1018.accept()) return false;
        boolean liquid = block.isLiquid();
        var decision579 = BloodGate.LavaCast_ground_decision1.observe(liquid);
        if (decision579.probe == 2) decision579 = decision579.observe(lava);
        if (decision579.probe == 3) decision579 = decision579.observe(isLavabendable(block));
        boolean melt = decision579.accept();
        TempBlock prior = TempBlock.get(block);
        var decision580 = BloodGate.LavaCast_ground_decision2.observe(prior != null);
        if (decision580.probe == 2) decision580 = decision580.observe(isEarthRevertOn());
        if (decision580.probe == 3) decision580 = decision580.observe(Reaction.EARTH_REUSE.enabled());
        boolean reuse = decision580.accept();
        return BloodRules.ground_molten(liquid, melt, !liquid && block.getType().isSolid(),
                prior != null, prior == null && TempBlock.hasRecoveryRecord(block), reuse,
                reuse && prior.surface().state() == ElementalPart.State.SETTLED,
                reuse && prior.surface().canSupplyEarth());
    }

    record Cell(Block block, BlockData data, TempBlock prior) {
        Cell(Block block) { this(block, block.getBlockData(), TempBlock.get(block)); }
        boolean matches() {
            return BlockSource.loaded(block.getLocation()) && TempBlock.get(block) == prior
                    && data.equals(block.getBlockData()) && (prior == null ? !TempBlock.hasRecoveryRecord(block) : prior.isExposed());
        }
    }

    record Source(Cell floor, List<Cell> cover) {
        Block block() { return floor.block; }
        boolean matches() {
            var policy = BloodGate.LavaCast_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> floor.matches();
                    case 2 -> cover.stream().allMatch(Cell::matches);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
    }

    /** A harmless native contact is insufficient protection if the cast removes the floor as well. */
    private boolean mayOpen(Block floor) {
        var support = BoundingBox.of(floor).expand(0, .05, 0);
        for (var body : floor.getWorld().getNearbyEntities(support, entity -> entity instanceof LivingEntity)) {
            var gate1019 = BloodGate.LavaCast_mayOpen_gate1.observe(body != player);
            if (gate1019.probe == 2) gate1019 = gate1019.observe(Wilds.hostile(this, (LivingEntity) body));
            if (gate1019.accept()) return false;
        }
        return !isRemoved();
    }

    /** Capture the whole cover before the start event. Never silently displace crops or tile data. */
    final Source source(Block floor, boolean lava, boolean metal, boolean requireSurface) {
        if (!ground(floor, lava, metal)) return null;
        Cell cell = new Cell(floor);
        Block top = offset(floor, 0, 1, 0);
        if (top == null) return null;
        Material type = top.getType();
        switch (BloodRules.ground_cover(type.isAir(), BlockSource.groundCover(type), type == Material.SNOW,
                requireSurface, type.isSolid(), type.hasGravity())) {
            case 1 -> { return unclaimed(top) ? new Source(cell, List.of()) : null; }
            case 2 -> { /* capture the cover below */ }
            case 3 -> { return accessible(top) ? new Source(cell, List.of()) : null; }
            default -> { return null; }
        }
        var gate1020 = BloodGate.LavaCast_source_gate1.observe(unclaimed(top));
        if (gate1020.probe == 2) gate1020 = gate1020.observe(top.isPassable());
        if (gate1020.probe == 3) gate1020 = gate1020.observe(top.getType() != Material.SNOW);
        if (gate1020.accept()) return null;
        Cell lower = new Cell(top);
        if (!(lower.data instanceof Bisected half)) return new Source(cell, List.of(lower));
        Block upper = offset(top, 0, 1, 0);
        if (half.getHalf() != Bisected.Half.BOTTOM || !unclaimed(upper) || !upper.isPassable()
                || upper.getType() != top.getType() || !(upper.getBlockData() instanceof Bisected second)
                || second.getHalf() != Bisected.Half.TOP) return null;
        return new Source(cell, List.of(lower, new Cell(upper)));
    }

    /** Install only the captured layers. Roll back the exact handles on cancellation or failed payment. */
    final TempBlock take(Source source, BlockData material, boolean remember) {
        var gate1021 = BloodGate.LavaCast_take_gate1.observe(source == null);
        if (gate1021.probe == 2) gate1021 = gate1021.observe(source.matches());
        if (gate1021.probe == 3) gate1021 = gate1021.observe(CastChecks.active(this));
        if (gate1021.accept()) return null;
        List<TempBlock> changes = new ArrayList<>(3);
        boolean accepted = false;
        try {
            int[] order = new int[2];
            int count = BloodRules.volcano_strip(source.cover.size(), order);
            if (count < 0) return null;
            for (int i = 0; i < count; i++) {
                Cell cover = source.cover.get(order[i]);
                var gate1022 = BloodGate.LavaCast_take_gate2.observe(unclaimed(cover.block));
                if (gate1022.probe == 2) gate1022 = gate1022.observe(cover.matches());
                if (gate1022.probe == 3) gate1022 = gate1022.observe(EarthLayers.place(this, cover.block, Material.AIR.createBlockData(), changes));
                if (gate1022.accept()) return null;
            }
            var gate1023 = BloodGate.LavaCast_take_gate3.observe(!ground(source.block(), true, this instanceof Fissure));
            if (gate1023.probe == 2) gate1023 = gate1023.observe(material.getMaterial().isSolid());
            if (gate1023.probe == 3) gate1023 = gate1023.observe(mayOpen(source.block()));
            if (gate1023.probe == 4) gate1023 = gate1023.observe(source.floor.matches());
            if (gate1023.accept()) return null;
            TempBlock layer = new TempBlock(source.block(), material, this).setCanSuffocate(false);
            changes.add(layer);
            boolean removed = isRemoved();
            int install = BloodRules.volcano_install(paid, removed, !removed && changes.stream().allMatch(TempBlock::isExposed));
            if (install == BloodRules.VOLCANO_OP_STOP) return null;
            if (install == BloodRules.VOLCANO_OP_PAY) {
                if (!CastChecks.pay(this)) return null;
                paid = true;
            }
            if (!CastChecks.active(this) || changes.stream().anyMatch(change -> !change.isExposed())) return null;
            // Keep the original cells protected after the attack and restore soil before its plants.
            long[] clocks = new long[changes.size()];
            if (!BloodRules.ground_recovery(TempBlock.terrainRecoveryTime(), changes.size(), clocks)) return null;
            for (int i = changes.size() - 1; i >= 0; i--) changes.get(i).setRevertTime(clocks[i]);
            accepted = true;
            if (remember) DynamicSources.remember(this, source.block(), source.floor.data.getMaterial());
            return layer;
        } finally {
            if (!accepted) EarthLayers.rollback(changes);
        }
    }

    /** A moving cell has a short independent lifetime. Only air may become a wake. */
    final TempBlock wake(Block cell, int lifetime) {
        boolean available = unclaimed(cell);
        long lease = BloodRules.volcano_lease(available, available && cell.getType().isAir(), lifetime);
        if (lease < 0) return null;
        TempBlock layer = new TempBlock(cell, com.projectsevenhavens.GeneralMethods.getLavaData(1),
                lease, this).setCanSuffocate(false).surface(ElementalPart.LAVA_FIELD, null);
        var gate1024 = BloodGate.LavaCast_wake_gate1.observe(isRemoved());
        if (gate1024.probe == 2) gate1024 = gate1024.observe(layer.isExposed());
        if (gate1024.accept()) {
            EarthLayers.retire(layer);
            return null;
        }
        return layer;
    }

    /** Fluid physics is blocked by TempBlock. Deliberate water contact still uses the shared reaction. */
    final boolean quenched(TempBlock lava) {
        if (!lava.isExposed()) return true;
        if (!Reaction.WATER_COOLS_LAVA.enabled()) return false;
        Block block = lava.getBlock();
        if (neighborCount == 0) neighborCount = BloodRules.volcano_neighbors(neighbors);
        for (int i = 0; i < neighborCount; i++) {
            int n = 3 * i;
            Block other = offset(block, neighbors[n], neighbors[n + 1], neighbors[n + 2]);
            var gate1025 = BloodGate.LavaCast_quenched_gate1.observe(other != null);
            if (gate1025.probe == 2) gate1025 = gate1025.observe(isWater(other.getBlockData()));
            if (gate1025.probe == 3) gate1025 = gate1025.observe(CastChecks.permitted(this, center(other)));
            if (gate1025.probe == 4) gate1025 = gate1025.observe(TerrainReactions.cool(this, block, TempBlock.terrainRecoveryTime()));
            if (gate1025.accept()) return true;
        }
        return !lava.isExposed();
    }

    /** Expiring a pool must not bury an occupant or reveal fresh lava under a borrowed stone. */
    static void cool(TempBlock layer) {
        boolean exposed = layer.isExposed();
        long plan = BloodRules.hotstone_cool(exposed, exposed && layer.getBlock().getType() == Material.LAVA);
        boolean settled = false;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.HOTSTONE_OP_RETIRE -> EarthLayers.retire(layer);
                case BloodRules.HOTSTONE_OP_STONE -> {
                    layer.surface(ElementalPart.NONE, null);
                    layer.setType(Material.STONE);
                }
                case BloodRules.HOTSTONE_OP_SETTLE -> {
                    var decision581 = BloodGate.LavaCast_cool_decision1.observe(layer.isExposed());
                    if (decision581.probe == 2) decision581 = decision581.observe(layer.getBlock().getType() == Material.STONE);
                    settled = decision581.accept();
                    if (settled) EarthLayers.settled(layer);
                }
                case BloodRules.HOTSTONE_OP_CLEAR -> { var liveBranch324 = BloodGate.LavaCast_cool_branch1.observe(settled);
                if (liveBranch324.probe == 2) liveBranch324 = liveBranch324.observe(layer.isExposed());
                if (liveBranch324.accept()) layer.setType(Material.AIR); }
                case BloodRules.HOTSTONE_OP_SMOKE -> {
                    if (!layer.isExposed()) return;
                    Block cell = layer.getBlock();
                    cell.getWorld().spawnParticle(Particle.SMOKE, center(cell).add(0, .6, 0), 1, .1, .04, .1, .01);
                }
                default -> throw new IllegalStateException("Unknown cooling operation");
            }
        }
    }

    static void hiss(Location at) {
        if (!BlockSource.loaded(at)) return;
        at.getWorld().playSound(at, Sound.BLOCK_LAVA_EXTINGUISH, .45f, 1.15f);
        at.getWorld().spawnParticle(Particle.CLOUD, at, 4, .18, .18, .18, .02);
    }

    /** LavaInputs suppresses vanilla damage, including after this cast stops controlling the cell. */
    final void contact(LivingEntity victim, double damage) {
        long now = getCurrentTick();
        long gates = BloodRules.finalstratum_contact(damage);
        for (; gates != 0; gates >>>= 4) {
            switch ((int) (gates & 15)) {
                case BloodRules.FINALSTRATUM_OP_ACTIVE -> { if (!CastChecks.active(this)) return; }
                case BloodRules.FINALSTRATUM_OP_HEAT -> {
                    if (!BloodRules.volcano_heat(damage, true, now, heated.getOrDefault(victim.getUniqueId(), -100L))) return;
                }
                case BloodRules.FINALSTRATUM_OP_HOSTILE -> { var liveBranch325 = BloodGate.LavaCast_contact_branch1.observe(Wilds.hostile(this, victim));
                if (liveBranch325.probe == 2) liveBranch325 = liveBranch325.observe(isRemoved());
                if (liveBranch325.accept()) return; }
                case BloodRules.FINALSTRATUM_OP_DAMAGE -> {
                    if (DamageHandler.damageEntityConfirmed(victim, damage, this)) heated.put(victim.getUniqueId(), now);
                }
                default -> throw new IllegalStateException("Unknown molten contact gate");
            }
        }
    }

    double contactDamage(Block block) { return 0; }
}
