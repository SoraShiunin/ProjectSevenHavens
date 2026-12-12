package com.projectsevenhavens.command;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Executor for /b preset. Extends {@link BendingCommand}.
 */
public class PresetCommand extends BendingCommand {

	private static final String[] createaliases = { "create", "c", "save" };
	private static final String[] deletealiases = { "delete", "remove", "d", "del" };
	private static final String[] listaliases = { "list", "l" };
	private static final String[] bindaliases = { "bind", "equip", "b" };
	private static final String[] exportaliases = { "export", "e", "share" };
	private static final String[] importaliases = { "import", "i", "load" };

	public static final String INVALID_NAME = ".*[.,;:*'\"?=`<>+\\-\\[\\]{}^@!#$/\\\\%&()].*";

	/** Preserve legacy preset names and accept short, lowercase hyphenated names too. */
	public static boolean validName(String name) {
		return name != null && !name.isBlank() && name.length() <= 255
				&& !name.chars().anyMatch(Character::isISOControl) && !Preset.OFFHAND_SWAP.equalsIgnoreCase(name)
				&& (!name.matches(INVALID_NAME) || name.matches("[a-z0-9_][a-z0-9_-]{0,31}"));
	}

	private final String noPresets;
	private final String noPresetName;
	private final String deletePreset;
	private final String noPresetNameExternal;
	private final String bendingRemoved;
	private final String bound;
	private final String cannotEquip;
	private final String databaseError;
	private final String bendingRemovedOther;
	private final String boundOtherConfirm;
	private final String reachedMax;
	private final String alreadyExists;
	private final String createdNewPreset;
	private final String cantEditBinds;
	private final String playerNotFound;
	private final String invalidName;
	private final String exportFailed;
	private final String exportSuccess;
	private final String importSuccess;
	private final String importFailed;
	private final String exportHoverCode;
	private final String exportHoverCommand;
	private final String exportCommandButton;
	private final String exportCodeButton;
	private final String exportNotSpecified;
	private final String importNotSpecified;

	public PresetCommand() {
		super("preset", "/b preset [save|load|remove|bind|create|delete|list|export|import] [Preset]", ConfigManager.languageConfig.get().getString("Commands.Preset.Description"), new String[] { "preset", "presets", "pre", "set", "p" });

		this.noPresets = ConfigManager.languageConfig.get().getString("Commands.Preset.NoPresets");
		this.noPresetName = ConfigManager.languageConfig.get().getString("Commands.Preset.NoPresetName");
		this.deletePreset = ConfigManager.languageConfig.get().getString("Commands.Preset.Delete");
		this.noPresetNameExternal = ConfigManager.languageConfig.get().getString("Commands.Preset.External.NoPresetName");
		this.bendingRemoved = ConfigManager.languageConfig.get().getString("Commands.Preset.BendingPermanentlyRemoved");
		this.bound = ConfigManager.languageConfig.get().getString("Commands.Preset.SuccesfullyBound");
		this.cannotEquip = ConfigManager.languageConfig.get().getString("Commands.Preset.CannotEquip", "Unable to equip the whole preset. Check each bind and try again.");
		this.databaseError = ConfigManager.languageConfig.get().getString("Commands.Preset.DatabaseError");
		this.bendingRemovedOther = ConfigManager.languageConfig.get().getString("Commands.Preset.Other.BendingPermanentlyRemoved");
		this.boundOtherConfirm = ConfigManager.languageConfig.get().getString("Commands.Preset.Other.SuccesfullyBoundConfirm");
		this.reachedMax = ConfigManager.languageConfig.get().getString("Commands.Preset.MaxPresets");
		this.alreadyExists = ConfigManager.languageConfig.get().getString("Commands.Preset.AlreadyExists");
		this.createdNewPreset = ConfigManager.languageConfig.get().getString("Commands.Preset.Created");
		this.cantEditBinds = ConfigManager.languageConfig.get().getString("Commands.Preset.CantEditBinds");
		this.playerNotFound = ConfigManager.languageConfig.get().getString("Commands.Preset.PlayerNotFound");
		this.invalidName = ConfigManager.languageConfig.get().getString("Commands.Preset.InvalidName");
		this.exportSuccess = ConfigManager.languageConfig.get().getString("Commands.Preset.ExportSuccess");
		this.exportFailed = ConfigManager.languageConfig.get().getString("Commands.Preset.ExportFailed");
		this.importSuccess = ConfigManager.languageConfig.get().getString("Commands.Preset.ImportSuccess");
		this.importFailed = ConfigManager.languageConfig.get().getString("Commands.Preset.ImportFailed");
		this.exportHoverCode = ConfigManager.languageConfig.get().getString("Commands.Preset.HoverCode");
		this.exportHoverCommand = ConfigManager.languageConfig.get().getString("Commands.Preset.HoverCommand");
		this.exportCommandButton = ConfigManager.languageConfig.get().getString("Commands.Preset.ExportCommandButton");
		this.exportCodeButton = ConfigManager.languageConfig.get().getString("Commands.Preset.ExportCodeButton");
		this.exportNotSpecified = ConfigManager.languageConfig.get().getString("Commands.Preset.ExportNotSpecified");
		this.importNotSpecified = ConfigManager.languageConfig.get().getString("Commands.Preset.ImportNotSpecified");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> input) {
        if (sender instanceof Player active && !Preset.ready(active)) return;
        final List<String> args;
        if (input.size() == 2 && "load".equalsIgnoreCase(input.get(0)) && sender instanceof Player player
                && (Preset.presetExists(player, input.get(1)) || Preset.externalPresetExists(input.get(1)))) {
            args = List.of("bind", input.get(1));
        } else {
            List<String> parameters = new ArrayList<>(input);
			if (parameters.isEmpty()) parameters.add("list");
			else parameters.set(0, parameters.getFirst().toLowerCase(java.util.Locale.ROOT));
			args = parameters;
        }
		if (!this.correctLength(sender, args.size(), 1, 3)) {
			return;
		} else if (sender instanceof Player player && Preset.editingMode(player) && !Arrays.asList(listaliases).contains(args.get(0))) {
			ChatUtil.sendBrandingMessage(sender, this.cantEditBinds);
			return;
		}

		Player target = null;

		int page = 1;
		String name = null;
		if (args.size() == 1 && !Arrays.asList(listaliases).contains(args.get(0))) {
			this.help(sender, false);
			return;
		} else if (args.size() >= 2) {
			if (Arrays.asList(listaliases).contains(args.get(0))) {
				if (args.size() == 3) {
					target = Bukkit.getPlayerExact(args.get(1));
					if (target == null) {
						ChatUtil.sendBrandingMessage(sender, this.playerNotFound);
						return;
					}
					page = parseInt(args.get(2));
				} else {
					page = parseInt(args.get(1));
				}

			} else {
				name = args.get(1);
			}
		}

		// bending preset list.
		if (Arrays.asList(listaliases).contains(args.get(0)) && this.hasPermission(sender, "list")) {
			boolean firstMessage = true;

			if (target == null) {
				if (!isPlayer(sender)) return;

				target = (Player) sender;
			}

			if (!Preset.ready(target)) return;
			final List<String> presetNames = Preset.orderedNames(target);
			if (presetNames.size() == 1 && GeneralMethods.getMaxPresets(target) < 1 && !Preset.presetExists(target, Preset.OFFHAND_SWAP)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPresets);
				return;
			}

			for (final String s : this.getPage(presetNames, ChatColor.GOLD + "Presets: ", page, false)) {
				if (firstMessage) {
					ChatUtil.sendBrandingMessage(sender, s);
					firstMessage = false;
				} else if (Preset.OFFHAND_SWAP.equalsIgnoreCase(s) && sender instanceof Player viewer) {
                    TextComponent row = new TextComponent(s + " ?");
                    row.setColor(net.md_5.bungee.api.ChatColor.YELLOW);
                    row.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder(
                            ConfigManager.languageConfig.get().getString("Commands.Preset.OffhandHint")).create()));
                    viewer.spigot().sendMessage(row);
                } else {
					sender.sendMessage(ChatColor.YELLOW + s);
				}
			}
		} else if (Arrays.asList(deletealiases).contains(args.get(0)) && this.hasPermission(sender, "delete")) { // bending preset delete name.
			if (args.size() >= 3) {
				if (!this.hasPermission(sender, "delete.other")) return;
				target = Bukkit.getPlayerExact(args.get(1));
				name = args.get(2);

				if (target == null) {
					ChatUtil.sendBrandingMessage(sender, this.playerNotFound);
					return;
				}
			} else {
				if (!isPlayer(sender)) return;

				target = (Player) sender;
			}

			if (!Preset.ready(target)) return;
            if (Preset.OFFHAND_SWAP.equalsIgnoreCase(name)) {
                ChatUtil.sendBrandingMessage(sender, ChatColor.RED + ConfigManager.languageConfig.get()
                        .getString("Commands.Preset.OffhandReserved"));
                return;
            }

            if (!Preset.presetExists(target, name)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPresetName);
				return;
			}

			final Preset preset = Preset.getPreset(target, name);
			preset.delete().thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.GREEN + this.deletePreset.replace("{name}", ChatColor.YELLOW + preset.getName() + ChatColor.GREEN));
				} else {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.databaseError.replace("{name}", ChatColor.YELLOW + preset.getName() + ChatColor.RED));
				}
			}).exceptionally(e -> {
				e.printStackTrace();
				return null;
			});
		} else if (Arrays.asList(bindaliases).contains(args.get(0)) && this.hasPermission(sender, "bind")) {
			boolean other = args.size() == 3;
			if (!other && !isPlayer(sender)) return;
			target = other ? Bukkit.getPlayerExact(args.get(2)) : (Player) sender;
			boolean external = Preset.externalPresetExists(name);
			if (other) {
				external &= sender.hasPermission("bending.command.preset.bind.external.other")
						|| sender.hasPermission("bending.command.preset.bind.external.assign");
				if (!external && !this.hasPermission(sender, "bind.assign")) return;
			}
			if (target == null || !target.isOnline()) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerNotFound);
				return;
			}
			if (!Preset.ready(target)) return;
			var profile = BendingPlayer.getBendingPlayer(target);
			if (profile == null || Preset.editingMode(target)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.cantEditBinds);
				return;
			}
			if (profile.isPermaRemoved()) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + (other ? this.bendingRemovedOther : this.bendingRemoved));
				return;
			}
			Preset preset = Preset.getPreset(target, name);
			if (!other) {
				external &= preset == null;
				if (external && !hasPermission(sender, "bind.external")) return;
			}
			if (!external && preset == null) {
				String missing = sender.hasPermission("bending.command.preset.bind.external")
						? this.noPresetNameExternal : this.noPresetName;
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + missing);
				return;
			}
			if (!external && !Preset.withinLimit(target, name)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.reachedMax);
				return;
			}
			boolean applied = external ? Preset.bindExternalPreset(target, name) : Preset.bindPreset(target, preset);
			if (!applied) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.cannotEquip);
				return;
			}
			String shown = ChatColor.YELLOW + (external ? name : preset.getName()) + ChatColor.GREEN;
			if (target != sender) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.GREEN + this.boundOtherConfirm
						.replace("{target}", ChatColor.YELLOW + target.getName() + ChatColor.GREEN).replace("{name}", shown));
			}
			ChatUtil.sendBrandingMessage(target, ChatColor.GREEN + this.bound.replace("{name}", shown));
		} else if (Arrays.asList(createaliases).contains(args.get(0)) && this.hasPermission(sender, "create")) { // bending preset create name.
			if (!isPlayer(sender)) return;
			target = (Player) sender;
			BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(target);

			if (args.size() != 2) {
				help(sender, false);
				return;
			}
			if (bPlayer == null || !validName(name)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.invalidName);
				return;
			}
			var abilities = bPlayer.savedBinds();
			if (!Preset.canSave(target, bPlayer, abilities)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.cantEditBinds);
				return;
			}
			Preset existing = Preset.getPreset(target, name);
			if (existing != null && "save".equalsIgnoreCase(args.get(0))) {
				if (!Preset.withinLimit(target, name)) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.reachedMax);
					return;
				}
				boolean saved = existing.replaceBindings(abilities);
				String message = saved ? ConfigManager.languageConfig.get().getString("Commands.Preset.Updated")
						: this.databaseError;
				ChatUtil.sendBrandingMessage(sender, (saved ? ChatColor.GREEN : ChatColor.RED)
						+ message.replace("{name}", existing.getName()));
				return;
			}
			if (existing != null) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.alreadyExists);
				return;
			}
			if (Preset.orderedNames(target).size() >= GeneralMethods.getMaxPresets(target)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.reachedMax);
				return;
			}
			final Preset preset = new Preset(target.getUniqueId(), name, abilities);
			final String finalName = name;
			preset.save(target).thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.GREEN + this.createdNewPreset.replace("{name}", ChatColor.YELLOW + finalName + ChatColor.GREEN));
				} else {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.databaseError.replace("{name}", ChatColor.YELLOW + finalName + ChatColor.RED));
				}
			});
		} else if (Arrays.asList(exportaliases).contains(args.get(0)) && this.hasPermission(sender, "export")) { // bending preset export name.
			if (!isPlayer(sender)) return;
			Player player = (Player) sender;

			if (args.size() < 2) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.exportNotSpecified);
				return;
			}

			name = args.get(1);
			if (!Preset.presetExists(player, name)) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPresetName);
				return;
			}

			Preset preset = Preset.getPreset(player, name);
			String exportCode = preset.exportToString();
			if (exportCode != null) {
				String message = this.exportSuccess
						.replace("{name}", ChatColor.YELLOW + name + ChatColor.GREEN)
						.replace("{code}", ChatColor.AQUA + exportCode + ChatColor.GREEN);
				ChatUtil.sendBrandingMessage(sender, ChatColor.GREEN + message);
				TextComponent copyComponent = new TextComponent(this.exportCodeButton);
				copyComponent.setColor(ChatColor.AQUA.asBungee());
				copyComponent.setClickEvent(new ClickEvent(
						ClickEvent.Action.COPY_TO_CLIPBOARD, exportCode));
				copyComponent.setHoverEvent(new HoverEvent(
						HoverEvent.Action.SHOW_TEXT,
						new ComponentBuilder(this.exportHoverCode.replace("{code}", exportCode)).color(ChatColor.YELLOW.asBungee()).create()));
				ChatUtil.sendBrandingMessage(sender, copyComponent);
				TextComponent copyImportComponent = new TextComponent(this.exportCommandButton);
				copyImportComponent.setColor(ChatColor.AQUA.asBungee());
				copyImportComponent.setClickEvent(new ClickEvent(
						ClickEvent.Action.COPY_TO_CLIPBOARD, "/b preset import " + exportCode));
				copyImportComponent.setHoverEvent(new HoverEvent(
						HoverEvent.Action.SHOW_TEXT,
						new ComponentBuilder(this.exportHoverCommand).color(ChatColor.YELLOW.asBungee()).create()));
				ChatUtil.sendBrandingMessage(sender, copyImportComponent);
			} else {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.exportFailed);
			}
		}
		else if (Arrays.asList(importaliases).contains(args.get(0)) && this.hasPermission(sender, "import")) { // bending preset import key.
			if (!isPlayer(sender)) return;
			Player player = (Player) sender;

			if (args.size() < 2) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.importNotSpecified);
				return;
			}

			int limit = GeneralMethods.getMaxPresets(player);
			if (Preset.orderedNames(player).size() >= limit) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.reachedMax);
				return;
			}
			Preset importedPreset = Preset.importFromString(player, args.get(1));
			if (importedPreset == null) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.importFailed);
				return;
			}

			importedPreset.save(player).thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.GREEN + this.importSuccess
							.replace("{name}", ChatColor.YELLOW + importedPreset.getName() + ChatColor.GREEN));
				} else {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.databaseError
							.replace("{name}", ChatColor.YELLOW + importedPreset.getName() + ChatColor.RED));
				}
			});
		} else {
			this.help(sender, false);
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 3 || !(sender instanceof Player)) {
			return new ArrayList<>();
		}
		final List<String> l = new ArrayList<>();
		if (args.size() == 0) {
			if (sender.hasPermission("bending.command.preset.create")) l.addAll(List.of("create", "save"));
			if (sender.hasPermission("bending.command.preset.delete")) l.addAll(List.of("delete", "remove"));
			if (sender.hasPermission("bending.command.preset.bind")) l.addAll(List.of("bind", "load"));
			for (String verb : List.of("list", "import", "export")) if (sender.hasPermission("bending.command.preset." + verb)) l.add(verb);
			return l;
		} else if (args.size() == 1) {
			String action = args.getFirst().toLowerCase(java.util.Locale.ROOT);
			String permission = switch (action) {
				case "delete", "remove", "d", "del" -> "delete";
				case "save" -> "create";
				case "bind", "equip", "load", "b" -> "bind";
				case "e", "export", "share" -> "export";
				default -> null;
			};
			if (permission == null || !sender.hasPermission("bending.command.preset." + permission)) return List.of();
			Player player = (Player) sender;
			List<String> presetNames = Preset.orderedNames(player);
			if ("delete".equals(permission) || "create".equals(permission) || !Preset.presetExists(player, Preset.OFFHAND_SWAP)) {
				presetNames.remove(Preset.OFFHAND_SWAP);
			}
			//Add external presets if they are binding
			if (sender.hasPermission("bending.command.preset.bind.external")
					&& "bind".equals(permission)) {
				if (Preset.externalPresets.keySet().size() > 0) {
					presetNames.addAll(Preset.externalPresets.keySet());
				}
			}
			return presetNames;
		}
		return l;
	}

	private int parseInt(String string) {
		try {
			return Integer.parseInt(string);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
