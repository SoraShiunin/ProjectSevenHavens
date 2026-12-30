package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.spirit.SpiritModule;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkDash;
import com.projectsevenhavens.spirit.ability.dark.DarkSoar;
import com.projectsevenhavens.spirit.ability.light.LightDash;
import com.projectsevenhavens.spirit.ability.light.LightSoar;
import com.projectsevenhavens.spirit.ability.spirit.Agility2;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.Float;
import com.projectsevenhavens.spirit.ability.spirit.Float2;
import com.projectsevenhavens.spirit.ability.spirit.Soar;

public class Methods {

    public static boolean canTargetOpponent(Player caster, LivingEntity target,
            com.projectsevenhavens.ability.CoreAbility ability) {
        var gate2140 = BloodGate.Methods_canTargetOpponent_gate1.observe(target == caster);
        if (gate2140.probe == 2) gate2140 = gate2140.observe(target.isValid());
        if (gate2140.probe == 3) gate2140 = gate2140.observe(target.isDead());
        if (gate2140.probe == 4) gate2140 = gate2140.observe(target.getWorld() != caster.getWorld());
        if (gate2140.probe == 5) gate2140 = gate2140.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation()));
        if (gate2140.accept()) return false;
        boolean teammate = BendingBoardManager.isTeammate(caster, target);
        Player other = target instanceof Player p ? p : null;
        return BloodRules.spirits_opponent(teammate, other != null, other != null && other.isOnline(),
                other != null && caster.canSee(other), other != null && other.getGameMode() == org.bukkit.GameMode.CREATIVE,
                other != null && other.getGameMode() == org.bukkit.GameMode.SPECTATOR, other != null && caster.getWorld().getPVP(),
                other != null && com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
    }

    /** Contact rules shared by hostile channels and summoned creatures. */
    public static boolean canHarm(CoreAbility source, LivingEntity target) {
        Player player = source.getPlayer();
        if (player == null || target == null || target == player || !target.isValid() || target.isDead()
                || target.getWorld() != player.getWorld() || target instanceof org.bukkit.entity.ArmorStand
                || target.isInvulnerable() || target.hasMetadata("BendingImmunity") || !player.canSee(target)
                || target instanceof Player other && (!other.isOnline() || other.getGameMode() == org.bukkit.GameMode.CREATIVE
                    || other.getGameMode() == org.bukkit.GameMode.SPECTATOR)
                || target instanceof org.bukkit.entity.Tameable tame && tame.getOwner() != null
                    && player.getUniqueId().equals(tame.getOwner().getUniqueId())) return false;
        var decision992 = BloodGate.Methods_canHarm_decision1.observe(SpiritRelocation.allowed(source, target.getLocation()));
        if (decision992.probe == 2) decision992 = decision992.observe(SpiritRelocation.allowed(source, target.getBoundingBox().getCenter().toLocation(player.getWorld())));
        if (decision992.probe == 3) decision992 = decision992.observe(canTargetOpponent(player, target, source));
        return decision992.accept();
    }

    private static final List<Class<? extends SpiritAbility>> AGILITY_MOVES = List.of(
            Dash.class, Soar.class, Agility2.class, LightDash.class, LightSoar.class, DarkDash.class, DarkSoar.class);
    private static final Set<UUID> startingAgility = new HashSet<>();

    public static boolean agilityReserves(Player player, boolean releasingSneak) {
        if (player == null) return false;
        if (CoreAbility.hasAbility(player, Dash.class)) return true;
        var decision993 = BloodGate.Methods_agilityReserves_decision1.observe(releasingSneak);
        if (decision993.probe == 2) decision993 = decision993.observe(CoreAbility.hasAbility(player, Soar.class));
        if (decision993.probe == 3) decision993 = decision993.observe(CoreAbility.hasAbility(player, LightSoar.class));
        if (decision993.probe == 4) decision993 = decision993.observe(CoreAbility.hasAbility(player, DarkSoar.class));
        if (decision993.probe == 5) decision993 = decision993.observe(CoreAbility.hasAbility(player, Agility2.class));
        return decision993.accept();
    }

    public static void releaseSoar(Player player) {
        for (var type : List.of(Soar.class, LightSoar.class, DarkSoar.class, Agility2.class)) {
            var active = CoreAbility.getAbility(player, type);
            if (active != null && (!(active instanceof Agility2 alternate) || alternate.consumesSustainedStamina()))
                active.remove();
        }
    }

    public static void neutralSlotChanged(Player player, int newSlot) {
        if (player.getInventory().getHeldItemSlot() == newSlot) return;
        var dash = CoreAbility.getAbility(player, Dash.class);
        if (dash != null) dash.remove();
        var soar = CoreAbility.getAbility(player, Soar.class);
        if (soar != null) soar.remove();
    }

    private static final List<Class<? extends SpiritAbility>> FLOAT_MOVES = List.of(Float.class, Float2.class);
    private static final Set<UUID> startingFloat = new HashSet<>();

    public static boolean startAgility(SpiritAbility motion) {
        return startMotion(motion, AGILITY_MOVES, startingAgility, true);
    }

    public static boolean startFloat(SpiritAbility motion) {
        return startMotion(motion, FLOAT_MOVES, startingFloat, false);
    }

    // Each family has 256 owner slots. Float and Float2 can share one, while agility is exclusive.
    private static boolean startMotion(SpiritAbility motion, List<Class<? extends SpiritAbility>> family,
            Set<UUID> starting, boolean exclusive) {
        UUID owner = motion.getPlayer().getUniqueId();
        if (starting.contains(owner)) return false;
        var owners = new HashSet<>(starting);
        boolean sameCast = false;
        for (var type : family) {
            for (var active : CoreAbility.getAbilities(type)) {
                UUID id = active.getPlayer().getUniqueId();
                var effectGate403 = BloodGate.Methods_startMotion_effect1.observe(owner.equals(id));
                if (effectGate403.probe == 2) effectGate403 = effectGate403.observe(type == motion.getClass());
                if (effectGate403.accept()) sameCast = true;
                owners.add(id);
            }
        }
        if (!BloodRules.spirits_motion(exclusive, sameCast, owners.contains(owner), owners.size())) return false;
        starting.add(owner);
        try {
            motion.start();
            var decision994 = BloodGate.Methods_startMotion_decision1.observe(motion.isStarted());
            if (decision994.probe == 2) decision994 = decision994.observe(motion.isRemoved());
            return decision994.accept();
        } finally {
            starting.remove(owner);
        }
    }

    public static void agilityTrail(Player player, CoreAbility ability, int count) {
        agilityTrail(player.getLocation(), ability, getSpiritType(player), count, .5);
    }

    public static void alternateSoarTrail(Player player, SpiritAbility ability) {
        double[] trail = new double[2];
        int count = BloodRules.finalselfward_soar(ability.getRunningTicks(), trail);
        if (count != 0) {
            agilityTrail(player.getLocation().add(0, trail[0], 0), ability, ability.getElement(), count, trail[1]);
        }
    }

    private static Particle aura(Element element) {
        if (element == SpiritElement.DARK) return Particle.WITCH;
        var gate2141 = BloodGate.Methods_aura_gate1.observe(element == SpiritElement.LIGHT);
        if (gate2141.probe == 2) gate2141 = gate2141.observe(element == SpiritElement.PRIMAL);
        if (gate2141.accept()) return Particle.ENCHANT;
        return Particle.ENCHANTED_HIT;
    }

    private static void agilityTrail(Location at, CoreAbility ability, Element element, int count, double radius) {
        at.getWorld().spawnParticle(aura(element), at, count, radius, radius, radius, 0);
        Particle trail = SpiritPalette.particleFor(element);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.3999632297 + ability.getRunningTicks() * .1;
            Location point = at.clone().add(Math.cos(angle) * radius, (i % 3 - 1) * radius * .6, Math.sin(angle) * radius);
            if (!com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(ability, point))
                point.getWorld().spawnParticle(trail, point, 1, 0, 0, 0, 0);
        }
    }

    public static boolean blink(Player player, CoreAbility ability, double range) {
        double[] path = new double[258];
        int rows = BloodRules.finalselfward_blink(range, path);
        var gate2142 = BloodGate.Methods_blink_gate1.observe(rows < 0);
        if (gate2142.probe == 2) gate2142 = gate2142.observe(player.isInsideVehicle());
        if (gate2142.probe == 3) gate2142 = gate2142.observe(player.getPassengers().isEmpty());
        if (gate2142.accept()) return false;
        Location start = GeneralMethods.getBendingPosition(player);
        Location destination = null;
        Vector direction = start.getDirection();
        Location feet = start.clone().add(0, path[224], 0), eye = player.getEyeLocation();
        // Try the same half-block destinations as the cast, walking each intervening segment only once.
        for (int row = 0; row < rows; row++) {
            int base = row * 7;
            double d = path[base];
            Vector segment = direction.clone().multiply(path[226 + row]);
            var gate2143 = BloodGate.Methods_blink_gate2.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(ability, feet, segment, path[225]));
            if (gate2143.probe == 2) gate2143 = gate2143.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(ability, eye, segment, path[225]));
            if (gate2143.accept()) break;
            int samples = (int) path[base + 1];
            for (int step = 1; step <= samples; step++) {
                double offset = path[base + 1 + step];
                var point = start.clone().add(direction.clone().multiply(offset));
                if (!SpiritRelocation.canOccupy(ability, player, point)) {
                    return destination != null && player.teleport(destination);
                }
            }
            feet.add(segment);
            eye.add(segment);
            destination = start.clone().add(direction.clone().multiply(d));
        }
        return destination != null && player.teleport(destination);
    }

    public static void spawnParticle(Particle particle, Location location, int count) {
        spawnParticle(particle, location, count, 0, 0, 0);
    }

    public static void spawnParticle(Particle particle, Location location, int count, double offsetX, double offsetY, double offsetZ) {
        spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, 0);
    }

    public static void spawnParticle(Particle particle, Location location, int count, double offsetX, double offsetY, double offsetZ, double extra) {
        spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, null);
    }

    public static <T> void spawnParticle(Particle particle, Location location, int count, double offsetX, double offsetY, double offsetZ, double extra, T data) {
        // Keep the visibility range used by ProjectSevenHavens's former ParticleEffect helper.
        location.getWorld().spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, data, true);
    }

    /**
     * Used to move a location in a certain direction.
     *
     * @param direction The direction in which to move.
     * @param point The starting point from which the location moves.
     * @param speed The speed of the point.
     * @return The new location.
     */
    public static Location advanceLocationToDirection(Vector direction, Location point, double speed) {
        point.add(direction.multiply(speed).normalize().clone());
        return point;
    }

    /**
     * Moves a location from one point to another.
     *
     * @param vector The vector used to move the points.
     * @param from The starting point.
     * @param to The end point.
     * @param speed The speed of the point.
     * @return The new location.
     */
    public static Location advanceLocationToPoint(Vector vector, Location from, Location to, double speed) {
        vector.add(to.toVector()).subtract(from.toVector()).multiply(speed).normalize();
        from.add(vector.clone().multiply(speed));
        return from;
    }

    /**
     * A general animation to display when making a
     * Spirit/Player invisible.
     *
     * @param player The player being vanished.
     */
    public static void animateVanish(Player player) {
        Location location = player.getLocation().add(0, 1, 0);
        player.getWorld().spawnParticle(Particle.DRAGON_BREATH, location, 20, 0, 0, 0, 0, 0.09f);
        player.getWorld().spawnParticle(Particle.PORTAL, location, 30, 0, 0, 0, 2);
        playSpiritParticles(player, location, 0.5, 0.5, 0.5, 0, 5);
    }

    /**
     * Used to create some polygon at a location.
     *
     * @param location Center point for the polygon.
     * @param points How many vertices the polygon will have.
     * @param radius The radius the polygon will have.
     * @param height The height from location.
     * @param particle The type of particle that spawns at each point.
     */
    public static void createPolygon(Location location, int points, double radius, double height, Particle particle) {
        for (int i = 0; i < points; i++) {
            double angle = 360.0 / points * i;
            angle = Math.toRadians(angle);
            double x = radius * Math.cos(angle);
            double z = radius * Math.sin(angle);
            location.add(x, height, z);
            location.getWorld().spawnParticle(particle, location, 1, 0, 0, 0, 0);
            location.subtract(x, height, z);
        }
    }

    /**
     * Gets the type of spirit a player may be.
     *
     * @param player The player being tested.
     * @return The type of spirit they are, null if they aren't a spirit.
     */
    public static SpiritElement getSpiritType(Player player) {
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

        if (bPlayer == null) return null;

        return switch (BloodRules.spirits_alignment(bPlayer.hasElement(SpiritElement.LIGHT),
                bPlayer.hasElement(SpiritElement.DARK), bPlayer.hasElement(SpiritElement.NEUTRAL),
                bPlayer.hasElement(SpiritElement.PRIMAL))) {
            case 1 -> SpiritElement.LIGHT;
            case 2 -> SpiritElement.DARK;
            case 3 -> SpiritElement.NEUTRAL;
            case 4 -> SpiritElement.PRIMAL;
            default -> null;
        };
    }

    /**
     * Plays particles based on SpiritType.
     *
     * @param spiritType The type of particles to display.
     * @param location The location where the particles will spawn.
     * @param x The off-set of the X axis.
     * @param y The off-set of the Y axis.
     * @param z The off-set of the Z axis.
     * @param speed The particle speed.
     * @param amount The amount of particles to display.
     */
    public static void playSpiritParticles(SpiritElement spiritType, Location location, double x, double y, double z, double speed, int amount) {
        var world = location.getWorld();
        world.spawnParticle(aura(spiritType), location, amount, x, y, z, speed);
        world.spawnParticle(SpiritPalette.particleFor(spiritType), location, amount, x, y, z, speed);
    }

    /**
     * Used to play particles based on the type of Spirit a
     * player is.
     *
     * @param player The player being tested.
     * @param location The location of the particles.
     * @param x The off-set of the X axis.
     * @param y The off-set of the Y axis.
     * @param z The off-set of the Z axis.
     * @param speed The particle speed.
     * @param amount The amount of particles to display.
     */
    public static void playSpiritParticles(Player player, Location location, double x, double y, double z, double speed, int amount) {
        SpiritElement spiritType = getSpiritType(player);
        if (spiritType == null) return;
        playSpiritParticles(spiritType, location, x, y, z, speed, amount);
    }

    /**
     * Sets the velocity of a player.
     *
     * @param target The target being manipulated.
     * @param speed The speed of the player.
     * @return The players new velocity.
     */
    public static Vector setVelocity(LivingEntity target, float speed) {
        Location location = target.getLocation();
        return location.getDirection().normalize().multiply(speed);
    }

    /**
     * Sets the velocity of a player with a height
     * addition.
     *
     * @param target The target being manipulated.
     * @param speed The speed of the player.
     * @param height The height of the player.
     * @return The players new velocity.
     */
    public static Vector setVelocity(LivingEntity target, float speed, double height) {
        Vector direction = setVelocity(target, speed);
        direction.setY(height);
        return direction;
    }

    /**
     * Checks if the player is the avatar. This is a hotfix so players with both
     * a spirit element and a light/dark spirit element don't appear as the avatar
     * because they "have more than one element"
     * @param player The player to check
     * @return True if they are the avatar
     */
    public static boolean isAvatar(BendingPlayer player) {
        boolean permission = player.getPlayer().hasPermission("bending.avatar");
        var elements = player.getElements();
        return BloodRules.spirits_avatar(permission, elements.size(), elements.contains(SpiritElement.NEUTRAL),
                player.hasElement(SpiritElement.LIGHT), player.hasElement(SpiritElement.DARK));
    }

    /**
     * Display Particles at specific Location, uses ParticleAdapter for Version Compatiblity
     * @param location Location to spawn the particle
     * @param amount how many of the particle to spaw
     * @param offsetX random offset on the x axis
     * @param offsetY random offset on the y axis
     * @param offsetZ random offset on the z axis
     * @param extra extra data to affect the particle, usually affects speed or does nothing
     */
    public static void displaySpellInstantParticle(Location location, int amount, double offsetX, double offsetY, double offsetZ, double extra) {
        SpiritModule.getParticleAdapter().displaySpellInstantParticle(location, amount, offsetX, offsetY, offsetZ, extra);
    }

}
