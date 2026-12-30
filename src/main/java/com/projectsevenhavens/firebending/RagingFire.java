package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Existing flames feed independent columns, guided support sparks and one jet acceleration. */
public final class RagingFire extends FlameCast implements ComboAbility, ContactFields.Receiver {
    private static final class Column {
        final Block base;
        final Location center;
        final Material fuel;
        TempBlock layer;
        boolean extended;
        double height;
        double extent, ceiling;
        final double[] plan = new double[56];

        Column(Block base) {
            this.base = base;
            ceiling = base.getY();
            center = base.getLocation().add(.5, .5, .5);
            fuel = base.getType();
            layer = TempBlock.get(base);
        }

        boolean intact() {
            return BlockSource.loaded(center) && base.getType() == fuel && TempBlock.get(base) == layer
                    && (layer == null ? !TempBlock.hasRecoveryRecord(base) : sameFlame(base, layer));
        }

        Location tip() { return center.clone().add(0, height, 0); }

        void release() {
            var effectGate236 = BloodGate.RagingFire_release_effect1.observe(extended);
            if (effectGate236.probe == 2) effectGate236 = effectGate236.observe(layer.isReverted());
            if (effectGate236.accept()) layer.revertBlock();
            extended = false;
        }
    }

    private static final class Spark {
        final Location origin;
        final boolean jet;
        Location point, target;
        Vector heading;
        double travelled;
        final double[] path = new double[6 + 20 * 3];

        Spark(Location origin, Location target, boolean jet) {
            this.origin = point = origin;
            this.target = target;
            this.jet = jet;
            BloodRules.oven_launch(target.getX() - origin.getX(), target.getY() - origin.getY(),
                    target.getZ() - origin.getZ(), path);
            heading = new Vector(path[0], path[1], path[2]);
        }
    }

    private final List<Column> columns = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final List<Location> samples = new ArrayList<>();
    private final double radius, height, growth, damage;
    private final int limit, duration;
    private final double supportRange, supportSpeed, supportDamage, chance;
    private final boolean support;
    private boolean boosted;
    private final int[] field = new int[2];
    private final double[] limits = new double[2];

    public RagingFire(Player player) {
        super(player);
        radius = number("radius", BloodTuning.Rule_RagingFire_number_radius_Default, BloodTuning.Rule_RagingFire_number_radius_Min, BloodTuning.Rule_RagingFire_number_radius_Max);
        int[] budget = new int[1];
        limit = BloodRules.finalburning_capacity(Wilds.ticks(this, "block-limit", BloodTuning.Wilds_RagingFire_BlockLimit), budget);
        height = number("height", BloodTuning.Rule_RagingFire_number_height_Default, BloodTuning.Rule_RagingFire_number_height_Min, budget[0]);
        long lease = BloodRules.finalburning_lease(Wilds.ticks(this, "duration", BloodTuning.Wilds_RagingFire_Duration), budget);
        duration = budget[0];
        growth = number("growth-speed", BloodTuning.Rule_RagingFire_number_growth_speed_Default, BloodTuning.Rule_RagingFire_number_growth_speed_Min, BloodTuning.Rule_RagingFire_number_growth_speed_Max);
        damage = number("damage", BloodTuning.Rule_RagingFire_number_damage_Default, BloodTuning.Rule_RagingFire_number_damage_Min, BloodTuning.Rule_RagingFire_number_damage_Max);
        support = Wilds.flag(this, "support-enabled", BloodTuning.Wilds_RagingFire_SupportEnabled);
        supportRange = number("support-range", BloodTuning.Rule_RagingFire_number_support_range_Default, BloodTuning.Rule_RagingFire_number_support_range_Min, BloodTuning.Rule_RagingFire_number_support_range_Max);
        supportSpeed = number("support-speed", BloodTuning.Rule_RagingFire_number_support_speed_Default, BloodTuning.Rule_RagingFire_number_support_speed_Min, BloodTuning.Rule_RagingFire_number_support_speed_Max);
        supportDamage = number("support-damage", BloodTuning.Rule_RagingFire_number_support_damage_Default, BloodTuning.Rule_RagingFire_number_support_damage_Min, BloodTuning.Rule_RagingFire_number_support_damage_Max);
        chance = number("support-chance", BloodTuning.Rule_RagingFire_number_support_chance_Default, BloodTuning.Rule_RagingFire_number_support_chance_Min, BloodTuning.Rule_RagingFire_number_support_chance_Max);
        if (!begin(false, this::sources)) return;
        // Hold only the caster's own short-lived fire. Never adopt or relight a replaced base.
        for (Column column : columns) {
            if (!column.intact()) continue;
            var source = getFlameSource(column.base);
            var gate1356 = BloodGate.RagingFire_RagingFire_gate1.observe(source == null);
            if (gate1356.probe == 2) gate1356 = gate1356.observe(source.getPlayer() != player);
            if (gate1356.accept()) continue;
            TempBlock held = new TempBlock(column.base, column.base.getBlockData(), lease, this);
            if (held.isExposed()) {
                column.layer = held.surface(ElementalPart.FLAME, null);
                column.extended = true;
            }
        }
        bPlayer.addCooldown(this);
    }

    private boolean sources() {
        Location feet = player.getLocation();
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        if (!columns.isEmpty()) {
            columns.removeIf(c -> !c.intact() || !visible(feet, eye, aim, c.center));
            return !columns.isEmpty();
        }
        Location cell = feet.getBlock().getLocation().add(.5, .5, .5);
        int[] offsets = new int[1 + 256 * 3];
        do {
            int end = BloodRules.torches_cells(radius, cell.getX(), cell.getY(), cell.getZ(),
                    feet.getX(), feet.getY(), feet.getZ(), true, aim.getX(), aim.getY(), aim.getZ(), offsets);
            for (int i = 1; i < end; i += 3) {
                Location point = cell.clone().add(offsets[i], offsets[i + 1], offsets[i + 2]);
                var gate1357 = BloodGate.RagingFire_sources_gate1.observe(BlockSource.loaded(point));
                if (gate1357.probe == 2) gate1357 = gate1357.observe(isFire(point.getBlock()));
                if (gate1357.probe == 3) gate1357 = gate1357.observe(clear(eye, point));
                if (gate1357.accept()) continue;
                Column column = new Column(point.getBlock());
                if (!column.intact()) continue;
                columns.add(column);
                if (columns.size() >= limit) return true;
            }
        } while (offsets[0] >= 0);
        return !columns.isEmpty();
    }

    private boolean visible(Location feet, Location eye, Vector aim, Location point) {
        var decision725 = BloodGate.RagingFire_visible_decision1.observe(point.getWorld() == feet.getWorld());
        if (decision725.probe == 2) decision725 = decision725.observe(BloodRules.oven_cone(radius, point.getX() - feet.getX(), point.getY() - feet.getY(), point.getZ() - feet.getZ(), aim.getX(), aim.getY(), aim.getZ()));
        if (decision725.probe == 3) decision725 = decision725.observe(clear(eye, point));
        return decision725.accept();
    }

    @Override public void progress() {
        int phase = BloodRules.oven_field(CastChecks.maintain(this, false), getRunningTicks(),
                duration, columns.size(), support, field);
        if (phase < 0) {
            remove();
            return;
        }
        ContactFields.forget(this);
        samples.clear();
        Set<UUID> attempted = new HashSet<>();
        for (Column column : List.copyOf(columns)) {
            if (isRemoved()) return;
            var gate1358 = BloodGate.RagingFire_progress_gate1.observe(column.intact());
            if (gate1358.probe == 2) gate1358 = gate1358.observe(permitted(column.center));
            if (gate1358.accept()) {
                columns.remove(column);
                column.release();
                continue;
            }
            grow(column);
            affect(column, attempted);
        }
        if (isRemoved()) return;
        if (columns.isEmpty()) {
            remove();
            return;
        }
        at = columns.getFirst().center;
        ContactFields.publish(this, samples, .87);
        var effectGate237 = BloodGate.RagingFire_progress_effect1.observe(phase == 2);
        if (effectGate237.probe == 2) effectGate237 = effectGate237.observe(isRemoved());
        if (effectGate237.accept()) assist();
    }

    private void grow(Column column) {
        var random = ThreadLocalRandom.current();
        double[] plan = column.plan;
        int bands = BloodRules.finalburning_grow(column.height, height, growth, column.base.getY(), plan);
        column.height = plan[0];
        column.extent = plan[20];
        column.ceiling = plan[38];
        for (int i = 0; i < bands; i++) {
            Location point = column.center.clone().add(0, i, 0);
            var gate1359 = BloodGate.RagingFire_grow_gate1.observe(open(point));
            if (gate1359.probe == 2) gate1359 = gate1359.observe(i > 0);
            if (gate1359.probe == 3) gate1359 = gate1359.observe(point.getBlock().getType().isAir());
            if (gate1359.probe == 4) gate1359 = gate1359.observe(isFire(point.getBlock()));
            if (gate1359.accept()) {
                column.height = plan[3 + i];
                column.extent = plan[21 + i];
                column.ceiling = plan[39 + i];
                break;
            }
            if (i > plan[1]) break;
            if (reactAt(point, ElementalPart.FLAME)) return;
            samples.add(point);
            playFirebendingParticles(point, 1, .16, .15, .16, .012);
            var effectGate238 = BloodGate.RagingFire_grow_effect1.observe(i == 0);
            if (effectGate238.probe == 2) effectGate238 = effectGate238.observe(random.nextDouble() < plan[2]);
            if (effectGate238.accept()) point.getWorld().spawnParticle(
                    getFireType() == Material.SOUL_FIRE ? Particle.WARPED_SPORE : Particle.CRIMSON_SPORE,
                    point, 1, 0, 0, 0);
        }
    }

    private void affect(Column column, Set<UUID> attempted) {
        var gate1360 = BloodGate.RagingFire_affect_gate1.observe(isRemoved());
        if (gate1360.probe == 2) gate1360 = gate1360.observe(column.intact());
        if (gate1360.accept()) return;
        BoundingBox bounds = BoundingBox.of(column.base).expandDirectional(0, column.extent, 0);
        double[] axis = new double[1];
        candidates: for (var entity : column.center.getWorld().getNearbyEntities(bounds)) {
            var gate1361 = BloodGate.RagingFire_affect_gate2.observe(isRemoved());
            if (gate1361.probe == 2) gate1361 = gate1361.observe(attempted.size() >= field[0]);
            if (gate1361.accept()) return;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch489 = BloodGate.RagingFire_affect_branch1.observe(target == player);
            if (liveBranch489.probe == 2) liveBranch489 = liveBranch489.observe(attempted.contains(target.getUniqueId()));
            if (liveBranch489.accept()) continue;
            double center = target.getBoundingBox().getCenterY();
            double bottom = column.center.getY(), top = column.tip().getY();
            Location contact = column.center.clone();
            BoundingBox body = target.getBoundingBox();
            int steps = BloodRules.heatwave_field(true, center, bottom, top,
                    body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(),
                    bounds.getMinX(), bounds.getMinY(), bounds.getMinZ(), bounds.getMaxX(), bounds.getMaxY(), bounds.getMaxZ(), axis);
            for (; steps != 0; steps >>>= 4) {
                switch (steps & 15) {
                    case BloodRules.HEATWAVE_OP_REACH -> {
                        contact.setY(axis[0]);
                        if (!reachable(contact, target)) continue candidates;
                    }
                    case BloodRules.HEATWAVE_OP_CLAIM -> attempted.add(target.getUniqueId());
                    case BloodRules.HEATWAVE_OP_DAMAGE -> DamageHandler.damageEntityConfirmed(target, damage, this);
                }
            }
        }
    }

    private Location blastTarget() {
        for (FireBlast blast : getAbilities(player, FireBlast.class)) {
            var gate1362 = BloodGate.RagingFire_blastTarget_gate1.observe(blast.isFireBurst());
            if (gate1362.probe == 2) gate1362 = gate1362.observe(CastChecks.active(blast));
            if (gate1362.accept()) continue;
            Location point = blast.getLocation();
            if (point != null && point.getWorld() == player.getWorld() && BlockSource.loaded(point)) return point.clone();
        }
        return null;
    }

    private void assist() {
        Location blast = blastTarget();
        FireJet jet = getAbility(player, FireJet.class);
        Location rider = jet != null && jet.isFlying() ? player.getLocation().add(0, player.getHeight() / 2, 0) : null;
        int choice = BloodRules.oven_support(blast != null, blast == null ? 0 : ThreadLocalRandom.current().nextDouble(),
                chance, boosted, rider != null, sparks.size(), field[1], columns.size(), supportRange, limits);
        if (choice == 1) {
            spawn(blast, false);
        } else {
            var liveBranch490 = BloodGate.RagingFire_assist_branch1.observe(choice == 2);
            if (liveBranch490.probe == 2) liveBranch490 = liveBranch490.observe(spawn(rider, true));
            if (liveBranch490.accept()) {
            double[] boost = new double[1];
            long[] clock = new long[1];
            long extraMillis = BloodRules.oven_jet(jet.getSpeed(), number("jet-speed", BloodTuning.Rule_RagingFire_number_jet_speed_Default, BloodTuning.Rule_RagingFire_number_jet_speed_Min, BloodTuning.Rule_RagingFire_number_jet_speed_Max),
                    Wilds.ticks(this, "jet-duration", BloodTuning.Wilds_RagingFire_JetDuration), boost);
            var decision726 = BloodGate.RagingFire_assist_decision1.observe(FireJet.canTravel(jet, player, GeneralMethods.getBendingEye(player).getDirection().multiply(boost[0])));
            if (decision726.probe == 2) decision726 = decision726.observe(jet.isFlying());
            boolean valid = decision726.accept();
            boolean stopped = isRemoved();
            int apply = BloodRules.oven_boost(valid, stopped, valid && !stopped ? jet.getSpeed() : 0,
                    valid && !stopped ? jet.getDuration() : 0, extraMillis, boost, clock);
            if (apply > 0) {
                jet.setSpeed(boost[0]);
                if (apply == 2) jet.setDuration(clock[0]);
                boosted = true;
            } else if (apply < 0) sparks.removeLast();
        }
        }
        for (var it = sparks.iterator(); it.hasNext();) {
            Spark spark = it.next();
            Location live = spark.jet ? rider : blast;
            if (live != null) spark.target = live;
            boolean keep = advance(spark);
            if (isRemoved()) return;
            if (!keep) it.remove();
        }
    }

    private boolean spawn(Location target, boolean jet) {
        int n = ThreadLocalRandom.current().nextInt(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get((n + i) % columns.size());
            Location point = column.tip();
            double d = point.distanceSquared(target);
            var gate1363 = BloodGate.RagingFire_spawn_gate1.observe(d < limits[0]);
            if (gate1363.probe == 2) gate1363 = gate1363.observe(d > limits[1]);
            if (gate1363.probe == 3) gate1363 = gate1363.observe(column.intact());
            if (gate1363.probe == 4) gate1363 = gate1363.observe(clear(point, target));
            if (gate1363.accept()) continue;
            sparks.add(new Spark(point, target, jet));
            return true;
        }
        return false;
    }

    private boolean advance(Spark spark) {
        double[] path = spark.path;
        if (spark.point.getWorld() == null || spark.point.getWorld() != spark.origin.getWorld()) spark.point.distanceSquared(spark.origin);
        int count = BloodRules.finalburning_spark(supportSpeed, spark.travelled,
                spark.origin.getX(), spark.origin.getY(), spark.origin.getZ(),
                spark.point.getX(), spark.point.getY(), spark.point.getZ(),
                spark.target.getX(), spark.target.getY(), spark.target.getZ(),
                spark.heading.getX(), spark.heading.getY(), spark.heading.getZ(), path);
        if (count == 0) return false;
        spark.heading.setX(path[2]).setY(path[3]).setZ(path[4]);
        Location start = spark.point;
        for (int i = 0; i < count; i++) {
            Location next = spark.point.clone();
            next.setX(path[6 + 3*i]);
            next.setY(path[7 + 3*i]);
            next.setZ(path[8 + 3*i]);
            if (step(spark.point, next, ElementalPart.FIRE_SHOT) != Step.OPEN) return false;
            spark.point = next;
        }
        spark.travelled = path[0];
        playFirebendingParticles(spark.point, 3, .24, .24, .24);
        for (var entity : ProjectileContact.between(this, start, spark.point, .4)) {
            if (!(entity instanceof LivingEntity target) || !reachable(spark.point, target)) continue;
            DamageHandler.damageEntityConfirmed(target, supportDamage, this);
            return false;
        }
        return spark.point.distanceSquared(spark.target) > path[5];
    }

    private Column columnAt(Location where) {
        for (Column c : columns)
            {
                var liveBranch491 = BloodGate.RagingFire_columnAt_branch1.observe(where.getBlockX() == c.base.getX());
                if (liveBranch491.probe == 2) liveBranch491 = liveBranch491.observe(where.getBlockZ() == c.base.getZ());
                if (liveBranch491.probe == 3) liveBranch491 = liveBranch491.observe(where.getBlockY() >= c.base.getY());
                if (liveBranch491.probe == 4) liveBranch491 = liveBranch491.observe(where.getBlockY() <= c.ceiling);
                if (liveBranch491.probe == 5) liveBranch491 = liveBranch491.observe(c.intact());
                if (liveBranch491.probe == 6) liveBranch491 = liveBranch491.observe(permitted(c.center));
                if (liveBranch491.accept()) return c;
            }
        return null;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var decision727 = BloodGate.RagingFire_accepts_decision1.observe(BloodRules.fury_reaction(reaction == Reaction.FIRE_ABSORPTION, reaction == Reaction.WATER_EXTINGUISHES_FIRE, reaction == Reaction.AIR_EXTINGUISHES_FIRE) != 0);
        if (decision727.probe == 2) decision727 = decision727.observe(columnAt(where) != null);
        return decision727.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        Column c = columnAt(where);
        var gate1364 = BloodGate.RagingFire_receive_gate1.observe(c == null);
        if (gate1364.probe == 2) gate1364 = gate1364.observe(CastChecks.permitted(source, c.center));
        if (gate1364.probe == 3) gate1364 = gate1364.observe(c.intact());
        if (gate1364.probe == 4) gate1364 = gate1364.observe(TerrainReactions.consumeFlame(source, c.base, reaction));
        if (gate1364.accept()) return false;
        columns.remove(c);
        samples.removeIf(sample -> sample.getBlockX() == c.base.getX() && sample.getBlockZ() == c.base.getZ());
        if (columns.isEmpty()) remove();
        else ContactFields.publish(this, samples, .87);
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        for (Column c : columns) c.release();
        columns.clear();
        samples.clear();
        sparks.clear();
    }

    @Override public String getName() { return "RagingFire"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.RagingFire.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.RagingFire.isSneakAbility; }
    @Override public List<Location> getLocations() { return samples.stream().map(Location::clone).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
    @Override public Object createNewComboInstance(Player player) { return new RagingFire(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
