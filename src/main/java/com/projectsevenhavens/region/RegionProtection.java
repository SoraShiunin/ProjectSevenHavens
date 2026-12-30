package com.projectsevenhavens.region;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.hooks.RegionProtectionHook;
import com.projectsevenhavens.util.BlockCacheElement;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class RegionProtection {

    public RegionProtection() {
        registerMissingProtections();
    }

    private static void registerMissingProtections() {
        if (enabled("WorldGuard")) new WorldGuard();
        if (enabled("Factions")) {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("Factions");
            String website = plugin.getDescription().getWebsite();
            if (website != null && website.toLowerCase().contains("factionsuuid")) {
                new FactionsUUID();
            } else {
                new SaberFactions();
            }
        }
        if (enabled("LWC")) new LWC();
        if (enabled("Towny")) new Towny();
        if (enabled("RedProtect")) new RedProtect();
        if (enabled("GriefDefender")) new GriefDefender();
        if (enabled("GriefPrevention")) new GriefPrevention();
        if (enabled("Residence")) new Residence();
        if (enabled("Lands")) new Lands();
        if (enabled("HuskTowns")) new HuskTowns();
    }

    /**
     * Registered region protections
     */
    private static Map<JavaPlugin, RegionProtectionHook> PROTECTIONS = new LinkedHashMap<>(); //LinkedHashMap keeps the hashmap order of insertion

    /**
     * Cached region protection
     */
    private static final Map<String, Map<Block, BlockCacheElement>> BLOCK_CACHE = new ConcurrentHashMap<>();
    private static long cacheMillis;
    private static final Map<RegionProtectionHook, Long> NEXT_WARNING = new ConcurrentHashMap<>();

    public static void invalidate(Player player) {
        BLOCK_CACHE.remove(player.getName());
    }

    /**
     * Register a new type of region protection to respect with bending.
     * @param plugin The plugin the region protection belongs to
     * @param hook The region protection hook
     */
    public static void registerRegionProtection(@NotNull JavaPlugin plugin, @NotNull RegionProtectionHook hook) {
        PROTECTIONS.put(plugin, hook);
        BLOCK_CACHE.clear();
    }

    /**
     * Removes region protection for the unloaded plugin.
     * To be called by BendingListener when a plugin unloads
     * @param plugin The plugin
     */
    public static void unloadPlugin(JavaPlugin plugin) {
        var removed = PROTECTIONS.remove(plugin);
        if (removed != null) {
            NEXT_WARNING.remove(removed);
            BLOCK_CACHE.clear();
        }
    }

    /**
     * Get a list of currently active custom region protections
     * @return Enabled region protections
     */
    public static Map<JavaPlugin, RegionProtectionHook> getActiveProtections() {
        return PROTECTIONS;
    }

    /**
     * Checks if a location is protected by region protection plugins. Abilities that damage terrain
     * will not damage the terrain (or progress) if this method returns true
     * @param player The player being checked
     * @param location The location to check
     * @param ability The ability to check
     * @return True if the region is protected by other plugins
     */
    public static boolean isRegionProtected(@NotNull Player player, @Nullable Location location, @Nullable CoreAbility ability) {
        // Visuals check many samples per tick. Resolve the block only when the journal or a
        // protection cache needs it. The source fence must still run before the cache.
        final Location at = location != null ? location : player.getLocation();
        if (com.projectsevenhavens.earthbending.metal.Extraction.isSourceFenced(at)) {
            return true;
        }
        if (PROTECTIONS.isEmpty()) return false;
        if (cacheMillis == 0) return isRegionProtectedCached(player, location, ability);
        final String playerName = player.getName();
        final Block block = at.getBlock();
        final var blockMap = BLOCK_CACHE.computeIfAbsent(playerName, name -> new ConcurrentHashMap<>());
        final var entry = blockMap.get(block);
        long now = System.currentTimeMillis();
        // Both the caster's cell and the destination were checked. Never reuse a previous session's result.
        if (entry != null) {
            boolean samePlayer = entry.getPlayer() == player;
            boolean sameAbility = samePlayer && entry.getAbility() == ability;
            boolean sameOrigin = sameAbility && entry.getOrigin().equals(player.getLocation().getBlock());
            if (com.projectsevenhavens.util.BloodRules.profile_region_cache(samePlayer, sameAbility, sameOrigin,
                    now, entry.getTime(), cacheMillis)) return entry.isAllowed();
        }
        final boolean value = isRegionProtectedCached(player, location, ability);
        blockMap.put(block, new BlockCacheElement(player, block, ability, value, now));
        return value;
    }
    
    /**
     * Checks if a location is protected by region protection plugins. Abilities that damage terrain
     * will not damage the terrain (or progress) if this method returns true
     * @param player The player being checked
     * @param location The location to check
     * @param ability The ability to check
     * @return True if the region is protected by other plugins
     */
    public static boolean isRegionProtected(@NotNull Player player, @Nullable Location location, @Nullable String ability) {
        return isRegionProtected(player, location, CoreAbility.getAbility(ability));
    }

    /**
     * Checks if a location is protected by region protection plugins. Abilities that damage terrain
     * will not damage the terrain (or progress) if this method returns true
     * @param player The player being checked
     * @param location The location to check
     * @return True if the region is protected by other plugins
     */
    public static boolean isRegionProtected(@NotNull Player player, @Nullable Location location) {
        return isRegionProtected(player, location, (CoreAbility) null);
    }

    /**
     * Checks if a location is protected by region protection plugins. Abilities that damage terrain
     * will not damage the terrain (or progress) if this method returns true
     * @param ability The ability being checked
     * @param location The location to check
     * @return True if the region is protected by other plugins
     */
    public static boolean isRegionProtected(@NotNull CoreAbility ability, @Nullable Location location) {
        return isRegionProtected(ability.getPlayer(), location, ability);
    }


    /**
     * Checks if a location is protected by region protection plugins. Abilities that damage terrain
     * will not damage the terrain (or progress) if this method returns true
     * @param player The player being checked
     * @param ability The ability to check
     * @return True if the region is protected by other plugins
     */
    public static boolean isRegionProtected(@NotNull Player player, @Nullable CoreAbility ability) {
        return isRegionProtected(player, null, ability);
    }

    protected static boolean isRegionProtectedCached(Player player, Location location, CoreAbility ability) {
        if (location != null && checkAll(player, location, ability)) return true;
        // A hook can move the caster. Check their current location when it differs
        // from the destination, without replaying a successful check at the exact same spot.
        Location origin = player.getLocation();
        return !origin.equals(location) && checkAll(player, origin, ability);
    }

    private static boolean checkAll(Player player, Location location, CoreAbility ability) {
        for (RegionProtectionHook protection : RegionProtection.getActiveProtections().values()) {
            try {
                if (protection.isRegionProtected(player, location, ability)) {
                    return true;
                }
            } catch (Exception | LinkageError failure) {
                long now = System.currentTimeMillis();
                if (now >= NEXT_WARNING.getOrDefault(protection, 0L)) {
                    NEXT_WARNING.put(protection, now + 60000);
                    ProjectSevenHavens.log.log(java.util.logging.Level.WARNING,
                            "Region check failed for " + protection.getClass().getSimpleName() + ". Blocking this action.", failure);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Internal use only!
     * @param period The time, in milliseconds, to clean the cache
     */
    public static void startCleanCacheTask(double period) {
        // Reload reschedules this task. A provider ignored at boot may now be required.
        registerMissingProtections();
        BLOCK_CACHE.clear();
        cacheMillis = BloodRules.records_cache_period(period);
        if (cacheMillis == 0) return;
        Bukkit.getScheduler().runTaskTimer(ProjectSevenHavens.plugin, () -> {
            long now = System.currentTimeMillis();
            BLOCK_CACHE.forEach((name, map) -> {
                map.values().removeIf(entry -> com.projectsevenhavens.util.BloodRules.profile_region_expired(now, entry.getTime(), cacheMillis));
                if (map.isEmpty()) BLOCK_CACHE.remove(name, map);
            });
        }, 1L, com.projectsevenhavens.util.BloodRules.profile_region_interval(cacheMillis));
    }

    private static boolean enabled(String plugin) {
        var manager = Bukkit.getPluginManager();
        if (!manager.isPluginEnabled(plugin) || PROTECTIONS.containsKey(manager.getPlugin(plugin))) return false;
        String path = plugin.equals("Residence") ? "Residence.Respect" : "Respect" + plugin;
        return com.projectsevenhavens.configuration.ConfigManager.defaultConfig.get()
                .getBoolean("Properties.RegionProtection." + path);
    }
}
