package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;

/** A selected heat technique charges once and enters recovery only after a paid use. */
abstract class HeatTechnique extends FireAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private boolean committed;
    private BlockDisplay spark;
    private boolean displayed;
    private final double[] emberPose = new double[5];

    HeatTechnique(Player player) {
        super(player);
    }

    protected final boolean commit() {
        if (!committed) committed = CastChecks.pay(this);
        var decision717 = BloodGate.HeatTechnique_commit_decision1.observe(committed);
        if (decision717.probe == 2) decision717 = decision717.observe(CastChecks.active(this));
        return decision717.accept();
    }

    protected final Particle flame() {
        return getFireType() == Material.SOUL_FIRE ? Particle.SOUL_FIRE_FLAME : Particle.SMALL_FLAME;
    }

    /** One small, lit ember follows the charge. Particles remain if displays are vetoed. */
    protected final void ember(Location at) {
        var gate1339 = BloodGate.HeatTechnique_ember_gate1.observe(CastChecks.active(this));
        if (gate1339.probe == 2) gate1339 = gate1339.observe(CastChecks.permitted(this, at));
        if (gate1339.accept()) return;
        boolean due = displayMotion.due();
        var decision718 = BloodGate.HeatTechnique_ember_decision1.observe(due);
        if (decision718.probe == 2) decision718 = decision718.observe(spark != null);
        if (decision718.probe == 3) decision718 = decision718.observe(spark.isValid());
        boolean valid = decision718.accept();
        int draw = BloodRules.heat_ember(getRunningTicks(), due, valid, valid && spark.getWorld() == at.getWorld(),
                displayed, emberPose);
        if (draw == 0) return;
        var rotation = new Quaternionf().rotateY((float) emberPose[0]).rotateZ((float) emberPose[1]);
        float x = (float) emberPose[2], y = (float) emberPose[3], z = (float) emberPose[4];
        if (!displayMotion.pose(0, spark, at, x, y, z, rotation)) return;
        if (draw == 1) {
            displayed = true;
            Material material = getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.SHROOMLIGHT;
            spark = MovingBlock.spawn(this, at, material.createBlockData(), .1f);
            if (spark == null) return;
            spark.setBrightness(new Display.Brightness(15, 15));
            spark.setShadowRadius(0);
        } else {
            var liveBranch463 = BloodGate.HeatTechnique_ember_branch1.observe(spark == null);
            if (liveBranch463.probe == 2) liveBranch463 = liveBranch463.observe(MovingBlock.move(this, spark, at));
            if (liveBranch463.accept()) {
            retireEmber();
            return;
        }
        }
        MovingBlock.pose(spark, x, y, z, rotation);
    }

    protected final void retireEmber() {
        if (spark != null) spark.remove();
        spark = null;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        retireEmber();
        super.remove();
        var effectGate232 = BloodGate.HeatTechnique_remove_effect1.observe(committed);
        if (effectGate232.probe == 2) effectGate232 = effectGate232.observe(bPlayer != null);
        if (effectGate232.accept()) bPlayer.addCooldown(this);
    }

    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.HeatTechnique.isIgniteAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.HeatTechnique.isSneakAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.HeatTechnique.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.HeatTechnique.isHarmlessAbility; }
}
