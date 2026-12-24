package com.projectsevenhavens.waterbending.ice;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** Tap Sneak to select a draw, then punch a wall to freeze a temporary foothold. */
public final class IceShelf extends IceAbility implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double selectRange, range;
    private int timeout, duration;
    private Selection supply;
    private SurfaceMark wall;
    private Location center, exit, waypoint, bottle;
    private long launched;
    private long formed;
    private TempBlock shelf;

    public IceShelf(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            selectRange = Math.clamp(Wilds.number(this, "select-range", 10), 1, 16);
            range = Math.clamp(Wilds.number(this, "range", 8), 1, 12);
            timeout = Math.clamp(Wilds.ticks(this, "timeout", 120), 1, 200);
            duration = Math.clamp(Wilds.ticks(this, "duration", 80), 20, 600);
            cooldown = Wilds.cooldown(this, 10000);
            if (!bPlayer.canIcebend()) return;
            Block aimed = BlockSource.aimed(player, selectRange);
            Block source = WaterSourceVolume.followUp(this, isSource(player, aimed) ? aimed : null, selectRange, 1);
            if (source != null && WaterSourceVolume.canSelect(this, source, 1)) {
                supply = Selection.capture(source);
                center = source.getLocation().add(.5, .5, .5);
            } else if (aimed == null && WaterSourceVolume.selectPortable(this)) {
                center = GeneralMethods.getBendingEye(player).add(0, -.55, 0);
            } else {
                WaterSourceVolume.missingSource(this, selectRange);
                return;
            }
            start(false);
            if (CastChecks.active(this)) showSupply();
            else WaterSourceVolume.releasePortable(this);
        });
    }

    private boolean selected() {
        if (!CastChecks.maintain(this, true) || !bPlayer.canIcebend() || player.getWorld() != center.getWorld()) return false;
        if (supply == null) return WaterSourceVolume.available(this);
        Block source = supply.source();
        return supply.matches(source) && WaterSourceVolume.canDraw(this, source, 1)
                && GeneralMethods.getBendingEye(player).distanceSquared(source.getLocation().add(.5, .5, .5))
                    <= (selectRange + .87) * (selectRange + .87);
    }

    private void showSupply() {
        if (supply != null) playFocusWaterEffect(player, supply);
        else com.projectsevenhavens.util.SourceFocus.water(player, center.getBlock(), Material.WATER);
    }

    @Override public boolean holding() { return shelf == null; }

    // The selection belongs to this slot. Releasing Sneak frees the player to aim.
    @Override public void release() {}

    @Override public void punch() {
        if (wall != null || !holding()) return;
        if (getRunningTicks() >= timeout || !selected()) { remove(); return; }
        SurfaceMark candidate = SurfaceMark.aim(this, range);
        if (candidate == null || candidate.face().getModY() != 0) return;
        Location at = candidate.block().getRelative(candidate.face()).getLocation().add(.5, .5, .5);
        if (!candidate.point().getBlock().equals(at.getBlock()) || !available(candidate, at)) return;
        if (supply != null) {
            Block source = supply.source();
            waypoint = null;
            exit = SourceExit.toward(this, source, at, 0);
            if (exit == null) {
                // Both points may be in sight from the caster but on opposite sides of a ledge.
                waypoint = GeneralMethods.getBendingEye(player);
                exit = SourceExit.toward(this, source, waypoint, 0);
                if (exit == null || !SurfaceMark.clear(this, waypoint, at)) return;
            }
        }
        if (supply == null) {
            bottle = GeneralMethods.getBendingEye(player).add(0, -.25, 0);
            bottle.setY(Math.max(bottle.getY(), bottle.getBlockY() + .3));
            if (!SurfaceMark.clear(this, bottle, at)) return;
        }
        launched = getCurrentTick();
        wall = candidate;
        BlockSource.reserveMiningClick(player, wall.block());
        center = at;
        outline();
    }

    private boolean available(SurfaceMark face, Location at) {
        if (!face.visible(this, range) || !CastChecks.permitted(this, at)) return false;
        Block block = at.getBlock();
        if (!block.getType().isAir() || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)
                || TempBlock.ownsForEdit(block)) return false;
        var cell = BoundingBox.of(block).expand(-.0001);
        if (!at.getWorld().getNearbyEntities(cell, entity -> entity.isValid() && !(entity instanceof Display)).isEmpty()) return false;
        var headroom = new BoundingBox(block.getX() + .001, block.getY() + 1.001, block.getZ() + .001,
                block.getX() + .999, block.getY() + 2.999, block.getZ() + .999);
        return CastChecks.clearBody(this, player, headroom, null);
    }

    private void outline() {
        for (int i = 0; i < 4; i++) for (int edge = 0; edge < 4; edge++) {
            double d = i * .24 - .48;
            Location at = center.clone().add(edge == 0 ? d : edge == 1 ? .48 : edge == 2 ? -d : -.48,
                    .47, edge == 0 ? -.48 : edge == 1 ? d : edge == 2 ? .48 : -d);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 1, 0, 0, 0, .001);
        }
    }

    private void gather() {
        if (getCurrentTick() == launched) return;
        Location next = exit != null ? exit : waypoint != null ? waypoint : center;
        WaterIntake.Status status = supply == null
                ? WaterIntake.step(this, bottle.getBlock(), bottle, center, true)
                : WaterIntake.step(this, supply.source(), next, next == center);
        if (status == WaterIntake.Status.BLOCKED) { remove(); return; }
        if (status == WaterIntake.Status.MOVING) return;
        if (exit != null) { exit = null; return; }
        if (waypoint != null) { waypoint = null; return; }
        if (!selected() || !available(wall, center)) { remove(); return; }
        form();
    }

    private void form() {
        TempBlock layer = new TempBlock(center.getBlock(), Material.ICE.createBlockData(), this)
                .setBendableSource(false).setCanSuffocate(false).surface(ElementalPart.ICE, null);
        if (isRemoved() || !layer.isExposed()) {
            WaterSourceVolume.releaseLayer(layer);
            remove();
            return;
        }
        shelf = layer;
        java.util.function.BooleanSupplier payment = () -> layer.isExposed() && CastChecks.pay(this);
        boolean paid = supply == null ? WaterSourceVolume.usePortable(this, payment)
                : WaterSourceVolume.draw(this, supply.source(), 1, payment);
        if (!paid || isRemoved() || !layer.isExposed()) { remove(); return; }
        if (supply != null) DynamicSources.remember(this, supply.source(), supply.data().getMaterial());
        formed = getRunningTicks();
        bPlayer.addCooldown(this);
        if (getConfig().getBoolean("Properties.Water.PlaySound"))
            center.getWorld().playSound(center, Sound.BLOCK_GLASS_PLACE, .6f, 1.35f);
    }

    @Override public void progress() {
        if (holding()) {
            if (!selected()) { remove(); return; }
            if (wall == null) {
                if (getRunningTicks() >= timeout) remove();
                else if (getRunningTicks() % 5 == 0) {
                    if (supply == null) center = GeneralMethods.getBendingEye(player).add(0, -.55, 0);
                    showSupply();
                }
            } else if (!wall.anchored(this) || !CastChecks.permitted(this, center)) remove();
            else gather();
            return;
        }
        long left = duration - (getRunningTicks() - formed);
        if (left <= 0 || !CastChecks.maintain(this, false) || !CastChecks.permitted(this, center)
                || !shelf.isExposed() || !wall.anchored(this)) { remove(); return; }
        if (left <= 20 && left % 5 == 0) {
            center.getWorld().spawnParticle(Particle.BLOCK, center.clone().add(0, .53, 0),
                    8, .36, .03, .36, .03, Material.ICE.createBlockData());
            if (left % 10 == 0 && getConfig().getBoolean("Properties.Water.PlaySound"))
                center.getWorld().playSound(center, Sound.BLOCK_GLASS_BREAK, .4f, 1.05f);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            WaterSourceVolume.releasePortable(this);
            WaterSourceVolume.releaseLayer(shelf);
        }
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "IceShelf"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
