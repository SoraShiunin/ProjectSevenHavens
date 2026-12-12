package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.Material;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.spirit.utilities.Methods;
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
    private final List<BlockDisplay> fragments = new ArrayList<>();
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
        if (cast != null && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        Wish cast = preparing(player);
        if (cast != null) cast.advance(true);
    }

    // Cover both variants during cancellable start callbacks, before CoreAbility registers the instance.
    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    static boolean reserve(Player player) {
        return hasRoom(false) && canRelease(player) && opening.add(player.getUniqueId());
    }

    static boolean canRelease(Player player) {
        int delayed = 0;
        for (var wish : getAbilities(player, Wish.class)) if (wish.releaseTick >= 0) delayed++;
        for (var wish : getAbilities(player, Wish2.class)) if (wish.pending()) delayed++;
        return delayed < 32 && hasRoom(true);
    }

    static void unreserve(Player player) { opening.remove(player.getUniqueId()); }

    static boolean hasRoom(boolean pending) {
        int count = pending ? 0 : opening.size();
        for (var wish : getAbilities(Wish.class)) if ((wish.releaseTick >= 0) == pending) count++;
        for (var wish : getAbilities(Wish2.class)) if (wish.pending() == pending) count++;
        return count < 256;
    }

	public Wish(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

		if (bPlayer == null || Wish.isPreparing(player) || Wish2.isPreparing(player) || !Wish.hasRoom(false)
                || !Wish.hasRoom(true) || !bPlayer.canBend(this)) {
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
		return true;
	}

    public static boolean isPreparing(Player player) {
        return preparing(player) != null;
    }

    private static Wish preparing(Player player) {
        for (var wish : getAbilities(player, Wish.class))
            if (!wish.closing && !wish.isRemoved() && wish.releaseTick < 0) return wish;
        return null;
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
    }

	@Override
    public void progress() { advance(false); }

    private void advance(boolean releasing) {
        if (closing || !player.isOnline() || player.isDead() || castWorld != player.getWorld()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        if (releaseTick < 0) {
            if (!ownsPreparation() || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()) || age > 1200) {
                remove();
                return;
            }
            if (!releasing && player.isSneaking()) {
                double charge = Math.min(1, age * 50.0 / Math.max(1, chargeTime));
                drawFragments(player.getLocation().add(0, .7, 0), charge, age, false);
                if (charge == 1 && age % 5 == 0)
                    Methods.spawnParticle(Particle.END_ROD, player.getLocation().add(0, .7, 0), 2, .15F, .15F, .15F, 0);
                return;
            }
            if (age * 50 <= chargeTime) {
                remove();
                return;
            }
            if (!Wish.canRelease(player) || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
                remove();
                return;
            }
            releaseTick = age;
            releaseOrigin = player.getLocation().add(0, .7, 0);
            bPlayer.addCooldown(this);
            if (closing || player.getWorld() != castWorld) return;
            drawFragments(releaseOrigin, 1, age, true);
            if (closing) return;
            player.getWorld().playSound(releaseOrigin, Sound.BLOCK_PORTAL_TRAVEL, .3F, 1F);
            player.sendMessage(SpiritElement.LIGHT.getColor() + "You made a wish!");
        }
        if (age - releaseTick >= 6 && !fragments.isEmpty()) {
            clearFragments();
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                Location point = releaseOrigin.clone().add(Math.cos(angle) * .5, 2.4, Math.sin(angle) * .5);
                if (allowed(point)) Methods.spawnParticle(Particle.END_ROD, point, 2, .1F, 1.5F, .1F, 0);
            }
        }
        if ((age - releaseTick) * 50 >= Math.min(60000, Math.max(0, waitDuration))) {
            // Release already paid the activation. The delayed grant is not a channel.
            if (canReward()) {
                grantWish();
            }
            remove();
        }
    }

    @Override public boolean consumesSustainedStamina() { return false; }

    private boolean allowed(Location point) {
        return point.getWorld() == castWorld && point.getBlockY() >= castWorld.getMinHeight()
                && point.getBlockY() < castWorld.getMaxHeight() && castWorld.getWorldBorder().isInside(point)
                && castWorld.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, point);
    }

    private boolean canReward() {
        return !closing && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
                && bPlayer.canBendIgnoreBindsCooldowns(this) && allowed(player.getLocation());
    }

    private void drawFragments(Location center, double progress, long age, boolean released) {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4 + (released ? 0 : age * .045);
            double radius = released ? .5 : 1.15 - .87 * progress;
            double y = released ? 3 : .22 * Math.sin(angle * 2) * (1 - progress);
            Location point = center.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            if (closing || !allowed(point)) { clearFragments(); return; }
            point.setYaw(0);
            point.setPitch(0);
            if (fragments.size() <= i) {
                BlockDisplay fragment = point.getWorld().spawn(point, BlockDisplay.class);
                if (closing || !fragment.isValid()) { fragment.remove(); clearFragments(); return; }
                fragment.setBlock(Material.PEARLESCENT_FROGLIGHT.createBlockData());
                fragment.setPersistent(false);
                fragments.add(fragment);
            }
            BlockDisplay fragment = fragments.get(i);
            if (!fragment.teleport(point) || closing) { clearFragments(); return; }
            float width = released ? .065F : .12F;
            float height = released ? 6 : .12F;
            Quaternionf rotation = released ? new Quaternionf()
                    : new Quaternionf().rotationYXZ((float) angle, (float) -Math.atan(.4), (float) angle);
            Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
            fragment.setTransformation(new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
        }
    }

    private void grantWish() {
        Location center = player.getLocation();
        player.getWorld().playSound(center, Sound.ENTITY_PLAYER_LEVELUP, 1F, 1.2F);
        player.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1F, 1F);
        player.sendMessage(SpiritElement.LIGHT.getColor() + "Your wish came true!");
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            double amount = Math.round(maxHealth.getValue() * Math.clamp(absorptionHealthRatio, 0, 1) - player.getHealth());
            if (canReward()) com.projectsevenhavens.spirit.utilities.WishShield.install(this, amount, wishDuration);
        }
        if (canReward() && healthBoostDuration > 0) player.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST,
                Math.min(12000, healthBoostDuration), Math.clamp(healthBoostPower, 0, 15)));
        if (canReward() && regenerationDuration > 0) player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                Math.min(12000, regenerationDuration), Math.clamp(regenerationPower, 0, 15)));
        Methods.spawnParticle(Particle.END_ROD, center.add(0, 1.1, 0), 32, .8F, .8F, .8F, .1F);
    }

    private void clearFragments() {
        var owned = List.copyOf(fragments);
        fragments.clear();
        owned.forEach(BlockDisplay::remove);
    }

    @Override
    public void remove() {
        if (closing) return;
        closing = true;
        try {
            clearFragments();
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
