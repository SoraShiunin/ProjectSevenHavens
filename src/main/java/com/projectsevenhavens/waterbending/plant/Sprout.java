package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A steering shoot. Only its leading bud strikes, while the stems behind it slowly wilt. */
public final class Sprout extends PlantAbility implements ContactFields.Receiver {
    private static final EnumMap<Material, Boolean> SOIL = new EnumMap<>(Material.class);
    private static final ElementalPart SHOOT = ElementalPart.of(ElementalPart.Matter.PLANT, ElementalPart.State.LAUNCHED);
    private static final double HALF = BloodTuning.Constant_Sprout_HALF;
    private static final int TRAIL = BloodTuning.Constant_Sprout_TRAIL;
    private record Node(Location base, Vector outward, long born) {}
    private final ArrayDeque<Node> shoots = new ArrayDeque<>();
    private final PlantVisuals visuals = new PlantVisuals(this, 1 + TRAIL * 2);
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private Location head;
    private int duration, strength, slot, node;
    private double distance, sinceLeaf;
    private boolean flying;
    private final int[] probe = new int[3];
    private final double[] geometry = new double[3];

    public Sprout(Player player) {
        super(player);
        PlantInputs.open(this, () -> {
            if (BloodGate.Sprout_sneakEdge.observe(player.isSneaking()).accept()) return;
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_Sprout_Speed);
            range = Wilds.number(this, "range", BloodTuning.Wilds_Sprout_Range);
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_Sprout_Damage);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Sprout_Cooldown);
            duration = Wilds.ticks(this, "slow-duration", BloodTuning.Wilds_Sprout_SlowDuration);
            strength = (int) Wilds.number(this, "slow-amplifier", BloodTuning.Wilds_Sprout_SlowAmplifier);
            slot = bPlayer.getCurrentSlot() + 1;
            if (!BloodRules.finalpetals_sprout(HALF, probe, geometry))
                throw new IllegalStateException("Incomplete sprout launch");
            Block origin = support(player.getLocation(), probe[0]);
            if (origin == null) return;
            head = player.getLocation();
            head.setY(origin.getY() + geometry[0] + HALF);
            if (!CastChecks.permitted(this, head)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            var gate3049 = BloodGate.Sprout_Sprout_gate1.observe(player.isSneaking());
            if (gate3049.probe == 2) gate3049 = gate3049.observe(bPlayer.canPlantbend());
            if (gate3049.probe == 3) gate3049 = gate3049.observe(CastChecks.bound(this, slot));
            if (gate3049.probe == 4) gate3049 = gate3049.observe(origin.equals(support(player.getLocation(), probe[0])));
            if (gate3049.probe == 5) gate3049 = gate3049.observe(CastChecks.pay(this));
            if (gate3049.accept()) {
                remove();
                return;
            }
            flying = true;
            bPlayer.addCooldown(this);
        });
    }

    private Block support(Location column, int depth) {
        if (!BlockSource.loaded(column)) return null;
        int top = column.getBlockY();
        long search = BloodRules.growvine_support(top, depth);
        int bottom = (int) (search >> 32);
        columnScan:
        for (int y = top; y >= bottom && y >= column.getWorld().getMinHeight(); y--) {
            Block block = column.getWorld().getBlockAt(column.getBlockX(), y, column.getBlockZ());
            for (int probes = (int) search; probes != 0; probes >>>= 4) {
                switch (probes & 15) {
                    case 1 -> { if (block.isLiquid()) return null; }
                    case 2 -> { if (block.isPassable()) continue columnScan; }
                    case 3 -> {
                        if (!SOIL.computeIfAbsent(block.getType(),
                                type -> BloodRules.growvine_soil(type.name().chars().toArray()))) return null;
                    }
                    case 4 -> { return PlantInputs.natural(this, block) ? block : null; }
                    default -> throw new IllegalStateException("Unknown sprout ground probe");
                }
            }
        }
        return null;
    }

    @Override public void progress() {
        var gate3050 = BloodGate.Sprout_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate3050.probe == 2) gate3050 = gate3050.observe(CastChecks.bound(this, slot));
        if (gate3050.probe == 3) gate3050 = gate3050.observe(bPlayer.canPlantbend());
        if (gate3050.probe == 4) gate3050 = gate3050.observe(CastChecks.permitted(this, head));
        if (gate3050.accept()) { remove(); return; }
        if (flying) {
            Vector forward = CastChecks.horizontal(player);
            double[] plan = new double[13];
            int samples = BloodRules.grove_stride(forward.getX(), forward.getY(), forward.getZ(), HALF, range, speed, distance, plan);
            for (int i = 0; i < samples && flying && !isRemoved(); i++) {
                if (!advance(forward, plan)) flying = false;
            }
            var effectGate575 = BloodGate.Sprout_progress_effect1.observe(flying);
            if (effectGate575.probe == 2) effectGate575 = effectGate575.observe(getRunningTicks() % probe[2] == 0);
            if (effectGate575.accept())
                head.getWorld().playSound(head, Sound.BLOCK_GRASS_BREAK, .35f, 1.25f);
        }
        if (!isRemoved()) animate();
    }

    // Sample the footprint before a step. Rise before crossing a lip and drop only after
    // clearing its rear edge. The sweep never cuts a diagonal through the step itself.
    private boolean advance(Vector forward, double[] plan) {
        Location next = head.clone().add(plan[2], plan[3], plan[4]);
        Block ground = support(next, probe[1]);
        if (ground == null) return false;
        int[] heights = new int[5];
        heights[0] = ground.getY();
        int column = 1;
        for (int i = 5; i < plan.length; i += 2) {
            Location corner = next.clone().add(plan[i], 0, plan[i+1]);
            var gate3051 = BloodGate.Sprout_advance_gate1.observe(corner.getBlockX() == ground.getX());
            if (gate3051.probe == 2) gate3051 = gate3051.observe(corner.getBlockZ() == ground.getZ());
            if (gate3051.accept()) continue;
            Block side = support(corner, probe[1]);
            if (side != null) heights[column++] = side.getY();
        }
        while (column < heights.length) heights[column++] = heights[0];
        double[] path = new double[8];
        int action = BloodRules.grove_shoot(heights, head.getY(), HALF, plan[1], sinceLeaf, node, distance,
                plan[0], forward.getX(), forward.getZ(), path);
        if (action == 0) return false;
        next.setY(path[0]);
        Location corner = action % 2 == 0 ? head.clone().add(0, path[1], 0) : next.clone().subtract(0, path[1], 0);
        var gate3052 = BloodGate.Sprout_advance_gate2.observe(clear(head, corner));
        if (gate3052.probe == 2) gate3052 = gate3052.observe(clear(corner, next));
        if (gate3052.accept()) return false;
        var gate3053 = BloodGate.Sprout_advance_gate3.observe(sweep(corner));
        if (gate3053.probe == 2) gate3053 = gate3053.observe(sweep(next));
        if (gate3053.accept()) return false;
        distance = path[4];
        sinceLeaf = path[2];
        if (action > 2) {
            if (shoots.size() >= TRAIL) shoots.removeFirst();
            Vector side = new Vector(path[6], 0, path[7]);
            node++;
            shoots.add(new Node(head.clone().subtract(0, HALF, 0), side, getRunningTicks()));
        }
        return path[5] != 0;
    }

    private boolean clear(Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        var decision1441 = BloodGate.Sprout_clear_decision1.observe(CastChecks.permitted(this, to));
        if (decision1441.probe == 2) decision1441 = decision1441.observe(AirMovementRoute.clear(this, from, step, HALF));
        if (decision1441.probe == 3) decision1441 = decision1441.observe(AirShield.blocksAttack(this, from, to));
        if (decision1441.probe == 4) decision1441 = decision1441.observe(isRemoved());
        return decision1441.accept();
    }

    private boolean sweep(Location next) {
        Vector travel = next.toVector().subtract(head.toVector());
        if (travel.lengthSquared() < geometry[1]) return true;
        Location prior = head;
        head = next;
        if (reactAlong(prior, travel)) return false;
        for (var entity : ProjectileContact.between(this, prior, next, HALF)) {
            if (!(entity instanceof LivingEntity victim) || !Wilds.hostile(this, victim)) continue;
            boolean confirmed = DamageHandler.damageEntityConfirmed(victim, Math.max(0, damage), this);
            var decision1442 = BloodGate.Sprout_sweep_decision1.observe(confirmed);
            if (decision1442.probe == 2) decision1442 = decision1442.observe(CastChecks.active(this));
            boolean live = decision1442.accept();
            var decision1443 = BloodGate.Sprout_sweep_decision2.observe(live);
            if (decision1443.probe == 2) decision1443 = decision1443.observe(Wilds.hostile(this, victim));
            boolean hostile = decision1443.accept();
            int[] status = new int[2];
            int action = BloodRules.grove_bud(confirmed, live, hostile,
                    hostile && victim.hasMetadata("BendingMovementImmunity"), duration, strength, status);
            if (action > 0) {
                if (action == 2)
                    victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, status[0], status[1]));
                next.getWorld().spawnParticle(Particle.BLOCK, next, 8, .2, .22, .2, .02,
                        Material.FLOWERING_AZALEA_LEAVES.createBlockData());
            }
            return false;
        }
        return true;
    }

    private void animate() {
        long now = getRunningTicks();
        long[] wilt = new long[Math.max(1, shoots.size())];
        int n = 0;
        for (Node shoot : shoots) wilt[n++] = shoot.born;
        int frame = BloodRules.finalpetals_wilt(now, flying, n, wilt);
        if (frame < 0) throw new IllegalStateException("Incomplete sprout frame");
        var cursor = shoots.iterator();
        for (int i = 0; i < n; i++) {
            cursor.next();
            if (wilt[i] != 0) cursor.remove();
        }
        if (frame == 0) { remove(); return; }
        var points = new ArrayList<Location>();
        if (frame == 2) {
            points.add(head);
            var liveBranch787 = BloodGate.Sprout_animate_branch1.observe(visuals.bud(head, Material.AZALEA_LEAVES, (float) geometry[2]));
            if (liveBranch787.probe == 2) liveBranch787 = liveBranch787.observe(isRemoved());
            if (liveBranch787.accept())
                head.getWorld().spawnParticle(Particle.BLOCK, head, 5, .2, .25, .2, .01, Material.AZALEA_LEAVES.createBlockData());
        }
        var visible = List.copyOf(shoots);
        double[] shape = new double[visible.size()*7];
        var effectGate576 = BloodGate.Sprout_animate_effect1.observe(visible.isEmpty());
        if (effectGate576.probe == 2) effectGate576 = effectGate576.observe(BloodRules.finalpetals_growth(now, visible.stream().mapToLong(Node::born).toArray(), shape));
        if (effectGate576.accept())
            throw new IllegalStateException("Incomplete sprout geometry");
        for (int index = 0; index < visible.size(); index++) {
            Node shoot = visible.get(index);
            int i = index * 5;
            int extra = visible.size()*5 + index*2;
            double age = shape[extra];
            var gate3054 = BloodGate.Sprout_animate_gate1.observe(CastChecks.permitted(this, shoot.base));
            if (gate3054.probe == 2) gate3054 = gate3054.observe(shoot.base.getBlock().isPassable());
            if (gate3054.accept()) continue;
            Vector side = shoot.outward.clone().rotateAroundY(Math.sin(age * .45) * .48);
            Location tip = shoot.base.clone().add(0, shape[i], 0)
                    .add(side.clone().multiply(shape[i+1]));
            var gate3055 = BloodGate.Sprout_animate_gate2.observe(CastChecks.permitted(this, tip));
            if (gate3055.probe == 2) gate3055 = gate3055.observe(tip.getBlock().isPassable());
            if (gate3055.accept()) continue;
            visuals.stem(shoot.base, tip, (float) (shape[i+2]));
            visuals.leaf(tip, side.setY(.28), shape[i+3],
                    shape[i+4], Math.cos(age * .32) * .4,
                    shape[extra+1] != 0 ? Material.FLOWERING_AZALEA_LEAVES : Material.AZALEA_LEAVES);
            points.add(tip);
        }
        visuals.endFrame();
        ContactFields.publish(this, points, HALF);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var policy = BloodGate.Sprout_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> reaction == Reaction.HEAT_BURNS_PLANTS;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 6, .18, .18, .18, .025);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        flying = false;
        try { super.remove(); } finally { shoots.clear(); visuals.close(); }
    }

    @Override public ElementalPart elementAt(Location point) { return flying ? SHOOT : ElementalPart.VINE; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.Sprout_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return HALF; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.Sprout_consumesSustainedStamina.observe(flying).accept(); }
    @Override public String getName() { return "Sprout"; }
    @Override public Location getLocation() { return head == null ? null : head.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Sprout.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Sprout.isHarmlessAbility; }
}
