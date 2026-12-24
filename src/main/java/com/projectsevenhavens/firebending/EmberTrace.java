package com.projectsevenhavens.firebending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A short, fixed line of separately timed ground flares. Never places fire or sets a victim alight. */
public final class EmberTrace extends FlameCast implements HeldTechnique {
    private record Cell(Block floor, BlockData data, Location feet) {}
    private final List<Cell> path = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();
    private int charge, count, delay, interval, next, slot;
    private double height, range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private long ignition;
    private EffectTravel.Flight ember;
    private boolean flaring;

    public EmberTrace(Player player) {
        super(player);
        charge = (int) number("charge", 8, 1, 80);
        count = (int) number("cells", 3, 1, 8);
        delay = (int) number("delay", 6, 1, 60);
        interval = (int) number("interval", 4, 1, 40);
        height = number("height", .9, .1, 1);
        range = number("range", 4, 1, 10);
        damage = number("damage", 3, 0, 100);
        cooldown = Wilds.cooldown(this, 5000);
        if (bPlayer != null) slot = bPlayer.getCurrentSlot() + 1;
        begin(true, () -> SurfaceMark.grounded(player) && permitted(player.getLocation()));
    }

    @Override public boolean holding() { return !paid; }

    private boolean legal(Cell cell) {
        Location feet = cell.feet();
        return CastChecks.permitted(this, cell.floor().getLocation()) && dryFloor(cell.floor())
                && cell.floor().getBlockData().equals(cell.data())
                && Math.abs(GeneralMethods.collisionTop(cell.floor(), feet) - feet.getY()) < .001
                && open(feet.clone().add(0, .05, 0)) && open(feet.clone().add(0, height, 0));
    }

    private boolean contiguous(int index) {
        Cell cell = path.get(index);
        if (!legal(cell)) return false;
        if (index == 0) return true;
        Location before = path.get(index - 1).feet().clone().add(0, .1, 0);
        return clear(before, cell.feet().clone().add(0, .1, 0));
    }

    @Override public void punch() {
        if (paid || !player.isSneaking() || getRunningTicks() < charge || !SurfaceMark.grounded(player)
                || !CastChecks.maintain(this, true)) return;
        SurfaceMark mark = SurfaceMark.aim(this, range);
        if (mark == null || mark.face() != BlockFace.UP) return;
        Vector heading = CastChecks.horizontal(player);
        int x = Math.abs(heading.getX()) > Math.abs(heading.getZ()) ? (int) Math.signum(heading.getX()) : 0;
        int z = x == 0 ? (int) Math.signum(heading.getZ()) : 0;
        path.clear();
        for (int i = 0; i < count; i++) {
            Location base = mark.block().getLocation().add(i * x + .5, 0, i * z + .5);
            if (!CastChecks.permitted(this, base)) break;
            Block floor = base.getBlock();
            path.add(new Cell(floor, floor.getBlockData(), base.add(0, 1, 0)));
            if (!contiguous(i)) { path.removeLast(); break; }
        }
        if (path.isEmpty()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!SurfaceMark.clear(this, eye, path.getFirst().feet().clone().add(0, .1, 0))) return;
        if (!pay()) { remove(); return; }
        ember = new EffectTravel.Flight(eye, 1.25);
        at = eye;
        bPlayer.addCooldown(this);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            at.getWorld().playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, .28f, 1.65f);
    }

    private void warnCells() {
        for (int i = next; i < path.size(); i++) {
            if (!contiguous(i)) { path.subList(i, path.size()).clear(); break; }
            playFirebendingParticles(path.get(i).feet().clone().add(0, .07, 0), 3, .24, .01, .24, .001);
        }
    }

    private void flare(Cell cell) {
        at = cell.feet().clone().add(0, height * .5, 0);
        if (reactAt(at, ElementalPart.FLAME) || isRemoved()) { remove(); return; }
        playFirebendingParticles(at, 16, .26, height * .25, .26, .015);
        playFirebendingSound(at);
        BoundingBox volume = BoundingBox.of(at, .5, height * .5, .5);
        for (var candidate : at.getWorld().getNearbyEntities(volume, GeneralMethods.getContactFilter(this))) {
            if (isRemoved()) return;
            if (!(candidate instanceof LivingEntity target) || hit.contains(target.getUniqueId())
                    || !volume.overlaps(target.getBoundingBox()) || !reachable(at, target)) continue;
            if (DamageHandler.damageEntityConfirmed(target, damage, this)) hit.add(target.getUniqueId());
        }
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, !paid) || !CastChecks.bound(this, slot) || at.getWorld() != player.getWorld()) {
            remove(); return;
        }
        if (!paid) {
            if (getRunningTicks() >= 160 || !player.isSneaking() || !SurfaceMark.grounded(player)) { remove(); return; }
            at = player.getLocation();
            if (getRunningTicks() % 3 == 0 && permitted(at))
                playFirebendingParticles(at.clone().add(0, .12, 0), getRunningTicks() >= charge ? 4 : 1, .2, .02, .2);
            return;
        }
        if (ember != null) {
            if (!contiguous(0) || !ember.advance(this, path.getFirst().feet().clone().add(0, .1, 0))) { remove(); return; }
            at = ember.head();
            playFirebendingParticles(at, 4, .055, .055, .055, .005);
            if (!ember.arrived()) return;
            ember = null;
            ignition = getRunningTicks() + delay;
            warnCells();
            return;
        }
        if (getRunningTicks() >= ignition) {
            if (next >= path.size() || !contiguous(next)) { remove(); return; }
            flaring = true;
            try { flare(path.get(next++)); } finally { flaring = false; }
            ignition += interval;
        } else if (getRunningTicks() % 3 == 0) warnCells();
        if (next >= path.size()) remove();
    }

    @Override public String getName() { return "EmberTrace"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public ElementalPart elementAt(Location point) { return flaring ? ElementalPart.FLAME : ElementalPart.NONE; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
}
