package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.Wilds;

/** A single ordinary impulse per grounded foe. Native falls and collisions remain in control. */
public final class Toss extends StoneCast implements ComboAbility {
    private record Mark(UUID id, Block floor, EarthLayers.Source material) {}
    private final List<Mark> marks = new ArrayList<>();
    private record Throw(LivingEntity target, Location feet, Block floor, Vector velocity) {}
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RADIUS) private double radius;
    private final double reach;
    private final int limit, stepTicks;
    private final List<EarthColumnShift> ramps = new ArrayList<>();
    private final Set<Block> bases = new HashSet<>();
    private final EarthColumnShift.Cast cast = new EarthColumnShift.Cast(null, 0, true);
    private static final double[] TRIG = new double[20];
    static {
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.TAU / 10;
            TRIG[2 * i] = Math.cos(angle);
            TRIG[2 * i + 1] = Math.sin(angle);
        }
    }
    private final double[] warning = new double[20];
    private Block destination;
    private EarthLayers.Source snapshot;

    public Toss(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Toss_Cooldown);
        radius = Wilds.number(this, "radius", BloodTuning.Wilds_Toss_Radius);
        double selection = Wilds.number(this, "select-range", BloodTuning.Wilds_Toss_SelectRange);
        boolean limited = Wilds.flag(this, "limit-targets", BloodTuning.Wilds_Toss_LimitTargets);
        double[] plan = new double[2];
        stepTicks = BloodRules.sand_toss_settings(selection, limited, limited ? Wilds.ticks(this, "max-targets", BloodTuning.Wilds_Toss_MaxTargets) : 64,
                Wilds.number(this, "speed", BloodTuning.Wilds_Toss_Speed), plan);
        reach = plan[0];
        limit = (int) plan[1];
        open(this::markTargets);
    }

    private Block aim() {
        Block hit = BlockSource.aimed(player, reach);
        int[] scan = new int[2];
        int depth = BloodRules.earthform_aim(hit != null, scan);
        if (depth < 0) return BlockSource.earthGround(player, hit, reach);
        // A level aim picks the first solid landing surface below the end of the sight line.
        Location point = BlockSource.projectileBlockAim(player, reach, null);
        if (point == null) return null;
        for (int down = 0; down < depth; down++, point.subtract(0, scan[1], 0)) {
            if (!CastChecks.permitted(this, point)) return null;
            Block cell = point.getBlock();
            for (int checks = scan[0]; checks != 0; checks >>>= 4) {
                switch (checks & 15) {
                    case BloodRules.EARTHFORM_OP_SOLID -> { if (cell.getType().isSolid()) return cell; }
                    case BloodRules.EARTHFORM_OP_DRY -> { if (cell.isLiquid()) return null; }
                    case BloodRules.EARTHFORM_OP_PASSABLE -> { if (!cell.isPassable()) return null; }
                    default -> { return null; }
                }
            }
        }
        return null;
    }

    private boolean landing() {
        var gate937 = BloodGate.Toss_landing_gate1.observe(destination == null);
        if (gate937.probe == 2) gate937 = gate937.observe(EarthColumnGuard.canReadDryCell(this, destination));
        if (gate937.probe == 3) gate937 = gate937.observe(destination.getType().isSolid());
        if (gate937.probe == 4) gate937 = gate937.observe(snapshot.matches(destination));
        if (gate937.accept()) return false;
        Block above = destination.getRelative(BlockFace.UP);
        Block head = above.getRelative(BlockFace.UP);
        var decision536 = BloodGate.Toss_landing_decision1.observe(EarthColumnGuard.canReadDryCell(this, above));
        if (decision536.probe == 2) decision536 = decision536.observe(EarthLayers.openSurface(this, above));
        if (decision536.probe == 3) decision536 = decision536.observe(EarthColumnGuard.canReadDryCell(this, head));
        if (decision536.probe == 4) decision536 = decision536.observe(EarthLayers.openSurface(this, head));
        return decision536.accept();
    }

    private Throw plan(LivingEntity target) {
        var gate938 = BloodGate.Toss_plan_gate1.observe(target.isOnGround());
        if (gate938.probe == 2) gate938 = gate938.observe(Wilds.hostile(this, target));
        if (gate938.accept()) return null;
        Location feet = target.getLocation();
        Block floor = contact(target);
        double sampled = radius;
        var decision537 = BloodGate.Toss_plan_decision1.observe(floor == null);
        if (decision537.probe == 2) decision537 = decision537.observe(EarthColumnGuard.canCaptureDrySource(this, floor));
        if (decision537.probe == 3) decision537 = decision537.observe(BloodRules.flyrock_mark(sampled, feet.distanceSquared(player.getLocation())));
        if (decision537.probe == 4) decision537 = decision537.observe(unobstructed(GeneralMethods.getBendingEye(player), feet.clone().add(0, target.getHeight() / 2, 0)));
        if (decision537.accept()) return null;
        Vector delta = origin.toVector().subtract(feet.toVector());
        double[] velocity = new double[3];
        BloodRules.flyrock_toss(delta.getX(), delta.getY(), delta.getZ(), velocity);
        delta.setX(velocity[0]).setY(velocity[1]).setZ(velocity[2]);
        if (!CastChecks.canMove(this, target, delta)) return null;
        return new Throw(target, feet, floor, delta);
    }

    private boolean launch(Throw action) {
        LivingEntity target = action.target;
        return GeneralMethods.trySetVelocity(this, target, action.velocity, (actual, velocity) -> {
            var gate939 = BloodGate.Toss_launch_gate1.observe(actual != target);
            if (gate939.probe == 2) gate939 = gate939.observe(velocity.getY() <= 0);
            if (gate939.probe == 3) gate939 = gate939.observe(CastChecks.active(this));
            if (gate939.probe == 4) gate939 = gate939.observe(landing());
            if (gate939.probe == 5) gate939 = gate939.observe(Wilds.hostile(this, target));
            if (gate939.probe == 6) gate939 = gate939.observe(target.getWorld() != action.feet.getWorld());
            if (gate939.probe == 7) gate939 = gate939.observe(target.getLocation().distanceSquared(action.feet) > .000001);
            if (gate939.probe == 8) gate939 = gate939.observe(action.floor.equals(contact(target)));
            if (gate939.probe == 9) gate939 = gate939.observe(EarthColumnGuard.canCaptureDrySource(this, action.floor));
            if (gate939.probe == 10) gate939 = gate939.observe(CastChecks.canMove(this, target, velocity));
            if (gate939.accept()) return false;
            return BloodRules.flyrock_throw(committed, ramps.size(), false) == 2 ? CastChecks.maintain(this, false) : pay();
        });
    }

    private boolean markTargets() {
        destination = aim();
        var liveBranch389 = BloodGate.Toss_markTargets_branch1.observe(destination == null);
        if (liveBranch389.probe == 2) liveBranch389 = liveBranch389.observe(CastChecks.permitted(this, destination.getLocation()));
        if (liveBranch389.accept()) return false;
        snapshot = new EarthLayers.Source(destination);
        if (!landing()) return false;
        origin = destination.getLocation().add(.5, 0, .5);
        start(false);
        var gate940 = BloodGate.Toss_markTargets_gate1.observe(CastChecks.active(this));
        if (gate940.probe == 2) gate940 = gate940.observe(landing());
        if (gate940.probe == 3) gate940 = gate940.observe(destination.equals(aim()));
        if (gate940.accept()) return false;
        Location here = player.getLocation();
        double area = BloodRules.flyrock_warning(radius, TRIG, warning);
        var candidates = here.getWorld().getNearbyEntities(here, area, area, area).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .sorted(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(here))).toList();
        for (LivingEntity target : candidates) {
            var gate941 = BloodGate.Toss_markTargets_gate2.observe(isRemoved());
            if (gate941.probe == 2) gate941 = gate941.observe(marks.size() >= limit);
            if (gate941.accept()) break;
            Throw action = plan(target);
            if (action != null) marks.add(new Mark(target.getUniqueId(), action.floor, new EarthLayers.Source(action.floor)));
        }
        var gate942 = BloodGate.Toss_markTargets_gate3.observe(marks.isEmpty());
        if (gate942.probe == 2) gate942 = gate942.observe(isRemoved());
        if (gate942.accept()) return false;
        warn(true);
        return true;
    }

    private void warn(boolean sound) {
        Set<Block> shown = new HashSet<>();
        double[] cue = new double[5];
        int sequence = BloodRules.earthform_warning(sound, cue);
        floors: for (Mark mark : marks) {
            Location at = null;
            for (int plan = sequence; plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.EARTHFORM_OP_DISTINCT -> { if (!shown.add(mark.floor)) continue floors; }
                    case BloodRules.EARTHFORM_OP_SOURCE -> { if (!EarthColumnGuard.canCaptureDrySource(this, mark.floor)) continue floors; }
                    case BloodRules.EARTHFORM_OP_MATCH -> { if (!mark.material.matches(mark.floor)) continue floors; }
                    case BloodRules.EARTHFORM_OP_PERMIT -> {
                        at = mark.floor.getLocation().add(cue[0], cue[1], cue[2]);
                        if (!CastChecks.permitted(this, at)) continue floors;
                    }
                    case BloodRules.EARTHFORM_OP_SOUND -> sound(at, Sound.BLOCK_STONE_HIT, (float)cue[3], (float)cue[4]);
                    case BloodRules.EARTHFORM_OP_RING -> {
                        for (int i = 0; i < warning.length; i += 2) {
                            at.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(warning[i], 0, warning[i + 1]),
                                    1, 0, 0, 0, 0, mark.material.data());
                        }
                    }
                }
            }
        }
    }

    private void throwTargets() {
        for (Mark mark : List.copyOf(marks)) {
            var gate943 = BloodGate.Toss_throwTargets_gate1.observe(isRemoved());
            if (gate943.probe == 2) gate943 = gate943.observe(landing());
            if (gate943.accept()) break;
            if (!(org.bukkit.Bukkit.getEntity(mark.id) instanceof LivingEntity target)) continue;
            var liveBranch390 = BloodGate.Toss_throwTargets_branch1.observe(target.getWorld() != origin.getWorld());
            if (liveBranch390.probe == 2) liveBranch390 = liveBranch390.observe(BlockSource.loaded(mark.floor.getLocation()));
            if (liveBranch390.probe == 3) liveBranch390 = liveBranch390.observe(mark.material.matches(mark.floor));
            if (liveBranch390.accept()) continue;
            Throw action = plan(target);
            var gate944 = BloodGate.Toss_throwTargets_gate2.observe(action == null);
            if (gate944.probe == 2) gate944 = gate944.observe(action.floor.equals(mark.floor));
            if (gate944.probe == 3) gate944 = gate944.observe(launch(action));
            if (gate944.accept()) continue;
            ramps(action);
        }
        marks.clear();
        if (committed) bPlayer.addCooldown(this);
        if (BloodRules.flyrock_throw(committed, ramps.size(), true) <= 0) remove();
    }

    private boolean stillMarked(Mark mark) {
        return org.bukkit.Bukkit.getEntity(mark.id) instanceof LivingEntity target
                && target.getWorld() == origin.getWorld() && target.isValid() && !target.isDead() && target.isOnGround()
                && BlockSource.loaded(mark.floor.getLocation()) && mark.floor.equals(contact(target))
                && mark.material.matches(mark.floor);
    }

    private void ramps(Throw action) {
        // Never delegate to the column mover's optional permanent excavation mode.
        if (!isEarthRevertOn()) return;
        Vector reverse = action.velocity.clone().setY(0);
        double[] offsets = new double[6];
        int used = BloodRules.sand_ramps(reverse.getX(), reverse.getZ(), reverse.lengthSquared(), reverse.length(), offsets);
        for (int i = 0; i < used; i += 3) {
            Location at = action.feet.clone().add(offsets[i], 0, offsets[i + 1]);
            at.setY(action.floor.getY());
            if (!CastChecks.permitted(this, at)) continue;
            Block ground = at.getBlock();
            if (!bases.add(ground)) continue;
            int depth = EarthColumnGuard.risingDepth(this, ground, (int) offsets[i + 2]);
            if (!EarthColumnGuard.canShift(this, ground, BlockFace.UP, depth)) continue;
            ramps.add(new EarthColumnShift(this, ground, BlockFace.UP, depth, cast));
            sound(at, Sound.BLOCK_STONE_PLACE, .5f, .75f);
        }
    }

    @Override public void progress() {
        boolean launched = committed;
        boolean eligible = launched ? CastChecks.maintain(this, false)
                : CastChecks.active(this) && bPlayer.canBendIgnoreBinds(this) && bPlayer.canCurrentlyBendWithWeapons()
                    && origin.getWorld() == player.getWorld() && landing();
        var effectGate166 = BloodGate.Toss_progress_effect1.observe(launched);
        if (effectGate166.probe == 2) effectGate166 = effectGate166.observe(eligible);
        if (effectGate166.accept()) marks.removeIf(mark -> !stillMarked(mark));
        switch (BloodRules.sand_toss(launched, eligible, launched ? ramps.isEmpty() : marks.isEmpty(),
                getRunningTicks(), stepTicks)) {
            case -1 -> { remove(); return; }
            case 1 -> { warn(false); return; }
            case 2 -> { input(this::throwTargets); return; }
            case 3 -> { /* Advance the active ramps below. */ }
            default -> { return; }
        }
        for (EarthColumnShift ramp : List.copyOf(ramps)) {
            if (isRemoved()) return;
            var gate945 = BloodGate.Toss_progress_gate1.observe(ramp.advance() == EarthColumnShift.Result.STOP);
            if (gate945.probe == 2) gate945 = gate945.observe(ramp.complete());
            if (gate945.accept()) {
                ramps.remove(ramp);
                ramp.close();
            }
        }
        if (ramps.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally {
            marks.clear();
            for (EarthColumnShift ramp : ramps) ramp.close();
            ramps.clear();
        }
    }

    @Override public Object createNewComboInstance(Player player) { return new Toss(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Toss"; }
    @Override public long getCooldown() { return cooldown; }
}
