package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** Hold to sight a passage and choose its length, then advance a rounded face on release. */
public final class Bulldoze extends EarthAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final int CAP = 768;
    private TunnelCut.Source selected;
    private BlockDisplay marker;
    private Location cursor;
    private Vector direction;
    private boolean launched, paid, steer;
    private double selectionRange, increment, speed, length, travelled;
    private int opened, slot;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public Bulldoze(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, 3000);
            selectionRange = Math.clamp(Wilds.number(this, "select-range", 10), 1, 24);
            range = Wilds.number(this, "range", 12);
            increment = Math.clamp(Wilds.number(this, "range-increment", .1), .01, 4);
            radius = Wilds.number(this, "radius", 2.35);
            speed = Math.clamp(Wilds.number(this, "speed", .7), .05, 2);
            steer = Wilds.flag(this, "changeable", false);
            if (!select()) return;
            start(false);
            if (!CastChecks.active(this) || !holding() || !selected.matches(this)
                    || !Double.isFinite(range) || !Double.isFinite(radius)) remove();
        });
    }

    private boolean holding() {
        return bPlayer.getCurrentSlot() + 1 == slot && CastChecks.bound(this, slot)
                && CastChecks.maintain(this, true) && bPlayer.canCurrentlyBendWithWeapons();
    }

    private boolean select() {
        selected = TunnelCut.select(this, EarthAim.target(player, selectionRange));
        if (selected == null) return false;
        cursor = selected.block().getLocation().add(.5, .5, .5);
        direction = GeneralMethods.getBendingEye(player).getDirection();
        return true;
    }

    private void preview() {
        if (getRunningTicks() % 5 == 0) ChatUtil.sendActionBar(UiColors.hint(
                getElement().getColor(), getName(), UiColors.TITLE, "Range " + (int) length), player);
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = BoundingBox.of(selected.block()).rayTrace(eye.toVector(), direction, selectionRange);
        Location at = hit == null ? cursor.clone().add(0, .66, 0)
                : hit.getHitPosition().toLocation(player.getWorld()).subtract(direction.clone().multiply(.22));
        if (!CastChecks.permitted(this, at)) { clearMarker(); return; }
        if (!displayMotion.due() && marker != null && marker.isValid() && marker.getWorld() == at.getWorld()) return;
        float size = (float) (.14 + .14 * Math.min(1, length / Math.max(.1, range)));
        var rotation = new Quaternionf().rotateY(getRunningTicks() * .13f).rotateX(.5f);
        if (marker != null && marker.isValid() && marker.getBlock().equals(selected.before().data())
                && !displayMotion.pose(0, marker, at, size, size, size, rotation)) return;
        if (marker == null) {
            marker = MovingBlock.spawn(this, at, selected.before().data(), .2f);
            if (marker == null) return;
            marker.setBrightness(new Display.Brightness(12, 12));
        } else if (!MovingBlock.move(this, marker, at)) {
            clearMarker();
            return;
        }
        if (isRemoved()) { clearMarker(); return; }
        if (!marker.getBlock().equals(selected.before().data())) marker.setBlock(selected.before().data());
        MovingBlock.pose(marker, size, size, size, rotation);
    }

    void release() {
        if (isRemoved() || launched) return;
        if (!holding() || !selected.matches(this) || !selected.block().equals(EarthAim.target(player, selectionRange))) {
            remove();
            return;
        }
        launched = true;
        clearMarker();
        if (!bore()) remove();
    }

    private boolean bore() {
        try (var cut = new TunnelCut(this)) {
            if (!paid && !cut.open(selected)) return false;
            if (!cut.sphere(cursor, Math.clamp(radius, .1, 4), CAP - opened)
                    || !paid && !CastChecks.pay(this) || !cut.intact()) return false;
            paid = true;
            opened += cut.count();
            cut.commit();
        }
        if (getRunningTicks() % 4 == 0)
            cursor.getWorld().playSound(cursor, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, .5f, .5f);
        return opened < CAP && travelled + 1e-6 < length;
    }

    @Override public void progress() {
        if (!launched) {
            if (!holding() || getRunningTicks() >= 400) { remove(); return; }
            // Only a confirmed SNEAK_UP releases the bore. A denied press never pays or digs.
            if (!player.isSneaking()) { remove(); return; }
            if (!select()) { remove(); return; }
            length = Math.min(Math.clamp(range, .1, 64), length + increment);
            preview();
            return;
        }
        if (!CastChecks.maintain(this, false) || cursor.getWorld() != player.getWorld()) { remove(); return; }
        if (steer) direction = GeneralMethods.getBendingEye(player).getDirection();
        double remaining = Math.min(length - travelled, speed);
        // Even a fast custom bore cannot leap an unbendable partition.
        while (remaining > 1e-6) {
            double step = Math.min(.8, remaining);
            Location next = cursor.clone().add(direction.clone().multiply(step));
            if (!EarthAim.loaded(next) || GeneralMethods.crossesClosedCorner(cursor, next)) { remove(); return; }
            cursor = next;
            travelled += step;
            remaining -= step;
            if (!bore()) { remove(); return; }
        }
    }

    private void clearMarker() {
        if (marker != null) { marker.remove(); marker = null; }
    }

    boolean preparing() { return !launched; }

    @Override public void remove() {
        if (isRemoved()) return;
        clearMarker();
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public String getName() { return "Bulldoze"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return cursor == null ? null : cursor.clone(); }
}
