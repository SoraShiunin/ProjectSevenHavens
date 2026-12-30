package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.SandAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Full-sized loose sand erupts from an intact line. One punch redirects the surviving bodies. */
public final class SandSurge extends SandAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final double STEP = BloodTuning.Constant_SandSurge_STEP, HALF = BloodTuning.Constant_SandSurge_HALF, SELECT_RANGE = BloodTuning.Constant_SandSurge_SELECT_RANGE;
    private static final ElementalPart SHOT =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.LAUNCHED);
    // A collision may ask for the same family once per live grain.
    private String familyName;
    private int familyCode;

    private int family(String name) {
        if (!name.equals(familyName)) {
            familyCode = BloodRules.canopy_family(name.chars().toArray());
            familyName = name;
        }
        return familyCode;
    }

    private static final double DISPERSION_RADIUS = BloodTuning.Constant_SandSurge_DISPERSION_RADIUS;

    private static final class Grain {
        final BlockDisplay display;
        final DisplayMotion travel = new DisplayMotion();
        Location point;
        Vector velocity;
        double traveled;

        Grain(BlockDisplay display, Location point, Vector velocity) {
            this.display = display;
            this.point = point;
            this.velocity = velocity;
        }
    }

    private final List<Grain> pieces = new ArrayList<>();
    private final Set<UUID> touched = new HashSet<>();
    private final Set<UUID> confirmed = new HashSet<>();
    private int width, height, blindness, duration, slot;
    private final int[] sizes = new int[11];
    private double riseSpeed, collisionRadius;
    private double sight, clearance, broadPhase = DISPERSION_RADIUS;
    private int searchLimit;
    @Attribute(Attribute.SPEED) private double throwSpeed;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private Block source;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private long launched = -1;

    public SandSurge(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!BloodTuning.Quota_SandSurgeCasts.admit(getAbilities(SandSurge.class).size())) return;
            slot = bPlayer.getCurrentSlot() + 1;
            double[] values = new double[8];
            sizes[0] = Wilds.ticks(this, "width", BloodTuning.Wilds_SandSurge_Width);
            sizes[1] = Wilds.ticks(this, "height", BloodTuning.Wilds_SandSurge_Height);
            values[0] = Wilds.number(this, "rise-speed", BloodTuning.Wilds_SandSurge_RiseSpeed);
            values[1] = Wilds.number(this, "throw-speed", BloodTuning.Wilds_SandSurge_ThrowSpeed);
            values[2] = Wilds.number(this, "range", BloodTuning.Wilds_SandSurge_Range);
            values[3] = Wilds.number(this, "damage", BloodTuning.Wilds_SandSurge_Damage);
            sizes[2] = Wilds.ticks(this, "blindness", BloodTuning.Wilds_SandSurge_Blindness);
            values[4] = Wilds.number(this, "collision-radius", BloodTuning.Wilds_SandSurge_CollisionRadius);
            sizes[3] = Wilds.ticks(this, "barrier-duration", BloodTuning.Wilds_SandSurge_BarrierDuration);
            searchLimit = BloodRules.finalstratum_surge(SELECT_RANGE, DISPERSION_RADIUS, values, sizes);
            if (searchLimit == 0) return;
            sight = values[5];
            clearance = values[6];
            broadPhase = values[7];
            width = sizes[0];
            height = sizes[1];
            blindness = sizes[2];
            duration = sizes[3];
            riseSpeed = values[0];
            throwSpeed = values[1];
            range = values[2];
            damage = values[3];
            collisionRadius = values[4];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SandSurge_Cooldown);
            source = EarthAim.resolve(this, SELECT_RANGE, searchLimit, this::usable);
            var gate873 = BloodGate.SandSurge_SandSurge_gate1.observe(source == null);
            if (gate873.probe == 2) gate873 = gate873.observe(usable(source));
            if (gate873.accept()) return;
            var line = plan();
            if (!line.containsKey(source)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            var gate874 = BloodGate.SandSurge_SandSurge_gate2.observe(erupt(line));
            if (gate874.probe == 2) gate874 = gate874.observe(CastChecks.pay(this));
            if (gate874.accept()) { remove(); return; }
            DynamicSources.remember(this, source, line.get(source).data().getMaterial());
            bPlayer.addCooldown(this);
            if (!isRemoved()) sound();
        });
    }

    private void sound() {
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 1, 1);
    }

    private boolean usable(Block block) {
        var gate875 = BloodGate.SandSurge_usable_gate1.observe(BlockSource.loaded(block.getLocation()));
        if (gate875.probe == 2) gate875 = gate875.observe(block.getWorld() != player.getWorld());
        if (gate875.probe == 3) gate875 = gate875.observe(block.getType() != Material.SAND);
        if (gate875.probe == 4) gate875 = gate875.observe(block.getType() != Material.RED_SAND);
        if (gate875.probe == 5) gate875 = gate875.observe(EarthColumnGuard.canCaptureDrySource(this, block));
        if (gate875.probe == 6) gate875 = gate875.observe(DynamicSources.visibleEarth(player.getEyeLocation(), block, sight));
        if (gate875.accept()) return false;
        Location start = SourceExit.outside(block, BlockFace.UP, HALF);
        var decision517 = BloodGate.SandSurge_usable_decision1.observe(CastChecks.permitted(this, start));
        if (decision517.probe == 2) decision517 = decision517.observe(EarthColumnGuard.canReadRisingCell(this, start.getBlock()));
        if (decision517.probe == 3) decision517 = decision517.observe(start.getBlock().isPassable());
        if (decision517.probe == 4) decision517 = decision517.observe(AirMovementRoute.clear(this, start, new Vector(0, clearance, 0), HALF));
        return decision517.accept();
    }

    private Map<Block, EarthLayers.Source> plan() {
        Vector look = CastChecks.horizontal(player);
        double[] coords = new double[16];
        int count = BloodRules.canopy_line(look.getX(), look.getZ(), width, coords);
        Map<Block, EarthLayers.Source> line = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Location column = source.getLocation().add(.5, .5, .5).add(coords[2 * i], 0, coords[2 * i + 1]);
            for (int j = 4; j < sizes.length; j++) {
                int dy = sizes[j];
                Location at = column.clone().add(0, dy, 0);
                var gate876 = BloodGate.SandSurge_usable_gate2.observe(BlockSource.loaded(at));
                if (gate876.probe == 2) gate876 = gate876.observe(usable(at.getBlock()));
                if (gate876.accept()) continue;
                Block cell = at.getBlock();
                line.putIfAbsent(cell, new EarthLayers.Source(cell));
                break;
            }
        }
        return line;
    }

    private boolean erupt(Map<Block, EarthLayers.Source> line) {
        var random = new SplittableRandom(player.getUniqueId().getLeastSignificantBits() ^ getStartTick());
        for (var entry : line.entrySet()) {
            Block cell = entry.getKey();
            var gate877 = BloodGate.SandSurge_erupt_gate1.observe(usable(cell));
            if (gate877.probe == 2) gate877 = gate877.observe(entry.getValue().matches(cell));
            if (gate877.accept()) return false;
            for (int level = height - 1; level >= 0; level--) {
                double x = random.nextDouble(-1, 1), z = random.nextDouble(-1, 1);
                Location at = SourceExit.outside(cell, BlockFace.UP, HALF);
                var display = ShellInputs.display(this, at, entry.getValue().data(), 1);
                if (display == null) return false;
                BloodRules.flyrock_redirect(false, x, level, z, riseSpeed, motionStep);
                pieces.add(new Grain(display, at, new Vector(motionStep[0], motionStep[1], motionStep[2])));
            }
        }
        // Spawn callbacks can remove a piece, change a donor or cancel the whole cast.
        return source.equals(EarthAim.resolve(this, SELECT_RANGE, searchLimit, this::usable))
                && line.entrySet().stream().allMatch(e -> usable(e.getKey()) && e.getValue().matches(e.getKey()))
                && !pieces.isEmpty() && pieces.stream().allMatch(g -> g.display.isValid());
    }

    boolean launch() {
        long plan = BloodRules.canopy_launch(launched, pieces.isEmpty());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.CANOPY_OP_MAINTAIN -> { if (!CastChecks.maintain(this, true)) return false; }
                case BloodRules.CANOPY_OP_AIM -> {
                    Vector eye = GeneralMethods.getBendingEye(player).getDirection();
                    if (!BloodRules.flyrock_redirect(true, eye.getX(), eye.getY(), eye.getZ(), throwSpeed, motionStep)) return false;
                }
                case BloodRules.CANOPY_OP_REDIRECT -> {
                    for (Grain piece : pieces) piece.velocity = new Vector(motionStep[0], motionStep[1], motionStep[2]);
                }
                case BloodRules.CANOPY_OP_LAUNCH -> {
                    launched = getRunningTicks();
                    sound();
                    return true;
                }
                default -> throw new IllegalStateException("Unknown Blood sand launch action");
            }
        }
        return false;
    }

    private void hit(Location from, Location to) {
        double extent = ProjectileContact.radius(collisionRadius, HALF);
        long steps = 0;
        targets: for (var body : ProjectileContact.between(this, from, to, extent)) {
            if (isRemoved()) return;
            if (!(body instanceof LivingEntity living)) continue;
            UUID id = living.getUniqueId();
            if (steps == 0) steps = BloodRules.canopy_hit(blindness);
            for (long plan = steps; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.CANOPY_OP_ATTEMPT -> {
                        var gate878 = BloodGate.SandSurge_hit_gate1.observe(confirmed.contains(id));
                        if (gate878.probe == 2) gate878 = gate878.observe(touched.add(id));
                        if (gate878.accept()) continue targets;
                    }
                    case BloodRules.CANOPY_OP_DAMAGE -> {
                        var gate879 = BloodGate.SandSurge_hit_gate2.observe(Wilds.hostile(this, living));
                        if (gate879.probe == 2) gate879 = gate879.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
                        if (gate879.accept()) continue targets;
                    }
                    case BloodRules.CANOPY_OP_CONFIRM -> confirmed.add(id);
                    case BloodRules.CANOPY_OP_EYES -> {
                        var gate880 = BloodGate.SandSurge_hit_gate3.observe(isRemoved());
                        if (gate880.probe == 2) gate880 = gate880.observe(Wilds.hostile(this, living));
                        if (gate880.probe == 3) gate880 = gate880.observe(ProjectileContact.touches(from, to, extent, living.getBoundingBox()));
                        if (gate880.probe == 4) gate880 = gate880.observe(living.hasPotionEffect(PotionEffectType.BLINDNESS));
                        if (gate880.accept()) continue targets;
                    }
                    case BloodRules.CANOPY_OP_BLIND -> living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindness, 1));
                    default -> throw new IllegalStateException("Unknown Blood sand impact action");
                }
            }
        }
    }

    private static final double DRAG = Math.pow(.98, STEP);
    private final double[] motionStep = new double[4];

    private boolean advance(Grain piece) {
        var gate881 = BloodGate.SandSurge_advance_gate1.observe(piece.display.isValid());
        if (gate881.probe == 2) gate881 = gate881.observe(CastChecks.permitted(this, piece.point));
        if (gate881.probe == 3) gate881 = gate881.observe(GeneralMethods.projectileClear(piece.point.getWorld(), piece.point.toVector(), HALF));
        if (gate881.accept()) return false;
        // Apply the shared earth attack pace to both displacement and gravity.
        Vector v = piece.velocity;
        int samples = BloodRules.finalstratum_stride(v.getX(), v.getY(), v.getZ(), launched,
                range, piece.traveled, STEP, motionStep);
        Vector step = new Vector(motionStep[0], motionStep[1], motionStep[2]);
        Location from = piece.point, end = from;
        boolean clear = true;
        for (int n = 0; n < samples; n++) {
            if (!AirMovementRoute.clear(this, end, step, HALF)) { clear = false; break; }
            Location next = end.clone().add(step);
            var gate882 = BloodGate.SandSurge_advance_gate2.observe(AirShield.blocksAttack(this, end, next));
            if (gate882.probe == 2) gate882 = gate882.observe(reactAt(next, SHOT, step));
            if (gate882.probe == 3) gate882 = gate882.observe(isRemoved());
            if (gate882.probe == 4) gate882 = gate882.observe(pieces.contains(piece));
            if (gate882.accept()) return false;
            end = next;
        }
        var decision518 = BloodGate.SandSurge_advance_decision1.observe(displayMotion.due());
        if (decision518.probe == 2) decision518 = decision518.observe(piece.travel.position(0, piece.display, end));
        boolean draw = decision518.accept();
        var gate883 = BloodGate.SandSurge_advance_gate3.observe(end == from);
        if (gate883.probe == 2) gate883 = gate883.observe(MovingBlock.move(this, piece.display, end, draw));
        if (gate883.probe == 3) gate883 = gate883.observe(pieces.contains(piece));
        if (gate883.probe == 4) gate883 = gate883.observe(GeneralMethods.projectileClear(end.getWorld(), end.toVector(), HALF));
        if (gate883.accept()) return false;
        piece.point = end;
        v = piece.velocity;
        double travelled = BloodRules.finalstratum_drag(v.getX(), v.getY(), v.getZ(), piece.traveled, launched,
                from.getX(), from.getY(), from.getZ(), end.getX(), end.getY(), end.getZ(), STEP, DRAG, motionStep);
        // Preserve Bukkit's world validation only while range is being charged.
        var liveBranch369 = BloodGate.SandSurge_advance_branch1.observe(motionStep[3] != 0);
        if (liveBranch369.probe == 2) liveBranch369 = liveBranch369.observe(from.getWorld() == null);
        if (liveBranch369.probe == 3) liveBranch369 = liveBranch369.observe(from.getWorld() != end.getWorld());
        if (liveBranch369.accept()) from.distance(end);
        piece.traveled = travelled;
        v.setX(motionStep[0]).setY(motionStep[1]).setZ(motionStep[2]);
        hit(from, end);
        boolean removed = isRemoved();
        int action = BloodRules.flyrock_grain(removed, removed ? 0 : piece.display.getEntityId(),
                removed ? 0 : getRunningTicks(), clear, piece.traveled, range);
        if ((action & 2) != 0)
            end.getWorld().spawnParticle(Particle.BLOCK, end, 1, .25, .25, .25, 0, piece.display.getBlock());
        return (action & 1) != 0;
    }

    @Override public void progress() {
        boolean active = CastChecks.maintain(this, false);
        int phase = BloodRules.flyrock_barrier(active, pieces.isEmpty(), getRunningTicks(), launched, duration);
        var gate884 = BloodGate.SandSurge_progress_gate1.observe(phase < 0);
        if (gate884.probe == 2) gate884 = gate884.observe(phase == 0);
        if (gate884.probe == 3) gate884 = gate884.observe(CastChecks.bound(this, slot));
        if (gate884.accept()) { remove(); return; }
        touched.clear();
        for (var grain : List.copyOf(pieces)) {
            if (isRemoved()) return;
            var effectGate151 = BloodGate.SandSurge_progress_effect1.observe(pieces.contains(grain));
            if (effectGate151.probe == 2) effectGate151 = effectGate151.observe(advance(grain));
            if (effectGate151.accept()) retire(grain);
        }
        if (pieces.isEmpty()) remove();
    }

    private void retire(Grain piece) {
        if (pieces.remove(piece)) piece.display.remove();
    }

    boolean contacts(CoreAbility other, Location at, Location incoming) {
        // Shatter and other contact fields validate their own directional range.
        if (other == null) return true;
        boolean heavy = family(other.getName()) == BloodRules.CANOPY_OP_LARGE;
        // A FireBurst child is a moving FireBlast even though it reports the parent name.
        var liveBranch370 = BloodGate.SandSurge_contacts_branch1.observe(heavy);
        if (liveBranch370.probe == 2) liveBranch370 = liveBranch370.observe(other instanceof FireBlast);
        if (liveBranch370.probe == 3) liveBranch370 = liveBranch370.observe(family(other.getName()) != BloodRules.CANOPY_OP_SMALL);
        if (liveBranch370.accept()) return true;
        var gate885 = BloodGate.SandSurge_contacts_gate1.observe(at == null);
        if (gate885.probe == 2) gate885 = gate885.observe(incoming == null);
        if (gate885.probe == 3) gate885 = gate885.observe(at.getWorld() != incoming.getWorld());
        if (gate885.probe == 4) gate885 = gate885.observe(Wilds.hostile(this, other.getPlayer()));
        if (gate885.probe == 5) gate885 = gate885.observe(CastChecks.permitted(this, at));
        if (gate885.probe == 6) gate885 = gate885.observe(CastChecks.permitted(this, incoming));
        if (gate885.accept()) return false;
        Vector line = incoming.toVector().subtract(at.toVector());
        double[] ray = new double[4];
        int action = BloodRules.flyrock_contact_ray(heavy, collisionRadius, DISPERSION_RADIUS,
                line.getX(), line.getY(), line.getZ(), ray);
        return action == 1 || action == 2 && BlockSource.clearAim(at, new Vector(ray[0], ray[1], ray[2]), ray[3],
                layer -> layer.getAbility().orElse(null) == other && layer.isExposed());
    }

    @Override public void handleCollision(Collision collision) {
        Location point = collision.getLocationSecond();
        var decision519 = BloodGate.SandSurge_handleCollision_decision1.observe(point != null);
        if (decision519.probe == 2) decision519 = decision519.observe(family(collision.getAbilitySecond().getName()) == BloodRules.CANOPY_OP_LARGE);
        boolean heavy = decision519.accept();
        double[] bounds = new double[1];
        int action = BloodRules.canopy_collision(heavy, !heavy && collision.isRemovingFirst(), DISPERSION_RADIUS, bounds);
        if (action == BloodRules.CANOPY_OP_LARGE) {
            for (Grain piece : List.copyOf(pieces)) {
                var liveBranch371 = BloodGate.SandSurge_handleCollision_branch1.observe(piece.point.getWorld() == point.getWorld());
                if (liveBranch371.probe == 2) liveBranch371 = liveBranch371.observe(piece.point.distanceSquared(point) <= bounds[0]);
                if (liveBranch371.probe == 3) liveBranch371 = liveBranch371.observe(contacts(collision.getAbilitySecond(), piece.point, point));
                if (liveBranch371.accept()) retire(piece);
            }
        } else if (action == BloodRules.CANOPY_OP_SMALL) {
            for (Grain piece : List.copyOf(pieces))
                if (piece.point.equals(collision.getLocationFirst())) retire(piece);
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (Grain piece : pieces) piece.display.remove();
            pieces.clear();
        }
    }

    @Override public Block getSourceBlock() { return source; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.SandSurge_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> pieces.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    // Broad phase includes heavy attacks. The collision event applies the exact per-family radius.
    @Override public double getCollisionRadius() { return broadPhase; }
    @Override public List<Location> getLocations() {
        return pieces == null ? List.of() : pieces.stream().filter(piece -> piece.display.isValid())
                .map(piece -> piece.point.clone()).toList();
    }
    @Override public Location getLocation() {
        return pieces == null || pieces.isEmpty() ? null : pieces.getFirst().point.clone();
    }
    @Override public ElementalPart elementAt(Location point) { return SHOT; }
    @Override public String getName() { return "SandSurge"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SandSurge.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SandSurge.isHarmlessAbility; }
}
