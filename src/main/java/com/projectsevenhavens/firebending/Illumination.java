package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final int[] lightState = new int[5];
	private Block block;
	private TempBlock light;
	private World castWorld;
	private boolean closing;
	private boolean paid;
	private long lastFullLight = -10;
    private boolean passive;
    private final int[] probes = new int[8];
	private long duration;

	public Illumination(final Player player) {
		super(player);
        this.range = getConfig().getDouble("Abilities.Fire.Illumination.Range");
        this.cooldown = getConfig().getLong("Abilities.Fire.Illumination.Cooldown");
        this.lightThreshold = getConfig().getInt("Abilities.Fire.Illumination.LightThreshold", BloodTuning.Read_Fire_Illumination_LightThreshold);
        this.lightLevel = getConfig().getInt("Abilities.Fire.Illumination.LightLevel", BloodTuning.Read_Fire_Illumination_LightLevel);
        this.passive = getConfig().getBoolean("Abilities.Fire.Illumination.Passive");

		final Illumination oldIllumination = getAbility(player, Illumination.class);
		if (oldIllumination != null) {
			oldIllumination.remove();
			return;
		}

		var gate1340 = BloodGate.Illumination_Illumination_gate1.observe(this.bPlayer == null);
		if (gate1340.probe == 2) gate1340 = gate1340.observe(this.bPlayer.isOnCooldown(this));
		if (gate1340.accept()) {
			return;
		}

		var gate1341 = BloodGate.Illumination_Illumination_gate2.observe(slotsFree(player));
		if (gate1341.probe == 2) gate1341 = gate1341.observe(isTremorsensing());
		if (gate1341.accept()) {
			duration = getConfig().getLong("Abilities.Fire.Illumination.Duration", BloodTuning.Read_Fire_Illumination_Duration);
			this.castWorld = player.getWorld();
			start(false);
		}
	}

	@Override
	public void progress() {
		var gate1342 = BloodGate.Illumination_progress_gate1.observe(player.isOnline());
		if (gate1342.probe == 2) gate1342 = gate1342.observe(player.isDead());
		if (gate1342.probe == 3) gate1342 = gate1342.observe(slotsFree(player));
		if (gate1342.probe == 4) gate1342 = gate1342.observe(isTremorsensing());
		if (gate1342.accept()) {
            remove();
            return;
        }
        int count = BloodRules.lantern_policy(getRunningTicks(), duration, passive, probes);
        if (count == 0) { remove(); return; }
        for (int i = 0; i < count; i++) {
            int probe = probes[i];
            boolean present = switch (Math.abs(probe)) {
                case 1 -> bPlayer.isIlluminating();
                case 2 -> bPlayer.canBind(this);
                case 3 -> bPlayer.isChiBlocked();
                case 4 -> bPlayer.isParalyzed();
                case 5 -> bPlayer.isBloodbent();
                case 6 -> bPlayer.isControlledByMetalClips();
                case 7 -> BendingPlayer.isWorldDisabled(player.getWorld());
                case 8 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                default -> throw new IllegalStateException("Unknown Illumination probe " + probe);
            };
            if (present != (probe > 0)) { remove(); return; }
        }

        boolean crossing = this.castWorld != player.getWorld();
        if (crossing) {
            if (probes[7] == 0) {
                remove();
                return;
            }
            revert();
            castWorld = player.getWorld();
        }
        boolean sneaking = player.isSneaking();
        boolean refresh = BloodRules.lantern_flame(getRunningTicks(), crossing, sneaking, cupped, modeTicks, lightLevel, lightState);
        if (crossing) lastFullLight = lightState[4];
        modeTicks = lightState[0];
        cupped = lightState[1] != 0;
        var effectGate233 = BloodGate.Illumination_progress_effect1.observe(refresh);
        if (effectGate233.probe == 2) effectGate233 = effectGate233.observe(block != null);
        if (effectGate233.probe == 3) effectGate233 = effectGate233.observe(block.equals(player.getEyeLocation().getBlock()));
        if (effectGate233.accept()) set();
        var gate1343 = BloodGate.Illumination_progress_gate2.observe(closing);
        if (gate1343.probe == 2) gate1343 = gate1343.observe(isRemoved());
        if (gate1343.accept()) return;
        ItemStack main = player.getInventory().getItemInMainHand();

		Location hand = GeneralMethods.getMainHandLocation(player);
		if (!main.getType().isAir()) hand = GeneralMethods.getOffHandLocation(player);


		var gate1344 = BloodGate.Illumination_progress_gate3.observe(paid);
		if (gate1344.probe == 2) gate1344 = gate1344.observe(lightState[2] != 0);
		if (gate1344.probe == 3) gate1344 = gate1344.observe(this.available(hand));
		if (gate1344.accept()) {
            if (lightState[2] == 2) playCuppedFlame(hand);
            else playFirebendingParticles(hand, 1, 0, 0, 0);
        }
	}

	public boolean isTremorsensing() {
		var policy = BloodGate.Illumination_isTremorsensing;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.bPlayer.hasElement(Element.EARTH);
		        case 2 -> this.bPlayer.isTremorSensing();
		        case 3 -> CoreAbility.getAbility(this.player, Tremorsense.class) != null;
		        case 4 -> CoreAbility.getAbility(this.player, Tremorsense.class).isGlowing();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public void remove() {
		var gate1345 = BloodGate.Illumination_remove_gate1.observe(this.closing);
		if (gate1345.probe == 2) gate1345 = gate1345.observe(this.isRemoved());
		if (gate1345.accept()) return;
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
		var gate1346 = BloodGate.Illumination_closeRegisteredLight_gate1.observe(handle == null);
		if (gate1346.probe == 2) gate1346 = gate1346.observe(handle.isReverted());
		if (gate1346.probe == 3) gate1346 = gate1346.observe(handle.forgetIfExternallyChanged());
		if (gate1346.accept()) return;
		var stack = TempBlock.getAll(handle.getBlock());
		var liveBranch464 = BloodGate.Illumination_closeRegisteredLight_branch1.observe(stack != null);
		if (liveBranch464.probe == 2) liveBranch464 = liveBranch464.observe(stack.contains(handle));
		if (liveBranch464.accept()) handle.revertBlock();
	}

	private boolean available(final Location at) {
		final World world = at.getWorld();
		var decision719 = BloodGate.Illumination_available_decision1.observe(world != null);
		if (decision719.probe == 2) decision719 = decision719.observe(world == this.castWorld);
		if (decision719.probe == 3) decision719 = decision719.observe(world == this.player.getWorld());
		if (decision719.probe == 4) decision719 = decision719.observe(at.getBlockY() >= world.getMinHeight());
		if (decision719.probe == 5) decision719 = decision719.observe(at.getBlockY() < world.getMaxHeight());
		if (decision719.probe == 6) decision719 = decision719.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
		if (decision719.probe == 7) decision719 = decision719.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
		return decision719.accept();
	}

	private static boolean exposed(final TempBlock handle, final Block cell) {
		var policy = BloodGate.Illumination_exposed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> handle != null;
		        case 2 -> handle.isReverted();
		        case 3 -> TempBlock.get(cell) == handle;
		        case 4 -> cell.getBlockData().equals(handle.getBlockData());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	// Light propagation can trail block updates. Only a light level independent of
	// our current flame (or the just-cupped flame) should suspend a moving light.
	private boolean brightEnough(Block eye, int brightness) {
		int total = eye.getLightLevel();
		if (total < lightThreshold) return false;
		var liveBranch465 = BloodGate.Illumination_brightEnough_branch1.observe(light == null);
		if (liveBranch465.probe == 2) liveBranch465 = liveBranch465.observe(light.isReverted());
		if (liveBranch465.accept()) return true;
		int emitted = ((Levelled) light.getBlockData()).getLevel();
		return BloodRules.lantern_ambient(total, eye.getLightFromBlocks(), emitted, brightness, lightLevel,
				getRunningTicks(), lastFullLight);
	}

	private void set() {
		final Location eyeLocation = this.player.getEyeLocation();
		if (!this.available(eyeLocation)) {
			this.revert();
			return;
		}
		final Block eye = eyeLocation.getBlock();
		int brightness = lightState[3];
		var gate1347 = BloodGate.Illumination_set_gate1.observe(eye.equals(this.block));
		if (gate1347.probe == 2) gate1347 = gate1347.observe(exposed(this.light, eye));
		if (gate1347.accept()) {
			// Its own emitted light would fail the ambient check for a new cell.
			final Levelled data = (Levelled) eye.getBlockData();
			int update = BloodRules.lantern_level(brightness, data.getMaximumLevel(), data.getLevel());
			if (update != 0) {
				if (update < 0) lastFullLight = getRunningTicks();
				data.setLevel(Math.abs(update));
				light.setType(data);
				if (!exposed(light, eye)) revert();
			}
			return;
		}
		var gate1348 = BloodGate.Illumination_set_gate2.observe(this.closing);
		if (gate1348.probe == 2) gate1348 = gate1348.observe(this.isRemoved());
		if (gate1348.probe == 3) gate1348 = gate1348.observe(eye.getType().isAir());
		if (gate1348.probe == 4) gate1348 = gate1348.observe(TempBlock.isTempBlock(eye));
		if (gate1348.probe == 5) gate1348 = gate1348.observe(brightEnough(eye, brightness));
		if (gate1348.accept() || TempBlock.hasRecoveryRecord(eye)) {
			this.revert();
			return;
		}

		final Material material = Material.matchMaterial("LIGHT");
		if (material == null) { this.remove(); return; }
		var gate1349 = BloodGate.Illumination_set_gate3.observe(this.paid);
		if (gate1349.probe == 2) gate1349 = gate1349.observe(Stamina.spend(this, false));
		if (gate1349.accept()) { this.remove(); return; }
		final Levelled data = (Levelled) material.createBlockData();
		data.setLevel(BloodRules.lantern_level(brightness, data.getMaximumLevel(), 0));
		// Install first so the light engine never sees a dark gap at a cell boundary.
		final TempBlock previous = this.light;
		final TempBlock next = new TempBlock(eye, data, this);
		var gate1350 = BloodGate.Illumination_set_gate4.observe(this.closing);
		if (gate1350.probe == 2) gate1350 = gate1350.observe(this.isRemoved());
		if (gate1350.probe == 3) gate1350 = gate1350.observe(this.available(eyeLocation));
		if (gate1350.probe == 4) gate1350 = gate1350.observe(exposed(next, eye));
		if (gate1350.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.Illumination.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Illumination.isHarmlessAbility;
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
		var decision720 = BloodGate.Illumination_slotsFree_decision1.observe(main.getType().isAir());
		if (decision720.probe == 2) decision720 = decision720.observe(off.getType().isAir());
		return decision720.accept();
	}

    public static boolean isLit(Player player) {
        Illumination cast = CoreAbility.getAbility(player, Illumination.class);
        var decision721 = BloodGate.Illumination_isLit_decision1.observe(cast != null);
        if (decision721.probe == 2) decision721 = decision721.observe(cast.paid);
        if (decision721.probe == 3) decision721 = decision721.observe(cast.isRemoved());
        return decision721.accept();
    }

	public static void slotChange(Player player) {
		if (CoreAbility.hasAbility(player, Illumination.class)) return;
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		Illumination dummy = (Illumination) CoreAbility.getAbility(Illumination.class);
		var gate1351 = BloodGate.Illumination_slotChange_gate1.observe(dummy == null);
		if (gate1351.probe == 2) gate1351 = gate1351.observe(bPlayer == null);
		if (gate1351.probe == 3) gate1351 = gate1351.observe(getConfig().getBoolean("Abilities.Fire.Illumination.Passive"));
		if (gate1351.probe == 4) gate1351 = gate1351.observe(dummy.isEnabled());
		if (gate1351.probe == 5) gate1351 = gate1351.observe(bPlayer.isIlluminating());
		if (gate1351.probe == 6) gate1351 = gate1351.observe(bPlayer.canUsePassive(dummy));
		if (gate1351.probe == 7) gate1351 = gate1351.observe(bPlayer.canBendPassive(dummy));
		if (gate1351.accept()) return;
		if (!slotsFree(player)) return;

		new Illumination(player);
	}

}
