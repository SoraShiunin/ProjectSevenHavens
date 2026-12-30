package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private final double[] motes = new double[32];
    private final double[] front = new double[6];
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
        var gate1714 = BloodGate.Sap_Sap_gate1.observe(player == null);
        if (gate1714.probe == 2) gate1714 = gate1714.observe(bPlayer == null);
        if (gate1714.probe == 3) gate1714 = gate1714.observe(bPlayer.canBend(this));
        if (gate1714.probe == 4) gate1714 = gate1714.observe(CoreAbility.hasAbility(player, Sap.class));
        if (gate1714.probe == 5) gate1714 = gate1714.observe(CoreAbility.hasAbility(player, EnergyScreech.class));
        if (gate1714.probe == 6) gate1714 = gate1714.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1714.accept()) return;
        var config = SpiritModule.getConfig();
        double[] limits = {
            config.getDouble(PATH + "Radius", BloodTuning.Read_Sap_Radius),
            config.getDouble(PATH + "DamagePerSecond", BloodTuning.Read_Sap_DamagePerSecond)
        };
        int[] periods = {
            config.getInt(PATH + "GrowthTicks", BloodTuning.Read_Sap_GrowthTicks),
            config.getInt(PATH + "HungerIntervalTicks", BloodTuning.Read_Sap_HungerIntervalTicks)
        };
        BloodRules.finalmarktime_settings(limits, periods);
        maxRadius = limits[0];
        damage = limits[1];
        growthTicks = periods[0];
        foodIntervalTicks = periods[1];
        castWorld = player.getWorld();
        castSlot = bPlayer.getCurrentSlot() + 1;
        // Reserve both channels before the cancellable food callback can dispatch another cast.
        committed = beginChannel(() -> {
            openingCharge = foodChange();
            var decision854 = BloodGate.Sap_Sap_decision1.observe(openingCharge != null);
            if (decision854.probe == 2) decision854 = decision854.observe(validChannel());
            if (decision854.probe == 3) decision854 = decision854.observe(openingCharge.stillPayable(player));
            return decision854.accept();
        }, () -> bPlayer.canBend(this) && validChannel() && openingCharge.stillPayable(player));
        if (committed) applyFood(openingCharge);
        openingCharge = null;
    }

    private static boolean canPayFood(Player player) {
        var policy = BloodGate.Sap_canPayFood;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getGameMode() != GameMode.CREATIVE;
                case 2 -> player.getGameMode() != GameMode.SPECTATOR;
                case 3 -> player.getFoodLevel() > 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private record FoodCharge(int before, int after) {
        boolean stillPayable(Player player) {
            var policy = BloodGate.Sap_stillPayable;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> canPayFood(player);
                    case 2 -> player.getFoodLevel() == before;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
    }

    private FoodCharge foodChange() {
        if (!canPayFood(player)) return null;
        int initial = player.getFoodLevel();
        var event = new FoodLevelChangeEvent(player, initial - 1);
        player.getServer().getPluginManager().callEvent(event);
        return BloodRules.malice_food(event.isCancelled(), initial, event.getFoodLevel())
                ? new FoodCharge(initial, event.getFoodLevel()) : null;
    }

    private void applyFood(FoodCharge charge) {
        player.setFoodLevel(charge.after());
        player.setSaturation(Math.min(player.getSaturation(), player.getFoodLevel()));
    }

    private boolean ownsChannel() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision855 = BloodGate.Sap_ownsChannel_decision1.observe(player.getWorld() == castWorld);
        if (decision855.probe == 2) decision855 = decision855.observe(bPlayer.getCurrentSlot() + 1 == castSlot);
        if (decision855.probe == 3) decision855 = decision855.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        return decision855.accept();
    }

    private boolean canContinue() {
        var policy = BloodGate.Sap_canContinue;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isSneaking();
                case 2 -> validChannel();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // PlayerToggleSneakEvent fires before Bukkit flips the sneak flag.
    private boolean validChannel() {
        var policy = BloodGate.Sap_validChannel;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isOnline();
                case 2 -> player.isDead();
                case 3 -> ownsChannel();
                case 4 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 5 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        if (!canContinue()) {
            remove();
            return;
        }
        int actions = BloodRules.finalmarktime_sap(getRunningTicks(), age, growthTicks, foodIntervalTicks, maxRadius, damage, front);
        if ((actions & 1) != 0) {
            var charge = foodChange();
            var gate1715 = BloodGate.Sap_progress_gate1.observe(charge == null);
            if (gate1715.probe == 2) gate1715 = gate1715.observe(canContinue());
            if (gate1715.probe == 3) gate1715 = gate1715.observe(isRemoved());
            if (gate1715.probe == 4) gate1715 = gate1715.observe(charge.stillPayable(player));
            if (gate1715.accept()) {
                remove();
                return;
            }
            applyFood(charge);
        }

        Location center = player.getLocation().add(0, front[5], 0);
        for (int i = returns.size() - 1; i >= 0; i--) {
            Return drained = returns.get(i);
            var flight = drained.flight();
            var gate1716 = BloodGate.Sap_progress_gate2.observe(flight.head().distanceSquared(center) > front[2]);
            if (gate1716.probe == 2) gate1716 = gate1716.observe(flight.advance(this, center));
            if (gate1716.accept()) { returns.remove(i); continue; }
            castWorld.spawnParticle(Particle.WITCH, flight.head(), 2, .04, .04, .04, .004);
            if (flight.arrived()) {
                returns.remove(i);
                heal(drained.taken());
                var gate1717 = BloodGate.Sap_progress_gate3.observe(isRemoved());
                if (gate1717.probe == 2) gate1717 = gate1717.observe(canContinue());
                if (gate1717.accept()) return;
            }
        }
        double radius = front[0], radiusSquared = front[1];
        var liveBranch548 = BloodGate.Sap_progress_branch1.observe((actions & 2) != 0);
        if (liveBranch548.probe == 2) liveBranch548 = liveBranch548.observe(BloodRules.malice_drain(age, Math.PI, motes));
        if (liveBranch548.accept()) for (int n = 0; n < 16; n++) {
            double angle = motes[2 * n];
            center.getWorld().spawnParticle(Particle.WITCH,
                    center.clone().add(Math.cos(angle) * radius, motes[2 * n + 1], Math.sin(angle) * radius),
                    1, .15, .15, .15);
        }
        if ((actions & 4) != 0) {
            for (var entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                var gate1718 = BloodGate.Sap_progress_gate4.observe(isRemoved());
                if (gate1718.probe == 2) gate1718 = gate1718.observe(canContinue());
                if (gate1718.accept()) { remove(); return; }
                if (!(entity instanceof LivingEntity target)) continue;
                var liveBranch549 = BloodGate.Sap_progress_branch2.observe(Methods.canHarm(this, target));
                if (liveBranch549.probe == 2) liveBranch549 = liveBranch549.observe(target instanceof Player);
                if (liveBranch549.probe == 3) liveBranch549 = liveBranch549.observe(BendingBoardManager.isTeammate(player, target));
                if (liveBranch549.probe == 4) liveBranch549 = liveBranch549.observe(target.getBoundingBox().getCenter().distanceSquared(center.toVector()) > radiusSquared);
                if (liveBranch549.probe == 5) liveBranch549 = liveBranch549.observe(clear(center, target));
                if (liveBranch549.accept()) continue;
                double before = target.getHealth();
                DamageHandler.damageEntity(target, damage, this);
                var gate1719 = BloodGate.Sap_progress_gate5.observe(isRemoved());
                if (gate1719.probe == 2) gate1719 = gate1719.observe(canContinue());
                if (gate1719.accept()) { remove(); return; }
                var gate1720 = BloodGate.Sap_progress_gate6.observe(target.getWorld() != castWorld);
                if (gate1720.probe == 2) gate1720 = gate1720.observe(target.isValid());
                if (gate1720.probe == 3) gate1720 = gate1720.observe(target.isDead());
                if (gate1720.accept()) continue;
                double taken = BloodRules.finalmarktime_drain(before, target.getHealth(), damage);
                if (taken > 0) {
                    Location from = target.getBoundingBox().getCenter().toLocation(castWorld);
                    returns.add(new Return(new EffectTravel.Flight(from, front[3]), taken));
                }
            }
        }
        age++;
    }

    private boolean clear(Location center, LivingEntity target) {
        var direction = target.getBoundingBox().getCenter().subtract(center.toVector());
        return AirMovementRoute.clear(this, center, direction, front[4]);
    }

    private void heal(double amount) {
        var gate1721 = BloodGate.Sap_heal_gate1.observe(player.isValid());
        if (gate1721.probe == 2) gate1721 = gate1721.observe(isRemoved());
        if (gate1721.probe == 3) gate1721 = gate1721.observe(canContinue());
        if (gate1721.accept()) return;
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return;
        double healing = BloodRules.finalmarktime_heal(amount, maxHealth.getValue(), player.getHealth());
        if (healing <= 0) return;
        var event = new EntityRegainHealthEvent(player, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        player.getServer().getPluginManager().callEvent(event);
        var gate1722 = BloodGate.Sap_heal_gate2.observe(event.isCancelled());
        if (gate1722.probe == 2) gate1722 = gate1722.observe(Double.isFinite(event.getAmount()));
        if (gate1722.probe == 3) gate1722 = gate1722.observe(event.getAmount() <= 0);
        if (gate1722.probe == 4) gate1722 = gate1722.observe(player.isValid());
        if (gate1722.probe == 5) gate1722 = gate1722.observe(isRemoved());
        if (gate1722.probe == 6) gate1722 = gate1722.observe(canContinue());
        if (gate1722.accept()) return;
        var liveMax = player.getAttribute(Attribute.MAX_HEALTH);
        var gate1723 = BloodGate.Sap_heal_gate3.observe(liveMax != null);
        if (gate1723.probe == 2) gate1723 = gate1723.observe(player.getHealth() < liveMax.getValue());
        if (gate1723.accept()) {
            player.setHealth(BloodRules.dark_restore(amount, event.getAmount(), player.getHealth(), liveMax.getValue()));
        }
    }

    @Override public void remove() {
        var gate1724 = BloodGate.Sap_remove_gate1.observe(closing);
        if (gate1724.probe == 2) gate1724 = gate1724.observe(isRemoved());
        if (gate1724.accept()) return;
        closing = true;
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public String getName() { return "Sap"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_Sap_Cooldown)); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Sap.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Sap.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Sap.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Sap.isExplosiveAbility; }
}
