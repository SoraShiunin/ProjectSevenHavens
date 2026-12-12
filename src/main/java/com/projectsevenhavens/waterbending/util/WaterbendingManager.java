package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;

public class WaterbendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public WaterbendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		com.projectsevenhavens.waterbending.plant.PlantRegrowth.progressDrying();
		// WaterPassive.handlePassive(); # Fast Swim is now managed in FastSwim.java.
		Torrent.progressAllCleanup();
		WaterArms.progressAllCleanup();
		WaterSpoutWave.progressAllCleanup();
	}

}
