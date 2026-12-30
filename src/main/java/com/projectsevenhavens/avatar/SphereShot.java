package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.avatar.ElementSphere.Mode;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

/** One independently aimed, swept and retired portion of a sphere. */
final class SphereShot implements AutoCloseable {
    private static final int TRAIL = BloodTuning.Constant_SphereShot_TRAIL;
    private static final double DRAG = Math.pow(.98, .75);
    private final double[] frame = new double[10];
    private final double[] strands;
    private double[] samples = new double[50 * 4];
    private final int[] rules = new int[15];
    private final double[] setup = new double[7];
    private int[] cells = new int[50 * 7];
    private double[] hull = new double[50 * 6];
    private final boolean pierces, wet;
    private static final Mode[] STRANDS = { Mode.AIR, Mode.EARTH, Mode.FIRE, Mode.WATER };
    private final ElementSphere owner;
    private final Mode mode;
    private final SphereTerrain terrain;
    private final AvatarVisuals visuals;
    private final Set<UUID> hit = new HashSet<>();
    private final List<TempBlock> water = new ArrayList<>();
    private final double range, damage, speed, width;
    private final boolean guided, blue;
    private Location point;
    private Vector direction, velocity;
    private Block previous;
    private int age;
    private double distance;
    private final Location launchRoot;
    private boolean closed;

    SphereShot(ElementSphere owner, Mode mode, Location eye, boolean blue, SphereTerrain terrain) {
        this.owner = owner;
        this.mode = mode;
        this.blue = blue;
        this.terrain = terrain;
        this.point = eye;
        Vector view = eye.getDirection();
        boolean steerable = BloodRules.magnitude_launch(mode.ordinal(), view.getX(), view.getY(), view.getZ(), setup, rules);
        direction = new Vector(setup[3], setup[4], setup[5]);
        double[] shot = new double[4];
        guided = BloodRules.avatarcast_shot(mode.ordinal(), owner.power(mode.key + "-range", setup[0]),
                owner.power(mode.key + "-damage", setup[1]),
                Wilds.number(owner, mode.key + "-speed", setup[2]),
                steerable && Wilds.flag(owner, "fire-controllable", BloodTuning.Wilds_SphereShot_FireControllable), shot, rules);
        pierces = rules[0] != 0;
        wet = rules[1] == 2;
        strands = rules[6] == 2 ? new double[7 * rules[4]] : null;
        range = shot[0];
        damage = shot[1];
        speed = shot[2];
        width = shot[3];
        velocity = direction.clone().multiply(speed);
        visuals = new AvatarVisuals(owner, rules[4]);
        launchRoot = rules[6] != 0 ? DisplayOrigin.body(owner.getPlayer()) : null;
    }

    void launch() {
        if (rules[6] == 1) visuals.place(0, launchRoot, owner.reserve(mode), .45f, .45f, new Quaternionf());
    }

    Location point() { return point; }
    ElementalPart material() { return mode.material; }

    private boolean live() {
        var policy = BloodGate.SphereShot_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closed;
                case 2 -> CastChecks.active(owner);
                case 3 -> point.getWorld() == owner.getPlayer().getWorld();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean advance() {
        if (!live()) return false;
        int courseType = BloodRules.elements_advance(++age, distance, range, guided, rules[6]);
        var gate410 = BloodGate.SphereShot_advance_gate1.observe(courseType < 0);
        if (gate410.probe == 2) gate410 = gate410.observe(CastChecks.permitted(owner, point));
        if (gate410.accept()) return false;
        Vector course = courseType == 1 ? velocity : null;
        var gate411 = BloodGate.SphereShot_advance_gate2.observe(courseType >= 2);
        if (gate411.probe == 2) gate411 = gate411.observe(owner.controls());
        if (gate411.accept()) {
            Location aim = BlockSource.projectileBlockAim(owner.getPlayer(), range, null);
            if (aim == null) return false;
            Location pivot = courseType == 3 ? point : GeneralMethods.getBendingEye(owner.getPlayer());
            course = aim.toVector().subtract(pivot.toVector());
        }
        int steps = BloodRules.cosmic_sweep(courseType == 1, range, distance, speed, DRAG,
                direction.getX(), direction.getY(), direction.getZ(), course == null ? 0 : course.getX(),
                course == null ? 0 : course.getY(), course == null ? 0 : course.getZ(), frame);
        if (steps <= 0) return false;
        direction = new Vector(frame[0], frame[1], frame[2]);
        if (samples.length < 4 * steps) {
            samples = new double[4 * steps];
            cells = new int[7 * steps];
            hull = new double[6 * steps];
        }
        steps = BloodRules.elements_path(point.getX(), point.getY(), point.getZ(), distance, steps, frame, samples);
        var world = point.getWorld();
        steps = BloodRules.magnitude_hulls(steps, width, world.getMinHeight(), world.getMaxHeight(), pierces, samples, cells, hull);
        for (int step = 0; step < steps * 4; step += 4) {
            Location next = point.clone();
            next.setX(samples[step]);
            next.setY(samples[step + 1]);
            next.setZ(samples[step + 2]);
            var gate412 = BloodGate.SphereShot_advance_gate3.observe(live());
            if (gate412.probe == 2) gate412 = gate412.observe(CastChecks.permitted(owner, next));
            if (gate412.probe == 3) gate412 = gate412.observe(GeneralMethods.crossesClosedCorner(point, next));
            if (gate412.probe == 4) gate412 = gate412.observe(AirShield.blocksAttack(owner, point, next));
            if (gate412.accept()) return false;
            if (blocked(next, true, step, world)) return false;
            var gate413 = BloodGate.SphereShot_advance_gate4.observe(owner.reactAt(next, material(), direction));
            if (gate413.probe == 2) gate413 = gate413.observe(live());
            if (gate413.probe == 3) gate413 = gate413.observe(blocked(next, false, step, world));
            if (gate413.accept()) return false;
            Block cell = next.getBlock();
            boolean fresh = !cell.equals(previous);
            var gate414 = BloodGate.SphereShot_advance_gate5.observe(fresh);
            if (gate414.probe == 2) gate414 = gate414.observe(rules[1] != 0);
            if (gate414.accept()) {
                if (wet) water.removeIf(TempBlock::isReverted);
                TempBlock lease = terrain.trail(cell, wet, blue);
                var gate415 = BloodGate.SphereShot_advance_gate6.observe(wet);
                if (gate415.probe == 2) gate415 = gate415.observe(lease != null);
                if (gate415.accept()) {
                    if (!live()) WaterSourceVolume.releaseLayer(lease);
                    else water.add(lease);
                }
            }
            if (!live()) return false;
            Location from = point;
            point = next;
            previous = cell;
            distance = samples[step + 3];
            if (fresh) trail();
            if (directHit(from, cell)) return false;
        }
        if (!live()) return false;
        if (rules[6] == 1) {
            velocity.setX(frame[7]).setY(frame[8]).setZ(frame[9]);
            var earth = owner.reserve(mode);
            if (!visuals.place(0, point, earth, 1, 1, new Quaternionf()))
                point.getWorld().spawnParticle(Particle.BLOCK, point, 7, .35, .35, .35, 0, earth);
        } else if (rules[6] == 2) drawStream();
        return true;
    }

    /** Test the head's full width, including taller collision shapes rooted in the block below it. */
    private boolean blocked(Location at, boolean incoming, int step, org.bukkit.World world) {
        // A live reaction may have moved the queried point between passes.
        var liveBranch86 = BloodGate.SphereShot_blocked_branch1.observe(at.getWorld() != world);
        if (liveBranch86.probe == 2) liveBranch86 = liveBranch86.observe(at.getX() != samples[step]);
        if (liveBranch86.probe == 3) liveBranch86 = liveBranch86.observe(at.getY() != samples[step + 1]);
        if (liveBranch86.probe == 4) liveBranch86 = liveBranch86.observe(at.getZ() != samples[step + 2]);
        if (liveBranch86.accept()) return blocked(at, incoming);
        return blocked(at, incoming, step / 4, cells, hull);
    }

    private boolean blocked(Location at, boolean incoming) {
        var world = at.getWorld();
        double[] path = {at.getX(), at.getY(), at.getZ(), 0};
        int[] span = new int[7];
        double[] box = new double[6];
        BloodRules.magnitude_hulls(1, width, world.getMinHeight(), world.getMaxHeight(), pierces, path, span, box);
        return blocked(at, incoming, 0, span, box);
    }

    private boolean blocked(Location at, boolean incoming, int index, int[] span, double[] bounds) {
        var world = at.getWorld();
        int c = index * 7, p = index * 6;
        int response = span[c + 6];
        if (response < 0) return true;
        BoundingBox box = new BoundingBox(bounds[p], bounds[p+1], bounds[p+2], bounds[p+3], bounds[p+4], bounds[p+5]);
        int probes = rules[incoming ? 9 + response : 11];
        Block cell = null, obstacle = null;
        for (; probes != 0; probes >>>= 4) {
            switch (probes & 15) {
                case 1 -> {
                    var gate416 = BloodGate.SphereShot_blocked_gate1.observe(world.getWorldBorder().isInside(box.getMin().toLocation(world)));
                    if (gate416.probe == 2) gate416 = gate416.observe(world.getWorldBorder().isInside(box.getMax().toLocation(world)));
                    if (gate416.accept()) return true;
                }
                case 2 -> cell = at.getBlock();
                case 3 -> { if (BlockSource.liquidStopsFire(cell)) obstacle = cell; }
                case 4 -> {
                    if (obstacle != null) continue;
                    scan:
                    for (int x = span[c]; x <= span[c+1]; x++) {
                        for (int z = span[c+2]; z <= span[c+3]; z++) {
                            if (!world.isChunkLoaded(x >> 4, z >> 4)) return true;
                            for (int y = span[c+4]; y <= span[c+5]; y++) {
                                Block block = world.getBlockAt(x, y, z);
                                var gate417 = BloodGate.SphereShot_blocked_gate2.observe(block.isPassable());
                                if (gate417.probe == 2) gate417 = gate417.observe(block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z)));
                                if (gate417.accept()) {
                                    obstacle = block;
                                    break scan;
                                }
                            }
                        }
                    }
                }
                case 5 -> { if (obstacle != null) impact(obstacle); }
                default -> throw new IllegalStateException("Unknown sphere probe");
            }
        }
        return obstacle != null;
    }

    private void trail() {
        switch (rules[7]) {
            case 1 -> point.getWorld().spawnParticle(Particle.CLOUD, point, 5, .125, .125, .125, .01);
            case 2 -> {
                point.getWorld().spawnParticle(blue ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, point, 5, .13, .13, .13, .015);
                point.getWorld().spawnParticle(Particle.LARGE_SMOKE, point, 1, .1, .1, .1, .005);
            }
            case 3 -> point.getWorld().spawnParticle(point.getBlock().isLiquid() ? Particle.BUBBLE : Particle.SPLASH,
                    point, 4, .1, .1, .1, .01);
            default -> { }
        }
    }

    private boolean directHit(Location from, Block cell) {
        boolean exposed = rules[12] != 0 && water.stream().anyMatch(lease -> lease.getBlock().equals(cell) && lease.isExposed());
        int route = rules[exposed ? 14 : 13];
        var contacts = (route & 1) != 0 ? ProjectileContact.inBlock(owner, cell, setup[6])
                : ProjectileContact.between(owner, from, point, width);
        for (var entry : contacts) {
            if (!(entry instanceof LivingEntity target) || !strike(target, from)) continue;
            if ((route & 2) != 0) return true;
        }
        return false;
    }

    private boolean strike(LivingEntity target, Location contact) {
        var gate418 = BloodGate.SphereShot_strike_gate1.observe(live());
        if (gate418.probe == 2) gate418 = gate418.observe(hit.contains(target.getUniqueId()));
        if (gate418.probe == 3) gate418 = gate418.observe(AvatarContact.enemy(owner, contact, target));
        if (gate418.accept()) return false;
        hit.add(target.getUniqueId());
        if (!DamageHandler.damageEntityConfirmed(target, damage, owner)) return false;
        var gate419 = BloodGate.SphereShot_strike_gate2.observe(live());
        if (gate419.probe == 2) gate419 = gate419.observe(AvatarContact.enemy(owner, contact, target));
        if (gate419.probe == 3) gate419 = gate419.observe(rules[3] != 0);
        if (gate419.accept()) {
            int kind = rules[3];
            double strength = kind > 0 ? Wilds.number(owner, mode.key + "-push", kind) : 0;
            int ticks = kind < 0 ? Wilds.ticks(owner, "fire-burn", BloodTuning.Wilds_SphereShot_FireBurn) : 0;
            double[] aim = { direction.getX(), direction.getY(), direction.getZ() };
            int burn = BloodRules.elements_hit(kind, strength, ticks, aim);
            if (burn < 0) AvatarContact.push(owner, contact, target, new Vector(aim[0], aim[1], aim[2]));
            else if (burn > 0) FireDamageTimer.ignite(owner, target, burn);
        }
        return true;
    }

    private void impact(Block obstacle) {
        Location surface = obstacle.getLocation().add(.5, .5, .5);
        var gate420 = BloodGate.SphereShot_impact_gate1.observe(live());
        if (gate420.probe == 2) gate420 = gate420.observe(CastChecks.permitted(owner, surface));
        if (gate420.probe == 3) gate420 = gate420.observe(CastChecks.permitted(owner, point));
        if (gate420.accept()) return;
        boolean stream = rules[6] == 2;
        int[] effects = new int[2];
        int radius = BloodRules.elements_explode(rules[6],
                Math.round(owner.power(mode.key + "-crater-radius", rules[5])), effects);
        point.getWorld().spawnParticle(Particle.EXPLOSION, point, effects[0], .1, .1, .1, 0);
        point.getWorld().playSound(point, Sound.ENTITY_GENERIC_EXPLODE, .55f, stream ? .75f : 1.2f);
        // Cover is evaluated before any terrain is removed.
        if (effects[1] != 0) {
            for (var entity : point.getWorld().getNearbyEntities(point, radius, radius, radius, GeneralMethods.getLivingEntityFilter())) {
                if (entity instanceof LivingEntity target && ProjectileContact.overlapsSphere(point, radius, target.getBoundingBox()))
                    strike(target, point);
            }
        }
        if (!live()) return;
        var debris = new ExplosionDebris(owner, point, owner.reserve(STRANDS[rules[8]]).getMaterial());
        terrain.crater(point, surface, radius, stream, debris);
        var effectGate63 = BloodGate.SphereShot_impact_effect1.observe(live());
        if (effectGate63.probe == 2) effectGate63 = effectGate63.observe(CastChecks.permitted(owner, surface));
        if (effectGate63.probe == 3) effectGate63 = effectGate63.observe(CastChecks.permitted(owner, point));
        if (effectGate63.accept()) debris.emit();
    }

    /** Four helical strands converge into the damaging head. The wake is purely visual. */
    private void drawStream() {
        int samples = BloodRules.cosmic_braid_angles(age, distance, strands);
        for (int i = 0; i < samples * 3; i += 3) {
            double angle = strands[i + 1];
            strands[i + 1] = Math.cos(angle);
            strands[i + 2] = Math.sin(angle);
        }
        if (!BloodRules.cosmic_braid(direction.getX(), direction.getY(), direction.getZ(), distance,
                launchRoot.getX() - point.getX(), launchRoot.getY() - point.getY(), launchRoot.getZ() - point.getZ(),
                strands)) return;
        int rays = BloodRules.magnitude_rays(samples, strands);
        if (rays == 0) return;
        for (int strand = 0; strand < STRANDS.length; strand++) {
            var data = owner.reserve(STRANDS[strand]);
            Location start = point;
            for (int segment = 0; segment < TRAIL; segment++) {
                int index = strand * TRAIL + segment;
                int p = index * 3;
                Vector offset = new Vector(strands[p], strands[p + 1], strands[p + 2]);
                Location end = point.clone().add(offset);
                int ray = rays + index * 4;
                var gate421 = BloodGate.SphereShot_drawStream_gate1.observe(CastChecks.permitted(owner, end));
                if (gate421.probe == 2) gate421 = gate421.observe(strands[ray] < 0);
                if (gate421.probe == 3) gate421 = gate421.observe(BlockSource.clearAim(point, new Vector(strands[ray + 1], strands[ray + 2], strands[ray + 3]), strands[ray], null));
                if (gate421.accept()) {
                    for (int i = segment; i < TRAIL; i++) visuals.hide(strand * TRAIL + i);
                    break;
                }
                var effectGate64 = BloodGate.SphereShot_drawStream_effect1.observe(visuals.line(index, start, end, data, .14f));
                if (effectGate64.probe == 2) effectGate64 = effectGate64.observe(live());
                if (effectGate64.accept())
                    point.getWorld().spawnParticle(Particle.BLOCK, end, 2, .04, .04, .04, 0, data);
                start = end;
            }
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        visuals.close();
        for (TempBlock lease : water) WaterSourceVolume.releaseLayer(lease);
        water.clear();
    }
}
