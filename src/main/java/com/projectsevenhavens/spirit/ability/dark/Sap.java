package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.ability.spirit.EnergyScreech;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.util.DamageHandler;

/** Sustained hunger-funded Sap channel. */
public final class Sap extends DarkAbility {
    private static final String PATH = "Abilities.Spirits.DarkSpirit.Sap.";
    private int age;
    private boolean closing, committed;
    private FoodCharge openingCharge;
    int castSlot;
    private org.bukkit.World castWorld;
    private double maxRadius, damage;
    private record Return(EffectTravel.Flight flight, double taken) {}
    private final java.util.List<Return> returns = new java.util.ArrayList<>();
    private int growthTicks, foodIntervalTicks;

    public Sap(Player player) {
        super(player);
        if (player == null || bPlayer == null || !bPlayer.canBend(this)
                || CoreAbility.hasAbility(player, Sap.class) || CoreAbility.hasAbility(player, EnergyScreech.class)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        var config = SpiritModule.getConfig();
        maxRadius = finite(config.getDouble(PATH + "Radius", 3), 3, .5, 8);
        damage = finite(config.getDouble(PATH + "DamagePerSecond", 2), 2, 0, 40);
        growthTicks = Math.clamp(config.getInt(PATH + "GrowthTicks", 80), 1, 1200);
        foodIntervalTicks = Math.clamp(config.getInt(PATH + "HungerIntervalTicks", 40), 1, 1200);
        castWorld = player.getWorld();
        castSlot = bPlayer.getCurrentSlot() + 1;
        // Reserve both channels before the cancellable food callback can dispatch another cast.
        committed = beginChannel(() -> {
            openingCharge = foodChange();
            return openingCharge != null && validChannel() && openingCharge.stillPayable(player);
        }, () -> bPlayer.canBend(this) && validChannel() && openingCharge.stillPayable(player));
        if (committed) applyFood(openingCharge);
        openingCharge = null;
    }

    private static double finite(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    private static boolean canPayFood(Player player) {
        return player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR
                && player.getFoodLevel() > 0;
    }

    private record FoodCharge(int before, int after) {
        boolean stillPayable(Player player) {
            return canPayFood(player) && player.getFoodLevel() == before;
        }
    }

    private FoodCharge foodChange() {
        if (!canPayFood(player)) return null;
        int initial = player.getFoodLevel();
        var event = new FoodLevelChangeEvent(player, initial - 1);
        player.getServer().getPluginManager().callEvent(event);
        return !event.isCancelled() && event.getFoodLevel() >= 0 && event.getFoodLevel() < initial
                ? new FoodCharge(initial, event.getFoodLevel()) : null;
    }

    private void applyFood(FoodCharge charge) {
        player.setFoodLevel(charge.after());
        player.setSaturation(Math.min(player.getSaturation(), player.getFoodLevel()));
    }

    private boolean ownsChannel() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return player.getWorld() == castWorld && bPlayer.getCurrentSlot() + 1 == castSlot
                && getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean canContinue() {
        return player.isSneaking() && validChannel();
    }

    // PlayerToggleSneakEvent fires before Bukkit flips the sneak flag.
    private boolean validChannel() {
        return player.isOnline() && !player.isDead()
                && ownsChannel() && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    @Override public void progress() {
        if (!canContinue()) {
            remove();
            return;
        }
        if (age > 0 && age % foodIntervalTicks == 0) {
            var charge = foodChange();
            if (charge == null || !canContinue() || isRemoved() || !charge.stillPayable(player)) {
                remove();
                return;
            }
            applyFood(charge);
        }

        Location center = player.getLocation().add(0, 1, 0);
        for (int i = returns.size() - 1; i >= 0; i--) {
            Return drained = returns.get(i);
            var flight = drained.flight();
            if (flight.head().distanceSquared(center) > 144 || !flight.advance(this, center)) { returns.remove(i); continue; }
            castWorld.spawnParticle(Particle.WITCH, flight.head(), 2, .04, .04, .04, .004);
            if (flight.arrived()) {
                returns.remove(i);
                heal(drained.taken());
                if (isRemoved() || !canContinue()) return;
            }
        }
        double radius = Math.min(EffectTravel.reach(getRunningTicks(), 1, maxRadius),
                maxRadius * Math.min(1, (age + 1) / (double) growthTicks));
        if (age % 4 == 0) for (int n = 0; n < 16; n++) {
            double angle = n * Math.PI / 8 + age * .03;
            center.getWorld().spawnParticle(Particle.WITCH,
                    center.clone().add(Math.cos(angle) * radius, (n % 3 - 1) * .5, Math.sin(angle) * radius),
                    1, .15, .15, .15);
        }
        if (age % 20 == 0 && damage > 0) {
            for (var entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                if (isRemoved() || !canContinue()) { remove(); return; }
                if (!(entity instanceof LivingEntity target) || !Methods.canHarm(this, target)
                        || !(target instanceof Player) && BendingBoardManager.isTeammate(player, target)
                        || target.getBoundingBox().getCenter().distanceSquared(center.toVector()) > radius * radius
                        || !clear(center, target)) continue;
                double before = target.getHealth();
                DamageHandler.damageEntity(target, damage, this);
                if (isRemoved() || !canContinue()) { remove(); return; }
                if (target.getWorld() != castWorld || (!target.isValid() && !target.isDead())) continue;
                double taken = Math.clamp(before - target.getHealth(), 0, damage);
                if (taken > 0) {
                    Location from = target.getBoundingBox().getCenter().toLocation(castWorld);
                    returns.add(new Return(new EffectTravel.Flight(from, .85), taken));
                }
            }
        }
        age++;
    }

    private boolean clear(Location center, LivingEntity target) {
        var direction = target.getBoundingBox().getCenter().subtract(center.toVector());
        return AirMovementRoute.clear(this, center, direction, .05);
    }

    private void heal(double amount) {
        if (!player.isValid() || isRemoved() || !canContinue()) return;
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return;
        double healing = Math.min(amount, maxHealth.getValue() - player.getHealth());
        if (healing <= 0) return;
        var event = new EntityRegainHealthEvent(player, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        player.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled() || !Double.isFinite(event.getAmount()) || event.getAmount() <= 0
                || !player.isValid() || isRemoved() || !canContinue()) return;
        var liveMax = player.getAttribute(Attribute.MAX_HEALTH);
        if (liveMax != null && player.getHealth() < liveMax.getValue()) {
            double payout = Math.min(amount, event.getAmount());
            player.setHealth(Math.min(liveMax.getValue(), player.getHealth() + payout));
        }
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public String getName() { return "Sap"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", 3000)); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
