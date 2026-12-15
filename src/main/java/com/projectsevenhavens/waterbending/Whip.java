package com.projectsevenhavens.waterbending;

import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Unlike Stream the lash never parks. Each step follows the current view from its previous tip. */
public final class Whip extends WaterLash {
    private boolean lifted;

    public Whip(Player player) {
        super(player);
        begin(WaterSourceVolume.finiteUnits(2), 12, true, true);
    }

    @Override public void progress() {
        if (!leaveSource() || !maintain()) { remove(); return; }
        if (!player.isSneaking() || getRunningTicks() >= 200) { finish(); return; }
        if (!due(WaterPace.ATTACK)) return;
        Vector forward = GeneralMethods.getBendingEye(player).getDirection();
        Vector step = lifted ? forward.clone() : new Vector();
        if (head.clone().add(step).distanceSquared(origin) > range * range) { finish(); return; }
        lifted = true;
        advance(step, forward.multiply(.8), false);
    }

    @Override public String getName() { return "Whip"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
}
