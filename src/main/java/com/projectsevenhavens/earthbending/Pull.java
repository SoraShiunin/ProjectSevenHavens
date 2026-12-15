package com.projectsevenhavens.earthbending;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;

/** Draw an exposed patch toward a short-lived, caster-owned hold. The original holes never change owners. */
public final class Pull extends EarthAbility {
    private static final String CONFIG = "Abilities.Earth.Pull.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    private EarthPatch patch;
    private int duration;
    int slot;
    private long readyAt;

    public static void punch(Player player) {
        Pull held = getAbility(player, Pull.class);
        if (held != null) held.remove();
        else new Pull(player);
    }

    public Pull(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = CastChecks.number(CONFIG + "SelectRange", 14, 1, 24);
            speed = CastChecks.number(CONFIG + "Speed", 1.1, .3, 3);
            duration = CastChecks.ticks(CONFIG + "HoldDuration", 5000, 400);
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2400));
            slot = bPlayer.getCurrentSlot() + 1;
            Location eye = GeneralMethods.getBendingEye(player);
            patch = new EarthPatch(this, eye, range, Math.clamp(getConfig().getInt(CONFIG + "MaxBlocks", 3), 1, 3));
            if (!patch.select(eye)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!patch.extract() || !planRetrieval() || !patch.show() || !patch.hold() || !CastChecks.pay(this)) { remove(); return; }
            patch.remember();
            bPlayer.addCooldown(this);
            if (!isRemoved()) playEarthbendingSound(getLocation());
        });
    }

    public static boolean canSelect(Player player, Block block) {
        return EarthPatch.canSelect(player, "Pull", block);
    }

    private Location hand(EarthPatch.Stone stone, Location eye, Vector facing) {
        Vector side = new Vector(-facing.getZ(), 0, facing.getX());
        for (double offset : new double[] {1.7, 1.18, .76}) {
            Location target = eye.clone().add(facing.clone().multiply(offset)).subtract(0, .56, 0)
                    .add(side.clone().multiply(stone.lane * .94)).add(0, stone.lane == 0 ? 0 : .18, 0);
            Vector ray = target.toVector().subtract(eye.toVector());
            double distance = ray.length();
            if (stone.clear(target) && com.projectsevenhavens.util.BlockSource.clearAim(eye, ray.normalize(), distance, null))
                return target;
        }
        return null;
    }

    private boolean planRetrieval() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector facing = CastChecks.horizontal(player);
        int n = 0;
        for (var stone : List.copyOf(patch.stones)) {
            stone.lane = n == 0 ? 0 : n == 1 ? 1 : -1;
            Location target = hand(stone, eye, facing);
            if (target == null || !stone.planRetrieval(target)) {
                if (n == 0) return false;
                patch.returnStone(stone);
            } else n++;
        }
        patch.lift = 0; // Each retrieval owns its exit. A later throw starts from the actual hold.
        return !isRemoved() && n != 0;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !EarthInput.bound(player, slot, getName()) || !patch.intact()
                || (patch.ready ? getRunningTicks() - readyAt >= duration : getRunningTicks() >= 100)) {
            remove();
            return;
        }
        Vector facing = CastChecks.horizontal(player);
        Location eye = GeneralMethods.getBendingEye(player);
        boolean settled = true;
        for (var stone : List.copyOf(patch.stones)) {
            if (isRemoved()) return;
            Location target = stone.waypoint != null ? stone.waypoint : hand(stone, eye, facing);
            if (target == null || stone.center.distanceSquared(eye) > (range + 3) * (range + 3)
                    || !stone.approach(target, speed)) {
                patch.returnStone(stone);
                continue;
            }
            if (stone.waypoint != null) {
                if (stone.center.distanceSquared(target) < .000001) stone.waypoint = null;
                settled = false;
            } else settled &= stone.center.distanceSquared(target) < .02;
        }
        if (isRemoved() || patch.stones.isEmpty()) { remove(); return; }
        if (settled && !patch.ready) {
            patch.ready = true;
            readyAt = getRunningTicks();
            playEarthbendingSound(getLocation());
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally { if (patch != null) patch.close(this); }
    }

    @Override public ElementalPart elementAt(Location point) {
        if (patch != null) for (var stone : patch.stones)
            if (stone.center.equals(point)) return ElementalPart.earth(stone.data.getMaterial(), ElementalPart.State.HELD);
        return ElementalPart.NONE;
    }

    public boolean isReady() { return patch != null && patch.ready && !isRemoved(); }
    public List<Block> getSourceBlocks() { return patch == null ? List.of() : patch.sources(); }
    @Override public String getName() { return "Pull"; }
    @Override public Location getLocation() { return patch == null ? null : patch.location(); }
    @Override public List<Location> getLocations() { return patch == null ? List.of() : patch.locations(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
