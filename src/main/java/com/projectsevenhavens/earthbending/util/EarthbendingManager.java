package com.projectsevenhavens.earthbending.util;

import org.bukkit.Bukkit;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.util.RevertChecker;

public class EarthbendingManager implements Runnable {
	public ProjectSevenHavens plugin;

	public EarthbendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		RevertChecker.revertEarthBlocks();
		Shockwave.progressAll();
		Tremorsense.manage(Bukkit.getServer());
	}
}
