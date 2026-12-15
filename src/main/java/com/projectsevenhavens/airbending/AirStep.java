package com.projectsevenhavens.airbending;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;

/** The extra step is a landing entitlement, separate from the ability cooldown and selected slot. */
public final class AirStep extends AirAbility {
    private static final String CONFIG = "Abilities.Air.AirStep.";
    private static final Set<Player> SPENT = Collections.newSetFromMap(new WeakHashMap<>());
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("Power") private double power;
    private Location origin;

    public AirStep(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!airborne(player) || SPENT.contains(player)) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 650));
            power = CastChecks.number(CONFIG + "Power", .65, .1, 1.6);
            origin = player.getLocation();
            start(false);
            if (!CastChecks.active(this)) return;
            Vector motion = player.getVelocity().setY(0);
            if (motion.lengthSquared() > .64) motion.normalize().multiply(.8);
            motion.setY(Math.clamp(power, .1, 1.6));
            if (!CastChecks.canMove(this, player, motion) || !GeneralMethods.tryDirectMotion(this, player, motion,
                    (target, adjusted) -> target == player && adjusted.getY() > 0 && !SPENT.contains(player)
                            && airborne(player) && origin.getWorld() == player.getWorld()
                            && origin.distanceSquared(player.getLocation()) < .000001
                            && CastChecks.canMove(this, player, adjusted) && CastChecks.pay(this))) {
                remove();
                return;
            }
            SPENT.add(player);
            bPlayer.addCooldown(this);
            playAirbendingSound(origin);
            puff(0);
        });
    }

    private static boolean airborne(Player player) {
        return !player.isOnGround() && !supported(player) && !player.isFlying() && !player.isGliding()
                && !player.isInsideVehicle() && !player.isSwimming() && !player.isInWater()
                && !player.isRiptiding() && !player.isClimbing() && !player.getLocation().getBlock().isLiquid();
    }

    private static boolean supported(Player player) {
        var box = player.getBoundingBox();
        box.resize(box.getMinX() + .001, box.getMinY() - .055, box.getMinZ() + .001,
                box.getMaxX() - .001, box.getMinY() + .001, box.getMaxZ() - .001);
        var world = player.getWorld();
        int top = Location.locToBlock(box.getMinY());
        for (int x = Location.locToBlock(box.getMinX()); x <= Location.locToBlock(box.getMaxX()); x++)
            for (int z = Location.locToBlock(box.getMinZ()); z <= Location.locToBlock(box.getMaxZ()); z++)
                for (int y = top - 1; y <= top; y++) {
                    if (BlockSource.loaded(new Location(world, x, y, z))
                            && world.getBlockAt(x, y, z).getCollisionShape().overlaps(box.clone().shift(-x,-y,-z))) return true;
                }
        return false;
    }

    public static void landings() {
        SPENT.removeIf(p -> !p.isOnline() || p.isDead() || p.isOnGround() && supported(p));
    }

    public static void forget(Player player) { SPENT.remove(player); }

    private void puff(long tick) {
        double radius = .32 + .13 * tick;
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * i / 5 + tick * .2;
            playAirbendingParticles(origin.clone().add(radius * Math.cos(angle), -.04 * tick, radius * Math.sin(angle)),
                    1, .03,.02,.03);
        }
    }

    @Override public void progress() {
        if (getRunningTicks() > 4 || !CastChecks.permitted(this, origin)) remove();
        else puff(getRunningTicks());
    }

    @Override public String getName() { return "AirStep"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
}
