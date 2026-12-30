package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.waterbending.WaterSpoutWave;

public class IceWave extends IceAbility implements ComboAbility {


	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private Location origin;
	private WaterSpoutWave parent;
	private boolean committed;
	private long detachedAt = -1;
	private static final Set<UUID> STARTING = new HashSet<>();
	private static final long MAX_DETACHED_TICKS = BloodTuning.Constant_IceWave_MAX_DETACHED_TICKS;

	public IceWave(final Player player) {
		super(player);

		var decision1306 = BloodGate.IceWave_IceWave_decision1.observe(bPlayer == null);
		if (decision1306.probe == 2) decision1306 = decision1306.observe(BloodTuning.Quota_IceWaveCasts.admit(getAbilities(IceWave.class).size()));
		if (decision1306.probe == 3) decision1306 = decision1306.observe(STARTING.add(player.getUniqueId()));
		if (decision1306.accept()) return;
		try {
			// A detached cast still owns its terrain and delayed hits, but no longer owns input.
			var casts = getAbilities(player, IceWave.class);
			if (!BloodTuning.Quota_IceWave_casts.admit(casts.size()) || casts.stream().anyMatch(cast -> !cast.isRemoved() && cast.detachedAt < 0)
					|| !canAttach()) return;
			for (WaterSpoutWave wave : WaterSpoutWave.getType(player, WaterSpoutWave.AbilityType.RELEASE)) {
				if (wave.acceptsIceWave(player)) {
					parent = wave;
					break;
				}
			}
			if (parent == null) return;
			origin = player.getLocation();
			cooldown = getConfig().getLong("Abilities.Water.IceWave.Cooldown");
			start(false);
			var gate2734 = BloodGate.IceWave_IceWave_gate1.observe(isStarted());
			if (gate2734.probe == 2) gate2734 = gate2734.observe(isRemoved());
			if (gate2734.accept()) return;
			// Recheck the exact release after start hooks. SHRINK is already a paid WaterSpout.
			var liveBranch707 = BloodGate.IceWave_open_branch1.observe(canAttach());
			if (liveBranch707.probe == 2) liveBranch707 = liveBranch707.observe(isRemoved());
			if (liveBranch707.probe == 3) liveBranch707 = liveBranch707.observe(parent.attachIceWave(this));
			if (liveBranch707.probe == 4) liveBranch707 = liveBranch707.observe(Stamina.spend(this, false));
			if (liveBranch707.accept()) {
				remove();
				return;
			}
			committed = true;
			refreshCooldown();
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	private boolean canAttach() {
		var policy = BloodGate.IceWave_canAttach;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        case 2 -> BendingPlayer.getBendingPlayer(player) == bPlayer;
		        case 3 -> bPlayer.isOnCooldown(getName());
		        case 4 -> bPlayer.isAvatarState();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void refreshCooldown() {
		var decision1307 = BloodGate.IceWave_refreshCooldown_decision1.observe(cooldown > 0);
		if (decision1307.probe == 2) decision1307 = decision1307.observe(BendingPlayer.getBendingPlayer(player) == bPlayer);
		if (decision1307.probe == 3) decision1307 = decision1307.observe(BloodRules.flood_ice_cooldown(bPlayer.getCooldown(getName()), System.currentTimeMillis(), cooldown));
		if (decision1307.accept()) {
			bPlayer.addCooldown(getName(), cooldown);
		}
	}

	@Override
	public String getName() {
		return "IceWave";
	}

	@Override
	public void progress() {
		var decision1308 = BloodGate.IceWave_progress_decision1.observe(committed);
		if (decision1308.probe == 2) decision1308 = decision1308.observe(isRemoved());
		boolean active = decision1308.accept();
		var decision1309 = BloodGate.IceWave_progress_decision2.observe(active);
		if (decision1309.probe == 2) decision1309 = decision1309.observe(ownsIce(parent));
		if (decision1309.probe == 3) decision1309 = decision1309.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision1309.probe == 4) decision1309 = decision1309.observe(isRemoved());
		boolean valid = decision1309.accept();
		int phase = BloodRules.glacier_wave(active, valid, getCurrentTick(), detachedAt, MAX_DETACHED_TICKS);
		if (phase < 0) { remove(); return; }
		var effectGate521 = BloodGate.IceWave_progress_effect1.observe(phase > 0);
		if (effectGate521.probe == 2) effectGate521 = effectGate521.observe(parent.maintainIceSpheres());
		if (effectGate521.probe == 3) effectGate521 = effectGate521.observe(detachedAt >= 0);
		if (effectGate521.accept()) remove();
	}

	public void detachRide(WaterSpoutWave ride) {
		var effectGate522 = BloodGate.IceWave_detachRide_effect1.observe(parent == ride);
		if (effectGate522.probe == 2) effectGate522 = effectGate522.observe(detachedAt < 0);
		if (effectGate522.accept()) detachedAt = getCurrentTick();
	}

	public boolean belongsTo(WaterSpoutWave wave) {
		var policy = BloodGate.IceWave_belongsTo;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isStarted();
		        case 2 -> isRemoved();
		        case 3 -> wave != null;
		        case 4 -> parent == wave;
		        case 5 -> player.isOnline();
		        case 6 -> player.isDead();
		        case 7 -> origin != null;
		        case 8 -> origin.getWorld() == player.getWorld();
		        case 9 -> BendingPlayer.getBendingPlayer(player) == bPlayer;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public boolean ownsIce(WaterSpoutWave wave) {
		var policy = BloodGate.IceWave_ownsIce;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> committed;
		        case 2 -> belongsTo(wave);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public boolean ownsRide(WaterSpoutWave ride) {
		var policy = BloodGate.IceWave_ownsRide;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> detachedAt < 0;
		        case 2 -> ownsIce(ride);
		        case 3 -> ride.isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override public boolean consumesSustainedStamina() { return BloodGate.IceWave_consumesSustainedStamina.observe(ownsRide(parent)).accept(); }

	public static boolean canThaw(final Block block) {
		return WaterSpoutWave.canThaw(block);
	}

	public static void thaw(final Block block) {
		WaterSpoutWave.thaw(block);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		WaterSpoutWave owned = parent;
		parent = null;
		super.remove();
		if (owned != null) owned.releaseIceWave(this);
		var effectGate523 = BloodGate.IceWave_remove_effect1.observe(committed);
		if (effectGate523.probe == 2) effectGate523 = effectGate523.observe(player.isOnline());
		if (effectGate523.probe == 3) effectGate523 = effectGate523.observe(player.isDead());
		if (effectGate523.probe == 4) effectGate523 = effectGate523.observe(origin != null);
		if (effectGate523.probe == 5) effectGate523 = effectGate523.observe(origin.getWorld() == player.getWorld());
		if (effectGate523.accept()) refreshCooldown();
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceWave.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceWave.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	@Override
	public Location getLocation() {
		return this.origin;
	}

	public void setLocation(final Location location) {
		this.origin = location;
	}

	@Override
	public IceWave createNewComboInstance(final Player player) {
		IceWave combo = new IceWave(player);
		return combo.isStarted() && !combo.isRemoved() && combo.committed ? combo : null;
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Water.IceWave.Combination"));
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FROST;
    }
}
