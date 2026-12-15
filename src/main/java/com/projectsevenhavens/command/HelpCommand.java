package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;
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
        if (!this.hasPermission(sender)) return;
		if (!args.isEmpty() && args.getFirst().equalsIgnoreCase("interactions")) {
			showInteractions(sender, args.size() == 1 ? "1" : args.size() == 2 ? args.get(1) : "");
			return;
		}
		if (!this.correctLength(sender, args.size(), 0, 1)) return;
        if (args.isEmpty()) {
            if (sender instanceof Player) showMenu(sender);
            else showCommands(sender, 1);
            return;
        }

        final String arg = Wilds.canonical(args.getFirst()).toLowerCase(java.util.Locale.ROOT);
        CoreAbility topic = CoreAbility.getAbility(arg);
        boolean abilityTopic = topic != null && topic.isEnabled() && (!topic.isHiddenAbility() || topic instanceof PassiveAbility);
        // The public Energy branch shares its name with the operator restore command.
        if (arg.equals("energy") && !abilityTopic) {
            BendingCommand restore = instances.get(arg);
            if (restore != null && restore.visibleTo(sender)) restore.help(sender, true);
            showElement(sender, Element.ENERGY);
            return;
        }
        // A short command can also be the player's element shortcut (a, c, w).
        if (Arrays.asList(Commands.elementaliases).contains(arg) && !instances.containsKey(arg)) {
            for (BendingCommand command : instances.values()) {
                if (Arrays.asList(command.getAliases()).contains(arg) && command.visibleTo(sender)) command.help(sender, true);
            }
        }
        if (arg.matches("[0-9]+")) {
            try { showCommands(sender, Integer.parseInt(arg)); }
            catch (NumberFormatException badPage) { help(sender, false); }
		} else if (instances.containsKey(arg) && !abilityTopic) {// bending help command.
			if (instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
            else ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPermissionMessage);
		} else if (Arrays.asList(Commands.comboaliases).contains(arg)) { // bending help elementcombo.
			sender.sendMessage(UiColors.TEXT + this.properUsage.replace("{command1}", UiColors.LINK + "/b display " + arg + UiColors.TEXT).replace("{command2}", UiColors.LINK + "/b help <Combo Name>" + UiColors.TEXT));
		} else if (Arrays.asList(Commands.passivealiases).contains(arg)) { // bending help elementpassive.
			sender.sendMessage(UiColors.TEXT + this.properUsage.replace("{command1}", UiColors.LINK + "/b display " + arg + UiColors.TEXT).replace("{command2}", UiColors.LINK + "/b help <Passive Name>" + UiColors.TEXT));
		} else if (abilityTopic && !(topic instanceof ComboAbility)) { // bending help ability.
            // Extraction, for example, has both an ability and a privileged command.
            if (instances.containsKey(arg) && instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
			final CoreAbility ability = topic;
			final ChatColor color = ability.getElement().getColor();
			final boolean isAddonAbility = externalAddon(ability);
			final boolean isPassiveAbility = ability instanceof PassiveAbility;
			
			
			sender.sendMessage(color + ability.getElement().getIcon() + " " + ChatColor.BOLD + ability.getName() + UiColors.MUTED + (isAddonAbility ? (isPassiveAbility ? " (Addon Passive)" : " (Addon)") : (isPassiveAbility ? " (Passive)" : "")));
			ChatUtil.sectionBreak(sender);
			String description = ability.getDescription();
			if (description != null && !description.isBlank()) sender.sendMessage(UiColors.TEXT + description);
			
			if (ability.getInstructions() != null && !ability.getInstructions().isBlank()) {
				sender.sendMessage(UiColors.TITLE + this.usage + UiColors.TEXT + ability.getInstructions());
			}
            showBaseCosts(sender, ability);
            BendingPlayer profile = sender instanceof Player viewer ? ChatUtil.viewerProfile(viewer) : null;
            for (String line : AbilityModeHelp.lines(sender, ability, profile)) sender.sendMessage(line);
			
			if (!isPassiveAbility && sender instanceof Player player && this.enableQuickBind
                    && player.hasPermission("bending.command.bind") && profile != null
                    && !Preset.editingMode(profile.getPlayer())
                    && player.hasPermission("bending.ability." + ability.getName()) && profile.canBindPreview(ability)) {
                var selected = new net.md_5.bungee.api.chat.TextComponent("Bind to your selected slot");
                selected.setColor(UiColors.POSITIVE);
                selected.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName()));
                sender.spigot().sendMessage(selected);
				final ComponentBuilder bindShortcut = new ComponentBuilder();
				bindShortcut.appendLegacy(UiColors.TITLE + ChatUtil.color(this.bindStart));
				bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);

				for (int i = 1; i <= 9; i++) {
					if (i > 1) {
						bindShortcut.appendLegacy(ChatUtil.color(this.bindSeperator));
						bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
					}
					
					bindShortcut.appendLegacy(ChatUtil.color(this.slotFormat.replace("{slot}", String.valueOf(i)).replace("{element_color}", color.toString())));
					bindShortcut.event(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(new ComponentBuilder().appendLegacy( UiColors.TEXT + this.hoverBind.replace("{ability}", color + ability.getName() + UiColors.TEXT).replace("{slot}", color + String.valueOf(i) + UiColors.TEXT)).create())));
					bindShortcut.event(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName() + " " + i));
					bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
				}

				bindShortcut.appendLegacy(ChatUtil.color(this.bindEnd));
				sender.spigot().sendMessage(bindShortcut.create());
			}
			
			if (isAddonAbility) {
				final AddonAbility addonAbility = (AddonAbility) ability;
				sender.sendMessage(color + "- Version: " + UiColors.TEXT + addonAbility.getVersion());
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
						sender.sendMessage(color + ability.getElement().getIcon() + " " + ChatColor.BOLD + ability.getName() + UiColors.MUTED + " (Addon Combo)");
						ChatUtil.sectionBreak(sender);
						sender.sendMessage(UiColors.TEXT + ability.getDescription());

						if (ability.getInstructions() != null && !ability.getInstructions().isBlank()) {
							sender.sendMessage(UiColors.TITLE + this.usage + UiColors.TEXT + ability.getInstructions());
						}

						final AddonAbility abil = (AddonAbility) CoreAbility.getAbility(arg);
						sender.sendMessage(color + "- Version: " + UiColors.TEXT + abil.getVersion());
					} else {
						sender.sendMessage(color + ability.getElement().getIcon() + " " + ChatColor.BOLD + ability.getName() + UiColors.MUTED + " (Combo)");
						ChatUtil.sectionBreak(sender);
                        String description = ComboManager.getDescriptions().getOrDefault(combo, ability.getDescription());
                        if (description != null && !description.isBlank()) sender.sendMessage(UiColors.TEXT + description);
                        String instructions = ComboManager.getInstructions().getOrDefault(combo, ability.getInstructions());
                        if (instructions != null && !instructions.isBlank()) sender.sendMessage(UiColors.TITLE + this.usage + UiColors.TEXT + instructions);
					}

                    showBaseCosts(sender, ability);
                    for (String line : recipeLines(combo)) sender.sendMessage(UiColors.TEXT + line);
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
            sender.sendMessage(UiColors.NEGATIVE + this.invalidTopic);
		}
	}


    private static TextComponent action(String label, String hint, String command, boolean suggest) {
        var link = new TextComponent(label);
        link.setColor(label.trim().equals("Help") ? UiColors.TITLE : UiColors.LINK);
        link.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(TextComponent.fromLegacyText(hint))));
        link.setClickEvent(new ClickEvent(suggest ? ClickEvent.Action.SUGGEST_COMMAND : ClickEvent.Action.RUN_COMMAND, command));
        return link;
    }

    private static String browser(CommandSender sender) {
        if (!sender.hasPermission("bending.command.list")) return null;
        return sender.hasPermission("bending.command.display") ? "display" : "list";
    }

    private static final int REACTIONS_PER_PAGE = 5;

    private static int reactionPages() {
        return Math.ceilDiv(Reaction.values().length, REACTIONS_PER_PAGE);
    }

    private static void showInteractions(CommandSender sender, String input) {
        int pages = reactionPages();
        int page;
        try { page = Integer.parseInt(input); }
        catch (NumberFormatException ignored) { page = 0; }
        if (page < 1 || page > pages) {
            sender.sendMessage(UiColors.WARNING + "Use /b help interactions <1-" + pages + ">.");
            return;
        }
        sender.sendMessage(UiColors.TITLE + "Element interactions" + UiColors.DOT + UiColors.MUTED + page + "/" + pages);
        ChatUtil.sectionBreak(sender);
        Reaction[] rules = Reaction.values();
        for (int i = (page - 1) * REACTIONS_PER_PAGE; i < Math.min(rules.length, page * REACTIONS_PER_PAGE); i++) {
            Reaction rule = rules[i];
            sender.sendMessage((rule.enabled() ? UiColors.POSITIVE.toString() : UiColors.NEGATIVE + "[Off] " + UiColors.MUTED)
                    + rule.title() + UiColors.DOT + UiColors.TEXT + rule.description());
        }
        if (!(sender instanceof Player)) {
            if (page < pages) sender.sendMessage(UiColors.LINK + "/b help interactions " + (page + 1));
            return;
        }
        var nav = new TextComponent();
        if (page > 1) nav.addExtra(action("‹ Previous   ", "Previous interactions", "/b help interactions " + (page - 1), false));
        nav.addExtra(action("Help", "Open bending help", "/b help", false));
        if (page < pages) nav.addExtra(action("   Next ›", "More interactions", "/b help interactions " + (page + 1), false));
        sender.spigot().sendMessage(nav);
    }

    private static void showMenu(CommandSender sender) {
        var header = new TextComponent("ProjectSevenHavens · Bending");
        header.setColor(UiColors.TITLE);
        header.setBold(true);
        sender.spigot().sendMessage(header);
        ChatUtil.sectionBreak(sender);
        String catalog = browser(sender);
        menuRow(sender, "help", "Ability help", catalog == null ? "display" : catalog,
                catalog == null ? "My binds" : "Browse abilities", "who", "Benders");
        menuRow(sender, "choose", "Choose element", "bind", "Bind an ability", "preset", "Loadouts");
        menuRow(sender, "passive", "Passives", "toggle", "Toggle bending");
        menuRow(sender, "status", "Status");
        menuRow(sender, "firecolor", "Flame color", "paintcolor", "Paint color");
        menuRow(sender, "clear", "Clear slot or all", "remove", "Remove elements");
        menuRow(sender, "credits", "Credits", "interactions", "Interactions", "directory", "All commands ›");
        sender.sendMessage(UiColors.MUTED + "Punch = " + UiColors.TEXT + "left-click"
                + UiColors.DOT + UiColors.MUTED + "Sneak = " + UiColors.TEXT + "Shift");
    }

    private static void menuRow(CommandSender sender, String... items) {
        var row = new TextComponent();
        boolean populated = false;
        for (int i = 0; i < items.length; i += 2) {
            String name = items[i];
            String label = items[i + 1];
            if (name.equals("interactions") || name.equals("directory")) {
                if (populated) row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
                row.addExtra(name.equals("directory") ? pageLink(label, 1)
                        : action(label, "Steam, conduction, defenses and more", "/b help interactions", false));
                populated = true;
                continue;
            }
            BendingCommand command = instances.get(name);
            if (command == null || !command.visibleTo(sender)) continue;
            boolean suggest = switch (name) {
                case "help", "bind", "clear", "toggle", "remove", "paintcolor" -> true;
                case "choose" -> !sender.hasPermission("bending.command.choose");
                case "preset" -> !sender.hasPermission("bending.command.preset.list");
                default -> false;
            };
            String shortcut = Arrays.stream(command.getAliases()).filter(a -> a.length() < name.length())
                    .min(java.util.Comparator.comparingInt(String::length)).orElse(name);
            String hint = UiColors.LINK + command.getProperUse() + (shortcut.equals(name) ? "" : "\n" + UiColors.MUTED + "Shortcut /b " + shortcut);
            if (name.equals("clear")) hint += "\n" + UiColors.WARNING + "No slot clears the entire hotbar.";
            if (name.equals("remove")) hint += "\n" + UiColors.WARNING + "A player name alone removes all their permanent elements.";
            if (name.equals("toggle") && sender.isOp()) hint += "\n" + UiColors.WARNING + "/b toggle all affects everyone on the server.";
            if (populated) row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
            var button = action(label, hint, "/b " + name + (suggest ? " " : ""), suggest);
            button.setColor(UiColors.command(name));
            row.addExtra(button);
            if (name.equals("status")) {
                row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
                var feedback = action("Cast feedback", "Toggle cast hints for this session", "/b status feedback", false);
                feedback.setColor(UiColors.SETTING);
                row.addExtra(feedback);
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
        row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
        var category = action(element.getDisplayName(), "Browse this element", command + " " + element.getName() + " catalog", false);
        category.setColor(element.getColor());
        row.addExtra(category);
        row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
        row.addExtra(action("Help", "Open bending help", "/b help", false));
        sender.spigot().sendMessage(row);
    }

    // Spirit elements can register after the command and need not supply a language topic.
    private void showElement(CommandSender sender, Element element) {
        String topic = ConfigManager.languageConfig.get().getString("Commands.Help.Elements." + element.getName());
        if (topic != null && !topic.isBlank()) {
            String display = "/b display " + element.getName().toLowerCase(java.util.Locale.ROOT);
            sender.sendMessage(element.getColor() + element.withIcon(UiColors.TEXT + ChatUtil.multiline(ChatUtil.color(topic)))
                    .replaceAll("(?i)" + java.util.regex.Pattern.quote(display),
                            java.util.regex.Matcher.quoteReplacement(UiColors.LINK + display + UiColors.TEXT)));
            browse(sender, element);
            return;
        }
        var names = CoreAbility.getAbilitiesByName().stream()
                .filter(a -> a.getElement() == element && a.isEnabled())
                .filter(a -> !a.isHiddenAbility() || a instanceof PassiveAbility)
                .map(CoreAbility::getName).distinct().sorted().toList();
        if (names.isEmpty()) {
            sender.sendMessage(UiColors.NEGATIVE + this.invalidTopic);
            return;
        }
        var links = new net.md_5.bungee.api.chat.TextComponent(element.getDisplayName() + " · ");
        links.setColor(element.getColor());
        for (String name : names) {
            if (!name.equals(names.getFirst())) links.addExtra(UiColors.text(", ", UiColors.DIVIDER));
            var link = UiColors.text(name, UiColors.LINK);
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
        shortcut.setColor(UiColors.WARNING);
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

    // Prototypes have no player or initialized cast fields. Only show explicitly priced abilities.
    private static void showBaseCosts(CommandSender sender, CoreAbility ability) {
        if (ability instanceof PassiveAbility || ability instanceof AddonAbility) return;
        var stats = new ArrayList<String>(2);
        if (Stamina.enabled() && ConfigManager.staminaConfig.get().get("Abilities." + ability.getName() + ".Activation") instanceof Number) {
            double rate = Stamina.sustainCost(ability);
            stats.add(UiColors.SETTING + "Stamina " + UiColors.TEXT + decimal(Stamina.activationCost(ability))
                    + (rate > 0 ? " + " + decimal(rate) + "/s" : ""));
        }
        Element element = ability.getElement() instanceof Element.SubElement sub ? sub.getParentElement() : ability.getElement();
        Object value = CoreAbility.getConfig().get("Abilities." + element.getName() + "." + ability.getName() + ".Cooldown");
        if (value instanceof Number delay && Double.isFinite(delay.doubleValue()) && delay.doubleValue() >= 0) {
            stats.add(UiColors.LINK + "Base cooldown " + UiColors.TEXT + decimal(delay.doubleValue() / 1000.0) + "s");
        }
        if (!stats.isEmpty()) sender.sendMessage(String.join(UiColors.DOT, stats));
    }

    private static String decimal(double amount) {
        return java.math.BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString();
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
        if (!primary.isBlank()) lines.add(UiColors.TITLE + prefix + primary);
        if (!alternate.isBlank() && !alternate.equals(primary)) {
            lines.add(UiColors.TITLE + config.getString("Commands.Help.AlternateRecipe", "Alternate recipe: ") + alternate);
        }
    }

    private static String recipeText(List<ComboManager.AbilityInformation> steps) {
        if (steps == null) return "";
        return steps.stream().map(step -> UiColors.LINK + step.getAbilityName() + UiColors.TEXT + " (" + switch (step.getClickType()) {
            case SHIFT_DOWN -> "press sneak";
            case SHIFT_UP -> "release sneak";
            case LEFT_CLICK -> "left-click";
            case LEFT_CLICK_ENTITY -> "hit an entity";
            case RIGHT_CLICK -> "right-click";
            case RIGHT_CLICK_BLOCK -> "right-click a block";
            case RIGHT_CLICK_ENTITY -> "right-click an entity";
            case OFFHAND_TRIGGER -> "swap hands";
            case CUSTOM -> "custom input";
        } + ")").collect(java.util.stream.Collectors.joining(UiColors.DIVIDER + " > "));
    }

	private void showCommands(CommandSender sender, int page) {
        var visible = instances.values().stream()
                .filter(command -> command.visibleTo(sender))
                .sorted(java.util.Comparator.comparing(BendingCommand::getName)).toList();
        int pages = Math.max(1, (visible.size() + 7) / 8);
        if (page < 1 || page > pages) {
            sender.sendMessage(UiColors.WARNING + "Choose a page between 1 and " + pages + ".");
            return;
        }
        ChatUtil.sendBrandingMessage(sender, UiColors.TITLE + "Bending commands" + UiColors.DOT + UiColors.MUTED + page + "/" + pages);
        ChatUtil.sectionBreak(sender);
        for (BendingCommand command : visible.subList((page - 1) * 8, Math.min(page * 8, visible.size()))) {
            String usage = command.getProperUse();
            int split = usage.indexOf(' ', usage.indexOf(' ') + 1);
            var row = UiColors.text(split < 0 ? usage : usage.substring(0, split), UiColors.command(command.getName()));
            if (split >= 0) row.addExtra(UiColors.text(usage.substring(split), UiColors.MUTED));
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
        link.setColor(UiColors.LINK);
        link.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + page));
        return link;
    }

    @Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() == 1 && "interactions".equalsIgnoreCase(args.getFirst()) && sender.hasPermission("bending.command.help"))
			return java.util.stream.IntStream.rangeClosed(1, reactionPages()).mapToObj(Integer::toString).toList();
		if (!args.isEmpty() || !sender.hasPermission("bending.command.help")) {
			return new ArrayList<>();
		}

		final List<String> list = new ArrayList<>();
		for (final Element e : Element.getAllElements()) {
			list.add(e.getName());
		}
        for (Element sub : Element.getAllSubElements()) list.add(sub.getName());
        list.add(Element.GLOBAL.getName());
		list.add("interactions");

        instances.values().stream().filter(command -> command.visibleTo(sender))
                .flatMap(command -> Arrays.stream(command.getAliases())).sorted().forEach(list::add);
        CoreAbility.getAbilitiesByName().stream().filter(CoreAbility::isEnabled)
                .filter(a -> !a.isHiddenAbility() || a instanceof PassiveAbility)
                .map(CoreAbility::getName).distinct().sorted().forEach(list::add);
        return list.stream().distinct().toList();
	}
}
