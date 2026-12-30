package com.projectsevenhavens.region;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import me.angeschossen.lands.api.LandsIntegration;
import me.angeschossen.lands.api.flags.Flags;
import me.angeschossen.lands.api.flags.enums.FlagTarget;
import me.angeschossen.lands.api.flags.enums.RoleFlagCategory;
import me.angeschossen.lands.api.flags.type.RoleFlag;
import me.angeschossen.lands.api.land.Area;
import org.bukkit.Location;
import org.bukkit.entity.Player;

class Lands extends RegionProtectionBase {

    protected LandsIntegration landsIntegration;

    protected Lands() {
        super("Lands");

        this.landsIntegration = LandsIntegration.of(ProjectSevenHavens.plugin);
    }

    @Override
    public boolean isRegionProtectedReal(Player player, Location location, CoreAbility ability, boolean igniteAbility, boolean explosiveAbility) {
        final Area area = this.landsIntegration.getArea(location);
        if (area == null) return false;
        int previous = 0;
        boolean allowed = true;
        while (true) {
            previous = BloodRules.records_permission(previous, allowed, igniteAbility, explosiveAbility, false);
            switch (previous) {
                case BloodRules.RECORDS_OP_IGNITE -> allowed = area.hasFlag(player.getUniqueId(), Flags.BLOCK_IGNITE);
                case BloodRules.RECORDS_OP_EXPLOSION -> allowed = area.hasNaturalFlag(Flags.TNT_GRIEFING);
                case BloodRules.RECORDS_OP_BUILD -> { return !area.hasFlag(player.getUniqueId(), Flags.BLOCK_BREAK); }
                default -> { return true; }
            }
        }
    }
}
