package com.projectsevenhavens.firebending.util;

import com.projectsevenhavens.ProjectSevenHavens;

public class FirebendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public FirebendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		FireDamageTimer.handleFlames();
	}
}
