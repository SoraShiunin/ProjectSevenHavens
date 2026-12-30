package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A steerable chain of excavations. Each eruption produces a local shock and falling debris. */
public final class EarthLine extends StoneVolley {
    private record Step(Block block, Location cursor, int stride) {}
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("PrepareCooldown") private int prepareCooldown;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.KNOCKBACK) private double push;
    @Attribute(Attribute.KNOCKUP) private double lift;
    private final Set<UUID> hit = new HashSet<>();
    private final Set<Block> visited = new HashSet<>();
    private final double[] site = new double[11];
    private final long[] clock = new long[3];
    private Block source;
    private EarthLayers.Source snapshot;
    private EarthLayers.SnowCover cover;
    private Vector direction;
    private Location cursor;
    private long launched;
    private double next;
    private int distance;
    private boolean finished;

    public EarthLine(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthLine_Cooldown);
        prepareCooldown = Wilds.ticks(this, "prepare-cooldown", BloodTuning.Wilds_EarthLine_PrepareCooldown);
        duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_EarthLine_Duration);
        BloodRules.finaldigging_line(
                Wilds.number(this, "select-range", BloodTuning.Wilds_EarthLine_SelectRange),
                Wilds.number(this, "source-keep-range", BloodTuning.Wilds_EarthLine_SourceKeepRange),
                Wilds.ticks(this, "step-interval", BloodTuning.Wilds_EarthLine_StepInterval),
                Wilds.ticks(this, "trail-revert", BloodTuning.Wilds_EarthLine_TrailRevert), site, clock);
        range = Wilds.number(this, "range", BloodTuning.Wilds_EarthLine_Range);
        radius = Wilds.number(this, "radius", BloodTuning.Wilds_EarthLine_Radius);
        damage = Wilds.number(this, "damage", BloodTuning.Wilds_EarthLine_Damage);
        push = Wilds.number(this, "push", BloodTuning.Wilds_EarthLine_Push);
        lift = Wilds.number(this, "lift", BloodTuning.Wilds_EarthLine_Lift);
        open(this::prepare);
    }

    private boolean floor(Block block) {
        var gate687 = BloodGate.EarthLine_floor_gate1.observe(available(block));
        if (gate687.probe == 2) gate687 = gate687.observe(block.getY() + 1 >= block.getWorld().getMaxHeight());
        if (gate687.accept()) return false;
        Block above = block.getRelative(BlockFace.UP);
        var decision443 = BloodGate.EarthLine_floor_decision1.observe(CastChecks.permitted(this, above.getLocation()));
        if (decision443.probe == 2) decision443 = decision443.observe(above.isLiquid());
        if (decision443.probe == 3) decision443 = decision443.observe(EarthLayers.openSurface(this, above));
        return decision443.accept();
    }

    private boolean reachable(Block block) {
        var policy = BloodGate.EarthLine_reachable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> floor(block);
                case 2 -> player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= site[1];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean prepare() {
        if (bPlayer.isOnCooldown(getName() + ":source")) return false;
        source = choose(site[0], this::reachable);
        if (source == null) return false;
        snapshot = new EarthLayers.Source(source);
        cover = EarthLayers.snowOver(this, source);
        if (cover == null) return false;
        origin = source.getLocation().add(.5, .5, .5);
        cursor = origin.clone();
        start(false);
        var gate688 = BloodGate.EarthLine_prepare_gate1.observe(ready());
        if (gate688.probe == 2) gate688 = gate688.observe(source.equals(choose(site[0], this::reachable)));
        if (gate688.accept()) return false;
        SourceFocus.earth(player, source, snapshot.data());
        bPlayer.addCooldown(getName() + ":source", BloodRules.deep_cooldown(prepareCooldown));
        return !isRemoved();
    }

    private boolean ready() {
        var decision444 = BloodGate.EarthLine_ready_decision1.observe(selected());
        if (decision444.probe == 2) decision444 = decision444.observe(BloodRules.finaldigging_hold(getRunningTicks(), clock[2], false) != 0);
        if (decision444.probe == 3) decision444 = decision444.observe(reachable(source));
        if (decision444.probe == 4) decision444 = decision444.observe(snapshot.matches(source));
        if (decision444.probe == 5) decision444 = decision444.observe(cover.matches(this));
        return decision444.accept();
    }

    private Vector heading() {
        Location aim = BlockSource.projectileAim(player, Math.clamp(range, site[5], site[6]), site[3], t -> Wilds.hostile(this, t));
        if (aim == null) return null;
        double[] flat = new double[2];
        return BloodRules.deep_heading(aim.getX() - cursor.getX(), aim.getZ() - cursor.getZ(), flat)
                ? new Vector(flat[0], 0, flat[1]) : null;
    }

    void release() {
        input(() -> {
            if (committed) return;
            var gate689 = BloodGate.EarthLine_release_gate1.observe(ready());
            if (gate689.probe == 2) gate689 = gate689.observe(DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), source, site[2]));
            if (gate689.accept()) {
                remove();
                return;
            }
            direction = heading();
            var gate690 = BloodGate.EarthLine_release_gate2.observe(direction == null);
            if (gate690.probe == 2) gate690 = gate690.observe(nextStep() == null);
            if (gate690.probe == 3) gate690 = gate690.observe(roomForModel());
            if (gate690.accept()) { remove(); return; }
            List<TempBlock> changes = new ArrayList<>();
            try {
                var gate691 = BloodGate.EarthLine_release_gate3.observe(ready());
                if (gate691.probe == 2) gate691 = gate691.observe(cover.borrow(this, changes));
                if (gate691.probe == 3) gate691 = gate691.observe(snapshot.take(this, source, changes));
                if (gate691.probe == 4) gate691 = gate691.observe(pay());
                if (gate691.accept()) {
                    remove();
                    return;
                }
                visited.add(source);
                launched = getCurrentTick();
                DynamicSources.remember(this, source, snapshot.data().getMaterial());
                EarthLayers.recoverSources(changes);
                bPlayer.addCooldown(this);
            } finally { EarthLayers.rollback(changes); }
        });
    }

    /** Follow the surface one block up or three down. Never look below an obstruction for another floor. */
    private Step nextStep() {
        double[] scan = new double[7];
        int stride = BloodRules.deep_surface(cursor.getX(), cursor.getY(), cursor.getZ(), direction.getX(),
                direction.getZ(), distance, range, scan);
        if (stride == 0) return null;
        Location at = cursor.clone();
        at.setX(scan[0]);
        at.setZ(scan[1]);
        for (int i = 2; i < scan.length; i++) {
            at.setY(scan[i]);
            if (!CastChecks.permitted(this, at)) return null;
            Block block = at.getBlock();
            if (visited.contains(block)) return null;
            var gate692 = BloodGate.EarthLine_nextStep_gate1.observe(block.isPassable());
            if (gate692.probe == 2) gate692 = gate692.observe(block.isLiquid());
            if (gate692.accept()) continue;
            if (!floor(block)) return null;
            Location from = cursor.getBlock().getLocation().add(.5, site[4], .5);
            Location to = block.getLocation().add(.5, site[4], .5);
            Location turn = (i == 2 ? from : to).clone();
            turn.setY(Math.max(from.getY(), to.getY()));
            var gate693 = BloodGate.EarthLine_nextStep_gate2.observe(unobstructed(from, turn));
            if (gate693.probe == 2) gate693 = gate693.observe(unobstructed(turn, to));
            if (gate693.accept()) return null;
            return new Step(block, at, stride);
        }
        return null;
    }

    private void strike(Location center) {
        double[] limits = new double[2];
        double reach = BloodRules.finaldigging_strike(radius, limits);
        for (var body : center.getWorld().getNearbyEntities(center, reach, reach, reach)) {
            if (isRemoved()) return;
            if (!(body instanceof LivingEntity target)) continue;
            var liveBranch311 = BloodGate.EarthLine_strike_branch1.observe(hit.contains(target.getUniqueId()));
            if (liveBranch311.probe == 2) liveBranch311 = liveBranch311.observe(Wilds.hostile(this, target));
            if (liveBranch311.probe == 3) liveBranch311 = liveBranch311.observe(ProjectileContact.overlapsSphere(center, reach, target.getBoundingBox()));
            if (liveBranch311.accept()) continue;
            Location before = target.getLocation();
            var gate694 = BloodGate.EarthLine_strike_gate1.observe(AirShield.blocksAttack(this, before));
            if (gate694.probe == 2) gate694 = gate694.observe(unobstructed(center.clone().add(0, site[9], 0), before.clone().add(0, target.getHeight() * site[10], 0)));
            if (gate694.accept()) continue;
            if (DamageHandler.damageEntityConfirmed(target, Math.clamp(damage, limits[0], limits[1]), this)) {
                hit.add(target.getUniqueId());
                if (!isRemoved()) {
                    BloodRules.rocks_line_contact(push, lift, direction.getX(), direction.getZ(), frame);
                    impulse(target, before, new Vector(frame[0], frame[1], frame[2]));
                }
            }
        }
    }

    private boolean erupt(Step step) {
        Block block = step.block;
        var layer = new EarthLayers.Source(block);
        var snow = EarthLayers.snowOver(this, block);
        if (snow == null) return false;
        Piece piece = piece(block, block.getLocation().add(.5, .5, .5));
        if (piece == null) return false;
        Location impact = null;
        for (long plan = BloodRules.earthform_eruption(clock[1]); plan != 0; plan >>>= 4) {
            int op = (int) (plan & 15);
            boolean accepted = switch (op) {
                case BloodRules.EARTHFORM_OP_FLOOR -> floor(block) && piece.display.isValid();
                case BloodRules.EARTHFORM_OP_SNOW -> snow.borrow(this, piece.layers);
                case BloodRules.EARTHFORM_OP_TAKE -> layer.take(this, block, piece.layers);
                case BloodRules.EARTHFORM_OP_RETIRE, BloodRules.EARTHFORM_OP_EXPIRE -> {
                    while (!piece.layers.isEmpty()) {
                        var change = piece.layers.removeLast();
                        var effectGate118 = BloodGate.EarthLine_erupt_effect1.observe(op == BloodRules.EARTHFORM_OP_RETIRE);
                        if (effectGate118.probe == 2) effectGate118 = effectGate118.observe(change.isExposed());
                        if (effectGate118.accept()) EarthLayers.retire(change);
                        else change.setRevertTime(clock[1]);
                    }
                    yield true;
                }
                case BloodRules.EARTHFORM_OP_ADVANCE -> {
                    visited.add(block);
                    cursor = step.cursor;
                    distance += step.stride;
                    piece.velocity = new Vector(0, site[7], 0);
                    sound(piece.at, Sound.BLOCK_STONE_BREAK, .65f, .8f);
                    impact = piece.at.clone().add(0, site[8], 0);
                    yield true;
                }
                case BloodRules.EARTHFORM_OP_SHIELD -> !AirShield.blocksAttack(this, impact);
                case BloodRules.EARTHFORM_OP_REACT -> !reactAt(impact, piece.shot, direction);
                case BloodRules.EARTHFORM_OP_SURVIVES -> pieces.contains(piece);
                case BloodRules.EARTHFORM_OP_STRIKE -> {
                    debris(piece, 6);
                    ExplosionDebris.burst(this, impact, piece.display.getBlock().getMaterial());
                    strike(impact);
                    yield true;
                }
                default -> false;
            };
            if (!accepted) {
                retire(piece);
                return false;
            }
        }
        return true;
    }

    @Override public void progress() {
        if (!committed) {
            if (!ready()) remove();
            else if (BloodRules.finaldigging_hold(getRunningTicks(), clock[2], false) == 2) SourceFocus.earth(player, source, snapshot.data());
            return;
        }
        if (!CastChecks.maintain(this, false)) { remove(); return; }
        for (Piece piece : List.copyOf(pieces)) {
            if (isRemoved()) return;
            if (!fall(piece, 0)) retire(piece);
        }
        long age = getCurrentTick() - launched;
        double[] upcoming = new double[3];
        int phase = finished ? 0 : BloodRules.rocks_line(age, duration, next, (int) clock[0], PACE, upcoming);
        if (phase < 0) finished = true;
        if (phase == 1) {
            var gate695 = BloodGate.EarthLine_progress_gate1.observe(player.isSneaking());
            if (gate695.probe == 2) gate695 = gate695.observe(selected());
            if (gate695.accept()) {
                Vector steer = heading();
                if (steer != null) direction = steer;
            }
            Step step = nextStep();
            var liveBranch312 = BloodGate.EarthLine_progress_branch1.observe(step == null);
            if (liveBranch312.probe == 2) liveBranch312 = liveBranch312.observe(erupt(step));
            if (liveBranch312.accept()) finished = true;
            else next = upcoming[step.stride];
        }
        var effectGate119 = BloodGate.EarthLine_progress_effect1.observe(finished);
        if (effectGate119.probe == 2) effectGate119 = effectGate119.observe(pieces.isEmpty());
        if (effectGate119.accept()) remove();
    }

    @Override boolean continues() { return !finished; }
    @Override public String getName() { return "EarthLine"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.EarthLine.getCollisionRadius; }
}
