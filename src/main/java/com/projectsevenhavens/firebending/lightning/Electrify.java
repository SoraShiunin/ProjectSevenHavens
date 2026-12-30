package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

    private final double[] setup = new double[8];
    private final double[] contactBounds = new double[96 * 7];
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
        var liveBranch469 = BloodGate.Electrify_open_branch1.observe(bPlayer == null);
        if (liveBranch469.probe == 2) liveBranch469 = liveBranch469.observe(bPlayer.canLightningbend());
        if (liveBranch469.probe == 3) liveBranch469 = liveBranch469.observe(bPlayer.canCurrentlyBendWithWeapons());
        if (liveBranch469.probe == 4) liveBranch469 = liveBranch469.observe(BloodTuning.Quota_ElectrifyCasts.admit(getAbilities(Electrify.class).size()));
        if (liveBranch469.probe == 5) liveBranch469 = liveBranch469.observe(BloodTuning.Quota_ElectrifyPerPlayer.admit(getAbilities(player, Electrify.class).size()));
        if (liveBranch469.probe == 6) liveBranch469 = liveBranch469.observe(OPENING.add(player.getUniqueId()));
        if (liveBranch469.accept()) return;
        try {
            if (!bPlayer.canBend(this)) return;
            Block source = BlockSource.aimed(player, Conduction.Circuit.fieldReach);
            var gate1475 = BloodGate.Electrify_Electrify_gate1.observe(source == null);
            if (gate1475.probe == 2) gate1475 = gate1475.observe(conductive(source));
            if (gate1475.accept()) return;
            center = Conduction.center(source);
            if (!clearSelection()) return;
            BlockData initial = source.getBlockData();
            duration = BloodRules.furnace_lightning(Wilds.ticks(this, "duration", BloodTuning.Wilds_Electrify_Duration),
                    Wilds.number(this, "water-damage", BloodTuning.Wilds_Electrify_WaterDamage), setup);
            damage = setup[0];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Electrify_Cooldown);
            start(false);
            if (!CastChecks.active(this)) return;
            var gate1476 = BloodGate.Electrify_Electrify_gate2.observe(clearSelection());
            if (gate1476.probe == 2) gate1476 = gate1476.observe(source.equals(BlockSource.aimed(player, Conduction.Circuit.fieldReach)));
            if (gate1476.probe == 3) gate1476 = gate1476.observe(initial.equals(source.getBlockData()));
            if (gate1476.probe == 4) gate1476 = gate1476.observe(conductive(source));
            if (gate1476.accept()) {
                remove();
                return;
            }
            lead = new EffectTravel.ToBlock(this, source, setup[1]);
            Map<Block, Integer> slots = new HashMap<>();
            slots.put(source, 0);
            capture(source, null, 0);
            var edges = Conduction.connected(this, source, Electrify::conductive, setup[2], (int) setup[3]);
            int[] hops = new int[edges.size()+1];
            for (int i = 0; i < edges.size(); i++) {
                var edge = edges.get(i);
                hops[i+1] = slots.get(edge.from());
                slots.put(edge.to(), i+1);
            }
            if (!BloodRules.furnace_hops(hops)) throw new IllegalStateException("Invalid Electrify route");
            for (int i = 0; i < edges.size(); i++) {
                var edge = edges.get(i);
                capture(edge.to(), edge.from(), hops[i+1]);
            }
            var gate1477 = BloodGate.Electrify_Electrify_gate3.observe(bPlayer.canLightningbend());
            if (gate1477.probe == 2) gate1477 = gate1477.observe(bPlayer.canCurrentlyBendWithWeapons());
            if (gate1477.probe == 3) gate1477 = gate1477.observe(valid(cells.getFirst()));
            if (gate1477.probe == 4) gate1477 = gate1477.observe(CastChecks.pay(this));
            if (gate1477.accept()) {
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
        var decision773 = BloodGate.Electrify_clearSelection_decision1.observe(allowed(center));
        if (decision773.probe == 2) decision773 = decision773.observe(AirMovementRoute.permitted(this, eye, center.toVector().subtract(eye.toVector())));
        if (decision773.probe == 3) decision773 = decision773.observe(AirShield.blocksAttack(this, eye, center));
        return decision773.accept();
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
        var decision774 = BloodGate.Electrify_conductive_decision1.observe(Reaction.ELECTRICITY_CONDUCTS_METAL.enabled());
        if (decision774.probe == 2) decision774 = decision774.observe(isMetal(block));
        if (decision774.probe == 3) decision774 = decision774.observe(Conduction.rod(block));
        if (decision774.probe == 4) decision774 = decision774.observe(Conduction.copper(block));
        if (decision774.probe == 5) decision774 = decision774.observe(material.contains("IRON"));
        if (decision774.probe == 6) decision774 = decision774.observe(material.contains("GOLD"));
        return decision774.accept();
    }

    private void capture(Block block, Block parent, int hop) {
        BoundingBox shape = block.isLiquid() ? BoundingBox.of(block) : block.getBoundingBox();
        cells.add(new Cell(block, block.getBlockData(), Conduction.center(block), shape.expand(setup[4]), wet(block), parent, hop));
    }

    private boolean valid(Cell cell) {
        return allowed(cell.center) && cell.original.equals(cell.block.getBlockData())
                && (cell.water ? wet(cell.block) : conductive(cell.block));
    }

    @Override public void progress() {
        var gate1478 = BloodGate.Electrify_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate1478.probe == 2) gate1478 = gate1478.observe(bPlayer.canLightningbend());
        if (gate1478.accept()) { remove(); return; }
        if (lead != null) {
            var gate1479 = BloodGate.Electrify_progress_gate2.observe(valid(cells.getFirst()));
            if (gate1479.probe == 2) gate1479 = gate1479.observe(lead.advance(this));
            if (gate1479.accept()) { remove(); return; }
            playLightningbendingParticle(lead.head(), 0, 0, 0);
            if (!lead.arrived()) return;
            lead = null;
            started = getRunningTicks();
        }
        long age = BloodRules.furnace_clock(getRunningTicks(), started, duration, false);
        if (age < 0) { remove(); return; }
        // Capture order is breadth-first. A broken route cannot energize a disconnected branch.
        Map<Block, Integer> slots = new HashMap<>();
        int[] parents = new int[cells.size()];
        int[] states = new int[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            parents[i] = cell.parent == null ? -1 : slots.getOrDefault(cell.parent, -2);
            states[i] = valid(cell) ? cell.depth : -1;
            slots.put(cell.block, i);
        }
        int[] counts = new int[2];
        depth = BloodRules.charge_field(age, depth, parents, states, counts);
        int kept = counts[0], active = counts[1];
        for (int i = 0; i < kept; i++) cells.set(i, cells.get(parents[i]));
        cells.subList(kept, cells.size()).clear();
        var gate1480 = BloodGate.Electrify_progress_gate3.observe(cells.isEmpty());
        if (gate1480.probe == 2) gate1480 = gate1480.observe(isRemoved());
        if (gate1480.accept()) { remove(); return; }
        visual.begin();
        try {
            for (int n = 0; n < active && !isRemoved(); n++) {
                Cell cell = cells.get(n);
                if (states[n] == 2)
                    visual.spark(cell.center.clone().add(0, setup[5], 0), getCurrentTick());
            }
        } finally { visual.end(); }
        if (isRemoved()) return;
        if (!nextShock.isEmpty()) {
            long[] expiry = new long[nextShock.size()];
            int index = 0;
            for (long until : nextShock.values()) expiry[index++] = until;
            if (BloodRules.finalthunderhead_expire(age, expiry) != 0) {
                var reservations = nextShock.values().iterator();
                for (long expired : expiry) {
                    reservations.next();
                    if (expired != 0) reservations.remove();
                }
            }
        }
        for (int i = 0; i < active; i++) {
            Cell cell = cells.get(i);
            int p = i * 7;
            contactBounds[p] = cell.bounds.getMinX();
            contactBounds[p + 1] = cell.bounds.getMinY();
            contactBounds[p + 2] = cell.bounds.getMinZ();
            contactBounds[p + 3] = cell.bounds.getMaxX();
            contactBounds[p + 4] = cell.bounds.getMaxY();
            contactBounds[p + 5] = cell.bounds.getMaxZ();
            contactBounds[p + 6] = cell.water ? 1 : 0;
        }
        int budget = (int) setup[7];
        long[] reservation = new long[2];
        int[] status = new int[4];
        for (var entity : center.getWorld().getNearbyEntities(center, setup[6], setup[6], setup[6])) {
            if (isRemoved()) break;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch470 = BloodGate.Electrify_progress_branch1.observe(target == player);
            if (liveBranch470.probe == 2) liveBranch470 = liveBranch470.observe(nextShock.containsKey(target.getUniqueId()));
            if (liveBranch470.accept()) continue;
            if (--budget < 0) break;
            BoundingBox body = target.getBoundingBox();
            int hit = BloodRules.furnace_touch(contactBounds, active, body.getMinX(), body.getMinY(),
                    body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(), age, damage, reservation);
            Cell contact = hit < 0 ? null : cells.get(hit);
            var gate1481 = BloodGate.Electrify_progress_gate4.observe(contact == null);
            if (gate1481.probe == 2) gate1481 = gate1481.observe(valid(contact));
            if (gate1481.probe == 3) gate1481 = gate1481.observe(Wilds.hostile(this, target));
            if (gate1481.probe == 4) gate1481 = gate1481.observe(canAffectTarget(this, target));
            if (gate1481.probe == 5) gate1481 = gate1481.observe(AirShield.blocksAttack(this, target.getLocation()));
            if (gate1481.accept()) continue;
            nextShock.put(target.getUniqueId(), reservation[0]);
            var gate1482 = BloodGate.Electrify_progress_gate5.observe(reservation[1] != 0);
            if (gate1482.probe == 2) gate1482 = gate1482.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
            if (gate1482.accept()) continue;
            var gate1483 = BloodGate.Electrify_progress_gate6.observe(valid(contact));
            if (gate1483.probe == 2) gate1483 = gate1483.observe(contact.bounds.overlaps(target.getBoundingBox()));
            if (gate1483.probe == 3) gate1483 = gate1483.observe(Wilds.hostile(this, target));
            if (gate1483.accept()) continue;
            var profile = target instanceof Player other ? BendingPlayer.getBendingPlayer(other) : null;
            var decision775 = BloodGate.Electrify_progress_decision1.observe(profile != null);
            if (decision775.probe == 2) decision775 = decision775.observe(profile.canLightningbend());
            boolean lightning = decision775.accept();
            int effects = BloodRules.furnace_status(lightning, !lightning && target.hasMetadata("BendingMovementImmunity"), status);
            if ((effects & 1) != 0)
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, status[0], status[1]));
            var effectGate251 = BloodGate.Electrify_progress_effect1.observe((effects & 2) != 0);
            if (effectGate251.probe == 2) effectGate251 = effectGate251.observe(isRemoved());
            if (effectGate251.probe == 3) effectGate251 = effectGate251.observe(Wilds.hostile(this, target));
            if (effectGate251.probe == 4) effectGate251 = effectGate251.observe(contact.bounds.overlaps(target.getBoundingBox()));
            if (effectGate251.accept())
                target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, status[2], status[3]));
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { visual.close(); }
    }

    @Override public String getName() { return "Electrify"; }
    @Override public Location getLocation() { return lead != null ? lead.head() : center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Electrify.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Electrify.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Electrify.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Electrify.consumesSustainedStamina; }
}
