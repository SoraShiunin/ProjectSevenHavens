package com.projectsevenhavens.interaction;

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

    public static final ElementalPart NONE = of(Matter.NONE, State.INACTIVE);
    public static final ElementalPart WIND = of(Matter.AIR, State.FIELD, Effect.GUST);
    public static final ElementalPart AIR_SHOT = of(Matter.AIR, State.LAUNCHED, Effect.GUST);
    public static final ElementalPart WATER = of(Matter.WATER, State.FIELD, Effect.WET);
    public static final ElementalPart WATER_SCREEN = of(Matter.WATER, State.FIELD, Effect.WET, Effect.QUENCH);
    public static final ElementalPart HELD_ICE = of(Matter.ICE, State.HELD);
    public static final ElementalPart HELD_WATER = of(Matter.WATER, State.HELD, Effect.WET);
    public static final ElementalPart WATER_SHOT = of(Matter.WATER, State.LAUNCHED, Effect.WET);
    public static final ElementalPart ICE_SHOT = of(Matter.ICE, State.LAUNCHED, Effect.COLD);
    public static final ElementalPart ICE = of(Matter.ICE, State.SETTLED);
    public static final ElementalPart LAVA = of(Matter.LAVA, State.SETTLED, Effect.HEAT, Effect.REUSE);
    public static final ElementalPart LAVA_FIELD = of(Matter.LAVA, State.FIELD, Effect.HEAT);
    public static final ElementalPart METAL_SHOT = of(Matter.METAL, State.LAUNCHED);
    public static final ElementalPart THAW = of(Matter.WATER, State.FIELD, Effect.THAW);
    public static final ElementalPart FROST = of(Matter.ICE, State.FIELD, Effect.COLD);
    public static final ElementalPart FLAME = of(Matter.FIRE, State.FIELD, Effect.HEAT);
    public static final ElementalPart FIRE_SHOT = of(Matter.FIRE, State.LAUNCHED, Effect.HEAT);
    public static final ElementalPart COMBUSTION = of(Matter.COMBUSTION, State.LAUNCHED, Effect.HEAT);
    public static final ElementalPart ELECTRIC = of(Matter.ELECTRICITY, State.FIELD, Effect.ELECTRIC);
    public static final ElementalPart VINE = of(Matter.PLANT, State.HELD);
    public static final ElementalPart ABSORB = of(Matter.FIRE, State.HELD, Effect.ABSORB);
    public static final ElementalPart FRACTURE = of(Matter.EARTH, State.FIELD, Effect.FRACTURE);
    public static final ElementalPart LIQUID_GUARD = of(Matter.WATER, State.ORBITING, Effect.GUARD);
    public static final ElementalPart ICE_GUARD = of(Matter.ICE, State.ORBITING, Effect.GUARD);

    public static ElementalPart earth(Material material, State state) {
        Matter type = EarthAbility.isLava(material) ? Matter.LAVA : EarthAbility.isMetal(material) ? Matter.METAL
                : EarthAbility.isSand(material) ? Matter.SAND : Matter.EARTH;
        if (state == State.SETTLED || state == State.HELD) return of(type, state, Effect.REUSE);
        return type == Matter.LAVA ? of(type, state, Effect.HEAT) : of(type, state);
    }

    public boolean has(Effect effect) { return effects.contains(effect); }
    public boolean launched() { return state == State.LAUNCHED; }
    public boolean solidEarth() { return matter == Matter.EARTH || matter == Matter.SAND || matter == Matter.METAL; }
    public boolean canSupplyEarth() { return has(Effect.REUSE) && (solidEarth() || matter == Matter.LAVA); }

    /** Active field or held object meeting an emitted component. No named ability pairs. */
    public Reaction reactionTo(ElementalPart incoming) {
        if (has(Effect.QUENCH) && incoming.launched() && incoming.matter == Matter.FIRE)
            return Reaction.WATER_EXTINGUISHES_FIRE;
        if (has(Effect.GUARD) && incoming.launched()) return Reaction.WATER_INTERCEPTION;
        if (matter == Matter.FIRE && state == State.FIELD) {
            if (incoming.has(Effect.ABSORB)) return Reaction.FIRE_ABSORPTION;
            if (incoming.has(Effect.WET)) return Reaction.WATER_EXTINGUISHES_FIRE;
            if (incoming.has(Effect.GUST)) return Reaction.AIR_EXTINGUISHES_FIRE;
        }
        if (incoming.has(Effect.COLD) && matter == Matter.WATER) return Reaction.COLD_FREEZES_WATER;
        if ((incoming.has(Effect.HEAT) || incoming.has(Effect.THAW)) && matter == Matter.ICE) return Reaction.HEAT_THAWS_ICE;
        if (incoming.has(Effect.HEAT) && matter == Matter.PLANT) return Reaction.HEAT_BURNS_PLANTS;
        if (!incoming.launched()) return null;
        if (has(Effect.ABSORB) && incoming.matter == Matter.FIRE) return Reaction.FIRE_ABSORPTION;
        if (has(Effect.FRACTURE) && incoming.solidEarth()) return Reaction.EARTH_FRACTURE;
        return null;
    }
}
