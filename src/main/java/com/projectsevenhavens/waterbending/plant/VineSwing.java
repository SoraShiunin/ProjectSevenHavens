package com.projectsevenhavens.waterbending.plant;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.TetherDisplay;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** The plant grows toward a moving hand. Only the completed connection can lift the player. */
public final class VineSwing extends PlantAbility implements HeldTechnique, ContactFields.Receiver {
    private final TetherDisplay vine = new TetherDisplay();
    private WaterSourceVolume.Selection root;
    private Location pivot;
    private EffectTravel.Flight growth;
    private long attached = -1;
    private int duration;
    private Vector momentum;
    private boolean lifted;
    private double minRange, range, speed, length;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public VineSwing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = Math.clamp(Wilds.number(this, "range", 12), 4, 16);
            minRange = Math.clamp(Wilds.number(this, "minimum-range", 2), 2, range);
            speed = Math.clamp(Wilds.number(this, "speed", .9), .1, .9);
            duration = Math.clamp(Wilds.ticks(this, "duration", 50), 1, 120);
            cooldown = Wilds.cooldown(this, 5000);
            if (!free()) return;
            Block plant = getPlantSourceBlock(player, range, false);
            if (plant == null || plant.getType() == Material.GRASS_BLOCK || plant.getType() == Material.DEAD_BUSH
                    || !WaterSourceVolume.canDraw(this, plant, 1)) return;
            root = WaterSourceVolume.Selection.capture(plant);
            // A side attachment runs through its own branch when the player swings past it.
            Location underside = SourceExit.outside(plant, BlockFace.DOWN, 0);
            pivot = inReach(underside, grip()) && SourceExit.clear(this, underside, grip(), 0)
                    ? underside : SourceExit.toward(this, plant, grip(), 0);
            if (pivot == null || !inReach(pivot, grip())) return;
            start(false);
            if (!CastChecks.active(this)) return;
            Location hand = grip();
            if (!valid(hand) || !inReach(pivot, hand)) { remove(); return; }
            growth = new EffectTravel.Flight(pivot, 1.2);
            if (getConfig().getBoolean("Properties.Water.PlaySound"))
                pivot.getWorld().playSound(pivot, Sound.BLOCK_VINE_PLACE, .5f, .8f);
        });
    }

    private boolean free() {
        return !player.isFlying() && !player.isGliding() && !player.isRiptiding()
                && !player.isInsideVehicle() && !player.isClimbing() && !player.isInWater()
                && !player.hasMetadata("BendingMovementImmunity") && !bPlayer.isBloodbent()
                && !bPlayer.isControlledByMetalClips() && !bPlayer.isParalyzed() && bPlayer.canPlantbend();
    }

    private Location grip() { return player.getLocation().add(0, Math.min(1.12, player.getHeight() * .74), 0); }

    private boolean inReach(Location anchor, Location grip) {
        double d = anchor.distanceSquared(grip);
        return anchor.getY() > player.getBoundingBox().getMaxY() && d >= minRange * minRange && d <= range * range;
    }

    private boolean valid(Location grip) {
        return free() && CastChecks.maintain(this, true)
                && pivot.getWorld() == player.getWorld() && root.matches(root.source())
                && WaterSourceVolume.canDraw(this, root.source(), 1) && CastChecks.permitted(this, root.source().getLocation())
                && SourceExit.clear(this, pivot, grip, 0) && !isRemoved();
    }

    private void grow(Location hand) {
        if (getRunningTicks() > 24 || pivot.distanceSquared(hand) > (range + 3) * (range + 3)
                || !growth.advance(this, hand)) { remove(); return; }
        Location tip = growth.head();
        if (!SourceExit.clear(this, pivot, tip, 0)) { remove(); return; }
        draw(tip, growth.arrived());
        if (isRemoved()) return;
        if (!growth.arrived()) {
            tip.getWorld().spawnParticle(Particle.BLOCK, tip, 3, .035, .035, .035, .004,
                    Material.AZALEA_LEAVES.createBlockData());
            return;
        }
        if (!valid(hand) || pivot.getY() <= player.getBoundingBox().getMaxY() || hand.distanceSquared(grip()) > .000001) {
            remove(); return;
        }
        Vector toward = pivot.toVector().subtract(hand.toVector()).setY(0);
        if (toward.lengthSquared() < .25) toward = CastChecks.horizontal(player);
        // Take up slack relative to the actual landing height, not the height at selection.
        length = Math.max(1.05, pivot.getY() - hand.getY() - .9);
        momentum = toward.normalize().multiply(speed * .81).setY(Math.min(.46, speed * .55));
        if (!swing(hand, true)) { remove(); return; }
        attached = getRunningTicks();
        growth = null;
        bPlayer.addCooldown(this);
        if (getConfig().getBoolean("Properties.Water.PlaySound"))
            hand.getWorld().playSound(hand, Sound.BLOCK_VINE_PLACE, .7f, 1.35f);
    }

    private void draw(Location grip, boolean catching) {
        Vector line = grip.toVector().subtract(pivot.toVector());
        int n = Math.clamp((int) Math.ceil(line.length() / .38), 1, 48);
        List<Location> samples = new ArrayList<>(n + 1);
        for (int i = 0; i <= n; i++) samples.add(pivot.clone().add(line.clone().multiply(i / (double) n)));
        ContactFields.publish(this, samples, .45);
        if (isRemoved()) return;
        boolean shown = catching ? vine.catchVine(pivot, grip, getRunningTicks())
                : vine.vine(pivot, grip, getRunningTicks(), null);
        if (!shown && !isRemoved() && (catching || getRunningTicks() % 2 == 0)) {
            for (Location point : samples) point.getWorld().spawnParticle(Particle.BLOCK, point, 1,
                    .04, .04, .04, .001, Material.AZALEA_LEAVES.createBlockData());
        }
    }

    private boolean swing(Location hand, boolean opening) {
        Vector radial = hand.toVector().subtract(pivot.toVector());
        double d = radial.length();
        if (d < .1 || d > range + 3) return false;
        // Bukkit does not reliably report the client's horizontal motion. Carry the last
        // accepted impulse, add gravity once, and let the taut vine redirect it.
        Vector motion = momentum.clone();
        if (!opening) motion.multiply(.99).setY(momentum.getY() - .08);
        if (motion.lengthSquared() > speed * speed) motion.normalize().multiply(speed);
        double radius = Math.max(length, d - speed * .55);
        Vector end = radial.clone().add(motion);
        if (end.lengthSquared() > radius * radius) motion = end.normalize().multiply(radius).subtract(radial);
        // Keep the head below the canopy while passing the branch.
        double headroom = pivot.getY() - player.getBoundingBox().getMaxY() - .06;
        motion.setY(Math.min(motion.getY(), Math.max(0, headroom)));
        if (motion.lengthSquared() > speed * speed) motion.normalize().multiply(speed);
        Vector next = motion;
        if (!CastChecks.canMove(this, player, next) || !SourceExit.clear(this, pivot, hand.clone().add(next), 0)
                || !GeneralMethods.tryDirectMotion(this, player, next.clone(), (actor, adjusted) ->
                actor == player && adjusted.equals(next) && valid(hand) && hand.distanceSquared(grip()) < .000001
                        && CastChecks.canMove(this, player, adjusted) && (!opening || CastChecks.pay(this)))) return false;
        momentum = next;
        return true;
    }

    @Override public void progress() {
        if (getRunningTicks() == 0) return;
        Location hand = grip();
        if (!player.isSneaking() || !valid(hand)) { remove(); return; }
        if (attached < 0) { grow(hand); return; }
        long age = getRunningTicks() - attached;
        if (age >= duration) { remove(); return; }
        // Ground state can still describe the tick before the client received the catch.
        if (!player.isOnGround()) lifted = true;
        else if (age > 4 && (lifted || age >= 8)) { remove(); return; }
        if (!swing(hand, false)) { remove(); return; }
        draw(hand, false);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return reaction == Reaction.HEAT_BURNS_PLANTS && !isRemoved() && root.matches(root.source());
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 6, .15, .15, .15, .02);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { vine.close(); }
    }

    @Override public boolean holding() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "VineSwing"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return growth != null ? growth.head() : pivot == null ? null : pivot.clone(); }
    @Override public ElementalPart elementAt(Location loc) { return ElementalPart.VINE; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
