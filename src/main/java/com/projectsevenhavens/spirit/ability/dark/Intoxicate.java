package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;

/** Wilds' selected Intoxicate handler (Intoxicate2Session): repeated free-aim pulses. */
public class Intoxicate extends DarkAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private static final String CONFIG = "Abilities.Spirits.DarkSpirit.Intoxicate.";
    private static final Particle.DustOptions DUST = new Particle.DustOptions(Color.fromRGB(0x4f00cf), 1.5f);
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute("SelfDamage") private double selfDamage;
    private double traveled;
    private Location location;
    private Vector vector;
    private long nextPulse;
    private boolean committed, closing;
    private int interval, wither, hunger, nausea;
    private final List<BlockDisplay> shards = new ArrayList<>(3);

    public Intoxicate(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this)) return;
        var config = SpiritModule.getConfig();
        cooldown = Math.max(0, config.getLong(CONFIG + "Cooldown", 2000));
        range = config.getDouble(CONFIG + "Range", 9);
        speed = config.getDouble(CONFIG + "BlastSpeed", .5);
        selfDamage = config.getDouble(CONFIG + "SelfDamage", 6);
        interval = Math.clamp(config.getInt(CONFIG + "PulseIntervalTicks", 24), 1, 1200);
        wither = Math.clamp(config.getInt(CONFIG + "Potions.WitherTicks", 100), 0, 12000);
        hunger = Math.clamp(config.getInt(CONFIG + "Potions.HungerTicks", 1000), 0, 12000);
        nausea = Math.clamp(config.getInt(CONFIG + "Potions.NauseaTicks", 300), 0, 12000);
        if (!canPay() || !Double.isFinite(speed) || !Double.isFinite(range) || speed <= 0 || range <= 0) return;
        beginSelection();
    }

    private boolean canPay() {
        return Double.isFinite(selfDamage) && selfDamage > 0 && player.getHealth() >= selfDamage + 2;
    }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || !binding.valid(this) || !bPlayer.canBendIgnoreBinds(this)
                || !player.isSneaking() || getRunningTicks() > (committed ? 600 : 200) || !canPay()) {
            remove();
            return;
        }
        if (location == null) {
            if (getRunningTicks() < nextPulse) return;
            location = GeneralMethods.getBendingEye(player);
            vector = location.getDirection().normalize();
            traveled = 0;
        }
        if (!location.getWorld().equals(player.getWorld())) {
            remove();
            return;
        }
        double step = Math.min(Math.clamp(range, 0, 32) - traveled, Math.clamp(speed, .1, 3));
        if (!(step > 0) || !Double.isFinite(step)) { finishPulse(); return; }
        var world = location.getWorld();
        for (double d = 0; d < step;) {
            double length = Math.min(.1, step - d);
            Location sample = location.clone().add(vector.clone().multiply(length));
            if (!world.isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4)
                    || GeneralMethods.isRegionProtectedFromBuild(this, sample)
                    || AirShield.blocksAttack(this, location, sample) || Shelter.blocksAttack(this, sample)
                    || world.rayTraceBlocks(location, vector, length, FluidCollisionMode.NEVER, true) != null) {
                finishPulse();
                return;
            }
            location = sample;
            d += length;
            var at = sample.toVector();
            LivingEntity target = world.getNearbyEntities(sample, 1, 1, 1,
                    entity -> entity instanceof LivingEntity living && living != player && !living.isDead()
                            && !(living instanceof Player p && (!p.isOnline() || !player.canSee(p)
                                || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getGameMode() == org.bukkit.GameMode.CREATIVE))
                            && touches(living, at))
                    .stream().map(LivingEntity.class::cast)
                    .min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(at)))
                    .orElse(null);
            if (target != null) {
                if (DarkInputs.opponent(this, target) && canPay()) impact(target);
                finishPulse();
                return;
            }
        }
        boolean launching = traveled == 0;
        traveled += step;
        world.spawnParticle(Particle.DUST, location, 2, .03, .03, .03, 0, DUST);
        drawShards(launching);
        if (traveled >= Math.min(32, range)) finishPulse();
    }

    // Measure against the vertical body segment, including the rounded end caps.
    private static boolean touches(LivingEntity living, Vector at) {
        var feet = living.getLocation();
        double dy = Math.clamp(at.getY() - feet.getY(), 0, living.getHeight());
        double radius = living.getWidth() * .5 + .25;
        return feet.add(0, dy, 0).toVector().distanceSquared(at) < radius * radius;
    }

    private void impact(LivingEntity target) {
        if (!committed) {
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            committed = true;
        }
        if (isRemoved() || !canPay() || !binding.valid(this) || !DarkInputs.opponent(this, target)) return;
        player.setHealth(player.getHealth() - selfDamage);
        for (PotionEffect effect : target.getActivePotionEffects()) {
            if (closing || !DarkInputs.opponent(this, target)) return;
            if (effect.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.BENEFICIAL) target.removePotionEffect(effect.getType());
        }
        effect(target, PotionEffectType.WITHER, wither);
        effect(target, PotionEffectType.HUNGER, hunger);
        effect(target, PotionEffectType.NAUSEA, nausea);
        effect(target, PotionEffectType.DARKNESS, nausea);
        Location at = target.getLocation().add(0, target.getHeight() * .5, 0);
        at.getWorld().playSound(at, Sound.ENTITY_ENDER_EYE_DEATH, .5f, .5f);
        at.getWorld().spawnParticle(Particle.DUST, at, 8, .3, .3, .3, 0, DUST);
    }

    private void effect(LivingEntity target, PotionEffectType type, int ticks) {
        if (!closing && ticks > 0 && DarkInputs.opponent(this, target)) target.addPotionEffect(new PotionEffect(type, ticks, 1));
    }
    private void drawShards(boolean launching) {
        if (!displayMotion.due() && !shards.isEmpty()) return;
        Location anchor = launching ? DisplayOrigin.body(player) : location;
        if (launching && !com.projectsevenhavens.interaction.CastChecks.permitted(this, anchor)) return;
        Vector side = vector.clone().crossProduct(Math.abs(vector.getY()) > .95 ? new Vector(0,0,1) : new Vector(0,1,0)).normalize();
        Vector up = side.clone().crossProduct(vector);
        double angle = traveled * 2.2;
        Vector offset = side.multiply(.14 * Math.cos(angle)).add(up.multiply(.14 * Math.sin(angle)));
        for (int i = 0; i < 3; i++) {
            Location at = anchor.clone();
            if (i > 0) at.subtract(vector.clone().multiply(launching ? 0 : Math.min(.23, traveled)))
                    .add(offset.clone().multiply(i == 1 ? 1 : -1));
            at.setDirection(vector);
            if (shards.size() <= i) {
                var shard = DisplaySpawn.pending(at);
                if (closing) { shard.remove(); return; }
                shard.setPersistent(false);
                DisplayMotion.smooth(shard);
                shard.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
                shard.setBrightness(SpiritPalette.DARK.brightness);
                shards.add(shard);
            }
            var shard = shards.get(i);
            float width = i == 0 ? .13f : .08f, length = i == 0 ? .38f : .21f;
            var rotation = new org.joml.Quaternionf().rotateZ((float)(i == 2 ? -angle : angle));
            if (!displayMotion.pose(i, shard, at, width, width, length, rotation)) continue;
            shard.teleport(at);
            if (closing) return;
            DisplayMotion.transform(shard, new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-width/2,-width/2,-length/2)),
                    rotation, new org.joml.Vector3f(width,width,length), new org.joml.Quaternionf()));
        }
        if (launching) displayMotion.launched();
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || !isCollidable()) return;
        Location contact = collision.getLocationFirst();
        if (contact == null || contact.getWorld() == location.getWorld() && location.distanceSquared(contact) == 0)
            finishPulse();
    }

    private void finishPulse() {
        location = null;
        nextPulse = getRunningTicks() + interval;
        var owned = List.copyOf(shards);
        shards.clear();
        owned.forEach(Entity::remove);
    }

    @Override public boolean consumesSustainedStamina() { return committed; }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        shards.forEach(Entity::remove);
        shards.clear();
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return location == null ? player.getLocation() : location; }
    @Override public boolean isCollidable() { return !closing && isStarted() && !isRemoved() && location != null; }
    @Override public double getCollisionRadius() { return .25; }
    @Override public String getName() { return "Intoxicate"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
}
