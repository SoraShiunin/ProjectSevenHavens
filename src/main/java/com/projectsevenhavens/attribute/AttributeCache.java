package com.projectsevenhavens.attribute;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemorySection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class AttributeCache {

    private static final Set<String> AVATAR_POWER_ATTRIBUTES = Set.of("range", "radius", "reach", "length",
            "width", "height", "speed", "velocity", "power", "knockback", "knockup", "force", "pull", "push",
            "duration", "healing", "heal", "regenduration");

    private Field field;
    private String attribute;
    private Map<Class<? extends Annotation>, Annotation> markers = new HashMap<>();
    private Map<CoreAbility, Object> initialValues = new HashMap<>();
    private Map<CoreAbility, Set<AttributeModification>> currentModifications = new HashMap<>();
    private Optional<AttributeModification> avatarStateModifier = Optional.empty();

    public AttributeCache(Field field, String attribute) {
        this.field = field;
        this.attribute = attribute;
    }

    @NotNull
    public Field getField() {
        return field;
    }

    @NotNull
    public String getAttribute() {
        return attribute;
    }

    /**
     * Check if the cache has a marker of the given class
     * @param markerClass The class of the marker to check for
     * @return True if the cache has a marker of the given class
     */
    public boolean hasMarker(Class<? extends Annotation> markerClass) {
        return markers.containsKey(markerClass);
    }

    public void addMaker(@NotNull Annotation marker) {
        markers.put(marker.annotationType(), marker);
    }

    @Nullable
    public <T extends Annotation> T getMarker(Class<T> markerClass) {
        return (T) markers.get(markerClass);
    }

    public Map<CoreAbility, Object> getInitialValues() {
        return initialValues;
    }

    public Map<CoreAbility, Set<AttributeModification>> getCurrentModifications() {
        return currentModifications;
    }

    /**
     * Calculate the AvatarState equivalent of the attribute for the ability
     * @param ability The ability to calculate the AvatarState modifier for
     */
    public void calculateAvatarStateModifier(CoreAbility ability) {
        avatarStateModifier = Optional.empty();
        // If the ability is an AvatarAbility and requires the Avatar element, we don't want to apply the AvatarState modifier
        if (ability instanceof AvatarAbility && ((AvatarAbility) ability).requireAvatar()) return;

        if (ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.ReferenceAttributeScaling", true)
                && field.getType() != Boolean.TYPE && field.getType() != Boolean.class) {
            // RapidPunch's punch count is explicitly power-scaled. Other hit limits
            // (including projectile and terrain budgets) are deliberately unchanged.
            double factor = ability instanceof com.projectsevenhavens.chiblocking.RapidPunch && attribute.equals("Hits")
                    ? 2.5 : referenceAvatarFactor(attribute);
            if (factor != 1) {
                avatarStateModifier = Optional.of(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor,
                        AttributeModification.PRIORITY_LOW, AttributeModification.AVATAR_STATE_FACTOR));
            }
            return;
        }

        String configName = attribute;

        if (attribute.equals(Attribute.AVATAR_STATE_TOGGLE)) configName = "IsToggle";
        String elementName = ability.getElement().getName();
        if (ability.getElement() instanceof Element.SubElement) {
            elementName = ((Element.SubElement) ability.getElement()).getParentElement().getName();
        }
        String configPath = "Abilities." + elementName + "." + ability.getName() + "." + configName;
        Object configObject = ConfigManager.avatarStateConfig.get().get(configPath);

        if (configObject == null) { //If the attribute doesn't exist for the ability in the config, check the _All section (for the element)
            configPath = "Abilities." + ability.getElement().getName() + "._All." + attribute;

            configObject = ConfigManager.avatarStateConfig.get().get(configPath);

            if (configObject == null) { //If that is also null, check the global _All section

                configPath = "Abilities._All." + attribute;
                configObject = ConfigManager.avatarStateConfig.get().get(configPath);

                //And if it still isn't a thing, ignore it
                if (configObject == null || configObject instanceof ConfigurationSection) return;
            }
        }


        String stringObject = configObject.toString();

        if (configObject instanceof Boolean && field.getType() == Boolean.TYPE) {
            avatarStateModifier = Optional.of(AttributeModification.setter((Boolean) configObject, AttributeModification.PRIORITY_LOW, AttributeModification.AVATAR_STATE_FACTOR));
        } else if (configObject instanceof Number) {
            avatarStateModifier = Optional.of(AttributeModification.of(AttributeModifier.SET, (Number) configObject, AttributeModification.PRIORITY_LOW, AttributeModification.AVATAR_STATE_FACTOR));
        } else if (stringObject != null) {
            stringObject = stringObject.replaceAll(" ", "");

            //Parse the value from the config. E.g. x0.8 turns into a multiplication of 0.8, and +10% turns into a multiplication of 1.1
            Pair<AttributeModifier, Number> parsed = AttributeUtil.getModification(stringObject);

            if (parsed == null) {
                ProjectSevenHavens.log.severe("Failed to parse AvatarState modification for " + ability.getName() + " " + attribute + " with value " + stringObject);
                return;
            }
            avatarStateModifier = Optional.of(AttributeModification.of(parsed.getLeft(), parsed.getRight(), AttributeModification.PRIORITY_LOW, AttributeModification.AVATAR_STATE_FACTOR));
        }


    }

    /** Shared by annotated fields and values read directly from the ability configuration. */
    public static double referenceAvatarFactor(String attribute) {
        String name = attribute.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        if (name.contains("cost") || name.contains("budget") || name.contains("stamina")
                || name.endsWith("selfdamage") || name.endsWith("falldamage")) return 1;
        if (name.endsWith("damage")) return 1.5;
        if (name.endsWith("cooldown") || name.endsWith("chargetime") || name.endsWith("chargeduration")) return .4;
        if (AVATAR_POWER_ATTRIBUTES.contains(name) || name.endsWith("range") || name.endsWith("radius")
                || name.endsWith("reach") || name.endsWith("knockback") || name.equals("knockbackothers")
                || name.equals("selfpush")) return 2.5;
        return 1;
    }

    public Optional<AttributeModification> getAvatarStateModifier() {
        return avatarStateModifier;
    }

}
