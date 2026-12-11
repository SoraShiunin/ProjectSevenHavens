package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** Automatic, non-persistent authorization for basic bending while both live tethers hold. */
public final class TrueConnections extends SpiritAbility implements ComboAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Combo.TrueConnections.";

    private static final int MAX_JOINED = 128;
    private static final List<Element> BASIC = List.of(Element.AIR, Element.WATER, Element.EARTH, Element.FIRE);
    private static final Map<UUID, Connection> JOINED = new HashMap<>();
    private static boolean clearing;
    private static long generation;

    // Each admission owns its own glow, including a new login with the same UUID.
    private static final class Connection {
        final Player target;
        Connection(Player target) { this.target = target; }
    }

    public TrueConnections(Player player) { super(player); }

    /**
     * This only substitutes for ordinary element membership at bind/cast admission.
     * Callers still enforce per-ability permission, toggles, cooldown and region protection.
     */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
        if (recipient == null || ability == null || !Bukkit.isPrimaryThread() || ability instanceof PassiveAbility) return false;
        Element element = ability.getElement();
        if (clearing || (element != Element.AIR && element != Element.WATER
                && element != Element.EARTH && element != Element.FIRE)) return false;
        long before = generation;
        var cfg = SpiritModule.getConfig();
        if (!cfg.getBoolean(PATH + "Enabled", true)
                || !cfg.getBoolean(PATH + "Lend." + element.getName(), true)) return false;
        if (!eligible(recipient) || !TetherAbility.hasChargedTether("LightTether", recipient)
                || !TetherAbility.hasChargedTether("DarkTether", recipient)) return false;
        return generation == before && admit(recipient) != null;
    }

    private static boolean eligible(Player target) {
        return target.isValid() && target.isOnline() && !target.isDead() && !target.hasMetadata("NPC")
                && target.getGameMode() != GameMode.SPECTATOR && BendingPlayer.getBendingPlayer(target) != null
                && !PrimalConnectionLease.received(target);
    }

    // Main-thread only. Admission between pulses uses the same slots as the automatic combo.
    private static Connection admit(Player target) {
        UUID id = target.getUniqueId();
        Connection existing = JOINED.get(id);
        if (existing != null) return existing.target == target ? existing : null;
        if (JOINED.size() >= MAX_JOINED || clearing) return null;
        Connection connection = new Connection(target);
        JOINED.put(id, connection);
        return connection;
    }

    private static void close(Connection connection) {
        if (JOINED.remove(connection.target.getUniqueId(), connection))
            SpiritBuffs.release(connection.target, connection, PotionEffectType.GLOWING);
    }

    public static void clearConnections() {
        if (clearing) return;
        clearing = true;
        generation++;
        try {
            for (Connection connection : List.copyOf(JOINED.values())) close(connection);
        } finally {
            clearing = false;
        }
    }

    public static void pulse() {
        if (clearing || !Bukkit.isPrimaryThread()) return;
        var cfg = SpiritModule.getConfig();
        if (!cfg.getBoolean(PATH + "Enabled", true)
                || BASIC.stream().noneMatch(element -> cfg.getBoolean(PATH + "Lend." + element.getName(), true))) {
            clearConnections();
            return;
        }
        // A protection or potion callback can synchronously tear down the module.
        long before = generation;
        var dark = TetherAbility.connectedPlayers("DarkTether");
        var candidates = new HashMap<UUID, Player>();
        for (Player target : TetherAbility.connectedPlayerEntities("LightTether")) {
            UUID id = target.getUniqueId();
            if (dark.contains(id) && eligible(target)) candidates.put(id, target);
        }

        // Retain live admissions before filling vacancies, regardless of iteration order.
        for (Connection connection : List.copyOf(JOINED.values())) {
            if (generation != before) return;
            if (candidates.get(connection.target.getUniqueId()) != connection.target) close(connection);
        }
        for (Player target : candidates.values()) {
            if (generation != before) return;
            Connection connection = admit(target);
            if (connection != null) SpiritBuffs.maintain(target, connection, PotionEffectType.GLOWING, 0);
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
