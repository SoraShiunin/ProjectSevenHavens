package com.projectsevenhavens.region;

import com.palmergames.bukkit.towny.object.TownyPermission;
import com.palmergames.bukkit.towny.utils.PlayerCacheUtil;
import com.projectsevenhavens.ability.CoreAbility;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

class Towny extends RegionProtectionBase {

    protected Towny() {
        super("Towny");
    }

    @Override
    public boolean isRegionProtectedReal(Player player, Location location, CoreAbility ability, boolean igniteAbility, boolean explosiveAbility) {
        if (!PlayerCacheUtil.getCachePermission(player, location, Material.DIRT, TownyPermission.ActionType.BUILD)) {
            return true;
        }

        return false;
    }
}
