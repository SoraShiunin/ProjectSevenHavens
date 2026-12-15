package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.ProjectileVisual;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

public class DarkBlast extends DarkAbility {

    //TODO: Add sounds.

    private DustOptions black = new DustOptions(Color.fromRGB(0, 0, 0), 1);
    private DustOptions purple = new DustOptions(Color.fromRGB(150, 0, 216), 1);
    private LivingEntity target;
    private DarkBlastType type;
    private Location blast, location, origin;
    private Vector direction, vector;
    private ProjectileVisual core;
    // The orbiting fragments of the dark core reach half a block from its center.
    private static final double CORE_RADIUS = .5;

    private boolean burst = true, canDamage, controllable, hasReached, homingLaunched;
    @Attribute(Attribute.RADIUS)
    private double blastRadius;
    @Attribute(Attribute.DAMAGE)
    private double damage, finalBlastSpeed, initialBlastSpeed;
    @Attribute(Attribute.RANGE)
    private double range;
    private int potionDuration, potionPower;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    private long selectionDuration;

    public enum DarkBlastType {
        SHIFT, CLICK
    }

    public DarkBlast(Player player, DarkBlastType type) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this)) return;

        if (type != null) this.type = type;

        if (hasAbility(player, DarkBlast.class)) {
            DarkBlast oldDarkBlast = getAbility(player, DarkBlast.class);
            if (oldDarkBlast.target != null) {
                // Makes sure the player is looking at their target.
                Entity targetEntity = GeneralMethods.getTargetedEntity(player, oldDarkBlast.range);
                if (targetEntity == null || !targetEntity.equals(oldDarkBlast.target)) return;

                oldDarkBlast.location = player.getLocation().add(0, 1, 0);
                oldDarkBlast.canDamage = true;
            }
        } else {
            setFields();
            if (!Double.isFinite(range) || !Double.isFinite(blastRadius) || !Double.isFinite(initialBlastSpeed)
                    || range <= 0 || blastRadius <= 0 || initialBlastSpeed <= 0) return;
            if (DarkInputs.begin(this, 256)) {
                bPlayer.addCooldown(this);
                if (!isRemoved()) {
                    core = createCore();
                    if (core != null) core.launch(this, direction);
                }
            }
        }
    }

    private ProjectileVisual createCore() {
        return ProjectileVisual.create(ProjectileVisual.Shape.DARK,
                SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBlast.BlockDisplays", true));
    }

    private void retireCore() {
        if (core != null) {
            core.close();
            core = null;
        }
    }

    @Override public void remove() {
        retireCore();
        super.remove();
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.DarkBlast.Cooldown");
        this.controllable = SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBlast.Controllable");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkBlast.Damage");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkBlast.Range");
        this.selectionDuration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.DarkBlast.DurationOfSelection");
        this.potionDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.DarkBlast.PotionDuration");
        this.potionPower = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.DarkBlast.PotionPower");
        this.initialBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkBlast.FirstBlastSpeed");
        this.blastRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkBlast.BlastRadius");
        this.finalBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkBlast.SecondBlastSpeed");

        this.direction = player.getLocation().getDirection();
        this.origin = player.getLocation().add(0, 1, 0);
        this.location = origin.clone();

        this.vector = new Vector(1, 0, 0);

        this.canDamage = false;
    }

    @Override
    public void progress() {
        if (player.isDead() || !player.isOnline() || location.getWorld() != player.getWorld() ||
                !bPlayer.canBendIgnoreBindsCooldowns(this) || getRunningTicks() > 1200 ||
                (target != null && !DarkInputs.opponent(this, target)) ||
                GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }

        if (type == DarkBlastType.CLICK) shootDamagingBlast();
        else if (type == DarkBlastType.SHIFT) shootSelectionBlast();

        if (isRemoved()) return;
        showSelectedTarget();

        if (canDamage) shootHomingBlast();
    }

    private void shootDamagingBlast() {
        if (controllable) this.direction = player.getLocation().getDirection();
        Location previous = location.clone();
        this.blast = Methods.advanceLocationToDirection(direction, location, this.initialBlastSpeed);

        if (blocked(blast)) { remove(); return; }
        genericBlast(blast, false);

        if (origin.distance(blast) > range || GeneralMethods.isSolid(blast.getBlock()) || blast.getBlock().isLiquid()) {
            remove();
            return;
        }

        for (Entity target : ProjectileContact.between(this, previous, blast, ProjectileContact.radius(blastRadius, CORE_RADIUS))) {
            if (target instanceof LivingEntity living && DarkInputs.opponent(this, living)) {
                if (!DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
                player.getWorld().spawnParticle(Particle.DRAGON_BREATH, target.getLocation().add(0, 1, 0), 10, 0, 0, 0,0,  0.2f);
                remove();
                return;
            }
        }
        if (core != null && !isRemoved()) core.move(blast, direction);
    }

    private boolean blocked(Location point) {
        return !point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                || GeneralMethods.isRegionProtectedFromBuild(this, point)
                || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, point);
    }

    private void shootSelectionBlast() {
        if (target == null) {
            if (controllable) this.direction = player.getLocation().getDirection();
            Location previous = location.clone();
            this.blast = Methods.advanceLocationToDirection(direction, location, this.initialBlastSpeed);

            if (blocked(blast)) { remove(); return; }
            genericBlast(blast, true);

            if (origin.distance(blast) > range || GeneralMethods.isSolid(blast.getBlock()) || blast.getBlock().isLiquid()) {
                remove();
                return;
            }

            for (Entity target : ProjectileContact.between(this, previous, blast, ProjectileContact.radius(blastRadius, CORE_RADIUS))) {
                if (target instanceof LivingEntity living && DarkInputs.opponent(this, living)) {
                    this.target = living;
                    break;
                }
            }
            if (target != null) retireCore();
            else if (core != null && !isRemoved()) core.move(blast, direction);
        } else {
            if (player.getLocation().distance(target.getLocation()) > this.range ||
                    (getRunningTicks() * 50L > selectionDuration && !canDamage)) {
                remove();
            }
        }
    }

    private void shootHomingBlast() {
        if (!hasReached) {
            Location previous = location.clone();
            this.blast = Methods.advanceLocationToPoint(vector, location, target.getEyeLocation(), this.finalBlastSpeed);
            if (!homingLaunched && !isRemoved()) {
                core = createCore();
                if (core != null) core.launch(this, vector);
                if (isRemoved()) return;
            }
            homingLaunched = true;

            if (blocked(blast)) { remove(); return; }
            player.getWorld().spawnParticle(Particle.DUST, location, 2, 0.1, 0.1, 0.1, 0, purple);

            if (player.getLocation().distance(target.getLocation()) > this.range ||
                    origin.distance(target.getLocation()) > this.range ||
                    GeneralMethods.isSolid(blast.getBlock()) || blast.getBlock().isLiquid() ||
                    !player.isSneaking()) {
                remove();
                return;
            }

            hasReached = ProjectileContact.touches(previous, blast, ProjectileContact.radius(blastRadius, CORE_RADIUS),
                    target.getBoundingBox());
            if (hasReached) retireCore();
            else if (core != null && !isRemoved()) core.move(blast, vector);
        } else {
            this.infectEntity(target);
        }
    }

    private void infectEntity(Entity entity) {
        if (entity instanceof LivingEntity && !(entity instanceof ArmorStand)) {
            LivingEntity livingEntity = (LivingEntity)entity;
            livingEntity.addPotionEffect(new PotionEffect(PotionEffectType.POISON,
                    20 * this.potionDuration, this.potionPower, false, true, false));
            remove();
        }
    }

    private void genericBlast(Location location, boolean healing) {
        player.getWorld().spawnParticle(Particle.BLOCK_CRUMBLE, location, 10, 0.1, 0.1, 0.1, 1,
                org.bukkit.Material.OBSIDIAN.createBlockData());
        player.getWorld().spawnParticle(Particle.DUST, location, 2, 0.2, 0.2, 0.2, 0, black);
        if (healing) player.getWorld().spawnParticle(Particle.DUST, location, 2, 0.2, 0.2, 0.2, 0, purple);
        if (burst) {
            player.getWorld().spawnParticle(Particle.DRAGON_BREATH, location, 10, 0, 0, 0, 0,  0.1f);
            burst = false;
        }
    }

    private void showSelectedTarget() {
        if (target != null)
            player.getWorld().spawnParticle(
                    Particle.BLOCK_CRUMBLE, target.getLocation().add(0, 1, 0),
                    10, 0.5, 1, 0.5, 0, org.bukkit.Material.CRYING_OBSIDIAN.createBlockData());
    }

    @Override
    public boolean isSneakAbility() {
        return true;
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
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public double getCollisionRadius() {
        return blastRadius;
    }

    @Override
    public String getName() {
        return "DarkBlast";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isCollidable() {
        return isStarted() && !isRemoved() && blast != null && !hasReached
                && (type == DarkBlastType.CLICK || homingLaunched);
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? blast.clone() : null;
    }
}
