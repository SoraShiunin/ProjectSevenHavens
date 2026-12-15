package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import com.projectsevenhavens.ProjectSevenHavens;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.command.CommandSender;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b debug. Extends {@link BendingCommand}.
 */
public class DebugCommand extends BendingCommand {

	public DebugCommand() {
		super("debug", "/b debug", ConfigManager.languageConfig.get().getString("Commands.Debug.Description"), new String[] { "debug", "de" });
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender)) {
			return;
		} else if (args.size() != 0) {
			this.help(sender, false);
			return;
		}

		if (!GeneralMethods.runDebug()) {
			sender.sendMessage(UiColors.NEGATIVE + "Could not save debug.txt. Check the server log and folder permissions.");
			return;
		}
		final File debugFile = new File(ProjectSevenHavens.plugin.getDataFolder(), "debug.txt");
		TextComponent message = new TextComponent("");
		ClickEvent click = new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, debugFile.getAbsolutePath());
		message.setClickEvent(click);
		List<BaseComponent> comps = Arrays.asList(TextComponent.fromLegacyText(UiColors.POSITIVE + ConfigManager.languageConfig.get().getString("Commands.Debug.SuccessfullyExported")));
		comps.forEach(c -> c.setClickEvent(click));
		message.setExtra(comps);
		sender.spigot().sendMessage(message);
	}

	/**
	 * Checks if the CommandSender has the permission 'bending.admin.debug'. If
	 * not, it tells them they don't have permission.
	 *
	 * @return True if they have permission, false otherwise.
	 */
	@Override
	public boolean hasPermission(final CommandSender sender) {
		if (!sender.hasPermission("bending.admin." + this.getName())) {
			sender.sendMessage(super.noPermissionMessage);
			return false;
		}
		return true;
	}
}
