package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;


public class PlantTether extends PlantAbility {
	private Block source;
	private Location originLoc;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double timeOut;
	private Entity target;

	private enum State {INITIAL, ENTITYPULL, SEARCHING}
	private State currentState;

	public PlantTether(Player player) {
		super(player);
		// get source that the player is looking at
		if (this.bPlayer.isOnCooldown("PlantTether")) {
			return;
		}

		this.setFields();
		this.currentState = State.INITIAL;
		this.source = BlockSource.getWaterSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN, false, false, this.bPlayer.canPlantbend(), false, false);
		if (this.source != null) {
			this.originLoc = this.source.getLocation();
			this.start();
		}
	}

	private void setFields() {
		this.selectRange = getConfig().getDouble("Abilities.Water.PlantTether.SelectRange");
		this.cooldown = getConfig().getLong("Abilities.Water.PlantTether.Cooldown");
	}

	@Override
	public void progress() {
		State phase = currentState;
		Block next = null;
		Entity entity = null;
		if (phase == State.SEARCHING) {
			next = BlockSource.getWaterSourceBlock(player, selectRange, ClickType.SHIFT_DOWN,
					false, false, bPlayer.canPlantbend(), false, false);
			entity = GeneralMethods.getTargetedEntity(player, selectRange);
		} else if (phase == State.ENTITYPULL) {
			playPlantbendingParticles(target.getLocation().clone().add(-0.5, 0, -0.5), 4, 0.2, 0.5, 0.2);
		}
		int action = BloodRules.grove_tether(phase.ordinal(), timeOut, entity != null, next != null,
				entity == null && next != null && source.getLocation().equals(next.getLocation()), false, 0);
		if (action == 5) action = BloodRules.grove_tether(phase.ordinal(), timeOut, false, false, false,
				true, target.getLocation().distance(originLoc));
		switch (action) {
			case -2 -> {
				bPlayer.addCooldown("PlantTether", getCooldown());
				remove();
			}
			case -1 -> remove();
			case 1, 2 -> {
				currentState = State.ENTITYPULL;
				target = action == 1 ? entity : player;
				var gate3005 = BloodGate.PlantTether_progress_gate1.observe(action == 1);
				if (gate3005.probe == 2) gate3005 = gate3005.observe(PlantRegrowth.drain(this, source, true));
				if (gate3005.accept()) {
					remove();
					return;
				}
			}
			case 3 -> {
				source = next;
				originLoc = source.getLocation();
				currentState = State.INITIAL;
				timeOut = 0;
			}
			case 4 -> currentState = State.INITIAL;
		}

		this.playPlantbendingParticles(this.originLoc, 3, 0.2, 0.5, 0.2);
		this.timeOut += 1;
	}


	public void searchForEntity() {
		this.currentState = State.SEARCHING;
	}

	public boolean isInitial() {
		return (this.currentState == State.INITIAL);
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PlantTether.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PlantTether.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "PlantTether";
	}

	@Override
	public Location getLocation() {
		return this.originLoc;
	}

	@Override
	public boolean isEnabled() {
		return com.projectsevenhavens.util.BloodCatalog.PlantTether.isEnabled;
	}
}
