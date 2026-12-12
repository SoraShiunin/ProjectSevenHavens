package com.projectsevenhavens.event;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * A single accepted main-hand gesture from a block, air or direct attack. This is useful for addon
 * abilities so they don't fire on things like "The player opening a crafting table".
 @author StrangeOne101
 */
public class PlayerSwingEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private boolean cancelled;
    private final Player player;
    private final Entity contact;

    public PlayerSwingEvent(Player player) {
        this(player, null);
    }

    public PlayerSwingEvent(Player player, Entity contact) {
        this.player = player;
        this.contact = contact;
    }

    /** The actual melee contact, or null on an air or block swing. */
    public Entity getContact() {
        return contact;
    }

    public Player getPlayer() {
        return player;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean b) {
        this.cancelled = b;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
