package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A paid flight consists of independent heads. A clash or shield spends only the head it meets. */
abstract class MetalVolley extends MetalAbility {
    final List<Head> shots = new ArrayList<>();
    private boolean firing;
    boolean paid;

    MetalVolley(Player player) { super(player); }

    final void firstShot(BooleanSupplier open) {
        CastChecks.open(this, () -> {
            if (!MetalSupply.ready(player)) return;
            start(false);
            if (CastChecks.active(this) && !input(open)) remove();
        });
    }

    final boolean input(BooleanSupplier attempt) {
        if (firing || !CastChecks.active(this)) return false;
        firing = true;
        try {
            return bPlayer.canBend(this) && MetalSupply.ready(player) && CastChecks.active(this) && attempt.getAsBoolean();
        } finally {
            firing = false;
        }
    }

    final boolean launch(List<Head> volley, MetalSupply supply, boolean activation, double extraCost) {
        if (supply == null || volley.isEmpty() || !CastChecks.active(this)) return false;
        Location before = player.getLocation();
        boolean accepted = false;
        try {
            for (Head head : volley) {
                if (!head.clearStart()) return false;
                head.draw(DisplayOrigin.body(player));
                head.model.launched();
            }
            if (!CastChecks.active(this) || !bPlayer.canBend(this) || !before.equals(player.getLocation())) return false;
            for (Head head : volley) if (!head.clearStart()) return false;
            if (!supply.commit(this, activation, extraCost)) return false;
            paid = true;
            shots.addAll(volley);
            accepted = true;
            return true;
        } finally {
            if (!accepted) for (Head head : volley) head.model.close();
        }
    }

    abstract class Head {
        Location at;
        Vector direction;
        final double range;
        final double speed;
        final Material material;
        final MetalModel model;
        double traveled;

        Head(Location origin, Vector heading, double range, double legacySpeed, Material material, int pieces) {
            this.at = origin.clone();
            this.direction = heading.clone().normalize();
            this.range = range;
            this.speed = .75 * legacySpeed;
            this.material = material;
            this.model = new MetalModel(MetalVolley.this, pieces);
        }

        boolean clearStart() {
            return Double.isFinite(direction.lengthSquared())
                    && SourceExit.clear(MetalVolley.this, at, at.clone().add(direction.clone().multiply(.1)), getCollisionRadius());
        }

        boolean eligible(Entity entity) {
            return entity instanceof LivingEntity living && !(living instanceof ArmorStand)
                    && Wilds.hostile(MetalVolley.this, living);
        }

        abstract void draw(Location anchor);
        abstract boolean hit(Entity entity);
        void blocked(Location point) {}
        boolean limit() { return false; }

        // One body query per frame, even for the full spread. Near a missing chunk use only
        // samples whose terrain has already been checked, preserving hits before the boundary.
        private List<Entity> candidates(Location end) {
            BoundingBox area = BoundingBox.of(at, end).expand(getCollisionRadius());
            for (int x = Location.locToBlock(area.getMinX()) >> 4; x <= Location.locToBlock(area.getMaxX()) >> 4; x++)
                for (int z = Location.locToBlock(area.getMinZ()) >> 4; z <= Location.locToBlock(area.getMaxZ()) >> 4; z++)
                    if (!at.getWorld().isChunkLoaded(x, z)) return null;
            return ProjectileContact.between(MetalVolley.this, at, end, getCollisionRadius());
        }

        boolean step() {
            double length = Math.min(speed, range - traveled);
            int steps = Math.max(1, (int) Math.ceil(length / Math.min(.14, getCollisionRadius() * 2)));
            Vector delta = direction.clone().multiply(length / steps);
            List<Entity> nearby = candidates(at.clone().add(direction.clone().multiply(length)));
            for (int i = 0; i < steps; i++) {
                Location next = at.clone().add(delta);
                if (!CastChecks.permitted(MetalVolley.this, next) || AirShield.blocksAttack(MetalVolley.this, at, next)) return false;
                if (!AirMovementRoute.clear(MetalVolley.this, at, delta, getCollisionRadius())) {
                    if (live()) blocked(next);
                    return false;
                }
                if (reactAt(next, ElementalPart.METAL_SHOT, delta) || !live()) return false;
                for (Entity target : nearby == null ? ProjectileContact.between(MetalVolley.this, at, next, getCollisionRadius()) : nearby) {
                    if (target == player || target instanceof Display || target.getWorld() != at.getWorld()) continue;
                    double contact = ProjectileContact.entryDistanceSquared(at, next, getCollisionRadius(), target.getBoundingBox());
                    if (!Double.isFinite(contact) || !eligible(target) || !live()) continue;
                    if (target.getWorld() != at.getWorld()
                            || !ProjectileContact.touches(at, next, getCollisionRadius(), target.getBoundingBox())) continue;
                    at.add(direction.clone().multiply(Math.sqrt(contact)));
                    return hit(target);
                }
                at = next;
            }
            traveled += length;
            if (traveled + 1e-8 >= range) return limit();
            if (!live()) return false;
            draw(at);
            return live();
        }

        final boolean live() { return !isRemoved() && shots.contains(this); }

        final void chips(int count) {
            if (BlockSource.loaded(at)) at.getWorld().spawnParticle(Particle.BLOCK, at, count,
                    .08, .08, .08, 0, material.createBlockData());
        }

        final void close() {
            if (shots.remove(this)) model.close();
        }
    }

    /** The counter must still affect the exact cast and component authorized by the event. */
    final boolean mayBreak(CoreAbility other, Location at) {
        if (!CastChecks.permitted(this, at) || !CastChecks.permitted(other, at)) return false;
        Player defender = other.getPlayer();
        var clash = new Collision(this, other, false, true, at.clone(), at.clone());
        var event = new AbilityCollisionEvent(clash);
        Bukkit.getPluginManager().callEvent(event);
        Collision result = event.getCollision();
        return !event.isCancelled() && result != null && result.getAbilityFirst() == this
                && result.getAbilitySecond() == other && result.isRemovingSecond() && !result.isRemovingFirst()
                && other.getPlayer() == defender && CastChecks.active(this) && CastChecks.active(other)
                && CastChecks.permitted(this, at) && CastChecks.permitted(other, at);
    }

    @Override public final void progress() {
        if (getRunningTicks() >= 2400 || !CastChecks.maintain(this, false)) { remove(); return; }
        for (Head head : List.copyOf(shots)) {
            if (head.live() && (!CastChecks.permitted(this, head.at)
                    || !GeneralMethods.projectileClear(head.at.getWorld(), head.at.toVector(), getCollisionRadius())
                    || !head.step())) head.close();
        }
        if (!isRemoved() && !advance()) remove();
    }

    boolean advance() { return !shots.isEmpty(); }
    void finish() {}

    @Override public final void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            for (Head head : List.copyOf(shots)) head.close();
            finish();
        }
    }

    @Override public final boolean isHarmlessAbility() { return false; }
    @Override public final boolean isSneakAbility() { return true; }
    @Override public final boolean isCollidable() { return shots != null && !shots.isEmpty(); }
    @Override public final Location getLocation() { return isCollidable() ? shots.getFirst().at.clone() : null; }
    @Override public final List<Location> getLocations() {
        return !isCollidable() ? List.of() : shots.stream().map(head -> head.at.clone()).toList();
    }
    @Override public final ElementalPart elementAt(Location at) {
        if (isCollidable()) for (Head head : shots) if (head.at.equals(at)) return ElementalPart.METAL_SHOT;
        return ElementalPart.NONE;
    }
    @Override public final void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || isRemoved()) return;
        for (Head head : shots) {
            if (!head.at.equals(collision.getLocationFirst())) continue;
            head.close();
            break;
        }
    }
}
