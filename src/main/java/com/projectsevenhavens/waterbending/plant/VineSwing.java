package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.TetherDisplay;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** The plant grows toward a moving hand. Only the completed connection can lift the player. */
public final class VineSwing extends PlantAbility implements HeldTechnique, ContactFields.Receiver {
    private final TetherDisplay vine = new TetherDisplay();
    private WaterSourceVolume.Selection root;
    private Location pivot;
    private EffectTravel.Flight growth;
    private long attached = -1;
    private int duration, units;
    private Vector momentum;
    private boolean lifted;
    private double minRange, range, speed, length;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public VineSwing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            double[] options = {Wilds.number(this, "range", BloodTuning.Wilds_VineSwing_Range), Wilds.number(this, "minimum-range", BloodTuning.Wilds_VineSwing_MinimumRange),
                    Wilds.number(this, "speed", BloodTuning.Wilds_VineSwing_Speed), 0};
            int[] actions = new int[12];
            duration = BloodRules.vineward_open(Wilds.ticks(this, "duration", BloodTuning.Wilds_VineSwing_Duration),
                    options, actions);
            range = options[0];
            minRange = options[1];
            speed = options[2];
            units = (int) options[3];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_VineSwing_Cooldown);
            Block plant = null;
            double stride = 0;
            for (int action : actions) {
                switch (action) {
                    case BloodRules.VINEWARD_OP_FREE -> { if (!free()) return; }
                    case BloodRules.VINEWARD_OP_SELECT -> {
                        plant = getPlantSourceBlock(player, range, false);
                        if (plant == null) return;
                    }
                    case BloodRules.VINEWARD_OP_PLAN -> {
                        stride = BloodRules.vineward_anchor(plant.getType() == Material.GRASS_BLOCK,
                                plant.getType() == Material.DEAD_BUSH, actions);
                        if (stride == 0) return;
                    }
                    case BloodRules.VINEWARD_OP_SUPPLY -> { if (!WaterSourceVolume.canDraw(this, plant, units)) return; }
                    case BloodRules.VINEWARD_OP_CAPTURE -> root = WaterSourceVolume.Selection.capture(plant);
                    case BloodRules.THORNS_OP_UNDER -> {
                        Location underside = SourceExit.outside(plant, BlockFace.DOWN, 0);
                        var effectGate577 = BloodGate.VineSwing_VineSwing_effect1.observe(inReach(underside, grip()));
                        if (effectGate577.probe == 2) effectGate577 = effectGate577.observe(SourceExit.clear(this, underside, grip(), 0));
                        if (effectGate577.accept()) pivot = underside;
                    }
                    case BloodRules.THORNS_OP_SIDE -> {
                        if (pivot == null) pivot = SourceExit.toward(this, plant, grip(), 0);
                    }
                    case BloodRules.THORNS_OP_REACH -> { var liveBranch788 = BloodGate.VineSwing_open_branch1.observe(pivot == null);
                    if (liveBranch788.probe == 2) liveBranch788 = liveBranch788.observe(inReach(pivot, grip()));
                    if (liveBranch788.accept()) return; }
                    case BloodRules.THORNS_OP_START -> {
                        start(false);
                        if (!CastChecks.active(this)) return;
                    }
                    case BloodRules.THORNS_OP_RECHECK -> {
                        Location hand = grip();
                        var gate3056 = BloodGate.VineSwing_VineSwing_gate1.observe(valid(hand));
                        if (gate3056.probe == 2) gate3056 = gate3056.observe(inReach(pivot, hand));
                        if (gate3056.accept()) { remove(); return; }
                    }
                    case BloodRules.THORNS_OP_GROW -> growth = new EffectTravel.Flight(pivot, stride);
                    case BloodRules.VINEWARD_OP_PLACE -> {
                        if (getConfig().getBoolean("Properties.Water.PlaySound"))
                            pivot.getWorld().playSound(pivot, Sound.BLOCK_VINE_PLACE, .5f, .8f);
                    }
                    default -> throw new IllegalStateException("Unknown vine pivot action");
                }
            }
        });
    }

    private boolean free() {
        var decision1444 = BloodGate.VineSwing_free_decision1.observe(BloodRules.ivy_free(player.isFlying(), player.isGliding(), player.isRiptiding(), player.isInsideVehicle(), player.isClimbing(), player.isInWater(), player.hasMetadata("BendingMovementImmunity"), bPlayer.isBloodbent(), bPlayer.isControlledByMetalClips(), bPlayer.isParalyzed()));
        if (decision1444.probe == 2) decision1444 = decision1444.observe(bPlayer.canPlantbend());
        return decision1444.accept();
    }

    private Location grip() { return player.getLocation().add(0, BloodRules.thorns_height(true, player.getHeight()), 0); }

    private boolean inReach(Location anchor, Location grip) {
        double d = anchor.distanceSquared(grip);
        return BloodRules.ivy_anchor(player.getBoundingBox().getMaxY(), anchor.getY(), d, minRange, range);
    }

    private static final long ATTACHMENT_CHECKS = BloodRules.vineward_guards(false, 0);

    private boolean valid(Location grip) { return valid(grip, ATTACHMENT_CHECKS); }

    private boolean valid(Location hand, long checks) {
        while (checks != 0) {
            boolean pass = switch ((int) (checks & 15)) {
                case BloodRules.VINEWARD_OP_SNEAK -> player.isSneaking();
                case BloodRules.VINEWARD_OP_FREE -> free();
                case BloodRules.VINEWARD_OP_MAINTAIN -> CastChecks.maintain(this, true);
                case BloodRules.VINEWARD_OP_WORLD -> pivot.getWorld() == player.getWorld();
                case BloodRules.VINEWARD_OP_ROOT -> root.matches(root.source());
                case BloodRules.VINEWARD_OP_SUPPLY -> WaterSourceVolume.canDraw(this, root.source(), units);
                case BloodRules.VINEWARD_OP_PERMITTED -> CastChecks.permitted(this, root.source().getLocation());
                case BloodRules.VINEWARD_OP_PATH -> SourceExit.clear(this, pivot, hand, 0);
                case BloodRules.VINEWARD_OP_LIVE -> !isRemoved();
                default -> throw new IllegalStateException("Unknown vine guard");
            };
            if (!pass) return false;
            checks >>>= 4;
        }
        return true;
    }

    private void grow(Location hand) {
        if (!growth.advance(this, hand)) { remove(); return; }
        Location tip = growth.head();
        if (!SourceExit.clear(this, pivot, tip, 0)) { remove(); return; }
        draw(tip, growth.arrived());
        boolean removed = isRemoved();
        var decision1445 = BloodGate.VineSwing_grow_decision1.observe(removed);
        if (decision1445.probe == 2) decision1445 = decision1445.observe(growth.arrived());
        boolean arrived = decision1445.accept();
        var decision1446 = BloodGate.VineSwing_grow_decision2.observe(arrived);
        if (decision1446.probe == 2) decision1446 = decision1446.observe(valid(hand));
        boolean ready = decision1446.accept();
        double height = ready ? pivot.getY() : 0;
        double top = ready ? player.getBoundingBox().getMaxY() : 0;
        int actions = BloodRules.vineward_catch(removed, arrived, ready, height, top,
                ready && height > top ? hand.distanceSquared(grip()) : 0);
        for (; actions != 0; actions >>>= 4) {
            switch (actions & 15) {
                case BloodRules.VINEWARD_OP_CANCEL -> { remove(); return; }
                case BloodRules.VINEWARD_OP_TRAIL -> tip.getWorld().spawnParticle(Particle.BLOCK, tip, 3,
                        .035, .035, .035, .004, Material.AZALEA_LEAVES.createBlockData());
                case BloodRules.VINEWARD_OP_LAUNCH -> { if (!swing(hand, true)) { remove(); return; } }
                case BloodRules.VINEWARD_OP_ATTACH -> {
                    attached = getRunningTicks();
                    growth = null;
                }
                case BloodRules.VINEWARD_OP_COOL -> bPlayer.addCooldown(this);
                case BloodRules.VINEWARD_OP_CUE -> {
                    if (getConfig().getBoolean("Properties.Water.PlaySound"))
                        hand.getWorld().playSound(hand, Sound.BLOCK_VINE_PLACE, .7f, 1.35f);
                }
                default -> throw new IllegalStateException("Unknown vine catch action");
            }
        }
    }

    private void draw(Location grip, boolean catching) {
        Vector line = grip.toVector().subtract(pivot.toVector());
        double[] offsets = new double[49 * 3 + 1];
        int n = BloodRules.thorns_line(line.getX(), line.getY(), line.getZ(), 0, true, offsets);
        if (n < 0) throw new IllegalStateException("Incomplete swing contacts");
        List<Location> samples = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            samples.add(pivot.clone().add(offsets[3*i], offsets[3*i+1], offsets[3*i+2]));
        ContactFields.publish(this, samples, offsets[offsets.length - 1]);
        if (isRemoved()) return;
        boolean shown = catching ? vine.catchVine(pivot, grip, getRunningTicks())
                : vine.vine(pivot, grip, getRunningTicks(), null);
        var liveBranch789 = BloodGate.VineSwing_draw_branch1.observe(shown);
        if (liveBranch789.probe == 2) liveBranch789 = liveBranch789.observe(isRemoved());
        if (liveBranch789.probe == 3) liveBranch789 = liveBranch789.observe(BloodRules.thorns_leaves(catching, catching ? 0 : getRunningTicks()));
        if (liveBranch789.accept()) {
            for (Location point : samples) point.getWorld().spawnParticle(Particle.BLOCK, point, 1,
                    .04, .04, .04, .001, Material.AZALEA_LEAVES.createBlockData());
        }
    }

    private boolean swing(Location hand, boolean opening) {
        Vector radial = hand.toVector().subtract(pivot.toVector());
        Vector look = opening ? CastChecks.horizontal(player) : null;
        double[] impulse = opening ? new double[5] : new double[]{momentum.getX(), momentum.getY(), momentum.getZ(), length, 0};
        int[] gates = new int[5];
        int motion = BloodRules.thorns_motion(radial.getX(), radial.getY(), radial.getZ(), range, speed,
                pivot.getY() - player.getBoundingBox().getMaxY(), opening,
                opening ? look.getX() : 0, opening ? look.getZ() : 0, impulse, gates);
        if (motion == 0) return false;
        length = impulse[3];
        Vector next = new Vector(impulse[0], impulse[1], impulse[2]);
        if (!CastChecks.canMove(this, player, next) || !SourceExit.clear(this, pivot, hand.clone().add(next), 0)
                || !GeneralMethods.tryDirectMotion(this, player, next.clone(), (actor, adjusted) -> {
                    for (int i = 0; i < motion; i++) {
                        boolean ok = switch (gates[i]) {
                            case BloodRules.THORNS_OP_ACTOR -> actor == player && adjusted.equals(next);
                            case BloodRules.THORNS_OP_VALIDATE -> valid(hand);
                            case BloodRules.THORNS_OP_DRIFT -> hand.distanceSquared(grip()) < impulse[4];
                            case BloodRules.THORNS_OP_CLEAR -> CastChecks.canMove(this, player, adjusted);
                            case BloodRules.THORNS_OP_PAY -> CastChecks.pay(this);
                            default -> throw new IllegalStateException("Unknown vine motion check");
                        };
                        if (!ok) return false;
                    }
                    return true;
                })) return false;
        momentum = next;
        return true;
    }

    @Override public void progress() {
        long checks = BloodRules.vineward_guards(true, getRunningTicks());
        if (checks == 0) return;
        Location hand = grip();
        boolean live = valid(hand, checks);
        int[] actions = new int[3];
        int count = BloodRules.vineward_step(live, live ? getRunningTicks() : 0, attached,
                duration, live && player.isOnGround(), lifted, range,
                live && attached < 0 ? pivot.distanceSquared(hand) : 0, actions);
        for (int i = 0; i < count; i++) {
            switch (actions[i]) {
                case BloodRules.VINEWARD_OP_CANCEL -> { remove(); return; }
                case BloodRules.THORNS_OP_GROW -> grow(hand);
                case BloodRules.THORNS_OP_LIFT -> lifted = true;
                case BloodRules.THORNS_OP_SWING -> { if (!swing(hand, false)) { remove(); return; } }
                case BloodRules.THORNS_OP_RENDER -> draw(hand, false);
                default -> throw new IllegalStateException("Unknown vine step");
            }
        }
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        int probes = BloodRules.vineward_reaction(false, reaction == Reaction.HEAT_BURNS_PLANTS);
        var decision1447 = BloodGate.VineSwing_accepts_decision1.observe(probes != 0);
        if (decision1447.probe == 2) decision1447 = decision1447.observe(valid(null, probes));
        return decision1447.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        for (int steps = BloodRules.vineward_reaction(true, false); steps != 0; steps >>>= 4) {
            switch (steps & 15) {
                case BloodRules.VINEWARD_OP_SMOKE -> where.getWorld().spawnParticle(Particle.SMOKE, where, 6, .15, .15, .15, .02);
                case BloodRules.VINEWARD_OP_REMOVE -> remove();
                case BloodRules.VINEWARD_OP_USED -> { return true; }
                default -> throw new IllegalStateException("Unknown vine contact action");
            }
        }
        return false;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { vine.close(); }
    }

    @Override public boolean holding() { return com.projectsevenhavens.util.BloodCatalog.VineSwing.holding; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.VineSwing.consumesSustainedStamina; }
    @Override public String getName() { return "VineSwing"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return growth != null ? growth.head() : pivot == null ? null : pivot.clone(); }
    @Override public ElementalPart elementAt(Location loc) { return ElementalPart.VINE; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.VineSwing.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.VineSwing.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.VineSwing.isHarmlessAbility; }
}
