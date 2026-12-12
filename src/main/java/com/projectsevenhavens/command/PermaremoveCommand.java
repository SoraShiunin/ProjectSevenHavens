package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;

/**
 * Executor for /b permaremove. Extends {@link BendingCommand}.
 */
public class PermaremoveCommand extends BendingCommand {

	private final String invalidPlayer;
	private final String restored;
	private final String restoredConfirm;
	private final String removed;
	private final String removedConfirm;

	public PermaremoveCommand() {
		super("permaremove", "/b permaremove <Player>", ConfigManager.languageConfig.get().getString("Commands.PermaRemove.Description"), new String[] { "permaremove", "premove", "permremove", "pr" });

		this.invalidPlayer = ConfigManager.languageConfig.get().getString("Commands.PermaRemove.InvalidPlayer");
		this.restored = ConfigManager.languageConfig.get().getString("Commands.PermaRemove.Restored");
		this.restoredConfirm = ConfigManager.languageConfig.get().getString("Commands.PermaRemove.RestoredConfirm");
		this.removed = ConfigManager.languageConfig.get().getString("Commands.PermaRemove.Removed");
		this.removedConfirm = ConfigManager.languageConfig.get().getString("Commands.PermaRemove.RemovedConfirm");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 1)) {
			return;
		}
		if (args.size() == 1) {
			this.permaremove(sender, args.get(0));
		} else if (args.size() == 0 && this.isPlayer(sender)) {
			this.permaremove(sender, sender.getName());
		}
	}

	/**
	 * Permanently removes a player's bending, or restores it if it had already
	 * been permaremoved.
	 *
	 * @param sender The CommandSender who issued the permaremove command
	 * @param target The Player who's bending should be permaremoved
	 */
	private void permaremove(final CommandSender sender, final String target) {
		editProfile(sender, target, invalidPlayer, profile -> {
			if (!hasPermission(sender)) return;
			boolean restoring = profile.isPermaRemoved();
			if (restoring) {
				profile.setPermaRemoved(false);
				if (profile instanceof BendingPlayer online) {
					online.fixSubelements();
					com.projectsevenhavens.ability.util.PassiveManager.registerPassives(online.getPlayer());
					com.projectsevenhavens.board.BendingBoardManager.updateAllSlots(online.getPlayer());
				}
			} else if (!ElementEdits.change(sender, profile, null, Result.PERMAREMOVE, () -> currentProfile(sender, profile)
					&& sender.hasPermission("bending.admin.permaremove"))) return;
			ChatColor color = restoring ? ChatColor.GREEN : ChatColor.RED;
			if (profile instanceof BendingPlayer online) {
				ChatUtil.sendBrandingMessage(online.getPlayer(), color + (restoring ? restored : removed));
			}
			if (!(sender instanceof Player p) || !p.getUniqueId().equals(profile.getUUID())) {
				ChatUtil.sendBrandingMessage(sender, color + (restoring ? restoredConfirm : removedConfirm)
						.replace("{target}", ChatColor.DARK_AQUA + profile.getName() + color));
			}
		});
	}

	/**
	 * Checks if the sender has the permission 'bending.admin.permaremove'. If
	 * not, it tells them they don't have permission to use the command.
	 *
	 * @return True if they have the permission, false otherwise
	 */
	@Override
	public boolean hasPermission(final CommandSender sender) {
		if (!sender.hasPermission("bending.admin.permaremove")) {
			ChatUtil.sendBrandingMessage(sender, super.noPermissionMessage);
			return false;
		}
		return true;
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 1 || !sender.hasPermission("bending.admin.permaremove")) {
			return new ArrayList<String>();
		}
		return getOnlinePlayerNames(sender);
	}
}
