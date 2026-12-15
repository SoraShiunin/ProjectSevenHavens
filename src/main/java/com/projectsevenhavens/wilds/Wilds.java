package com.projectsevenhavens.wilds;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.BlockSource;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Shared settings and target checks for the returning Wilds techniques. */
public final class Wilds {
    private Wilds() {}

    private static final Map<String, String> ATTRIBUTES = new ConcurrentHashMap<>();
    private static final Map<String, String> ALIASES = Map.of(
            "whirpool", "Whirlpool", "maelstrom", "Whirlpool", "wakefishing", "Fishing",
            "waterflow", "WaterControl", "fireshivs", "FlameWelding", "meteordash", "JetsCombustion");

    public static String canonical(String name) {
        return name == null ? null : ALIASES.getOrDefault(name.toLowerCase(Locale.ROOT), name);
    }

    /** These administrative powers stay restricted even when a grant hook lends another element. */
    public static boolean permits(Player player, CoreAbility ability) {
        return switch (ability.getName()) {
            case "LandPurity", "LandCorruption" -> player.isOp();
            case "EnergySever" -> player.isOp() && player.hasPermission("bending.avatar");
            case "EnergySeal", "ElementSphere", "EnergyBeam", "SpiritAvatar" -> player.hasPermission("bending.avatar");
            default -> true;
        };
    }

    private static String key(CoreAbility ability, String attribute) {
        Element element = ability.getElement();
        if (element instanceof Element.SubElement sub) element = sub.getParentElement();
        String field = ATTRIBUTES.computeIfAbsent(attribute, code -> {
            StringBuilder result = new StringBuilder();
            for (String part : code.split("-")) {
                if (!part.isEmpty()) result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
            return result.toString();
        });
        return "Abilities." + element.getName() + (ability instanceof PassiveAbility ? ".Passive." : ".")
                + ability.getName() + "." + field;
    }

    public static double number(CoreAbility ability, String attribute, double fallback) {
        // Bukkit's explicit fallback overload skips bundled defaults on first boot.
        Object raw = CoreAbility.getConfig().get(key(ability, attribute));
        double value = raw instanceof Number number ? number.doubleValue() : fallback;
        return com.projectsevenhavens.firebending.passive.FieryCalm.scale(ability, attribute,
                Double.isFinite(value) ? value : fallback);
    }

    public static int ticks(CoreAbility ability, String attribute, int fallback) {
        return (int) Math.clamp(Math.round(number(ability, attribute, fallback)), 0L, Integer.MAX_VALUE);
    }

    public static boolean flag(CoreAbility ability, String attribute, boolean fallback) {
        Object raw = CoreAbility.getConfig().get(key(ability, attribute));
        if (raw instanceof Boolean b) return b;
        return raw instanceof Number n ? n.doubleValue() > 0 : fallback;
    }

    public static long cooldown(CoreAbility ability, long fallbackMillis) {
        return Math.max(0, Math.round(number(ability, "cooldown", fallbackMillis)));
    }

    public static ArrayList<AbilityInformation> recipe(CoreAbility ability) {
        return ComboUtil.generateCombinationFromList((ComboAbility) ability,
                CoreAbility.getConfig().getStringList(key(ability, "combination")));
    }

    /** Unfriendly effects use the same team, world and immunity rules as an ordinary direct hit. */
    public static boolean hostile(CoreAbility ability, LivingEntity target) {
        return hostile(ability, ability.getPlayer(), target);
    }

    /** Passive listeners receive the registered ability and the real attacker separately. */
    public static boolean hostile(CoreAbility ability, Player player, LivingEntity target) {
        if (player == null || !player.isOnline() || player.isDead() || target == null || target.equals(player)
                || target.getWorld() != player.getWorld() || !target.isValid() || target.isDead()
                || target.isInvulnerable() || target.hasMetadata("BendingImmunity")
                || !BlockSource.loaded(target.getLocation()) || BendingBoardManager.isTeammate(player, target)) return false;
        if (target instanceof Player other && (!other.isOnline() || !player.getWorld().getPVP() || !player.canSee(other)
                || other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR
                || Commands.invincible.contains(other.getName()))) return false;
        return !RegionProtection.isRegionProtected(player, player.getLocation(), ability)
                && !RegionProtection.isRegionProtected(player, target.getLocation(), ability);
    }
}
