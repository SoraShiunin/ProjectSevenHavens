package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A single launch with one contact per opponent along the player's actual flight. */
public final class FlyingKick extends ChiAbility implements ComboAbility {
    private static final double FOOT_RADIUS = BloodTuning.Constant_FlyingKick_FOOT_RADIUS;
    private final Set<UUID> hit = new HashSet<>();
    private final World world;
    @Attribute(Attribute.DAMAGE) private double damage;
    private boolean launched, airborne;
    private Location lastFoot;
    private final long[] timing = new long[2];
    private final double[] limits = new double[4];
    private static final int LAUNCH_TICK = 0, SUPPORT_AFTER = 1;
    private static final int MOTION_MIN = 0, POSITION_TOLERANCE = 1, FOOT_HEIGHT = 2, SUPPORT_DEPTH = 3;

    public FlyingKick(Player player) {
        super(player);
        world = player.getWorld();
        var gate472 = BloodGate.FlyingKick_FlyingKick_gate1.observe(bPlayer == null);
        if (gate472.probe == 2) gate472 = gate472.observe(hasAbility(player, FlyingKick.class));
        if (gate472.probe == 3) gate472 = gate472.observe(hasAbility(player, RapidPunch.class));
        if (gate472.probe == 4) gate472 = gate472.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate472.probe == 5) gate472 = gate472.observe(grounded());
        if (gate472.accept()) return;
        Location origin = player.getLocation();
        damage = Wilds.number(this, "damage", BloodTuning.Wilds_FlyingKick_Damage);
        double power = AvatarState.referenceValue(bPlayer, "Power", Wilds.number(this, "launch", BloodTuning.Wilds_FlyingKick_Launch));
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        double[] impulse = new double[3];
        if (!BloodRules.finaltraumas_motion(aim.getX(), aim.getY(), aim.getZ(), power, damage, impulse, timing)) return;
        Vector motion = new Vector(impulse[0], impulse[1], impulse[2]);
        if (!CastChecks.canMove(this, player, motion)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        long policy = BloodRules.finaltraumas_kick(damage, FOOT_RADIUS, limits);
        if (policy == 0 || !GeneralMethods.tryDirectMotion(this, player, motion, (body, adjusted) -> {
            for (long gates = policy; gates != 0; gates >>>= 4) {
                boolean allowed = switch ((int) (gates & 15)) {
                    case BloodRules.NINJA_OP_NONZERO -> body == player && adjusted.lengthSquared() > limits[MOTION_MIN];
                    case BloodRules.NINJA_OP_GROUNDED -> grounded();
                    case BloodRules.NINJA_OP_KICK_ACCESS -> bPlayer.canBendIgnoreBinds(this);
                    case BloodRules.NINJA_OP_MOBILE -> CastChecks.canMove(this, player, adjusted);
                    case BloodRules.NINJA_OP_ACTIVE -> CastChecks.active(this);
                    case BloodRules.NINJA_OP_STILL -> player.getWorld() == world && player.getLocation().distanceSquared(origin) < limits[POSITION_TOLERANCE];
                    case BloodRules.NINJA_OP_COST -> Stamina.spend(this, false);
                    default -> false;
                };
                if (!allowed) return false;
            }
            return true;
        })) {
            remove();
            return;
        }
        lastFoot = origin.clone().add(0, limits[FOOT_HEIGHT], 0);
        launched = true;
        ChatUtil.castStarted(this);
    }

    private boolean grounded() {
        var policy = BloodGate.FlyingKick_grounded;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getWorld() == world;
                case 2 -> player.isOnGround();
                case 3 -> player.isFlying();
                case 4 -> player.isGliding();
                case 5 -> player.isInsideVehicle();
                case 6 -> player.getLocation().getBlock().isLiquid();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean launchedThisTick(Player player) {
        FlyingKick leap = getAbility(player, FlyingKick.class);
        var decision319 = BloodGate.FlyingKick_launchedThisTick_decision1.observe(leap != null);
        if (decision319.probe == 2) decision319 = decision319.observe(leap.launched);
        if (decision319.probe == 3) decision319 = decision319.observe(leap.isRemoved());
        if (decision319.probe == 4) decision319 = decision319.observe(leap.getRunningTicks() == leap.timing[LAUNCH_TICK]);
        return decision319.accept();
    }

    @Override public void progress() {
        Location feet = player.getLocation();
        Location under = feet.clone().subtract(0, limits[SUPPORT_DEPTH], 0);
        var decision320 = BloodGate.FlyingKick_progress_decision1.observe(!BloodRules.ninja_kick_live(launched, damage, player.getWorld() == world, getRunningTicks()));
        if (decision320.probe == 2) decision320 = decision320.observe(player.isInsideVehicle());
        if (decision320.probe == 3) decision320 = decision320.observe(player.isFlying());
        if (decision320.probe == 4) decision320 = decision320.observe(player.isGliding());
        if (decision320.probe == 5) decision320 = decision320.observe(BlockSource.loaded(under));
        if (decision320.probe == 6) decision320 = decision320.observe(CastChecks.maintain(this, false));
        if (decision320.accept()) {
            remove();
            return;
        }
        int phase = BloodRules.ninja_kick_phase(getRunningTicks(), player.isOnGround(), airborne,
                getRunningTicks() > timing[SUPPORT_AFTER] && !under.getBlock().getType().isAir());
        airborne = (phase & 1) != 0;
        // Sweep the final landing segment before retiring the kick, as in BreakingPoint.
        sweep(feet);
        if ((phase & 2) != 0) remove();
    }

    private void sweep(Location feet) {
        Location from = lastFoot;
        double[] path = new double[69];
        long[] contacts = new long[2];
        int samples = BloodRules.ninja_kick_path(from.getX(), from.getY(), from.getZ(), feet.getX(), feet.getY(),
                feet.getZ(), FOOT_RADIUS, airborne, path, contacts);
        var gate473 = BloodGate.FlyingKick_sweep_gate1.observe(samples < 0);
        if (gate473.probe == 2) gate473 = gate473.observe(AirMovementRoute.clear(this, player, from, new Vector(path[6], path[7], path[8]), FOOT_RADIUS));
        if (gate473.accept()) {
            remove();
            return;
        }
        Location to = new Location(feet.getWorld(), path[3], path[4], path[5], feet.getYaw(), feet.getPitch());
        lastFoot = to;
        if (samples == 0) return;
        Location point = from.clone();
        for (int i = 0; i < samples; i++) {
            int p = 9+3*i;
            point.setX(path[p]);
            point.setY(path[p+1]);
            point.setZ(path[p+2]);
            world.spawnParticle(Particle.ENCHANTED_HIT, point, 1, .17, .17, .17, 0);
        }
        sweep:
        for (var body : ProjectileContact.between(this, from, to, FOOT_RADIUS)) {
            for (long plan = contacts[0]; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.NINJA_OP_OWNER -> {
                        var gate474 = BloodGate.FlyingKick_sweep_gate2.observe(hit.size() >= contacts[1]);
                        if (gate474.probe == 2) gate474 = gate474.observe(CastChecks.active(this));
                        if (gate474.probe == 3) gate474 = gate474.observe(player.getWorld() != world);
                        if (gate474.probe == 4) gate474 = gate474.observe(player.getLocation().distanceSquared(feet) > limits[POSITION_TOLERANCE]);
                        if (gate474.accept()) break sweep;
                    }
                    case BloodRules.NINJA_OP_NEW_BODY -> {
                        var gate475 = BloodGate.FlyingKick_sweep_gate3.observe(body instanceof LivingEntity);
                        if (gate475.probe == 2) gate475 = gate475.observe(hit.contains(body.getUniqueId()));
                        if (gate475.accept()) continue sweep;
                    }
                    case BloodRules.NINJA_OP_HOSTILE -> { if (!Wilds.hostile(this, (LivingEntity) body)) continue sweep; }
                    case BloodRules.NINJA_OP_WORLDS -> {
                        var gate476 = BloodGate.FlyingKick_sweep_gate4.observe(CastChecks.active(this));
                        if (gate476.probe == 2) gate476 = gate476.observe(body.getWorld() != world);
                        if (gate476.probe == 3) gate476 = gate476.observe(player.getWorld() != world);
                        if (gate476.accept()) continue sweep;
                    }
                    case BloodRules.NINJA_OP_TOUCHES -> {
                        if (!ProjectileContact.touches(from, to, FOOT_RADIUS, body.getBoundingBox())) continue sweep;
                    }
                    case BloodRules.NINJA_OP_STRIKE -> {
                        hit.add(body.getUniqueId());
                        DamageHandler.damageEntityConfirmed((LivingEntity) body, damage, this);
                    }
                    default -> { break sweep; }
                }
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (launched) bPlayer.addCooldown(this);
    }

    @Override public FlyingKick createNewComboInstance(Player player) { return new FlyingKick(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "FlyingKick"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 4000); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.FlyingKick.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FlyingKick.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FlyingKick.isHarmlessAbility; }
}
