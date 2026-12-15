package com.projectsevenhavens.firebending;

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

        Column(Block base) {
            this.base = base;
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
            if (extended && !layer.isReverted()) layer.revertBlock();
            extended = false;
        }
    }

    private static final class Spark {
        final Location origin;
        final boolean jet;
        Location point, target;
        Vector heading;
        double travelled;

        Spark(Location origin, Location target, boolean jet) {
            this.origin = point = origin;
            this.target = target;
            this.jet = jet;
            heading = target.toVector().subtract(origin.toVector()).normalize();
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

    public RagingFire(Player player) {
        super(player);
        radius = number("radius", 10, .1, 24);
        limit = Math.clamp(Wilds.ticks(this, "block-limit", 12), 1, 64);
        height = number("height", 6, 0, Math.min(16, 576 / limit - 1));
        duration = Math.clamp(Wilds.ticks(this, "duration", 200), 1, 2400);
        growth = number("growth-speed", .4, .01, 3);
        damage = number("damage", 3, 0, 1000);
        support = Wilds.flag(this, "support-enabled", true);
        supportRange = number("support-range", 15, 0, 48);
        supportSpeed = number("support-speed", .75, .05, 4);
        supportDamage = number("support-damage", 2, 0, 1000);
        chance = number("support-chance", .1, 0, 1);
        if (!begin(false, this::sources)) return;
        // Hold only the caster's own short-lived fire. Never adopt or relight a replaced base.
        for (Column column : columns) {
            if (!column.intact()) continue;
            var source = getFlameSource(column.base);
            if (source == null || source.getPlayer() != player) continue;
            TempBlock held = new TempBlock(column.base, column.base.getBlockData(), duration * 50L, this);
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
        int r = (int) Math.ceil(radius);
        Location cell = feet.getBlock().getLocation().add(.5, .5, .5);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -r; y <= r; y++) {
            if (x*x + y*y + z*z > radius * radius) continue;
            Location point = cell.clone().add(x, y, z);
            if (!BlockSource.loaded(point) || !isFire(point.getBlock()) || !visible(feet, eye, aim, point)) continue;
            Column column = new Column(point.getBlock());
            if (!column.intact()) continue;
            columns.add(column);
            if (columns.size() >= limit) return true;
        }
        return !columns.isEmpty();
    }

    private boolean visible(Location feet, Location eye, Vector aim, Location point) {
        Vector delta = point.toVector().subtract(feet.toVector());
        return point.getWorld() == feet.getWorld() && delta.lengthSquared() <= (radius + 1) * (radius + 1)
                && delta.dot(aim) >= .5 * delta.length() && clear(eye, point);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || getRunningTicks() > duration) {
            remove();
            return;
        }
        ContactFields.forget(this);
        samples.clear();
        Set<UUID> attempted = new HashSet<>();
        for (Column column : List.copyOf(columns)) {
            if (isRemoved()) return;
            if (!column.intact() || !permitted(column.center)) {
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
        if (support && !isRemoved()) assist();
    }

    private void grow(Column column) {
        var random = ThreadLocalRandom.current();
        column.height = Math.min(height, column.height + growth);
        for (int i = 0; i <= Math.ceil(column.height); i++) {
            Location point = column.center.clone().add(0, i, 0);
            if (!open(point) || i > 0 && !point.getBlock().getType().isAir() && !isFire(point.getBlock())) {
                column.height = Math.max(0, i - 1);
                break;
            }
            if (i > column.height) break;
            if (reactAt(point, ElementalPart.FLAME)) return;
            samples.add(point);
            playFirebendingParticles(point, 1, .16, .15, .16, .012);
            if (i == 0 && random.nextDouble() < .7) point.getWorld().spawnParticle(
                    getFireType() == Material.SOUL_FIRE ? Particle.WARPED_SPORE : Particle.CRIMSON_SPORE,
                    point, 1, 0, 0, 0);
        }
    }

    private void affect(Column column, Set<UUID> attempted) {
        if (isRemoved() || !column.intact()) return;
        BoundingBox bounds = BoundingBox.of(column.base).expandDirectional(0, Math.floor(column.height), 0);
        for (var entity : column.center.getWorld().getNearbyEntities(bounds)) {
            if (isRemoved() || attempted.size() >= 128) return;
            if (!(entity instanceof LivingEntity target) || target == player || attempted.contains(target.getUniqueId())) continue;
            double y = Math.clamp(target.getBoundingBox().getCenterY(), column.center.getY(), column.tip().getY());
            Location contact = column.center.clone();
            contact.setY(y);
            if (!target.getBoundingBox().overlaps(bounds) || !reachable(contact, target)) continue;
            attempted.add(target.getUniqueId());
            DamageHandler.damageEntityConfirmed(target, damage, this);
        }
    }

    private Location blastTarget() {
        for (FireBlast blast : getAbilities(player, FireBlast.class)) {
            if (blast.isFireBurst() || !CastChecks.active(blast)) continue;
            Location point = blast.getLocation();
            if (point != null && point.getWorld() == player.getWorld() && BlockSource.loaded(point)) return point.clone();
        }
        return null;
    }

    private void assist() {
        Location blast = blastTarget();
        FireJet jet = getAbility(player, FireJet.class);
        Location rider = jet != null && jet.isFlying() ? player.getLocation().add(0, player.getHeight() / 2, 0) : null;
        if (blast != null && ThreadLocalRandom.current().nextDouble() < chance) {
            spawn(blast, false);
        } else if (!boosted && rider != null && spawn(rider, true)) {
            double speed = Math.clamp(jet.getSpeed() + number("jet-speed", .1, 0, 3), 0, 3);
            long extraMillis = 50L * Math.min(1200, Wilds.ticks(this, "jet-duration", 60));
            if (FireJet.canTravel(jet, player, GeneralMethods.getBendingEye(player).getDirection().multiply(speed))
                    && jet.isFlying() && !isRemoved()) {
                jet.setSpeed(Math.max(speed, jet.getSpeed()));
                if (jet.getDuration() < 120000) jet.setDuration(Math.min(120000, jet.getDuration() + extraMillis));
                boosted = true;
            } else if (!isRemoved()) sparks.removeLast();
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
        if (sparks.size() >= 32 || columns.isEmpty()) return false;
        int n = ThreadLocalRandom.current().nextInt(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get((n + i) % columns.size());
            Location point = column.tip();
            double d = point.distanceSquared(target);
            if (d < .00001 || d > supportRange * supportRange || !column.intact() || !clear(point, target)) continue;
            sparks.add(new Spark(point, target, jet));
            return true;
        }
        return false;
    }

    private boolean advance(Spark spark) {
        Vector toward = spark.target.toVector().subtract(spark.point.toVector());
        if (toward.lengthSquared() < .01 || spark.travelled > 30 || spark.point.distanceSquared(spark.origin) > 400) return false;
        double distance = Math.min(supportSpeed, toward.length());
        spark.heading.multiply(.75).add(toward.normalize().multiply(.25)).normalize();
        int count = Math.max(1, (int) Math.ceil(distance / .2));
        Vector stride = spark.heading.clone().multiply(distance / count);
        Location start = spark.point;
        for (int i = 0; i < count; i++) {
            Location next = spark.point.clone().add(stride);
            if (step(spark.point, next, ElementalPart.FIRE_SHOT) != Step.OPEN) return false;
            spark.point = next;
        }
        spark.travelled += distance;
        playFirebendingParticles(spark.point, 3, .24, .24, .24);
        for (var entity : ProjectileContact.between(this, start, spark.point, .4)) {
            if (!(entity instanceof LivingEntity target) || !reachable(spark.point, target)) continue;
            DamageHandler.damageEntityConfirmed(target, supportDamage, this);
            return false;
        }
        return spark.point.distanceSquared(spark.target) > .01;
    }

    private Column columnAt(Location where) {
        for (Column c : columns)
            if (where.getBlockX() == c.base.getX() && where.getBlockZ() == c.base.getZ()
                    && where.getBlockY() >= c.base.getY() && where.getBlockY() <= c.base.getY() + c.height
                    && c.intact() && permitted(c.center)) return c;
        return null;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return (reaction == Reaction.FIRE_ABSORPTION || reaction == Reaction.WATER_EXTINGUISHES_FIRE
                || reaction == Reaction.AIR_EXTINGUISHES_FIRE) && columnAt(where) != null;
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        Column c = columnAt(where);
        if (c == null || !CastChecks.permitted(source, c.center) || !c.intact()
                || !TerrainReactions.consumeFlame(source, c.base, reaction)) return false;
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
    @Override public long getCooldown() { return Wilds.cooldown(this, 10000); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public List<Location> getLocations() { return samples.stream().map(Location::clone).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
    @Override public Object createNewComboInstance(Player player) { return new RagingFire(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
