package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirBurst;
import com.projectsevenhavens.airbending.AirScooter;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.AirSuction;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.airbending.Tornado;
import com.projectsevenhavens.airbending.combo.AirStream;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.earthbending.Collapse;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.Push;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.earthbending.EarthTunnel;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.Ripple;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.firebending.BlazeArc;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireManipulation;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.firebending.WallOfFire;
import com.projectsevenhavens.firebending.combo.FireKick;
import com.projectsevenhavens.firebending.combo.FireSpin;
import com.projectsevenhavens.firebending.combo.FireWheel;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.firebending.lightning.LightningSpan;
import com.projectsevenhavens.spirit.ability.dark.DarkBlast;
import com.projectsevenhavens.spirit.ability.light.LightBlast;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.TorrentWave;
import com.projectsevenhavens.waterbending.WaterBubble;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.waterbending.combo.IceWave;
import com.projectsevenhavens.waterbending.healing.HealingWaters;
import com.projectsevenhavens.waterbending.ice.FrostBreath;
import com.projectsevenhavens.waterbending.ice.IceBlast;
import com.projectsevenhavens.waterbending.ice.IceSpikeBlast;

/**
 * CollisionInitializer is used to create the default Collisions for a given
 * CollisionManager.
 *
 * @see Collision
 * @see CollisionManager
 */
public class CollisionInitializer {

	private final CollisionManager collisionManager;
	private ArrayList<CoreAbility> smallAbilities;
	private ArrayList<CoreAbility> largeAbilities;
	private ArrayList<CoreAbility> comboAbilities;
	private ArrayList<CoreAbility> removeSpoutAbilities;
	private final ArrayList<CoreAbility> ignoreAbilities;

	public CollisionInitializer(final CollisionManager collisionManager) {
		this.collisionManager = collisionManager;
		this.smallAbilities = new ArrayList<>();
		this.comboAbilities = new ArrayList<>();
		this.largeAbilities = new ArrayList<>();
		this.removeSpoutAbilities = new ArrayList<>();
		this.ignoreAbilities = new ArrayList<>();
	}

	public void initializeDefaultCollisions() {
		final CoreAbility airBlast = CoreAbility.getAbility(AirBlast.class);
		CoreAbility.getAbility(AirBurst.class);
		CoreAbility.getAbility(AirScooter.class);
		final CoreAbility airShield = CoreAbility.getAbility(AirShield.class);
		CoreAbility.getAbility(AirSpout.class);
		final CoreAbility airStream = CoreAbility.getAbility(AirStream.class);
		final CoreAbility airSuction = CoreAbility.getAbility(AirSuction.class);
		final CoreAbility airSweep = CoreAbility.getAbility(AirSweep.class);
		final CoreAbility airSwipe = CoreAbility.getAbility(AirSwipe.class);
		CoreAbility.getAbility(FlightMultiAbility.class);
		CoreAbility.getAbility(Suffocate.class);
		CoreAbility.getAbility(Tornado.class);

		CoreAbility.getAbility(Catapult.class);
		CoreAbility.getAbility(Collapse.class);
		CoreAbility.getAbility(EarthArmor.class);
		final CoreAbility earthBlast = CoreAbility.getAbility(EarthBlast.class);
		final CoreAbility push = CoreAbility.getAbility(Push.class);
		final CoreAbility waterRing = CoreAbility.getAbility(com.projectsevenhavens.waterbending.WaterRing.class);
		final CoreAbility backdraft = CoreAbility.getAbility(com.projectsevenhavens.firebending.Backdraft.class);
		final CoreAbility earthSmash = CoreAbility.getAbility(EarthSmash.class);
		CoreAbility.getAbility(EarthTunnel.class);
		CoreAbility.getAbility(LavaFlow.class);
		CoreAbility.getAbility(RaiseEarth.class);
		CoreAbility.getAbility(Ripple.class);

		final CoreAbility blazeArc = CoreAbility.getAbility(BlazeArc.class);
		final CoreAbility combustion = CoreAbility.getAbility(Combustion.class);
		final CoreAbility fireBlast = CoreAbility.getAbility(FireBlast.class);
		final CoreAbility fireBlastCharged = CoreAbility.getAbility(FireBlastCharged.class);
		CoreAbility.getAbility(FireBurst.class);
		CoreAbility.getAbility(FireJet.class);
		final CoreAbility fireKick = CoreAbility.getAbility(FireKick.class);
		final CoreAbility fireSpin = CoreAbility.getAbility(FireSpin.class);
		final CoreAbility fireWheel = CoreAbility.getAbility(FireWheel.class);
		final CoreAbility fireShield = CoreAbility.getAbility(FireShield.class);
		final CoreAbility fireManipulation = CoreAbility.getAbility(FireManipulation.class);
		final CoreAbility lightning = CoreAbility.getAbility(Lightning.class);
		final CoreAbility lightningSpan = CoreAbility.getAbility(LightningSpan.class);
		CoreAbility.getAbility(WallOfFire.class);

		CoreAbility.getAbility(Bloodbending.class);
		CoreAbility.getAbility(HealingWaters.class);
		final CoreAbility iceBlast = CoreAbility.getAbility(IceBlast.class);
		final CoreAbility iceBullet = CoreAbility.getAbility(IceBullet.class);
		CoreAbility.getAbility(IceWave.class);
		final CoreAbility iceSpikeBlast = CoreAbility.getAbility(IceSpikeBlast.class);
		CoreAbility.getAbility(OctopusForm.class);
		final CoreAbility surgeWall = CoreAbility.getAbility(SurgeWall.class);
		final CoreAbility surgeWave = CoreAbility.getAbility(SurgeWave.class);
		final CoreAbility torrent = CoreAbility.getAbility(Torrent.class);
		CoreAbility.getAbility(TorrentWave.class);
		CoreAbility.getAbility(WaterBubble.class);
		final CoreAbility waterManipulation = CoreAbility.getAbility(WaterManipulation.class);
		CoreAbility.getAbility(WaterSpout.class);
		CoreAbility.getAbility(WaterSpoutWave.class);

		final CoreAbility airSpin = builtIn("AirSpin");
		final CoreAbility fireComet = builtIn("FireComet");
		final CoreAbility flameRush = builtIn("FlameRush");
		final CoreAbility dragonDance = builtIn("DragonDance");
		final CoreAbility metalStrips = builtIn("MetalStrips");
		final CoreAbility sandSurge = builtIn("SandSurge");
		final CoreAbility[] smallShots = {
				builtIn("AirBlade"), builtIn("SonicBlast"), builtIn("GaleGust"),
				builtIn("EarthKick"), builtIn("EarthShard"), builtIn("EarthLine"),
				builtIn("MetalGloves"), builtIn("Shrapnel"), builtIn("LavaDisc"), builtIn("LavaThrow"),
				builtIn("Stream"), builtIn("Whip"), builtIn("IceClaws"), builtIn("IceWall"),
				builtIn("PlantWhip"), builtIn("Sprout"), builtIn("ChargeBolt"),
				builtIn("Bola"), builtIn("DaggerThrow"), builtIn("ElementSphere")
		};
		// Slots 0..39 match the Blood registry. Keep disabled entries in
		// place so removing a spell never shifts the following identifiers.
		final CoreAbility[] builtin = {
				airBlast, airShield, airStream, airSuction, airSweep,
				airSwipe, earthBlast, push, waterRing, backdraft,
				earthSmash, blazeArc, combustion, fireBlast, fireBlastCharged,
				fireKick, fireSpin, fireWheel, fireShield, fireManipulation,
				lightning, lightningSpan, iceBlast, iceBullet, iceSpikeBlast,
				surgeWall, surgeWave, torrent, waterManipulation, airSpin,
				fireComet, flameRush, dragonDance, metalStrips, sandSurge,
				CoreAbility.getAbility(FrostBreath.class), CoreAbility.getAbility(WallOfFire.class), CoreAbility.getAbility(FireShots.class), CoreAbility.getAbility(DarkBlast.class), CoreAbility.getAbility(LightBlast.class)
		};
		CoreAbility[] catalog = java.util.Arrays.copyOf(builtin, builtin.length + smallShots.length);
		System.arraycopy(smallShots, 0, catalog, builtin.length, smallShots.length);
		int[] named = new int[smallShots.length];
		for (int i = 0; i < smallShots.length; i++) {
			if (smallShots[i] == null) {
				named[i] = -1;
				continue;
			}
			named[i] = switch (smallShots[i].getName()) {
				case "Bola" -> 1;
				case "DaggerThrow" -> 2;
				default -> 0;
			};
		}
		int[] rows = new int[3 * 1100];
		int size = BloodRules.damage_defaults(named, rows);
		if (size < 0) throw new IllegalStateException("Invalid collision catalog");
		for (int i = 0; i < size; i += 3) {
			CoreAbility a = catalog[rows[i + 1]], b = catalog[rows[i + 2]];
			switch (rows[i]) {
				case BloodRules.DAMAGE_OP_SMALL -> addSmallAbility(a);
				case BloodRules.DAMAGE_OP_LARGE -> addLargeAbility(a);
				case BloodRules.DAMAGE_OP_COMBO -> addComboAbility(a);
				case BloodRules.DAMAGE_OP_SPOUT -> addRemoveSpoutAbility(a);
				case BloodRules.DAMAGE_OP_IGNORE -> addIgnoreAbility(a);
				case BloodRules.DAMAGE_OP_BLOCK -> collisionManager.addDefaultCollision(new Collision(a, b, false, true));
				case BloodRules.DAMAGE_OP_CLIP -> collisionManager.addDefaultCollision(new Collision(a, b, false, false));
				case BloodRules.DAMAGE_OP_SHOT -> {
					if (a != null && b != null) collisionManager.addDefaultCollision(Collision.projectiles(a, b));
				}
				default -> throw new IllegalStateException("Unknown collision action");
			}
		}
	}

	private void registerGroup(CoreAbility ability, ArrayList<CoreAbility> group, int category) {
		if (ability == null) return;
		group.add(ability);
		int[] rows = new int[8];
		int count = BloodRules.damage_peers(category, rows);
		if (count < 0) throw new IllegalStateException("Unknown collision group");
		for (int i = 0; i < count; i += 2) {
			int peer = rows[i], flags = rows[i + 1];
			java.util.List<CoreAbility> targets = switch (Math.abs(peer)) {
				case BloodRules.DAMAGE_OP_SMALL -> this.smallAbilities;
				case BloodRules.DAMAGE_OP_LARGE -> this.largeAbilities;
				case BloodRules.DAMAGE_OP_COMBO -> this.comboAbilities;
				case BloodRules.DAMAGE_OP_AIR_SPOUT -> java.util.Collections.singletonList(CoreAbility.getAbility(AirSpout.class));
				case BloodRules.DAMAGE_OP_WATER_SPOUT -> java.util.Collections.singletonList(CoreAbility.getAbility(WaterSpout.class));
				default -> throw new IllegalStateException("Unknown collision peer");
			};
			for (CoreAbility target : targets) {
				collisionManager.addDefaultCollision(new Collision(peer < 0 ? target : ability, peer < 0 ? ability : target,
						(flags & 1) != 0, (flags & 2) != 0));
			}
		}
	}

	// A disabled built-in may be absent from the name registry or shadowed by an addon.
	private static CoreAbility builtIn(final String name) {
		final CoreAbility ability = CoreAbility.getAbility(name);
		return ability instanceof AddonAbility ? null : ability;
	}

	/**
	 * An ability that collides with other small abilities. (EarthBlast,
	 * FireBlast). Two colliding small abilities will remove each other. A small
	 * ability is removed when it collides with a large ability.
	 *
	 * @param smallAbility the small CoreAbility
	 */
	public void addSmallAbility(final CoreAbility smallAbility) {
		registerGroup(smallAbility, this.smallAbilities, BloodRules.DAMAGE_OP_SMALL);
	}

	/**
	 * A large ability that removes small abilities (EarthSmash, Charged
	 * FireBlast). The large ability remains while the small ability is
	 * destroyed.
	 *
	 * @param largeAbility the large CoreAbility
	 */
	public void addLargeAbility(final CoreAbility largeAbility) {
		registerGroup(largeAbility, this.largeAbilities, BloodRules.DAMAGE_OP_LARGE);
	}

	/**
	 * A combo ability that collides with all other combo abilities. Both
	 * colliding combo abilities are destroyed.
	 *
	 * @param comboAbility the combo CoreAbility
	 */
	public void addComboAbility(final CoreAbility comboAbility) {
		registerGroup(comboAbility, this.comboAbilities, BloodRules.DAMAGE_OP_COMBO);
	}

	/**
	 * An ability that destroys WaterSpout, AirSpout, and SandSpout upon
	 * contact. The spout is destroyed and this ability remains.
	 *
	 * @param ability the ability that removes spouts
	 */
	public void addRemoveSpoutAbility(final CoreAbility ability) {
		registerGroup(ability, this.removeSpoutAbilities, BloodRules.DAMAGE_OP_SPOUT);
	}

	/**
	 * Cancel interaction between two abilities
	 *
	 * @param ignoreAbility the small CoreAbility
	 */
	public void addIgnoreAbility(final CoreAbility ignoreAbility) {
		registerGroup(ignoreAbility, this.ignoreAbilities, BloodRules.DAMAGE_OP_IGNORE);
	}

	public CollisionManager getCollisionManager() {
		return this.collisionManager;
	}

	public ArrayList<CoreAbility> getSmallAbilities() {
		return this.smallAbilities;
	}

	public void setSmallAbilities(final ArrayList<CoreAbility> smallAbilities) {
		this.smallAbilities = smallAbilities;
	}

	public ArrayList<CoreAbility> getLargeAbilities() {
		return this.largeAbilities;
	}

	public void setLargeAbilities(final ArrayList<CoreAbility> largeAbilities) {
		this.largeAbilities = largeAbilities;
	}

	public ArrayList<CoreAbility> getComboAbilities() {
		return this.comboAbilities;
	}

	public void setComboAbilities(final ArrayList<CoreAbility> comboAbilities) {
		this.comboAbilities = comboAbilities;
	}

	public ArrayList<CoreAbility> getRemoveSpoutAbilities() {
		return this.removeSpoutAbilities;
	}

	public void setRemoveSpoutAbilities(final ArrayList<CoreAbility> removeSpoutAbilities) {
		this.removeSpoutAbilities = removeSpoutAbilities;
	}

}
