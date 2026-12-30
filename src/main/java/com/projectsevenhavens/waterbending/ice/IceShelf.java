package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private double selectRange, range, holdDistanceSquared;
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
            double[] limits = new double[4];
            holdDistanceSquared = BloodRules.skating_shelf_limits(
                    Wilds.number(this, "select-range", BloodTuning.Wilds_IceShelf_SelectRange),
                    Wilds.number(this, "range", BloodTuning.Wilds_IceShelf_Range),
                    Wilds.ticks(this, "timeout", BloodTuning.Wilds_IceShelf_Timeout),
                    Wilds.ticks(this, "duration", BloodTuning.Wilds_IceShelf_Duration), limits);
            selectRange = limits[0];
            range = limits[1];
            timeout = (int) limits[2];
            duration = (int) limits[3];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_IceShelf_Cooldown);
            if (!bPlayer.canIcebend()) return;
            Block aimed = BlockSource.aimed(player, selectRange);
            Block source = WaterSourceVolume.followUp(this, isSource(player, aimed) ? aimed : null, selectRange, 1);
            var gate2821 = BloodGate.IceShelf_IceShelf_gate1.observe(source != null);
            if (gate2821.probe == 2) gate2821 = gate2821.observe(WaterSourceVolume.canSelect(this, source, 1));
            if (gate2821.accept()) {
                supply = Selection.capture(source);
                center = source.getLocation().add(.5, .5, .5);
            } else {
                var liveBranch729 = BloodGate.IceShelf_open_branch1.observe(aimed == null);
                if (liveBranch729.probe == 2) liveBranch729 = liveBranch729.observe(WaterSourceVolume.selectPortable(this));
                if (liveBranch729.accept()) {
                center = GeneralMethods.getBendingEye(player).add(0, -.55, 0);
            } else {
                WaterSourceVolume.missingSource(this, selectRange);
                return;
            }
            }
            start(false);
            if (CastChecks.active(this)) showSupply();
            else WaterSourceVolume.releasePortable(this);
        });
    }

    private boolean selected() {
        var gate2822 = BloodGate.IceShelf_selected_gate1.observe(CastChecks.maintain(this, true));
        if (gate2822.probe == 2) gate2822 = gate2822.observe(bPlayer.canIcebend());
        if (gate2822.probe == 3) gate2822 = gate2822.observe(player.getWorld() != center.getWorld());
        if (gate2822.accept()) return false;
        if (supply == null) return WaterSourceVolume.available(this);
        Block source = supply.source();
        var decision1342 = BloodGate.IceShelf_selected_decision1.observe(supply.matches(source));
        if (decision1342.probe == 2) decision1342 = decision1342.observe(WaterSourceVolume.canDraw(this, source, 1));
        if (decision1342.probe == 3) decision1342 = decision1342.observe(GeneralMethods.getBendingEye(player).distanceSquared(source.getLocation().add(.5, .5, .5)) <= holdDistanceSquared);
        return decision1342.accept();
    }

    private void showSupply() {
        if (supply != null) playFocusWaterEffect(player, supply);
        else com.projectsevenhavens.util.SourceFocus.water(player, center.getBlock(), Material.WATER);
    }

    @Override public boolean holding() { return shelf == null; }

    // The selection belongs to this slot. Releasing Sneak frees the player to aim.
    @Override public void release() {}

    @Override public void punch() {
        int action = BloodRules.skating_shelf(true, holding(), wall != null, supply == null,
                getRunningTicks(), timeout, formed, duration);
        if (action == 0) return;
        var gate2823 = BloodGate.IceShelf_punch_gate1.observe(action < 0);
        if (gate2823.probe == 2) gate2823 = gate2823.observe(selected());
        if (gate2823.accept()) { remove(); return; }
        SurfaceMark candidate = SurfaceMark.aim(this, range);
        var liveBranch730 = BloodGate.IceShelf_punch_branch1.observe(candidate == null);
        if (liveBranch730.probe == 2) liveBranch730 = liveBranch730.observe(candidate.face().getModY() != 0);
        if (liveBranch730.accept()) return;
        Location at = candidate.block().getRelative(candidate.face()).getLocation().add(.5, .5, .5);
        var gate2824 = BloodGate.IceShelf_punch_gate2.observe(candidate.point().getBlock().equals(at.getBlock()));
        if (gate2824.probe == 2) gate2824 = gate2824.observe(available(candidate, at));
        if (gate2824.accept()) return;
        if (supply != null) {
            Block source = supply.source();
            waypoint = null;
            exit = SourceExit.toward(this, source, at, 0);
            if (exit == null) {
                // Both points may be in sight from the caster but on opposite sides of a ledge.
                waypoint = GeneralMethods.getBendingEye(player);
                exit = SourceExit.toward(this, source, waypoint, 0);
                var liveBranch731 = BloodGate.IceShelf_punch_branch2.observe(exit == null);
                if (liveBranch731.probe == 2) liveBranch731 = liveBranch731.observe(SurfaceMark.clear(this, waypoint, at));
                if (liveBranch731.accept()) return;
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
        var gate2825 = BloodGate.IceShelf_available_gate1.observe(face.visible(this, range));
        if (gate2825.probe == 2) gate2825 = gate2825.observe(CastChecks.permitted(this, at));
        if (gate2825.accept()) return false;
        Block block = at.getBlock();
        var gate2826 = BloodGate.IceShelf_available_gate2.observe(block.getType().isAir());
        if (gate2826.probe == 2) gate2826 = gate2826.observe(TempBlock.isTempBlock(block));
        if (gate2826.probe == 3) gate2826 = gate2826.observe(TempBlock.hasRecoveryRecord(block));
        if (gate2826.probe == 4) gate2826 = gate2826.observe(TempBlock.ownsForEdit(block));
        if (gate2826.accept()) return false;
        double[] bounds = new double[6];
        double margin = BloodRules.skating_headroom(block.getX(), block.getY(), block.getZ(), bounds);
        var cell = BoundingBox.of(block).expand(margin);
        if (!at.getWorld().getNearbyEntities(cell, entity -> entity.isValid() && !(entity instanceof Display)).isEmpty()) return false;
        var headroom = new BoundingBox(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        return CastChecks.clearBody(this, player, headroom, null);
    }

    private void outline() {
        double[] offsets = new double[48];
        int samples = BloodRules.skating_outline(offsets);
        for (int i = 0; i < samples; i++) {
            Location at = center.clone().add(offsets[3 * i], offsets[3 * i + 1], offsets[3 * i + 2]);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 1, 0, 0, 0, .001);
        }
    }

    private void gather() {
        int route = BloodRules.skating_route(getCurrentTick(), launched, supply == null, exit != null, waypoint != null);
        if (route == 0) return;
        Location next = route == 1 ? exit : route == 2 ? waypoint : center;
        WaterIntake.Status status = route == 4
                ? WaterIntake.step(this, bottle.getBlock(), bottle, center, true)
                : WaterIntake.step(this, supply.source(), next, next == center);
        switch (BloodRules.winter_intake(status == WaterIntake.Status.BLOCKED, status == WaterIntake.Status.MOVING,
                false, exit != null, waypoint != null)) {
            case -1 -> { remove(); return; }
            case 0 -> { return; }
            case 1 -> { exit = null; return; }
            case 2 -> { waypoint = null; return; }
        }
        var gate2827 = BloodGate.IceShelf_gather_gate1.observe(selected());
        if (gate2827.probe == 2) gate2827 = gate2827.observe(available(wall, center));
        if (gate2827.accept()) { remove(); return; }
        form();
    }

    private void form() {
        TempBlock layer = new TempBlock(center.getBlock(), Material.ICE.createBlockData(), this)
                .setBendableSource(false).setCanSuffocate(false).surface(ElementalPart.ICE, null);
        int route = BloodRules.icefloor_shelf(!isRemoved() && layer.isExposed(), supply == null);
        if (route == 0) {
            WaterSourceVolume.releaseLayer(layer);
            remove();
            return;
        }
        shelf = layer;
        java.util.function.BooleanSupplier payment = () -> layer.isExposed() && CastChecks.pay(this);
        boolean paid = false;
        for (; route != 0; route >>>= 4) {
            switch (route & 15) {
                case BloodRules.ICEFLOOR_OP_BOTTLE -> paid = WaterSourceVolume.usePortable(this, payment);
                case BloodRules.ICEFLOOR_OP_DRAW -> paid = WaterSourceVolume.draw(this, supply.source(), 1, payment);
                case BloodRules.ICEFLOOR_OP_LIVE -> {
                    var gate2828 = BloodGate.IceShelf_form_gate1.observe(paid);
                    if (gate2828.probe == 2) gate2828 = gate2828.observe(isRemoved());
                    if (gate2828.probe == 3) gate2828 = gate2828.observe(layer.isExposed());
                    if (gate2828.accept()) { remove(); return; }
                }
                case BloodRules.ICEFLOOR_OP_REMEMBER -> DynamicSources.remember(this, supply.source(), supply.data().getMaterial());
                case BloodRules.ICEFLOOR_OP_FORMED -> formed = getRunningTicks();
                case BloodRules.ICEFLOOR_OP_COOL -> bPlayer.addCooldown(this);
                case BloodRules.ICEFLOOR_OP_CUE -> {
                    if (getConfig().getBoolean("Properties.Water.PlaySound"))
                        center.getWorld().playSound(center, Sound.BLOCK_GLASS_PLACE, .6f, 1.35f);
                }
            }
        }
    }

    @Override public void progress() {
        boolean held = holding();
        var gate2829 = BloodGate.IceShelf_progress_gate1.observe(held);
        if (gate2829.probe == 2) gate2829 = gate2829.observe(selected());
        if (gate2829.accept()) { remove(); return; }
        int phase = BloodRules.skating_shelf(false, held, wall != null, supply == null,
                getRunningTicks(), timeout, formed, duration);
        switch (phase) {
            case -1 -> { remove(); return; }
            case 5, 1 -> {
                if (phase == 5) center = GeneralMethods.getBendingEye(player).add(0, -.55, 0);
                showSupply();
                return;
            }
            case 2 -> {
                var effectGate537 = BloodGate.IceShelf_progress_effect1.observe(wall.anchored(this));
                if (effectGate537.probe == 2) effectGate537 = effectGate537.observe(CastChecks.permitted(this, center));
                if (effectGate537.accept()) remove();
                else gather();
                return;
            }
            case 0 -> { if (held) return; }
        }
        var gate2830 = BloodGate.IceShelf_progress_gate2.observe(CastChecks.maintain(this, false));
        if (gate2830.probe == 2) gate2830 = gate2830.observe(CastChecks.permitted(this, center));
        if (gate2830.probe == 3) gate2830 = gate2830.observe(shelf.isExposed());
        if (gate2830.probe == 4) gate2830 = gate2830.observe(wall.anchored(this));
        if (gate2830.accept()) { remove(); return; }
        if (phase >= 3) {
            center.getWorld().spawnParticle(Particle.BLOCK, center.clone().add(0, .53, 0),
                    8, .36, .03, .36, .03, Material.ICE.createBlockData());
            var effectGate538 = BloodGate.IceShelf_progress_effect2.observe(phase == 4);
            if (effectGate538.probe == 2) effectGate538 = effectGate538.observe(getConfig().getBoolean("Properties.Water.PlaySound"));
            if (effectGate538.accept())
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

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.IceShelf.consumesSustainedStamina; }
    @Override public String getName() { return "IceShelf"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.IceShelf.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.IceShelf.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.IceShelf.isHarmlessAbility; }
}
