package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

/** AirSlam drives the struck column back down. Each spoke dies independently at a gap or wall. */
public final class SiegePillar extends CooperativeMove {
    private record Spoke(Location tip, Vector step) {}
    private final List<Spoke> spokes = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();
    private Column column;
    private Location front;
    private int radius;
    private final double[] wave = new double[7];
    private final double[] tips = new double[36 * 4];

    public SiegePillar(Player player) { super(player); }

    /** Snapshot the one struck RaiseEarth column before either component is retired.
     * Both finishers release only those exact handles, and only after team payment. */
    record Piece(Block block, TempBlock layer) {
        org.bukkit.block.data.BlockData getBlockData() {
            return layer == null ? block.getBlockData() : layer.getBlockData();
        }
    }

    record Column(Location base, List<Piece> raised, List<TempBlock> buried, RaiseEarth earth, boolean permanent) {
        static Column read(CooperativeMove cast) {
            if (!(cast.openerCast() instanceof RaiseEarth opener) || !allowed(cast, cast.contact())) return null;
            Block struck = cast.contact().getBlock();
            TempBlock current = TempBlock.get(struck);
            RaiseEarth earth = opener.raisedColumn(struck);
            if (earth == null || !BlockSource.loaded(earth.getOrigin())) return null;
            Location base = earth.getOrigin().getBlock().getLocation().add(.5, 1, .5);
            List<Piece> raised = new ArrayList<>();
            List<TempBlock> buried = new ArrayList<>();
            int height = earth.getLocation().getBlockY() - earth.getOrigin().getBlockY();
            double[] offsets = new double[96];
            int layers = BloodRules.breach_column(height, earth.getDistance(), current == null, offsets);
            if (layers < 0) return null;
            for (int i = 0; i < layers; i++) {
                Location cell = base.clone().add(0, offsets[i], 0);
                if (!allowed(cast, cell)) return null;
                TempBlock layer = TempBlock.get(cell.getBlock());
                boolean owned = current == null
                        ? layer == null && opener.raisedColumn(cell.getBlock()) == earth
                        : layer != null && layer.isExposed() && layer.getAbility().orElse(null) == earth;
                switch (BloodRules.breach_piece(current == null, offsets[i] > 0, owned)) {
                    case -1 -> { return null; }
                    case 1 -> buried.add(layer);
                    case 2 -> raised.add(new Piece(cell.getBlock(), layer));
                }
            }
            return raised.contains(new Piece(struck, current)) ? new Column(base, raised, buried, earth, current == null) : null;
        }

        static boolean allowed(CooperativeMove cast, Location at) {
            var policy = BloodGate.SiegePillar_allowed;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> CastChecks.permitted(cast, at);
                    case 2 -> cast.solo();
                    case 3 -> RegionProtection.isRegionProtected(cast.partner(), at, cast);
                    case 4 -> cast.isRemoved();
                    case 5 -> BlockSource.loaded(at);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean lower(CooperativeMove cast) {
            Piece piece = raised.getLast();
            int[] actions = new int[3];
            int count = BloodRules.siege_lower(raised.size(), permanent, actions);
            for (int i = 0; i < count; i++) {
                switch (actions[i]) {
                    case 1 -> {
                        var effectGate432 = BloodGate.SiegePillar_lower_effect1.observe(allowed(cast, piece.block().getLocation()));
                        if (effectGate432.probe == 2) effectGate432 = effectGate432.observe(earth.raisedColumn(piece.block()) != earth);
                        if (effectGate432.accept())
                            return false;
                    }
                    case 2 -> { if (!retireLayer(cast, piece.layer())) return false; }
                    case 3 -> raised.removeLast();
                    case 4 -> {
                        for (TempBlock layer : buried) if (!retireLayer(cast, layer)) return false;
                    }
                }
            }
            return true;
        }

        private static boolean retireLayer(CooperativeMove cast, TempBlock layer) {
            var gate2245 = BloodGate.SiegePillar_retireLayer_gate1.observe(allowed(cast, layer.getBlock().getLocation()));
            if (gate2245.probe == 2) gate2245 = gate2245.observe(layer.isExposed());
            if (gate2245.accept()) return false;
            EarthLayers.retire(layer);
            var decision1058 = BloodGate.SiegePillar_retireLayer_decision1.observe(layer.isReverted());
            if (decision1058.probe == 2) decision1058 = decision1058.observe(cast.isRemoved());
            return decision1058.accept();
        }

        static void strike(CooperativeMove cast, Set<UUID> hit, Location from, Location to,
                           double width, double damage, Vector push) {
            for (var body : ProjectileContact.between(cast, from, to, width)) {
                var decision1059 = BloodGate.SiegePillar_strike_decision1.observe(cast.isRemoved());
                if (decision1059.probe == 2) decision1059 = decision1059.observe(BloodTuning.Quota_SiegePillar_hit.admit(hit.size()));
                if (decision1059.accept()) return;
                if (!(body instanceof LivingEntity victim)) continue;
                var liveBranch650 = BloodGate.SiegePillar_strike_branch1.observe(hit.contains(body.getUniqueId()));
                if (liveBranch650.probe == 2) liveBranch650 = liveBranch650.observe(cast.enemy(victim));
                if (liveBranch650.accept()) continue;
                Location center = body.getBoundingBox().getCenter().toLocation(body.getWorld());
                if (center.getWorld() != to.getWorld()) continue;
                double[] ray = new double[4];
                var decision1060 = BloodGate.SiegePillar_strike_decision2.observe(BloodRules.siege_contact(center.getX(), center.getY(), center.getZ(), to.getX(), to.getY(), to.getZ(), ray));
                if (decision1060.probe == 2) decision1060 = decision1060.observe(AirMovementRoute.clear(cast, cast.partner(), to, new Vector(ray[0], ray[1], ray[2]), ray[3]));
                if (decision1060.probe == 3) decision1060 = decision1060.observe(AirShield.blocksAttack(cast, to, center));
                if (decision1060.probe == 4) decision1060 = decision1060.observe(cast.isRemoved());
                if (decision1060.accept()) continue;
                Location before = victim.getLocation();
                hit.add(victim.getUniqueId());
                var gate2246 = BloodGate.SiegePillar_strike_gate1.observe(DamageHandler.damageEntityConfirmed(victim, damage, cast));
                if (gate2246.probe == 2) gate2246 = gate2246.observe(cast.isRemoved());
                if (gate2246.accept()) continue;
                GeneralMethods.trySetVelocity(cast, victim, push.clone(), (actual, velocity) ->
                        actual == victim && !cast.isRemoved() && cast.enemy(victim) && victim.getWorld() == before.getWorld()
                                && BloodRules.siege_impulse(false, victim.getLocation().distanceSquared(before))
                                && CastChecks.canMove(cast, victim, velocity)
                                && AirMovementRoute.permitted(cast, cast.partner(), before, velocity));
            }
        }
    }

    @Override protected boolean prepare() {
        column = Column.read(this);
        return column != null;
    }

    @Override protected boolean activate() {
        front = contact();
        return !AirShield.blocksAttack(this, arrival(), front);
    }

    private Block floor(Location at) {
        Location below = at.clone().subtract(0, wave[6], 0);
        var gate2247 = BloodGate.SiegePillar_floor_gate1.observe(Column.allowed(this, below));
        if (gate2247.probe == 2) gate2247 = gate2247.observe(Column.allowed(this, at));
        if (gate2247.accept()) return null;
        Block block = below.getBlock();
        return (!TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block) || EarthLayers.settledSource(block))
                && EarthAbility.isEarthbendable(player, getName(), block)
                && GeneralMethods.collisionTop(block, at) == column.base().getY() ? block : null;
    }

    @Override protected void advance(int tick) {
        int action = BloodRules.breach_pillar(column.raised().size(), column.permanent(), radius, wave);
        if (action != 0) {
            Piece top = column.raised().getLast();
            front = top.block().getLocation().add(.5, .5, .5);
            var debris = top.getBlockData();
            if (!column.lower(this)) { remove(); return; }
            front.getWorld().spawnParticle(Particle.CLOUD, front, 12, .4, .14, .4, .045);
            front.getWorld().spawnParticle(Particle.BLOCK, front, 20, .35, .3, .35, .07, debris);
            front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, 1, .7f);
            if (action == 1) return;
            var gate2248 = BloodGate.SiegePillar_advance_gate1.observe(action == 2);
            if (gate2248.probe == 2) gate2248 = gate2248.observe(floor(front) == null);
            if (gate2248.accept()) { remove(); return; }
            double[] rays = new double[36 * 4];
            for (int i = 0; i < 36; i++) {
                double angle = Math.PI * i / 18;
                rays[4 * i] = Math.cos(angle);
                rays[4 * i + 2] = Math.sin(angle);
            }
            int count = BloodRules.breach_spokes(action == 3, front.getX(), front.getZ(), rays);
            for (int i = 0; i < count; i++) {
                Vector step = new Vector(rays[4 * i], 0, rays[4 * i + 2]);
                Location start = front.clone();
                if (action == 3) {
                    start.setX(rays[4 * i + 1]);
                    start.setZ(rays[4 * i + 3]);
                    var gate2249 = BloodGate.SiegePillar_advance_gate2.observe(floor(start) == null);
                    if (gate2249.probe == 2) gate2249 = gate2249.observe(AirMovementRoute.clearFromSource(this, partner(), front, start.toVector().subtract(front.toVector()), wave[2]));
                    if (gate2249.probe == 3) gate2249 = gate2249.observe(AirShield.blocksAttack(this, front, start));
                    if (gate2249.accept()) continue;
                }
                spokes.add(new Spoke(start, step));
            }
        }
        int cursor = 0;
        for (Spoke spoke : spokes) {
            tips[cursor++] = spoke.tip().getX();
            tips[cursor++] = spoke.tip().getZ();
            tips[cursor++] = spoke.step().getX();
            tips[cursor++] = spoke.step().getZ();
        }
        int end = BloodRules.breach_ring(spokes.size(), tips);
        var it = spokes.iterator();
        for (int offset = 0; offset < end; offset += 4) {
            Spoke spoke = it.next();
            Location from = spoke.tip().clone(), to = spoke.tip();
            to.setX(tips[offset]);
            to.setZ(tips[offset+1]);
            Block ground = floor(to);
            var gate2250 = BloodGate.SiegePillar_advance_gate3.observe(ground == null);
            if (gate2250.probe == 2) gate2250 = gate2250.observe(AirMovementRoute.clear(this, partner(), from, spoke.step(), wave[2]));
            if (gate2250.probe == 3) gate2250 = gate2250.observe(AirShield.blocksAttack(this, from, to));
            if (gate2250.accept()) { it.remove(); continue; }
            to.getWorld().spawnParticle(Particle.BLOCK, to, 7, .2, .28, .2, .055, ground.getBlockData());
            Column.strike(this, hit, from, to, wave[3], wave[4], spoke.step().clone().setY(wave[5]));
            if (isRemoved()) return;
        }
        if (!spokes.isEmpty()) radius = (int) wave[0];
        var effectGate433 = BloodGate.SiegePillar_advance_effect1.observe(spokes.isEmpty());
        if (effectGate433.probe == 2) effectGate433 = effectGate433.observe(wave[1] != 0);
        if (effectGate433.accept()) remove();
    }

    @Override public Location getLocation() { return front == null ? super.getLocation() : front.clone(); }
}
