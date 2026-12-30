package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary cushion consumed by one consenting player's damaging landing. */
public final class LandingDraft extends AirAbility implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double radius, range, cap;
    private int charge, duration;
    private SurfaceMark floor;
    private Location center;
    private long ready = -1;
    private boolean reserved;

    public LandingDraft(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!SurfaceMark.grounded(player)) return;
            double rawRadius = Wilds.number(this, "radius", BloodTuning.Wilds_LandingDraft_Radius);
            double rawRange = Wilds.number(this, "range", BloodTuning.Wilds_LandingDraft_Range);
            int wait = Wilds.ticks(this, "charge", BloodTuning.Wilds_LandingDraft_Charge);
            int ticks = Wilds.ticks(this, "duration", BloodTuning.Wilds_LandingDraft_Duration);
            double[] settings = {rawRadius, rawRange,
                    Wilds.number(this, "maximum-reduction", BloodTuning.Wilds_LandingDraft_MaximumReduction), 0};
            duration = BloodRules.draft_cushion_config(wait, ticks, settings);
            radius = settings[0]; range = settings[1]; cap = settings[2]; charge = (int) settings[3];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_LandingDraft_Cooldown);
            floor = SurfaceMark.aim(this, range);
            var gate271 = BloodGate.LandingDraft_LandingDraft_gate1.observe(floor == null);
            if (gate271.probe == 2) gate271 = gate271.observe(floor.face() != BlockFace.UP);
            if (gate271.accept()) return;
            center = floor.point().clone().subtract(0, .04, 0);
            if (clearPatch()) start(false);
        });
    }

    private boolean clearPatch() {
        if (!floor.intact(this)) return false;
        // A radius of at most three blocks covers at most seven columns per axis.
        int[] columns = new int[7 * 7 * 2];
        double[] boxes = new double[7 * 7 * 6];
        int n = BloodRules.draft_patch(center.getX(), center.getY(), center.getZ(), radius, columns, boxes);
        if (n < 0) return false;
        for (int i = 0; i < n; i += 6) {
            var column = new BoundingBox(boxes[i], boxes[i+1], boxes[i+2], boxes[i+3], boxes[i+4], boxes[i+5]);
            if (!CastChecks.clearBody(this, player, column, null)) return false;
        }
        return true;
    }

    @Override public boolean holding() { return ready < 0; }

    @Override public void progress() {
        var decision165 = BloodGate.LandingDraft_progress_decision1.observe(CastChecks.maintain(this, holding()));
        if (decision165.probe == 2) decision165 = decision165.observe(floor.intact(this));
        boolean maintained = decision165.accept();
        boolean preparing = holding();
        var decision166 = BloodGate.LandingDraft_progress_decision2.observe(maintained);
        if (decision166.probe == 2) decision166 = decision166.observe(preparing);
        if (decision166.probe == 3) decision166 = decision166.observe(player.isSneaking());
        if (decision166.probe == 4) decision166 = decision166.observe(SurfaceMark.grounded(player));
        if (decision166.probe == 5) decision166 = decision166.observe(floor.visible(this, range));
        boolean visible = decision166.accept();
        Location from = visible ? GeneralMethods.getBendingEye(player) : null;
        double[] travel = new double[3];
        if (visible) {
            var delta = floor.point().toVector().subtract(from.toVector());
            travel[0] = delta.getX(); travel[1] = delta.getY(); travel[2] = delta.getZ();
        }
        switch (BloodRules.draft_landing(maintained, preparing, visible, getRunningTicks(), range, charge, travel)) {
            case -1 -> { remove(); return; }
            case 1 -> {
                Location gust = from.clone().add(travel[0], travel[1], travel[2]);
                gust.getWorld().spawnParticle(Particle.CLOUD, gust, 3, .075, .075, .075, .008);
                return;
            }
            case 2 -> {
                var gate272 = BloodGate.LandingDraft_progress_gate1.observe(clearPatch());
                if (gate272.probe == 2) gate272 = gate272.observe(CastChecks.pay(this));
                if (gate272.accept()) { remove(); return; }
                ready = getRunningTicks();
                bPlayer.addCooldown(this);
                if (getConfig().getBoolean("Properties.Air.PlaySound"))
                    center.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .7f, 1.4f);
            }
        }
        double[] ring = new double[13 * 3];
        int samples = BloodRules.wind_draft(getRunningTicks(), ready, duration, radius, ring);
        if (samples < 0) { remove(); return; }
        for (int i = 0; i < samples; i++) {
            double angle = ring[i * 3], r = ring[i * 3 + 1];
            Location point = center.clone().add(r * Math.cos(angle), ring[i * 3 + 2], r * Math.sin(angle));
            if (CastChecks.permitted(this, point))
                point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .01, .01, .01, .002);
        }
    }

    public double reserve(Player recipient, double damage) {
        if (center == null || recipient.getWorld() != center.getWorld()) return 0;
        Location feet = recipient.getLocation();
        var decision167 = BloodGate.LandingDraft_reserve_decision1.observe(!BloodRules.gusts_landing(reserved, getRunningTicks(), ready, duration, cap, recipient.isSneaking(), recipient.getGameMode() == GameMode.SPECTATOR, recipient.isDead(), recipient.isInvulnerable() || recipient.hasMetadata("BendingImmunity"), feet.getX() - center.getX(), feet.getY() - center.getY(), feet.getZ() - center.getZ(), radius));
        if (decision167.probe == 2) decision167 = decision167.observe(player.canSee(recipient));
        if (decision167.probe == 3) decision167 = decision167.observe(CastChecks.maintain(this, false));
        if (decision167.probe == 4) decision167 = decision167.observe(CastChecks.permitted(this, feet));
        if (decision167.probe == 5) decision167 = decision167.observe(RegionProtection.isRegionProtected(recipient, feet, this));
        if (decision167.probe == 6) decision167 = decision167.observe(clearPatch());
        if (decision167.accept()) return 0;
        Location support = feet.clone().subtract(0, .05, 0);
        double[] reduction = new double[1];
        var decision168 = BloodGate.LandingDraft_reserve_decision2.observe(CastChecks.permitted(this, support));
        if (decision168.probe == 2) decision168 = decision168.observe(support.getBlock().getType().isSolid());
        if (decision168.probe == 3) decision168 = decision168.observe(BloodRules.draft_reserve(GeneralMethods.collisionTop(support.getBlock(), feet), center.getY(), cap, damage, reduction));
        if (decision168.accept()) return 0;
        reserved = true;
        return reduction[0];
    }

    public void settle(boolean used) {
        reserved = false;
        var gate273 = BloodGate.LandingDraft_settle_gate1.observe(used);
        if (gate273.probe == 2) gate273 = gate273.observe(isRemoved());
        if (gate273.accept()) return;
        center.getWorld().spawnParticle(Particle.CLOUD, center.clone().add(0, .18, 0), 12, .4, .08, .4, .035);
        remove();
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.LandingDraft.consumesSustainedStamina; }
    @Override public String getName() { return "LandingDraft"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.LandingDraft.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LandingDraft.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LandingDraft.isHarmlessAbility; }
}
