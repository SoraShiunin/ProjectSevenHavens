package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;

public class TempSpectator {

    private static Map<UUID, TempSpectator> MAP = new HashMap<>();

    private Player player;
    private BendingPlayer bPlayer;

    private GameMode gamemode;
    private float flySpeed;
    private boolean canFly;
    private boolean wasFlying;

    private TempSpectator(Player player) {
        this.player = player;
        this.bPlayer = BendingPlayer.getBendingPlayer(player);

        MAP.put(player.getUniqueId(), this);
    }

    public void spectator() {
        var gate2192 = BloodGate.TempSpectator_spectator_gate1.observe(this.player.getGameMode() == GameMode.SPECTATOR);
        if (gate2192.probe == 2) gate2192 = gate2192.observe(gamemode != null);
        if (gate2192.accept()) return;

        this.gamemode = player.getGameMode();
        this.canFly = player.getAllowFlight();
        this.wasFlying = player.isFlying();
        this.flySpeed = player.getFlySpeed();

        this.player.setGameMode(GameMode.SPECTATOR);
        if (!isSpectator()) gamemode = null;
    }

    public void revert() {
        var gate2193 = BloodGate.TempSpectator_revert_gate1.observe(gamemode == null);
        if (gate2193.probe == 2) gate2193 = gate2193.observe(isSpectator());
        if (gate2193.accept()) return;
        this.player.setSpectatorTarget(null);
        this.player.setGameMode(this.gamemode);
        if (player.getGameMode() != gamemode) return;
        gamemode = null;
        this.player.setAllowFlight(this.canFly || this.wasFlying);
        this.player.setFlying(this.wasFlying);
        this.player.setFlySpeed(this.flySpeed);

        this.player.showPlayer(ProjectSevenHavens.plugin, this.player); //Fixes a vanilla bug where the player is invisible after switching from
                                                                  //spectator to survival
    }

    public boolean isSpectator() {
        return this.player.getGameMode() == GameMode.SPECTATOR;
    }

    public boolean canBend(CoreAbility ability, boolean ignoreBinds, boolean ignoreCooldowns) {
        List<String> disabledWorlds = ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds");
        Location playerLoc = this.player.getLocation();

        var effectGate415 = BloodGate.TempSpectator_canBend_effect1.observe(bPlayer == null);
        if (effectGate415.probe == 2) effectGate415 = effectGate415.observe(this.player.isOnline());
        if (effectGate415.probe == 3) effectGate415 = effectGate415.observe(this.player.isDead());
        if (effectGate415.accept())
            return false;
        var effectGate416 = BloodGate.TempSpectator_canBend_effect2.observe(ignoreBinds);
        if (effectGate416.probe == 2) effectGate416 = effectGate416.observe(bPlayer.canBind(ability));
        if (effectGate416.accept())
            return false;
        var effectGate417 = BloodGate.TempSpectator_canBend_effect3.observe(ability.getPlayer() != null);
        if (effectGate417.probe == 2) effectGate417 = effectGate417.observe(ability.getLocation() != null);
        if (effectGate417.probe == 3) effectGate417 = effectGate417.observe(ability.getLocation().getWorld().equals(this.player.getWorld()));
        if (effectGate417.accept())
            return false;
        var effectGate418 = BloodGate.TempSpectator_canBend_effect4.observe(ignoreCooldowns);
        if (effectGate418.probe == 2) effectGate418 = effectGate418.observe(bPlayer.isOnCooldown(ability.getName()));
        if (effectGate418.accept())
            return false;
        if (!BloodRules.tether_bend(ignoreBinds, !ignoreBinds && ability.getName().equals(bPlayer.getBoundAbilityName()),
                disabledWorlds.contains(this.player.getWorld().getName()), Commands.isToggledForAll,
                bPlayer.isToggled(), bPlayer.isElementToggled(ability.getElement()))) return false;

        var gate2194 = BloodGate.TempSpectator_canBend_gate1.observe(ignoreCooldowns);
        if (gate2194.probe == 2) gate2194 = gate2194.observe(bPlayer.getCooldowns().containsKey(ability.getName()));
        if (gate2194.accept()) {
            if (System.currentTimeMillis() - bPlayer.getCooldowns().get(ability.getName()).getCooldown() <= ConfigManager.ownerSettings().getLong("Properties.GlobalCooldown")) {
                return false;
            }

            bPlayer.getCooldowns().remove(ability.getName());
        }

        var effectGate419 = BloodGate.TempSpectator_canBend_effect5.observe(bPlayer.isChiBlocked());
        if (effectGate419.probe == 2) effectGate419 = effectGate419.observe(bPlayer.isParalyzed());
        if (effectGate419.probe == 3) effectGate419 = effectGate419.observe(bPlayer.isBloodbent());
        if (effectGate419.probe == 4) effectGate419 = effectGate419.observe(bPlayer.isControlledByMetalClips());
        if (effectGate419.accept())
            return false;
        if (RegionProtection.isRegionProtected(this.player, playerLoc, ability)) {
            return false;
        }

        return true;
    }

    public boolean canBend(CoreAbility ability) {
        return canBend(ability, false, false);
    }

    public boolean canBendIgnoreBinds(CoreAbility ability) {
        return canBend(ability, true, false);
    }

    public boolean canBendIgnoreBindsCooldowns(CoreAbility ability) {
        return canBend(ability, true, true);
    }

    public boolean canBendIgnoreCooldowns(CoreAbility ability) {
        return canBend(ability, false, true);
    }

    public static TempSpectator create(Player player) {
        if (MAP.containsKey(player.getUniqueId())) {
            return MAP.get(player.getUniqueId());
        }

        return new TempSpectator(player);
    }

    public static void destroy(Player player) {
        TempSpectator spectator = MAP.get(player.getUniqueId());
        var gate2195 = BloodGate.TempSpectator_destroy_gate1.observe(spectator != null);
        if (gate2195.probe == 2) gate2195 = gate2195.observe(spectator.player == player);
        if (gate2195.probe == 3) gate2195 = gate2195.observe(spectator.isSpectator());
        if (gate2195.accept()) {
            spectator.revert();
        }
        var liveBranch635 = BloodGate.TempSpectator_destroy_branch1.observe(spectator != null);
        if (liveBranch635.probe == 2) liveBranch635 = liveBranch635.observe(spectator.player == player);
        if (liveBranch635.accept()) MAP.remove(player.getUniqueId(), spectator);
    }
}
