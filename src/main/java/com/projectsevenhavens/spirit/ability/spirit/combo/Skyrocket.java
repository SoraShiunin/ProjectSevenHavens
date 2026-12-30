package com.projectsevenhavens.spirit.ability.spirit.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

/** Ports the selected Wilds vertical launch/dive version, not its retired aim-launch variant. */
public final class Skyrocket extends SpiritAbility implements ComboAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Combo.Skyrocket.";

    private final long cooldown;
    private final long[] timing = new long[4];
    private final double[] shape = new double[10];
    private final double speed;
    private final double damage;
    private final double radius;
    private final World origin;
    private boolean airborne, diving, landed, closing;

    public Skyrocket(Player player) {
        super(player);
        var config = SpiritModule.getConfig();
        boolean launchable = BloodRules.finalsentinel_launch(
                config.getLong(PATH + "Cooldown", BloodTuning.Read_Skyrocket_Cooldown),
                config.getLong(PATH + "RegenTime", BloodTuning.Read_Skyrocket_RegenTime),
                config.getDouble(PATH + "Speed", BloodTuning.Read_Skyrocket_Speed),
                config.getDouble(PATH + "Damage", BloodTuning.Read_Skyrocket_Damage),
                config.getDouble(PATH + "Radius", BloodTuning.Read_Skyrocket_Radius), timing, shape);
        cooldown = timing[0];
        speed = shape[0];
        damage = shape[1];
        radius = shape[2];
        origin = player == null ? null : player.getWorld();
        var decision975 = BloodGate.Skyrocket_Skyrocket_decision1.observe(bPlayer == null);
        if (decision975.probe == 2) decision975 = decision975.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision975.probe == 3) decision975 = decision975.observe(flying(player));
        if (decision975.probe == 4) decision975 = decision975.observe(BloodTuning.Quota_SkyrocketCasts.admit(getAbilities(Skyrocket.class).size()));
        if (decision975.probe == 5) decision975 = decision975.observe(launchable);
        if (decision975.probe == 6) decision975 = decision975.observe(mayMove(player, new Vector(0, speed, 0)));
        if (decision975.accept()) return;
        start();
        var gate2084 = BloodGate.Skyrocket_Skyrocket_gate1.observe(isStarted());
        if (gate2084.probe == 2) gate2084 = gate2084.observe(isRemoved());
        if (gate2084.accept()) return;
        if (!push(player, new Vector(0, speed, 0))) { remove(); return; }
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, .2f, 2f);
    }

    private static Skyrocket launch(Player player) {
        for (Skyrocket sky : getAbilities(player, Skyrocket.class)) {
            var gate2085 = BloodGate.Skyrocket_launch_gate1.observe(sky.landed);
            if (gate2085.probe == 2) gate2085 = gate2085.observe(sky.closing);
            if (gate2085.probe == 3) gate2085 = gate2085.observe(sky.origin == player.getWorld());
            if (gate2085.accept()) return sky;
        }
        return null;
    }

    public static boolean flying(Player player) { return launch(player) != null; }

    public static boolean dive(Player player) {
        Skyrocket sky = launch(player);
        if (sky == null) return false;
        sky.diving = (BloodRules.astral_flight(sky.getRunningTicks(), true, sky.diving, sky.timing[2], sky.timing[3],
                sky.radius, sky.damage) & BloodRules.ASTRAL_OP_DIVE) != 0;
        return true;
    }

    public static boolean protectsFromFall(Player player) { return flying(player); }

    private boolean mayMove(LivingEntity target, Vector velocity) {
        var gate2086 = BloodGate.Skyrocket_mayMove_gate1.observe(closing);
        if (gate2086.probe == 2) gate2086 = gate2086.observe(isRemoved());
        if (gate2086.probe == 3) gate2086 = gate2086.observe(target.isDead());
        if (gate2086.probe == 4) gate2086 = gate2086.observe(target.getWorld() != origin);
        if (gate2086.probe == 5) gate2086 = gate2086.observe(player.getWorld() != origin);
        if (gate2086.accept()) return false;
        double[] path = new double[108];
        int samples = BloodRules.finalsentinel_sweep(velocity.getX(), velocity.getY(), velocity.getZ(), path);
        if (samples == 0) return false;
        Location at = target.getLocation();
        for (int i = 0; i < samples; i++) {
            Location point = at.clone().add(path[3*i], path[3*i+1], path[3*i+2]);
            var gate2087 = BloodGate.Skyrocket_mayMove_gate2.observe(point.getY() < origin.getMinHeight());
            if (gate2087.probe == 2) gate2087 = gate2087.observe(point.getY() >= origin.getMaxHeight());
            if (gate2087.probe == 3) gate2087 = gate2087.observe(!origin.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
            if (gate2087.probe == 4) gate2087 = gate2087.observe(origin.getWorldBorder().isInside(point));
            if (gate2087.probe == 5) gate2087 = gate2087.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate2087.accept()) return false;
        }
        var decision976 = BloodGate.Skyrocket_mayMove_decision1.observe(isRemoved());
        if (decision976.probe == 2) decision976 = decision976.observe(player.getWorld() == origin);
        if (decision976.probe == 3) decision976 = decision976.observe(target.getWorld() == origin);
        if (decision976.probe == 4) decision976 = decision976.observe(at.distanceSquared(target.getLocation()) < shape[9]);
        return decision976.accept();
    }

    private boolean push(LivingEntity target, Vector motion) {
        return mayMove(target, motion) && GeneralMethods.tryDirectMotion(this, target, motion,
                (affected, actual) -> affected == target && (target == player || canHit(target)) && mayMove(target, actual));
    }

    private boolean canHit(LivingEntity target) {
        var policy = BloodGate.Skyrocket_canHit;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> player.getWorld() == origin;
                case 4 -> target.getWorld() == origin;
                case 5 -> Methods.canHarm(this, target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        long age = getRunningTicks();
        var gate2088 = BloodGate.Skyrocket_progress_gate1.observe(closing);
        if (gate2088.probe == 2) gate2088 = gate2088.observe(isRemoved());
        if (gate2088.probe == 3) gate2088 = gate2088.observe(landed);
        if (gate2088.accept()) return;
        int flight = BloodRules.astral_flight(age, false, diving, timing[2], timing[3], radius, damage);
        var decision977 = BloodGate.Skyrocket_progress_decision1.observe(player.isOnline());
        if (decision977.probe == 2) decision977 = decision977.observe(player.isDead());
        if (decision977.probe == 3) decision977 = decision977.observe(origin != player.getWorld());
        if (decision977.probe == 4) decision977 = decision977.observe((flight & BloodRules.ASTRAL_OP_TRANSIT) == 0);
        if (decision977.probe == 5) decision977 = decision977.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (decision977.accept()) {
            remove();
            return;
        }
        int action = BloodRules.finalsentinel_rocket(age, airborne, player.isOnGround(), diving);
        int state = action & 3;
        airborne = state != 0;
        if (state == 3) {
            landed = true;
            player.setFallDistance(0);
            bPlayer.addCooldown(this);
            var effectGate393 = BloodGate.Skyrocket_progress_effect1.observe(isRemoved());
            if (effectGate393.probe == 2) effectGate393 = effectGate393.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
            if (effectGate393.accept()) slam(flight);
            if (!isRemoved()) remove();
            return;
        }
        if (state == 2) {
            Vector dive = impulse(GeneralMethods.getBendingEye(player).getDirection(), true);
            push(player, dive);
        }
        if ((action & 4) != 0) Methods.spawnParticle(Particle.ENCHANTED_HIT, player.getLocation(), 3, .2, .2, .2, 0);
    }

    static Vector flatUnit(Vector direction) {
        double[] unit = new double[2];
        return BloodRules.primal_flat(direction.getX(), direction.getZ(), unit) ? new Vector(unit[0], 0, unit[1]) : new Vector();
    }

    private Vector impulse(Vector direction, boolean dive) {
        double[] velocity = new double[3];
        if (!BloodRules.finalsentinel_push(dive, speed, direction.getX(), direction.getZ(), velocity))
            throw new IllegalStateException("Missing Skyrocket velocity");
        return new Vector(velocity[0], velocity[1], velocity[2]);
    }

    private void slam(int flight) {
        Location center = player.getLocation();
        Location impact = center.clone().add(0, shape[4], 0);
        if ((flight & BloodRules.ASTRAL_OP_SLAM) != 0) {
            var targets = origin.getNearbyEntities(impact, radius, radius, radius).stream()
                    .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                    .filter(this::canHit)
                    .sorted(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(impact))).toList();
            int checked = 0;
            Location ray = impact.clone().add(0, shape[5], 0);
            for (LivingEntity target : targets) {
                var gate2089 = BloodGate.Skyrocket_slam_gate1.observe(isRemoved());
                if (gate2089.probe == 2) gate2089 = gate2089.observe(player.getWorld() != origin);
                if (gate2089.accept()) return;
                Vector boxCenter = target.getBoundingBox().getCenter();
                Vector relative = boxCenter.clone().subtract(impact.toVector());
                var gate2090 = BloodGate.Skyrocket_slam_gate2.observe(relative.lengthSquared() > shape[3]);
                if (gate2090.probe == 2) gate2090 = gate2090.observe(canHit(target));
                if (gate2090.probe == 3) gate2090 = gate2090.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, ray, boxCenter.subtract(ray.toVector()), shape[6]));
                if (gate2090.accept()) continue;
                if (++checked > shape[7]) break;
                var liveBranch588 = BloodGate.Skyrocket_slam_branch1.observe(DamageHandler.isReceivingDamage(target));
                if (liveBranch588.probe == 2) liveBranch588 = liveBranch588.observe((flight & BloodRules.ASTRAL_OP_HIT) != 0);
                if (liveBranch588.probe == 3) liveBranch588 = liveBranch588.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
                if (liveBranch588.probe == 4) liveBranch588 = liveBranch588.observe(canHit(target));
                if (liveBranch588.accept()) push(target, impulse(relative, false));
            }
        }
        var debris = new ExplosionDebris(this, center, SpiritPalette.SPIRIT.body);
        int changed = 0;
        int[] offsets = new int[578];
        int[] levels = new int[2];
        int end = BloodRules.finalsentinel_crater(radius, center.getBlockY(), origin.getMinHeight(),
                origin.getMaxHeight(), offsets, levels);
        for (int i = 0; i < end && changed < shape[8]; i += 2) {
            var gate2091 = BloodGate.Skyrocket_slam_gate3.observe(closing);
            if (gate2091.probe == 2) gate2091 = gate2091.observe(isRemoved());
            if (gate2091.probe == 3) gate2091 = gate2091.observe(player.getWorld() != origin);
            if (gate2091.accept()) return;
            int x = offsets[i], z = offsets[i + 1];
            Block ground = supportAt(center.getBlockX() + x, levels, center.getBlockZ() + z);
            var gate2092 = BloodGate.Skyrocket_slam_gate4.observe(ground == null);
            if (gate2092.probe == 2) gate2092 = gate2092.observe(EarthAbility.isEarthbendable(ground.getType(), false, true, false, false));
            if (gate2092.probe == 3) gate2092 = gate2092.observe(ground.getState() instanceof TileState);
            if (gate2092.probe == 4) gate2092 = gate2092.observe(TempBlock.isTempBlock(ground));
            if (gate2092.probe == 5) gate2092 = gate2092.observe(origin.getWorldBorder().isInside(ground.getLocation()));
            if (gate2092.probe == 6) gate2092 = gate2092.observe(GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation()));
            if (gate2092.accept()) continue;
            var gate2093 = BloodGate.Skyrocket_slam_gate5.observe(isRemoved());
            if (gate2093.probe == 2) gate2093 = gate2093.observe(player.getWorld() != origin);
            if (gate2093.accept()) return;
            var data = ground.getBlockData();
            Location debrisAt = ground.getLocation().add(.5, 0, .5);
            var lease = new TempBlock(ground, Material.AIR);
            if (isRemoved()) { lease.revertBlock(); return; }
            if (!lease.isExposed()) { lease.revertBlock(); continue; }
            debris.changed(ground, data);
            // Debris can disappear long before the crater repairs itself.
            lease.setRevertTime(timing[1]);
            Methods.spawnParticle(Particle.BLOCK, debrisAt.add(0, 1, 0), 4, .2, .2, .2, 0, data);
            changed++;
        }
        double[] points = new double[96];
        int samples = BloodRules.ghosts_slam(radius, points);
        for (int i = 0; i < samples; i++) {
            double ring = points[3 * i], angle = points[3 * i + 2];
            Location puff = center.clone().add(ring * Math.cos(angle), points[3 * i + 1], ring * Math.sin(angle));
            origin.spawnParticle(Particle.CLOUD, puff, 1, 0, 0, 0, 0);
        }
        Methods.spawnParticle(Particle.EXPLOSION, center.clone().add(0, .3, 0), 1, 0, 0, 0, 0);
        debris.emit();
    }

    @Override public void remove() {
        var gate2094 = BloodGate.Skyrocket_remove_gate1.observe(closing);
        if (gate2094.probe == 2) gate2094 = gate2094.observe(isRemoved());
        if (gate2094.accept()) return;
        closing = true;
        try {
            var effectGate394 = BloodGate.Skyrocket_remove_effect1.observe(landed);
            if (effectGate394.probe == 2) effectGate394 = effectGate394.observe(isStarted());
            if (effectGate394.accept()) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    public static void clearDebris() {
        for (Skyrocket sky : List.copyOf(getAbilities(Skyrocket.class))) sky.remove();
    }

    private Block supportAt(int x, int[] levels, int z) {
        if (!origin.isChunkLoaded(x >> 4, z >> 4)) return null;
        for (int by = levels[0]; by >= levels[1]; by--) {
            Block block = origin.getBlockAt(x, by, z);
            var gate2095 = BloodGate.Skyrocket_supportAt_gate1.observe(by + 1 >= origin.getMaxHeight());
            if (gate2095.probe == 2) gate2095 = gate2095.observe(block.getState() instanceof TileState);
            if (gate2095.probe == 3) gate2095 = gate2095.observe(block.isPassable());
            if (gate2095.accept()) continue;
            Block above = origin.getBlockAt(x, by + 1, z);
            if (above.isPassable() && !above.isLiquid() && !(above.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()))
                return block;
        }
        return null;
    }

    @Override public Object createNewComboInstance(Player player) { return new Skyrocket(player); }

    @Override public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_SKYROCKET);
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Skyrocket"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_Skyrocket_Enabled); }
    @Override public boolean consumesSustainedStamina() { return BloodGate.Skyrocket_consumesSustainedStamina.observe(landed).accept(); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Skyrocket.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Skyrocket.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Skyrocket.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Skyrocket.isIgniteAbility; }
}
