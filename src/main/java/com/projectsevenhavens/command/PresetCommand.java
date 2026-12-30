package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
import java.util.List;

/**
 * Executor for /b preset. Extends {@link BendingCommand}.
 */
public class PresetCommand extends BendingCommand {

	private static final List<String> SUGGESTIONS = List.of("create", "save", "delete", "remove", "bind", "load", "list", "import", "export");
	private static final List<String> PERMISSIONS = List.of("", "list", "delete", "bind", "create", "", "export", "import");

	public static final String INVALID_NAME = ".*[.,;:*'\"?=`<>+\\-\\[\\]{}^@!#$/\\\\%&()].*";

	/** Preserve legacy preset names and accept short, lowercase hyphenated names too. */
	public static boolean validName(String name) {
		return name != null && BloodRules.chat_preset_name(name.chars().toArray(), name.isBlank(),
				Preset.OFFHAND_SWAP.equalsIgnoreCase(name));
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
		if (!args.isEmpty()) args.set(0, args.getFirst().toLowerCase(java.util.Locale.ROOT));
		if (!correctLength(sender, args.size(), 0, 3)) return;
		boolean editing = sender instanceof Player player && Preset.editingMode(player);
		int[] offsets = new int[6];
		int verb = BloodRules.latch_preset(args.size(),
				args.isEmpty() ? new int[0] : args.getFirst().chars().toArray(),
				args.size() < 2 ? new int[0] : args.get(1).chars().toArray(), editing, offsets);
		if (verb == -1) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
			return;
		}
		if (verb == 0) {
			help(sender, false);
			return;
		}
		String name = offsets[0] < 0 ? null : args.get(offsets[0]);
		boolean named = offsets[1] >= 0;
		if (!this.hasPermission(sender, PERMISSIONS.get(offsets[3]))) {
			if (verb != 1) help(sender, false);
			return;
		}
		var liveBranch233 = BloodGate.PresetCommand_execute_branch1.observe(offsets[4] != 0);
		if (liveBranch233.probe == 2) liveBranch233 = liveBranch233.observe(isPlayer(sender));
		if (liveBranch233.accept()) return;
		int[] steps = new int[5];
		int action = BloodRules.bindsheet_actions(verb, named, verb == 1 && named && sender.getName().equalsIgnoreCase(name),
				Preset.OFFHAND_SWAP.equalsIgnoreCase(name), steps);
		Player subject = sender instanceof Player player ? player : null;
		int[] assignment = new int[3];
		for (int step : steps) {
			if (step == 0) break;
			switch (step) {
				case BloodRules.BINDSHEET_OP_PLAYER -> {
					if (!isPlayer(sender)) return;
				}
				case BloodRules.BINDSHEET_OP_LIST_OTHER -> {
					if (!hasPermission(sender, "list.other")) return;
				}
				case BloodRules.BINDSHEET_OP_DELETE_OTHER -> {
					if (!hasPermission(sender, "delete.other")) return;
				}
				case BloodRules.BINDSHEET_OP_LOOKUP -> subject = Bukkit.getPlayerExact(args.get(offsets[1]));
				case BloodRules.BINDSHEET_OP_VISIBLE, BloodRules.BINDSHEET_OP_FOUND, BloodRules.BINDSHEET_OP_ONLINE -> {
					if (subject == null || (step == BloodRules.BINDSHEET_OP_VISIBLE && (subject.hasMetadata("NPC")
							|| sender instanceof Player viewer && !viewer.canSee(subject)))
							|| (step == BloodRules.BINDSHEET_OP_ONLINE && !subject.isOnline())) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
						return;
					}
				}
				case BloodRules.BINDSHEET_OP_EXTERNAL -> {
					boolean exists = Preset.externalPresetExists(name);
					boolean delegated = named && (sender.hasPermission("bending.command.preset.bind.external.other")
							|| sender.hasPermission("bending.command.preset.bind.external.assign"));
					var liveBranch234 = BloodGate.PresetCommand_execute_branch2.observe(BloodRules.bindsheet_assignment(named, exists, delegated, assignment));
					if (liveBranch234.probe == 2) liveBranch234 = liveBranch234.observe(hasPermission(sender, "bind.assign"));
					if (liveBranch234.accept()) return;
				}
				case BloodRules.BINDSHEET_OP_READY -> {
					if (!Preset.ready(subject)) return;
				}
				case BloodRules.BINDSHEET_OP_RESERVED -> {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
							.getString("Commands.Preset.OffhandReserved"));
					return;
				}
				case BloodRules.BINDSHEET_OP_SAVED -> {
					if (!Preset.presetExists(subject, name)) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPresetName);
						return;
					}
				}
			}
		}

		final Player target = subject;
		if (action == 1) {
			final List<String> presetNames = Preset.orderedNames(target);
			int page = offsets[2] < 0 ? 1 : parseInt(args.get(offsets[2]));
			int[] window = new int[6];
			if (!BloodRules.bindsheet_page(presetNames.size(), page, named, window)) {
				int pages = window[1];
				sender.sendMessage(UiColors.NEGATIVE + (pages == 1 ? "Only page 1 is available." : "Choose a page between 1 and " + pages + "."));
				return;
			}
			// Server starters never enter the player's saved list, page count or quota.
			List<String> starters = window[4] != 0 ? availableStarters(target) : List.of();
			int quota = window[5] != 0 ? GeneralMethods.getMaxPresets(target) : 1;
			int view = BloodRules.choices_list(presetNames.size(), quota,
					quota < 1 && Preset.presetExists(target, Preset.OFFHAND_SWAP), !starters.isEmpty());
			if (view != 0) {
				if (view == 1) showStarters(target, starters);
				else ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPresets);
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
		} else if (action == 2) {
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
		} else if (action == 3) {
			var profile = BendingPlayer.getBendingPlayer(target);
			boolean locked = profile == null || Preset.editingMode(target);
			boolean revoked = !locked && profile.isPermaRemoved();
			Preset preset = locked || revoked ? null : Preset.getPreset(target, name);
			int source = BloodRules.choices_equip(locked, revoked, named, preset != null, assignment[0] != 0,
					!locked && !revoked && assignment[1] != 0 && preset == null
							&& ConfigManager.STARTER_PRESETS.containsKey(name.toLowerCase(java.util.Locale.ROOT)),
					preset != null && assignment[2] != 0 && Preset.withinLimit(target, name));
			if (source < 0) {
				String denial = switch (source) {
					case -1 -> this.cantEditBinds;
					case -2 -> this.bendingRemovedOther;
					case -3 -> this.bendingRemoved;
					default -> this.reachedMax;
				};
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + denial);
				return;
			}
			var liveBranch235 = BloodGate.PresetCommand_execute_branch3.observe(source == 3);
			if (liveBranch235.probe == 2) liveBranch235 = liveBranch235.observe(hasPermission(sender, "bind.external"));
			if (liveBranch235.accept()) return;
			boolean external = source >= 2;
			if (source == 0) {
				String missing = sender.hasPermission("bending.command.preset.bind.external")
						? this.noPresetNameExternal : this.noPresetName;
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + missing);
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
		} else if (action == 4) { // create or replace
			BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(target);

			if (offsets[5] != 0) {
				help(sender, false);
				return;
			}
			var liveBranch236 = BloodGate.PresetCommand_execute_branch4.observe(bPlayer == null);
			if (liveBranch236.probe == 2) liveBranch236 = liveBranch236.observe(validName(name));
			if (liveBranch236.accept()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidName);
				return;
			}
			var abilities = bPlayer.savedBinds();
			if (!Preset.canSave(target, bPlayer, abilities)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
				return;
			}
			Preset existing = Preset.getPreset(target, name);
			boolean within = existing != null && verb == 5 && Preset.withinLimit(target, name);
			int store = BloodRules.choices_store(verb, existing != null, within,
					existing == null ? Preset.orderedNames(target).size() : 0,
					existing == null ? GeneralMethods.getMaxPresets(target) : 0);
			if (store == 1) {
				boolean saved = existing.replaceBindings(abilities);
				String message = saved ? ConfigManager.languageConfig.get().getString("Commands.Preset.Updated")
						: this.databaseError;
				ChatUtil.sendBrandingMessage(sender, UiColors.state(saved)
						+ message.replace("{name}", existing.getName()));
				return;
			}
			if (store == 2) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyExists);
				return;
			}
			if (store == 3) {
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
		} else if (action == 6) {
			Preset preset = Preset.getPreset(target, name);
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
		} else if (action == 7) {
			Player player = target;

			int limit = GeneralMethods.getMaxPresets(player);
			if (BloodRules.choices_store(verb, false, false, Preset.orderedNames(player).size(), limit) == 3) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.reachedMax);
				return;
			}
			Preset importedPreset = Preset.importFromString(player, name);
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
		var liveBranch237 = BloodGate.PresetCommand_availableStarters_branch1.observe(profile == null);
		if (liveBranch237.probe == 2) liveBranch237 = liveBranch237.observe(player.hasPermission("bending.command.preset.bind"));
		if (liveBranch237.accept()) return List.of();
		var keys = new ArrayList<>(ConfigManager.STARTER_PRESETS.keySet());
		var chars = new StringBuilder();
		int[] offsets = new int[keys.size() + 1];
		int[] observed = new int[keys.size()];
		for (int i = 0; i < keys.size(); i++) {
			String key = keys.get(i);
			chars.append(key);
			offsets[i + 1] = chars.length();
			var slots = Preset.externalPresets.get(key);
			if (slots == null) continue;
			if (Preset.presetExists(player, key)) {
				observed[i] = 1;
				continue;
			}
			observed[i] = 4;
			for (String name : slots) {
				if (name.isBlank() || "null".equalsIgnoreCase(name)) continue;
				var move = CoreAbility.getAbility(name);
				if (!Preset.selectable(move)) {
					observed[i] = 2;
					break;
				}
				if (!profile.canBindPreview(move)) {
					observed[i] = 3;
					break;
				}
			}
		}
		int[] order = new int[keys.size()];
		int count = BloodRules.bindsheet_starters(chars.chars().toArray(), offsets, observed, order);
		List<String> names = new ArrayList<>(count);
		for (int i = 0; i < count; i++) names.add(keys.get(order[i]));
		return names;
	}

	private static void showStarters(Player player, List<String> names) {
		player.sendMessage(UiColors.TITLE + "Starter presets" + UiColors.DOT + UiColors.MUTED + "Hover to preview");
		int[] rows = new int[names.size()];
		BloodRules.latch_rows(rows);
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
			if (rows[i] == 2) row.addExtra(UiColors.DOT);
			row.addExtra(button);
			if (rows[i] != 0) {
				player.spigot().sendMessage(row);
				row = new TextComponent();
			}
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch238 = BloodGate.PresetCommand_getTabCompletion_branch1.observe(args.size() >= 3);
		if (liveBranch238.probe == 2) liveBranch238 = liveBranch238.observe(sender instanceof Player);
		if (liveBranch238.accept()) {
			return new ArrayList<>();
		}
		final List<String> l = new ArrayList<>();
		int[] flags = new int[2];
		int verbId = BloodRules.latch_preset_tab(args.size(), args.isEmpty() ? new int[0]
				: args.getFirst().toLowerCase(java.util.Locale.ROOT).chars().toArray(), flags);
		if (verbId == 0 || verbId == 1) {
			int[] permissions = new int[6];
			if (verbId == 0) {
				int index = 0;
				for (String key : List.of("create", "delete", "bind", "list", "import", "export")) {
					permissions[index++] = sender.hasPermission("bending.command.preset." + key) ? 1 : 0;
				}
			} else {
				if (!sender.hasPermission("bending.command.preset.list")) return List.of();
				permissions[0] = sender.hasPermission("bending.command.preset.list.other") ? 1 : 0;
			}
			int[] options = new int[9];
			int count = BloodRules.bindsheet_suggestions(verbId, args.size(), permissions, options);
			for (int i = 0; i < count; i++) {
				switch (options[i]) {
					case 9 -> {
						for (Player online : getOnlinePlayers(sender)) if (!online.hasMetadata("NPC")) l.add(online.getName());
					}
					case 10 -> l.add("1");
					default -> l.add(SUGGESTIONS.get(options[i]));
				}
			}
			return l;
		} else if (verbId > 1) {
			if (!sender.hasPermission("bending.command.preset." + PERMISSIONS.get(verbId))) return List.of();
			Player player = (Player) sender;
			List<String> presetNames = Preset.orderedNames(player);
			var liveBranch239 = BloodGate.PresetCommand_getTabCompletion_branch2.observe(flags[0] != 0);
			if (liveBranch239.probe == 2) liveBranch239 = liveBranch239.observe(Preset.presetExists(player, Preset.OFFHAND_SWAP));
			if (liveBranch239.accept()) {
				presetNames.remove(Preset.OFFHAND_SWAP);
			}
			if (flags[1] != 0) {
				presetNames.addAll(availableStarters(player));
				if (sender.hasPermission("bending.command.preset.bind.external")) {
					for (String key : Preset.externalPresets.keySet()) {
						var liveBranch240 = BloodGate.PresetCommand_getTabCompletion_branch3.observe(ConfigManager.STARTER_PRESETS.containsKey(key));
						if (liveBranch240.probe == 2) liveBranch240 = liveBranch240.observe(Preset.presetExists(player, key));
						if (liveBranch240.accept()) presetNames.add(key);
					}
				}
			}
			return presetNames;
		}
		return l;
	}

	private int parseInt(String string) {
		return BloodRules.latch_page(string == null ? new int[0] : string.chars()
				.map(ch -> ch == '+' ? 10 : ch == '-' ? 11 : Character.digit(ch, 10)).toArray());
	}
}
