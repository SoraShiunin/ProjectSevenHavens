package com.projectsevenhavens.wilds;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/** A family of techniques sharing a control scheme. Only the owning family consumes a gesture. */
public interface WildsInput extends Listener {
    enum Action { PUNCH, SNEAK_DOWN, SNEAK_UP, USE, JUMP }

    default boolean handle(Player player, String name, Action action, Entity target, Block block) {
        return false;
    }

    default void leave(Player player) {}
    default void clear() {}
    default void tick() {}
}
