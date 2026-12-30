package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** The sweep guides a bank of mist from the spout. Only eyes inside the mist are affected. */
public final class CloudBending extends CooperativeMove {
    private final Map<Player, PotionEffectType> covered = new HashMap<>();
    private Location center;
    private static final double[] PROFILE = new double[5];
    private static final int LIFETIME = BloodRules.flowing_channel(PROFILE);
    private WaterSourceVolume.Selection supply;

    public CloudBending(Player player) { super(player); }

    public boolean takesColumn(WaterSpout spout) {
        var policy = BloodGate.CloudBending_takesColumn;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> openerCast() == spout;
                case 2 -> supply != null;
                case 3 -> isRemoved();
                case 4 -> maintained();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean open(Location at) {
        var policy = BloodGate.CloudBending_open;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, at);
                case 2 -> solo();
                case 3 -> RegionProtection.isRegionProtected(partner(), at, this);
                case 4 -> isRemoved();
                case 5 -> at.getBlock().isPassable();
                case 6 -> AirShield.blocksAttack(this, at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean clear(Location from, Location to) {
        var path = to.toVector().subtract(from.toVector());
        var decision1043 = BloodGate.CloudBending_clear_decision1.observe(open(to));
        if (decision1043.probe == 2) decision1043 = decision1043.observe(GeneralMethods.checkDiagonalWall(from, path));
        if (decision1043.probe == 3) decision1043 = decision1043.observe(AirMovementRoute.clear(this, partner(), from, path, PROFILE[4]));
        if (decision1043.probe == 4) decision1043 = decision1043.observe(AirShield.blocksAttack(this, from, to));
        if (decision1043.probe == 5) decision1043 = decision1043.observe(isRemoved());
        return decision1043.accept();
    }

    @Override protected boolean prepare() {
        center = contact();
        if (!open(center) || !(openerCast() instanceof WaterSpout spout)) return false;
        supply = spout.cloudSupport(center.getBlock());
        var gate2221 = BloodGate.CloudBending_prepare_gate1.observe(supply == null);
        if (gate2221.probe == 2) gate2221 = gate2221.observe(sourceAllowed());
        if (gate2221.accept()) return false;
        var cell = supply.source();
        var cover = spout.getBaseBlock();
        // A live spout releases its own snow cover only after the combo commits.
        var liveBranch639 = BloodGate.CloudBending_prepare_branch1.observe(cover != null);
        if (liveBranch639.probe == 2) liveBranch639 = liveBranch639.observe(cover.getBlock().equals(cell));
        if (liveBranch639.probe == 3) liveBranch639 = liveBranch639.observe(cover.isExposed());
        if (liveBranch639.probe == 4) liveBranch639 = liveBranch639.observe(supply.data().equals(cover.getState().getBlockData()));
        if (liveBranch639.accept()) return true;
        var decision1044 = BloodGate.CloudBending_prepare_decision1.observe(supply.matches(cell));
        if (decision1044.probe == 2) decision1044 = decision1044.observe(WaterSourceVolume.canFeed(this, cell));
        return decision1044.accept();
    }

    private boolean sourceAllowed() {
        Location at = supply.source().getLocation();
        var decision1045 = BloodGate.CloudBending_sourceAllowed_decision1.observe(CastChecks.permitted(this, at));
        if (decision1045.probe == 2) decision1045 = decision1045.observe(solo());
        if (decision1045.probe == 3) decision1045 = decision1045.observe(RegionProtection.isRegionProtected(partner(), at, this));
        if (decision1045.probe == 4) decision1045 = decision1045.observe(isRemoved());
        return decision1045.accept();
    }

    @Override protected boolean activate() {
        var policy = BloodGate.CloudBending_activate;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> open(arrival());
                case 2 -> clear(arrival(), center);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override protected void advance(int tick) {
        long channel = BloodRules.astral_mist(tick, LIFETIME);
        if (channel == 0) { remove(); return; }
        for (; channel != 0; channel >>>= 4) {
            boolean valid = switch ((int) (channel & 15)) {
                case 1 -> open(center);
                case 2 -> !(center.distanceSquared(partner().getLocation()) > PROFILE[0]);
                case 3 -> sourceAllowed() && supply.matches(supply.source())
                        && WaterSourceVolume.feed(this, supply.source(), () -> maintained() && holdingChannel()
                                && sourceAllowed() && open(center));
                default -> false;
            };
            if (!valid) { remove(); return; }
        }
        Location eye = GeneralMethods.getBendingEye(partner());
        var look = eye.getDirection();
        double[] point = new double[22];
        int result = BloodRules.united_mist(tick, center.getX(), center.getY(), center.getZ(),
                eye.getX(), eye.getY(), eye.getZ(), look.getX(), look.getY(), look.getZ(),
                WaterPace.UTILITY.scale(PROFILE[1]), Math.PI, point);
        Location next = result == 2 ? eye.clone() : center.clone();
        next.setX(point[0]);
        next.setY(point[1]);
        next.setZ(point[2]);
        if (clear(center, next)) center = next;
        if (isRemoved()) return;
        double radius = point[3];
        double[] edges = new double[18];
        for (int i = 0; i < point[4]; i++) {
            double angle = point[6 + 2*i];
            edges[2*i] = Math.cos(angle);
            edges[2*i+1] = Math.sin(angle);
        }
        int count = BloodRules.flowing_bank(point, edges);
        if (count > 0) {
            center.getWorld().spawnParticle(Particle.CLOUD, center, 18, edges[16], .45, edges[16], .012);
            double spread = point[5];
            for (int i = 0; i < count; i++) {
                Location edge = center.clone().add(edges[2*i], 0, edges[2*i+1]);
                if (!clear(center, edge)) continue;
                if (point[7 + 2*i] != 0)
                    edge.getWorld().spawnParticle(Particle.CLOUD, edge, 6, spread, .34, spread, .006);
                else
                    edge.getWorld().spawnParticle(Particle.SPLASH, edge, 4, spread, .14, spread, .01);
            }
        }
        Map<Player, PotionEffectType> inside = new HashMap<>();
        for (var body : center.getWorld().getNearbyEntities(center, radius, PROFILE[2], radius)) {
            if (!(body instanceof Player target)) continue;
            var liveBranch640 = BloodGate.CloudBending_advance_branch1.observe(target.isValid());
            if (liveBranch640.probe == 2) liveBranch640 = liveBranch640.observe(target.isDead());
            if (liveBranch640.probe == 3) liveBranch640 = liveBranch640.observe(target.getGameMode() == GameMode.SPECTATOR);
            if (liveBranch640.accept()) continue;
            Location eyes = target.getEyeLocation();
            long checks = BloodRules.finalflowfront_cloud(center.getX(), center.getY(), center.getZ(),
                    eyes.getX(), eyes.getY(), eyes.getZ(), PROFILE[3], edges[17]);
            for (; checks != 0; checks >>>= 4) {
                int relation = (int) (checks & 15);
                if (relation >= 6) {
                    boolean allowed = switch (relation) {
                        case 6 -> {
                            if (center.getWorld() == null || center.getWorld() != eyes.getWorld())
                                throw new IllegalArgumentException("Cannot measure distance between worlds");
                            yield true;
                        }
                        case 7 -> clear(center, eyes);
                        case 8 -> CastChecks.permitted(this, target.getLocation());
                        case 9 -> solo() || !RegionProtection.isRegionProtected(partner(), target.getLocation(), this);
                        default -> false;
                    };
                    if (!allowed) break;
                    continue;
                }
                boolean grant = switch (relation) {
                    case 1 -> target == player;
                    case 2 -> target == partner();
                    case 3 -> BendingBoardManager.isTeammate(player, target);
                    case 4 -> BendingBoardManager.isTeammate(partner(), target);
                    case 5 -> enemy(target);
                    default -> false;
                };
                checks >>>= 4;
                if (grant) {
                    inside.put(target, (checks & 15) == 2 ? PotionEffectType.BLINDNESS : PotionEffectType.INVISIBILITY);
                    break;
                }
            }
        }
        // Shared grants preserve other clouds and any independently applied potion.
        Map.copyOf(covered).forEach((target, type) -> {
            if (inside.get(target) != type) {
                covered.remove(target);
                SpiritBuffs.release(target, this, type);
            }
        });
        inside.forEach((target, type) -> {
            if (isRemoved()) return;
            covered.put(target, type);
            SpiritBuffs.maintain(target, this, type, 0);
        });
    }

    @Override protected void cleanup() {
        covered.forEach((target, type) -> SpiritBuffs.release(target, this, type));
        covered.clear();
    }

    @Override public Location getLocation() { return center == null ? super.getLocation() : center.clone(); }
}
