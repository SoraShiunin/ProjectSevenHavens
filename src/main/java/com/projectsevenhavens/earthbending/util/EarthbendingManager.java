package com.projectsevenhavens.earthbending.util;

import com.projectsevenhavens.util.BloodRules;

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

	private final long tasks = BloodRules.physics_tasks(1);

	@Override
	public void run() {
		for (long plan = tasks; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.PHYSICS_OP_REVERT -> RevertChecker.revertEarthBlocks();
				case BloodRules.PHYSICS_OP_SHOCK -> Shockwave.progressAll();
				case BloodRules.PHYSICS_OP_TREMOR -> Tremorsense.manage(Bukkit.getServer());
				default -> throw new IllegalStateException("Unknown bending task");
			}
		}
	}
}
