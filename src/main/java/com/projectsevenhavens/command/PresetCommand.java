package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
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
	private static final String[] bindaliases = { "bind", "equip", "load", "b" };
	private static final String[] exportaliases = { "export", "e", "share" };
	private static final String[] importaliases = { "import", "i" };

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
		super("preset", "/b preset [save|load|remove|export] <name> | import <code> | list [player] [page]", ConfigManager.languageConfig.get().getString("Commands.Preset.Description"), new String[] { "preset", "presets", "pre", "set", "p" });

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
		List<String> args = new ArrayList<>(input);
		if (args.isEmpty()) args.add("list");
		else args.set(0, args.getFirst().toLowerCase(java.util.Locale.ROOT));
		if (!this.correctLength(sender, args.size(), 1, 3)) {
			return;
		} else if (sender instanceof Player player && Preset.editingMode(player) && !Arrays.asList(listaliases).contains(args.get(0))) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
			return;
		}

		Player target = null;

		boolean listing = Arrays.asList(listaliases).contains(args.getFirst());
		if (args.size() == 1 && !listing) {
			this.help(sender, false);
			return;
		}
		String name = args.size() >= 2 ? args.get(1) : null;

		if (listing) {
			if (!this.hasPermission(sender, "list")) return;
			boolean named = args.size() == 3 || name != null && !name.matches("[+-]?[0-9]+");
			if (named && !sender.getName().equalsIgnoreCase(name)) {
				if (!hasPermission(sender, "list.other")) return;
				target = Bukkit.getPlayerExact(name);
				if (target == null || target.hasMetadata("NPC") || sender instanceof Player viewer && !viewer.canSee(target)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
					return;
				}
			} else {
				if (!isPlayer(sender)) return;
				target = (Player) sender;
			}
			if (!Preset.ready(target)) return;
			final List<String> presetNames = Preset.orderedNames(target);
			int page = args.size() > (named ? 2 : 1) ? parseInt(args.getLast()) : 1;
			int pages = Math.max(1, (presetNames.size() + 7) / 8);
			if (page < 1 || page > pages) {
				sender.sendMessage(UiColors.NEGATIVE + (pages == 1 ? "Only page 1 is available." : "Choose a page between 1 and " + pages + "."));
				return;
			}
			// Server starters never enter the player's saved list, page count or quota.
			List<String> starters = !named && page == 1 ? availableStarters(target) : List.of();
			if (presetNames.size() == 1 && GeneralMethods.getMaxPresets(target) < 1 && !Preset.presetExists(target, Preset.OFFHAND_SWAP)) {
				if (!starters.isEmpty()) {
					showStarters(target, starters);
					return;
				}
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPresets);
				return;
			}

			var rows = this.getPage(presetNames, UiColors.TITLE + (named ? "Presets for " + target.getName() : "Presets"), page, false);
			ChatUtil.sendBrandingMessage(sender, rows.getFirst());
			sender.sendMessage(rows.get(1));
			ChatUtil.sectionBreak(sender);
			for (String s : rows.subList(2, rows.size())) {
				if (Preset.OFFHAND_SWAP.equalsIgnoreCase(s) && sender instanceof Player viewer) {
                    TextComponent row = new TextComponent(s + " ?");
                    row.setColor(UiColors.SETTING);
                    row.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder(
                            ConfigManager.languageConfig.get().getString("Commands.Preset.OffhandHint")).create()));
                    viewer.spigot().sendMessage(row);
                } else {
					sender.sendMessage(UiColors.TEXT + s);
				}
			}
			if (!starters.isEmpty()) {
				ChatUtil.sectionBreak(sender);
				showStarters(target, starters);
			}
		} else if (Arrays.asList(deletealiases).contains(args.get(0)) && this.hasPermission(sender, "delete")) { // bending preset delete name.
			if (args.size() >= 3) {
				if (!this.hasPermission(sender, "delete.other")) return;
				target = Bukkit.getPlayerExact(args.get(1));
				name = args.get(2);

				if (target == null) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
					return;
				}
			} else {
				if (!isPlayer(sender)) return;

				target = (Player) sender;
			}

			if (!Preset.ready(target)) return;
            if (Preset.OFFHAND_SWAP.equalsIgnoreCase(name)) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
                        .getString("Commands.Preset.OffhandReserved"));
                return;
            }

            if (!Preset.presetExists(target, name)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPresetName);
				return;
			}

			final Preset preset = Preset.getPreset(target, name);
			preset.delete().thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.deletePreset.replace("{name}", UiColors.TITLE + preset.getName() + UiColors.POSITIVE));
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.databaseError.replace("{name}", UiColors.TITLE + preset.getName() + UiColors.NEGATIVE));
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
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
				return;
			}
			if (!Preset.ready(target)) return;
			var profile = BendingPlayer.getBendingPlayer(target);
			if (profile == null || Preset.editingMode(target)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
				return;
			}
			if (profile.isPermaRemoved()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + (other ? this.bendingRemovedOther : this.bendingRemoved));
				return;
			}
			Preset preset = Preset.getPreset(target, name);
			if (!other) {
				external &= preset == null;
				if (external && !ConfigManager.STARTER_PRESETS.containsKey(name.toLowerCase(java.util.Locale.ROOT))
						&& !hasPermission(sender, "bind.external")) return;
			}
			if (!external && preset == null) {
				String missing = sender.hasPermission("bending.command.preset.bind.external")
						? this.noPresetNameExternal : this.noPresetName;
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + missing);
				return;
			}
			if (!external && !Preset.withinLimit(target, name)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.reachedMax);
				return;
			}
			boolean applied = external ? Preset.bindExternalPreset(target, name) : Preset.bindPreset(target, preset);
			if (!applied) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cannotEquip);
				return;
			}
			String shown = UiColors.TITLE + (external ? name : preset.getName()) + UiColors.POSITIVE;
			if (target != sender) {
				ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.boundOtherConfirm
						.replace("{target}", UiColors.TITLE + target.getName() + UiColors.POSITIVE).replace("{name}", shown));
			}
			ChatUtil.sendBrandingMessage(target, UiColors.POSITIVE + this.bound.replace("{name}", shown));
		} else if (Arrays.asList(createaliases).contains(args.get(0)) && this.hasPermission(sender, "create")) { // bending preset create name.
			if (!isPlayer(sender)) return;
			target = (Player) sender;
			BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(target);

			if (args.size() != 2) {
				help(sender, false);
				return;
			}
			if (bPlayer == null || !validName(name)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidName);
				return;
			}
			var abilities = bPlayer.savedBinds();
			if (!Preset.canSave(target, bPlayer, abilities)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
				return;
			}
			Preset existing = Preset.getPreset(target, name);
			if (existing != null && "save".equalsIgnoreCase(args.get(0))) {
				if (!Preset.withinLimit(target, name)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.reachedMax);
					return;
				}
				boolean saved = existing.replaceBindings(abilities);
				String message = saved ? ConfigManager.languageConfig.get().getString("Commands.Preset.Updated")
						: this.databaseError;
				ChatUtil.sendBrandingMessage(sender, UiColors.state(saved)
						+ message.replace("{name}", existing.getName()));
				return;
			}
			if (existing != null) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyExists);
				return;
			}
			if (Preset.orderedNames(target).size() >= GeneralMethods.getMaxPresets(target)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.reachedMax);
				return;
			}
			final Preset preset = new Preset(target.getUniqueId(), name, abilities);
			final String finalName = name;
			preset.save(target).thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.createdNewPreset.replace("{name}", UiColors.TITLE + finalName + UiColors.POSITIVE));
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.databaseError.replace("{name}", UiColors.TITLE + finalName + UiColors.NEGATIVE));
				}
			});
		} else if (Arrays.asList(exportaliases).contains(args.get(0)) && this.hasPermission(sender, "export")) { // bending preset export name.
			if (!isPlayer(sender)) return;
			Player player = (Player) sender;

			if (args.size() < 2) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.exportNotSpecified);
				return;
			}

			name = args.get(1);
			if (!Preset.presetExists(player, name)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPresetName);
				return;
			}

			Preset preset = Preset.getPreset(player, name);
			String exportCode = preset.exportToString();
			if (exportCode != null) {
				String message = this.exportSuccess
						.replace("{name}", UiColors.TITLE + name + UiColors.POSITIVE)
						.replace("{code}", UiColors.LINK + exportCode + UiColors.POSITIVE);
				ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message);
				TextComponent copyComponent = new TextComponent(this.exportCodeButton);
				copyComponent.setColor(UiColors.LINK);
				copyComponent.setClickEvent(new ClickEvent(
						ClickEvent.Action.COPY_TO_CLIPBOARD, exportCode));
				copyComponent.setHoverEvent(new HoverEvent(
						HoverEvent.Action.SHOW_TEXT,
						new ComponentBuilder(this.exportHoverCode.replace("{code}", exportCode)).color(UiColors.TITLE).create()));
				ChatUtil.sendBrandingMessage(sender, copyComponent);
				TextComponent copyImportComponent = new TextComponent(this.exportCommandButton);
				copyImportComponent.setColor(UiColors.LINK);
				copyImportComponent.setClickEvent(new ClickEvent(
						ClickEvent.Action.COPY_TO_CLIPBOARD, "/b preset import " + exportCode));
				copyImportComponent.setHoverEvent(new HoverEvent(
						HoverEvent.Action.SHOW_TEXT,
						new ComponentBuilder(this.exportHoverCommand).color(UiColors.TITLE).create()));
				ChatUtil.sendBrandingMessage(sender, copyImportComponent);
			} else {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.exportFailed);
			}
		}
		else if (Arrays.asList(importaliases).contains(args.get(0)) && this.hasPermission(sender, "import")) { // bending preset import key.
			if (!isPlayer(sender)) return;
			Player player = (Player) sender;

			if (args.size() < 2) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.importNotSpecified);
				return;
			}

			int limit = GeneralMethods.getMaxPresets(player);
			if (Preset.orderedNames(player).size() >= limit) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.reachedMax);
				return;
			}
			Preset importedPreset = Preset.importFromString(player, args.get(1));
			if (importedPreset == null) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.importFailed);
				return;
			}

			importedPreset.save(player).thenAccept(b -> {
				if (b) {
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.importSuccess
							.replace("{name}", UiColors.TITLE + importedPreset.getName() + UiColors.POSITIVE));
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.databaseError
							.replace("{name}", UiColors.TITLE + importedPreset.getName() + UiColors.NEGATIVE));
				}
			});
		} else {
			this.help(sender, false);
		}
	}

	private static List<String> availableStarters(Player player) {
		var profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || !player.hasPermission("bending.command.preset.bind")) return List.of();
		List<String> names = new ArrayList<>();
		for (String key : ConfigManager.STARTER_PRESETS.keySet()) {
			var slots = Preset.externalPresets.get(key);
			if (slots == null || Preset.presetExists(player, key)) continue;
			boolean available = true;
			for (String name : slots) {
				if (name.isBlank() || "null".equalsIgnoreCase(name)) continue;
				var move = CoreAbility.getAbility(name);
				if (!Preset.selectable(move) || !profile.canBindPreview(move)) {
					available = false;
					break;
				}
			}
			if (available) names.add(key);
		}
		names.sort(String::compareTo);
		return names;
	}

	private static void showStarters(Player player, List<String> names) {
		player.sendMessage(UiColors.TITLE + "Starter presets" + UiColors.DOT + UiColors.MUTED + "Hover to preview");
		var row = new TextComponent();
		for (int i = 0; i < names.size(); i++) {
			String name = names.get(i);
			var slots = Preset.externalPresets.get(name);
			var first = CoreAbility.getAbility(ConfigManager.STARTER_PRESETS.get(name).getFirst());
			var button = first == null ? UiColors.text(name, UiColors.LINK)
					: UiColors.text(first.getElement().withIcon(name), first.getElement().getColor());
			var preview = new ComponentBuilder(name).color(UiColors.TITLE);
			for (int slot = 0; slot < slots.size(); slot++) {
				String move = slots.get(slot);
				if (move.isBlank() || "null".equalsIgnoreCase(move)) continue;
				preview.append("\n" + (slot + 1) + "  ").color(UiColors.MUTED).append(move).color(UiColors.TEXT);
			}
			preview.append("\nClick, then press Enter to replace your binds.").color(UiColors.LINK);
			button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, preview.create()));
			button.setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/b preset load " + name));
			if (i % 2 == 1) row.addExtra(UiColors.DOT);
			row.addExtra(button);
			if (i % 2 == 1 || i == names.size() - 1) {
				player.spigot().sendMessage(row);
				row = new TextComponent();
			}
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
		} else if (Arrays.asList(listaliases).contains(args.getFirst().toLowerCase(java.util.Locale.ROOT))) {
			if (!sender.hasPermission("bending.command.preset.list")) return List.of();
			if (args.size() == 1 && sender.hasPermission("bending.command.preset.list.other")) {
				for (Player online : getOnlinePlayers(sender)) if (!online.hasMetadata("NPC")) l.add(online.getName());
			}
			if (args.size() == 1 || sender.hasPermission("bending.command.preset.list.other")) l.add("1");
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
			if ("bind".equals(permission)) {
				presetNames.addAll(availableStarters(player));
				if (sender.hasPermission("bending.command.preset.bind.external")) {
					for (String key : Preset.externalPresets.keySet()) {
						if (!ConfigManager.STARTER_PRESETS.containsKey(key) && !Preset.presetExists(player, key)) presetNames.add(key);
					}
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
