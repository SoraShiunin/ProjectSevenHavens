package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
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
    private static final double EPS = 1e-5;
    private static final int CAP = 512;
    private final List<Location> route = new ArrayList<>();
    private Location start, last;
    private int duration, slot, opened;
    private boolean paid, relocating, ending, interrupted;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public EarthMole(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!rideable() || hasAbility(player, Dig.class)) return;
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, 2000);
            duration = Math.clamp(Wilds.ticks(this, "duration", 260), 1, 1200);
            speed = Wilds.number(this, "speed", .5);
            last = start = player.getLocation();
            if (depth() >= 2) start(false);
        });
    }

    private boolean rideable() {
        return TunnelCut.mobile(this) && !player.isSwimming() && player.getWidth() < .99 && player.getHeight() <= 2;
    }

    private boolean supported(Block block) {
        if (!TempBlock.loaded(block) || block.isPassable() || block.getType() == Material.MAGMA_BLOCK
                || block.getType() == Material.CACTUS || block.getType() == Material.CAMPFIRE
                || block.getType() == Material.SOUL_CAMPFIRE || !EarthColumnGuard.canReadDryCell(this, block)) return false;
        return block.getCollisionShape().getBoundingBoxes().stream().anyMatch(box -> box.getMaxY() >= 1 - EPS);
    }

    private boolean passage(Block block) {
        if (!TunnelCut.dry(this, block)) return false;
        var layer = TempBlock.get(block);
        return layer == null ? EarthColumnGuard.unclaimed(block)
                : layer.isExposed() && layer.getAbility().orElse(null) == this;
    }

    /** Stop above a solid floor. Never drop a player into the void or an undiscovered liquid pocket. */
    private int depth() {
        if (!player.isOnGround() || !EarthAim.loaded(start)) return 0;
        int deepest = 0;
        for (int down = 1; down <= 4; down++) {
            Block block = start.getBlock().getRelative(0, -down, 0);
            if (!(down > 1 && passage(block)) && TunnelCut.select(this, block) == null) break;
            if (supported(block.getRelative(0, -1, 0))) deepest = down;
        }
        return deepest;
    }

    private static Location center(Location feet) {
        Location result = feet.clone();
        result.setX(feet.getBlockX() + .5);
        result.setZ(feet.getBlockZ() + .5);
        return result;
    }

    private boolean nearby() {
        return CastChecks.active(this) && player.getWorld() == last.getWorld()
                && player.getLocation().distanceSquared(last) <= 9 && rideable();
    }

    private boolean relocate(Location to) {
        if (!CastChecks.active(this) || !CastChecks.permitted(this, to) || !rideable()) return false;
        Location from = player.getLocation();
        if (from.distanceSquared(to) < EPS) return true;
        var body = player.getBoundingBox().shift(to.toVector().subtract(from.toVector())).expand(-EPS);
        if (!CastChecks.clearBody(this, player, body, null) || !to.getWorld().getNearbyEntities(body,
                e -> e != player && e instanceof LivingEntity && e.isValid() && !e.isDead()).isEmpty()) return false;
        to.setDirection(GeneralMethods.getBendingEye(player).getDirection());
        relocating = true;
        try {
            if (player.teleport(to.clone()) && CastChecks.active(this) && player.getWorld() == to.getWorld()
                    && player.getLocation().distanceSquared(to) < EPS && CastChecks.permitted(this, to)) return true;
            // A teleport veto or redirection must not lead to another attempt at a neighboring cell.
            interrupted = true;
            return false;
        } finally {
            relocating = false;
        }
    }

    private boolean descend() {
        if (!bPlayer.canBend(this) || !nearby() || !player.getLocation().getBlock().equals(start.getBlock())
                || !Stamina.canAffordActivation(player, this)) return false;
        int depth = depth();
        if (depth < 2) return false;
        Location lip = center(start);
        Location destination = lip.clone();
        destination.setY(start.getBlockY() - depth);
        try (var cut = new TunnelCut(this)) {
            for (int down = 1; down <= depth; down++) {
                Block cell = start.getBlock().getRelative(0, -down, 0);
                if (down > 1 && passage(cell)) continue;
                if (!cut.open(TunnelCut.select(this, cell))) return false;
            }
            if (!clear(player.getLocation(), lip) || !clear(lip, destination)
                    || !cut.intact() || !relocate(destination)) return false;
            if (!cut.intact() || !CastChecks.pay(this)) {
                if (CastChecks.active(this)) relocate(start.clone());
                return false;
            }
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
        Vector motion = direction.clone().multiply(Math.clamp(speed, .05, 2));
        Set<Block> checked = new HashSet<>();
        double reach = Math.max(1, motion.length());
        try (var cut = new TunnelCut(this)) {
            int steps = (int) Math.ceil(reach / .2);
            for (int step = 1; step <= steps; step++) {
                var body = player.getBoundingBox().shift(direction.clone().multiply(reach * step / steps)).expand(-EPS);
                for (int x = Location.locToBlock(body.getMinX()); x <= Location.locToBlock(body.getMaxX()); x++) {
                    for (int z = Location.locToBlock(body.getMinZ()); z <= Location.locToBlock(body.getMaxZ()); z++) {
                        Location at = new Location(feet.getWorld(), x + .5, feet.getBlockY(), z + .5);
                        if (!EarthAim.loaded(at)) return false;
                        Block low = at.getBlock();
                        if (!checked.add(low)) continue;
                        if (!supported(low.getRelative(0, -1, 0))) return false;
                        // The normal TempBlock physics guard also holds back sand and gravel over this air.
                        for (int height = 0; height <= 1; height++) {
                            Block cell = low.getRelative(0, height, 0);
                            if (passage(cell)) continue;
                            if (opened + cut.count() >= CAP || !cut.open(TunnelCut.select(this, cell))) return false;
                        }
                    }
                }
            }
            if (!cut.intact() || !nearby() || feet.distanceSquared(player.getLocation()) > EPS
                    || !CastChecks.canMove(this, player, motion)) return false;
            if (!CastChecks.move(this, player, motion) || !cut.intact()) {
                interrupted = true;
                return false;
            }
            opened += cut.count();
            cut.commit();
        }
        return true;
    }

    private boolean underground(Location at) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y <= 2; y++) {
            Location next = at.clone().add(x, y, z);
            if (EarthAim.loaded(next) && next.getBlock().getType().isSolid()) return true;
        }
        return false;
    }

    @Override public void progress() {
        if (!nearby() || !CastChecks.maintain(this, false)) { remove(); return; }
        if (!player.isSneaking() || !CastChecks.bound(this, slot) || bPlayer.getCurrentSlot() + 1 != slot
                || !bPlayer.canCurrentlyBendWithWeapons() || getRunningTicks() >= duration) {
            release();
            return;
        }
        if (!paid) {
            if (!descend()) remove();
            return;
        }
        last = player.getLocation();
        if (!underground(last)) { interrupt(); return; }
        if (route.getLast().distanceSquared(last) > .04) route.add(last);
        if (!supported(last.getBlock().getRelative(0, -1, 0)) || !drive(last)) release();
    }

    private boolean surface() {
        Location feet = player.getLocation();
        Location middle = center(feet);
        if (!clear(feet, middle)) return false;
        int air = 0, rise = 0;
        Location dustAt = middle.clone();
        boolean sand = false;
        try (var cut = new TunnelCut(this)) {
            while (air < 4 && rise < 128) {
                rise++;
                Block cell = middle.getBlock().getRelative(0, 1 + rise, 0);
                if (passage(cell)) { air++; continue; }
                var source = TunnelCut.select(this, cell);
                if (source == null || !cut.open(source)) return false;
                sand = isSand(source.before().data().getMaterial()) || source.before().data().getMaterial() == Material.SANDSTONE;
                dustAt = cell.getLocation().add(.5, 1, .5);
                air = 0;
            }
            Vector launch = new Vector(0, Math.min(4, Math.sqrt(rise) * (.5 + rise / 300.0)), 0);
            if (air < 4 || !cut.intact() || !reachesRim(launch.getY(), rise - 2)
                    || !clear(middle, middle.clone().add(0, rise, 0))
                    || !relocate(middle) || !CastChecks.canMove(this, player, launch)) return false;
            if (!GeneralMethods.trySetVelocity(this, player, launch, (target, adjusted) ->
                            target == player && adjusted.getY() > 0 && !interrupted && cut.intact()
                            && player.getWorld() == middle.getWorld() && player.getLocation().distanceSquared(middle) < EPS
                            && CastChecks.canMove(this, player, adjusted))) {
                interrupted = true;
                return false;
            }
            cut.commit();
        }
        var dust = new Particle.DustOptions(Color.fromRGB(sand ? 0xdcbe5b : 0x844329), 1f);
        for (int i = 0; i < 32; i++) {
            double radius = .32 * Math.sin(Math.PI * i / 32);
            Location point = dustAt.clone().add(radius * Math.cos(i * .9), i * .1, radius * Math.sin(i * .9));
            if (CastChecks.permitted(this, point)) point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
        }
        return true;
    }

    /** A packet-capped impulse cannot clear an arbitrarily high ceiling. Prefer the verified return path. */
    private boolean reachesRim(double velocity, int height) {
        var attribute = player.getAttribute(org.bukkit.attribute.Attribute.GRAVITY);
        double gravity = attribute == null ? .08 : attribute.getValue();
        double lift = 0;
        for (int tick = 0; velocity > 0 && tick < 120; tick++) {
            lift += velocity;
            if (lift >= height) return true;
            velocity = (velocity - gravity) * .98;
        }
        return false;
    }

    private boolean clear(Location from, Location to) {
        if (from.getWorld() != player.getWorld() || to.getWorld() != player.getWorld()) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        if (delta.lengthSquared() > 128 * 128) return false;
        int slices = Math.max(1, (int) Math.ceil(delta.length() / .3));
        Vector offset = from.toVector().subtract(player.getLocation().toVector());
        BoundingBox body = player.getBoundingBox().shift(offset).expand(-EPS);
        for (int i = 0; i <= slices; i++) {
            var sample = body.clone().shift(delta.clone().multiply(i / (double) slices));
            if (!CastChecks.clearBody(this, player, sample, null)) return false;
            for (double y : new double[] {sample.getMinY(), sample.getMaxY()}) {
                Location point = new Location(from.getWorld(), sample.getCenterX(), y, sample.getCenterZ());
                if (!EarthAim.loaded(point) || !TunnelCut.dry(this, point.getBlock())) return false;
            }
        }
        return !interrupted && CastChecks.active(this);
    }

    /** Recheck the travelled corridor, including claims and player edits, before returning to its lip.
     * The opening itself is still air, so return to a stable neighbor rather than falling back in. */
    private boolean returnToEntry() {
        if (route.isEmpty() || start.distanceSquared(player.getLocation()) > 128 * 128 || bPlayer.isChiBlocked()
                || bPlayer.isBloodbent() || bPlayer.isControlledByMetalClips() || bPlayer.isParalyzed()) return false;
        Location from = player.getLocation();
        for (Location point : route.reversed()) {
            if (!clear(from, point)) return false;
            from = point;
        }
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (interrupted) return false;
            Location spot = from.clone().add(x, 0, z);
            if (EarthAim.loaded(spot) && supported(spot.getBlock().getRelative(0, -1, 0))
                    && clear(from, spot) && relocate(spot)) return true;
        }
        return false;
    }

    void release() { end(true); }

    void interrupt() {
        if (relocating) return;
        interrupted = true;
        end(false);
    }

    private void end(boolean launch) {
        if (isRemoved() || ending || player == null) return;
        ending = true;
        try {
            if (!paid || interrupted || !nearby()) return;
            if (launch && CastChecks.maintain(this, false) && surface()) return;
            if (!interrupted && nearby() && !returnToEntry())
                ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING,
                        "Exit blocked. Your occupied tunnel stays clear."), player);
        } finally {
            super.remove();
            route.clear();
            if (paid) bPlayer.addCooldown(this);
        }
    }

    @Override public void remove() {
        if (ending) interrupted = true;
        else end(false);
    }

    @Override public boolean consumesSustainedStamina() { return paid && !ending; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public String getName() { return "EarthMole"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
}
