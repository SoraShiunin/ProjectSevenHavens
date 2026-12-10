package com.projectsevenhavens.spirit.utilities;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EquipmentSlotGroup;

/** Owns movement/health changes for one transient spirit form, never a base attribute. */
public final class SpiritFormAttributes implements AutoCloseable {
    private final LivingEntity body;
    private final String key = "spirit_form_" + UUID.randomUUID();
    private final Map<Attribute, AttributeModifier> modifiers = new HashMap<>();

    public SpiritFormAttributes(LivingEntity body) { this.body = body; }

    public boolean set(Attribute type, double factor) {
        if (type.equals(Attribute.SCALE) || !Double.isFinite(factor) || factor <= 0 || factor > 3) return false;
        var instance = body.getAttribute(type);
        if (instance == null) return false;
        var prior = modifiers.get(type);
        if (prior == null && factor == 1 || prior != null && prior.getAmount() == factor - 1) return true;
        double fraction = type.equals(Attribute.MAX_HEALTH) ? body.getHealth() / instance.getValue() : 0;
        var replacement = new AttributeModifier(new NamespacedKey("projectsevenhavens", key + "_" + type.getKey().getKey().replace('.', '_')),
                factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
        if (prior != null) instance.removeModifier(prior);
        if (factor != 1 && !TemporarySpiritSize.applyTransient(instance, replacement)) {
            if (prior == null || !TemporarySpiritSize.applyTransient(instance, prior)) modifiers.remove(type);
            return false;
        }
        if (factor == 1) modifiers.remove(type);
        else modifiers.put(type, replacement);
        if (type.equals(Attribute.MAX_HEALTH) && !body.isDead() && fraction > 0) {
            body.setHealth(Math.clamp(fraction * instance.getValue(), .001, instance.getValue()));
        }
        return true;
    }

    @Override public void close() {
        for (Attribute type : List.copyOf(modifiers.keySet())) set(type, 1);
    }
}
