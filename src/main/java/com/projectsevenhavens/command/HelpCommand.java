package com.projectsevenhavens.command;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Executor for /b help. Extends {@link BendingCommand}.
 */
public class HelpCommand extends BendingCommand {
	private final String properUsage;
	private final String invalidTopic;
	private final String usage;
	private final String slotFormat;
	private final String bindStart;
	private final String bindSeperator;
	private final String bindEnd;
	private final String hoverBind;
	private final boolean enableQuickBind;

	public HelpCommand() {
		super("help", "/b help <Page/Topic>", ConfigManager.languageConfig.get().getString("Commands.Help.Description"), new String[] { "help", "h" });
		this.properUsage = ConfigManager.languageConfig.get().getString("Commands.Help.ProperUsage");
		this.invalidTopic = ConfigManager.languageConfig.get().getString("Commands.Help.InvalidTopic");
		this.usage = ConfigManager.languageConfig.get().getString("Commands.Help.Usage");
		this.slotFormat = ConfigManager.languageConfig.get().getString("Commands.Help.SlotFormat");
		this.bindStart = ConfigManager.languageConfig.get().getString("Commands.Help.BindStart");
		this.bindSeperator = ConfigManager.languageConfig.get().getString("Commands.Help.BindSeparator");
		this.bindEnd = ConfigManager.languageConfig.get().getString("Commands.Help.BindEnd");
		this.hoverBind = ConfigManager.languageConfig.get().getString("Commands.Help.HoverBind");
		this.enableQuickBind = ConfigManager.languageConfig.get().getBoolean("Commands.Help.EnableQuickBind");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
        if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 1)) return;
        if (args.isEmpty()) {
            if (sender instanceof Player) showMenu(sender);
            else showCommands(sender, 1);
            return;
        }

        final String arg = args.getFirst().toLowerCase(java.util.Locale.ROOT);
        CoreAbility topic = CoreAbility.getAbility(arg);
        boolean abilityTopic = topic != null && topic.isEnabled() && (!topic.isHiddenAbility() || topic instanceof PassiveAbility);
        if (arg.matches("[0-9]+")) {
            try { showCommands(sender, Integer.parseInt(arg)); }
            catch (NumberFormatException badPage) { help(sender, false); }
		} else if (instances.containsKey(arg) && !abilityTopic) {// bending help command.
			if (instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
            else ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPermissionMessage);
		} else if (Arrays.asList(Commands.comboaliases).contains(arg)) { // bending help elementcombo.
			sender.sendMessage(ChatColor.GOLD + this.properUsage.replace("{command1}", ChatColor.RED + "/b display " + arg + ChatColor.GOLD).replace("{command2}", ChatColor.RED + "/b help <Combo Name>" + ChatColor.GOLD));
		} else if (Arrays.asList(Commands.passivealiases).contains(arg)) { // bending help elementpassive.
			sender.sendMessage(ChatColor.GOLD + this.properUsage.replace("{command1}", ChatColor.RED + "/b display " + arg + ChatColor.GOLD).replace("{command2}", ChatColor.RED + "/b help <Passive Name>" + ChatColor.RED));
		} else if (abilityTopic && !(topic instanceof ComboAbility)) { // bending help ability.
            // Extraction, for example, has both an ability and a privileged command.
            if (instances.containsKey(arg) && instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
			final CoreAbility ability = topic;
			final ChatColor color = ability.getElement().getColor();
			final boolean isAddonAbility = externalAddon(ability);
			final boolean isPassiveAbility = ability instanceof PassiveAbility;
			
			
			sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + (isAddonAbility ? (isPassiveAbility ? " (Addon Passive)" : " (Addon)") : (isPassiveAbility ? " (Passive)" : "")));
			String description = ability.getDescription();
			if (description != null && !description.isBlank()) sender.sendMessage(color + description);
			
			if (ability.getInstructions() != null && !ability.getInstructions().isBlank()) {
				sender.sendMessage(ChatColor.WHITE + this.usage + ability.getInstructions());
			}
            BendingPlayer profile = sender instanceof Player viewer ? ChatUtil.viewerProfile(viewer) : null;
            for (String line : AbilityModeHelp.lines(sender, ability, profile)) sender.sendMessage(line);
			
			if (!isPassiveAbility && sender instanceof Player player && this.enableQuickBind
                    && player.hasPermission("bending.command.bind") && profile != null
                    && !Preset.editingMode(profile.getPlayer())
                    && player.hasPermission("bending.ability." + ability.getName()) && profile.canBindPreview(ability)) {
                var selected = new net.md_5.bungee.api.chat.TextComponent("Bind to your selected slot");
                selected.setColor(color);
                selected.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName()));
                sender.spigot().sendMessage(selected);
				final ComponentBuilder bindShortcut = new ComponentBuilder();
				bindShortcut.appendLegacy(ChatUtil.color(this.bindStart));
				bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);

				for (int i = 1; i <= 9; i++) {
					if (i > 1) {
						bindShortcut.appendLegacy(ChatUtil.color(this.bindSeperator));
						bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
					}
					
					bindShortcut.appendLegacy(ChatUtil.color(this.slotFormat.replace("{slot}", String.valueOf(i)).replace("{element_color}", color.toString())));
					bindShortcut.event(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(new ComponentBuilder().appendLegacy( ChatColor.WHITE + this.hoverBind.replace("{ability}", color + ability.getName() + ChatColor.WHITE).replace("{slot}", color + String.valueOf(i) + ChatColor.WHITE)).create())));
					bindShortcut.event(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName() + " " + i));
					bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
				}

				bindShortcut.appendLegacy(ChatUtil.color(this.bindEnd));
				sender.spigot().sendMessage(bindShortcut.create());
			}
			
			if (isAddonAbility) {
				final AddonAbility addonAbility = (AddonAbility) ability;
				sender.sendMessage(color + "- Version: " + ChatColor.WHITE + addonAbility.getVersion());
			}
            browse(sender, ability.getElement());
		} else if (Arrays.asList(Commands.airaliases).contains(arg)) {
			showElement(sender, Element.AIR);
		} else if (Arrays.asList(Commands.wateraliases).contains(arg)) {
			showElement(sender, Element.WATER);
		} else if (Arrays.asList(Commands.earthaliases).contains(arg)) {
			showElement(sender, Element.EARTH);
		} else if (Arrays.asList(Commands.firealiases).contains(arg)) {
			showElement(sender, Element.FIRE);
		} else if (Arrays.asList(Commands.chialiases).contains(arg)) {
			showElement(sender, Element.CHI);
		} else if (Arrays.asList(Commands.avataraliases).contains(arg)) {
			showElement(sender, Element.AVATAR);
        } else if (arg.equals("global")) {
            showElement(sender, Element.GLOBAL);
		} else if (Element.getElement(arg) != null) {
			showElement(sender, Element.getElement(arg));
		} else {
			// combos - handled differently because they're stored in CamelCase in ComboManager.
			for (final String combo : ComboManager.getDescriptions().keySet()) {
				if (combo.equalsIgnoreCase(arg)) {
					final CoreAbility ability = CoreAbility.getAbility(combo);
					if (ability == null || !ability.isEnabled()) continue;
                    final ChatColor color = ability.getElement().getColor();

					if (externalAddon(ability)) {
						sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + " (Addon Combo)");
						sender.sendMessage(color + ability.getDescription());

						if (ability.getInstructions() != null && !ability.getInstructions().isBlank()) {
							sender.sendMessage(ChatColor.WHITE + this.usage + ability.getInstructions());
						}

						final AddonAbility abil = (AddonAbility) CoreAbility.getAbility(arg);
						sender.sendMessage(color + "- Version: " + ChatColor.WHITE + abil.getVersion());
					} else {
						sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + " (Combo)");
                        String description = ComboManager.getDescriptions().getOrDefault(combo, ability.getDescription());
                        if (description != null && !description.isBlank()) sender.sendMessage(color + description);
                        String instructions = ComboManager.getInstructions().getOrDefault(combo, ability.getInstructions());
                        if (instructions != null && !instructions.isBlank()) sender.sendMessage(ChatColor.WHITE + this.usage + instructions);
					}

                    for (String line : recipeLines(combo)) sender.sendMessage(ChatColor.WHITE + line);
                    if (this.enableQuickBind && sender instanceof Player player && ComboManager.canDebugBind(player, ability)
                            && !Preset.editingMode(player)) {
                        BendingPlayer profile = ChatUtil.viewerProfile(player);
                        if (profile != null && profile.canBindPreview(ability)) player.spigot().sendMessage(debugBind(ability));
                    }
                    browse(sender, ability.getElement());
                    return;
				}
			}

			for (BendingCommand command : instances.values()) {
                if (Arrays.asList(command.getAliases()).contains(arg)) {
                    if (command.visibleTo(sender)) command.help(sender, true);
					else ChatUtil.sendBrandingMessage(sender, this.noPermissionMessage);
                    return;
                }
            }
            sender.sendMessage(ChatColor.RED + this.invalidTopic);
		}
	}


    private static TextComponent action(String label, String hint, String command, boolean suggest) {
        var link = new TextComponent(label);
        link.setColor(ChatColor.AQUA);
        link.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hint)));
        link.setClickEvent(new ClickEvent(suggest ? ClickEvent.Action.SUGGEST_COMMAND : ClickEvent.Action.RUN_COMMAND, command));
        return link;
    }

    private static String browser(CommandSender sender) {
        if (!sender.hasPermission("bending.command.list")) return null;
        return sender.hasPermission("bending.command.display") ? "display" : "list";
    }

    private static void showMenu(CommandSender sender) {
        var header = new TextComponent("ProjectSevenHavens · Bending");
        header.setColor(ChatColor.AQUA);
        header.setBold(true);
        sender.spigot().sendMessage(header);
        String catalog = browser(sender);
        menuRow(sender, "help", "Ability help", "bind", "Bind an ability");
        menuRow(sender, catalog == null ? "display" : catalog, catalog == null ? "My binds" : "Browse abilities", "who", "Benders");
        menuRow(sender, "firecolor", "Flame color", "preset", "Loadouts");
        menuRow(sender, "passive", "Passives", "toggle", "Toggle bending");
        menuRow(sender, "status", "Status", "clear", "Clear a slot");
        menuRow(sender, "credits", "Credits", "remove", "Remove an element");
        var footer = new TextComponent();
        footer.addExtra(pageLink("All commands ›", 1));
        footer.addExtra(ChatColor.GRAY + "   Punch = left-click · Sneak = Shift");
        sender.spigot().sendMessage(footer);
    }

    private static void menuRow(CommandSender sender, String first, String label, String second, String otherLabel) {
        var row = new TextComponent();
        boolean populated = false;
        for (String name : List.of(first, second)) {
            BendingCommand command = instances.get(name);
            if (command == null || !command.visibleTo(sender)) continue;
            boolean suggest = switch (name) {
                case "help", "bind", "clear", "toggle", "remove" -> true;
                case "preset" -> !sender.hasPermission("bending.command.preset.list");
                default -> false;
            };
            String shortcut = Arrays.stream(command.getAliases()).filter(a -> a.length() < name.length())
                    .min(java.util.Comparator.comparingInt(String::length)).orElse(name);
            String hint = command.getProperUse() + (shortcut.equals(name) ? "" : "\nShortcut /b " + shortcut);
            if (populated) row.addExtra(ChatColor.GRAY + "   ·   ");
            row.addExtra(action(name.equals(first) ? label : otherLabel, hint, "/b " + name + (suggest ? " " : ""), suggest));
            if (name.equals("status")) {
                row.addExtra(ChatColor.GRAY + "   ·   ");
                row.addExtra(action("Cast feedback", "Toggle cast hints for this session", "/b status feedback", false));
            }
            populated = true;
        }
        if (populated) sender.spigot().sendMessage(row);
    }

    private static void browse(CommandSender sender, Element element) {
        String catalog = browser(sender);
        if (!(sender instanceof Player) || catalog == null) return;
        String command = "/b " + catalog;
        var row = new TextComponent();
        row.addExtra(action("‹ Browse", "Return to the last ability page", command, false));
        row.addExtra(ChatColor.GRAY + "   ·   ");
        row.addExtra(action(element.getName(), "Browse this element", command + " " + element.getName() + " catalog", false));
        row.addExtra(ChatColor.GRAY + "   ·   ");
        row.addExtra(action("Help", "Open bending help", "/b help", false));
        sender.spigot().sendMessage(row);
    }

    // Spirit elements can register after the command and need not supply a language topic.
    private void showElement(CommandSender sender, Element element) {
        String topic = ConfigManager.languageConfig.get().getString("Commands.Help.Elements." + element.getName());
        if (topic != null && !topic.isBlank()) {
            String display = "/b display " + element.getName().toLowerCase(java.util.Locale.ROOT);
            sender.sendMessage(element.getColor() + ChatUtil.multiline(ChatUtil.color(topic))
                    .replaceAll("(?i)" + java.util.regex.Pattern.quote(display),
                            java.util.regex.Matcher.quoteReplacement(element.getSubColor() + display + element.getColor())));
            browse(sender, element);
            return;
        }
        var names = CoreAbility.getAbilitiesByName().stream()
                .filter(a -> a.getElement() == element && a.isEnabled())
                .filter(a -> !a.isHiddenAbility() || a instanceof PassiveAbility)
                .map(CoreAbility::getName).distinct().sorted().toList();
        if (names.isEmpty()) {
            sender.sendMessage(ChatColor.RED + this.invalidTopic);
            return;
        }
        var links = new net.md_5.bungee.api.chat.TextComponent(element.getName() + " · ");
        links.setColor(element.getColor());
        for (String name : names) {
            if (!name.equals(names.getFirst())) links.addExtra(", ");
            var link = new net.md_5.bungee.api.chat.TextComponent(name);
            link.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + name));
            links.addExtra(link);
        }
        sender.spigot().sendMessage(links);
        browse(sender, element);
    }

    private static boolean externalAddon(CoreAbility ability) {
        return ability instanceof AddonAbility && !(ability instanceof com.projectsevenhavens.spirit.ability.api.SpiritAbility);
    }

    static TextComponent debugBind(CoreAbility ability) {
        var language = ConfigManager.languageConfig.get();
        var shortcut = new TextComponent(language.getString("Commands.Bind.DebugLabel", " [Debug bind]"));
        shortcut.setColor(ChatColor.AQUA);
        shortcut.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName()));
        shortcut.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(language.getString(
                "Commands.Bind.DebugHint", "Bind this combo and punch to start it. Normal costs, sources and prerequisites apply."))));
        return shortcut;
    }

    static String automatic(String combo) {
        return switch (combo) {
            case "TrueConnections" -> "Automatic when an eligible player has charged LightTether and DarkTether connections.";
            case "PrimalLink" -> "Charge SpiritTether, LightTether and DarkTether on one player to follow automatically in spectator mode. Either player can sneak to leave.";
            default -> null;
        };
    }

    static List<String> recipeLines(String combo) {
        String automatic = automatic(combo);
        if (automatic != null) return List.of(automatic);
        var lines = new ArrayList<String>();
        appendRecipe(lines, combo, false);
        if (combo.equalsIgnoreCase("EarthDome")) appendRecipe(lines, "EarthDomeOthers", true);
        if (combo.equalsIgnoreCase("PrimalLink2")) {
            lines.add("Charge all three tethers on one player within four blocks. Both release sneak, then they right-click you to accept.");
        }
        return lines;
    }

    private static void appendRecipe(List<String> lines, String combo, boolean projected) {
        var config = ConfigManager.languageConfig.get();
        var recipe = ComboManager.getComboAbilities().get(combo);
        if (recipe == null) return;
        String primary = recipeText(recipe.getAbilities());
        String alternate = recipeText(recipe.getAlternateAbilities());
        String prefix = projected ? config.getString("Commands.Help.ProjectedRecipe", "Projected recipe: ")
                : config.getString("Commands.Help.Recipe", "Recipe: ");
        if (!primary.isBlank()) lines.add(prefix + primary);
        if (!alternate.isBlank() && !alternate.equals(primary)) {
            lines.add(config.getString("Commands.Help.AlternateRecipe", "Alternate recipe: ") + alternate);
        }
    }

    private static String recipeText(List<ComboManager.AbilityInformation> steps) {
        if (steps == null) return "";
        return steps.stream().map(step -> step.getAbilityName() + " (" + switch (step.getClickType()) {
            case SHIFT_DOWN -> "press sneak";
            case SHIFT_UP -> "release sneak";
            case LEFT_CLICK -> "left-click";
            case LEFT_CLICK_ENTITY -> "hit an entity";
            case RIGHT_CLICK -> "right-click";
            case RIGHT_CLICK_BLOCK -> "right-click a block";
            case RIGHT_CLICK_ENTITY -> "right-click an entity";
            case OFFHAND_TRIGGER -> "swap hands";
            case CUSTOM -> "custom input";
        } + ")").collect(java.util.stream.Collectors.joining(" > "));
    }

	private void showCommands(CommandSender sender, int page) {
        var visible = instances.values().stream()
                .filter(command -> command.visibleTo(sender))
                .sorted(java.util.Comparator.comparing(BendingCommand::getName)).toList();
        int pages = Math.max(1, (visible.size() + 7) / 8);
        if (page < 1 || page > pages) {
            sender.sendMessage("Choose a page between 1 and " + pages + ".");
            return;
        }
        ChatUtil.sendBrandingMessage(sender, ChatColor.GOLD + "Bending commands · " + page + "/" + pages);
        for (BendingCommand command : visible.subList((page - 1) * 8, Math.min(page * 8, visible.size()))) {
            var row = new net.md_5.bungee.api.chat.TextComponent(command.getProperUse());
            row.setColor(ChatColor.YELLOW);
            if (command.getDescription() != null)
                row.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(command.getDescription())));
            row.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + command.getName()));
            sender.spigot().sendMessage(row);
        }
        if (sender instanceof Player || page > 1 || page < pages) {
            var navigation = new net.md_5.bungee.api.chat.TextComponent();
            if (sender instanceof Player) navigation.addExtra(action("Help   ", "Open bending help", "/b help", false));
            if (page > 1) navigation.addExtra(pageLink("‹ Previous", page - 1));
            if (page < pages) navigation.addExtra(pageLink("  Next ›", page + 1));
            sender.spigot().sendMessage(navigation);
        }
    }

    private static net.md_5.bungee.api.chat.TextComponent pageLink(String label, int page) {
        var link = new net.md_5.bungee.api.chat.TextComponent(label);
        link.setColor(ChatColor.AQUA);
        link.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + page));
        return link;
    }

    @Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (!args.isEmpty() || !sender.hasPermission("bending.command.help")) {
			return new ArrayList<>();
		}

		final List<String> list = new ArrayList<>();
		for (final Element e : Element.getAllElements()) {
			list.add(e.getName());
		}
        for (Element sub : Element.getAllSubElements()) list.add(sub.getName());
        list.add(Element.GLOBAL.getName());

        instances.values().stream().filter(command -> command.visibleTo(sender))
                .flatMap(command -> Arrays.stream(command.getAliases())).sorted().forEach(list::add);
        CoreAbility.getAbilitiesByName().stream().filter(CoreAbility::isEnabled)
                .filter(a -> !a.isHiddenAbility() || a instanceof PassiveAbility)
                .map(CoreAbility::getName).distinct().sorted().forEach(list::add);
        return list.stream().distinct().toList();
	}
}
