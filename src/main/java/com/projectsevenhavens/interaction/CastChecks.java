package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.MovementHandler;

/** Main-thread guards shared by the new multi-stage casts. */
public final class CastChecks {
    private CastChecks() {}

    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();

    /** Start events may call the same ability recursively before it is in the instance registry. */
    public static void open(CoreAbility cast, Runnable attempt) {
        Player player = cast.getPlayer();
        var gate1551 = BloodGate.CastChecks_open_gate1.observe(player == null);
        if (gate1551.probe == 2) gate1551 = gate1551.observe(cast.getBendingPlayer() == null);
        if (gate1551.accept()) return;
        boolean registered = CoreAbility.hasAbility(player, cast.getClass());
        if (!BloodRules.responses_open(registered, registered ? 0 : CoreAbility.getAbilities(cast.getClass()).size())) return;
        Opening key = new Opening(player.getUniqueId(), cast.getClass());
        if (!OPENING.add(key)) return;
        try {
            var effectGate270 = BloodGate.CastChecks_open_effect1.observe(cast.getBendingPlayer().canBend(cast));
            if (effectGate270.probe == 2) effectGate270 = effectGate270.observe(cast.isRemoved());
            if (effectGate270.accept()) attempt.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(key);
        }
    }

    /** Pay only once the real source or target has been validated after AbilityStartEvent. */
    public static boolean pay(CoreAbility cast) {
        return castActions(cast, BloodRules.responses_cast(true, false));
    }

    private static boolean castActions(CoreAbility cast, int actions) {
        while (actions != 0) {
            boolean passed = switch (actions & 15) {
                case BloodRules.RESPONSES_OP_ACTIVE -> active(cast);
                case BloodRules.RESPONSES_OP_BEND -> cast.getBendingPlayer().canBend(cast);
                case BloodRules.RESPONSES_OP_SPEND -> Stamina.spend(cast, false);
                case BloodRules.RESPONSES_OP_NOTIFY -> { ChatUtil.castStarted(cast); yield true; }
                case BloodRules.RESPONSES_OP_BOUND -> cast.getBendingPlayer().canBendIgnoreCooldowns(cast);
                case BloodRules.RESPONSES_OP_UNBOUND -> cast.getBendingPlayer().canBendIgnoreBindsCooldowns(cast);
                default -> throw new IllegalStateException("Unknown cast guard");
            };
            if (!passed) return false;
            actions >>>= 4;
        }
        return true;
    }

    public static boolean active(CoreAbility cast) {
        Player player = cast.getPlayer();
        var decision796 = BloodGate.CastChecks_active_decision1.observe(cast.isStarted());
        if (decision796.probe == 2) decision796 = decision796.observe(cast.isRemoved());
        if (decision796.probe == 3) decision796 = decision796.observe(player != null);
        if (decision796.probe == 4) decision796 = decision796.observe(player.isOnline());
        if (decision796.probe == 5) decision796 = decision796.observe(player.isDead());
        if (decision796.probe == 6) decision796 = decision796.observe(BendingPlayer.getBendingPlayer(player) == cast.getBendingPlayer());
        return decision796.accept();
    }

    /** Saved binds keep their ownership across temporary hotbar overlays. Slots are one-based here. */
    public static boolean bound(CoreAbility cast, int slot) {
        if (!active(cast)) return false;
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(cast.getPlayer());
        return cast.getName().equalsIgnoreCase((saved != null ? saved : cast.getBendingPlayer().getAbilities()).get(slot));
    }

    public static boolean maintain(CoreAbility cast, boolean requireBind) {
        return castActions(cast, BloodRules.responses_cast(false, requireBind));
    }

    public static int ticks(String key, int fallbackMillis, int cap) {
        long millis = CoreAbility.getConfig().getLong(key, fallbackMillis);
        if (cap < 1) throw new IllegalArgumentException("1 > " + cap * 50L);
        return BloodRules.react_duration(millis, cap);
    }

    public static double number(String key, double fallback, double min, double max) {
        double value = CoreAbility.getConfig().getDouble(key, fallback);
        var effectGate271 = BloodGate.CastChecks_number_effect1.observe(Double.isFinite(value));
        if (effectGate271.probe == 2) effectGate271 = effectGate271.observe(Double.isNaN(min));
        if (effectGate271.probe == 3) effectGate271 = effectGate271.observe(Double.isNaN(max));
        if (effectGate271.probe == 4) effectGate271 = effectGate271.observe(Double.compare(min, max) > 0);
        if (effectGate271.accept())
            throw new IllegalArgumentException("Invalid range");
        return BloodRules.responses_setting(value, fallback, min, max);
    }

    public static boolean permitted(CoreAbility cast, Location at) {
        var policy = BloodGate.CastChecks_permitted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cast.isRemoved();
                case 2 -> cast.getPlayer() != null;
                case 3 -> at != null;
                case 4 -> at.isWorldLoaded();
                case 5 -> Double.isFinite(at.getX());
                case 6 -> Double.isFinite(at.getY());
                case 7 -> Double.isFinite(at.getZ());
                case 8 -> at.getWorld() == cast.getPlayer().getWorld();
                case 9 -> BlockSource.loaded(at);
                case 10 -> RegionProtection.isRegionProtected(cast, at);
                case 11 -> cast.isRemoved();
                case 12 -> at.isWorldLoaded() && cast.getPlayer().getWorld() == at.getWorld();
                case 13 -> BlockSource.loaded(at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean enemy(CoreAbility cast, LivingEntity target) {
        var policy = BloodGate.CastChecks_enemy;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cast.isRemoved();
                case 2 -> GeneralMethods.canContact(cast, target);
                case 3 -> target != cast.getPlayer();
                case 4 -> target.isInvulnerable();
                case 5 -> AirWallImpact.allowed(cast, target);
                case 6 -> BendingBoardManager.isTeammate(cast.getPlayer(), target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static Vector horizontal(Player player) {
        Location eye = GeneralMethods.getBendingEye(player);
        eye.setPitch(0);
        return eye.getDirection().normalize();
    }

    /** Check every chunk corner and affected player's build rights before applying a movement event. */
    public static boolean canMove(CoreAbility cast, Entity target, Vector velocity) {
        var decision797 = BloodGate.CastChecks_canMove_decision1.observe(cast.isRemoved());
        if (decision797.probe == 2) decision797 = decision797.observe(target.isValid());
        if (decision797.probe == 3) decision797 = decision797.observe(target.isDead());
        if (decision797.probe == 4) decision797 = decision797.observe(target.isInsideVehicle());
        if (decision797.probe == 5) decision797 = decision797.observe(target.hasMetadata("BendingMovementImmunity"));
        if (decision797.probe == 6) decision797 = decision797.observe(MovementHandler.isStopped(target));
        if (decision797.probe == 7) decision797 = decision797.observe(BloodRules.responses_impulse(velocity.getX(), velocity.getY(), velocity.getZ()));
        if (decision797.probe == 8) decision797 = decision797.observe(AirMovementRoute.permitsImpulse(cast, target, velocity));
        if (decision797.accept()) return false;
        var box = target.getBoundingBox();
        double[] shifts = new double[25 * 3];
        int samples = BloodRules.react_body(box.getWidthX(), box.getWidthZ(), box.getHeight(),
                velocity.getX(), velocity.getY(), velocity.getZ(), shifts);
        if (samples == 0) return false;
        int[] cells = new int[4 + 32 * 4];
        for (int i = 0; i < samples * 3; i += 3) {
            BoundingBox next = box.clone().shift(shifts[i], shifts[i+1], shifts[i+2]).expand(-.0001);
            if (!clearCells(cast, target, next, null, cells)) return false;
        }
        var decision798 = BloodGate.CastChecks_canMove_decision2.observe(cast.isRemoved());
        if (decision798.probe == 2) decision798 = decision798.observe(target.getWorld() == cast.getPlayer().getWorld());
        return decision798.accept();
    }

    public static boolean clearBody(CoreAbility cast, Entity target, BoundingBox box, Predicate<Block> ignore) {
        return clearCells(cast, target, box, ignore, new int[4 + 32 * 4]);
    }

    private static boolean clearCells(CoreAbility cast, Entity target, BoundingBox box, Predicate<Block> ignore, int[] cells) {
        var world = target.getWorld();
        cells[0] = 0;
        while (cells[0] >= 0) {
            int end = BloodRules.responses_cells(Location.locToBlock(box.getMinX()), Location.locToBlock(box.getMinY()),
                    Location.locToBlock(box.getMinZ()), Location.locToBlock(box.getMaxX()), Location.locToBlock(box.getMaxY()),
                    Location.locToBlock(box.getMaxZ()), world.getMinHeight(), cells);
            if (end < 0) throw new IllegalStateException("Invalid movement sweep");
            if (end == 0) break;
            for (int i = 4; i < end; i += 4) {
                int x = cells[i], y = cells[i+1], z = cells[i+2];
                Location at = new Location(world, x + .5, y + .5, z + .5);
                if (!BlockSource.loaded(at)) return false;
                if (cells[i+3] != 0 && (!permitted(cast, at) || target instanceof Player other && other != cast.getPlayer()
                        && RegionProtection.isRegionProtected(other, at, cast))) return false;
                Block block = at.getBlock();
                var gate1552 = BloodGate.CastChecks_clearCells_gate1.observe(block.isPassable());
                if (gate1552.probe == 2) gate1552 = gate1552.observe(ignore != null);
                if (gate1552.probe == 3) gate1552 = gate1552.observe(ignore.test(block));
                if (gate1552.accept()) continue;
                for (BoundingBox part : block.getCollisionShape().getBoundingBoxes())
                    if (part.clone().shift(x, y, z).overlaps(box)) return false;
            }
        }
        return true;
    }

    public static boolean move(CoreAbility cast, Entity target, Vector velocity) {
        var policy = BloodGate.CastChecks_move;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> GeneralMethods.canContact(cast, target);
                case 2 -> directedMove(cast, target, velocity);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean moveSelf(CoreAbility cast, Vector velocity) {
        return directedMove(cast, cast.getPlayer(), velocity);
    }

    static boolean stationary(Location before, Location after, boolean motion) {
        return BloodRules.responses_stationary(before.getX(), before.getY(), before.getZ(),
                after.getX(), after.getY(), after.getZ(), motion);
    }

    private static boolean directedMove(CoreAbility cast, Entity target, Vector velocity) {
        Location before = target.getLocation();
        return canMove(cast, target, velocity) && GeneralMethods.tryDirectMotion(cast, target, velocity,
                (actual, adjusted) -> actual == target && active(cast) && before.getWorld() == target.getWorld()
                        && stationary(before, target.getLocation(), true) && canMove(cast, target, adjusted));
    }
}
