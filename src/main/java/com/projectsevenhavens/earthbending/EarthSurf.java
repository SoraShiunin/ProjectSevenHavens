package com.projectsevenhavens.earthbending;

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
    final int slot;
    private Location last;

    public EarthSurf(Player player) {
        super(player);
        slot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        if (player == null || !player.isSprinting() || player.isSneaking()) return;
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2500));
            duration = CastChecks.ticks(CONFIG + "Duration", 12000, 1200);
            speed = CastChecks.number(CONFIG + "Speed", .72, .15, 1.25);
            last = player.getLocation();
            Surface base = support(last, last.getY());
            if (base == null || !canRide() || Math.abs(last.getY() - base.top) > .12) return;
            floor = base.top;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!player.isSprinting() || player.isSneaking() || !canRide() || last.distanceSquared(player.getLocation()) > .01 || !base.equals(support(last, floor))
                    || !render(base.block, CastChecks.horizontal(player), 0) || !CastChecks.pay(this)) {
                remove();
                return;
            }
            displayMotion.launched();
            bPlayer.addCooldown(this);
            nextSound = 28;
            playEarthbendingSound(last);
        });
    }

    private boolean canRide() {
        return !player.isInWater() && !player.isInsideVehicle() && !player.isFlying()
                && !player.isGliding() && !player.isSwimming() && !player.isRiptiding()
                && player.getWorld() == last.getWorld() && EarthInput.bound(player, slot, getName());
    }

    // The top of a bottom slab is half a block below the top of its grid cell.
    // Keep the actual contact height as the reference until the rider reaches the step.
    private static final double MAX_RISE = 1.5;
    private static final double EPS = .0001;
    private record Surface(Block block, double top) {}

    private boolean bendable(Block block) {
        return block.getType().isSolid() && !block.isLiquid() && !isWater(block.getBlockData())
                && EarthPatch.canSelect(player, getName(), block) && CastChecks.permitted(this, block.getLocation());
    }

    static double top(Block block, Location at) {
        return GeneralMethods.collisionTop(block, at);
    }

    private Surface support(Location at, double level) {
        int upper = Location.locToBlock(level + MAX_RISE - EPS);
        int lower = Location.locToBlock(level - 1 - EPS);
        Location sample = at.clone();
        for (int y = upper; y >= lower; y--) {
            sample.setY(y + .5);
            if (!BlockSource.loaded(sample)) return null;
            Block block = sample.getBlock();
            if (block.isLiquid() || isWater(block.getBlockData())) return null;
            if (block.isPassable()) continue;
            double height = top(block, at);
            if (!Double.isFinite(height)) continue;
            if (height > level + MAX_RISE + EPS || height < level - 1 - EPS || !bendable(block)) return null;
            if (y > level + EPS) {
                // A bendable cap cannot turn glass, a protected wall or a gap into a ramp.
                Block riser = block.getRelative(0,-1,0);
                if (!bendable(riser) || top(riser, at) < y - EPS) return null;
            }
            return new Surface(block, height);
        }
        return null;
    }

    private boolean clearRise(Vector forward, double stride, double rise) {
        Vector lift = new Vector(0, rise, 0);
        if (!CastChecks.canMove(this, player, lift)) return false;
        var raised = player.getBoundingBox().shift(lift).expand(-EPS);
        int steps = (int) Math.ceil(stride / .16);
        for (int i = 1; i <= steps; i++) {
            var body = raised.clone().shift(forward.clone().multiply(stride * i / steps));
            if (!CastChecks.clearBody(this, player, body, null)) return false;
        }
        return !isRemoved();
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true) || !canRide() || player.isSneaking() || getRunningTicks() >= duration
                || player.getLocation().distanceSquared(last) > 4) { remove(); return; }
        Location feet = player.getLocation();
        Surface base = support(feet, floor);
        if (base == null || feet.getY() < base.top - .12 || feet.getY() > base.top + MAX_RISE + .12) {
            remove();
            return;
        }
        floor = base.top;
        Vector forward = CastChecks.horizontal(player);
        var input = player.getCurrentInput();
        brake = input != null && input.isBackward() ? Math.min(1, brake + .25) : Math.max(0, brake - 1d / 6);
        double stride = Math.clamp(speed, .1, 1.25) * (1 - .65 * brake);
        double reach = stride + player.getWidth() / 2;
        int check = (int) Math.ceil(reach / .16);
        double highest = floor;
        Block checked = base.block;
        for (int i = 1; i <= check; i++) {
            Location at = feet.clone().add(forward.clone().multiply(reach * i / check));
            // Full cubes have the same support height everywhere in this column.
            if (at.getBlockX() == checked.getX() && at.getBlockZ() == checked.getZ()
                    && checked.getType().isOccluding()) continue;
            Surface next = support(at, floor);
            if (next == null) { remove(); return; }
            checked = next.block;
            highest = Math.max(highest, next.top);
        }
        // Clear the riser first. Descend only after the rear of the body has cleared the lip.
        double rise = highest - feet.getY();
        if (rise > .025 && !clearRise(forward, stride, rise + .01)) { remove(); return; }
        Vector motion = rise > .025 ? new Vector(0, Math.min(.58, rise + .01), 0) : forward.clone().multiply(stride);
        if (rise < -.05) {
            Vector down = motion.clone().setY(Math.max(-.48, rise + .01));
            if (CastChecks.canMove(this, player, down)) motion = down;
        }
        if (!CastChecks.moveSelf(this, motion) || !render(base.block, forward, rise)) { remove(); return; }
        if (motion.lengthSquared() > .001 && motion.getY() <= 0) {
            Vector carried = player.getVelocity().setY(0);
            if (carried.lengthSquared() > stride * stride) carried.normalize().multiply(stride);
            Momentum.carry(player, carried);
        } else Momentum.clear(player);
        rumble(base.block, feet);
        last = feet;
    }

    // A broad leading plate, two split shoulders and three smaller pieces of receding earth.
    // The local Z axis points forward. The tail lags behind the turn of the front plate.
    private record Slab(double side, double back, double rise, float width, float depth, float pitch, float bank) {}
    private static final List<Slab> RIDGE = List.of(
            new Slab(0, -.19, .035, .96f, .85f, .20f, 0),
            new Slab(-.51, .23, .105, .52f, .84f, .34f, -.34f),
            new Slab(.51, .23, .105, .52f, .84f, .34f, .34f),
            new Slab(0, .51, .155, .71f, .75f, .45f, 0),
            new Slab(-.29, .96, .105, .43f, .53f, -.26f, -.21f),
            new Slab(.29, 1.06, .08, .39f, .52f, -.32f, .26f));
    private double yaw, distanceSinceSound;
    private long nextSound;

    private void rumble(Block base, Location feet) {
        if (!getConfig().getBoolean("Properties.Earth.PlaySound")) return;
        distanceSinceSound += feet.distance(last);
        if (getRunningTicks() < nextSound || distanceSinceSound < 7) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        var material = base.getBlockData().getSoundGroup();
        var sound = random.nextBoolean() ? material.getStepSound() : material.getHitSound();
        float volume = (float) Math.clamp(getConfig().getDouble("Properties.Earth.EarthSound.Volume", 1) * .28, 0, .45);
        feet.getWorld().playSound(feet, sound, volume, .64f + random.nextFloat() * .24f);
        nextSound = getRunningTicks() + random.nextInt(26, 43);
        distanceSinceSound = 0;
    }

    // The client takes three ticks to reach a display destination. Aim for where the
    // rider will be at the end of that interval, keeping the simulation at their feet.
    private Vector crestLead(Location feet, double rise) {
        Vector step = player.getVelocity();
        if (rise > .025) return new Vector(0, Math.clamp(step.getY() * DisplayMotion.TICKS, 0, rise), 0);
        step.setY(0);
        double speedNow = step.length();
        if (speedNow < EPS) return step;
        Vector direction = step.multiply(1 / speedNow);
        double travelled = feet.toVector().subtract(last.toVector()).dot(direction);
        // Blend in actual progress on straight runs. Braking and reversals take effect immediately.
        if (travelled > 0 && brake == 0) speedNow += .5 * (travelled - speedNow);
        double reach = Math.min(1.25, speedNow) * DisplayMotion.TICKS;
        double safe = 0;
        int samples = (int) Math.ceil(reach / .5);
        for (int i = 1; i <= samples; i++) {
            double distance = reach * i / samples;
            Surface at = support(feet.clone().add(direction.clone().multiply(distance)), floor);
            if (at == null || Math.abs(at.top - floor) > .025) break;
            safe = distance;
        }
        return direction.multiply(safe);
    }

    private boolean render(Block base, Vector forward, double rise) {
        Location feet = player.getLocation();
        var data = base.getBlockData();
        // Sample the air by the rider's head. The lower edges of the plates intersect the ground.
        Block air = player.getEyeLocation().getBlock();
        var light = new org.bukkit.entity.Display.Brightness(
                Math.max(8, air.getLightFromBlocks()), Math.max(7, air.getLightFromSky()));
        double targetYaw = Math.atan2(forward.getX(), forward.getZ());
        if (crest.isEmpty()) yaw = targetYaw;
        double turn = Math.atan2(Math.sin(targetYaw - yaw), Math.cos(targetYaw - yaw));
        yaw += turn * .48;
        boolean sample = displayMotion.due() || crest.isEmpty();
        Vector lead = sample && !crest.isEmpty() ? crestLead(feet, rise) : null;
        for (int n = 0; n < RIDGE.size(); n++) {
            Slab piece = RIDGE.get(n);
            double angle = yaw + turn * Math.clamp(.4 - piece.back * .5, -.2, .5);
            double sway = Math.sin(getRunningTicks() * .29 - piece.back * 2.8 + piece.side);
            double cos = Math.cos(angle), sin = Math.sin(angle);
            Location center = feet.clone().add(cos * piece.side - sin * piece.back,
                    Math.max(.012, (piece.rise + sway * .036) * (1 - .7 * brake)), -sin * piece.side - cos * piece.back);
            Quaternionf rotation = sample ? new Quaternionf().rotateY((float) angle)
                    .rotateX((piece.pitch + (float) sway * .045f) * (float) (1 - .55 * brake))
                    .rotateZ(piece.bank + (float) Math.clamp(-turn * .09, -.18, .18)) : null;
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
                draw = sample && displayMotion.pose(n, tile, destination, piece.width, n < 4 ? .35f : .22f, piece.depth, rotation);
                if (!MovingBlock.move(this, tile, destination, draw)) return false;
                if (sample && tile.getBlock().getMaterial() != base.getType()) tile.setBlock(data);
            }
            if (sample && !light.equals(tile.getBrightness())) tile.setBrightness(light);
            if (draw) {
                MovingBlock.pose(tile, piece.width, n < 4 ? .35f : .22f, piece.depth, rotation);
            }
            if ((n == 4 || n == 5) && (n + getRunningTicks()) % 2 == 0) {
                center.getWorld().spawnParticle(Particle.BLOCK, center, 3, .15,.11,.14,.035,data);
                if (getRunningTicks() % 3 == 0)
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
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
