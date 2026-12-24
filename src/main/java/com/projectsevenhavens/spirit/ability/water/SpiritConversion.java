package com.projectsevenhavens.spirit.ability.water;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.waterbending.WaterPace;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.waterbending.blood.BloodControl;
import com.projectsevenhavens.waterbending.blood.Bloodbending;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.WaterAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.ChatUtil;

public abstract class SpiritConversion extends WaterAbility {
    // Reserve before any hooks run, including AbilityStartEvent, which precedes core registration.
    private static final Map<UUID, SpiritConversion> ACTIVE = new HashMap<>();
    private final boolean light;
    private boolean preparing, cancelled, closing, settling;
    private EffectTravel.Flight energy;
    private World castWorld;
    private int castSlot;
    private LivingEntity target;
    private boolean setElement;
    private double maximumHealthRatio;
    private int effectDuration, effectLevel, playerEffectDuration, playerEffectLevel;
    private double damage, playerDamage;
    private long chargeTicks;

    SpiritConversion(Player caster, boolean light) {
        super(caster);
        this.light = light;
    }

    protected final void prepare(Player caster) {
        if (bPlayer == null || ACTIVE.putIfAbsent(caster.getUniqueId(), this) != null) return;
        castWorld = caster.getWorld();
        castSlot = caster.getInventory().getHeldItemSlot();
        boolean accepted = false;
        try {
            if (!ownsGesture() || !bPlayer.canBend(this)) return;
            configureCast();
            Location eye = GeneralMethods.getBendingEye(caster);
            if (!Double.isFinite(range()) || !loaded(eye) || !ownsGesture()) return;
            var hit = castWorld.rayTraceEntities(eye, eye.getDirection(), range(), .35,
                    entity -> entity instanceof LivingEntity living && eligible(living));
            if (hit == null || !(hit.getHitEntity() instanceof LivingEntity living) || !ownsGesture()) return;
            target = living;
            energy = new EffectTravel.Flight(eye, .95);
            preparing = true;
            try {
                start(false);
            } finally {
                preparing = false;
            }
            accepted = isStarted() && valid();
        } finally {
            if (!accepted) {
                ACTIVE.remove(caster.getUniqueId(), this);
                if (isStarted() && !isRemoved()) remove();
            }
        }
    }

    private void configureCast() {
        var config = SpiritModule.getConfig();
        String path = "Abilities.Spirits.Water." + getName() + ".";
        long duration = Math.max(50, config.getLong(path + "Duration", 12000));
        configure(Math.clamp(config.getDouble(path + "Range", 10), 1, 32), duration, config.getLong(path + "Cooldown", 2000));
        WaterPace pace = light ? WaterPace.UTILITY : WaterPace.ATTACK;
        long base = ticks(Math.clamp(config.getLong(path + "Charge", duration / 2), 1, duration));
        chargeTicks = Math.min(ticks(duration), pace.ticks(base));
        setElement = config.getBoolean(path + "SetElement", true);
        maximumHealthRatio = Math.clamp(config.getDouble(path + "MaximumHealthRatio", 1), 0, 1);
        effectDuration = Math.clamp(config.getInt(path + "PotionDuration", 200), 1, 12000);
        effectLevel = Math.clamp(config.getInt(path + "PotionLevel", 1), 0, 10);
        playerEffectDuration = Math.clamp(config.getInt(path + "PlayerPotionDuration", 300), 1, 12000);
        playerEffectLevel = Math.clamp(config.getInt(path + "PlayerPotionLevel", 2), 0, 10);
        damage = config.getDouble(path + "Damage", 4);
        playerDamage = config.getDouble(path + "PlayerDamage", 7);
    }

    private static long ticks(long milliseconds) {
        return 1 + (Math.max(1, milliseconds) - 1) / 50;
    }

    private static SpiritConversion current(Player owner) {
        SpiritConversion cast = ACTIVE.get(owner.getUniqueId());
        return cast != null && cast.player == owner ? cast : null;
    }

    public static void slotChanged(Player owner, int newSlot) {
        SpiritConversion cast = current(owner);
        if (cast != null && cast.castSlot != newSlot) cast.cancel();
    }

    public static void bindingChanged(Player owner, int oneBasedSlot, String replacement) {
        SpiritConversion cast = current(owner);
        if (cast != null && cast.castSlot + 1 == oneBasedSlot && !cast.getName().equalsIgnoreCase(replacement)) cast.cancel();
    }

    public static void leave(Player owner) {
        SpiritConversion cast = current(owner);
        if (cast != null) cast.cancel();
    }

    private void cancel() {
        // A start callback may invalidate the gesture before CoreAbility registers it.
        if (isStarted()) remove();
        else cancelled = true;
    }

    @Override public void remove() {
        if (closing || player == null) return;
        if (preparing || !isStarted()) {
            cancelled = true;
            return;
        }
        closing = true;
        try {
            super.remove();
        } finally {
            ACTIVE.remove(player.getUniqueId(), this);
        }
    }

    private boolean ownsGesture() {
        return !cancelled && !closing && current(player) == this && isEnabled() && player.isOnline() && player.isValid()
                && !player.isDead() && !player.hasMetadata("NPC") && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld() == castWorld && BendingPlayer.getBendingPlayer(player) == bPlayer
                && player.getInventory().getHeldItemSlot() == castSlot
                && !MultiAbilityManager.hasMultiAbilityBound(player)
                && getName().equalsIgnoreCase(bPlayer.getAbilities().get(castSlot + 1)) && canCastHere();
    }

    private boolean valid() {
        return getRunningTicks() <= ticks(duration()) && ownsGesture()
                && bPlayer.canBendIgnoreCooldowns(this) && eligible(target) && current(player) == this && !closing;
    }

    private boolean canCastHere() {
        Location origin = player.getLocation();
        return loaded(origin) && !GeneralMethods.isRegionProtectedFromBuild(this, origin);
    }

    private static boolean loaded(Location point) {
        World world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point)
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean eligible(LivingEntity living) {
        return living != null && living.getWorld() == castWorld && player.getWorld() == castWorld
                && Double.isFinite(range()) && living.getLocation().distanceSquared(player.getLocation()) <= range() * range()
                && reachable(this, living, light);
    }

    /** Direct and area conversions differ in shape, but share the same sight and protection checks. */
    public static boolean reachable(CoreAbility cast, LivingEntity living, boolean light) {
        Player player = cast.getPlayer();
        if (player == null || cast.isRemoved()) return false;
        World castWorld = player.getWorld();
        if (living instanceof Player recipient && (!recipient.isOnline() || recipient.getGameMode() == GameMode.SPECTATOR)) return false;
        if (living == null || living == player || living instanceof ArmorStand || !living.isValid() || living.isDead()
                || living.getWorld() != castWorld || !player.canSee(living)
                || living.hasMetadata("NPC") || living.hasMetadata("citizens_npc") || living.hasMetadata("BendingImmunity")) return false;
        Location feet = living.getLocation();
        var box = living.getBoundingBox();
        Location contact = box.getCenter().toLocation(castWorld).add(0, .35 * box.getHeight(), 0);
        Location eye = player.getEyeLocation();
        return loaded(feet) && loaded(living.getEyeLocation())
                && clear(eye, contact) && player.hasLineOfSight(living)
                && !GeneralMethods.isRegionProtectedFromBuild(cast, feet)
                && !GeneralMethods.isRegionProtectedFromBuild(cast, contact)
                && (light || Methods.canHarm(cast, living));
    }

    private static boolean clear(Location from, Location to) {
        if (!loaded(from) || !loaded(to) || from.getWorld() != to.getWorld()) return false;
        World world = from.getWorld();
        // Check the bounded contact area first. Bukkit block rays can load missing chunks.
        int x0 = Math.min(from.getBlockX(), to.getBlockX()) >> 4;
        int x1 = Math.max(from.getBlockX(), to.getBlockX()) >> 4;
        int z0 = Math.min(from.getBlockZ(), to.getBlockZ()) >> 4;
        int z1 = Math.max(from.getBlockZ(), to.getBlockZ()) >> 4;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) if (!world.isChunkLoaded(x, z)) return false;
        }
        var delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        return length < 1e-6 || world.rayTraceBlocks(from, delta, length, FluidCollisionMode.NEVER, true) == null;
    }

    @Override public boolean consumesSustainedStamina() { return false; }

    @Override
    public void progress() {
        if (settling) return;
        if (!player.isSneaking() || !valid()) {
            remove();
            return;
        }
        long elapsed = getRunningTicks();
        if (!energy.deliver(this, target, light ? Particle.END_ROD : Particle.WITCH)) return;
        boolean ready = elapsed >= chargeTicks;
        if (elapsed == chargeTicks || elapsed % 5 == 0) {
            ChatUtil.sendActionBar(getElement().getColor() + getName() + " " + UiColors.TITLE
                    + Math.min(100, elapsed * 100 / chargeTicks) + "%"
                    + (ready ? UiColors.DIVIDER + " | " + UiColors.POSITIVE + "Ready" : ""), player);
        }
        double angle = (light ? WaterPace.UTILITY : WaterPace.ATTACK).scale(elapsed * 50d / 180d);
        Location point = target.getLocation().add(Math.cos(angle) * .8, .4 + elapsed % 32 / 20d, Math.sin(angle) * .8);
        if (loaded(point) && !GeneralMethods.isRegionProtectedFromBuild(this, point)) {
            (light ? SpiritPalette.LIGHT : SpiritPalette.DARK).conversion(point, ready);
        }
    }

    /** Called only for an accepted sneak-up. Polling a lost gesture must never commit a cast. */
    public static void release(Player owner) {
        SpiritConversion cast = current(owner);
        if (cast == null || cast.settling || cast.closing) return;
        if (cast.preparing || !cast.isStarted()) {
            cast.cancel();
            return;
        }
        cast.settling = true;
        try {
            if (cast.getRunningTicks() < cast.chargeTicks || !cast.energy.arrived() || !cast.valid() || !Stamina.spend(cast, false)) return;
            try {
                cast.applyConversion();
            } finally {
                cast.bPlayer.addCooldown(cast);
            }
        } finally {
            cast.remove();
        }
    }

    private void applyConversion() {
        if (!valid()) return;
        Location at = target.getLocation();
        boolean playerTarget = target instanceof Player;
        var recipient = new Recipient(this, target, light, this::valid);
        if ((!playerTarget || setElement) && recipient.convert(maximumHealthRatio)) {
            feedback(at, playerTarget ? (light ? Particle.FIREWORK : Particle.WITCH) : Particle.PORTAL, playerTarget ? 3 : 8);
            return;
        }
        int ticks = playerTarget && setElement ? playerEffectDuration : effectDuration;
        int level = playerTarget && setElement ? playerEffectLevel : effectLevel;
        if (recipient.fallback(ticks, level, playerTarget && setElement ? playerDamage : damage)
                && target.getWorld() == castWorld && (target.isDead() || valid())) {
            feedback(target.getBoundingBox().getCenter().toLocation(castWorld), light ? Particle.FIREWORK : Particle.WITCH, 12);
        }
    }

    private void feedback(Location point, Particle particle, int count) {
        if (current(player) == this && !closing && player.getWorld() == castWorld
                && loaded(point) && !GeneralMethods.isRegionProtectedFromBuild(this, point)) {
            castWorld.spawnParticle(particle, point, count, .35, .45, .35, .025);
        }
    }

    /** One locked recipient. Recheck the owning gesture and its particular hitbox after callbacks. */
    public record Recipient(CoreAbility cast, LivingEntity target, boolean light, BooleanSupplier valid) {
        public boolean fallback(int ticks, int level, double damage) {
            if (!valid.getAsBoolean()) return false;
            if (light) {
                for (PotionEffectType type : new PotionEffectType[]{PotionEffectType.REGENERATION, PotionEffectType.HASTE, PotionEffectType.SPEED}) {
                    if (!valid.getAsBoolean()) return false;
                    target.addPotionEffect(new PotionEffect(type, ticks, level));
                }
            } else {
                if (!Double.isFinite(damage) || damage <= 0 || !DamageHandler.damageEntityConfirmed(target, damage, cast)) return false;
                if (valid.getAsBoolean()) target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, level));
            }
            return true;
        }

        private boolean canTransform(double maximumHealthRatio) {
            if (!valid.getAsBoolean() || !Methods.canHarm(cast, target) || cast.isRemoved()) return false;
            Player player = cast.getPlayer();
            if (target.getWorld() != player.getWorld()
                    || !(target instanceof Player) && target.getLocation().distanceSquared(player.getLocation()) > 24 * 24) return false;
            Location eye = player.getEyeLocation();
            if (!AirMovementRoute.clear(cast, eye, target.getEyeLocation().toVector().subtract(eye.toVector()), .08)
                    || !valid.getAsBoolean()) return false;
            var health = target.getAttribute(Attribute.MAX_HEALTH);
            return health != null && Double.isFinite(health.getValue()) && health.getValue() > 0
                    && target.getHealth() > 0 && target.getHealth() <= health.getValue() * maximumHealthRatio;
        }

        public boolean convert(double maximumHealthRatio) {
            if (target instanceof Player player) {
                if (MultiAbilityManager.hasMultiAbilityBound(player) || !canTransform(maximumHealthRatio)
                        || MultiAbilityManager.hasMultiAbilityBound(player)) return false;
                BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
                return bending != null && bending.spiritSwitch().apply(light);
            }
            if (!canTransform(maximumHealthRatio) || !canReplaceMob(target, light)) return false;
            Location origin = target.getLocation();
            Entity replacement = origin.getWorld().spawnEntity(origin.clone(), replacementType(target, light));
            boolean finished = false;
            try {
                // Bukkit spawn listeners can veto, teleport, equip or claim the original during spawn.
                if (!(replacement instanceof LivingEntity next) || !canTransform(maximumHealthRatio) || !canReplaceMob(target, light)
                        || !stillAt(target, origin) || !stillAt(next, origin)) return false;
                if (next instanceof Sheep sheep) {
                    DyeColor[] colors = {DyeColor.PINK, DyeColor.LIGHT_BLUE, DyeColor.WHITE};
                    sheep.setColor(colors[ThreadLocalRandom.current().nextInt(colors.length)]);
                }
                next.setRemoveWhenFarAway(target.getRemoveWhenFarAway());
                next.setPersistent(target.isPersistent());
                target.remove();
                finished = true;
                return true;
            } finally {
                if (!finished) replacement.remove();
            }
        }
    }

    private static boolean stillAt(LivingEntity entity, Location origin) {
        return entity.isValid() && !entity.isDead() && entity.getWorld() == origin.getWorld()
                && loaded(origin) && entity.getLocation().distanceSquared(origin) < 1e-8;
    }

    private static boolean canReplaceMob(LivingEntity target, boolean light) {
        if (!(light ? target instanceof Monster : target instanceof Animals || target instanceof Villager || target instanceof Allay)
                || target.isInvulnerable() || target.getCustomName() != null || target.isInsideVehicle()
                || MovementHandler.isStopped(target) || Bloodbending.isBloodbent(target) || BloodControl.held(target)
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
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot != EquipmentSlot.HAND && !empty(gear.getItem(slot))) return false;
        }
        ItemStack held = gear.getItemInMainHand();
        return empty(held) || (held.getAmount() == 1 && !held.hasItemMeta()
                && gear.getItemInMainHandDropChance() < 1 && switch (target.getType()) {
            case SKELETON, STRAY, BOGGED -> held.getType() == org.bukkit.Material.BOW;
            case ZOMBIFIED_PIGLIN -> held.getType() == org.bukkit.Material.GOLDEN_SWORD;
            default -> false;
        });
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private static EntityType replacementType(LivingEntity target, boolean light) {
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
