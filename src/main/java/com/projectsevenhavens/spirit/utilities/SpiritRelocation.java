package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

/** Short-range Spirit movement. Only inspect already-loaded blocks. */
public final class SpiritRelocation {
    private static final Set<UUID> MOVING = new HashSet<>();
    private SpiritRelocation() {}

    public static boolean allowed(CoreAbility ability, Location point) {
        var world = point.getWorld();
        var decision1019 = BloodGate.SpiritRelocation_allowed_decision1.observe(world != null);
        if (decision1019.probe == 2) decision1019 = decision1019.observe(ability.getPlayer() != null);
        if (decision1019.probe == 3) decision1019 = decision1019.observe(world == ability.getPlayer().getWorld());
        if (decision1019.probe == 4) decision1019 = decision1019.observe(Double.isFinite(point.getX()));
        if (decision1019.probe == 5) decision1019 = decision1019.observe(Double.isFinite(point.getY()));
        if (decision1019.probe == 6) decision1019 = decision1019.observe(Double.isFinite(point.getZ()));
        if (decision1019.probe == 7) decision1019 = decision1019.observe(point.getBlockY() >= world.getMinHeight());
        if (decision1019.probe == 8) decision1019 = decision1019.observe(point.getBlockY() < world.getMaxHeight());
        if (decision1019.probe == 9) decision1019 = decision1019.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
        if (decision1019.probe == 10) decision1019 = decision1019.observe(world.getWorldBorder().isInside(point));
        if (decision1019.probe == 11) decision1019 = decision1019.observe(GeneralMethods.isRegionProtectedFromBuild(ability, point));
        return decision1019.accept();
    }

    private static boolean unmounted(LivingEntity entity) {
        return entity != null && entity.isValid() && !entity.isDead() && !entity.isInsideVehicle()
                && entity.getPassengers().isEmpty() && !entity.hasMetadata("NPC")
                && (!(entity instanceof Player player) || player.isOnline() && (player.getGameMode() == GameMode.SURVIVAL
                    || player.getGameMode() == GameMode.ADVENTURE));
    }

    public static boolean opponent(CoreAbility ability, LivingEntity target) {
        Player player = ability.getPlayer();
        if (!unmounted(target) || target == player || target.getWorld() != player.getWorld()
                || target instanceof ArmorStand || target.isInvulnerable() || target.isInvisible()
                || !player.canSee(target) || target.hasMetadata("BendingImmunity") || target.hasMetadata("BendingMovementImmunity")
                || target instanceof Player other && PrimalConnectionLease.controlsCaster(other)
                || target instanceof Tameable tame && tame.getOwner() != null
                    && player.getUniqueId().equals(tame.getOwner().getUniqueId())) return false;
        var decision1020 = BloodGate.SpiritRelocation_opponent_decision1.observe(allowed(ability, target.getLocation()));
        if (decision1020.probe == 2) decision1020 = decision1020.observe(Methods.canTargetOpponent(player, target, ability));
        return decision1020.accept();
    }

    public static boolean canOccupy(CoreAbility ability, LivingEntity entity, Location destination) {
        return site(ability, entity, destination, null);
    }

    private static boolean site(CoreAbility ability, LivingEntity entity, Location destination, LivingEntity other) {
        var world = destination.getWorld();
        var gate2165 = BloodGate.SpiritRelocation_site_gate1.observe(world != entity.getWorld());
        if (gate2165.probe == 2) gate2165 = gate2165.observe(allowed(ability, destination));
        if (gate2165.accept()) return false;
        var bounds = entity.getBoundingBox().shift(destination.toVector().subtract(entity.getLocation().toVector()));
        int[] span = new int[7];
        if (!BloodRules.tether_scan(bounds.getMinY(), bounds.getMaxY(), bounds.getWidthX(), bounds.getWidthZ(),
                world.getMinHeight(), world.getMaxHeight(), span)) return false;
        // A fence or wall can extend into the cell above. Test precise local collision shapes.
        if (!BloodRules.drain_footprint(bounds.getMinX(), bounds.getMaxX(), bounds.getMinZ(),
                bounds.getMaxZ(), bounds.getMaxY(), span)) return false;
        int bottom = span[0];
        for (int x = span[2]; x < span[3]; x++) {
            for (int z = span[4]; z < span[5]; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = span[1]; y < span[6]; y++) {
                    var block = world.getBlockAt(x, y, z);
                    if (block.getCollisionShape().overlaps(bounds.clone().shift(-x, -y, -z))) return false;
                    if (y < bottom) continue;
                    if (!allowed(ability, new Location(world, x + .5, y + .5, z + .5))) return false;
                    Material type = block.getType();
                    var gate2166 = BloodGate.SpiritRelocation_site_gate2.observe(type == Material.LAVA);
                    if (gate2166.probe == 2) gate2166 = gate2166.observe(type == Material.FIRE);
                    if (gate2166.probe == 3) gate2166 = gate2166.observe(type == Material.SOUL_FIRE);
                    if (gate2166.probe == 4) gate2166 = gate2166.observe(type == Material.POWDER_SNOW);
                    if (gate2166.probe == 5) gate2166 = gate2166.observe(type == Material.SWEET_BERRY_BUSH);
                    if (gate2166.accept()) return false;
                }
            }
        }
        if (other == null) return true;
        return world.getNearbyEntities(bounds, candidate -> candidate != entity && candidate != other
                && candidate instanceof LivingEntity && candidate.isValid() && !candidate.isDead()).isEmpty();
    }

    public enum Result { SWAPPED, DENIED, INTERRUPTED }

    private record Endpoint(LivingEntity body, Location from) {
        Endpoint(LivingEntity body) { this(body, body.getLocation()); }

        boolean at(Location position) {
            var policy = BloodGate.SpiritRelocation_at;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> unmounted(body);
                    case 2 -> body.getWorld() == position.getWorld();
                    case 3 -> body.getLocation().distanceSquared(position) < .0025;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean move(Location destination) {
            Location to = destination.clone();
            to.setYaw(from.getYaw());
            to.setPitch(from.getPitch());
            var decision1021 = BloodGate.SpiritRelocation_move_decision1.observe(body.teleport(to, TeleportCause.PLUGIN));
            if (decision1021.probe == 2) decision1021 = decision1021.observe(at(destination));
            return decision1021.accept();
        }

        boolean restore(CoreAbility ability, Endpoint other) {
            // Never pull back an entity redirected elsewhere by an independent teleport.
            var policy = BloodGate.SpiritRelocation_restore;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> at(from);
                    case 2 -> at(other.from);
                    case 3 -> site(ability, body, from, other.body);
                    case 4 -> at(other.from) && move(from);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
    }

    public static Result swap(CoreAbility ability, LivingEntity target) {
        Player owner = ability.getPlayer();
        var gate2167 = BloodGate.SpiritRelocation_swap_gate1.observe(unmounted(owner));
        if (gate2167.probe == 2) gate2167 = gate2167.observe(opponent(ability, target));
        if (gate2167.probe == 3) gate2167 = gate2167.observe(MOVING.contains(owner.getUniqueId()));
        if (gate2167.probe == 4) gate2167 = gate2167.observe(MOVING.contains(target.getUniqueId()));
        if (gate2167.accept()) return Result.DENIED;
        Endpoint first = new Endpoint(owner), second = new Endpoint(target);
        if (first.from.getWorld() != second.from.getWorld()) return Result.DENIED;
        int phase = BloodRules.spirits_swap(0, true, first.from.distanceSquared(second.from));
        if (phase < 0) return Result.DENIED;
        MOVING.add(owner.getUniqueId());
        MOVING.add(target.getUniqueId());
        try {
            int[] checks = new int[9];
            while (phase > 0) {
                int count = BloodRules.drain_swap(phase, checks);
                if (count == 0) throw new IllegalStateException("Unknown swap phase " + phase);
                boolean accepted = true;
                for (int i = 0; i < count && accepted; i++) {
                    accepted = switch (checks[i]) {
                        case 1 -> site(ability, owner, second.from, target);
                        case 2 -> site(ability, target, first.from, owner);
                        case 3 -> first.at(first.from);
                        case 4 -> second.at(second.from);
                        case 5 -> !ability.isRemoved();
                        case 6 -> second.move(first.from);
                        case 7 -> opponent(ability, target);
                        case 8 -> first.move(second.from);
                        case 9 -> second.at(first.from);
                        case 10 -> first.restore(ability, second);
                        case 11 -> second.restore(ability, first);
                        case 12 -> first.at(second.from);
                        default -> throw new IllegalStateException("Unknown swap check " + checks[i]);
                    };
                }
                phase = BloodRules.spirits_swap(phase, accepted, 0);
            }
            return phase == 0 ? Result.SWAPPED : phase == -1 ? Result.DENIED : Result.INTERRUPTED;
        } finally {
            MOVING.remove(owner.getUniqueId());
            MOVING.remove(target.getUniqueId());
        }
    }
}
