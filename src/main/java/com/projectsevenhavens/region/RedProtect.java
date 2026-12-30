package com.projectsevenhavens.region;

import com.projectsevenhavens.util.BloodRules;

import br.net.fabiozumbi12.RedProtect.Bukkit.API.RedProtectAPI;
import br.net.fabiozumbi12.RedProtect.Bukkit.Region;
import com.projectsevenhavens.ability.CoreAbility;
import org.bukkit.Location;
import org.bukkit.entity.Player;

class RedProtect extends RegionProtectionBase {

    protected RedProtect() {
        super("RedProtect");
    }

    @Override
    public boolean isRegionProtectedReal(Player player, Location location, CoreAbility ability, boolean igniteAbility, boolean explosiveAbility) {
        final RedProtectAPI api = br.net.fabiozumbi12.RedProtect.Bukkit.RedProtect.get().getAPI();
        final Region region = api.getRegion(location);
        if (region == null) return false;
        final boolean build = region.canBuild(player);
        return BloodRules.records_fire_region(build, build && region.canFire(), igniteAbility, explosiveAbility);
    }
}
