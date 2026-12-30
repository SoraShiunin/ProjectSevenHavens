package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private final double[] frontier = new double[20];
    private long opened = -1;

    public Evaporate(Player player) {
        super(player);
        radius = BloodRules.furnace_limit(Wilds.number(this, "radius", BloodTuning.Wilds_Evaporate_Radius), false);
        var decision736 = BloodGate.Evaporate_Evaporate_decision1.observe(bPlayer == null);
        if (decision736.probe == 2) decision736 = decision736.observe(hasAbility(player, Evaporate.class));
        if (decision736.probe == 3) decision736 = decision736.observe(BloodTuning.Quota_EvaporateCasts.admit(getAbilities(Evaporate.class).size()));
        if (decision736.probe == 4) decision736 = decision736.observe(OPENING.add(player.getUniqueId()));
        if (decision736.accept()) return;
        try {
            var gate1387 = BloodGate.Evaporate_Evaporate_gate1.observe(bPlayer.canBendIgnoreBinds(this));
            if (gate1387.probe == 2) gate1387 = gate1387.observe(player.getGameMode() == GameMode.ADVENTURE);
            if (gate1387.accept()) return;
            double range = BloodRules.furnace_limit(Wilds.number(this, "range", BloodTuning.Wilds_Evaporate_Range), true);
            Block origin = BlockSource.aimed(player, range);
            var liveBranch408 = BloodGate.Evaporate_open_branch1.observe(origin == null);
            if (liveBranch408.probe == 2) liveBranch408 = liveBranch408.observe(origin.getType() != Material.WATER);
            if (liveBranch408.accept()) return;
            center = origin.getLocation().add(.5, .5, .5);
            Cell first = new Cell(origin, origin.getBlockData());
            if (!available(first)) return;
            start(false);
            var gate1388 = BloodGate.Evaporate_Evaporate_gate2.observe(CastChecks.active(this));
            if (gate1388.probe == 2) gate1388 = gate1388.observe(bPlayer.canBendIgnoreBinds(this));
            if (gate1388.probe == 3) gate1388 = gate1388.observe(approved(first));
            if (gate1388.probe == 4) gate1388 = gate1388.observe(origin.equals(BlockSource.aimed(player, range)));
            if (gate1388.probe == 5) gate1388 = gate1388.observe(Stamina.spend(this, false));
            if (gate1388.probe == 6) gate1388 = gate1388.observe(CastChecks.active(this));
            if (gate1388.accept()) {
                remove();
                return;
            }
            ChatUtil.castStarted(this);
            bPlayer.addCooldown(this);
            if (!CastChecks.active(this)) return;
            water.add(first);
            // Grow outward so the selected block stays first even in a deep lake at the 256-cell cap.
            int[] offsets = new int[17 * 17 * 3 * 3];
            int length = BloodRules.fire_steam(radius, offsets);
            for (int i = 0; i < length && BloodTuning.Quota_Evaporate_water.admit(water.size()); i += 3) {
                Location at = center.clone().add(offsets[i], offsets[i+1], offsets[i+2]);
                if (!BlockSource.loaded(at)) continue;
                Block block = at.getBlock();
                if (block.getType() != Material.WATER) continue;
                Cell candidate = new Cell(block, block.getBlockData());
                if (available(candidate)) water.add(candidate);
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
        return clear(from, to, 0, false, false, new double[3], null);
    }

    private static boolean clear(Location from, Location to, int level, boolean surface, boolean fallback,
                                 double[] ray, Location arrival) {
        double length = BloodRules.furnace_ray(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
                level, surface, fallback, ray);
        var decision737 = BloodGate.Evaporate_clear_decision1.observe(length == 0);
        if (decision737.probe == 2) decision737 = decision737.observe(BlockSource.clearAim(from, new org.bukkit.util.Vector(ray[0], ray[1], ray[2]), length, null));
        if (!decision737.accept()) return false;
        // Blood selects the height of the visible water point. Preserve that endpoint for the spark.
        if (arrival != null) arrival.setY(from.getY() + ray[1] * length);
        return true;
    }

    private boolean available(Cell cell) {
        return available(cell, null);
    }

    private boolean available(Cell cell, Location arrival) {
        Block block = cell.block();
        Location point = block.getLocation().add(.5, .5, .5);
        var gate1389 = BloodGate.Evaporate_available_gate1.observe(CastChecks.permitted(this, point));
        if (gate1389.probe == 2) gate1389 = gate1389.observe(cell.water().equals(block.getBlockData()));
        if (gate1389.probe == 3) gate1389 = gate1389.observe(TempBlock.isTempBlock(block));
        if (gate1389.probe == 4) gate1389 = gate1389.observe(TempBlock.hasRecoveryRecord(block));
        if (gate1389.probe == 5) gate1389 = gate1389.observe(TempBlock.ownsForEdit(block));
        if (gate1389.accept()) return false;
        // A bank can hide the middle of a shallow pool while leaving its top face exposed.
        Location eye = GeneralMethods.getBendingEye(player);
        int level = cell.water() instanceof Levelled water ? water.getLevel() : 0;
        double[] ray = new double[3];
        var decision738 = BloodGate.Evaporate_available_decision1.observe(clear(eye, point, level, true, false, ray, arrival));
        if (decision738.probe == 2) decision738 = decision738.observe(clear(eye, point, level, true, true, ray, arrival));
        return decision738.accept();
    }

    private boolean approved(Cell cell) {
        if (!available(cell)) return false;
        var event = new BlockBreakEvent(cell.block(), player);
        event.setDropItems(false);
        event.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(event);
        var decision739 = BloodGate.Evaporate_approved_decision1.observe(event.isCancelled());
        if (decision739.probe == 2) decision739 = decision739.observe(CastChecks.active(this));
        if (decision739.probe == 3) decision739 = decision739.observe(player.getGameMode() != GameMode.ADVENTURE);
        if (decision739.probe == 4) decision739 = decision739.observe(available(cell));
        return decision739.accept();
    }

    private int planFront(long tick, double limit, int budget) {
        long age = tick != 0 ? getRunningTicks() : 0;
        int queued = 0;
        for (Cell pending : water) {
            frontier[2 * queued] = pending.block().getX();
            frontier[2 * queued + 1] = pending.block().getZ();
            if (++queued == budget) break;
        }
        return BloodRules.finalcoal_front(tick != 0, age, opened, getRunningTicks(), limit, queued, budget,
                spread, center.getBlockX(), center.getBlockZ(), frontier);
    }

    @Override public void progress() {
        var decision740 = BloodGate.Evaporate_progress_decision1.observe(BloodRules.furnace_clock(getRunningTicks(), opened, 0, true) < 0);
        if (decision740.probe == 2) decision740 = decision740.observe(player.getGameMode() == GameMode.ADVENTURE);
        if (decision740.probe == 3) decision740 = decision740.observe(CastChecks.maintain(this, false));
        if (decision740.probe == 4) decision740 = decision740.observe(CastChecks.permitted(this, center));
        if (decision740.accept()) {
            remove();
            return;
        }
        if (spark != null) {
            if (isRemoved()) return;
            // A shallow bank can obscure the field center while leaving the surface exposed.
            Location arrival = center.clone();
            var gate1390 = BloodGate.Evaporate_progress_gate1.observe(available(water.getFirst(), arrival));
            if (gate1390.probe == 2) gate1390 = gate1390.observe(spark.advance(this, arrival));
            if (gate1390.accept()) { remove(); return; }
            if (isRemoved()) return;
            playFirebendingParticles(spark.head(), 4, .08, .08, .08);
            if (!spark.arrived()) return;
            spark = null;
            opened = getRunningTicks();
        }
        int expected = water.size();
        int availableCount = planFront(1, radius, 8);
        double front = frontier[16];
        if (frontier[17] != 0) {
            spread = front;
            ContactFields.publish(this, List.of(center), spread);
            if (isRemoved()) return;
        }
        disperseLifts();
        boolean sound = false;
        for (int i = 0, budget = (int) frontier[18]; i < budget && !water.isEmpty() && !isRemoved(); i++) {
            // A nested protection or block callback can advance or retire the queue.
            var liveBranch409 = BloodGate.Evaporate_progress_branch1.observe(water.size() != expected);
            if (liveBranch409.probe == 2) liveBranch409 = liveBranch409.observe(front != spread);
            if (liveBranch409.accept()) {
                front = spread;
                expected = water.size();
                availableCount = planFront(0, front, budget - i);
            }
            if (availableCount-- == 0) break;
            Cell cell = water.removeFirst();
            expected--;
            if (!(cell.block().equals(center.getBlock()) ? available(cell) : approved(cell))) continue;
            TempBlock layer = new TempBlock(cell.block(), Material.AIR.createBlockData(), this);
            var gate1391 = BloodGate.Evaporate_progress_gate2.observe(isRemoved());
            if (gate1391.probe == 2) gate1391 = gate1391.observe(layer.isExposed());
            if (gate1391.accept()) {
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
        var decision741 = BloodGate.Evaporate_hostileShot_decision1.observe(CastChecks.active(this));
        if (decision741.probe == 2) decision741 = decision741.observe(CastChecks.active(shot));
        if (decision741.probe == 3) decision741 = decision741.observe(point != null);
        if (decision741.probe == 4) decision741 = decision741.observe(point.getWorld() == center.getWorld());
        if (decision741.probe == 5) decision741 = decision741.observe(BloodRules.finalcoal_shot(opened, spread, point.getX(), point.getY(), point.getZ(), center.getX(), center.getY(), center.getZ()));
        if (decision741.probe == 6) decision741 = decision741.observe(CastChecks.permitted(this, point));
        if (decision741.probe == 7) decision741 = decision741.observe(CastChecks.permitted(shot, point));
        if (decision741.probe == 8) decision741 = decision741.observe(Wilds.hostile(this, shot.getPlayer()));
        if (decision741.probe == 9) decision741 = decision741.observe(clear(center, point));
        return decision741.accept();
    }

    /** Source lifts precede the projectile's regular swept-contact phase. */
    private void disperseLifts() {
        if (!Reaction.WATER_INTERCEPTION.enabled()) return;
        int budget = (int) frontier[19];
        for (WaterManipulation shot : getAbilities(WaterManipulation.class)) {
            var liveBranch410 = BloodGate.Evaporate_disperseLifts_branch1.observe(--budget < 0);
            if (liveBranch410.probe == 2) liveBranch410 = liveBranch410.observe(isRemoved());
            if (liveBranch410.accept()) break;
            boolean progressing = shot.isProgressing();
            var decision742 = BloodGate.Evaporate_disperseLifts_decision1.observe(progressing);
            if (decision742.probe == 2) decision742 = decision742.observe(shot.isSettingUp());
            boolean setting = decision742.accept();
            var decision743 = BloodGate.Evaporate_disperseLifts_decision2.observe(setting);
            if (decision743.probe == 2) decision743 = decision743.observe(shot.isDisplacing());
            boolean moving = decision743.accept();
            if (!BloodRules.furnace_shot(true, progressing, setting, moving,
                    setting && !moving && shot.isFalling(), opened, spread, 0)) continue;
            Location point = shot.getLocation();
            if (!hostileShot(shot, point)) continue;
            var event = new AbilityCollisionEvent(new Collision(this, shot, false, true, center.clone(), point.clone()));
            Bukkit.getPluginManager().callEvent(event);
            var outcome = event.getCollision();
            var gate1392 = BloodGate.Evaporate_disperseLifts_gate1.observe(event.isCancelled());
            if (gate1392.probe == 2) gate1392 = gate1392.observe(outcome == null);
            if (gate1392.probe == 3) gate1392 = gate1392.observe(outcome.getAbilityFirst() != this);
            if (gate1392.probe == 4) gate1392 = gate1392.observe(outcome.getAbilitySecond() != shot);
            if (gate1392.probe == 5) gate1392 = gate1392.observe(outcome.isRemovingSecond());
            if (gate1392.probe == 6) gate1392 = gate1392.observe(shot.isSettingUp());
            if (gate1392.probe == 7) gate1392 = gate1392.observe(hostileShot(shot, shot.getLocation()));
            if (gate1392.probe == 8) gate1392 = gate1392.observe(Reaction.WATER_INTERCEPTION.enabled());
            if (gate1392.accept()) continue;
            shot.remove();
            steam(point);
            if (outcome.isRemovingFirst()) remove();
        }
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location contact) {
        var policy = BloodGate.Evaporate_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> reaction == Reaction.WATER_INTERCEPTION;
                case 2 -> ElementalPart.WATER_SHOT.equals(source.elementAt(contact));
                case 3 -> hostileShot(source, contact);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Evaporate.isIgniteAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Evaporate.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Evaporate.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Evaporate.isSneakAbility; }
    @Override public String getName() { return "Evaporate"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Evaporate.getCooldown); }
}
