package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;

public class WaterbendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public WaterbendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	private final long tasks = BloodRules.physics_tasks(2);

	@Override
	public void run() {
		for (long plan = tasks; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.PHYSICS_OP_REGROW -> com.projectsevenhavens.waterbending.plant.PlantRegrowth.progressDrying();
				case BloodRules.PHYSICS_OP_TORRENT -> Torrent.progressAllCleanup();
				case BloodRules.PHYSICS_OP_ARMS -> WaterArms.progressAllCleanup();
				case BloodRules.PHYSICS_OP_SPOUT_WAVE -> WaterSpoutWave.progressAllCleanup();
				default -> throw new IllegalStateException("Unknown bending task");
			}
		}
	}

}
