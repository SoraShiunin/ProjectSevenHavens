package com.projectsevenhavens.spirit.ability.spirit.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

    private static final List<Element> BASIC = List.of(Element.AIR, Element.WATER, Element.EARTH, Element.FIRE);
    private static final Map<UUID, Connection> JOINED = new HashMap<>();
    private static boolean clearing;
    private static long generation;

    // Each admission owns its own glow, including a new login with the same UUID.
    private static final class Connection {
        final Player target;
        final TetherAbility light;
        final int elements;
        private long renewAt;
        Connection(Player target, TetherAbility light, int elements) {
            this.target = target;
            this.light = light;
            this.elements = elements;
        }

        boolean current(Player player, TetherAbility source, int mask) {
            return BloodRules.tether_current(target == player, light == source, elements, mask, getCurrentTick(), renewAt);
        }
    }

    private static int enabledElements() {
        return enabledElements(-1);
    }

    private static int enabledElements(int requested) {
        var config = SpiritModule.getConfig();
        if (!config.getBoolean(PATH + "Enabled", BloodTuning.Read_TrueConnections_Enabled)) return 0;
        return BloodRules.finalsymbiosis_elements(
                config.getBoolean(PATH + "Lend." + BASIC.get(0).getName(), true),
                config.getBoolean(PATH + "Lend." + BASIC.get(1).getName(), true),
                config.getBoolean(PATH + "Lend." + BASIC.get(2).getName(), true),
                config.getBoolean(PATH + "Lend." + BASIC.get(3).getName(), true), requested);
    }

    public TrueConnections(Player player) { super(player); }

    /** Presentation reads the current admission without creating or renewing a loan. */
    public static boolean awakened(Player recipient) {
        Connection current = JOINED.get(recipient.getUniqueId());
        var decision978 = BloodGate.TrueConnections_awakened_decision1.observe(clearing);
        if (decision978.probe == 2) decision978 = decision978.observe(current != null);
        if (decision978.probe == 3) decision978 = decision978.observe(current.target == recipient);
        if (decision978.probe == 4) decision978 = decision978.observe(current.light.isRemoved());
        if (decision978.probe == 5) decision978 = decision978.observe(PrimalConnectionLease.occupied(recipient));
        if (decision978.probe == 6) decision978 = decision978.observe(current.current(recipient, current.light, current.elements));
        return decision978.accept();
    }

    /** Element snapshot for one browser view. Never admit, extend or close a loan here. */
    public static Set<Element> displayedElements(Player recipient) {
        var liveBranch589 = BloodGate.TrueConnections_displayedElements_branch1.observe(recipient == null);
        if (liveBranch589.probe == 2) liveBranch589 = liveBranch589.observe(Bukkit.isPrimaryThread());
        if (liveBranch589.probe == 3) liveBranch589 = liveBranch589.observe(awakened(recipient));
        if (liveBranch589.probe == 4) liveBranch589 = liveBranch589.observe(recipient.isOnline());
        if (liveBranch589.probe == 5) liveBranch589 = liveBranch589.observe(recipient.isValid());
        if (liveBranch589.probe == 6) liveBranch589 = liveBranch589.observe(recipient.isDead());
        if (liveBranch589.probe == 7) liveBranch589 = liveBranch589.observe(recipient.hasMetadata("NPC"));
        if (liveBranch589.probe == 8) liveBranch589 = liveBranch589.observe(Bukkit.getPlayer(recipient.getUniqueId()) != recipient);
        if (liveBranch589.probe == 9) liveBranch589 = liveBranch589.observe(recipient.getGameMode() == GameMode.SPECTATOR);
        if (liveBranch589.accept())
            return Set.of();
        var current = JOINED.get(recipient.getUniqueId());
        int mask = enabledElements();
        var gate2096 = BloodGate.TrueConnections_displayedElements_gate1.observe(current == null);
        if (gate2096.probe == 2) gate2096 = gate2096.observe(current.current(recipient, TetherAbility.displayedSource("LightTether", recipient), mask));
        if (gate2096.probe == 3) gate2096 = gate2096.observe(TetherAbility.displayedSource("DarkTether", recipient) == null);
        if (gate2096.accept()) return Set.of();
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
        var gate2097 = BloodGate.TrueConnections_lendsElement_gate1.observe(recipient == null);
        if (gate2097.probe == 2) gate2097 = gate2097.observe(ability == null);
        if (gate2097.probe == 3) gate2097 = gate2097.observe(Bukkit.isPrimaryThread());
        if (gate2097.probe == 4) gate2097 = gate2097.observe(ability instanceof PassiveAbility);
        if (gate2097.accept()) return false;
        int bit = BASIC.indexOf(ability.getElement());
        var gate2098 = BloodGate.TrueConnections_lendsElement_gate2.observe(clearing);
        if (gate2098.probe == 2) gate2098 = gate2098.observe(bit < 0);
        if (gate2098.probe == 3) gate2098 = gate2098.observe(TetherAbility.hasIncoming(recipient));
        if (gate2098.accept()) return false;
        int mask = enabledElements(bit);
        long before = generation;
        var light = mask == 0 ? null : connectionSource(recipient);
        return switch (BloodRules.connected_loan(mask, light != null, before, generation, allowAdmission)) {
            case BloodRules.CONNECTED_OP_ADMIT -> admit(recipient, light, mask) != null;
            case BloodRules.CONNECTED_OP_LOOKUP -> {
                var existing = JOINED.get(recipient.getUniqueId());
                yield existing != null && existing.current(recipient, light, mask);
            }
            default -> false;
        };
    }

    private static TetherAbility connectionSource(Player recipient) {
        if (!eligible(recipient)) return null;
        var light = TetherAbility.sourceOf("LightTether", recipient);
        return light != null && TetherAbility.hasChargedTether("DarkTether", recipient)
                && !light.isRemoved() ? light : null;
    }

    private static boolean eligible(Player target) {
        var policy = BloodGate.TrueConnections_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target.isValid();
                case 2 -> target.isOnline();
                case 3 -> target.isDead();
                case 4 -> target.hasMetadata("NPC");
                case 5 -> target.getGameMode() != GameMode.SPECTATOR;
                case 6 -> BendingPlayer.getBendingPlayer(target) != null;
                case 7 -> PrimalConnectionLease.received(target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Main-thread only. Admission between pulses uses the same slots as the automatic combo.
    private static Connection admit(Player target, TetherAbility light, int mask) {
        UUID id = target.getUniqueId();
        Connection existing = JOINED.get(id);
        var gate2099 = BloodGate.TrueConnections_admit_gate1.observe(existing != null);
        if (gate2099.probe == 2) gate2099 = gate2099.observe(existing.current(target, light, mask));
        if (gate2099.accept()) return existing;
        long before = generation;
        if (existing != null) close(existing);
        long[] deadline = new long[1];
        if (!BloodRules.finalsymbiosis_admit(existing != null, generation == before, JOINED.containsKey(id),
                existing != null && light.isRemoved(), JOINED.size(), clearing, getCurrentTick(), deadline)) return null;
        Connection connection = new Connection(target, light, mask);
        connection.renewAt = deadline[0];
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
        var gate2100 = BloodGate.TrueConnections_pulse_gate1.observe(clearing);
        if (gate2100.probe == 2) gate2100 = gate2100.observe(Bukkit.isPrimaryThread());
        if (gate2100.accept()) return;
        var recipients = TetherAbility.connectedRecipients();
        if (recipients.isEmpty() && JOINED.isEmpty()) return;
        int mask = enabledElements();
        int[] steps = new int[3];
        int count = BloodRules.connected_pulse(mask, recipients.size(), JOINED.size(), steps);
        long before = generation;
        var candidates = new HashMap<Player, TetherAbility>();
        for (int i = 0; i < count; i++) {
            switch (steps[i]) {
                case BloodRules.CONNECTED_OP_REVOKE_ALL -> clearConnections();
                case BloodRules.CONNECTED_OP_COLLECT -> {
                    for (Player target : recipients) {
                        var light = connectionSource(target);
                        if (light != null) candidates.put(target, light);
                    }
                }
                case BloodRules.CONNECTED_OP_EXPIRE -> {
                    // Snapshot only after collection. Hooks may have changed the live admissions.
                    for (Connection connection : List.copyOf(JOINED.values())) {
                        if (generation != before) return;
                        if (!connection.current(connection.target, candidates.get(connection.target), mask)) close(connection);
                    }
                }
                case BloodRules.CONNECTED_OP_RENEW -> {
                    for (var entry : candidates.entrySet()) {
                        if (generation != before) return;
                        Player target = entry.getKey();
                        var gate2101 = BloodGate.TrueConnections_pulse_gate2.observe(entry.getValue().isRemoved());
                        if (gate2101.probe == 2) gate2101 = gate2101.observe(eligible(target));
                        if (gate2101.accept()) continue;
                        Connection connection = admit(target, entry.getValue(), mask);
                        if (connection != null) SpiritBuffs.maintain(target, connection, PotionEffectType.GLOWING, 0);
                    }
                }
                default -> throw new IllegalStateException("Unknown element loan action");
            }
        }
    }

    // The automatic registration is shown in combo help; no manual input opens the connection.
    @Override public Object createNewComboInstance(Player player) { return null; }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_TRUE_CONNECTIONS);
    }
    @Override public void progress() {}
    @Override public String getName() { return "TrueConnections"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_TrueConnections_Enabled); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.TrueConnections.getCooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TrueConnections.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.TrueConnections.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.TrueConnections.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.TrueConnections.isIgniteAbility; }
}
