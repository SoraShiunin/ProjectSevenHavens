package com.projectsevenhavens.team;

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
            if (height < 1 || height > 32 || earth.getDistance() > 64) return null;
            for (int i = current == null ? 1 : 1 - earth.getDistance(); i <= height; i++) {
                Location cell = base.clone().add(0, i - .5, 0);
                if (!allowed(cast, cell)) return null;
                TempBlock layer = TempBlock.get(cell.getBlock());
                if (current == null) {
                    if (layer != null || opener.raisedColumn(cell.getBlock()) != earth) return null;
                    raised.add(new Piece(cell.getBlock(), null));
                    continue;
                }
                if (layer == null || !layer.isExposed() || layer.getAbility().orElse(null) != earth) {
                    if (i > 0) return null;
                    continue;
                }
                if (i > 0) raised.add(new Piece(cell.getBlock(), layer));
                else buried.add(layer);
            }
            return raised.contains(new Piece(struck, current)) ? new Column(base, raised, buried, earth, current == null) : null;
        }

        static boolean allowed(CooperativeMove cast, Location at) {
            return CastChecks.permitted(cast, at) && (cast.solo()
                    || !RegionProtection.isRegionProtected(cast.partner(), at, cast))
                    && !cast.isRemoved() && BlockSource.loaded(at);
        }

        boolean lower(CooperativeMove cast) {
            Piece piece = raised.getLast();
            if (permanent) {
                // Propagate the impact down the actual column without undoing a permanent edit.
                if (!allowed(cast, piece.block().getLocation()) || earth.raisedColumn(piece.block()) != earth) return false;
                raised.removeLast();
                return true;
            }
            TempBlock top = piece.layer();
            if (!allowed(cast, top.getBlock().getLocation()) || !top.isExposed()) return false;
            EarthLayers.retire(top);
            if (!top.isReverted() || cast.isRemoved()) return false;
            raised.removeLast();
            if (raised.isEmpty()) {
                for (TempBlock layer : buried) {
                    if (!allowed(cast, layer.getBlock().getLocation()) || !layer.isExposed()) return false;
                    EarthLayers.retire(layer);
                    if (!layer.isReverted() || cast.isRemoved()) return false;
                }
            }
            return true;
        }

        static void strike(CooperativeMove cast, Set<UUID> hit, Location from, Location to,
                           double width, double damage, Vector push) {
            for (var body : ProjectileContact.between(cast, from, to, width)) {
                if (cast.isRemoved() || hit.size() >= 32) return;
                if (!(body instanceof LivingEntity victim) || hit.contains(body.getUniqueId()) || !cast.enemy(victim)) continue;
                Location center = body.getBoundingBox().getCenter().toLocation(body.getWorld());
                if (center.getWorld() != to.getWorld() || center.distanceSquared(to) > 25
                        || !AirMovementRoute.clear(cast, cast.partner(), to, center.toVector().subtract(to.toVector()), .01)
                        || AirShield.blocksAttack(cast, to, center) || cast.isRemoved()) continue;
                Location before = victim.getLocation();
                hit.add(victim.getUniqueId());
                if (!DamageHandler.damageEntityConfirmed(victim, damage, cast) || cast.isRemoved()) continue;
                GeneralMethods.trySetVelocity(cast, victim, push.clone(), (actual, velocity) ->
                        actual == victim && !cast.isRemoved() && cast.enemy(victim) && victim.getWorld() == before.getWorld()
                                && victim.getLocation().distanceSquared(before) < .000001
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
        Location below = at.clone().subtract(0, .55, 0);
        if (!Column.allowed(this, below) || !Column.allowed(this, at)) return null;
        Block block = below.getBlock();
        return (!TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block) || EarthLayers.settledSource(block))
                && EarthAbility.isEarthbendable(player, getName(), block)
                && GeneralMethods.collisionTop(block, at) == column.base().getY() ? block : null;
    }

    @Override protected void advance(int tick) {
        if (!column.raised().isEmpty()) {
            Piece top = column.raised().getLast();
            front = top.block().getLocation().add(.5, .5, .5);
            var debris = top.getBlockData();
            if (!column.lower(this)) { remove(); return; }
            front.getWorld().spawnParticle(Particle.CLOUD, front, 12, .4, .14, .4, .045);
            front.getWorld().spawnParticle(Particle.BLOCK, front, 20, .35, .3, .35, .07, debris);
            front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, 1, .7f);
            if (!column.raised().isEmpty()) return;
            if (!column.permanent() && floor(front) == null) { remove(); return; }
            for (int i = 0; i < 36; i++) {
                double angle = i * Math.PI / 18;
                Vector step = new Vector(Math.cos(angle) * .65, 0, Math.sin(angle) * .65);
                Location start = front.clone();
                if (column.permanent()) {
                    start.add(step.clone().multiply(.84 / Math.max(Math.abs(step.getX()), Math.abs(step.getZ()))));
                    if (floor(start) == null || !AirMovementRoute.clearFromSource(this, partner(), front,
                            start.toVector().subtract(front.toVector()), .32) || AirShield.blocksAttack(this, front, start)) continue;
                }
                spokes.add(new Spoke(start, step));
            }
        }
        for (var it = spokes.iterator(); it.hasNext();) {
            Spoke spoke = it.next();
            Location from = spoke.tip().clone(), to = spoke.tip().add(spoke.step());
            Block ground = floor(to);
            if (ground == null || !AirMovementRoute.clear(this, partner(), from, spoke.step(), .32)
                    || AirShield.blocksAttack(this, from, to)) { it.remove(); continue; }
            to.getWorld().spawnParticle(Particle.BLOCK, to, 7, .2, .28, .2, .055, ground.getBlockData());
            Column.strike(this, hit, from, to, .4, 5, spoke.step().clone().setY(.68));
            if (isRemoved()) return;
        }
        if (spokes.isEmpty() || ++radius == 11) remove();
    }

    @Override public Location getLocation() { return front == null ? super.getLocation() : front.clone(); }
}
