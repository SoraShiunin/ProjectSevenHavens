package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritConcealment;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Shadow extends DarkAbility {
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private boolean closing, blinking;
    private final SpiritConcealment concealment = new SpiritConcealment();

	
	private static String path = "Abilities.Spirits.DarkSpirit.Shadow.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long durationTicks;
    private static final PotionEffectType[] BUFFS = {PotionEffectType.RESISTANCE, PotionEffectType.INVISIBILITY,
            PotionEffectType.BLINDNESS, PotionEffectType.NIGHT_VISION};
    private final int[] levels = new int[BUFFS.length];
	private long duration;
	private double collisionRadius;
	private double range;
	
	public boolean isShadow;
	
	private Location location;
	
	public Shadow(Player player) {
		super(player);
		
		var decision860 = BloodGate.Shadow_Shadow_decision1.observe(bPlayer == null);
		if (decision860.probe == 2) decision860 = decision860.observe(bPlayer.canBend(this));
		if (decision860.probe == 3) decision860 = decision860.observe(hasAbility(player, Shadow.class));
		if (decision860.probe == 4) decision860 = decision860.observe(BloodTuning.Quota_ShadowCasts.admit(getAbilities(Shadow.class).size()));
		if (decision860.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		collisionRadius = config.getDouble(path + "CollisionRadius");
		range = config.getDouble(path + "TeleportRange");
		
		durationTicks = BloodRules.shade_shadow(duration, levels);
		
		DarkInputs.begin(this, 256);
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player.getLocation();
	}

	@Override
	public String getName() {
		return "Shadow";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Shadow.isSneakAbility;
	}

    private boolean ownsCast() {
        var gate1732 = BloodGate.Shadow_live_gate1.observe(closing);
        if (gate1732.probe == 2) gate1732 = gate1732.observe(isStarted());
        if (gate1732.probe == 3) gate1732 = gate1732.observe(isRemoved());
        if (gate1732.probe == 4) gate1732 = gate1732.observe(player.isOnline());
        if (gate1732.probe == 5) gate1732 = gate1732.observe(player.isDead());
        if (gate1732.probe == 6) gate1732 = gate1732.observe(binding.valid(this));
        return !gate1732.accept();
    }

    private boolean live() {
        if (!ownsCast()) return false;
        long plan = BloodRules.finalmarktime_shadow(getRunningTicks(), durationTicks);
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.FINALMARKTIME_OP_BENDING -> { if (!bPlayer.canBendIgnoreBindsCooldowns(this)) return false; }
                case BloodRules.FINALMARKTIME_OP_PROTECTION -> { if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return false; }
                default -> throw new IllegalStateException("Unknown Shadow check");
            }
        }
        // A permission hook may have ended or unbound us. Never hide players again after release.
        return ownsCast();
    }

    // Also handle a tap that finishes before the first progress tick.
    void release() {
        if (BloodRules.haunt_shadow(true, closing || blinking || isRemoved(), false, false) == 0) return;
        blinking = true;
        try {
            var effectGate302 = BloodGate.Shadow_release_effect1.observe(live());
            if (effectGate302.probe == 2) effectGate302 = effectGate302.observe(isRemoved());
            if (effectGate302.probe == 3) effectGate302 = effectGate302.observe(Methods.blink(player, this, range));
            if (effectGate302.accept())
                Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, .2F, .8F, .2F, .1F);
        } finally {
            remove();
        }
    }

    @Override public void progress() {
        boolean valid = live();
        int action = BloodRules.haunt_shadow(false, false, valid, valid && player.isSneaking());
        if (action < 0) { remove(); return; }
        if (action == 1) { release(); return; }
        isShadow = true;
        concealment.maintain(player);
        for (int i = 0; !closing && i < levels.length; i++) SpiritBuffs.maintain(player, this, BUFFS[i], levels[i]);
        if (closing) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, .5F);
        Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, .2F, .8F, .2F, .05F);
    }

    public static void registerCollisions() {
		//Main Ability
		CoreAbility mainAbil = CoreAbility.getAbility(Shadow.class);
		
		// Small abilities
		CoreAbility fireBlast = CoreAbility.getAbility(FireBlast.class);
		CoreAbility earthBlast = CoreAbility.getAbility(EarthBlast.class);
		CoreAbility waterManip = CoreAbility.getAbility(WaterManipulation.class);
		CoreAbility torrent = CoreAbility.getAbility(Torrent.class);
		CoreAbility airSwipe = CoreAbility.getAbility(AirSwipe.class);
		CoreAbility airBlast = CoreAbility.getAbility(AirBlast.class);
		CoreAbility combustion = CoreAbility.getAbility(Combustion.class);
		CoreAbility lightning = CoreAbility.getAbility(Lightning.class);
		
		CoreAbility[] smallAbilities = { airSwipe, earthBlast, waterManip, torrent, fireBlast, airBlast, 
				combustion, lightning };
		
		for (CoreAbility smallAbil : smallAbilities) {
			ProjectSevenHavens.getCollisionManager().addCollision(new Collision(mainAbil, smallAbil, true, true));
		}
	}

    @Override
    public boolean isCollidable() {
        return protectsCaster();
    }

    public boolean protectsCaster() {
        var policy = BloodGate.Shadow_protectsCaster;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isShadow;
                case 2 -> player != null;
                case 3 -> player.isSneaking();
                case 4 -> live();
                case 5 -> closing;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public void remove() {
        var gate1733 = BloodGate.Shadow_remove_gate1.observe(closing);
        if (gate1733.probe == 2) gate1733 = gate1733.observe(isRemoved());
        if (gate1733.accept()) return;
        closing = true;
        isShadow = false;
        for (long plan = BloodRules.darkdrive_shadow(isStarted()); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DARKDRIVE_OP_COOLDOWN -> bPlayer.addCooldown(this);
                case BloodRules.DARKDRIVE_OP_REVEAL -> concealment.release(player);
                case BloodRules.DARKDRIVE_OP_BUFFS -> {
                    for (var type : BUFFS) SpiritBuffs.release(player, this, type);
                }
                case BloodRules.DARKDRIVE_OP_REMOVE -> super.remove();
                case BloodRules.DARKDRIVE_OP_SMOKE -> {
                    var liveBranch552 = BloodGate.Shadow_remove_branch1.observe(player != null);
                    if (liveBranch552.probe == 2) liveBranch552 = liveBranch552.observe(player.isOnline());
                    if (liveBranch552.accept())
                        Methods.spawnParticle(Particle.LARGE_SMOKE, player.getLocation(), 5, 0.2F, 0.8F, 0.2F, 0.08F);
                }
                default -> throw new IllegalStateException("Unknown Shadow cleanup");
            }
        }
	}
	
	@Override
	public double getCollisionRadius() {
		return collisionRadius;
	}
	
	@Override
	public void handleCollision(Collision collision) {
		if (collision.isRemovingFirst()) {
            Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 5, .2F, .8F, .2F, .08F);
        }
        super.handleCollision(collision);
    }

    @Override
	public String getAbilityType() {
		return SpiritAbility.UTILITY;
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
