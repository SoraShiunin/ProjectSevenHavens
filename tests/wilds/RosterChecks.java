package checks;

import static com.projectsevenhavens.Element.*;
import static java.util.Map.entry;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.SubAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;

/** Expected public names and stock controls, independent of the plugin's own registry and defaults. */
final class RosterChecks {
    private record Row(Element element, String tab, String... names) {}
    private static final List<Row> ROSTER = List.of(
            new Row(AIR, "Combat", "AirBlade", "AirKick", "DeflectStance", "GaleGust"),
            new Row(AIR, "Movement", "AirGlide"),
            new Row(AIR, "Utility", "Meditate"),
            new Row(AIR, "Combos", "AirSlam", "AirSpin", "Tailwind"),
            new Row(AIR, "Passives", "QuietStep"),
            new Row(SOUND, "Combat", "SonicBlast"),
            new Row(FLIGHT, "Combos", "SwiftStream"),
            new Row(SPIRITUAL, "Utility", "SpiritScout", "Taming", "WhistleCall"),
            new Row(WATER, "Combat", "LandCorruption", "LandPurity", "Stream", "Whip"),
            new Row(WATER, "Movement", "CurrentSkiff"),
            new Row(WATER, "Utility", "Fishing", "TideParcel"),
            new Row(WATER, "Combos", "Whirlpool", "WaterControl"),
            new Row(WATER, "Passives", "Hydrojet", "WaterAffinity"),
            new Row(ICE, "Combat", "IceClaws", "IceWall"),
            new Row(ICE, "Utility", "ShapeIce"),
            new Row(ICE, "Combos", "FlashFreeze", "IceWalk"),
            new Row(PLANT, "Combat", "PlantWhip", "Sprout"),
            new Row(PLANT, "Utility", "Reshape"),
            new Row(BLOOD, "Combat", "BloodControl", "BloodRip"),
            new Row(BLOOD, "Combos", "Siphon"),
            new Row(EARTH, "Combat", "EarthKick", "EarthLaunch", "EarthLine", "EarthShard"),
            new Row(EARTH, "Movement", "Dig", "EarthMole"),
            new Row(EARTH, "Utility", "Bulldoze", "OrePull", "Repressure", "ShapeEarth"),
            new Row(EARTH, "Combos", "Crevice", "EarthSphere", "Toss"),
            new Row(SAND, "Combat", "SandDome", "SandSurge"),
            new Row(METAL, "Combat", "MetalGloves", "MetalStrips", "Shrapnel"),
            new Row(METAL, "Utility", "QuickWeld"),
            new Row(LAVA, "Combat", "Fissure", "LavaDisc", "LavaFlux", "LavaThrow"),
            new Row(FIRE, "Combat", "FireComet"),
            new Row(FIRE, "Movement", "Jets"),
            new Row(FIRE, "Utility", "ChiReading", "FlameWelding", "HeatRelay", "InnerWarmth"),
            new Row(FIRE, "Combos", "Evaporate", "FireWave", "FlameBreath", "FlameRush", "RagingFire", "TurboJet"),
            new Row(FIRE, "Passives", "FieryCalm", "FieryRage"),
            new Row(LIGHTNING, "Combat", "ChargeBolt", "Electrify"),
            new Row(COMBUSTION, "Movement", "JetsCombustion"),
            new Row(BLUE_FIRE, "Utility", "SuperHeat"),
            new Row(CHI, "Combat", "Backstab", "Bola", "Jab"),
            new Row(CHI, "Movement", "NinjaStance"),
            new Row(CHI, "Utility", "QuickHands"),
            new Row(CHI, "Combos", "FlyingKick", "WeakeningJab"),
            new Row(CHI, "Passives", "Camouflage", "Dodging", "KyoshiArts", "TrainedBody", "WeaponProspector"),
            new Row(DAGGERS, "Combat", "DaggerThrow"),
            new Row(AVATAR, "Combat", "ElementSphere", "EnergyBeam"),
            new Row(AVATAR, "Passives", "SpiritAvatar"),
            new Row(ENERGY, "Combat", "EnergySeal", "EnergySever"));

    private static final Set<String> OP_ONLY = Set.of("LandCorruption", "LandPurity", "EnergySever");
    private static final List<String> SHAPES = List.of("Block", "Wall", "Platform", "Pillar", "Ramp",
            "PushPull", "ControlBlock", "Undo", "Exit");
    private static final Map<String, List<String>> BARS = Map.of(
            "ShapeIce", SHAPES, "ShapeEarth", SHAPES,
            "BloodControl", List.of("Add", "Fight", "Hurt", "Weaken", "Control", "Mapping", "PassOut", "Kill", "Exit"),
            "Reshape", List.of("Fertile", "Path", "Boost", "Regrow", "Prune", "Bloom", "Exit"),
            "ElementSphere", List.of("Air", "Earth", "Fire", "Water", "Stream", "Ending"));

    private static final Map<String, String> RECIPES = Map.ofEntries(
            entry("AirSlam", "AirSwipe:SHIFT_DOWN AirBlast:SHIFT_UP AirBlast:SHIFT_DOWN"),
            entry("AirSpin", "AirBlast:SHIFT_DOWN AirSuction:SHIFT_UP AirSuction:SHIFT_DOWN"),
            entry("Tailwind", "AirBlast:SHIFT_DOWN AirBurst:SHIFT_UP"),
            entry("SwiftStream", "Flight:SHIFT_DOWN Flight:SHIFT_UP Flight:SHIFT_DOWN Flight:SHIFT_UP"),
            entry("Whirlpool", "PhaseChange:SHIFT_DOWN Torrent:LEFT_CLICK Torrent:LEFT_CLICK"),
            entry("WaterControl", "WaterManipulation:SHIFT_DOWN WaterManipulation:SHIFT_UP Torrent:SHIFT_DOWN "
                    + "Torrent:SHIFT_UP Torrent:SHIFT_DOWN WaterManipulation:SHIFT_UP"),
            entry("FlashFreeze", "WaterManipulation:LEFT_CLICK PhaseChange:SHIFT_DOWN"),
            entry("IceWalk", "PhaseChange:RIGHT_CLICK PhaseChange:RIGHT_CLICK PhaseChange:RIGHT_CLICK"),
            entry("Siphon", "HealingWaters:LEFT_CLICK Bloodbending:LEFT_CLICK"),
            entry("Crevice", "Collapse:RIGHT_CLICK Shockwave:SHIFT_DOWN Shockwave:SHIFT_UP Shockwave:SHIFT_DOWN"),
            entry("EarthSphere", "EarthSurf:SHIFT_DOWN EarthArmor:SHIFT_UP"),
            entry("Toss", "EarthBlast:LEFT_CLICK EarthBlast:SHIFT_DOWN Catapult:SHIFT_UP"),
            entry("Evaporate", "FireBlast:SHIFT_DOWN FireBlast:SHIFT_UP FireBlast:SHIFT_DOWN HeatControl:SHIFT_UP"),
            entry("FireWave", "HeatControl:SHIFT_DOWN HeatControl:SHIFT_UP HeatControl:SHIFT_DOWN HeatControl:SHIFT_UP WallOfFire:SHIFT_DOWN"),
            entry("FlameBreath", "FireBlast:SHIFT_DOWN FireBlast:SHIFT_UP HeatControl:SHIFT_DOWN"),
            entry("FlameRush", "FireBurst:SHIFT_DOWN FireBurst:LEFT_CLICK FireBurst:SHIFT_UP FireBlast:SHIFT_DOWN FireBlast:SHIFT_UP"),
            entry("RagingFire", "FireBlast:LEFT_CLICK FireBlast:LEFT_CLICK Blaze:LEFT_CLICK"),
            entry("TurboJet", "HeatControl:SHIFT_DOWN Jets:SHIFT_UP"),
            entry("FlyingKick", "SwiftKick:SHIFT_DOWN SwiftKick:LEFT_CLICK"),
            entry("WeakeningJab", "Jab:LEFT_CLICK Jab:LEFT_CLICK Jab:RIGHT_CLICK_ENTITY"));

    static void plan(WildsCheck q) {
        q.group("Wilds registry");
        q.once("native classes, elements and ability kinds", () -> registry(q));
        q.group("Wilds catalog");
        for (String tab : List.of("Combat", "Movement", "Utility", "Combos", "Passives")) {
            q.once(tab + " help links and cards", () -> catalog(q, tab));
        }
        q.once("legacy help names open the canonical card", () -> Map.of(
                "Whirpool", "Whirlpool", "Maelstrom", "Whirlpool", "WakeFishing", "Fishing",
                "WaterFlow", "WaterControl", "FireShivs", "FlameWelding", "MeteorDash", "JetsCombustion")
                .forEach((alias, name) -> q.require(reply(q, "help", alias).commands.contains("/b bind " + name),
                        "wrong help target " + alias)));
        q.group("Wilds permissions");
        q.once("operator grants and bind suggestions", () -> access(q, true));
        q.once("ordinary grants, recipes and Avatar opt-in", () -> ordinary(q));
        q.group("Wilds overlays");
        BARS.forEach((name, modes) -> q.once(name + " hotbar permissions and restoration", () -> overlay(q, name, modes)));
    }

    private static void registry(WildsCheck q) {
        var names = new HashSet<String>();
        var types = new HashSet<Class<?>>();
        var topics = ProjectSevenHavens.plugin.getCommand("projectsevenhavens").tabComplete(q.one, "b", new String[]{"help", ""});
        for (Row row : ROSTER) for (String name : row.names) {
            CoreAbility a = CoreAbility.getAbility(name);
            q.require(a != null && a.isEnabled() && name.equals(a.getName()) && names.add(name),
                    "missing, disabled or misnamed " + name);
            q.require(topics.contains(name), "missing help topic " + name);
            q.require(!(a instanceof AddonAbility) && a.getClass().getSimpleName().equals(name)
                    && types.add(a.getClass()) && CoreAbility.getAbility(a.getClass()) == a, "class " + name);
            q.require(a.getElement() == row.element && (a instanceof SubAbility) == (row.element instanceof SubElement),
                    name + " expected " + row.element.getName() + ", got " + a.getElement());
            boolean passive = row.tab.equals("Passives");
            q.require((a instanceof PassiveAbility) == passive && a.isHiddenAbility() == passive
                    && (a instanceof ComboAbility) == row.tab.equals("Combos")
                    && (a instanceof ComboAbility) == RECIPES.containsKey(name)
                    && (a instanceof MultiAbility) == BARS.containsKey(name), "ability kind " + name);
            if (passive) q.require(PassiveManager.getPassives().get(name) == a
                    && PassiveManager.getPassiveClasses().get((PassiveAbility) a) == a.getClass(), "passive " + name);
            q.require(Bukkit.getPluginManager().getPermission("bending.ability." + name) != null, "undeclared " + name);
        }
        // Count only this fixture's expected names, never the server's entire registry.
        q.require(names.size() == 96 && names.containsAll(BARS.keySet()) && names.containsAll(RECIPES.keySet()),
                "incomplete fixture " + names.size());
        q.log("ROSTER names=" + names.size() + " classes=" + types.size());
    }

    private static void access(WildsCheck q, boolean op) {
        q.require(q.one.isOp() == op, "wrong fixture operator status");
        var choices = ProjectSevenHavens.plugin.getCommand("projectsevenhavens").tabComplete(q.one, "b", new String[]{"bind", ""});
        for (Row row : ROSTER) for (String name : row.names) {
            boolean allowed = op || (row.element != AVATAR && row.element != ENERGY && !OP_ONLY.contains(name));
            CoreAbility a = CoreAbility.getAbility(name);
            q.require(q.one.hasPermission("bending.ability." + name) == allowed && q.bp(q.one).canBindPreview(a) == allowed,
                    name + " eligibility op=" + op);
            boolean slot = allowed && !(a instanceof PassiveAbility) && (op || !(a instanceof ComboAbility));
            q.require(choices.contains(name) == slot, "bind completion " + name + " op=" + op);
            for (String mode : BARS.getOrDefault(name, List.of())) {
                String node = "bending.ability." + name + "." + mode;
                q.require(Bukkit.getPluginManager().getPermission(node) != null && q.one.hasPermission(node) == allowed,
                        "mode permission " + node + " op=" + op);
            }
        }
    }

    private static void ordinary(WildsCheck q) {
        // Only this synthetic player, synchronously, with no scheduler turn between the two changes.
        q.require(q.one.isOp(), "expected disposable operator");
        try {
            q.one.setOp(false);
            access(q, false);
            recipes(q);
            q.require(reply(q, "help", "AirBlade").commands.contains("/b bind AirBlade")
                    && !reply(q, "help", "AirSlam").commands.contains("/b bind AirSlam"), "ordinary quick bind access");
            var grant = q.one.addAttachment(q);
            try {
                grant.setPermission("bending.avatar", true);
                for (String name : List.of("EnergySeal", "ElementSphere", "SpiritAvatar", "EnergyBeam"))
                    q.require(q.bp(q.one).canBindPreview(CoreAbility.getAbility(name)), "Avatar grant " + name);
                for (String name : OP_ONLY) {
                    String node = "bending.ability." + name;
                    q.require(!q.one.hasPermission(node), "Avatar grant included " + name);
                    grant.setPermission(node, true);
                    q.require(q.one.hasPermission(node) && !q.bp(q.one).canBindPreview(CoreAbility.getAbility(name))
                            && !reply(q, "help", name).commands.contains("/b bind " + name), "operator bypass " + name);
                }
                grant.setPermission("bending.ability.AirCombo", false);
                q.require(!q.bp(q.one).canBindPreview(CoreAbility.getAbility("AirSlam"))
                        && q.bp(q.one).canBindPreview(CoreAbility.getAbility("AirBlade")), "combo permission isolation");
            } finally { q.one.removeAttachment(grant); }
        } finally {
            ComboManager.forget(q.one);
            q.one.setOp(true);
        }
    }

    private static void recipes(WildsCheck q) {
        var seen = new HashSet<String>();
        var bp = q.bp(q.one);
        RECIPES.forEach((name, expected) -> {
            var recipe = ComboManager.getComboAbilities().get(name);
            var combo = CoreAbility.getAbility(name);
            q.require(recipe != null && recipe.getComboType() == combo && bp.canBindPreview(combo)
                    && bp.isElementToggled(combo.getElement()) && !ComboManager.canDebugBind(q.one, combo),
                    "ordinary recipe eligibility " + name);
            var steps = recipe.getAbilities();
            String actual = steps.stream().map(s -> s.getAbilityName() + ":" + s.getClickType()).collect(Collectors.joining(" "));
            q.require(expected.equals(actual) && seen.add(actual), "invalid or duplicate " + name + " recipe " + actual);
            ComboManager.forget(q.one);
            for (var step : steps) {
                String key = step.getAbilityName();
                var input = CoreAbility.getAbility(key);
                q.require(input != null && key.equals(input.getName()) && !input.isHiddenAbility()
                        && !(input instanceof ComboAbility || input instanceof PassiveAbility)
                        && bp.canBindPreview(input) && bp.isElementToggled(input.getElement()), name + " missing input " + key);
                // Use fresh tick stamps. Registration happened before the clients logged in.
                ComboManager.addRecentAbility(q.one, new ComboManager.AbilityInformation(key, step.getClickType()));
            }
            var match = ComboManager.checkForValidCombo(q.one);
            q.require(match == recipe, name + " gestures resolve to " + match);
        });
        q.require(seen.size() == 20, "recipe coverage " + seen.size());
        q.log("ROSTER ordinary recipes matched=" + seen.size());
    }

    private static void overlay(WildsCheck q, String name, List<String> expected) {
        var info = MultiAbilityManager.getMultiAbility(name);
        q.require(info != null && info.getAbilities().stream().map(m -> m.getName()).toList().equals(expected),
                "wrong mode order " + name);
        q.bind(q.one, name, 5);
        var bp = q.bp(q.one);
        var saved = bp.savedBinds();
        var attachment = q.one.addAttachment(q);
        try {
            MultiAbilityManager.bindMultiAbility(q.one, name);
            q.require(MultiAbilityManager.hasMultiAbilityBound(q.one, name) && bp.savedBinds().equals(saved)
                    && q.one.getInventory().getHeldItemSlot() == 0, "overlay did not open " + name);
            for (int i = 0; i < expected.size(); i++) {
                q.require(expected.get(i).equals(ChatColor.stripColor(bp.getAbilities().get(i + 1)))
                        && MultiAbilityManager.canChangeSlot(q.one, i), name + " missing slot " + (i + 1));
            }
            int locked = expected.size() - 2;
            attachment.setPermission("bending.ability." + name + "." + expected.get(locked), false);
            q.require(!MultiAbilityManager.canChangeSlot(q.one, locked) && MultiAbilityManager.canChangeSlot(q.one, locked + 1)
                    && !MultiAbilityManager.canChangeSlot(q.one, expected.size()), "mode restriction " + name);
        } finally {
            q.one.removeAttachment(attachment);
            MultiAbilityManager.unbindMultiAbility(q.one);
        }
        q.require(!MultiAbilityManager.hasMultiAbilityBound(q.one) && bp.getAbilities().equals(saved)
                && q.one.getInventory().getHeldItemSlot() == 4, "overlay leaked into permanent binds " + name);
    }

    private static void catalog(WildsCheck q, String tab) {
        var links = new HashSet<String>();
        int limit = CoreAbility.getAbilitiesByName().size();
        for (int page = 1; ; page++) {
            q.require(page <= limit, "catalog pagination loop " + tab);
            var result = reply(q, "list", "all", tab, Integer.toString(page), "catalog");
            links.addAll(result.commands);
            if (!result.commands.contains("/b list all " + tab + " " + (page + 1) + " catalog")) break;
        }
        for (Row row : ROSTER) if (row.tab.equals(tab)) for (String name : row.names) {
            q.require(links.contains("/b help " + name), "absent from " + tab + " catalog " + name);
            var a = CoreAbility.getAbility(name);
            var card = reply(q, "help", name);
            if (!(a instanceof PassiveAbility)) {
                q.require(card.lines.stream().anyMatch(line -> line.startsWith("Stamina ") && line.contains(" · Base cooldown ")),
                        "missing base prices " + name);
                if (name.equals("AirBlade") || name.equals("AirGlide") || name.equals("AirSlam")) {
                    String price = switch (name) {
                        case "AirBlade" -> "16 · Base cooldown 0.7s";
                        case "AirGlide" -> "10 + 5/s · Base cooldown 0s";
                        default -> "60 · Base cooldown 2s";
                    };
                    q.require(card.lines.contains("Stamina " + price), "incorrect price for " + name);
                }
            }
            for (String value : new String[]{name, a.getDescription(), a.getInstructions()}) {
                q.require(value != null && !value.isBlank() && card.lines.stream().anyMatch(line -> line.contains(value)),
                        "incomplete /b help " + name + " missing " + value);
            }
            q.require(card.commands.contains("/b bind " + name) == !(a instanceof PassiveAbility), "help bind " + name);
            if (name.equals("EarthSphere")) {
                q.require(card.lines.stream().noneMatch(line -> line.contains("EarthFold"))
                        && card.lines.stream().anyMatch(line -> line.contains("EarthSurf (press sneak) > EarthArmor (release sneak)"))
                        && a.getInstructions().contains("bendable earth"), "EarthSphere controls and footing");
            }
            if (a instanceof ComboAbility) for (var step : ComboManager.getComboAbilities().get(name).getAbilities()) {
                q.require(card.lines.stream().anyMatch(line -> line.contains(step.getAbilityName() + " (")),
                        "help recipe " + name + " missing " + step.getAbilityName());
            }
            var modes = BARS.getOrDefault(name, List.of());
            for (int i = 0; i < modes.size(); i++) {
                String prefix = (i + 1) + ". ";
                String label = prefix + modes.get(i) + " · ";
                String line = card.lines.stream().filter(text -> text.startsWith(prefix)).findFirst().orElse("<absent>");
                q.require(line.startsWith(label) && !line.substring(label.length()).isBlank()
                        && !line.endsWith("Select this hotbar slot."), name + " expected " + label + "control, got " + line);
            }
        }
    }

    /** Capture command output without spamming clients. Browse as a sender so no saved page changes. */
    private static Reply reply(WildsCheck q, String... args) {
        var result = new Reply();
        Class<?> type = args[0].equals("list") ? CommandSender.class : Player.class;
        var sender = (CommandSender) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, values) -> {
            if (method.getName().equals("spigot")) return result;
            if (method.getName().equals("sendMessage")) {
                for (Object value : values) if (value instanceof String text) result.lines.add(ChatColor.stripColor(text));
                return null;
            }
            return method.invoke(q.one, values);
        });
        q.require(ProjectSevenHavens.plugin.getCommand("projectsevenhavens").execute(sender, "b", args),
                "dispatch /b " + String.join(" ", args));
        return result;
    }

    private static final class Reply extends Player.Spigot {
        final List<String> lines = new ArrayList<>();
        final Set<String> commands = new HashSet<>();

        @Override public void sendMessage(BaseComponent... parts) {
            for (var part : parts) sendMessage(part);
        }

        @Override public void sendMessage(BaseComponent part) {
            var click = part.getClickEvent();
            if (click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND) commands.add(click.getValue());
            if (part.getExtra() != null) part.getExtra().forEach(this::sendMessage);
        }
    }
}
