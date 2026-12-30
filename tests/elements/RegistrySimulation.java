package checks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.combo.EarthPillars;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.light.LightDome;
import com.projectsevenhavens.team.Eclipse;

/** Exercise the real metadata objects published at boot, without constructing player casts. */
final class RegistrySimulation {
    private final List<String> failures = new ArrayList<>();
    private int checks, combos, steps, multis, modes, passives, teams, tethers;

    static String run() {
        return new RegistrySimulation().inspect();
    }

    private String inspect() {
        var classes = CoreAbility.getAbilities();
        var named = CoreAbility.getAbilitiesByName();
        Comparator<CoreAbility> order = Comparator.comparing(a -> a.getClass().getName());
        classes.sort(order);
        named.sort(order);
        for (var a : classes) metadata(a);
        check("Earth", "legacy subcolor with RGB settings", () ->
                require(com.projectsevenhavens.ability.EarthAbility.getSubChatColor() == org.bukkit.ChatColor.DARK_GREEN));
        check("Fire", "legacy subcolor with RGB settings", () ->
                require(com.projectsevenhavens.ability.FireAbility.getSubChatColor() == org.bukkit.ChatColor.DARK_RED));
        check("Fire", "legacy named color preference", () -> {
            var cfg = com.projectsevenhavens.configuration.ConfigManager.getConfig();
            String key = "Properties.Chat.Colors.FireSub";
            Object previous = cfg.get(key);
            try {
                cfg.set(key, "GOLD");
                require(com.projectsevenhavens.ability.FireAbility.getSubChatColor() == org.bukkit.ChatColor.GOLD);
            } finally { cfg.set(key, previous); }
        });
        // Class-only helper casts can share another ability's command name.
        for (var a : named) {
            check(a, "name lookup", () -> require(CoreAbility.getAbility(a.getName()) == a));
            String family = a instanceof TeamComboAbility ? "team" : a instanceof ComboAbility ? "combo"
                    : a instanceof PassiveAbility ? "passive" : a instanceof MultiAbility ? "multi" : "active";
            org.bukkit.Bukkit.getLogger().info("PSH_SIM_NAME " + a.getName() + " " + family + " "
                    + a.isEnabled() + " " + a.isHiddenAbility() + " " + a.getElement().getName().replace(' ', '_'));
        }
        check("registry", "coverage", () -> require(!named.isEmpty() && combos > 0 && steps > 0
                && multis > 0 && modes > 0 && passives > 0 && teams > 0 && tethers > 0));
        for (var type : List.of(Combustion.class, Eclipse.class, EarthPillars.class, LightDome.class)) {
            check(type.getName(), "prototype present", () -> require(CoreAbility.getAbility(type) != null));
        }
        String report = "registry classes=" + classes.size() + " names=" + named.size()
                + " combos=" + combos + " steps=" + steps + " multis=" + multis + " modes=" + modes
                + " passives=" + passives + " teams=" + teams + " tethers=" + tethers
                + " checks=" + checks + " failures=" + failures.size();
        if (!failures.isEmpty()) throw new AssertionError(report + " | " + String.join(" | ", failures));
        return report;
    }

    private void metadata(CoreAbility a) {
        check(a, "class lookup", () -> require(CoreAbility.getAbility(a.getClass()) == a));
        check(a, "prototype", () -> require(a.getPlayer() == null && !a.isStarted()));
        check(a, "getName", () -> require(!a.getName().isBlank()));
        check(a, "getElement", () -> require(!a.getElement().getName().isBlank()));
        check(a, "isEnabled", a::isEnabled);
        check(a, "isHiddenAbility", a::isHiddenAbility);
        check(a, "isSneakAbility", a::isSneakAbility);
        check(a, "isHarmlessAbility", a::isHarmlessAbility);
        check(a, "isIgniteAbility", a::isIgniteAbility);
        check(a, "isExplosiveAbility", a::isExplosiveAbility);
        check(a, "getCooldown", a::getCooldown);
        // The help command accepts absent localized text.
        check(a, "getDescription", a::getDescription);
        check(a, "getInstructions", a::getInstructions);
        check(a, "activationCost", () -> price(Stamina.activationCost(a)));
        check(a, "sustainCost", () -> price(Stamina.sustainCost(a)));

        if (a instanceof AddonAbility addon) {
            check(a, "getAuthor", addon::getAuthor);
            check(a, "getVersion", addon::getVersion);
            check(a, "isDefault", addon::isDefault);
        }
        if (a instanceof PassiveAbility passive) {
            passives++;
            check(a, "isInstantiable", passive::isInstantiable);
            check(a, "isProgressable", passive::isProgressable);
        }
        if (a instanceof TeamComboAbility team) {
            teams++;
            check(a, "teamComboName", () -> require(!team.teamComboName().isBlank()));
            check(a, "soloInstructions", () -> team.soloInstructions().forEach(s -> require(!s.isBlank())));
        }
        if (a instanceof ComboAbility combo) {
            combos++;
            check(a, "getCombination", () -> {
                var recipe = combo.getCombination();
                if (recipe == null) return; // Configured or unavailable recipes may be omitted at registration.
                for (var step : recipe) {
                    steps++;
                    require(!step.getAbilityName().isBlank() && step.getClickType() != null);
                }
            });
        }
        if (a instanceof MultiAbility multi) {
            multis++;
            check(a, "getMultiAbilities", () -> {
                for (var mode : multi.getMultiAbilities()) {
                    modes++;
                    require(!mode.getName().isBlank());
                    mode.getElement();
                    mode.getAbilityColor();
                }
            });
        }

        // Other casts can require a live player, position or target for upkeep and contact.
        // These specific prototypes have a defined idle result even without field initializers.
        if (a instanceof TetherAbility) tethers++;
        if (a instanceof EarthPillars || a instanceof LightDome || a instanceof TetherAbility) {
            check(a, "consumesSustainedStamina", () -> require(!a.consumesSustainedStamina()));
        }
        if (a instanceof Combustion combustion) {
            check(a, "isPreparing", () -> require(!combustion.isPreparing()));
            check(a, "isCollidable", () -> require(!combustion.isCollidable()));
        }
        if (a instanceof Eclipse eclipse) {
            check(a, "material", () -> require(eclipse.material(eclipse, null) == ElementalPart.NONE));
        }
    }

    private void check(CoreAbility ability, String query, Runnable body) {
        check(ability.getClass().getName(), query, body);
    }

    private void check(String type, String query, Runnable body) {
        checks++;
        try {
            body.run();
        } catch (Exception | LinkageError | AssertionError failure) {
            String where = "";
            for (var frame : failure.getStackTrace()) {
                if (frame.getClassName().startsWith("com.projectsevenhavens.")) {
                    where = " at " + frame;
                    break;
                }
            }
            failures.add(type + "." + query + " " + failure + where);
        }
    }

    private static void price(double amount) {
        if (!Double.isFinite(amount) || amount < 0) throw new AssertionError("invalid cost " + amount);
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("invalid registry value");
    }
}
