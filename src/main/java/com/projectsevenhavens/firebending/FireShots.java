package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Five prepared, aim-following fireballs; launched bolts have their own bounded lifetime. */
public final class FireShots extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireShots.";
    private static final double STEP = BloodTuning.Constant_FireShots_STEP;
    private static final double SWEEP = BloodTuning.Constant_FireShots_SWEEP;
    private static final long MAX_VOLLEY_TICKS = BloodTuning.Constant_FireShots_MAX_VOLLEY_TICKS;
    private final World castingWorld;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private final double radius;
    private final int fireDuration;
    private final long preparationTicks;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private boolean main = true;
    private boolean committed;
    private boolean started;
    private boolean recovered;
    private final List<Shot> flying = new ArrayList<>();
    private int remaining;
    private Location location;

    public FireShots(final Player player) {
        super(player);
        this.castingWorld = player == null ? null : player.getWorld();
        int count = getConfig().getInt(CONFIG + "Shots", BloodTuning.Read_FireShots_Shots);
        this.range = getConfig().getDouble(CONFIG + "Range", BloodTuning.Read_FireShots_Range);
        long[] limits = new long[3];
        double[] impact = new double[2];
        this.remaining = BloodRules.airjet_volley(count,
                getConfig().getDouble(CONFIG + "Damage", BloodTuning.Read_FireShots_Damage),
                getConfig().getDouble(CONFIG + "Radius", BloodTuning.Read_FireShots_Radius),
                getConfig().getInt(CONFIG + "FireDurationTicks", BloodTuning.Read_FireShots_FireDurationTicks),
                getConfig().getLong(CONFIG + "PreparationTicks", MAX_VOLLEY_TICKS), MAX_VOLLEY_TICKS,
                getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_FireShots_Cooldown), limits, impact);
        this.damage = impact[0];
        this.radius = impact[1];
        this.fireDuration = (int) limits[0];
        this.preparationTicks = limits[1];
        this.cooldown = limits[2];
        var decision684 = BloodGate.FireShots_FireShots_decision1.observe(player != null);
        if (decision684.probe == 2) decision684 = decision684.observe(this.bPlayer != null);
        if (decision684.probe == 3) decision684 = decision684.observe(this.bPlayer.canBend(this));
        if (decision684.probe == 4) decision684 = decision684.observe(this.bPlayer.canCurrentlyBendWithWeapons());
        if (decision684.probe == 5) decision684 = decision684.observe(this.allowed(player.getLocation()));
        if (decision684.probe == 6) decision684 = decision684.observe(preparing(player) == null);
        if (decision684.probe == 7) decision684 = decision684.observe(BloodTuning.Quota_FireShotsCasts.admit(getAbilities(FireShots.class).size()));
        if (decision684.accept()) {
            this.location = this.hand();
            this.start(false);
            this.started = isStarted() && !isRemoved();
        }
    }

    private static FireShots preparing(Player player) {
        for (FireShots volley : CoreAbility.getAbilities(player, FireShots.class)) {
            var gate1251 = BloodGate.FireShots_preparing_gate1.observe(volley.isRemoved());
            if (gate1251.probe == 2) gate1251 = gate1251.observe(volley.remaining > 0);
            if (gate1251.accept()) return volley;
        }
        return null;
    }

    public static void sneak(final Player player) {
        final FireShots loaded = preparing(player);
        if (loaded == null) {
            new FireShots(player);
        } else if (loaded.canPrepare()) {
            loaded.main = !loaded.main;
        }
    }

    public static void punch(final Player player) {
        final FireShots loaded = preparing(player);
        if (loaded != null) {
            loaded.fire();
        }
    }

    public static void slotChanged(final Player player, final int newSlot) {
        final FireShots loaded = preparing(player);
        var gate1252 = BloodGate.FireShots_slotChanged_gate1.observe(loaded != null);
        if (gate1252.probe == 2) gate1252 = gate1252.observe(loaded.isFireShotsSlot(newSlot));
        if (gate1252.accept()) {
            loaded.dismiss();
        }
    }

    private boolean isFireShotsSlot(final int slot) {
        return this.getName().equalsIgnoreCase(this.bPlayer.getAbilities().get(slot + 1));
    }

    private boolean canPrepare() {
        var gate1253 = BloodGate.FireShots_canPrepare_gate1.observe(player.isOnline());
        if (gate1253.probe == 2) gate1253 = gate1253.observe(player.isDead());
        if (gate1253.accept()) return false;
        int checks = BloodRules.airjet_prepare(remaining, getRunningTicks(), preparationTicks);
        if (checks == 0) return false;
        for (; checks != 0; checks >>>= 4) {
            boolean valid = switch (checks & 15) {
                case BloodRules.AIRJET_OP_SLOT -> isFireShotsSlot(player.getInventory().getHeldItemSlot());
                case BloodRules.AIRJET_OP_BEND -> bPlayer.canBendIgnoreCooldowns(this);
                case BloodRules.AIRJET_OP_WEAPONS -> bPlayer.canCurrentlyBendWithWeapons();
                case BloodRules.AIRJET_OP_ALLOWED -> allowed(player.getLocation());
                default -> throw new IllegalStateException("Unknown preparation guard");
            };
            if (!valid) return false;
        }
        return true;
    }

    private boolean allowed(final Location at) {
        final World world = at.getWorld();
        var decision685 = BloodGate.FireShots_allowed_decision1.observe(world != null);
        if (decision685.probe == 2) decision685 = decision685.observe(world == this.castingWorld);
        if (decision685.probe == 3) decision685 = decision685.observe(at.getBlockY() >= world.getMinHeight());
        if (decision685.probe == 4) decision685 = decision685.observe(at.getBlockY() < world.getMaxHeight());
        if (decision685.probe == 5) decision685 = decision685.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (decision685.probe == 6) decision685 = decision685.observe(RegionProtection.isRegionProtected(this, at));
        return decision685.accept();
    }

    private Location hand() {
        final Location at = GeneralMethods.getBendingPosition(this.player);
        at.setPitch(0);
        final Vector flat = at.getDirection();
        double[] offset = new double[3];
        BloodRules.embers_volley(flat.getX(), flat.getZ(), player.getMainHand() == MainHand.LEFT, main, offset);
        return at.add(offset[0], offset[1], offset[2]);
    }

    @Override
    public void progress() {
        var gate1254 = BloodGate.FireShots_progress_gate1.observe(player.getWorld() != castingWorld);
        if (gate1254.probe == 2) gate1254 = gate1254.observe(player.isOnline());
        if (gate1254.probe == 3) gate1254 = gate1254.observe(player.isDead());
        if (gate1254.probe == 4) gate1254 = gate1254.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1254.probe == 5) gate1254 = gate1254.observe(allowed(player.getLocation()));
        if (gate1254.accept()) {
            remove();
            return;
        }
        var effectGate220 = BloodGate.FireShots_progress_effect1.observe(remaining > 0);
        if (effectGate220.probe == 2) effectGate220 = effectGate220.observe(canPrepare());
        if (effectGate220.accept()) dismiss();
        // Dismiss only the unused ammunition. Fired bolts steer until contact or expiry.
        for (Shot shot : List.copyOf(flying)) {
            if (isRemoved()) return;
            shot.advance();
        }
        int phase = BloodRules.torch_hand(isRemoved(), remaining, flying.size());
        if (phase < 0) remove();
        if (phase <= 0) return;

        final Location hold = this.hand();
        final Vector aim = GeneralMethods.getBendingPosition(player).getDirection();
        double[] grip = new double[3];
        BloodRules.airjet_motion(true, 0, 0, 0, 0, aim.getX(), aim.getY(), aim.getZ(), grip);
        hold.add(grip[0], grip[1], grip[2]);
        if (!this.allowed(hold)) {
            // A blocked hand ends preparation. Existing bolts still check their own swept paths.
            this.dismiss();
            return;
        }
        this.location = hold;
        this.playFirebendingParticles(hold, 3, 0, 0, 0);
        hold.getWorld().spawnParticle(Particle.SMOKE, hold, 3, 0, 0, 0, .01);
    }

    private void fire() {
        if (!this.canPrepare()) {
            this.dismiss();
            return;
        }
        final Location from = this.hand();
        int payment = BloodRules.torch_payment(this.allowed(from), this.committed);
        if (payment == 0) return;
        if (payment == 1 ? !Stamina.spend(this, false) : !Stamina.spendForAction(this, "AdditionalShot")) return;

        var gate1255 = BloodGate.FireShots_fire_gate1.observe(isRemoved());
        if (gate1255.probe == 2) gate1255 = gate1255.observe(canPrepare());
        if (gate1255.probe == 3) gate1255 = gate1255.observe(allowed(from));
        if (gate1255.accept()) return;
        this.committed = true;
        double[] shot = new double[2];
        int action = BloodRules.torch_launch(remaining, range, shot);
        remaining = (int) shot[0];
        if ((action & 1) != 0) flying.add(new Shot(from, shot[1], damage));
        if ((action & 2) != 0) dismiss();
    }

    private void dismiss() {
        remaining = 0;
        recover();
        var effectGate221 = BloodGate.FireShots_dismiss_effect1.observe(isRemoved());
        if (effectGate221.probe == 2) effectGate221 = effectGate221.observe(flying.isEmpty());
        if (effectGate221.accept()) remove();
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        var gate1256 = BloodGate.FireShots_bindingChanged_gate1.observe(slot != player.getInventory().getHeldItemSlot() + 1);
        if (gate1256.probe == 2) gate1256 = gate1256.observe("FireShots".equalsIgnoreCase(replacement));
        if (gate1256.accept()) return;
        FireShots loaded = preparing(player);
        if (loaded != null) loaded.dismiss();
    }

    private void recover() {
        if (BloodRules.torch_recover(started, committed, recovered)) {
            this.recovered = true;
            this.bPlayer.addCooldown(this);
        }
    }

    @Override
    public void remove() {
        if (isRemoved()) return;
        remaining = 0;
        flying.clear();
        recover();
        if (!isRemoved()) super.remove();
    }

    private void visual(final Location at) {
        this.playFirebendingParticles(at, 5, 0, 0, 0, .02);
        at.getWorld().spawnParticle(Particle.SMOKE, at, 2, 0, 0, 0, .01);
    }

    private final class Shot {
        private final double limit;
        private final double impactDamage;
        private Location point;
        private double traveled;
        private final double[] sweepPlan = new double[9 + 3 * (int) Math.ceil(STEP / SWEEP)];

        private Shot(final Location from, double limit, double impactDamage) {
            this.point = from;
            this.limit = limit;
            this.impactDamage = impactDamage;
        }

        private void cancel() {
            flying.remove(this);
        }

        private void advance() {
            var gate1257 = BloodGate.FireShots_advance_gate1.observe(player.getWorld() != castingWorld);
            if (gate1257.probe == 2) gate1257 = gate1257.observe(allowed(this.point));
            if (gate1257.accept()) {
                cancel();
                return;
            }
            final World world = this.point.getWorld();
            final Vector aim = GeneralMethods.getBendingPosition(player).getDirection();
            final int endIndex = BloodRules.airjet_motion(false, STEP, SWEEP, limit, traveled,
                    aim.getX(), aim.getY(), aim.getZ(), sweepPlan);
            final Vector direction = new Vector(sweepPlan[endIndex], sweepPlan[endIndex+1], sweepPlan[endIndex+2]);
            Location end = point.clone().add(sweepPlan[0], sweepPlan[1], sweepPlan[2]);
            final var candidates = world.getNearbyEntities(BoundingBox.of(point, end).expand(radius)).stream()
                    .filter(entity -> entity instanceof LivingEntity living && !player.equals(living) && !allied(living))
                    .map(entity -> (LivingEntity) entity).toList();
            double[] boxes = new double[9 * candidates.size()];
            Location previous = this.point;
            for (int i = 6; i < endIndex; i += 3) {
                final Location sample = this.point.clone().add(sweepPlan[i], sweepPlan[i+1], sweepPlan[i+2]);
                var gate1258 = BloodGate.FireShots_advance_gate2.observe(FireBlast.hasLoadedPath(previous, sample));
                if (gate1258.probe == 2) gate1258 = gate1258.observe(allowed(sample));
                if (gate1258.probe == 3) gate1258 = gate1258.observe(AirShield.blocksAttack(FireShots.this, previous, sample));
                if (gate1258.probe == 4) gate1258 = gate1258.observe(FireShield.isWithinShield(sample, player));
                if (gate1258.accept()) {
                    this.cancel();
                    return;
                }
                var wall = world.rayTraceBlocks(previous, direction, sample.distance(previous), FluidCollisionMode.NEVER, true);
                if (wall != null) {
                    var block = wall.getHitBlock();
                    var decision686 = BloodGate.FireShots_advance_decision1.observe(block != null);
                    if (decision686.probe == 2) decision686 = decision686.observe(TerrainReactions.thaw(FireShots.this, block));
                    boolean thawed = decision686.accept();
                    visual(sample);
                    this.cancel();
                    var effectGate222 = BloodGate.FireShots_advance_effect1.observe(block != null);
                    if (effectGate222.probe == 2) effectGate222 = effectGate222.observe(thawed);
                    if (effectGate222.accept()) FireBlast.wallImpact(FireShots.this, block, previous, sample);
                    return;
                }
                if (FireShots.this.reactAt(sample, direction)) { this.cancel(); return; }
                previous = sample;

                int cursor = 0;
                for (LivingEntity candidate : candidates) {
                    int k = cursor;
                    cursor += 9;
                    boxes[k] = Double.NaN;
                    var gate1259 = BloodGate.FireShots_advance_gate3.observe(candidate.isValid());
                    if (gate1259.probe == 2) gate1259 = gate1259.observe(candidate.isDead());
                    if (gate1259.probe == 3) gate1259 = gate1259.observe(candidate.getWorld() != world);
                    if (gate1259.probe == 4) gate1259 = gate1259.observe(allowed(candidate.getLocation()));
                    if (gate1259.probe == 5) gate1259 = gate1259.observe(canAffectTarget(FireShots.this, candidate));
                    if (gate1259.accept()) continue;
                    BoundingBox box = candidate.getBoundingBox();
                    Vector center = box.getCenter();
                    boxes[k] = box.getMinX();
                    boxes[k + 1] = box.getMinY();
                    boxes[k + 2] = box.getMinZ();
                    boxes[k + 3] = box.getMaxX();
                    boxes[k + 4] = box.getMaxY();
                    boxes[k + 5] = box.getMaxZ();
                    boxes[k + 6] = center.getX();
                    boxes[k + 7] = center.getY();
                    boxes[k + 8] = center.getZ();
                }
                int index = cursor == 0 ? -1 : BloodRules.embers_closest(sample.getX(), sample.getY(), sample.getZ(), radius, boxes);
                if (index >= 0) {
                    LivingEntity target = candidates.get(index);
                    final BoundingBox box = target.getBoundingBox();
                    final double[] contact = new double[8];
                    long contactPlan = BloodRules.finaljetstream_shot(sample.getX(), sample.getY(), sample.getZ(),
                            box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), radius, impactDamage, fireDuration, target instanceof Player, contact);
                    if (contactPlan == 0) continue;
                    final Vector delta = new Vector(contact[0], contact[1], contact[2]);
                    this.cancel();
                    var gate1260 = BloodGate.FireShots_advance_gate4.observe(allowed(target.getLocation()));
                    if (gate1260.probe == 2) gate1260 = gate1260.observe(target.isInvulnerable());
                    if (gate1260.probe == 3) gate1260 = gate1260.observe(canAffectTarget(FireShots.this, target));
                    if (gate1260.probe == 4) gate1260 = gate1260.observe(FireBlast.hasLoadedPath(sample, sample.clone().add(delta)));
                    if (gate1260.accept()) return;
                    Location struckAt = null;
                    double health = 0, absorption = 0;
                    for (; contactPlan != 0; contactPlan >>>= 4) {
                        switch ((int) (contactPlan & 15)) {
                            case BloodRules.FINALJETSTREAM_OP_PVP -> { if (!world.getPVP()) return; }
                            case BloodRules.FINALJETSTREAM_OP_CREATIVE -> { if (((Player) target).getGameMode() == GameMode.CREATIVE) return; }
                            case BloodRules.FINALJETSTREAM_OP_SPECTATOR -> { if (((Player) target).getGameMode() == GameMode.SPECTATOR) return; }
                            case BloodRules.FINALJETSTREAM_OP_RAY -> {
                                if (world.rayTraceBlocks(sample, new Vector(contact[3], contact[4], contact[5]),
                                        contact[6], FluidCollisionMode.NEVER, true) != null) return;
                            }
                            case BloodRules.FINALJETSTREAM_OP_FIELD -> {
                                if (FireShots.this.reactAt(target.getBoundingBox().getCenter().toLocation(world), direction)) {
                                    cancel();
                                    return;
                                }
                                struckAt = target.getLocation();
                                health = target.getHealth();
                                absorption = target.getAbsorptionAmount();
                            }
                            case BloodRules.FINALJETSTREAM_OP_DAMAGE -> {
                                if (!DamageHandler.damageEntityConfirmed(target, impactDamage, FireShots.this)) return;
                                if (!BloodRules.airjet_debit(target.getHealth(), target.getAbsorptionAmount(), health, absorption)) return;
                            }
                            case BloodRules.FINALJETSTREAM_OP_RECHECK -> {
                                var gate1261 = BloodGate.FireShots_advance_gate5.observe(isRemoved());
                                if (gate1261.probe == 2) gate1261 = gate1261.observe(player.getWorld() != world);
                                if (gate1261.probe == 3) gate1261 = gate1261.observe(allowed(sample));
                                if (gate1261.probe == 4) gate1261 = gate1261.observe(allowed(target.getLocation()));
                                if (gate1261.probe == 5) gate1261 = gate1261.observe(target.getLocation().distanceSquared(struckAt) > contact[7]);
                                if (gate1261.probe == 6) gate1261 = gate1261.observe(canAffectTarget(FireShots.this, target));
                                if (gate1261.accept()) return;
                            }
                            case BloodRules.FINALJETSTREAM_OP_FLARE -> visual(sample);
                            case BloodRules.FINALJETSTREAM_OP_IGNITE -> {
                                if (!target.isDead()) FireDamageTimer.ignite(FireShots.this, target, fireDuration);
                            }
                            default -> throw new IllegalStateException("Unknown shot contact operation");
                        }
                    }
                    return;
                }
            }

            for (double d = 1; d <= sweepPlan[5]; d++) {
                visual(this.point.clone().add(direction.clone().multiply(d)));
            }
            this.point = previous;
            this.traveled = sweepPlan[3];
            if (sweepPlan[4] != 0) {
                this.cancel();
            }
        }
    }

    private boolean allied(final LivingEntity target) {
        if (!(target instanceof Player other)) {
            return false;
        }
        return BendingBoardManager.blocksFriendlyFire(this.player, other);
    }

    @Override public boolean isCollidable() {
        var policy = BloodGate.FireShots_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying != null;
                case 2 -> isRemoved();
                case 3 -> flying.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return radius; }

    @Override
    public List<Location> getLocations() {
        if (!isCollidable()) return List.of();
        List<Location> points = new ArrayList<>(flying.size());
        for (Shot shot : flying) points.add(shot.point.clone());
        return points;
    }

    @Override
    public void handleCollision(com.projectsevenhavens.ability.util.Collision collision) {
        Location contact = collision.getLocationFirst();
        var gate1262 = BloodGate.FireShots_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate1262.probe == 2) gate1262 = gate1262.observe(contact == null);
        if (gate1262.probe == 3) gate1262 = gate1262.observe(contact.getWorld() != castingWorld);
        if (gate1262.accept()) return;
        double[] coordinates = new double[flying.size() * 3];
        int k = 0;
        for (Shot shot : flying) {
            coordinates[k++] = shot.point.getX();
            coordinates[k++] = shot.point.getY();
            coordinates[k++] = shot.point.getZ();
        }
        int index = BloodRules.torch_collision(contact.getX(), contact.getY(), contact.getZ(), coordinates);
        if (index < 0) return;
        flying.get(index).cancel();
        if (BloodRules.torch_hand(false, remaining, flying.size()) < 0) remove();
    }

    @Override public String getName() { return "FireShots"; }
    @Override public Location getLocation() {
        return flying == null || flying.isEmpty() ? location : flying.getFirst().point.clone();
    }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FireShots.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FireShots.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.FireShots.consumesSustainedStamina; }

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isCollidable() ? ElementalPart.FIRE_SHOT : ElementalPart.NONE;
    }
}
