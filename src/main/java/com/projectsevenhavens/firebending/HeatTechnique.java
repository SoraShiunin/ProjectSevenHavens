package com.projectsevenhavens.firebending;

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

    HeatTechnique(Player player) {
        super(player);
    }

    protected final boolean commit() {
        if (!committed) committed = CastChecks.pay(this);
        return committed && CastChecks.active(this);
    }

    protected final Particle flame() {
        return getFireType() == Material.SOUL_FIRE ? Particle.SOUL_FIRE_FLAME : Particle.SMALL_FLAME;
    }

    /** One small, lit ember follows the charge. Particles remain if displays are vetoed. */
    protected final void ember(Location at) {
        if (!CastChecks.active(this) || !CastChecks.permitted(this, at)) return;
        if (!displayMotion.due() && spark != null && spark.isValid() && spark.getWorld() == at.getWorld()) return;
        var rotation = new Quaternionf().rotateY(getRunningTicks() * .28f).rotateZ(.7f);
        if (!displayMotion.pose(0, spark, at, .10f, .14f, .10f, rotation)) return;
        if (!displayed) {
            displayed = true;
            Material material = getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.SHROOMLIGHT;
            spark = MovingBlock.spawn(this, at, material.createBlockData(), .1f);
            if (spark == null) return;
            spark.setBrightness(new Display.Brightness(15, 15));
            spark.setShadowRadius(0);
        } else if (spark == null || !MovingBlock.move(this, spark, at)) {
            retireEmber();
            return;
        }
        MovingBlock.pose(spark, .10f, .14f, .10f, rotation);
    }

    protected final void retireEmber() {
        if (spark != null) spark.remove();
        spark = null;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        retireEmber();
        super.remove();
        if (committed && bPlayer != null) bPlayer.addCooldown(this);
    }

    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
