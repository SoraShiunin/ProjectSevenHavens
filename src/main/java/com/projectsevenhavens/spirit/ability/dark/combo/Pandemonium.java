package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Random;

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
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Pandemonium extends DarkAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Combo.Pandemonium.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double radius, fullRadius;
	private double pull;
	private long duration;
	private int slowPower;
	private int slowDuration;
	private long effectDuration;
	
	private long durationTicks;
	private double size;
	private int rotation;
    private final double[] storm = new double[37], impulse = new double[3];
	
	private Location origin;
	private boolean closing;
	
	private final SpiritDisplayParts shards = new SpiritDisplayParts(8);
	Random rand = new Random();

	public Pandemonium(Player player) {
		super(player);

		var gate1778 = BloodGate.Pandemonium_Pandemonium_gate1.observe(bPlayer == null);
		if (gate1778.probe == 2) gate1778 = gate1778.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate1778.accept()) {
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = config.getDouble(path + "Radius");
		pull = config.getDouble(path + "Pull");
		duration = config.getLong(path + "Duration");
		slowPower = config.getInt(path + "EffectAmplifier");
		effectDuration = config.getLong(path + "EffectDuration");
		
        int[] settings = new int[3];
        radius = BloodRules.haunt_storm_settings(duration, effectDuration, slowPower, radius, pull, settings);
        if (!(radius > 0)) return;
        durationTicks = settings[0];
        slowDuration = settings[1];
        slowPower = settings[2];
		origin = player.getLocation();
		fullRadius = radius;
		size = 0;
		
        if (!SpiritFieldTargets.begin(this)) return;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 2F, .5F);
        bPlayer.addCooldown(this);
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
		return "Pandemonium";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Pandemonium.isSneakAbility;
	}

	@Override
	public void progress() {
		var gate1779 = BloodGate.Pandemonium_progress_gate1.observe(player.isOnline());
		if (gate1779.probe == 2) gate1779 = gate1779.observe(player.isDead());
		if (gate1779.probe == 3) gate1779 = gate1779.observe(player.getWorld() != origin.getWorld());
		if (gate1779.probe == 4) gate1779 = gate1779.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1779.probe == 5) gate1779 = gate1779.observe(SpiritFieldTargets.allowed(this, origin));
		if (gate1779.accept()) {
			remove();
			return;
		}
        pandemonium();
	}
	
	private void pandemonium() {
        int actions = BloodRules.finalmalady_storm(getRunningTicks(), durationTicks, rotation, fullRadius, pull,
                Math.PI, Math.toRadians(1), storm);
        if (actions < 0) { remove(); return; }
        radius = storm[0];
        if ((actions & 8) == 0) return;
        rotation = (int) storm[35];
        if ((actions & 1) != 0) {
            for (LivingEntity living : SpiritFieldTargets.candidates(origin, radius, player)) {
                if (isRemoved()) return;
                var gate1780 = BloodGate.Pandemonium_pandemonium_gate1.observe(com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living));
                if (gate1780.probe == 2) gate1780 = gate1780.observe(SpiritFieldTargets.within(this, origin, radius, living, false));
                if (gate1780.probe == 3) gate1780 = gate1780.observe(com.projectsevenhavens.util.MovementHandler.isStopped(living));
                if (gate1780.accept()) continue;
                Location at = living.getLocation();
                if (!BloodRules.finalmalady_pull(origin.getX(), origin.getY(), origin.getZ(), at.getX(), at.getY(),
                        at.getZ(), storm[2], impulse)) continue;
                Vector velocity = new Vector(impulse[0], impulse[1], impulse[2]);
                GeneralMethods.trySetVelocity(this, living, velocity, (affected, actual) ->
                        affected == living && !closing && player.getWorld() == origin.getWorld()
                                && com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)
                                && !com.projectsevenhavens.util.MovementHandler.isStopped(living)
                                && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this,
                                        living instanceof Player rider ? rider : null, living.getLocation(), actual) && !closing);
                if (closing) return;
                if (!com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)) continue;
                living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowDuration, slowPower));
            }
        }
        size = storm[1];
        if ((actions & 2) != 0) {
            origin.getWorld().playSound(origin, Sound.BLOCK_BEACON_AMBIENT, 2F, .5F);
            if (rand.nextBoolean()) origin.getWorld().playSound(origin, Sound.BLOCK_PORTAL_TRAVEL, 1F, 1F);
            return;
        }
        drawShards();
        var gate1781 = BloodGate.Pandemonium_pandemonium_gate2.observe(isRemoved());
        if (gate1781.probe == 2) gate1781 = gate1781.observe((actions & 4) == 0);
        if (gate1781.accept()) return;
        for (int i = 13; i < 17; i++) {
            double angle = storm[i];
            Location at = origin.clone().add(size * Math.cos(angle), 0, size * Math.sin(angle));
            if (SpiritFieldTargets.allowed(this, at))
                Methods.spawnParticle(Particle.SMOKE, at, 3, .2F, .2F, .2F, 0);
        }
        var marked = new java.util.HashSet<java.util.UUID>();
        for (int i = 17; i < 35; i++) {
            double angle = storm[i];
            Location at = origin.clone().add(size * Math.cos(angle), 0, size * Math.sin(angle));
            if (!SpiritFieldTargets.allowed(this, at)) continue;

            Methods.spawnParticle(Particle.WITCH, at, 1, .1F, .1F, .1F, .1F);
            if (!BloodTuning.Quota_Pandemonium_marked.admit(marked.size())) continue;
            for (Entity entity : at.getWorld().getNearbyEntities(at, storm[36], storm[36], storm[36])) {
                if (!BloodTuning.Quota_Pandemonium_marked.admit(marked.size())) break;
                if (entity instanceof LivingEntity living) {
                    var liveBranch541 = BloodGate.Pandemonium_pandemonium_branch1.observe(com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living));
                    if (liveBranch541.probe == 2) liveBranch541 = liveBranch541.observe(marked.add(entity.getUniqueId()));
                    if (liveBranch541.accept()) {
                    Methods.spawnParticle(Particle.WITCH, entity.getLocation(), 1, .3F, .3F, .3F, .05F);
                }
                }
            }
        }
    }

    private void drawShards() {
        for (int i = 0; !closing && i < 8; i++) {
            double angle = storm[3 + i];
            Vector radial = new Vector(Math.cos(angle), 0, Math.sin(angle));
            Location at = origin.clone().add(radial.clone().multiply(storm[11])).add(0, .28, 0);
            if (!SpiritFieldTargets.allowed(this, at)) {
                shards.hide(i);
                continue;
            }
            at.setDirection(radial);
            if (!shards.due(i)) continue;
            float length = (float) storm[12];
            var rotation = new org.joml.Quaternionf().rotateZ((float) (angle * .3));
            var material = SpiritPalette.DARK.segment(i);
            if (!shards.pose(i, at, material, .14f, .26f, length, rotation)) continue;
            var shard = shards.place(i, at, material);
            if (shard == null) continue;
            if (shard.getTeleportDuration() == 0) DisplayMotion.smooth(shard);
            DisplayMotion.transform(shard, new org.bukkit.util.Transformation(
                    rotation.transform(new org.joml.Vector3f(-.07f, -.13f, -length / 2)), rotation,
                    new org.joml.Vector3f(.14f, .26f, length), new org.joml.Quaternionf()));
        }
    }

    @Override
    public void remove() {
        var gate1782 = BloodGate.Pandemonium_remove_gate1.observe(closing);
        if (gate1782.probe == 2) gate1782 = gate1782.observe(isRemoved());
        if (gate1782.accept()) return;
        closing = true;
        shards.close();
        super.remove();
    }

    @Override
	public Object createNewComboInstance(Player player) {
		return new Pandemonium(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
	    return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
	            com.projectsevenhavens.util.BloodRules.ASTRAL_OP_PANDEMONIUM);
	}
	

	@Override
	public String getAbilityType() {
		return UTILITY;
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
