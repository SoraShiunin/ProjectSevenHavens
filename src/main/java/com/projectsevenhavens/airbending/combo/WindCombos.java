package com.projectsevenhavens.airbending.combo;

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
        if (player == null || cast.getBendingPlayer() == null || CoreAbility.getAbilities(cast.getClass()).size() >= 128
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (cast.getBendingPlayer().canBendIgnoreBinds(cast) && !cast.isRemoved()) attempt.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    public static boolean commit(CoreAbility cast) {
        if (!CastChecks.active(cast) || !cast.getBendingPlayer().canBendIgnoreBinds(cast)
                || !CastChecks.active(cast) || !Stamina.spend(cast, false) || !CastChecks.active(cast)) return false;
        ChatUtil.castStarted(cast);
        return true;
    }
}
