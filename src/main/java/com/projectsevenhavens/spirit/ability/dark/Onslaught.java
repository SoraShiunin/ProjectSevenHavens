package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Onslaught extends DarkAbility {
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private boolean closing;
	
	private static String path = "Abilities.Spirits.DarkSpirit.Onslaught.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double speed;
	private final double[] rush = new double[10];
	private double damage;
	private double duration;
	private int potionDuration;
	private int potionPower;
	private double hitRadius;
	private long poisonDuration;
	
	
	private Vector direction;

	public Onslaught(Player player) {
		super(player);
		var decision852 = BloodGate.Onslaught_Onslaught_decision1.observe(bPlayer == null);
		if (decision852.probe == 2) decision852 = decision852.observe(BloodTuning.Quota_OnslaughtCasts.admit(getAbilities(Onslaught.class).size()));
		if (decision852.probe == 3) decision852 = decision852.observe(player.isSneaking());
		if (decision852.probe == 4) decision852 = decision852.observe(bPlayer.canBend(this));
		if (decision852.probe == 5) decision852 = decision852.observe(hasAbility(player, Onslaught.class));
		if (decision852.accept()) return;
		setFields();
		if (!DarkInputs.begin(this, 256)) return;
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, .5F);
		smoke(10, .1F);
	}

	private void smoke(int count, float speed) {
		Methods.spawnParticle(Particle.SMOKE, player.getLocation(), count, .2F, .8F, .2F, speed);
	}
    private void setFields() {
		cooldown = config.getLong(path + "Cooldown");
		speed = config.getDouble(path + "Speed");
		damage = config.getDouble(path + "Damage");
		duration = config.getDouble(path + "Duration");
		poisonDuration = config.getLong(path + "EffectDuration");
		int power = config.getInt(path + "EffectAmplifier");
        direction = GeneralMethods.getBendingPosition(player).getDirection();
        int[] effects = new int[2];
        hitRadius = BloodRules.malice_rush(poisonDuration, power, config.getDouble(path + "Radius", BloodTuning.Read_Onslaught_Radius), effects);
        potionPower = effects[0];
        potionDuration = effects[1];
    }
    
	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player == null ? null : player.getLocation();
	}

	@Override
	public String getName() {
		return "Onslaught";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Onslaught.isSneakAbility;
	}

	@Override
	public void progress() {
		var decision853 = BloodGate.Onslaught_progress_decision1.observe(binding.valid(this));
		if (decision853.probe == 2) decision853 = decision853.observe(player.isOnline());
		if (decision853.probe == 3) decision853 = decision853.observe(player.isDead());
		if (decision853.probe == 4) decision853 = decision853.observe(player.isSneaking());
		if (decision853.probe == 5) decision853 = decision853.observe(BloodRules.cyclones_rush(direction.getX(), direction.getY(), direction.getZ(), speed, getRunningTicks(), duration, rush));
		if (decision853.probe == 6) decision853 = decision853.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision853.accept()) { remove(); return; }
        Vector velocity = new Vector(rush[0], rush[1], rush[2]);
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
			remove();
			return;
		}
		if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
				affected == player && !closing && player.isOnline() && !player.isDead() && player.isSneaking()
						&& binding.valid(this) && bPlayer.canBendIgnoreBindsCooldowns(this)
						&& com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual) && !closing)) {
			remove();
			return;
		}
		smoke((int) rush[7], (float) rush[8]);
		Location chest = player.getLocation().add(0, rush[6], 0);
		float spread = (float) rush[9];
		Methods.spawnParticle(Particle.WITCH, chest, (int) rush[7], spread, spread, spread, 1F);
		Methods.spawnParticle(Particle.DRAGON_BREATH, chest, (int) rush[7], 0F, 0F, 0F, (float) rush[8], 1F);
		if (isRemoved()) return;
		com.projectsevenhavens.spirit.ability.api.SpiritBuffs.maintain(player, this, PotionEffectType.RESISTANCE, (int) rush[3]);
		// The rush follows the caster's body and its smoke, including crouching and scale changes.
		var body = player.getBoundingBox().expand(rush[4]);
		int checked = 0;
        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), hitRadius, hitRadius, hitRadius)) {
            if (isRemoved()) return;
			if (!(entity instanceof LivingEntity living) || living == player) continue;
            var box = living.getBoundingBox();
            int contact = BloodRules.demon_overlap(body.getMinX(), body.getMinY(), body.getMinZ(),
                    body.getMaxX(), body.getMaxY(), body.getMaxZ(), box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ(), checked, (int) rush[5]);
            if (contact == 0) continue;
            if (contact < 0) break;
            checked = contact;
            if (!DarkInputs.visibleOpponent(this, living, player.getEyeLocation())) continue;
            boolean hit = DamageHandler.damageEntityConfirmed(living, damage, this);
            int action = BloodRules.cyclones_hit(0, hit, hit && binding.valid(this) && DarkInputs.opponent(this, living), closing);
            if (action != 1) continue;
			player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, .4F, .5F);
			Location impact = living.getLocation();
			Methods.spawnParticle(Particle.EXPLOSION, impact, 1);
			living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, potionDuration, potionPower));
			if (BloodRules.cyclones_hit(1, hit, binding.valid(this) && DarkInputs.opponent(this, living), closing) == 2)
				living.addPotionEffect(new PotionEffect(PotionEffectType.POISON, potionDuration, potionPower));
			if (BloodRules.cyclones_hit(2, hit, !closing && !isRemoved() && binding.valid(this), closing) == 4)
				ExplosionDebris.burst(this, impact, SpiritPalette.DARK.core);
		}
	}

	@Override
	public void remove() {
        var gate1710 = BloodGate.Onslaught_remove_gate1.observe(closing);
        if (gate1710.probe == 2) gate1710 = gate1710.observe(isRemoved());
        if (gate1710.accept()) return;
        closing = true;
        com.projectsevenhavens.spirit.ability.api.SpiritBuffs.release(player, this, PotionEffectType.RESISTANCE);
		var gate1711 = BloodGate.Onslaught_remove_gate2.observe(isStarted());
		if (gate1711.probe == 2) gate1711 = gate1711.observe(isRemoved());
		if (gate1711.accept()) {
			bPlayer.addCooldown(this);
			if (player.isOnline()) smoke(10, .1F);
		}
		super.remove();
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Onslaught_Enabled);
    }
	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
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
