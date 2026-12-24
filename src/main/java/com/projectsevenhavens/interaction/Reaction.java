package com.projectsevenhavens.interaction;

import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.configuration.file.FileConfiguration;

/** Each physical reaction has one owner switch, independent of the participating casts. */
public enum Reaction {
    WATER_EXTINGUISHES_FIRE("WaterExtinguishesFire", "Steam",
            "Water stops fire shots and FireWave. A fire shot turns a water draw to steam, interrupting it."),
    WATER_COOLS_LAVA("WaterCoolsLava", "Lava",
            "Water turns lava sources into obsidian and flowing lava into cobblestone."),
    HEAT_THAWS_ICE("HeatThawsIce", "Thaw",
            "Heat melts ice and frozen whips. Snow layers, snow blocks and powder snow clear without leaving water."),
    HEAT_BURNS_PLANTS("HeatBurnsPlants", "Vines",
            "Burn through PlantWhip vines to free trapped players. Heat also stops Sprout."),
    COLD_FREEZES_WATER("ColdFreezesWater", "Freeze",
            "Freeze a draw to interrupt it or hit TideParcel’s stream to drop its item. Cold also freezes walls, rings and shots."),
    ELECTRICITY_CONDUCTS_WATER("ElectricityConductsWater", "Conduction",
            "Lightning, LightningStream, Thunderstorm, ChargeBolt and Electrify spread through connected water and ice."),
    ELECTRICITY_CONDUCTS_METAL("ElectricityConductsMetal", "Metal",
            "Lightning, LightningStream and Thunderstorm can arc through copper and lightning rods."),
    AIR_EXTINGUISHES_FIRE("AirExtinguishesFire", "Gusts",
            "Strong winds put out flames. Crosswind only moves objects."),
    EARTH_REUSE("EarthReuse", "Reuse",
            "Bend settled earth again. Push can throw a row held by Pull."),
    EARTH_FRACTURE("EarthFracture", "Fracture",
            "Shatter breaks bent cover and incoming earth."),
    FIRE_ABSORPTION("FireAbsorption", "Absorb",
            "Backdraft draws in flames and attacks like FireWave and RagingFire."),
    WATER_INTERCEPTION("WaterInterception", "Intercept",
            "WaterRing spends a portion to block a shot. Evaporate stops water shots."),
    CARRY_MOMENTUM("CarryMomentum", "Momentum",
            "Carry speed from EarthSurf or a WaterControl ride into your next launch.");

    private final String path;

    private final String title;
    private final String description;

    Reaction(String name, String title, String description) {
        this.path = "Properties.Interactions." + name;
        this.title = title;
        this.description = description;
    }

    public String title() { return title; }
    public String description() { return description; }

    public String path() { return path; }

    public boolean enabled() {
        // The ServerOverrides view inherits config.yml. An explicit Bukkit fallback skips that view's defaults.
        return ConfigManager.ownerSettings().getBoolean(path);
    }

    public static void defaults(FileConfiguration config) {
        for (Reaction rule : values()) config.addDefault(rule.path, true);
    }
}
