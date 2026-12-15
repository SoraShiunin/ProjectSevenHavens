package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

/** Native adaptation of the Wilds MaliceStance entry and its cast-owned DarkFragments leak. */
public final class MaliceStance extends DarkAbility implements StanceAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String PATH = "Abilities.Spirits.DarkSpirit.MaliceStance.";
    private double range;
    private Fragment[] fragments = new Fragment[0];
    private int age;
    private org.bukkit.World castWorld;
    private boolean selected, closing;

    private static final class Fragment {
        BlockDisplay display;
        Location origin;
        Vector direction;
        void close() {
            if (display != null) display.remove();
            display = null;
        }
    }

    public MaliceStance(Player player) {
        super(player);
        if (player == null || bPlayer == null) return;
        StanceAbility previous = bPlayer.getStance();
        if (previous instanceof MaliceStance active) { active.remove(); return; }
        if (!bPlayer.canBend(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        double configured = SpiritModule.getConfig().getDouble(PATH + "Range", 16);
        range = Double.isFinite(configured) ? Math.clamp(configured, 1, 32) : 16;
        castWorld = player.getWorld();
        if (!beginSelection()) return;
        if (player.getWorld() == castWorld) bPlayer.enterStance(previous, this);
        if (bPlayer.getStance() != this || isRemoved()) { remove(); return; }
        selected = true;
        if (previous instanceof CoreAbility active) active.remove();
        if (isRemoved() || bPlayer.getStance() != this) { remove(); return; }
        fragments = new Fragment[3 + Math.floorMod(player.getUniqueId().hashCode(), 4)];
        for (int i = 0; i < fragments.length; i++) fragments[i] = new Fragment();
        deter();
        player.getWorld().spawnParticle(Particle.WITCH, player.getLocation().add(0, .5, 0), 8, .5, .3, .5, .01);
    }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || castWorld != player.getWorld() || bPlayer.getStance() != this
                || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }
        if (age % 10 == 0) deter();
        if (!closing) draw();
        age++;
    }

    private void deter() {
        for (var entity : player.getWorld().getNearbyEntities(player.getLocation(), range, range, range)) {
            if (closing) return;
            if (entity instanceof Mob mob && player.equals(mob.getTarget()) && !mob.hasMetadata("BendingImmunity")
                    && !GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation()))
                mob.setTarget(null);
        }
    }

    private void draw() {
        for (int i = 0; i < fragments.length; i++) {
            var fragment = fragments[i];
            int frame = Math.floorMod(age + i * 6, 28);
            if (frame >= 24) { fragment.close(); continue; }

            if (fragment.display == null || !fragment.display.isValid()
                    || !player.getWorld().equals(fragment.origin.getWorld())
                    || player.getLocation().distanceSquared(fragment.origin) > 64) {
                fragment.close();
                Vector back = GeneralMethods.getBendingPosition(player).getDirection().setY(0).multiply(-1);
                fragment.direction = back.lengthSquared() < .01 ? new Vector(0, 0, -1) : back.normalize();
                fragment.origin = DisplayOrigin.body(player);
            }
            // Even the staggered fragments enter from the body, then drift back on their own path.
            double drift = fragment.display == null ? 0 : frame * .035;
            Location at = fragment.origin.clone().add(fragment.direction.clone().multiply(drift))
                    .add(Math.sin(i * 2.4) * .15, -drift, Math.cos(i * 2.4) * .15);
            if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                    || GeneralMethods.isRegionProtectedFromBuild(this, at)) { fragment.close(); continue; }
            at.setYaw(0);
            at.setPitch(0);
            boolean spawn = fragment.display == null;
            if (spawn) {
                final Material material = SpiritPalette.DARK.segment(i);
                fragment.display = DisplaySpawn.block(at, visual -> {
                    visual.setBlock(material.createBlockData());
                    visual.setBrightness(SpiritPalette.DARK.brightness);
                    visual.setPersistent(false);
                    visual.setInvulnerable(true);
                    visual.setGravity(false);
                    visual.setShadowRadius(0);
                    visual.setShadowStrength(0);
                    DisplayMotion.smooth(visual);
                    visual.addScoreboardTag("psh_malice_shard");
                });
            } else if (age % DisplayMotion.TICKS != 0) continue;
            float size = (float) (.12 * (1 - frame / 24.0));
            Vector3f axis = new Vector3f((float) Math.sin(frame * .04 + i), .3f,
                    (float) Math.cos(frame * .04 + i)).normalize();
            Quaternionf rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1), axis)
                    .rotateZ((float) (frame * .05 + i));
            if (closing) { fragment.close(); return; }
            if (!spawn && !displayMotion.pose(i, fragment.display, at, size, size, size, rotation)) continue;
            if (!spawn) fragment.display.teleport(at);
            if (closing) { fragment.close(); return; }
            DisplayMotion.transform(fragment.display, new Transformation(
                    new Vector3f(-size / 2).rotate(rotation), rotation, new Vector3f(size), new Quaternionf()));
        }
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        for (var fragment : fragments) fragment.close();
        if (bPlayer != null && bPlayer.getStance() == this) {
            bPlayer.endStance(this);
        }
        if (selected && getCooldown() > 0) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public String getName() { return "MaliceStance"; }
    @Override public String getStanceName() { return getName(); }
    @Override public String getAbilityType() { return "Stance"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", 0)); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
