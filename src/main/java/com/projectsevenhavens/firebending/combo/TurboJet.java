package com.projectsevenhavens.firebending.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.firebending.JetInputs;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** HeatControl down, Jets up. Hold Back in midair to shed horizontal speed instead. */
public final class TurboJet extends FireAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private long cooldown;

    public TurboJet(Player player) {
        super(player);
        if (bPlayer == null || hasAbility(player, TurboJet.class) || !JetInputs.available(this)
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (bPlayer.canBendIgnoreBinds(this)) launch();
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally { OPENING.remove(player.getUniqueId()); }
    }

    private boolean freeFall() {
        return !player.isOnGround() && !player.isInWater() && !player.isSwimming() && !player.isFlying()
                && !player.isInsideVehicle() && !player.isClimbing() && !player.isGliding() && !player.isRiptiding()
                && !bPlayer.isBloodbent() && !bPlayer.isControlledByMetalClips() && !bPlayer.isParalyzed()
                && !player.getLocation().getBlock().isLiquid();
    }

    private void launch() {
        cooldown = Wilds.cooldown(this, 800);
        boolean brake = !player.isOnGround() && player.getCurrentInput().isBackward();
        Vector before = player.getVelocity();
        Vector motion;
        if (brake) {
            double threshold = Math.clamp(Wilds.number(this, "brake-minimum", .25), .05, 2);
            if (!freeFall() || before.clone().setY(0).lengthSquared() < threshold * threshold) return;
            motion = before.clone().multiply(Math.clamp(Wilds.number(this, "brake-retained", .45), .1, .95))
                    .setY(before.getY());
        } else {
            motion = CastChecks.horizontal(player).multiply(Math.clamp(Wilds.number(this, "speed", 1.5), .1, 2))
                    .setY(Math.clamp(Wilds.number(this, "lift", .45), .1, .7));
        }
        if (!CastChecks.canMove(this, player, motion)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!JetInputs.thrust(this, motion.clone(), actual -> (!brake || actual.equals(motion)
                && freeFall() && before.equals(player.getVelocity())) && bPlayer.canBendIgnoreBinds(this)
                && bPlayer.canBendWithWeapons(getElement()) && CastChecks.active(this) && Stamina.spend(this, false))) {
            remove();
            return;
        }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
        Location feet = player.getLocation();
        if (!CastChecks.permitted(this, feet) || reactAt(feet)) return;
        if (brake) {
            Vector side = new Vector(-before.getZ(), 0, before.getX()).normalize();
            for (int i = -3; i <= 3; i++) {
                Location flare = feet.clone().add(side.clone().multiply(i * .15));
                if (CastChecks.permitted(this, flare)) playFirebendingParticles(flare, 2, .04, .03, .04);
            }
            if (getConfig().getBoolean("Properties.Fire.PlaySound"))
                feet.getWorld().playSound(feet, Sound.BLOCK_FIRE_EXTINGUISH, .45f, .72f);
            return;
        }
        playFirebendingParticles(feet, 8, .15, .15, .15);
        playFirebendingSound(feet);
    }

    @Override public Object createNewComboInstance(Player player) { return new TurboJet(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public void progress() { remove(); }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "TurboJet"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
}
