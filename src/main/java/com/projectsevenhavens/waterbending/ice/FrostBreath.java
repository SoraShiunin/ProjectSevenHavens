package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.waterbending.WaterPace;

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
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
    private final World castWorld;
    private int lastSnow = -32;
    private final int startingSlot;
    private static final Set<java.util.UUID> STARTING = new HashSet<>();
    private final Set<LivingEntity> affected = new HashSet<>();

    public FrostBreath(Player player) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        startingSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();

        if (bPlayer != null && bPlayer.canBend(this) && !hasAbility(player, FrostBreath.class)) {
            setFields();
            final Location eye = player.getEyeLocation();
            if (loaded(eye.getBlock()) && !biomeList.contains(eye.getBlock().getBiome().toString().toUpperCase())
                    && STARTING.add(player.getUniqueId())) {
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

        chargeTicks = Math.clamp(Math.ceilDiv(getConfig().getLong("Abilities.Water.FrostBreath.ChargeTime", 1500), 50), 1, 200);
        iceBlocks = getConfig().getBoolean("Abilities.Water.FrostBreath.Ice.Enabled");
        holdTicks = Math.clamp(getConfig().getInt("Abilities.Water.FrostBreath.Ice.HoldTicks", 20), 1, 40);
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
        return lease != null && TempBlock.get(block) == lease && block.getType() == Material.ICE
                && block.getBlockData().equals(lease.getBlockData());
    }

    private boolean clear(Location from, Location to) {
        final World world = from.getWorld();
        if (world == null || world != to.getWorld() || world != player.getWorld() || !loaded(from.getBlock())) return false;
        org.bukkit.util.Vector offset = to.toVector().subtract(from.toVector());
        int steps = Math.max(1, (int) Math.ceil(offset.length() / .15));
        Location at = from.clone();
        offset.multiply(1.0 / steps);
        for (int i = 0; i < steps; i++) {
            at.add(offset);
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
        if (isRemoved() || !loaded(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
                || block.getState() instanceof org.bukkit.block.TileState) return;
        if (TerrainReactions.freezeHeld(this, block, () -> true)) return;
        final TempBlock old = frozen.get(block);
        final long now = System.currentTimeMillis();
        final long lifetime = Math.clamp(duration, 1, Long.MAX_VALUE - now - 1000);
        if (old != null) {
            if (liveIce(block, old) && old.getRevertTime() - now < lifetime) old.setRevertTime(lifetime);
            return;
        }
        if (frozen.size() >= 512 || TempBlock.isTempBlock(block) || !block.isPassable() || occupied(block)) return;
        final TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), lifetime, this)
            .surface(ElementalPart.ICE, null);
        if (isRemoved() || !liveIce(block, ice)) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return;
        }
        ice.setCanSuffocate(false);
        ice.setBendableSource(true);
        frozen.put(block, ice);
    }

    private void restrain(LivingEntity target) {
        if (restrained.size() >= 16 || !restrained.add(target)) return;
        var cuff = new FrostCuff(this, target, getRunningTicks() + holdTicks);
        if (isRemoved()) { cuff.close(); return; }
        cuffs.put(target, cuff);
        cuff.show();
    }

    private void updateHolds(long tick) {
        for (var target : List.copyOf(cuffs.keySet())) {
            var cuff = cuffs.get(target);
            if (cuff == null) continue;
            if (!hostile(target) || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
                    || !cuff.progress(tick)) {
                cuffs.remove(target);
                cuff.close();
            }
        }
    }

    private void ground(Location point) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            if (x * x + y * y + z * z >= 4) continue;
            Block block = point.getBlock().getRelative(x,y,z);
            if (!loaded(block)) continue;
            if (block.getType() == Material.WATER || frozen.containsKey(block)) {
                freeze(block, snowDuration);
                continue;
            }
            if (!snow || age - lastSnow < getConfig().getInt("Abilities.Water.FrostBreath.Snow.IntervalTicks", 32)
                    || TempBlock.isTempBlock(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
                    || !block.getType().isAir() && block.getType() != Material.SNOW || occupied(block)) continue;
            Block below = block.getRelative(0,-1,0);
            if (!loaded(below)) continue;
            if (!below.getType().isSolid() || isIce(below) || below.getType() == Material.LAVA) continue;
            var layer = block.getBlockData() instanceof org.bukkit.block.data.type.Snow existing
                    ? existing : (org.bukkit.block.data.type.Snow) Material.SNOW.createBlockData();
            if (block.getType() == Material.SNOW) {
                if (layer.getLayers() >= layer.getMaximumLayers()) continue;
                layer.setLayers(layer.getLayers() + 1);
            }
            if (getConfig().getBoolean("Abilities.Water.FrostBreath.Snow.Lasting", true)) block.setBlockData(layer);
            else new TempBlock(block, layer, snowDuration, this).setBendableSource(bendableSnow)
                    .surface(ElementalPart.ICE, null);
            lastSnow = age;
        }
    }

    private boolean hostile(LivingEntity target) {
        if (target == player || !target.isValid() || target.isDead() || target.getWorld() != castWorld
                || target.isInvulnerable() || BendingBoardManager.isTeammate(player, target)
                || target.hasMetadata("BendingImmunity") || target instanceof org.bukkit.entity.ArmorStand) return false;
        if (!(target instanceof Player other)) return true;
        return other.isOnline() && other.getWorld().getPVP() && player.canSee(other)
                && other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR
                && !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
    }
    private void frostScreen(Player target) {
        // The native vignette is a player cue. Never raise it to vanilla's damage threshold
        // or interfere with an existing powder-snow freeze.
        int next = Math.min(139, target.getMaxFreezeTicks() - 1);
        if (next <= target.getFreezeTicks() || target.getLocation().getBlock().getType() == Material.POWDER_SNOW
                || target.getEyeLocation().getBlock().getType() == Material.POWDER_SNOW) return;
        target.setFreezeTicks(next);
    }

    @Override public boolean isCollidable() { return !isRemoved() && abilLoc != null; }

    private void breathe() {
        abilLoc = null;
        Location eye = GeneralMethods.getBendingEye(player), previous = eye;
        var hit = new HashSet<Entity>();
        // Match each snow cloud to the visible spread without letting custom particles extend its range.
        double spread = Double.isFinite(particleExpansion) ? Math.max(0, particleExpansion) : .5;
        double reach = Math.clamp(spread * 2, .25, 1.5);
        double front = EffectTravel.reach(getRunningTicks() - firedAt, 1.25, Math.min(range, 16));
        for (int distance = 1; distance <= front; distance++) {
            Location point = eye.clone().add(eye.getDirection().multiply(distance));
            if (!loaded(point.getBlock()) || GeneralMethods.isRegionProtectedFromBuild(this, point)
                    || AirShield.blocksAttack(this, previous, point) || !clear(previous, point)) break;
            previous = point;
            ContactFields.intercept(this, point);
            if (isRemoved()) return;
            abilLoc = point;
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, point, reach)) {
                if (!(entity instanceof LivingEntity living) || hit.contains(living)
                        || !ProjectileContact.overlapsSphere(point, reach, living.getBoundingBox()) || !hostile(living)
                        || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())
                        || !clear(point, living.getLocation().add(0, living.getHeight() / 2, 0))) continue;
                hit.add(living);
                if (iceBlocks && (getRunningTicks() - firedAt) * 50 >= timeRequired) restrain(living);
                if (isRemoved()) return;
                if (frostEffect && affected.size() < 128 && affected.add(living)) {
                    living.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
                            Math.clamp(getConfig().getInt("Abilities.Water.FrostBreath.SlowTicks", 10), 1, holdTicks), 0));
                    if (isRemoved()) return;
                    if (!hostile(living) || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()) || isRemoved()) continue;
                    if (living instanceof Player target) frostScreen(target);
                    if (frostDamage > 0) DamageHandler.damageEntity(living, frostDamage, this);
                }
                if (isRemoved()) return;
                living.setFireTicks(0);
            }
            if (isRemoved()) return;
            ground(point);
            point.getWorld().spawnParticle(Particle.SNOWFLAKE, point, particleCount, spread, spread, spread, 0);
            if ((distance + getRunningTicks()) % 3 == 0)
                point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .025, .025, .025, .003);
        }
    }
    public boolean charging() { return firedAt < 0 && !isRemoved(); }

    public static void release(Player player) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        if (breath != null && breath.charging()) breath.remove();
    }

    public static void bindingChanged(Player player, int editedSlot) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        if (breath != null && editedSlot == breath.startingSlot + 1) breath.remove();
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
        if (isRemoved() || tick == lastTick) return;
        lastTick = tick;
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1)) || isRemoved()) {
            remove();
            return;
        }
        if (charging()) {
            if (!player.isSneaking() || player.getInventory().getHeldItemSlot() != startingSlot || bPlayer.isOnCooldown(this)) {
                remove();
                return;
            }
            if (tick < chargeTicks) {
                if (tick % 2 == 0) {
                    var eye = GeneralMethods.getBendingEye(player);
                    castWorld.spawnParticle(Particle.SNOWFLAKE, eye.add(eye.getDirection().multiply(.7)), 2,
                            .09, .09, .09, .01);
                }
                return;
            }
            if (!Stamina.spend(this, false) || isRemoved()) { remove(); return; }
            firedAt = tick;
            bPlayer.addCooldown(this);
            if (isRemoved()) return;
            castWorld.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_BREAK, .65f, 1.25f);
        }
        updateHolds(tick);
        if (isRemoved()) return;
        if (tick - firedAt > Math.max(1, Math.round(breathDuration / 50.0))) {
            abilLoc = null;
            if (cuffs.isEmpty()) remove();
            return;
        }
        if (tick == firedAt) return;
        if (!Stamina.spendForAction(this, "BreathTick") || isRemoved()) { remove(); return; }
        if (!cadence.due(tick, 50, WaterPace.ATTACK)) return;
        age++;
        frozen.entrySet().removeIf(entry -> {
            Block block = entry.getKey();
            TempBlock ice = entry.getValue();
            if (loaded(block) && liveIce(block, ice)) return false;
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return true;
        });
        breathe();
    }

    @Override
    public boolean isSneakAbility() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Enabled");
    }


    @Override
    public boolean isHarmlessAbility() {
        return false;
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
