package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.ProjectileVisual;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class DarkBlast extends DarkAbility {

    //TODO: Add sounds.

    private LivingEntity target;
    private DarkBlastType type;
    private Location blast, location, origin;
    private Vector direction, vector;
    private ProjectileVisual core;
    private final double[] trajectory = new double[6];

    private boolean advanceShot(Vector heading, double speed, Location goal) {
        boolean homing = goal != null;
        if (!BloodRules.dark_blast(homing, speed, heading.getX(), heading.getY(), heading.getZ(),
                location.getX(), location.getY(), location.getZ(), homing ? goal.getX() : 0,
                homing ? goal.getY() : 0, homing ? goal.getZ() : 0, trajectory)) return false;
        heading.setX(trajectory[0]).setY(trajectory[1]).setZ(trajectory[2]);
        location.setX(trajectory[3]);
        location.setY(trajectory[4]);
        location.setZ(trajectory[5]);
        this.blast = location;
        return true;
    }
    // The orbiting fragments of the dark core reach half a block from its center.
    private static final double CORE_RADIUS = BloodTuning.Constant_DarkBlast_CORE_RADIUS;

    private boolean burst = true, canDamage, controllable, hasReached, homingLaunched;
    @Attribute(Attribute.RADIUS)
    private double blastRadius;
    @Attribute(Attribute.DAMAGE)
    private double damage, finalBlastSpeed, initialBlastSpeed;
    @Attribute(Attribute.RANGE)
    private double range;
    private int potionDuration, potionPower;
    private final int[] poison = new int[2];
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    private long selectionDuration, lifetime;

    public enum DarkBlastType {
        SHIFT, CLICK
    }

    public DarkBlast(Player player, DarkBlastType type) {
        super(player);

        var gate1677 = BloodGate.DarkBlast_DarkBlast_gate1.observe(bPlayer == null);
        if (gate1677.probe == 2) gate1677 = gate1677.observe(bPlayer.canBend(this));
        if (gate1677.accept()) return;

        if (type != null) this.type = type;

        if (hasAbility(player, DarkBlast.class)) {
            DarkBlast oldDarkBlast = getAbility(player, DarkBlast.class);
            if (oldDarkBlast.target != null) {
                // Makes sure the player is looking at their target.
                Entity targetEntity = GeneralMethods.getTargetedEntity(player, oldDarkBlast.range);
                var gate1678 = BloodGate.DarkBlast_DarkBlast_gate2.observe(targetEntity == null);
                if (gate1678.probe == 2) gate1678 = gate1678.observe(targetEntity.equals(oldDarkBlast.target));
                if (gate1678.accept()) return;

                oldDarkBlast.location = player.getLocation().add(0, 1, 0);
                oldDarkBlast.canDamage = true;
            }
        } else {
            setFields();
            lifetime = BloodRules.finalmalady_blast_setup(range, blastRadius, initialBlastSpeed);
            if (lifetime < 0) return;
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
                SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBlast.BlockDisplays", BloodTuning.Read_Spirits_DarkSpirit_DarkBlast_BlockDisplays));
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
        var gate1679 = BloodGate.DarkBlast_progress_gate1.observe(player.isDead());
        if (gate1679.probe == 2) gate1679 = gate1679.observe(player.isOnline());
        if (gate1679.probe == 3) gate1679 = gate1679.observe(location.getWorld() != player.getWorld());
        if (gate1679.probe == 4) gate1679 = gate1679.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1679.probe == 5) gate1679 = gate1679.observe(getRunningTicks() > lifetime);
        if (gate1679.probe == 6) gate1679 = gate1679.observe(target != null);
        if (gate1679.probe == 7) gate1679 = gate1679.observe(DarkInputs.opponent(this, target));
        if (gate1679.probe == 8) gate1679 = gate1679.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1679.accept()) {
            remove();
            return;
        }

        int phase = BloodRules.demon_blast(type == DarkBlastType.CLICK, type == DarkBlastType.SHIFT,
                target != null, canDamage, getRunningTicks(), selectionDuration,
                type == DarkBlastType.SHIFT && target != null ? player.getLocation().distance(target.getLocation()) : 0, range, controllable);
        if (phase < 0) { remove(); return; }
        if ((phase & 4) != 0) direction = player.getLocation().getDirection();
        if ((phase & 3) == 1) shootDamagingBlast();
        else if ((phase & 3) == 2) shootSelectionBlast();

        if (isRemoved()) return;
        showSelectedTarget();

        shootHomingBlast();
    }

    private void shootDamagingBlast() { firstShot(false); }
    private void shootSelectionBlast() { firstShot(true); }

    private void firstShot(boolean select) {
        Location previous = location.clone();
        if (!advanceShot(direction, initialBlastSpeed, null)) { remove(); return; }

        double[] contact = new double[2];
        var decision846 = BloodGate.DarkBlast_firstShot_decision1.observe(BloodRules.finalmalady_contact(origin.distance(blast), range, blastRadius, CORE_RADIUS, contact));
        if (decision846.probe == 2) decision846 = decision846.observe(blocked(previous, blast));
        if (decision846.probe == 3) decision846 = decision846.observe(isRemoved());
        if (decision846.accept()) {
            remove();
            return;
        }

        for (Entity candidate : ProjectileContact.between(this, previous, blast, contact[1])) {
            if (!(candidate instanceof LivingEntity living) || !DarkInputs.opponent(this, living)) continue;
            Location hit = contactPoint(previous, living, contact[1]);
            if (hit == null) continue;
            if (!clear(previous, hit)) { remove(); return; }
            Location end = blast;
            location = blast = hit;
            if (select) {
                this.target = living;
                break;
            }
            boolean damaged = DamageHandler.damageEntityConfirmed(living, damage, this);
            if (isRemoved()) return;
            if (!damaged) {
                location = blast = end;
                continue;
            }
            genericBlast(hit, false);
            player.getWorld().spawnParticle(Particle.DRAGON_BREATH, living.getLocation().add(0, 1, 0), 10, 0, 0, 0,0,  0.2f);
            remove();
            return;
        }
        if (target == null && !clear(previous, blast)) { remove(); return; }
        genericBlast(blast, select);
        var effectGate291 = BloodGate.DarkBlast_firstShot_effect1.observe(select);
        if (effectGate291.probe == 2) effectGate291 = effectGate291.observe(target != null);
        if (effectGate291.accept()) retireCore();
        else {
            var liveBranch544 = BloodGate.DarkBlast_firstShot_branch1.observe(core != null);
            if (liveBranch544.probe == 2) liveBranch544 = liveBranch544.observe(isRemoved());
            if (liveBranch544.accept()) core.move(blast, direction);
        }
    }

    // Test both the core's path up to entry and the short gap to the real body.
    // This lets a visible edge connect without reaching through a narrow wall.
    private Location contactPoint(Location previous, LivingEntity victim, double radius) {
        var box = victim.getBoundingBox();
        double d2 = ProjectileContact.entryDistanceSquared(previous, blast, radius, box);
        Vector step = blast.toVector().subtract(previous.toVector());
        double[] offset = new double[3];
        if (BloodRules.knife_contact(step.getX(), step.getY(), step.getZ(), d2, offset) < 0) return null;
        Location point = previous.clone().add(offset[0], offset[1], offset[2]);
        if (!BloodRules.halo_lumen_ray(point.getX(), point.getY(), point.getZ(), box.getMinX(),
                box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(),
                Double.POSITIVE_INFINITY, offset)) return null;
        return clear(point, point.clone().add(offset[0], offset[1], offset[2])) ? point : null;
    }

    private boolean clear(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        return AirMovementRoute.clear(this, from, delta, 0)
                && BlockSource.clearAim(from, length == 0 ? delta : delta.normalize(), length, null)
                && !to.getBlock().isLiquid() && !isRemoved();
    }

    private boolean blocked(Location previous, Location point) {
        var policy = BloodGate.DarkBlast_blocked;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> !point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
                case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, point);
                case 3 -> AirShield.blocksAttack(this, previous, point);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void shootHomingBlast() {
        int stage = BloodRules.demon_homing(canDamage, hasReached, homingLaunched, potionDuration, potionPower, poison);
        if (stage == 0) return;
        if (stage != 3) {
            Location previous = location.clone();
            if (!advanceShot(vector, finalBlastSpeed, target.getEyeLocation())) { remove(); return; }
            var gate1680 = BloodGate.DarkBlast_shootHomingBlast_gate1.observe(stage == 1);
            if (gate1680.probe == 2) gate1680 = gate1680.observe(isRemoved());
            if (gate1680.accept()) {
                core = createCore();
                if (core != null) core.launch(this, vector);
                if (isRemoved()) return;
            }
            homingLaunched = true;

            double[] contact = new double[2];
            var decision847 = BloodGate.DarkBlast_shootHomingBlast_decision1.observe(BloodRules.finalmalady_contact(player.getLocation().distance(target.getLocation()), range, blastRadius, CORE_RADIUS, contact));
            if (decision847.probe == 2) decision847 = decision847.observe(origin.distance(target.getLocation()) > contact[0]);
            if (decision847.probe == 3) decision847 = decision847.observe(blocked(previous, blast));
            if (decision847.probe == 4) decision847 = decision847.observe(isRemoved());
            if (decision847.probe == 5) decision847 = decision847.observe(player.isSneaking());
            if (decision847.accept()) {
                remove();
                return;
            }

            Location hit = contactPoint(previous, target, contact[1]);
            hasReached = hit != null;
            if (hasReached) location = blast = hit;
            if (!clear(previous, blast)) { remove(); return; }
            player.getWorld().spawnParticle(Particle.WITCH, location, 2, 0.1, 0.1, 0.1, 0);
            if (hasReached) retireCore();
            else {
                var liveBranch545 = BloodGate.DarkBlast_shootHomingBlast_branch1.observe(core != null);
                if (liveBranch545.probe == 2) liveBranch545 = liveBranch545.observe(isRemoved());
                if (liveBranch545.accept()) core.move(blast, vector);
            }
        } else {
            this.infectEntity(target);
        }
    }

    private void infectEntity(Entity entity) {
        var gate1681 = BloodGate.DarkBlast_infectEntity_gate1.observe(entity instanceof LivingEntity);
        if (gate1681.probe == 2) gate1681 = gate1681.observe(entity instanceof ArmorStand);
        if (gate1681.accept()) {
            LivingEntity livingEntity = (LivingEntity)entity;
            livingEntity.addPotionEffect(new PotionEffect(PotionEffectType.POISON,
                    poison[0], poison[1], false, true, false));
            remove();
        }
    }

    private void genericBlast(Location location, boolean healing) {
        player.getWorld().spawnParticle(Particle.BLOCK_CRUMBLE, location, 10, 0.1, 0.1, 0.1, 1,
                org.bukkit.Material.OBSIDIAN.createBlockData());
        player.getWorld().spawnParticle(Particle.SMOKE, location, 2, 0.2, 0.2, 0.2, 0);
        if (healing) player.getWorld().spawnParticle(Particle.WITCH, location, 2, 0.2, 0.2, 0.2, 0);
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
        return com.projectsevenhavens.util.BloodCatalog.DarkBlast.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkBlast.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkBlast.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkBlast.isExplosiveAbility;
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
        var policy = BloodGate.DarkBlast_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> blast != null;
                case 4 -> hasReached;
                case 5 -> type == DarkBlastType.CLICK;
                case 6 -> homingLaunched;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? blast.clone() : null;
    }
}
