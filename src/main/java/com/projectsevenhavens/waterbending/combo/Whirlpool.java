package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary current in connected water. Swimmers, including the caster, keep their native air supply. */
public final class Whirlpool extends WaterAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private static final int CRESTS = 8;
    private static final Display.Brightness LIGHT = new Display.Brightness(12, 12);
    private final SpiritDisplayParts foam = new SpiritDisplayParts(CRESTS);
    private Block source;
    private Location center;
    private double radius, range;
    private int depth, duration;

    public Whirlpool(Player player) {
        super(player);
        if (bPlayer == null || player.hasMetadata("NPC") || hasAbility(player, Whirlpool.class)
                || getAbilities(Whirlpool.class).size() >= 32 || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this)) return;
            radius = Math.clamp(Wilds.number(this, "radius", 4), 1, 8);
            range = Math.clamp(Wilds.number(this, "range", 16), 1, 24);
            duration = Math.clamp(Wilds.ticks(this, "duration", 200), 1, 2400);
            source = BlockSource.aimed(player, range);
            if (source == null) return;
            center = source.getLocation().add(.5, .5, .5);
            depth = column(Math.clamp(Wilds.ticks(this, "max-depth", 8), 1, 12));
            if (depth < 2) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!bPlayer.canBendIgnoreBinds(this) || !source.equals(BlockSource.aimed(player, range))
                    || column(depth) != depth || !CastChecks.active(this) || !Stamina.spend(this, false)) {
                remove();
                return;
            }
            // The first Torrent gesture may already have selected this water, but has not fired it.
            for (Torrent precursor : getAbilities(player, Torrent.class)) {
                if ((precursor.isSourceSelected() || precursor.isSettingUp())
                        && source.equals(precursor.getSourceBlock())) precursor.remove();
            }
            if (isRemoved()) return;
            ChatUtil.castStarted(this);
            if (getCooldown() > 0) bPlayer.addCooldown(this);
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private boolean water(Location at) {
        if (!CastChecks.permitted(this, at)) return false;
        Block block = at.getBlock();
        return block.isPassable() && isWater(block) && !TempBlock.owns(block) && !TempBlock.hasRecoveryRecord(block);
    }

    private int column(int limit) {
        int n = 0;
        while (n < limit && water(center.clone().subtract(0, n, 0))) n++;
        return n;
    }

    @Override public void progress() {
        if (getRunningTicks() >= duration || !CastChecks.maintain(this, false)
                || player.getWorld() != center.getWorld() || player.getLocation().distanceSquared(center) > 4 * range * range
                || (depth = column(depth)) < 2) {
            remove();
            return;
        }
        render();
        if (isRemoved()) return;
        var origin = center.clone().subtract(0, (depth - 1) / 2d, 0);
        for (var body : center.getWorld().getNearbyEntities(origin, radius, depth / 2d + 1, radius,
                entity -> entity instanceof LivingEntity && entity != player)) {
            carry((LivingEntity) body);
            if (isRemoved()) return;
        }
        carry(player);
    }

    private boolean swimmer(LivingEntity target) {
        if (!target.isValid() || target.isDead() || target.getWorld() != center.getWorld()
                || target.hasMetadata("BendingImmunity") || target.hasMetadata("BendingMovementImmunity")
                || target.isInsideVehicle() || !water(target.getLocation())) return false;
        if (target == player) return player.getGameMode() != GameMode.SPECTATOR && player.getGameMode() != GameMode.CREATIVE;
        return Wilds.hostile(this, target);
    }

    private double spread() {
        return EffectTravel.reach(getRunningTicks(), WaterPace.ATTACK.scale(1), radius + depth + 1);
    }

    private void carry(LivingEntity target) {
        Location feet = target.getLocation();
        double bottom = source.getY() - depth + 1;
        if (feet.getY() < bottom || feet.getY() >= source.getY() + 1 || !swimmer(target)) return;
        Vector inward = center.toVector().subtract(feet.toVector()).setY(0);
        double distance = inward.length();
        double vertical = Math.max(0, center.getY() - feet.getY());
        if (distance > radius || Math.hypot(distance, vertical) > spread()) return;
        // A swimmer in a separate pool behind a wall or dry bank cannot be drawn through it.
        int steps = Math.max(1, (int) Math.ceil(distance * 4));
        for (int step = 1; step <= steps; step++) {
            if (!water(feet.clone().add(inward.clone().multiply(step / (double) steps)))) return;
        }
        if (!AirMovementRoute.clear(this, feet.clone().add(0, .1, 0), inward, .04)) return;
        Vector tangent = new Vector(-inward.getZ(), 0, inward.getX());
        if (distance > 0) tangent.multiply(Math.min(.12 / distance, .1));
        if (distance > .22) inward.multiply(.22 / distance);
        Vector motion = inward.add(tangent).setY(feet.getY() > bottom + .3 ? -.24 : 0)
                .multiply(WaterPace.ATTACK.scale(1));
        if (motion.lengthSquared() < 1E-8 || !CastChecks.canMove(this, target, motion)) return;
        GeneralMethods.trySetVelocity(this, target, motion, (body, actual) ->
                body == target && CastChecks.active(this) && swimmer(target)
                        && feet.distanceSquared(target.getLocation()) < 1E-6 && CastChecks.canMove(this, target, actual));
    }

    private void render() {
        long age = getRunningTicks();
        double turn = WaterPace.ATTACK.scale(age * .18);
        for (int row = 0; row < depth && !isRemoved(); row++) {
            double front = spread();
            if (row >= front) break;
            double width = Math.min(Math.sqrt(front * front - row * row), radius * (1 - row / (depth + 1d)));
            Location axis = center.clone().add(0, .35 - row, 0);
            if ((age + row) % 4 == 0) axis.getWorld().spawnParticle(Particle.BUBBLE, axis, 2, .2, .06, .2, 0);
            if (row > 0 && (age + row) % 3 != 0) continue;
            for (int i = 0; i < CRESTS && !isRemoved(); i++) {
                double theta = turn + row * .4 + i * Math.PI * 2 / CRESTS;
                Location at = axis.clone().add(Math.cos(theta) * width, 0, Math.sin(theta) * width);
                if (!water(at)) {
                    if (row == 0) foam.hide(i);
                    continue;
                }
                if (row != 0 || age % 3 == 0) at.getWorld().spawnParticle(Particle.BUBBLE, at, 1, .05, .035, .05, 0);
                if (row != 0) continue;
                if (!foam.due(i)) continue;
                var material = i % 2 == 0 ? Material.ICE : Material.FROSTED_ICE;
                var rotation = new Quaternionf().rotateY((float) -theta).rotateX(.18f);
                if (!foam.pose(i, at, material, .3f, .22f, .45f, rotation)) continue;
                var display = foam.place(i, at, material);
                if (display == null) continue;
                if (display.getTeleportDuration() == 0) {
                    display.setGravity(false);
                    display.setInvulnerable(true);
                    display.setBrightness(LIGHT);
                    DisplayMotion.smooth(display);
                }
                MovingBlock.pose(display, .3f, .22f, .45f, rotation);
            }
        }
    }

    @Override public void remove() {
        if (player == null || isRemoved()) return;
        foam.close();
        super.remove();
    }

    @Override public Object createNewComboInstance(Player player) { return new Whirlpool(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Whirlpool"; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 5000); }
    @Override public Block getSourceBlock() { return source; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.WATER; }
}
