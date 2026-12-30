package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.spirit.utilities.SpiritShards;

/** Two staggered wavefronts share one release point and one hit per target. */
public final class Echoes extends DarkAbility {
    private static final String PATH = "Abilities.Spirits.DarkSpirit.Echoes.";
    private static final int PIECES = BloodTuning.Constant_Echoes_PIECES;
    private static final int TRAVEL = BloodTuning.Constant_Echoes_TRAVEL;
    private static final int DELAY = BloodTuning.Constant_Echoes_DELAY;
    private static final double HEIGHT = BloodTuning.Constant_Echoes_HEIGHT;
    private static final double EDGE = BloodTuning.Constant_Echoes_EDGE;
    private static final SpiritPalette DARK = SpiritPalette.DARK;

    private final SpiritShards charge = new SpiritShards(8, DARK);
    private final SpiritShards lower = new SpiritShards(PIECES, DARK);
    private final SpiritShards upper = new SpiritShards(PIECES, DARK);
    private final Set<UUID> hit = new HashSet<>();
    private final World world;
    private final long chargeTicks;
    private final int darknessTicks;
    private final double range;
    private Location center;
    private int age;
    private final double[] wave = new double[4];
    private final double[] ringPose = new double[3 + PIECES * 2];
    private boolean closing;

    public Echoes(Player player) {
        super(player);
        world = player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        chargeTicks = BloodRules.demon_echo_setup(config.getLong(PATH + "ChargeTime", BloodTuning.Read_Echoes_ChargeTime),
                config.getInt(PATH + "DarknessTicks", BloodTuning.Read_Echoes_DarknessTicks),
                config.getDouble(PATH + "Range", BloodTuning.Read_Echoes_Range), wave);
        darknessTicks = (int) wave[0];
        range = wave[1];
        var effectGate294 = BloodGate.Echoes_Echoes_effect1.observe(player != null);
        if (effectGate294.probe == 2) effectGate294 = effectGate294.observe(canCharge());
        if (effectGate294.accept()) beginSelection();
    }

    int castSlot() { return inputSlot(); }
    boolean holding() {
        var policy = BloodGate.Echoes_holding;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> closing;
                case 3 -> isRemoved();
                case 4 -> center == null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean canCharge() {
        var policy = BloodGate.Echoes_canCharge;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> selectedAtOrigin(world);
                case 2 -> bPlayer.canBend(this);
                case 3 -> SpiritRelocation.allowed(this, player.getLocation());
                case 4 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void release() {
        if (!holding()) return;
        double[] launch = new double[4];
        var decision851 = BloodGate.Echoes_release_decision1.observe(BloodRules.finalmalady_echo(getRunningTicks(), chargeTicks, true, launch) < 0);
        if (decision851.probe == 2) decision851 = decision851.observe(canCharge());
        if (decision851.accept()) { remove(); return; }
        center = player.getLocation().add(0, launch[0], 0);
        var gate1688 = BloodGate.Echoes_release_gate1.observe(SpiritRelocation.allowed(this, center));
        if (gate1688.probe == 2) gate1688 = gate1688.observe(CastChecks.pay(this));
        if (gate1688.accept()) { remove(); return; }
        bPlayer.addCooldown(this);
        charge.close();
        if (closing) return;
        world.playSound(center, Sound.BLOCK_BEACON_DEACTIVATE, (float) launch[1], (float) launch[2]);
        draw(lower, 0, -HEIGHT, 1);
    }

    @Override public void progress() {
        if (holding()) {
            if (BloodGate.Echoes_sneakEdge.observe(player.isSneaking()).accept()) { release(); return; }
            if (!canCharge()) { remove(); return; }
            charge.beamCharge(this, chargeTicks);
            var effectGate295 = BloodGate.Echoes_progress_effect1.observe(closing);
            if (effectGate295.probe == 2) effectGate295 = effectGate295.observe(BloodRules.finalmalady_echo(getRunningTicks(), chargeTicks, false, wave) == 1);
            if (effectGate295.accept())
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, (float) wave[1], (float) wave[2]);
            return;
        }
        var gate1689 = BloodGate.Echoes_progress_gate1.observe(closing);
        if (gate1689.probe == 2) gate1689 = gate1689.observe(player.getWorld() != world);
        if (gate1689.probe == 3) gate1689 = gate1689.observe(CastChecks.maintain(this, false));
        if (gate1689.probe == 4) gate1689 = gate1689.observe(SpiritRelocation.allowed(this, center));
        if (gate1689.accept()) { remove(); return; }

        // Contact trails the displayed radii by one interpolation interval.
        int tick = BloodRules.demon_echo(age, TRAVEL, DELAY, DisplayMotion.TICKS, range, HEIGHT, EDGE, wave);
        age = (int) wave[0];
        draw(lower, age, -HEIGHT, 1);
        draw(upper, (int) wave[1], HEIGHT, -1);
        if (tick == -2) { remove(); return; }
        var effectGate296 = BloodGate.Echoes_progress_effect2.observe(closing);
        if (effectGate296.probe == 2) effectGate296 = effectGate296.observe(tick >= 0);
        if (effectGate296.accept()) sweep(tick);
    }

    private double radius(int tick) {
        return BloodRules.malice_radius(range, tick, TRAVEL);
    }

    private void draw(SpiritShards ring, int tick, double height, int direction) {
        int phase = BloodRules.malice_echo_ring(tick, TRAVEL, DisplayMotion.TICKS, range, direction,
                PIECES, Math.TAU, ringPose);
        if (phase < 0) ring.close();
        if (phase <= 0) return;
        double radius = ringPose[0];
        float width = (float) ringPose[1];
        for (int i = 0; i < PIECES && !closing; i++) {
            double angle = ringPose[3 + i * 2];
            Location at = center.clone().add(radius * Math.cos(angle), height, radius * Math.sin(angle));
            if (!SpiritRelocation.allowed(this, at)) { ring.hide(i); continue; }
            ring.place(i, at, DARK.segment(i), width, (float) ringPose[4 + i * 2], width,
                    -angle, ringPose[2]);
        }
    }

    private void sweep(int tick) {
        var area = BoundingBox.of(center, wave[2], wave[3], wave[2]);
        for (var entity : world.getNearbyEntities(area, e -> e instanceof LivingEntity && e != player)) {
            if (closing) return;
            var target = (LivingEntity) entity;
            if (hit.contains(target.getUniqueId())) continue;
            var box = target.getBoundingBox();
            if (!BloodRules.dark_echo(tick, TRAVEL, DELAY, range, HEIGHT, EDGE,
                    center.getX(), center.getY(), center.getZ(), box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ())) continue;
            var effectGate297 = BloodGate.Echoes_sweep_effect1.observe(DarkInputs.visibleOpponent(this, target, center));
            if (effectGate297.probe == 2) effectGate297 = effectGate297.observe(hit.add(target.getUniqueId()));
            if (effectGate297.accept())
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, darknessTicks, 0, false, false, true));
        }
    }

    @Override public void remove() {
        var gate1690 = BloodGate.Echoes_remove_gate1.observe(closing);
        if (gate1690.probe == 2) gate1690 = gate1690.observe(isRemoved());
        if (gate1690.accept()) return;
        closing = true;
        try {
            charge.close();
            lower.close();
            upper.close();
            hit.clear();
        } finally {
            super.remove();
        }
    }

    @Override public String getName() { return "Echoes"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_Echoes_Cooldown)); }
    @Override public Location getLocation() { return center != null ? center.clone() : player == null ? null : player.getLocation(); }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Echoes.consumesSustainedStamina; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Echoes.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Echoes.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Echoes.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Echoes.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Echoes.isExplosiveAbility; }
}
