package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public final class Wish2 extends LightAbility {

	private String path() { return "Abilities.Spirits.LightSpirit." + getName() + "."; }
	FileConfiguration config = SpiritModule.getConfig();

	private long cooldown;
	private long chargeTime;
	private long waitDuration;


    private final int castSlot;
    private final World castWorld;
    private final SpiritDisplayParts fragments = new SpiritDisplayParts(8);
    private long releaseTick = -1;
    private Location releaseOrigin;
	private double absorptionHealthRatio;
	private int healthBoostDuration;
	private int healthBoostPower;
	private int regenerationDuration;
	private int regenerationPower;
	private long wishDuration;

    private boolean closing;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Wish2 cast = preparing(player);
        var effectGate353 = BloodGate.Wish2_bindingChanged_effect1.observe(cast != null);
        if (effectGate353.probe == 2) effectGate353 = effectGate353.observe(cast.castSlot == slotOneBased);
        if (effectGate353.probe == 3) effectGate353 = effectGate353.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate353.accept()) cast.remove();
    }

    public static void release(Player player) {
        Wish2 cast = preparing(player);
        if (cast != null) cast.advance(true);
    }

    boolean pending() { return releaseTick >= 0; }

	public Wish2(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

		var gate1909 = BloodGate.Wish2_Wish2_gate1.observe(bPlayer == null);
		if (gate1909.probe == 2) gate1909 = gate1909.observe(Wish.isPreparing(player));
		if (gate1909.probe == 3) gate1909 = gate1909.observe(Wish2.isPreparing(player));
		if (gate1909.probe == 4) gate1909 = gate1909.observe(Wish.hasRoom(false));
		if (gate1909.probe == 5) gate1909 = gate1909.observe(Wish.hasRoom(true));
		if (gate1909.probe == 6) gate1909 = gate1909.observe(bPlayer.canBend(this));
		if (gate1909.accept()) {
			return;
		}

		cooldown = config.getLong(path() + "Cooldown", 10000);
		chargeTime = config.getLong(path() + "ChargeTime", 1500);
		waitDuration = config.getLong(path() + "WaitDuration", 6000);
		absorptionHealthRatio = config.getDouble(path() + "AbsorptionHealthRatio", .325);
		healthBoostDuration = config.getInt(path() + "HealthBoostDuration", 600);
		healthBoostPower = config.getInt(path() + "HealthBoostPower", 9);
		regenerationDuration = config.getInt(path() + "RegenerationDuration", 50);
		regenerationPower = config.getInt(path() + "RegenerationPower", 5);
		wishDuration = config.getLong(path() + "WishDuration", 600);


        if (!Wish.reserve(player)) return;
        try {
            start(false);
        } finally {
            Wish.unreserve(player);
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
		return "Wish2";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Wish2.isSneakAbility;
	}

    public static boolean isPreparing(Player player) {
        return preparing(player) != null;
    }

    private static Wish2 preparing(Player player) {
        for (var wish : getAbilities(player, Wish2.class))
            {
                var liveBranch580 = BloodGate.Wish2_preparing_branch1.observe(wish.closing);
                if (liveBranch580.probe == 2) liveBranch580 = liveBranch580.observe(wish.isRemoved());
                if (liveBranch580.probe == 3) liveBranch580 = liveBranch580.observe(wish.releaseTick < 0);
                if (liveBranch580.accept()) return wish;
            }
        return null;
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision915 = BloodGate.Wish2_ownsPreparation_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision915.probe == 2) decision915 = decision915.observe(bPlayer.canBendIgnoreBinds(this));
        return decision915.accept();
    }

	@Override
    public void progress() { advance(false); }

    private void advance(boolean releasing) {
        var gate1910 = BloodGate.Wish2_advance_gate1.observe(closing);
        if (gate1910.probe == 2) gate1910 = gate1910.observe(player.isOnline());
        if (gate1910.probe == 3) gate1910 = gate1910.observe(player.isDead());
        if (gate1910.probe == 4) gate1910 = gate1910.observe(castWorld != player.getWorld());
        if (gate1910.accept()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        var gate1911 = BloodGate.Wish2_advance_gate2.observe(releaseTick < 0);
        if (gate1911.probe == 2) gate1911 = gate1911.observe(ownsPreparation());
        if (gate1911.probe == 3) gate1911 = gate1911.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1911.accept()) {
            remove();
            return;
        }
        double[] progress = new double[2];
        int[] actions = new int[9];
        int count = BloodRules.healers_wish(age, releaseTick, releaseTick < 0 && !releasing && player.isSneaking(),
                true, chargeTime, waitDuration, progress, actions);
        for (int step = 0; step < count; step++) {
            switch (actions[step]) {
                case 1 -> drawFragments(player.getLocation().add(0, progress[1], 0), progress[0], age, false);
                case 2 -> Methods.spawnParticle(Particle.END_ROD, player.getLocation().add(0, progress[1], 0),
                        2, .15F, .15F, .15F, 0);
                case 3 -> {
                    var gate1912 = BloodGate.Wish2_advance_gate3.observe(Wish.canRelease(player));
                    if (gate1912.probe == 2) gate1912 = gate1912.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
                    if (gate1912.accept()) {
                        remove();
                        return;
                    }
                }
                case 4 -> {
                    releaseTick = age;
                    releaseOrigin = player.getLocation().add(0, progress[1], 0);
                    bPlayer.addCooldown(this);
                    var gate1913 = BloodGate.Wish2_advance_gate4.observe(closing);
                    if (gate1913.probe == 2) gate1913 = gate1913.observe(player.getWorld() != castWorld);
                    if (gate1913.accept()) return;
                }
                case 5 -> {
                    drawFragments(releaseOrigin, 1, age, true);
                    if (closing) return;
                }
                case 6 -> {
                    player.getWorld().playSound(releaseOrigin, Sound.BLOCK_PORTAL_AMBIENT, .5F, 1F);
                }
                case 7 -> {
                    if (fragments.isEmpty()) continue;
                    fragments.clear();
                    double[] frame = new double[14];
                    int motes = BloodRules.healers_fragments(2, age, 1, frame);
                    for (int i = 0; i < motes; i++) {
                        Location point = releaseOrigin.clone().add(Math.cos(frame[i]) * frame[8],
                                frame[9], Math.sin(frame[i]) * frame[8]);
                        if (allowed(point)) Methods.spawnParticle(Particle.END_ROD, point, 2, .1F, 1.5F, .1F, 0);
                    }
                }
                case 8 -> { if (canReward()) grantWish(); }
                case 9 -> remove();
            }
        }
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Wish2.consumesSustainedStamina; }

    private boolean allowed(Location point) {
        var policy = BloodGate.Wish2_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> point.getWorld() == castWorld;
                case 2 -> point.getBlockY() >= castWorld.getMinHeight();
                case 3 -> point.getBlockY() < castWorld.getMaxHeight();
                case 4 -> castWorld.getWorldBorder().isInside(point);
                case 5 -> castWorld.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(this, point);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean canReward() {
        var policy = BloodGate.Wish2_canReward;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> player.isOnline();
                case 3 -> player.isDead();
                case 4 -> player.getWorld() == castWorld;
                case 5 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 6 -> allowed(player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void drawFragments(Location center, double progress, long age, boolean released) {
        double[] frame = new double[14];
        int count = BloodRules.healers_fragments(released ? 1 : 0, age, progress, frame);
        for (int i = 0; !closing && i < count; i++) {
            double angle = frame[i], radius = frame[8];
            double y = released ? frame[9] : frame[10] * Math.sin(angle * 2) * frame[11];
            Location point = center.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            if (!allowed(point)) {
                fragments.hide(i);
                continue;
            }
            point.setYaw(0);
            point.setPitch(0);
            var gate1914 = BloodGate.Wish2_drawFragments_gate1.observe(released);
            if (gate1914.probe == 2) gate1914 = gate1914.observe(fragments.due(i));
            if (gate1914.accept()) continue;
            float width = (float) frame[12], height = (float) frame[13];
            Quaternionf rotation = released ? new Quaternionf()
                    : new Quaternionf().rotationYXZ((float) angle, (float) -Math.atan(.4), (float) angle);
            var material = SpiritPalette.LIGHT.core;
            var gate1915 = BloodGate.Wish2_drawFragments_gate2.observe(released);
            if (gate1915.probe == 2) gate1915 = gate1915.observe(fragments.pose(i, point, material, width, height, width, rotation));
            if (gate1915.accept()) continue;
            var fragment = fragments.place(i, point, material);
            if (fragment == null) continue;
            Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
            if (fragment.getTeleportDuration() == 0) DisplayMotion.smooth(fragment);
            DisplayMotion.transform(fragment, new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
        }
    }

    private void grantWish() {
        Location center = player.getLocation();
        player.getWorld().playSound(center, Sound.ENTITY_PLAYER_LEVELUP, .5F, 1F);
        {
            double healing = config.getDouble(path() + "Healing", 4);
            var maximum = player.getAttribute(Attribute.MAX_HEALTH);
            var liveBranch581 = BloodGate.Wish2_grantWish_branch1.observe(maximum != null);
            if (liveBranch581.probe == 2) liveBranch581 = liveBranch581.observe(BloodRules.healers_regain(0, healing, 0, 0) > 0);
            if (liveBranch581.accept()) {
                var event = new org.bukkit.event.entity.EntityRegainHealthEvent(player, healing,
                        org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.CUSTOM);
                org.bukkit.Bukkit.getPluginManager().callEvent(event);
                if (!canReward()) return;
                var effectGate354 = BloodGate.Wish2_grantWish_effect1.observe(event.isCancelled());
                if (effectGate354.probe == 2) effectGate354 = effectGate354.observe(BloodRules.healers_regain(0, event.getAmount(), 0, 0) > 0);
                if (effectGate354.accept())
                    player.setHealth(BloodRules.healers_regain(1, event.getAmount(), maximum.getValue(), player.getHealth()));
            }
            grantEffects();
            if (!canReward()) return;
        }
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            double amount = BloodRules.healers_regain(2, absorptionHealthRatio, maxHealth.getValue(), 0);
            if (canReward()) com.projectsevenhavens.spirit.utilities.WishShield.install(this, amount, wishDuration);
        }

        Methods.spawnParticle(Particle.END_ROD, center.add(0, 1.1, 0), 32, .8F, .8F, .8F, .1F);
    }

    @Override public String getDescription() { return "Release a wish of light. After a short delay, recover health and gain temporary regeneration, extra maximum health and absorption."; }
    @Override public String getInstructions() { return "Hold sneak to gather light. Release once charged, then wait for the wish to resolve."; }

    private void grantEffects() {
        int[] effects = {healthBoostDuration, healthBoostPower, regenerationDuration, regenerationPower};
        absorptionHealthRatio = BloodRules.halo_wish(1, absorptionHealthRatio, 0, true, effects);
        var effectGate355 = BloodGate.Wish2_grantEffects_effect1.observe(canReward());
        if (effectGate355.probe == 2) effectGate355 = effectGate355.observe(effects[0] > 0);
        if (effectGate355.accept())
            player.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, effects[0], effects[1]));
        var effectGate356 = BloodGate.Wish2_grantEffects_effect2.observe(canReward());
        if (effectGate356.probe == 2) effectGate356 = effectGate356.observe(effects[2] > 0);
        if (effectGate356.accept())
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, effects[2], effects[3]));
    }

    @Override
    public void remove() {
        if (closing) return;
        closing = true;
        try {
            fragments.close();
        } finally {
            super.remove();
        }
    }
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path() + "Enabled", true);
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
