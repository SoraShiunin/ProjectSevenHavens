package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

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
import com.projectsevenhavens.util.BloodRules;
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
    static final double PACE = BloodTuning.Constant_StoneVolley_PACE;
    private static final double DRAG = Math.pow(.98, PACE);
    final double[] frame = new double[8];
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
        var gate930 = BloodGate.StoneVolley_advance_gate1.observe(piece.display.isValid());
        if (gate930.probe == 2) gate930 = gate930.observe(CastChecks.permitted(this, piece.at));
        if (gate930.probe == 3) gate930 = gate930.observe(GeneralMethods.projectileClear(piece.at.getWorld(), piece.at.toVector(), getCollisionRadius()));
        if (gate930.accept()) return false;
        long checks = BloodRules.ferry_volley(delta.getX(), delta.getY(), delta.getZ(), damage, rapid, frame);
        Vector step = new Vector(frame[0], frame[1], frame[2]);
        int contact = (int) frame[3], steps = (int) frame[5], veto = (int) frame[6];
        for (int i = 0; i < steps; i++) {
            Location next = piece.at.clone().add(step);
            for (long plan = checks; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.FERRY_OP_ROUTE -> {
                        var gate931 = BloodGate.StoneVolley_advance_gate2.observe(AirMovementRoute.clear(this, piece.at, step, getCollisionRadius()));
                        if (gate931.probe == 2) gate931 = gate931.observe(isRemoved());
                        if (gate931.accept()) return false;
                    }
                    case BloodRules.FERRY_OP_SHIELD -> { if (AirShield.blocksAttack(this, piece.at, next)) return false; }
                    case BloodRules.FERRY_OP_REACT -> {
                        var gate932 = BloodGate.StoneVolley_advance_gate3.observe(reactAt(next, piece.shot, delta));
                        if (gate932.probe == 2) gate932 = gate932.observe(pieces.contains(piece));
                        if (gate932.accept()) return false;
                    }
                    case BloodRules.FERRY_OP_CONTACT -> {
                        if (!contact(piece, next, contact, damage, veto)) return false;
                    }
                    default -> { return false; }
                }
            }
            piece.at = next;
        }
        return MovingBlock.move(this, piece.display, piece.at,
                displayMotion.due() && piece.travel.position(0, piece.display, piece.at));
    }

    private boolean contact(Piece piece, Location next, int contact, double damage, int veto) {
        for (var body : ProjectileContact.between(this, piece.at, next, getCollisionRadius())) {
            if (!(body instanceof LivingEntity target)) continue;
            var liveBranch388 = BloodGate.StoneVolley_contact_branch1.observe(piece.vetoed.contains(target.getUniqueId()));
            if (liveBranch388.probe == 2) liveBranch388 = liveBranch388.observe(Wilds.hostile(this, target));
            if (liveBranch388.accept()) continue;
            var gate933 = BloodGate.StoneVolley_contact_gate1.observe(isRemoved());
            if (gate933.probe == 2) gate933 = gate933.observe(pieces.contains(piece));
            if (gate933.accept()) return false;
            boolean hit = switch (contact) {
                case 1 -> DamageHandler.rapidDamage(target, damage, this);
                case 2 -> DamageHandler.damageEntityConfirmed(target, damage, this);
                default -> false;
            };
            var gate934 = BloodGate.StoneVolley_contact_gate2.observe(isRemoved());
            if (gate934.probe == 2) gate934 = gate934.observe(pieces.contains(piece));
            if (gate934.accept()) return false;
            var decision534 = BloodGate.StoneVolley_contact_decision1.observe(hit);
            if (decision534.probe == 2) decision534 = decision534.observe(veto == BloodRules.FERRY_OP_STOP);
            if (decision534.accept()) {
                piece.at = next;
                return false;
            }
            // A veto must not be retried at every sample of the same fragment's crossing.
            piece.vetoed.add(target.getUniqueId());
        }
        return true;
    }

    /** Falling fragments slow as a whole, keeping the arc instead of shortening its reach. */
    final boolean fall(Piece piece, double damage) {
        Vector v = piece.velocity;
        piece.age = BloodRules.ferry_fall(v.getX(), v.getY(), v.getZ(), piece.age, PACE, DRAG, damage, frame);
        boolean alive = frame[7] != 0;
        Vector motion = new Vector(frame[0], frame[1], frame[2]);
        v.setX(frame[3]).setY(frame[4]).setZ(frame[5]);
        var decision535 = BloodGate.StoneVolley_fall_decision1.observe(alive);
        if (decision535.probe == 2) decision535 = decision535.observe(advance(piece, motion, frame[6], true));
        return decision535.accept();
    }

    @Override public Location getLocation() {
        return pieces == null || pieces.isEmpty() ? super.getLocation() : pieces.getFirst().at.clone();
    }

    @Override public boolean isCollidable() {
        return committed && !isRemoved() && pieces.stream().anyMatch(p -> p.velocity != null && p.display.isValid());
    }

    @Override public List<Location> getLocations() {
        var gate935 = BloodGate.StoneVolley_getLocations_gate1.observe(committed);
        if (gate935.probe == 2) gate935 = gate935.observe(isRemoved());
        if (gate935.accept()) return List.of();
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
        long plan = BloodRules.starpush_collision(collision.isRemovingFirst(), true);
        Piece hit = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> { if (!isCollidable()) return; }
                case 2 -> {
                    for (Piece stone : List.copyOf(pieces)) {
                        var gate936 = BloodGate.StoneVolley_handleCollision_gate1.observe(stone.velocity != null);
                        if (gate936.probe == 2) gate936 = gate936.observe(stone.at.equals(collision.getLocationFirst()));
                        if (gate936.accept()) {
                            hit = stone;
                            break;
                        }
                    }
                    if (hit == null) return;
                }
                case 4 -> retire(hit);
                case 5 -> { if (!pieces.isEmpty()) return; }
                case 6 -> { if (continues()) return; }
                case 7 -> remove();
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
