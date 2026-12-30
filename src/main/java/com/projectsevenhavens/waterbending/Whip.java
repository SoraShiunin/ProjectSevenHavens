package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Unlike Stream the lash never parks. Each step follows the current view from its previous tip. */
public final class Whip extends WaterLash {
    // Displacement, impulse and the latched lift state.
    private final double[] stroke = new double[7];

    public Whip(Player player) {
        super(player);
        int[] options = new int[3];
        int units = BloodRules.rays_whip_open(options);
        begin(WaterSourceVolume.finiteUnits(units), options[0], options[1] != 0, options[2] != 0);
    }

    @Override public void progress() {
        var decision1267 = BloodGate.Whip_progress_decision1.observe(leaveSource());
        if (decision1267.probe == 2) decision1267 = decision1267.observe(maintain());
        boolean active = decision1267.accept();
        switch (BloodRules.spray_whip(active, active && player.isSneaking(), getRunningTicks())) {
            case -1 -> { remove(); return; }
            case 0 -> { finish(); return; }
        }
        if (!due(WaterPace.ATTACK)) return;
        Vector forward = GeneralMethods.getBendingEye(player).getDirection();
        if (!BloodRules.rays_stroke(range, head.getX(), head.getY(), head.getZ(),
                origin.getX(), origin.getY(), origin.getZ(), forward.getX(), forward.getY(), forward.getZ(), stroke)) {
            finish();
            return;
        }
        advance(new Vector(stroke[0], stroke[1], stroke[2]), new Vector(stroke[3], stroke[4], stroke[5]), false);
    }

    @Override public String getName() { return "Whip"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, BloodTuning.Wilds_Whip_Cooldown); }
}
