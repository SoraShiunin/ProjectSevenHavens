package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** One paid salvo. A new punch always borrows its own exposed lava source, never the wake. */
public final class LavaThrow extends LavaCast {
    private static final int MAX_SALVO_TICKS = BloodTuning.Constant_LavaThrow_MAX_SALVO_TICKS;

    private static final class Stream {
        final Vector direction;
        final Location point;
        final double[] probes = new double[18];
        double distance;

        Stream(Location start, Vector direction) {
            this.point = start;
            this.direction = direction;
        }
    }

    private final List<Stream> streams = new ArrayList<>();
    private final Map<Block, TempBlock> wakes = new HashMap<>();
    private final Set<Block> spent = new HashSet<>();
    private Block pool;
    private final double[] shape = new double[4];
    private final int searchLimit = BloodRules.melting_salvo(shape);
    private double selectRange, range, sight, poolRadiusSquared;
    private int slot, limit, windowTicks;
    private long deadline;
    private boolean drawing, closed;

    public LavaThrow(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canLavabend()) return;
            double[] options = new double[5];
            limit = BloodRules.volcano_salvo_settings(Wilds.number(this, "select-range", BloodTuning.Rule_LavaThrow_Wilds_number_select_range_Default), Wilds.number(this, "range", BloodTuning.Rule_LavaThrow_Wilds_number_range_Default),
                    Wilds.ticks(this, "shots", BloodTuning.Rule_LavaThrow_Wilds_ticks_shots_Default), Wilds.ticks(this, "salvo-window-ticks", BloodTuning.Rule_LavaThrow_Wilds_ticks_salvo_window_ticks_Default), MAX_SALVO_TICKS, options);
            selectRange = options[0];
            range = options[1];
            sight = options[2];
            poolRadiusSquared = options[3];
            windowTicks = (int) options[4];
            slot = player.getInventory().getHeldItemSlot();
            Source first = choose();
            if (first == null) return;
            pool = first.block();
            start(false);
            var effectGate181 = BloodGate.LavaThrow_LavaThrow_effect1.observe(maintain(true));
            if (effectGate181.probe == 2) effectGate181 = effectGate181.observe(player.getInventory().getHeldItemSlot() != slot);
            if (effectGate181.probe == 3) effectGate181 = effectGate181.observe(launch(first));
            if (effectGate181.accept()) remove();
        });
    }

    private Source candidate(Block block) {
        var decision599 = BloodGate.LavaThrow_candidate_decision1.observe(block == null);
        if (decision599.probe == 2) decision599 = decision599.observe(spent.contains(block));
        if (decision599.probe == 3) decision599 = decision599.observe(BlockSource.loaded(block.getLocation()));
        if (decision599.probe == 4) decision599 = decision599.observe(isLavabendable(block));
        if (decision599.probe == 5) decision599 = decision599.observe(pool != null);
        if (decision599.probe == 6) decision599 = decision599.observe(pool.getWorld() != block.getWorld());
        if (decision599.probe == 7) decision599 = decision599.observe(BloodRules.melting_pool( pool.getX(), pool.getY(), pool.getZ(), block.getX(), block.getY(), block.getZ(), poolRadiusSquared));
        if (decision599.probe == 8) decision599 = decision599.observe(DynamicSources.visible(GeneralMethods.getBendingEye(player), block, sight));
        if (decision599.accept()) return null;
        Source found = source(block, true, false, true);
        if (found == null || !found.cover().isEmpty()) return null;
        Block top = offset(block, 0, (int) shape[0], 0);
        return unclaimed(top) && top.getType().isAir() ? found : null;
    }

    private Source choose() {
        Block target = BlockSource.aimed(player, selectRange);
        if (target != null && !wakes.containsKey(target)) return candidate(target);
        return candidate(DynamicSources.next(this, selectRange, searchLimit, cell -> candidate(cell) != null));
    }

    void punch() {
        if (!BloodRules.melting_punch(drawing, spent.isEmpty(), closed, isRemoved())) return;
        drawing = true;
        try {
            if (!ready()) { closeSalvo(); return; }
            Source next = choose();
            if (next != null) launch(next);
        } finally {
            drawing = false;
        }
    }

    public static void slotChanged(Player player, int newSlot) {
        LavaThrow cast = getAbility(player, LavaThrow.class);
        var effectGate182 = BloodGate.LavaThrow_slotChanged_effect1.observe(cast != null);
        if (effectGate182.probe == 2) effectGate182 = effectGate182.observe(cast.slot != newSlot);
        if (effectGate182.accept()) cast.closeSalvo();
    }

    private boolean ready() {
        long now = getCurrentTick();
        long gates = BloodRules.finalstratum_draw(now, deadline);
        if (gates == 0) return false;
        for (; gates != 0; gates >>>= 4) {
            switch ((int) (gates & 15)) {
                case BloodRules.FINALSTRATUM_OP_SLOT -> {
                    int held = player.getInventory().getHeldItemSlot();
                    if (!BloodRules.volcano_draw(now, deadline, held, slot)) return false;
                }
                case BloodRules.FINALSTRATUM_OP_MAINTAIN -> { if (!maintain(true)) return false; }
                case BloodRules.FINALSTRATUM_OP_WEAPON -> { if (!bPlayer.canCurrentlyBendWithWeapons()) return false; }
                case BloodRules.FINALSTRATUM_OP_POOL -> { if (!accessible(pool)) return false; }
                case BloodRules.FINALSTRATUM_OP_SIGHT -> {
                    if (!DynamicSources.visible(GeneralMethods.getBendingEye(player), pool, sight)) return false;
                }
                default -> throw new IllegalStateException("Unknown salvo gate");
            }
        }
        // The first draw leaves a source hole until terrain recovery. Losing that
        // anchor ends the salvo, but a missing second source is just a missed punch.
        TempBlock hole = TempBlock.get(pool);
        boolean lava = isLavabendable(pool);
        var decision600 = BloodGate.LavaThrow_ready_decision1.observe(lava);
        if (decision600.probe == 2) decision600 = decision600.observe(hole != null);
        if (decision600.probe == 3) decision600 = decision600.observe(hole.getAbility().orElse(null) == this);
        boolean owned = decision600.accept();
        var decision601 = BloodGate.LavaThrow_ready_decision2.observe(owned);
        if (decision601.probe == 2) decision601 = decision601.observe(hole.isExposed());
        boolean exposed = decision601.accept();
        return BloodRules.volcano_anchor(lava, owned, exposed, exposed && pool.getType().isAir());
    }

    private void closeSalvo() {
        int action = BloodRules.volcano_finish(true, closed, paid(), streams.isEmpty(), isRemoved());
        if (action == BloodRules.VOLCANO_OP_HOLD) return;
        closed = true;
        if (action == BloodRules.VOLCANO_OP_PAY) bPlayer.addCooldown(this);
        finishIfEmpty();
    }

    private boolean launch(Source selected) {
        Block block = selected.block();
        var gate1076 = BloodGate.LavaThrow_launch_gate1.observe(selected.equals(candidate(block)));
        if (gate1076.probe == 2) gate1076 = gate1076.observe(closed);
        if (gate1076.accept()) return false;
        Location start = center(block).add(0, shape[0], 0);
        Location eye = GeneralMethods.getBendingEye(player);
        // Aiming down to designate the pool launches across its surface. On subsequent
        // open-air punches the line from this source converges on the actual crosshair.
        boolean direct = block.equals(BlockSource.aimed(player, selectRange));
        Vector bearing = direct ? CastChecks.horizontal(player) : eye.getDirection();
        double[] aim = new double[6];
        if (!BloodRules.volcano_aim(direct, eye.getX(), eye.getY(), eye.getZ(), bearing.getX(), bearing.getY(),
                bearing.getZ(), start.getX(), start.getY(), start.getZ(), range, aim)) return false;
        Vector direction = new Vector(aim[0], aim[1], aim[2]);
        if (!SourceExit.canThrow(this, block, null, aim[3], direction, aim[4])) return false;
        Block above = offset(block, 0, (int) shape[1], 0);
        TempBlock lift = wake(above, (int) aim[5]);
        if (lift == null) return false;
        TempBlock head = wake(start.getBlock(), (int) aim[5]);
        var gate1077 = BloodGate.LavaThrow_launch_gate2.observe(head == null);
        if (gate1077.probe == 2) gate1077 = gate1077.observe(lift.isExposed());
        if (gate1077.probe == 3) gate1077 = gate1077.observe(selected.matches());
        if (gate1077.probe == 4) gate1077 = gate1077.observe(closed);
        if (gate1077.probe == 5) gate1077 = gate1077.observe(take(selected, Material.AIR.createBlockData(), true) == null);
        if (gate1077.accept()) {
            EarthLayers.retire(lift);
            if (head != null) EarthLayers.retire(head);
            return false;
        }
        wakes.put(above, lift);
        wakes.put(start.getBlock(), head);
        streams.add(new Stream(start, direction));
        spent.add(block);
        long[] clock = new long[1];
        boolean full = BloodRules.melt_salvo(getCurrentTick(), getStartTick(), windowTicks, MAX_SALVO_TICKS,
                spent.size(), limit, clock);
        deadline = clock[0];
        if (full) closeSalvo();
        start.getWorld().playSound(start, Sound.BLOCK_LAVA_POP, .65f, .8f);
        return true;
    }

    @Override public void progress() {
        if (pool.getWorld() != player.getWorld()) { remove(); return; }
        var effectGate183 = BloodGate.LavaThrow_progress_effect1.observe(closed);
        if (effectGate183.probe == 2) effectGate183 = effectGate183.observe(ready());
        if (effectGate183.accept()) closeSalvo();
        if (isRemoved()) return;
        // A released shot still travels after changing slots, subject to normal cast checks.
        boolean valid = !closed || maintain(false);
        int phase = BloodRules.melt_throw_tick(getRunningTicks(), closed, valid, streams.isEmpty());
        if (phase < 0) { remove(); return; }
        if (phase < 2) {
            Location mark = center(pool).add(0, shape[2], 0);
            var effectGate184 = BloodGate.LavaThrow_progress_effect2.observe(phase == 1);
            if (effectGate184.probe == 2) effectGate184 = effectGate184.observe(CastChecks.permitted(this, mark));
            if (effectGate184.probe == 3) effectGate184 = effectGate184.observe(mark.getBlock().getType().isAir());
            if (effectGate184.accept())
                player.spawnParticle(Particle.LAVA, mark, 1, .12, .02, .12, 0);
            return;
        }
        wakes.values().removeIf(TempBlock::isReverted);
        for (Stream stream : List.copyOf(streams)) {
            if (isRemoved()) return;
            var effectGate185 = BloodGate.LavaThrow_progress_effect3.observe(streams.contains(stream));
            if (effectGate185.probe == 2) effectGate185 = effectGate185.observe(advance(stream));
            if (effectGate185.accept()) finish(stream);
        }
    }

    private void finish(Stream stream) {
        if (streams.remove(stream)) finishIfEmpty();
    }

    private void finishIfEmpty() {
        switch (BloodRules.volcano_finish(false, closed, paid(), streams.isEmpty(), isRemoved())) {
            case BloodRules.VOLCANO_OP_STOP -> remove();
            case BloodRules.VOLCANO_OP_COOL -> clearWakes();
        }
    }

    private boolean advance(Stream stream) {
        if (!BlockSource.loaded(stream.point)) return false;
        Block previous = stream.point.getBlock();
        TempBlock old = wakes.get(previous);
        var gate1078 = BloodGate.LavaThrow_advance_gate1.observe(old == null);
        if (gate1078.probe == 2) gate1078 = gate1078.observe(old.isExposed());
        if (gate1078.probe == 3) gate1078 = gate1078.observe(quenched(old));
        if (gate1078.accept()) return false;
        double[] probes = stream.probes;
        int count = BloodRules.volcano_stream(stream.distance, range, stream.direction.getX(),
                stream.direction.getY(), stream.direction.getZ(), probes);
        for (int step = 0; step < count; step++) {
            int n = 4 * step;
            Vector motion = new Vector(probes[n], probes[n + 1], probes[n + 2]);
            Location next = stream.point.clone().add(motion);
            var gate1079 = BloodGate.LavaThrow_advance_gate2.observe(CastChecks.permitted(this, next));
            if (gate1079.probe == 2) gate1079 = gate1079.observe(GeneralMethods.crossesClosedCorner(stream.point, next));
            if (gate1079.accept()) return false;
            Block block = next.getBlock();
            var gate1080 = BloodGate.LavaThrow_advance_gate3.observe(reactAt(next, SHOT, motion));
            if (gate1080.probe == 2) gate1080 = gate1080.observe(streams.contains(stream));
            if (gate1080.accept()) return false;
            boolean entered = !block.equals(previous);
            int action = BloodRules.melting_probe(entered, entered && isWater(block.getBlockData()), probes[14 + step] != 0);
            if (action == BloodRules.MELTING_OP_QUENCH) { hiss(next); return false; }
            if (action == BloodRules.MELTING_OP_WAKE) {
                TempBlock lava = wakes.get(block);
                if (lava == null) {
                    lava = wake(block, (int) probes[12]);
                    if (lava == null) return false;
                    wakes.put(block, lava);
                }
                var gate1081 = BloodGate.LavaThrow_advance_gate4.observe(lava.isExposed());
                if (gate1081.probe == 2) gate1081 = gate1081.observe(quenched(lava));
                if (gate1081.accept()) return false;
                lava.setRevertTime((long) probes[13]);
                previous = block;
            }
            stream.point.add(motion);
            stream.distance = probes[n + 3];
            if (action != BloodRules.MELTING_OP_PASS) {
                block.getWorld().spawnParticle(Particle.LAVA, center(block), 1, .2, .15, .2, 0);
                var gate1082 = BloodGate.LavaThrow_advance_gate5.observe(hit(block));
                if (gate1082.probe == 2) gate1082 = gate1082.observe(isRemoved());
                if (gate1082.probe == 3) gate1082 = gate1082.observe(streams.contains(stream));
                if (gate1082.accept()) return false;
            }
        }
        return probes[17] != 0;
    }

    private boolean hit(Block cell) {
        for (var entity : ProjectileContact.inBlock(this, cell, shape[3])) {
            if (!(entity instanceof LivingEntity living) || !Wilds.hostile(this, living)) continue;
            if (isRemoved()) return true;
            if (DamageHandler.damageEntityConfirmed(living, number("damage", BloodTuning.Rule_LavaThrow_number_damage_Default, BloodTuning.Rule_LavaThrow_number_damage_Min, BloodTuning.Rule_LavaThrow_number_damage_Max), this)) {
                boolean removed = isRemoved();
                var decision602 = BloodGate.LavaThrow_hit_decision1.observe(removed);
                if (decision602.probe == 2) decision602 = decision602.observe(Wilds.hostile(this, living));
                boolean hostile = decision602.accept();
                int fuel = hostile ? Wilds.ticks(this, "fire-ticks", BloodTuning.Wilds_LavaThrow_FireTicks) : 0;
                int burn = BloodRules.volcano_ignite(removed, hostile, fuel);
                if (burn > 0) FireDamageTimer.ignite(this, living, burn);
                return true;
            }
        }
        return false;
    }

    @Override public void handleCollision(Collision collision) {
        var gate1083 = BloodGate.LavaThrow_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate1083.probe == 2) gate1083 = gate1083.observe(collision.getLocationFirst() == null);
        if (gate1083.accept()) return;
        for (Stream stream : List.copyOf(streams)) {
            var gate1084 = BloodGate.LavaThrow_handleCollision_gate2.observe(BlockSource.loaded(stream.point));
            if (gate1084.probe == 2) gate1084 = gate1084.observe(center(stream.point.getBlock()).equals(collision.getLocationFirst()));
            if (gate1084.accept()) {
                finish(stream);
                return;
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        streams.clear();
        spent.clear();
        clearWakes();
        closeSalvo();
    }

    private void clearWakes() {
        // Only flying layers end here. Each borrowed source keeps its own recovery timer.
        var ending = List.copyOf(wakes.values());
        wakes.clear();
        for (TempBlock layer : ending) EarthLayers.retire(layer);
    }

    private boolean visible(Stream stream) {
        if (!BlockSource.loaded(stream.point)) return false;
        TempBlock head = wakes.get(stream.point.getBlock());
        return head != null && head.isExposed();
    }

    @Override public boolean isCollidable() {
        var policy = BloodGate.LavaThrow_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> streams != null;
                case 2 -> isRemoved();
                case 3 -> streams.stream().anyMatch(this::visible);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.LavaThrow.getCollisionRadius; }
    @Override public List<Location> getLocations() {
        return streams == null ? List.of() : streams.stream().filter(this::visible).map(s -> center(s.point.getBlock())).toList();
    }
    @Override public Location getLocation() { return getLocations().stream().findFirst().orElse(null); }
    @Override public Block getSourceBlock() { return pool; }
    @Override public ElementalPart elementAt(Location at) { return isCollidable() ? SHOT : ElementalPart.NONE; }
    @Override public String getName() { return "LavaThrow"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.LavaThrow.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LavaThrow.isSneakAbility; }
}
