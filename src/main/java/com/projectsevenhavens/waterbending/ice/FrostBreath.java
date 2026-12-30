package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;


import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.SubAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class FrostBreath extends IceAbility implements SubAbility {

    /* General config variables */
    @Attribute(Attribute.COOLDOWN)
    @DayNightFactor(invert = true)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    @DayNightFactor
    private long breathDuration;
    @Attribute(Attribute.RANGE)
    @DayNightFactor
    private double range;

    /* Frost effect config */
    private double frostDamage;
    private boolean frostEffect;

    private boolean iceBlocks;
    private int chargeTicks, holdTicks;
    private long timeRequired, firedAt = -1, lastTick = -1;
    private final HashMap<LivingEntity, FrostCuff> cuffs = new HashMap<>();
    private final Set<LivingEntity> restrained = new HashSet<>();

    /* Visuals config */
    private int particleCount;
    @Attribute(Attribute.WIDTH)
    @DayNightFactor
    private double particleExpansion;

    /* Snow tempblocks config */
    private boolean snow;
    private boolean bendableSnow;
    private long snowDuration;

    /* Non-config variables */
    Location abilLoc;
    List<String> biomeList = new ArrayList<>();
    private final HashMap<Block, TempBlock> frozen = new HashMap<>();
    private int age;
    private final long[] cadence = { BloodTuning.Water_Credit, -1, 0 };
    private final int[] footprint = new int[86];
    private final World castWorld;
    private int lastSnow;
    private final int startingSlot;
    private static final Set<java.util.UUID> STARTING = new HashSet<>();
    private final Set<LivingEntity> affected = new HashSet<>();

    public FrostBreath(Player player) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        startingSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();

        var gate2761 = BloodGate.FrostBreath_FrostBreath_gate1.observe(bPlayer != null);
        if (gate2761.probe == 2) gate2761 = gate2761.observe(bPlayer.canBend(this));
        if (gate2761.probe == 3) gate2761 = gate2761.observe(hasAbility(player, FrostBreath.class));
        if (gate2761.accept()) {
            setFields();
            final Location eye = player.getEyeLocation();
            var gate2762 = BloodGate.FrostBreath_FrostBreath_gate2.observe(loaded(eye.getBlock()));
            if (gate2762.probe == 2) gate2762 = gate2762.observe(biomeList.contains(eye.getBlock().getBiome().toString().toUpperCase()));
            if (gate2762.probe == 3) gate2762 = gate2762.observe(STARTING.add(player.getUniqueId()));
            if (gate2762.accept()) {
                try {
                    start(false);
                } finally {
                    STARTING.remove(player.getUniqueId());
                }
            }
        }
    }

    private void setFields() {
        /* Unspecified general config values */
        breathDuration = ConfigManager.getConfig().getLong("Abilities.Water.FrostBreath.BreathDuration");
        cooldown = ConfigManager.getConfig().getLong("Abilities.Water.FrostBreath.Cooldown");
        range = ConfigManager.getConfig().getDouble("Abilities.Water.FrostBreath.Range");

        /* Particle config values */
        particleCount = ConfigManager.getConfig().getInt("Abilities.Water.FrostBreath.Particle.ParticleCount");
        particleExpansion = ConfigManager.getConfig().getDouble("Abilities.Water.FrostBreath.Particle.ParticleExpansion");

        /* Frost effect config values */
        frostDamage = ConfigManager.getConfig().getDouble("Abilities.Water.FrostBreath.FrostEffect.Damage");
        frostEffect = ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.FrostEffect.Enabled");

        /* Snow config */
        snow = ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Snow.Enabled");
        bendableSnow = ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Snow.Bendable");
        snowDuration = ConfigManager.getConfig().getLong("Abilities.Water.FrostBreath.Snow.Duration");

        long charge = getConfig().getLong("Abilities.Water.FrostBreath.ChargeTime", BloodTuning.Read_Water_FrostBreath_ChargeTime);
        iceBlocks = getConfig().getBoolean("Abilities.Water.FrostBreath.Ice.Enabled");
        chargeTicks = BloodRules.waterfall_breath(charge, getConfig().getInt("Abilities.Water.FrostBreath.Ice.HoldTicks", BloodTuning.Read_Water_FrostBreath_Ice_HoldTicks), footprint);
        holdTicks = footprint[0];
        lastSnow = footprint[4];
        timeRequired = getConfig().getLong("Abilities.Water.FrostBreath.Ice.BreathTimeRequiredToFreeze");


        for (String s : ConfigManager.getConfig().getStringList("Abilities.Water.FrostBreath.DisallowedBiomes")) {
            biomeList.add(s);
        }
    }

    private boolean loaded(final Block block) {
        final World world = block.getWorld();
        return world == player.getWorld() && block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
                && world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    private boolean liveIce(final Block block, final TempBlock lease) {
        var policy = BloodGate.FrostBreath_liveIce;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> lease != null;
                case 2 -> TempBlock.get(block) == lease;
                case 3 -> block.getType() == Material.ICE;
                case 4 -> block.getBlockData().equals(lease.getBlockData());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean clear(Location from, Location to) {
        final World world = from.getWorld();
        if (world == null || world != to.getWorld() || world != player.getWorld() || !loaded(from.getBlock())) return false;
        org.bukkit.util.Vector offset = to.toVector().subtract(from.toVector());
        double[] delta = new double[3];
        int steps = BloodRules.winter_probe(offset.getX(), offset.getY(), offset.getZ(), delta);
        Location at = from.clone();
        for (int i = 0; i < steps; i++) {
            at.add(delta[0], delta[1], delta[2]);
            if (!GeneralMethods.projectileClear(world, at.toVector(), .03, block -> liveIce(block, frozen.get(block)))) return false;
        }
        return true;
    }

    private boolean occupied(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        return !center.getWorld().getNearbyEntities(center, .5, .5, .5, entity -> entity instanceof LivingEntity).isEmpty();
    }

    private void freeze(Block block, long duration) {
        if (!Reaction.COLD_FREEZES_WATER.enabled()) return;
        var gate2763 = BloodGate.FrostBreath_freeze_gate1.observe(isRemoved());
        if (gate2763.probe == 2) gate2763 = gate2763.observe(loaded(block));
        if (gate2763.probe == 3) gate2763 = gate2763.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
        if (gate2763.probe == 4) gate2763 = gate2763.observe(isRemoved() || !loaded(block) || block.getState() instanceof org.bukkit.block.TileState);
        if (gate2763.accept()) return;
        if (TerrainReactions.freezeHeld(this, block, () -> true)) return;
        if (isRemoved() || !loaded(block) || !Reaction.COLD_FREEZES_WATER.enabled()) return;
        final TempBlock old = frozen.get(block);
        final long now = System.currentTimeMillis();
        var decision1331 = BloodGate.FrostBreath_freeze_decision1.observe(old != null);
        if (decision1331.probe == 2) decision1331 = decision1331.observe(liveIce(block, old));
        boolean live = decision1331.accept();
        long lifetime = BloodRules.waterfall_freeze(duration, now, old != null, live,
                live ? old.getRevertTime() : 0, frozen.size() >= footprint[1]);
        if (lifetime == 0) return;
        if (old != null) {
            old.setRevertTime(lifetime);
            return;
        }
        if (block.getType() != Material.WATER) return;
        var current = TempBlock.get(block);
        var gate2764 = BloodGate.FrostBreath_freeze_gate2.observe(current == null
                ? TempBlock.hasRecoveryRecord(block) : !current.isExposedThaw());
        if (gate2764.probe == 2) gate2764 = gate2764.observe(block.isPassable());
        if (gate2764.probe == 3) gate2764 = gate2764.observe(occupied(block));
        if (gate2764.accept()) return;
        final TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), lifetime, this)
            .surface(ElementalPart.ICE, null);
        var gate2765 = BloodGate.FrostBreath_freeze_gate3.observe(isRemoved());
        if (gate2765.probe == 2) gate2765 = gate2765.observe(liveIce(block, ice));
        if (gate2765.accept()) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return;
        }
        ice.setCanSuffocate(false);
        ice.setBendableSource(true);
        frozen.put(block, ice);
    }

    private void restrain(LivingEntity target) {
        var gate2766 = BloodGate.FrostBreath_restrain_gate1.observe(restrained.size() >= footprint[2]);
        if (gate2766.probe == 2) gate2766 = gate2766.observe(restrained.add(target));
        if (gate2766.accept()) return;
        var cuff = new FrostCuff(this, target, getRunningTicks(), holdTicks, new double[6]);
        if (isRemoved()) { cuff.close(); return; }
        cuffs.put(target, cuff);
        cuff.show();
    }

    private void updateHolds(long tick) {
        for (var target : List.copyOf(cuffs.keySet())) {
            var cuff = cuffs.get(target);
            if (cuff == null) continue;
            var gate2767 = BloodGate.FrostBreath_updateHolds_gate1.observe(hostile(target));
            if (gate2767.probe == 2) gate2767 = gate2767.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
            if (gate2767.probe == 3) gate2767 = gate2767.observe(cuff.progress(tick));
            if (gate2767.accept()) {
                cuffs.remove(target);
                cuff.close();
            }
        }
    }

    private void ground(Location point) {
        int checkedAge = 0, checkedLast = 0, checkedInterval = 0;
        boolean checked = false, due = false;
        for (int p = 5; p < footprint.length; p += 3) {
            Block block = point.getBlock().getRelative(footprint[p], footprint[p+1], footprint[p+2]);
            if (!loaded(block)) continue;
            var gate2768 = BloodGate.FrostBreath_ground_gate1.observe(block.getType() == Material.WATER);
            if (gate2768.probe == 2) gate2768 = gate2768.observe(frozen.containsKey(block));
            if (gate2768.accept()) {
                freeze(block, snowDuration);
                continue;
            }
            if (!snow) continue;
            int interval = getConfig().getInt("Abilities.Water.FrostBreath.Snow.IntervalTicks",
                    BloodTuning.Read_Water_FrostBreath_Snow_IntervalTicks);
            var gate2769 = BloodGate.FrostBreath_ground_gate2.observe(checked);
            if (gate2769.probe == 2) gate2769 = gate2769.observe(checkedAge != age);
            if (gate2769.probe == 3) gate2769 = gate2769.observe(checkedLast != lastSnow);
            if (gate2769.probe == 4) gate2769 = gate2769.observe(checkedInterval != interval);
            if (gate2769.accept()) {
                checked = true;
                checkedAge = age;
                checkedLast = lastSnow;
                checkedInterval = interval;
                due = BloodRules.waterfall_snow(age, lastSnow, interval, 0, 1) != 0;
            }
            var gate2770 = BloodGate.FrostBreath_ground_gate3.observe(due);
            if (gate2770.probe == 2) gate2770 = gate2770.observe(TempBlock.isTempBlock(block));
            if (gate2770.probe == 3) gate2770 = gate2770.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
            if (gate2770.probe == 4) gate2770 = gate2770.observe(block.getType().isAir());
            if (gate2770.probe == 5) gate2770 = gate2770.observe(block.getType() != Material.SNOW);
            if (gate2770.probe == 6) gate2770 = gate2770.observe(occupied(block));
            if (gate2770.accept()) continue;
            Block below = block.getRelative(0,-1,0);
            if (!loaded(below)) continue;
            var gate2771 = BloodGate.FrostBreath_ground_gate4.observe(below.getType().isSolid());
            if (gate2771.probe == 2) gate2771 = gate2771.observe(isIce(below));
            if (gate2771.probe == 3) gate2771 = gate2771.observe(below.getType() == Material.LAVA);
            if (gate2771.accept()) continue;
            var layer = block.getBlockData() instanceof org.bukkit.block.data.type.Snow existing
                    ? existing : (org.bukkit.block.data.type.Snow) Material.SNOW.createBlockData();
            if (block.getType() == Material.SNOW) {
                int layers = BloodRules.waterfall_snow(age, age, 0, layer.getLayers(), layer.getMaximumLayers());
                if (layers == 0) continue;
                layer.setLayers(layers);
            }
            if (getConfig().getBoolean("Abilities.Water.FrostBreath.Snow.Lasting", BloodTuning.Read_Water_FrostBreath_Snow_Lasting)) block.setBlockData(layer);
            else new TempBlock(block, layer, snowDuration, this).setBendableSource(bendableSnow)
                    .surface(ElementalPart.ICE, null);
            lastSnow = age;
        }
    }

    private boolean hostile(LivingEntity target) {
        var gate2772 = BloodGate.FrostBreath_hostile_gate1.observe(target == player);
        if (gate2772.probe == 2) gate2772 = gate2772.observe(target.isValid());
        if (gate2772.probe == 3) gate2772 = gate2772.observe(target.isDead());
        if (gate2772.probe == 4) gate2772 = gate2772.observe(target.getWorld() != castWorld);
        if (gate2772.probe == 5) gate2772 = gate2772.observe(target.isInvulnerable());
        if (gate2772.probe == 6) gate2772 = gate2772.observe(BendingBoardManager.isTeammate(player, target));
        if (gate2772.probe == 7) gate2772 = gate2772.observe(target.hasMetadata("BendingImmunity"));
        if (gate2772.probe == 8) gate2772 = gate2772.observe(target instanceof org.bukkit.entity.ArmorStand);
        if (gate2772.accept()) return false;
        if (!(target instanceof Player other)) return true;
        var decision1332 = BloodGate.FrostBreath_hostile_decision1.observe(other.isOnline());
        if (decision1332.probe == 2) decision1332 = decision1332.observe(other.getWorld().getPVP());
        if (decision1332.probe == 3) decision1332 = decision1332.observe(player.canSee(other));
        if (decision1332.probe == 4) decision1332 = decision1332.observe(other.getGameMode() != GameMode.CREATIVE);
        if (decision1332.probe == 5) decision1332 = decision1332.observe(other.getGameMode() != GameMode.SPECTATOR);
        if (decision1332.probe == 6) decision1332 = decision1332.observe(com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
        return decision1332.accept();
    }
    private void frostScreen(Player target) {
        // The native vignette is a player cue. Never raise it to vanilla's damage threshold
        // or interfere with an existing powder-snow freeze.
        int maximum = target.getMaxFreezeTicks(), current = target.getFreezeTicks();
        int next = BloodRules.waterfall_screen(maximum, current);
        var gate2773 = BloodGate.FrostBreath_frostScreen_gate1.observe(next == current);
        if (gate2773.probe == 2) gate2773 = gate2773.observe(target.getLocation().getBlock().getType() == Material.POWDER_SNOW);
        if (gate2773.probe == 3) gate2773 = gate2773.observe(target.getEyeLocation().getBlock().getType() == Material.POWDER_SNOW);
        if (gate2773.accept()) return;
        target.setFreezeTicks(next);
    }

    @Override public boolean isCollidable() {
        var policy = BloodGate.FrostBreath_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> abilLoc != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void breathe() {
        abilLoc = null;
        Location eye = GeneralMethods.getBendingEye(player), previous = eye;
        var hit = new HashSet<Entity>();
        // Match each snow cloud to the visible spread without letting custom particles extend its range.
        var aim = eye.getDirection();
        double[] clouds = new double[67];
        int count = BloodRules.waterfall_cloud(getRunningTicks(), firedAt, timeRequired, iceBlocks, range, particleExpansion,
                aim.getX(), aim.getY(), aim.getZ(), clouds);
        double spread = clouds[0], reach = clouds[1];
        for (int distance = 1; distance <= count; distance++) {
            int p = 2 + (distance - 1) * 3;
            Location point = eye.clone().add(clouds[p], clouds[p + 1], clouds[p + 2]);
            var gate2774 = BloodGate.FrostBreath_breathe_gate1.observe(loaded(point.getBlock()));
            if (gate2774.probe == 2) gate2774 = gate2774.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate2774.probe == 3) gate2774 = gate2774.observe(AirShield.blocksAttack(this, previous, point));
            if (gate2774.probe == 4) gate2774 = gate2774.observe(clear(previous, point));
            if (gate2774.accept()) break;
            previous = point;
            ContactFields.intercept(this, point);
            if (isRemoved()) return;
            abilLoc = point;
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, point, reach)) {
                if (!(entity instanceof LivingEntity living)) continue;
                var liveBranch718 = BloodGate.FrostBreath_breathe_branch1.observe(hit.contains(living));
                if (liveBranch718.probe == 2) liveBranch718 = liveBranch718.observe(ProjectileContact.overlapsSphere(point, reach, living.getBoundingBox()));
                if (liveBranch718.probe == 3) liveBranch718 = liveBranch718.observe(hostile(living));
                if (liveBranch718.probe == 4) liveBranch718 = liveBranch718.observe(GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
                if (liveBranch718.probe == 5) liveBranch718 = liveBranch718.observe(clear(point, living.getLocation().add(0, living.getHeight() / 2, 0)));
                if (liveBranch718.accept()) continue;
                hit.add(living);
                if (clouds[50] != 0) restrain(living);
                if (isRemoved()) return;
                var gate2775 = BloodGate.FrostBreath_breathe_gate2.observe(frostEffect);
                if (gate2775.probe == 2) gate2775 = gate2775.observe(affected.size() < footprint[3]);
                if (gate2775.probe == 3) gate2775 = gate2775.observe(affected.add(living));
                if (gate2775.accept()) {
                    int[] effect = new int[1];
                    boolean hurt = BloodRules.waterfall_effect(getConfig().getInt("Abilities.Water.FrostBreath.SlowTicks",
                            BloodTuning.Read_Water_FrostBreath_SlowTicks), holdTicks, frostDamage, effect);
                    living.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
                            effect[0], 0));
                    if (isRemoved()) return;
                    var gate2776 = BloodGate.FrostBreath_breathe_gate3.observe(hostile(living));
                    if (gate2776.probe == 2) gate2776 = gate2776.observe(GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
                    if (gate2776.probe == 3) gate2776 = gate2776.observe(isRemoved());
                    if (gate2776.accept()) continue;
                    if (living instanceof Player target) frostScreen(target);
                    if (hurt) DamageHandler.damageEntity(living, frostDamage, this);
                }
                if (isRemoved()) return;
                living.setFireTicks(0);
            }
            if (isRemoved()) return;
            ground(point);
            point.getWorld().spawnParticle(Particle.SNOWFLAKE, point, particleCount, spread, spread, spread, 0);
            if (clouds[50 + distance] != 0)
                point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .025, .025, .025, .003);
        }
    }
    public boolean charging() {
        var policy = BloodGate.FrostBreath_charging;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> firedAt < 0;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void release(Player player) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        var liveBranch719 = BloodGate.FrostBreath_release_branch1.observe(breath != null);
        if (liveBranch719.probe == 2) liveBranch719 = liveBranch719.observe(breath.charging());
        if (liveBranch719.accept()) breath.remove();
    }

    public static void bindingChanged(Player player, int editedSlot) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        var effectGate528 = BloodGate.FrostBreath_bindingChanged_effect1.observe(breath != null);
        if (effectGate528.probe == 2) effectGate528 = effectGate528.observe(editedSlot == breath.startingSlot + 1);
        if (effectGate528.accept()) breath.remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        var holds = List.copyOf(cuffs.values());
        cuffs.clear();
        try { holds.forEach(FrostCuff::close); }
        finally { super.remove(); }
    }

    @Override
    public void progress() {
        long tick = getRunningTicks();
        var gate2777 = BloodGate.FrostBreath_progress_gate1.observe(isRemoved());
        if (gate2777.probe == 2) gate2777 = gate2777.observe(tick == lastTick);
        if (gate2777.accept()) return;
        lastTick = tick;
        var gate2778 = BloodGate.FrostBreath_progress_gate2.observe(player.isOnline());
        if (gate2778.probe == 2) gate2778 = gate2778.observe(player.isDead());
        if (gate2778.probe == 3) gate2778 = gate2778.observe(player.getWorld() != castWorld);
        if (gate2778.probe == 4) gate2778 = gate2778.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate2778.probe == 5) gate2778 = gate2778.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1)));
        if (gate2778.probe == 6) gate2778 = gate2778.observe(isRemoved());
        if (gate2778.accept()) {
            remove();
            return;
        }
        int phase = BloodRules.finalchilling_breath(tick, firedAt, chargeTicks, breathDuration);
        if (phase >= 10) {
            phase -= 10;
            var gate2779 = BloodGate.FrostBreath_progress_gate3.observe(player.isSneaking());
            if (gate2779.probe == 2) gate2779 = gate2779.observe(player.getInventory().getHeldItemSlot() != startingSlot);
            if (gate2779.probe == 3) gate2779 = gate2779.observe(bPlayer.isOnCooldown(this));
            if (gate2779.accept()) {
                remove();
                return;
            }
            if (phase < 2) {
                if (phase == 1) {
                    var eye = GeneralMethods.getBendingEye(player);
                    castWorld.spawnParticle(Particle.SNOWFLAKE, eye.add(eye.getDirection().multiply(.7)), 2,
                            .09, .09, .09, .01);
                }
                return;
            }
            var gate2780 = BloodGate.FrostBreath_progress_gate4.observe(Stamina.spend(this, false));
            if (gate2780.probe == 2) gate2780 = gate2780.observe(isRemoved());
            if (gate2780.accept()) { remove(); return; }
            firedAt = tick;
            bPlayer.addCooldown(this);
            if (isRemoved()) return;
            castWorld.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_BREAK, .65f, 1.25f);
        }
        updateHolds(tick);
        if (isRemoved()) return;
        var decision1333 = BloodGate.FrostBreath_progress_decision1.observe(phase == 3);
        if (decision1333.probe == 2) decision1333 = decision1333.observe(Stamina.spendForAction(this, "BreathTick"));
        if (decision1333.probe == 3) decision1333 = decision1333.observe(isRemoved());
        boolean paid = decision1333.accept();
        switch (BloodRules.finalchilling_fire(phase, !cuffs.isEmpty(), paid, tick, BloodTuning.Water_AttackRate, cadence)) {
            case -2 -> { remove(); return; }
            case -1 -> { abilLoc = null; remove(); return; }
            case 1 -> { abilLoc = null; return; }
            case 0 -> { return; }
        }
        age = (int) cadence[2];
        frozen.entrySet().removeIf(entry -> {
            Block block = entry.getKey();
            TempBlock ice = entry.getValue();
            var gate2781 = BloodGate.FrostBreath_progress_gate5.observe(loaded(block));
            if (gate2781.probe == 2) gate2781 = gate2781.observe(liveIce(block, ice));
            if (gate2781.accept()) return false;
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return true;
        });
        breathe();
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.FrostBreath.isSneakAbility;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Enabled");
    }


    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.FrostBreath.isHarmlessAbility;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public String getName() {
        return "FrostBreath";
    }

    @Override
    public Location getLocation() {
        if (this.abilLoc != null) {
            return this.abilLoc;
        } else {
            return null;
        }
    }

    @Override
    public String getDescription() {
        return ConfigManager.languageConfig.get().getString("Abilities.Water.FrostBreath.Description");
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("Abilities.Water.FrostBreath.Instructions");
    }


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FROST;
    }
}
