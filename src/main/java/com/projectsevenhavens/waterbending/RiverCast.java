package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private static final double[] DRAW = new double[7];
    static { BloodRules.finalingress_channel(DRAW); }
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
        if (bPlayer == null || !BloodRules.tide_river(this instanceof ComboAbility, player.isSneaking(),
                getAbilities(getClass()).size(), hasAbility(player, Stream.class), hasAbility(player, Whip.class),
                flow != null, flow != null && flow.controlling(), this instanceof WaterControl)
                || !OPENING.add(player.getUniqueId())) return;
        try {
            slot = player.getInventory().getHeldItemSlot();
            if (!mayStart()) return;
            var decision1166 = BloodGate.RiverCast_begin_decision1.observe(bottles);
            if (decision1166.probe == 2) decision1166 = decision1166.observe(WaterReturn.hasPortableWater(player));
            boolean carried = decision1166.accept();
            Block source = null;
            // The one-block moves take a carried draw first. The river prefers its reservoir.
            int opening = BloodRules.tidepool_begin(this instanceof ComboAbility, carried, this instanceof WaterControl);
            if (opening != 1) {
                source = BlockSource.recentWater(player, reach, plants);
                if (opening == 5) {
                    Block marked = RiverInputs.markedSource(player, reach);
                    var effectGate469 = BloodGate.RiverCast_begin_effect1.observe(marked != null);
                    if (effectGate469.probe == 2) effectGate469 = effectGate469.observe(source == null);
                    if (effectGate469.probe == 3) effectGate469 = effectGate469.observe(suitable(source));
                    if (effectGate469.accept()) source = marked;
                }
                source = WaterSourceVolume.followUp(this, source, reach, units,
                        cell -> suitable(cell) && lift(cell) != null);
            }
            int drawMode = BloodRules.river_draw(source != null, carried, this instanceof Stream);
            if (drawMode == 0) { WaterSourceVolume.missingSource(this, reach); return; }
            if (drawMode == 1) {
                head = GeneralMethods.pointAhead(player, DRAW[3]);
                if (!clearBottle()) return;
                origin = player.getEyeLocation();
            } else {
                if (!suitable(source)) { WaterSourceVolume.missingSource(this, reach); return; }
                if (!WaterSourceVolume.canSelect(this, source, units)) return;
                intake = Selection.capture(source);
                head = lift(source);
                if (head == null) return;
                origin = source.getLocation().add(DRAW[0], DRAW[0], DRAW[0]);
            }
            initialHealth = player.getHealth();
            configure(source == null ? Material.WATER : intake.data().getMaterial());
            if (isRemoved()) return;
            start(false);
            boolean active = drawMode == 1 ? CastChecks.active(this) : validDraw(reach);
            boolean ready = active && (drawMode == 1 ? mayStart() : head.equals(lift(source)));
            switch (BloodRules.tidepool_draw(drawMode, active, ready)) {
                case 1 -> paid = clearBottle() && WaterSourceVolume.selectPortable(this)
                        && WaterSourceVolume.usePortable(this, () -> clearBottle() && pay());
                case 2 -> { ((Stream) this).beginDraw(); return; }
                case 3 -> draw(units);
                default -> { remove(); return; }
            }
            var gate2450 = BloodGate.RiverCast_begin_gate1.observe(paid);
            if (gate2450.probe == 2) gate2450 = gate2450.observe(CastChecks.active(this));
            if (gate2450.accept()) { remove(); return; }
            var gate2451 = BloodGate.RiverCast_begin_gate2.observe(source != null);
            if (gate2451.probe == 2) gate2451 = gate2451.observe(showLift(source));
            if (gate2451.accept()) { remove(); return; }
            playWaterbendingSound(head);
        } catch (RuntimeException failure) {
            remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean ready() {
        var policy = BloodGate.RiverCast_ready;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> this instanceof ComboAbility;
                case 2 -> player.isSneaking();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean validDraw(double reach) {
        Block source = getSourceBlock();
        var decision1167 = BloodGate.RiverCast_validDraw_decision1.observe(source != null);
        if (decision1167.probe == 2) decision1167 = decision1167.observe(CastChecks.active(this));
        if (decision1167.probe == 3) decision1167 = decision1167.observe(mayStart());
        if (decision1167.probe == 4) decision1167 = decision1167.observe(CastChecks.permitted(this, source.getLocation()));
        if (decision1167.probe == 5) decision1167 = decision1167.observe(intake.matches(source));
        if (decision1167.probe == 6) decision1167 = decision1167.observe(suitable(source));
        if (decision1167.probe == 7) decision1167 = decision1167.observe(inSight(source, reach));
        return decision1167.accept();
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
        var gate2452 = BloodGate.RiverCast_pay_gate1.observe(CastChecks.active(this));
        if (gate2452.probe == 2) gate2452 = gate2452.observe(mayStart());
        if (gate2452.probe == 3) gate2452 = gate2452.observe(Stamina.spend(this, false));
        if (gate2452.probe == 4) gate2452 = gate2452.observe(CastChecks.active(this));
        if (gate2452.accept()) return false;
        ChatUtil.castStarted(this);
        return true;
    }

    private boolean clearBottle() {
        Location eye = GeneralMethods.getBendingEye(player);
        var decision1168 = BloodGate.RiverCast_clearBottle_decision1.observe(eye.getWorld() == head.getWorld());
        if (decision1168.probe == 2) decision1168 = decision1168.observe(eye.distanceSquared(head) <= DRAW[6]);
        if (decision1168.probe == 3) decision1168 = decision1168.observe(open(head));
        if (decision1168.probe == 4) decision1168 = decision1168.observe(head.getBlock().getType().isAir());
        if (decision1168.probe == 5) decision1168 = decision1168.observe(SourceExit.clear(this, eye, head, DRAW[4]));
        if (decision1168.probe == 6) decision1168 = decision1168.observe(AirShield.blocksAttack(this, eye, head));
        return decision1168.accept();
    }

    private boolean inSight(Block source, double reach) {
        var policy = BloodGate.RiverCast_inSight;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> source.equals(BlockSource.aimed(player, reach));
                case 2 -> DynamicSources.visible(GeneralMethods.getBendingEye(player), source, reach);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Location lift(Block source) {
        var exit = SourceExit.lift(this, source, null, GeneralMethods.getBendingEye(player), DRAW[4], DRAW[4]);
        return exit != null && open(exit) && !AirShield.blocksAttack(this, source.getLocation().add(DRAW[0], DRAW[0], DRAW[0]), exit)
                ? exit : null;
    }

    // Whip and WaterControl launch straight from the source. Bridge the first exposed
    // cell until their own moving block takes over, without adding a trip to the hand.
    private Location firstCell(Block source) {
        double[] point = new double[3];
        return BloodRules.tidepool_bridge(head.getBlockY(), source.getX(), source.getY(), source.getZ(), point)
                ? new Location(source.getWorld(), point[0], point[1], point[2]) : head;
    }

    private boolean showLift(Block source) {
        Location first = firstCell(source);
        if (!open(first)) return false;
        if (first.getBlock().getType() == Material.WATER) return true;
        lifted = new TempBlock(first.getBlock(), WATER, this).surface(ElementalPart.HELD_WATER, layer -> remove());
        var decision1169 = BloodGate.RiverCast_showLift_decision1.observe(lifted.isExposed());
        if (decision1169.probe == 2) decision1169 = decision1169.observe(isRemoved());
        return decision1169.accept();
    }

    final boolean leaveSource() {
        if (lifted == null) return true;
        var decision1170 = BloodGate.RiverCast_leaveSource_decision1.observe(lifted.isExposed());
        if (decision1170.probe == 2) decision1170 = decision1170.observe(CastChecks.permitted(this, lifted.getLocation()));
        boolean present = decision1170.accept();
        WaterSourceVolume.releaseLayer(lifted);
        lifted = null;
        var decision1171 = BloodGate.RiverCast_leaveSource_decision2.observe(present);
        if (decision1171.probe == 2) decision1171 = decision1171.observe(isRemoved());
        return decision1171.accept();
    }

    boolean suitable(Block source) { return isSource(player, source); }
    abstract void configure(Material source);
    abstract void clearCells();

    /** Never borrow another cast's surface or a block awaiting recovery. */
    final boolean open(Location at) {
        if (!CastChecks.permitted(this, at)) return false;
        Block block = at.getBlock();
        var decision1172 = BloodGate.RiverCast_open_decision1.observe(block.getType().isAir());
        if (decision1172.probe == 2) decision1172 = decision1172.observe(block.getType() == Material.WATER);
        if (decision1172.probe == 3) decision1172 = decision1172.observe(BlockSource.groundCover(block.getType()));
        if (decision1172.probe == 4) decision1172 = decision1172.observe(block.isPassable());
        if (decision1172.probe == 5) decision1172 = decision1172.observe(TempBlock.isTempBlock(block));
        if (decision1172.probe == 6) decision1172 = decision1172.observe(TempBlock.hasRecoveryRecord(block));
        return decision1172.accept();
    }

    final boolean clearStep(Location from, Location to, java.util.function.Predicate<Block> own) {
        Vector step = to.toVector().subtract(from.toVector());
        var decision1173 = BloodGate.RiverCast_clearStep_decision1.observe(CastChecks.permitted(this, to));
        if (decision1173.probe == 2) decision1173 = decision1173.observe(AirMovementRoute.permitted(this, from, step));
        if (decision1173.probe == 3) decision1173 = decision1173.observe(GeneralMethods.checkDiagonalWall(from, step));
        if (decision1173.probe == 4) decision1173 = decision1173.observe(WaterSpout.clearProjectilePath(from, step, DRAW[5], own));
        if (decision1173.probe == 5) decision1173 = decision1173.observe(AirShield.blocksAttack(this, from, to));
        if (decision1173.probe == 6) decision1173 = decision1173.observe(isRemoved());
        return decision1173.accept();
    }

    final boolean maintain() {
        var policy = BloodGate.RiverCast_maintain;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> CastChecks.maintain(this, !(this instanceof ComboAbility));
                case 3 -> this instanceof ComboAbility;
                case 4 -> player.getInventory().getHeldItemSlot() == slot;
                case 5 -> bPlayer.canBendWithWeapons(getElement());
                case 6 -> CastChecks.permitted(this, head);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Return one surviving portion before releasing its last visible cell. */
    final void recall(TempBlock end) {
        if (end == null) return;
        var decision1174 = BloodGate.RiverCast_recall_decision1.observe(paid);
        if (decision1174.probe == 2) decision1174 = decision1174.observe(returning);
        if (decision1174.probe == 3) decision1174 = decision1174.observe(end.isExposed());
        boolean exposed = decision1174.accept();
        var decision1175 = BloodGate.RiverCast_recall_decision2.observe(exposed);
        if (decision1175.probe == 2) decision1175 = decision1175.observe(end.getAbility().orElse(null) == this);
        boolean own = decision1175.accept();
        var decision1176 = BloodGate.RiverCast_recall_decision3.observe(own);
        if (decision1176.probe == 2) decision1176 = decision1176.observe(end.getBlock().getType() == Material.WATER);
        boolean water = decision1176.accept();
        int route = BloodRules.tide_recall(paid, returning, exposed, own, water,
                water && CastChecks.active(this), intake == null, this instanceof Stream);
        if (route < 0) return;
        returning = true;
        if (route == 1) {
            WaterSourceVolume.recover(this, () -> CastChecks.permitted(this, end.getLocation())
                    && end.isExposed() && end.getBlock().getType() == Material.WATER);
        } else if (route == 2) {
            WaterSourceVolume.recallSurge(this, intake, false, end.getLocation());
        }
    }

    final void cooldown() {
        var gate2453 = BloodGate.RiverCast_cooldown_gate1.observe(paid);
        if (gate2453.probe == 2) gate2453 = gate2453.observe(cooled);
        if (gate2453.accept()) return;
        cooled = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public final void remove() {
        var liveBranch790 = BloodGate.RiverCast_remove_branch1.observe(player == null);
        if (liveBranch790.probe == 2) liveBranch790 = liveBranch790.observe(isRemoved());
        if (liveBranch790.accept()) return;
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

    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.RiverCast_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> cooled;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isCollidable() {
        var policy = BloodGate.RiverCast_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> cooled;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.RiverCast.getCollisionRadius; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.RiverCast.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.RiverCast.isHarmlessAbility; }
    @Override public Block getSourceBlock() { return intake == null ? null : intake.source(); }
    @Override public Location getLocation() { return head == null ? null : head.clone(); }
}
