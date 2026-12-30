package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        if (type.equals(Attribute.SCALE)) return false;
        var instance = body.getAttribute(type);
        if (instance == null) return false;
        var prior = modifiers.get(type);
        int action = BloodRules.tether_form(factor, prior != null, prior == null ? 0 : prior.getAmount());
        if (action == 0) return false;
        if (action == 1) return true;
        double fraction = type.equals(Attribute.MAX_HEALTH) ? body.getHealth() / instance.getValue() : 0;
        var replacement = new AttributeModifier(new NamespacedKey("projectsevenhavens", key + "_" + type.getKey().getKey().replace('.', '_')),
                factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
        if (prior != null) instance.removeModifier(prior);
        var gate2163 = BloodGate.SpiritFormAttributes_set_gate1.observe(action == 3);
        if (gate2163.probe == 2) gate2163 = gate2163.observe(TemporarySpiritSize.applyTransient(instance, replacement));
        if (gate2163.accept()) {
            var liveBranch629 = BloodGate.SpiritFormAttributes_set_branch1.observe(prior == null);
            if (liveBranch629.probe == 2) liveBranch629 = liveBranch629.observe(TemporarySpiritSize.applyTransient(instance, prior));
            if (liveBranch629.accept()) modifiers.remove(type);
            return false;
        }
        if (action == 2) modifiers.remove(type);
        else modifiers.put(type, replacement);
        var gate2164 = BloodGate.SpiritFormAttributes_set_gate2.observe(type.equals(Attribute.MAX_HEALTH));
        if (gate2164.probe == 2) gate2164 = gate2164.observe(body.isDead());
        if (gate2164.probe == 3) gate2164 = gate2164.observe(fraction > 0);
        if (gate2164.accept()) {
            body.setHealth(Math.clamp(fraction * instance.getValue(), .001, instance.getValue()));
        }
        return true;
    }

    @Override public void close() {
        for (Attribute type : List.copyOf(modifiers.keySet())) set(type, 1);
    }
}
