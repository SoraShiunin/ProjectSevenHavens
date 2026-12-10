package com.projectsevenhavens.chiblocking.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.chiblocking.Smokescreen;

public class ChiblockingManager implements Runnable {
	public ProjectSevenHavens plugin;

	public ChiblockingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	@Override
	public void run() {
		for (final Player player : Bukkit.getOnlinePlayers()) {
			Smokescreen.removeFromHashMap(player);
		}
	}

}
