package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		if (!this.correctLength(sender, args.size(), 1, 2)) return;
		for (long plan = BloodRules.profilegate_copy(args.size()); plan != 0; plan >>>= 4) {
			switch ((int) plan & 15) {
				case BloodRules.PROFILEGATE_OP_PERMISSION -> { if (!hasPermission(sender)) return; }
				case BloodRules.PROFILEGATE_OP_PLAYER -> { if (!isPlayer(sender)) return; }
				case BloodRules.PROFILEGATE_OP_ASSIGN_PERMISSION -> {
					if (!hasPermission(sender, "assign")) return;
				}
				case BloodRules.PROFILEGATE_OP_LOOKUP -> {
					long continuation = plan >>> 4;
					getPlayer(args.get(0)).thenAccept(player -> copyResolved(sender, player, (Player) sender, continuation))
							.exceptionally(ex -> { ex.printStackTrace(); return null; });
					return;
				}
				case BloodRules.PROFILEGATE_OP_EXACT -> {
					Player orig = ProjectSevenHavens.plugin.getServer().getPlayerExact(args.get(0));
					Player target = ProjectSevenHavens.plugin.getServer().getPlayerExact(args.get(1));
					copyResolved(sender, orig, target, plan >>> 4);
					return;
				}
			}
		}
	}

	private void copyResolved(CommandSender sender, OfflinePlayer orig, Player target, long plan) {
		for (; plan != 0; plan >>>= 4) {
			int operation = (int) plan & 15;
			switch (operation) {
				case BloodRules.PROFILEGATE_OP_KNOWN -> {
					if (orig == null || !orig.isOnline() && !orig.hasPlayedBefore()) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + playerNotFound);
						return;
					}
				}
				case BloodRules.PROFILEGATE_OP_SELF_EDITOR -> {
					if (Preset.editingMode(target)) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + cantEditBinds);
						return;
					}
				}
				case BloodRules.PROFILEGATE_OP_OTHER_EDITOR -> {
					var liveBranch167 = BloodGate.CopyCommand_copyResolved_branch1.observe(target != null);
					if (liveBranch167.probe == 2) liveBranch167 = liveBranch167.observe(Preset.editingMode(target));
					if (liveBranch167.accept()) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + cantEditBindsOther
								.replace("{target}", UiColors.LINK + target.getName() + UiColors.NEGATIVE));
						return;
					}
				}
				case BloodRules.PROFILEGATE_OP_ONLINE -> {
					if (orig == null || !orig.isOnline() || target == null || !target.isOnline()) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + playerNotFound);
						return;
					}
				}
				case BloodRules.PROFILEGATE_OP_COPY, BloodRules.PROFILEGATE_OP_ASSIGN -> {
					boolean self = operation == BloodRules.PROFILEGATE_OP_COPY;
					long report = plan >>> 4;
					var result = assignAbilities(sender, orig, target, self).thenAccept(boundAll -> {
						if (boundAll == null) return;
						for (long next = report; next != 0; next >>>= 4) {
							switch ((int) next & 15) {
								case BloodRules.PROFILEGATE_OP_SENDER ->
									ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + copiedOther
										.replace("{target1}", UiColors.LINK + target.getName() + UiColors.POSITIVE)
										.replace("{target2}", UiColors.LINK + orig.getName() + UiColors.POSITIVE));
								case BloodRules.PROFILEGATE_OP_RECIPIENT ->
									ChatUtil.sendBrandingMessage(target, UiColors.POSITIVE + copied
										.replace("{target}", UiColors.LINK + orig.getName() + UiColors.POSITIVE));
								case BloodRules.PROFILEGATE_OP_PARTIAL -> {
									if (!boundAll) ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + failedToBindAll);
								}
							}
						}
					});
					if (self) result.exceptionally(ex -> { ex.printStackTrace(); return null; });
					return;
				}
			}
		}
	}

	private CompletableFuture<Boolean> assignAbilities(final CommandSender sender, final OfflinePlayer player, final Player player2, final boolean self) {

		BendingPlayer target = BendingPlayer.getBendingPlayer(player2);
		var liveBranch168 = BloodGate.CopyCommand_assignAbilities_branch1.observe(target == null);
		if (liveBranch168.probe == 2) liveBranch168 = liveBranch168.observe(target.getPlayer() != player2);
		if (liveBranch168.probe == 3) liveBranch168 = liveBranch168.observe(currentProfile(sender, target));
		if (liveBranch168.accept()) {
			return CompletableFuture.completedFuture(null);
		}
		var before = target.savedBinds();
		String permission = self ? "bending.command.copy" : "bending.command.copy.assign";
		return BendingPlayer.getOrLoadOfflineAsync(player).thenApply(orig -> {
			var liveBranch169 = BloodGate.CopyCommand_assignAbilities_branch2.observe(currentProfile(sender, target));
			if (liveBranch169.probe == 2) liveBranch169 = liveBranch169.observe(currentProfile(sender, orig));
			if (liveBranch169.probe == 3) liveBranch169 = liveBranch169.observe(sender.hasPermission(permission));
			if (liveBranch169.probe == 4) liveBranch169 = liveBranch169.observe(before.equals(target.savedBinds()));
			if (liveBranch169.accept()) return null;
			var liveBranch170 = BloodGate.CopyCommand_assignAbilities_branch3.observe(orig.isPermaRemoved());
			if (liveBranch170.probe == 2) liveBranch170 = liveBranch170.observe(target.isPermaRemoved());
			if (liveBranch170.accept()) {
				String path = self ? "Commands.Preset.BendingPermanentlyRemoved" : "Commands.Preset.Other.BendingPermanentlyRemoved";
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString(path));
				return null;
			}
			if (Preset.editingMode(player2)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
				return null;
			}
			HashMap<Integer, String> abilities = orig.savedBinds();
			int[] slots = new int[9], rejected = new int[9];
			for (int slot = 1; slot <= slots.length; slot++) {
				if (!abilities.containsKey(slot)) continue;
				CoreAbility move = CoreAbility.getAbility(abilities.get(slot));
				slots[slot - 1] = !Preset.selectable(target.getPlayer(), move) ? 1 : !target.canBind(move) ? 2 : 3;
			}
			int skipped = BloodRules.commands_copy(abilities.size(), slots, rejected);
			var liveBranch171 = BloodGate.CopyCommand_assignAbilities_branch4.observe(currentProfile(sender, target));
			if (liveBranch171.probe == 2) liveBranch171 = liveBranch171.observe(currentProfile(sender, orig));
			if (liveBranch171.probe == 3) liveBranch171 = liveBranch171.observe(target.isPermaRemoved());
			if (liveBranch171.probe == 4) liveBranch171 = liveBranch171.observe(orig.isPermaRemoved());
			if (liveBranch171.probe == 5) liveBranch171 = liveBranch171.observe(sender.hasPermission(permission));
			if (liveBranch171.probe == 6) liveBranch171 = liveBranch171.observe(Preset.editingMode(player2));
			if (liveBranch171.probe == 7) liveBranch171 = liveBranch171.observe(before.equals(target.savedBinds()));
			if (liveBranch171.accept()) return null;
			if (skipped < 0) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.failedToBindAll);
				return null;
			}
			for (int i = 0; i < skipped; i++) abilities.remove(rejected[i]);
			target.setAbilities(abilities);
			var liveBranch172 = BloodGate.CopyCommand_assignAbilities_branch5.observe(currentProfile(sender, target));
			if (liveBranch172.probe == 2) liveBranch172 = liveBranch172.observe(abilities.equals(target.savedBinds()));
			if (liveBranch172.accept()) return null;
			BendingBoardManager.updateAllSlots(player2);
			return skipped == 0;
		});
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch173 = BloodGate.CopyCommand_getTabCompletion_branch1.observe(visibleTo(sender));
		if (liveBranch173.probe == 2) liveBranch173 = liveBranch173.observe(args.size() >= 2);
		if (liveBranch173.probe == 3) liveBranch173 = liveBranch173.observe(args.size() >= 1);
		if (liveBranch173.probe == 4) liveBranch173 = liveBranch173.observe(sender.hasPermission("bending.command.copy.assign"));
		if (liveBranch173.accept()) {
			return new ArrayList<String>(); // Return nothing.
		}
		return getOnlinePlayerNames(sender);
	}

}
