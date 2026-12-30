package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.spirit.SpiritModule;

/** Wilds SpiritHandover: one lease for native combat, movement, jump and stamina modifiers. */
public final class HuntStance extends WildsSpiritStance {
    private static final NamespacedKey KEY = new NamespacedKey("projectsevenhavens", "wilds_hunt_stance");
    private record Applied(AttributeInstance instance, AttributeModifier modifier) {}
    private final List<Applied> applied = new ArrayList<>();
    private final double costMultiplier, regenerationMultiplier;

    public HuntStance(Player player) {
        super(player);
        var config = SpiritModule.getConfig();
        double[] stats = new double[5];
        int count = BloodRules.haunt_hunt(config.getDouble(configPath() + "PhysicalMultiplier", 1.4),
                config.getDouble(configPath() + "StaminaCostMultiplier", 3),
                config.getDouble(configPath() + "StaminaRegenerationMultiplier", 0), stats);
        costMultiplier = stats[0];
        regenerationMultiplier = stats[1];
        var gate1691 = BloodGate.HuntStance_HuntStance_gate1.observe(toggle());
        if (gate1691.probe == 2) gate1691 = gate1691.observe(count == 0);
        if (gate1691.accept()) return;
        Attribute[] attributes = {Attribute.ATTACK_DAMAGE, Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH};
        for (int i = 0; i < count; i++) {
            var instance = player.getAttribute(attributes[i]);
            if (instance == null) continue;
            var modifier = new AttributeModifier(KEY, stats[2 + i],
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
            try {
                applyTransient(instance, modifier);
                applied.add(new Applied(instance, modifier));
            } catch (ReflectiveOperationException | RuntimeException unsupported) {
                SpiritModule.getInstance().getLogger().warning("HuntStance could not lease a transient attribute: "
                        + unsupported.getClass().getSimpleName());
                player.sendMessage(UiColors.WARNING + "HuntStance is unavailable on this server's attribute API.");
                remove();
                return;
            }
        }
    }

    // Spigot's Bukkit API only exposes persistent addModifier. Use the exact CraftBukkit transient
    // entry point instead, so a crash cannot leave a permanent Hunt buff on a saved player.
    private static void applyTransient(AttributeInstance instance, AttributeModifier modifier)
            throws ReflectiveOperationException {
        Class<?> craft = instance.getClass();
        Method publicTransient;
        try {
            publicTransient = craft.getMethod("addTransientModifier", AttributeModifier.class);
        } catch (NoSuchMethodException absent) {
            var handleField = craft.getDeclaredField("handle");
            if (!handleField.trySetAccessible()) throw new IllegalAccessException("CraftAttributeInstance.handle");
            Object handle = handleField.get(instance);
            Object nativeModifier = craft.getMethod("convert", AttributeModifier.class).invoke(null, modifier);
            handle.getClass().getMethod("addOrUpdateTransientModifier", nativeModifier.getClass())
                    .invoke(handle, nativeModifier);
            return;
        }
        publicTransient.invoke(instance, modifier);
    }

    private static HuntStance active(Player player) {
        BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
        return bp != null && bp.getStance() instanceof HuntStance stance && !stance.isRemoved() ? stance : null;
    }
    public static double activeCostMultiplier(Player player) {
        HuntStance stance = active(player);
        return stance == null ? 1 : stance.costMultiplier;
    }
    public static double activeRegenerationMultiplier(Player player) {
        HuntStance stance = active(player);
        return stance == null ? 1 : stance.regenerationMultiplier;
    }

    @Override public void remove() {
        for (Applied modifier : applied) modifier.instance().removeModifier(modifier.modifier());
        applied.clear();
        super.remove();
    }
    @Override public String getName() { return "HuntStance"; }
}
