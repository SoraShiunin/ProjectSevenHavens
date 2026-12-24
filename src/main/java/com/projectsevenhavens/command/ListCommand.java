package com.projectsevenhavens.command;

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
        if (saved == null || !player.hasPermission("bending.command.list")) return;
        String[] parts = saved.split(" ");
        if (parts.length == 4 && parts[1].equals("Passives")) execute(player, List.of(parts));
    }

    private String category(CoreAbility ability) {
        if (ability instanceof ComboAbility) return "Combos";
        if (ability instanceof PassiveAbility) return "Passives";
        return categories.getString(ability.getName().toLowerCase(Locale.ROOT), ability.isHarmlessAbility() ? "Utility" : "Combat");
    }

    static TextComponent abilityLabel(CoreAbility ability) {
        var label = UiColors.text(ability.getElement().withIcon(ability.getName()), ability.getElement().getColor());
        if (ability instanceof ComboAbility || ability instanceof TeamComboAbility) label.setUnderlined(true);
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
        if (tabName(scope) == null) {
            for (String suffix : List.of("combos", "combo", "passives", "passive")) {
                if (!scope.endsWith(suffix)) continue;
                words.add(1, tabName(suffix));
                scope = scope.substring(0, scope.length() - suffix.length());
                break;
            }
        }
        String key = switch (scope) {
            case "all", "abilities" -> "all";
            case "active", "actives" -> "active";
            case "a", "airbender" -> "air";
            case "av", "avy", "aang", "korra" -> "avatar";
            case "w", "waterbender" -> "water";
            case "f", "firebender" -> "fire";
            case "e", "earthbender" -> "earth";
            case "c", "chiblocking", "chiblocker" -> "chi";
            case "fl" -> "flight";
            case "sp", "spiritualprojection" -> "spiritual";
            case "bb" -> "blood";
            case "ib" -> "ice";
            case "mb" -> "metal";
            case "lb" -> "lava";
            case "sb" -> "sand";
            case "cb" -> "combustion";
            default -> scope.endsWith("bending") && Element.getElement(scope) == null
                    ? scope.substring(0, scope.length() - "bending".length()) : scope;
        };
        words.set(0, key);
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
        if (!words.isEmpty() || element == null && !all && !activeOnly || page < 1) { help(sender, false); return; }
        String scope = all ? "all" : activeOnly ? "active" : element.getName();
        var bp = ChatUtil.viewerProfile(player);
        if (player != null && bp == null && !catalog) {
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
        String selected = tab == null ? TABS.stream().filter(t -> abilities.stream().anyMatch(a -> category(a).equals(t))).findFirst().orElse("Combat") : tab;
        var entries = abilities.stream().filter(a -> category(a).equals(selected)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        // Check the shared gates without invoking admission hooks or trying to start a combo.
        boolean combosEnabled = bp != null && selected.equals("Combos") && !bp.isPermaRemoved()
                && !Commands.isToggledForAll && bp.isToggled() && bp.canBendInWorld() && !bp.isChiBlocked();
        Predicate<CoreAbility> comboEnabled = a -> combosEnabled && bp.isElementToggled(a.getElement());
        if (bp != null && selected.equals("Combos")) {
            entries.sort(Comparator.comparingInt(a -> !known.test(a) ? 2
                    : comboEnabled.test(a) && missingBinds(bp, a).filter(List::isEmpty).isPresent() ? 0 : 1));
        }
        int pages = Math.max(1, (entries.size() + 7) / 8);
        page = Math.min(page, pages);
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
        if (player != null && player.hasPermission("bending.command.display")) {
            nav.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
            var binds = UiColors.text("My binds", UiColors.POSITIVE);
            binds.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b display binds"));
            nav.addExtra(binds);
        }
        sender.spigot().sendMessage(nav);
        if (all || element != null) {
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
            if (activeOnly && (t.equals("Combos") || t.equals("Passives"))) continue;
            long count = abilities.stream().filter(a -> category(a).equals(t)).count();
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
        for (var a : entries.subList((page - 1) * 8, Math.min(page * 8, entries.size()))) {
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
            } else if (bp != null && a instanceof ComboAbility) {
                if (HelpCommand.automatic(a.getName()) != null) {
                    badge(name, "Automatic", UiColors.SETTING);
                    if (!comboEnabled.test(a)) badge(name, "Unavailable", UiColors.WARNING);
                } else {
                    if (player != null && ComboManager.canDebugBind(player, a)
                            && !com.projectsevenhavens.object.Preset.editingMode(player)) {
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
            } else if (bp != null && a instanceof PassiveAbility) {
                name.addExtra(PassiveCommand.status(player, bp, a, PassiveCommand.View.BROWSER));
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
        var results = new IdentityHashMap<CoreAbility, Boolean>();
        return ability -> results.computeIfAbsent(ability, move -> {
            if (move instanceof PassiveAbility) return PassiveCommand.available(player, bender, move);
            if (!com.projectsevenhavens.wilds.Wilds.permits(player, move)
                    || !player.hasPermission("bending.ability." + move.getName())) return false;
            Element element = move.getElement();
            return bender.hasElement(element) || move instanceof AvatarAbility avatar && !avatar.requireAvatar()
                    || (borrowed.contains(element) || primal.test(move)) && bender.isElementToggled(element);
        });
    }

    private static java.util.Optional<List<String>> missingBinds(BendingPlayer bender, CoreAbility combo) {
        if (HelpCommand.automatic(combo.getName()) != null) return java.util.Optional.empty();
        var recipe = ComboManager.getComboAbilities().get(combo.getName());
        if (recipe == null) return java.util.Optional.empty();
        Set<String> bound = new HashSet<>();
        bender.savedBinds().values().stream()
                .filter(Objects::nonNull).map(n -> n.toLowerCase(Locale.ROOT)).forEach(bound::add);
        return Stream.of(recipe.getAbilities(), recipe.getAlternateAbilities())
                .filter(sequence -> sequence != null && !sequence.isEmpty())
                .map(sequence -> sequence.stream().map(ComboManager.AbilityInformation::getAbilityName)
                        .distinct().filter(name -> !bound.contains(name.toLowerCase(Locale.ROOT))).toList())
                .min(Comparator.comparingInt(List::size));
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
