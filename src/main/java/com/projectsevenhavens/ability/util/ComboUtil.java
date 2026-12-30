package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.ClickType;

public class ComboUtil {

    /**
     * Generates a combination for a ComboAbility based on the string list pulled from
     * a config
     * @param combo The ComboAbility
     * @param configList The string list from the config
     * @return The combination
     */
    public static ArrayList<AbilityInformation> generateCombinationFromList(ComboAbility combo, List<String> configList) {
        ArrayList<AbilityInformation> comboList = new ArrayList<>();

        String comboName = ((CoreAbility)combo).getName();
        // Trimmed UTF-16 ranges, shift state, fallback click and warning.
        int[] row = new int[7];
        for (String line : configList) {
            if (!BloodRules.pattern_fields(line.chars().toArray(), row)) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Contains no colon and ClickType found!");
                continue;
            }
            String ability = line.substring(row[0], row[1]);
            String click = line.substring(row[2], row[3]);
            CoreAbility coreAbility = CoreAbility.getAbility(ability);
            int code = BloodRules.pattern_step(coreAbility != null, coreAbility instanceof ComboAbility,
                    coreAbility instanceof PassiveAbility, clickKey(click), row);
            if (code == -1) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" not found!");
                continue;
            }
            if (code == -2) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" is a combo and can't be used in another combination!");
                continue;
            }
            if (code == -3) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" is a passive and can't be used in a combination!");
                continue;
            }

            if (row[5] != 0) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": ClickType \"" + click + "\" not found! Using LEFT_CLICK instead!");
            }
            if (row[6] != 0) {
                ProjectSevenHavens.log.severe("Invalid combination for ability \"" + comboName + "\": You have a sneak order that is impossible to pull off!");
            }
            comboList.add(new AbilityInformation(ability, ClickType.values()[code]));
        }

        if (comboList.size() == 1) {
            ProjectSevenHavens.log.warning("Warning: Combination for ability \"" + comboName + "\" only contains one ability! Are you sure about this?");
        } else if (comboList.size() == 0) {
            ProjectSevenHavens.log.severe("No combination for combo ability \"" + comboName + "\" found!");
            return null;
        }

        return comboList;
    }

    private static final String[] SPIRIT_BINDINGS = {
        "", "SpiritTether", "LightTether", "DarkTether", "Intoxicate", "Onslaught", "Shackle",
        "MaliceStance", "Alleviate", "Lumen", "Shelter", "Agility", "Vanish", "Possess", "Agility2"
    };

    /** Recreate mutable Bukkit combo entries with fresh timestamps on every request. */
    public static ArrayList<AbilityInformation> spiritSequence(int recipe) {
        long steps = BloodRules.astral_sequence(recipe);
        if (steps == 0) throw new IllegalArgumentException("Unregistered Spirit recipe");
        ClickType[] gestures = ClickType.values();
        var result = new ArrayList<AbilityInformation>();
        for (; steps != 0; steps >>>= 8) {
            int binding = (int) (steps >>> 4) & 15;
            result.add(new AbilityInformation(SPIRIT_BINDINGS[binding], gestures[(int) steps & 15]));
        }
        return result;
    }

    private static int[] clickKey(String string) {
        return string.toUpperCase().replace("_", "").replace(" ", "").chars().toArray();
    }

    public static ClickType getClickType(String string) {
        int code = BloodRules.combo_click(clickKey(string));
        return code < 0 ? null : ClickType.values()[code];
    }
}
