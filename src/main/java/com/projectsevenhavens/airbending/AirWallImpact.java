package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** Observes the native movement and wall contact following an air impulse. */
public final class AirWallImpact extends BukkitRunnable {
    private static final Map<UUID, AirWallImpact> ACTIVE = new HashMap<>();
    private record Observation(AirWallImpact impact, Vector velocity) {}
    private static final Map<PlayerVelocityEvent, Observation> OBSERVATIONS = new java.util.IdentityHashMap<>();

    /** A later impulse replaces the attribution of the previous push, even if it causes no wall damage. */
    public static void overwritten(org.bukkit.entity.Entity target) {
        AirWallImpact previous = ACTIVE.get(target.getUniqueId());
        if (previous != null) previous.finish();
    }

    public static void velocityBefore(PlayerVelocityEvent event) {
        AirWallImpact impact = ACTIVE.get(event.getPlayer().getUniqueId());
        if (impact == null) return;
        if (!BloodTuning.Quota_AirWallImpact_OBSERVATIONS.admit(OBSERVATIONS.size())) {
            impact.finish();
            return;
        }
        OBSERVATIONS.put(event, new Observation(impact, event.getVelocity().clone()));
    }

    public static void velocityAfter(PlayerVelocityEvent event) {
        Observation before = OBSERVATIONS.remove(event);
        AirWallImpact impact = ACTIVE.get(event.getPlayer().getUniqueId());
        if (impact == null) return;
        boolean cancelled = event.isCancelled();
        var decision149 = BloodGate.AirWallImpact_velocityAfter_decision1.observe(cancelled);
        if (decision149.probe == 2) decision149 = decision149.observe(before != null);
        if (decision149.probe == 3) decision149 = decision149.observe(before.impact() == impact);
        boolean same = decision149.accept();
        double magnitude = same ? event.getVelocity().lengthSquared() : 0;
        double change = same && Double.isFinite(magnitude) ? before.velocity().distanceSquared(event.getVelocity()) : 0;
        if (!BloodRules.draft_observation(cancelled, same, magnitude, change)) impact.finish();
    }

    public static void clear() {
        for (var impact : java.util.List.copyOf(ACTIVE.values())) impact.finish();
        OBSERVATIONS.clear();
    }

    private final CoreAbility ability;
    private final LivingEntity target;
    private final Vector direction;
    private final int delay;
    private final boolean scheduled;
    private final int duration;
    private final boolean barriers;
    private final double minimum;
    private final double cap;
    private final double rate;
    private Location previous;
    private Vector previousVelocity;
    private double distance;
    private final long started = CoreAbility.getCurrentTick();
    private long observed = started;

    private AirWallImpact(CoreAbility ability, LivingEntity target, Vector velocity, int delay, String config, boolean scheduled) {
        this.ability = ability;
        this.target = target;
        this.direction = horizontal(velocity).normalize();
        this.delay = delay;
        this.scheduled = scheduled;
        var settings = ConfigManager.getConfig();
        boolean sweep = ability.getName().equals("AirSweep");
        int[] defaults = new int[2];
        boolean barrierDefault = BloodRules.finaltalent_wall_profile(sweep, !sweep && returnedGust(ability), defaults);
        int ticks = settings.getInt(config + "WallImpactTicks", defaults[0]);
        this.barriers = settings.getBoolean(config + "WallDamageBarriers", barrierDefault);
        double[] settingsRow = {
            returnedGust(ability) ? Wilds.number(ability, "wall-minimum-distance", BloodTuning.Wilds_AirWallImpact_WallMinimumDistance)
                    : settings.getDouble(config + "WallDamageMinimumDistance", BloodTuning.Read_AirWallImpact_WallDamageMinimumDistance),
            Wilds.number(ability, "wall-damage-cap", defaults[1]),
            Wilds.number(ability, "wall-damage-per-block", BloodTuning.Wilds_AirWallImpact_WallDamagePerBlock)
        };
        duration = BloodRules.draft_wall_settings(ticks, delay, settingsRow);
        minimum = settingsRow[0]; cap = settingsRow[1]; rate = settingsRow[2];
        this.previous = target.getLocation();
        this.previousVelocity = velocity.clone();
    }

    private static boolean returnedGust(CoreAbility ability) {
        var policy = BloodGate.AirWallImpact_returnedGust;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> "SwiftStream".equals(ability.getName());
                case 2 -> "AirSlam".equals(ability.getName());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static class ContactRules {
        static final int[] ROUTE = new int[30];
        static final int START = BloodRules.finaltalent_contact(ROUTE);
    }

    public static boolean allowed(CoreAbility ability, LivingEntity target) {
        Player caster = ability.getPlayer();
        if (caster == null) return false;
        int op = ContactRules.START;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> caster.isOnline();
                case 2 -> caster.isDead();
                case 3 -> target.isValid();
                case 4 -> target.isDead();
                case 5 -> target.getWorld() == caster.getWorld();
                case 6 -> target == caster;
                case 7 -> target.hasMetadata("BendingImmunity");
                case 8 -> target instanceof org.bukkit.entity.ArmorStand stand && stand.isMarker();
                case 9 -> {
                    Location contact = target.getLocation();
                    var world = contact.getWorld();
                    yield GeneralMethods.isRegionProtectedFromBuild(ability, contact)
                            || target.getWorld() != world || caster.getWorld() != world;
                }
                case 10 -> target instanceof Player && target != caster;
                case 11 -> {
                    Player player = (Player) target;
                    boolean online = player.isOnline();
                    var decision150 = BloodGate.AirWallImpact_allowed_decision1.observe(online);
                    if (decision150.probe == 2) decision150 = decision150.observe(caster.canSee(player));
                    boolean visible = decision150.accept();
                    var decision151 = BloodGate.AirWallImpact_allowed_decision2.observe(visible);
                    if (decision151.probe == 2) decision151 = decision151.observe(player.getGameMode() == org.bukkit.GameMode.CREATIVE);
                    boolean creative = decision151.accept();
                    var decision152 = BloodGate.AirWallImpact_allowed_decision3.observe(visible);
                    if (decision152.probe == 2) decision152 = decision152.observe(creative);
                    if (decision152.probe == 3) decision152 = decision152.observe(player.getGameMode() == org.bukkit.GameMode.SPECTATOR);
                    boolean spectator = decision152.accept();
                    yield BloodRules.draft_opponent(online, visible, creative, spectator);
                }
                case 12 -> caster.getWorld().getPVP();
                case 13 -> BendingBoardManager.isTeammate(caster, (Player) target);
                case 14 -> Commands.invincible.contains(target.getName());
                default -> throw new IllegalStateException("Unknown wall contact check");
            };
            op = ContactRules.ROUTE[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    public static boolean opposingProjectile(CoreAbility ability, org.bukkit.entity.Projectile projectile) {
        return projectile.isValid() && !projectile.isDead() && !projectile.hasMetadata("BendingImmunity")
                && projectile.getShooter() != ability.getPlayer()
                && (!(projectile.getShooter() instanceof Player shooter) || allowed(ability, shooter));
    }

    public static void track(CoreAbility ability, LivingEntity target, Vector velocity, int delay) {
        AirWallImpact impact = register(ability, target, velocity, delay, true);
        if (impact != null) impact.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
    }

    /** AirSlam and SwiftStream own their observations until impact, interruption or timeout. */
    public static AirWallImpact observe(CoreAbility ability, LivingEntity target, Vector velocity, int delay) {
        return register(ability, target, velocity, delay, false);
    }

    private static AirWallImpact register(CoreAbility ability, LivingEntity target, Vector velocity, int delay, boolean scheduled) {
        overwritten(target);
        String config = "Abilities.Air." + ability.getName() + ".";
        var settings = ConfigManager.getConfig();
        double[] limits = new double[2];
        if (!settings.getBoolean("Properties.HorizontalCollisionPhysics.Enabled")
                || !Wilds.flag(ability, "wall-damage", BloodTuning.Wilds_AirWallImpact_WallDamage)
                || !BloodRules.finaltalent_launch(ability.getPlayer() == target, ACTIVE.size(), delay,
                        velocity.lengthSquared(), target.isInsideVehicle(), limits)
                || target instanceof Player player && voluntarilyMoving(player)
                || !AirMovementRoute.loaded(target.getLocation())
                || horizontal(velocity).lengthSquared() < limits[0]
                || target.getVelocity().distanceSquared(velocity) > limits[1]
                || !allowed(ability, target) || !scheduled && !GustContact.movable(ability, target)
                || !scheduled && ability.isRemoved()) return null;
        var impact = new AirWallImpact(ability, target, velocity, delay, config, scheduled);
        ACTIVE.put(target.getUniqueId(), impact);
        return impact;
    }

    /** Advance from the owning ability's progress loop, without a separate Bukkit task. */
    public boolean advance() {
        if (ACTIVE.get(target.getUniqueId()) != this) return false;
        var gate248 = BloodGate.AirWallImpact_advance_gate1.observe(ability.isRemoved());
        if (gate248.probe == 2) gate248 = gate248.observe(GustContact.movable(ability, target));
        if (gate248.accept()) {
            finish();
            return false;
        }
        run();
        return ACTIVE.get(target.getUniqueId()) == this;
    }

    @Override
    public void run() {
        long tick = CoreAbility.getCurrentTick();
        int observation = BloodRules.draft_wall_tick(tick, observed, started, duration);
        if (observation == 0) return;
        var gate249 = BloodGate.AirWallImpact_run_gate1.observe(observation < 0);
        if (gate249.probe == 2) gate249 = gate249.observe(ACTIVE.get(target.getUniqueId()) != this);
        if (gate249.probe == 3) gate249 = gate249.observe(ability.getPlayer().isOnline());
        if (gate249.probe == 4) gate249 = gate249.observe(ability.getPlayer().isDead());
        if (gate249.probe == 5) gate249 = gate249.observe(target.isValid());
        if (gate249.probe == 6) gate249 = gate249.observe(target.isInsideVehicle());
        if (gate249.probe == 7) gate249 = gate249.observe(target.getWorld() != previous.getWorld());
        if (gate249.probe == 8) gate249 = gate249.observe(AirMovementRoute.loaded(target.getLocation()));
        if (gate249.probe == 9) gate249 = gate249.observe(allowed(ability, target));
        if (gate249.accept()) {
            finish();
            return;
        }
        if (target instanceof Player player && voluntarilyMoving(player)) {
            finish();
            return;
        }
        Location current = target.getLocation();
        Vector delta = current.toVector().subtract(previous.toVector());
        Vector velocity = target.getVelocity();
        double[] impact = {distance, 0, 0};
        int phase = BloodRules.finaltalent_impact(tick, started, delay, direction.getX(), direction.getZ(),
                delta.getX(), delta.getY(), delta.getZ(), velocity.getX(), velocity.getZ(),
                previousVelocity.getX(), previousVelocity.getY(), previousVelocity.getZ(), minimum, cap, rate, impact);
        if (phase < 0) { finish(); return; }
        distance = impact[0];
        observed = tick;
        int result = BloodRules.draft_wall_resolve(phase, impact[2] != 0 && touchingWall(), impact[1]);
        if (result < 0) {
            finish();
            var effectGate28 = BloodGate.AirWallImpact_run_effect1.observe(result == -2);
            if (effectGate28.probe == 2) effectGate28 = effectGate28.observe(allowed(ability, target));
            if (effectGate28.accept()) DamageHandler.damageEntity(target, impact[1], ability);
            return;
        }
        previous = current;
        if (result == 0) return;
        previousVelocity = target.getVelocity();
        if (result == 2) finish();
    }

    private static boolean voluntarilyMoving(Player player) {
        var gate250 = BloodGate.AirWallImpact_voluntarilyMoving_gate1.observe(player.isFlying());
        if (gate250.probe == 2) gate250 = gate250.observe(player.isGliding());
        if (gate250.probe == 3) gate250 = gate250.observe(player.isSwimming());
        if (gate250.accept()) return true;
        try {
            var input = player.getCurrentInput();
            var decision153 = BloodGate.AirWallImpact_voluntarilyMoving_decision1.observe(input == null);
            if (decision153.probe == 2) decision153 = decision153.observe(input.isForward());
            if (decision153.probe == 3) decision153 = decision153.observe(input.isBackward());
            if (decision153.probe == 4) decision153 = decision153.observe(input.isLeft());
            if (decision153.probe == 5) decision153 = decision153.observe(input.isRight());
            if (decision153.probe == 6) decision153 = decision153.observe(input.isJump());
            return decision153.accept();
        } catch (LinkageError unavailable) {
            return false;
        }
    }

    private boolean touchingWall() {
        var box = target.getBoundingBox();
        double[] bounds = {box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()};
        int[] cells = new int[6];
        if (!BloodRules.sky_probe(true, direction.getX(), direction.getY(), direction.getZ(), bounds, cells)) return false;
        box.resize(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        var world = target.getWorld();
        int[] columns = new int[24*4];
        int used, first = 0;
        do {
            used = BloodRules.draft_columns(first, cells, columns);
            for (int i = 0; i < used; i += 4) {
                if (!world.isChunkLoaded(columns[i+2], columns[i+3])) return false;
                int x = columns[i], z = columns[i+1];
                for (int y = cells[1]; y <= cells[4]; y++) {
                    var gate251 = BloodGate.AirWallImpact_touchingWall_gate1.observe(y < world.getMinHeight());
                    if (gate251.probe == 2) gate251 = gate251.observe(y >= world.getMaxHeight());
                    if (gate251.accept()) return false;
                    var block = world.getBlockAt(x, y, z);
                    var gate252 = BloodGate.AirWallImpact_touchingWall_gate2.observe(barriers);
                    if (gate252.probe == 2) gate252 = gate252.observe(block.getType() == Material.BARRIER);
                    if (gate252.accept()) continue;
                    var gate253 = BloodGate.AirWallImpact_touchingWall_gate3.observe(block.isPassable());
                    if (gate253.probe == 2) gate253 = gate253.observe(block.isLiquid());
                    if (gate253.probe == 3) gate253 = gate253.observe(block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z)));
                    if (gate253.accept()) return true;
                }
            }
            first += used/4;
        } while (used == columns.length);
        return false;
    }

    private static Vector horizontal(Vector value) {
        return value.clone().setY(0);
    }

    public void finish() {
        var effectGate29 = BloodGate.AirWallImpact_finish_effect1.observe(ACTIVE.remove(target.getUniqueId(), this));
        if (effectGate29.probe == 2) effectGate29 = effectGate29.observe(scheduled);
        if (effectGate29.accept()) cancel();
    }
}
