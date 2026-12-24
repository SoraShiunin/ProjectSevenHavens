package com.projectsevenhavens.spirit.ability.dark;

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

import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.spirit.utilities.SpiritShards;

/** Two staggered wavefronts share one release point and one hit per target. */
public final class Echoes extends DarkAbility {
    private static final String PATH = "Abilities.Spirits.DarkSpirit.Echoes.";
    private static final int PIECES = 30;
    private static final int TRAVEL = 24;
    private static final int DELAY = 3;
    private static final double HEIGHT = .42;
    private static final double EDGE = .14;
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
    private boolean closing;

    public Echoes(Player player) {
        super(player);
        world = player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        chargeTicks = CastTiming.ticksFromMillis(config.getLong(PATH + "ChargeTime", 3000));
        darknessTicks = Math.clamp(config.getInt(PATH + "DarknessTicks", 200), 1, 1200);
        double radius = config.getDouble(PATH + "Range", 10);
        range = Double.isFinite(radius) ? Math.clamp(radius, 1, 24) : 10;
        if (player != null && canCharge()) beginSelection();
    }

    int castSlot() { return inputSlot(); }
    boolean holding() { return isStarted() && !closing && !isRemoved() && center == null; }

    private boolean canCharge() {
        return selectedAtOrigin(world) && bPlayer.canBend(this)
                && SpiritRelocation.allowed(this, player.getLocation()) && !isRemoved();
    }

    void release() {
        if (!holding()) return;
        if (getRunningTicks() < chargeTicks || !canCharge()) { remove(); return; }
        center = player.getLocation().add(0, .8, 0);
        if (!SpiritRelocation.allowed(this, center) || !CastChecks.pay(this)) { remove(); return; }
        bPlayer.addCooldown(this);
        charge.close();
        if (closing) return;
        world.playSound(center, Sound.BLOCK_BEACON_DEACTIVATE, .7f, .65f);
        draw(lower, 0, -HEIGHT, 1);
    }

    @Override public void progress() {
        if (holding()) {
            if (!player.isSneaking()) { release(); return; }
            if (!canCharge()) { remove(); return; }
            charge.beamCharge(this, chargeTicks);
            if (!closing && getRunningTicks() == chargeTicks)
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, .7f);
            return;
        }
        if (closing || player.getWorld() != world || !CastChecks.maintain(this, false)
                || !SpiritRelocation.allowed(this, center)) { remove(); return; }

        age++;
        draw(lower, age, -HEIGHT, 1);
        draw(upper, age - DELAY, HEIGHT, -1);
        // The client takes one interpolation interval to reach each displayed radius.
        int tick = age - DisplayMotion.TICKS;
        if (tick > TRAVEL + DELAY) { remove(); return; }
        if (!closing && tick >= 0) sweep(tick);
    }

    private double radius(int tick) {
        return .34 + (range - .34) * Math.clamp(tick, 0, TRAVEL) / TRAVEL;
    }

    private void draw(SpiritShards ring, int tick, double height, int direction) {
        if (tick == TRAVEL + DisplayMotion.TICKS + 1) ring.close();
        if (tick < 0 || tick > TRAVEL || tick % DisplayMotion.TICKS != 0) return;
        double radius = radius(tick);
        // Narrow the shards at the center so the two circles never become solid hoops.
        float width = (float) Math.min(.18, radius * .10);
        for (int i = 0; i < PIECES && !closing; i++) {
            double angle = (i + (direction < 0 ? .5 : 0)) * Math.TAU / PIECES + direction * tick * .012;
            Location at = center.clone().add(radius * Math.cos(angle), height, radius * Math.sin(angle));
            if (!SpiritRelocation.allowed(this, at)) { ring.hide(i); continue; }
            ring.place(i, at, DARK.segment(i), width, i % 3 == 0 ? .28f : .20f, width,
                    -angle, direction * (.35 + tick * .09));
        }
    }

    private void sweep(int tick) {
        double extent = radius(tick) + EDGE;
        var area = BoundingBox.of(center, extent, HEIGHT + EDGE, extent);
        for (var entity : world.getNearbyEntities(area, e -> e instanceof LivingEntity && e != player)) {
            if (closing) return;
            var target = (LivingEntity) entity;
            if (hit.contains(target.getUniqueId())) continue;
            var box = target.getBoundingBox();
            if (!touches(box, tick, -HEIGHT) && !touches(box, tick - DELAY, HEIGHT)) continue;
            if (DarkInputs.visibleOpponent(this, target, center) && hit.add(target.getUniqueId()))
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, darknessTicks, 0, false, false, true));
        }
    }

    // The nearest corner/edge must be inside the leading edge, and some part of
    // the body must still be outside the trailing edge. The space behind is safe.
    private boolean touches(BoundingBox box, int tick, double height) {
        if (tick < 0 || tick > TRAVEL) return false;
        double y = center.getY() + height;
        if (box.getMinY() > y + EDGE || box.getMaxY() < y - EDGE
                || !SpiritFieldTargets.overlapsCircle(center, radius(tick) + EDGE, box)) return false;
        if (tick == 0) return true;
        double x = Math.max(center.getX() - box.getMinX(), box.getMaxX() - center.getX());
        double z = Math.max(center.getZ() - box.getMinZ(), box.getMaxZ() - center.getZ());
        double inner = radius(tick - 1) - EDGE;
        return x * x + z * z >= inner * inner;
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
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
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", 8000)); }
    @Override public Location getLocation() { return center != null ? center.clone() : player == null ? null : player.getLocation(); }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
