package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.spirit.SpiritModule;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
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
        if (target == caster || !target.isValid() || target.isDead() || target.getWorld() != caster.getWorld()
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation())) return false;
        if (BendingBoardManager.isTeammate(caster, target)) return false;
        if (!(target instanceof Player other)) return true;
        return other.isOnline() && caster.canSee(other) && other.getGameMode() != org.bukkit.GameMode.CREATIVE
                && other.getGameMode() != org.bukkit.GameMode.SPECTATOR && caster.getWorld().getPVP()
                && !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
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
        return SpiritRelocation.allowed(source, target.getLocation())
                && SpiritRelocation.allowed(source, target.getBoundingBox().getCenter().toLocation(player.getWorld()))
                && canTargetOpponent(player, target, source);
    }

    private static final List<Class<? extends SpiritAbility>> AGILITY_MOVES = List.of(
            Dash.class, Soar.class, Agility2.class, LightDash.class, LightSoar.class, DarkDash.class, DarkSoar.class);
    private static final Set<UUID> startingAgility = new HashSet<>();

    public static boolean agilityReserves(Player player, boolean releasingSneak) {
        if (player == null) return false;
        if (CoreAbility.hasAbility(player, Dash.class)) return true;
        return !releasingSneak && (CoreAbility.hasAbility(player, Soar.class)
                || CoreAbility.hasAbility(player, LightSoar.class) || CoreAbility.hasAbility(player, DarkSoar.class)
                || CoreAbility.hasAbility(player, Agility2.class));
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
        for (var type : family) {
            for (var active : CoreAbility.getAbilities(type)) {
                UUID id = active.getPlayer().getUniqueId();
                if (owner.equals(id) && (exclusive || type == motion.getClass())) return false;
                owners.add(id);
            }
        }
        if (owners.size() >= 256 && !owners.contains(owner)) return false;
        starting.add(owner);
        try {
            motion.start();
            return motion.isStarted() && !motion.isRemoved();
        } finally {
            starting.remove(owner);
        }
    }

    public static void agilityTrail(Player player, CoreAbility ability, int count) {
        agilityTrail(player.getLocation(), ability, getSpiritType(player), count, .5);
    }

    public static void alternateSoarTrail(Player player, SpiritAbility ability) {
        if (ability.getRunningTicks() % 2 == 0) {
            agilityTrail(player.getLocation().add(0, .7, 0), ability, ability.getElement(), 3, .2);
        }
    }

    private static void agilityTrail(Location at, CoreAbility ability, Element element, int count, double radius) {
        Particle kind = element == SpiritElement.DARK ? Particle.WITCH :
                element == SpiritElement.LIGHT || element == SpiritElement.PRIMAL ? Particle.ENCHANT : Particle.ENCHANTED_HIT;
        int color = element == SpiritElement.DARK || element == SpiritElement.PRIMAL ? 0x4f00cf :
                element == SpiritElement.LIGHT ? 0xfffa63 : 0x408fff;
        at.getWorld().spawnParticle(kind, at, count, radius, radius, radius, 0);
        var dust = new DustOptions(org.bukkit.Color.fromRGB(color), 2f);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.3999632297 + ability.getRunningTicks() * .1;
            Location point = at.clone().add(Math.cos(angle) * radius, (i % 3 - 1) * radius * .6, Math.sin(angle) * radius);
            if (!com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(ability, point))
                point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
        }
    }

    public static boolean blink(Player player, CoreAbility ability, double range) {
        if (!Double.isFinite(range) || player.isInsideVehicle() || !player.getPassengers().isEmpty()) return false;
        Location start = GeneralMethods.getBendingPosition(player);
        Location destination = null;
        Vector direction = start.getDirection();
        double maximum = Math.min(range, 16);
        Location feet = start.clone().add(0, .35, 0), eye = player.getEyeLocation();
        double traveled = 0;
        // Try the same half-block destinations as the cast, walking each intervening segment only once.
        for (double d = maximum - Math.floor((maximum - .5) / .5) * .5; d <= maximum + 1e-8; d += .5) {
            Vector segment = direction.clone().multiply(d - traveled);
            if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(ability, feet, segment, .35)
                    || !com.projectsevenhavens.airbending.AirMovementRoute.clear(ability, eye, segment, .35)) break;
            int samples = Math.max(1, (int) Math.ceil((d - traveled) / .2));
            for (int step = 1; step <= samples; step++) {
                double offset = traveled + (d - traveled) * step / samples;
                var point = start.clone().add(direction.clone().multiply(offset));
                if (!SpiritRelocation.canOccupy(ability, player, point)) {
                    return destination != null && player.teleport(destination);
                }
            }
            feet.add(segment);
            eye.add(segment);
            traveled = d;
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

        if (bPlayer.hasElement(SpiritElement.LIGHT) && bPlayer.hasElement(SpiritElement.DARK)) {
            return SpiritElement.NEUTRAL;
        } else if (bPlayer.hasElement(SpiritElement.LIGHT)) {
            return SpiritElement.LIGHT;
        } else if (bPlayer.hasElement(SpiritElement.DARK)) {
            return SpiritElement.DARK;
        } else if (bPlayer.hasElement(SpiritElement.NEUTRAL)) {
            return SpiritElement.NEUTRAL;
        } else if (bPlayer.hasElement(SpiritElement.PRIMAL)) {
            return SpiritElement.PRIMAL;
        } else {
            return null;
        }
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
        /*DustOptions teal = new DustOptions(Color.fromRGB(0, 176, 180), 1),
                white = new DustOptions(Color.fromRGB(255, 255,255), 1),
                black = new DustOptions(Color.fromRGB(0, 0, 0), 1);*/

        if (spiritType == SpiritElement.NEUTRAL) {
            location.getWorld().spawnParticle(Particle.ENCHANTED_HIT, location, amount, x, y, z, speed);
        } else if (spiritType == SpiritElement.DARK) {
            location.getWorld().spawnParticle(Particle.WITCH, location, amount, x, y, z, speed);
        } else if (spiritType == SpiritElement.LIGHT) {
            location.getWorld().spawnParticle(Particle.ENCHANT, location, amount, x, y, z, speed);
        }	else if (spiritType == SpiritElement.PRIMAL) {
            location.getWorld().spawnParticle(Particle.ENCHANT, location, amount, x, y, z, speed);
        }
        location.getWorld().spawnParticle(Particle.DUST, location, amount, x, y, z, speed, new DustOptions(spiritType.getDustColor(), 2));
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
        if (player.getPlayer().hasPermission("bending.avatar")) return true;
        if (player.getElements().size() > 1) {
            List<Element> clonedElements = new ArrayList<>(player.getElements());
            clonedElements.remove(SpiritElement.NEUTRAL);

            //People with both shouldnt return true
            if (clonedElements.size() == 2 && player.hasElement(SpiritElement.DARK)
                    && player.hasElement(SpiritElement.LIGHT)) return false;

            return clonedElements.size() > 1;
        }
        return false;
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
