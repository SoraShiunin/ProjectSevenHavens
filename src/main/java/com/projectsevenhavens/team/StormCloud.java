package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;

/** The struck water carries its gust or charge upward. Steering begins when it reaches cloud height. */
abstract class StormCloud extends CooperativeMove {
    private Block source;
    private Location origin;
    protected Location cloud;
    private boolean gathered;
    private int age;
    protected final Set<UUID> struck = new HashSet<>();
    private final Set<UUID> attempted = new HashSet<>();

    protected StormCloud(Player player) { super(player); }

    protected abstract ElementalPart charge();
    protected abstract void storm(int age);

    @Override protected final boolean prepare() {
        origin = contact();
        if (!permitted(origin)) return false;
        source = origin.getBlock();
        cloud = origin.clone().add(0, 7, 0);
        return clearLift();
    }

    protected final boolean permitted(Location at) {
        Player other = partner();
        var decision1062 = BloodGate.StormCloud_permitted_decision1.observe(CastChecks.permitted(this, at));
        if (decision1062.probe == 2) decision1062 = decision1062.observe(other == null);
        if (decision1062.probe == 3) decision1062 = decision1062.observe(other == player);
        if (decision1062.probe == 4) decision1062 = decision1062.observe(other.getWorld() == at.getWorld());
        if (decision1062.probe == 5) decision1062 = decision1062.observe(RegionProtection.isRegionProtected(other, at, this));
        if (decision1062.probe == 6) decision1062 = decision1062.observe(isRemoved());
        return decision1062.accept();
    }

    private static final int[] COLUMN = new int[11];
    private static final double[] RISE = new double[2];
    private static final int COLUMN_SIZE = BloodRules.teamstorm_column(COLUMN, RISE);

    private boolean clearLift() {
        for (int i = 0; i < COLUMN_SIZE; i++) {
            int offset = COLUMN[i] >>> 20;
            Block block = null;
            TempBlock layer = null;
            Material type = null;
            Object owner = null;
            for (int plan = COLUMN[i] & 0xfffff; plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.TEAMSTORM_OP_CLOUD -> { if (!permitted(cloud)) return false; }
                    case BloodRules.TEAMSTORM_OP_SHIELD -> { if (AirShield.blocksAttack(this, origin, cloud)) return false; }
                    case BloodRules.TEAMSTORM_OP_CELL -> {
                        Location cell = origin.clone().add(0, offset, 0);
                        if (!permitted(cell)) return false;
                        block = cell.getBlock();
                        layer = TempBlock.get(block);
                        type = block.getType();
                    }
                    case BloodRules.TEAMSTORM_OP_EXPOSED -> {
                        if (layer != null) {
                            owner = layer.getAbility().orElse(null);
                            var gate2254 = BloodGate.StormCloud_clearLift_gate1.observe(layer.isExposed());
                            if (gate2254.probe == 2) gate2254 = gate2254.observe(type != Material.WATER);
                            if (gate2254.accept()) return false;
                        }
                    }
                    case BloodRules.TEAMSTORM_OP_OWNED -> {
                        if (layer != null) {
                            if (owner != openerCast()) return false;
                            type = layer.getState().getType();
                        }
                    }
                    case BloodRules.TEAMSTORM_OP_RECOVERY -> {
                        var gate2255 = BloodGate.StormCloud_clearLift_gate2.observe(layer == null);
                        if (gate2255.probe == 2) gate2255 = gate2255.observe(TempBlock.hasRecoveryRecord(block));
                        if (gate2255.accept()) return false;
                    }
                    case BloodRules.TEAMSTORM_OP_SOURCE -> { var liveBranch652 = BloodGate.StormCloud_clearLift_branch1.observe(type.isAir());
                    if (liveBranch652.probe == 2) liveBranch652 = liveBranch652.observe(type != Material.WATER);
                    if (liveBranch652.accept()) return false; }
                    case BloodRules.TEAMSTORM_OP_AIR -> { if (!type.isAir()) return false; }
                    case BloodRules.TEAMSTORM_OP_ROOM -> { return room(cloud); }
                    default -> { return false; }
                }
            }
        }
        return false;
    }

    @Override protected final boolean activate() {
        Location impact = arrival();
        var decision1063 = BloodGate.StormCloud_activate_decision1.observe(permitted(impact));
        if (decision1063.probe == 2) decision1063 = decision1063.observe(partner().getEyeLocation().distanceSquared(cloud) <= BloodTuning.Rule_StormCloud_ReachSquared);
        if (decision1063.probe == 3) decision1063 = decision1063.observe(AirMovementRoute.clear(this, partner(), impact, origin.toVector().subtract(impact.toVector()), .025));
        if (decision1063.probe == 4) decision1063 = decision1063.observe(AirShield.blocksAttack(this, impact, origin));
        if (decision1063.probe == 5) decision1063 = decision1063.observe(clearLift());
        return decision1063.accept();
    }

    @Override protected final void advance(int tick) {
        var gate2256 = BloodGate.StormCloud_advance_gate1.observe(permitted(cloud));
        if (gate2256.probe == 2) gate2256 = gate2256.observe(partner().getWorld() != cloud.getWorld());
        if (gate2256.accept()) { remove(); return; }
        double distance = partner().getLocation().distanceSquared(cloud);
        int action = BloodRules.alliance_storm(gathered, distance, tick);
        if (action < 0) { remove(); return; }
        if (action == 0) {
            if (!lift()) remove();
            return;
        }
        if (!room(cloud)) { remove(); return; }
        attempted.clear();
        storm(++age);
        var effectGate434 = BloodGate.StormCloud_advance_effect1.observe(isRemoved());
        if (effectGate434.probe == 2) effectGate434 = effectGate434.observe(action == 2);
        if (effectGate434.accept()) render(tick);
    }

    private boolean lift() {
        Location head = WaterIntake.head(this);
        if (head == null) {
            if (!clearLift()) return false;
            WaterAbility.playWaterbendingSound(origin);
            origin.getWorld().spawnParticle(Particle.SPLASH, origin, 12, .22, .12, .22, .04);
            head = origin.clone();
            // WaterIntake starts within one block of the cell's top center, even at a low corner.
            head.setY(BloodRules.teamstorm_origin(head.getY(), source.getY(), RISE[0]));
        }
        Location next = EffectTravel.tip(head, cloud, RISE[1]);
        var gate2257 = BloodGate.StormCloud_lift_gate1.observe(permitted(origin));
        if (gate2257.probe == 2) gate2257 = gate2257.observe(permitted(next));
        if (gate2257.accept()) return false;
        var status = WaterIntake.step(this, source, head, cloud, true);
        int plan = BloodRules.teamstorm_lift(status == WaterIntake.Status.BLOCKED, status == WaterIntake.Status.ARRIVED);
        if (plan == 0) return false;
        Location tip = null;
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.TEAMSTORM_OP_TIP -> tip = WaterIntake.head(this);
                case BloodRules.TEAMSTORM_OP_ARRIVAL -> tip = cloud;
                case BloodRules.TEAMSTORM_OP_PERMIT -> { if (!permitted(tip)) return false; }
                case BloodRules.TEAMSTORM_OP_INTERCEPT -> { if (intercepted(tip)) return false; }
                case BloodRules.TEAMSTORM_OP_REACT -> {
                    if (reactAt(tip, charge(), tip.toVector().subtract(head.toVector()))) return false;
                }
                case BloodRules.TEAMSTORM_OP_ROOM -> { if (!room(cloud)) return false; }
                case BloodRules.TEAMSTORM_OP_GATHER -> {
                    gathered = true;
                    cloud.getWorld().spawnParticle(Particle.CLOUD, cloud, 24, .45, .16, .45, .05);
                }
                case BloodRules.TEAMSTORM_OP_TRAIL -> {
                    tip.getWorld().spawnParticle(Particle.SPLASH, tip, 4, .25, .15, .25, .02);
                    tip.getWorld().spawnParticle(Particle.CLOUD, tip, 3, .18, .12, .18, .02);
                }
                default -> { return false; }
            }
        }
        return true;
    }

    protected boolean intercepted(Location at) { return false; }

    private boolean room(Location next) {
        var policy = BloodGate.StormCloud_room;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> permitted(next);
                case 2 -> next.getBlock().getType().isAir();
                case 3 -> AirMovementRoute.clear(this, partner(), cloud, next.toVector().subtract(cloud.toVector()), 1);
                case 4 -> AirShield.blocksAttack(this, cloud, next);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Steer only the horizontal position. A roof beneath the cloud still catches every falling front. */
    protected final void steer() {
        Location aim = BlockSource.projectileAim(partner(), 18, .5,
                target -> !(target instanceof ArmorStand) && enemy(target));
        if (aim == null || aim.getWorld() != cloud.getWorld()) return;
        double[] point = new double[3];
        int result = BloodRules.joint_cloud(cloud.getX(), cloud.getY(), cloud.getZ(), aim.getX(),
                aim.getY(), aim.getZ(), .72, true, origin.getX(), origin.getY(), origin.getZ(), point);
        if (result == 0) return;
        Location next = result == 2 ? aim.clone() : cloud.clone();
        next.setX(point[0]);
        next.setY(point[1]);
        next.setZ(point[2]);
        if (room(next)) cloud = next;
    }

    private void render(int tick) {
        var world = cloud.getWorld();
        world.spawnParticle(Particle.CLOUD, cloud.clone().add(0, .25, 0), 6, .45, .16, .45, .008);
        for (int i = 0; i < 5; i++) {
            double angle = tick * .045 + i * Math.PI * .4;
            Location lobe = cloud.clone().add(.93 * Math.cos(angle), .14 * Math.sin(2 * angle), .93 * Math.sin(angle));
            world.spawnParticle(Particle.CLOUD, lobe, 3, .32, .14, .32, .005);
            world.spawnParticle(Particle.SPLASH, lobe.subtract(0, .24, 0), 4, .26, .08, .26, 0);
        }
        world.spawnParticle(Particle.DRIPPING_WATER, cloud.clone().subtract(0, .36, 0), 4, .6, .04, .6, .02);
    }

    protected final void hit(Location from, Location to, double width, double damage) {
        for (var body : ProjectileContact.between(this, from, to, width)) {
            var decision1064 = BloodGate.StormCloud_hit_decision1.observe(isRemoved());
            if (decision1064.probe == 2) decision1064 = decision1064.observe(BloodTuning.Quota_StormCloud_struck.admit(struck.size()));
            if (decision1064.accept()) return;
            if (!(body instanceof LivingEntity target)) continue;
            var liveBranch653 = BloodGate.StormCloud_hit_branch1.observe(target instanceof ArmorStand);
            if (liveBranch653.probe == 2) liveBranch653 = liveBranch653.observe(struck.contains(target.getUniqueId()));
            if (liveBranch653.probe == 3) liveBranch653 = liveBranch653.observe(enemy(target));
            if (liveBranch653.accept()) continue;
            Location center = body.getBoundingBox().getCenter().toLocation(body.getWorld());
            var gate2258 = BloodGate.StormCloud_hit_gate1.observe(permitted(center));
            if (gate2258.probe == 2) gate2258 = gate2258.observe(SurfaceMark.clear(this, from, center));
            if (gate2258.probe == 3) gate2258 = gate2258.observe(AirShield.blocksAttack(this, from, center));
            if (gate2258.probe == 4) gate2258 = gate2258.observe(attempted.add(body.getUniqueId()));
            if (gate2258.accept()) continue;
            if (DamageHandler.damageEntityConfirmed(target, damage, this)) struck.add(body.getUniqueId());
        }
    }

    @Override protected void cleanup() { WaterIntake.release(this); }

    @Override public Location getLocation() {
        Location head = WaterIntake.head(this);
        if (head != null) return head;
        Location at = gathered ? cloud : origin;
        return at == null ? null : at.clone();
    }
}
