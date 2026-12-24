package com.projectsevenhavens.waterbending.plant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** A held shoot hardens into a physical trail. Only a paid hit with the trap armed seeds a dome. */
public final class PlantWhip extends PlantAbility implements ContactFields.Receiver {
    private static final List<BlockFace> FACES = List.of(BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.EAST, BlockFace.WEST, BlockFace.DOWN);
    private static final ElementalPart TIP = ElementalPart.of(ElementalPart.Matter.PLANT, ElementalPart.State.LAUNCHED);
    private static final int UNITS = WaterSourceVolume.finiteUnits(2);
    private enum Phase { SELECTING, FLYING, SETTLED }
    private record Leaf(TempBlock layer, long until, boolean dome) {}
    private final Map<Block, Leaf> leaves = new LinkedHashMap<>();
    private final ArrayDeque<Location> shell = new ArrayDeque<>();
    private final Set<UUID> hits = new HashSet<>();
    private final PlantVisuals visuals = new PlantVisuals(this, 7);
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int duration, domeRadius, domeDuration, slot;
    private long trapUntil;
    private double distance;
    private boolean armed, paying, dirty;
    private Phase phase = Phase.SELECTING;
    private Material foliage;
    private WaterSourceVolume.Selection root;
    private Location point, target, center;
    private long turnUntil;
    private Location turnOrigin;
    private Vector turnDirection;
    private double turnLength;

    static PlantWhip held(Player player) {
        for (var cast : getAbilities(player, PlantWhip.class))
            if (cast.getPlayer() == player && !cast.isRemoved() && cast.phase != Phase.SETTLED) return cast;
        return null;
    }

    public PlantWhip(Player player) {
        super(player);
        PlantInputs.open(this, () -> {
            if (held(player) != null) return;
            cooldown = Wilds.cooldown(this, 3000);
            reach = Math.clamp(Wilds.number(this, "select-range", 55), 1, 96);
            range = Wilds.number(this, "range", 25);
            speed = Wilds.number(this, "speed", .6);
            damage = Wilds.number(this, "damage", 3);
            radius = Wilds.number(this, "radius", .8);
            duration = Math.clamp(Wilds.ticks(this, "duration", 200), 1, 2400);
            domeRadius = Math.clamp((int) Wilds.number(this, "dome-radius", 2), 1, 3);
            domeDuration = Math.clamp(Wilds.ticks(this, "dome-duration", 600), 1, 2400);
            slot = bPlayer.getCurrentSlot() + 1;
            Block block = getPlantSourceBlock(player, reach, false);
            if (block == null && DynamicSources.armed(player, getName())) {
                Location toward = aim();
                block = DynamicSources.next(this, reach, 24, b -> isPlantSource(b.getType())
                        && PlantInputs.natural(this, b) && WaterSourceVolume.canDraw(this, b, UNITS)
                        && exit(b, toward) != null);
            }
            if (!PlantInputs.natural(this, block) || !WaterSourceVolume.canSelect(this, block, UNITS)) return;
            root = WaterSourceVolume.Selection.capture(block);
            foliage = leavesFor(block.getType());
            point = middle(block);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!ready()) { remove(); return; }
            SourceFocus.water(player, block, block.getType());
            ChatUtil.castStarted(this);
        });
    }

    private static Location middle(Block cell) { return cell.getLocation().add(.5, .5, .5); }

    private static Material leavesFor(Material source) {
        String name = source.name();
        if (name.contains("AZALEA")) return Material.AZALEA_LEAVES;
        if (name.contains("MANGROVE")) return Material.MANGROVE_LEAVES;
        if (name.startsWith("BAMBOO") || source == Material.COCOA) return Material.JUNGLE_LEAVES;
        if (source == Material.SWEET_BERRY_BUSH) return Material.SPRUCE_LEAVES;
        for (String species : List.of("DARK_OAK", "PALE_OAK", "SPRUCE", "BIRCH", "ACACIA", "JUNGLE", "CHERRY"))
            if (name.startsWith(species) || name.startsWith("STRIPPED_" + species)) return Material.valueOf(species + "_LEAVES");
        return Material.OAK_LEAVES;
    }

    private boolean ready() {
        return root != null && bPlayer.canPlantbend() && CastChecks.bound(this, slot)
                && bPlayer.getCurrentSlot() + 1 == slot && root.matches(root.source())
                && DynamicSources.visible(GeneralMethods.getBendingEye(player), root.source(), reach + .9)
                && PlantInputs.natural(this, root.source()) && WaterSourceVolume.canDraw(this, root.source(), UNITS);
    }

    private Location aim() {
        return BlockSource.projectileAim(player, Math.clamp(reach, 1, 96), .5,
                subject -> subject != player && Wilds.hostile(this, subject), this::owns);
    }

    /** A matching plant is reusable. Begin outside its exposed face, never inside a log. */
    private Location exit(Block cell, Location toward) {
        if (toward == null || toward.getWorld() != cell.getWorld() || isRemoved()) return null;
        Vector direction = toward.toVector().subtract(middle(cell).toVector());
        double best = 0;
        Location result = null;
        for (BlockFace face : FACES) {
            double score = direction.dot(face.getDirection());
            if (score <= best) continue;
            Location candidate = SourceExit.outside(cell, face, 0);
            if (CastChecks.permitted(this, candidate) && open(candidate.getBlock())
                    && !AirShield.blocksAttack(this, candidate)) {
                best = score;
                result = candidate;
            }
        }
        return result;
    }

    void punch() {
        if (paying || phase == Phase.SETTLED || !player.isSneaking() || !CastChecks.maintain(this, true)
                || !CastChecks.bound(this, slot) || bPlayer.getCurrentSlot() + 1 != slot) return;
        if (phase == Phase.FLYING) {
            if (armed) return;
            Location toward = aim();
            if (toward == null || !CastChecks.permitted(this, toward)) return;
            Vector current = target.toVector().subtract(point.toVector());
            Vector next = toward.toVector().subtract(point.toVector());
            if (current.lengthSquared() < .000001 || next.lengthSquared() < .000001) return;
            double length = Math.min(Math.min(2, next.length()), Math.clamp(range, 1, 64) - distance);
            if (length <= .001 || current.normalize().dot(next.normalize()) < .5 - .000001) return;
            Location first = point.clone().add(next.clone().multiply(Math.min(.2, length)));
            if (!route(point, first) || !open(first.getBlock())) return;
            target = toward.clone();
            armed = true;
            turnOrigin = point.clone();
            turnDirection = next;
            turnLength = length;
            turnUntil = getRunningTicks() + 4;
            showTurn();
            point.getWorld().playSound(point, Sound.BLOCK_VINE_PLACE, .85f, 1.45f);
            return;
        }
        paying = true;
        try {
            if (!ready()) { remove(); return; }
            Location toward = aim();
            Location start = exit(root.source(), toward);
            if (start == null || start.distanceSquared(toward) < .001) return;
            if (!WaterSourceVolume.draw(this, root.source(), UNITS, () -> ready() && player.isSneaking()
                    && open(start.getBlock()) && CastChecks.pay(this)) || !CastChecks.active(this)) {
                remove();
                return;
            }
            phase = Phase.FLYING;
            point = start;
            target = toward;
            dirty = true;
            bPlayer.addCooldown(this);
            if (isCollidable()) {
                showTip();
                if (!isRemoved()) point.getWorld().playSound(point, Sound.BLOCK_VINE_PLACE, .8f, .8f);
            }
        } finally { paying = false; }
    }

    void release() {
        if (phase == Phase.SETTLED) return;
        phase = Phase.SETTLED;
        dirty = true;
        visuals.close();
        if (leaves.isEmpty() && shell.isEmpty()) remove();
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !bPlayer.canPlantbend() || !CastChecks.bound(this, slot)) {
            remove();
            return;
        }
        if (phase != Phase.SETTLED && (!player.isSneaking() || bPlayer.getCurrentSlot() + 1 != slot)) release();
        if (isRemoved()) return;
        if (phase == Phase.SELECTING) {
            if (getRunningTicks() >= 240 || !ready()) remove();
            else if (getRunningTicks() % 5 == 0) SourceFocus.water(player, root.source(), root.data().getMaterial());
            return;
        }
        retire();
        if (isRemoved()) return;
        if (phase == Phase.FLYING) travel();
        if (isRemoved()) return;
        growDome();
        if (phase == Phase.SETTLED && leaves.isEmpty() && shell.isEmpty()) { remove(); return; }
        if (dirty) publish();
    }

    private boolean owns(TempBlock layer) {
        Leaf leaf = leaves.get(layer.getBlock());
        return leaf != null && leaf.layer == layer && layer.isExposed();
    }

    private boolean open(Block cell) {
        Leaf leaf = leaves.get(cell);
        if (leaf != null) return leaf.layer.isExposed();
        if (!PlantInputs.natural(this, cell)) return false;
        Material type = cell.getType();
        return type.isAir() || type == Material.WATER || BlockSource.groundCover(type) && cell.isPassable();
    }

    private boolean route(Location from, Location to) {
        if (!CastChecks.permitted(this, to) || !AirMovementRoute.permitted(this, from,
                to.toVector().subtract(from.toVector())) || AirShield.blocksAttack(this, from, to)) return false;
        Vector line = to.toVector().subtract(from.toVector());
        double d = line.length();
        return (d < .001 || BlockSource.clearAim(from, line.normalize(), d, this::owns))
                && (d > .5 || !GeneralMethods.crossesClosedCorner(from, to)) && !isRemoved();
    }

    private void showTurn() {
        Location previous = turnOrigin;
        for (double d = .35; d <= turnLength; d += .4) {
            Location next = turnOrigin.clone().add(turnDirection.clone().multiply(d));
            if (!route(previous, next) || !open(next.getBlock())) break;
            next.getWorld().spawnParticle(Particle.BLOCK, next, 1, .045, .045, .045, .005, foliage.createBlockData());
            previous = next;
        }
    }

    private void travel() {
        if (armed && getRunningTicks() < turnUntil && getRunningTicks() > turnUntil - 4) showTurn();
        if (!CastChecks.permitted(this, point) || !open(point.getBlock())) { release(); return; }
        double limit = Math.clamp(range, 1, 64);
        double step = Math.min(limit - distance, WaterPace.ATTACK.scale(Math.clamp(speed, .05, 3)));
        Vector direction = target.toVector().subtract(point.toVector());
        step = Math.min(step, direction.length());
        if (step < .001) { release(); return; }
        int samples = Math.max(1, (int) Math.ceil(step / .2));
        Vector delta = direction.normalize().multiply(step / samples);
        for (int i = 0; i < samples && phase == Phase.FLYING && !isRemoved(); i++) {
            Location at = point.clone().add(delta);
            if (!CastChecks.permitted(this, at)) { release(); return; }
            if (!open(at.getBlock())) {
                // A single rise can be climbed. A wall, overhang or protected turn cannot.
                if (!at.getBlock().getType().isSolid() || at.getBlockY() != point.getBlockY()) { release(); return; }
                Location corner = point.clone().add(0, 1, 0);
                at.add(0, 1, 0);
                if (!CastChecks.permitted(this, at) || !open(at.getBlock()) || !route(point, corner)
                        || !route(corner, at)) { release(); return; }
            } else if (!route(point, at)) { release(); return; }
            if (reactAt(at, TIP, delta) || !CastChecks.active(this)) { release(); return; }
            Block prior = point.getBlock();
            point = at;
            distance += step / samples;
            if (!prior.equals(at.getBlock())) {
                dirty = true;
                if (!grow(prior, false)) { release(); return; }
            }
            if (i == 0 || !prior.equals(at.getBlock())) contact(at.getBlock());
        }
        if (phase != Phase.FLYING || isRemoved()) return;
        showTip();
        if (distance + .001 >= limit || point.distanceSquared(target) < .001) {
            grow(point.getBlock(), false);
            release();
        }
    }

    private void contact(Block cell) {
        for (var entity : ProjectileContact.inBlock(this, cell, radius)) {
            if (!(entity instanceof LivingEntity victim) || hits.contains(entity.getUniqueId())
                    || !Wilds.hostile(this, victim)) continue;
            if (!DamageHandler.damageEntityConfirmed(victim, Math.max(0, damage), this)) {
                if (isRemoved() || phase != Phase.FLYING) return;
                continue;
            }
            if (phase != Phase.FLYING || !CastChecks.active(this)) return;
            hits.add(victim.getUniqueId());
            Location impact = middle(cell);
            impact.getWorld().spawnParticle(Particle.BLOCK, impact, 9, .27, .27, .27, .02, foliage.createBlockData());
            impact.getWorld().playSound(impact, Sound.BLOCK_VINE_HIT, .85f, armed ? .75f : 1.15f);
            if (armed && !victim.hasMetadata("BendingMovementImmunity") && Wilds.hostile(this, victim)
                    && ProjectileContact.touches(impact, impact, getCollisionRadius(), victim.getBoundingBox())) {
                planDome(victim.getLocation());
                release();
                return;
            }
            if (hits.size() >= 128) { release(); return; }
        }
    }

    private void showTip() {
        Location tip = middle(point.getBlock());
        if (!visuals.bud(tip, armed ? Material.FLOWERING_AZALEA_LEAVES : foliage, 1) && !isRemoved())
            tip.getWorld().spawnParticle(Particle.BLOCK, tip, 6, .32, .32, .32, .01, foliage.createBlockData());
        Vector axis = target.toVector().subtract(point.toVector());
        if (axis.lengthSquared() > .001) {
            axis.normalize();
            Vector side = axis.clone().crossProduct(Math.abs(axis.getY()) < .9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0)).normalize();
            for (int i = 0; i < 3; i++) {
                Vector edge = side.clone().rotateAroundAxis(axis, getRunningTicks() * .18 + 2 * Math.PI * i / 3);
                Location base = tip.clone().add(edge.clone().multiply(.47)).subtract(axis.clone().multiply(.35));
                Location end = base.clone().add(axis.clone().multiply(.61)).add(edge.clone().multiply(.09));
                visuals.stem(base, end, .095f);
                visuals.leaf(end, axis.clone().add(edge.multiply(.4)), .36, .07, .5,
                        armed ? Material.FLOWERING_AZALEA_LEAVES : foliage);
            }
        }
        visuals.endFrame();
    }

    private void planDome(Location feet) {
        center = middle(feet.getBlock());
        trapUntil = getRunningTicks() + domeDuration;
        for (int level = 0; level <= domeRadius; level++) {
            for (int y : level == 0 ? new int[]{0} : new int[]{level, -level}) {
                for (int x = -domeRadius; x <= domeRadius; x++) for (int z = -domeRadius; z <= domeRadius; z++) {
                    int squared = x * x + y * y + z * z;
                    if (squared >= domeRadius * domeRadius && squared < (domeRadius + 1) * (domeRadius + 1))
                        shell.add(center.clone().add(x, y, z));
                }
            }
        }
    }

    private void growDome() {
        if (shell.isEmpty()) return;
        if (getRunningTicks() >= trapUntil || !CastChecks.permitted(this, center)) { shell.clear(); return; }
        int budget = cadence.budget(6, WaterPace.ATTACK);
        while (budget-- > 0 && !shell.isEmpty() && !isRemoved()) {
            Location at = shell.removeFirst();
            if (route(center, at)) grow(at.getBlock(), true);
        }
    }

    private boolean grow(Block cell, boolean dome) {
        if (leaves.size() >= 256 || !CastChecks.permitted(this, middle(cell)) || !open(cell)) return false;
        Leaf existing = leaves.get(cell);
        if (existing != null) {
            if (dome) leaves.put(cell, new Leaf(existing.layer, trapUntil, true));
            return true;
        }
        // A double plant may be crossed, but leasing just one half would break its partner.
        if (cell.getBlockData() instanceof Bisected) return true;
        Material tree = foliage == Material.AZALEA_LEAVES && ThreadLocalRandom.current().nextInt(4) == 0
                ? Material.FLOWERING_AZALEA_LEAVES : foliage;
        Leaves data = (Leaves) tree.createBlockData();
        data.setPersistent(true);
        if (TempBlock.occupied(cell, data)) return true;
        TempBlock layer = new TempBlock(cell, data, this).setCanSuffocate(false).surface(ElementalPart.VINE, null);
        if (!layer.isExposed() || isRemoved()) { WaterSourceVolume.releaseLayer(layer); return false; }
        leaves.put(cell, new Leaf(layer, dome ? trapUntil : getRunningTicks() + duration, dome));
        dirty = true;
        Location at = middle(cell);
        at.getWorld().spawnParticle(Particle.BLOCK, at, 3, .24, .24, .24, .01, data);
        if (!dome || getRunningTicks() % 3 == 0 && leaves.size() % 4 == 0)
            at.getWorld().playSound(at, Sound.BLOCK_GRASS_PLACE, .38f, 1.05f);
        return true;
    }

    private void retire() {
        boolean broken = false;
        for (var entry : List.copyOf(leaves.entrySet())) {
            Leaf leaf = entry.getValue();
            if (getRunningTicks() < leaf.until && leaf.layer.isExposed()
                    && CastChecks.permitted(this, entry.getKey().getLocation())) continue;
            if (leaf.dome && getRunningTicks() < leaf.until) broken = true;
            if (leaves.remove(entry.getKey(), leaf)) WaterSourceVolume.releaseLayer(leaf.layer);
            dirty = true;
        }
        // The standard TempBlock break listener suppresses vanilla drops and retires the hit leaf.
        if (broken) remove();
    }

    private void publish() {
        dirty = false;
        ContactFields.forget(this);
        var points = new ArrayList<Location>();
        if (phase == Phase.FLYING) points.add(middle(point.getBlock()));
        for (var entry : leaves.entrySet()) {
            if (!entry.getValue().layer.isExposed()) continue;
            // Samples just outside the leaves let a flame reach the surface without tracing through a solid.
            for (BlockFace face : FACES) {
                Location at = SourceExit.outside(entry.getKey(), face, 0);
                if (BlockSource.loaded(at) && !leaves.containsKey(at.getBlock())) points.add(at);
            }
            if (points.size() >= 500) {
                ContactFields.attach(this, this, points, .5);
                points.clear();
            }
        }
        ContactFields.attach(this, this, points, .5);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return reaction == Reaction.HEAT_BURNS_PLANTS && !isRemoved();
    }

    @Override public ElementalPart material(CoreAbility cast, Location at) {
        if (!BlockSource.loaded(at)) return ElementalPart.NONE;
        if (phase == Phase.FLYING && at.getBlock().equals(point.getBlock())) return TIP;
        for (BlockFace face : FACES) {
            Leaf leaf = leaves.get(at.getBlock().getRelative(face));
            if (leaf != null && leaf.layer.isExposed()) return ElementalPart.VINE;
        }
        return ElementalPart.NONE;
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 8, .2, .2, .2, .025);
        where.getWorld().playSound(where, Sound.BLOCK_FIRE_EXTINGUISH, .5f, 1.45f);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        phase = Phase.SETTLED;
        try { super.remove(); } finally {
            visuals.close();
            shell.clear();
            for (Leaf leaf : leaves.values()) WaterSourceVolume.releaseLayer(leaf.layer);
            leaves.clear();
        }
    }

    @Override public ElementalPart elementAt(Location at) {
        return phase == Phase.FLYING ? TIP : phase == Phase.SETTLED ? ElementalPart.VINE : ElementalPart.NONE;
    }
    @Override public boolean isCollidable() { return phase == Phase.FLYING && !isRemoved(); }
    @Override public double getCollisionRadius() { return ProjectileContact.radius(radius, .5); }
    @Override public boolean consumesSustainedStamina() { return phase == Phase.FLYING; }
    @Override public Block getSourceBlock() { return root == null ? null : root.source(); }
    @Override public Location getLocation() { return point == null ? null : middle(point.getBlock()); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getName() { return "PlantWhip"; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
