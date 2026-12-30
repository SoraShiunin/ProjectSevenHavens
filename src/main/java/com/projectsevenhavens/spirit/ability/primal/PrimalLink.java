package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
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
    private PrimalConnectionLease lease;

    public PrimalLink(Player player) { super(player); }
    protected String path() { return "Abilities.Spirits.Primal." + getName() + "."; }
    private enum Gate { AUTHORIZED, CAN_BEND, NO_OFFERS, AVAILABLE, TRIPLE, SELECT, LIVE, OPEN, PAY, ACTIVATE, COMMIT, RETIRE_TETHERS, CONTROL }
    protected final boolean begin(Player recipient, boolean passenger) {
        if (bPlayer == null) return false;
        int[] gates = new int[15];
        Gate[] checks = Gate.values();
        PrimalConnectionLease pending = null;
        boolean committed = false;
        try {
            for (int pass = 0; pass < 2; pass++) {
                boolean selected = pass == 1;
                int configured = selected ? SpiritModule.getConfig().getInt(path() + "DurationTicks", 18000) : 0;
                int count = BloodRules.healers_bond(selected, configured, gates);
                for (int i = 0; i < count; i++) {
                    boolean accepted = switch (checks[gates[i]]) {
                        case AUTHORIZED -> PrimalConnectionLease.authorizedCaster(player, this);
                        case CAN_BEND -> bPlayer.canBendIgnoreBinds(this);
                        case NO_OFFERS -> !PrimalLink2.awaiting(player) && !PrimalLink2.awaiting(recipient);
                        case AVAILABLE -> PrimalConnectionLease.available(player, recipient, passenger);
                        case TRIPLE -> TetherAbility.tripleTargets(player).contains(recipient);
                        case SELECT -> beginSelection();
                        case LIVE -> !isRemoved();
                        case OPEN -> (pending = PrimalConnectionLease.open(player, recipient, this, passenger, gates[13])) != null;
                        case PAY -> Stamina.spend(this, false);
                        case ACTIVATE -> pending.activate();
                        case COMMIT -> { lease = pending; committed = true; yield true; }
                        case RETIRE_TETHERS -> { TetherAbility.endOwned(player); yield true; }
                        case CONTROL -> !isRemoved() && PrimalConnectionLease.controlsCaster(player);
                    };
                    if (!accepted) {
                        var effectGate363 = BloodGate.PrimalLink_begin_effect1.observe(selected);
                        if (effectGate363.probe == 2) effectGate363 = effectGate363.observe(i < gates[14]);
                        if (effectGate363.accept()) remove();
                        return false;
                    }
                }
            }
        } finally {
            var liveBranch585 = BloodGate.PrimalLink_begin_branch1.observe(pending != null);
            if (liveBranch585.probe == 2) liveBranch585 = liveBranch585.observe(committed);
            if (liveBranch585.accept()) pending.close();
        }
        player.sendMessage(getElement().getColor() + getName() + UiColors.POSITIVE + " active." + UiColors.TEXT + " Sneak to end the link.");
        recipient.sendMessage(getElement().getColor() + getName() + UiColors.POSITIVE + " active." + UiColors.TEXT + " Sneak to end the link.");
        return true;
    }

    static Player closest(Player caster, double radius) {
        var targets = TetherAbility.tripleTargets(caster).stream()
                .filter(target -> !PrimalConnectionLease.occupied(target) && !PrimalLink2.awaiting(target)).toList();
        if (targets.isEmpty()) return null;
        double[] distances = new double[targets.size()];
        Location origin = caster.getLocation();
        for (int i = 0; i < targets.size(); i++) distances[i] = targets.get(i).getLocation().distanceSquared(origin);
        int selected = BloodRules.tether_nearest(radius, distances);
        return selected < 0 ? null : targets.get(selected);
    }
    public static void pulse() {
        var owners = TetherAbility.chargedSpiritOwners();
        int[] steps = new int[7];
        int count = BloodRules.connected_automatic(owners.size(), steps);
        for (Player caster : owners) {
            BendingPlayer profile = null;
            Player target = null;
            for (int i = 0; i < count; i++) {
                boolean accepted = switch (steps[i]) {
                    case BloodRules.CONNECTED_OP_FREE -> !PrimalConnectionLease.occupied(caster);
                    case BloodRules.CONNECTED_OP_NO_OFFER -> !PrimalLink2.awaiting(caster);
                    case BloodRules.CONNECTED_OP_PROFILE -> (profile = BendingPlayer.getBendingPlayer(caster)) != null;
                    case BloodRules.CONNECTED_OP_AUTHORIZED -> {
                        CoreAbility automatic = getAbility("PrimalLink");
                        yield automatic != null && profile.canBendIgnoreBinds(automatic);
                    }
                    case BloodRules.CONNECTED_OP_NEAREST -> (target = closest(caster, steps[6])) != null;
                    case BloodRules.CONNECTED_OP_FOLLOW -> new PrimalLink(caster).begin(target, false);
                    default -> throw new IllegalStateException("Unknown automatic link action");
                };
                if (!accepted) break;
            }
        }
    }

    @Override public Object createNewComboInstance(Player player) { return null; }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_PRIMAL_LINK);
    }
    @Override public void progress() {
        var effectGate364 = BloodGate.PrimalLink_progress_effect1.observe(lease == null);
        if (effectGate364.probe == 2) effectGate364 = effectGate364.observe(isEnabled());
        if (effectGate364.probe == 3) effectGate364 = effectGate364.observe(lease.tick());
        if (effectGate364.accept()) remove();
    }
    @Override public void remove() {
        if (lease != null) {
            var owned = lease;
            lease = null;
            owned.close();
        }
        super.remove();
    }
    @Override public String getName() { return "PrimalLink"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.PrimalLink.getCooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(path() + "Enabled", true); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.PrimalLink.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.PrimalLink.isSneakAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.PrimalLink.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.PrimalLink.isExplosiveAbility; }
}
