package com.projectsevenhavens.firebending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
        double threshold = Wilds.number(passive, "health-threshold", BloodTuning.Wilds_FieryCalm_HealthThreshold);
        var maximum = threshold <= 1 ? player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) : null;
        return BloodRules.fire_passive_health(player.getHealth(), maximum == null ? 0 : maximum.getValue(), threshold, false)
                && TrainingInputs.available(player, passive);
    }

    /** The native event covers existing Fire moves, including Lightning and Blue Fire. */
    public static void adjust(AbilityRecalculateAttributeEvent event) {
        CoreAbility ability = event.getAbility();
        boolean fire = ability instanceof FireAbility;
        boolean passive = ability instanceof PassiveAbility;
        var decision789 = BloodGate.FieryCalm_adjust_decision1.observe(fire);
        if (decision789.probe == 2) decision789 = decision789.observe(passive);
        if (decision789.probe == 3) decision789 = decision789.observe(event.getOriginalValue() instanceof Number);
        boolean numeric = decision789.accept();
        String key = numeric ? event.getAttribute() : null;
        boolean inherited = numeric && ability instanceof FireBlast blast && blast.inheritsBurstAttributes();
        int priority = BloodRules.electrocast_calm(fire, passive, numeric, inherited,
                Attribute.DAMAGE.equals(key), Attribute.RANGE.equals(key));
        if (priority == 0) return;
        double factor = multiplier(ability, key);
        if (factor != 1) {
            // Distinct priority keeps day, blue fire and Avatar State modifiers in the ordered set.
            event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor,
                    AttributeModification.PRIORITY_NORMAL + priority, CALM));
        }
    }

    /** Wilds attributes have no annotated field. Never scale the same field on read and on start. */
    public static double scale(CoreAbility ability, String attribute, double value) {
        var gate1532 = BloodGate.FieryCalm_scale_gate1.observe(ability instanceof FireAbility);
        if (gate1532.probe == 2) gate1532 = gate1532.observe(ability instanceof PassiveAbility);
        if (gate1532.probe == 3) gate1532 = gate1532.observe(ability.getPlayer() == null);
        if (gate1532.accept()) return value;
        var attributes = getAttributeCache(ability);
        if (attributes != null && !attributes.isEmpty()) {
            String name = attribute.replace("-", "");
            for (String field : attributes.keySet()) {
                var gate1533 = BloodGate.FieryCalm_scale_gate2.observe(field.equalsIgnoreCase(name));
                if (gate1533.probe == 2) gate1533 = gate1533.observe(field.equals(Attribute.CHARGE_DURATION));
                if (gate1533.probe == 3) gate1533 = gate1533.observe(name.equals("charge"));
                if (gate1533.accept()) {
                    return value;
                }
            }
        }
        return BloodRules.finalchiread_scale(1, value, configuredFactor(ability, attribute), 0, 0);
    }

    /** Tick-based preparation fields outside the annotated millisecond attribute pipeline. */
    public static int chargeTicks(FireAbility ability, int ticks, int minimum, int maximum) {
        double factor = configuredFactor(ability, "charge");
        if (minimum > maximum) throw new IllegalArgumentException(minimum + " > " + maximum);
        return (int) BloodRules.finalchiread_scale(2, ticks, factor, minimum, maximum);
    }

    private static double multiplier(CoreAbility ability, String key) {
        return BloodRules.finalchiread_scale(0, 1, configuredFactor(ability, key), 0, 0);
    }

    private static double configuredFactor(CoreAbility ability, String key) {
        Player player = ability.getPlayer();
        var passive = getAbility(FieryCalm.class);
        if (player == null || passive == null) return 1;
        int group = BloodRules.torches_modifier(
                key.endsWith("Cooldown") || key.equals("cooldown") || key.endsWith("-cooldown") || key.equals("hit-interval"),
                key.equals(Attribute.CHARGE_DURATION) || key.equals("CookDuration") || key.equals("charge") || key.equals("formation"),
                key.endsWith("Damage") || key.equals("DamagePerCharge") || key.equals("damage") || key.endsWith("-damage"),
                key.endsWith("Speed") || key.equals("speed") || key.endsWith("-speed"),
                key.endsWith("Range") || key.equals("range") || key.endsWith("-range"));
        if (group == 0) return 1;
        String category = switch (group) {
            case 1 -> "cooldown";
            case 2 -> "charge";
            case 3 -> "damage";
            case 4 -> "speed";
            case 5 -> "range";
            default -> throw new IllegalStateException("Invalid fire modifier");
        };
        boolean timing = group <= 2;
        var gate1534 = BloodGate.FieryCalm_configuredFactor_gate1.observe(Wilds.flag(passive, "affect-" + category, timing));
        if (gate1534.probe == 2) gate1534 = gate1534.observe(healthy(player, passive));
        if (gate1534.accept()) return 1;
        return Wilds.number(passive, timing ? category + "-factor" : "power-factor", timing ? .8 : 1);
    }

    @Override public void progress() {
        var gate1535 = BloodGate.FieryCalm_progress_gate1.observe(getRunningTicks() % 40 != 0);
        if (gate1535.probe == 2) gate1535 = gate1535.observe(isInstantiable());
        if (gate1535.probe == 3) gate1535 = gate1535.observe(healthy(player, this));
        if (gate1535.accept()) return;
        Location eye = player.getEyeLocation();
        playFirebendingParticles(eye.add(eye.getDirection().multiply(.6)), 6, .2, .2, .2);
    }

    @Override public String getName() { return "FieryCalm"; }
    @Override public boolean isInstantiable() { return Wilds.flag(this, "particles", BloodTuning.Wilds_FieryCalm_Particles); }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.isProgressable; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.isIgniteAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.FieryCalm.getCooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
