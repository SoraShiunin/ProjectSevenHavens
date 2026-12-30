package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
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

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Nightmare extends DarkAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Combo.Nightmare.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	
    private final int[] cursePlan = new int[6];

    private static PotionEffectType curseEffect(int op) {
        return switch (op) {
            case BloodRules.GLOOM_OP_BLINDNESS -> PotionEffectType.BLINDNESS;
            case BloodRules.GLOOM_OP_NAUSEA -> PotionEffectType.NAUSEA;
            case BloodRules.GLOOM_OP_SLOWNESS -> PotionEffectType.SLOWNESS;
            case BloodRules.GLOOM_OP_FATIGUE -> PotionEffectType.MINING_FATIGUE;
            case BloodRules.GLOOM_OP_WEAKNESS -> PotionEffectType.WEAKNESS;
            case BloodRules.GLOOM_OP_UNLUCK -> PotionEffectType.UNLUCK;
            default -> throw new IllegalStateException("Unknown Nightmare effect");
        };
    }

	private long cooldown;
	private double radius;
	private long effectDuration;
	private int effectPower;
	private int potionDuration;
	private double damage;
	private long releasedAt = -1;
    private org.bukkit.World castWorld;
    private boolean closing;
    private static final int SPIKES = BloodTuning.Constant_Nightmare_SPIKES;
    private final SpiritShards spikes = new SpiritShards(SPIKES, SpiritPalette.DARK);
    public boolean holding() {
        var policy = BloodGate.Nightmare_holding;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> releasedAt < 0;
                case 3 -> closing;
                case 4 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public void release() {
        if (!holding()) return;
        releasedAt = getRunningTicks();
        spikes.close();
        bPlayer.addCooldown(this);
    }
	private double size;
    private final double[] wave = new double[7], points = new double[37 + 2 * SPIKES];
    private final double[] pose = new double[72 + 5 * SPIKES];
    private final java.util.Set<java.util.UUID> contacted = new java.util.HashSet<>();
	private int rotation;

	public Nightmare(Player player) {
		super(player);

		var decision863 = BloodGate.Nightmare_Nightmare_decision1.observe(bPlayer == null);
		if (decision863.probe == 2) decision863 = decision863.observe(bPlayer.canBendIgnoreBinds(this));
		if (decision863.probe == 3) decision863 = decision863.observe(com.projectsevenhavens.spirit.ability.dark.DarkInputs.canHoldField(player));
		if (decision863.probe == 4) decision863 = decision863.observe(BloodTuning.Quota_NightmareCasts.admit(getAbilities(Nightmare.class).size()));
		if (decision863.probe == 5) decision863 = decision863.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (decision863.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = config.getDouble(path + "Radius");
		effectDuration = config.getInt(path + "EffectDuration");
		effectPower = config.getInt(path + "EffectAmplifier");
		damage = config.getDouble(path + "Damage");
		

		
        castWorld = player.getWorld();
        if (!Double.isFinite(radius)) return;
		if (!com.projectsevenhavens.spirit.ability.dark.DarkInputs.begin(this, 256)) return;
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 2F, .5F);
    }

    private void expand() {
        double previous = wave[1];
        size = wave[0];
        if (wave[6] == 0) return;
        double reach = size;
        Location center = player.getLocation();
        var candidates = Overtake.nearest(castWorld.getNearbyEntities(center, reach, reach, reach).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList(), center.toVector(), -1);
        for (Entity entity : candidates) {
			var gate1756 = BloodGate.Nightmare_expand_gate1.observe(isRemoved());
			if (gate1756.probe == 2) gate1756 = gate1756.observe(entities.size() == (int) wave[5]);
			if (gate1756.accept()) break;
            if (!(entity instanceof LivingEntity living)) continue;
            var box = living.getBoundingBox();
            var decision864 = BloodGate.Nightmare_expand_decision1.observe(BloodRules.haunt_swept(previous, reach, center.getX(), center.getZ(), box.getMinX(), box.getMinZ(), box.getMaxX(), box.getMaxZ()));
            if (decision864.probe == 2) decision864 = decision864.observe(eligible(living));
            if (decision864.probe == 3) decision864 = decision864.observe(contacted.add(living.getUniqueId()));
            if (decision864.accept()) {
				double health = living.getHealth() + living.getAbsorptionAmount();
                var liveBranch539 = BloodGate.Nightmare_expand_branch1.observe(damage > 0);
                if (liveBranch539.probe == 2) liveBranch539 = liveBranch539.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
                if (liveBranch539.probe == 3) liveBranch539 = liveBranch539.observe(living.getHealth() + living.getAbsorptionAmount() < health);
                if (liveBranch539.accept()) entities.add(living);
			}
		}
	}

	private boolean eligible(LivingEntity victim) {
		var policy = BloodGate.Nightmare_eligible;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> victim.getWorld() == castWorld;
		        case 2 -> player.getWorld() == castWorld;
		        case 3 -> DarkInputs.visibleOpponent(this, victim, player.getEyeLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		return "Nightmare";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Nightmare.isSneakAbility;
	}

	@Override
	public void progress() {
		var gate1757 = BloodGate.Nightmare_progress_gate1.observe(player.isOnline());
		if (gate1757.probe == 2) gate1757 = gate1757.observe(player.isDead());
		if (gate1757.probe == 3) gate1757 = gate1757.observe(player.getWorld() != castWorld);
		if (gate1757.probe == 4) gate1757 = gate1757.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1757.probe == 5) gate1757 = gate1757.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (gate1757.accept()) {
			remove();
			return;
		}
		
        long actions = BloodRules.finalmarktime_nightmare(getRunningTicks(), size, radius, entities.size(), effectDuration, effectPower, wave);
        potionDuration = (int) wave[2];
        effectPower = (int) wave[3];
        for (; actions != 0; actions >>>= 4) {
            switch ((int) (actions & 15)) {
                case BloodRules.FINALMARKTIME_OP_EXPAND -> expand();
                case BloodRules.FINALMARKTIME_OP_ANIMATE -> {
                    if (closing) return;
                    animateNightmare();
                }
                case BloodRules.FINALMARKTIME_OP_HELD -> {
                    if (closing) return;
                    var effectGate307 = BloodGate.Nightmare_progress_effect1.observe(holding());
                    if (effectGate307.probe == 2) effectGate307 = effectGate307.observe(player.isSneaking());
                    if (effectGate307.accept()) animateNightmare();
                }
                default -> throw new IllegalStateException("Unknown Nightmare phase");
            }
        }
        int phase = BloodRules.haunt_night(holding() && player.isSneaking(), getRunningTicks());
        if (phase < 0) { remove(); return; }
        if (phase == 1) {
			Methods.spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 5, .2F, .2F, .2F, .1F);
			return;
		}
		release();
		if (closing) return;
		int curse = BloodRules.gloom_curse(getRunningTicks(), releasedAt, config.getLong(path + "CurseDuration", effectDuration), cursePlan);
        if (curse < 0) { remove(); return; }
		for (Entity entity : entities) {
			LivingEntity victim = (LivingEntity) entity;
			if (closing) return;
			var gate1758 = BloodGate.Nightmare_progress_gate2.observe(victim.getWorld() != castWorld);
			if (gate1758.probe == 2) gate1758 = gate1758.observe(player.getWorld() != castWorld);
			if (gate1758.probe == 3) gate1758 = gate1758.observe(victim.getLocation().distanceSquared(player.getLocation()) > wave[4]);
			if (gate1758.probe == 4) gate1758 = gate1758.observe(DarkInputs.visibleOpponent(this, victim, player.getLocation().add(0, 1, 0)));
			if (gate1758.accept()) continue;
			Methods.spawnParticle(Particle.WITCH, victim.getEyeLocation(), 5, .2F, .2F, .2F, .1F);
			GeneralMethods.displayColoredParticle("48217A", victim.getEyeLocation(), 3, .2F, .2F, .2F);
			for (int i = 0; i < curse; i++) {
                var gate1759 = BloodGate.Nightmare_progress_gate3.observe(closing);
                if (gate1759.probe == 2) gate1759 = gate1759.observe(player.getWorld() != castWorld);
                if (gate1759.probe == 3) gate1759 = gate1759.observe(DarkInputs.opponent(this, victim));
                if (gate1759.accept()) break;
                victim.addPotionEffect(new PotionEffect(curseEffect(cursePlan[i]), potionDuration, effectPower));
            }
		}
	}
	@Override public void remove() {
        var gate1760 = BloodGate.Nightmare_remove_gate1.observe(closing);
        if (gate1760.probe == 2) gate1760 = gate1760.observe(isRemoved());
        if (gate1760.accept()) return;
        closing = true;
        spikes.close();
        var effectGate308 = BloodGate.Nightmare_remove_effect1.observe(isStarted());
        if (effectGate308.probe == 2) effectGate308 = effectGate308.observe(releasedAt < 0);
        if (effectGate308.accept()) bPlayer.addCooldown(this);
        super.remove();
    }
    private void animateNightmare() {
		rotation = BloodRules.gloom_spin(rotation, size, SPIKES, Math.PI, Math.TAU, points);
        for (int i = 0; i < 36; i++) {
            pose[2*i] = Math.cos(points[i]);
            pose[2*i+1] = Math.sin(points[i]);
        }
        for (int i = 0; i < SPIKES; i++) {
            int k = 72 + 5*i;
            pose[k] = Math.cos(points[37 + 2*i]);
            pose[k+1] = Math.sin(points[37 + 2*i]);
            pose[k+2] = Math.sin(points[38 + 2*i]);
        }
        int count = BloodRules.gloom_ring(size, SPIKES, points, pose);
        for (int i = 0; i < 36; i++) {
            Location loc = player.getLocation().clone().add(pose[2*i], 0, pose[2*i+1]);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, loc)) GeneralMethods.displayColoredParticle("48217A", loc);
        }
        // Keep the taller points moving slowly around the expanding particle ring.
        Location center = player.getLocation();
        for (int i = 0; i < count && holding(); i++) {
            int k = 72 + 5*i;
            Location at = center.clone().add(pose[k], pose[k+2], pose[k+1]);
            var gate1761 = BloodGate.Nightmare_animateNightmare_gate1.observe(at.getWorld() != castWorld);
            if (gate1761.probe == 2) gate1761 = gate1761.observe(at.getBlockY() < castWorld.getMinHeight());
            if (gate1761.probe == 3) gate1761 = gate1761.observe(at.getBlockY() >= castWorld.getMaxHeight());
            if (gate1761.probe == 4) gate1761 = gate1761.observe(!castWorld.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
            if (gate1761.probe == 5) gate1761 = gate1761.observe(castWorld.getWorldBorder().isInside(at));
            if (gate1761.probe == 6) gate1761 = gate1761.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate1761.accept()) {
                spikes.hide(i);
                continue;
            }
            spikes.place(i, at, SpiritPalette.DARK.segment(i), .095F, (float) pose[k+3], .14F, pose[k+4], .35);
        }
	}

	@Override
	public Object createNewComboInstance(Player player) {
		return new Nightmare(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
	    return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
	            com.projectsevenhavens.util.BloodRules.ASTRAL_OP_NIGHTMARE);
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Nightmare_Enabled);
    }

	@Override
	public String getAbilityType() {
		return OFFENSE;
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
