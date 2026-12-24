package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.wilds.Wilds;

/** A short-lived steam field. Only liquid water is dispersed, never ice, entities or source containers. */
public final class Evaporate extends FireAbility implements ComboAbility, ContactFields.Receiver {
    private static final Set<UUID> OPENING = new HashSet<>();
    private static final ElementalPart STEAM = ElementalPart.of(ElementalPart.Matter.FIRE,
            ElementalPart.State.FIELD, ElementalPart.Effect.HEAT, ElementalPart.Effect.GUARD);
    private record Cell(Block block, BlockData water) {}
    private final ArrayDeque<Cell> water = new ArrayDeque<>();
    private final List<TempBlock> dry = new ArrayList<>();
    private final double radius;
    private Location center;
    private EffectTravel.Flight spark;
    private double spread;
    private long opened = -1;

    public Evaporate(Player player) {
        super(player);
        radius = Math.clamp(Wilds.number(this, "radius", 6), 0, 8);
        if (bPlayer == null || hasAbility(player, Evaporate.class) || getAbilities(Evaporate.class).size() >= 32
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this) || player.getGameMode() == GameMode.ADVENTURE) return;
            double range = Math.clamp(Wilds.number(this, "range", 16), 0, 48);
            Block origin = BlockSource.aimed(player, range);
            if (origin == null || origin.getType() != Material.WATER) return;
            center = origin.getLocation().add(.5, .5, .5);
            Cell first = new Cell(origin, origin.getBlockData());
            if (!available(first)) return;
            start(false);
            if (!CastChecks.active(this) || !bPlayer.canBendIgnoreBinds(this) || !approved(first)
                    || !origin.equals(BlockSource.aimed(player, range)) || !Stamina.spend(this, false)
                    || !CastChecks.active(this)) {
                remove();
                return;
            }
            ChatUtil.castStarted(this);
            bPlayer.addCooldown(this);
            if (!CastChecks.active(this)) return;
            water.add(first);
            // Grow outward so the selected block stays first even in a deep lake at the 256-cell cap.
            for (int ring = 1; ring <= Math.max(1, (int) radius) && water.size() < 256; ring++) {
                for (int x = -ring; x <= ring && water.size() < 256; x++) {
                    for (int z = -ring; z <= ring && water.size() < 256; z++) {
                        if (x * x + z * z > radius * radius) continue;
                        for (int y = -1; y <= 1 && water.size() < 256; y++) {
                            if (Math.max(Math.abs(y), Math.max(Math.abs(x), Math.abs(z))) != ring) continue;
                            Location at = center.clone().add(x, y, z);
                            if (!BlockSource.loaded(at)) continue;
                            Block block = at.getBlock();
                            if (block.getType() != Material.WATER) continue;
                            Cell candidate = new Cell(block, block.getBlockData());
                            if (available(candidate)) water.add(candidate);
                        }
                    }
                }
            }
            spark = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 1.3);
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private static boolean clear(Location from, Location to) {
        var ray = to.toVector().subtract(from.toVector());
        return ray.lengthSquared() < .000001 || BlockSource.clearAim(from, ray.clone().normalize(), ray.length(), null);
    }

    private boolean available(Cell cell) {
        Block block = cell.block();
        Location point = block.getLocation().add(.5, .5, .5);
        if (!CastChecks.permitted(this, point) || !cell.water().equals(block.getBlockData())
                || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block) || TempBlock.ownsForEdit(block)) return false;
        // A bank can hide the middle of a shallow pool while leaving its top face exposed.
        Location eye = GeneralMethods.getBendingEye(player);
        int level = cell.water() instanceof Levelled water ? water.getLevel() : 0;
        double surface = (level >= 8 ? 8 : 8 - level) / 9.0 - .001;
        return clear(eye, point.clone().add(0, surface - .5, 0))
                || clear(eye, point.add(0, Math.min(0, surface - .5), 0));
    }

    private boolean approved(Cell cell) {
        if (!available(cell)) return false;
        var event = new BlockBreakEvent(cell.block(), player);
        event.setDropItems(false);
        event.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && CastChecks.active(this) && player.getGameMode() != GameMode.ADVENTURE
                && available(cell);
    }

    @Override public void progress() {
        if (opened >= 0 && getRunningTicks() - opened > 80 || player.getGameMode() == GameMode.ADVENTURE
                || !CastChecks.maintain(this, false) || !CastChecks.permitted(this, center)) {
            remove();
            return;
        }
        if (spark != null) {
            if (!available(water.getFirst()) || !spark.advance(this, center)) { remove(); return; }
            playFirebendingParticles(spark.head(), 4, .08, .08, .08);
            if (!spark.arrived()) return;
            spark = null;
            opened = getRunningTicks();
        }
        double front = EffectTravel.reach(getRunningTicks() - opened + 1, 1, radius);
        if (front != spread || getRunningTicks() == opened) {
            spread = front;
            ContactFields.publish(this, List.of(center), spread);
            if (isRemoved()) return;
        }
        disperseLifts();
        boolean sound = false;
        for (int i = 0; i < 8 && !water.isEmpty() && !isRemoved(); i++) {
            Block next = water.getFirst().block();
            double dx = next.getX() - center.getBlockX(), dz = next.getZ() - center.getBlockZ();
            if (dx * dx + dz * dz > spread * spread) break;
            Cell cell = water.removeFirst();
            if (!(cell.block().equals(center.getBlock()) ? available(cell) : approved(cell))) continue;
            TempBlock layer = new TempBlock(cell.block(), Material.AIR.createBlockData(), this);
            if (isRemoved() || !layer.isExposed()) {
                layer.revertBlock();
                continue;
            }
            dry.add(layer);
            Location point = cell.block().getLocation().add(.5, .5, .5);
            point.getWorld().spawnParticle(Particle.CLOUD, point, 2, .15, .15, .15, .018);
            if (!sound) point.getWorld().playSound(point, Sound.BLOCK_FIRE_EXTINGUISH, .4f, 1.2f);
            sound = true;
        }
    }

    private boolean hostileShot(CoreAbility shot, Location point) {
        return CastChecks.active(this) && CastChecks.active(shot) && point != null && point.getWorld() == center.getWorld()
                && opened >= 0 && point.distanceSquared(center) <= spread * spread && CastChecks.permitted(this, point)
                && CastChecks.permitted(shot, point) && Wilds.hostile(this, shot.getPlayer()) && clear(center, point);
    }

    /** Source lifts precede the projectile's regular swept-contact phase. */
    private void disperseLifts() {
        if (!Reaction.WATER_INTERCEPTION.enabled()) return;
        int budget = 256;
        for (WaterManipulation shot : getAbilities(WaterManipulation.class)) {
            if (--budget < 0 || isRemoved()) break;
            if (!shot.isProgressing() || !shot.isSettingUp() || shot.isDisplacing() || shot.isFalling()) continue;
            Location point = shot.getLocation();
            if (!hostileShot(shot, point)) continue;
            var event = new AbilityCollisionEvent(new Collision(this, shot, false, true, center.clone(), point.clone()));
            Bukkit.getPluginManager().callEvent(event);
            var outcome = event.getCollision();
            if (event.isCancelled() || outcome == null || outcome.getAbilityFirst() != this
                    || outcome.getAbilitySecond() != shot || !outcome.isRemovingSecond() || !shot.isSettingUp()
                    || !hostileShot(shot, shot.getLocation()) || !Reaction.WATER_INTERCEPTION.enabled()) continue;
            shot.remove();
            steam(point);
            if (outcome.isRemovingFirst()) remove();
        }
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location contact) {
        return reaction == Reaction.WATER_INTERCEPTION && ElementalPart.WATER_SHOT.equals(source.elementAt(contact))
                && hostileShot(source, contact);
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location contact) {
        steam(contact);
        return true;
    }

    private static void steam(Location point) {
        point.getWorld().spawnParticle(Particle.CLOUD, point, 6, .2, .2, .2, .025);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        water.clear();
        for (TempBlock layer : dry) layer.revertBlock();
        dry.clear();
    }

    @Override public ElementalPart elementAt(Location point) { return opened < 0 ? ElementalPart.NONE : STEAM; }
    @Override public Object createNewComboInstance(Player player) { return new Evaporate(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public Location getLocation() { return spark != null ? spark.head() : center == null ? null : center.clone(); }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public String getName() { return "Evaporate"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 3000); }
}
