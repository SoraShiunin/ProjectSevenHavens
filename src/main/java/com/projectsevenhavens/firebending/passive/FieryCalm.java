package com.projectsevenhavens.firebending.passive;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.AttributeModification;
import com.projectsevenhavens.attribute.AttributeModifier;
import com.projectsevenhavens.event.AbilityRecalculateAttributeEvent;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;

/** Fire training at high health. Every recalculation starts from the original attribute. */
public final class FieryCalm extends FireAbility implements PassiveAbility {
    private static final NamespacedKey CALM = new NamespacedKey("projectsevenhavens", "fiery_calm");

    public FieryCalm(Player player) { super(player); }

    private static boolean healthy(Player player, CoreAbility passive) {
        double threshold = Math.clamp(Wilds.number(passive, "health-threshold", .9), 0, 100000);
        // The original 36 of 40 HP is 90% on a normal 20 HP server. Still allow absolute HP.
        if (threshold <= 1) {
            var maximum = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (maximum == null || !(maximum.getValue() > 0)) return false;
            threshold *= maximum.getValue();
        }
        return player.getHealth() >= threshold && TrainingInputs.available(player, passive);
    }

    /** The native event covers existing Fire moves, including Lightning and Blue Fire. */
    public static void adjust(AbilityRecalculateAttributeEvent event) {
        CoreAbility ability = event.getAbility();
        if (!(ability instanceof FireAbility) || ability instanceof PassiveAbility
                || !(event.getOriginalValue() instanceof Number)) return;
        String key = event.getAttribute();
        if (ability instanceof FireBlast blast && blast.inheritsBurstAttributes()
                && (Attribute.DAMAGE.equals(key) || Attribute.RANGE.equals(key))) return;
        double factor = multiplier(ability, key);
        if (factor != 1) {
            // Distinct priority keeps day, blue fire and Avatar State modifiers in the ordered set.
            event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor,
                    AttributeModification.PRIORITY_NORMAL + 50, CALM));
        }
    }

    /** Wilds attributes have no annotated field. Never scale the same field on read and on start. */
    public static double scale(CoreAbility ability, String attribute, double value) {
        if (!(ability instanceof FireAbility) || ability instanceof PassiveAbility || ability.getPlayer() == null) return value;
        var attributes = getAttributeCache(ability);
        if (attributes != null && !attributes.isEmpty()) {
            String name = attribute.replace("-", "");
            for (String field : attributes.keySet()) {
                if (field.equalsIgnoreCase(name) || field.equals(Attribute.CHARGE_DURATION) && name.equals("charge")) {
                    return value;
                }
            }
        }
        double result = value * multiplier(ability, attribute);
        return Double.isFinite(result) ? result : value;
    }

    /** Tick-based preparation fields outside the annotated millisecond attribute pipeline. */
    public static int chargeTicks(FireAbility ability, int ticks, int minimum, int maximum) {
        return (int) Math.clamp(Math.round(ticks * multiplier(ability, "charge")), minimum, maximum);
    }

    private static double multiplier(CoreAbility ability, String key) {
        Player player = ability.getPlayer();
        var passive = getAbility(FieryCalm.class);
        if (player == null || passive == null) return 1;
        String category;
        if (key.endsWith("Cooldown") || key.equals("cooldown") || key.endsWith("-cooldown") || key.equals("hit-interval")) {
            category = "cooldown";
        } else if (key.equals(Attribute.CHARGE_DURATION) || key.equals("CookDuration")
                || key.equals("charge") || key.equals("formation")) {
            category = "charge";
        } else if (key.endsWith("Damage") || key.equals("DamagePerCharge") || key.equals("damage") || key.endsWith("-damage")) {
            category = "damage";
        } else if (key.endsWith("Speed") || key.equals("speed") || key.endsWith("-speed")) {
            category = "speed";
        } else if (key.endsWith("Range") || key.equals("range") || key.endsWith("-range")) {
            category = "range";
        } else return 1;
        boolean timing = category.equals("charge") || category.equals("cooldown");
        if (!Wilds.flag(passive, "affect-" + category, timing) || !healthy(player, passive)) return 1;
        return Math.clamp(Wilds.number(passive, timing ? category + "-factor" : "power-factor", timing ? .8 : 1), 0, 10);
    }

    @Override public void progress() {
        if (getRunningTicks() % 40 != 0 || !isInstantiable() || !healthy(player, this)) return;
        Location eye = player.getEyeLocation();
        playFirebendingParticles(eye.add(eye.getDirection().multiply(.6)), 6, .2, .2, .2);
    }

    @Override public String getName() { return "FieryCalm"; }
    @Override public boolean isInstantiable() { return Wilds.flag(this, "particles", false); }
    @Override public boolean isProgressable() { return true; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public long getCooldown() { return 0; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
