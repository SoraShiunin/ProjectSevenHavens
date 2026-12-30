package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Enlightenment extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Enlightenment.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double radius;
	private int potionPower;
	private int potionDuration;
	private double chargeTime;
	private long effectDuration;
	private double shieldRange;
	private double damage;
	private double repel;
	private boolean enableForcefield;
	
    private long begun = -1;
    private boolean sustaining;
    private double shield;
    private final double[] sweep = new double[18];
    private boolean closing;
    private org.bukkit.World castWorld;
    private final int castSlot;
    private static final int RAYS = BloodTuning.Constant_Enlightenment_RAYS;
    private final SpiritShards rays = new SpiritShards(RAYS);

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Enlightenment cast = getAbility(player, Enlightenment.class);
        var effectGate316 = BloodGate.Enlightenment_bindingChanged_effect1.observe(cast != null);
        if (effectGate316.probe == 2) effectGate316 = effectGate316.observe(cast.isRemoved());
        if (effectGate316.probe == 3) effectGate316 = effectGate316.observe(cast.castSlot == slotOneBased);
        if (effectGate316.probe == 4) effectGate316 = effectGate316.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate316.accept()) cast.remove();
    }

    public static void release(Player player) {
        Enlightenment cast = getAbility(player, Enlightenment.class);
        var effectGate317 = BloodGate.Enlightenment_release_effect1.observe(cast != null);
        if (effectGate317.probe == 2) effectGate317 = effectGate317.observe(cast.isRemoved());
        if (effectGate317.probe == 3) effectGate317 = effectGate317.observe(cast.begun < 0);
        if (effectGate317.accept()) cast.advance(true);
    }

    public Enlightenment(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		
		var gate1798 = BloodGate.Enlightenment_Enlightenment_gate1.observe(bPlayer == null);
		if (gate1798.probe == 2) gate1798 = gate1798.observe(LightBarrier.hasRoom());
		if (gate1798.probe == 3) gate1798 = gate1798.observe(hasAbility(player, Enlightenment.class));
		if (gate1798.probe == 4) gate1798 = gate1798.observe(LightBarrier.isPreparing(player));
		if (gate1798.probe == 5) gate1798 = gate1798.observe(bPlayer.canBend(this));
		if (gate1798.accept()) {
			return;
		}
		
		if (bPlayer.isOnCooldown(this)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "EnlightenRadius"), BloodTuning.Rule_Enlightenment_Bounds_EnlightenRadius_Min, BloodTuning.Rule_Enlightenment_Bounds_EnlightenRadius_Max);
		potionPower = config.getInt(path + "EffectAmplifier");
		effectDuration = config.getLong(path + "EffectDuration");
		chargeTime = config.getDouble(path + "ChargeTime");
		enableForcefield = config.getBoolean(path + "Forcefield.Enabled");
		shieldRange = Math.clamp(config.getDouble(path + "Forcefield.ShieldRadius"), BloodTuning.Rule_Enlightenment_Bounds_Forcefield_ShieldRadius_Min, BloodTuning.Rule_Enlightenment_Bounds_Forcefield_ShieldRadius_Max);
		damage = config.getDouble(path + "Forcefield.Damage");
		repel = config.getDouble(path + "Forcefield.Repel");
		
		
		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.3F, 1F);
		
		potionDuration = (int) Math.clamp(effectDuration, BloodTuning.Rule_Enlightenment_Bounds_effectDuration_Min, BloodTuning.Rule_Enlightenment_Bounds_effectDuration_Max) * 20;
        castWorld = player.getWorld();
		
        if (!LightBarrier.reserve(player)) return;
        try {
            start(false);
        } finally {
            LightBarrier.unreserve(player);
        }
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
		return "Enlightenment";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Enlightenment.isSneakAbility;
	}

    public static boolean isPreparing(Player player) {
        final Enlightenment session = getAbility(player, Enlightenment.class);
        var decision870 = BloodGate.Enlightenment_isPreparing_decision1.observe(session != null);
        if (decision870.probe == 2) decision870 = decision870.observe(session.isStarted());
        if (decision870.probe == 3) decision870 = decision870.observe(session.isRemoved());
        if (decision870.probe == 4) decision870 = decision870.observe(session.begun < 0);
        return decision870.accept();
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Enlightenment_consumesSustainedStamina.observe(sustaining).accept(); }
    @Override public void progress() { advance(false); }

    // Trace the expanding ground ring with alternating gold and pearl rays.
    private void drawCharge(long tick, double progress, double ring) {
        double[] pose = new double[6 + RAYS * 3];
        int count = BloodRules.lightdrive_rays(tick, progress, ring, Math.TAU, pose);
        Location center = player.getLocation().add(0, pose[1], 0);
        for (int i = 0; i < count && !closing && begun < 0; i++) {
            int row = 6 + 3 * i;
            double angle = pose[row];
            Location at = center.clone().add(pose[0] * Math.cos(angle), pose[2] * Math.sin(angle * 2), pose[0] * Math.sin(angle));
            if (!LightBarrier.allowed(this, at)) {
                rays.hide(i);
                continue;
            }
            rays.place(i, at, pose[row + 2] != 0 ? SpiritPalette.LIGHT.accent : SpiritPalette.LIGHT.core,
                    (float) pose[row + 1], (float) pose[3], (float) pose[4], -angle, pose[5]);
        }
    }

    private void advance(boolean releasing) {
        var gate1799 = BloodGate.Enlightenment_advance_gate1.observe(closing);
        if (gate1799.probe == 2) gate1799 = gate1799.observe(player.getWorld() != castWorld);
        if (gate1799.probe == 3) gate1799 = gate1799.observe(LightBarrier.eligible(this, player));
        if (gate1799.probe == 4) gate1799 = gate1799.observe(ownsBlessing());
        if (gate1799.probe == 5) gate1799 = gate1799.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1799.accept()) {
            remove();
            return;
        }
        long tick = getRunningTicks();
        int[] ops = new int[8];
        int count = BloodRules.lightdrive_enlighten(tick, begun, Math.round(chargeTime * 20),
                begun < 0 && !releasing && player.isSneaking(), radius, sweep, ops);
        double ring = sweep[1];
        for (int i = 0; i < count; i++) {
            switch (ops[i]) {
                case -1 -> { remove(); return; }
                case 1 -> drawCharge(tick, sweep[0], ring);
                case 2 -> {
                    var gate1800 = BloodGate.Enlightenment_advance_gate2.observe(closing);
                    if (gate1800.probe == 2) gate1800 = gate1800.observe(begun >= 0);
                    if (gate1800.accept()) return;
                    for (int ray = 0; ray < ops[6]; ray++) {
                        double angle = sweep[ray + 2];
                        Location at = player.getLocation().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
                        if (LightBarrier.allowed(this, at)) Methods.displaySpellInstantParticle(at, 1, 0, 0, 0, 0);
                    }
                }
                case 3 -> {
                    if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
                }
                case 4 -> {
                    begun = tick;
                    sustaining = ops[7] != 0;
                    rays.close();
                    if (closing) return;
                }
                case 5 -> {
                    var nearby = LightBarrier.companions(this, radius);
                    int[] levels = new int[2];
                    int ticks = BloodRules.light_blessing(potionDuration, potionPower, nearby.size(), levels);
                    addEffects(player, ticks, levels[0]);
                    for (Player recipient : nearby) addEffects(recipient, ticks, levels[1]);
                    if (closing) return;
                }
                case 6 -> {
                    castWorld.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1F, .5F);
                    Methods.spawnParticle(Particle.BLOCK, player.getEyeLocation(), 3, .25F, .25F, .25F, 0F, Material.GLOWSTONE.createBlockData());
                    castWorld.playSound(player.getLocation(), Sound.BLOCK_GLASS_BREAK, 1F, 1F);
                }
                case 7 -> {
                    double[] field = new double[1];
                    int action = BloodRules.lightdrive_shield(tick, begun, potionDuration, releasing, enableForcefield, shield, shieldRange, field);
                    if (action < 0) { remove(); return; }
                    if ((action & 1) != 0) bPlayer.addCooldown(this);
                    if (closing) return;
                    if ((action & 2) != 0) shield = field[0];
                    if ((action & 4) != 0) LightBarrier.field(this, player.getLocation().add(0, shield, 0), shield, damage, repel, true);
                }
            }
        }
    }

    private void addEffects(Player recipient, int duration, int level) {
        for (var type : java.util.List.of(PotionEffectType.SPEED, PotionEffectType.NIGHT_VISION, PotionEffectType.MINING_FATIGUE,
                PotionEffectType.DOLPHINS_GRACE, PotionEffectType.CONDUIT_POWER, PotionEffectType.GLOWING)) {
            var gate1801 = BloodGate.Enlightenment_addEffects_gate1.observe(closing);
            if (gate1801.probe == 2) gate1801 = gate1801.observe(player.getWorld() != castWorld);
            if (gate1801.probe == 3) gate1801 = gate1801.observe(LightBarrier.eligible(this, recipient));
            if (gate1801.accept()) return;
            recipient.addPotionEffect(new PotionEffect(type, duration, level));
        }
    }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        try {
            rays.close();
            if (begun >= 0) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Enlightenment_Enabled);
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
