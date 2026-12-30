package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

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

public class Wish extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Wish.";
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
        Wish cast = preparing(player);
        var effectGate349 = BloodGate.Wish_bindingChanged_effect1.observe(cast != null);
        if (effectGate349.probe == 2) effectGate349 = effectGate349.observe(cast.castSlot == slotOneBased);
        if (effectGate349.probe == 3) effectGate349 = effectGate349.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate349.accept()) cast.remove();
    }

    public static void release(Player player) {
        Wish cast = preparing(player);
        if (cast != null) cast.advance(true);
    }

    // Cover both variants during cancellable start callbacks, before CoreAbility registers the instance.
    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    static boolean reserve(Player player) {
        var policy = BloodGate.Wish_reserve;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> hasRoom(false);
                case 2 -> canRelease(player);
                case 3 -> opening.add(player.getUniqueId());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean canRelease(Player player) {
        int delayed = 0;
        for (var wish : getAbilities(player, Wish.class)) if (wish.releaseTick >= 0) delayed++;
        for (var wish : getAbilities(player, Wish2.class)) if (wish.pending()) delayed++;
        var decision913 = BloodGate.Wish_canRelease_decision1.observe(BloodRules.healers_capacity(true, true, delayed, 0));
        if (decision913.probe == 2) decision913 = decision913.observe(hasRoom(true));
        return decision913.accept();
    }

    static void unreserve(Player player) { opening.remove(player.getUniqueId()); }

    static boolean hasRoom(boolean pending) {
        int count = 0, reserved = pending ? 0 : opening.size();
        for (var wish : getAbilities(Wish.class)) if ((wish.releaseTick >= 0) == pending) count++;
        for (var wish : getAbilities(Wish2.class)) if (wish.pending() == pending) count++;
        return BloodRules.healers_capacity(false, pending, count, reserved);
    }

	public Wish(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

		var gate1902 = BloodGate.Wish_Wish_gate1.observe(bPlayer == null);
		if (gate1902.probe == 2) gate1902 = gate1902.observe(Wish.isPreparing(player));
		if (gate1902.probe == 3) gate1902 = gate1902.observe(Wish2.isPreparing(player));
		if (gate1902.probe == 4) gate1902 = gate1902.observe(Wish.hasRoom(false));
		if (gate1902.probe == 5) gate1902 = gate1902.observe(Wish.hasRoom(true));
		if (gate1902.probe == 6) gate1902 = gate1902.observe(bPlayer.canBend(this));
		if (gate1902.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		chargeTime = config.getLong(path + "ChargeTime");
		waitDuration = config.getLong(path + "WaitDuration");
		absorptionHealthRatio = config.getDouble(path + "AbsorptionHealthRatio");
		healthBoostDuration = config.getInt(path + "HealthBoostDuration");
		healthBoostPower = config.getInt(path + "HealthBoostPower");
		regenerationDuration = config.getInt(path + "RegenerationDuration");
		regenerationPower = config.getInt(path + "RegenerationPower");
		wishDuration = config.getLong(path + "WishDuration");

		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_AMBIENT, 0.5F, 1F);
		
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
		return "Wish";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Wish.isSneakAbility;
	}

    public static boolean isPreparing(Player player) {
        return preparing(player) != null;
    }

    private static Wish preparing(Player player) {
        for (var wish : getAbilities(player, Wish.class))
            {
                var liveBranch579 = BloodGate.Wish_preparing_branch1.observe(wish.closing);
                if (liveBranch579.probe == 2) liveBranch579 = liveBranch579.observe(wish.isRemoved());
                if (liveBranch579.probe == 3) liveBranch579 = liveBranch579.observe(wish.releaseTick < 0);
                if (liveBranch579.accept()) return wish;
            }
        return null;
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision914 = BloodGate.Wish_ownsPreparation_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision914.probe == 2) decision914 = decision914.observe(bPlayer.canBendIgnoreBinds(this));
        return decision914.accept();
    }

	@Override
    public void progress() { advance(false); }

    private void advance(boolean releasing) {
        var gate1903 = BloodGate.Wish_advance_gate1.observe(closing);
        if (gate1903.probe == 2) gate1903 = gate1903.observe(player.isOnline());
        if (gate1903.probe == 3) gate1903 = gate1903.observe(player.isDead());
        if (gate1903.probe == 4) gate1903 = gate1903.observe(castWorld != player.getWorld());
        if (gate1903.accept()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        var gate1904 = BloodGate.Wish_advance_gate2.observe(releaseTick < 0);
        if (gate1904.probe == 2) gate1904 = gate1904.observe(ownsPreparation());
        if (gate1904.probe == 3) gate1904 = gate1904.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1904.accept()) {
            remove();
            return;
        }
        double[] progress = new double[2];
        int[] actions = new int[9];
        int count = BloodRules.healers_wish(age, releaseTick, releaseTick < 0 && !releasing && player.isSneaking(),
                false, chargeTime, waitDuration, progress, actions);
        for (int step = 0; step < count; step++) {
            switch (actions[step]) {
                case 1 -> drawFragments(player.getLocation().add(0, progress[1], 0), progress[0], age, false);
                case 2 -> Methods.spawnParticle(Particle.END_ROD, player.getLocation().add(0, progress[1], 0),
                        2, .15F, .15F, .15F, 0);
                case 3 -> {
                    var gate1905 = BloodGate.Wish_advance_gate3.observe(Wish.canRelease(player));
                    if (gate1905.probe == 2) gate1905 = gate1905.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
                    if (gate1905.accept()) {
                        remove();
                        return;
                    }
                }
                case 4 -> {
                    releaseTick = age;
                    releaseOrigin = player.getLocation().add(0, progress[1], 0);
                    bPlayer.addCooldown(this);
                    var gate1906 = BloodGate.Wish_advance_gate4.observe(closing);
                    if (gate1906.probe == 2) gate1906 = gate1906.observe(player.getWorld() != castWorld);
                    if (gate1906.accept()) return;
                }
                case 5 -> {
                    drawFragments(releaseOrigin, 1, age, true);
                    if (closing) return;
                }
                case 6 -> {
                    player.getWorld().playSound(releaseOrigin, Sound.BLOCK_PORTAL_TRAVEL, .3F, 1F);
                    player.sendMessage(SpiritElement.LIGHT.getColor() + "You made a wish!");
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

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Wish.consumesSustainedStamina; }

    private boolean allowed(Location point) {
        var policy = BloodGate.Wish_allowed;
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
        var policy = BloodGate.Wish_canReward;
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
            var gate1907 = BloodGate.Wish_drawFragments_gate1.observe(released);
            if (gate1907.probe == 2) gate1907 = gate1907.observe(fragments.due(i));
            if (gate1907.accept()) continue;
            float width = (float) frame[12], height = (float) frame[13];
            Quaternionf rotation = released ? new Quaternionf()
                    : new Quaternionf().rotationYXZ((float) angle, (float) -Math.atan(.4), (float) angle);
            var material = SpiritPalette.LIGHT.core;
            var gate1908 = BloodGate.Wish_drawFragments_gate2.observe(released);
            if (gate1908.probe == 2) gate1908 = gate1908.observe(fragments.pose(i, point, material, width, height, width, rotation));
            if (gate1908.accept()) continue;
            var fragment = fragments.place(i, point, material);
            if (fragment == null) continue;
            Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
            if (fragment.getTeleportDuration() == 0) DisplayMotion.smooth(fragment);
            DisplayMotion.transform(fragment, new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
        }
    }

    private void grantWish() {
        Location center = player.getLocation();
        player.getWorld().playSound(center, Sound.ENTITY_PLAYER_LEVELUP, 1F, 1.2F);
        player.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1F, 1F);
        player.sendMessage(SpiritElement.LIGHT.getColor() + "Your wish came true!");
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        int[] effects = {healthBoostDuration, healthBoostPower, regenerationDuration, regenerationPower};
        double deficit = BloodRules.halo_wish(maxHealth == null ? 0 : maxHealth.getValue(), absorptionHealthRatio,
                maxHealth == null ? 0 : player.getHealth(), false, effects);
        var effectGate350 = BloodGate.Wish_grantWish_effect1.observe(maxHealth != null);
        if (effectGate350.probe == 2) effectGate350 = effectGate350.observe(canReward());
        if (effectGate350.accept())
            com.projectsevenhavens.spirit.utilities.WishShield.install(this, Math.round(deficit), wishDuration);
        var effectGate351 = BloodGate.Wish_grantWish_effect2.observe(canReward());
        if (effectGate351.probe == 2) effectGate351 = effectGate351.observe(effects[0] > 0);
        if (effectGate351.accept())
            player.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, effects[0], effects[1]));
        var effectGate352 = BloodGate.Wish_grantWish_effect3.observe(canReward());
        if (effectGate352.probe == 2) effectGate352 = effectGate352.observe(effects[2] > 0);
        if (effectGate352.accept())
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, effects[2], effects[3]));
        Methods.spawnParticle(Particle.END_ROD, center.add(0, 1.1, 0), 32, .8F, .8F, .8F, .1F);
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
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Wish_Enabled);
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
