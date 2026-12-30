package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Hold the drawn block by the hand, send it on release, and steer it back by sneaking again. */
public final class Stream extends WaterLash {
    private static final int UNITS = WaterSourceVolume.finiteUnits(3);
    private static final double REACH = BloodTuning.Constant_Stream_REACH;
    private Location exit;
    private boolean arrived;
    private boolean dispatched;
    private boolean recalling;
    private final int duration;
    private long activeFrom;
    private final double[] motion = new double[6];

    public Stream(Player player) {
        super(player);
        duration = Math.clamp(Wilds.ticks(this, "duration", BloodTuning.Wilds_Stream_Duration), BloodTuning.Rule_Stream_Bounds_duration_Min, BloodTuning.Rule_Stream_Bounds_duration_Max);
        begin(UNITS, REACH, true, true);
    }

    void beginDraw() {
        exit = head;
        gather();
    }

    private Location hand(Vector forward) {
        Location chest = player.getLocation().add(0, 1, 0);
        double reach = BlockSource.openReach(chest, forward, 3);
        // Stop short enough for the travel sweep to remain above shallow beds.
        BloodRules.flood_hand(reach, forward.getX(), forward.getY(), forward.getZ(), motion);
        return chest.add(motion[0], motion[1], motion[2]);
    }

    /** Clear the selected face before turning toward the hand. The patch stays intact in transit. */
    private boolean gather() {
        var gate2456 = BloodGate.Stream_gather_gate1.observe(validDraw(REACH));
        if (gate2456.probe == 2) gate2456 = gate2456.observe(Stamina.canAffordActivation(player, this));
        if (gate2456.accept()) { remove(); return false; }
        Location next = exit != null ? exit : hand(GeneralMethods.getBendingEye(player).getDirection());
        WaterIntake.Status status = WaterIntake.step(this, getSourceBlock(), next, exit == null);
        int leg = BloodRules.surge_intake(status == WaterIntake.Status.BLOCKED, false,
                status == WaterIntake.Status.MOVING, exit != null);
        if (leg < 0) { remove(); return false; }
        if (leg == 0) {
            head = WaterIntake.head(this);
            return false;
        }
        head = next;
        if (leg == 1) {
            exit = null;
            return false;
        }
        if (!validDraw(REACH)) { remove(); return false; }
        draw(UNITS);
        var gate2457 = BloodGate.Stream_gather_gate2.observe(paid);
        if (gate2457.probe == 2) gate2457 = gate2457.observe(CastChecks.active(this));
        if (gate2457.accept()) { remove(); return false; }
        activeFrom = getRunningTicks();
        arrived = true;
        playWaterbendingSound(head);
        return true;
    }

    @Override public void progress() {
        if (player.getHealth() < initialHealth - 2) { remove(); return; }
        var gate2458 = BloodGate.Stream_progress_gate1.observe(paid);
        if (gate2458.probe == 2) gate2458 = gate2458.observe(gather());
        if (gate2458.accept()) return;
        if (!maintain()) { remove(); return; }
        boolean held = player.isSneaking();
        int phase = BloodRules.flood_stream_tick(getRunningTicks(), activeFrom, duration, held, arrived,
                held ? 0 : head.distanceSquared(player.getLocation()), range);
        if (phase == 0) { finish(); return; }
        if (!due(phase == 1 ? WaterPace.UTILITY : WaterPace.ATTACK)) return;
        Vector forward = GeneralMethods.getBendingEye(player).getDirection();
        Vector goal = held ? hand(forward).toVector() : forward;
        int flags = BloodRules.tidepool_stream(held, dispatched, arrived, held ? head.distanceSquared(player.getLocation()) : 0,
                head.getX(), head.getY(), head.getZ(), goal.getX(), goal.getY(), goal.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), motion);
        arrived = (flags & 1) != 0;
        dispatched = (flags & 2) != 0;
        recalling = (flags & 4) != 0;
        advance(new Vector(motion[0], motion[1], motion[2]), new Vector(motion[3], motion[4], motion[5]), !arrived);
        var gate2459 = BloodGate.Stream_progress_gate2.observe(recalling);
        if (gate2459.probe == 2) gate2459 = gate2459.observe(isCollidable());
        if (gate2459.accept()) {
            Location center = head.getBlock().getLocation().add(.5, .5, .5);
            double[] splash = new double[8];
            int count = BloodRules.tidepool_recall(getRunningTicks(), Math.TAU, splash);
            for (int i = 0; i < count; i++) {
                double angle = splash[i+2];
                center.getWorld().spawnParticle(Particle.SPLASH, center.getX() + splash[0] * Math.cos(angle),
                        center.getY() + splash[1], center.getZ() + splash[0] * Math.sin(angle), 1, 0, 0, 0, 0);
            }
        }
    }

    boolean recalling() { return recalling; }

    @Override public boolean isCollidable() {
        var policy = BloodGate.Stream_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> arrived;
                case 2 -> super.isCollidable();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public String getName() { return "Stream"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Stream.getCooldown); }
}
