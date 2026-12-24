package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.UUID;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.World;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public final class Alleviate extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.Alleviate.";
    private static final double RESERVED_HEALTH = 2;
    private static final int PETALS = 6;
    private final SpiritShards petals = new SpiritShards(PETALS);
    private static final PotionEffectType[] OTHER_BLESSING = {PotionEffectType.REGENERATION,
        PotionEffectType.NIGHT_VISION, PotionEffectType.ABSORPTION, PotionEffectType.FIRE_RESISTANCE,
        PotionEffectType.GLOWING, PotionEffectType.HEALTH_BOOST};

    private final int castSlot;
    private final World castWorld;
    private UUID selected;
    private double range;
    private double healthCost;
    private double healing;
    private long cooldown;
    private int charge;
    private int duration;
    private int interval;
    private int blessingDuration;
    private int blessingAmplifier;
    private int nightVision;
    private boolean cleanseSelf;
    private boolean strength;
    private long begun = -1;
    private long nextHeal;
    private EffectTravel.Flight light;
    private Particle.Spell healingSpell;

    private boolean closing;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Alleviate cast = getAbility(player, Alleviate.class);
        if (cast != null && !cast.isRemoved() && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        Alleviate cast = getAbility(player, Alleviate.class);
        if (cast != null && !cast.isRemoved()) cast.remove();
    }

    public Alleviate(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        if (bPlayer == null || getAbilities(Alleviate.class).size() >= 256 || hasAbility(player, Alleviate.class) || !bPlayer.canBend(this)) return;
        var cfg = SpiritModule.getConfig();
        range = finite(cfg.getDouble(PATH + "Others.Range", 5), .1, 16, 5);
        var target = findRecipient();
        if (target != null) {
            selected = target.getUniqueId();
            light = new EffectTravel.Flight(player.getEyeLocation(), .85);
        }
        String mode = selected == null ? "Self." : "Others.";
        cooldown = Math.clamp(cfg.getLong(PATH + mode + "Cooldown", 3000), 0, 120000);
        charge = toTicks(cfg.getLong(PATH + "Self.ChargeTime", 500), 0, 1200);
        int legacySelfDuration = Math.clamp(cfg.getInt(PATH + "Self.HealDuration", 6), 1, 60) * 20;
        duration = Math.clamp(cfg.getInt(PATH + mode + "ChannelTicks", selected == null ? legacySelfDuration : 120), 1, 1200);
        interval = toTicks(cfg.getLong(PATH + "Others.HealInterval", 5000), 1, 1200);
        healthCost = finite(cfg.getDouble(PATH + "Others.SelfDamage", 1), 0, 40, 1);
        healing = finite(cfg.getDouble(PATH + "Others.Healing", 1), 0, 40, 1);
        blessingDuration = Math.clamp(cfg.getInt(PATH + mode + "PotionDuration", duration), 1, 1200);
        blessingAmplifier = Math.clamp(cfg.getInt(PATH + mode + "PotionLevel", 0), 0, 10);
        nightVision = Math.clamp(cfg.getInt(PATH + "Self.NightVisionDuration", 12), 0, 60) * 20;
        cleanseSelf = cfg.getBoolean(PATH + "Self.RemoveNegativePotionEffects", true);
        strength = cfg.getBoolean(PATH + "StrengthEnabled", true);
        healingSpell = new Particle.Spell(Color.fromRGB(color("Red"), color("Green"), color("Blue")), 1f);
        beginSelection();
    }

    private static int toTicks(long value, int lower, int upper) {
        return (int) Math.clamp((Math.clamp(value, 0, 60000) + 49) / 50, lower, upper);
    }

    private static int color(String component) {
        return Math.clamp(SpiritModule.getConfig().getInt(PATH + "ParticleColor." + component, 255), 0, 255);
    }

    private static double finite(double value, double lower, double upper, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, lower, upper) : fallback;
    }

    private LivingEntity findRecipient() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), direction = eye.getDirection().normalize();
        LivingEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (!(entity instanceof LivingEntity target) || target == player || !canReach(target)) continue;
            Vector center = target.getBoundingBox().getCenter(), delta = center.clone().subtract(start);
            double distance = delta.length();
            if (distance > range || distance >= nearestDistance) continue;
            Vector aim = start.clone().add(direction.clone().multiply(Math.clamp(delta.dot(direction), 0, range)));
            if (aim.distance(center) >= .8) continue;
            nearest = target;
            nearestDistance = distance;
        }
        return nearest;
    }

    private static boolean loaded(Location point) {
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean canReach(LivingEntity target) {
        if (!LightRecipients.eligible(player, target) || !loaded(target.getLocation())
                || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        if (!loaded(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
        if (target == player) return true;
        Location eye = player.getEyeLocation();
        if (!loaded(eye)) return false;
        var offset = point.toVector().subtract(eye.toVector());
        double distance = offset.length();
        return distance <= range && com.projectsevenhavens.airbending.AirMovementRoute.clear(this, eye, offset, .05);
    }

    private boolean needsHelp(LivingEntity target, boolean self) {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return false;
        return target.getHealth() < max.getValue() || (!self || cleanseSelf) && target.getActivePotionEffects().stream()
                .anyMatch(effect -> effect.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.HARMFUL);
    }

    private boolean debitHealth() {
        if (!canReach(player) || player.getHealth() < RESERVED_HEALTH + healthCost) return false;
        if (healthCost > 0) player.setHealth(player.getHealth() - healthCost);
        return true;
    }

    private void heal(LivingEntity recipient) {
        if (healing <= 0 || !ownsChannel() || !canReach(recipient)) return;
        var event = new EntityRegainHealthEvent(recipient, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(event);
        var max = recipient.getAttribute(Attribute.MAX_HEALTH);
        if (!event.isCancelled() && Double.isFinite(event.getAmount()) && event.getAmount() > 0
                && max != null && ownsChannel() && canReach(recipient)) recipient.setHealth(Math.min(max.getValue(), recipient.getHealth() + event.getAmount()));
    }

    private boolean ownsChannel() {
        if (closing || isRemoved() || !player.isOnline() || player.isDead() || bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    // Close around the recipient during selection, then bloom in slow waves while healing.
    private void drawHealing(LivingEntity recipient, long tick) {
        var body = recipient.getBoundingBox();
        Location center = body.getCenter().toLocation(recipient.getWorld());
        double halfHeight = Math.min(.95, body.getHeight() * .5);
        double halfWidth = Math.max(body.getWidthX(), body.getWidthZ()) * .5;
        double progress = ChargeParticles.progress(tick, charge);
        double turn = .13 * Math.min(tick, charge) + .05 * tick;
        for (int i = 0; i < PETALS && !closing; i++) {
            double angle = turn + i * Math.TAU / PETALS;
            double bloom = begun < 0 ? 0 : .5 - .5 * Math.cos((tick - begun) * .19 + i * Math.PI);
            double radius = halfWidth + .21 + .33 * (1 - progress) + .11 * bloom;
            double lift = halfHeight * (-.68 + .35 * progress + .78 * bloom);
            Location at = center.clone().add(radius * Math.cos(angle), lift, radius * Math.sin(angle));
            if (!LightBarrier.allowed(this, at)) {
                petals.hide(i);
                continue;
            }
            petals.place(i, at, i % 2 == 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent,
                    .075F, (float) (.14 + .12 * bloom), .11F, -angle, -.72 + .52 * bloom);
        }
    }

    @Override public void progress() {
        boolean self = selected == null;
        LivingEntity recipient = self ? player : Bukkit.getEntity(selected) instanceof LivingEntity living ? living : null;
        if (!player.isOnline() || player.isDead() || !player.isSneaking() || !canReach(player) || !canReach(recipient)
                || !ownsChannel() || !bPlayer.canBendIgnoreBindsCooldowns(this) || !needsHelp(recipient, self)) { remove(); return; }
        long tick = getRunningTicks();
        Location point = self ? player.getLocation() : recipient.getBoundingBox().getCenter().toLocation(recipient.getWorld());
        if (begun < 0) {
            if (tick > Math.max(200, charge)) { remove(); return; }
            if (!self && !light.deliver(this, point, Particle.END_ROD)) return;
            if (tick < charge) {
                double progress = ChargeParticles.progress(tick, charge);
                double spread = .35 - .28 * progress;
                point.getWorld().spawnParticle(Particle.END_ROD, point, 1 + (int) (progress * 3), spread, .2, spread, 0);
                drawHealing(recipient, tick);
                return;
            }
            if (!self && player.getHealth() < RESERVED_HEALTH + healthCost || !Stamina.spend(this, false)
                    || !self && !debitHealth()) { remove(); return; }
            begun = tick;
            nextHeal = begun + interval;
            point.getWorld().playSound(point, Sound.ENTITY_ENDER_EYE_DEATH, .5F, 1F);
            if (!self) heal(recipient);
            else if (nightVision > 0) effect(recipient, PotionEffectType.NIGHT_VISION, nightVision, 0);
            cleanse(recipient, self);
            bless(recipient, self);
        }
        if (tick - begun >= duration || !ownsChannel() || !canReach(recipient)) { remove(); return; }
        if (!self && tick >= nextHeal) {
            if (!debitHealth()) { remove(); return; }
            heal(recipient);
            bless(recipient, false);
            nextHeal = tick + interval;
        }
        if (closing) return;
        if (tick % 10 == 0) {
            cleanse(recipient, self);
            effect(recipient, PotionEffectType.REGENERATION, 15, 0);
        }
        if (!closing && tick % 3 == 0) {
            point.getWorld().spawnParticle(Particle.END_ROD, point, 3, .3, .3, .3, 0);
            if (!self) {
                Location eye = player.getEyeLocation();
                var step = point.toVector().subtract(eye.toVector());
                int steps = Math.clamp((int) Math.ceil(step.length() / .25), 1, 64);
                step.multiply(1.0 / steps);
                for (int i = 0; i < steps; i++) {
                    eye.add(step);
                    if (!loaded(eye) || GeneralMethods.isRegionProtectedFromBuild(this, eye)) break;
                    eye.getWorld().spawnParticle(Particle.INSTANT_EFFECT, eye, 1, 0, 0, 0, 0, healingSpell);
                }
            }
        }
        if (!closing) drawHealing(recipient, tick);
    }

    @Override public boolean consumesSustainedStamina() { return begun >= 0; }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        try {
            petals.close();
            if (begun >= 0) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    private void effect(LivingEntity entity, PotionEffectType type, int ticks, int level) {
        if (ownsChannel() && canReach(entity)) entity.addPotionEffect(new PotionEffect(type, ticks, level));
    }

    private void cleanse(LivingEntity recipient, boolean self) {
        if (self && !cleanseSelf || !canReach(recipient)) return;
        for (PotionEffect active : new ArrayList<>(recipient.getActivePotionEffects()))
            if (ownsChannel() && canReach(recipient) && active.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.HARMFUL)
                recipient.removePotionEffect(active.getType());
    }

    private void bless(LivingEntity recipient, boolean self) {
        if (!canReach(recipient)) return;
        if (!self) {
            for (var type : OTHER_BLESSING) effect(recipient, type, blessingDuration, blessingAmplifier);
            effect(player, PotionEffectType.RESISTANCE, blessingDuration, blessingAmplifier);
            effect(player, PotionEffectType.GLOWING, blessingDuration, blessingAmplifier);
            if (strength) effect(player, PotionEffectType.STRENGTH, blessingDuration, blessingAmplifier);
        } else if (recipient.getHealth() <= 30) {
            boolean critical = recipient.getHealth() <= 10;
            int amplifier = Math.min(10, blessingAmplifier + (critical ? 1 : 0));
            effect(recipient, PotionEffectType.REGENERATION, blessingDuration, amplifier);
            effect(recipient, PotionEffectType.RESISTANCE, blessingDuration, amplifier);
            if (strength) effect(recipient, PotionEffectType.STRENGTH, blessingDuration, amplifier);
            if (critical) {
                effect(recipient, PotionEffectType.HEALTH_BOOST, Math.max(1, blessingDuration / 2), amplifier);
                effect(recipient, PotionEffectType.GLOWING, Math.max(1, blessingDuration / 2), amplifier);
            }
        }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Alleviate"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
