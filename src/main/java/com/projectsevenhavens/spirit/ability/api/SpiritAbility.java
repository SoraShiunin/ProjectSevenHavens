package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.ElementalAbility;


import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;

public abstract class SpiritAbility extends ElementalAbility implements AddonAbility {

    public static final String OFFENSE = "Offense";
    public static final String DEFENSE = "Defense";
    public static final String MOBILITY = "Mobility";
    public static final String UTILITY = "Utility";
    public static final String PASSIVE = "Passive";


    private static final Map<Class<?>, Set<UUID>> OPENING = new HashMap<>();
    private final int inputSlot;

    public SpiritAbility(Player player) {
        super(player);
        inputSlot = player == null ? 0 : player.getInventory().getHeldItemSlot() + 1;
    }

    /** Permanent binds use slots 1–9. The selected Bukkit slot is zero-based. */
    protected final int inputSlot() { return inputSlot; }

    private static final Set<UUID> STARTING_CHANNELS = new HashSet<>();

    /** Sap and EnergyScreech cannot start inside each other's cancellable callbacks. */
    protected final boolean beginChannel() {
        return beginChannel(() -> true);
    }

    protected final boolean beginChannel(java.util.function.BooleanSupplier preflight) {
        return beginChannel(preflight, () -> true);
    }

    protected final boolean beginChannel(java.util.function.BooleanSupplier preflight,
                                         java.util.function.BooleanSupplier ready) {
        var id = player.getUniqueId();
        if (!STARTING_CHANNELS.add(id)) return false;
        boolean paid = false;
        try {
            int[] steps = new int[8];
            int count = BloodRules.connected_channel(
                    hasAbility(player, com.projectsevenhavens.spirit.ability.dark.Sap.class), steps);
            for (int i = 0; i < count; i++) {
                boolean accepted = switch (steps[i]) {
                    case BloodRules.CONNECTED_OP_NO_SCREECH ->
                            !hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.EnergyScreech.class);
                    case BloodRules.CONNECTED_OP_PREFLIGHT -> preflight.getAsBoolean();
                    case BloodRules.CONNECTED_OP_SELECT -> beginSelection();
                    case BloodRules.CONNECTED_OP_READY -> ready.getAsBoolean();
                    case BloodRules.CONNECTED_OP_LIVE -> !isRemoved();
                    case BloodRules.CONNECTED_OP_SPEND -> paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                    case BloodRules.CONNECTED_OP_ANNOUNCE -> {
                        com.projectsevenhavens.util.ChatUtil.castStarted(this);
                        yield true;
                    }
                    default -> throw new IllegalStateException("Unknown channel action");
                };
                if (!accepted) return false;
            }
            return paid;
        } finally {
            try {
                var effectGate278 = BloodGate.SpiritAbility_beginChannel_effect1.observe(paid);
                if (effectGate278.probe == 2) effectGate278 = effectGate278.observe(isStarted());
                if (effectGate278.probe == 3) effectGate278 = effectGate278.observe(isRemoved());
                if (effectGate278.accept()) remove();
            } finally {
                STARTING_CHANNELS.remove(id);
            }
        }
    }

    /** Reserve capacity across the cancellable start event. Selection itself is free. */
    protected final boolean beginSelection() {
        return beginSelection(true);
    }

    protected final boolean beginSelection(boolean uniquePerPlayer) {
        var type = getClass();
        var opening = OPENING.computeIfAbsent(type, ignored -> new HashSet<>());
        var id = player.getUniqueId();
        var decision820 = BloodGate.SpiritAbility_beginSelection_decision1.observe(BloodRules.tether_reserve(uniquePerPlayer, uniquePerPlayer && hasAbility(player, type), getAbilities(type).size(), opening.size(), opening.contains(id)));
        if (decision820.probe == 2) decision820 = decision820.observe(opening.add(id));
        if (decision820.accept()) return false;
        try {
            start(false);
            var decision821 = BloodGate.SpiritAbility_beginSelection_decision2.observe(isStarted());
            if (decision821.probe == 2) decision821 = decision821.observe(isRemoved());
            return decision821.accept();
        } finally {
            opening.remove(id);
            if (opening.isEmpty()) OPENING.remove(type);
        }
    }

    protected final boolean selectedAtOrigin(org.bukkit.World world) {
        var decision822 = BloodGate.SpiritAbility_selectedAtOrigin_decision1.observe(isRemoved());
        if (decision822.probe == 2) decision822 = decision822.observe(bPlayer != null);
        if (decision822.probe == 3) decision822 = decision822.observe(BloodRules.spirits_origin(player.isOnline(), player.isValid(), player.isDead(), player.getWorld() == world, player.getInventory().getHeldItemSlot(), inputSlot, getName().equalsIgnoreCase(bPlayer.getAbilities().get(inputSlot))));
        return decision822.accept();
    }

    @Override
    public Element getElement() {
        return SpiritElement.NEUTRAL;
    }

    @Override
    public boolean isEnabled() {
        String category = AbilityHelp.category(this);
        SpiritElement element = (SpiritElement) getElement();
        return SpiritModule.getConfig().getBoolean(
                "Abilities.Spirits." + element.getConfigName() + category + "." + getName() + ".Enabled");
    }

    @Override
    public String getAuthor() {
        return this.getElement().getColor().toString() + "" + SpiritModule.plugin.getDescription().getAuthors();
    }

    @Override
    public String getVersion() {
        return this.getElement().getColor().toString() + SpiritModule.plugin.getDescription().getVersion();
    }

    @Override
    public String getDescription() {
        String type = getAbilityType() + (this instanceof ComboAbility ? " Combo" : "");
        String description = getHelpText("Description");
        return ChatColor.BOLD + type + (description.isBlank() ? "" : ": " + ChatColor.WHITE + description);
    }

    @Override
    public String getInstructions() {
        String instructions = getHelpText("Instructions");
        return instructions.isBlank() ? "" : getElement().getColor() + instructions;
    }

    private String getHelpText(String field) {
        SpiritElement element = (SpiritElement) getElement();
        if (getName().equals("Exchange")) {
            return AbilityHelp.text(this, field, element.getName(), "Primal", element.getConfigName());
        }
        return AbilityHelp.text(this, field, element.getName(), element.getConfigName());
    }

    @Override
    public void load() {}
    @Override
    public void stop() {}

    public abstract String getAbilityType();
}
