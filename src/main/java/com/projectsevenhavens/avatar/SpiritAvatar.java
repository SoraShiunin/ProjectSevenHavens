package com.projectsevenhavens.avatar;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectTypeCategory;

/** An active PrimalLink can awaken the recipient's normal state once per health dip. */
public final class SpiritAvatar extends AvatarAbility implements PassiveAbility {
    private boolean armed = true;
    private AvatarState awakened;

    public SpiritAvatar(Player player) {
        super(player);
        // PassiveManager starts the instance after construction.
    }

    /** A permission can return during a session without an element change or rejoin. */
    public static void onLink(Player recipient) {
        if (hasAbility(recipient, SpiritAvatar.class) || !recipient.hasPermission("bending.avatar")) return;
        var passive = getAbility(SpiritAvatar.class);
        if (PassiveManager.hasPassive(recipient, passive)) new SpiritAvatar(recipient).start();
    }

    private boolean linked() {
        return CastChecks.active(this) && PrimalConnectionLease.received(player) && bPlayer.hasElement(Element.AVATAR)
                && PassiveManager.hasPassive(player, this) && bPlayer.canUsePassive(this)
                && !isRemoved();
    }

    @Override public void progress() {
        var maximum = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) { release(); return; }
        double threshold = maximum.getValue() * Math.clamp(Wilds.number(this, "health-threshold", .3), .01, 1);
        if (awakened != null && awakened.isRemoved()) awakened = null;
        if (player.getHealth() >= threshold) {
            armed = true;
            if (awakened != null && !linked()) release();
            return;
        }
        if (!linked()) { release(); return; }
        if (!armed) return;
        AvatarState state = getAbility(player, AvatarState.class);
        if (state == null) {
            var definition = getAbility(AvatarState.class);
            if (definition == null || bPlayer.isOnCooldown(definition) || !Stamina.canAffordActivation(player, definition)
                    || !bPlayer.canBendIgnoreBinds(definition) || !linked() || hasAbility(player, AvatarState.class)) return;
            state = new AvatarState(player);
            if (!CastChecks.active(state)) return;
            awakened = state;
            if (!linked() || getAbility(player, AvatarState.class) != state) {
                release();
                return;
            }
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 24, .5, .5, .5, .02);
        }
        if (!CastChecks.active(state)) return;
        armed = false;
        for (var effect : player.getActivePotionEffects()) {
            if (effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL) continue;
            if (!linked() || !CastChecks.active(state)) break;
            player.removePotionEffect(effect.getType());
        }
    }

    void reset() {
        armed = true;
        release();
    }

    private void release() {
        AvatarState owned = awakened;
        awakened = null;
        if (owned != null && !owned.isRemoved()) owned.remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { release(); }
    }

    @Override public String getName() { return "SpiritAvatar"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return 0; }
    @Override public boolean isInstantiable() { return true; }
    @Override public boolean isProgressable() { return true; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
}
