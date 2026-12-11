package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;


import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Orb extends LightAbility {

    private static final String PATH = "Abilities.Spirits.LightSpirit.Orb.";

    private Location targetLoc;
    private final int castSlot;
    private final World castWorld;

    private boolean requireGround;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute("DetonateRange")
    private double detonateRange;
    @Attribute(Attribute.RANGE)
    private double effectRange;
    private int blindDuration, nauseaDuration, plantRange, potionAmp;
    @Attribute(Attribute.CHARGE_DURATION)
    private long chargeTime;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private long warmUpTime, plantedAt;

    public Orb(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Orb.class))
            return;

        setFields();
        start(false);
    }

    private void setFields() {
        var config = SpiritModule.getConfig();
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 4500), 0, 120000);
        chargeTime = Math.clamp(config.getLong(PATH + "ChargeTime", 2000), 0, 60000);
        duration = Math.clamp(config.getLong(PATH + "Duration", 2500), 0, 60000);
        warmUpTime = Math.clamp(config.getLong(PATH + "WarmUpTime", 500), 0, 60000);
        damage = setting(config.getDouble(PATH + "Damage", 4), 0, 200, 4);
        plantRange = Math.clamp(config.getInt(PATH + "PlaceRange", 16), 1, 48);
        detonateRange = setting(config.getDouble(PATH + "DetonateRange", 2), 0, 12, 2);
        effectRange = setting(config.getDouble(PATH + "EffectRange", 3), 0, 16, 3);
        blindDuration = Math.clamp(config.getInt(PATH + "BlindnessDuration", 60), 0, 1200);
        nauseaDuration = Math.clamp(config.getInt(PATH + "NauseaDuration", 220), 0, 1200);
        potionAmp = Math.clamp(config.getInt(PATH + "PotionPower", 2), 0, 5);
        requireGround = config.getBoolean(PATH + "RequireGround", false);
    }

    private static double setting(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || castWorld != player.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        long tick = getRunningTicks();
        if (targetLoc == null) {
            if (!ownsPreparation()) { remove(); return; }
            double charge = Math.clamp(tick * 50.0 / Math.max(1, chargeTime), 0, 1);
            Location eye = player.getEyeLocation();
            if (!loaded(eye) || GeneralMethods.isRegionProtectedFromBuild(this, eye)) { remove(); return; }
            if (player.isSneaking()) {
                Location preview = eye.clone().add(eye.getDirection().multiply(.7));
                if (loaded(preview) && !GeneralMethods.isRegionProtectedFromBuild(this, preview) && clear(eye, preview)) render(preview, charge);
                else clearDisplays();
                return;
            }
            if (charge < 1) { remove(); return; }
            Location point = eye.clone();
            for (double d = .25; d <= plantRange; d += .25) {
                Location next = eye.clone().add(eye.getDirection().multiply(d));
                if (!loaded(next) || !next.getBlock().isPassable() || GeneralMethods.isRegionProtectedFromBuild(this, next)
                        || !clear(point, next)) break;
                point = next;
                if (!targets(point, 1).isEmpty()) break;
            }
            if (requireGround) {
                Block support = null;
                for (int step = 0; step <= 3; step++) {
                    Location candidate = point.clone().subtract(0, step, 0);
                    Location above = candidate.clone().add(0, 1, 0);
                    if (!loaded(candidate) || !loaded(above)) continue;
                    Block block = candidate.getBlock();
                    Block air = above.getBlock();
                    if (block.getType().isSolid() && !(block.getState() instanceof org.bukkit.block.TileState)
                            && air.isPassable() && !air.isLiquid()
                            && !(air.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())) {
                        support = block;
                        break;
                    }
                }
                if (support == null) { remove(); return; }
                Location adjusted = point.clone();
                adjusted.setY(support.getY() + 1.35);
                if (!loaded(adjusted) || !adjusted.getBlock().isPassable() || !clear(point, adjusted)
                        || GeneralMethods.isRegionProtectedFromBuild(this, adjusted)) { remove(); return; }
                point = adjusted;
            }
            if (point.distanceSquared(eye) < .25 || GeneralMethods.isRegionProtectedFromBuild(this, point)) { remove(); return; }
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            targetLoc = point;
            plantedAt = tick;
            bPlayer.addCooldown(this);
        }

        if (targetLoc.getWorld() != player.getWorld() || !loaded(targetLoc) || GeneralMethods.isRegionProtectedFromBuild(this, targetLoc)) {
            remove();
            return;
        }
        if (burstAge < 0) {
            long plantedMillis = (tick - plantedAt) * 50;
            if (plantedMillis > duration) { remove(); return; }
            if (plantedMillis < warmUpTime || targets(targetLoc, detonateRange).isEmpty()) {
                render(targetLoc, 1);
                return;
            }
            // The first planted tick may trigger if configured with a zero warmup.
            if (pieces.isEmpty()) render(targetLoc, 1);
            pieces.get(0).remove();
            burstAge = 0;
            targetLoc.getWorld().playSound(targetLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4f);
        }

        int expansion = Math.clamp(SpiritModule.getConfig().getInt(PATH + "ExpansionTicks", 8), 1, 40);
        double radius = Math.clamp(effectRange, 0, 16) * Math.min(1, (burstAge + 1.0) / expansion);
        render(targetLoc, 1);
        if (burstAge < expansion) {
            for (LivingEntity living : targets(targetLoc, radius)) {
                if (hit.size() >= 128 || AirShield.blocksAttack(this, living.getEyeLocation()) || !hit.add(living.getUniqueId())) continue;
                double beforeHealth = living.getHealth();
                double beforeAbsorption = living.getAbsorptionAmount();
                DamageHandler.damageEntity(living, Math.max(0, damage), this);
                if (living.isDead() || living.getHealth() >= beforeHealth && living.getAbsorptionAmount() >= beforeAbsorption) continue;
                if (blindDuration > 0) living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindDuration, potionAmp));
                if (nauseaDuration > 0) living.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nauseaDuration, potionAmp));
            }
            for (int i = 0; i < 32; i++) {
                double y = 1 - 2 * (i + .5) / 32, angle = i * 2.3999632297, r = Math.sqrt(1-y*y);
                Location at = targetLoc.clone().add(radius*r*Math.cos(angle),radius*y,radius*r*Math.sin(angle));
                if (!GeneralMethods.isRegionProtectedFromBuild(this, at))
                    at.getWorld().spawnParticle(Particle.END_ROD, at, 1, .03,.03,.03,0);
            }
        }
        if (++burstAge >= Math.max(16, expansion)) remove();
    }

    private static boolean loaded(Location point) {
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private static boolean clear(Location from, Location to) {
        Vector ray = to.toVector().subtract(from.toVector());
        double distance = ray.length();
        return distance <= .05 || from.getWorld().rayTraceBlocks(from, ray.normalize(), distance - .05,
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private int burstAge = -1;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private final List<org.bukkit.entity.BlockDisplay> pieces = new ArrayList<>();

    private List<LivingEntity> targets(Location point, double radius) {
        List<LivingEntity> eligible = new ArrayList<>();
        if (radius <= 0) return eligible;
        var team = player.getScoreboard().getEntryTeam(player.getName());
        for (Entity entity : point.getWorld().getNearbyEntities(point, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || living.equals(player) || !living.isValid() || living.isDead()
                    || living.isInvulnerable() || living instanceof org.bukkit.entity.ArmorStand
                    || living.hasMetadata("BendingImmunity")
                    || living instanceof org.bukkit.entity.Tameable pet && player.equals(pet.getOwner())) continue;
            if (living instanceof Player recipient && (!recipient.isOnline() || recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR
                    || recipient.getGameMode() == org.bukkit.GameMode.CREATIVE || !point.getWorld().getPVP() || !player.canSee(recipient)
                    || com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())
                    || team != null && team.hasEntry(recipient.getName()))) continue;
            Location center = living.getBoundingBox().getCenter().toLocation(point.getWorld());
            if (!loaded(center) || center.distanceSquared(point) > radius * radius
                    || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(this, center)
                    || !clear(point, center)) continue;
            eligible.add(living);
            if (eligible.size() >= 128) break;
        }
        return eligible;
    }

    private void render(Location center, double charge) {
        for (int i = burstAge < 0 ? 0 : 1; i < 7; i++) {
            double angle = (getRunningTicks() - Math.max(0, burstAge)) * .065 + (i - 1) * Math.PI / 3;
            double radius = burstAge < 0 ? .9 - .48 * charge : .42 + burstAge * .12;
            Location at = center.clone();
            if (i != 0) at.add(radius*Math.cos(angle), radius*.55*Math.sin(angle*2+i-1), radius*Math.sin(angle));
            at.setYaw(0); at.setPitch(0);
            if (pieces.size() <= i) {
                var piece = at.getWorld().spawn(at, org.bukkit.entity.BlockDisplay.class);
                piece.setPersistent(false);
                piece.setBlock((i == 0 ? org.bukkit.Material.SEA_LANTERN : org.bukkit.Material.PEARLESCENT_FROGLIGHT).createBlockData());
                pieces.add(piece);
            }
            float size = (float)(i == 0 ? .18 + charge*.16 : .14*Math.max(0,1-Math.max(0,burstAge+1)/16.0));
            var piece = pieces.get(i);
            piece.teleport(at);
            var rotation = new org.joml.Quaternionf().rotateZ((float)(getRunningTicks()*.035 + (i == 0 ? 0 : .35)));
            piece.setTransformation(new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-size/2)),
                    rotation, new org.joml.Vector3f(size), new org.joml.Quaternionf()));
        }
        if (burstAge < 0 && getRunningTicks()%6 == 0) center.getWorld().spawnParticle(Particle.END_ROD, center, 2,.16,.16,.16,0);
    }

    private void clearDisplays() {
        pieces.forEach(Entity::remove);
        pieces.clear();
    }

    @Override
    public void remove() {
        clearDisplays();
        super.remove();
    }
    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return targetLoc;
    }

    @Override
    public String getName() {
        return "Orb";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}