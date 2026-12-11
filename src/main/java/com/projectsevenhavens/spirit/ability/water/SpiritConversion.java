package com.projectsevenhavens.spirit.ability.water;

import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.WaterAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

abstract class SpiritConversion extends WaterAbility {
    private final boolean light;
    private World castWorld;
    private int castSlot;
    private LivingEntity target;
    private boolean setElement;
    private double maximumHealthRatio;
    private int effectDuration, effectLevel, playerEffectDuration, playerEffectLevel;
    private double damage, playerDamage;
    private long charge;

    SpiritConversion(Player caster, boolean light) {
        super(caster);
        this.light = light;
    }

    protected final void prepare(Player caster) {
        if (bPlayer == null || hasAbility(caster, Corrupt.class) || hasAbility(caster, Purify.class)
                || MultiAbilityManager.hasMultiAbilityBound(caster) || !bPlayer.canBend(this)) return;
        castWorld = caster.getWorld();
        castSlot = caster.getInventory().getHeldItemSlot();
        var config = SpiritModule.getConfig();
        String path = "Abilities.Spirits.Water." + getName() + ".";
        long duration = Math.max(50, config.getLong(path + "Duration", 12000));
        configure(Math.clamp(config.getDouble(path + "Range", 10), 1, 32), duration, config.getLong(path + "Cooldown", 2000));
        charge = Math.clamp(config.getLong(path + "Charge", duration / 2), 1, duration);
        setElement = config.getBoolean(path + "SetElement", true);
        maximumHealthRatio = Math.clamp(config.getDouble(path + "MaximumHealthRatio", 1), 0, 1);
        effectDuration = Math.clamp(config.getInt(path + "PotionDuration", 200), 1, 12000);
        effectLevel = Math.clamp(config.getInt(path + "PotionLevel", 1), 0, 10);
        playerEffectDuration = Math.clamp(config.getInt(path + "PlayerPotionDuration", 300), 1, 12000);
        playerEffectLevel = Math.clamp(config.getInt(path + "PlayerPotionLevel", 2), 0, 10);
        damage = config.getDouble(path + "Damage", 4);
        playerDamage = config.getDouble(path + "PlayerDamage", 7);
        Location eye = caster.getEyeLocation();
        if (!loaded(eye) || !canCastHere()) return;
        var hit = caster.getWorld().rayTraceEntities(eye, eye.getDirection(), range(), .35,
                entity -> entity instanceof LivingEntity living && eligible(living));
        if (hit != null && hit.getHitEntity() instanceof LivingEntity living) {
            target = living;
            start(false);
        }
    }

    private boolean ownsGesture() {
        return player.isOnline() && !player.isDead() && player.getWorld() == castWorld
                && player.getInventory().getHeldItemSlot() == castSlot
                && !MultiAbilityManager.hasMultiAbilityBound(player)
                && getName().equalsIgnoreCase(bPlayer.getAbilities().get(castSlot)) && canCastHere();
    }

    private boolean canCastHere() {
        Location origin = player.getLocation();
        return loaded(origin) && !GeneralMethods.isRegionProtectedFromBuild(this, origin);
    }

    private boolean hostile(LivingEntity living) {
        return (!(living instanceof Player recipient) || recipient.getGameMode() != GameMode.CREATIVE)
                && Methods.canTargetOpponent(player, living, this);
    }

    private static boolean loaded(Location point) {
        World world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean eligible(LivingEntity living) {
        if (living instanceof Player recipient && (!recipient.isOnline() || recipient.getGameMode() == GameMode.SPECTATOR)) return false;
        if (living == null || living == player || living instanceof ArmorStand || !living.isValid() || living.isDead()
                || living.getWorld() != castWorld) return false;
        Location feet = living.getLocation();
        Location contact = living.getBoundingBox().getCenter().toLocation(castWorld);
        Location eye = player.getEyeLocation();
        return loaded(eye) && loaded(feet) && loaded(contact)
                && feet.distanceSquared(player.getLocation()) <= range() * range()
                && player.hasLineOfSight(living) && !GeneralMethods.isRegionProtectedFromBuild(this, feet)
                && (light || hostile(living));
    }

    @Override
    public void progress() {
        long elapsed = System.currentTimeMillis() - getStartTime();
        if (!ownsGesture() || !bPlayer.canBendIgnoreCooldowns(this) || elapsed > duration() || !eligible(target)) {
            remove();
            return;
        }
        boolean ready = elapsed >= charge;
        if (player.isSneaking()) {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR,
                    new TextComponent(getName() + " " + Math.min(100, elapsed * 100 / charge) + "%" + (ready ? " | Ready" : "")));
            double angle = elapsed / 180d;
            Location point = target.getLocation().add(Math.cos(angle) * .8, .4 + elapsed % 1600 / 1000d, Math.sin(angle) * .8);
            if (loaded(point) && !GeneralMethods.isRegionProtectedFromBuild(this, point)) {
                target.getWorld().spawnParticle(Particle.DUST, point, 2, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(light ? 0x9bfffa : 0xc12cb0), ready ? 1.3f : .8f));
            }
            return;
        }
        if (ready && Stamina.spend(this, false)) {
            applyConversion();
            bPlayer.addCooldown(this);
        }
        remove();
    }

    private void applyConversion() {
        Location at = target.getLocation();
        boolean playerTarget = target instanceof Player;
        if (playerTarget ? setElement && convertPlayer((Player) target) : convertMob()) {
            at.getWorld().spawnParticle(playerTarget ? (light ? Particle.FIREWORK : Particle.WITCH) : Particle.PORTAL,
                    at, playerTarget ? 3 : 8, .5, .5, .5, 0);
            return;
        }
        int ticks = playerTarget && setElement ? playerEffectDuration : effectDuration;
        int level = playerTarget && setElement ? playerEffectLevel : effectLevel;
        if (light) {
            for (PotionEffectType type : new PotionEffectType[]{PotionEffectType.REGENERATION, PotionEffectType.HASTE, PotionEffectType.SPEED}) {
                target.addPotionEffect(new PotionEffect(type, ticks, level));
            }
        } else {
            double hitDamage = playerTarget && setElement ? playerDamage : damage;
            if (!(hitDamage > 0) || !DamageHandler.damageEntityConfirmed(target, hitDamage, this)) return;
            if (target.isValid() && !target.isDead()) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, level));
            }
        }
        at.getWorld().spawnParticle(light ? Particle.FIREWORK : Particle.WITCH, at, 3, .5, .5, .5, 0);
    }

    private boolean canTransformTarget() {
        if (!ownsGesture() || !eligible(target) || !hostile(target)) return false;
        var health = target.getAttribute(Attribute.MAX_HEALTH);
        return health != null && target.getHealth() <= health.getValue() * maximumHealthRatio;
    }

    private boolean convertPlayer(Player recipient) {
        if (!canTransformTarget()) return false;
        BendingPlayer bending = BendingPlayer.getBendingPlayer(recipient);
        var previous = light ? SpiritElement.DARK : SpiritElement.LIGHT;
        var next = light ? SpiritElement.LIGHT : SpiritElement.DARK;
        if (bending == null || !bending.hasElement(previous)) return false;
        bending.getElements().remove(previous);
        if (!bending.hasElement(next)) bending.addElement(next);
        bending.saveElements();
        bending.removeUnusableAbilities();
        recipient.sendMessage(next.getColor() + "You are now a " + next.getName() + ".");
        return true;
    }

    private boolean convertMob() {
        if (!canTransformTarget() || !canReplaceMob()) return false;
        Entity replacement = target.getWorld().spawnEntity(target.getLocation(), replacementType());
        if (!(replacement instanceof LivingEntity next) || !next.isValid() || next.isDead() || !canTransformTarget() || !canReplaceMob()) {
            replacement.remove();
            return false;
        }
        if (next instanceof Sheep sheep) {
            DyeColor[] colors = {DyeColor.PINK, DyeColor.LIGHT_BLUE, DyeColor.WHITE};
            sheep.setColor(colors[ThreadLocalRandom.current().nextInt(colors.length)]);
        }
        next.setRemoveWhenFarAway(target.getRemoveWhenFarAway());
        next.setPersistent(target.isPersistent());
        target.remove();
        return true;
    }

    private boolean canReplaceMob() {
        if (!(light ? target instanceof Monster : target instanceof Animals || target instanceof Villager || target instanceof Allay)
                || target.isInvulnerable() || target.getCustomName() != null || target.isInsideVehicle()
                || !target.getPassengers().isEmpty() || !target.getScoreboardTags().isEmpty()
                || !target.getPersistentDataContainer().isEmpty()
                || target instanceof Tameable pet && pet.isTamed()
                || target instanceof Mob mob && mob.isLeashed()
                || target instanceof Villager villager && villager.getVillagerExperience() > 0) return false;
        switch (target.getType()) {
            case WITHER, ENDER_DRAGON, WARDEN, ELDER_GUARDIAN -> { return false; }
            default -> { }
        }
        if (target instanceof InventoryHolder holder) {
            for (ItemStack item : holder.getInventory().getContents()) if (!empty(item)) return false;
        }
        var gear = target.getEquipment();
        if (gear == null) return true;
        for (ItemStack item : gear.getArmorContents()) if (!empty(item)) return false;
        ItemStack held = gear.getItemInMainHand();
        return empty(gear.getItemInOffHand()) && (empty(held) || (!held.hasItemMeta()
                && gear.getItemInMainHandDropChance() < 1 && switch (target.getType()) {
            case SKELETON, STRAY, BOGGED -> held.getType() == org.bukkit.Material.BOW;
            case ZOMBIFIED_PIGLIN -> held.getType() == org.bukkit.Material.GOLDEN_SWORD;
            default -> false;
        }));
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private EntityType replacementType() {
        return light ? switch (target.getType()) {
            case ZOMBIE_VILLAGER -> EntityType.VILLAGER;
            case ZOMBIFIED_PIGLIN -> EntityType.PIG;
            case SKELETON -> EntityType.COW;
            case STRAY -> EntityType.RABBIT;
            case HUSK -> EntityType.CHICKEN;
            case DROWNED -> EntityType.DOLPHIN;
            case WITCH -> EntityType.CAT;
            default -> ThreadLocalRandom.current().nextInt(100) < 2 ? EntityType.ALLAY : EntityType.SHEEP;
        } : switch (target.getType()) {
            case PIG -> EntityType.ZOMBIFIED_PIGLIN;
            case COW -> EntityType.SKELETON;
            case RABBIT -> EntityType.STRAY;
            case CHICKEN -> EntityType.HUSK;
            case CAT -> EntityType.WITCH;
            case VILLAGER -> EntityType.ZOMBIE_VILLAGER;
            default -> EntityType.VEX;
        };
    }

    @Override public String getAuthor() { return "Prride"; }
    @Override public Location getLocation() { return target == null ? null : target.getLocation(); }
    protected abstract void configure(double range, long duration, long cooldown);
    protected abstract double range();
    protected abstract long duration();
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}