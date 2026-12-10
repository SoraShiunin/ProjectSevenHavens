package com.projectsevenhavens.spirit.ability.primal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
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
        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || PrimalConnectionLease.occupied(player)
                || !TetherAbility.tripleTargets(player).contains(recipient)) return false;
        start(false);
        if (!isStarted() || isRemoved()) return false;
        int duration = Math.clamp(SpiritModule.getConfig().getInt(path() + "DurationTicks", 18000), 1, 18000);
        lease = PrimalConnectionLease.open(player, recipient, this, passenger, duration);
        if (lease == null) { remove(); return false; }
        if (passenger && !Stamina.spend(this, false)) { lease.close(); lease = null; remove(); return false; }
        if (getCooldown() > 0) bPlayer.addCooldown(this);
        player.sendMessage(getName() + " active. Sneak to end the link.");
        if (passenger) recipient.sendMessage(getName() + " active. Sneak to end the link.");
        return true;
    }

    static Player closest(Player caster, double radius) {
        return TetherAbility.tripleTargets(caster).stream().filter(target -> !PrimalConnectionLease.occupied(target))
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
            boolean canOffer = alternate != null && profile.canBind(alternate);
            // Give the alternate gesture path control while any ingredient tether is selected.
            if (canOffer && TETHERS.stream().anyMatch(name -> name.equalsIgnoreCase(profile.getBoundAbilityName()))) continue;
            CoreAbility automatic = getAbility("PrimalLink");
            if (automatic == null || !profile.canBendIgnoreBinds(automatic)) continue;
            Player target = closest(caster, 6);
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