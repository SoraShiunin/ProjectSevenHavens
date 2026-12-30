package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.*;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.*;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

public class ListCommand extends BendingCommand {
    private static final List<String> TABS = List.of("Combat", "Utility", "Movement", "Combos", "Passives");
    private final YamlConfiguration categories;
    private final NamespacedKey view = new NamespacedKey("projectsevenhavens", "ability_list");

    public ListCommand() {
        super("list", "/b list [element] [tab] [page] [catalog|learned]", "Browse abilities by category.", new String[]{"list"});
        try (var reader = new java.io.InputStreamReader(ProjectSevenHavens.plugin.getResource("ability-categories.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
            categories = YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    void refreshPassives(Player player) {
        String saved = player.getPersistentDataContainer().get(view, PersistentDataType.STRING);
        var liveBranch216 = BloodGate.ListCommand_refreshPassives_branch1.observe(saved == null);
        if (liveBranch216.probe == 2) liveBranch216 = liveBranch216.observe(player.hasPermission("bending.command.list"));
        if (liveBranch216.accept()) return;
        String[] parts = saved.split(" ");
        var liveBranch217 = BloodGate.ListCommand_refreshPassives_branch2.observe(parts.length == 4);
        if (liveBranch217.probe == 2) liveBranch217 = liveBranch217.observe(parts[1].equals("Passives"));
        if (liveBranch217.accept()) execute(player, List.of(parts));
    }

    private String category(CoreAbility ability) {
        if (ability instanceof ComboAbility) return "Combos";
        if (ability instanceof PassiveAbility) return "Passives";
        return categories.getString(ability.getName().toLowerCase(Locale.ROOT), ability.isHarmlessAbility() ? "Utility" : "Combat");
    }

    static TextComponent abilityLabel(CoreAbility ability) {
        var label = UiColors.text(ability.getElement().withIcon(ability.getName()), ability.getElement().getColor());
        var liveBranch218 = BloodGate.ListCommand_abilityLabel_branch1.observe(ability instanceof ComboAbility);
        if (liveBranch218.probe == 2) liveBranch218 = liveBranch218.observe(ability instanceof TeamComboAbility);
        if (liveBranch218.accept()) label.setUnderlined(true);
        return label;
    }

    private static void badge(TextComponent row, String label, ChatColor color) {
        row.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
        row.addExtra(UiColors.text(label, color));
    }

    private TextComponent link(String label, String args) {
        var text = new TextComponent(label);
        text.setColor(UiColors.LINK);
        text.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b list " + args));
        return text;
    }

    private static String tabName(String key) {
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "combo", "combos" -> "Combos";
            case "passive", "passives" -> "Passives";
            default -> TABS.stream().filter(key::equalsIgnoreCase).findFirst().orElse(null);
        };
    }

    // Accept the old single-token forms (wc, watercombos, chiblockingpassives)
    // in the same parser as the paged catalog. Save the canonical view either way.
    private static ArrayList<String> expand(List<String> args) {
        var words = new ArrayList<>(args);
        if (words.isEmpty()) return words;
        String scope = DisplayCommand.expandAbbreviation(words.getFirst().toLowerCase(Locale.ROOT));
        int[] parsed = new int[13];
        int size = BloodRules.registergate_expand(scope.chars().toArray(), tabName(scope) != null, parsed);
        if (parsed[1] >= 0) words.add(1, TABS.get(parsed[1]));
        scope = scope.substring(0, parsed[0]);
        if (size > 0) scope = new String(parsed, 2, size);
        else {
            var liveBranch219 = BloodGate.ListCommand_expand_branch1.observe(size < 0);
            if (liveBranch219.probe == 2) liveBranch219 = liveBranch219.observe(Element.getElement(scope) == null);
            if (liveBranch219.accept()) scope = scope.substring(0, scope.length() + size);
        }
        words.set(0, scope);
        return words;
    }

    static boolean accepts(List<String> args) {
        if (args.size() != 1) return true;
        var words = expand(args);
        String key = words.getFirst();
        return tabName(key) != null || Set.of("all", "active", "global", "catalog", "learned").contains(key)
                || key.matches("[0-9]+") || Element.fromString(key) != null;
    }

    // Global is a browsing scope for shared moves, never an assignable element.
    private static Stream<Element> roots() {
        return Stream.concat(Arrays.stream(Element.getAllElements()), Stream.of(Element.GLOBAL)).distinct();
    }

    private static boolean includes(Element scope, Element own) {
        return scope == own || own instanceof Element.SubElement sub && sub.childOf(scope);
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        Player player = sender instanceof Player p ? p : null;
        var words = expand(args);
        if (player != null && words.isEmpty()) {
            String saved = player.getPersistentDataContainer().get(view, PersistentDataType.STRING);
            if (saved != null) words.addAll(List.of(saved.split(" ")));
        }
        boolean catalog = !words.isEmpty() && words.getLast().equalsIgnoreCase("catalog");
        if (catalog || !words.isEmpty() && words.getLast().equalsIgnoreCase("learned")) words.removeLast();
        int page = 1;
        if (!words.isEmpty() && words.getLast().matches("[0-9]+")) {
            try { page = Integer.parseInt(words.removeLast()); } catch (NumberFormatException e) { help(sender, false); return; }
        }
        String tab = words.isEmpty() ? null : tabName(words.getLast());
        if (tab != null) words.removeLast();
        String requested = words.isEmpty() ? "all" : words.removeFirst();
        boolean all = requested.equalsIgnoreCase("all") || requested.equalsIgnoreCase("abilities");
        boolean activeOnly = requested.equalsIgnoreCase("active") || requested.equalsIgnoreCase("actives");
        Element element = all || activeOnly ? null : requested.equalsIgnoreCase("global") ? Element.GLOBAL : Element.fromString(requested);
        var liveBranch220 = BloodGate.ListCommand_execute_branch1.observe(words.isEmpty());
        if (liveBranch220.probe == 2) liveBranch220 = liveBranch220.observe(element == null);
        if (liveBranch220.probe == 3) liveBranch220 = liveBranch220.observe(all);
        if (liveBranch220.probe == 4) liveBranch220 = liveBranch220.observe(activeOnly);
        if (liveBranch220.probe == 5) liveBranch220 = liveBranch220.observe(page < 1);
        if (liveBranch220.accept()) { help(sender, false); return; }
        String scope = all ? "all" : activeOnly ? "active" : element.getName();
        var bp = ChatUtil.viewerProfile(player);
        var liveBranch221 = BloodGate.ListCommand_execute_branch2.observe(player != null);
        if (liveBranch221.probe == 2) liveBranch221 = liveBranch221.observe(bp == null);
        if (liveBranch221.probe == 3) liveBranch221 = liveBranch221.observe(catalog);
        if (liveBranch221.accept()) {
            sender.sendMessage(UiColors.WARNING + ConfigManager.languageConfig.get().getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        var known = knownAbilities(player, bp);
        var abilities = CoreAbility.getAbilitiesByName().stream().filter(a -> a.isEnabled()
                && (!a.isHiddenAbility() || a instanceof PassiveAbility))
                .filter(a -> !activeOnly || !a.isHiddenAbility() && !(a instanceof ComboAbility || a instanceof PassiveAbility))
                .filter(a -> element == null || includes(element, a.getElement()))
                .filter(a -> catalog || player == null || known.test(a))
                .sorted(Comparator.comparing(CoreAbility::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        int[] tabsByMove = abilities.stream().mapToInt(a -> TABS.indexOf(category(a))).toArray();
        int[] counts = new int[TABS.size()];
        int selectedTab = BloodRules.menu_catalog(tabsByMove, tab == null ? -1 : TABS.indexOf(tab), counts);
        String selected = TABS.get(selectedTab);
        var entries = new ArrayList<CoreAbility>(counts[selectedTab]);
        for (int i = 0; i < tabsByMove.length; i++) {
            if (tabsByMove[i] == selectedTab) entries.add(abilities.get(i));
        }
        // Check the shared gates without invoking admission hooks or trying to start a combo.
        boolean combosEnabled = bp != null && selected.equals("Combos") && !bp.isPermaRemoved()
                && !Commands.isToggledForAll && bp.isToggled() && bp.canBendInWorld() && !bp.isChiBlocked();
        Predicate<CoreAbility> comboEnabled = a -> combosEnabled && bp.isElementToggled(a.getElement());
        var liveBranch222 = BloodGate.ListCommand_execute_branch3.observe(bp != null);
        if (liveBranch222.probe == 2) liveBranch222 = liveBranch222.observe(selected.equals("Combos"));
        if (liveBranch222.accept()) {
            int[] learned = new int[entries.size()], ready = new int[entries.size()], order = new int[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                var move = entries.get(i);
                if (!known.test(move)) continue;
                learned[i] = 1;
                var liveBranch223 = BloodGate.ListCommand_execute_branch4.observe(comboEnabled.test(move));
                if (liveBranch223.probe == 2) liveBranch223 = liveBranch223.observe(missingBinds(bp, move).filter(List::isEmpty).isPresent());
                if (liveBranch223.accept()) ready[i] = 1;
            }
            int size = BloodRules.menu_combo_order(learned, ready, order);
            var sorted = new ArrayList<CoreAbility>(size);
            for (int i = 0; i < size; i++) sorted.add(entries.get(order[i]));
            entries = sorted;
        }
        MenuPage window = menuPage(entries.size(), 8, page);
        int pages = window.pages();
        page = window.page();
        String filter = catalog ? "catalog" : "learned";
        String prefix = scope + " " + selected + " ";
        if (player != null) player.getPersistentDataContainer().set(view, PersistentDataType.STRING, prefix + page + " " + filter);
        var nav = new TextComponent();
        nav.addExtra(all ? UiColors.selected("All elements") : link("All elements", "all " + selected + " 1 " + filter));
        if (!all) {
            nav.addExtra(UiColors.text(" / ", UiColors.DIVIDER));
            var current = element == null ? UiColors.selected("Active")
                    : UiColors.text(element.getDisplayName(), element.getColor());
            nav.addExtra(current);
        }
        nav.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
        nav.addExtra(catalog ? link("Learned", prefix + "1 learned") : UiColors.selected("Learned"));
        nav.addExtra(UiColors.text(" / ", UiColors.DIVIDER));
        nav.addExtra(catalog ? UiColors.selected("Catalog") : link("Catalog", prefix + "1 catalog"));
        var liveBranch224 = BloodGate.ListCommand_execute_branch5.observe(player != null);
        if (liveBranch224.probe == 2) liveBranch224 = liveBranch224.observe(player.hasPermission("bending.command.display"));
        if (liveBranch224.accept()) {
            nav.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
            var binds = UiColors.text("My binds", UiColors.POSITIVE);
            binds.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b display binds"));
            nav.addExtra(binds);
        }
        sender.spigot().sendMessage(nav);
        var liveBranch225 = BloodGate.ListCommand_execute_branch6.observe(all);
        if (liveBranch225.probe == 2) liveBranch225 = liveBranch225.observe(element != null);
        if (liveBranch225.accept()) {
            var elements = new TextComponent();
            var additional = new TextComponent();
            // Keep the Spirit names and their icons together on the second line of the full catalog.
            var main = Set.of(Element.getMainElements());
            List<Element> choices = all ? roots().toList() : element instanceof Element.SubElement sub
                    ? List.of(sub.getParentElement()) : Arrays.stream(Element.getAllSubElements())
                            .filter(child -> child.childOf(element)).map(child -> (Element) child).toList();
            for (Element choice : choices) {
                if (abilities.stream().noneMatch(a -> includes(choice, a.getElement()))) continue;
                var button = link(choice.getDisplayName() + "  ", choice.getName() + " " + filter);
                button.setColor(choice.getColor());
                boolean extra = all && !main.contains(choice) && choice != Element.AVATAR && choice != Element.GLOBAL;
                (extra ? additional : elements).addExtra(button);
            }
            if (all) (additional.getExtra() == null ? elements : additional).addExtra(link("Active", "active " + filter));
            if (elements.getExtra() != null) sender.spigot().sendMessage(elements);
            if (additional.getExtra() != null) sender.spigot().sendMessage(additional);
        }
        var tabs = new TextComponent();
        for (String t : TABS) {
            var liveBranch226 = BloodGate.ListCommand_execute_branch7.observe(activeOnly);
            if (liveBranch226.probe == 2) liveBranch226 = liveBranch226.observe(t.equals("Combos"));
            if (liveBranch226.probe == 3) liveBranch226 = liveBranch226.observe(t.equals("Passives"));
            if (liveBranch226.accept()) continue;
            long count = counts[TABS.indexOf(t)];
            if (tabs.getExtra() != null) tabs.addExtra(all ? " " : "  ");
            if (t.equals(selected)) {
                var active = UiColors.selected(t + " " + count);
                if (t.equals("Combos")) active.setUnderlined(true);
                tabs.addExtra(active);
            } else {
                var tabLink = link(t, scope + " " + t + " 1 " + filter);
                if (count == 0) tabLink.setColor(UiColors.MUTED);
                var total = UiColors.text(" " + count, count == 0 ? UiColors.DIVIDER : UiColors.TEXT);
                if (t.equals("Combos")) {
                    tabLink.setUnderlined(true);
                    total.setUnderlined(false);
                }
                tabLink.addExtra(total);
                tabs.addExtra(tabLink);
            }
        }
        sender.spigot().sendMessage(tabs);
        ChatUtil.sectionBreak(sender);
        if (entries.isEmpty()) {
            sender.sendMessage(UiColors.MUTED + (catalog ? "No abilities in this tab." : "No learned abilities in this tab."));
            return;
        }
        for (var a : entries.subList(window.first(), window.end())) {
            // Isolate name formatting from status badges and bind buttons on the same row.
            var name = new TextComponent();
            name.addExtra(abilityLabel(a));
            if (sender.hasPermission("bending.command.help")) {
                name.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + a.getName()));
            }
            var hover = new StringBuilder(Objects.toString(a.getDescription(), ""));
            String instructions = Objects.toString(a.getInstructions(), "");
            if (!instructions.isBlank() && !instructions.equalsIgnoreCase(hover.toString())) {
                if (!hover.isEmpty()) hover.append("\n");
                hover.append(UiColors.TITLE).append("Usage: ").append(UiColors.TEXT).append(instructions);
            }
            for (String line : AbilityModeHelp.lines(sender, a, bp)) hover.append("\n").append(line);
            if (a instanceof ComboAbility) {
                for (String line : HelpCommand.recipeLines(a.getName())) hover.append("\n").append(line);
            }
            if (a instanceof TeamComboAbility) badge(name, "Team Combo", UiColors.POSITIVE);
            if (bp != null && !known.test(a)) {
                badge(name, "Unavailable", UiColors.WARNING);
            } else {
                var liveBranch227 = BloodGate.ListCommand_execute_branch8.observe(bp != null);
                if (liveBranch227.probe == 2) liveBranch227 = liveBranch227.observe(a instanceof ComboAbility);
                if (liveBranch227.accept()) {
                if (HelpCommand.automatic(a.getName()) != null) {
                    badge(name, "Automatic", UiColors.SETTING);
                    if (!comboEnabled.test(a)) badge(name, "Unavailable", UiColors.WARNING);
                } else {
                    var liveBranch228 = BloodGate.ListCommand_execute_branch9.observe(player != null);
                    if (liveBranch228.probe == 2) liveBranch228 = liveBranch228.observe(ComboManager.canDebugBind(player, a));
                    if (liveBranch228.probe == 3) liveBranch228 = liveBranch228.observe(com.projectsevenhavens.object.Preset.editingMode(player));
                    if (liveBranch228.accept()) {
                        name.addExtra(HelpCommand.debugBind(a));
                    }
                    missingBinds(bp, a).ifPresent(missing -> {
                        if (!missing.isEmpty()) badge(name, "Bind " + String.join(", ", missing), UiColors.WARNING);
                        else if (comboEnabled.test(a)) badge(name, "Binds ready", UiColors.POSITIVE);
                        else badge(name, "Unavailable", UiColors.WARNING);
                    });
                    if (a.getName().equals("EarthDome")) {
                        CoreAbility projected = CoreAbility.getAbility("EarthDomeOthers");
                        if (projected != null && projected.isEnabled() && known.test(projected)) {
                            missingBinds(bp, projected).ifPresent(missing -> {
                                if (!missing.isEmpty()) hover.append("\nProjected · Bind ").append(String.join(", ", missing));
                                else hover.append(comboEnabled.test(projected) ? "\nProjected binds ready" : "\nProjected · Unavailable");
                            });
                        }
                    }
                }
            } else {
                var liveBranch229 = BloodGate.ListCommand_execute_branch10.observe(bp != null);
                if (liveBranch229.probe == 2) liveBranch229 = liveBranch229.observe(a instanceof PassiveAbility);
                if (liveBranch229.accept()) {
                name.addExtra(PassiveCommand.status(player, bp, a, PassiveCommand.View.BROWSER));
            }
            }
            }
            name.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(TextComponent.fromLegacyText(UiColors.TEXT + hover.toString()))));
            sender.spigot().sendMessage(name);
        }
        var footer = UiColors.text(selected, UiColors.TITLE);
        badge(footer, page + "/" + pages, UiColors.MUTED);
        if (page > 1) footer.addExtra(link("  Previous", prefix + (page - 1) + " " + filter));
        if (page < pages) footer.addExtra(link("  Next", prefix + (page + 1) + " " + filter));
        sender.spigot().sendMessage(footer);
    }

    // Filtering, combo sorting and hover text must see the same membership during this command.
    // Existing links can substitute for membership only. A preview never calls binding hooks.
    private static Predicate<CoreAbility> knownAbilities(Player player, BendingPlayer bender) {
        if (bender == null) return ability -> false;
        // A wrapper answers permissions. The connected player owns the links and hotbar.
        Player session = bender.getPlayer();
        boolean showLoans = !bender.isPermaRemoved() && !Commands.isToggledForAll && bender.isToggled() && bender.canBendInWorld();
        Set<Element> borrowed = showLoans ? TrueConnections.displayedElements(session) : Set.of();
        Predicate<CoreAbility> primal = showLoans ? PrimalConnectionLease.displayedLoans(session) : ability -> false;
        int[] checks = new int[7];
        int count = BloodRules.registergate_catalog(showLoans, checks);
        var results = new IdentityHashMap<CoreAbility, Boolean>();
        return ability -> results.computeIfAbsent(ability, move -> {
            Element element = null;
            for (int i = 0; i < count; i++) {
                int step = checks[i];
                if (step == BloodRules.REGISTERGATE_OP_PASSIVE) {
                    if (move instanceof PassiveAbility) return PassiveCommand.available(player, bender, move);
                    continue;
                }
                boolean passed = switch (Math.abs(step)) {
                    case BloodRules.REGISTERGATE_OP_WILDS -> com.projectsevenhavens.wilds.Wilds.permits(player, move);
                    case BloodRules.REGISTERGATE_OP_PERMISSION -> player.hasPermission("bending.ability." + move.getName());
                    case BloodRules.REGISTERGATE_OP_OWNED -> {
                        element = move.getElement();
                        yield bender.hasElement(element);
                    }
                    case BloodRules.REGISTERGATE_OP_AVATAR -> move instanceof AvatarAbility avatar && !avatar.requireAvatar();
                    case BloodRules.REGISTERGATE_OP_LOAN -> borrowed.contains(element) || primal.test(move);
                    case BloodRules.REGISTERGATE_OP_TOGGLED -> bender.isElementToggled(element);
                    default -> throw new IllegalStateException("Unknown ability listing check");
                };
                if (passed == (step > 0)) return passed;
            }
            return false;
        });
    }

    private static java.util.Optional<List<String>> missingBinds(BendingPlayer bender, CoreAbility combo) {
        if (HelpCommand.automatic(combo.getName()) != null) return java.util.Optional.empty();
        var recipe = ComboManager.getComboAbilities().get(combo.getName());
        if (recipe == null) return java.util.Optional.empty();
        Set<String> bound = new HashSet<>();
        bender.savedBinds().values().stream()
                .filter(Objects::nonNull).map(n -> n.toLowerCase(Locale.ROOT)).forEach(bound::add);
        List<String> names = new ArrayList<>();
        var first = recipe.getAbilities();
        var second = recipe.getAlternateAbilities();
        if (first != null) first.forEach(step -> names.add(step.getAbilityName()));
        int split = names.size();
        if (second != null) second.forEach(step -> names.add(step.getAbilityName()));
        // Binding checks ignore case, while duplicate steps use the original exact spelling.
        var ids = new java.util.HashMap<String, Integer>();
        int[] steps = new int[names.size()], selected = new int[names.size()];
        for (int i = 0; i < steps.length; i++) {
            String name = names.get(i);
            if (!bound.contains(name.toLowerCase(Locale.ROOT))) steps[i] = ids.computeIfAbsent(name, n -> ids.size() + 1);
        }
        int count = BloodRules.chat_missing(steps, split, new int[ids.size() + 1], selected);
        if (count < 0) return java.util.Optional.empty();
        return java.util.Optional.of(java.util.stream.IntStream.range(0, count).mapToObj(i -> names.get(selected[i])).toList());
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!sender.hasPermission("bending.command.list")) return List.of();
        if (args.isEmpty()) {
            var elements = Stream.concat(roots(), Arrays.stream(Element.getAllSubElements()));
            return Stream.of(elements.map(Element::getName), TABS.stream(), DisplayCommand.abbreviationNames().stream(),
                    Stream.of("all", "abilities", "active", "actives", "combo", "passive", "catalog", "learned"))
                    .flatMap(stream -> stream).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        var words = expand(args);
        if (words.stream().anyMatch(word -> word.equalsIgnoreCase("catalog") || word.equalsIgnoreCase("learned"))) return List.of();
        if (words.size() == 1 && tabName(words.getFirst()) == null && !words.getFirst().matches("[0-9]+")) {
            if (!accepts(args)) return List.of();
            return Stream.concat(TABS.stream().filter(t -> !words.getFirst().equals("active")
                    || !(t.equals("Combos") || t.equals("Passives"))), Stream.of("catalog", "learned")).toList();
        }
        return words.size() <= 3 ? List.of("catalog", "learned") : List.of();
    }
}
