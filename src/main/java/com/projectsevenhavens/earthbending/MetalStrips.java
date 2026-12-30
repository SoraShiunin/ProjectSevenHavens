package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Travel to the visibly hit body zone or boulder. The magnet can move only those actual recipients. */
public final class MetalStrips extends MetalVolley {
    private final Map<UUID, MetalBands> marks = new LinkedHashMap<>();
    private final Map<EarthSmash, MetalModel> boulders = new LinkedHashMap<>();
    private long nextShot;
    private long lastInput;
    private boolean focusedHold;
    private MetalBands retrieval;
    private long retrieveUntil;
    private boolean arriving;
    private double range;
    private int duration;
    private double markRangeSquared, boulderRangeSquared, blockRadiusLimit;
    private double focusRange, focusRangeSquared, arrivalRadius;
    private int pickupLimit, minimumWear, maximumWear;
    private long focusTicks;

    public MetalStrips(Player player) {
        super(player);
        var decision490 = BloodGate.MetalStrips_MetalStrips_decision1.observe(player.isSneaking());
        if (decision490.probe == 2) decision490 = decision490.observe(player.getCurrentInput().isBackward());
        focusedHold = decision490.accept();
        double[] setup = new double[11];
        duration = BloodRules.finalgauntlet_strip(Wilds.number(this, "range", BloodTuning.Wilds_MetalStrips_Range),
                Wilds.ticks(this, "strip-time", BloodTuning.Wilds_MetalStrips_StripTime), setup);
        range = setup[0];
        markRangeSquared = setup[1];
        boulderRangeSquared = setup[2];
        focusRange = setup[3];
        focusRangeSquared = setup[4];
        focusTicks = (long) setup[5];
        arrivalRadius = setup[6];
        pickupLimit = (int) setup[7];
        blockRadiusLimit = setup[8];
        minimumWear = (int) setup[9];
        maximumWear = (int) setup[10];
        firstShot(this::fire);
    }

    public static void punch(Player player) {
        MetalStrips existing = getAbility(player, MetalStrips.class);
        if (existing == null) new MetalStrips(player);
        else existing.input(existing::fire);
    }

    private boolean fire() {
        if (!BloodRules.ore_ready(false, shots.size(), getRunningTicks(), nextShot)) return false;
        MetalSupply supply = MetalSupply.strip(player, Math.clamp(Wilds.ticks(this, "armor-wear", BloodTuning.Wilds_MetalStrips_ArmorWear), minimumWear, maximumWear));
        var liveBranch355 = BloodGate.MetalStrips_fire_branch1.observe(supply == null);
        if (liveBranch355.probe == 2) liveBranch355 = liveBranch355.observe(CastChecks.active(this));
        if (liveBranch355.accept()) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!launch(List.of(new Strip(eye)), supply, !paid, Wilds.number(this, "shot-cost", BloodTuning.Wilds_MetalStrips_ShotCost))) return false;
        lastInput = getRunningTicks();
        long[] clock = new long[1];
        BloodRules.ore_delay(false, lastInput, Wilds.ticks(this, "shot-cooldown", BloodTuning.Wilds_MetalStrips_ShotCooldown), clock);
        nextShot = clock[0];
        eye.getWorld().playSound(eye, Sound.BLOCK_ANVIL_HIT, .25f, 1.5f);
        return true;
    }

    private final class Strip extends Head {
        private final boolean bindStone;

        Strip(Location eye) {
            super(eye, eye.getDirection(), MetalStrips.this.range,
                    Wilds.number(MetalStrips.this, "speed", BloodTuning.Wilds_MetalStrips_Speed), Material.IRON_BLOCK, 1);
            bindStone = player.isSneaking();
        }

        @Override void draw(Location anchor) {
            if (!model.piece(0, anchor, material, direction, .07, .16, .5)) chips(2);
        }

        @Override boolean eligible(Entity entity) { return MetalStrips.this.eligible(entity); }

        @Override boolean hit(Entity target) {
            MetalBands existing = marks.get(target.getUniqueId());
            var liveBranch356 = BloodGate.MetalStrips_hit_branch1.observe(existing == null);
            if (liveBranch356.probe == 2) liveBranch356 = liveBranch356.observe(BloodTuning.Quota_MetalStrips_marks.admit(marks.size()));
            if (liveBranch356.accept()) return false;
            MetalBands bands = existing == null ? new MetalBands(MetalStrips.this, target) : existing;
            var gate813 = BloodGate.MetalStrips_hit_gate1.observe(bands.add(at, duration));
            if (gate813.probe == 2) gate813 = gate813.observe(live());
            if (gate813.accept()) {
                marks.put(target.getUniqueId(), bands);
                chips(4);
            } else if (existing == null) bands.close();
            return false;
        }

        @Override void blocked(Location point) {
            var effectGate136 = BloodGate.MetalStrips_blocked_effect1.observe(bindStone);
            if (effectGate136.probe == 2) effectGate136 = effectGate136.observe(player.isSneaking());
            if (effectGate136.probe == 3) effectGate136 = effectGate136.observe(BloodTuning.Quota_MetalStrips_boulders.admit(boulders.size()));
            if (effectGate136.accept()) bindBoulder(point);
            chips(4);
        }
    }

    boolean eligible(Entity target) {
        var gate814 = BloodGate.MetalStrips_eligible_gate1.observe(target == player);
        if (gate814.probe == 2) gate814 = gate814.observe(target.getWorld() != player.getWorld());
        if (gate814.probe == 3) gate814 = gate814.observe(target.isValid());
        if (gate814.probe == 4) gate814 = gate814.observe(target.isDead());
        if (gate814.probe == 5) gate814 = gate814.observe(target.hasMetadata("BendingMovementImmunity"));
        if (gate814.probe == 6) gate814 = gate814.observe(target.isInsideVehicle());
        if (gate814.probe == 7) gate814 = gate814.observe(target.getLocation().distanceSquared(player.getLocation()) > markRangeSquared);
        if (gate814.probe == 8) gate814 = gate814.observe(CastChecks.permitted(this, middle(target)));
        if (gate814.accept()) return false;
        if (target instanceof LivingEntity living) return !(living instanceof ArmorStand)
                && !MovementHandler.isStopped(living) && Wilds.hostile(this, living)
                && (!(target instanceof Player) || !Extraction.hasPending(target.getUniqueId()));
        if (target instanceof Item item) {
            var liveBranch357 = BloodGate.MetalStrips_eligible_branch1.observe(TempArmor.isBorrowed(item.getItemStack()));
            if (liveBranch357.probe == 2) liveBranch357 = liveBranch357.observe(item.getPickupDelay() >= pickupLimit);
            if (liveBranch357.probe == 3) liveBranch357 = liveBranch357.observe(item.getOwner() != null);
            if (liveBranch357.probe == 4) liveBranch357 = liveBranch357.observe(item.getOwner().equals(player.getUniqueId()));
            if (liveBranch357.accept()) return false;
        }
        var decision491 = BloodGate.MetalStrips_eligible_decision1.observe(target instanceof Item);
        if (decision491.probe == 2) decision491 = decision491.observe(target instanceof FallingBlock);
        if (decision491.probe == 3) decision491 = decision491.observe(PhysicalObjects.loose(target));
        return decision491.accept();
    }

    private static Location middle(Entity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    /** Only the first obstructing, exposed EarthSmash cell can take a strip. No nearby terrain search. */
    private void bindBoulder(Location point) {
        BoundingBox tip = BoundingBox.of(point.toVector(), getCollisionRadius(), getCollisionRadius(), getCollisionRadius());
        double radius = Math.clamp(Wilds.number(this, "block-radius", BloodTuning.Wilds_MetalStrips_BlockRadius), 0, blockRadiusLimit);
        EarthSmash hit = null;
        for (int x = Location.locToBlock(tip.getMinX()); x <= Location.locToBlock(tip.getMaxX()); x++) {
            for (int y = Location.locToBlock(tip.getMinY()); y <= Location.locToBlock(tip.getMaxY()); y++) {
                for (int z = Location.locToBlock(tip.getMinZ()); z <= Location.locToBlock(tip.getMaxZ()); z++) {
                    Location center = new Location(point.getWorld(), x + .5, y + .5, z + .5);
                    if (!CastChecks.permitted(this, center)) return;
                    var cell = center.getBlock();
                    if (!cell.getCollisionShape().overlaps(tip.clone().shift(-x, -y, -z))) continue;
                    TempBlock layer = TempBlock.get(cell);
                    if (layer == null || !layer.isExposed() || !(layer.getAbility().orElse(null) instanceof EarthSmash smash)
                            || !smash.getAffectedBlocks().contains(layer) || hit != null && hit != smash
                            || point.distanceSquared(center) > radius * radius) return;
                    hit = smash;
                }
            }
        }
        var effectGate137 = BloodGate.MetalStrips_bindBoulder_effect1.observe(hit != null);
        if (effectGate137.probe == 2) effectGate137 = effectGate137.observe(available(hit));
        if (effectGate137.accept()) boulders.computeIfAbsent(hit, ignored -> new MetalModel(this, 4));
    }

    private boolean available(EarthSmash smash) {
        var gate815 = BloodGate.MetalStrips_available_gate1.observe(CastChecks.active(this));
        if (gate815.probe == 2) gate815 = gate815.observe(CastChecks.active(smash));
        if (gate815.probe == 3) gate815 = gate815.observe(smash.getLocation() == null);
        if (gate815.probe == 4) gate815 = gate815.observe(CastChecks.permitted(this, smash.getLocation()));
        if (gate815.probe == 5) gate815 = gate815.observe(smash.getAffectedBlocks().isEmpty());
        if (gate815.probe == 6) gate815 = gate815.observe(smash.getLocation().distanceSquared(player.getEyeLocation()) > boulderRangeSquared);
        if (gate815.probe == 7) gate815 = gate815.observe(smash.getPlayer() != player);
        if (gate815.probe == 8) gate815 = gate815.observe(Wilds.hostile(this, smash.getPlayer()));
        if (gate815.accept()) return false;
        for (TempBlock piece : List.copyOf(smash.getAffectedBlocks())) {
            var gate816 = BloodGate.MetalStrips_available_gate2.observe(CastChecks.permitted(this, piece.getLocation()));
            if (gate816.probe == 2) gate816 = gate816.observe(piece.isExposed());
            if (gate816.probe == 3) gate816 = gate816.observe(piece.getAbility().orElse(null) != smash);
            if (gate816.accept()) return false;
        }
        var decision492 = BloodGate.MetalStrips_available_decision1.observe(isRemoved());
        if (decision492.probe == 2) decision492 = decision492.observe(smash.isRemoved());
        return decision492.accept();
    }

    public void releaseBoulders() {
        if (boulders.isEmpty()) return;
        long release = BloodRules.hardstone_release();
        boulder: for (EarthSmash smash : List.copyOf(boulders.keySet())) {
            MetalModel ring = boulders.remove(smash);
            if (ring == null) continue;
            ring.close();
            Location at = null;
            Material material = null;
            for (long plan = release; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.HARDSTONE_OP_MAINTAIN -> { if (!CastChecks.maintain(this, true)) continue boulder; }
                    case BloodRules.HARDSTONE_OP_AVAILABLE -> { if (!available(smash)) continue boulder; }
                    case BloodRules.HARDSTONE_OP_AUTHORIZE -> {
                        at = smash.getLocation().clone();
                        if (!mayBreak(smash, at)) continue boulder;
                    }
                    case BloodRules.HARDSTONE_OP_POSITION -> { if (!at.equals(smash.getLocation())) continue boulder; }
                    case BloodRules.HARDSTONE_OP_BREAK -> {
                        material = smash.debrisMaterial();
                        smash.remove();
                    }
                    case BloodRules.HARDSTONE_OP_EFFECT -> {
                        if (!BlockSource.loaded(at)) continue boulder;
                        at.getWorld().spawnParticle(Particle.BLOCK, at, 20, .7, .7, .7, 0, Material.STONE.createBlockData());
                        at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .9f, .8f);
                    }
                    case BloodRules.HARDSTONE_OP_DEBRIS -> {
                        var effectGate138 = BloodGate.MetalStrips_releaseBoulders_effect1.observe(isRemoved());
                        if (effectGate138.probe == 2) effectGate138 = effectGate138.observe(AirShield.blocksAttack(this, at));
                        if (effectGate138.accept()) ExplosionDebris.burst(this, at, material);
                    }
                }
            }
        }
    }

    void beginPull() {
        endPull();
        focusedHold = player.getCurrentInput().isBackward();
        var gate817 = BloodGate.MetalStrips_beginPull_gate1.observe(focusedHold);
        if (gate817.probe == 2) gate817 = gate817.observe(CastChecks.maintain(this, true));
        if (gate817.accept()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        double nearest = focusRangeSquared;
        for (MetalBands bands : List.copyOf(marks.values())) {
            var gate818 = BloodGate.MetalStrips_beginPull_gate2.observe(bands.target instanceof Item);
            if (gate818.probe == 2) gate818 = gate818.observe(bands.valid());
            if (gate818.accept()) continue;
            Location center = middle(bands.target);
            var gate819 = BloodGate.MetalStrips_beginPull_gate3.observe(eye.distanceSquared(center) > focusRangeSquared);
            if (gate819.probe == 2) gate819 = gate819.observe(SourceExit.clear(this, eye, center, .04));
            if (gate819.accept()) continue;
            var hit = bands.target.getBoundingBox().expand(.08).rayTrace(eye.toVector(), eye.getDirection(), focusRange);
            if (hit == null) continue;
            double distance = hit.getHitPosition().distanceSquared(eye.toVector());
            if (distance > nearest) continue;
            nearest = distance;
            retrieval = bands;
        }
        retrieveUntil = getRunningTicks() + focusTicks;
    }

    void interruptFocus() {
        // Keep the hold reserved even when it misses or is interrupted. Never switch to the group pull.
        retrieval = null;
        arriving = false;
    }

    void endPull() {
        interruptFocus();
        focusedHold = false;
    }

    private boolean retrieve() {
        MetalBands mark = retrieval;
        var gate820 = BloodGate.MetalStrips_retrieve_gate1.observe(mark == null);
        if (gate820.probe == 2) gate820 = gate820.observe(mark.valid());
        if (gate820.probe == 3) gate820 = gate820.observe(marks.get(mark.target.getUniqueId()) != mark);
        if (gate820.accept()) return false;
        Entity item = mark.target;
        Location start = middle(item), eye = GeneralMethods.getBendingEye(player);
        if (!SourceExit.clear(this, eye, start, .04)) return false;
        Vector approach = middle(player).toVector().subtract(start.toVector());
        double dot = arriving && approach.length() <= arrivalRadius ? item.getVelocity().dot(approach) : 0;
        double[] plan = new double[16];
        int action = BloodRules.ore_retrieve(arriving, dot, approach.getX(), approach.getY(), approach.getZ(),
                arriving ? 0 : getRunningTicks(), retrieveUntil,
                arriving ? 0 : Wilds.number(this, "magnet-speed", BloodTuning.Wilds_MetalStrips_MagnetSpeed), plan);
        if (action == 1) {
            GeneralMethods.trySetVelocity(this, item, new Vector(), (actual, adjusted) ->
                    actual == item && adjusted.lengthSquared() == 0 && retrieval == mark && mark.valid()
                            && CastChecks.canMove(this, item, adjusted));
        }
        if (action != 2) return false;
        Vector unit = new Vector(plan[0], plan[1], plan[2]);
        Location stop = start.clone().add(plan[4], plan[5], plan[6]);
        Vector pull = new Vector(plan[7], plan[8], plan[9]);
        if (!SourceExit.clear(this, start, stop, .05) || !CastChecks.canMove(this, item, pull)
                || !GeneralMethods.trySetVelocity(this, item, pull.clone(), (actual, adjusted) ->
                    actual == item && adjusted.equals(pull) && retrieval == mark && mark.valid()
                    && start.distanceSquared(middle(item)) < MOTION_TOLERANCE_SQ && CastChecks.maintain(this, true)
                    && SourceExit.clear(this, GeneralMethods.getBendingEye(player), start, .04)
                    && CastChecks.canMove(this, item, adjusted)
                    && Stamina.spendAmount(this, Wilds.number(this, "magnet-cost", BloodTuning.Wilds_MetalStrips_MagnetCost)))) return false;
        arriving = plan[3] != 0;
        lastInput = getRunningTicks();
        for (int i = 0; i < (int) plan[10]; i++) {
            Location spark = start.clone().add(unit.clone().multiply(plan[11 + i]));
            spark.getWorld().spawnParticle(Particle.CRIT, spark, 1, .015, .015, .015, .001);
        }
        return true;
    }

    private void magnetize() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        double[] settings = new double[4];
        if (!BloodRules.rocks_magnet(Wilds.number(this, "magnet-range", BloodTuning.Wilds_MetalStrips_MagnetRange), Wilds.number(this, "magnet-radius", BloodTuning.Wilds_MetalStrips_MagnetRadius),
                Wilds.number(this, "magnet-speed", BloodTuning.Wilds_MetalStrips_MagnetSpeed), settings)) return;
        double reach = settings[0];
        double[] motion = new double[3];
        Entity selected = null;
        Location destination = null;
        double nearest = reach * reach;
        double[] distances = new double[2];
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (!bands.valid()) continue;
            Entity target = bands.target;
            Location center = middle(target);
            Vector delta = center.toVector().subtract(eye.toVector());
            var decision493 = BloodGate.MetalStrips_magnetize_decision1.observe(BloodRules.finalgauntlet_target(false, delta.getX(), delta.getY(), delta.getZ(), aim.getX(), aim.getY(), aim.getZ(), nearest, target.getWidth(), distances));
            if (decision493.probe == 2) decision493 = decision493.observe(SourceExit.clear(this, eye, center, .1));
            if (decision493.accept()) continue;
            selected = target;
            destination = center;
            nearest = distances[0];
        }
        if (destination == null) {
            var block = BlockSource.aimed(player, reach);
            destination = block == null ? eye.clone().add(aim.multiply(reach)) : block.getLocation().add(.5, 1.5, .5);
            if (!SourceExit.clear(this, eye, destination, .05)) return;
        }
        for (MetalBands bands : List.copyOf(marks.values())) {
            var gate821 = BloodGate.MetalStrips_magnetize_gate1.observe(bands.valid());
            if (gate821.probe == 2) gate821 = gate821.observe(bands.target == selected);
            if (gate821.accept()) continue;
            Entity target = bands.target;
            Location from = middle(target);
            Vector pull = destination.toVector().subtract(from.toVector());
            var decision494 = BloodGate.MetalStrips_magnetize_decision2.observe(BloodRules.rocks_pull(pull.getX(), pull.getY(), pull.getZ(), settings[1], settings[2], motion));
            if (decision494.probe == 2) decision494 = decision494.observe(SourceExit.clear(this, eye, from, .05));
            if (decision494.probe == 3) decision494 = decision494.observe(SourceExit.clear(this, from, destination, .05));
            if (decision494.accept()) continue;
            pull.setX(motion[0]).setY(motion[1]).setZ(motion[2]);
            if (!CastChecks.canMove(this, target, pull)) continue;
            GeneralMethods.trySetVelocity(this, target, pull, (actual, changed) -> actual == target
                    && changed.lengthSquared() > 0 && changed.lengthSquared() <= settings[3]
                    && bands.valid() && from.distanceSquared(middle(target)) < MOTION_TOLERANCE_SQ
                    && CastChecks.canMove(this, target, changed) && CastChecks.active(this)
                    && Stamina.spendAmount(this, Wilds.number(this, "magnet-cost", BloodTuning.Wilds_MetalStrips_MagnetCost)));
        }
    }

    @Override boolean advance() {
        for (MetalBands bands : List.copyOf(marks.values())) {
            if (bands.valid()) bands.update();
            else if (marks.remove(bands.target.getUniqueId(), bands)) bands.close();
        }
        if (BloodGate.MetalStrips_sneakEdge.observe(player.isSneaking()).accept()) {
            endPull();
            releaseBoulders();
        }
        for (EarthSmash smash : List.copyOf(boulders.keySet())) {
            MetalModel ring = boulders.get(smash);
            if (ring == null) continue;
            if (!available(smash)) {
                boulders.remove(smash);
                ring.close();
            } else {
                Location center = smash.getLocation().getBlock().getLocation().add(.5, .5, .5);
                MetalBands.ring(ring, center, 3.08);
            }
        }
        switch (BloodRules.ore_hold(focusedHold, !focusedHold && player.isSneaking(), marks.size())) {
            case 1 -> {
                var effectGate139 = BloodGate.MetalStrips_advance_effect1.observe(CastChecks.maintain(this, true));
                if (effectGate139.probe == 2) effectGate139 = effectGate139.observe(retrieve());
                if (effectGate139.accept()) interruptFocus();
            }
            case 2 -> {
                if (CastChecks.maintain(this, true)) {
                    magnetize();
                    lastInput = getRunningTicks();
                }
            }
        }
        return BloodRules.rocks_strip_keep(getRunningTicks(), lastInput, shots.size(), marks.size(), boulders.size());
    }

    @Override void finish() {
        for (MetalBands bands : marks.values()) bands.close();
        marks.clear();
        for (MetalModel ring : boulders.values()) ring.close();
        boulders.clear();
        var effectGate140 = BloodGate.MetalStrips_finish_effect1.observe(paid);
        if (effectGate140.probe == 2) effectGate140 = effectGate140.observe(getCooldown() > 0);
        if (effectGate140.accept()) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "MetalStrips"; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.MetalStrips.getCollisionRadius; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.MetalStrips.getCooldown); }
}
