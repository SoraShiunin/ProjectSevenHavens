package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A straight current ending beside the bank. The caster cannot steer or switch riders. */
public final class UndertowRescue extends WaterAbility implements HeldTechnique, TeamComboAbility {
    private static final int SOLO_WINDOW = BloodTuning.Constant_UndertowRescue_SOLO_WINDOW;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private final double[] profile = new double[8];
    private double range, speed, length;
    private int charge, duration, slot;
    private Player rider;
    private Location shore, entry, end;
    private Vector towardShore;
    private long arrivedAt = -1, ridingSince = -1;
    private boolean closing, solo, released;

    public UndertowRescue(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            double reach = Wilds.number(this, "range", BloodTuning.Wilds_UndertowRescue_Range);
            int[] times = {Wilds.ticks(this, "charge", BloodTuning.Wilds_UndertowRescue_Charge),
                    Wilds.ticks(this, "duration", BloodTuning.Wilds_UndertowRescue_Duration)};
            profile[0] = reach;
            profile[1] = Wilds.number(this, "speed", BloodTuning.Wilds_UndertowRescue_Speed);
            BloodRules.finalflowfront_rescue(profile, times);
            range = profile[0];
            speed = profile[1];
            charge = times[0];
            duration = times[1];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_UndertowRescue_Cooldown);
            slot = player.getInventory().getHeldItemSlot();
            shore = player.getLocation();
            var gate2543 = BloodGate.UndertowRescue_UndertowRescue_gate1.observe(SurfaceMark.grounded(player));
            if (gate2543.probe == 2) gate2543 = gate2543.observe(CastChecks.permitted(this, shore));
            if (gate2543.accept()) return;
            rider = aimed();
            if (rider == null) {
                if (!TeamComboManager.canSolo(player)) return;
                Block mark = BlockSource.aimed(player, range);
                if (mark == null) return;
                solo = true;
                rider = player;
                entry = mark.getLocation().add(.5, .25, .5);
                if (!naturalWater(entry)) return;
            } else {
                if (!swimming()) return;
                entry = rider.getLocation();
            }
            var gate2544 = BloodGate.UndertowRescue_UndertowRescue_gate2.observe(markLane());
            if (gate2544.probe == 2) gate2544 = gate2544.observe(clearLane());
            if (gate2544.probe == 3) gate2544 = gate2544.observe(Stamina.canAffordActivation(player, this));
            if (gate2544.accept()) return;
            start(false);
            var gate2545 = BloodGate.UndertowRescue_UndertowRescue_gate3.observe(solo);
            if (gate2545.probe == 2) gate2545 = gate2545.observe(CastChecks.active(this));
            if (gate2545.probe == 3) gate2545 = gate2545.observe(TeamComboManager.teammates(player, rider));
            if (gate2545.accept()) {
                rider.sendMessage(UiColors.LINK + "Undertow Rescue will pull you toward shore. Swim aside or Sneak to opt out.");
            }
        });
    }

    private Player aimed() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector direction = eye.getDirection();
        double distance = BlockSource.openReach(eye, direction, range);
        if (distance <= 0) return null;
        var hit = eye.getWorld().rayTraceEntities(eye, direction, distance, profile[5],
                entity -> entity instanceof Player other && other != player && player.canSee(other)
                        && other.getGameMode() != GameMode.SPECTATOR);
        return hit != null && hit.getHitEntity() instanceof Player other ? other : null;
    }

    private boolean swimming() {
        var liveBranch807 = BloodGate.UndertowRescue_swimming_branch1.observe(rider.isOnline());
        if (liveBranch807.probe == 2) liveBranch807 = liveBranch807.observe(rider.isValid());
        if (liveBranch807.probe == 3) liveBranch807 = liveBranch807.observe(rider.isDead());
        if (liveBranch807.probe == 4) liveBranch807 = liveBranch807.observe(rider.getWorld() != shore.getWorld());
        if (liveBranch807.probe == 5) liveBranch807 = liveBranch807.observe(rider.isInWater());
        if (liveBranch807.probe == 6) liveBranch807 = liveBranch807.observe(rider.isSwimming());
        if (liveBranch807.probe == 7) liveBranch807 = liveBranch807.observe(rider.isOnGround());
        if (liveBranch807.probe == 8) liveBranch807 = liveBranch807.observe(rider.isInsideVehicle());
        if (liveBranch807.probe == 9) liveBranch807 = liveBranch807.observe(rider.getPassengers().isEmpty());
        if (liveBranch807.probe == 10) liveBranch807 = liveBranch807.observe(rider.isFlying());
        if (liveBranch807.probe == 11) liveBranch807 = liveBranch807.observe(rider.isGliding());
        if (liveBranch807.probe == 12) liveBranch807 = liveBranch807.observe(rider.isRiptiding());
        if (liveBranch807.probe == 13) liveBranch807 = liveBranch807.observe(rider.isSneaking());
        if (liveBranch807.probe == 14) liveBranch807 = liveBranch807.observe(rider.hasMetadata("NPC"));
        if (liveBranch807.probe == 15) liveBranch807 = liveBranch807.observe(rider.hasMetadata("BendingImmunity"));
        if (liveBranch807.probe == 16) liveBranch807 = liveBranch807.observe(rider.hasMetadata("BendingMovementImmunity"));
        if (liveBranch807.probe == 17) liveBranch807 = liveBranch807.observe(MovementHandler.isStopped(rider));
        if (liveBranch807.probe == 18) liveBranch807 = liveBranch807.observe(solo ? TeamComboManager.canSolo(player) : TeamComboManager.teammates(player, rider));
        if (liveBranch807.accept()) return false;
        var profile = BendingPlayer.getBendingPlayer(rider);
        var decision1211 = BloodGate.UndertowRescue_swimming_decision1.observe(profile == null);
        if (decision1211.probe == 2) decision1211 = decision1211.observe(profile.isParalyzed());
        if (decision1211.probe == 3) decision1211 = decision1211.observe(profile.isBloodbent());
        if (decision1211.probe == 4) decision1211 = decision1211.observe(profile.isControlledByMetalClips());
        return decision1211.accept();
    }

    /** Keep the swimmer at least a half-width short of the bank, including diagonal approaches. */
    private boolean markLane() {
        Location support = shore.clone().subtract(0, profile[2], 0);
        int bankHeight = support.getBlockY() - entry.getBlockY();
        if (!CastChecks.permitted(this, support)) return false;
        int bankCheck = BloodRules.finalflowfront_bank(bankHeight, range, shore.getX(), shore.getY(), shore.getZ(),
                entry.getX(), entry.getY(), entry.getZ());
        if (bankCheck <= 0 || shore.getWorld() == null || shore.getWorld() != entry.getWorld()
                || player.getWorld() != shore.getWorld() || rider.getWorld() != entry.getWorld()) return false;
        Vector bank = support.getBlock().getLocation().add(.5, 0, .5).toVector();
        towardShore = bank.clone().subtract(entry.toVector()).setY(0);
        double half = rider.getWidth() * .5;
        double[] marks = new double[50];
        int limit = BloodRules.armswing_lane(entry.getX(), entry.getZ(), bank.getX(), bank.getZ(), half, marks);
        if (limit == 0) return false;
        towardShore.setX(marks[0]).setZ(marks[1]);
        for (int i = 2; i < limit; i += 3) {
            length = marks[i];
            end = entry.clone();
            end.setX(marks[i + 1]);
            end.setZ(marks[i + 2]);
            if (wetFootprint(BoundingBox.of(end.toVector(), half, .01, half))) return true;
        }
        return false;
    }

    private boolean naturalWater(Location at) {
        var gate2546 = BloodGate.UndertowRescue_naturalWater_gate1.observe(CastChecks.permitted(this, at));
        if (gate2546.probe == 2) gate2546 = gate2546.observe(solo);
        if (gate2546.probe == 3) gate2546 = gate2546.observe(RegionProtection.isRegionProtected(rider, at, this));
        if (gate2546.accept()) return false;
        Block block = at.getBlock();
        return block.getType() == Material.WATER && block.getBlockData() instanceof Levelled level
                && level.getLevel() == 0 && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block);
    }

    private boolean wetFootprint(BoundingBox swept) {
        for (int x = Location.locToBlock(swept.getMinX()); x <= Location.locToBlock(swept.getMaxX()); x++)
            for (int z = Location.locToBlock(swept.getMinZ()); z <= Location.locToBlock(swept.getMaxZ()); z++)
                if (!naturalWater(new Location(entry.getWorld(), x + .5, entry.getBlockY() + .5, z + .5))) return false;
        return true;
    }

    /** Check the full swim corridor, including corners crossed by the rider's current pose. */
    private boolean clearLane() { return BloodGate.UndertowRescue_clearLane.observe(clearLane(solo && ridingSince < 0)).accept();
    }

    private boolean clearLane(boolean preview) {
        Location feet = rider.getLocation();
        if (feet.getWorld() != entry.getWorld()) return false;
        var gate2547 = BloodGate.UndertowRescue_clearLane_gate1.observe(preview);
        if (gate2547.probe == 2) gate2547 = gate2547.observe(feet.getBlockY() != entry.getBlockY());
        if (gate2547.probe == 3) gate2547 = gate2547.observe(naturalWater(feet));
        if (gate2547.accept()) return false;
        double[] lane = new double[5];
        int count = BloodRules.armswing_corridor(length, towardShore.getX(), towardShore.getZ(), preview,
                entry.getX(), entry.getY(), entry.getZ(), feet.getX(), feet.getY(), feet.getZ(), lane);
        Vector step = new Vector(lane[0], 0, lane[1]);
        var box = rider.getBoundingBox().clone().shift(lane[2], lane[3], lane[4]);
        for (int i = 0; i < count; i++) {
            var swept = box.clone().expandDirectional(step.getX(), 0, step.getZ()).expand(-profile[7]);
            var gate2548 = BloodGate.UndertowRescue_clearLane_gate2.observe(wetFootprint(swept));
            if (gate2548.probe == 2) gate2548 = gate2548.observe(CastChecks.clearBody(this, rider, swept, null));
            if (gate2548.accept()) return false;
            box.shift(step);
        }
        return !isRemoved();
    }

    private boolean channel() {
        var gate2549 = BloodGate.UndertowRescue_channel_gate1.observe(CastChecks.maintain(this, true));
        if (gate2549.probe == 2) gate2549 = gate2549.observe(player.getWorld() != shore.getWorld());
        if (gate2549.probe == 3) gate2549 = gate2549.observe(player.getInventory().getHeldItemSlot() != slot);
        if (gate2549.accept()) return false;
        Location support = shore.clone().subtract(0, profile[2], 0);
        if (!CastChecks.permitted(this, support)) return false;
        var decision1212 = BloodGate.UndertowRescue_channel_decision1.observe(solo);
        if (decision1212.probe == 2) decision1212 = decision1212.observe(TeamComboManager.canSolo(player));
        if (decision1212.probe == 3) decision1212 = decision1212.observe(support.getBlock().getType().isSolid());
        boolean supported = decision1212.accept();
        // A protection or team hook can teleport either participant during the channel.
        if (isRemoved() || player.getWorld() != shore.getWorld() || rider.getWorld() != entry.getWorld()) return false;
        double elevation = solo && supported ? GeneralMethods.collisionTop(support.getBlock(), shore) - shore.getY() : 0;
        double offset = solo && supported && !(Math.abs(elevation) >= profile[3]) && released && ridingSince < 0
                ? player.getLocation().distanceSquared(shore) : 0;
        switch (BloodRules.armswing_channel(solo, released, ridingSince, getRunningTicks(), offset, range, supported, elevation)) {
            case -1 -> { return false; }
            case 1 -> { return swimming() && clearLane(); }
            case 2 -> { return clearLane(); }
            case 3 -> { return true; }
        }
        var decision1213 = BloodGate.UndertowRescue_channel_decision2.observe(player.isSneaking());
        if (decision1213.probe == 2) decision1213 = decision1213.observe(player.getLocation().distanceSquared(shore) <= profile[4]);
        if (decision1213.probe == 3) decision1213 = decision1213.observe(SurfaceMark.grounded(player));
        if (decision1213.probe == 4) decision1213 = decision1213.observe(solo);
        if (decision1213.probe == 5) decision1213 = decision1213.observe(swimming());
        if (decision1213.probe == 6) decision1213 = decision1213.observe(clearLane());
        return decision1213.accept();
    }

    private boolean waiting() {
        var policy = BloodGate.UndertowRescue_waiting;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> solo;
                case 2 -> rider.getLocation().getBlock().equals(entry.getBlock());
                case 3 -> inLane();
                case 4 -> player.hasLineOfSight(rider);
                case 5 -> bPlayer.isOnCooldown(this);
                case 6 -> Stamina.canAffordActivation(player, this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean inFoam() {
        var policy = BloodGate.UndertowRescue_inFoam;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> released;
                case 2 -> swimming();
                case 3 -> rider.getLocation().getBlockY() == entry.getBlockY();
                case 4 -> inLane();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean inLane() {
        Vector offset = rider.getLocation().toVector().subtract(entry.toVector()).setY(0);
        return BloodRules.flood_in_lane(offset.getX(), offset.getZ(), towardShore.getX(), towardShore.getZ(), length);
    }

    private boolean acceptRide() {
        var gate2550 = BloodGate.UndertowRescue_acceptRide_gate1.observe(ridingSince >= 0);
        if (gate2550.probe == 2) gate2550 = gate2550.observe(TeamComboManager.linked(this, rider));
        if (gate2550.probe == 3) gate2550 = gate2550.observe(channel());
        if (gate2550.probe == 4) gate2550 = gate2550.observe(waiting());
        if (gate2550.accept()) return false;
        if (solo) {
            if (!inFoam()) return false;
            // Join anywhere along the foam. Keep the original bank and never snap to the far end.
            entry = rider.getLocation();
            towardShore = end.toVector().subtract(entry.toVector()).setY(0);
            double[] route = new double[3];
            boolean usable = BloodRules.armswing_join(towardShore.getX(), towardShore.getZ(), range, route);
            length = route[0];
            if (!usable) return false;
            towardShore.setX(route[1]).setZ(route[2]);
            if (!clearLane(false)) return false;
        }
        if (!CastChecks.pay(this)) return false;
        ridingSince = getCurrentTick();
        bPlayer.addCooldown(this);
        return !isRemoved();
    }

    @Override public void progress() {
        double[] frame = new double[66];
        int plan = BloodRules.finalflowfront_progress(getCurrentTick(), getRunningTicks(), ridingSince, arrivedAt,
                duration, charge, solo, length, frame);
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.FINALFLOWFRONT_OP_CHANNEL -> { if (!channel()) { remove(); return; } }
                case BloodRules.FINALFLOWFRONT_OP_VERIFY -> {
                    var gate2551 = BloodGate.UndertowRescue_progress_gate1.observe(arrivedAt >= 0);
                    if (gate2551.probe == 2) gate2551 = gate2551.observe(TeamComboManager.linked(this, rider));
                    if (gate2551.accept()) { remove(); return; }
                }
                case BloodRules.FINALFLOWFRONT_OP_STOP -> remove();
                case BloodRules.FINALFLOWFRONT_OP_CARRY -> { if (!carry()) remove(); }
                case BloodRules.FINALFLOWFRONT_OP_WAIT -> { if (!waiting()) { remove(); return; } }
                case BloodRules.FINALFLOWFRONT_OP_AIM -> { if (aimed() != rider) { remove(); return; } }
                case BloodRules.FINALFLOWFRONT_OP_EXTEND -> {
                    if (arrivedAt >= 0) continue;
                    foam(frame[0], 4);
                    if (frame[0] < length) return;
                    if (!TeamComboManager.connect(this, rider)) { remove(); return; }
                    arrivedAt = getCurrentTick();
                    if (solo) player.sendMessage(UiColors.LINK + "Release Sneak and swim into the foam within " + SOLO_WINDOW / 20 + " seconds.");
                }
                case BloodRules.FINALFLOWFRONT_OP_PICKUP -> pickup(frame);
                default -> throw new IllegalStateException("Unknown rescue phase");
            }
        }
    }

    private void pickup(double[] frame) {
        int count = BloodRules.armswing_foam(solo, getCurrentTick(), arrivedAt, SOLO_WINDOW, getRunningTicks(), length,
                end.getX(), end.getZ(), towardShore.getX(), towardShore.getZ(), frame);
        if (count < 0) { remove(); return; }
        var gate2552 = BloodGate.UndertowRescue_pickup_gate1.observe(solo);
        if (gate2552.probe == 2) gate2552 = gate2552.observe(inFoam());
        if (gate2552.accept()) {
            for (int i = 0; i < count; i++) {
                Location point = end.clone();
                point.setX(frame[2 * i]);
                point.setY(entry.getBlockY() + profile[6]);
                point.setZ(frame[2 * i + 1]);
                point.getWorld().spawnParticle(Particle.SPLASH, point, i == count - 1 ? 2 : 1, .06, .025, .06, .015);
            }
            return;
        }
        if (!acceptRide()) remove();
    }

    private void foam(double fromBank, int count) {
        Location point = end.clone().subtract(towardShore.clone().multiply(fromBank));
        point.setY(entry.getBlockY() + profile[6]);
        point.getWorld().spawnParticle(Particle.SPLASH, point, count, .06, .025, .06, .015);
    }

    private boolean carry() {
        Location feet = rider.getLocation();
        Vector velocity = rider.getVelocity();
        double[] motionPlan = new double[6];
        int action = BloodRules.finalflowfront_carry(feet.getX(), feet.getY(), feet.getZ(), entry.getX(), entry.getZ(),
                towardShore.getX(), towardShore.getZ(), velocity.getX(), velocity.getY(), velocity.getZ(), speed, length, motionPlan);
        if (action < 0) return false;
        if (action == 0) return true;
        Vector motion = velocity.setX(motionPlan[0]).setZ(motionPlan[1]);
        Location next = feet.clone();
        next.setX(motionPlan[3]);
        next.setY(motionPlan[4]);
        next.setZ(motionPlan[5]);
        var swept = rider.getBoundingBox().clone().expandDirectional(motion.getX(), 0, motion.getZ());
        var gate2553 = BloodGate.UndertowRescue_carry_gate1.observe(next.getBlockY() != entry.getBlockY());
        if (gate2553.probe == 2) gate2553 = gate2553.observe(wetFootprint(swept));
        if (gate2553.probe == 3) gate2553 = gate2553.observe(CastChecks.canMove(this, rider, motion));
        if (gate2553.accept()) return false;
        Vector expected = motion.clone();
        if (!GeneralMethods.tryDirectMotion(this, rider, motion, (actor, actual) ->
                actor == rider && actual.equals(expected) && TeamComboManager.linked(this, rider)
                && channel() && stillAt(rider.getLocation(), feet)
                && wetFootprint(swept) && CastChecks.canMove(this, rider, actual))) return false;
        foam(motionPlan[2], 3);
        return true;
    }

    private static boolean stillAt(Location now, Location before) {
        if (now.getWorld() == null || now.getWorld() != before.getWorld()) return false;
        return BloodRules.responses_stationary(now.getX(), now.getY(), now.getZ(),
                before.getX(), before.getY(), before.getZ(), true);
    }

    public void interrupt() { remove(); }

    @Override public List<String> soloInstructions() {
        return List.of("Use /b teamcombo solo and select UndertowRescue.",
                "From the bank, aim at open natural water clear of players. Hold Sneak until the foam reaches the mark, then release.",
                "Stay on this slot and swim into the foam within " + SOLO_WINDOW / 20 + " seconds. It picks you up automatically.",
                "Pickup spends stamina and starts the cooldown. Sneak to cancel.");
    }

    @Override public void release() {
        var effectGate480 = BloodGate.UndertowRescue_release_effect1.observe(solo);
        if (effectGate480.probe == 2) effectGate480 = effectGate480.observe(arrivedAt >= 0);
        if (effectGate480.probe == 3) effectGate480 = effectGate480.observe(TeamComboManager.canSolo(player));
        if (effectGate480.accept()) released = true;
        else remove();
    }

    @Override public void remove() {
        var gate2554 = BloodGate.UndertowRescue_remove_gate1.observe(closing);
        if (gate2554.probe == 2) gate2554 = gate2554.observe(isRemoved());
        if (gate2554.probe == 3) gate2554 = gate2554.observe(player == null);
        if (gate2554.accept()) return;
        closing = true;
        TeamComboManager.end(this);
        super.remove();
    }

    @Override public boolean holding() { return com.projectsevenhavens.util.BloodCatalog.UndertowRescue.holding; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.UndertowRescue.consumesSustainedStamina; }
    @Override public String getName() { return "UndertowRescue"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return end == null ? null : end.clone(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.UndertowRescue.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.UndertowRescue.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.UndertowRescue.isHarmlessAbility; }
}
