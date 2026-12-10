package com.projectsevenhavens.spirit.ability.api;

import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;

import com.projectsevenhavens.spirit.SpiritModule;

public abstract class WaterAbility extends com.projectsevenhavens.ability.WaterAbility implements AddonAbility {

    public static final String OFFENSE = "Offense";
    public static final String DEFENSE = "Defense";
    public static final String MOBILITY = "Mobility";
    public static final String UTILITY = "Utility";


    public WaterAbility(Player player) {
        super(player);
    }

    @Override
    public boolean isEnabled() {
        String combo = this instanceof ComboAbility ? ".Combo" : "";
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Water" + combo + "." + getName() + ".Enabled");
    }

    @Override
    public String getVersion() {
        return this.getElement().getColor().toString() + SpiritModule.plugin.getDescription().getVersion();
    }

    @Override
    public String getDescription() {
        return AbilityHelp.text(this, "Description", "Water", getElement().getName());
    }

    @Override
    public String getInstructions() {
        String instructions = AbilityHelp.text(this, "Instructions", "Water", getElement().getName());
        return instructions.isBlank() ? "" : getElement().getColor() + instructions;
    }

    @Override
    public void load() {}
    @Override
    public void stop() {}
}
