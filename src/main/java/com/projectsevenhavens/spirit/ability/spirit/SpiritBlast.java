package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import org.bukkit.GameMode;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

public class SpiritBlast extends SpiritAbility {

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute("MaxBlasts")
    private int maxBlasts;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.DURATION)
    private long duration;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute("CanRedirect")
    private boolean canRedirect;
    @Attribute("CanAlwaysRedirect")
    private boolean canRedirectAllTheTime;

    private boolean redirected;
    private Location location;
    private Vector direction;
    private final double[] ray = new double[50];
    private static final class Volley {
        final long opened = getCurrentTick();
        int count;
        boolean recovered;
    }
    private Volley volley;
    private int rotation;
    public SpiritElement spiritElement = SpiritElement.NEUTRAL;

    public SpiritBlast(Player player) {
        super(player);

        var gate2035 = BloodGate.SpiritBlast_SpiritBlast_gate1.observe(bPlayer == null);
        if (gate2035.probe == 2) gate2035 = gate2035.observe(bPlayer.canBend(this));
        if (gate2035.accept()) return;
        setFields();
        var gate2036 = BloodGate.SpiritBlast_SpiritBlast_gate2.observe(maxBlasts < 1);
        if (gate2036.probe == 2) gate2036 = gate2036.observe(validFlight());
        if (gate2036.probe == 3) gate2036 = gate2036.observe(AirMovementRoute.permitted(this, location, new Vector()));
        if (gate2036.accept()) return;
        for (SpiritBlast blast : CoreAbility.getAbilities(player, SpiritBlast.class)) {
            var gate2037 = BloodGate.SpiritBlast_SpiritBlast_gate3.observe(blast.isRemoved());
            if (gate2037.probe == 2) gate2037 = gate2037.observe(blast.location.getWorld() != player.getWorld());
            if (gate2037.probe == 3) gate2037 = gate2037.observe(blast.volley == null);
            if (gate2037.probe == 4) gate2037 = gate2037.observe(blast.volley.recovered);
            if (gate2037.accept()) continue;
            if (BloodRules.spirit_volley(getCurrentTick(), blast.volley.opened, blast.duration, blast.volley.count, blast.maxBlasts)) {
                blast.recover();
                return;
            }
            volley = blast.volley;
            break;
        }
        if (volley == null) volley = new Volley();
        setTarget();
        start();
        var gate2038 = BloodGate.SpiritBlast_SpiritBlast_gate4.observe(isStarted());
        if (gate2038.probe == 2) gate2038 = gate2038.observe(isRemoved());
        if (gate2038.accept()) return;
        int admission = BloodRules.ghosts_volley(volley.count, maxBlasts, volley.recovered,
                player.getWorld() == location.getWorld());
        if (admission == 0) { remove(); return; }
        volley.count++;
        if (admission == 2) recover();
    }

    private boolean validFlight() {
        return BloodRules.ghosts_flight(speed, range, radius, false);
    }

    private boolean expired() {
        return (getCurrentTick() - volley.opened) * 50L >= duration;
    }

    private void recover() {
        if (volley.recovered) return;
        volley.recovered = true;
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.SpiritBlast.Damage");
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.SpiritBlast.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.SpiritBlast.Range");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.SpiritBlast.Speed");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.SpiritBlast.Radius");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.SpiritBlast.Duration");
        this.maxBlasts = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.SpiritBlast.MaxBlasts");
        this.canRedirect = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.SpiritBlast.CanRedirect");
        this.canRedirectAllTheTime = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.SpiritBlast.CanAlwaysRedirect");

        this.location = player.getEyeLocation();
        this.spiritElement = Methods.getSpiritType(player);
        if (this.spiritElement == null) this.spiritElement = SpiritElement.NEUTRAL;
    }

    private void setTarget() {
        int segments = BloodRules.ghosts_ray(range, ray);
        Location cursor = GeneralMethods.getBendingEye(player);
        Vector look = cursor.getDirection();
        Location target = cursor.clone().add(look.clone().multiply(range));
        for (int i = 0; i < segments; i++) {
            double length = ray[i];
            Vector motion = look.clone().multiply(length);
            if (!AirMovementRoute.permitted(this, cursor, motion)) {
                target = cursor;
                break;
            }
            RayTraceResult hit = cursor.getWorld().rayTrace(cursor, look, length, FluidCollisionMode.NEVER, false, 1,
                    e -> e instanceof LivingEntity living && opponent(living));
            if (hit != null) {
                target = hit.getHitPosition().toLocation(cursor.getWorld());
                break;
            }
            cursor.add(motion);
        }
        Vector delta = target.toVector().subtract(location.toVector());
        direction = delta.lengthSquared() < .000001 ? look : delta.normalize();
    }

    private boolean opponent(LivingEntity victim) {
        return !(victim instanceof ArmorStand) && !victim.isInvulnerable() && !victim.hasMetadata("BendingImmunity")
                && (!(victim instanceof Player other) || other.isOnline() && player.canSee(other)
                        && other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR)
                && Methods.canTargetOpponent(player, victim, this);
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public void progress() {
        var gate2039 = BloodGate.SpiritBlast_progress_gate1.observe(player.isOnline());
        if (gate2039.probe == 2) gate2039 = gate2039.observe(player.isDead());
        if (gate2039.probe == 3) gate2039 = gate2039.observe(player.getWorld() != location.getWorld());
        if (gate2039.probe == 4) gate2039 = gate2039.observe(validFlight());
        if (gate2039.probe == 5) gate2039 = gate2039.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (gate2039.accept()) {
            remove();
            return;
        }
        if (expired()) recover();
        // The permission and cooldown callbacks can end this flight synchronously.
        if (isRemoved()) return;
        if (BloodRules.ghosts_steer(player.isSneaking(), canRedirect, canRedirectAllTheTime, redirected)) {
            setTarget();
            redirected = true;
        }

        advanceLocation();

    }

    private void advanceLocation() {
        var world = location.getWorld();
        Particle trail = SpiritPalette.particleFor(spiritElement);
        double[] stepMotion = {direction.getX(), direction.getY(), direction.getZ(), 0};
        int steps = BloodRules.spirit_blast(speed, stepMotion);
        double length = stepMotion[3];
        Vector motion = new Vector(stepMotion[0], stepMotion[1], stepMotion[2]);
        for (int step = 0; step < steps; step++) {
            Location next = location.clone().add(motion);
            var gate2040 = BloodGate.SpiritBlast_advanceLocation_gate1.observe(AirMovementRoute.permitted(this, location, motion));
            if (isRemoved()) return;
            if (gate2040.probe == 2) gate2040 = gate2040.observe(player.getWorld() != world || next.distanceSquared(player.getLocation()) > range * range);
            if (gate2040.probe == 3) gate2040 = gate2040.observe(AirShield.blocksAttack(this, location, next));
            if (gate2040.accept()) { remove(); return; }
            var hit = world.rayTrace(location, direction, length, FluidCollisionMode.NEVER, true, Math.min(radius, 8),
                    e -> e instanceof LivingEntity living && opponent(living));
            if (hit != null) {
                location = hit.getHitPosition().toLocation(world);
                if (hit.getHitEntity() instanceof LivingEntity entity && opponent(entity)) {
                    Vector center = entity.getBoundingBox().getCenter();
                    if (AirMovementRoute.clear(this, location, center.subtract(location.toVector()), .04)
                            && !isRemoved() && player.getWorld() == world && entity.getWorld() == world)
                        DamageHandler.damageEntity(entity, player, damage, this);
                } else if (hit.getHitBlock() != null) {
                    world.playSound(location, Sound.ENTITY_ELDER_GUARDIAN_HURT, 1F, 1.5F);
                }
                if (!isRemoved()) remove();
                return;
            }
            location = next;
            for (int i = 0; i < 3; i++) {
                double angle = Math.toRadians(i * 120 + rotation);
                Vector offset = direction.clone().crossProduct(new Vector(Math.cos(angle), 0, Math.sin(angle))).multiply(Math.min(radius, 8));
                if (!AirMovementRoute.permitted(this, location, offset)) continue;
                world.spawnParticle(trail, location.clone().add(offset), 1, 0, 0, 0, 0);
            }
            rotation = (rotation + 20) % 360;
        }
    }

    @Override
    public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (isStarted() && volley != null && volley.count > 0 && !volley.recovered
                && getAbilities(player, SpiritBlast.class).stream().noneMatch(blast -> blast.volley == volley)) recover();
    }

    @Override
    public Element getElement() {
        return this.spiritElement == null ? SpiritElement.NEUTRAL : this.spiritElement;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritBlast.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritBlast.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritBlast.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritBlast.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public String getName() {
        return "SpiritBlast";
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
    public boolean isEnabled() {
        //Must be redefined due to some stupid feken bugs
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits." + SpiritElement.NEUTRAL.getConfigName() + "." + getName() + ".Enabled");
    }

    @Override
    public boolean isHiddenAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritBlast.isHiddenAbility;
    }
}
