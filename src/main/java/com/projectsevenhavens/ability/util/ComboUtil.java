package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
        Optional<Boolean> sneak = Optional.empty();
        for (String line : configList) {
            String[] split = line.split(":");
            if (split.length != 2) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Contains no colon and ClickType found!");
                continue;
            }
            String ability = split[0].trim();
            String click = split[1].trim();
            CoreAbility coreAbility = CoreAbility.getAbility(ability);
            if (coreAbility == null) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" not found!");
                continue;
            }
            if (coreAbility instanceof ComboAbility) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" is a combo and can't be used in another combination!");
                continue;
            }
            if (coreAbility instanceof PassiveAbility) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": Ability \"" + ability + "\" is a passive and can't be used in a combination!");
                continue;
            }

            ClickType clickType = getClickType(click);
            if (clickType == null) {
                ProjectSevenHavens.log.warning("Invalid combination for ability \"" + comboName + "\": ClickType \"" + ability + "\" not found! Using LEFT_CLICK instead!");
                clickType = ClickType.LEFT_CLICK;
            }

            //Checks to make sure the sneak order isn't invalid
            if (clickType == ClickType.SHIFT_DOWN || clickType == ClickType.SHIFT_UP) {
                Optional<Boolean> newBool = Optional.of(clickType == ClickType.SHIFT_DOWN);
                if (newBool.equals(sneak)) {
                    ProjectSevenHavens.log.severe("Invalid combination for ability \"" + comboName + "\": You have a sneak order that is impossible to pull off!");
                }
                sneak = newBool;
            }

            comboList.add(new AbilityInformation(ability, clickType));
        }

        if (comboList.size() == 1) {
            ProjectSevenHavens.log.warning("Warning: Combination for ability \"" + comboName + "\" only contains one ability! Are you sure about this?");
        } else if (comboList.size() == 0) {
            ProjectSevenHavens.log.severe("No combination for combo ability \"" + comboName + "\" found!");
            return null;
        }

        return comboList;
    }

    public static ClickType getClickType(String string) {
        try {
            ClickType type = ClickType.valueOf(string.toUpperCase());
            if (type != ClickType.CUSTOM) return type;
        } catch (IllegalArgumentException ignored) {}

        switch (string.toUpperCase().replaceAll("[_ ]", "")) {
            case "CLICK":
            case "LEFT":
            case "LEFTCLICK":
            case "LEFTCLICKBLOCK":
                return ClickType.LEFT_CLICK;
            case "RIGHT":
            case "RIGHTCLICK":
                return ClickType.RIGHT_CLICK;
            case "RIGHTCLICKBLOCK":
                return ClickType.RIGHT_CLICK_BLOCK;
            case "RIGHTCLICKENTITY":
                return ClickType.RIGHT_CLICK_ENTITY;
            case "HITENTITY":
            case "HITMOB":
            case "LEFTCLICKENTITY":
            case "CLICKENTITY":
            case "HIT":
                return ClickType.LEFT_CLICK_ENTITY;
            case "SNEAKUP":
            case "SHIFTUP":
                return ClickType.SHIFT_UP;
            case "SNEAKDOWN":
            case "SHIFTDOWN":
                return ClickType.SHIFT_DOWN;
            case "OFFHAND":
            case "OFFHANDTRIGGER":
                return ClickType.OFFHAND_TRIGGER;
            default:
                return null;
        }
    }
}
