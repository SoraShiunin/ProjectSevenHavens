package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        final TetherAbility light;
        final int elements;
        final long renewAt = getCurrentTick() + 9000;
        Connection(Player target, TetherAbility light, int elements) {
            this.target = target;
            this.light = light;
            this.elements = elements;
        }

        boolean current(Player player, TetherAbility source, int mask) {
            return target == player && light == source && mask == elements && getCurrentTick() < renewAt;
        }
    }

    private static int enabledElements() {
        var config = SpiritModule.getConfig();
        if (!config.getBoolean(PATH + "Enabled", true)) return 0;
        int mask = 0;
        for (int i = 0; i < BASIC.size(); i++)
            if (config.getBoolean(PATH + "Lend." + BASIC.get(i).getName(), true)) mask |= 1 << i;
        return mask;
    }

    public TrueConnections(Player player) { super(player); }

    /** Presentation reads the current admission without creating or renewing a loan. */
    public static boolean awakened(Player recipient) {
        Connection current = JOINED.get(recipient.getUniqueId());
        return !clearing && current != null && current.target == recipient && !current.light.isRemoved()
                && !PrimalConnectionLease.occupied(recipient) && getCurrentTick() < current.renewAt;
    }

    /** Element snapshot for one browser view. Never admit, extend or close a loan here. */
    public static Set<Element> displayedElements(Player recipient) {
        if (recipient == null || !Bukkit.isPrimaryThread() || !awakened(recipient)
                || !recipient.isOnline() || !recipient.isValid() || recipient.isDead() || recipient.hasMetadata("NPC")
                || Bukkit.getPlayer(recipient.getUniqueId()) != recipient || recipient.getGameMode() == GameMode.SPECTATOR)
            return Set.of();
        var current = JOINED.get(recipient.getUniqueId());
        int mask = enabledElements();
        if (current == null || !current.current(recipient, TetherAbility.displayedSource("LightTether", recipient), mask)
                || TetherAbility.displayedSource("DarkTether", recipient) == null) return Set.of();
        var elements = new java.util.HashSet<Element>();
        for (int i = 0; i < BASIC.size(); i++) if ((mask & (1 << i)) != 0) elements.add(BASIC.get(i));
        return Set.copyOf(elements);
    }

    /**
     * This only substitutes for ordinary element membership at bind/cast admission.
     * Callers still enforce per-ability permission, toggles, cooldown and region protection.
     */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
		return lendsElement(recipient, ability, true);
	}

	/** Listing commands can see an existing loan without opening, closing or renewing a connection. */
	public static boolean lendsElement(Player recipient, CoreAbility ability, boolean allowAdmission) {
        if (recipient == null || ability == null || !Bukkit.isPrimaryThread() || ability instanceof PassiveAbility) return false;
        int bit = BASIC.indexOf(ability.getElement());
        if (clearing || bit < 0 || !TetherAbility.hasIncoming(recipient)) return false;
        int mask = enabledElements();
        if ((mask & (1 << bit)) == 0) return false;
        long before = generation;
        var light = connectionSource(recipient);
        if (light == null || generation != before) return false;
		if (allowAdmission) return admit(recipient, light, mask) != null;
		var existing = JOINED.get(recipient.getUniqueId());
		return existing != null && existing.current(recipient, light, mask);
    }

    private static TetherAbility connectionSource(Player recipient) {
        if (!eligible(recipient)) return null;
        var light = TetherAbility.sourceOf("LightTether", recipient);
        return light != null && TetherAbility.hasChargedTether("DarkTether", recipient)
                && !light.isRemoved() ? light : null;
    }

    private static boolean eligible(Player target) {
        return target.isValid() && target.isOnline() && !target.isDead() && !target.hasMetadata("NPC")
                && target.getGameMode() != GameMode.SPECTATOR && BendingPlayer.getBendingPlayer(target) != null
                && !PrimalConnectionLease.received(target);
    }

    // Main-thread only. Admission between pulses uses the same slots as the automatic combo.
    private static Connection admit(Player target, TetherAbility light, int mask) {
        UUID id = target.getUniqueId();
        Connection existing = JOINED.get(id);
        if (existing != null) {
            if (existing.current(target, light, mask)) return existing;
            long before = generation;
            close(existing);
            if (generation != before || JOINED.containsKey(id) || light.isRemoved()) return null;
        }
        if (JOINED.size() >= MAX_JOINED || clearing) return null;
        Connection connection = new Connection(target, light, mask);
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
        var recipients = TetherAbility.connectedRecipients();
        // A broken link still needs its glow and borrowed elements revoked this tick.
        if (recipients.isEmpty() && JOINED.isEmpty()) return;
        int mask = enabledElements();
        if (mask == 0) {
            if (!JOINED.isEmpty()) clearConnections();
            return;
        }
        long before = generation;
        var candidates = new HashMap<Player, TetherAbility>();
        for (Player target : recipients) {
            var light = connectionSource(target);
            if (light != null) candidates.put(target, light);
        }
        for (Connection connection : List.copyOf(JOINED.values())) {
            if (generation != before) return;
            if (!connection.current(connection.target, candidates.get(connection.target), mask)) close(connection);
        }
        for (var entry : candidates.entrySet()) {
            if (generation != before) return;
            Player target = entry.getKey();
            if (entry.getValue().isRemoved() || !eligible(target)) continue;
            Connection connection = admit(target, entry.getValue(), mask);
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
