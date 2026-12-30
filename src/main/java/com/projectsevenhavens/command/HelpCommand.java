package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.team.CooperativeMove;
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
        var liveBranch198 = BloodGate.HelpCommand_execute_branch1.observe(arg.equals("teamcombos"));
        if (liveBranch198.probe == 2) liveBranch198 = liveBranch198.observe(arg.equals("teamcombo"));
        if (liveBranch198.accept()) {
            showTeamCombos(sender);
            return;
        }
        CoreAbility topic = CoreAbility.getAbility(arg);
        boolean abilityTopic = isHelpTopic(sender, topic);
        // The public Energy branch shares its name with the operator restore command.
        var liveBranch199 = BloodGate.HelpCommand_execute_branch2.observe(arg.equals("energy"));
        if (liveBranch199.probe == 2) liveBranch199 = liveBranch199.observe(abilityTopic);
        if (liveBranch199.accept()) {
            BendingCommand restore = instances.get(arg);
            if (restore != null && restore.visibleTo(sender)) restore.help(sender, true);
            showElement(sender, Element.ENERGY);
            return;
        }
        // A short command can also be the player's element shortcut (a, c, w).
        var liveBranch200 = BloodGate.HelpCommand_execute_branch3.observe(Arrays.asList(Commands.elementaliases).contains(arg));
        if (liveBranch200.probe == 2) liveBranch200 = liveBranch200.observe(instances.containsKey(arg));
        if (liveBranch200.accept()) {
            for (BendingCommand command : instances.values()) {
                if (Arrays.asList(command.getAliases()).contains(arg) && command.visibleTo(sender)) command.help(sender, true);
            }
        }
        String[][] groups = {Commands.comboaliases, Commands.passivealiases, Commands.airaliases,
                Commands.wateraliases, Commands.earthaliases, Commands.firealiases, Commands.chialiases, Commands.avataraliases};
        int[] matches = new int[groups.length];
        for (int i = 0; i < groups.length; i++) matches[i] = Arrays.asList(groups[i]).contains(arg) ? 1 : 0;
        int route = BloodRules.chat_topic(arg.chars().toArray(), instances.containsKey(arg), abilityTopic,
                topic instanceof ComboAbility, matches);
        if (route == 1) {
            try { showCommands(sender, Integer.parseInt(arg)); }
            catch (NumberFormatException badPage) { help(sender, false); }
		} else if (route == 2) {// bending help command.
			if (instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
            else ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPermissionMessage);
		} else if (route == 3) { // bending help elementcombo.
			sender.sendMessage(UiColors.TEXT + this.properUsage.replace("{command1}", UiColors.LINK + "/b display " + arg + UiColors.TEXT).replace("{command2}", UiColors.LINK + "/b help <Combo Name>" + UiColors.TEXT));
		} else if (route == 4) { // bending help elementpassive.
			sender.sendMessage(UiColors.TEXT + this.properUsage.replace("{command1}", UiColors.LINK + "/b display " + arg + UiColors.TEXT).replace("{command2}", UiColors.LINK + "/b help <Passive Name>" + UiColors.TEXT));
		} else if (route == 5) { // bending help ability.
            // Extraction, for example, has both an ability and a privileged command.
            if (instances.containsKey(arg) && instances.get(arg).visibleTo(sender)) instances.get(arg).help(sender, true);
			final CoreAbility ability = topic;
			final ChatColor color = ability.getElement().getColor();
			final boolean isAddonAbility = externalAddon(ability);
			final boolean isPassiveAbility = ability instanceof PassiveAbility;
			
			
			String kind = isAddonAbility ? (isPassiveAbility ? " (Addon Passive)" : " (Addon)") : (isPassiveAbility ? " (Passive)" : "");
			if (ability instanceof TeamComboAbility) kind = UiColors.DOT + UiColors.POSITIVE + "Team Combo";
			sender.sendMessage(color + ability.getElement().getIcon() + " " + ChatColor.BOLD + ability.getName() + UiColors.MUTED + kind);
			ChatUtil.sectionBreak(sender);
			String description = ability.getDescription();
			if (description != null && !description.isBlank()) sender.sendMessage(UiColors.TEXT + description);
			
			var liveBranch201 = BloodGate.HelpCommand_execute_branch4.observe(ability.getInstructions() != null);
			if (liveBranch201.probe == 2) liveBranch201 = liveBranch201.observe(ability.getInstructions().isBlank());
			if (liveBranch201.accept()) {
				sender.sendMessage(UiColors.TITLE + this.usage + UiColors.TEXT + ability.getInstructions());
			}
            showSoloSequence(sender, ability);
            showBaseCosts(sender, ability);
            if (ability instanceof CooperativeMove recipe) {
                showRoleBinds(sender, recipe);
                if (sender instanceof Player) sender.spigot().sendMessage(
                        comboLink("‹ Team Combos", "See all team recipes", "/b help teamcombos"));
                return;
            }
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
        } else if (route >= 6) {
            Element[] pages = {Element.AIR, Element.WATER, Element.EARTH, Element.FIRE, Element.CHI, Element.AVATAR, Element.GLOBAL};
            showElement(sender, pages[route - 6]);
		} else if (Element.getElement(arg) != null) {
			showElement(sender, Element.getElement(arg));
		} else {
			// combos - handled differently because they're stored in CamelCase in ComboManager.
			for (final String combo : ComboManager.getDescriptions().keySet()) {
				if (combo.equalsIgnoreCase(arg)) {
					final CoreAbility ability = CoreAbility.getAbility(combo);
					var liveBranch202 = BloodGate.HelpCommand_execute_branch5.observe(ability == null);
					if (liveBranch202.probe == 2) liveBranch202 = liveBranch202.observe(ability.isEnabled());
					if (liveBranch202.accept()) continue;
                    final ChatColor color = ability.getElement().getColor();

					if (externalAddon(ability)) {
						sender.sendMessage(color + ability.getElement().getIcon() + " " + ChatColor.BOLD + ability.getName() + UiColors.MUTED + " (Addon Combo)");
						ChatUtil.sectionBreak(sender);
						sender.sendMessage(UiColors.TEXT + ability.getDescription());

						var liveBranch203 = BloodGate.HelpCommand_execute_branch6.observe(ability.getInstructions() != null);
						if (liveBranch203.probe == 2) liveBranch203 = liveBranch203.observe(ability.getInstructions().isBlank());
						if (liveBranch203.accept()) {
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
                        var liveBranch204 = BloodGate.HelpCommand_execute_branch7.observe(profile != null);
                        if (liveBranch204.probe == 2) liveBranch204 = liveBranch204.observe(profile.canBindPreview(ability));
                        if (liveBranch204.accept()) player.spigot().sendMessage(debugBind(ability));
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

    private static TextComponent comboLink(String label, String hint, String command) {
        var link = action(label, hint, command, false);
        link.setUnderlined(true);
        return link;
    }

    private static String browser(CommandSender sender) {
        if (!sender.hasPermission("bending.command.list")) return null;
        return sender.hasPermission("bending.command.display") ? "display" : "list";
    }

    static boolean canViewTeamMove(CommandSender sender, CoreAbility move) {
        return !(sender instanceof Player player) || Wilds.permits(player, move)
                && player.hasPermission("bending.ability." + move.getName());
    }

    // Both partners may look up a recipe. Only the two role abilities can be bound.
    private static boolean isHelpTopic(CommandSender sender, CoreAbility move) {
        return move != null && move.isEnabled() && (!move.isHiddenAbility() || move instanceof PassiveAbility
                || move instanceof CooperativeMove && canViewTeamMove(sender, move));
    }

    private static TextComponent roleLink(String role, String name) {
        CoreAbility ability = CoreAbility.getAbility(name);
        var liveBranch205 = BloodGate.HelpCommand_roleLink_branch1.observe(ability == null);
        if (liveBranch205.probe == 2) liveBranch205 = liveBranch205.observe(ability.isEnabled());
        if (liveBranch205.probe == 3) liveBranch205 = liveBranch205.observe(ability.isHiddenAbility());
        if (liveBranch205.accept()) {
            return UiColors.text(name + " (off)", UiColors.MUTED);
        }
        var link = action(ability.getElement().withIcon(name), role + " · " + ability.getElement().getDisplayName()
                + "\nOpen ability help", "/b help " + name, false);
        link.setColor(ability.getElement().getColor());
        var liveBranch206 = BloodGate.HelpCommand_roleLink_branch2.observe(ability instanceof ComboAbility);
        if (liveBranch206.probe == 2) liveBranch206 = liveBranch206.observe(ability instanceof TeamComboAbility);
        if (liveBranch206.accept()) link.setUnderlined(true);
        return link;
    }

    static void showRoleBinds(CommandSender sender, CooperativeMove recipe) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(UiColors.TEXT + "Opener " + recipe.openerName() + UiColors.DOT
                    + UiColors.TEXT + "Finisher " + recipe.finisherName());
            return;
        }
        var row = UiColors.text("Bind your role  ·  Opener ", UiColors.TEXT);
        row.addExtra(roleLink("Opener", recipe.openerName()));
        row.addExtra(UiColors.text("  ·  Finisher ", UiColors.TEXT));
        row.addExtra(roleLink("Finisher", recipe.finisherName()));
        sender.spigot().sendMessage(row);
    }

    private static void showTeamCombos(CommandSender sender) {
        sender.sendMessage(UiColors.TITLE + "⚡ Team Combos");
        ChatUtil.sectionBreak(sender);
        sender.sendMessage(UiColors.LINK + "/b teamcombo <player>" + UiColors.TEXT
                + " · Invite one partner. They click Accept or Decline once. No scoreboard team needed.");
        sender.sendMessage(UiColors.LINK + "/b teamcombo" + UiColors.TEXT + " for status"
                + UiColors.DOT + UiColors.LINK + "/b teamcombo leave" + UiColors.TEXT + " to end the link.");
        sender.sendMessage(UiColors.MUTED + "Your link survives death, logout, world changes, reloads and restarts."
                + " Look for ⚡ Team Combos on your sidebar.");
        var moves = CoreAbility.getAbilitiesByName().stream()
                .filter(a -> a instanceof TeamComboAbility && a.isEnabled() && (!a.isHiddenAbility() || a instanceof CooperativeMove))
                .filter(a -> canViewTeamMove(sender, a))
                .sorted(java.util.Comparator.comparing(CoreAbility::getName)).toList();
        if (moves.isEmpty()) sender.sendMessage(UiColors.MUTED + "No Team Combos are available to cast.");
        for (CoreAbility move : moves) {
            if (move instanceof CooperativeMove) continue;
            String command = "/b help " + move.getName();
            if (sender instanceof Player) {
                var link = comboLink(move.getElement().withIcon(move.getName()), "View controls and costs", command);
                link.setColor(move.getElement().getColor());
                sender.spigot().sendMessage(link);
            } else sender.sendMessage(UiColors.LINK + command);
            sender.sendMessage(UiColors.TEXT + "Only the caster binds this move. Hold Sneak on the bank, aiming at your swimming partner.");
            sender.sendMessage(UiColors.TEXT + "The foam picks them up automatically. The caster pays on pickup."
                    + " The swimmer can sneak or swim sideways to leave.");
            showSoloSequence(sender, move);
        }
        if (moves.stream().anyMatch(CooperativeMove.class::isInstance)) {
            sender.sendMessage(UiColors.TITLE + "Team recipes" + UiColors.DOT + UiColors.TEXT + "Opener → Finisher");
            sender.sendMessage(UiColors.TEXT + "Cast normally. For AirSweep and AirSlam, perform their usual combo sequences.");
            sender.sendMessage(UiColors.TEXT + "Hit the opener’s live effect with the finisher. Linked pairs leave no combo trail.");
            sender.sendMessage(UiColors.TEXT + "Stay in sight and within " + UiColors.POSITIVE + "12 blocks"
                    + UiColors.TEXT + " of each other when the moves meet.");
            sender.sendMessage(UiColors.TEXT + "Stay on your slots. For held combos, both hold Sneak as the moves meet. Release to stop.");
            sender.sendMessage(UiColors.TEXT + "For other combos, punch when prompted or sneak to cancel.");
            if (sender instanceof Player player && player.isOp()) {
                sender.sendMessage(UiColors.LINK + "/b teamcombo solo" + UiColors.TEXT
                        + " (OP only) · Each point on your solo trail lasts " + UiColors.POSITIVE + "6 seconds" + UiColors.TEXT + ".");
                sender.sendMessage(UiColors.TEXT + "Hit your own effect or trail with the finisher. For matching moves, cast twice on one slot.");
            }
            showTeamCost(sender);
            for (CoreAbility move : moves) {
                if (!(move instanceof CooperativeMove recipe)) continue;
                String command = "/b help " + recipe.getName();
                if (sender instanceof Player) {
                    var row = new TextComponent();
                    row.addExtra(comboLink(recipe.getName(), "View controls, role binds and costs", command));
                    row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
                    row.addExtra(roleLink("Opener", recipe.openerName()));
                    row.addExtra(UiColors.text(" → ", UiColors.TEXT));
                    row.addExtra(roleLink("Finisher", recipe.finisherName()));
                    sender.spigot().sendMessage(row);
                } else sender.sendMessage(UiColors.LINK + command + UiColors.DOT
                        + UiColors.TEXT + recipe.openerName() + " → " + recipe.finisherName());
            }
        }
        if (sender instanceof Player) sender.spigot().sendMessage(action("‹ Help", "Open bending help", "/b help", false));
    }

    private static void showTeamCost(CommandSender sender) {
        if (!Stamina.enabled()) return;
        sender.sendMessage(UiColors.MUTED + "Normal costs apply even on a miss. On fusion, pay the listed stamina minus your move’s starting cost. No refunds.");
        if (sender instanceof Player player && player.isOp()) {
            sender.sendMessage(UiColors.MUTED + "Solo · Both starting costs count toward one activation.");
        }
    }

    private static void showSoloSequence(CommandSender sender, CoreAbility move) {
        if (!(move instanceof TeamComboAbility combo) || !(sender instanceof Player player) || !player.isOp()) return;
        var instructions = combo.soloInstructions();
        if (instructions.isEmpty()) return;
        sender.sendMessage(UiColors.TITLE + "Solo (OP only)" + UiColors.DOT + UiColors.TEXT + instructions.getFirst());
        for (int i = 1; i < instructions.size(); i++) sender.sendMessage(UiColors.TEXT + instructions.get(i));
    }

    private static final int REACTIONS_PER_PAGE = 5;

    private static int reactionPages() {
        return menuPage(Reaction.values().length, REACTIONS_PER_PAGE, 1).pages();
    }

    private static void showInteractions(CommandSender sender, String input) {
        Reaction[] rules = Reaction.values();
        int page;
        try { page = Integer.parseInt(input); }
        catch (NumberFormatException ignored) { page = 0; }
        MenuPage window = menuPage(rules.length, REACTIONS_PER_PAGE, page);
        int pages = window.pages();
        if (!window.valid()) {
            sender.sendMessage(UiColors.WARNING + "Use /b help interactions <1-" + pages + ">.");
            return;
        }
        sender.sendMessage(UiColors.TITLE + "Element interactions" + UiColors.DOT + UiColors.MUTED + page + "/" + pages);
        ChatUtil.sectionBreak(sender);
        for (int i = window.first(); i < window.end(); i++) {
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
        menuRow(sender, "passive", "Passives", "toggle", "Toggle bending", "teamcombos", "Team Combos");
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
            var liveBranch207 = BloodGate.HelpCommand_menuRow_branch1.observe(name.equals("interactions"));
            if (liveBranch207.probe == 2) liveBranch207 = liveBranch207.observe(name.equals("directory"));
            if (liveBranch207.probe == 3) liveBranch207 = liveBranch207.observe(name.equals("teamcombos"));
            if (liveBranch207.accept()) {
                if (populated) row.addExtra(UiColors.text("  ·  ", UiColors.DIVIDER));
                row.addExtra(switch (name) {
                    case "directory" -> pageLink(label, 1);
                    case "teamcombos" -> comboLink(label, "Pair up, browse recipes and learn Undertow Rescue", "/b help teamcombos");
                    default -> action(label, "Steam, conduction, defenses and more", "/b help interactions", false);
                });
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
            var liveBranch208 = BloodGate.HelpCommand_menuRow_branch2.observe(name.equals("toggle"));
            if (liveBranch208.probe == 2) liveBranch208 = liveBranch208.observe(sender.isOp());
            if (liveBranch208.accept()) hint += "\n" + UiColors.WARNING + "/b toggle all affects everyone on the server.";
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
        var liveBranch209 = BloodGate.HelpCommand_browse_branch1.observe(sender instanceof Player);
        if (liveBranch209.probe == 2) liveBranch209 = liveBranch209.observe(catalog == null);
        if (liveBranch209.accept()) return;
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
        var liveBranch210 = BloodGate.HelpCommand_showBaseCosts_branch1.observe(ability instanceof PassiveAbility);
        if (liveBranch210.probe == 2) liveBranch210 = liveBranch210.observe(ability instanceof AddonAbility);
        if (liveBranch210.accept()) return;
        var stats = new ArrayList<String>(2);
        if (ability instanceof CooperativeMove recipe) {
            if (Stamina.enabled()) stats.add(UiColors.SETTING + "Team stamina " + UiColors.TEXT
                    + decimal(Stamina.activationCost(recipe)) + " each");
            stats.add(UiColors.LINK + "Base cooldown " + UiColors.TEXT + decimal(recipe.getCooldown() / 1000.0) + "s");
            sender.sendMessage(String.join(UiColors.DOT, stats));
            showTeamCost(sender);
            return;
        }
        var liveBranch211 = BloodGate.HelpCommand_showBaseCosts_branch2.observe(Stamina.enabled());
        if (liveBranch211.probe == 2) liveBranch211 = liveBranch211.observe(ConfigManager.staminaConfig.get().get("Abilities." + ability.getName() + ".Activation") instanceof Number);
        if (liveBranch211.accept()) {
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
        MenuPage window = menuPage(visible.size(), 8, page);
        int pages = window.pages();
        if (!window.valid()) {
            sender.sendMessage(UiColors.WARNING + "Choose a page between 1 and " + pages + ".");
            return;
        }
        ChatUtil.sendBrandingMessage(sender, UiColors.TITLE + "Bending commands" + UiColors.DOT + UiColors.MUTED + page + "/" + pages);
        ChatUtil.sectionBreak(sender);
        for (BendingCommand command : visible.subList(window.first(), window.end())) {
            String usage = command.getProperUse();
            int split = usage.indexOf(' ', usage.indexOf(' ') + 1);
            var row = UiColors.text(split < 0 ? usage : usage.substring(0, split), UiColors.command(command.getName()));
            if (split >= 0) row.addExtra(UiColors.text(usage.substring(split), UiColors.MUTED));
            if (command.getDescription() != null)
                row.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(command.getDescription())));
            row.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + command.getName()));
            sender.spigot().sendMessage(row);
        }
        var liveBranch212 = BloodGate.HelpCommand_showCommands_branch1.observe(sender instanceof Player);
        if (liveBranch212.probe == 2) liveBranch212 = liveBranch212.observe(page > 1);
        if (liveBranch212.probe == 3) liveBranch212 = liveBranch212.observe(page < pages);
        if (liveBranch212.accept()) {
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
		var liveBranch213 = BloodGate.HelpCommand_getTabCompletion_branch1.observe(args.size() == 1);
		if (liveBranch213.probe == 2) liveBranch213 = liveBranch213.observe("interactions".equalsIgnoreCase(args.getFirst()));
		if (liveBranch213.probe == 3) liveBranch213 = liveBranch213.observe(sender.hasPermission("bending.command.help"));
		if (liveBranch213.accept())
			return java.util.stream.IntStream.rangeClosed(1, reactionPages()).mapToObj(Integer::toString).toList();
		var liveBranch214 = BloodGate.HelpCommand_getTabCompletion_branch2.observe(args.isEmpty());
		if (liveBranch214.probe == 2) liveBranch214 = liveBranch214.observe(sender.hasPermission("bending.command.help"));
		if (liveBranch214.accept()) {
			return new ArrayList<>();
		}

		final List<String> list = new ArrayList<>();
		for (final Element e : Element.getAllElements()) {
			list.add(e.getName());
		}
        for (Element sub : Element.getAllSubElements()) list.add(sub.getName());
        list.add(Element.GLOBAL.getName());
		list.add("interactions");
		list.add("teamcombos");

        instances.values().stream().filter(command -> command.visibleTo(sender))
                .flatMap(command -> Arrays.stream(command.getAliases())).sorted().forEach(list::add);
        CoreAbility.getAbilitiesByName().stream().filter(a -> isHelpTopic(sender, a))
                .map(CoreAbility::getName).distinct().sorted().forEach(list::add);
        return list.stream().distinct().toList();
	}
}
