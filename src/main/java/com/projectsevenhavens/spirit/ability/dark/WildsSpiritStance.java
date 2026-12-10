package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

/** One cast-owned stance at a time; released on replacement, invalidation, or plugin cleanup. */
abstract class WildsSpiritStance extends DarkAbility implements StanceAbility {
    private int age;
    private boolean wasSelected;

    protected WildsSpiritStance(Player player) { super(player); }

    protected final boolean toggle() {
        if (player == null || bPlayer == null) return false;
        StanceAbility previous = bPlayer.getStance();
        if (previous != null && getName().equalsIgnoreCase(previous.getStanceName())
                && previous instanceof CoreAbility active && !active.isRemoved()) {
            active.remove();
            return false;
        }
        if (!bPlayer.canBend(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()))
            return false;
        start();
        if (!isStarted() || isRemoved()) return false;
        bPlayer.setStance(this);
        if (bPlayer.getStance() != this) { remove(); return false; }
        wasSelected = true;
        if (previous instanceof CoreAbility active) active.remove();
        return true;
    }

    protected final boolean stillActive() {
        return !isRemoved() && player != null && player.isOnline() && !player.isDead()
                && bPlayer != null && bPlayer.getStance() == this && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    protected final String configPath() { return "Abilities.Spirits.DarkSpirit." + getName() + "."; }

    @Override public final void progress() {
        if (!stillActive()) { remove(); return; }
        if (age++ % 12 == 0) player.getWorld().spawnParticle(Particle.WITCH,
                player.getLocation().add(0, 1, 0), 3, .35, .35, .35);
    }
    @Override public void remove() {
        if (isRemoved()) return;
        if (wasSelected && getCooldown() > 0) bPlayer.addCooldown(this);
        if (bPlayer != null && bPlayer.getStance() == this) bPlayer.setStance(null);
        super.remove();
    }
    @Override public final String getStanceName() { return getName(); }
    @Override public final String getAbilityType() { return "Stance"; }
    @Override public final Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public final long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(configPath() + "Cooldown", 2000)); }
    @Override public final boolean isSneakAbility() { return false; }
    @Override public final boolean isHarmlessAbility() { return true; }
    @Override public final boolean isIgniteAbility() { return false; }
    @Override public final boolean isExplosiveAbility() { return false; }
}