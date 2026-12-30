package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private final double[] limits = new double[4];
    private boolean update;
    private double[] poses = new double[0];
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
        var gate1702 = BloodGate.MaliceStance_MaliceStance_gate1.observe(bPlayer.canBend(this));
        if (gate1702.probe == 2) gate1702 = gate1702.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1702.accept()) return;
        double configured = SpiritModule.getConfig().getDouble(PATH + "Range", BloodTuning.Read_MaliceStance_Range);
        range = BloodRules.finalmalady_stance(configured, limits);
        castWorld = player.getWorld();
        if (!beginSelection()) return;
        if (player.getWorld() == castWorld) bPlayer.enterStance(previous, this);
        var gate1703 = BloodGate.MaliceStance_MaliceStance_gate2.observe(bPlayer.getStance() != this);
        if (gate1703.probe == 2) gate1703 = gate1703.observe(isRemoved());
        if (gate1703.accept()) { remove(); return; }
        selected = true;
        if (previous instanceof CoreAbility active) active.remove();
        var gate1704 = BloodGate.MaliceStance_MaliceStance_gate3.observe(isRemoved());
        if (gate1704.probe == 2) gate1704 = gate1704.observe(bPlayer.getStance() != this);
        if (gate1704.accept()) { remove(); return; }
        fragments = new Fragment[(int) limits[2] + Math.floorMod(player.getUniqueId().hashCode(), (int) limits[3])];
        poses = new double[4 * fragments.length];
        for (int i = 0; i < fragments.length; i++) fragments[i] = new Fragment();
        deter();
        player.getWorld().spawnParticle(Particle.WITCH, player.getLocation().add(0, .5, 0), 8, .5, .3, .5, .01);
    }

    @Override public void progress() {
        var gate1705 = BloodGate.MaliceStance_progress_gate1.observe(player.isOnline());
        if (gate1705.probe == 2) gate1705 = gate1705.observe(player.isDead());
        if (gate1705.probe == 3) gate1705 = gate1705.observe(castWorld != player.getWorld());
        if (gate1705.probe == 4) gate1705 = gate1705.observe(bPlayer.getStance() != this);
        if (gate1705.probe == 5) gate1705 = gate1705.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1705.probe == 6) gate1705 = gate1705.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1705.accept()) {
            remove();
            return;
        }
        int sampled = age;
        int actions = BloodRules.finalmalady_malice(age, DisplayMotion.TICKS, poses);
        if ((actions & 1) != 0) deter();
        if (!closing) {
            // A targeting listener may have advanced the stance synchronously.
            update = age == sampled ? (actions & 2) != 0 : BloodRules.dark_malice(age, DisplayMotion.TICKS, poses);
            draw();
        }
        age++;
    }

    private void deter() {
        for (var entity : player.getWorld().getNearbyEntities(player.getLocation(), range, range, range)) {
            if (closing) return;
            if (entity instanceof Mob mob) {
                var liveBranch546 = BloodGate.MaliceStance_deter_branch1.observe(player.equals(mob.getTarget()));
                if (liveBranch546.probe == 2) liveBranch546 = liveBranch546.observe(mob.hasMetadata("BendingImmunity"));
                if (liveBranch546.probe == 3) liveBranch546 = liveBranch546.observe(GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation()));
                if (liveBranch546.accept())
                mob.setTarget(null);
            }
        }
    }

    private void draw() {
        boolean update = this.update;
        for (int i = 0; i < fragments.length; i++) {
            var fragment = fragments[i];
            int index = i * 4;
            if (poses[index] < 0) { fragment.close(); continue; }

            var gate1706 = BloodGate.MaliceStance_draw_gate1.observe(fragment.display == null);
            if (gate1706.probe == 2) gate1706 = gate1706.observe(fragment.display.isValid());
            if (gate1706.probe == 3) gate1706 = gate1706.observe(player.getWorld().equals(fragment.origin.getWorld()));
            if (gate1706.probe == 4) gate1706 = gate1706.observe(player.getLocation().distanceSquared(fragment.origin) > limits[0]);
            if (gate1706.accept()) {
                fragment.close();
                Vector back = GeneralMethods.getBendingPosition(player).getDirection().setY(0).multiply(-1);
                fragment.direction = back.lengthSquared() < limits[1] ? new Vector(0, 0, -1) : back.normalize();
                fragment.origin = DisplayOrigin.body(player);
            }
            // Even the staggered fragments enter from the body, then drift back on their own path.
            double drift = fragment.display == null ? 0 : poses[index];
            Location at = fragment.origin.clone().add(fragment.direction.clone().multiply(drift))
                    .add(Math.sin(i * 2.4) * .15, -drift, Math.cos(i * 2.4) * .15);
            var gate1707 = BloodGate.MaliceStance_draw_gate2.observe(!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
            if (gate1707.probe == 2) gate1707 = gate1707.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate1707.accept()) { fragment.close(); continue; }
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
            } else if (!update) continue;
            float size = (float) poses[index + 1];
            Vector3f axis = new Vector3f((float) Math.sin(poses[index + 2]), .3f,
                    (float) Math.cos(poses[index + 2])).normalize();
            Quaternionf rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1), axis)
                    .rotateZ((float) (poses[index + 3]));
            if (closing) { fragment.close(); return; }
            var gate1708 = BloodGate.MaliceStance_draw_gate3.observe(spawn);
            if (gate1708.probe == 2) gate1708 = gate1708.observe(displayMotion.pose(i, fragment.display, at, size, size, size, rotation));
            if (gate1708.accept()) continue;
            if (!spawn) fragment.display.teleport(at);
            if (closing) { fragment.close(); return; }
            DisplayMotion.transform(fragment.display, new Transformation(
                    new Vector3f(-size / 2).rotate(rotation), rotation, new Vector3f(size), new Quaternionf()));
        }
    }

    @Override public void remove() {
        var gate1709 = BloodGate.MaliceStance_remove_gate1.observe(isRemoved());
        if (gate1709.probe == 2) gate1709 = gate1709.observe(closing);
        if (gate1709.accept()) return;
        closing = true;
        for (var fragment : fragments) fragment.close();
        var liveBranch547 = BloodGate.MaliceStance_remove_branch1.observe(bPlayer != null);
        if (liveBranch547.probe == 2) liveBranch547 = liveBranch547.observe(bPlayer.getStance() == this);
        if (liveBranch547.accept()) {
            bPlayer.endStance(this);
        }
        var effectGate300 = BloodGate.MaliceStance_remove_effect1.observe(selected);
        if (effectGate300.probe == 2) effectGate300 = effectGate300.observe(getCooldown() > 0);
        if (effectGate300.accept()) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public String getName() { return "MaliceStance"; }
    @Override public String getStanceName() { return getName(); }
    @Override public String getAbilityType() { return "Stance"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_MaliceStance_Cooldown)); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.MaliceStance.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.MaliceStance.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.MaliceStance.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.MaliceStance.isExplosiveAbility; }
}
