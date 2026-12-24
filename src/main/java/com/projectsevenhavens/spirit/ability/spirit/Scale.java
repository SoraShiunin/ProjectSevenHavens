package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.PersistentMobSize;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Mob;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.Vector;

/** Wilds' persistent size adjustment, separate from the self-only temporary form. */
public final class Scale extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Scale.";
    private final long cooldown;
    private UUID mobId;
    private boolean shrink;
    private EffectTravel.Flight signal;
    private long changedAt;

    public Scale(Player player, Mob mob, boolean shrink) {
        this(player, mob, shrink, false);
    }

    private Scale(Player player, Mob mob, boolean shrink, boolean contact) {
        super(player);
        cooldown = Math.clamp(SpiritModule.getConfig().getLong(PATH + "Cooldown", 250), 0, 60_000);
        if (bPlayer == null || !bPlayer.canBend(this) || !valid(player, mob)) return;
        for (Scale other : getAbilities(Scale.class))
            if (other.player == player && other.signal != null) return;
        mobId = mob.getUniqueId();
        this.shrink = shrink;
        if (!contact) signal = new EffectTravel.Flight(player.getEyeLocation(), 1);
        if (!beginSelection() || isRemoved()) return;
        if (contact) resize(mob);
    }

    private void resize(Mob mob) {
        var config = SpiritModule.getConfig();
        double hpCost = config.getDouble(PATH + "HealthCost", 1);
        int foodCost = config.getInt(PATH + "FoodCost", 1);
        double oldHealth = player.getHealth();
        int oldFood = player.getFoodLevel();
        if (!Double.isFinite(hpCost) || hpCost < 0 || hpCost > 200 || foodCost < 0 || foodCost > 20
                || oldHealth <= hpCost || oldFood < foodCost) { remove(); return; }
        var change = PersistentMobSize.prepare(mob, shrink, config.getDouble(PATH + "Step", .1));
        if (change == null || !valid(player, mob) || !bPlayer.canBend(this)
                || !com.projectsevenhavens.ability.util.Stamina.spend(this, false) || isRemoved()) { remove(); return; }
        changedAt = getRunningTicks();
        if (!bPlayer.canBend(this) || !valid(player, mob) || player.getHealth() != oldHealth || player.getFoodLevel() != oldFood) {
            remove();
            return;
        }
        try {
            player.setHealth(oldHealth - hpCost);
            player.setFoodLevel(oldFood - foodCost);
            if (!PersistentMobSize.apply(mob, change)) {
                refund(player, oldHealth, oldFood, hpCost, foodCost);
                remove();
                return;
            }
        } catch (RuntimeException exception) {
            refund(player, oldHealth, oldFood, hpCost, foodCost);
            remove();
            return;
        }
        for (Scale other : getAbilities(Scale.class))
            if (other != this && (other.player == player || mobId.equals(other.mobId))) other.remove();
        bPlayer.addCooldown(this);
        ActionBar.sendActionBar(getElement().getColor() + "Scale: " + UiColors.TITLE + Math.round(change.next() * 100) + "%", player);
    }

    private static void refund(Player player, double hp, int food, double cost, int foodCost) {
        if (!player.isOnline() || player.isDead()) return;
        if (player.getHealth() == hp - cost) player.setHealth(hp);
        if (player.getFoodLevel() == food - foodCost) player.setFoodLevel(food);
    }

    private static double range() {
        double n = SpiritModule.getConfig().getDouble(PATH + "Range", 8);
        return Double.isFinite(n) ? Math.clamp(n, 1, 32) : 8;
    }

    private static boolean valid(Player player, Mob target) {
        if (player == null || !player.isOnline() || player.isDead() || player.hasMetadata("NPC")
                || !PersistentMobSize.eligible(target) || player.getWorld() != target.getWorld() || !player.canSee(target)
                || player.getLocation().distanceSquared(target.getLocation()) > range() * range()) return false;
        var eye = player.getEyeLocation();
        var center = target.getBoundingBox().getCenter().toLocation(player.getWorld());
        if (GeneralMethods.isRegionProtectedFromBuild(player, "Scale", player.getLocation())
                || GeneralMethods.isRegionProtectedFromBuild(player, "Scale", center)
                || GeneralMethods.isRegionProtectedFromBuild(player, "Scale", target.getLocation())) return false;
        Vector direction = center.toVector().subtract(eye.toVector());
        double length = direction.length();
        return length <= .05 || eye.getWorld().rayTraceBlocks(eye, direction.multiply(1 / length),
                length - .05, FluidCollisionMode.NEVER, true) == null;
    }

    @Override public void progress() {
        long age = getRunningTicks();
        var entity = mobId == null ? null : Bukkit.getEntity(mobId);
        if (age - changedAt > (signal == null ? 16 : 64) || !(entity instanceof Mob mob) || !PersistentMobSize.eligible(mob)
                || mob.getWorld() != player.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation())) {
            remove();
            return;
        }
        if (signal != null) {
            if (!valid(player, mob) || !bPlayer.canBend(this)) { remove(); return; }
            if (!signal.deliver(this, mob, Particle.END_ROD)) return;
            signal = null;
            resize(mob);
            if (isRemoved()) return;
        }
        age -= changedAt;
        var box = mob.getBoundingBox();
        double close = Math.clamp(age / 16d, 0, 1);
        double flow = shrink ? close : 1 - close;
        double radius = .08 + flow * Math.min(1.6, .7 + box.getWidthX() * .5);
        var center = box.getCenter().toLocation(mob.getWorld());
        for (int i = 0; i < 6; i++) {
            double angle = i * Math.PI / 3 + close * Math.PI;
            var at = center.clone().add(Math.cos(angle) * radius, Math.sin(angle * 2) * radius * .4, Math.sin(angle) * radius);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, at))
                mob.getWorld().spawnParticle(Particle.BLOCK, at, 1, 0, 0, 0, 0,
                        SpiritPalette.SPIRIT.segment(i).createBlockData());
        }
    }

    // The persistent cast is already paid. Motes are presentation only.
    @Override public boolean consumesSustainedStamina() { return false; }

    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public String getName() { return "Scale"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }

    public static final class Controls implements Listener {
        // A contact without a mob claims the matching swing but cannot change a target.
        private record Pending(BendingPlayer owner, long tick, Mob mob, boolean shrink, boolean contact) {}
        private final Map<UUID, Pending> pending = new HashMap<>();

        private boolean bound(Player player) {
            var bender = BendingPlayer.getBendingPlayer(player);
            var ability = getAbility(Scale.class);
            return bender != null && ability != null && bender.canCurrentlyBendWithWeapons() && !SelfScale.ownsModeInput(player)
                    && !com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
                    && !com.projectsevenhavens.ability.util.MultiAbilityManager.hasMultiAbilityBound(player)
                    && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName())
                    && "Scale".equalsIgnoreCase(bender.getBoundAbilityName()) && bender.canBend(ability);
        }

        private void queue(Player player, Mob mob, boolean contact) {
            var owner = BendingPlayer.getBendingPlayer(player);
            if (owner == null || owner.getPlayer() != player) return;
            var key = player.getUniqueId();
            long tick = getCurrentTick();
            var prior = pending.get(key);
            if (prior != null && prior.owner == owner && prior.tick == tick) {
                if (contact && (!prior.contact || prior.mob == null && mob != null))
                    pending.put(key, new Pending(owner, tick, mob, player.isSneaking(), true));
                return;
            }
            pending.put(key, new Pending(owner, tick, mob, player.isSneaking(), contact));
            Bukkit.getScheduler().runTask(SpiritModule.plugin, () -> {
                var cast = pending.get(key);
                if (cast == null || cast.owner != owner || cast.tick != tick) return;
                pending.remove(key);
                if (cast.mob != null && player.isOnline() && BendingPlayer.getBendingPlayer(player) == owner && bound(player)
                        && (cast.contact || aimed(player) == cast.mob)) new Scale(player, cast.mob, cast.shrink, cast.contact);
            });
        }

        // Observe even a vetoed attack. Only the uncancelled HIGHEST handler can supply a real mob.
        @EventHandler(priority = EventPriority.LOWEST)
        public void observeContact(EntityDamageByEntityEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player p)
                    || event.getEntity() instanceof LivingEntity victim && DamageHandler.isReceivingDamage(victim)
                    || GeneralMethods.isFakeEvent(event)) return;
            var profile = BendingPlayer.getBendingPlayer(p);
            if (profile != null && ("Scale".equalsIgnoreCase(profile.getBoundAbilityName()) || pending.containsKey(p.getUniqueId())))
                queue(p, null, true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onSwing(PlayerAnimationEvent event) {
            var player = event.getPlayer();
            if (event.getAnimationType() != PlayerAnimationType.ARM_SWING || !bound(player)) return;
            var mob = aimed(player);
            if (mob != null && valid(player, mob)) queue(player, mob, false);
        }

        // Pick the nearest eligible living contact before narrowing to mobs. Never aim through a player.
        private Mob aimed(Player player) {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            double radius = range(), nearest = Double.POSITIVE_INFINITY;
            LivingEntity chosen = null;
            for (var entity : player.getWorld().getNearbyEntities(eye, radius, radius, radius)) {
                if (!(entity instanceof LivingEntity living) || living == player || !living.isValid() || living.isDead()
                        || !player.canSee(living) || living instanceof Player other
                        && (other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR)) continue;
                var box = living.getBoundingBox();
                var delta = box.getCenter().subtract(eye.toVector());
                double distance = delta.lengthSquared();
                double along = Math.clamp(delta.dot(aim), 0, radius);
                double width = Math.max(.8, box.getWidthX() / 2);
                if (distance > radius * radius || distance >= nearest || delta.distanceSquared(aim.clone().multiply(along)) > width * width
                        || GeneralMethods.isRegionProtectedFromBuild(player, "Scale", box.getCenter().toLocation(player.getWorld()))
                        || !player.hasLineOfSight(living)) continue;
                nearest = distance;
                chosen = living;
            }
            return chosen instanceof Mob mob ? mob : null;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onMelee(EntityDamageByEntityEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player p)
                    || !(event.getEntity() instanceof Mob mob) || DamageHandler.isReceivingDamage(mob) || GeneralMethods.isFakeEvent(event)
                    || !bound(p) || !valid(p, mob)) return;
            event.setCancelled(true); // Scale replaces the melee strike on an eligible mob.
            queue(p, mob, true);
        }
    }
}
