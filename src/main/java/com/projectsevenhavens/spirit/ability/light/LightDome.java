package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import org.bukkit.Location;
import org.bukkit.Material;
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
    private final int castSlot;
    private Location center;
    private BlockDisplay display;
    private boolean closing;
    private double radius = BASE_RADIUS;
    private double releaseRadius;
    private double maximum;
    private int growth;
    private int released = -1;
    private long cooldown;

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public LightDome(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        if (bPlayer == null || getAbilities(LightDome.class).size() >= 256 || !bPlayer.canBend(this) || hasAbility(player, LightDome.class)) return;
        var cfg = SpiritModule.getConfig();
        maximum = Math.clamp(cfg.getDouble(PATH + "Radius", 9), BASE_RADIUS, 16);
        if (!Double.isFinite(maximum)) maximum = 9;
        growth = Math.clamp(cfg.getInt(PATH + "GrowthTicks", 60), 1, 2400);
        cooldown = Math.clamp(cfg.getLong(PATH + "Cooldown", 4000), 0L, 60000L);
        center = domeCenter();
        if (!allowed(center)) return;
        var id = player.getUniqueId();
        if (getAbilities(LightDome.class).size() + opening.size() >= 256 || !opening.add(id)) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        if (!isStarted() || isRemoved()) return;
        if (!ownsDome() || !allowed(center)) { remove(); return; }
        display = center.getWorld().spawn(center, BlockDisplay.class, entity -> {
            entity.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
            entity.setPersistent(false);
            entity.setBrightness(new Display.Brightness(15, 15));
        });
        if (isRemoved()) { display.remove(); display = null; return; }
        draw();
    }

    // Keep the visual axis-aligned with the cubic cleanse volume as the caster looks around.
    private Location domeCenter() {
        Location point = player.getLocation().add(0, .9, 0);
        point.setYaw(0);
        point.setPitch(0);
        return point;
    }

    private boolean ownsDome() {
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean allowed(Location at) {
        var world = at.getWorld();
        return world == player.getWorld() && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(at) && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        LightDome cast = getAbility(player, LightDome.class);
        if (cast != null && !cast.isRemoved() && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        LightDome dome = getAbility(player, LightDome.class);
        if (dome != null && !dome.isRemoved()) dome.beginFade();
    }

    private void beginFade() {
        if (closing || released >= 0) return;
        released = (int) getRunningTicks();
        releaseRadius = radius;
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        if (display == null || !display.isValid() || !player.isOnline() || player.isDead()
                || !ownsDome() || !allowed(center) || getRunningTicks() >= 2400
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        int age = (int) getRunningTicks();
        if (released < 0 && !player.isSneaking()) beginFade();
        if (closing) return;
        if (released >= 0) {
            int fade = age - released + 1;
            if (fade >= RELEASE_TICKS) {
                if (allowed(center)) LightMotes.glow(center, age, 12, .5);
                remove();
                return;
            }
            radius = releaseRadius * (1 - smooth(fade / (double) RELEASE_TICKS));
            int brightness = Math.max(0, 15 - fade * 15 / RELEASE_TICKS);
            display.setBrightness(new Display.Brightness(brightness, brightness));
        } else {
            center = domeCenter();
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
        if (isRemoved() || display == null) return;
        draw();
        if (!closing && radius >= .5 && (released < 0 ? age % 8 == 0 : (age - released + 1) % 4 == 0)) {
            double edge = Math.max(0, radius - .12);
            for (double y : new double[] { Math.min(.6, edge * .5), -edge * .65 }) {
                for (int i = -1; i <= 1; i++) {
                    double along = i * .7 * edge;
                    glow(center.clone().add(edge, y, along));
                    glow(center.clone().add(-edge, y, along));
                    glow(center.clone().add(along, y, edge));
                    glow(center.clone().add(along, y, -edge));
                }
            }
            glow(center.clone().add(0, edge, 0));
            glow(center.clone().add(0, -edge, 0));
        }
    }

    private void glow(Location at) {
        if (allowed(at)) LightMotes.glow(at, getRunningTicks(), 1, 0);
    }

    private boolean inside(LivingEntity target) {
        if (isRemoved() || released >= 0 || !LightRecipients.eligible(player, target) || !allowed(target.getLocation())) return false;
        var p = target.getBoundingBox().getCenter();
        return allowed(p.toLocation(target.getWorld())) && Math.max(Math.abs(p.getX() - center.getX()),
                Math.max(Math.abs(p.getY() - center.getY()), Math.abs(p.getZ() - center.getZ()))) <= radius;
    }

    private void cleanse(LivingEntity target) {
        for (var effect : java.util.List.copyOf(target.getActivePotionEffects())) {
            if (effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL) continue;
            if (!inside(target)) return;
            if (effect.equals(target.getPotionEffect(effect.getType()))) target.removePotionEffect(effect.getType());
        }
    }

    private void draw() {
        float r = (float) Math.max(.001, radius);
        if (!display.teleport(center) || isRemoved() || display == null) { remove(); return; }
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
        if (closing) return;
        closing = true;
        try {
            if (display != null) {
                display.remove();
                display = null;
            }
            if (isStarted() && released < 0 && bPlayer != null) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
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
