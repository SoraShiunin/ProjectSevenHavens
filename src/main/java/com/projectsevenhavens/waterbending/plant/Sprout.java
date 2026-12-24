package com.projectsevenhavens.waterbending.plant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.wilds.Wilds;

/** A steering shoot. Only its leading bud strikes, while the stems behind it slowly wilt. */
public final class Sprout extends PlantAbility implements ContactFields.Receiver {
    private static final Set<Material> SOIL = EnumSet.of(Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT,
            Material.ROOTED_DIRT, Material.PODZOL, Material.MYCELIUM, Material.MOSS_BLOCK,
            Material.MUD, Material.MUDDY_MANGROVE_ROOTS);
    private static final ElementalPart SHOOT = ElementalPart.of(ElementalPart.Matter.PLANT, ElementalPart.State.LAUNCHED);
    private static final double HALF = .39;
    private static final int TRAIL = 24;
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

    public Sprout(Player player) {
        super(player);
        PlantInputs.open(this, () -> {
            if (!player.isSneaking()) return;
            speed = Wilds.number(this, "speed", 1);
            range = Wilds.number(this, "range", 20);
            damage = Wilds.number(this, "damage", 3);
            cooldown = Wilds.cooldown(this, 200);
            duration = Math.clamp(Wilds.ticks(this, "slow-duration", 80), 1, 1200);
            strength = Math.clamp((int) Wilds.number(this, "slow-amplifier", 3), 0, 4);
            slot = bPlayer.getCurrentSlot() + 1;
            Block origin = support(player.getLocation(), 2);
            if (origin == null) return;
            head = player.getLocation();
            head.setY(origin.getY() + 1.02 + HALF);
            if (!CastChecks.permitted(this, head)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!player.isSneaking() || !bPlayer.canPlantbend() || !CastChecks.bound(this, slot)
                    || !origin.equals(support(player.getLocation(), 2)) || !CastChecks.pay(this)) {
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
        for (int y = top; y >= top - depth && y >= column.getWorld().getMinHeight(); y--) {
            Block block = column.getWorld().getBlockAt(column.getBlockX(), y, column.getBlockZ());
            if (block.isLiquid()) return null;
            if (block.isPassable()) continue;
            return SOIL.contains(block.getType()) && PlantInputs.natural(this, block) ? block : null;
        }
        return null;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !CastChecks.bound(this, slot) || !bPlayer.canPlantbend()
                || !CastChecks.permitted(this, head)) { remove(); return; }
        if (flying) {
            Vector forward = CastChecks.horizontal(player);
            double limit = Math.clamp(range, 1, 64);
            double step = Math.min(limit - distance, WaterPace.ATTACK.scale(Math.clamp(speed, .1, 3)));
            int samples = Math.max(1, (int) Math.ceil(step / .2));
            for (int i = 0; i < samples && flying && !isRemoved(); i++) {
                if (!advance(forward, step / samples) || distance >= limit - .00001) flying = false;
            }
            if (flying && getRunningTicks() % 6 == 0)
                head.getWorld().playSound(head, Sound.BLOCK_GRASS_BREAK, .35f, 1.25f);
        }
        if (!isRemoved()) animate();
    }

    // Sample the footprint before a step. Rise before crossing a lip and drop only after
    // clearing its rear edge. The sweep never cuts a diagonal through the step itself.
    private boolean advance(Vector forward, double step) {
        Location next = head.clone().add(forward.clone().multiply(step));
        Block ground = support(next, 3);
        if (ground == null) return false;
        int top = ground.getY();
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
            Location corner = next.clone().add(x * HALF, 0, z * HALF);
            if (corner.getBlockX() == ground.getX() && corner.getBlockZ() == ground.getZ()) continue;
            Block side = support(corner, 3);
            if (side != null) top = Math.max(top, side.getY());
        }
        next.setY(top + 1.02 + HALF);
        double dy = next.getY() - head.getY();
        if (dy > 1.01 || dy < -2.01) return false;
        Location corner = dy > 0 ? head.clone().add(0, dy, 0) : next.clone().subtract(0, dy, 0);
        if (!clear(head, corner) || !clear(corner, next)) return false;
        if (!sweep(corner) || !sweep(next)) return false;
        distance += step;
        sinceLeaf += step;
        if (node == 0 || sinceLeaf >= .36) {
            sinceLeaf = 0;
            if (shoots.size() >= TRAIL) shoots.removeFirst();
            Vector side = new Vector(-forward.getZ(), 0, forward.getX()).multiply(node++ % 2 == 0 ? 1 : -1);
            shoots.add(new Node(head.clone().subtract(0, HALF, 0), side, getRunningTicks()));
        }
        return true;
    }

    private boolean clear(Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        return CastChecks.permitted(this, to) && AirMovementRoute.clear(this, from, step, HALF)
                && !AirShield.blocksAttack(this, from, to) && !isRemoved();
    }

    private boolean sweep(Location next) {
        Vector travel = next.toVector().subtract(head.toVector());
        if (travel.lengthSquared() < .000001) return true;
        Location prior = head;
        head = next;
        if (reactAlong(prior, travel)) return false;
        for (var entity : ProjectileContact.between(this, prior, next, HALF)) {
            if (!(entity instanceof LivingEntity victim) || !Wilds.hostile(this, victim)) continue;
            if (DamageHandler.damageEntityConfirmed(victim, Math.max(0, damage), this)
                    && CastChecks.active(this) && Wilds.hostile(this, victim)) {
                if (!victim.hasMetadata("BendingMovementImmunity"))
                    victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, duration, strength));
                next.getWorld().spawnParticle(Particle.BLOCK, next, 8, .2, .22, .2, .02,
                        Material.FLOWERING_AZALEA_LEAVES.createBlockData());
            }
            return false;
        }
        return true;
    }

    private void animate() {
        long now = getRunningTicks();
        shoots.removeIf(item -> now - item.born >= 12);
        if (!flying && shoots.isEmpty()) { remove(); return; }
        var points = new ArrayList<Location>();
        if (flying) {
            points.add(head);
            if (!visuals.bud(head, Material.AZALEA_LEAVES, (float) (HALF * 2)) && !isRemoved())
                head.getWorld().spawnParticle(Particle.BLOCK, head, 5, .2, .25, .2, .01, Material.AZALEA_LEAVES.createBlockData());
        }
        for (Node shoot : List.copyOf(shoots)) {
            double age = now - shoot.born;
            if (!CastChecks.permitted(this, shoot.base) || !shoot.base.getBlock().isPassable()) continue;
            double t = Math.min(1, (age + 1) / 4);
            double bloom = t * t * (3 - 2 * t), fade = Math.min(1, (12 - age) / 4);
            Vector side = shoot.outward.clone().rotateAroundY(Math.sin(age * .45) * .48);
            Location tip = shoot.base.clone().add(0, .90 * bloom * fade, 0)
                    .add(side.clone().multiply(.11 * bloom));
            if (!CastChecks.permitted(this, tip) || !tip.getBlock().isPassable()) continue;
            visuals.stem(shoot.base, tip, (float) (.18 * fade));
            visuals.leaf(tip, side.setY(.28), .62 * Math.max(0, (bloom - .35) / .65) * fade,
                    .08 * fade, Math.cos(age * .32) * .4,
                    shoot.born % 3 == 0 ? Material.FLOWERING_AZALEA_LEAVES : Material.AZALEA_LEAVES);
            points.add(tip);
        }
        visuals.endFrame();
        ContactFields.publish(this, points, HALF);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return reaction == Reaction.HEAT_BURNS_PLANTS && !isRemoved();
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
    @Override public boolean isCollidable() { return flying && !isRemoved(); }
    @Override public double getCollisionRadius() { return HALF; }
    @Override public boolean consumesSustainedStamina() { return flying; }
    @Override public String getName() { return "Sprout"; }
    @Override public Location getLocation() { return head == null ? null : head.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
