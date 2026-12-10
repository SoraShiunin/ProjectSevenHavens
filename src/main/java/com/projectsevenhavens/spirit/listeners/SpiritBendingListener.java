package com.projectsevenhavens.spirit.listeners;

import java.sql.SQLException;
import java.util.ArrayList;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.RegisteredListener;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.storage.DBConnection;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.Methods;
import net.md_5.bungee.api.ChatColor;


public class SpiritBendingListener implements Listener {


    public SpiritBendingListener() {
        //Unregister the bending listener for the Async chat event, since we are inserting our own prefixes.
        // **laughs manically in hackiness**
        for (RegisteredListener listener : AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners()) {
            if (listener.getListener().getClass().equals(BendingListener.class)) {
                AsyncPlayerChatEvent.getHandlerList().unregister(listener.getListener());
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlayerChat(final AsyncPlayerChatEvent event) {
        final Player player = event.getPlayer();
        final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

        if (!ConfigManager.languageConfig.get().getBoolean("Chat.Enable") || bPlayer == null) {
            return;
        }

        boolean avatar = Methods.isAvatar(bPlayer);;
        ArrayList<Element> elements = new ArrayList<>(bPlayer.getElements());
        elements.remove(SpiritElement.NEUTRAL);
        String name = "Nonbender";
        ChatColor c = ChatColor.WHITE;

        if (avatar) {
            c = Element.AVATAR.getColor();
            name = Element.AVATAR.getName();
        } else if (elements.size() == 2 && bPlayer.hasElement(SpiritElement.DARK)
                && bPlayer.hasElement(SpiritElement.LIGHT)) {
            c = SpiritElement.NEUTRAL.getColor();
            name = SpiritElement.NEUTRAL.getName();
        } else if (elements.size() > 0) {
            c = elements.get(0).getColor();
            name = elements.get(0).getName();
        }
        final String element = ConfigManager.languageConfig.get().getString("Chat.Prefixes." + name);
        event.setFormat(event.getFormat().replace("{element}", c + element + ChatColor.RESET)
                .replace("{ELEMENT}", c + element + ChatColor.RESET)
                .replace("{elementcolor}", c + "").replace("{ELEMENTCOLOR}", c + ""));

        if (avatar) {
            c = ChatColor.of(ConfigManager.languageConfig.get().getString("Chat.Colors.Avatar"));
        }

        String format = ConfigManager.languageConfig.get().getString("Chat.Format");
        format = format.replace("<message>", "%2$s");
        format = format.replace("<name>", c + player.getDisplayName() + ChatColor.RESET);
        event.setFormat(format);
    }

    /**
     * Forcefully saves elements this instant. Makes the database commit
     * @param bPlayer The bending player
     */
    private void saveElements(BendingPlayer bPlayer) {
        Bukkit.getScheduler().runTaskAsynchronously(SpiritModule.plugin, () -> {
            try {
                DBConnection.sql.getConnection().setAutoCommit(false);
                DBConnection.sql.getConnection().commit(); //Force the existing async stuff to commit
                bPlayer.saveElements();
                DBConnection.sql.getConnection().commit(); //Commit our element change
                DBConnection.sql.getConnection().setAutoCommit(true); //Turn autosync back on
            } catch (SQLException e) {
                e.printStackTrace();
            }
        });
    }
}