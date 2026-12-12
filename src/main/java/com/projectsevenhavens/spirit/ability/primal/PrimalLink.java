package com.projectsevenhavens.spirit.ability.primal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Automatically follow the companion reached by three of the caster's own charged tethers. */
public class PrimalLink extends PrimalAbility implements ComboAbility {
    private static final List<String> TETHERS = List.of("SpiritTether", "LightTether", "DarkTether");
    private PrimalConnectionLease lease;

    public PrimalLink(Player player) { super(player); }
    protected String path() { return "Abilities.Spirits.Primal." + getName() + "."; }
    protected final boolean begin(Player recipient, boolean passenger) {
        if (bPlayer == null || !PrimalConnectionLease.authorizedCaster(player, this)
                || !bPlayer.canBendIgnoreBinds(this) || PrimalLink2.awaiting(player)
                || PrimalLink2.awaiting(recipient) || !PrimalConnectionLease.available(player, recipient, passenger)
                || !TetherAbility.tripleTargets(player).contains(recipient) || !beginSelection()) return false;
        int duration = Math.clamp(SpiritModule.getConfig().getInt(path() + "DurationTicks", 18000), 1, 18000);
        if (!PrimalConnectionLease.authorizedCaster(player, this) || !bPlayer.canBendIgnoreBinds(this)
                || PrimalLink2.awaiting(player) || PrimalLink2.awaiting(recipient)
                || !TetherAbility.tripleTargets(player).contains(recipient) || isRemoved()) { remove(); return false; }
        var pending = PrimalConnectionLease.open(player, recipient, this, passenger, duration);
        if (pending == null) { remove(); return false; }
        try {
            if (isRemoved() || !Stamina.spend(this, false) || !pending.activate() || isRemoved()) {
                remove();
                return false;
            }
            lease = pending;
        } finally {
            if (lease != pending) pending.close();
        }
        if (passenger) TetherAbility.endOwned(player);
        if (getCooldown() > 0) bPlayer.addCooldown(this);
        if (isRemoved() || !PrimalConnectionLease.controlsCaster(player)) return false;
        player.sendMessage(getName() + " active. Sneak to end the link.");
        recipient.sendMessage(getName() + " active. Sneak to end the link.");
        return true;
    }

    static Player closest(Player caster, double radius) {
        return TetherAbility.tripleTargets(caster).stream().filter(target -> !PrimalConnectionLease.occupied(target) && !PrimalLink2.awaiting(target))
                .filter(target -> target.getLocation().distanceSquared(caster.getLocation()) <= radius * radius)
                .min(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(caster.getLocation())))
                .orElse(null);
    }
    public static void pulse() {
        for (Player caster : TetherAbility.chargedSpiritOwners()) {
            if (PrimalConnectionLease.occupied(caster) || PrimalLink2.awaiting(caster)) continue;
            BendingPlayer profile = BendingPlayer.getBendingPlayer(caster);
            if (profile == null) continue;
            CoreAbility alternate = getAbility("PrimalLink2");
            long age = TetherAbility.tripleAge(caster);
            if (age < 0) continue;
            // Keep a finite window for the companion's consent gesture, even on a hotbar with only tethers.
            if (age < ComboManager.comboWindow() && alternate != null && profile.canBendIgnoreBinds(alternate)
                    && TETHERS.stream().anyMatch(name -> name.equalsIgnoreCase(profile.getBoundAbilityName()))) continue;
            CoreAbility automatic = getAbility("PrimalLink");
            if (automatic == null || !profile.canBendIgnoreBinds(automatic)) continue;
            Player target = closest(caster, 48);
            if (target != null) new PrimalLink(caster).begin(target, false);
        }
    }

    @Override public Object createNewComboInstance(Player player) { return null; }
    @Override public ArrayList<AbilityInformation> getCombination() {
        var result = new ArrayList<AbilityInformation>();
        for (String tether : TETHERS) result.add(new AbilityInformation(tether, ClickType.SHIFT_DOWN));
        return result;
    }
    @Override public void progress() {
        if (lease == null || !isEnabled() || !lease.tick()) remove();
    }
    @Override public void remove() {
        if (lease != null) {
            var owned = lease;
            lease = null;
            owned.close();
            if (!(this instanceof PrimalLink2)) TetherAbility.endOwned(player);
        }
        super.remove();
    }
    @Override public String getName() { return "PrimalLink"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return 0; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(path() + "Enabled", true); }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
