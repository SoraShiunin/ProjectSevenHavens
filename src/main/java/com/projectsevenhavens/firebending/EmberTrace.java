package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A short, fixed line of separately timed ground flares. Never places fire or sets a victim alight. */
public final class EmberTrace extends FlameCast implements HeldTechnique {
    private record Cell(Block floor, BlockData data, Location feet) {}
    private final List<Cell> path = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();
    private int charge, count, delay, interval, next, slot;
    private double height, range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private final long[] ignitionClock = new long[1];
    private final double[] shape = new double[8];
    private EffectTravel.Flight ember;
    private boolean flaring;

    public EmberTrace(Player player) {
        super(player);
        charge = (int) number("charge", BloodTuning.Rule_EmberTrace_number_charge_Default, BloodTuning.Rule_EmberTrace_number_charge_Min, BloodTuning.Rule_EmberTrace_number_charge_Max);
        count = (int) number("cells", BloodTuning.Rule_EmberTrace_number_cells_Default, BloodTuning.Rule_EmberTrace_number_cells_Min, BloodTuning.Rule_EmberTrace_number_cells_Max);
        delay = (int) number("delay", BloodTuning.Rule_EmberTrace_number_delay_Default, BloodTuning.Rule_EmberTrace_number_delay_Min, BloodTuning.Rule_EmberTrace_number_delay_Max);
        interval = (int) number("interval", BloodTuning.Rule_EmberTrace_number_interval_Default, BloodTuning.Rule_EmberTrace_number_interval_Min, BloodTuning.Rule_EmberTrace_number_interval_Max);
        height = number("height", BloodTuning.Rule_EmberTrace_number_height_Default, BloodTuning.Rule_EmberTrace_number_height_Min, BloodTuning.Rule_EmberTrace_number_height_Max);
        range = number("range", BloodTuning.Rule_EmberTrace_number_range_Default, BloodTuning.Rule_EmberTrace_number_range_Min, BloodTuning.Rule_EmberTrace_number_range_Max);
        damage = number("damage", BloodTuning.Rule_EmberTrace_number_damage_Default, BloodTuning.Rule_EmberTrace_number_damage_Min, BloodTuning.Rule_EmberTrace_number_damage_Max);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EmberTrace_Cooldown);
        if (bPlayer != null) slot = bPlayer.getCurrentSlot() + 1;
        begin(true, () -> SurfaceMark.grounded(player) && permitted(player.getLocation()));
    }

    @Override public boolean holding() { return !paid; }

    private boolean legal(Cell cell) {
        Location feet = cell.feet();
        var decision640 = BloodGate.EmberTrace_legal_decision1.observe(CastChecks.permitted(this, cell.floor().getLocation()));
        if (decision640.probe == 2) decision640 = decision640.observe(dryFloor(cell.floor()));
        if (decision640.probe == 3) decision640 = decision640.observe(cell.floor().getBlockData().equals(cell.data()));
        if (decision640.probe == 4) decision640 = decision640.observe(Math.abs(GeneralMethods.collisionTop(cell.floor(), feet) - feet.getY()) < shape[0]);
        if (decision640.probe == 5) decision640 = decision640.observe(open(feet.clone().add(0, shape[1], 0)));
        if (decision640.probe == 6) decision640 = decision640.observe(open(feet.clone().add(0, shape[2], 0)));
        return decision640.accept();
    }

    private boolean contiguous(int index) {
        Cell cell = path.get(index);
        if (!legal(cell)) return false;
        if (index == 0) return true;
        Location before = path.get(index - 1).feet().clone().add(0, shape[3], 0);
        return clear(before, cell.feet().clone().add(0, shape[3], 0));
    }

    @Override public void punch() {
        var decision641 = BloodGate.EmberTrace_punch_decision1.observe(paid);
        if (decision641.probe == 2) decision641 = decision641.observe(player.isSneaking());
        boolean held = decision641.accept();
        var liveBranch425 = BloodGate.EmberTrace_punch_branch1.observe(BloodRules.finalcoal_prepare(paid, held, held ? getRunningTicks() : 0, charge, height, shape));
        if (liveBranch425.probe == 2) liveBranch425 = liveBranch425.observe(SurfaceMark.grounded(player));
        if (liveBranch425.probe == 3) liveBranch425 = liveBranch425.observe(CastChecks.maintain(this, true));
        if (liveBranch425.accept()) return;
        SurfaceMark mark = SurfaceMark.aim(this, range);
        var gate1167 = BloodGate.EmberTrace_punch_gate1.observe(mark == null);
        if (gate1167.probe == 2) gate1167 = gate1167.observe(mark.face() != BlockFace.UP);
        if (gate1167.accept()) return;
        Vector heading = CastChecks.horizontal(player);
        double[] offsets = new double[2 * count];
        int cells = BloodRules.fire_trace(heading.getX(), heading.getZ(), offsets);
        path.clear();
        for (int i = 0; i < cells; i++) {
            Location base = mark.block().getLocation().add(offsets[2 * i], 0, offsets[2 * i + 1]);
            if (!CastChecks.permitted(this, base)) break;
            Block floor = base.getBlock();
            path.add(new Cell(floor, floor.getBlockData(), base.add(0, 1, 0)));
            if (!contiguous(i)) { path.removeLast(); break; }
        }
        if (path.isEmpty()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!SurfaceMark.clear(this, eye, path.getFirst().feet().clone().add(0, shape[3], 0))) return;
        if (!pay()) { remove(); return; }
        ember = new EffectTravel.Flight(eye, shape[4]);
        at = eye;
        bPlayer.addCooldown(this);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            at.getWorld().playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, .28f, 1.65f);
    }

    private void warnCells() {
        for (int i = next; i < path.size(); i++) {
            if (!contiguous(i)) { path.subList(i, path.size()).clear(); break; }
            playFirebendingParticles(path.get(i).feet().clone().add(0, .07, 0), 3, .24, .01, .24, .001);
        }
    }

    private void flare(Cell cell) {
        at = cell.feet().clone().add(0, shape[6], 0);
        var gate1168 = BloodGate.EmberTrace_flare_gate1.observe(reactAt(at, ElementalPart.FLAME));
        if (gate1168.probe == 2) gate1168 = gate1168.observe(isRemoved());
        if (gate1168.accept()) { remove(); return; }
        playFirebendingParticles(at, 16, .26, shape[7], .26, .015);
        playFirebendingSound(at);
        BoundingBox volume = BoundingBox.of(at, shape[5], shape[6], shape[5]);
        double[] axis = new double[1];
        candidates: for (var candidate : at.getWorld().getNearbyEntities(volume, GeneralMethods.getContactFilter(this))) {
            if (isRemoved()) return;
            if (!(candidate instanceof LivingEntity target) || hit.contains(target.getUniqueId())) continue;
            BoundingBox body = target.getBoundingBox();
            int steps = BloodRules.heatwave_field(false, 0, 0, 0,
                    body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(),
                    volume.getMinX(), volume.getMinY(), volume.getMinZ(), volume.getMaxX(), volume.getMaxY(), volume.getMaxZ(), axis);
            for (; steps != 0; steps >>>= 4) {
                switch (steps & 15) {
                    case BloodRules.HEATWAVE_OP_REACH -> { if (!reachable(at, target)) continue candidates; }
                    case BloodRules.HEATWAVE_OP_DAMAGE -> {
                        if (!DamageHandler.damageEntityConfirmed(target, damage, this)) continue candidates;
                    }
                    case BloodRules.HEATWAVE_OP_CLAIM -> hit.add(target.getUniqueId());
                }
            }
        }
    }

    @Override public void progress() {
        var gate1169 = BloodGate.EmberTrace_progress_gate1.observe(CastChecks.maintain(this, !paid));
        if (gate1169.probe == 2) gate1169 = gate1169.observe(CastChecks.bound(this, slot));
        if (gate1169.probe == 3) gate1169 = gate1169.observe(at.getWorld() != player.getWorld());
        if (gate1169.accept()) {
            remove(); return;
        }
        int phase = BloodRules.embers_trace(getRunningTicks(), paid, charge, ember != null, ignitionClock[0], next, path.size());
        if (phase < 0) { remove(); return; }
        if (!paid) {
            var gate1170 = BloodGate.EmberTrace_progress_gate2.observe(player.isSneaking());
            if (gate1170.probe == 2) gate1170 = gate1170.observe(SurfaceMark.grounded(player));
            if (gate1170.accept()) { remove(); return; }
            at = player.getLocation();
            var effectGate203 = BloodGate.EmberTrace_progress_effect1.observe(phase > 0);
            if (effectGate203.probe == 2) effectGate203 = effectGate203.observe(permitted(at));
            if (effectGate203.accept())
                playFirebendingParticles(at.clone().add(0, .12, 0), phase, .2, .02, .2);
            return;
        }
        if (phase == 5) {
            var gate1171 = BloodGate.EmberTrace_progress_gate3.observe(contiguous(0));
            if (gate1171.probe == 2) gate1171 = gate1171.observe(ember.advance(this, path.getFirst().feet().clone().add(0, shape[3], 0)));
            if (gate1171.accept()) { remove(); return; }
            at = ember.head();
            playFirebendingParticles(at, 4, .055, .055, .055, .005);
            if (!ember.arrived()) return;
            ember = null;
            BloodRules.finalcoal_schedule(phase, getRunningTicks(), delay, interval, next, path.size(), ignitionClock);
            warnCells();
            return;
        }
        if (phase == 6) {
            if (!contiguous(next)) { remove(); return; }
            flaring = true;
            try { flare(path.get(next++)); } finally { flaring = false; }
        } else if (phase == 7) warnCells();
        if (BloodRules.finalcoal_schedule(phase, 0, delay, interval, next, path.size(), ignitionClock)) remove();
    }

    @Override public String getName() { return "EmberTrace"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public ElementalPart elementAt(Location point) { return flaring ? ElementalPart.FLAME : ElementalPart.NONE; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.EmberTrace.consumesSustainedStamina; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.EmberTrace.isIgniteAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EmberTrace.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EmberTrace.isSneakAbility; }
}
