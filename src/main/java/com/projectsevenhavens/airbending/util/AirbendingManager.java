package com.projectsevenhavens.airbending.util;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirBurst;

public class AirbendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public AirbendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		AirBlast.progressOrigins();
		com.projectsevenhavens.airbending.flight.FlightMultiAbility.retryDismounts();
		for (var player : plugin.getServer().getOnlinePlayers()) AirBurst.automatic(player);
	}

}
