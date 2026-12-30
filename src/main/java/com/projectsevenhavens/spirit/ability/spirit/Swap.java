package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.GeneralMethods;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;

/** A single paid cast owns up to three independently traveling portals. */
public class Swap extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Swap.";
    private static final double PORTAL_RADIUS = BloodTuning.Constant_Swap_PORTAL_RADIUS;
    private final List<Portal> shots = new ArrayList<>(3);
    private final World world;
    private final int limit;
    private final double[] portal = new double[8];
    private int launched;
    private long next;
    private boolean cooling;
    private boolean closing;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public static void punch(Player player) {
        Swap volley = aiming(player);
        if (volley == null) new Swap(player);
        else if (BloodGate.Swap_sneakEdge.observe(player.isSneaking()).accept()) volley.fire();
    }

    private static Swap aiming(Player player) {
        for (Swap cast : getAbilities(player, Swap.class)) {
            var liveBranch605 = BloodGate.Swap_aiming_branch1.observe(cast.cooling);
            if (liveBranch605.probe == 2) liveBranch605 = liveBranch605.observe(cast.isRemoved());
            if (liveBranch605.accept()) return cast;
        }
        return null;
    }

    public Swap(Player player) {
        super(player);
        world = player.getWorld();
        limit = BloodRules.drain_volley(player.isSneaking(), PORTAL_RADIUS, portal);
        var gate2046 = BloodGate.Swap_Swap_gate1.observe(bPlayer == null);
        if (gate2046.probe == 2) gate2046 = gate2046.observe(aiming(player) != null);
        if (gate2046.probe == 3) gate2046 = gate2046.observe(bPlayer.canBend(this));
        if (gate2046.accept()) return;
        var config = SpiritModule.getConfig();
        cooldown = BloodRules.statechange_cooldown(config.getLong(PATH + "Cooldown", BloodTuning.Read_Swap_Cooldown), true);
        range = config.getDouble(PATH + "Range", BloodTuning.Read_Swap_Range);
        radius = config.getDouble(PATH + "Radius", BloodTuning.Read_Swap_Radius);
        speed = config.getDouble(PATH + "Speed", BloodTuning.Read_Swap_Speed);
        if (!beginSelection(false)) return;
        var gate2047 = BloodGate.Swap_Swap_gate2.observe(selectedAtOrigin(world));
        if (gate2047.probe == 2) gate2047 = gate2047.observe(canLaunch());
        if (gate2047.probe == 3) gate2047 = gate2047.observe(Stamina.spend(this, false));
        if (gate2047.accept()) {
            remove();
            return;
        }
        launch();
    }

    private boolean canLaunch() {
        var decision963 = BloodGate.Swap_canLaunch_decision1.observe(BloodRules.ghosts_flight(speed, range, radius, true));
        if (decision963.probe == 2) decision963 = decision963.observe(player.isOnline());
        if (decision963.probe == 3) decision963 = decision963.observe(player.isDead());
        if (decision963.probe == 4) decision963 = decision963.observe(player.getWorld() == world);
        if (decision963.probe == 5) decision963 = decision963.observe(bPlayer.canBend(this));
        if (decision963.probe == 6) decision963 = decision963.observe(SpiritRelocation.allowed(this, player.getEyeLocation()));
        if (decision963.probe == 7) decision963 = decision963.observe(isRemoved());
        return decision963.accept();
    }

    private boolean stillBound() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        return getName().equalsIgnoreCase((saved == null ? bPlayer.getAbilities() : saved).get(inputSlot()));
    }

    private void fire() {
        long age = getRunningTicks();
        var effectGate382 = BloodGate.Swap_fire_effect1.observe(BloodRules.primal_swap_fire(cooling, launched, limit, age, next));
        if (effectGate382.probe == 2) effectGate382 = effectGate382.observe(stillBound());
        if (effectGate382.probe == 3) effectGate382 = effectGate382.observe(canLaunch());
        if (effectGate382.accept()) launch();
    }

    private void launch() {
        shots.add(new Portal(GeneralMethods.getBendingEye(player)));
        long[] clocks = new long[2];
        boolean last = BloodRules.statechange_launch(getRunningTicks(), launched, limit, clocks);
        next = clocks[0];
        launched = (int) clocks[1];
        world.playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, .5F);
        if (last) cool();
    }

    private void cool() {
        var gate2048 = BloodGate.Swap_cool_gate1.observe(cooling);
        if (gate2048.probe == 2) gate2048 = gate2048.observe(launched == 0);
        if (gate2048.accept()) return;
        cooling = true;
        bPlayer.addCooldown(this);
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        Swap volley = aiming(player);
        var effectGate383 = BloodGate.Swap_bindingChanged_effect1.observe(volley != null);
        if (effectGate383.probe == 2) effectGate383 = effectGate383.observe(volley.inputSlot() == slot);
        if (effectGate383.probe == 3) effectGate383 = effectGate383.observe("Swap".equalsIgnoreCase(replacement));
        if (effectGate383.accept()) volley.cool();
    }

    @Override public void progress() {
        var gate2049 = BloodGate.Swap_progress_gate1.observe(player.getWorld() != world);
        if (gate2049.probe == 2) gate2049 = gate2049.observe(player.isOnline());
        if (gate2049.probe == 3) gate2049 = gate2049.observe(player.isDead());
        if (gate2049.probe == 4) gate2049 = gate2049.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate2049.accept()) {
            remove();
            return;
        }
        for (var shot : List.copyOf(shots)) {
            if (isRemoved()) return;
            if (!shot.advance()) shots.remove(shot);
        }
        long age = getRunningTicks();
        int action = BloodRules.statechange_volley(age, cooling, launched, shots.size(), age <= (long) portal[7] && stillBound());
        if (action > 0) {
            cool();
            action = BloodRules.statechange_volley(age, cooling, launched, shots.size(), true);
        }
        if (action < 0) remove();
    }

    private final class Portal {
        final Location origin;
        final double[] basis = new double[9];

        Location point;
        double traveled;

        Portal(Location origin) {
            this.origin = origin;
            this.point = origin.clone();
            Vector aim = origin.getDirection();
            basis[0] = aim.getX();
            basis[1] = aim.getY();
            basis[2] = aim.getZ();
            if (!BloodRules.statechange_frame(basis)) throw new IllegalStateException("Invalid portal frame");
        }

        boolean advance() {
            double[] delta = new double[4];
            int order = BloodRules.statechange_motion(speed, range, traveled, basis, delta);
            if (order == 0) return false;
            double step = delta[3];
            Vector motion = new Vector(delta[0], delta[1], delta[2]);
            Location destination = point.clone().add(motion);
            for (; order != 0; order >>>= 4) {
                boolean pass = switch (order & 15) {
                    case BloodRules.STATECHANGE_OP_DESTINATION -> SpiritRelocation.allowed(Swap.this, destination);
                    case BloodRules.STATECHANGE_OP_PATH -> AirMovementRoute.clear(Swap.this, point, motion, portal[0]);
                    case BloodRules.STATECHANGE_OP_AIR -> !AirShield.blocksAttack(Swap.this, point, destination);
                    case BloodRules.STATECHANGE_OP_FIRE -> !FireShield.isWithinShield(destination, player);
                    case BloodRules.STATECHANGE_OP_SHELTER -> !Shelter.blocksAttack(Swap.this, destination);
                    default -> false;
                };
                if (!pass) return false;
            }
            var target = contact(destination, step);
            if (!BloodRules.drain_portal(traveled, step, target != null, delta)) {
                Location impact = target.getBoundingBox().getCenter().toLocation(world);
                switch (SpiritRelocation.swap(Swap.this, target)) {
                    case SWAPPED -> {
                        if (SpiritRelocation.allowed(Swap.this, origin)) world.spawnParticle(Particle.ENCHANTED_HIT, origin, 5, .08, .08, .08, 0);
                        world.spawnParticle(Particle.ENCHANTED_HIT, impact, 5, .08, .08, .08, 0);
                        world.playSound(impact, Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, 2F);
                    }
                    case INTERRUPTED -> player.sendMessage(UiColors.NEGATIVE + "The swap was interrupted and one participant could not return.");
                    case DENIED -> { }
                }
                return false;
            }
            traveled = delta[3];
            point = destination;
            ring(portal[3], portal[4], Particle.REVERSE_PORTAL);
            ring(portal[5], portal[6], SpiritPalette.SPIRIT.particle);
            return true;
        }

        private LivingEntity contact(Location destination, double step) {
            double reach = ProjectileContact.radius(radius, PORTAL_RADIUS);
            for (var entity : ProjectileContact.between(Swap.this, point, destination, reach)) {
                if (!(entity instanceof LivingEntity candidate)) continue;
                var liveBranch606 = BloodGate.Swap_contact_branch1.observe(candidate == player);
                if (liveBranch606.probe == 2) liveBranch606 = liveBranch606.observe(SpiritRelocation.opponent(Swap.this, candidate));
                if (liveBranch606.accept()) continue;
                var offset = candidate.getBoundingBox().getCenter().subtract(point.toVector());
                double[] projection = {basis[0], basis[1], basis[2]};
                BloodRules.ghosts_contact(offset.getX(), offset.getY(), offset.getZ(), step, projection);
                var projected = new Vector(projection[0], projection[1], projection[2]);
                if (AirMovementRoute.clear(Swap.this, point.clone().add(projected), offset.subtract(projected), portal[1])) return candidate;
            }
            return null;
        }

        private void ring(double phase, double size, Particle particle) {
            double[] angles = new double[12], trig = new double[24], offsets = new double[36];
            int count = BloodRules.statechange_angles(getRunningTicks(), phase, angles);
            for (int i = 0; i < count; i++) {
                trig[2*i] = Math.cos(angles[i]);
                trig[2*i+1] = Math.sin(angles[i]);
            }
            int used = BloodRules.statechange_ring(size, basis, trig, offsets);
            for (int i = 0; i < used; i += 3) {
                Vector offset = new Vector(offsets[i], offsets[i+1], offsets[i+2]);
                var at = point.clone().add(offset);
                var effectGate384 = BloodGate.Swap_ring_effect1.observe(SpiritRelocation.allowed(Swap.this, at));
                if (effectGate384.probe == 2) effectGate384 = effectGate384.observe(AirMovementRoute.clear(Swap.this, point, offset, portal[2]));
                if (effectGate384.accept())
                    world.spawnParticle(particle, at, 1, 0, 0, 0, 0);
            }
        }
    }

    @Override public void handleCollision(Collision collision) {
        var gate2050 = BloodGate.Swap_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate2050.probe == 2) gate2050 = gate2050.observe(closing);
        if (gate2050.probe == 3) gate2050 = gate2050.observe(isRemoved());
        if (gate2050.accept()) return;
        Location contact = collision.getLocationFirst();
        if (contact == null) {
            super.handleCollision(collision);
            return;
        }
        // The collision manager reports one portal's exact position, even for a three-shot cast.
        boolean same = contact.getWorld() == world;
        double[] distances = new double[same ? shots.size() : 0];
        for (int i = 0; i < distances.length; ++i) distances[i] = shots.get(i).point.distanceSquared(contact);
        int hit = BloodRules.statechange_impact(same, distances);
        if (hit < 0) return;
        shots.remove(hit);
        if (BloodRules.statechange_volley(getRunningTicks(), cooling, launched, shots.size(), true) < 0) remove();
    }

    @Override public void remove() {
        var gate2051 = BloodGate.Swap_remove_gate1.observe(isRemoved());
        if (gate2051.probe == 2) gate2051 = gate2051.observe(closing);
        if (gate2051.accept()) return;
        closing = true;
        cool();
        shots.clear();
        super.remove();
    }

    @Override public Location getLocation() { return shots == null || shots.isEmpty() ? null : shots.getFirst().point.clone(); }
    @Override public List<Location> getLocations() { return shots == null ? List.of() : shots.stream().map(shot -> shot.point.clone()).toList(); }
    @Override public double getCollisionRadius() { return Math.clamp(radius, BloodTuning.Rule_Swap_Bounds_radius_Min, BloodTuning.Rule_Swap_Bounds_radius_Max); }
    @Override public String getName() { return "Swap"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Swap.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Swap.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Swap.isIgniteAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Swap.isSneakAbility; }
}
