package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A read-only field; the original six-face route is captured once and never recruits new blocks. */
public final class Electrify extends LightningAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private record Cell(Block block, BlockData original, Location center, BoundingBox bounds, boolean water, Block parent, int depth) {}

    private final List<Cell> cells = new ArrayList<>();
    private final Map<UUID, Long> nextShock = new HashMap<>();
    private final LightningVisual visual = new LightningVisual(this);
    private Location center;
    private EffectTravel.ToBlock lead;
    private long started;
    private int depth;
    private double damage;
    private int duration;
    private long cooldown;

    public Electrify(Player player) {
        super(player);
        // A paid field can outlive its cooldown. Only block reentrant opens, not later paid casts.
        if (bPlayer == null || !bPlayer.canLightningbend() || !bPlayer.canCurrentlyBendWithWeapons()
                || getAbilities(Electrify.class).size() >= 128 || getAbilities(player, Electrify.class).size() >= 8
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBend(this)) return;
            Block source = BlockSource.aimed(player, 12);
            if (source == null || !conductive(source)) return;
            center = Conduction.center(source);
            if (!clearSelection()) return;
            BlockData initial = source.getBlockData();
            duration = Math.clamp(Wilds.ticks(this, "duration", 140), 1, 1200);
            damage = Math.clamp(Wilds.number(this, "water-damage", 2), 0, 100);
            cooldown = Wilds.cooldown(this, 2000);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!clearSelection() || !source.equals(BlockSource.aimed(player, 12))
                    || !initial.equals(source.getBlockData()) || !conductive(source)) {
                remove();
                return;
            }
            lead = new EffectTravel.ToBlock(this, source, 2.5);
            Map<Block, Integer> hops = new HashMap<>();
            hops.put(source, 0);
            capture(source, null, 0);
            for (var edge : Conduction.connected(this, source, Electrify::conductive, 5, 95)) {
                int step = hops.get(edge.from()) + 1;
                hops.put(edge.to(), step);
                capture(edge.to(), edge.from(), step);
            }
            if (!bPlayer.canLightningbend() || !bPlayer.canCurrentlyBendWithWeapons()
                    || !valid(cells.getFirst()) || !CastChecks.pay(this)) {
                remove();
                return;
            }
            bPlayer.addCooldown(this);
            if (!isRemoved()) playLightningbendingSound(lead.head());
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean clearSelection() {
        Location eye = GeneralMethods.getBendingEye(player);
        return allowed(center) && AirMovementRoute.permitted(this, eye, center.toVector().subtract(eye.toVector()))
                && !AirShield.blocksAttack(this, eye, center);
    }

    private static boolean wet(Block block) {
        if (!Reaction.ELECTRICITY_CONDUCTS_WATER.enabled()) return false;
        return switch (block.getType()) {
            case MUD, MUDDY_MANGROVE_ROOTS, WET_SPONGE, WATER_CAULDRON -> true;
            default -> Conduction.wet(block, false);
        };
    }

    private static boolean conductive(Block block) {
        if (wet(block)) return true;
        String material = block.getType().name();
        return Reaction.ELECTRICITY_CONDUCTS_METAL.enabled() && (isMetal(block) || Conduction.rod(block)
                || Conduction.copper(block) || material.contains("IRON") || material.contains("GOLD"));
    }

    private void capture(Block block, Block parent, int hop) {
        BoundingBox shape = block.isLiquid() ? BoundingBox.of(block) : block.getBoundingBox();
        cells.add(new Cell(block, block.getBlockData(), Conduction.center(block), shape.expand(.08), wet(block), parent, hop));
    }

    private boolean valid(Cell cell) {
        return allowed(cell.center) && cell.original.equals(cell.block.getBlockData())
                && (cell.water ? wet(cell.block) : conductive(cell.block));
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !bPlayer.canLightningbend()) { remove(); return; }
        if (lead != null) {
            if (!valid(cells.getFirst()) || !lead.advance(this)) { remove(); return; }
            playLightningbendingParticle(lead.head(), 0, 0, 0);
            if (!lead.arrived()) return;
            lead = null;
            started = getRunningTicks();
        }
        long age = getRunningTicks() - started;
        if (age >= duration) { remove(); return; }
        // Capture order is breadth-first. A broken route cannot energize a disconnected branch.
        Set<Block> connected = new HashSet<>();
        cells.removeIf(cell -> !valid(cell) || cell.parent != null && !connected.contains(cell.parent)
                || !connected.add(cell.block));
        if (cells.isEmpty() || isRemoved()) { remove(); return; }
        int previous = depth;
        depth = (int) EffectTravel.reach(age, 2, 96);
        // Each cell flashes once in four ticks. Stagger them to stay under the shared display budget.
        visual.begin();
        try {
            for (int n = 0; n < cells.size() && !isRemoved(); n++) {
                Cell cell = cells.get(n);
                if (cell.depth > depth) break;
                if (cell.depth > previous || n % 4 == age % 4)
                    visual.spark(cell.center.clone().add(0, .45, 0), getCurrentTick());
            }
        } finally { visual.end(); }
        if (isRemoved()) return;
        nextShock.values().removeIf(until -> until <= age);
        int budget = 128;
        for (var entity : center.getWorld().getNearbyEntities(center, 7, 7, 7)) {
            if (isRemoved()) break;
            if (!(entity instanceof LivingEntity target) || target == player || nextShock.containsKey(target.getUniqueId())) continue;
            if (--budget < 0) break;
            Cell contact = null;
            BoundingBox body = target.getBoundingBox();
            for (Cell cell : cells) {
                if (cell.depth > depth) break;
                if (!cell.bounds.overlaps(body)) continue;
                contact = cell;
                if (contact.water) break;
            }
            if (contact == null || !valid(contact) || !Wilds.hostile(this, target) || !canAffectTarget(this, target)
                    || AirShield.blocksAttack(this, target.getLocation())) continue;
            nextShock.put(target.getUniqueId(), age + 10);
            if (contact.water && damage > 0 && !DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
            if (!valid(contact) || !contact.bounds.overlaps(target.getBoundingBox()) || !Wilds.hostile(this, target)) continue;
            var profile = target instanceof Player other ? BendingPlayer.getBendingPlayer(other) : null;
            if (profile != null && profile.canLightningbend()) continue;
            if (!target.hasMetadata("BendingMovementImmunity"))
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 15, 1));
            if (!isRemoved() && Wilds.hostile(this, target) && contact.bounds.overlaps(target.getBoundingBox()))
                target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 15, 0));
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { visual.close(); }
    }

    @Override public String getName() { return "Electrify"; }
    @Override public Location getLocation() { return lead != null ? lead.head() : center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
