package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.SubAbility;
import com.projectsevenhavens.ability.util.Collision;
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
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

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

    /* Ice tempblocks config */
    private boolean iceBlocks;
    @Attribute("IceDuration")
    @DayNightFactor
    private long iceDuration;
    private boolean iceDamage;
    long timeRequired;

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
    private final java.util.Set<Block> frozenWater = new java.util.HashSet<>();
    private int age;
    private final World castWorld;
    private int lastSnow;
    private final int startingSlot;
    private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    HashMap<Entity, Long> breathTime = new HashMap<Entity, Long>();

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
                    start();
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

        /* Ice Tempblocks Config */
        iceBlocks = ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Ice.Enabled");
        iceDuration = ConfigManager.getConfig().getLong("Abilities.Water.FrostBreath.Ice.BlockDuration");
        iceDamage = ConfigManager.getConfig().getBoolean("Abilities.Water.FrostBreath.Ice.Damage");
        timeRequired = ConfigManager.getConfig().getLong("Abilities.Water.FrostBreath.Ice.BreathTimeRequiredToFreeze");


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
            final BoundingBox sample = BoundingBox.of(at.toVector(), .03, .03, .03);
            for (int x = Location.locToBlock(sample.getMinX()); x <= Location.locToBlock(sample.getMaxX()); x++) {
                for (int z = Location.locToBlock(sample.getMinZ()); z <= Location.locToBlock(sample.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = Location.locToBlock(sample.getMinY()); y <= Location.locToBlock(sample.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        final Block block = world.getBlockAt(x, y, z);
                        if (!block.isPassable() && !liveIce(block, this.frozen.get(block))
                                && block.getBoundingBox().overlaps(sample)) return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean occupied(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        return !center.getWorld().getNearbyEntities(center, .5, .5, .5, entity -> entity instanceof LivingEntity).isEmpty();
    }

    private void freeze(Block block, long duration, boolean water) {
        if (isRemoved() || !loaded(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
                || block.getState() instanceof org.bukkit.block.TileState) return;
        final TempBlock old = frozen.get(block);
        final long now = System.currentTimeMillis();
        final long lifetime = Math.clamp(duration, 1, Long.MAX_VALUE - now - 1000);
        if (old != null) {
            if (liveIce(block, old) && old.getRevertTime() - now < lifetime) old.setRevertTime(lifetime);
            return;
        }
        if (frozen.size() >= 512 || TempBlock.isTempBlock(block) || !block.isPassable() || occupied(block)) return;
        final TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), lifetime, this);
        if (isRemoved() || !liveIce(block, ice)) {
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return;
        }
        ice.setCanSuffocate(!water && iceDamage);
        ice.setBendableSource(water);
        frozen.put(block, ice);
        if (water) frozenWater.add(block);
    }

    private void cage(LivingEntity target) {
        Block feet = target.getLocation().getBlock();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 2; y++) for (int z = -1; z <= 1; z++) {
            if (y == 2 ? x != 0 || z != 0 : x != 0 && y != 0 && z != 0) continue;
            Block block = feet.getRelative(x,y,z);
            if (loaded(block) && !occupied(block)) {
                boolean water = block.getType() == Material.WATER || frozenWater.contains(block);
                freeze(block, water ? snowDuration : iceDuration, water);
            }
        }
    }

    private void ground(Location point) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            if (x * x + y * y + z * z >= 4) continue;
            Block block = point.getBlock().getRelative(x,y,z);
            if (!loaded(block)) continue;
            if (block.getType() == Material.WATER || frozenWater.contains(block)) {
                freeze(block, snowDuration, true);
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
            else new TempBlock(block, layer, snowDuration, this).setBendableSource(bendableSnow);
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
    private void breathe() {
        Location eye = player.getEyeLocation(), previous = eye;
        var hit = new java.util.HashSet<Entity>();
        for (int distance = 1; distance <= Math.min(range, 16); distance++) {
            Location point = eye.clone().add(eye.getDirection().multiply(distance));
            if (!loaded(point.getBlock()) || GeneralMethods.isRegionProtectedFromBuild(this, point)
                    || AirShield.blocksAttack(this, previous, point) || !clear(previous, point)) break;
            previous = point;
            abilLoc = point;
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(point, 1.5 + distance * .01)) {
                if (!(entity instanceof LivingEntity living) || !hostile(living) || hit.contains(living)
                        || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())
                        || !clear(point, living.getLocation().add(0, living.getHeight() / 2, 0))) continue;
                hit.add(living);
                if (iceBlocks && age >= timeRequired / 50) cage(living);
                if (frostEffect) {
                    living.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
                            Math.clamp(getConfig().getInt("Abilities.Water.FrostBreath.SlowTicks", 80), 1, 12000), 5));
                    if (isRemoved()) return;
                    if (breathTime.size() < 128 && !breathTime.containsKey(living)) {
                        living.setFreezeTicks(Math.max(139, living.getFreezeTicks()));
                        breathTime.put(living, (long) age);
                        if (frostDamage > 0) DamageHandler.damageEntity(living, frostDamage, this);
                    }
                }
                if (isRemoved()) return;
                living.setFireTicks(0);
            }
            if (isRemoved()) return;
            ground(point);
            double spread = Math.max(0, particleExpansion);
            point.getWorld().spawnParticle(Particle.SNOWFLAKE, point, particleCount, spread, spread, spread, 0);
            for (int color : new int[]{0xdcdcdc, 0x9696ff})
                point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(color), color == 0xdcdcdc ? .6F : .7F));
        }
    }
    public static void release(Player player) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        if (breath != null && !breath.isRemoved()) breath.endBreath();
    }

    public static void bindingChanged(Player player, int editedSlot) {
        FrostBreath breath = getAbility(player, FrostBreath.class);
        if (breath != null && editedSlot == breath.startingSlot + 1) breath.endBreath();
    }

    private void endBreath() {
        if (isRemoved()) return;
        remove();
        if (player.isOnline()) bPlayer.addCooldown(this);
    }

    @Override
    public void progress() {
        if (!player.isSneaking() || !player.isOnline() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1))
                || getRunningTicks() >= Math.max(1, Math.round(breathDuration / 50.0))
                || isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "BreathTick")) {
            endBreath();
            return;
        }

        age++;
        breathTime.entrySet().removeIf(entry -> entry.getValue() + 10 <= age);
        frozen.entrySet().removeIf(entry -> {
            Block block = entry.getKey();
            TempBlock ice = entry.getValue();
            if (loaded(block) && liveIce(block, ice)) return false;
            com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
            return true;
        });
        frozenWater.retainAll(frozen.keySet());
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

}
