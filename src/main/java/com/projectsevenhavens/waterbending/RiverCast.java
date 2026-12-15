package com.projectsevenhavens.waterbending;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

/** One validated draw. The head leaves the intake before any steering or contact. */
abstract class RiverCast extends WaterAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    static final BlockData WATER = Material.WATER.createBlockData();

    Location head;
    Location origin;
    double initialHealth;
    boolean paid;
    private Selection intake;
    private TempBlock lifted;
    private boolean cooled, returning;
    private int slot;

    RiverCast(Player player) { super(player); }

    final void begin(int units, double reach, boolean plants, boolean bottles) {
        WaterControl flow = getAbility(player, WaterControl.class);
        if (bPlayer == null || !ready() || getAbilities(getClass()).size() >= 128
                || hasAbility(player, Stream.class) || hasAbility(player, Whip.class)
                || flow != null && (this instanceof WaterControl || flow.controlling())
                || !OPENING.add(player.getUniqueId())) return;
        try {
            slot = player.getInventory().getHeldItemSlot();
            if (!mayStart()) return;
            boolean carried = bottles && WaterReturn.hasPortableWater(player);
            Block source = null;
            // The one-block moves take a carried draw first. The river prefers its reservoir.
            if (this instanceof ComboAbility || !carried) {
                source = BlockSource.recentWater(player, reach, plants);
                if (this instanceof WaterControl) {
                    Block marked = RiverInputs.markedSource(player, reach);
                    if (marked != null && (source == null || !suitable(source))) source = marked;
                }
                source = WaterSourceVolume.followUp(this, source, reach, units,
                        cell -> suitable(cell) && lift(cell) != null);
            }
            if (source == null) {
                if (!carried) { WaterSourceVolume.missingSource(this, reach); return; }
                head = GeneralMethods.pointAhead(player, .85);
                if (!clearBottle()) return;
                origin = player.getEyeLocation();
            } else {
                if (!suitable(source)) { WaterSourceVolume.missingSource(this, reach); return; }
                if (!WaterSourceVolume.canSelect(this, source, units)) return;
                intake = Selection.capture(source);
                head = lift(source);
                if (head == null) return;
                origin = source.getLocation().add(.5, .5, .5);
            }
            initialHealth = player.getHealth();
            configure(source == null ? Material.WATER : intake.data().getMaterial());
            if (isRemoved()) return;
            start(false);
            if (source == null) {
                if (!CastChecks.active(this) || !mayStart()) { remove(); return; }
                paid = clearBottle() && WaterSourceVolume.selectPortable(this)
                        && WaterSourceVolume.usePortable(this, () -> clearBottle() && pay());
            } else if (validDraw(reach) && head.equals(lift(source))) {
                if (this instanceof Stream stream) {
                    stream.beginDraw();
                    return;
                }
                draw(units);
            }
            if (!paid || !CastChecks.active(this)) { remove(); return; }
            if (source != null && !showLift(source)) { remove(); return; }
            playWaterbendingSound(head);
        } catch (RuntimeException failure) {
            remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean ready() {
        return this instanceof ComboAbility || player.isSneaking();
    }

    final boolean validDraw(double reach) {
        Block source = getSourceBlock();
        return source != null && CastChecks.active(this) && mayStart()
                && CastChecks.permitted(this, source.getLocation()) && intake.matches(source)
                && suitable(source) && inSight(source, reach);
    }

    final void draw(int units) {
        Block source = intake.source();
        boolean finite = WaterSourceVolume.isFinite(this, source);
        paid = WaterSourceVolume.draw(this, source, units,
                () -> (finite || intake.matches(source)) && open(head)
                        && (this instanceof Stream || open(firstCell(source))) && pay());
    }

    private boolean mayStart() {
        return !isRemoved() && ready() && player.getInventory().getHeldItemSlot() == slot
                && bPlayer.canBendWithWeapons(getElement())
                && (this instanceof ComboAbility ? bPlayer.canBendIgnoreBinds(this) : bPlayer.canBend(this))
                && !isRemoved() && BendingPlayer.getBendingPlayer(player) == bPlayer;
    }

    private boolean pay() {
        if (!CastChecks.active(this) || !mayStart() || !Stamina.spend(this, false) || !CastChecks.active(this)) return false;
        ChatUtil.castStarted(this);
        return true;
    }

    private boolean clearBottle() {
        Location eye = GeneralMethods.getBendingEye(player);
        return eye.getWorld() == head.getWorld() && eye.distanceSquared(head) <= 1
                && open(head) && head.getBlock().getType().isAir()
                && SourceExit.clear(this, eye, head, .05) && !AirShield.blocksAttack(this, eye, head);
    }

    private boolean inSight(Block source, double reach) {
        return source.equals(BlockSource.aimed(player, reach))
                || DynamicSources.visible(GeneralMethods.getBendingEye(player), source, reach);
    }

    private Location lift(Block source) {
        var exit = SourceExit.lift(this, source, null, GeneralMethods.getBendingEye(player), .05, .05);
        return exit != null && open(exit) && !AirShield.blocksAttack(this, source.getLocation().add(.5, .5, .5), exit)
                ? exit : null;
    }

    // Whip and WaterControl launch straight from the source. Bridge the first exposed
    // cell until their own moving block takes over, without adding a trip to the hand.
    private Location firstCell(Block source) {
        return head.getBlockY() > source.getY() + 1 ? source.getLocation().add(.5, 1.5, .5) : head;
    }

    private boolean showLift(Block source) {
        Location first = firstCell(source);
        if (!open(first)) return false;
        if (first.getBlock().getType() == Material.WATER) return true;
        lifted = new TempBlock(first.getBlock(), WATER, this).surface(ElementalPart.HELD_WATER, layer -> remove());
        return lifted.isExposed() && !isRemoved();
    }

    final boolean leaveSource() {
        if (lifted == null) return true;
        boolean present = lifted.isExposed() && CastChecks.permitted(this, lifted.getLocation());
        WaterSourceVolume.releaseLayer(lifted);
        lifted = null;
        return present && !isRemoved();
    }

    boolean suitable(Block source) { return isSource(player, source); }
    abstract void configure(Material source);
    abstract void clearCells();

    /** Never borrow another cast's surface or a block awaiting recovery. */
    final boolean open(Location at) {
        if (!CastChecks.permitted(this, at)) return false;
        Block block = at.getBlock();
        return (block.getType().isAir() || block.getType() == Material.WATER
                || BlockSource.groundCover(block.getType()) && block.isPassable())
                && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block);
    }

    final boolean clearStep(Location from, Location to, java.util.function.Predicate<Block> own) {
        Vector step = to.toVector().subtract(from.toVector());
        return CastChecks.permitted(this, to) && AirMovementRoute.permitted(this, from, step)
                && !GeneralMethods.checkDiagonalWall(from, step)
                && WaterSpout.clearProjectilePath(from, step, .04, own)
                && !AirShield.blocksAttack(this, from, to) && !isRemoved();
    }

    final boolean maintain() {
        return paid && CastChecks.maintain(this, !(this instanceof ComboAbility))
                && (this instanceof ComboAbility || player.getInventory().getHeldItemSlot() == slot)
                && bPlayer.canBendWithWeapons(getElement()) && CastChecks.permitted(this, head);
    }

    /** Return one surviving portion before releasing its last visible cell. */
    final void recall(TempBlock end) {
        if (!paid || returning || end == null || !end.isExposed() || end.getAbility().orElse(null) != this
                || end.getBlock().getType() != Material.WATER || !CastChecks.active(this)) return;
        returning = true;
        if (intake == null) {
            WaterSourceVolume.recover(this, () -> CastChecks.permitted(this, end.getLocation())
                    && end.isExposed() && end.getBlock().getType() == Material.WATER);
        } else if (this instanceof Stream) {
            WaterSourceVolume.recallSurge(this, intake, false, end.getLocation());
        }
    }

    final void cooldown() {
        if (!paid || cooled) return;
        cooled = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public final void remove() {
        if (player == null || isRemoved()) return;
        WaterSourceVolume.releasePortable(this);
        try {
            super.remove();
        } finally {
            WaterSourceVolume.releaseLayer(lifted);
            lifted = null;
            clearCells();
            cooldown();
        }
    }

    @Override public boolean consumesSustainedStamina() { return paid && !cooled; }
    @Override public boolean isCollidable() { return paid && !cooled; }
    @Override public double getCollisionRadius() { return .5; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public Block getSourceBlock() { return intake == null ? null : intake.source(); }
    @Override public Location getLocation() { return head == null ? null : head.clone(); }
}
