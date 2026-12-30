package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary current in connected water. Swimmers, including the caster, keep their native air supply. */
public final class Whirlpool extends WaterAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private static final int CRESTS = BloodTuning.Constant_Whirlpool_CRESTS;
    private static final Display.Brightness LIGHT = new Display.Brightness(12, 12);
    private final SpiritDisplayParts foam = new SpiritDisplayParts(CRESTS);
    private Block source;
    private Location center;
    private double radius, range;
    private int depth, duration;
    private final double[] pool = new double[2];
    private final double[] columnY = new double[12];
    private final double[] rows = new double[12 * (2 + CRESTS) + 3];

    public Whirlpool(Player player) {
        super(player);
        var decision1310 = BloodGate.Whirlpool_Whirlpool_decision1.observe(bPlayer == null);
        if (decision1310.probe == 2) decision1310 = decision1310.observe(player.hasMetadata("NPC"));
        if (decision1310.probe == 3) decision1310 = decision1310.observe(hasAbility(player, Whirlpool.class));
        if (decision1310.probe == 4) decision1310 = decision1310.observe(BloodTuning.Quota_WhirlpoolCasts.admit(getAbilities(Whirlpool.class).size()));
        if (decision1310.probe == 5) decision1310 = decision1310.observe(OPENING.add(player.getUniqueId()));
        if (decision1310.accept()) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this)) return;
            double[] stats = {Wilds.number(this, "radius", BloodTuning.Wilds_Whirlpool_Radius),
                    Wilds.number(this, "range", BloodTuning.Wilds_Whirlpool_Range)};
            duration = BloodRules.armswing_pool(stats, Wilds.ticks(this, "duration", BloodTuning.Wilds_Whirlpool_Duration));
            radius = stats[0];
            range = stats[1];
            source = BlockSource.aimed(player, range);
            if (source == null) return;
            center = source.getLocation().add(.5, .5, .5);
            depth = column(Wilds.ticks(this, "max-depth", BloodTuning.Wilds_Whirlpool_MaxDepth));
            int action = BloodRules.ritual_open(0, depth, true);
            while (action != 4) {
                switch (action) {
                    case 0 -> { return; }
                    case -1 -> { remove(); return; }
                    case 1 -> {
                        start(false);
                        action = BloodRules.ritual_open(action, depth, CastChecks.active(this));
                    }
                    case 2 -> {
                        var decision1311 = BloodGate.Whirlpool_Whirlpool_decision2.observe(bPlayer.canBendIgnoreBinds(this));
                        if (decision1311.probe == 2) decision1311 = decision1311.observe(source.equals(BlockSource.aimed(player, range)));
                        if (decision1311.probe == 3) decision1311 = decision1311.observe(column(depth) == depth);
                        if (decision1311.probe == 4) decision1311 = decision1311.observe(CastChecks.active(this));
                        boolean valid = decision1311.accept();
                        action = BloodRules.ritual_open(action, depth, valid);
                    }
                    case 3 -> action = BloodRules.ritual_open(action, depth, Stamina.spend(this, false));
                    default -> throw new IllegalStateException("Unknown whirlpool action " + action);
                }
            }
            // The first Torrent gesture may already have selected this water, but has not fired it.
            for (Torrent precursor : getAbilities(player, Torrent.class)) {
                var liveBranch708 = BloodGate.Whirlpool_open_branch1.observe(precursor.isSourceSelected());
                if (liveBranch708.probe == 2) liveBranch708 = liveBranch708.observe(precursor.isSettingUp());
                if (liveBranch708.probe == 3) liveBranch708 = liveBranch708.observe(source.equals(precursor.getSourceBlock()));
                if (liveBranch708.accept()) precursor.remove();
            }
            if (isRemoved()) return;
            ChatUtil.castStarted(this);
            if (getCooldown() > 0) bPlayer.addCooldown(this);
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean water(Location at) {
        if (!CastChecks.permitted(this, at)) return false;
        Block block = at.getBlock();
        var decision1312 = BloodGate.Whirlpool_water_decision1.observe(block.isPassable());
        if (decision1312.probe == 2) decision1312 = decision1312.observe(isWater(block));
        if (decision1312.probe == 3) decision1312 = decision1312.observe(TempBlock.owns(block));
        if (decision1312.probe == 4) decision1312 = decision1312.observe(TempBlock.hasRecoveryRecord(block));
        return decision1312.accept();
    }

    private int column(int limit) {
        return column(limit, 0);
    }

    private int column(int limit, double distanceSquared) {
        int count = BloodRules.armswing_column(limit, center.getY(), distanceSquared, range, columnY);
        if (count < 0) return -1;
        for (int i = 0; i < count; i++) {
            Location at = center.clone();
            at.setY(columnY[i]);
            if (!water(at)) return i;
        }
        return count;
    }

    @Override public void progress() {
        var decision1313 = BloodGate.Whirlpool_progress_decision1.observe(BloodRules.ritual_active(getRunningTicks(), duration, pool));
        if (decision1313.probe == 2) decision1313 = decision1313.observe(CastChecks.maintain(this, false));
        if (decision1313.probe == 3) decision1313 = decision1313.observe(player.getWorld() != center.getWorld());
        if (decision1313.accept()) { remove(); return; }
        int remaining = column(depth, player.getLocation().distanceSquared(center));
        if (remaining < 0) { remove(); return; }
        depth = remaining;
        render();
        if (isRemoved()) return;
        Location origin = center.clone();
        origin.setY(rows[120]);
        for (var body : center.getWorld().getNearbyEntities(origin, radius, rows[121], radius,
                entity -> entity instanceof LivingEntity && entity != player)) {
            carry((LivingEntity) body);
            if (isRemoved()) return;
        }
        carry(player);
    }

    private boolean swimmer(LivingEntity target) {
        var gate2735 = BloodGate.Whirlpool_swimmer_gate1.observe(target.isValid());
        if (gate2735.probe == 2) gate2735 = gate2735.observe(target.isDead());
        if (gate2735.probe == 3) gate2735 = gate2735.observe(target.getWorld() != center.getWorld());
        if (gate2735.probe == 4) gate2735 = gate2735.observe(target.hasMetadata("BendingImmunity"));
        if (gate2735.probe == 5) gate2735 = gate2735.observe(target.hasMetadata("BendingMovementImmunity"));
        if (gate2735.accept()) return false;
        boolean vehicle = target.isInsideVehicle();
        var decision1314 = BloodGate.Whirlpool_swimmer_decision1.observe(vehicle);
        if (decision1314.probe == 2) decision1314 = decision1314.observe(water(target.getLocation()));
        boolean wet = decision1314.accept();
        boolean caster = target == player;
        var decision1315 = BloodGate.Whirlpool_swimmer_decision2.observe(wet);
        if (decision1315.probe == 2) decision1315 = decision1315.observe(caster);
        if (decision1315.probe == 3) decision1315 = decision1315.observe(player.getGameMode() == GameMode.SPECTATOR);
        boolean spectator = decision1315.accept();
        var decision1316 = BloodGate.Whirlpool_swimmer_decision3.observe(wet);
        if (decision1316.probe == 2) decision1316 = decision1316.observe(caster);
        if (decision1316.probe == 3) decision1316 = decision1316.observe(spectator);
        if (decision1316.probe == 4) decision1316 = decision1316.observe(player.getGameMode() == GameMode.CREATIVE);
        boolean creative = decision1316.accept();
        var decision1317 = BloodGate.Whirlpool_swimmer_decision4.observe(wet);
        if (decision1317.probe == 2) decision1317 = decision1317.observe(caster);
        if (decision1317.probe == 3) decision1317 = decision1317.observe(Wilds.hostile(this, target));
        boolean hostile = decision1317.accept();
        return BloodRules.finalsailing_target(caster, spectator, creative, hostile, vehicle, wet);
    }

    private double spread() {
        return rows[122];
    }

    private void carry(LivingEntity target) {
        Location feet = target.getLocation();
        double[] entry = new double[3];
        var decision1318 = BloodGate.Whirlpool_carry_decision1.observe(BloodRules.ritual_swimmer(source.getY(), depth, feet.getY(), entry));
        if (decision1318.probe == 2) decision1318 = decision1318.observe(swimmer(target));
        if (decision1318.accept()) return;
        double[] ray = new double[4];
        BloodRules.ritual_inward(center.getX(), center.getY(), center.getZ(), feet.getX(), feet.getY(), feet.getZ(), ray);
        Vector inward = new Vector(ray[0], 0, ray[1]);
        double[] drift = new double[4 + 8 * 8];
        int steps = BloodRules.flood_drift(spread(), radius, ray[0], ray[1],
                ray[2], Math.hypot(ray[2], ray[3]), feet.getY(), entry[0], drift);
        if (steps == 0) return;
        for (int step = 0; step < steps; step++) {
            if (!water(feet.clone().add(drift[4 + 2 * step], 0, drift[5 + 2 * step]))) return;
        }
        var gate2736 = BloodGate.Whirlpool_carry_gate1.observe(AirMovementRoute.clear(this, feet.clone().add(0, entry[1], 0), inward, entry[2]));
        if (gate2736.probe == 2) gate2736 = gate2736.observe(drift[3] == 0);
        if (gate2736.accept()) return;
        Vector motion = new Vector(drift[0], drift[1], drift[2]);
        if (!CastChecks.canMove(this, target, motion)) return;
        GeneralMethods.trySetVelocity(this, target, motion, (body, actual) ->
                body == target && CastChecks.active(this) && swimmer(target)
                && target.getWorld() == feet.getWorld() && feet.distanceSquared(target.getLocation()) < pool[0]
                && CastChecks.canMove(this, target, actual));
    }

    private void render() {
        int visible = BloodRules.armswing_funnel(getRunningTicks(), radius, depth, Math.PI, center.getY(), rows);
        if (visible < 0) { remove(); return; }
        double[] frame = new double[1 + 3 * CRESTS];
        for (int row = 0; row < visible && !isRemoved(); row++) {
            int offset = row * (2 + CRESTS);
            double width = rows[offset];
            int cues = (int) rows[offset + 1];
            for (int i = 0; i < CRESTS; i++) {
                double theta = rows[offset + 2 + i];
                frame[1 + 3 * i] = Math.cos(theta);
                frame[2 + 3 * i] = Math.sin(theta);
            }
            int crests = BloodRules.ritual_foam(row, cues, width, frame);
            Location axis = center.clone().add(0, frame[0], 0);
            if ((cues & 1) != 0) axis.getWorld().spawnParticle(Particle.BUBBLE, axis, 2, .2, .06, .2, 0);
            for (int i = 0; i < crests && !isRemoved(); i++) {
                int style = (int) frame[3 + 3 * i];
                double theta = rows[offset + 2 + i];
                Location at = axis.clone().add(frame[1 + 3 * i], 0, frame[2 + 3 * i]);
                if (!water(at)) {
                    if (style != 0) foam.hide(i);
                    continue;
                }
                if ((cues & 2) != 0) at.getWorld().spawnParticle(Particle.BUBBLE, at, 1, .05, .035, .05, 0);
                if (style == 0) continue;
                if (!foam.due(i)) continue;
                var material = style == 1 ? Material.ICE : Material.FROSTED_ICE;
                var rotation = new Quaternionf().rotateY((float) -theta).rotateX((float) pool[1]);
                if (!foam.pose(i, at, material, .3f, .22f, .45f, rotation)) continue;
                var display = foam.place(i, at, material);
                if (display == null) continue;
                if (display.getTeleportDuration() == 0) {
                    display.setGravity(false);
                    display.setInvulnerable(true);
                    display.setBrightness(LIGHT);
                    DisplayMotion.smooth(display);
                }
                MovingBlock.pose(display, .3f, .22f, .45f, rotation);
            }
        }
    }

    @Override public void remove() {
        var liveBranch709 = BloodGate.Whirlpool_remove_branch1.observe(player == null);
        if (liveBranch709.probe == 2) liveBranch709 = liveBranch709.observe(isRemoved());
        if (liveBranch709.accept()) return;
        foam.close();
        super.remove();
    }

    @Override public Object createNewComboInstance(Player player) { return new Whirlpool(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Whirlpool"; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Whirlpool.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Whirlpool.isSneakAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Whirlpool.isCollidable; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Whirlpool.getCooldown); }
    @Override public Block getSourceBlock() { return source; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.WATER; }
}
