package com.projectsevenhavens.firebending;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.earthbending.Tremorsense;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;


import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import org.bukkit.inventory.ItemStack;
import com.projectsevenhavens.util.TempBlock;

public class Illumination extends FireAbility {

	private static final Map<Block, Player> BLOCKS = new ConcurrentHashMap<>();

	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private int lightThreshold;
	private int lightLevel;
	private Block block;
	private TempBlock light;
	private boolean paid;
    private boolean passive;
	private long duration;

	public Illumination(final Player player) {
		super(player);
        this.range = getConfig().getDouble("Abilities.Fire.Illumination.Range");
        this.cooldown = getConfig().getLong("Abilities.Fire.Illumination.Cooldown");
        this.lightThreshold = getConfig().getInt("Abilities.Fire.Illumination.LightThreshold", 12);
        this.lightLevel = getConfig().getInt("Abilities.Fire.Illumination.LightLevel", 15);
        this.passive = getConfig().getBoolean("Abilities.Fire.Illumination.Passive");

		final Illumination oldIllumination = getAbility(player, Illumination.class);
		if (oldIllumination != null) {
			oldIllumination.remove();
			return;
		}

		if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		if (slotsFree(player) && !isTremorsensing()) {
			duration = getConfig().getLong("Abilities.Fire.Illumination.Duration", 120000);
			start(false);
		}
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !slotsFree(player) || isTremorsensing()
                || (duration > 0 && getRunningTicks() >= 1 + (duration - 1) / 50)
                || (passive ? !bPlayer.isIlluminating() || !bPlayer.canBind(this) || bPlayer.isChiBlocked()
                        || bPlayer.isParalyzed() || bPlayer.isBloodbent() || bPlayer.isControlledByMetalClips()
                        || BendingPlayer.isWorldDisabled(player.getWorld())
                        : !bPlayer.canBendIgnoreBindsCooldowns(this))) {
            remove();
            return;
        }

        if (block != null && !block.getWorld().equals(player.getWorld())) revert();
        ItemStack main = player.getInventory().getItemInMainHand();

		Location hand = GeneralMethods.getMainHandLocation(player);
		if (!main.getType().isAir()) hand = GeneralMethods.getOffHandLocation(player);


		if (paid && getRunningTicks() % 3 == 0 && !GeneralMethods.isRegionProtectedFromBuild(this, hand))
            playFirebendingParticles(hand, 1, 0, 0, 0);

		if (getRunningTicks() % 4 == 0) this.set();
	}

	public boolean isTremorsensing() {
		return this.bPlayer.hasElement(Element.EARTH) && this.bPlayer.isTremorSensing()
				&& CoreAbility.getAbility(this.player, Tremorsense.class) != null && CoreAbility.getAbility(this.player, Tremorsense.class).isGlowing();
	}

	@Override
	public void remove() {
		super.remove();
		this.revert();
	}

	private void revert() {
		if (block != null) BLOCKS.remove(block, player);
		if (light != null) {
			light.revertBlock();
			light = null;
		}
		block = null;
	}

	private void set() {
		Block eye = player.getEyeLocation().getBlock();
		if (light != null && eye.equals(block) && TempBlock.get(eye) == light && !light.isReverted()
                && !GeneralMethods.isRegionProtectedFromBuild(this, eye.getLocation())) return;
        revert();
        if (!eye.getType().isAir() || eye.getLightLevel() >= lightThreshold
                || TempBlock.isTempBlock(eye)
                || GeneralMethods.isRegionProtectedFromBuild(this, eye.getLocation())) return;

        Material material = Material.matchMaterial("LIGHT");
        if (material == null) { remove(); return; }
        if (!paid) {
            if (!Stamina.spend(this, false)) { remove(); return; }
            paid = true;
            bPlayer.addCooldown(this);
        }
		Levelled data = (Levelled) material.createBlockData();
		data.setLevel(Math.clamp(lightLevel, 1, data.getMaximumLevel()));
		light = new TempBlock(eye, data, this);
		block = eye;
		BLOCKS.put(eye, player);
	}

	@Override
	public String getName() {
		return "Illumination";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getEyeLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public static Map<Block, Player> getBlocks() {
		return BLOCKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	private static boolean slotsFree(Player player) {
		ItemStack main = player.getInventory().getItemInMainHand();
		ItemStack off = player.getInventory().getItemInOffHand();
		return main.getType().isAir() || off.getType().isAir();
	}

    public static boolean isLit(Player player) {
        Illumination cast = CoreAbility.getAbility(player, Illumination.class);
        return cast != null && cast.paid && !cast.isRemoved();
    }

	public static void slotChange(Player player) {
		if (CoreAbility.hasAbility(player, Illumination.class)) return;
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		Illumination dummy = (Illumination) CoreAbility.getAbility(Illumination.class);
		if (dummy == null || bPlayer == null || !getConfig().getBoolean("Abilities.Fire.Illumination.Passive") || !dummy.isEnabled() || !bPlayer.isIlluminating() || !bPlayer.canUsePassive(dummy) || !bPlayer.canBendPassive(dummy)) return;
		if (!slotsFree(player)) return;

		new Illumination(player);
	}

}