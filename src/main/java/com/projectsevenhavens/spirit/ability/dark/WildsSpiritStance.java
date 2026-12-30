package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
    private boolean wasSelected, closing;
    private final org.bukkit.World castWorld;

    protected WildsSpiritStance(Player player) { super(player); castWorld = player == null ? null : player.getWorld(); }

    protected final boolean toggle() {
        if (player == null || bPlayer == null) return false;
        StanceAbility previous = bPlayer.getStance();
        boolean same = previous != null && getName().equalsIgnoreCase(previous.getStanceName());
        CoreAbility active = previous instanceof CoreAbility cast ? cast : null;
        long plan = BloodRules.darkdrive_toggle(same && active != null && !active.isRemoved(), active != null);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DARKDRIVE_OP_TOGGLE_OFF -> { active.remove(); return false; }
                case BloodRules.DARKDRIVE_OP_BEND -> { if (!bPlayer.canBend(this)) return false; }
                case BloodRules.DARKDRIVE_OP_PROTECT -> {
                    if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return false;
                }
                case BloodRules.DARKDRIVE_OP_SELECT -> { if (!beginSelection()) return false; }
                case BloodRules.DARKDRIVE_OP_ENTER -> {
                    if (player.getWorld() == castWorld) bPlayer.enterStance(previous, this);
                }
                case BloodRules.DARKDRIVE_OP_COMMIT -> {
                    if (bPlayer.getStance() != this) { remove(); return false; }
                    wasSelected = true;
                }
                case BloodRules.DARKDRIVE_OP_RETIRE -> active.remove();
                case BloodRules.DARKDRIVE_OP_CONFIRM -> { return !closing && !isRemoved() && bPlayer.getStance() == this; }
                default -> throw new IllegalStateException("Unknown dark stance transition");
            }
        }
        return false;
    }

    protected final boolean stillActive() {
        return stancePhase() != 0;
    }

    private int stancePhase() {
        if (player == null || bPlayer == null) return 0;
        int phase = BloodRules.shade_stance(age, closing, isRemoved(), player.getWorld() == castWorld,
                player.isOnline(), player.isDead(), bPlayer.getStance() == this);
        var gate1748 = BloodGate.WildsSpiritStance_stancePhase_gate1.observe(phase == 0);
        if (gate1748.probe == 2) gate1748 = gate1748.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1748.probe == 3) gate1748 = gate1748.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1748.accept()) return 0;
        return phase;
    }

    protected final String configPath() { return "Abilities.Spirits.DarkSpirit." + getName() + "."; }

    @Override public final void progress() {
        int phase = stancePhase();
        if (phase == 0) { remove(); return; }
        age++;
        if (phase == 2) player.getWorld().spawnParticle(Particle.WITCH,
                player.getLocation().add(0, 1, 0), 3, .35, .35, .35);
    }
    @Override public void remove() {
        var gate1749 = BloodGate.WildsSpiritStance_remove_gate1.observe(isRemoved());
        if (gate1749.probe == 2) gate1749 = gate1749.observe(closing);
        if (gate1749.accept()) return;
        closing = true;
        var effectGate305 = BloodGate.WildsSpiritStance_remove_effect1.observe(wasSelected);
        if (effectGate305.probe == 2) effectGate305 = effectGate305.observe(getCooldown() > 0);
        if (effectGate305.accept()) bPlayer.addCooldown(this);
        var liveBranch554 = BloodGate.WildsSpiritStance_remove_branch1.observe(bPlayer != null);
        if (liveBranch554.probe == 2) liveBranch554 = liveBranch554.observe(bPlayer.getStance() == this);
        if (liveBranch554.accept()) bPlayer.endStance(this);
        super.remove();
    }
    @Override public final String getStanceName() { return getName(); }
    @Override public final String getAbilityType() { return "Stance"; }
    @Override public final Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public final long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(configPath() + "Cooldown", 2000)); }
    @Override public final boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WildsSpiritStance.isSneakAbility; }
    @Override public final boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WildsSpiritStance.isHarmlessAbility; }
    @Override public final boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.WildsSpiritStance.isIgniteAbility; }
    @Override public final boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.WildsSpiritStance.isExplosiveAbility; }
}
