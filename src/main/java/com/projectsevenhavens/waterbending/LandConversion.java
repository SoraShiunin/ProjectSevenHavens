package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.ability.water.SpiritConversion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** Hold an operator-only conversion around the caster. Recipients can enter or leave until release. */
abstract class LandConversion extends WaterAbility {
    private static final int SHARDS = 8;
    private static final int MAX_TARGETS = 64;

    private final boolean light;
    private final WaterPace pace;
    private final SpiritPalette palette;
    private final SpiritShards shards;
    private final World world;
    private final int slot;
    private final double radius, maximumHealthRatio;
    private final long charge, duration, cooldown;
    private final boolean setElement;
    private final Effect ordinary, playerEffect;
    private boolean releasing;

    private record Effect(int duration, int level, double damage) {}

    LandConversion(Player caster, boolean light) {
        // A denied constructor must not leave a startable CoreAbility, even for wildcard holders.
        super(caster != null && caster.isOp() ? caster : null);
        this.light = light;
        pace = light ? WaterPace.UTILITY : WaterPace.ATTACK;
        palette = light ? SpiritPalette.LIGHT : SpiritPalette.DARK;
        shards = new SpiritShards(SHARDS, palette);
        world = caster == null ? null : caster.getWorld();
        slot = caster == null ? 0 : caster.getInventory().getHeldItemSlot() + 1;
        radius = Math.clamp(Wilds.number(this, "radius", 5), 1, 10);
        duration = Math.clamp(Wilds.ticks(this, "duration", 240), 1, 2400);
        charge = Math.min(duration, pace.ticks(Math.max(1, Wilds.ticks(this, "charge", 120))));
        cooldown = Wilds.cooldown(this, 2000);
        maximumHealthRatio = Math.clamp(Wilds.number(this, "maximum-health-ratio", 1), 0, 1);
        setElement = Wilds.flag(this, "set-element", true);
        ordinary = new Effect(Math.clamp(Wilds.ticks(this, "effect-duration", 200), 1, 12000),
                (int) Math.clamp(Wilds.number(this, "effect-level", 1), 0, 10), Wilds.number(this, "damage", 4));
        playerEffect = new Effect(Math.clamp(Wilds.ticks(this, "player-effect-duration", 300), 1, 12000),
                (int) Math.clamp(Wilds.number(this, "player-effect-level", 2), 0, 10), Wilds.number(this, "player-damage", 7));
        if (bPlayer == null || current(caster) != null) return;
        CastChecks.open(this, () -> {
            if (!ownsGesture() || current(caster) != null) return;
            start(false);
            if (isStarted() && !isRemoved()) {
                if (!valid()) remove();
                else ChatUtil.castStarted(this);
            }
        });
    }

    static LandConversion current(Player player) {
        LandPurity purity = getAbility(player, LandPurity.class);
        return purity != null ? purity : getAbility(player, LandCorruption.class);
    }

    int slot() { return slot; }

    private boolean ownsGesture() {
        return !isRemoved() && player != null && player.isOp() && isEnabled() && player.isOnline() && player.isValid()
                && !player.isDead() && !player.hasMetadata("NPC") && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld() == world && player.getInventory().getHeldItemSlot() + 1 == slot
                && !MultiAbilityManager.hasMultiAbilityBound(player)
                && getName().equalsIgnoreCase(bPlayer.getAbilities().get(slot));
    }

    private boolean valid() {
        return isStarted() && getRunningTicks() <= duration && ownsGesture() && CastChecks.maintain(this, true)
                && CastChecks.permitted(this, player.getLocation()) && ownsGesture();
    }

    private BoundingBox area() {
        // The original area is a cube centered on the feet, including bodies touching its faces.
        return BoundingBox.of(player.getLocation(), radius, radius, radius).expand(1e-7);
    }

    private List<LivingEntity> recipients() {
        Location eye = player.getEyeLocation();
        return world.getNearbyEntities(area(), e -> e != player && e instanceof LivingEntity).stream()
                .map(LivingEntity.class::cast)
                .sorted(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(eye)))
                .filter(e -> SpiritConversion.reachable(this, e, light))
                .limit(MAX_TARGETS).toList();
    }

    private boolean canAffect(LivingEntity target) {
        return valid() && target.getWorld() == world && area().overlaps(target.getBoundingBox())
                && SpiritConversion.reachable(this, target, light) && ownsGesture();
    }

    @Override public void progress() {
        if (releasing) return;
        if (!valid() || !player.isSneaking()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        boolean ready = age >= charge;
        if (age == charge || age % 5 == 0) {
            ChatUtil.sendActionBar(getElement().getColor() + getName() + " " + UiColors.TITLE
                    + Math.min(100, age * 100 / charge) + "%"
                    + (ready ? UiColors.DIVIDER + " | " + UiColors.POSITIVE + "Ready" : ""), player);
        }
        double angle = pace.scale(age * 50d / 180d);
        var dust = new Particle.DustOptions(Color.fromRGB(light ? 0x9bfffa : 0xc12cb0), ready ? 1.3f : .8f);
        List<LivingEntity> targets = recipients();
        // Stagger dust only in crowds, retaining all recipients for release.
        int stride = Math.max(1, Math.ceilDiv(targets.size(), 16));
        int index = 0;
        for (int i = 0; i < targets.size(); i++) {
            if (!ownsGesture()) { remove(); return; }
            boolean dustTick = (i + age) % stride == 0;
            if (!dustTick && index >= SHARDS) continue;
            Location point = targets.get(i).getLocation().add(Math.cos(angle) * .8, .4 + age % 32 / 20d, Math.sin(angle) * .8);
            if (!CastChecks.permitted(this, point)) continue;
            if (dustTick) world.spawnParticle(Particle.DUST, point, 2, 0, 0, 0, 0, dust);
            if (index < SHARDS) {
                shards.place(index++, point, ready ? palette.accent : palette.core,
                        .085f, ready ? .19f : .12f, .085f, -angle, .55);
            }
        }
        while (index < SHARDS) shards.hide(index++);
    }

    /** A lost sneak or expired hold is free. Only an accepted release with recipients settles once. */
    void release() {
        if (releasing || isRemoved()) return;
        releasing = true;
        boolean paid = false;
        try {
            if (getRunningTicks() < charge || !valid()) return;
            for (LivingEntity target : recipients()) {
                if (!ownsGesture()) break;
                if (!canAffect(target)) continue;
                if (!paid) {
                    if (!Stamina.spend(this, false)) return;
                    paid = true;
                }
                apply(target);
            }
        } finally {
            try { if (paid) bPlayer.addCooldown(this); }
            finally { remove(); }
        }
    }

    private void apply(LivingEntity target) {
        Location at = target.getLocation();
        var recipient = new SpiritConversion.Recipient(this, target, light, () -> canAffect(target));
        boolean isPlayer = target instanceof Player;
        boolean converted = (!isPlayer || setElement) && recipient.convert(maximumHealthRatio);
        if (!converted) {
            Effect effect = isPlayer && setElement ? playerEffect : ordinary;
            if (!recipient.fallback(effect.duration, effect.level, effect.damage)) return;
        }
        if (!ownsGesture() || !CastChecks.permitted(this, at)) return;
        boolean portal = converted && !isPlayer;
        world.spawnParticle(portal ? Particle.PORTAL : light ? Particle.FIREWORK : Particle.WITCH,
                at, portal ? 8 : 3, .35, .45, .35, .025);
    }

    @Override public void remove() {
        if (player == null || isRemoved()) return;
        try { shards.close(); }
        finally { super.remove(); }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
