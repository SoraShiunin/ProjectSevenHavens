package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Sanctuary extends LightAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Combo.Sanctuary.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK, PotionEffectType.WITHER};
	
	private long cooldown;
	private double radius;
	private long duration;
	private double damage;
	private double repel;
	private int resistanceDuration;
	private int resistancePower;
	private double effectDuration;
	
	private double size;
	private int rotation;
    private final double[] wave = new double[32];
	private long durationTicks;
	
	private Location origin;
	Random rand = new Random();

	private final Set<java.util.UUID> repelled = new HashSet<>();

	public Sanctuary(Player player) {
		super(player);

		var gate1944 = BloodGate.Sanctuary_Sanctuary_gate1.observe(bPlayer == null);
		if (gate1944.probe == 2) gate1944 = gate1944.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate1944.accept()) {
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = config.getDouble(path + "Radius");
		duration = config.getLong(path + "Duration");
		effectDuration = config.getDouble(path + "EffectDuration");
		resistancePower = config.getInt(path + "EffectAmplifier");
		damage = config.getDouble(path + "Damage");
		repel = config.getDouble(path + "Repel");
        double[] setup = {radius, repel, 0, 0, 0};
        if (!BloodRules.healers_barrier(Math.round(duration / 50.0), Math.round(effectDuration * 20),
                resistancePower, damage, setup)) return;
        radius = setup[0];
        repel = setup[1];
        durationTicks = (long) setup[2];
        origin = player.getLocation();
        resistanceDuration = (int) setup[3];
        resistancePower = (int) setup[4];

        if (SpiritFieldTargets.begin(this)) bPlayer.addCooldown(this);
    }

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return origin;
	}

	@Override
	public String getName() {
		return "Sanctuary";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Sanctuary.isSneakAbility;
	}

	@Override
	public void progress() {
		var gate1945 = BloodGate.Sanctuary_progress_gate1.observe(player.isOnline());
		if (gate1945.probe == 2) gate1945 = gate1945.observe(player.isDead());
		if (gate1945.probe == 3) gate1945 = gate1945.observe(player.getWorld() != origin.getWorld());
		if (gate1945.probe == 4) gate1945 = gate1945.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1945.probe == 5) gate1945 = gate1945.observe(SpiritFieldTargets.allowed(this, origin));
		if (gate1945.accept()) {
			remove();
			return;
		}
        sanctuary();
    }

    private void sanctuary() {
        int action = BloodRules.healers_sanctuary(getRunningTicks(), durationTicks, size, radius, rotation, wave);
        if (action < 0) { remove(); return; }
        rotation = (int) wave[0];
        size = wave[1];
        if (action == 0) {
            origin.getWorld().playSound(origin, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1F, 1F);
            if (rand.nextInt((int) wave[2]) == 0)
                origin.getWorld().playSound(origin, Sound.BLOCK_PORTAL_AMBIENT, 1F, 1F);
            repelled.clear();
            return;
        }
        for (int i = 0; i < (int) wave[30]; i++) {
            double angle = wave[3+i];
            Location loc = origin.clone().add(size * Math.cos(angle), 0, size * Math.sin(angle));
            if (!SpiritFieldTargets.allowed(this, loc)) continue;
            Methods.displaySpellInstantParticle(loc, 3, 0F, 0F, 0F, 0F);
            Methods.spawnParticle(Particle.ENCHANT, loc, 3);
        }
        expandBarriers(size);
    }

    private void expandBarriers(double size) {
        var contacts = new ArrayList<Location>(54);
        for (int i = 0; i < (int) wave[31]; i++) {
            double angle = wave[7+i];
            for (int layer = 1; layer <= (int) wave[25]; layer++) {
                Location at = origin.clone().add(size * Math.cos(angle), layer, size * Math.sin(angle));
                if (!SpiritFieldTargets.allowed(this, at)) continue;
                contacts.add(at);
                Methods.spawnParticle(Particle.ENCHANTED_HIT, at, 3, .1F, .1F, .1F, 0F);
            }
        }
        double[] points = new double[3 * 54];
        int[] indices = new int[54];
        for (int i = 0; i < contacts.size(); i++) {
            var at = contacts.get(i);
            points[i * 3] = at.getX();
            points[i * 3 + 1] = at.getY();
            points[i * 3 + 2] = at.getZ();
        }
        int applied = 0;
        var center = origin.clone().add(0, wave[26], 0);
        for (Entity entity : origin.getWorld().getNearbyEntities(center, size, wave[27], size)) {
            var gate1946 = BloodGate.Sanctuary_expandBarriers_gate1.observe(isRemoved());
            if (gate1946.probe == 2) gate1946 = gate1946.observe(applied >= (int) wave[28]);
            if (gate1946.accept()) return;
            if (!(entity instanceof LivingEntity living) || !eligible(living)) continue;
            var body = living.getBoundingBox();
            // The samples overlap to cover the gaps between spokes. Never reach ahead of the visible wave.
            int matches = BloodRules.halo_contacts(origin.getX(), origin.getY(), origin.getZ(), size,
                    body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(),
                    points, contacts.size(), indices);
            for (int i = 0; i < matches; i++) {
                Location at = contacts.get(indices[i]);
                Vector ray = body.getCenter().subtract(at.toVector());
                if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, at, ray, wave[29])) continue;
                applyWave(living, at);
                applied++;
                break;
            }
        }
    }

    private boolean eligible(LivingEntity target) {
        return target != player && !isRemoved() && target.isValid() && !target.isDead()
                && player.getWorld() == origin.getWorld() && target.getWorld() == origin.getWorld()
                && !(target instanceof org.bukkit.entity.ArmorStand)
                && (!(target instanceof Player p) || p.isOnline() && player.canSee(p)
                    && p.getGameMode() != org.bukkit.GameMode.SPECTATOR && p.getGameMode() != org.bukkit.GameMode.CREATIVE)
                && SpiritFieldTargets.allowed(this, target.getLocation())
                && SpiritFieldTargets.allowed(this, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    private void applyWave(LivingEntity target, Location contact) {
        boolean monster = SpiritFieldTargets.monster(target);
        var bender = target instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
        var decision922 = BloodGate.Sanctuary_applyWave_decision1.observe(bender != null);
        if (decision922.probe == 2) decision922 = decision922.observe(bender.hasElement(SpiritElement.LIGHT));
        boolean light = decision922.accept();
        int action = BloodRules.healers_wave(target instanceof Player, monster, light,
                !light && bender != null && bender.hasElement(SpiritElement.DARK), damage);
        if (action == 0) return;
        if (action == 1) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
            for (PotionEffectType effect : negativeEffects) {
                if (!eligible(target)) return;
                if (target.hasPotionEffect(effect)) target.removePotionEffect(effect);
            }
            return;
        }
        if (!SpiritFieldTargets.hostile(this, target)) return;
        var gate1947 = BloodGate.Sanctuary_applyWave_gate1.observe(target.hasMetadata("BendingMovementImmunity"));
        if (gate1947.probe == 2) gate1947 = gate1947.observe(com.projectsevenhavens.util.MovementHandler.isStopped(target));
        if (gate1947.probe == 3) gate1947 = gate1947.observe(repelled.add(target.getUniqueId()));
        if (gate1947.accept()) {
            Vector delta = target.getLocation().toVector().subtract(contact.toVector());
            Vector current = target.getVelocity();
            double[] force = {current.getX(), current.getY(), current.getZ()};
            BloodRules.halo_repel(true, repel, delta.getX(), delta.getY(), delta.getZ(), force);
            Vector motion = new Vector(force[0], force[1], force[2]);
            GeneralMethods.trySetVelocity(this, target, motion, (affected, actual) ->
                    affected == target && eligible(target) && SpiritFieldTargets.hostile(this, target)
                            && !target.hasMetadata("BendingMovementImmunity")
                            && !com.projectsevenhavens.util.MovementHandler.isStopped(target)
                            && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, target.getLocation(), actual));
        }
        var effectGate362 = BloodGate.Sanctuary_applyWave_effect1.observe(action == 3);
        if (effectGate362.probe == 2) effectGate362 = effectGate362.observe(eligible(target));
        if (effectGate362.probe == 3) effectGate362 = effectGate362.observe(SpiritFieldTargets.hostile(this, target));
        if (effectGate362.accept())
            DamageHandler.damageEntity(target, damage, this);
    }

    @Override
    public Object createNewComboInstance(Player player) {
		return new Sanctuary(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
	    return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
	            com.projectsevenhavens.util.BloodRules.ASTRAL_OP_SANCTUARY);
	}

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Sanctuary_Enabled);
    }
	@Override
	public String getAbilityType() {
		return DEFENSE;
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
