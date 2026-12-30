package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Arrays;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.BlastFurnace;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.block.Smoker;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Selected workstations stay in place. Only their remaining fuel time is exchanged. */
public final class HeatRelay extends HeatTechnique {
    private static final int CAP = BloodTuning.Constant_HeatRelay_CAP;
    private final double range;
    private final int selection;
    private final int charge;
    private final int limit;
    private Stove source;
    private Stove destination;
    private long channel;
    private final double[] travel = new double[4];

    public HeatRelay(Player player) {
        super(player);
        double reach = Wilds.number(this, "range", BloodTuning.Wilds_HeatRelay_Range);
        selection = Wilds.ticks(this, "selection", BloodTuning.Wilds_HeatRelay_Selection);
        charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_HeatRelay_Charge);
        limit = Wilds.ticks(this, "energy", BloodTuning.Wilds_HeatRelay_Energy);
        double[] targeting = new double[2];
        range = BloodRules.finalchiread_targeting(reach, true, limit, targeting);
        CastChecks.open(this, () -> {
            source = aimed();
            var effectGate230 = BloodGate.HeatRelay_HeatRelay_effect1.observe(source != null);
            if (effectGate230.probe == 2) effectGate230 = effectGate230.observe(targeting[0] != 0);
            if (effectGate230.probe == 3) effectGate230 = effectGate230.observe(burning());
            if (effectGate230.accept()) start(false);
        });
    }

    private record Stove(Block cell, BlockData expected) {
        Location center() { return cell.getLocation().add(.5, .5, .5); }

        Furnace read() {
            if (!BlockSource.loaded(center()) || !expected.equals(cell.getBlockData()) || TempBlock.ownsForEdit(cell)
                    || !(cell.getState() instanceof Furnace stove) || stove.isLocked()
                    || stove.getBurnTime() < 0 || stove.getBurnTime() > CAP) return null;
            return stove;
        }
    }

    private Stove aimed() {
        Block block = BlockSource.aimed(player, range);
        var gate1332 = BloodGate.HeatRelay_aimed_gate1.observe(block == null);
        if (gate1332.probe == 2) gate1332 = gate1332.observe(HeatInputs.inventoryReady(player));
        if (gate1332.probe == 3) gate1332 = gate1332.observe(CastChecks.permitted(this, block.getLocation()));
        if (gate1332.accept()) return null;
        Stove candidate = new Stove(block, block.getBlockData());
        return candidate.read() != null ? candidate : null;
    }

    /** Test only the space between solid faces, including when two furnaces share a face. */
    private static boolean clear(Location start, Location end, boolean fromStove) {
        return clear(start, end, fromStove, Double.POSITIVE_INFINITY);
    }

    private static boolean clear(Location start, Location end, boolean fromStove, double range) {
        Vector ray = end.toVector().subtract(start.toVector());
        double[] span = new double[5];
        int action = BloodRules.charge_relay_ray(ray.getX(), ray.getY(), ray.getZ(), fromStove, range, span);
        if (action <= 0) return action == 0;
        ray.setX(span[0]).setY(span[1]).setZ(span[2]);
        return BlockSource.clearAim(start.clone().add(ray.clone().multiply(span[3])), ray, span[4], null);
    }

    private boolean reachable(Stove stove) {
        if (!CastChecks.permitted(this, stove.center())) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        return clear(eye, stove.center(), false, range);
    }

    private boolean burning() {
        Furnace furnace = reachable(source) ? source.read() : null;
        var decision714 = BloodGate.HeatRelay_burning_decision1.observe(furnace != null);
        if (decision714.probe == 2) decision714 = decision714.observe(furnace.getBurnTime() > 0);
        return decision714.accept();
    }

    boolean selectDestination(Block clicked) {
        var decision715 = BloodGate.HeatRelay_selectDestination_decision1.observe(destination != null);
        if (decision715.probe == 2) decision715 = decision715.observe(BloodRules.torches_relay(getRunningTicks(), false, selection, channel, charge, travel) < 0);
        if (decision715.probe == 3) decision715 = decision715.observe(CastChecks.maintain(this, true));
        if (decision715.probe == 4) decision715 = decision715.observe(burning());
        if (decision715.accept()) return false;
        Stove aimed = aimed();
        var gate1333 = BloodGate.HeatRelay_selectDestination_gate1.observe(aimed == null);
        if (gate1333.probe == 2) gate1333 = gate1333.observe(clicked != null);
        if (gate1333.probe == 3) gate1333 = gate1333.observe(clicked.equals(aimed.cell()));
        if (gate1333.probe == 4) gate1333 = gate1333.observe(aimed.cell().equals(source.cell()));
        if (gate1333.probe == 5) gate1333 = gate1333.observe(reachable(aimed));
        if (gate1333.probe == 6) gate1333 = gate1333.observe(clear(source.center(), aimed.center(), true, range));
        if (gate1333.accept()) return false;
        destination = aimed;
        channel = getRunningTicks();
        return true;
    }

    @Override public void progress() {
        var gate1334 = BloodGate.HeatRelay_progress_gate1.observe(CastChecks.maintain(this, true));
        if (gate1334.probe == 2) gate1334 = gate1334.observe(HeatInputs.inventoryReady(player));
        if (gate1334.probe == 3) gate1334 = gate1334.observe(burning());
        if (gate1334.accept()) {
            remove();
            return;
        }
        var gate1335 = BloodGate.HeatRelay_progress_gate2.observe(destination != null);
        if (gate1335.probe == 2) gate1335 = gate1335.observe(reachable(destination));
        if (gate1335.probe == 3) gate1335 = gate1335.observe(destination.read() == null);
        if (gate1335.probe == 4) gate1335 = gate1335.observe(clear(source.center(), destination.center(), true));
        if (gate1335.accept()) {
            remove();
            return;
        }
        Vector delta = destination == null ? new Vector() : destination.center().subtract(source.center()).toVector();
        int phase = BloodRules.charge_relay(getRunningTicks(), destination != null, selection, channel, charge,
                delta.getX(), delta.getY(), delta.getZ(), travel);
        if (phase < 0) { remove(); return; }
        if (phase == 0) return;
        if (phase == 1) {
            Location at = source.center().add(0, .6, 0);
            player.spawnParticle(flame(), at, 2, .15, .1, .15, .005);
            return;
        }
        if (phase < 4) {
            Location at = source.center().add(0, .64, 0).add(travel[1], travel[2], travel[3]);
            ember(at);
            var effectGate231 = BloodGate.HeatRelay_progress_effect1.observe(phase == 3);
            if (effectGate231.probe == 2) effectGate231 = effectGate231.observe(isRemoved());
            if (effectGate231.accept()) at.getWorld().spawnParticle(flame(), at, 2, .06, .06, .06, 0);
            return;
        }
        int moved = transfer();
        if (moved > 0) {
            Location at = destination.center();
            playFirebendingParticles(at.clone().add(0, .55, 0), 6, .15, .12, .15);
            at.getWorld().playSound(at, Sound.BLOCK_FIRE_AMBIENT, .4f, 1.1f);
            ChatUtil.sendActionBar("Transferred " + moved + " heat ticks.", player);
        }
        remove();
    }

    private record Fuel(int ticks, boolean fast, ItemStack[] contents) {
        static Fuel sample(Furnace stove) {
            return new Fuel(stove.getBurnTime(), stove instanceof BlastFurnace || stove instanceof Smoker,
                    stove.getSnapshotInventory().getContents());
        }

        boolean matches(Furnace stove) {
            var policy = BloodGate.HeatRelay_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> stove != null;
                    case 2 -> stove.getBurnTime() == ticks;
                    case 3 -> Arrays.equals(contents, stove.getSnapshotInventory().getContents());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean installed(Stove stove, int expectedTicks) {
            // A successful setBurnTime may also change LIT. Check the live tile, not the pre-transfer block data.
            return BlockSource.loaded(stove.center()) && stove.cell().getType() == stove.expected().getMaterial()
                    && stove.cell().getState() instanceof Furnace current && current.getBurnTime() == expectedTicks
                    && Arrays.equals(contents, current.getSnapshotInventory().getContents());
        }
    }

    private int transfer() {
        Furnace first = source.read(), second = destination.read();
        if (first == null || second == null) return 0;
        Fuel from = Fuel.sample(first), to = Fuel.sample(second);
        int[] balances = new int[2];
        int energy = BloodRules.finalchiread_transfer(from.ticks, from.fast, to.ticks, to.fast, CAP, limit, balances);
        var gate1336 = BloodGate.HeatRelay_transfer_gate1.observe(energy <= 0);
        if (gate1336.probe == 2) gate1336 = gate1336.observe(commit());
        if (gate1336.probe == 3) gate1336 = gate1336.observe(HeatInputs.inventoryReady(player));
        if (gate1336.probe == 4) gate1336 = gate1336.observe(reachable(source));
        if (gate1336.probe == 5) gate1336 = gate1336.observe(reachable(destination));
        if (gate1336.probe == 6) gate1336 = gate1336.observe(clear(source.center(), destination.center(), true));
        if (gate1336.accept()) return 0;

        int debit = balances[0], credit = balances[1];
        // Re-read after the start/payment and region callbacks. Write only fresh, local tile snapshots.
        first = source.read();
        var gate1337 = BloodGate.HeatRelay_transfer_gate2.observe(from.matches(first));
        if (gate1337.probe == 2) gate1337 = gate1337.observe(to.matches(destination.read()));
        if (gate1337.accept()) return 0;
        boolean triedCredit = false;
        boolean complete = false;
        try {
            first.setBurnTime((short) debit);
            var gate1338 = BloodGate.HeatRelay_transfer_gate3.observe(first.update(false, false));
            if (gate1338.probe == 2) gate1338 = gate1338.observe(from.installed(source, debit));
            if (gate1338.accept()) return 0;
            second = destination.read();
            if (!to.matches(second)) return 0;
            triedCredit = true;
            second.setBurnTime((short) credit);
            var decision716 = BloodGate.HeatRelay_transfer_decision1.observe(second.update(false, false));
            if (decision716.probe == 2) decision716 = decision716.observe(to.installed(destination, credit));
            complete = decision716.accept();
            return complete ? energy : 0;
        } finally {
            // If credit ownership is uncertain, retain the debit rather than minting fuel.
            var liveBranch462 = BloodGate.HeatRelay_transfer_branch1.observe(complete);
            if (liveBranch462.probe == 2) liveBranch462 = liveBranch462.observe(triedCredit);
            if (liveBranch462.probe == 3) liveBranch462 = liveBranch462.observe(restore(destination, to.ticks, credit));
            if (liveBranch462.accept()) restore(source, from.ticks, debit);
        }
    }

    private static boolean restore(Stove stove, int before, int installed) {
        if (!BlockSource.loaded(stove.center()) || stove.cell().getType() != stove.expected().getMaterial()
                || !(stove.cell().getState() instanceof Furnace current)) return false;
        int action = BloodRules.charge_refund(current.getBurnTime(), before, installed);
        if (action < 2) return action == 1;
        current.setBurnTime((short) before);
        return current.update(false, false);
    }

    @Override public Location getLocation() { return source == null ? super.getLocation() : source.center(); }
    @Override public String getName() { return "HeatRelay"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, BloodTuning.Wilds_HeatRelay_Cooldown); }
}
