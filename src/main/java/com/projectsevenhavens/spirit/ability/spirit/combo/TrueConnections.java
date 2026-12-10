package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;
import java.util.List;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Automatic, non-persistent authorization for basic bending while both live tethers hold. */
public final class TrueConnections extends SpiritAbility implements ComboAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Combo.TrueConnections.";

    public TrueConnections(Player player) { super(player); }

    /**
     * This only substitutes for ordinary element membership at bind/cast admission.
     * Callers still enforce per-ability permission, toggles, cooldown and region protection.
     */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
        if (recipient == null || ability == null || !Bukkit.isPrimaryThread() || ability instanceof PassiveAbility) return false;
        Element element = ability.getElement();
        if (element != Element.AIR && element != Element.WATER && element != Element.EARTH && element != Element.FIRE) return false;
        var cfg = SpiritModule.getConfig();
        if (!cfg.getBoolean(PATH + "Enabled", true)
                || !cfg.getBoolean(PATH + "Lend." + element.getName(), true)) return false;
        return eligible(recipient) && !com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.received(recipient)
                && TetherAbility.hasChargedTether("LightTether", recipient)
                && TetherAbility.hasChargedTether("DarkTether", recipient);
    }

    private static boolean eligible(Player target) {
        return target.isValid() && target.isOnline() && !target.isDead() && !target.hasMetadata("NPC")
                && target.getGameMode() != GameMode.SPECTATOR;
    }

    public static void pulse() {
        if (!SpiritModule.getConfig().getBoolean(PATH + "Enabled", true)) return;
        var dark = TetherAbility.connectedPlayers("DarkTether");
        int count = 0;
        for (Player target : TetherAbility.connectedPlayerEntities("LightTether")) {
            if (count >= 128) break;
            if (!eligible(target) || !dark.contains(target.getUniqueId()) || com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.received(target)) continue;
            var prior = target.getPotionEffect(PotionEffectType.GLOWING);
            if (prior == null || (!prior.isInfinite() && prior.getAmplifier() == 0 && prior.getDuration() <= 3))
                target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 6, 0, true, false, false));
            count++;
        }
    }

    // The automatic registration is shown in combo help; no manual input opens the connection.
    @Override public Object createNewComboInstance(Player player) { return null; }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return new ArrayList<>(List.of(new AbilityInformation("LightTether", ClickType.SHIFT_DOWN),
                new AbilityInformation("DarkTether", ClickType.SHIFT_DOWN)));
    }
    @Override public void progress() {}
    @Override public String getName() { return "TrueConnections"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return 0; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}