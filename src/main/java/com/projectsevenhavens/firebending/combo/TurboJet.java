package com.projectsevenhavens.firebending.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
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

/** HeatControl down, Jets up. One horizontal hop with a small lift. */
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

    private void launch() {
        cooldown = Wilds.cooldown(this, 800);
        Vector motion = CastChecks.horizontal(player).multiply(Math.clamp(Wilds.number(this, "speed", 1.5), .1, 2))
                .setY(Math.clamp(Wilds.number(this, "lift", .45), .1, .7));
        if (!CastChecks.canMove(this, player, motion)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!JetInputs.thrust(this, motion, () -> bPlayer.canBendIgnoreBinds(this)
                && bPlayer.canBendWithWeapons(getElement()) && CastChecks.active(this) && Stamina.spend(this, false))) {
            remove();
            return;
        }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
        Location feet = player.getLocation();
        if (!CastChecks.permitted(this, feet) || reactAt(feet)) return;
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
