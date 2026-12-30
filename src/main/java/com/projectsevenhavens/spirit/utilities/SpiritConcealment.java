package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private boolean released;

    public void maintain(Player subject) {
        if (released) return;
        var world = subject.getWorld();
        for (Player viewer : world.getPlayers()) {
            // A hide event may end this cast or teleport a participant synchronously.
            if (released || subject.getWorld() != world) return;
            if (viewer == subject || viewer.getWorld() != world) continue;
            UUID id = viewer.getUniqueId();
            int action = BloodRules.spirits_hide(viewer.getLocation().distanceSquared(subject.getLocation()),
                    viewers.contains(id), viewers.size());
            if (action == 1) {
                viewers.add(id);
                owners.merge(new Pair(id, subject.getUniqueId()), 1, Integer::sum);
                viewer.hidePlayer(SpiritModule.plugin, subject);
            } else {
                var liveBranch627 = BloodGate.SpiritConcealment_maintain_branch1.observe(action == 2);
                if (liveBranch627.probe == 2) liveBranch627 = liveBranch627.observe(viewer.canSee(subject));
                if (liveBranch627.accept()) {
                    viewer.hidePlayer(SpiritModule.plugin, subject);
                }
            }
        }
    }

    public void release(Player subject) {
        if (released) return;
        released = true;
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
