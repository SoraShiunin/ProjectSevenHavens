package com.projectsevenhavens.util;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.metadata.FixedMetadataValue;

import com.projectsevenhavens.ProjectSevenHavens;

/**
 * Object to represent an ArmorStand that is not used for normal functionality
 *
 * @author Simplicitee
 *
 */
public class TempArmorStand {

	private static final Set<TempArmorStand> tempStands = new HashSet<>();

	private final ArmorStand stand;

	public TempArmorStand(final Location loc) {
		this.stand = loc.getWorld().spawn(loc, ArmorStand.class, entity -> entity.setPersistent(false));
		if (!stand.isValid()) return;
		this.stand.setMetadata("temparmorstand", new FixedMetadataValue(ProjectSevenHavens.plugin, 0));
		tempStands.add(this);
	}

	// EarthGrab retires the Bukkit entity directly. Release the wrapper and
	// the metadata reference to its cast even when the stand was destroyed.
	static void forget(ArmorStand stand) {
		if (!tempStands.removeIf(temp -> temp.stand == stand)) return;
		stand.removeMetadata("temparmorstand", ProjectSevenHavens.plugin);
		stand.removeMetadata("earthgrab:trap", ProjectSevenHavens.plugin);
	}

	public ArmorStand getArmorStand() {
		return this.stand;
	}

	/**
	 * Removes all instances of TempArmorStands and the associated ArmorStands
	 */
	public static void removeAll() {
		for (final TempArmorStand temp : Set.copyOf(tempStands)) {
			forget(temp.stand);
			temp.stand.remove();
		}
	}
	
	public static Set<TempArmorStand> getTempStands() {
		return tempStands;
	}
}
