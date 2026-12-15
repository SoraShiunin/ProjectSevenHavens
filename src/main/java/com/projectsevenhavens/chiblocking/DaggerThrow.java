package com.projectsevenhavens.chiblocking;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.DaggersAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;

/** A paid volley of native arrow bodies. Each launch keeps its own mode and ammunition effects. */
public final class DaggerThrow extends DaggersAbility {
    private static final String HEAD = "psh_dagger";
    private static final double HALF_WIDTH = .25;
    private static final Map<UUID, Kind> TYPES = new HashMap<>();
    private static final Map<UUID, Shot> FLIGHT = new HashMap<>();

    private enum Kind {
        NORMAL("Normal", 0xffff66), POISON("Poisonous", 0x29a329), EXPLOSIVE("Explosive", 0xcc0000),
        FIELD("ForceField", 0x9999ff), ELECTRO("Electro", 0x0073e6);

        final String label;
        final Particle.DustOptions dust;

        Kind(String label, int rgb) {
            this.label = label;
            dust = new Particle.DustOptions(Color.fromRGB(rgb), .9f);
        }

        void trace(Location at) {
            if (BlockSource.loaded(at)) at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
        }
    }

    private record Hold(LivingEntity victim, FootRestraint lease, long expires) { }
    private final Map<UUID, Integer> hits = new HashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Cloud> clouds = new ArrayList<>();
    private final List<Hold> holds = new ArrayList<>();
    private int used;
    private long last, next;
    private boolean busy, cooling, closing;

    private static Kind selected(Player player) {
        return TYPES.getOrDefault(player.getUniqueId(), Kind.NORMAL);
    }

    static void cycle(Player player) {
        var profile = BendingPlayer.getBendingPlayer(player);
        var ability = getAbility(DaggerThrow.class);
        if (profile == null || ability == null || !profile.canBendIgnoreCooldowns(ability)) return;
        Kind type = Kind.values()[(selected(player).ordinal() + 1) % Kind.values().length];
        TYPES.put(player.getUniqueId(), type);
        ChatUtil.discardInput(player);
        ChatUtil.sendActionBar(UiColors.hint(ability.getElement().getColor(), "Daggers", UiColors.TITLE, type.label), player);
    }

    static void forget(Player player) { TYPES.remove(player.getUniqueId()); }
    static void clearModes() { TYPES.clear(); }

    @Override public String getMovePreviewWithoutCooldownTimer(Player player, boolean forceCooldown) {
        return super.getMovePreviewWithoutCooldownTimer(player, forceCooldown) + UiColors.DOT + UiColors.TITLE + selected(player).label;
    }

    public static void punch(Player player) {
        for (DaggerThrow volley : getAbilities(player, DaggerThrow.class)) {
            if (!volley.cooling) {
                volley.launch();
                return;
            }
        }
        new DaggerThrow(player);
    }

    public DaggerThrow(Player player) {
        super(player);
        if (getAbilities(player, DaggerThrow.class).stream().noneMatch(volley -> !volley.cooling))
            ToolsInputs.openVolley(this, this::launch);
    }

    private boolean expired() {
        return used > 0 && getRunningTicks() - last > Math.min(1200, Wilds.ticks(this, "threshold", 10));
    }

    private void launch() {
        if (busy || closing || isRemoved() || cooling || expired() || used > 0 && getRunningTicks() < next
                || FLIGHT.size() >= 256 || FLIGHT.values().stream().filter(shot -> shot.arrow.getShooter() == player).count() >= 16
                || used >= Math.clamp(Wilds.ticks(this, "shots", 5), 1, 12)) return;
        busy = true;
        Arrow arrow = null;
        try {
            var inventory = player.getInventory();
            int slot = inventory.getHeldItemSlot();
            DaggerAmmo ammo = DaggerAmmo.find(inventory);
            if (ammo == null) {
                ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Carry an arrow to throw"), player);
                return;
            }
            Location eye = GeneralMethods.getBendingEye(player);
            if (!CastChecks.permitted(this, eye) || !GeneralMethods.projectileClear(eye.getWorld(), eye.toVector(), .03)) return;
            Kind kind = selected(player);
            if (used == 0) start(false);
            if (!CastChecks.active(this) || !bPlayer.canBend(this) || !ammo.matches(inventory)) return;
            double speed = Math.clamp(Wilds.number(this, "speed", 1.5), .1, 5);
            Vector direction = eye.getDirection();
            var target = ChiContact.aimed(player, Math.min(20, speed * 4), this::opponent);
            if (target != null) {
                Vector aim = target.getLocation().add(0, Math.min(1, target.getHeight() / 2), 0).toVector().subtract(eye.toVector());
                if (aim.lengthSquared() > .001 && aim.dot(direction) > 0) direction = aim.normalize();
            }
            Vector velocity = direction.multiply(speed);
            arrow = eye.getWorld().spawn(eye, Arrow.class, body -> {
                body.addScoreboardTag(HEAD);
                body.setShooter(player);
                body.setCritical(false);
                body.setDamage(0);
                body.setGravity(kind != Kind.FIELD);
                body.setInvulnerable(true);
                body.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                body.setPersistent(false);
                body.setSilent(true);
                body.setVelocity(velocity);
            });
            Shot shot = new Shot(arrow, eye, kind, ammo.effects());
            // Launch vetoes, changes to the chosen slot and a moved caster all precede both debits.
            if (!CastChecks.active(this) || !bPlayer.canBend(this) || !CastChecks.permitted(this, eye)
                    || !CastChecks.bound(this, slot + 1) || slot != inventory.getHeldItemSlot() || player.getWorld() != eye.getWorld()
                    || player.getEyeLocation().distanceSquared(eye) > .0001 || !shot.valid() || !ammo.matches(inventory)
                    || arrow.getLocation().distanceSquared(eye) > .0001 || arrow.getVelocity().distanceSquared(velocity) > .0001
                    || used == 0 && !Stamina.spend(this, false)) return;
            ammo.consume(inventory);
            PhysicalObjects.manage(arrow);
            shots.add(shot);
            FLIGHT.put(arrow.getUniqueId(), shot);
            arrow = null;
            used++;
            last = getRunningTicks();
            next = last + Math.max(1, Wilds.ticks(this, "shot-interval", 2));
            if (used == 1) ChatUtil.castStarted(this);
            eye.getWorld().playSound(eye, Sound.ITEM_TRIDENT_THROW, .7f, 1.3f);
        } finally {
            if (arrow != null) arrow.remove();
            busy = false;
            if (used == 0 && isStarted()) remove();
        }
    }

    static boolean head(Entity entity) {
        return entity instanceof Arrow && entity.getScoreboardTags().contains(HEAD);
    }

    static void hit(ProjectileHitEvent event) {
        Shot shot = FLIGHT.get(event.getEntity().getUniqueId());
        if (shot == null || shot.arrow != event.getEntity() || shot.closed || shot.resolving) return;
        try {
            if (!event.isCancelled() && shot.valid()) shot.impact(event);
        } finally {
            shot.close();
        }
    }

    private boolean opponent(LivingEntity target) {
        return !(target instanceof ArmorStand) && !closing && Wilds.hostile(this, target) && CastChecks.active(this);
    }

    private static Location middle(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    private boolean exposed(Location from, LivingEntity target) {
        Location to = middle(target);
        if (!SourceExit.clear(this, from, to, .01)) return false;
        Vector ray = to.toVector().subtract(from.toVector());
        double distance = ray.length();
        return distance < .001 || BlockSource.clearAim(from, ray.normalize(), distance, null);
    }

    private List<LivingEntity> targets(Location at, double radius) {
        if (!CastChecks.permitted(this, at)) return List.of();
        return at.getWorld().getNearbyEntities(at, radius, radius, radius).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(target -> ProjectileContact.overlapsSphere(at, radius, target.getBoundingBox())
                        && opponent(target) && exposed(at, target))
                .sorted(Comparator.comparingDouble(target -> middle(target).distanceSquared(at))).limit(32).toList();
    }

    private final class Shot {
        final Arrow arrow;
        final Location origin;
        final Kind kind;
        final List<PotionEffect> effects;
        final long born = getRunningTicks();
        final double range = Math.clamp(Wilds.number(DaggerThrow.this, "range", 80), 1, 80);
        Location previous;
        boolean closed, resolving;

        Shot(Arrow arrow, Location eye, Kind kind, List<PotionEffect> effects) {
            this.arrow = arrow;
            this.origin = eye;
            this.previous = eye;
            this.kind = kind;
            this.effects = effects;
        }

        boolean valid() {
            return !closed && !closing && head(arrow) && arrow.isValid() && !arrow.isDead()
                    && arrow.getWorld() == origin.getWorld() && arrow.getShooter() == player
                    && arrow.getPickupStatus() == AbstractArrow.PickupStatus.DISALLOWED;
        }

        private boolean inBounds(Location at) {
            return at.getWorld() == origin.getWorld() && at.distanceSquared(origin) <= range * range
                    && at.distanceSquared(previous) <= 64 && CastChecks.permitted(DaggerThrow.this, at);
        }

        private boolean flight(Location at) {
            if (!inBounds(at)) return false;
            Vector motion = at.toVector().subtract(previous.toVector());
            if (!AirMovementRoute.permitted(DaggerThrow.this, previous, motion)) return false;
            if (motion.lengthSquared() > .0001 && !SourceExit.clear(DaggerThrow.this, previous, at, .005)) return false;
            return !reactAlong(previous, motion) && valid();
        }

        boolean tick() {
            long age = getRunningTicks() - born;
            if (!valid() || arrow.isInBlock() || age > 100
                    || kind == Kind.FIELD && age > Wilds.ticks(DaggerThrow.this, "field-duration", 20)) return false;
            Location at = arrow.getLocation();
            if (!flight(at)) return false;
            if (kind == Kind.FIELD) field(at, at.toVector().subtract(previous.toVector()), age);
            else kind.trace(at);
            previous = at;
            return valid();
        }

        void impact(ProjectileHitEvent event) {
            resolving = true;
            if (busy || !CastChecks.maintain(DaggerThrow.this, false) || !valid()) return;
            Location start = arrow.getLocation();
            Vector step = arrow.getVelocity();
            if (!Double.isFinite(step.lengthSquared()) || step.lengthSquared() > 36) return;
            if (event.getHitBlock() != null && event.getHitEntity() == null) {
                impactBlock(event, start, step);
                return;
            }
            if (!flight(start)) return;
            previous = start;
            if (event.getHitEntity() instanceof LivingEntity victim && opponent(victim)) {
                // Spigot reports impact while the body can still be at the start of this tick's flight.
                double entry = ProjectileContact.entryDistanceSquared(start, start.clone().add(step), HALF_WIDTH, victim.getBoundingBox());
                if (!Double.isFinite(entry)) return;
                Location point = start.clone();
                if (entry > 0) point.add(step.normalize().multiply(Math.sqrt(entry)));
                if (!flight(point) || !exposed(point, victim)) return;
                strike(victim);
            }
        }

        private void impactBlock(ProjectileHitEvent event, Location reported, Vector step) {
            var cell = event.getHitBlock();
            if (step.lengthSquared() <= .0001 || !inBounds(reported)
                    || !CastChecks.permitted(DaggerThrow.this, cell.getLocation())) return;
            // Spigot 26.3 moves the arrow onto the face before the event. Trace from the last
            // clear position so the clearance sweep never treats that face as an obstruction.
            double traveled = previous.distance(reported);
            boolean atStart = traveled < 1e-6;
            if (traveled > step.length() + .01) return;
            var hit = origin.getWorld().rayTraceBlocks(previous, step.clone().normalize(),
                    (atStart ? step.length() : traveled) + .01, FluidCollisionMode.NEVER, true);
            if (hit == null || !cell.equals(hit.getHitBlock()) || hit.getHitBlockFace() == null
                    || event.getHitBlockFace() != null && event.getHitBlockFace() != hit.getHitBlockFace()) return;
            Location point = hit.getHitPosition().toLocation(origin.getWorld());
            if (!inBounds(point) || !atStart && point.distanceSquared(reported) > .0001) return;
            point.add(hit.getHitBlockFace().getDirection().multiply(.03));
            if (!flight(point)) return;
            if (kind == Kind.POISON) clouds.add(new Cloud(point));
            else if (kind == Kind.EXPLOSIVE) explode(point, cell.getLocation().add(.5, .5, .5));
        }

        private void strike(LivingEntity victim) {
            int count = hits.getOrDefault(victim.getUniqueId(), 0);
            Location impact = victim.getLocation();
            if (count >= Math.clamp(Wilds.ticks(DaggerThrow.this, "maximum-hits", 5), 1, 12)
                    || !valid() || !opponent(victim)
                    || !DamageHandler.rapidDamage(victim, Wilds.number(DaggerThrow.this, "damage", 2), DaggerThrow.this)) return;
            hits.put(victim.getUniqueId(), count + 1);
            if (kind == Kind.EXPLOSIVE && victim.isDead()) {
                explode(impact.clone().add(0, .05, 0), impact);
                return;
            }
            for (PotionEffect effect : effects) {
                if (!opponent(victim)) return;
                victim.addPotionEffect(effect);
            }
            if (!opponent(victim)) return;
            if (victim instanceof Player target) {
                AirSpout air = getAbility(target, AirSpout.class);
                if (air != null) air.remove();
                WaterSpout water = getAbility(target, WaterSpout.class);
                if (water != null && opponent(victim)) water.remove();
            }
            if (!opponent(victim)) return;
            switch (kind) {
                case POISON -> poison(victim, false);
                case EXPLOSIVE -> explode(impact.clone().add(0, .05, 0), impact);
                case ELECTRO -> chain(victim);
                default -> { }
            }
        }

        void close() {
            if (closed) return;
            closed = true;
            FLIGHT.remove(arrow.getUniqueId(), this);
            PhysicalObjects.release(arrow);
            arrow.remove();
        }
    }

    private void poison(LivingEntity target, boolean burst) {
        if (!opponent(target)) return;
        int duration = Math.clamp(Wilds.ticks(this, "poison-duration", 60) / (burst ? 2 : 1), 1, 400);
        target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, duration,
                Math.clamp(Wilds.ticks(this, "poison-level", 0), 0, 3), false, false, true));
    }

    private final class Cloud {
        final Location center;
        final long born = getRunningTicks();
        final java.util.Set<UUID> affected = new HashSet<>();

        Cloud(Location center) {
            this.center = center;
        }

        boolean tick() {
            double radius = getRunningTicks() - born + 1;
            if (radius >= Math.clamp(Wilds.number(DaggerThrow.this, "poison-radius", 5), 1, 8)
                    || !CastChecks.permitted(DaggerThrow.this, center)) return false;
            for (int i = 0; i < 32; i++) {
                double y = 1 - (i + .5) / 16, side = Math.sqrt(1 - y * y);
                Location tip = center.clone().add(side * Math.cos(i * 2.4) * radius, y * radius, side * Math.sin(i * 2.4) * radius);
                if (SourceExit.clear(DaggerThrow.this, center, tip, .01)) Kind.POISON.trace(tip);
            }
            for (var target : targets(center, radius)) {
                if (affected.add(target.getUniqueId())) poison(target, true);
            }
            return true;
        }
    }

    private void field(Location at, Vector motion, long age) {
        double radius = Math.clamp(Wilds.number(this, "field-radius", 3), .1, 8);
        double push = Math.clamp(Wilds.number(this, "field-push", 2), 0, 5);
        for (var target : targets(at, radius)) {
            Vector away = target.getLocation().toVector().subtract(at.toVector());
            if (push <= 0 || away.lengthSquared() <= .0001 || !opponent(target)) continue;
            away.normalize().multiply(push);
            // A grounded body cannot take the downward component. Keep the lateral shove if it fits.
            if (away.getY() < 0 && !CastChecks.canMove(this, target, away)) away.setY(0);
            if (away.lengthSquared() > .0001 && opponent(target)) CastChecks.move(this, target, away);
        }
        if (age % 2 != 0 || motion.lengthSquared() < .0001) return;
        Vector right = new Vector(-motion.getZ(), 0, motion.getX());
        if (right.lengthSquared() < .0001) right.setX(1);
        right.normalize();
        Vector up = right.clone().crossProduct(motion).normalize();
        for (int i = 0; i < 20; i++) {
            double angle = i * Math.PI / 10;
            Kind.FIELD.trace(at.clone().add(right.clone().multiply(1.25 * Math.cos(angle)))
                    .add(up.clone().multiply(1.25 * Math.sin(angle))));
        }
    }

    private void chain(LivingEntity first) {
        int maximum = 1 + Math.clamp(Wilds.ticks(this, "chain-count", 3), 0, 8);
        double radius = Math.clamp(Wilds.number(this, "chain-radius", 5), 0, 8);
        var queue = new ArrayDeque<LivingEntity>();
        var seen = new HashSet<UUID>();
        queue.add(first);
        seen.add(first.getUniqueId());
        while (!queue.isEmpty() && !isRemoved()) {
            LivingEntity target = queue.removeFirst();
            if (!opponent(target) || target.hasMetadata("BendingMovementImmunity")) continue;
            int ticks = Math.clamp(Wilds.ticks(this, "stun", 25) / (target == first ? 1 : 2), 1, 200);
            var lease = FootRestraint.apply(target, this, () -> { });
            if (lease == null) continue;
            if (!opponent(target)) { lease.close(); continue; }
            holds.add(new Hold(target, lease, getRunningTicks() + ticks));
            if (seen.size() >= maximum || radius <= 0) continue;
            Location start = middle(target);
            for (var nearby : targets(start, radius)) {
                if (seen.size() >= maximum) break;
                if (nearby.hasMetadata("BendingMovementImmunity") || !seen.add(nearby.getUniqueId())) continue;
                Vector delta = middle(nearby).toVector().subtract(start.toVector());
                int samples = Math.clamp((int) Math.ceil(delta.length() / .25), 1, 32);
                for (int i = 0; i <= samples; i++)
                    Kind.ELECTRO.trace(start.clone().add(delta.clone().multiply(i / (double) samples)));
                queue.add(nearby);
            }
        }
    }

    private void explode(Location at, Location terrain) {
        if (!CastChecks.permitted(this, at)) return;
        double radius = Math.clamp(Wilds.number(this, "blast-radius", 2) * .25, .1, 1.5);
        at.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, .5f, 1.2f);
        for (LivingEntity target : targets(at, radius)) {
            if (opponent(target)) DamageHandler.damageEntityConfirmed(target, Wilds.number(this, "blast-damage", 5), this);
        }
        var debris = new ExplosionDebris(this, at, Material.IRON_BLOCK);
        if (Wilds.flag(this, "break-blocks", true)) DaggerTerrain.blast(this, terrain, radius, debris);
        if (CastChecks.active(this) && CastChecks.permitted(this, at)) debris.emit();
    }

    private void recover() {
        if (cooling || used == 0) return;
        cooling = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        if (busy || closing || isRemoved()) return;
        busy = true;
        try {
            if (!CastChecks.maintain(this, false)) {
                remove();
                return;
            }
            if (expired()) recover();
            for (Shot shot : List.copyOf(shots)) if (!shot.tick()) shot.close();
            shots.removeIf(shot -> shot.closed);
            for (Cloud cloud : List.copyOf(clouds)) if (!cloud.tick()) clouds.remove(cloud);
            for (Hold hold : List.copyOf(holds)) {
                LivingEntity victim = hold.victim;
                if (getRunningTicks() >= hold.expires || !opponent(victim)
                        || victim.getLocation().distanceSquared(player.getLocation()) > 128 * 128 || !hold.lease.progress()) {
                    holds.remove(hold);
                    hold.lease.close();
                } else if (getRunningTicks() % 3 == 0) Kind.ELECTRO.trace(middle(victim));
            }
            if (cooling && shots.isEmpty() && holds.isEmpty() && clouds.isEmpty()) remove();
        } finally {
            busy = false;
        }
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            shots.forEach(Shot::close);
            shots.clear();
            holds.forEach(hold -> hold.lease.close());
            holds.clear();
            clouds.clear();
            recover();
        } finally {
            super.remove();
        }
    }

    @Override public boolean isCollidable() {
        return shots != null && shots.stream().anyMatch(Shot::valid);
    }

    @Override public List<Location> getLocations() {
        if (shots == null) return List.of();
        return shots.stream().filter(Shot::valid).map(shot -> shot.arrow.getLocation()).toList();
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || collision.getLocationFirst() == null) return;
        for (Shot shot : shots) if (shot.valid() && shot.arrow.getLocation().equals(collision.getLocationFirst())) {
            shot.close();
            return;
        }
    }

    @Override public Location getLocation() {
        if (shots != null) for (Shot shot : shots) if (shot.valid()) return shot.arrow.getLocation();
        return player == null ? null : player.getLocation();
    }

    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? ElementalPart.METAL_SHOT : ElementalPart.NONE; }
    @Override public double getCollisionRadius() { return HALF_WIDTH; }
    @Override public String getName() { return "DaggerThrow"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isExplosiveAbility() { return true; }
    @Override public boolean isIgniteAbility() { return true; }
}
