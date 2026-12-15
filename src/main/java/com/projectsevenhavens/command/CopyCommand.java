package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;

public class CopyCommand extends BendingCommand {

	private final String playerNotFound;
	private final String copied;
	private final String failedToBindAll;
	private final String copiedOther;
	private final String cantEditBinds;
	private final String cantEditBindsOther;

	public CopyCommand() {
		super("copy", "/b copy <Player> [Player]", ConfigManager.languageConfig.get().getString("Commands.Copy.Description"), new String[] { "copy", "co" });

		this.playerNotFound = ConfigManager.languageConfig.get().getString("Commands.Copy.PlayerNotFound");
		this.copied = ConfigManager.languageConfig.get().getString("Commands.Copy.SuccessfullyCopied");
		this.failedToBindAll = ConfigManager.languageConfig.get().getString("Commands.Copy.FailedToBindAll");
		this.copiedOther = ConfigManager.languageConfig.get().getString("Commands.Copy.Other.SuccessfullyCopied");
		this.cantEditBinds = ConfigManager.languageConfig.get().getString("Commands.Copy.CantEditBinds");
		this.cantEditBindsOther = ConfigManager.languageConfig.get().getString("Commands.Copy.Other.CantEditBinds");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.correctLength(sender, args.size(), 1, 2)) {
			return;
		} else if (args.size() == 1) {
			if (!this.hasPermission(sender) || !this.isPlayer(sender)) {
				return;
			}

			getPlayer(args.get(0)).thenAccept(player -> {

				if (player == null || !player.isOnline() && !player.hasPlayedBefore()) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
					return;
				}

				if (Preset.editingMode((Player) sender)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
					return;
				}

				this.assignAbilities(sender, player, (Player) sender, true).thenAccept(boundAll -> {
				if (boundAll == null) return;
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.copied.replace("{target}", UiColors.LINK + player.getName() + UiColors.POSITIVE));
					if (!boundAll) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.failedToBindAll);
					}
				}).exceptionally(ex -> {
					ex.printStackTrace();
					return null;
				});
			}).exceptionally(ex -> {
				ex.printStackTrace();
				return null;
			});
		} else if (args.size() == 2) {
			if (!this.hasPermission(sender, "assign")) {
				ChatUtil.sendBrandingMessage(sender, super.noPermissionMessage);
				return;
			}

			final Player orig = ProjectSevenHavens.plugin.getServer().getPlayerExact(args.get(0));
			final Player target = ProjectSevenHavens.plugin.getServer().getPlayerExact(args.get(1));

			if (target != null && Preset.editingMode(target)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBindsOther.replace("{target}", UiColors.LINK + target.getName() + UiColors.NEGATIVE));
				return;
			}

			if ((orig == null || !orig.isOnline()) || (target == null || !target.isOnline())) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
				return;
			}

			this.assignAbilities(sender, orig, target, false).thenAccept(boundAll -> {
				if (boundAll == null) return;
				ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.copiedOther.replace("{target1}", UiColors.LINK + target.getName() + UiColors.POSITIVE).replace("{target2}", UiColors.LINK + orig.getName() + UiColors.POSITIVE));
				ChatUtil.sendBrandingMessage(target, UiColors.POSITIVE + this.copied.replace("{target}", UiColors.LINK + orig.getName() + UiColors.POSITIVE));
				if (!boundAll) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.failedToBindAll);
				}
			});
		}
	}

	private CompletableFuture<Boolean> assignAbilities(final CommandSender sender, final OfflinePlayer player, final Player player2, final boolean self) {

		BendingPlayer target = BendingPlayer.getBendingPlayer(player2);
		if (target == null || target.getPlayer() != player2 || !currentProfile(sender, target)) {
			return CompletableFuture.completedFuture(null);
		}
		var before = target.savedBinds();
		String permission = self ? "bending.command.copy" : "bending.command.copy.assign";
		return BendingPlayer.getOrLoadOfflineAsync(player).thenApply(orig -> {
			if (!currentProfile(sender, target) || !currentProfile(sender, orig)
					|| !sender.hasPermission(permission) || !before.equals(target.savedBinds())) return null;
			if (orig.isPermaRemoved() || target.isPermaRemoved()) {
				String path = self ? "Commands.Preset.BendingPermanentlyRemoved" : "Commands.Preset.Other.BendingPermanentlyRemoved";
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString(path));
				return null;
			}
			if (Preset.editingMode(player2)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
				return null;
			}
			HashMap<Integer, String> abilities = orig.savedBinds();
			boolean boundAll = true;
			for (int slot = 1; slot <= 9; slot++) {
				if (!abilities.containsKey(slot)) continue;
				CoreAbility move = CoreAbility.getAbility(abilities.get(slot));
				if (!Preset.selectable(target.getPlayer(), move) || !target.canBind(move)) {
					abilities.remove(slot);
					boundAll = false;
				}
			}
			if (!currentProfile(sender, target) || !currentProfile(sender, orig) || target.isPermaRemoved()
					|| orig.isPermaRemoved() || !sender.hasPermission(permission) || Preset.editingMode(player2)
					|| !before.equals(target.savedBinds())) return null;
			if (!boundAll && abilities.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.failedToBindAll);
				return null;
			}
			target.setAbilities(abilities);
			if (!currentProfile(sender, target) || !abilities.equals(target.savedBinds())) return null;
			BendingBoardManager.updateAllSlots(player2);
			return boundAll;
		});
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (!sender.hasPermission("bending.command.copy") || args.size() >= 2 || (args.size() >= 1 && !sender.hasPermission("bending.command.copy.assign"))) {
			return new ArrayList<String>(); // Return nothing.
		}
		return getOnlinePlayerNames(sender);
	}

}
