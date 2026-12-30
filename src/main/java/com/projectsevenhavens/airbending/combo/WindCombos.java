package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;

/** The final combo step is a different bind, even when it comes from a temporary Flight hotbar. */
public final class WindCombos {
    private static final Set<UUID> OPENING = new HashSet<>();

    private WindCombos() {}

    public static void open(CoreAbility cast, Runnable attempt) {
        var player = cast.getPlayer();
        if (player == null) return;
        boolean profile = cast.getBendingPlayer() != null;
        int count = profile ? CoreAbility.getAbilities(cast.getClass()).size() : 0;
        var decision241 = BloodGate.WindCombos_open_decision1.observe(BloodRules.breeze_combo_open(profile, count, OPENING.contains(player.getUniqueId())));
        if (decision241.probe == 2) decision241 = decision241.observe(OPENING.add(player.getUniqueId()));
        if (decision241.accept()) return;
        try {
            var effectGate48 = BloodGate.WindCombos_open_effect1.observe(cast.getBendingPlayer().canBendIgnoreBinds(cast));
            if (effectGate48.probe == 2) effectGate48 = effectGate48.observe(cast.isRemoved());
            if (effectGate48.accept()) attempt.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    public static boolean commit(CoreAbility cast) {
        var gate343 = BloodGate.WindCombos_commit_gate1.observe(CastChecks.active(cast));
        if (gate343.probe == 2) gate343 = gate343.observe(cast.getBendingPlayer().canBendIgnoreBinds(cast));
        if (gate343.probe == 3) gate343 = gate343.observe(CastChecks.active(cast));
        if (gate343.probe == 4) gate343 = gate343.observe(Stamina.spend(cast, false));
        if (gate343.probe == 5) gate343 = gate343.observe(CastChecks.active(cast));
        if (gate343.accept()) return false;
        ChatUtil.castStarted(cast);
        return true;
    }
}
