package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** The same three blades preview their sprint spread before the punch locks their paths. */
public final class IceClaws extends IceAbility {
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("Charge") private int charge;
    private int slot, slow;
    private Location hand;
    private FrostShards volley;
    private boolean fired;

    public IceClaws(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canIcebend()) return;
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_IceClaws_Damage);
            range = Wilds.number(this, "range", BloodTuning.Wilds_IceClaws_Range);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_IceClaws_Cooldown);
            charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_IceClaws_Charge);
            slow = Math.clamp(Wilds.ticks(this, "slow-duration", BloodTuning.Wilds_IceClaws_SlowDuration), BloodTuning.Rule_IceClaws_Bounds_slow_duration_Min, BloodTuning.Rule_IceClaws_Bounds_slow_duration_Max);
            slot = bPlayer.getCurrentSlot() + 1;
            hand = hand(GeneralMethods.getBendingEye(player));
            start(false);
        });
    }

    private static Location hand(Location eye) {
        Vector aim = eye.getDirection();
        double[] pos = new double[3];
        BloodRules.skating_hand(eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(), pos);
        return point(eye, pos, 0);
    }

    private static Location point(Location eye, double[] row, int p) {
        Location at = eye.clone();
        at.setX(row[p]);
        at.setY(row[p + 1]);
        at.setZ(row[p + 2]);
        return at;
    }

    private double[] layout(Location eye) {
        Vector side = CastChecks.horizontal(player).crossProduct(new Vector(0, 1, 0));
        Vector aim = eye.getDirection();
        double[] layout = new double[51];
        BloodRules.skating_blades(player.isSprinting(), eye.getPitch(), side.getX(), side.getZ(),
                aim.getX(), aim.getY(), aim.getZ(), Math.sin(Math.toRadians(12)), Math.cos(Math.toRadians(12)),
                eye.getX(), eye.getY(), eye.getZ(), layout);
        return layout;
    }

    private static Vector direction(Location eye, int blade, double[] layout) {
        int p = 6 + blade * 3;
        return new Vector(layout[p], layout[p + 1], layout[p + 2]);
    }

    private Location[] blades(Location eye, double[] layout) {
        int[] offsets = new int[3];
        int[] probes = new int[5];
        int middle = BloodRules.spearcast_blades(offsets, probes);
        Location[] centers = new Location[offsets.length];
        for (int i = 0; i < centers.length; i++) centers[i] = point(eye, layout, offsets[i]);
        hand = centers[middle];
        for (int i = 0; i < centers.length; i++) {
            int p = offsets[i];
            Location center = centers[i];
            Location tip = point(eye, layout, p + 3);
            Vector toTip = new Vector(layout[p + 6], layout[p + 7], layout[p + 8]);
            Vector back = new Vector(layout[p + 9], layout[p + 10], layout[p + 11]);
            for (int probe : probes) {
                boolean clear = switch (probe) {
                    case BloodRules.SPEARCAST_OP_ORIGIN -> CastChecks.permitted(this, center);
                    case BloodRules.SPEARCAST_OP_TIP -> CastChecks.permitted(this, tip);
                    case BloodRules.SPEARCAST_OP_SHIELD -> !AirShield.blocksAttack(this, eye, tip);
                    case BloodRules.SPEARCAST_OP_FORWARD -> WaterSpout.clearTravelPath(eye, toTip, FrostShards.CLAW_RADIUS);
                    case BloodRules.SPEARCAST_OP_BACK -> WaterSpout.clearTravelPath(center, back, FrostShards.CLAW_RADIUS);
                    default -> throw new IllegalStateException("Unknown claw probe");
                };
                if (!clear) return null;
            }
        }
        return centers;
    }

    private boolean holding() { return holding(true); }

    private boolean holding(boolean punch) {
        var gate2818 = BloodGate.IceClaws_holding_gate1.observe(CastChecks.maintain(this, true));
        if (gate2818.probe == 2) gate2818 = gate2818.observe(bPlayer.canIcebend());
        if (gate2818.probe == 3) gate2818 = gate2818.observe(bPlayer.getCurrentSlot() + 1 != slot);
        if (gate2818.probe == 4) gate2818 = gate2818.observe(CastChecks.bound(this, slot));
        if (gate2818.accept()) return false;
        int action = BloodRules.skating_holding(getRunningTicks(), formed(), punch);
        var decision1341 = BloodGate.IceClaws_holding_decision1.observe(action > 0);
        if (decision1341.probe == 2) decision1341 = decision1341.observe(action == 0);
        if (decision1341.probe == 3) decision1341 = decision1341.observe(player.isSneaking());
        return decision1341.accept();
    }

    @Override public void progress() {
        if (fired) {
            var gate2819 = BloodGate.IceClaws_progress_gate1.observe(CastChecks.maintain(this, false));
            if (gate2819.probe == 2) gate2819 = gate2819.observe(bPlayer.canIcebend());
            if (gate2819.accept()) { remove(); return; }
            volley.progress();
            if (!volley.flying()) remove();
            return;
        }
        if (!holding(false)) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player);
        double[] layout = layout(eye);
        Location[] centers = blades(eye, layout);
        int phase = BloodRules.skating_claws(getRunningTicks(), charge, formed(), centers != null, false, range, layout);
        if (phase < 0) { remove(); return; }
        if (phase < 2) {
            if (phase == 1) player.getWorld().spawnParticle(Particle.SPLASH, hand, 2, .08, .08, .08, 0);
            return;
        }
        if (phase == 2) {
            if (!CastChecks.pay(this)) { remove(); return; }
            volley = new FrostShards(this, true, damage, slow);
            bPlayer.addCooldown(this);
            if (isRemoved()) return;
            player.getWorld().playSound(hand, Sound.BLOCK_GLASS_PLACE, .45f, 1.65f);
        }
        for (int i = 0; i < centers.length; i++) volley.show(i, centers[i], direction(eye, i, layout));
        if (isRemoved()) return;
        player.getWorld().spawnParticle(Particle.SNOWFLAKE, hand, 1, .06, .04, .06, 0);
    }

    public void fire() {
        var gate2820 = BloodGate.IceClaws_fire_gate1.observe(formed());
        if (gate2820.probe == 2) gate2820 = gate2820.observe(fired);
        if (gate2820.probe == 3) gate2820 = gate2820.observe(holding());
        if (gate2820.accept()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        double[] layout = layout(eye);
        Location[] centers = blades(eye, layout);
        if (BloodRules.skating_claws(getRunningTicks(), charge, formed(), centers != null, true, range, layout) < 0) {
            remove();
            return;
        }
        fired = true;
        double reach = layout[5];
        for (int i = 0; i < centers.length; i++) volley.launch(i, centers[i], direction(eye, i, layout), reach);
        if (!volley.flying()) { remove(); return; }
        player.getWorld().playSound(hand, Sound.BLOCK_GLASS_BREAK, .4f, 1.9f);
    }

    public boolean formed() { return volley != null; }
    public boolean fired() { return fired; }

    @Override public void remove() {
        if (isRemoved()) return;
        try { if (volley != null) volley.close(); }
        finally { super.remove(); }
    }

    @Override public String getName() { return "IceClaws"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.IceClaws.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.IceClaws.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.IceClaws_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> formed();
                case 2 -> fired;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isCollidable() {
        var policy = BloodGate.IceClaws_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> fired;
                case 2 -> volley.flying();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return FrostShards.CLAW_RADIUS; }
    @Override public List<Location> getLocations() { return fired ? volley.heads() : List.of(); }
    @Override public Location getLocation() { return isCollidable() ? getLocations().getFirst() : hand; }
    @Override public ElementalPart elementAt(Location point) {
        return fired ? ElementalPart.ICE_SHOT : formed() ? ElementalPart.HELD_ICE : ElementalPart.NONE;
    }
    @Override public void handleCollision(Collision collision) {
        if (isCollidable()) {
            volley.collide(collision);
            if (!volley.flying()) remove();
        }
    }
}
