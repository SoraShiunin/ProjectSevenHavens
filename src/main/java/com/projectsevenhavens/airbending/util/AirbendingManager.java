package com.projectsevenhavens.airbending.util;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirBurst;

public class AirbendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public AirbendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	private final long tasks = BloodRules.physics_tasks(0);

	@Override
	public void run() {
		for (long plan = tasks; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.PHYSICS_OP_ORIGINS -> AirBlast.progressOrigins();
				case BloodRules.PHYSICS_OP_MOUNTS -> com.projectsevenhavens.airbending.flight.FlightMultiAbility.retryDismounts();
				case BloodRules.PHYSICS_OP_BURST -> { for (var player : plugin.getServer().getOnlinePlayers()) AirBurst.automatic(player); }
				default -> throw new IllegalStateException("Unknown bending task");
			}
		}
	}

}
