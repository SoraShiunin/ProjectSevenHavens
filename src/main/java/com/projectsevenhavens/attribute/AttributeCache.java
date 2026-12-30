package com.projectsevenhavens.attribute;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        boolean required = ability instanceof AvatarAbility avatar && avatar.requireAvatar();
        int mode = BloodRules.shared_avatar_mode(required,
                !required && ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.ReferenceAttributeScaling", BloodTuning.Read_AvatarState_ReferenceAttributeScaling),
                field.getType() == Boolean.TYPE || field.getType() == Boolean.class,
                Attribute.AVATAR_STATE_TOGGLE.equals(attribute));
        if (mode == 0) return;
        if (mode == 1) {
            // RapidPunch's punch count is explicitly power-scaled. Other hit limits
            // (including projectile and terrain budgets) are deliberately unchanged.
            double factor = referenceAvatarFactor(attribute,
                    ability instanceof com.projectsevenhavens.chiblocking.RapidPunch && attribute.equals("Hits"));
            if (factor != 1) {
                avatarStateModifier = Optional.of(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor,
                        AttributeModification.PRIORITY_LOW, AttributeModification.AVATAR_STATE_FACTOR));
            }
            return;
        }

        String configName = mode == 2 ? "IsToggle" : attribute;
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
            if (!Double.isFinite(((Number) configObject).doubleValue())) {
                ProjectSevenHavens.log.warning("Ignoring non-finite AvatarState value for " + configPath);
                return;
            }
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
        return referenceAvatarFactor(attribute, false);
    }

    private static double referenceAvatarFactor(String attribute, boolean punchHits) {
        String name = attribute.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        return BloodRules.general_avatar(name.chars().toArray(), punchHits);
    }

    public Optional<AttributeModification> getAvatarStateModifier() {
        return avatarStateModifier;
    }

}
