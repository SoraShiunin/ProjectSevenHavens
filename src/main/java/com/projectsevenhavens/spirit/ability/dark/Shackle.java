package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Shackle extends DarkAbility {
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();

    //TODO: Maybe smooth out the blast and entity detection logic, outdated.
    //TODO: Remove the checkEntities boolean and add a Entity variable instead.
    //TODO: Update sounds.

    private Entity target;
    private Location location, origin;
    private Vector direction;

    private boolean checkEntities;
    @Attribute(Attribute.RADIUS)
    private double radius;
    private final java.util.List<org.bukkit.entity.BlockDisplay> strand = new java.util.ArrayList<>();
    private final java.util.List<org.bukkit.entity.BlockDisplay> coil = new java.util.ArrayList<>();
    private double entryAngle;
    private int wrapTicks;
    private Vector previousBody;
    private Vector side = new Vector(1, 0, 0);
    private final Vector lag = new Vector();
    private final Vector swing = new Vector();
    private int currPoint;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private long realStartTime;

    public Shackle(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_EYE_DEATH, 1, .5F);
        start();
    }

    @Override
    public String getAbilityType() {
        return DEFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Shackle.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Shackle.Duration");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Shackle.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Shackle.Radius");
        this.origin = player.getLocation().clone().add(0, 1, 0);
        this.location = origin.clone();
        this.direction = player.getLocation().getDirection();
        this.checkEntities = true;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || getRunningTicks() > 1300 || !bPlayer.canBend(this)) {
            remove();
            return;
        }
        bind();
    }

    private void bind() {
        if (checkEntities) {
            Location previous = location.clone();
            Location blast = location.add(direction.multiply(1).normalize());


            if (origin.distance(blast) > Math.min(48, range) || player.getWorld() != origin.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, blast)
                    || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, previous, blast)) {
                remove();
                return;
            }
            blastSpiral(blast);
            drawTether(blast, false);
            double reach = Math.clamp(radius, 0, 4);
            for (Entity entity : blast.getWorld().getNearbyEntities(blast, reach, reach, reach)) {
                if (entity instanceof LivingEntity && eligible(entity)) {
                    this.realStartTime = System.currentTimeMillis();
                    this.target = entity;
                    Vector incoming = origin.toVector().subtract(entity.getLocation().toVector());
                    entryAngle = Math.atan2(incoming.getZ(), incoming.getX());
                    checkEntities = false;
                    break;
                }
            }
        } else {
            if (this.target == null || !eligible(target) || player.getLocation().distanceSquared(target.getLocation()) > 128 * 128) {
                remove();
                return;
            }
            if (System.currentTimeMillis() > realStartTime + Math.min(60000, duration)) {
                target.getWorld().spawnParticle(Particle.CLOUD, target.getLocation(), 5, 0, 0, 0, 0.08);
                target.getWorld().playSound(target.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.5F, 1.5F);
                remove();
            } else {
                Vector velocity = target.getVelocity();
                if (Math.abs(velocity.getX()) + Math.abs(velocity.getZ()) > .0001)
                    GeneralMethods.setVelocity(this, target, velocity.setX(0).setZ(0));
                holdSpiral(target.getLocation());
                drawTether(target.getLocation(), true);

                if (this.target instanceof Player) {
                    Player playerTarget = (Player)this.target;
                    effects.maintain(playerTarget, PotionEffectType.SLOWNESS, 5);
                    effects.maintain(playerTarget, PotionEffectType.JUMP_BOOST, 128);
                } else {
                    LivingEntity livingTarget = (LivingEntity)this.target;
                    effects.maintain(livingTarget, PotionEffectType.SLOWNESS, 128);
                    effects.maintain(livingTarget, PotionEffectType.JUMP_BOOST, 128);
                }
            }

        }
    }

    private boolean eligible(Entity entity) {
        if (entity == player || entity.hasMetadata("BendingImmunity") || com.projectsevenhavens.util.MovementHandler.isStopped(entity) || !entity.isValid() || entity.isDead() || entity.getWorld() != player.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
        if (!(entity instanceof Player victim)) return true;
        var team = player.getScoreboard().getEntryTeam(player.getName());
        return player.getWorld().getPVP() && (team == null || !team.hasEntry(victim.getName()))
                && !com.projectsevenhavens.command.Commands.invincible.contains(victim.getName());
    }

    private void drawTether(Location end, boolean captured) {
        Location body = player.getLocation().add(0, 1, 0);
        double height = captured ? Math.min(2, target.getHeight()) : 0;
        double width = captured ? Math.clamp(target.getWidth() * .65 + .08, .22, 3) : 0;
        Location base = end.clone().add(0, height * .15, 0);
        Location entry = base.clone().add(width * Math.cos(entryAngle), 0, width * Math.sin(entryAngle));
        Vector delta = entry.toVector().subtract(body.toVector());
        double length = delta.length();
        double growth = (getRunningTicks() + 1) * .45;
        if (length > growth) delta.multiply(growth / length);
        Vector bodyPosition = body.toVector();
        if (previousBody != null) {
            Vector movement = bodyPosition.clone().subtract(previousBody);
            if (movement.lengthSquared() > 25) {
                lag.zero();
                swing.zero();
            } else {
                swing.multiply(.72).subtract(lag.clone().multiply(.16)).subtract(movement.multiply(.55));
                lag.add(swing);
                if (lag.lengthSquared() > 1.21) lag.normalize().multiply(1.1);
            }
        }
        previousBody = bodyPosition;
        double visibleLength = delta.length();
        if (visibleLength > .00001) {
            Vector axis = delta.clone().multiply(1 / visibleLength);
            side.subtract(axis.clone().multiply(side.dot(axis)));
            if (side.lengthSquared() < .000001) {
                side = axis.crossProduct(Math.abs(axis.getY()) > .9 ? new Vector(0, 0, 1) : new Vector(0, 1, 0));
            }
            side.normalize();
        }
        double linkLength = Math.max(.45, visibleLength / 32);
        int pieces = Math.clamp((int) Math.ceil(visibleLength / linkLength), 1, 32);
        Location previous = body;
        for (int i = 0; i < pieces; i++) {
            double t = visibleLength > 0 ? Math.min(1, (i + 1) * linkLength / visibleLength) : 1;
            Location next = body.clone().add(delta.clone().multiply(t));
            if (i + 1 < pieces) {
                double envelope = Math.sin(Math.PI * t);
                double phase = t * 5 - getRunningTicks() * .09;
                next.add(side.clone().multiply(Math.sin(phase) * Math.min(.08, visibleLength * .025) * envelope))
                        .add(0, (Math.cos(phase) * .03 - Math.min(.8, visibleLength * .085)) * envelope, 0)
                        .add(lag.clone().multiply(envelope));
            }
                        segment(strand, i, previous, next, .12f);
            previous = next;
        }
        while (strand.size() > pieces) strand.remove(strand.size() - 1).remove();
        if (!captured || growth < length) return;
        double extent = Math.min(18, 1 + wrapTicks++ * 1.5);
        previous = entry;
        for (int i = 0; i < Math.ceil(extent); i++) {
            double t = Math.min(i + 1, extent) / 18;
            double angle = entryAngle + t * Math.PI * 3;
            Location next = base.clone().add(width * Math.cos(angle), height * .32 * t, width * Math.sin(angle));
            segment(coil, i, previous, next, .075f);
            previous = next;
        }
    }

    private void segment(java.util.List<org.bukkit.entity.BlockDisplay> pool, int i, Location from, Location to, float width) {
        Vector span = to.toVector().subtract(from.toVector());
        if (span.lengthSquared() < .000001) return;
        Location anchor = from.clone().setDirection(span);
        if (pool.size() <= i) {
            var link = anchor.getWorld().spawn(anchor, org.bukkit.entity.BlockDisplay.class);
            link.setPersistent(false);
            link.setBlock((i % 2 == 0 ? org.bukkit.Material.OBSIDIAN : org.bukkit.Material.CRYING_OBSIDIAN).createBlockData());
            pool.add(link);
        }
        var link = pool.get(i);
        link.teleport(anchor);
        link.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-width / 2, -width / 2, 0),
                new org.joml.Quaternionf(), new org.joml.Vector3f(width, width, (float) span.length() + .025f),
                new org.joml.Quaternionf()));
    }
    private void blastSpiral(Location location) {
        for (int i = 0; i < 6; i++) {
            currPoint += 360 / 200;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x = 0.04 * (Math.PI * 4 - angle) * Math.cos(angle + i);
            double z = 0.04 * (Math.PI * 4 - angle) * Math.sin(angle + i);
            location.add(x, 0.1F, z);
            player.getWorld().spawnParticle(Particle.WITCH, location, 1, 0, 0, 0, 0);
            location.subtract(x, 0.1F, z);
        }
    }
    private void holdSpiral(Location location) {
        for (int t = 0; t < 2; t++) {
            currPoint += 360 / 30;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle2 = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x2 = 0.04 * (Math.PI * 5 - angle2) * Math.cos(angle2 + t);
            double z2 = 0.04 * (Math.PI * 5 - angle2) * Math.sin(angle2 + t);
            location.add(x2, 0.1F, z2);
            player.getWorld().spawnParticle(Particle.WITCH, location, 1, 0, 0, 0, 0);
            location.subtract(x2, 0.1F, z2);
        }
    }

    @Override
    public void remove() {
        if (this.target != null) {
            LivingEntity livingTarget = (LivingEntity)this.target;
            effects.release(livingTarget);
        }
        strand.forEach(Entity::remove);
        coil.forEach(Entity::remove);
        bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Shackle";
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