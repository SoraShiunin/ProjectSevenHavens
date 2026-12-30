package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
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
    private final double[] handGoals = new double[21];
    private final int[] lanes = new int[3];

    public static void punch(Player player) {
        Pull held = getAbility(player, Pull.class);
        if (held != null) held.remove();
        else new Pull(player);
    }

    public Pull(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_Pull_SelectRange_Initial, BloodTuning.Limit_Pull_SelectRange_Min, BloodTuning.Limit_Pull_SelectRange_Max);
            speed = CastChecks.number(CONFIG + "Speed", BloodTuning.Limit_Pull_Speed_Initial, BloodTuning.Limit_Pull_Speed_Min, BloodTuning.Limit_Pull_Speed_Max);
            duration = CastChecks.ticks(CONFIG + "HoldDuration", BloodTuning.Limit_Pull_HoldDuration_Millis, BloodTuning.Limit_Pull_HoldDuration_Cap);
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Pull_Cooldown));
            slot = bPlayer.getCurrentSlot() + 1;
            Location eye = GeneralMethods.getBendingEye(player);
            int maximum = BloodRules.flyrock_blocks(true, getConfig().getInt(CONFIG + "MaxBlocks", BloodTuning.Read_Pull_MaxBlocks), lanes);
            patch = new EarthPatch(this, eye, range, maximum);
            if (!patch.select(eye)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            for (long plan = BloodRules.ferry_pull(); plan != 0; plan >>>= 4) {
                boolean accepted = switch ((int) (plan & 15)) {
                    case BloodRules.FERRY_OP_EXTRACT -> patch.extract();
                    case BloodRules.FERRY_OP_RETRIEVE -> planRetrieval();
                    case BloodRules.FERRY_OP_SHOW -> patch.show();
                    case BloodRules.FERRY_OP_HOLD -> patch.hold();
                    case BloodRules.FERRY_OP_PAY -> CastChecks.pay(this);
                    case BloodRules.FERRY_OP_REMEMBER -> { patch.remember(); yield true; }
                    case BloodRules.FERRY_OP_COOL -> { bPlayer.addCooldown(this); yield true; }
                    case BloodRules.FERRY_OP_SOUND -> { if (!isRemoved()) playEarthbendingSound(getLocation()); yield true; }
                    default -> false;
                };
                if (!accepted) { remove(); return; }
            }
        });
    }

    public static boolean canSelect(Player player, Block block) {
        return EarthPatch.canSelect(player, "Pull", block);
    }

    private Location hand(EarthPatch.Stone stone, Location eye, Vector facing) {
        int count = BloodRules.flyrock_hands(eye.getX(), eye.getY(), eye.getZ(), facing.getX(), facing.getZ(),
                stone.lane, handGoals);
        for (int i = 0; i < count; i++) {
            Location target = eye.clone();
            target.setX(handGoals[i * 3]);
            target.setY(handGoals[i * 3 + 1]);
            target.setZ(handGoals[i * 3 + 2]);
            int p = 9 + i * 4;
            Vector ray = new Vector(handGoals[p], handGoals[p + 1], handGoals[p + 2]);
            double distance = handGoals[p + 3];
            var effectGate143 = BloodGate.Pull_hand_effect1.observe(stone.clear(target));
            if (effectGate143.probe == 2) effectGate143 = effectGate143.observe(com.projectsevenhavens.util.BlockSource.clearAim(eye, ray, distance, null));
            if (effectGate143.accept())
                return target;
        }
        return null;
    }

    private boolean planRetrieval() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector facing = CastChecks.horizontal(player);
        int n = 0;
        for (var stone : List.copyOf(patch.stones)) {
            stone.lane = lanes[n];
            Location target = hand(stone, eye, facing);
            int next = BloodRules.ferry_lane(n, target != null && stone.planRetrieval(target));
            if (next < 0) return false;
            if (next == n) patch.returnStone(stone);
            n = next;
        }
        patch.lift = 0; // Each retrieval owns its exit. A later throw starts from the actual hold.
        return !isRemoved() && n != 0;
    }

    @Override public void progress() {
        var decision501 = BloodGate.Pull_progress_decision1.observe(CastChecks.maintain(this, false));
        if (decision501.probe == 2) decision501 = decision501.observe(EarthInput.bound(player, slot, getName()));
        if (decision501.probe == 3) decision501 = decision501.observe(patch.intact());
        boolean active = decision501.accept();
        if (BloodRules.flyrock_pull(false, active, active && patch.ready, false, getRunningTicks(), readyAt, duration) == 0) {
            remove();
            return;
        }
        Vector facing = CastChecks.horizontal(player);
        Location eye = GeneralMethods.getBendingEye(player);
        boolean settled = true;
        for (var stone : List.copyOf(patch.stones)) {
            if (isRemoved()) return;
            Location target = stone.waypoint != null ? stone.waypoint : hand(stone, eye, facing);
            var decision502 = BloodGate.Pull_progress_decision2.observe(target == null);
            if (decision502.probe == 2) decision502 = decision502.observe(BloodRules.flyrock_retrieval(range, stone.center.distanceSquared(eye)));
            if (decision502.probe == 3) decision502 = decision502.observe(stone.approach(target, speed));
            if (decision502.accept()) {
                patch.returnStone(stone);
                continue;
            }
            int arrival = BloodRules.cliffs_retrieve(stone.waypoint != null, stone.center.distanceSquared(target), settled);
            if (arrival < 0) stone.waypoint = null;
            settled = arrival > 0;
        }
        int state = BloodRules.flyrock_pull(true, !isRemoved() && !patch.stones.isEmpty(), patch.ready,
                settled, getRunningTicks(), readyAt, duration);
        if (state == 0) { remove(); return; }
        if (state == 2) {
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

    public boolean isReady() {
        var policy = BloodGate.Pull_isReady;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> patch != null;
                case 2 -> patch.ready;
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public List<Block> getSourceBlocks() { return patch == null ? List.of() : patch.sources(); }
    @Override public String getName() { return "Pull"; }
    @Override public Location getLocation() { return patch == null ? null : patch.location(); }
    @Override public List<Location> getLocations() { return patch == null ? List.of() : patch.locations(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Pull.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Pull.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Pull.isHarmlessAbility; }
}
