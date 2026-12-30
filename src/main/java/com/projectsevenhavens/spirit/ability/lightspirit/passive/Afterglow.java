package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.GameMode;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Afterglow extends LightAbility implements PassiveAbility {
	
	private static final String path = "Abilities.Spirits.LightSpirit.Passive.Afterglow.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double damage;
	private double healAmount;
	private long duration;
	
	public Location location;
	
    private final org.bukkit.World castWorld;
    private BukkitTask pulse;
    private int age;
    private int lifetime;
    private final int[] clock = new int[2];
    private final double[] effects = new double[7];

    public Afterglow(Player player, Location location) {
        super(player);
        castWorld = location.getWorld();
        var decision923 = BloodGate.Afterglow_Afterglow_decision1.observe(bPlayer == null);
        if (decision923.probe == 2) decision923 = decision923.observe(bPlayer.hasElement(SpiritElement.LIGHT));
        if (decision923.probe == 3) decision923 = decision923.observe(hasAbility(player, Afterglow.class));
        if (decision923.probe == 4) decision923 = decision923.observe(BloodTuning.Quota_AfterglowCasts.admit(getAbilities(Afterglow.class).size()));
        if (decision923.probe == 5) decision923 = decision923.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
        if (decision923.accept()) return;
        this.location = location.clone();
        cooldown = config.getLong(path + "Cooldown");
        duration = config.getLong(path + "Duration");
        lifetime = BloodRules.finalflarelight_afterglow(duration, config.getDouble(path + "Damage"),
                config.getDouble(path + "HealAmount"), effects);
        damage = effects[0];
        healAmount = effects[1];
        start(false);
        var gate1948 = BloodGate.Afterglow_Afterglow_gate1.observe(isStarted());
        if (gate1948.probe == 2) gate1948 = gate1948.observe(isRemoved());
        if (gate1948.accept()) {
            var decision924 = BloodGate.Afterglow_Afterglow_decision2.observe(BloodTuning.Quota_AfterglowCasts.retain(getAbilities(Afterglow.class).size()));
            if (decision924.probe == 2) decision924 = decision924.observe(hasLiveOrigin());
            if (decision924.accept()) { remove(); return; }
            bPlayer.addCooldown(this);
            if (!hasLiveOrigin()) { remove(); return; }
            pulse = player.getServer().getScheduler().runTaskTimer(SpiritModule.plugin, this::progress, (long) effects[6], (long) effects[6]);
        }
    }
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.Afterglow.Enabled");
    }
    
    
	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return location;
	}

	@Override
	public String getName() {
		return "Afterglow";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Afterglow.isSneakAbility;
	}

	@Override
    public void progress() {
        boolean active = BloodRules.finalflarelight_advance(age, lifetime, clock);
        age = clock[0];
        var gate1949 = BloodGate.Afterglow_progress_gate1.observe(active);
        if (gate1949.probe == 2) gate1949 = gate1949.observe(hasLiveOrigin());
        if (gate1949.accept()) {
            remove();
            return;
        }
        boolean recipientNearby = false;
        final var pulseCenter = location.toVector();
        final var candidates = castWorld.getNearbyEntities(location, effects[2], effects[2], effects[2]).stream()
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(this::isNearbyRecipient)
                .toList();
        if (candidates.isEmpty()) return;
        double[] distances = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++)
            distances[i] = candidates.get(i).getBoundingBox().getCenter().distanceSquared(pulseCenter);
        int[] order = new int[Math.min(clock[1], distances.length)];
        int pulsePlan = BloodRules.halo_afterglow_pulse(age, distances, order);
        int count = pulsePlan & 127;
        for (int i = 0; i < count; i++) {
            final LivingEntity living = candidates.get(order[i]);
            if (isRemoved()) return;
            if (!canReachRecipient(living)) continue;
            BendingPlayer spirit = living instanceof Player recipient ? BendingPlayer.getBendingPlayer(recipient) : null;
            var decision925 = BloodGate.Afterglow_progress_decision1.observe(spirit != null);
            if (decision925.probe == 2) decision925 = decision925.observe(spirit.hasElement(SpiritElement.LIGHT));
            boolean light = decision925.accept();
            boolean monster = SpiritFieldTargets.monster(living);
            int action = BloodRules.finalflarelight_recipient(light, !monster && spirit != null && spirit.hasElement(SpiritElement.DARK), monster, damage);
            if (action > 0) {
                recipientNearby = true;
                if (!heal(living)) {
                    if (!hasLiveOrigin()) {
                        remove();
                        return;
                    }
                    continue;
                }
                Methods.spawnParticle(Particle.HEART, living.getLocation().add(0, 2, 0), 1);
            } else {
                var liveBranch582 = BloodGate.Afterglow_progress_branch1.observe(action < 0);
                if (liveBranch582.probe == 2) liveBranch582 = liveBranch582.observe(Methods.canHarm(this, living));
                if (liveBranch582.accept()) {
                recipientNearby = true;
                if (action == -2) continue;
                boolean hit = DamageHandler.damageEntityConfirmed(living, damage, this);
                if (!hasLiveOrigin()) {
                    remove();
                    return;
                }
                if (!hit) continue;
            } else continue;
            }
            remove();
            return;
        }
        var gate1950 = BloodGate.Afterglow_progress_gate2.observe(recipientNearby);
        if (gate1950.probe == 2) gate1950 = gate1950.observe((pulsePlan & 128) != 0);
        if (gate1950.accept()) {
            Location particles = location.clone().add(0, .4, 0);
            Methods.spawnParticle(Particle.ENCHANT, particles, 2, .6F, .4F, .6F, 0);
            Methods.displaySpellInstantParticle(particles, 1, .2F, .2F, .2F, 0);
        }
    }

    private boolean hasLiveOrigin() {
        var policy = BloodGate.Afterglow_hasLiveOrigin;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> location != null;
                case 3 -> location.getWorld() == castWorld;
                case 4 -> player.isOnline();
                case 5 -> player.getWorld() == castWorld;
                case 6 -> bPlayer == BendingPlayer.getBendingPlayer(player);
                case 7 -> isEnabled();
                case 8 -> bPlayer.canBendPassive(this);
                case 9 -> castWorld.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
                case 10 -> GeneralMethods.isRegionProtectedFromBuild(this, location);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean isNearbyRecipient(final LivingEntity living) {
        var gate1951 = BloodGate.Afterglow_isNearbyRecipient_gate1.observe(living == player);
        if (gate1951.probe == 2) gate1951 = gate1951.observe(living.isValid());
        if (gate1951.probe == 3) gate1951 = gate1951.observe(living.isDead());
        if (gate1951.probe == 4) gate1951 = gate1951.observe(living.getWorld() != castWorld);
        if (gate1951.probe == 5) gate1951 = gate1951.observe(location == null);
        if (gate1951.probe == 6) gate1951 = gate1951.observe(location.getWorld() != castWorld);
        if (gate1951.accept()) return false;
        if (living instanceof Player recipient) {
            var liveBranch583 = BloodGate.Afterglow_isNearbyRecipient_branch1.observe(recipient.isOnline());
            if (liveBranch583.probe == 2) liveBranch583 = liveBranch583.observe(recipient.getGameMode() == GameMode.SPECTATOR);
            if (liveBranch583.probe == 3) liveBranch583 = liveBranch583.observe(recipient.getGameMode() == GameMode.CREATIVE);
            if (liveBranch583.accept()) return false;
        }
        return living.getLocation().distanceSquared(location) <= effects[3];
    }

    private boolean canReachRecipient(final LivingEntity target) {
        var policy = BloodGate.Afterglow_canReachRecipient;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isNearbyRecipient(target);
                case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation());
                case 3 -> hasClearContact(target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean hasClearContact(LivingEntity target) {
        Location feet = target.getLocation();
        double[] ray = new double[3];
        BloodRules.halo_afterglow_path(feet.getX(), feet.getY(), feet.getZ(), target.getHeight(),
                location.getX(), location.getY(), location.getZ(), ray);
        var path = new org.bukkit.util.Vector(ray[0], ray[1], ray[2]);
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, location, path, effects[4]);
    }

    private boolean heal(LivingEntity target) {
        var maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return false;
        double amount = BloodRules.ray_heal(target.getHealth(), maxHealth.getValue(), healAmount, false);
        if (amount <= 0) return false;
        var event = new EntityRegainHealthEvent(target, amount, EntityRegainHealthEvent.RegainReason.MAGIC);
        player.getServer().getPluginManager().callEvent(event);
        var gate1952 = BloodGate.Afterglow_heal_gate1.observe(event.isCancelled());
        if (gate1952.probe == 2) gate1952 = gate1952.observe(Double.isFinite(event.getAmount()));
        if (gate1952.probe == 3) gate1952 = gate1952.observe(event.getAmount() <= 0);
        if (gate1952.probe == 4) gate1952 = gate1952.observe(event.getAmount() > effects[5]);
        if (gate1952.probe == 5) gate1952 = gate1952.observe(hasLiveOrigin());
        if (gate1952.probe == 6) gate1952 = gate1952.observe(canReachRecipient(target));
        if (gate1952.accept()) return false;
        final BendingPlayer light = target instanceof Player recipient ? BendingPlayer.getBendingPlayer(recipient) : null;
        var gate1953 = BloodGate.Afterglow_heal_gate2.observe(light == null);
        if (gate1953.probe == 2) gate1953 = gate1953.observe(light.hasElement(SpiritElement.LIGHT));
        if (gate1953.accept()) return false;
        double current = target.getHealth();
        double result = BloodRules.ray_heal(current, maxHealth.getValue(), event.getAmount(), true);
        if (result <= current) return false;
        target.setHealth(result);
        return true;
    }

    @Override
    public void remove() {
        if (pulse != null) {
            pulse.cancel();
            pulse = null;
        }
        super.remove();
    }
	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.Afterglow.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.Afterglow.isProgressable;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.PASSIVE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
