package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.BloodTuning;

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
    private static final int CAP = BloodTuning.Constant_Bulldoze_CAP;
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
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Bulldoze_Cooldown);
            selectionRange = Math.clamp(Wilds.number(this, "select-range", BloodTuning.Wilds_Bulldoze_SelectRange), BloodTuning.Rule_Bulldoze_Bounds_select_range_Min, BloodTuning.Rule_Bulldoze_Bounds_select_range_Max);
            range = Wilds.number(this, "range", BloodTuning.Wilds_Bulldoze_Range);
            increment = Math.clamp(Wilds.number(this, "range-increment", BloodTuning.Wilds_Bulldoze_RangeIncrement), BloodTuning.Rule_Bulldoze_Bounds_range_increment_Min, BloodTuning.Rule_Bulldoze_Bounds_range_increment_Max);
            radius = Wilds.number(this, "radius", BloodTuning.Wilds_Bulldoze_Radius);
            speed = Math.clamp(Wilds.number(this, "speed", BloodTuning.Wilds_Bulldoze_Speed), BloodTuning.Rule_Bulldoze_Bounds_speed_Min, BloodTuning.Rule_Bulldoze_Bounds_speed_Max);
            steer = Wilds.flag(this, "changeable", BloodTuning.Wilds_Bulldoze_Changeable);
            if (!select()) return;
            start(false);
            var liveBranch273 = BloodGate.Bulldoze_open_branch1.observe(CastChecks.active(this));
            if (liveBranch273.probe == 2) liveBranch273 = liveBranch273.observe(holding());
            if (liveBranch273.probe == 3) liveBranch273 = liveBranch273.observe(selected.matches(this));
            if (liveBranch273.probe == 4) liveBranch273 = liveBranch273.observe(Double.isFinite(range));
            if (liveBranch273.probe == 5) liveBranch273 = liveBranch273.observe(Double.isFinite(radius));
            if (liveBranch273.accept()) remove();
        });
    }

    private boolean holding() {
        var policy = BloodGate.Bulldoze_holding;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> bPlayer.getCurrentSlot() + 1 == slot;
                case 2 -> CastChecks.bound(this, slot);
                case 3 -> CastChecks.maintain(this, true);
                case 4 -> bPlayer.canCurrentlyBendWithWeapons();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean select() {
        selected = TunnelCut.select(this, EarthAim.target(player, selectionRange));
        if (selected == null) return false;
        cursor = selected.block().getLocation().add(.5, .5, .5);
        direction = GeneralMethods.getBendingEye(player).getDirection();
        return true;
    }

    private boolean announce;
    private float size;

    private void preview() {
        if (announce) ChatUtil.sendActionBar(UiColors.hint(
                getElement().getColor(), getName(), UiColors.TITLE, "Range " + (int) length), player);
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = BoundingBox.of(selected.block()).rayTrace(eye.toVector(), direction, selectionRange);
        double[] cue = new double[7];
        boolean face = BloodRules.earthform_preview(hit != null, direction.getX(), direction.getY(), direction.getZ(), cue);
        Location at = face ? hit.getHitPosition().toLocation(player.getWorld()).subtract(cue[0], cue[1], cue[2])
                : cursor.clone().add(cue[0], cue[1], cue[2]);
        if (!CastChecks.permitted(this, at)) { clearMarker(); return; }
        boolean due = displayMotion.due();
        int action = BloodRules.earthform_marker(due, marker != null,
                !due && marker != null && marker.isValid() && marker.getWorld() == at.getWorld());
        if (action == 0) return;
        var rotation = new Quaternionf().rotateY(getRunningTicks() * (float) cue[3]).rotateX((float) cue[4]);
        var gate534 = BloodGate.Bulldoze_preview_gate1.observe(marker != null);
        if (gate534.probe == 2) gate534 = gate534.observe(marker.isValid());
        if (gate534.probe == 3) gate534 = gate534.observe(marker.getBlock().equals(selected.before().data()));
        if (gate534.probe == 4) gate534 = gate534.observe(displayMotion.pose(0, marker, at, size, size, size, rotation));
        if (gate534.accept()) return;
        if (action == 1) {
            marker = MovingBlock.spawn(this, at, selected.before().data(), (float) cue[5]);
            if (marker == null) return;
            marker.setBrightness(new Display.Brightness((int) cue[6], (int) cue[6]));
        } else if (!MovingBlock.move(this, marker, at)) {
            clearMarker();
            return;
        }
        if (isRemoved()) { clearMarker(); return; }
        if (!marker.getBlock().equals(selected.before().data())) marker.setBlock(selected.before().data());
        MovingBlock.pose(marker, size, size, size, rotation);
    }

    void release() {
        var gate535 = BloodGate.Bulldoze_release_gate1.observe(isRemoved());
        if (gate535.probe == 2) gate535 = gate535.observe(launched);
        if (gate535.accept()) return;
        var gate536 = BloodGate.Bulldoze_release_gate2.observe(holding());
        if (gate536.probe == 2) gate536 = gate536.observe(selected.matches(this));
        if (gate536.probe == 3) gate536 = gate536.observe(selected.block().equals(EarthAim.target(player, selectionRange)));
        if (gate536.accept()) {
            remove();
            return;
        }
        launched = true;
        clearMarker();
        if (!bore()) remove();
    }

    private boolean bore() {
        try (var cut = new TunnelCut(this)) {
            var gate537 = BloodGate.Bulldoze_bore_gate1.observe(paid);
            if (gate537.probe == 2) gate537 = gate537.observe(cut.open(selected));
            if (gate537.accept()) return false;
            var decision351 = BloodGate.Bulldoze_bore_decision1.observe(cut.sphere(cursor, Math.clamp(radius, BloodTuning.Rule_Bulldoze_Bounds_radius_Min, BloodTuning.Rule_Bulldoze_Bounds_radius_Max), CAP - opened));
            if (decision351.probe == 2) decision351 = decision351.observe(paid);
            if (decision351.probe == 3) decision351 = decision351.observe(CastChecks.pay(this));
            if (decision351.probe == 4) decision351 = decision351.observe(cut.intact());
            if (decision351.accept()) return false;
            paid = true;
            opened += cut.count();
            cut.commit();
        }
        int state = BloodRules.deep_cut(getRunningTicks(), opened, CAP, travelled, length);
        if ((state & 2) != 0)
            cursor.getWorld().playSound(cursor, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, .5f, .5f);
        return (state & 1) != 0;
    }

    @Override public void progress() {
        if (!launched) {
            if (!holding()) { remove(); return; }
            double[] cue = new double[2];
            int action = com.projectsevenhavens.util.BloodRules.lands_bulldoze(getRunningTicks(), player.isSneaking(),
                    range, length, increment, cue);
            var gate538 = BloodGate.Bulldoze_progress_gate1.observe(action == 0);
            if (gate538.probe == 2) gate538 = gate538.observe(select());
            if (gate538.accept()) { remove(); return; }
            length = cue[0];
            announce = action == 2;
            size = (float) cue[1];
            preview();
            return;
        }
        var gate539 = BloodGate.Bulldoze_progress_gate2.observe(CastChecks.maintain(this, false));
        if (gate539.probe == 2) gate539 = gate539.observe(cursor.getWorld() != player.getWorld());
        if (gate539.accept()) { remove(); return; }
        if (steer) direction = GeneralMethods.getBendingEye(player).getDirection();
        double[] path = new double[12];
        int used = BloodRules.deep_bore(length, travelled, speed, direction.getX(), direction.getY(), direction.getZ(), path);
        for (int i = 0; i < used; i += 4) {
            Location next = cursor.clone().add(path[i], path[i + 1], path[i + 2]);
            var gate540 = BloodGate.Bulldoze_progress_gate3.observe(EarthAim.loaded(next));
            if (gate540.probe == 2) gate540 = gate540.observe(GeneralMethods.crossesClosedCorner(cursor, next));
            if (gate540.accept()) { remove(); return; }
            cursor = next;
            travelled += path[i + 3];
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

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Bulldoze.consumesSustainedStamina; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Bulldoze.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Bulldoze.isHarmlessAbility; }
    @Override public String getName() { return "Bulldoze"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return cursor == null ? null : cursor.clone(); }
}
