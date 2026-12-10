package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.joml.Vector3f;

public final class LightDome extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightDome.";
    private static final int RELEASE_TICKS = 12;
    private static final double BASE_RADIUS = .12;
    private Location center;
    private BlockDisplay display;
    private double radius = BASE_RADIUS;
    private double releaseRadius;
    private double maximum;
    private int growth;
    private int released = -1;
    private long cooldown;

    public LightDome(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, LightDome.class)) return;
        var cfg = SpiritModule.getConfig();
        maximum = Math.clamp(cfg.getDouble(PATH + "Radius", 9), BASE_RADIUS, 16);
        growth = Math.clamp(cfg.getInt(PATH + "GrowthTicks", 60), 1, 1200);
        cooldown = Math.clamp(cfg.getLong(PATH + "Cooldown", 4000), 0L, 60000L);
        center = player.getLocation().add(0, .9, 0);
        if (!allowed(center)) return;
        start();
        if (!isStarted() || isRemoved()) return;
        display = center.getWorld().spawn(center, BlockDisplay.class, entity -> {
            entity.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
            entity.setPersistent(false);
            entity.setBrightness(new Display.Brightness(15, 15));
        });
        draw();
    }

    private boolean allowed(Location at) {
        return !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    @Override public void progress() {
        if (display == null || !display.isValid() || !player.isOnline() || player.isDead()
                || player.getWorld() != center.getWorld() || getRunningTicks() >= 2400
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        int age = (int) getRunningTicks();
        if (released < 0 && !player.isSneaking()) {
            released = age;
            releaseRadius = radius;
            bPlayer.addCooldown(this);
        }
        if (released >= 0) {
            int fade = age - released + 1;
            if (fade >= RELEASE_TICKS) {
                if (allowed(center)) center.getWorld().spawnParticle(Particle.END_ROD, center, 12, .5, .5, .5, .01);
                remove();
                return;
            }
            radius = releaseRadius * (1 - smooth(fade / (double) RELEASE_TICKS));
            int brightness = Math.max(0, 15 - fade * 15 / RELEASE_TICKS);
            display.setBrightness(new Display.Brightness(brightness, brightness));
        } else {
            center = player.getLocation().add(0, .9, 0);
            radius = BASE_RADIUS + (maximum - BASE_RADIUS) * smooth(age / (double) growth);
            if (!allowed(center)) {
                remove();
                return;
            }
            if (age % 5 == 0) {
                cleanse(player);
                for (LivingEntity living : center.getWorld().getNearbyEntities(center, radius, radius, radius, e -> e instanceof LivingEntity)
                        .stream().map(LivingEntity.class::cast).toList()) {
                    if (living != player) cleanse(living);
                }
            }
        }
        draw();
        if (radius >= .5 && age % (released < 0 ? 8 : 4) == 0) {
            for (double y : new double[] { Math.min(.6, radius * .5), -radius * .65 }) {
                for (int i = -1; i <= 1; i++) {
                    double along = i * .7 * radius;
                    glow(center.clone().add(radius, y, along));
                    glow(center.clone().add(-radius, y, along));
                    glow(center.clone().add(along, y, radius));
                    glow(center.clone().add(along, y, -radius));
                }
            }
            glow(center.clone().add(0, radius, 0));
            glow(center.clone().add(0, -radius, 0));
        }
    }

    private void glow(Location at) {
        if (allowed(at)) at.getWorld().spawnParticle(Particle.END_ROD, at, 1, 0, 0, 0, 0);
    }

    private void cleanse(LivingEntity target) {
        if (!target.isValid() || target.isDead() || !allowed(target.getLocation())) return;
        var p = target.getBoundingBox().getCenter();
        if (Math.max(Math.abs(p.getX() - center.getX()),
                Math.max(Math.abs(p.getY() - center.getY()), Math.abs(p.getZ() - center.getZ()))) > radius) return;
        for (var effect : target.getActivePotionEffects()) {
            if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) target.removePotionEffect(effect.getType());
        }
    }

    private void draw() {
        float r = (float) Math.max(.001, radius);
        display.teleport(center);
        var transform = display.getTransformation();
        transform.getTranslation().set(-r, -r, -r);
        transform.getScale().set(new Vector3f(2 * r));
        display.setTransformation(transform);
    }

    private static double smooth(double value) {
        double p = Math.clamp(value, 0, 1);
        return p * p * (3 - 2 * p);
    }

    @Override public void remove() {
        if (display != null) {
            if (released < 0 && bPlayer != null) bPlayer.addCooldown(this);
            display.remove();
            display = null;
        }
        super.remove();
    }
    @Override public String getName() { return "LightDome"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null && player != null ? player.getLocation() : center; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return released < 0 && player.isSneaking(); }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public String getDescription() { return "Expand a dome of light that clears harmful effects from everyone inside. It shrinks after release."; }
    @Override public String getInstructions() { return "Hold sneak to expand and cleanse. Release sneak to dissolve."; }
}
