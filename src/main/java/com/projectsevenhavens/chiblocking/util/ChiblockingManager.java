package com.projectsevenhavens.chiblocking.util;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.chiblocking.Smokescreen;

public class ChiblockingManager implements Runnable {
	public ProjectSevenHavens plugin;

	public ChiblockingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		Smokescreen.cleanup();
	}

}
