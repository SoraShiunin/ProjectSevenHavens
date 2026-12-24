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
import org.bukkit.World;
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
	private boolean cupped;
	private int modeTicks;
	private Block block;
	private TempBlock light;
	private World castWorld;
	private boolean closing;
	private boolean paid;
	private long lastFullLight = -10;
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

		if (this.bPlayer == null || this.bPlayer.isOnCooldown(this)) {
			return;
		}

		if (slotsFree(player) && !isTremorsensing()) {
			duration = getConfig().getLong("Abilities.Fire.Illumination.Duration", 120000);
			this.castWorld = player.getWorld();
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

        if (this.castWorld != player.getWorld()) {
            if (!this.passive) {
                this.remove();
                return;
            }
            // Keep the existing opt-in passive mode across worlds, never its old light cell.
            this.revert();
            this.castWorld = player.getWorld();
            this.cupped = false;
            this.modeTicks = 0;
            this.lastFullLight = -10;
        }
        boolean sneaking = player.isSneaking();
        modeTicks = sneaking == cupped ? 0 : modeTicks + 1;
        boolean changed = modeTicks >= 4;
        if (changed) {
            cupped = sneaking;
            modeTicks = 0;
        }
        if (changed || getRunningTicks() % 4 == 0 || block != null && !block.equals(player.getEyeLocation().getBlock())) set();
        if (closing || isRemoved()) return;
        ItemStack main = player.getInventory().getItemInMainHand();

		Location hand = GeneralMethods.getMainHandLocation(player);
		if (!main.getType().isAir()) hand = GeneralMethods.getOffHandLocation(player);


		if (paid && getRunningTicks() % 2 == 0 && this.available(hand)) {
            if (cupped) playCuppedFlame(hand);
            else playFirebendingParticles(hand, 1, 0, 0, 0);
        }
	}

	public boolean isTremorsensing() {
		return this.bPlayer.hasElement(Element.EARTH) && this.bPlayer.isTremorSensing()
				&& CoreAbility.getAbility(this.player, Tremorsense.class) != null && CoreAbility.getAbility(this.player, Tremorsense.class).isGlowing();
	}

	@Override
	public void remove() {
		if (this.closing || this.isRemoved()) return;
		this.closing = true;
		try {
			super.remove();
		} finally {
			this.revert();
		}
	}

	private void revert() {
		final TempBlock previousLight = this.light;
		final Block previousCell = previousLight == null ? this.block : previousLight.getBlock();
		this.light = null;
		this.block = null;
		if (previousCell != null) BLOCKS.remove(previousCell, player);
		closeRegisteredLight(previousLight);
	}

	private static void closeRegisteredLight(final TempBlock handle) {
		if (handle == null || handle.isReverted() || handle.forgetIfExternallyChanged()) return;
		var stack = TempBlock.getAll(handle.getBlock());
		if (stack != null && stack.contains(handle)) handle.revertBlock();
	}

	private boolean available(final Location at) {
		final World world = at.getWorld();
		return world != null && world == this.castWorld && world == this.player.getWorld()
				&& at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, at);
	}

	private static boolean exposed(final TempBlock handle, final Block cell) {
		return handle != null && !handle.isReverted() && TempBlock.get(cell) == handle
				&& cell.getBlockData().equals(handle.getBlockData());
	}

	// Light propagation can trail block updates. Only a light level independent of
	// our current flame (or the just-cupped flame) should suspend a moving light.
	private boolean brightEnough(Block eye, int brightness) {
		int total = eye.getLightLevel();
		if (total < lightThreshold) return false;
		if (light == null || light.isReverted()) return true;
		int emitted = ((Levelled) light.getBlockData()).getLevel();
		int spill = getRunningTicks() - lastFullLight <= 4 ? lightLevel : Math.max(emitted, brightness);
		int artificial = eye.getLightFromBlocks();
		return total > artificial || artificial > spill;
	}

	private void set() {
		final Location eyeLocation = this.player.getEyeLocation();
		if (!this.available(eyeLocation)) {
			this.revert();
			return;
		}
		final Block eye = eyeLocation.getBlock();
		int brightness = Math.clamp(cupped ? Math.min(lightLevel, 6) : lightLevel, 1, 15);
		if (eye.equals(this.block) && exposed(this.light, eye)) {
			// Its own emitted light would fail the ambient check for a new cell.
			final Levelled data = (Levelled) eye.getBlockData();
			int level = Math.clamp(brightness, 1, data.getMaximumLevel());
			if (data.getLevel() != level) {
				if (data.getLevel() > level) lastFullLight = getRunningTicks();
				data.setLevel(level);
				light.setType(data);
				if (!exposed(light, eye)) revert();
			}
			return;
		}
		if (this.closing || this.isRemoved() || !eye.getType().isAir() || TempBlock.isTempBlock(eye)
				|| brightEnough(eye, brightness)) {
			this.revert();
			return;
		}

		final Material material = Material.matchMaterial("LIGHT");
		if (material == null) { this.remove(); return; }
		if (!this.paid && !Stamina.spend(this, false)) { this.remove(); return; }
		final Levelled data = (Levelled) material.createBlockData();
		data.setLevel(Math.clamp(brightness, 1, data.getMaximumLevel()));
		// Install first so the light engine never sees a dark gap at a cell boundary.
		final TempBlock previous = this.light;
		final TempBlock next = new TempBlock(eye, data, this);
		if (this.closing || this.isRemoved() || !this.available(eyeLocation) || !exposed(next, eye)) {
			closeRegisteredLight(next);
			this.remove();
			return;
		}
		this.light = next;
		this.block = eye;
		BLOCKS.put(eye, this.player);
		if (previous != null) {
			if (((Levelled) previous.getBlockData()).getLevel() > brightness) lastFullLight = getRunningTicks();
			BLOCKS.remove(previous.getBlock(), player);
			closeRegisteredLight(previous);
		}
		if (!this.paid) {
			this.paid = true;
			this.bPlayer.addCooldown(this);
		}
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
