package com.projectsevenhavens.region;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ability.CoreAbility;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import org.bukkit.World;
import org.bukkit.entity.Player;

class WorldGuard extends RegionProtectionBase {

    protected WorldGuard() {
        super("WorldGuard");
    }

    @Override
    public boolean isRegionProtectedReal(Player player, org.bukkit.Location reallocation, CoreAbility ability, boolean igniteAbility, boolean explosiveAbility) {
        World world = reallocation.getWorld();

        if (player.hasPermission("worldguard.region.bypass." + world.getName())) return false;

        final com.sk89q.worldguard.WorldGuard wg = com.sk89q.worldguard.WorldGuard.getInstance();
        final Location location = BukkitAdapter.adapt(reallocation);
        int previous = 0;
        boolean allowed = true;
        while (previous != BloodRules.RECORDS_OP_BUILD) {
            previous = BloodRules.records_permission(previous, allowed, igniteAbility, explosiveAbility, true);
            switch (previous) {
                case BloodRules.RECORDS_OP_IGNITE -> allowed = player.hasPermission("worldguard.override.lighter")
                        || !wg.getPlatform().getGlobalStateManager().get(BukkitAdapter.adapt(world)).blockLighter;
                case BloodRules.RECORDS_OP_EXPLOSION ->
                        allowed = !wg.getPlatform().getGlobalStateManager().get(BukkitAdapter.adapt(world)).blockTNTExplosions;
                case BloodRules.RECORDS_OP_TNT -> allowed = wg.getPlatform().getRegionContainer().createQuery()
                        .queryState(location, WorldGuardPlugin.inst().wrapPlayer(player), Flags.TNT) != StateFlag.State.DENY;
                case BloodRules.RECORDS_OP_BUILD -> {}
                default -> { return true; }
            }
        }
        final StateFlag bendingflag = (StateFlag) com.sk89q.worldguard.WorldGuard.getInstance().getFlagRegistry().get("bending");
        final StateFlag.State state = bendingflag == null ? null : wg.getPlatform().getRegionContainer()
                .createQuery().queryState(location, WorldGuardPlugin.inst().wrapPlayer(player), bendingflag);
        final boolean canBuild = state == null && wg.getPlatform().getRegionContainer().createQuery()
                .testState(location, WorldGuardPlugin.inst().wrapPlayer(player), Flags.BUILD);
        return com.projectsevenhavens.util.BloodRules.profile_worldguard(state != null,
                state == StateFlag.State.DENY, canBuild);
    }
}
