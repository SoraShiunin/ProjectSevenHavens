package com.projectsevenhavens.spirit.utilities;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;
import com.projectsevenhavens.spirit.SpiritModule;

/** Tracks the viewer hides owned by each active Shadow or Vanish cast. */
public final class SpiritConcealment {
    private record Pair(UUID viewer, UUID subject) {}
    private static final Map<Pair, Integer> owners = new HashMap<>();
    private final Set<UUID> viewers = new HashSet<>();

    public void maintain(Player subject) {
        for (Player viewer : subject.getWorld().getPlayers()) {
            if (viewer == subject || viewer.getLocation().distanceSquared(subject.getLocation()) > 48 * 48) continue;
            UUID id = viewer.getUniqueId();
            if (!viewers.contains(id) && viewers.size() < 128) {
                viewers.add(id);
                owners.merge(new Pair(id, subject.getUniqueId()), 1, Integer::sum);
                viewer.hidePlayer(SpiritModule.plugin, subject);
            } else if (viewers.contains(id) && viewer.canSee(subject)) {
                viewer.hidePlayer(SpiritModule.plugin, subject);
            }
        }
    }

    public void release(Player subject) {
        for (UUID id : viewers) {
            Pair pair = new Pair(id, subject.getUniqueId());
            int remaining = owners.getOrDefault(pair, 1) - 1;
            if (remaining > 0) {
                owners.put(pair, remaining);
                continue;
            }
            owners.remove(pair);
            Player viewer = subject.getServer().getPlayer(id);
            if (viewer != null) viewer.showPlayer(SpiritModule.plugin, subject);
        }
        viewers.clear();
    }
}