package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Orb extends LightAbility {

    //TODO: Add sounds.

    private Location targetLoc;

    private boolean checkEntities, isCharged, playDormant, progressExplosion, registerOrbLoc, registerStageTimer, requireGround;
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
    private long stageTime, stageTimer;

    public Orb(Player player) {
        super(player);

        if (!bPlayer.canBend(this))
            return;

        setFields();
        start(false);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Orb.Cooldown");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Orb.ChargeTime");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Orb.Duration");
        this.stageTime = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Orb.WarmUpTime");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Orb.Damage");
        this.plantRange = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.PlaceRange");
        this.detonateRange = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.DetonateRange");
        this.effectRange = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.EffectRange");
        this.blindDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.BlindnessDuration");
        this.nauseaDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.NauseaDuration");
        this.potionAmp = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.PotionPower"), 0, 5);
        this.requireGround = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Orb.RequireGround");

        this.registerOrbLoc = true;
        this.registerStageTimer = true;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        long now = System.currentTimeMillis();
        if (targetLoc == null) {
            double charge = Math.clamp((now - getStartTime()) / (double) Math.max(1, chargeTime), 0, 1);
            Location eye = player.getEyeLocation();
            if (player.isSneaking()) {
                render(eye.clone().add(eye.getDirection().multiply(3)), charge);
                return;
            }
            if (charge < 1) { remove(); return; }
            Location point = eye.clone();
            for (double d = .25; d <= Math.min(48, plantRange); d += .25) {
                Location next = eye.clone().add(eye.getDirection().multiply(d));
                if (!next.getBlock().isPassable() || GeneralMethods.isRegionProtectedFromBuild(this, next)) break;
                point = next;

            }
            if (requireGround) {
                boolean groundNearby = false;
                for (int x = -2; x <= 2 && !groundNearby; x++) {
                    for (int y = -2; y <= 2 && !groundNearby; y++) {
                        for (int z = -2; z <= 2; z++) {
                            Block block = point.getBlock().getRelative(x, y, z);
                            if (block.getType().isSolid() && block.getLocation().add(.5, .5, .5).distanceSquared(point) <= 4) {
                                groundNearby = true;
                                break;
                            }
                        }
                    }
                }
                if (!groundNearby) { remove(); return; }
                Location adjusted = point.clone().add(eye.getDirection().multiply(1.3));
                if (!adjusted.getBlock().isPassable()) adjusted.add(0, 1, 0);
                Vector offset = adjusted.toVector().subtract(point.toVector());
                if (offset.lengthSquared() > .000001 && point.getWorld().rayTraceBlocks(point, offset, offset.length(),
                        org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
                point = adjusted;
            }
            if (point.distanceSquared(eye) < .25 || GeneralMethods.isRegionProtectedFromBuild(this, point)) { remove(); return; }
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            targetLoc = point;
            stageTimer = now;
            bPlayer.addCooldown(this);
        }
        if (!targetLoc.getWorld().equals(player.getWorld()) || GeneralMethods.isRegionProtectedFromBuild(this, targetLoc)) { remove(); return; }
        if (burstAge < 0) {
            long grace = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Orb.GraceTime", 3000);
            if (now - getStartTime() > duration + Math.max(0, grace)) { remove(); return; }
            render(targetLoc, 1);
            boolean manual = player.isSneaking() && "Orb".equalsIgnoreCase(bPlayer.getBoundAbilityName());
            boolean proximity = now - stageTimer >= stageTime && !targets(targetLoc, detonateRange).isEmpty();
            if (!manual && !proximity) return;
            burstAge = 0;
            pieces.get(0).remove();
            targetLoc.getWorld().playSound(targetLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4f);
        }
        int expansion = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Orb.ExpansionTicks", 8), 1, 40);
        double effectRadius = Math.clamp(effectRange, 0, 16);
        double radius = effectRadius * Math.min(1, (burstAge + 1.0) / expansion);
        render(targetLoc, 1);
        if (burstAge < expansion) {
            if (burstAge == 0) for (LivingEntity living : targets(targetLoc, effectRadius)) {
                if (hit.size() >= 128 || AirShield.blocksAttack(this, living.getEyeLocation()) || !hit.add(living.getUniqueId())) continue;
                DamageHandler.damageEntity(living, damage, this);
                living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindDuration, potionAmp));
                living.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nauseaDuration, potionAmp));
                living.getWorld().playSound(living.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .5f, 2f);
            }
            for (int i = 0; i < 32; i++) {
                double y = 1 - 2 * (i + .5) / 32, angle = i * 2.3999632297, r = Math.sqrt(1-y*y);
                Location at = targetLoc.clone().add(radius*r*Math.cos(angle),radius*y,radius*r*Math.sin(angle));
                at.getWorld().spawnParticle(Particle.END_ROD, at, 1, .03,.03,.03,0);
            }
        }
        if (++burstAge >= Math.max(16, expansion)) remove();
    }

    private int burstAge = -1;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private final List<org.bukkit.entity.BlockDisplay> pieces = new ArrayList<>();

    private List<LivingEntity> targets(Location point, double radius) {
        List<LivingEntity> eligible = new ArrayList<>();
        for (Entity entity : point.getWorld().getNearbyEntities(point, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || living.equals(player) || living.isDead()
                    || living instanceof org.bukkit.entity.Tameable pet && player.equals(pet.getOwner())
                    || living instanceof Player p && com.projectsevenhavens.command.Commands.invincible.contains(p.getName())) continue;
            Location center = living.getBoundingBox().getCenter().toLocation(point.getWorld());
            var ray = center.toVector().subtract(point.toVector());
            if (GeneralMethods.isRegionProtectedFromBuild(this, center)) continue;
            if (ray.lengthSquared() > .000001 && point.getWorld().rayTraceBlocks(point, ray, ray.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
            eligible.add(living);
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

    @Override
    public void remove() {
        pieces.forEach(Entity::remove);
        pieces.clear();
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