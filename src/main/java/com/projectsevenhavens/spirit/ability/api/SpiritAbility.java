package com.projectsevenhavens.spirit.ability.api;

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


    public SpiritAbility(Player player) {
        super(player);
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
