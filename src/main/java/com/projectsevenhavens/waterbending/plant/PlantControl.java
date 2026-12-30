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
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.TetherDisplay;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** An anchored vine. Growth, movement and heat all use the same exposed line of contact. */
public final class PlantControl extends PlantAbility implements ContactFields.Receiver {
    private static final String CONFIG = "Abilities.Water.PlantControl.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    private int duration, slot;
    private WaterSourceVolume.Selection root;
    private LivingEntity target;
    private FootRestraint hold;
    private final TetherDisplay tendril = new TetherDisplay();
    private Location anchor, stem;
    private long paidAt;
    private double grown;
    private boolean paying;

    public static void punch(Player player, Entity contact) {
        PlantControl cast = getAbility(player, PlantControl.class);
        int action = BloodRules.ivy_input(false, cast != null, cast != null && cast.selecting());
        if (action == 1) new PlantControl(player, contact);
        else if (action == 2) cast.bind(contact);
    }

    public static void grapple(Player player) {
        PlantControl cast = getAbility(player, PlantControl.class);
        if (BloodRules.ivy_input(true, cast != null, cast != null && cast.selecting()) == 3) cast.commit(player);
    }

    public PlantControl(Player player) { this(player, null); }

    private PlantControl(Player player, Entity contact) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canPlantbend()) return;
            cooldown = BloodRules.thorns_cooldown(getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_PlantControl_Cooldown));
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_PlantControl_Duration_Millis, BloodTuning.Limit_PlantControl_Duration_Cap);
            reach = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_PlantControl_SelectRange_Initial, BloodTuning.Limit_PlantControl_SelectRange_Min, BloodTuning.Limit_PlantControl_SelectRange_Max);
            range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_PlantControl_Range_Initial, BloodTuning.Limit_PlantControl_Range_Min, BloodTuning.Limit_PlantControl_Range_Max);
            speed = CastChecks.number(CONFIG + "Speed", BloodTuning.Limit_PlantControl_Speed_Initial, BloodTuning.Limit_PlantControl_Speed_Min, BloodTuning.Limit_PlantControl_Speed_Max);
            slot = bPlayer.getCurrentSlot() + 1;
            LivingEntity next = DynamicSources.armed(player, getName()) ? aimedTarget(contact) : null;
            Block block = next == null ? getPlantSourceBlock(player, reach, false)
                    : DynamicSources.next(this, reach, cell -> isPlantSource(cell.getType())
                    && WaterSourceVolume.canDraw(this, cell, 1)
                    && SourceExit.toward(this, cell, attachment(next), 0) != null);
            var gate2975 = BloodGate.PlantControl_PlantControl_gate1.observe(block == null);
            if (gate2975.probe == 2) gate2975 = gate2975.observe(isPlantSource(block.getType()));
            if (gate2975.probe == 3) gate2975 = gate2975.observe(WaterSourceVolume.canSelect(this, block, 1));
            if (gate2975.accept()) return;
            root = WaterSourceVolume.Selection.capture(block);
            anchor = block.getLocation().add(.5,.5,.5);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!rootValid()) { remove(); return; }
            ChatUtil.castStarted(this);
            leaves(anchor, 10);
            anchor.getWorld().playSound(anchor, Sound.BLOCK_VINE_HIT, .8f, .8f);
            if (next != null) {
                if (aimedTarget(contact) == next) commit(next);
                if (selecting()) remove();
            }
        });
    }

    private boolean rootValid() {
        var decision1421 = BloodGate.PlantControl_rootValid_decision1.observe(bPlayer.canPlantbend());
        if (decision1421.probe == 2) decision1421 = decision1421.observe(root.matches(root.source()));
        if (decision1421.probe == 3) decision1421 = decision1421.observe(CastChecks.bound(this, slot));
        if (decision1421.probe == 4) decision1421 = decision1421.observe(CastChecks.permitted(this, anchor));
        if (decision1421.probe == 5) decision1421 = decision1421.observe(isPlantSource(root.source().getType()));
        if (decision1421.probe == 6) decision1421 = decision1421.observe(WaterSourceVolume.canDraw(this, root.source(), 1));
        if (decision1421.probe == 7) decision1421 = decision1421.observe(BloodRules.ivy_reach(true, reach, GeneralMethods.getBendingEye(player).distanceSquared(anchor), 0));
        return decision1421.accept();
    }

    private void bind(Entity contact) {
        var gate2976 = BloodGate.PlantControl_bind_gate1.observe(paying);
        if (gate2976.probe == 2) gate2976 = gate2976.observe(CastChecks.maintain(this, true));
        if (gate2976.accept()) return;
        LivingEntity living = aimedTarget(contact);
        if (living != null) commit(living);
    }

    private LivingEntity aimedTarget(Entity contact) {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector look = eye.getDirection();
        double[] ray = new double[1];
        double reach = BloodRules.thorns_aim(range, ray);
        var result = eye.getWorld().rayTraceEntities(eye, look, reach, ray[0],
                e -> e != player && e instanceof LivingEntity && !(e instanceof org.bukkit.entity.ArmorStand));
        if (result == null || !(result.getHitEntity() instanceof LivingEntity living)
                || contact != null && contact != living
                || !BlockSource.clearAim(eye, look, result.getHitPosition().distance(eye.toVector()), null)) return null;
        return living;
    }

    private Location attachment(LivingEntity subject) {
        return subject.getLocation().add(0, BloodRules.thorns_height(false, subject.getHeight()), 0);
    }

    private boolean allowed(LivingEntity subject) {
        var gate2977 = BloodGate.PlantControl_allowed_gate1.observe(rootValid());
        if (gate2977.probe == 2) gate2977 = gate2977.observe(subject == null);
        if (gate2977.accept()) return false;
        int role = BloodRules.ivy_subject(subject.isValid(), subject.isDead(), subject.isInsideVehicle(),
                subject.getWorld() == player.getWorld(), subject.hasMetadata("BendingMovementImmunity"), subject == player);
        var gate2978 = BloodGate.PlantControl_allowed_gate2.observe(role == 0);
        if (gate2978.probe == 2) gate2978 = gate2978.observe(role == 2);
        if (gate2978.probe == 3) gate2978 = gate2978.observe(CastChecks.enemy(this, subject));
        if (gate2978.probe == 4) gate2978 = gate2978.observe(subject instanceof org.bukkit.entity.ArmorStand);
        if (gate2978.accept()) return false;
        Location end = attachment(subject);
        if (!BloodRules.ivy_reach(false, range, anchor.distanceSquared(end),
                player.getLocation().distanceSquared(subject.getLocation()))) return false;
        stem = SourceExit.toward(this, root.source(), end, 0);
        if (stem == null) return false;
        int check = BloodRules.thorns_stem(role, role == 1 ? stem.distanceSquared(end) : 0);
        var decision1422 = BloodGate.PlantControl_allowed_decision1.observe(check == 1);
        if (decision1422.probe == 2) decision1422 = decision1422.observe(check == 2);
        if (decision1422.probe == 3) decision1422 = decision1422.observe(AirShield.blocksAttack(this, stem, end));
        if (decision1422.probe == 4) decision1422 = decision1422.observe(isRemoved());
        return decision1422.accept();
    }

    private void commit(LivingEntity subject) {
        var gate2979 = BloodGate.PlantControl_commit_gate1.observe(paying);
        if (gate2979.probe == 2) gate2979 = gate2979.observe(selecting());
        if (gate2979.accept()) return;
        paying = true;
        try {
            var gate2980 = BloodGate.PlantControl_commit_gate2.observe(CastChecks.maintain(this, true));
            if (gate2980.probe == 2) gate2980 = gate2980.observe(allowed(subject));
            if (gate2980.accept()) return;
            boolean paid = WaterSourceVolume.draw(this, root.source(), 1, () -> allowed(subject) && CastChecks.pay(this));
            int[] actions = new int[5];
            int count = BloodRules.thorns_bind(paid, paid && CastChecks.active(this), actions);
            if (count < 0) remove();
            for (int i = 0; i < count; i++) {
                switch (actions[i]) {
                    case BloodRules.THORNS_OP_BIND -> target = subject;
                    case BloodRules.THORNS_OP_REMEMBER -> DynamicSources.remember(this, root.source(), root.data().getMaterial());
                    case BloodRules.THORNS_OP_TIME -> paidAt = getRunningTicks();
                    case BloodRules.THORNS_OP_COOL -> bPlayer.addCooldown(this);
                    case BloodRules.THORNS_OP_PLACE -> {
                        if (!isRemoved()) anchor.getWorld().playSound(anchor, Sound.BLOCK_VINE_PLACE, .9f, .7f);
                    }
                    default -> throw new IllegalStateException("Unknown vine commitment");
                }
            }
        } finally { paying = false; }
    }

    private void leaves(Location at, int count) {
        at.getWorld().spawnParticle(Particle.BLOCK, at, count, .06, .06, .06, .01, Material.AZALEA_LEAVES.createBlockData());
    }

    private void vine(Location start, Vector line, double distance) {
        double[] offsets = new double[81 * 3 + 1];
        int samples = BloodRules.thorns_line(line.getX(), line.getY(), line.getZ(), distance, false, offsets);
        if (samples < 0) throw new IllegalStateException("Incomplete tendril contacts");
        List<Location> points = new ArrayList<>(samples);
        for (int i = 0; i < samples; i++)
            points.add(start.clone().add(offsets[3*i], offsets[3*i+1], offsets[3*i+2]));
        ContactFields.publish(this, points, offsets[offsets.length - 1]);
        if (isRemoved()) return;

        // A growing vine ends at its current tip. The ankle wrap appears only after a real catch.
        var liveBranch773 = BloodGate.PlantControl_vine_branch1.observe(tendril.vine(start, points.getLast(), getRunningTicks() - paidAt, hold != null ? target : null));
        if (liveBranch773.probe == 2) liveBranch773 = liveBranch773.observe(isRemoved());
        if (liveBranch773.probe == 3) liveBranch773 = liveBranch773.observe(BloodRules.thorns_leaves(false, getRunningTicks()));
        if (liveBranch773.accept()) {
            for (Location point : points) leaves(point, 1);
        }
    }

    @Override public void progress() {
        var liveBranch774 = BloodGate.PlantControl_progress_branch1.observe(CastChecks.maintain(this, target == null || target == player));
        if (liveBranch774.probe == 2) liveBranch774 = liveBranch774.observe(rootValid());
        if (liveBranch774.accept()) { remove(); return; }
        int phase = BloodRules.seed_tendril(getRunningTicks(), paidAt, duration, target == null, slot,
                bPlayer.getCurrentSlot() + 1, target == player, player.isSneaking());
        if (phase < 0) { remove(); return; }
        if (phase == 1) leaves(anchor.clone().add(0,.52,0), 4);
        if (phase < 2) return;
        if (!allowed(target)) { remove(); return; }
        if (phase == 3) return;
        Location end = attachment(target);
        Location start = stem;
        if (start == null) { remove(); return; }
        Vector line = end.toVector().subtract(start.toVector());
        double[] plan = new double[7];
        int state = BloodRules.finalpetals_pull(target == player, line.getX(), line.getY(), line.getZ(), grown, speed, plan);
        if (state < 0) { remove(); return; }
        grown = plan[0];
        vine(start, line, grown);
        var gate2981 = BloodGate.PlantControl_progress_gate1.observe(isRemoved());
        if (gate2981.probe == 2) gate2981 = gate2981.observe(state == 0);
        if (gate2981.accept()) return;
        if (state == 3) { remove(); return; }
        if (state >= 2) {
            Vector velocity = new Vector(plan[2], plan[3], plan[4]);
            var gate2982 = BloodGate.PlantControl_progress_gate2.observe(state == 4);
            if (gate2982.probe == 2) gate2982 = gate2982.observe(CastChecks.canMove(this, player, velocity));
            if (gate2982.accept()) {
                if (plan[5] == 0) { remove(); return; }
                velocity.setY(plan[6]);
            }
            if (!CastChecks.moveSelf(this, velocity)) remove();
        } else {
            if (hold == null) hold = FootRestraint.apply(target, this, this::remove);
            var liveBranch775 = BloodGate.PlantControl_progress_branch2.observe(hold == null);
            if (liveBranch775.probe == 2) liveBranch775 = liveBranch775.observe(hold.progress());
            if (liveBranch775.accept()) { remove(); return; }
        }
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var policy = BloodGate.PlantControl_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> reaction == Reaction.HEAT_BURNS_PLANTS;
                case 2 -> target != null;
                case 3 -> rootValid();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 10, .22,.22,.22,.03);
        where.getWorld().playSound(where, Sound.BLOCK_FIRE_EXTINGUISH, .6f, 1.6f);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            tendril.close();
            if (hold != null) hold.close();
            hold = null;
            target = null;
        }
    }

    public int ownerSlot() { return slot; }
    public boolean selecting() {
        var policy = BloodGate.PlantControl_selecting;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target == null;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public boolean grappling() {
        var policy = BloodGate.PlantControl_grappling;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target != null;
                case 2 -> target == player;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public boolean restraining() { return hold != null; }
    @Override public ElementalPart elementAt(Location point) { return target == null ? ElementalPart.NONE : ElementalPart.VINE; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.PlantControl_consumesSustainedStamina.observe(target != null).accept(); }
    @Override public String getName() { return "PlantControl"; }
    @Override public Location getLocation() { return anchor == null ? null : anchor.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.PlantControl.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.PlantControl.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.PlantControl.isHarmlessAbility; }
}
