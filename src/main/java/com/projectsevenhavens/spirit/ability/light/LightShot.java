package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.ExplosionDebris;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.ProjectileVisual;

public class LightShot extends LightAbility {
    private static final List<Flash> flashes = new ArrayList<>();
    private Location location, origin;
    private Vector direction;
    private ProjectileVisual crystal;
    @Attribute(Attribute.DURATION)
    private int potionduration;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private double selfDamage;
    private final double[] gift = new double[4];
    private final int[] chunkBounds = new int[4];
	private double aoeRadius;

	
    public LightShot(Player player) {
        super(player);

        var decision898 = BloodGate.LightShot_LightShot_decision1.observe(bPlayer == null);
        if (decision898.probe == 2) decision898 = decision898.observe(bPlayer.canBend(this));
        if (decision898.probe == 3) decision898 = decision898.observe(BloodTuning.Quota_LightShotCasts.admit(getAbilities(LightShot.class).size()));
        if (decision898.accept()) {
            return;
        }

        setFields();

        var gate1857 = BloodGate.LightShot_LightShot_gate1.observe(player.isSneaking());
        if (gate1857.probe == 2) gate1857 = gate1857.observe(canPay(player.getHealth(), selfDamage));
        if (gate1857.probe == 3) gate1857 = gate1857.observe(allowed(origin));
        if (gate1857.accept()) return;
        if (!beginSelection(false)) return;
        var gate1858 = BloodGate.LightShot_LightShot_gate2.observe(selectedAtOrigin(origin.getWorld()));
        if (gate1858.probe == 2) gate1858 = gate1858.observe(bPlayer.canBend(this));
        if (gate1858.probe == 3) gate1858 = gate1858.observe(canPay(player.getHealth(), selfDamage));
        if (gate1858.probe == 4) gate1858 = gate1858.observe(player.isSneaking());
        if (gate1858.probe == 5) gate1858 = gate1858.observe(allowed(origin));
        if (gate1858.probe == 6) gate1858 = gate1858.observe(isRemoved());
        if (gate1858.probe == 7) gate1858 = gate1858.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate1858.accept()) { remove(); return; }
        double[] launch = new double[2];
        BloodRules.glow_payment(player.getHealth(), selfDamage, radius, launch);
        radius = launch[1];
        player.setHealth(launch[0]);
        bPlayer.addCooldown(this);
        var gate1859 = BloodGate.LightShot_LightShot_gate3.observe(allowed(location));
        if (gate1859.probe == 2) gate1859 = gate1859.observe(isRemoved());
        if (gate1859.accept()) {
            player.getWorld().playSound(location, Sound.ENTITY_EVOKER_CAST_SPELL, .5f, 2);
            crystal = ProjectileVisual.create(ProjectileVisual.Shape.LIGHT,
                    SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightShot.BlockDisplays", BloodTuning.Read_Spirits_LightSpirit_LightShot_BlockDisplays));
            if (crystal != null) crystal.launch(this, direction);
        }
    }
    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightShot.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Radius");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.SelfDamage");
        this.aoeRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.AoeRadius");
        this.potionduration = BloodRules.day_shot_settings(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightShot.PotionDuration"));
        this.origin = GeneralMethods.getBendingEye(player);
        this.location = origin.clone();
        this.direction = origin.getDirection().normalize();

    }

    @Override
    public void progress() {
        var gate1860 = BloodGate.LightShot_progress_gate1.observe(player.isOnline());
        if (gate1860.probe == 2) gate1860 = gate1860.observe(player.isDead());
        if (gate1860.probe == 3) gate1860 = gate1860.observe(location.getWorld().equals(player.getWorld()));
        if (gate1860.probe == 4) gate1860 = gate1860.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1860.accept()) {
            remove();
            return;
        }
        double[] flight = new double[19];
        int[] actions = new int[4];
        int samples = BloodRules.finalcoronas_flight(range, origin.distance(location),
                location.getX(), location.getY(), location.getZ(),
                direction.getX(), direction.getY(), direction.getZ(), radius, flight, actions);
        if (samples == 0) { dayResolve(actions[3], null); return; }
        double contactRadius = flight[4];
        Location from = location.clone();
        var world = location.getWorld();
        Vector motion = new Vector(flight[0], flight[1], flight[2]);
        for (int i = 0; i < samples; i++) {
            Location next = location.clone();
            next.setX(flight[7 + 3*i]);
            next.setY(flight[8 + 3*i]);
            next.setZ(flight[9 + 3*i]);
            var gate1861 = BloodGate.LightShot_progress_gate2.observe(allowed(next));
            if (gate1861.probe == 2) gate1861 = gate1861.observe(widthLoaded(next));
            if (gate1861.probe == 3) gate1861 = gate1861.observe(AirShield.blocksAttack(this, location, next));
            if (gate1861.probe == 4) gate1861 = gate1861.observe(Shelter.blocksAttack(this, next));
            if (gate1861.accept()) {
                dayResolve(actions[0], from);
                return;
            }
            if (!AirMovementRoute.clear(this, location, motion, flight[5])) {
                // Keep the burst on the exposed side of a wall.
                dayResolve(actions[1], from);
                return;
            }
            var hit = world.rayTraceEntities(location, direction, flight[6], contactRadius,
                    e -> e instanceof LivingEntity living && !living.equals(player) && LightRecipients.eligible(player, living));
            location = hit == null ? next : hit.getHitPosition().toLocation(world);
            if (hit != null) {
                dayResolve(actions[2], from);
                return;
            }
        }
        dayResolve(actions[3], from);
    }

    private void dayResolve(int action, Location from) {
        var effectGate337 = BloodGate.LightShot_dayResolve_effect1.observe((action & 1) != 0);
        if (effectGate337.probe == 2) effectGate337 = effectGate337.observe(isRemoved());
        if (effectGate337.accept()) remove();
        if ((action & 4) != 0) trail(from);
        if ((action & 2) != 0) burst();
        var effectGate338 = BloodGate.LightShot_dayResolve_effect2.observe((action & 8) != 0);
        if (effectGate338.probe == 2) effectGate338 = effectGate338.observe(crystal != null);
        if (effectGate338.probe == 3) effectGate338 = effectGate338.observe(isRemoved());
        if (effectGate338.accept()) crystal.move(location, direction);
    }

    private boolean allowed(Location at) {
        var policy = BloodGate.LightShot_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> at.getWorld() == player.getWorld();
                case 3 -> AirMovementRoute.permitted(this, at, new Vector());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean widthLoaded(Location at) {
        BloodRules.glow_footprint(at.getX(), at.getZ(), radius, chunkBounds);
        for (int x = chunkBounds[0]; x <= chunkBounds[1]; x++) {
            for (int z = chunkBounds[2]; z <= chunkBounds[3]; z++) {
                if (!at.getWorld().isChunkLoaded(x, z)) return false;
            }
        }
        return true;
    }

    private void trail(Location from) {
        var world = location.getWorld();
        double[] delta = new double[3];
        int samples = BloodRules.glow_trail(location.getX() - from.getX(), location.getY() - from.getY(),
                location.getZ() - from.getZ(), delta);
        Vector step = new Vector(delta[0], delta[1], delta[2]);
        for (int i = 0; i < samples; i++) {
            from.add(step);
            if (allowed(from)) world.spawnParticle(SpiritPalette.LIGHT.particle, from, 1, 0, 0, 0, 0);
        }
        if (allowed(location)) world.spawnParticle(Particle.ELECTRIC_SPARK, location, 2, .12, .12, .12, 0);
    }

    static boolean canPay(double health, double cost) {
        return BloodRules.glow_payment(health, cost, 0, new double[2]);
    }

    private void bless(LivingEntity recipient, double reach) {
        var gate1862 = BloodGate.LightShot_bless_gate1.observe(LightRecipients.eligible(player, recipient));
        if (gate1862.probe == 2) gate1862 = gate1862.observe(recipient.getWorld() != location.getWorld());
        if (gate1862.probe == 3) gate1862 = gate1862.observe(allowed(recipient.getLocation()));
        if (gate1862.accept()) return;
        var world = location.getWorld();
        boolean caster = recipient.equals(player);
        Location feet = recipient.getLocation();
        Location end = caster ? player.getEyeLocation() : recipient.getBoundingBox().getCenter().toLocation(world);
        double[] path = {location.getX(), location.getY(), location.getZ(), end.getX(), end.getY(), end.getZ(), 0, 0, 0};
        int count = BloodRules.arcplasma_bless(caster, caster ? feet.distanceSquared(location) : 0,
                caster ? 0 : end.distanceSquared(location), gift, path);
        var gate1863 = BloodGate.LightShot_bless_gate2.observe(count == 0);
        if (gate1863.probe == 2) gate1863 = gate1863.observe(AirMovementRoute.clear(this, location, new Vector(path[0], path[1], path[2]), path[3]));
        if (gate1863.accept()) return;
        for (int i = 0; i < count; i++) {
            PotionEffectType effect = switch ((int) path[i+6]) {
                case 1 -> PotionEffectType.REGENERATION;
                case 2 -> PotionEffectType.HEALTH_BOOST;
                case 3 -> PotionEffectType.RESISTANCE;
                default -> throw new IllegalStateException("Unknown blessing");
            };
            var gate1864 = BloodGate.LightShot_bless_gate3.observe(LightRecipients.eligible(player, recipient));
            if (gate1864.probe == 2) gate1864 = gate1864.observe(recipient.getWorld() != world);
            if (gate1864.probe == 3) gate1864 = gate1864.observe(allowed(recipient.getLocation()));
            if (gate1864.probe == 4) gate1864 = gate1864.observe(recipient.getLocation().distanceSquared(feet) > path[4]);
            if (gate1864.accept()) return;
            recipient.addPotionEffect(new PotionEffect(effect, potionduration, (int) path[5]));
        }
    }

    private void burst() {
        if (allowed(location)) {
            double[] shell = new double[3 * 40];
            int points = BloodRules.day_burst(aoeRadius, shell, gift);
            double reach = gift[0];
            var world = location.getWorld();
            bless(player, reach);
            for (Entity entity : world.getNearbyEntities(location, reach, reach, reach)) {
                if (entity instanceof LivingEntity living && !living.equals(player)) bless(living, reach);
            }
            if (BloodRules.arcplasma_flare(crystal != null, reach, isRemoved(), flashes.size())) {
                flashes.add(new Flash(reach));
                ExplosionDebris.burst(this, location, SpiritPalette.LIGHT.core);
            }
            double[] angles = new double[points * 2];
            for (int i = 0; i < points; i++) {
                double angle = shell[3*i+2];
                angles[2*i] = Math.cos(angle);
                angles[2*i+1] = Math.sin(angle);
            }
            int count = BloodRules.arcplasma_shell(shell, angles);
            for (int i = 0; i < count; i++) {
                Location point = location.clone().add(shell[3*i], shell[3*i+1], shell[3*i+2]);
                if (!allowed(point)) continue;
                world.spawnParticle(Particle.END_ROD, point, 1, .05, .05, .05, 0);
            }
        }
        if (!isRemoved()) remove();
    }

    // The shot and its collision model end immediately. Only the light travels on.
    private final class Flash {
        private static final int COUNT = BloodTuning.Constant_LightShot_COUNT, FRAMES = BloodTuning.Constant_LightShot_FRAMES;
        private final SpiritShards rays = new SpiritShards(COUNT);
        private final Location impact = location.clone();
        private final double reach;
        private final int[] blocked = new int[COUNT];
        private int frame;
        private double previous;

        private final double[] directions = new double[5 * COUNT];
        private final double[] shape = new double[6 + 9 * COUNT];

        Flash(double reach) {
            this.reach = reach;
            double[] polar = new double[3 * COUNT];
            BloodRules.glow_sphere(1, false, polar);
            for (int i = 0; i < COUNT; i++) {
                double angle = polar[3*i+2];
                directions[5*i] = polar[3*i];
                directions[5*i+1] = polar[3*i+1];
                directions[5*i+2] = Math.cos(angle);
                directions[5*i+3] = -angle;
                directions[5*i+4] = Math.sin(angle);
            }
        }

        boolean advance() {
            int next = BloodRules.arcplasma_flash(frame, FRAMES, reach, previous, directions, blocked, shape);
            var gate1865 = BloodGate.LightShot_advance_gate1.observe(next < 0);
            if (gate1865.probe == 2) gate1865 = gate1865.observe(player.isOnline());
            if (gate1865.probe == 3) gate1865 = gate1865.observe(player.isDead());
            if (gate1865.probe == 4) gate1865 = gate1865.observe(player.getWorld() != impact.getWorld());
            if (gate1865.probe == 5) gate1865 = gate1865.observe(AirMovementRoute.permitted(LightShot.this, impact, new Vector()));
            if (gate1865.accept()) return false;
            frame = next;
            float width = (float) shape[0];
            float length = (float) shape[1];
            for (int i = 0; i < COUNT; i++) {
                if (blocked[i] != 0) continue;
                int k = 6+9*i;
                Location from = impact.clone().add(shape[k], shape[k+1], shape[k+2]);
                Vector sweep = new Vector(shape[k+3], shape[k+4], shape[k+5]);
                if (!AirMovementRoute.clear(LightShot.this, from, sweep, shape[3])) {
                    blocked[i] = 1;
                    rays.hide(i);
                    continue;
                }
                Location at = impact.clone().add(shape[k+6], shape[k+7], shape[k+8]);
                rays.place(i, at, SpiritPalette.LIGHT.segment(i), length, width, width,
                        directions[5*i+3], Math.asin(directions[5*i+1]));
            }
            previous = shape[5];
            return true;
        }
    }

    public static void tickFlashes() {
        for (var flash : List.copyOf(flashes)) {
            if (!flash.advance()) {
                flashes.remove(flash);
                flash.rays.close();
            }
        }
    }

    public static void clearFlashes() {
        for (var flash : flashes) flash.rays.close();
        flashes.clear();
    }

    @Override
    public void remove() {
        if (crystal != null) {
            crystal.close();
            crystal = null;
        }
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
        return "LightShot";
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightShot.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightShot.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightShot.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightShot.isSneakAbility;
    }
}
