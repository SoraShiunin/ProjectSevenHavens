package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.waterbending.WaterPace;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.TetherDisplay;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** An anchored vine. Growth, movement and heat all use the same exposed line of contact. */
public final class PlantControl extends PlantAbility implements ContactFields.Receiver {
    private static final String CONFIG = "Abilities.Water.PlantControl.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    private int duration, slot;
    private WaterSourceVolume.Selection root;
    private LivingEntity target;
    private FootRestraint hold;
    private final TetherDisplay tendril = new TetherDisplay();
    private Location anchor, stem;
    private long paidAt;
    private double grown;
    private boolean paying;

    public static void punch(Player player, Entity contact) {
        PlantControl cast = getAbility(player, PlantControl.class);
        if (cast == null) new PlantControl(player, contact);
        else if (cast.selecting()) cast.bind(contact);
    }

    public static void grapple(Player player) {
        PlantControl cast = getAbility(player, PlantControl.class);
        if (cast != null && cast.selecting()) cast.commit(player);
    }

    public PlantControl(Player player) { this(player, null); }

    private PlantControl(Player player, Entity contact) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canPlantbend()) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 4000));
            duration = CastChecks.ticks(CONFIG + "Duration", 3500, 400);
            reach = CastChecks.number(CONFIG + "SelectRange", 14, 1, 24);
            range = CastChecks.number(CONFIG + "Range", 14, 1, 24);
            speed = CastChecks.number(CONFIG + "Speed", .8, .15, 1.4);
            slot = bPlayer.getCurrentSlot() + 1;
            LivingEntity next = DynamicSources.armed(player, getName()) ? aimedTarget(contact) : null;
            Block block = next == null ? getPlantSourceBlock(player, reach, false)
                    : DynamicSources.next(this, reach, cell -> isPlantSource(cell.getType())
                    && WaterSourceVolume.canDraw(this, cell, 1)
                    && SourceExit.toward(this, cell, attachment(next), 0) != null);
            if (block == null || !isPlantSource(block.getType()) || !WaterSourceVolume.canSelect(this, block, 1)) return;
            root = WaterSourceVolume.Selection.capture(block);
            anchor = block.getLocation().add(.5,.5,.5);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!rootValid()) { remove(); return; }
            ChatUtil.castStarted(this);
            leaves(anchor, 10);
            anchor.getWorld().playSound(anchor, Sound.BLOCK_VINE_HIT, .8f, .8f);
            if (next != null) {
                if (aimedTarget(contact) == next) commit(next);
                if (selecting()) remove();
            }
        });
    }

    private boolean rootValid() {
        return bPlayer.canPlantbend() && root.matches(root.source()) && CastChecks.bound(this, slot)
                && CastChecks.permitted(this, anchor) && isPlantSource(root.source().getType())
                && WaterSourceVolume.canDraw(this, root.source(), 1)
                && GeneralMethods.getBendingEye(player).distanceSquared(anchor) <= (reach + .9) * (reach + .9);
    }

    private void bind(Entity contact) {
        if (paying || !CastChecks.maintain(this, true)) return;
        LivingEntity living = aimedTarget(contact);
        if (living != null) commit(living);
    }

    private LivingEntity aimedTarget(Entity contact) {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector look = eye.getDirection();
        var result = eye.getWorld().rayTraceEntities(eye, look, Math.clamp(range, 1, 24), .18,
                e -> e != player && e instanceof LivingEntity && !(e instanceof org.bukkit.entity.ArmorStand));
        if (result == null || !(result.getHitEntity() instanceof LivingEntity living)
                || contact != null && contact != living
                || !BlockSource.clearAim(eye, look, result.getHitPosition().distance(eye.toVector()), null)) return null;
        return living;
    }

    private Location attachment(LivingEntity subject) {
        return subject.getLocation().add(0, Math.min(.85, subject.getHeight() * .52), 0);
    }

    private boolean allowed(LivingEntity subject) {
        if (!rootValid() || subject == null || !subject.isValid() || subject.isDead() || subject.isInsideVehicle()
                || subject.getWorld() != player.getWorld() || subject.hasMetadata("BendingMovementImmunity")
                || subject != player && (!CastChecks.enemy(this, subject) || subject instanceof org.bukkit.entity.ArmorStand)) return false;
        Location end = attachment(subject);
        if (anchor.distanceSquared(end) > (range + .9) * (range + .9)
                || player.getLocation().distanceSquared(subject.getLocation()) > (range + 1) * (range + 1)) return false;
        stem = SourceExit.toward(this, root.source(), end, 0);
        return stem != null && (subject == player ? stem.distanceSquared(end) > 1.25 * 1.25
                : !AirShield.blocksAttack(this, stem, end)) && !isRemoved();
    }

    private void commit(LivingEntity subject) {
        if (paying || !selecting()) return;
        paying = true;
        try {
            if (!CastChecks.maintain(this, true) || !allowed(subject)) return;
            if (!WaterSourceVolume.draw(this, root.source(), 1, () -> allowed(subject) && CastChecks.pay(this))) {
                remove();
                return;
            }
            if (!CastChecks.active(this)) return;
            target = subject;
            DynamicSources.remember(this, root.source(), root.data().getMaterial());
            paidAt = getRunningTicks();
            bPlayer.addCooldown(this);
            if (!isRemoved()) anchor.getWorld().playSound(anchor, Sound.BLOCK_VINE_PLACE, .9f, .7f);
        } finally { paying = false; }
    }

    private void leaves(Location at, int count) {
        at.getWorld().spawnParticle(Particle.BLOCK, at, count, .06, .06, .06, .01, Material.AZALEA_LEAVES.createBlockData());
    }

    private void vine(Location start, Vector line, double distance) {
        Vector reach = line.clone().normalize().multiply(distance);
        int samples = Math.clamp((int) Math.ceil(distance / .38), 1, 80);
        List<Location> points = new ArrayList<>(samples + 1);
        for (int n = 0; n <= samples; n++)
            points.add(start.clone().add(reach.clone().multiply(n / (double) samples)));
        ContactFields.publish(this, points, .64);
        if (isRemoved()) return;

        // A growing vine ends at its current tip. The ankle wrap appears only after a real catch.
        if (!tendril.vine(start, points.getLast(), getRunningTicks() - paidAt, hold != null ? target : null)
                && !isRemoved() && getRunningTicks() % 2 == 0) {
            for (Location point : points) leaves(point, 1);
        }
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, target == null || target == player) || !rootValid()) { remove(); return; }
        if (target == null) {
            if (getRunningTicks() > 120 || bPlayer.getCurrentSlot() + 1 != slot) remove();
            else if (getRunningTicks() % 4 == 0) leaves(anchor.clone().add(0,.52,0), 4);
            return;
        }
        if (getRunningTicks() - paidAt >= duration || target == player && !player.isSneaking() || !allowed(target)) {
            remove();
            return;
        }
        if (getRunningTicks() == paidAt) return;
        Location end = attachment(target);
        Location start = stem;
        if (start == null || start.distanceSquared(end) < .001) { remove(); return; }
        Vector line = end.toVector().subtract(start.toVector());
        WaterPace pace = target == player ? WaterPace.UTILITY : WaterPace.ATTACK;
        grown = Math.min(line.length(), grown + pace.scale(1.8));
        vine(start, line, grown);
        if (isRemoved() || grown + .001 < line.length()) return;
        if (target == player) {
            if (grown <= 1.25) { remove(); return; }
            Vector velocity = line.normalize().multiply(-Math.min(pace.scale(speed), grown - 1));
            // A flush plant is below the torso. Slide on the surface instead of driving the feet into it.
            if (velocity.getY() < 0 && !CastChecks.canMove(this, player, velocity)) velocity.setY(0);
            if (velocity.lengthSquared() < .0001 || !CastChecks.moveSelf(this, velocity)) remove();
        } else {
            if (hold == null) hold = FootRestraint.apply(target, this, this::remove);
            if (hold == null || !hold.progress()) { remove(); return; }
        }
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return reaction == Reaction.HEAT_BURNS_PLANTS && target != null && rootValid();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        where.getWorld().spawnParticle(Particle.SMOKE, where, 10, .22,.22,.22,.03);
        where.getWorld().playSound(where, Sound.BLOCK_FIRE_EXTINGUISH, .6f, 1.6f);
        remove();
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            tendril.close();
            if (hold != null) hold.close();
            hold = null;
            target = null;
        }
    }

    public int ownerSlot() { return slot; }
    public boolean selecting() { return target == null && !isRemoved(); }
    public boolean grappling() { return target != null && target == player; }
    public boolean restraining() { return hold != null; }
    @Override public ElementalPart elementAt(Location point) { return target == null ? ElementalPart.NONE : ElementalPart.VINE; }
    @Override public boolean consumesSustainedStamina() { return target != null; }
    @Override public String getName() { return "PlantControl"; }
    @Override public Location getLocation() { return anchor == null ? null : anchor.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
