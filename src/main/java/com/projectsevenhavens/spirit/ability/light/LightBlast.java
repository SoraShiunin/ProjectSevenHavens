package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import org.bukkit.GameMode;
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
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

public class LightBlast extends LightAbility {

    //TODO: Add sounds.

    private LivingEntity target;
    private LightBlastType type;
    private final int[] recipientPolicy = new int[21];
    private Location location, origin;
    // The core particles spread by .2 on each axis, with lighter motes beyond.
    private static final double CORE_RADIUS = BloodTuning.Constant_LightBlast_CORE_RADIUS;
    private Vector direction;
    private boolean burst = true, canHeal, controllable;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.SPEED)
    private double initialBlastSpeed;
    @Attribute(Attribute.RADIUS)
    private double blastRadius;
    @Attribute(Attribute.SPEED)
    private double finalBlastSpeed;
    @Attribute(Attribute.RANGE)
    private double range;
    private int potionDuration, potionPower;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private long selectionDuration;

    public enum LightBlastType {
        SHIFT, CLICK
    }

    public LightBlast(Player player, LightBlastType type) {
        super(player);

        var gate1825 = BloodGate.LightBlast_LightBlast_gate1.observe(bPlayer == null);
        if (gate1825.probe == 2) gate1825 = gate1825.observe(bPlayer.canBend(this));
        if (gate1825.probe == 3) gate1825 = gate1825.observe(type == null);
        if (gate1825.accept()) return;
        this.type = type;
        LightBlast active = getAbility(player, LightBlast.class);
        var liveBranch564 = BloodGate.LightBlast_open_branch1.observe(active != null);
        if (liveBranch564.probe == 2) liveBranch564 = liveBranch564.observe(type == LightBlastType.SHIFT);
        if (liveBranch564.accept()) {
            var gate1826 = BloodGate.LightBlast_LightBlast_gate2.observe(active.type != type);
            if (gate1826.probe == 2) gate1826 = gate1826.observe(active.target == null);
            if (gate1826.probe == 3) gate1826 = gate1826.observe(active.canHeal);
            if (gate1826.probe == 4) gate1826 = gate1826.observe(active.selected());
            if (gate1826.probe == 5) gate1826 = gate1826.observe(active.target.equals(GeneralMethods.getTargetedEntity(player, active.range)));
            if (gate1826.accept()) return;
            active.location = player.getLocation().add(0, 1, 0);
            active.canHeal = true;
            return;
        }
        setFields();
        var decision887 = BloodGate.LightBlast_LightBlast_decision1.observe(!BloodRules.lightdrive_blast(range, blastRadius, initialBlastSpeed, finalBlastSpeed, type == LightBlastType.CLICK, recipientPolicy));
        if (decision887.probe == 2) decision887 = decision887.observe(AirMovementRoute.permitted(this, location, new Vector()));
        if (decision887.accept()) return;
        start();
        var effectGate323 = BloodGate.LightBlast_LightBlast_effect1.observe(isStarted());
        if (effectGate323.probe == 2) effectGate323 = effectGate323.observe(isRemoved());
        if (effectGate323.probe == 3) effectGate323 = effectGate323.observe(type == LightBlastType.CLICK);
        if (effectGate323.probe == 4) effectGate323 = effectGate323.observe(cooldown > 0);
        if (effectGate323.accept()) bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightBlast.Cooldown");
        this.controllable = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBlast.Controllable");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.Damage");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.Range");
        this.selectionDuration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightBlast.SelectionDuration");
        this.potionDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightBlast.PotionDuration");
        this.potionPower = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightBlast.PotionPower");
        this.initialBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.FirstBlastSpeed");
        this.blastRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.BlastRadius");
        this.finalBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.SecondBlastSpeed");

        this.direction = player.getLocation().getDirection();
        this.origin = player.getLocation().add(0, 1, 0);
        this.location = origin.clone();

    }

    private boolean validFlight() {
        return BloodRules.light_blast_valid(range, blastRadius, initialBlastSpeed, finalBlastSpeed, type == LightBlastType.CLICK);
    }

    private boolean validTarget(LivingEntity victim) {
        Player other = victim instanceof Player p ? p : null;
        for (int i = 3; i < 17; i++) {
            var effectGate324 = BloodGate.LightBlast_validTarget_effect1.observe(i == 10);
            if (effectGate324.probe == 2) effectGate324 = effectGate324.observe(other == null);
            if (effectGate324.accept()) i = 14;
            int check = recipientPolicy[i];
            if (check == 0) continue;
            boolean result = switch (Math.abs(check)) {
                case 1 -> victim == player;
                case 2 -> victim instanceof ArmorStand;
                case 3 -> victim.isValid();
                case 4 -> victim.isDead();
                case 5 -> victim.getWorld() == origin.getWorld();
                case 6 -> player.getWorld() == origin.getWorld();
                case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation());
                case 8 -> other.isOnline();
                case 9 -> player.canSee(other);
                case 10 -> other.getGameMode() == GameMode.SPECTATOR;
                case 11 -> other.getGameMode() == GameMode.CREATIVE;
                case 12 -> victim.isInvulnerable();
                case 13 -> victim.hasMetadata("BendingImmunity");
                case 14 -> Methods.canTargetOpponent(player, victim, this);
                default -> throw new IllegalStateException("Unknown LightBlast recipient check");
            };
            if (result != (check > 0)) return false;
        }
        return recipientPolicy[0] != 0;
    }

    private boolean selected() {
        var decision888 = BloodGate.LightBlast_selected_decision1.observe(validTarget(target));
        if (decision888.probe == 2) decision888 = decision888.observe(BloodRules.halo_blast_target( player.getLocation().distanceSquared(target.getLocation()), origin.distanceSquared(target.getLocation()), range, canHeal, getRunningTicks(), selectionDuration));
        return decision888.accept();
    }

    @Override
    public void progress() {
        var gate1827 = BloodGate.LightBlast_progress_gate1.observe(player.isOnline());
        if (gate1827.probe == 2) gate1827 = gate1827.observe(player.isDead());
        if (gate1827.probe == 3) gate1827 = gate1827.observe(origin.getWorld() != player.getWorld());
        if (gate1827.probe == 4) gate1827 = gate1827.observe(validFlight());
        if (gate1827.probe == 5) gate1827 = gate1827.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (gate1827.accept()) {
            remove();
            return;
        }
        boolean acquired = target != null;
        var decision889 = BloodGate.LightBlast_progress_decision1.observe(acquired);
        if (decision889.probe == 2) decision889 = decision889.observe(selected());
        boolean inRange = decision889.accept();
        int phase = BloodRules.day_blast_mode(acquired, inRange, canHeal,
                acquired && inRange && canHeal && player.isSneaking(), controllable);
        if (phase < 0) { remove(); return; }
        if (phase >= 2) {
            showSelectedTarget();
            if (phase == 2) return;
            Vector offset = target.getBoundingBox().getCenter().subtract(location.toVector());
            double[] aim = new double[3];
            double distance = BloodRules.halo_blast_seek(offset.getX(), offset.getY(), offset.getZ(), finalBlastSpeed, aim);
            if (distance < 0) healEntity();
            else advance(new Vector(aim[0], aim[1], aim[2]), distance);
            return;
        }
        if (phase == 1) direction = player.getLocation().getDirection();
        advance(direction, initialBlastSpeed);
    }

    private void advance(Vector aim, double speed) {
        double[] flight = new double[5];
        double reach = range;
        int steps = BloodRules.finalribbon_flight(location.getX(), location.getY(), location.getZ(),
                origin.getX(), origin.getY(), origin.getZ(), reach, speed, aim.getX(), aim.getY(), aim.getZ(), flight);
        Vector motion = new Vector(flight[0], flight[1], flight[2]);
        int stop = (int) flight[3];
        for (int step = 0; step < steps; step++) {
            if (range != reach) {
                reach = range;
                stop = step + BloodRules.day_blast_window(location.getX(), location.getY(), location.getZ(),
                        origin.getX(), origin.getY(), origin.getZ(), reach, steps - step, flight);
            }
            Location next = location.clone().add(motion);
            var gate1828 = BloodGate.LightBlast_advance_gate1.observe(step >= stop);
            if (gate1828.probe == 2) gate1828 = gate1828.observe(AirMovementRoute.clear(this, location, motion, flight[4]));
            if (gate1828.probe == 3) gate1828 = gate1828.observe(next.getBlock().isLiquid());
            if (gate1828.probe == 4) gate1828 = gate1828.observe(AirShield.blocksAttack(this, location, next));
            if (gate1828.accept()) { remove(); return; }
            Location previous = location;
            location = next;
            if (canHeal) {
                if (contact(previous, target)) { healEntity(); return; }
            } else if (contactNearby(previous)) return;
        }
        if (canHeal) player.getWorld().spawnParticle(Particle.HEART, location, 1, .1, .1, .1, 0);
        else genericBlast(location, type == LightBlastType.SHIFT);
    }

    private boolean contact(Location previous, LivingEntity victim) {
        var gate1829 = BloodGate.LightBlast_contact_gate1.observe(validTarget(victim));
        if (gate1829.probe == 2) gate1829 = gate1829.observe(ProjectileContact.touches(previous, location, ProjectileContact.radius(blastRadius, CORE_RADIUS), victim.getBoundingBox()));
        if (gate1829.accept()) return false;
        Vector delta = victim.getBoundingBox().getCenter().subtract(location.toVector());
        return AirMovementRoute.clear(this, location, delta, .04);
    }

    private boolean contactNearby(Location previous) {
        boolean hit = false;
        double radius = ProjectileContact.radius(blastRadius, CORE_RADIUS);
        for (Entity entity : ProjectileContact.between(this, previous, location, radius)) {
            if (!(entity instanceof LivingEntity living) || !contact(previous, living)) continue;
            for (int i = 17; i < 20; i++) {
                switch (recipientPolicy[i]) {
                    case 1 -> { target = living; return true; }
                    case 2 -> {
                        hit = true;
                        player.getWorld().spawnParticle(Particle.FIREWORK, living.getLocation().add(0, 1, 0), 10, 0, 0, 0, .2);
                    }
                    case 3 -> DamageHandler.damageEntity(living, damage, this);
                    case 4 -> { if (isRemoved()) return true; }
                }
            }
        }
        var effectGate325 = BloodGate.LightBlast_contactNearby_effect1.observe(hit);
        if (effectGate325.probe == 2) effectGate325 = effectGate325.observe(recipientPolicy[20] == 5);
        if (effectGate325.accept()) remove();
        return hit;
    }

    private void healEntity() {
        var gate1830 = BloodGate.LightBlast_healEntity_gate1.observe(selected());
        if (gate1830.probe == 2) gate1830 = gate1830.observe(contact(location, target));
        if (gate1830.accept()) {
            int[] effect = new int[2];
            BloodRules.day_blast_heal(potionDuration, potionPower, effect);
            target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, effect[0], effect[1], false, true, false));
            if (cooldown > 0) bPlayer.addCooldown(this);
        }
        if (!isRemoved()) remove();
    }

    private void genericBlast(Location location, boolean healing) {
        player.getWorld().spawnParticle(Particle.END_ROD, location, 2, 0.1, 0.1, 0.1, 0);
        player.getWorld().spawnParticle(SpiritPalette.LIGHT.particle, location, 2, 0.2, 0.2, 0.2, 0);

        if (healing)
            player.getWorld().spawnParticle(Particle.HEART, location, 1, 0.2, 0.2, 0.2, 0);

        if (burst) {
            player.getWorld().spawnParticle(Particle.FIREWORK, location, 10, 0, 0, 0, 0.1);
            burst = false;
        }
    }

    private void showSelectedTarget() {
        if (target != null)
            player.getWorld().spawnParticle(Particle.END_ROD, target.getLocation().add(0, 1, 0), 2, 0.5, 1, 0.5, 0);
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBlast.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBlast.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBlast.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBlast.isExplosiveAbility;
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
        return "LightBlast";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isCollidable() {
        var policy = BloodGate.LightBlast_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> type == LightBlastType.CLICK;
                case 2 -> isStarted();
                case 3 -> isRemoved();
                case 4 -> location != null;
                case 5 -> target == null;
                case 6 -> canHeal;
                case 7 -> player.isOnline();
                case 8 -> player.isDead();
                case 9 -> location.getWorld() == player.getWorld();
                case 10 -> validFlight();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? location.clone() : null;
    }

    @Override
    public java.util.List<Location> getLocations() {
        Location shot = getLocation();
        return shot == null ? java.util.List.of() : java.util.List.of(shot);
    }
}
