package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.util.Vector;

/** Charged primal rift with a short-lived, damageable terror and owner-attributed attacks. */
public final class CallingRift2 extends PrimalAbility {
    private static final String PATH = "Abilities.Spirits.Primal.CallingRift2.";
    private long cooldown;
    private double range, spawnOffset;
    private final double[] reach = new double[5];
    private int duration, charge;
    private long opened = -1;
    private final int[] limits = new int[1];
    private boolean large;
    private Location origin;
    private Mob terror;
    private final SpiritSummons.Portal portal = new SpiritSummons.Portal();

    public CallingRift2(Player player, boolean large) {
        super(player);
        var gate1959 = BloodGate.CallingRift2_CallingRift2_gate1.observe(bPlayer == null);
        if (gate1959.probe == 2) gate1959 = gate1959.observe(bPlayer.canBend(this));
        if (gate1959.accept()) return;
        this.large = large;
        var cfg = SpiritModule.getConfig();
        long recovery = cfg.getLong(PATH + "Cooldown", BloodTuning.Read_CallingRift2_Cooldown);
        int[] ticks = {cfg.getInt(PATH + "DurationTicks", BloodTuning.Read_CallingRift2_DurationTicks),
                cfg.getInt(PATH + "PortalChargeTicks", BloodTuning.Read_CallingRift2_PortalChargeTicks)};
        reach[0] = cfg.getDouble(PATH + "Range", BloodTuning.Read_CallingRift2_Range);
        cooldown = BloodRules.finalsentinel_rift(recovery, ticks, reach);
        duration = ticks[0];
        charge = ticks[1];
        range = reach[0];
        if (reach[4] == 0) return;
        double configured = cfg.getDouble(PATH + "HealthCost", BloodTuning.Read_CallingRift2_HealthCost);
        var gate1960 = BloodGate.CallingRift2_CallingRift2_gate2.observe(Double.isFinite(configured));
        if (gate1960.probe == 2) gate1960 = gate1960.observe(configured < 0);
        if (gate1960.probe == 3) gate1960 = gate1960.observe(canPay(configured));
        if (gate1960.accept()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        origin = player.getLocation();
        var aim = eye.getDirection();
        double[] coords = {aim.getX(), aim.getY(), aim.getZ()};
        spawnOffset = BloodRules.statechange_origin(origin.getX(), origin.getY(), origin.getZ(), coords);
        origin.setX(coords[0]);
        origin.setY(coords[1]);
        origin.setZ(coords[2]);
        var gate1961 = BloodGate.CallingRift2_CallingRift2_gate3.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1961.probe == 2) gate1961 = gate1961.observe(allowed(origin));
        if (gate1961.probe == 3) gate1961 = gate1961.observe(origin.getBlock().isPassable());
        if (gate1961.probe == 4) gate1961 = gate1961.observe(origin.getBlock().isLiquid());
        if (gate1961.probe == 5) gate1961 = gate1961.observe(clear(eye, origin));
        if (gate1961.accept()) return;
        Location spawn = origin.clone().add(spawnOffset, 0, 0);
        if (!spawnSpace(spawn)) return;
        if (!SpiritSummons.begin(this, 1, () -> {
            int[] gates = new int[9];
            int count = BloodRules.statechange_admission(true, true, charge, gates);
            for (int i = 0; i < count; ++i) {
                boolean pass = switch (gates[i]) {
                    case BloodRules.STATECHANGE_OP_BEGIN -> beginSelection(false);
                    case BloodRules.STATECHANGE_OP_ALLOWED -> canOpen(eye, spawn);
                    case BloodRules.STATECHANGE_OP_PAY -> canPay(configured);
                    case BloodRules.STATECHANGE_OP_OPEN -> open(spawn);
                    default -> false;
                };
                if (!pass) return false;
            }
            return true;
        })) return;
        player.setHealth(BloodRules.spirit_rift_health(true, large, player.getHealth(), 0, configured, false));
        bPlayer.addCooldown(this);
    }

    private boolean canPay(double base) {
        var max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        var decision931 = BloodGate.CallingRift2_canPay_decision1.observe(max != null);
        if (decision931.probe == 2) decision931 = decision931.observe(BloodRules.spirit_rift_health(true, large, player.getHealth(), max.getValue(), base, true) >= 0);
        return decision931.accept();
    }

    private boolean canOpen(Location eye, Location spawn) {
        var policy = BloodGate.CallingRift2_canOpen;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> selectedAtOrigin(origin.getWorld());
                case 2 -> bPlayer.canBend(this);
                case 3 -> allowed(player.getLocation());
                case 4 -> allowed(origin);
                case 5 -> origin.getBlock().isPassable();
                case 6 -> origin.getBlock().isLiquid();
                case 7 -> clear(eye, origin);
                case 8 -> spawnSpace(spawn);
                case 9 -> clear(origin, spawn);
                case 10 -> selectedAtOrigin(origin.getWorld());
                case 11 -> eye.toVector().equals(player.getEyeLocation().toVector());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean open(Location spawn) {
        var gate1962 = BloodGate.CallingRift2_open_gate1.observe(spawnSpace(spawn));
        if (gate1962.probe == 2) gate1962 = gate1962.observe(clear(origin, spawn));
        if (gate1962.probe == 3) gate1962 = gate1962.observe(isRemoved());
        if (gate1962.accept()) return false;
        terror = SpiritSummons.spawnAttacker(this, spawn, large ? Warden.class : Wither.class,
                duration, 0, this::eligible);
        if (terror == null) return false;
        opened = getRunningTicks();
        spawn.getWorld().playSound(spawn, Sound.ENTITY_ENDERMAN_TELEPORT, 1, .5f);
        spawn.getWorld().spawnParticle(Particle.NAUTILUS, spawn, 2, .2, .2, .2, 0);
        return true;
    }

    private boolean allowed(Location at) {
        var world = at.getWorld();
        var decision932 = BloodGate.CallingRift2_allowed_decision1.observe(world == origin.getWorld());
        if (decision932.probe == 2) decision932 = decision932.observe(at.getBlockY() >= world.getMinHeight());
        if (decision932.probe == 3) decision932 = decision932.observe(at.getBlockY() < world.getMaxHeight());
        if (decision932.probe == 4) decision932 = decision932.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (decision932.probe == 5) decision932 = decision932.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        return decision932.accept();
    }
    private boolean spawnSpace(Location at) {
        var world = at.getWorld();
        var decision933 = BloodGate.CallingRift2_spawnSpace_decision1.observe(BloodRules.finalsentinel_space(at.getBlockY(), world.getMinHeight(), world.getMaxHeight()));
        if (decision933.probe == 2) decision933 = decision933.observe(world.getWorldBorder().isInside(at));
        if (decision933.probe == 3) decision933 = decision933.observe(allowed(at));
        if (decision933.accept()) return false;
        var above = at.clone().add(0, 1, 0);
        if (!allowed(above)) return false;
        var base = at.getBlock();
        var decision934 = BloodGate.CallingRift2_spawnSpace_decision2.observe(base.isPassable());
        if (decision934.probe == 2) decision934 = decision934.observe(base.isLiquid());
        if (decision934.probe == 3) decision934 = decision934.observe(above.getBlock().isPassable());
        return decision934.accept();
    }

    private boolean clear(Location a, Location b) {
        return a.getWorld() == b.getWorld() && AirMovementRoute.clear(this, a,
                b.toVector().subtract(a.toVector()), b == origin ? reach[2] : reach[3]);
    }

    private boolean eligible(LivingEntity victim) {
        var policy = BloodGate.CallingRift2_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> SpiritSummons.canHunt(this, victim);
                case 2 -> victim.getBoundingBox().getCenter().distanceSquared(player.getEyeLocation().toVector()) <= reach[1];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        var gate1963 = BloodGate.CallingRift2_progress_gate1.observe(player.isOnline());
        if (gate1963.probe == 2) gate1963 = gate1963.observe(player.isDead());
        if (gate1963.probe == 3) gate1963 = gate1963.observe(player.getWorld() != origin.getWorld());
        if (gate1963.probe == 4) gate1963 = gate1963.observe(player.getGameMode() == GameMode.SPECTATOR);
        if (gate1963.probe == 5) gate1963 = gate1963.observe(allowed(origin));
        if (gate1963.probe == 6) gate1963 = gate1963.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1963.accept()) { remove(); return; }
        long tick = getRunningTicks();
        if (!portal.draw(this, origin, SpiritPalette.DARK, charge)) { remove(); return; }
        int stage = BloodRules.statechange_portal(tick, opened, charge, duration, true, true, limits);
        if (stage == BloodRules.STATECHANGE_OP_END) { remove(); return; }
        if (stage == 0) return;
        var decision935 = BloodGate.CallingRift2_progress_decision1.observe(stage == BloodRules.STATECHANGE_OP_SPAWN);
        if (decision935.probe == 2) decision935 = decision935.observe(open(origin.clone().add(spawnOffset, 0, 0)));
        if (decision935.accept()) { remove(); return; }
        var gate1964 = BloodGate.CallingRift2_progress_gate2.observe(terror == null);
        if (gate1964.probe == 2) gate1964 = gate1964.observe(terror.isValid());
        if (gate1964.probe == 3) gate1964 = gate1964.observe(terror.isDead());
        if (gate1964.probe == 4) gate1964 = gate1964.observe(terror.getWorld() != origin.getWorld());
        if (gate1964.probe == 5) gate1964 = gate1964.observe(allowed(terror.getLocation()));
        if (gate1964.accept()) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player), from = terror.getEyeLocation();
        LivingEntity best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        Vector aim = eye.getDirection();
        for (var candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living)) continue;
            Location at = living.getBoundingBox().getCenter().toLocation(eye.getWorld());
            Vector offset = at.toVector().subtract(eye.toVector());
            double score = BloodRules.spirit_focus(true, range, bestScore, offset.getX(), offset.getY(),
                    offset.getZ(), aim.getX(), aim.getY(), aim.getZ());
            var gate1965 = BloodGate.CallingRift2_progress_gate3.observe(score < bestScore);
            if (gate1965.probe == 2) gate1965 = gate1965.observe(eligible(living));
            if (gate1965.probe == 3) gate1965 = gate1965.observe(allowed(at));
            if (gate1965.probe == 4) gate1965 = gate1965.observe(clear(eye, at));
            if (gate1965.probe == 5) gate1965 = gate1965.observe(AirShield.blocksAttack(this, from, at));
            if (gate1965.accept()) { bestScore = score; best = living; }
        }
        SpiritSummons.direct(terror, best);
    }

    public void strike(LivingEntity victim, double eventDamage) {
        var gate1966 = BloodGate.CallingRift2_strike_gate1.observe(isRemoved());
        if (gate1966.probe == 2) gate1966 = gate1966.observe(terror == null);
        if (gate1966.probe == 3) gate1966 = gate1966.observe(SpiritSummons.focused(this, terror, victim));
        if (gate1966.accept()) return;
        Location from = terror.getEyeLocation(), at = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
        var gate1967 = BloodGate.CallingRift2_strike_gate2.observe(clear(player.getEyeLocation(), at));
        if (gate1967.probe == 2) gate1967 = gate1967.observe(clear(from, at));
        if (gate1967.probe == 3) gate1967 = gate1967.observe(AirShield.blocksAttack(this, from, at));
        if (gate1967.accept()) return;
        double damage = SpiritModule.getConfig().getDouble(PATH + (large ? "LargeDamage" : "SmallDamage"), large ? 8 : -1);
        damage = BloodRules.spirit_rift_damage(large, damage, eventDamage);
        if (damage > 0) DamageHandler.damageEntity(victim, damage, this);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        SpiritSummons.releaseReservation(this);
        super.remove();
        portal.close();
        if (terror != null) SpiritSummons.dismiss(this, terror);
        terror = null;
    }
    @Override public String getName() { return "CallingRift2"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return origin; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_CallingRift2_Enabled); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.CallingRift2.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.CallingRift2.isSneakAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.CallingRift2.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.CallingRift2.isExplosiveAbility; }

}
