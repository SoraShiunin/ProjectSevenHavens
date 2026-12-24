package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.wilds.Wilds;

/** The charge locks a body. The released pulse travels to the marked point and can miss. */
public final class BloodRip extends BloodAbility {
    private final SpiritDisplayParts charge = new SpiritDisplayParts(1);
    private LivingEntity target;
    private World world;
    private int slot;
    private double range, damage;
    private long releaseTick = -1;
    private EffectTravel.Flight shot;
    private Location impact;
    private double releasedDamage;
    private boolean closing;

    public BloodRip(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot();
            range = Math.clamp(Wilds.number(this, "range", 8), 1, 24);
            damage = Math.clamp(Wilds.number(this, "damage", 45), 0, 1_000_000);
            target = BloodTargets.focus(this, range);
            if (target == null) return;
            start(false);
            if (isStarted() && !focused()) remove();
        });
    }

    private boolean focused() {
        return !closing && player.getWorld() == world && bPlayer.getCurrentSlot() == slot
                && CastChecks.maintain(this, true) && BloodTargets.focus(this, range) == target && !isRemoved();
    }

    private long requiredTicks() {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        double full = Math.max(1, Math.max(max == null ? target.getHealth() : max.getValue(), damage));
        long base = Math.clamp(Wilds.ticks(this, "charge", 140), 1, 12000);
        return WaterPace.ATTACK.ticks(Math.max(1L, (long) Math.ceil(base * target.getHealth() / full)));
    }

    public void release() {
        if (releaseTick >= 0 || closing || isRemoved()) return;
        if (!focused()) { remove(); return; }
        long required = requiredTicks();
        long age = getRunningTicks();
        if (age < Math.min(20, required) || age >= required + 120) { remove(); return; }
        double amount = damage * Math.min(1, age / (double) required);
        if (!Wilds.flag(this, "can-kill", true)) amount = Math.min(amount, target.getHealth() - 1);
        // Reserve the release before any callback can dispatch a second sneak-up.
        releaseTick = getCurrentTick();
        charge.close();
        if (!(amount > 0) || !focused() || !CastChecks.pay(this)) { remove(); return; }
        impact = BloodTargets.center(target);
        shot = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 1.15);
        releasedDamage = amount;
        ChatUtil.sendActionBar("", player);
        bPlayer.addCooldown(this);
    }

    private void hit() {
        if (!BloodTargets.eligible(this, target) || !target.getBoundingBox().expand(.15).contains(impact.toVector())) return;
        double amount = Wilds.flag(this, "can-kill", true) ? releasedDamage : Math.min(releasedDamage, target.getHealth() - 1);
        if (amount > 0 && DamageHandler.damageEntityConfirmed(target, amount, this) && CastChecks.permitted(this, impact)) {
            world.spawnParticle(Particle.BLOCK, impact, 24, .4, .4, .4, 0, Material.REDSTONE_BLOCK.createBlockData());
        }
    }

    public void switched(int nextSlot) {
        if (nextSlot != slot && releaseTick < 0) remove();
    }

    @Override public void progress() {
        if (releaseTick >= 0) {
            if (shot == null || player.getWorld() != world || !CastChecks.maintain(this, false)
                    || target.getWorld() != world || !target.isValid() || !shot.advance(this, impact)) { remove(); return; }
            BloodTargets.pulse(shot.head());
            if (shot.arrived()) {
                shot = null;
                hit();
                remove();
            }
            return;
        }
        if (!player.isSneaking() || !focused()) { remove(); return; }
        long required = requiredTicks();
        long age = getRunningTicks();
        if (age >= required + 120) { remove(); return; }
        double amount = Math.min(1, age / (double) required);
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        eye.setPitch(0);
        Vector side = eye.getDirection();
        Location hand = player.getLocation().add(-side.getZ() * .55, 1.3, side.getX() * .55).add(aim.multiply(.75));
        hand.setYaw(0);
        hand.setPitch(0);
        if (!CastChecks.permitted(this, hand)) charge.hide(0);
        else if (charge.due(0)) {
            float size = (float) (.065 + .095 * amount);
            Quaternionf rotation = new Quaternionf().rotateY(age * .14f).rotateZ(.7854f);
            var part = charge.pose(0, hand, Material.REDSTONE_BLOCK, size, size, size, rotation)
                    ? charge.place(0, hand, Material.REDSTONE_BLOCK) : null;
            if (part != null) {
                if (part.getTeleportDuration() == 0) {
                    part.setBrightness(new Display.Brightness(15, 15));
                    DisplayMotion.smooth(part);
                    part.setShadowRadius(0);
                }
                DisplayMotion.transform(part, new Transformation(rotation.transform(new Vector3f(-size / 2)), rotation,
                        new Vector3f(size), new Quaternionf()));
            }
        }
        if (age % 8 == 0 && !closing) {
            if (CastChecks.permitted(this, hand)) BloodTargets.pulse(hand);
            world.spawnParticle(Particle.SMOKE, BloodTargets.center(target), amount >= 1 ? 2 : 8, .15, .15, .15, .01);
            String detail = Math.round(amount * 100) + "%" + (age >= Math.min(required, 20) ? " · Release sneak" : "");
            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT, detail), player);
        }
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        charge.close();
        if (isStarted() && releaseTick < 0 && player.isOnline()) ChatUtil.sendActionBar("", player);
        super.remove();
    }

    @Override public String getName() { return "BloodRip"; }
    @Override public Location getLocation() { return shot != null ? shot.head() : player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, 2000L); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
