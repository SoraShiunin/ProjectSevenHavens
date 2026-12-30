package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.Momentum;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.BlockSource;

/** Ground-following ride. The crest is visual and never supplies an extra step across a gap. */
public final class EarthSurf extends EarthAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Earth.EarthSurf.";
    private final List<BlockDisplay> crest = new ArrayList<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SPEED) private double speed;
    private int duration;
    private double floor;
    private double brake;
    private final double[] stridePlan = new double[30];
    private final double[] supportBounds = new double[2];
    private double supportLevel = Double.NaN;
    private final int[] soundTiming = new int[3];
    final int slot;
    private Location last;

    public EarthSurf(Player player) {
        super(player);
        slot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        var gate762 = BloodGate.EarthSurf_EarthSurf_gate1.observe(player == null);
        if (gate762.probe == 2) gate762 = gate762.observe(player.isSprinting());
        if (gate762.probe == 3) gate762 = gate762.observe(player.isSneaking());
        if (gate762.accept()) return;
        CastChecks.open(this, () -> {
            cooldown = BloodRules.hover_launch(getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_EarthSurf_Cooldown), soundTiming);
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_EarthSurf_Duration_Millis, BloodTuning.Limit_EarthSurf_Duration_Cap);
            speed = CastChecks.number(CONFIG + "Speed", BloodTuning.Limit_EarthSurf_Speed_Initial, BloodTuning.Limit_EarthSurf_Speed_Min, BloodTuning.Limit_EarthSurf_Speed_Max);
            last = player.getLocation();
            Surface base = support(last, last.getY());
            var decision474 = BloodGate.EarthSurf_EarthSurf_decision1.observe(base == null);
            if (decision474.probe == 2) decision474 = decision474.observe(canRide());
            if (decision474.probe == 3) decision474 = decision474.observe(BloodRules.hover_step(last.getY(), base.top, false));
            if (decision474.accept()) return;
            floor = base.top;
            start(false);
            if (!CastChecks.active(this)) return;
            var decision475 = BloodGate.EarthSurf_EarthSurf_decision2.observe(player.isSprinting());
            if (decision475.probe == 2) decision475 = decision475.observe(player.isSneaking());
            if (decision475.probe == 3) decision475 = decision475.observe(canRide());
            if (decision475.probe == 4) decision475 = decision475.observe(BloodRules.smash_surf_stage(true, 0, duration, false, last.distanceSquared(player.getLocation())));
            if (decision475.probe == 5) decision475 = decision475.observe(base.equals(support(last, floor)));
            if (decision475.probe == 6) decision475 = decision475.observe(render(base.block, CastChecks.horizontal(player), 0));
            if (decision475.probe == 7) decision475 = decision475.observe(CastChecks.pay(this));
            if (decision475.accept()) {
                remove();
                return;
            }
            displayMotion.launched();
            bPlayer.addCooldown(this);
            nextSound = soundTiming[0];
            playEarthbendingSound(last);
        });
    }

    private boolean canRide() {
        var decision476 = BloodGate.EarthSurf_canRide_decision1.observe(BloodRules.hover_rider(player.isInWater(), player.isInsideVehicle(), player.isFlying(), player.isGliding(), player.isSwimming(), player.isRiptiding(), player.getWorld() == last.getWorld()));
        if (decision476.probe == 2) decision476 = decision476.observe(EarthInput.bound(player, slot, getName()));
        return decision476.accept();
    }

    // The top of a bottom slab is half a block below the top of its grid cell.
    // Keep the actual contact height as the reference until the rider reaches the step.
    private static final double MAX_RISE = BloodTuning.Constant_EarthSurf_MAX_RISE;
    private static final double EPS = BloodTuning.Constant_EarthSurf_EPS;
    private record Surface(Block block, double top) {}

    private boolean bendable(Block block) {
        var policy = BloodGate.EarthSurf_bendable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block.getType().isSolid();
                case 2 -> block.isLiquid();
                case 3 -> isWater(block.getBlockData());
                case 4 -> EarthPatch.canSelect(player, getName(), block);
                case 5 -> CastChecks.permitted(this, block.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static double top(Block block, Location at) {
        return GeneralMethods.collisionTop(block, at);
    }

    private Surface support(Location at, double level) {
        // Cache only the numeric bounds. Every probe still reads live terrain.
        if (supportLevel != level) {
            BloodRules.hover_column(level, MAX_RISE, EPS, supportBounds);
            supportLevel = level;
        }
        int upper = Location.locToBlock(supportBounds[0]);
        int lower = Location.locToBlock(supportBounds[1]);
        double[] probe = new double[1];
        Location sample = at.clone();
        for (int y = upper; y >= lower; y--) {
            sample.setY(y + .5);
            if (!BlockSource.loaded(sample)) return null;
            Block block = sample.getBlock();
            var gate763 = BloodGate.EarthSurf_support_gate1.observe(block.isLiquid());
            if (gate763.probe == 2) gate763 = gate763.observe(isWater(block.getBlockData()));
            if (gate763.accept()) return null;
            if (block.isPassable()) continue;
            double height = top(block, at);
            int contact = BloodRules.finallandscape_surface(level, MAX_RISE, EPS, y, height, probe);
            if (contact == 0) continue;
            var gate764 = BloodGate.EarthSurf_support_gate2.observe(contact < 0);
            if (gate764.probe == 2) gate764 = gate764.observe(bendable(block));
            if (gate764.accept()) return null;
            if (contact == 2) {
                // A bendable cap cannot turn glass, a protected wall or a gap into a ramp.
                Block riser = block.getRelative(0,-1,0);
                var gate765 = BloodGate.EarthSurf_support_gate3.observe(bendable(riser));
                if (gate765.probe == 2) gate765 = gate765.observe(top(riser, at) < probe[0]);
                if (gate765.accept()) return null;
            }
            return new Surface(block, height);
        }
        return null;
    }

    private boolean clearRise(Vector forward, double stride, double rise) {
        double[] probes = new double[stridePlan.length];
        int end = BloodRules.deepcave_rise(rise, EPS, stridePlan, probes);
        if (end < 0) return false;
        Vector lift = new Vector(0, probes[0], 0);
        if (!CastChecks.canMove(this, player, lift)) return false;
        var raised = player.getBoundingBox().shift(lift).expand(probes[1]);
        for (int p = 2; p < end; p += 3) {
            var body = raised.clone().shift(probes[p], probes[p + 1], probes[p + 2]);
            if (!CastChecks.clearBody(this, player, body, null)) return false;
        }
        return !isRemoved();
    }

    @Override public void progress() {
        var gate766 = BloodGate.EarthSurf_progress_gate1.observe(CastChecks.maintain(this, true));
        if (gate766.probe == 2) gate766 = gate766.observe(canRide());
        if (gate766.accept()) { remove(); return; }
        boolean shift = player.isSneaking();
        long age = getRunningTicks();
        double reach = BloodRules.finallandscape_ride(age, duration, shift);
        var gate767 = BloodGate.EarthSurf_progress_gate2.observe(reach < 0);
        if (gate767.probe == 2) gate767 = gate767.observe(player.getLocation().distanceSquared(last) > reach);
        if (gate767.accept()) { remove(); return; }
        Location feet = player.getLocation();
        Surface base = support(feet, floor);
        if (base == null) { remove(); return; }
        var input = player.getCurrentInput();
        boolean backward = input != null && input.isBackward();
        double width = player.getWidth();
        // World access can reenter this cast via another plugin. Consume a per-tick copy.
        double[] scan = new double[64];
        int count = BloodRules.smash_stride(feet.getY(), base.top, MAX_RISE, speed, backward, brake, width, scan);
        var gate768 = BloodGate.EarthSurf_progress_gate3.observe(count < 0);
        if (gate768.probe == 2) gate768 = gate768.observe(count > (scan.length - 4) / 3);
        if (gate768.accept()) {
            scan = new double[Math.max(30, 4 + 3 * Math.abs(count))];
            count = BloodRules.smash_stride(feet.getY(), base.top, MAX_RISE, speed, backward, brake, width, scan);
        }
        if (count <= 0) { remove(); return; }
        floor = base.top;
        Vector forward = CastChecks.horizontal(player);
        brake = scan[0];
        double stride = scan[1];
        if (!BloodRules.hover_corridor(count, feet.getX(), feet.getY(), feet.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), scan)) { remove(); return; }
        Block checked = base.block;
        for (int i = 4, p = 4; i < count + 4; i++, p += 3) {
            Location at = feet.clone();
            at.setX(scan[p]); at.setY(scan[p + 1]); at.setZ(scan[p + 2]);
            var gate769 = BloodGate.EarthSurf_progress_gate4.observe(at.getBlockX() == checked.getX());
            if (gate769.probe == 2) gate769 = gate769.observe(at.getBlockZ() == checked.getZ());
            if (gate769.probe == 3) gate769 = gate769.observe(checked.getType().isOccluding());
            if (gate769.accept()) {
                scan[i] = scan[i - 1];
                continue;
            }
            Surface next = support(at, floor);
            if (next == null) { remove(); return; }
            checked = next.block;
            scan[i] = next.top;
        }
        double[] coast = new double[2];
        int slope = BloodRules.finallandscape_slope(feet.getY(), count, forward.getX(), forward.getY(), forward.getZ(), scan, coast);
        if (slope == -2) { remove(); return; }
        System.arraycopy(scan, 0, stridePlan, 0, stridePlan.length);
        double rise = scan[4];
        Vector motion = new Vector(stridePlan[0], stridePlan[1], stridePlan[2]);
        var gate770 = BloodGate.EarthSurf_progress_gate5.observe(slope > 0);
        if (gate770.probe == 2) gate770 = gate770.observe(clearRise(forward, stride, stridePlan[3]));
        if (gate770.accept()) { remove(); return; }
        if (slope < 0) {
            Vector down = motion.clone().setY(stridePlan[3]);
            if (CastChecks.canMove(this, player, down)) motion = down;
        }
        var gate771 = BloodGate.EarthSurf_progress_gate6.observe(CastChecks.moveSelf(this, motion));
        if (gate771.probe == 2) gate771 = gate771.observe(render(base.block, forward, rise));
        if (gate771.accept()) { remove(); return; }
        Vector carried = motion.lengthSquared() > coast[0] && motion.getY() <= coast[1] ? player.getVelocity() : motion;
        if (BloodRules.smash_coast(motion.getY(), motion.lengthSquared(), stride,
                carried.getX(), carried.getZ(), stridePlan)) {
            Momentum.carry(player, carried.setX(stridePlan[0]).setY(0).setZ(stridePlan[1]));
        } else Momentum.clear(player);
        rumble(base.block, feet);
        last = feet;
    }

    private double yaw, distanceSinceSound;
    private long nextSound;

    private void rumble(Block base, Location feet) {
        if (!getConfig().getBoolean("Properties.Earth.PlaySound")) return;
        boolean due = BloodRules.smash_rumble(getRunningTicks(), nextSound, distanceSinceSound, feet.distance(last), stridePlan);
        distanceSinceSound = stridePlan[0];
        if (!due) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        var material = base.getBlockData().getSoundGroup();
        var sound = random.nextBoolean() ? material.getStepSound() : material.getHitSound();
        double volume = getConfig().getDouble("Properties.Earth.EarthSound.Volume", BloodTuning.Read_Properties_Earth_EarthSound_Volume);
        var world = feet.getWorld();
        float pitch = BloodRules.hover_tone(volume, random.nextFloat(), stridePlan);
        world.playSound(feet, sound, (float) stridePlan[0], pitch);
        nextSound = BloodRules.hover_deadline(getRunningTicks(), random.nextInt(soundTiming[1], soundTiming[2]));
        distanceSinceSound = 0;
    }

    // The client takes three ticks to reach a display destination. Aim for where the
    // rider will be at the end of that interval, keeping the simulation at their feet.
    private Vector crestLead(Location feet, double rise) {
        Vector step = player.getVelocity();
        double[] path = new double[3 + 12 * DisplayMotion.TICKS];
        int samples = BloodRules.hover_lead(rise, step.getX(), step.getY(), step.getZ(),
                feet.getX(), feet.getY(), feet.getZ(), last.getX(), last.getY(), last.getZ(),
                brake, DisplayMotion.TICKS, EPS, path);
        Vector direction = new Vector(path[0], path[1], path[2]);
        if (samples < 0) return direction;
        double safe = 0;
        for (int i = 0, p = 3; i < samples; i++, p += 3) {
            Location probe = feet.clone();
            probe.setX(path[p]); probe.setY(path[p + 1]); probe.setZ(path[p + 2]);
            Surface at = support(probe, floor);
            var liveBranch317 = BloodGate.EarthSurf_crestLead_branch1.observe(at == null);
            if (liveBranch317.probe == 2) liveBranch317 = liveBranch317.observe(BloodRules.hover_step(floor, at.top, true));
            if (liveBranch317.accept()) break;
            safe = path[3 + 3 * samples + i];
        }
        return direction.multiply(safe);
    }

    private boolean render(Block base, Vector forward, double rise) {
        Location feet = player.getLocation();
        var data = base.getBlockData();
        // Sample the air by the rider's head. The lower edges of the plates intersect the ground.
        Block air = player.getEyeLocation().getBlock();
        int blocks = air.getLightFromBlocks(), sky = air.getLightFromSky();
        double targetYaw = Math.atan2(forward.getX(), forward.getZ());
        double[] plates = new double[6 * 11], trig = new double[6 * 3];
        yaw = BloodRules.hover_light(crest.isEmpty(), yaw, targetYaw, blocks, sky, plates);
        var light = new org.bukkit.entity.Display.Brightness((int) plates[0], (int) plates[1]);
        double turn = Math.atan2(Math.sin(plates[2]), Math.cos(plates[2]));
        yaw = BloodRules.smash_crest(yaw, turn, getRunningTicks(), plates);
        var decision477 = BloodGate.EarthSurf_render_decision1.observe(displayMotion.due());
        if (decision477.probe == 2) decision477 = decision477.observe(crest.isEmpty());
        boolean sample = decision477.accept();
        Vector lead = sample && !crest.isEmpty() ? crestLead(feet, rise) : null;
        for (int n = 0; n < 6; n++) {
            trig[3 * n] = Math.cos(plates[11 * n + 7]);
            trig[3 * n + 1] = Math.sin(plates[11 * n + 7]);
            trig[3 * n + 2] = Math.sin(plates[11 * n + 8]);
        }
        int count = BloodRules.hover_pose(turn, brake, feet.getX(), feet.getY(), feet.getZ(), trig, plates);
        if (count == 0) return false;
        for (int n = 0; n < count; n++) {
            int p = 11 * n;
            float width = (float) plates[p + 3], height = (float) plates[p + 10], depth = (float) plates[p + 4];
            Location center = feet.clone();
            center.setX(plates[p]); center.setY(plates[p + 1]); center.setZ(plates[p + 2]);
            Quaternionf rotation = sample ? new Quaternionf().rotateY((float) plates[p + 7])
                    .rotateX((float) plates[p + 5]).rotateZ((float) plates[p + 6]) : null;
            boolean draw = sample;
            BlockDisplay tile;
            if (crest.size() <= n) {
                tile = MovingBlock.spawn(this, center, data, .7f);
                if (tile == null) return false;
                crest.add(tile);
            } else {
                tile = crest.get(n);
                Location destination = center;
                if (lead != null) {
                    if (!CastChecks.permitted(this, center)) return false;
                    Location predicted = center.clone().add(lead);
                    if (CastChecks.permitted(this, predicted)) destination = predicted;
                }
                var decision478 = BloodGate.EarthSurf_render_decision2.observe(sample);
                if (decision478.probe == 2) decision478 = decision478.observe(displayMotion.pose(n, tile, destination, width, height, depth, rotation));
                draw = decision478.accept();
                if (!MovingBlock.move(this, tile, destination, draw)) return false;
                var effectGate128 = BloodGate.EarthSurf_render_effect1.observe(sample);
                if (effectGate128.probe == 2) effectGate128 = effectGate128.observe(tile.getBlock().getMaterial() != base.getType());
                if (effectGate128.accept()) tile.setBlock(data);
            }
            var effectGate129 = BloodGate.EarthSurf_render_effect2.observe(sample);
            if (effectGate129.probe == 2) effectGate129 = effectGate129.observe(light.equals(tile.getBrightness()));
            if (effectGate129.accept()) tile.setBrightness(light);
            if (draw) {
                MovingBlock.pose(tile, width, height, depth, rotation);
            }
            if (plates[p + 9] > 0) {
                center.getWorld().spawnParticle(Particle.BLOCK, center, 3, .15,.11,.14,.035,data);
                if (plates[p + 9] == 2)
                    center.getWorld().spawnParticle(Particle.DUST_PLUME, center, 1, .10,.05,.10,.01);
            }
        }
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (BlockDisplay display : crest) display.remove();
            crest.clear();
        }
    }

    @Override public String getName() { return "EarthSurf"; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EarthSurf.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthSurf.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthSurf.isHarmlessAbility; }
}
