package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** A centered drop, a steerable two-block passage and a physical launch through an inspected shaft. */
public final class EarthMole extends EarthAbility {
    private static final double EPS = BloodTuning.Constant_EarthMole_EPS;
    private static final int CAP = BloodTuning.Constant_EarthMole_CAP;
    private static final int[] drop = new int[15];
    private static final double[] limits = new double[7];
    private static final int DROP_DEPTH = BloodRules.drill_profile(EPS, drop, limits);
    private static final java.util.Map<Material, Boolean> FLOOR = new java.util.concurrent.ConcurrentHashMap<>();
    private final List<Location> route = new ArrayList<>();
    private Location start, last;
    private int duration, slot, opened;
    private boolean paid, relocating, ending, interrupted;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public EarthMole(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate696 = BloodGate.EarthMole_EarthMole_gate1.observe(rideable());
            if (gate696.probe == 2) gate696 = gate696.observe(hasAbility(player, Dig.class));
            if (gate696.accept()) return;
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthMole_Cooldown);
            duration = BloodRules.drill_duration(Wilds.ticks(this, "duration", BloodTuning.Wilds_EarthMole_Duration));
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_EarthMole_Speed);
            last = start = player.getLocation();
            if (depth() != 0) start(false);
        });
    }

    private boolean rideable() {
        var policy = BloodGate.EarthMole_rideable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TunnelCut.mobile(this);
                case 2 -> player.isSwimming();
                case 3 -> player.getWidth() < limits[0];
                case 4 -> player.getHeight() <= limits[1];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean supported(Block block) {
        if (!TempBlock.loaded(block) || block.isPassable() || !FLOOR.computeIfAbsent(block.getType(),
                type -> BloodRules.drill_floor(type.name().chars().toArray())) || !EarthColumnGuard.canReadDryCell(this, block)) return false;
        return block.getCollisionShape().getBoundingBoxes().stream().anyMatch(box -> box.getMaxY() >= limits[2]);
    }

    private boolean passage(Block block) {
        if (!TunnelCut.dry(this, block)) return false;
        var layer = TempBlock.get(block);
        return layer == null ? EarthColumnGuard.unclaimed(block)
                : layer.isExposed() && layer.getAbility().orElse(null) == this;
    }

    /** Stop above a solid floor. Never drop a player into the void or an undiscovered liquid pocket. */
    private int depth() {
        var gate697 = BloodGate.EarthMole_depth_gate1.observe(player.isOnGround());
        if (gate697.probe == 2) gate697 = gate697.observe(EarthAim.loaded(start));
        if (gate697.accept()) return 0;
        int supports = 0;
        for (int down = 1; down <= DROP_DEPTH; down++) {
            Block block = start.getBlock().getRelative(0, drop[down * 3], 0);
            var gate698 = BloodGate.EarthMole_depth_gate2.observe(drop[down * 3 + 1] != 0);
            if (gate698.probe == 2) gate698 = gate698.observe(passage(block));
            if (gate698.probe == 3) gate698 = gate698.observe(TunnelCut.select(this, block) == null);
            if (gate698.accept()) break;
            if (supported(block.getRelative(0, -1, 0))) supports |= 1 << down;
        }
        return BloodRules.deepcave_depth(supports, DROP_DEPTH, drop);
    }

    private static Location center(Location feet) {
        Location result = feet.clone();
        result.setX(feet.getBlockX() + limits[5]);
        result.setZ(feet.getBlockZ() + limits[5]);
        return result;
    }

    private boolean nearby() {
        var policy = BloodGate.EarthMole_nearby;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(this);
                case 2 -> player.getWorld() == last.getWorld();
                case 3 -> player.getLocation().distanceSquared(last) <= limits[3];
                case 4 -> rideable();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean relocate(Location to) {
        var gate699 = BloodGate.EarthMole_relocate_gate1.observe(CastChecks.active(this));
        if (gate699.probe == 2) gate699 = gate699.observe(CastChecks.permitted(this, to));
        if (gate699.probe == 3) gate699 = gate699.observe(rideable());
        if (gate699.accept()) return false;
        Location from = player.getLocation();
        double[] shift = new double[3];
        if (!BloodRules.deepcave_relocate(from.distanceSquared(to), EPS, from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), shift)) return true;
        var body = player.getBoundingBox().shift(shift[0], shift[1], shift[2]).expand(limits[6]);
        if (!CastChecks.clearBody(this, player, body, null) || !to.getWorld().getNearbyEntities(body,
                e -> e != player && e instanceof LivingEntity && e.isValid() && !e.isDead()).isEmpty()) return false;
        to.setDirection(GeneralMethods.getBendingEye(player).getDirection());
        relocating = true;
        try {
            var gate700 = BloodGate.EarthMole_relocate_gate2.observe(player.teleport(to.clone()));
            if (gate700.probe == 2) gate700 = gate700.observe(CastChecks.active(this));
            if (gate700.probe == 3) gate700 = gate700.observe(player.getWorld() == to.getWorld());
            if (gate700.probe == 4) gate700 = gate700.observe(player.getLocation().distanceSquared(to) < EPS);
            if (gate700.probe == 5) gate700 = gate700.observe(CastChecks.permitted(this, to));
            if (gate700.accept()) return true;
            // A teleport veto or redirection must not lead to another attempt at a neighboring cell.
            interrupted = true;
            return false;
        } finally {
            relocating = false;
        }
    }

    private boolean descend() {
        var gate701 = BloodGate.EarthMole_descend_gate1.observe(bPlayer.canBend(this));
        if (gate701.probe == 2) gate701 = gate701.observe(nearby());
        if (gate701.probe == 3) gate701 = gate701.observe(player.getLocation().getBlock().equals(start.getBlock()));
        if (gate701.probe == 4) gate701 = gate701.observe(Stamina.canAffordActivation(player, this));
        if (gate701.accept()) return false;
        int depth = depth();
        if (depth == 0) return false;
        Location lip = center(start);
        Location destination = lip.clone();
        destination.setY(start.getBlockY() + drop[depth * 3]);
        try (var cut = new TunnelCut(this)) {
            for (int down = 1; down <= depth; down++) {
                Block cell = start.getBlock().getRelative(0, drop[down * 3], 0);
                var gate702 = BloodGate.EarthMole_descend_gate2.observe(drop[down * 3 + 1] != 0);
                if (gate702.probe == 2) gate702 = gate702.observe(passage(cell));
                if (gate702.accept()) continue;
                if (!cut.open(TunnelCut.select(this, cell))) return false;
            }
            int action = BloodRules.drill_commit(0, clear(player.getLocation(), lip) && clear(lip, destination)
                    && cut.intact(), false);
            var gate703 = BloodGate.EarthMole_descend_gate3.observe(action != 1);
            if (gate703.probe == 2) gate703 = gate703.observe(relocate(destination));
            if (gate703.accept()) return false;
            action = BloodRules.drill_commit(1, cut.intact() && CastChecks.pay(this), true);
            var effectGate120 = BloodGate.EarthMole_descend_effect1.observe(action == 3);
            if (effectGate120.probe == 2) effectGate120 = effectGate120.observe(CastChecks.active(this));
            if (effectGate120.accept()) relocate(start.clone());
            if (action != 2) return false;
            paid = true;
            opened += cut.count();
            cut.commit();
        }
        route.add(lip);
        route.add(destination);
        last = destination;
        playEarthbendingSound(start);
        return true;
    }

    /** Sweep both shoulders. Diagonal travel cannot slip through a corner between claimed columns. */
    private boolean drive(Location feet) {
        Vector direction = CastChecks.horizontal(player);
        double[] travel = new double[39];
        int end = BloodRules.deep_mole(direction.getX(), direction.getY(), direction.getZ(), speed, new double[12], travel);
        Vector motion = new Vector(travel[0], travel[1], travel[2]);
        Set<Block> checked = new HashSet<>();
        int[] work = new int[7];
        try (var cut = new TunnelCut(this)) {
            for (int step = 3; step < end; step += 3) {
                var body = player.getBoundingBox().shift(travel[step], travel[step+1], travel[step+2]).expand(limits[6]);
                int levels = BloodRules.drill_shoulders(body.getMinX(), body.getMaxX(),
                        body.getMinZ(), body.getMaxZ(), work);
                for (int x = work[0]; x <= work[1]; x++) {
                    for (int z = work[2]; z <= work[3]; z++) {
                        Location at = new Location(feet.getWorld(), x + limits[5], feet.getBlockY(), z + limits[5]);
                        if (!EarthAim.loaded(at)) return false;
                        Block low = at.getBlock();
                        if (!checked.add(low)) continue;
                        if (!supported(low.getRelative(0, work[4], 0))) return false;
                        // The normal TempBlock physics guard also holds back sand and gravel over this air.
                        for (int height = 5; height < levels; height++) {
                            Block cell = low.getRelative(0, work[height], 0);
                            if (passage(cell)) continue;
                            var gate704 = BloodGate.EarthMole_drive_gate1.observe(opened + cut.count() >= CAP);
                            if (gate704.probe == 2) gate704 = gate704.observe(cut.open(TunnelCut.select(this, cell)));
                            if (gate704.accept()) return false;
                        }
                    }
                }
            }
            var gate705 = BloodGate.EarthMole_drive_gate2.observe(cut.intact());
            if (gate705.probe == 2) gate705 = gate705.observe(nearby());
            if (gate705.probe == 3) gate705 = gate705.observe(feet.distanceSquared(player.getLocation()) > EPS);
            if (gate705.probe == 4) gate705 = gate705.observe(CastChecks.canMove(this, player, motion));
            if (gate705.accept()) return false;
            boolean moved = CastChecks.moveSelf(this, motion);
            if (BloodRules.drill_commit(2, moved && cut.intact(), moved) == 4) {
                interrupted = true;
                return false;
            }
            opened += cut.count();
            cut.commit();
        }
        return true;
    }

    private static final class Path {
        static final int[] NEAR = new int[81], SHAFT = new int[256];
        static final double[] LIFT = new double[128], SWIRL = new double[96];
        static final int END = BloodRules.deep_neighbors(NEAR);
        static final int CLEAR = BloodRules.deep_shaft(SHAFT, LIFT);
        static final int[] EXIT = new int[4 + CLEAR * LIFT.length * 4];
        static final int FIRST = BloodRules.drill_shaft(CLEAR, LIFT.length, EXIT);
        static final int DUST = swirl();

        private static int swirl() {
            int end = BloodRules.deep_swirl(Math.PI, SWIRL);
            double[] trig = new double[SWIRL.length];
            for (int p = 0; p < end; p += 3) {
                trig[p] = Math.sin(SWIRL[p]);
                trig[p+1] = Math.cos(SWIRL[p+2]);
                trig[p+2] = Math.sin(SWIRL[p+2]);
            }
            return BloodRules.drill_swirl(end, trig, SWIRL);
        }
    }

    private boolean underground(Location at) {
        for (int p = 0; p < Path.END; p += 3) {
            Location next = at.clone().add(Path.NEAR[p], Path.NEAR[p+1], Path.NEAR[p+2]);
            var gate706 = BloodGate.EarthMole_underground_gate1.observe(EarthAim.loaded(next));
            if (gate706.probe == 2) gate706 = gate706.observe(next.getBlock().getType().isSolid());
            if (gate706.accept()) return true;
        }
        return false;
    }

    @Override public void progress() {
        var gate707 = BloodGate.EarthMole_progress_gate1.observe(nearby());
        if (gate707.probe == 2) gate707 = gate707.observe(CastChecks.maintain(this, false));
        if (gate707.accept()) { remove(); return; }
        int action = BloodRules.rocks_mole(player.isSneaking() && CastChecks.bound(this, slot)
                && bPlayer.getCurrentSlot() + 1 == slot && bPlayer.canCurrentlyBendWithWeapons(),
                paid, getRunningTicks(), duration);
        if (action == 0) { release(); return; }
        if (action == 1) {
            if (!descend()) remove();
            return;
        }
        last = player.getLocation();
        boolean covered = underground(last);
        int branch = BloodRules.drill_route(covered, covered ? route.getLast().distanceSquared(last) : 0);
        if (branch == 1) { interrupt(); return; }
        if (branch == 2) route.add(last);
        var effectGate121 = BloodGate.EarthMole_progress_effect1.observe(supported(last.getBlock().getRelative(0, -1, 0)));
        if (effectGate121.probe == 2) effectGate121 = effectGate121.observe(drive(last));
        if (effectGate121.accept()) release();
    }

    private boolean surface() {
        Location feet = player.getLocation();
        Location middle = center(feet);
        if (!clear(feet, middle)) return false;
        int rise = 0, shaft = 0;
        Location dustAt = middle.clone();
        BlockData fragments = null;
        try (var cut = new TunnelCut(this)) {
            int probe = Path.FIRST;
            while (probe > 0) {
                rise = Path.EXIT[probe];
                shaft = Path.EXIT[probe+1];
                Block cell = middle.getBlock().getRelative(0, Path.SHAFT[shaft], 0);
                if (passage(cell)) { probe = Path.EXIT[probe+2]; continue; }
                var source = TunnelCut.select(this, cell);
                var gate708 = BloodGate.EarthMole_surface_gate1.observe(source == null);
                if (gate708.probe == 2) gate708 = gate708.observe(cut.open(source));
                if (gate708.accept()) return false;
                fragments = source.before().data();
                dustAt = cell.getLocation().add(.5, 1, .5);
                probe = Path.EXIT[probe+3];
            }
            double[] exit = new double[3];
            int plan = BloodRules.deepcave_surface(probe, rise, shaft, Path.LIFT, Path.SHAFT, exit);
            if (plan == 0) return false;
            Vector launch = new Vector(0, exit[0], 0);
            for (; plan != 0; plan >>>= 4) switch (plan & 15) {
                case 1 -> { if (!cut.intact()) return false; }
                case 2 -> { if (!reachesRim(launch.getY(), (int) exit[1])) return false; }
                case 3 -> { if (!clear(middle, middle.clone().add(0, exit[2], 0))) return false; }
                case 4 -> { if (!relocate(middle)) return false; }
                case 5 -> { if (!CastChecks.canMove(this, player, launch)) return false; }
                case 6 -> {
                    if (!GeneralMethods.tryDirectMotion(this, player, launch, (target, adjusted) ->
                            target == player && adjusted.getY() > 0 && !interrupted && cut.intact()
                            && player.getWorld() == middle.getWorld() && player.getLocation().distanceSquared(middle) < EPS
                            && CastChecks.canMove(this, player, adjusted))) {
                        interrupted = true;
                        return false;
                    }
                }
                case 7 -> cut.commit();
            }
        }
        if (fragments == null) fragments = Material.DIRT.createBlockData();
        for (int p = 0; p < Path.DUST; p += 3) {
            Location point = dustAt.clone().add(Path.SWIRL[p], Path.SWIRL[p+1], Path.SWIRL[p+2]);
            if (CastChecks.permitted(this, point)) point.getWorld().spawnParticle(Particle.BLOCK, point, 1, 0, 0, 0, 0, fragments);
        }
        return true;
    }

    /** A packet-capped impulse cannot clear an arbitrarily high ceiling. Prefer the verified return path. */
    private boolean reachesRim(double velocity, int height) {
        var attribute = player.getAttribute(org.bukkit.attribute.Attribute.GRAVITY);
        double gravity = attribute == null ? .08 : attribute.getValue();
        return BloodRules.rocks_reaches_rim(velocity, height, gravity);
    }

    private boolean clear(Location from, Location to) {
        if (from.getWorld() != player.getWorld() || to.getWorld() != player.getWorld()) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        double[] points = new double[428 * 3];
        int end = BloodRules.finalseismic_corridor(delta.getX(), delta.getY(), delta.getZ(),
                delta.lengthSquared(), delta.length(), points);
        if (end == 0) return false;
        Vector offset = from.toVector().subtract(player.getLocation().toVector());
        BoundingBox body = player.getBoundingBox().shift(offset).expand(limits[6]);
        for (int i = 0; i < end; i += 3) {
            var sample = body.clone().shift(points[i], points[i+1], points[i+2]);
            if (!CastChecks.clearBody(this, player, sample, null)) return false;
            for (double y : new double[] {sample.getMinY(), sample.getMaxY()}) {
                Location point = new Location(from.getWorld(), sample.getCenterX(), y, sample.getCenterZ());
                var gate709 = BloodGate.EarthMole_clear_gate1.observe(EarthAim.loaded(point));
                if (gate709.probe == 2) gate709 = gate709.observe(TunnelCut.dry(this, point.getBlock()));
                if (gate709.accept()) return false;
            }
        }
        var decision445 = BloodGate.EarthMole_clear_decision1.observe(interrupted);
        if (decision445.probe == 2) decision445 = decision445.observe(CastChecks.active(this));
        return decision445.accept();
    }

    /** Recheck the travelled corridor, including claims and player edits, before returning to its lip.
     * The opening itself is still air, so return to a stable neighbor rather than falling back in. */
    private boolean returnToEntry() {
        var decision446 = BloodGate.EarthMole_returnToEntry_decision1.observe(route.isEmpty());
        if (decision446.probe == 2) decision446 = decision446.observe(start.distanceSquared(player.getLocation()) > limits[4]);
        if (decision446.probe == 3) decision446 = decision446.observe(bPlayer.isChiBlocked());
        if (decision446.probe == 4) decision446 = decision446.observe(bPlayer.isBloodbent());
        if (decision446.probe == 5) decision446 = decision446.observe(bPlayer.isControlledByMetalClips());
        if (decision446.probe == 6) decision446 = decision446.observe(bPlayer.isParalyzed());
        if (decision446.accept()) return false;
        Location from = player.getLocation();
        for (Location point : route.reversed()) {
            if (!clear(from, point)) return false;
            from = point;
        }
        for (int p = 0; p < Path.END; p += 9) {
            if (interrupted) return false;
            Location spot = from.clone().add(Path.NEAR[p], 0, Path.NEAR[p+2]);
            var gate710 = BloodGate.EarthMole_returnToEntry_gate1.observe(EarthAim.loaded(spot));
            if (gate710.probe == 2) gate710 = gate710.observe(supported(spot.getBlock().getRelative(0, -1, 0)));
            if (gate710.probe == 3) gate710 = gate710.observe(clear(from, spot));
            if (gate710.probe == 4) gate710 = gate710.observe(relocate(spot));
            if (gate710.accept()) return true;
        }
        return false;
    }

    void release() { end(true); }

    void interrupt() {
        if (BloodRules.drill_end(1, relocating, ending, paid, interrupted) == 0) return;
        interrupted = true;
        end(false);
    }

    private void end(boolean launch) {
        var gate711 = BloodGate.EarthMole_end_gate1.observe(isRemoved());
        if (gate711.probe == 2) gate711 = gate711.observe(ending);
        if (gate711.probe == 3) gate711 = gate711.observe(player == null);
        if (gate711.accept()) return;
        ending = true;
        try {
            int actions = BloodRules.finalseismic_exit(launch, relocating, paid, interrupted);
            for (; actions != 0; actions >>>= 4) {
                switch (actions & 15) {
                    case 1 -> { if (!nearby()) return; }
                    case 2 -> { var liveBranch313 = BloodGate.EarthMole_end_branch1.observe(CastChecks.maintain(this, false));
                    if (liveBranch313.probe == 2) liveBranch313 = liveBranch313.observe(surface());
                    if (liveBranch313.accept()) return; }
                    case 3 -> {
                        var effectGate122 = BloodGate.EarthMole_end_effect1.observe(interrupted);
                        if (effectGate122.probe == 2) effectGate122 = effectGate122.observe(nearby());
                        if (effectGate122.probe == 3) effectGate122 = effectGate122.observe(returnToEntry());
                        if (effectGate122.accept())
                            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING,
                                    "Exit blocked. Your occupied tunnel stays clear."), player);
                    }
                }
            }
        } finally {
            super.remove();
            route.clear();
            if (paid) bPlayer.addCooldown(this);
        }
    }

    @Override public void remove() {
        if (BloodRules.drill_end(2, relocating, ending, paid, interrupted) == 1) interrupted = true;
        else end(false);
    }

    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.EarthMole_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> ending;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthMole.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthMole.isHarmlessAbility; }
    @Override public String getName() { return "EarthMole"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
}
