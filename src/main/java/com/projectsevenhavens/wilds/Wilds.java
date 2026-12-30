package com.projectsevenhavens.wilds;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

    private static final Map<String, Integer> REQUIREMENTS = new ConcurrentHashMap<>();
    private static final Map<String, String> ATTRIBUTES = new ConcurrentHashMap<>();
    public static String canonical(String name) {
        if (name == null) return null;
        return switch (BloodRules.hostile_alias(name.toLowerCase(Locale.ROOT).chars().toArray())) {
            case 1 -> "Whirlpool";
            case 2 -> "Fishing";
            case 3 -> "WaterControl";
            case 4 -> "FlameWelding";
            case 5 -> "JetsCombustion";
            default -> name;
        };
    }

    /** These administrative powers stay restricted even when a grant hook lends another element. */
    public static boolean permits(Player player, CoreAbility ability) {
        String name = ability.getName();
        if (name.length() > 14) return true;
        if (REQUIREMENTS.size() > 512) REQUIREMENTS.clear();
        int required = REQUIREMENTS.computeIfAbsent(name, n -> BloodRules.cosmic_permits(n.chars().toArray()));
        var decision1483 = BloodGate.Wilds_permits_decision1.observe((required & 1) == 0);
        if (decision1483.probe == 2) decision1483 = decision1483.observe(player.isOp());
        if (decision1483.probe == 3) decision1483 = decision1483.observe((required & 2) == 0);
        if (decision1483.probe == 4) decision1483 = decision1483.observe(player.hasPermission("bending.avatar"));
        return decision1483.accept();
    }

    private static String key(CoreAbility ability, String attribute) {
        Element element = ability.getElement();
        if (element instanceof Element.SubElement sub) element = sub.getParentElement();
        String field = ATTRIBUTES.computeIfAbsent(attribute, code -> {
            if (code.isEmpty()) return code;
            int[] chars = code.chars().toArray();
            int[] upper = code.chars().map(c -> Character.toUpperCase((char)c)).toArray();
            int length = BloodRules.hostile_attribute(chars, upper);
            return new String(chars, 0, length);
        });
        return "Abilities." + element.getName() + (ability instanceof PassiveAbility ? ".Passive." : ".")
                + ability.getName() + "." + field;
    }

    public static double number(CoreAbility ability, String attribute, double fallback) {
        // Bukkit's explicit fallback overload skips bundled defaults on first boot.
        Object raw = CoreAbility.getConfig().get(key(ability, attribute));
        double value = raw instanceof Number number ? number.doubleValue() : fallback;
        return com.projectsevenhavens.firebending.passive.FieryCalm.scale(ability, attribute,
                BloodRules.hostile_number(value, fallback));
    }

    public static int ticks(CoreAbility ability, String attribute, int fallback) {
        return BloodRules.tuning_ticks(number(ability, attribute, fallback));
    }

    public static boolean flag(CoreAbility ability, String attribute, boolean fallback) {
        Object raw = CoreAbility.getConfig().get(key(ability, attribute));
        if (raw instanceof Boolean b) return b;
        return BloodRules.tuning_flag(raw instanceof Number, raw instanceof Number n ? n.doubleValue() : 0, fallback);
    }

    public static long cooldown(CoreAbility ability, long fallbackMillis) {
        return BloodRules.tuning_cooldown(number(ability, "cooldown", fallbackMillis));
    }

    public static ArrayList<AbilityInformation> recipe(CoreAbility ability) {
        return ComboUtil.generateCombinationFromList((ComboAbility) ability,
                CoreAbility.getConfig().getStringList(key(ability, "combination")));
    }

    /** Unfriendly effects use the same team, world and immunity rules as an ordinary direct hit. */
    public static boolean hostile(CoreAbility ability, LivingEntity target) {
        return hostile(ability, ability.getPlayer(), target);
    }

    private static final class HitChecks {
        static final long PLAYER = BloodRules.hostile_checks(true);
        static final long MOB = BloodRules.hostile_checks(false);
    }

    /** Passive listeners receive the registered ability and the real attacker separately. */
    public static boolean hostile(CoreAbility ability, Player player, LivingEntity target) {
        long checks = target instanceof Player ? HitChecks.PLAYER : HitChecks.MOB;
        while (checks != 0) {
            boolean valid = switch ((int) checks & 15) {
                case BloodRules.HOSTILE_OP_ATTACKER -> player != null && player.isOnline() && !player.isDead();
                case BloodRules.HOSTILE_OP_DISTINCT -> target != null && !target.equals(player);
                case BloodRules.HOSTILE_OP_WORLD -> target.getWorld() == player.getWorld();
                case BloodRules.HOSTILE_OP_LIVING -> target.isValid() && !target.isDead();
                case BloodRules.HOSTILE_OP_VULNERABLE -> !target.isInvulnerable() && !target.hasMetadata("BendingImmunity");
                case BloodRules.HOSTILE_OP_LOADED -> BlockSource.loaded(target.getLocation());
                case BloodRules.HOSTILE_OP_ENEMY -> !BendingBoardManager.isTeammate(player, target);
                case BloodRules.HOSTILE_OP_OPPONENT -> {
                    Player other = (Player) target;
                    yield BloodRules.avatar_hostile(other.isOnline(), player.getWorld().getPVP(), player.canSee(other),
                            other.getGameMode() == GameMode.CREATIVE, other.getGameMode() == GameMode.SPECTATOR,
                            Commands.invincible.contains(other.getName()));
                }
                case BloodRules.HOSTILE_OP_ORIGIN -> !RegionProtection.isRegionProtected(player, player.getLocation(), ability);
                case BloodRules.HOSTILE_OP_TARGET -> !RegionProtection.isRegionProtected(player, target.getLocation(), ability);
                default -> throw new IllegalStateException("Unknown contact check");
            };
            if (!valid) return false;
            checks >>>= 4;
        }
        return true;
    }
}
