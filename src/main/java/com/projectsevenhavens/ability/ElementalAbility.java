package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Set;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Light;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;

/**
 * ElementalAbility is used to hold methods that should be accessible by every
 * Air, Water, Earth, Fire, Chi, or AvatarAbility. This class is mainly used to
 * keep CoreAbility from becoming too cluttered.
 */
public abstract class ElementalAbility extends CoreAbility {
	/** Legacy Bukkit callers can only receive the named palette, not the RGB chat colors. */
	static org.bukkit.ChatColor legacySubColor(String element, org.bukkit.ChatColor stock) {
		String key = "Chat.Colors." + element + "Sub";
		String value = getConfig().getString("Properties." + key);
		if (value == null) value = com.projectsevenhavens.configuration.ConfigManager.languageConfig.get().getString(key);
		if (value != null) {
			for (var color : org.bukkit.ChatColor.values()) {
				if (color.isColor() && color.name().equalsIgnoreCase(value.trim())) return color;
			}
		}
		return stock;
	}

	private static final java.util.Map<PotionEffectType,Integer> EFFECT_KINDS = effectKinds();

	private static java.util.Map<PotionEffectType,Integer> effectKinds() {
		List<PotionEffectType> effects = new ArrayList<>();
		StringBuilder names = new StringBuilder();
		for (PotionEffectType effect : org.bukkit.Registry.EFFECT) {
			effects.add(effect);
			names.append(effect.getKey()).append('\0');
		}
		int[] kinds = new int[effects.size()];
		if (!BloodRules.elementals_materials(true, names.chars().toArray(), kinds)) throw new IllegalStateException("Incomplete effect table");
		var table = new java.util.HashMap<PotionEffectType,Integer>();
		for (int i = 0; i < kinds.length; i++) table.put(effects.get(i), kinds[i]);
		return table;
	}

	private static final Set<Material> TRANSPARENT = new HashSet<>();

	private static final Set<String> EARTH_BLOCKS = new HashSet<>();
	private static final Set<String> ICE_BLOCKS = new HashSet<>();
	private static final Set<String> METAL_BLOCKS = new HashSet<>();
	private static final Set<String> PLANT_BLOCKS = new HashSet<>();
	private static final Set<String> SAND_BLOCKS = new HashSet<>();
	private static final Set<String> SNOW_BLOCKS = new HashSet<>();

	// Resolve vanilla names once. Keep Bukkit registry objects and live configuration on the server.
	private static final java.util.Map<Material,Integer> KINDS = vanillaKinds();
	protected static final Set<Material> MUD_BLOCKS = getMudBlocks();

	private static java.util.Map<Material,Integer> vanillaKinds() {
		Material[] materials = Material.values();
		StringBuilder names = new StringBuilder();
		for (Material type : materials) names.append(type.name()).append('\0');
		int[] kinds = new int[materials.length];
		if (!BloodRules.elementals_materials(false, names.chars().toArray(), kinds)) throw new IllegalStateException("Incomplete material table");
		var table = new java.util.EnumMap<Material,Integer>(Material.class);
		for (int i = 0; i < kinds.length; i++) table.put(materials[i], kinds[i]);
		return table;
	}

	protected static int materialKind(Material type) {
		return KINDS.getOrDefault(type, 0);
	}

	private static volatile java.util.Map<Material,Integer> traits = java.util.Map.of();

	protected static int materialTraits(Material material) {
		return traits.getOrDefault(material, 0);
	}

	private static void compileTraits() {
		Material[] types = Material.values();
		int[] kinds = new int[types.length], tags = new int[types.length];
		for (int i = 0; i < types.length; i++) {
			Material type = types[i];
			kinds[i] = materialKind(type);
			if (EARTH_BLOCKS.contains(type.toString())) tags[i] |= 1 << BloodRules.SOILS_OP_EARTH;
			if (METAL_BLOCKS.contains(type.toString())) tags[i] |= 1 << BloodRules.SOILS_OP_METAL;
			if (SAND_BLOCKS.contains(type.toString())) tags[i] |= 1 << BloodRules.SOILS_OP_SAND;
			if (SNOW_BLOCKS.contains(type.toString())) tags[i] |= 1 << BloodRules.SOILS_OP_SNOW;
			if (ICE_BLOCKS.contains(type.toString())) tags[i] |= 1 << BloodRules.SOILS_OP_ICE;
			if (PLANT_BLOCKS.contains(type.name())) tags[i] |= 1 << BloodRules.SOILS_OP_PLANT;
		}
		if (!BloodRules.soils_registry(kinds, tags)) throw new IllegalStateException("Incomplete terrain registry");
		var next = new java.util.EnumMap<Material,Integer>(Material.class);
		for (int i = 0; i < types.length; i++) next.put(types[i], tags[i]);
		traits = next;
	}

	private static Set<Material> getMudBlocks() {
		Set<Material> mudBlocks = new HashSet<>();
		KINDS.forEach((type, kind) -> { if ((kind & 256) != 0) mudBlocks.add(type); });
		return mudBlocks;
	}

	static {
		TRANSPARENT.clear();
		for (final Material mat : Material.values()) {
			if (GeneralMethods.isTransparent(mat)) {
				TRANSPARENT.add(mat);
			}
		}
		clearBendableMaterials();
		setupBendableMaterials();
	}

	public ElementalAbility(final Player player) {
		super(player);
	}

	public boolean isTransparent(final Block block) {
		return isTransparent(this.player, this.getName(), block);
	}

	public static void clearBendableMaterials() {
		EARTH_BLOCKS.clear();
		ICE_BLOCKS.clear();
		METAL_BLOCKS.clear();
		PLANT_BLOCKS.clear();
		SAND_BLOCKS.clear();
		SNOW_BLOCKS.clear();
		traits = java.util.Map.of();
	}

	public static List<String> getEarthbendableBlocks() {
		return new ArrayList<>(EARTH_BLOCKS);
	}

	public static void addTags(Set<String> outputSet, List<String> configList) {
		ListIterator<String> iterator = new ArrayList<String>(configList).listIterator();
		iterator.forEachRemaining(next -> {
			if (next.startsWith("#")) {
				NamespacedKey key = NamespacedKey.fromString(next.replaceFirst("#", ""));
				for (Material material : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class).getValues()) {
					outputSet.add(material.toString());
				}
			} else {
				outputSet.add(next.toUpperCase());
			}
		});
	}

	public static Material[] getTransparentMaterials() {
		return TRANSPARENT.toArray(new Material[TRANSPARENT.size()]);
	}

	public static HashSet<Material> getTransparentMaterialSet() {
		return new HashSet<>(TRANSPARENT);
	}

	public static boolean isAir(final Block block) {
		return block.getType().isAir() || (block.getBlockData() instanceof Light light && !light.isWaterlogged());
	}

	public static boolean isAir(final Material material) {
		var policy = BloodGate.ElementalAbility_isAir;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> material.isAir();
		        case 2 -> material == Material.LIGHT;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean isDay(final World world) {
		return BloodRules.element_phase(world.getTime(),
				world.getEnvironment() == Environment.NETHER || world.getEnvironment() == Environment.THE_END) == 0;
	}

	public static boolean isDawn(final World world) {
		return BloodRules.element_phase(world.getTime(),
				world.getEnvironment() == Environment.NETHER || world.getEnvironment() == Environment.THE_END) == 3;
	}

	public static boolean isDusk(final World world) {
		return BloodRules.element_phase(world.getTime(),
				world.getEnvironment() == Environment.NETHER || world.getEnvironment() == Environment.THE_END) == 1;
	}

	public static boolean isNight(final World world) {
		return BloodRules.element_phase(world.getTime(),
				world.getEnvironment() == Environment.NETHER || world.getEnvironment() == Environment.THE_END) == 2;
	}

	public static boolean isEarth(final Block block) {
		return block != null && isEarth(block.getType());
	}

	public static boolean isEarth(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_EARTH)) != 0;
	}

	public static boolean isFire(final Block block) {
		return block != null && isFire(block.getType());
	}

	public static boolean isFire(final Material material) {
		return (materialKind(material) & 2) != 0;
	}

	public static boolean isFullMoon(final World world) {
		return BloodRules.element_full_moon(world.getFullTime());
	}

	public static boolean isIce(final Block block) {
		return block != null && isIce(block.getType());
	}

	public static boolean isIce(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_ICE)) != 0;
	}

	public static boolean isLava(final Block block) {
		return block != null && isLava(block.getType());
	}

	public static boolean isLava(final Material material) {
		return (materialKind(material) & 4) != 0;
	}

	public static boolean isSnow(final Block block) {
		return block != null && isSnow(block.getType());
	}

	public static boolean isSnow(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_SNOW)) != 0;
	}

	public static boolean isMeltable(final Block block) {
		return block != null && (materialTraits(block.getType()) & (1 << BloodRules.SOILS_OP_MELT)) != 0;
	}

	public static boolean isMetal(final Block block) {
		return block != null && isMetal(block.getType());
	}

	public static boolean isMetal(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_METAL)) != 0;
	}

	public static boolean isMetalBlock(final Block block) {
		return isMetal(block);
	}

	public static boolean isMud(final Block block) {
		return block != null && isMud(block.getType());
	}

	public static boolean isMud(final Material material) {
		return MUD_BLOCKS.contains(material);
	}

	public static boolean isNegativeEffect(final PotionEffectType effect) {
		return EFFECT_KINDS.getOrDefault(effect, 0) == 3;
	}

	public static boolean isNeutralEffect(final PotionEffectType effect) {
		return EFFECT_KINDS.getOrDefault(effect, 0) == 2;
	}



	public static boolean isPlant(final Block block) {
		return block != null && isPlant(block.getType());
	}

	/** Solid plant sources must not become breakable foliage or passable cells for other moves. */
	public static boolean isPlant(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_FOLIAGE)) != 0 && !Tag.LOGS.isTagged(material);
	}

	public static boolean isPlantSource(final Material material) {
		// The vanilla logs tag includes its own dry result. Never draw twice from stripped wood.
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_PLANT)) != 0;
	}

	public static boolean isPositiveEffect(final PotionEffectType effect) {
		return EFFECT_KINDS.getOrDefault(effect, 0) == 1;
	}

	public static boolean isSand(final Block block) {
		return block != null && isSand(block.getType());
	}

	public static boolean isSand(final Material material) {
		return (materialTraits(material) & (1 << BloodRules.SOILS_OP_SAND)) != 0;
	}

	public static boolean isTransparent(final Player player, final Block block) {
		return isTransparent(player, null, block);
	}

	public static boolean isTransparent(final Player player, final String abilityName, final Block block) {
		var policy = BloodGate.ElementalAbility_isTransparent;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> TRANSPARENT.contains(block.getType());
		        case 2 -> RegionProtection.isRegionProtected(player, block.getLocation(), CoreAbility.getAbility(abilityName));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean isWater(final Block block) {
		if (block == null) {
			return false;
		} else if (block.getState() instanceof Container) {
			return false;
		} else {
			return isWater(block.getBlockData());
		}
	}

	public static boolean isWater(final BlockData data) {
		return (data instanceof Waterlogged) ? ((Waterlogged) data).isWaterlogged() : isWater(data.getMaterial());
	}

	public static boolean isWater(final Material material) {
		return (materialKind(material) & 1) != 0;
	}

	public double applyModifiers(double value) {
	    return value;
	}

	public static void setupBendableMaterials() {
		addTags(EARTH_BLOCKS, getConfig().getStringList( "Properties.Earth.EarthBlocks"));
		addTags(ICE_BLOCKS, getConfig().getStringList("Properties.Water.IceBlocks"));
		addTags(METAL_BLOCKS, getConfig().getStringList("Properties.Earth.MetalBlocks"));
		addTags(PLANT_BLOCKS, getConfig().getStringList("Properties.Water.PlantBlocks"));
		addTags(SAND_BLOCKS, getConfig().getStringList("Properties.Earth.SandBlocks"));
		addTags(SNOW_BLOCKS, getConfig().getStringList("Properties.Water.SnowBlocks"));
		compileTraits();
	}
}
