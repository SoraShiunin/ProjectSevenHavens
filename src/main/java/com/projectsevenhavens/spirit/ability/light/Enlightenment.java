package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.ChargeParticles;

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
    private double shield;
    private boolean closing;
    private org.bukkit.World castWorld;
    private final int castSlot;
    private static final int RAYS = 8;
    private final SpiritShards rays = new SpiritShards(RAYS);

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Enlightenment cast = getAbility(player, Enlightenment.class);
        if (cast != null && !cast.isRemoved() && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        Enlightenment cast = getAbility(player, Enlightenment.class);
        if (cast != null && !cast.isRemoved() && cast.begun < 0) cast.advance(true);
    }

    public Enlightenment(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		
		if (bPlayer == null || !LightBarrier.hasRoom() || hasAbility(player, Enlightenment.class) || LightBarrier.isPreparing(player) || !bPlayer.canBend(this)) {
			return;
		}
		
		if (bPlayer.isOnCooldown(this)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "EnlightenRadius"), 0, 8);
		potionPower = config.getInt(path + "EffectAmplifier");
		effectDuration = config.getLong(path + "EffectDuration");
		chargeTime = config.getDouble(path + "ChargeTime");
		enableForcefield = config.getBoolean(path + "Forcefield.Enabled");
		shieldRange = Math.clamp(config.getDouble(path + "Forcefield.ShieldRadius"), 0, 12);
		damage = config.getDouble(path + "Forcefield.Damage");
		repel = config.getDouble(path + "Forcefield.Repel");
		
		
		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.3F, 1F);
		
		potionDuration = (int) Math.clamp(effectDuration, 1, 6000) * 20;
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
		return false;
	}

    public static boolean isPreparing(Player player) {
        final Enlightenment session = getAbility(player, Enlightenment.class);
        return session != null && session.isStarted() && !session.isRemoved() && session.begun < 0;
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public boolean consumesSustainedStamina() { return begun >= 0; }
    @Override public void progress() { advance(false); }

    // Trace the expanding ground ring with alternating gold and pearl rays.
    private void drawCharge(long tick, double progress, double ring) {
        double radius = Math.max(.45, ring);
        Location center = player.getLocation().add(0, .13, 0);
        for (int i = 0; i < RAYS && !closing && begun < 0; i++) {
            double angle = tick * .06 + i * Math.TAU / RAYS;
            Location at = center.clone().add(radius * Math.cos(angle), .04 * Math.sin(angle * 2), radius * Math.sin(angle));
            if (!LightBarrier.allowed(this, at)) {
                rays.hide(i);
                continue;
            }
            float length = (float) (.14 + (i % 2 == 0 ? .33 : .13) * progress);
            rays.place(i, at, i % 2 == 0 ? SpiritPalette.LIGHT.accent : SpiritPalette.LIGHT.core,
                    length, .065F, .095F, -angle, .35 * (1 - progress));
        }
    }

    private void advance(boolean releasing) {
        if (closing || player.getWorld() != castWorld || !LightBarrier.eligible(this, player)
                || !ownsBlessing() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        long tick = getRunningTicks();
        if (begun < 0) {
            long charge = Math.max(1, Math.round(chargeTime * 20));
            if (tick > Math.max(200, charge)) { remove(); return; }
            if (!releasing && player.isSneaking()) {
                if (!Double.isFinite(radius)) return;
                boolean ready = tick >= charge;
                double progress = ChargeParticles.progress(tick, charge);
                double ring = radius * progress;
                drawCharge(tick, progress, ring);
                if (closing || begun >= 0 || tick != charge && tick % (ready ? 4 : 2) != 0) return;
                int points = ready ? 16 : 4 + (int) (8 * progress);
                for (int i = 0; i < points; i++) {
                    double angle = i * 2 * Math.PI / points + tick * .06;
                    Location at = player.getLocation().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
                    if (LightBarrier.allowed(this, at)) Methods.displaySpellInstantParticle(at, 1, 0, 0, 0, 0);
                }
                return;
            }
            if (tick < charge || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            begun = tick;
            rays.close();
            if (closing) return;
            var nearby = LightBarrier.companions(this, radius);
            int ticks = Math.clamp((long) potionDuration + Math.min(2, nearby.size()) * 50, 1, 120000);
            int level = Math.clamp((long) potionPower + (nearby.isEmpty() ? 0 : 1), 0, 255);
            addEffects(player, ticks, level);
            for (Player recipient : nearby) addEffects(recipient, ticks, Math.max(0, level - 2));
            if (closing) return;
            castWorld.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1F, .5F);
            Methods.spawnParticle(Particle.BLOCK, player.getEyeLocation(), 3, .25F, .25F, .25F, 0F, Material.GLOWSTONE.createBlockData());
            castWorld.playSound(player.getLocation(), Sound.BLOCK_GLASS_BREAK, 1F, 1F);
        }
        long age = tick - begun;
        if (age >= potionDuration) { remove(); return; }
        bPlayer.addCooldown(this);
        if (releasing || closing || !enableForcefield) return;
        shield += .325;
        if (shield <= shieldRange) LightBarrier.field(this, player.getLocation().add(0, shield, 0), shield, damage, repel, true);
    }

    private void addEffects(Player recipient, int duration, int level) {
        for (var type : java.util.List.of(PotionEffectType.SPEED, PotionEffectType.NIGHT_VISION, PotionEffectType.MINING_FATIGUE,
                PotionEffectType.DOLPHINS_GRACE, PotionEffectType.CONDUIT_POWER, PotionEffectType.GLOWING)) {
            if (closing || player.getWorld() != castWorld || !LightBarrier.eligible(this, recipient)) return;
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
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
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
