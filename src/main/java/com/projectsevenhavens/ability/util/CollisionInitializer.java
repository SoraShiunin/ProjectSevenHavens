package com.projectsevenhavens.ability.util;

import java.util.ArrayList;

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
		CoreAbility.getAbility(Lightning.class);
		CoreAbility.getAbility(WallOfFire.class);

		CoreAbility.getAbility(Bloodbending.class);
		CoreAbility.getAbility(HealingWaters.class);
		final CoreAbility iceBlast = CoreAbility.getAbility(IceBlast.class);
		final CoreAbility iceBullet = CoreAbility.getAbility(IceBullet.class);
		CoreAbility.getAbility(IceWave.class);
		final CoreAbility iceSpikeBlast = CoreAbility.getAbility(IceSpikeBlast.class);
		CoreAbility.getAbility(OctopusForm.class);
		CoreAbility.getAbility(SurgeWall.class);
		CoreAbility.getAbility(SurgeWave.class);
		CoreAbility.getAbility(Torrent.class);
		CoreAbility.getAbility(TorrentWave.class);
		CoreAbility.getAbility(WaterBubble.class);
		final CoreAbility waterManipulation = CoreAbility.getAbility(WaterManipulation.class);
		CoreAbility.getAbility(WaterSpout.class);
		CoreAbility.getAbility(WaterSpoutWave.class);

		final CoreAbility[] smallAbils = { airSwipe, earthBlast, waterManipulation, iceBlast, iceSpikeBlast, fireBlast };
		final CoreAbility[] largeAbils = { earthSmash, airShield, fireBlastCharged, fireKick, fireSpin, fireWheel, airSweep, iceBullet };
		final CoreAbility[] comboAbils = { fireKick, fireSpin, fireWheel, airSweep, iceBullet };
		final CoreAbility[] removeSpoutAbils = { airSwipe, earthBlast, waterManipulation, iceBlast, iceSpikeBlast, fireBlast, fireBlastCharged, earthSmash, fireKick, fireSpin, fireWheel, airSweep, iceBullet };
		final CoreAbility[] ignoreAbils = { airBlast, airSuction, blazeArc, combustion };

		for (final CoreAbility smallAbil : smallAbils) {
			this.addSmallAbility(smallAbil);
		}
		for (final CoreAbility largeAbil : largeAbils) {
			this.addLargeAbility(largeAbil);
		}
		for (final CoreAbility comboAbil : comboAbils) {
			this.addComboAbility(comboAbil);
		}
		for (final CoreAbility removeSpoutAbil : removeSpoutAbils) {
			this.addRemoveSpoutAbility(removeSpoutAbil);
		}
		for (final CoreAbility ignoreAbil : ignoreAbils) {
			this.addIgnoreAbility(ignoreAbil);
		}
		for (final CoreAbility comboAbil : comboAbils) {
			this.collisionManager.addDefaultCollision(new Collision(airShield, comboAbil, false, true));
		}

		this.collisionManager.addDefaultCollision(new Collision(airSwipe, airSwipe, false, false));

		for (CoreAbility projectile : new CoreAbility[]{airBlast, airSuction, airSwipe, airSweep,
                blazeArc, combustion, fireBlastCharged, CoreAbility.getAbility(Lightning.class),
                CoreAbility.getAbility(com.projectsevenhavens.waterbending.ice.IceSpikeBlast.class)}) {
            this.collisionManager.addDefaultCollision(new Collision(airShield, projectile, false, true));
        }
        this.collisionManager.addDefaultCollision(new Collision(airShield, airStream, false, true));
		// FrostBreath clips against the shield on each tick and can be aimed around it while the cast stays active.
		this.collisionManager.addDefaultCollision(new Collision(airShield, CoreAbility.getAbility(FrostBreath.class), false, false));

		this.collisionManager.addDefaultCollision(new Collision(airSweep, airSweep, false, false));

		for (final CoreAbility attack : new CoreAbility[] { blazeArc, combustion, fireBlast, fireBlastCharged,
				fireKick, fireSpin, fireWheel, fireManipulation, CoreAbility.getAbility(WallOfFire.class) }) {
			this.collisionManager.addDefaultCollision(new Collision(fireShield, attack, false, true));
		}

		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, airBlast, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, airSuction, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, fireBlast, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, fireBlastCharged, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, waterManipulation, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, earthBlast, false, true));
		this.collisionManager.addDefaultCollision(new Collision(fireManipulation, airSweep, false, true));

		// The shipped projectile families share one tier. Keep shields, spouts, other
		// combo rules and addon collisions independent of this narrow set of pairs.
		CoreAbility[] shots = { airBlast, airSuction, earthBlast, waterManipulation, iceBlast, iceSpikeBlast,
				CoreAbility.getAbility(Torrent.class), CoreAbility.getAbility(SurgeWave.class),
				fireBlast, fireBlastCharged, fireKick, combustion, CoreAbility.getAbility(FireShots.class),
				CoreAbility.getAbility(DarkBlast.class), CoreAbility.getAbility(LightBlast.class) };
		for (int first = 0; first < shots.length; first++) {
			for (int second = first; second < shots.length; second++) {
				this.collisionManager.addDefaultCollision(Collision.projectiles(shots[first], shots[second]));
			}
		}
	}

	/**
	 * An ability that collides with other small abilities. (EarthBlast,
	 * FireBlast). Two colliding small abilities will remove each other. A small
	 * ability is removed when it collides with a large ability.
	 *
	 * @param smallAbility the small CoreAbility
	 */
	public void addSmallAbility(final CoreAbility smallAbility) {
		if (smallAbility == null) {
			return;
		}
		this.smallAbilities.add(smallAbility);
		for (final CoreAbility otherSmallAbility : this.smallAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(smallAbility, otherSmallAbility, true, true));
		}

		for (final CoreAbility largeAbility : this.largeAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(largeAbility, smallAbility, false, true));
		}

	}

	/**
	 * A large ability that removes small abilities (EarthSmash, Charged
	 * FireBlast). The large ability remains while the small ability is
	 * destroyed.
	 *
	 * @param largeAbility the large CoreAbility
	 */
	public void addLargeAbility(final CoreAbility largeAbility) {
		if (largeAbility == null) {
			return;
		}
		this.largeAbilities.add(largeAbility);
		for (final CoreAbility otherLargeAbility : this.largeAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(largeAbility, otherLargeAbility, true, true));
		}

		for (final CoreAbility smallAbility : this.smallAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(largeAbility, smallAbility, false, true));
		}

	}

	/**
	 * A combo ability that collides with all other combo abilities. Both
	 * colliding combo abilities are destroyed.
	 *
	 * @param comboAbility the combo CoreAbility
	 */
	public void addComboAbility(final CoreAbility comboAbility) {
		if (comboAbility == null) {
			return;
		}
		this.comboAbilities.add(comboAbility);
		for (final CoreAbility otherComboAbility : this.comboAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(comboAbility, otherComboAbility, true, true));
		}
		for (final CoreAbility otherComboAbility : this.smallAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(comboAbility, otherComboAbility, true, true));
		}
	}

	/**
	 * An ability that destroys WaterSpout, AirSpout, and SandSpout upon
	 * contact. The spout is destroyed and this ability remains.
	 *
	 * @param ability the ability that removes spouts
	 */
	public void addRemoveSpoutAbility(final CoreAbility ability) {
		if (ability == null) {
			return;
		}
		this.removeSpoutAbilities.add(ability);
		this.collisionManager.addDefaultCollision(new Collision(ability, CoreAbility.getAbility(AirSpout.class), false, true));
		this.collisionManager.addDefaultCollision(new Collision(ability, CoreAbility.getAbility(WaterSpout.class), false, true));
	}

	/**
	 * Cancel interaction between two abilities
	 *
	 * @param ignoreAbility the small CoreAbility
	 */
	public void addIgnoreAbility(final CoreAbility ignoreAbility) {
		if (ignoreAbility == null) {
			return;
		}
		this.ignoreAbilities.add(ignoreAbility);
		for (final CoreAbility smallAbility : this.smallAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(ignoreAbility, smallAbility, false, false));
		}

		for (final CoreAbility largeAbility : this.largeAbilities) {
			this.collisionManager.addDefaultCollision(new Collision(largeAbility, ignoreAbility, false, false));
		}

		this.collisionManager.addDefaultCollision(new Collision(ignoreAbility, CoreAbility.getAbility(AirSpout.class), false, false));
		this.collisionManager.addDefaultCollision(new Collision(ignoreAbility, CoreAbility.getAbility(WaterSpout.class), false, false));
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
