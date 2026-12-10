package com.projectsevenhavens.spirit.ability.api;

import java.util.LinkedHashSet;
import java.util.Set;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.spirit.SpiritModule;

final class AbilityHelp {

    private AbilityHelp() {}

    static String category(CoreAbility ability) {
        if (ability instanceof ComboAbility) return ".Combo";
        if (ability instanceof PassiveAbility) return ".Passive";
        return "";
    }

    static String text(CoreAbility ability, String field, String... namespaces) {
        String category = category(ability);
        Set<String> keys = new LinkedHashSet<>();
        for (String namespace : namespaces) {
            keys.add("Language.Abilities." + namespace + category + "." + ability.getName() + "." + field);
        }
        if (!category.isEmpty()) {
            for (String namespace : namespaces) {
                keys.add("Language.Abilities." + namespace + "." + ability.getName() + "." + field);
            }
        }

        var config = SpiritModule.getConfig();
        for (String key : keys) {
            if (config.contains(key, true) && config.isString(key)) return config.getString(key, "");
        }
        var defaults = config.getDefaults();
        if (defaults != null) {
            for (String key : keys) {
                if (defaults.isString(key)) return defaults.getString(key, "");
            }
        }
        for (String key : keys) {
            if (config.isString(key)) return config.getString(key, "");
        }
        return "";
    }
}