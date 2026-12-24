package com.projectsevenhavens.waterbending;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Momentum;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** A steerable river. Each exposed cell remembers where its section of the current flows. */
public final class WaterControl extends RiverCast implements ComboAbility {
    private static final BlockData ICE = Material.ICE.createBlockData();
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
    private record Cell(TempBlock layer, Vector destination, long meltAt) {}

    private final LinkedHashMap<Block, Cell> channel = new LinkedHashMap<>();
    private boolean frozen, freezing, ride, interrupt, stayNear, plants;
    private double distance, minimum, maximum, radius, speed, tether;
    private long cooldown, frozenAt = -1;
    private int duration, length, meltDelay, blocked;

    public WaterControl(Player player) {
        super(player);
        plants = Wilds.flag(this, "plant-source", true);
        begin(WaterSourceVolume.LARGE_DRAW_UNITS, Math.clamp(Wilds.number(this, "source-range", 14), 1, 32),
                plants, Wilds.flag(this, "bottle-source", false));
    }

    @Override boolean suitable(Block source) {
        if (!isSource(player, source)) return false;
        if (isPlantSource(source.getType())) return plants && bPlayer.canPlantbend();
        TempBlock layer = TempBlock.get(source);
        if (layer != null) return PhaseChange.getFrozenBlocksMap().containsKey(layer) && layer.isExposed();
        int count = 0;
        for (BlockFace face : SIDES) {
            Location next = source.getLocation().add(face.getDirection());
            if (!CastChecks.permitted(this, next)) continue;
            Block neighbor = next.getBlock();
            if ((still(neighbor) || isIce(neighbor)) && !TempBlock.isTempBlock(neighbor)
                    && !TempBlock.hasRecoveryRecord(neighbor) && ++count >= 2) return true;
        }
        return false;
    }

    private static boolean still(Block cell) {
        return cell.getType() == Material.WATER && cell.getBlockData() instanceof Levelled level && level.getLevel() == 0;
    }

    @Override void configure(Material source) {
        boolean night = isNight(player.getWorld());
        double factor = night ? Math.clamp(Wilds.number(this, "night-factor", 1.05), 1, 1.9) : 1;
        boolean moon = getSourceBlock() != null && night && isFullMoon(player.getWorld()) && Wilds.flag(this, "full-moon", true);
        double size = Math.clamp(Wilds.number(this, "size", 2), .5, 5);
        radius = size;
        maximum = Math.floor(Math.clamp(Wilds.number(this, "range", 22), 2, 64) * factor);
        double recovery = 2 - factor;
        if (moon && source == Material.WATER) {
            int volume = poolSize();
            if (volume > 9) radius = Math.max(radius, Wilds.number(this, "moon-small", 2));
            if (volume > 36) radius = Math.max(radius, Wilds.number(this, "moon-large", 3));
            radius = Math.clamp(radius, .5, 5);
            maximum -= Math.floor(maximum / 3);
            recovery *= Wilds.number(this, "moon-cooldown", 1);
        }
        cooldown = Math.round(Wilds.cooldown(this, 2000) * Math.clamp(recovery, 0, 10));
        distance = maximum = Math.clamp(maximum, 2, 64);
        minimum = Math.clamp(Wilds.number(this, "min-range", 10), 0, maximum);
        speed = WaterPace.UTILITY.scale(Math.clamp(Wilds.number(this, "speed", 1), .1, 4));
        duration = (int) Math.clamp(Wilds.ticks(this, "duration", 240)
                * (moon ? Wilds.number(this, "moon-duration", 1) : 1), 0, 2400);
        length = (int) Math.clamp(Wilds.number(this, "trail", 55) * size * (moon ? Math.round(factor) : 1), 1, 512);
        meltDelay = Math.clamp(Wilds.ticks(this, "melt-delay", 30), 1, 2400);
        ride = Wilds.flag(this, "ride-own", true);
        interrupt = Wilds.flag(this, "remove-any-damage", true);
        stayNear = Wilds.flag(this, "stay-source", true);
        tether = Math.clamp(Wilds.number(this, "source-distance", 1000), 1, 4096);
    }

    private int poolSize() {
        int count = 0;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 0; y++) {
            Location at = origin.clone().add(x, y, z);
            if (CastChecks.permitted(this, at) && still(at.getBlock()) && !TempBlock.isTempBlock(at.getBlock())
                    && !TempBlock.hasRecoveryRecord(at.getBlock())) count++;
        }
        return count;
    }

    boolean controlling() { return paid && !frozen && !isRemoved(); }
    boolean justFrozen() { return frozen && frozenAt == getCurrentTick(); }

    void hurt() {
        if (interrupt && controlling()) remove();
    }

    @Override public void progress() {
        if (!leaveSource() || !maintain() || player.getHealth() < initialHealth
                || stayNear && origin.distanceSquared(player.getLocation()) >= tether * tether) {
            remove();
            return;
        }
        if (interrupt) initialHealth = player.getHealth();
        retire();
        if (isRemoved()) return;
        if (frozen) {
            if (channel.isEmpty()) remove();
            return;
        }
        if (duration > 0 && getRunningTicks() >= duration) {
            for (Cell cell : channel.values()) if (cell.meltAt() == 0 && cell.layer().isExposed()) {
                recall(cell.layer());
                break;
            }
            remove();
            return;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        distance = player.isSneaking() ? Math.max(minimum, distance - WaterPace.UTILITY.scale(2))
                : Math.min(maximum, distance + WaterPace.UTILITY.scale(2));
        Vector look = eye.getDirection();
        Location goal = eye.add(look.clone().multiply(BlockSource.openReach(eye, look, distance)));
        Vector delta = goal.toVector().subtract(head.toVector());
        if (delta.lengthSquared() > speed * speed) delta.normalize().multiply(speed);
        int steps = Math.max(1, (int) Math.ceil(delta.length()));
        Vector step = delta.multiply(1d / steps);
        for (int i = 0; i < steps; i++) {
            Location next = head.clone().add(step);
            if (AirShield.blocksAttack(this, head, next) || !CastChecks.permitted(this, next)) { remove(); return; }
            if (!clearStep(head, next, null) || !canReach(next.getBlock())) {
                // A short obstruction can be steered around. Never seed the far side of the wall.
                distance = Math.max(0, distance - 2);
                if (channel.isEmpty() || ++blocked >= 20) remove();
                return;
            }
            blocked = 0;
            head = next;
            if (step.lengthSquared() < 1e-8 && channel.containsKey(head.getBlock()) && getRunningTicks() % 5 != 0) break;
            if (!append(step)) { remove(); return; }
        }
        carry();
        if (!controlling()) return;
        head.getWorld().spawnParticle(Particle.SPLASH, head, 5, .45, .35, .45, .04);
        if (getRunningTicks() % 5 == 0) playWaterbendingSound(head);
    }

    private boolean canReach(Block block) {
        Cell old = channel.get(block);
        if (old != null) return old.meltAt() == 0 && old.layer().isExposed();
        return isFire(block) || block.getType() == Material.LAVA || open(block.getLocation());
    }

    private boolean append(Vector step) {
        int bound = (int) Math.ceil(radius);
        Vector destination = head.toVector();
        if (step.lengthSquared() > .000001) destination.add(step.clone().normalize().multiply(1.5));
        Block middle = head.getBlock();
        for (int x = -bound; x <= bound; x++) for (int z = -bound; z <= bound; z++) for (int y = -bound; y <= bound; y++) {
            if (x == 0 && y == 0 && z == 0) continue;
            Location at = middle.getLocation().add(x + .5, y + .5, z + .5);
            if (head.distanceSquared(at) > radius * radius || !CastChecks.permitted(this, at)
                    || !canReach(at.getBlock())) continue;
            Vector outward = at.toVector().subtract(head.toVector());
            if (AirShield.blocksAttack(this, head, at) || GeneralMethods.checkDiagonalWall(head, outward)
                    || !AirMovementRoute.permitted(this, head, outward)
                    || !BlockSource.clearAim(head, outward.clone().normalize(), outward.length(), null)) continue;
            place(at.getBlock(), destination);
            if (!controlling()) return false;
        }
        // Refresh the center last so even a short configured trail retains the head.
        if (!place(middle, destination)) return false;
        while (channel.size() > length) WaterSourceVolume.releaseLayer(channel.pollFirstEntry().getValue().layer());
        return controlling();
    }

    private boolean place(Block block, Vector destination) {
        Cell old = channel.get(block);
        if (old != null) {
            if (old.meltAt() != 0 || !old.layer().isExposed()) return false;
            channel.putLast(block, new Cell(old.layer(), destination, 0));
            return true;
        }
        if (!contactWater(block) || !open(block.getLocation()) || !controlling()) return false;
        TempBlock layer = new TempBlock(block, WATER, this).surface(ElementalPart.HELD_WATER, this::freezeCell);
        if (!layer.isExposed() || !controlling()) {
            WaterSourceVolume.releaseLayer(layer);
            return false;
        }
        channel.put(block, new Cell(layer, destination, 0));
        return true;
    }

    private void retire() {
        long tick = getRunningTicks();
        for (Cell cell : List.copyOf(channel.values())) {
            TempBlock layer = cell.layer();
            if (cell.meltAt() > 0 && tick >= cell.meltAt() || !layer.isExposed() || !CastChecks.permitted(this, layer.getLocation())) {
                channel.remove(layer.getBlock(), cell);
                WaterSourceVolume.releaseLayer(layer);
            }
        }
    }

    private void carry() {
        if (channel.isEmpty()) return;
        BoundingBox bounds = BoundingBox.of(channel.firstEntry().getKey());
        for (Block block : channel.keySet()) bounds.union(BoundingBox.of(block));
        int budget = 128;
        var eligible = GeneralMethods.getEntityFilter();
        for (var entity : head.getWorld().getNearbyEntities(bounds, object -> object instanceof LivingEntity && eligible.test(object))) {
            if (--budget < 0 || !controlling()) return;
            LivingEntity target = (LivingEntity) entity;
            if (!mayCarry(target)) continue;
            Location feet = target.getLocation();
            var body = target.getBoundingBox();
            Cell nearest = null;
            double best = Double.MAX_VALUE;
            for (var entry : channel.entrySet()) {
                if (entry.getValue().meltAt() != 0 || !body.overlaps(BoundingBox.of(entry.getKey()))) continue;
                double d = feet.distanceSquared(entry.getKey().getLocation().add(.5, .5, .5));
                if (d < best && entry.getValue().layer().isExposed()) {
                    nearest = entry.getValue();
                    best = d;
                }
            }
            if (nearest == null) continue;
            Cell current = nearest;
            Vector motion = current.destination().clone().subtract(feet.toVector());
            if (motion.lengthSquared() < .000001) continue;
            motion.normalize().multiply(Math.min(1, speed));
            if (CastChecks.canMove(this, target, motion) && GeneralMethods.tryDirectMotion(this, target, motion,
                    (affected, actual) -> affected == target && actual.lengthSquared() > .000001 && controlling()
                    && current.layer().surface() == ElementalPart.HELD_WATER && mayCarry(target)
                    && target.getLocation().equals(feet) && CastChecks.canMove(this, target, actual))) {
                target.setFallDistance(0);
                if (target == player) Momentum.carry(player, player.getVelocity());
            }
        }
    }

    private boolean mayCarry(LivingEntity target) {
        if (target == player) return ride;
        if (target instanceof Player other && (hasAbility(other, AirSpout.class)
                || hasAbility(other, WaterSpout.class)
                || getAbilities(other, Catapult.class).stream().anyMatch(Catapult::isCollidable))) return false;
        return Wilds.hostile(this, target);
    }

    void freeze() {
        if (!controlling() || freezing || !maintain() || !bPlayer.canIcebend()
                || !bPlayer.hasSubElementPermission(Element.ICE) || !bPlayer.isElementToggled(Element.ICE)) return;
        freezing = true;
        try {
            boolean changed = false;
            for (Cell cell : List.copyOf(channel.values())) {
                if (!controlling()) return;
                if (freezeCell(cell.layer())) changed = true;
            }
            if (!changed || !controlling()) return;
            frozen = true;
            frozenAt = getCurrentTick();
            cooldown();
            if (!isRemoved()) playIcebendingSound(head);
            // Never strand a rider inside the ice or leave flowing cells under it.
            for (Cell cell : List.copyOf(channel.values())) if (cell.meltAt() == 0) {
                channel.remove(cell.layer().getBlock());
                WaterSourceVolume.releaseLayer(cell.layer());
            }
        } finally { freezing = false; }
    }

    private boolean freezeCell(TempBlock layer) {
        if (!controlling() || !CastChecks.permitted(this, layer.getLocation())
                || layer.surface() != ElementalPart.HELD_WATER || TempBlock.occupied(layer.getBlock(), ICE)) return false;
        Cell cell = channel.get(layer.getBlock());
        if (cell == null || cell.layer() != layer || cell.meltAt() != 0) return false;
        layer.setType(ICE);
        if (!controlling() || !layer.isExposed() || layer.getBlock().getType() != Material.ICE) return false;
        layer.surface(ElementalPart.HELD_ICE, WaterSourceVolume::releaseLayer);
        long delay = Math.max(1, meltDelay + ThreadLocalRandom.current().nextInt(-5, 5));
        channel.put(layer.getBlock(), new Cell(layer, cell.destination(), getRunningTicks() + delay));
        return true;
    }

    @Override void clearCells() {
        for (Cell cell : List.copyOf(channel.values())) WaterSourceVolume.releaseLayer(cell.layer());
        channel.clear();
    }

    @Override public ElementalPart elementAt(Location point) {
        if (channel == null || !BlockSource.loaded(point)) return ElementalPart.NONE;
        Cell cell = channel.get(point.getBlock());
        return cell == null ? ElementalPart.NONE : cell.layer().surface();
    }

    @Override public List<Location> getLocations() {
        if (channel == null) return List.of();
        return channel.values().stream().filter(cell -> cell.layer().isExposed())
                .map(cell -> cell.layer().getLocation().add(.5, .5, .5)).toList();
    }

    @Override public boolean isCollidable() { return false; }
    @Override public String getName() { return "WaterControl"; }
    @Override public long getCooldown() { return player == null ? Wilds.cooldown(this, 2000) : cooldown; }
    @Override public WaterControl createNewComboInstance(Player caster) { return new WaterControl(caster); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
