package com.projectsevenhavens.attribute;

import com.projectsevenhavens.util.BloodRules;
import org.apache.commons.lang3.tuple.Pair;

public class AttributeUtil {

    public static Pair<AttributeModifier, Number> getModification(String modification) {
        if (!isValidValue(modification)) return null;
        modification = modification.replace(" ", "");
        int syntax = syntax(modification, false);
        AttributeModifier modifier = AttributeModifier.values()[syntax & 7];
        try {
            double value = Double.parseDouble(operand(modification, syntax));
            if ((syntax & 8) != 0) {
                value = BloodRules.general_percent(modifier.ordinal(), value);
                modifier = AttributeModifier.MULTIPLICATION;
            }
            return Pair.of(modifier, value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static boolean isValidValue(String modification) {
        if (modification == null) return false;
        String compact = modification.replace(" ", "");
        try {
            int syntax = syntax(compact, true);
            double value = Double.parseDouble(operand(compact, syntax));
            return Double.isFinite(value) && ((syntax & 7) != AttributeModifier.DIVISION.ordinal() || value != 0);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static int syntax(String text, boolean validating) {
        return BloodRules.shared_modifier(text.isEmpty() ? -1 : text.charAt(0),
                text.isEmpty() ? -1 : text.charAt(text.length() - 1), validating);
    }

    private static String operand(String text, int syntax) {
        int start = (syntax & 7) == AttributeModifier.SET.ordinal() ? 0 : 1;
        return text.substring(start, text.length() - ((syntax & 8) != 0 ? 1 : 0));
    }
}
