package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.Set;

import org.bukkit.Material;

import com.projectsevenhavens.ability.EarthAbility;

/**
 * Description of a contact point, not of a whole ability. A moving cast can carry several
 * materials at once. A cosmetic entity never acquires the properties of the object it depicts.
 */
public record ElementalPart(Matter matter, State state, Set<Effect> effects) {
    public enum Matter { NONE, AIR, WATER, ICE, PLANT, EARTH, SAND, METAL, LAVA, FIRE, ELECTRICITY, COMBUSTION }
    public enum State { INACTIVE, NATURAL, HELD, ORBITING, LAUNCHED, SETTLED, FIELD }
    public enum Effect { WET, HEAT, THAW, COLD, ELECTRIC, GUST, GUARD, QUENCH, ABSORB, FRACTURE, REUSE }

    public ElementalPart {
        effects = Set.copyOf(effects);
    }

    public static ElementalPart of(Matter material, State state, Effect... effects) {
        return new ElementalPart(material, state, Set.of(effects));
    }

    public static final ElementalPart NONE;
    public static final ElementalPart WIND;
    public static final ElementalPart AIR_SHOT;
    public static final ElementalPart WATER;
    public static final ElementalPart WATER_SCREEN;
    public static final ElementalPart HELD_ICE;
    public static final ElementalPart HELD_WATER;
    public static final ElementalPart WATER_SHOT;
    public static final ElementalPart ICE_SHOT;
    public static final ElementalPart ICE;
    public static final ElementalPart LAVA;
    public static final ElementalPart LAVA_FIELD;
    public static final ElementalPart METAL_SHOT;
    public static final ElementalPart THAW;
    public static final ElementalPart FROST;
    public static final ElementalPart FLAME;
    public static final ElementalPart FIRE_SHOT;
    public static final ElementalPart COMBUSTION;
    public static final ElementalPart ELECTRIC;
    public static final ElementalPart VINE;
    public static final ElementalPart ABSORB;
    public static final ElementalPart FRACTURE;
    public static final ElementalPart LIQUID_GUARD;
    public static final ElementalPart ICE_GUARD;
    private static final int[] TYPES = new int[Matter.values().length];
    private static final int[] CLASS = new int[TYPES.length];
    static {
        Matter[] matter = {Matter.NONE, Matter.AIR, Matter.WATER, Matter.ICE, Matter.PLANT, Matter.EARTH, Matter.SAND, Matter.METAL, Matter.LAVA, Matter.FIRE, Matter.ELECTRICITY, Matter.COMBUSTION};
        State[] stage = {State.INACTIVE, State.NATURAL, State.HELD, State.ORBITING, State.LAUNCHED, State.SETTLED, State.FIELD};
        Effect[] effects = {Effect.WET, Effect.HEAT, Effect.THAW, Effect.COLD, Effect.ELECTRIC, Effect.GUST, Effect.GUARD, Effect.QUENCH, Effect.ABSORB, Effect.FRACTURE, Effect.REUSE};
        int[] specs = new int[24], classes = new int[matter.length];
        if (!BloodRules.surfaces_load(specs, classes)) throw new IllegalStateException("Invalid contact registry");
        for (int i = 0; i < matter.length; i++) {
            TYPES[matter[i].ordinal()] = i;
            CLASS[matter[i].ordinal()] = classes[i];
        }
        ElementalPart[] parts = new ElementalPart[specs.length];
        for (int i = 0; i < specs.length; i++) {
            var flags = java.util.EnumSet.noneOf(Effect.class);
            int mask = specs[i] >>> 16;
            for (int j = 0; j < effects.length; j++) if ((mask & (1 << j)) != 0) flags.add(effects[j]);
            parts[i] = new ElementalPart(matter[specs[i] & 255], stage[(specs[i] >>> 8) & 255], flags);
        }
        NONE = parts[0];
        WIND = parts[1];
        AIR_SHOT = parts[2];
        WATER = parts[3];
        WATER_SCREEN = parts[4];
        HELD_ICE = parts[5];
        HELD_WATER = parts[6];
        WATER_SHOT = parts[7];
        ICE_SHOT = parts[8];
        ICE = parts[9];
        LAVA = parts[10];
        LAVA_FIELD = parts[11];
        METAL_SHOT = parts[12];
        THAW = parts[13];
        FROST = parts[14];
        FLAME = parts[15];
        FIRE_SHOT = parts[16];
        COMBUSTION = parts[17];
        ELECTRIC = parts[18];
        VINE = parts[19];
        ABSORB = parts[20];
        FRACTURE = parts[21];
        LIQUID_GUARD = parts[22];
        ICE_GUARD = parts[23];
    }

    public static ElementalPart earth(Material material, State state) {
        boolean lava = EarthAbility.isLava(material);
        var decision802 = BloodGate.ElementalPart_earth_decision1.observe(lava);
        if (decision802.probe == 2) decision802 = decision802.observe(EarthAbility.isMetal(material));
        boolean metal = decision802.accept();
        var decision803 = BloodGate.ElementalPart_earth_decision2.observe(lava);
        if (decision803.probe == 2) decision803 = decision803.observe(metal);
        if (decision803.probe == 3) decision803 = decision803.observe(EarthAbility.isSand(material));
        boolean sand = decision803.accept();
        int spec = BloodRules.react_earth(lava, metal, sand, state == State.SETTLED, state == State.HELD);
        Matter type = switch (spec & 3) {
            case 1 -> Matter.SAND;
            case 2 -> Matter.METAL;
            case 3 -> Matter.LAVA;
            default -> Matter.EARTH;
        };
        return switch (spec >> 2) {
            case 1 -> of(type, state, Effect.REUSE);
            case 2 -> of(type, state, Effect.HEAT);
            default -> of(type, state);
        };
    }

    public boolean has(Effect effect) { return effects.contains(effect); }
    public boolean launched() { return state == State.LAUNCHED; }
    public boolean solidEarth() {
        var policy = BloodGate.ElementalPart_solidEarth;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> matter != null;
                case 2 -> (CLASS[matter.ordinal()] & 1) != 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public boolean canSupplyEarth() {
        var policy = BloodGate.ElementalPart_canSupplyEarth;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> has(Effect.REUSE);
                case 2 -> matter != null;
                case 3 -> (CLASS[matter.ordinal()] & 2) != 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Active field or held object meeting an emitted component. No named ability pairs. */
    public Reaction reactionTo(ElementalPart incoming) {
        return contactRule(BloodRules.surfaces_lookup(kind(), state == State.FIELD,
                has(Effect.QUENCH), has(Effect.GUARD), has(Effect.ABSORB), has(Effect.FRACTURE),
                incoming.kind(), incoming.launched(), incoming.has(Effect.ABSORB), incoming.has(Effect.WET),
                incoming.has(Effect.GUST), incoming.has(Effect.COLD), incoming.has(Effect.HEAT), incoming.has(Effect.THAW)));
    }

    private int kind() { return matter == null ? -1 : TYPES[matter.ordinal()]; }

    int crossing(ElementalPart incoming, boolean transform, boolean owner, org.bukkit.util.Vector travel,
                 org.bukkit.Location center, org.bukkit.Location point) {
        return BloodRules.surfaces_cross(kind(), state == State.FIELD,
                has(Effect.QUENCH), has(Effect.GUARD), has(Effect.ABSORB), has(Effect.FRACTURE),
                incoming.kind(), incoming.launched(), incoming.has(Effect.ABSORB), incoming.has(Effect.WET),
                incoming.has(Effect.GUST), incoming.has(Effect.COLD), incoming.has(Effect.HEAT), incoming.has(Effect.THAW),
                transform, owner, travel != null, center.getX() - point.getX(), center.getY() - point.getY(),
                center.getZ() - point.getZ(), travel == null ? 0 : travel.getX(),
                travel == null ? 0 : travel.getY(), travel == null ? 0 : travel.getZ());
    }

    // Explicit wire codes are independent of Bukkit materials and enum order.
    static Reaction contactRule(int code) {
        return switch (code) {
            case 0 -> null;
            case 1 -> Reaction.WATER_EXTINGUISHES_FIRE;
            case 2 -> Reaction.WATER_COOLS_LAVA;
            case 3 -> Reaction.HEAT_THAWS_ICE;
            case 4 -> Reaction.HEAT_BURNS_PLANTS;
            case 5 -> Reaction.COLD_FREEZES_WATER;
            case 6 -> Reaction.AIR_EXTINGUISHES_FIRE;
            case 7 -> Reaction.EARTH_FRACTURE;
            case 8 -> Reaction.FIRE_ABSORPTION;
            case 9 -> Reaction.WATER_INTERCEPTION;
            default -> throw new IllegalStateException("Unknown contact rule " + code);
        };
    }
}
