package com.projectsevenhavens.spirit.ability.api;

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
            if (hasAbility(player, com.projectsevenhavens.spirit.ability.dark.Sap.class)
                    || hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.EnergyScreech.class)) return false;
            if (!preflight.getAsBoolean() || !beginSelection()) return false;
            // A start listener can change the selected slot or invalidate a reserved food payment.
            if (!ready.getAsBoolean() || isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) return false;
            paid = true;
            com.projectsevenhavens.util.ChatUtil.castStarted(this);
            return !isRemoved();
        } finally {
            try {
                if (!paid && isStarted() && !isRemoved()) remove();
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
        if ((uniquePerPlayer && hasAbility(player, type)) || getAbilities(type).size() + opening.size() >= 256 || !opening.add(id)) return false;
        try {
            start(false);
            return isStarted() && !isRemoved();
        } finally {
            opening.remove(id);
            if (opening.isEmpty()) OPENING.remove(type);
        }
    }

    protected final boolean selectedAtOrigin(org.bukkit.World world) {
        return !isRemoved() && bPlayer != null && player.isOnline() && player.isValid() && !player.isDead()
                && player.getWorld() == world && player.getInventory().getHeldItemSlot() + 1 == inputSlot
                && getName().equalsIgnoreCase(bPlayer.getAbilities().get(inputSlot));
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
