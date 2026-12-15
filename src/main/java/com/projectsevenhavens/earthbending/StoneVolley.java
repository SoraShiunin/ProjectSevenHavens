package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Independent pieces share one cast and payment, never a shared damage volume or removal. */
abstract class StoneVolley extends StoneCast {
    final DisplayMotion displayMotion = new DisplayMotion();
    static final double PACE = .75;
    final List<Piece> pieces = new ArrayList<>();

    static final class Piece {
        final Block source;
        final BlockData data;
        final BlockDisplay display;
        final DisplayMotion travel = new DisplayMotion();
        final ElementalPart shot;
        final List<TempBlock> layers = new ArrayList<>(2);
        final Set<UUID> vetoed = new HashSet<>();
        Location at;
        Vector velocity;
        double height, distance;
        int age;

        Piece(Block source, BlockData data, Location at, BlockDisplay display) {
            this.source = source;
            this.data = data;
            this.at = at;
            this.display = display;
            this.shot = ElementalPart.earth(data.getMaterial(), ElementalPart.State.LAUNCHED);
        }
    }

    StoneVolley(Player player) { super(player); }

    final Piece piece(Block source, Location at) {
        BlockData data = source.getBlockData();
        BlockDisplay display = show(at, data, (float) (getCollisionRadius() * 2));
        if (display == null) return null;
        Piece piece = new Piece(source, data, at, display);
        pieces.add(piece);
        return piece;
    }

    final void retire(Piece piece) {
        if (!pieces.remove(piece)) return;
        try { hide(piece.display); }
        finally { EarthLayers.rollback(piece.layers); }
    }

    final void debris(Piece piece, int count) {
        if (CastChecks.permitted(this, piece.at))
            piece.at.getWorld().spawnParticle(Particle.BLOCK, piece.at, count, .15, .15, .15, .025, piece.display.getBlock());
    }

    /** Sample the model's real width. Each sample checks walls, guards and only then body contact. */
    final boolean advance(Piece piece, Vector delta, double damage, boolean rapid) {
        if (!piece.display.isValid() || !CastChecks.permitted(this, piece.at)
                || !GeneralMethods.projectileClear(piece.at.getWorld(), piece.at.toVector(), getCollisionRadius())) return false;
        int steps = Math.max(1, (int) Math.ceil(delta.length() / .18));
        Vector step = delta.clone().multiply(1d / steps);
        for (int i = 0; i < steps; i++) {
            Location next = piece.at.clone().add(step);
            if (!AirMovementRoute.clear(this, piece.at, step, getCollisionRadius()) || isRemoved()
                    || AirShield.blocksAttack(this, piece.at, next)
                    || reactAt(next, piece.shot, delta) || !pieces.contains(piece)) return false;
            if (damage > 0 || !rapid) {
                for (var body : ProjectileContact.between(this, piece.at, next, getCollisionRadius())) {
                    if (!(body instanceof LivingEntity target) || piece.vetoed.contains(target.getUniqueId())
                            || !Wilds.hostile(this, target)) continue;
                    if (isRemoved() || !pieces.contains(piece)) return false;
                    boolean hit = damage > 0 && (rapid ? DamageHandler.rapidDamage(target, damage, this)
                            : DamageHandler.damageEntityConfirmed(target, damage, this));
                    if (isRemoved() || !pieces.contains(piece)) return false;
                    if (hit || !rapid) {
                        piece.at = next;
                        return false;
                    }
                    // A veto must not be retried at every sample of the same fragment's crossing.
                    piece.vetoed.add(target.getUniqueId());
                }
            }
            piece.at = next;
        }
        return MovingBlock.move(this, piece.display, piece.at,
                displayMotion.due() && piece.travel.position(0, piece.display, piece.at));
    }

    /** Falling fragments slow as a whole, keeping the arc instead of shortening its reach. */
    final boolean fall(Piece piece, double damage) {
        piece.velocity.subtract(new Vector(0, .04 * PACE, 0));
        Vector motion = piece.velocity.clone().multiply(PACE);
        piece.velocity.multiply(Math.pow(.98, PACE));
        return ++piece.age <= 50 && advance(piece, motion, damage, true);
    }

    @Override public Location getLocation() {
        return pieces == null || pieces.isEmpty() ? super.getLocation() : pieces.getFirst().at.clone();
    }

    @Override public boolean isCollidable() {
        return committed && !isRemoved() && pieces.stream().anyMatch(p -> p.velocity != null && p.display.isValid());
    }

    @Override public List<Location> getLocations() {
        if (!committed || isRemoved()) return List.of();
        return pieces.stream().filter(p -> p.velocity != null && p.display.isValid()).map(p -> p.at.clone()).toList();
    }

    @Override public ElementalPart elementAt(Location at) {
        if (pieces != null) for (Piece piece : pieces) {
            if (piece.at.equals(at)) return committed && piece.velocity != null ? piece.shot
                    : ElementalPart.earth(piece.data.getMaterial(), ElementalPart.State.HELD);
        }
        return ElementalPart.NONE;
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || !isCollidable()) return;
        for (Piece piece : List.copyOf(pieces)) {
            if (piece.velocity != null && piece.at.equals(collision.getLocationFirst())) {
                retire(piece);
                if (pieces.isEmpty() && !continues()) remove();
                return;
            }
        }
    }

    boolean continues() { return false; }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally { while (!pieces.isEmpty()) retire(pieces.getLast()); }
    }
}
