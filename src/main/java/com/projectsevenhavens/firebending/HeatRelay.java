package com.projectsevenhavens.firebending;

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
    private static final int CAP = 32000;
    private final double range;
    private final int selection;
    private final int charge;
    private final int limit;
    private Stove source;
    private Stove destination;
    private long channel;

    public HeatRelay(Player player) {
        super(player);
        range = Math.clamp(Wilds.number(this, "range", 8), 0, 24);
        selection = Wilds.ticks(this, "selection", 160);
        charge = Wilds.ticks(this, "charge", 20);
        limit = Wilds.ticks(this, "energy", 400);
        CastChecks.open(this, () -> {
            source = aimed();
            if (source != null && limit > 0 && burning()) start(false);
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
        if (block == null || !HeatInputs.inventoryReady(player) || !CastChecks.permitted(this, block.getLocation())) return null;
        Stove candidate = new Stove(block, block.getBlockData());
        return candidate.read() != null ? candidate : null;
    }

    /** Test only the space between solid faces, including when two furnaces share a face. */
    private static boolean clear(Location start, Location end, boolean fromStove) {
        Vector ray = end.toVector().subtract(start.toVector());
        double length = ray.length();
        if (length < .001) return false;
        ray.normalize();
        double edge = .501 / Math.max(Math.abs(ray.getX()), Math.max(Math.abs(ray.getY()), Math.abs(ray.getZ())));
        double offset = fromStove ? edge : 0;
        return length <= edge + offset
                || BlockSource.clearAim(start.clone().add(ray.clone().multiply(offset)), ray, length - edge - offset, null);
    }

    private boolean reachable(Stove stove) {
        if (!CastChecks.permitted(this, stove.center())) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        return eye.distanceSquared(stove.center()) <= range * range && clear(eye, stove.center(), false);
    }

    private boolean burning() {
        Furnace furnace = reachable(source) ? source.read() : null;
        return furnace != null && furnace.getBurnTime() > 0;
    }

    boolean selectDestination(Block clicked) {
        if (destination != null || getRunningTicks() > selection || !CastChecks.maintain(this, true) || !burning()) return false;
        Stove aimed = aimed();
        if (aimed == null || clicked != null && !clicked.equals(aimed.cell()) || aimed.cell().equals(source.cell()) || !reachable(aimed)
                || source.center().distanceSquared(aimed.center()) > range * range
                || !clear(source.center(), aimed.center(), true)) return false;
        destination = aimed;
        channel = getRunningTicks();
        return true;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true) || !HeatInputs.inventoryReady(player) || !burning()) {
            remove();
            return;
        }
        if (destination == null) {
            if (getRunningTicks() > selection) remove();
            else if (getRunningTicks() % 8 == 0) {
                Location at = source.center().add(0, .6, 0);
                player.spawnParticle(flame(), at, 2, .15, .1, .15, .005);
            }
            return;
        }
        if (!reachable(destination) || destination.read() == null || !clear(source.center(), destination.center(), true)) {
            remove();
            return;
        }
        long elapsed = getRunningTicks() - channel;
        if (elapsed < charge) {
            Location at = source.center().add(0, .64, 0).add(
                    destination.center().subtract(source.center()).toVector().multiply(elapsed / (double) charge));
            ember(at);
            if (elapsed % 4 == 0 && !isRemoved()) at.getWorld().spawnParticle(flame(), at, 2, .06, .06, .06, 0);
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

    private record Fuel(int ticks, int rate, ItemStack[] contents) {
        static Fuel sample(Furnace stove) {
            return new Fuel(stove.getBurnTime(), stove instanceof BlastFurnace || stove instanceof Smoker ? 2 : 1,
                    stove.getSnapshotInventory().getContents());
        }

        boolean matches(Furnace stove) {
            return stove != null && stove.getBurnTime() == ticks
                    && Arrays.equals(contents, stove.getSnapshotInventory().getContents());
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
        int energy = Math.min(limit, Math.min(from.ticks * from.rate, (CAP - to.ticks) * to.rate));
        // A fast furnace's tick is worth two ordinary ticks. Never round up either side.
        energy -= energy % Math.max(from.rate, to.rate);
        if (energy <= 0 || !commit() || !HeatInputs.inventoryReady(player)
                || !reachable(source) || !reachable(destination) || !clear(source.center(), destination.center(), true)) return 0;

        int debit = from.ticks - energy / from.rate;
        int credit = to.ticks + energy / to.rate;
        // Re-read after the start/payment and region callbacks. Write only fresh, local tile snapshots.
        first = source.read();
        if (!from.matches(first) || !to.matches(destination.read())) return 0;
        boolean triedCredit = false;
        boolean complete = false;
        try {
            first.setBurnTime((short) debit);
            if (!first.update(false, false) || !from.installed(source, debit)) return 0;
            second = destination.read();
            if (!to.matches(second)) return 0;
            triedCredit = true;
            second.setBurnTime((short) credit);
            complete = second.update(false, false) && to.installed(destination, credit);
            return complete ? energy : 0;
        } finally {
            // If credit ownership is uncertain, retain the debit rather than minting fuel.
            if (!complete && (!triedCredit || restore(destination, to.ticks, credit))) restore(source, from.ticks, debit);
        }
    }

    private static boolean restore(Stove stove, int before, int installed) {
        if (!BlockSource.loaded(stove.center()) || stove.cell().getType() != stove.expected().getMaterial()
                || !(stove.cell().getState() instanceof Furnace current)) return false;
        if (current.getBurnTime() == before) return true;
        if (current.getBurnTime() != installed) return false;
        current.setBurnTime((short) before);
        return current.update(false, false);
    }

    @Override public Location getLocation() { return source == null ? super.getLocation() : source.center(); }
    @Override public String getName() { return "HeatRelay"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
}
