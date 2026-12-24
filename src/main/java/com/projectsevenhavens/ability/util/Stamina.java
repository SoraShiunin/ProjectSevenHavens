package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.UiColors;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.chiblocking.passive.TrainedBody;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.firebending.passive.FieryRage;
import com.projectsevenhavens.spirit.ability.dark.HuntStance;

public final class Stamina {
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static long tick;
    private static final Map<UUID, Meter> bars = new HashMap<>();

    // These private bars have a single writer. CraftBossBar.getTitle() converts the full
    // chat component back into legacy text, even for an idle player at full stamina.
    private static final class Meter {
        final org.bukkit.boss.BossBar bar = Bukkit.createBossBar("", BarColor.GREEN, org.bukkit.boss.BarStyle.SOLID);
        private Player viewer;
        private String title;
        private int displayed, capacity;
        private BarColor color;
        private boolean exhausted;

        void update(double current, double maximum, long tiredTicks) {
            double target = current / maximum;
            double previous = bar.getProgress();
            double delta = target - previous;
            double next = target == 0 || Math.abs(delta) < .001 ? target : previous + delta * .4;
            if (previous != next) bar.setProgress(next);
            boolean tired = tiredTicks > 0;
            BarColor tint = meterColor(target, tired);
            if (color != tint && bar.getColor() != tint) bar.setColor(tint);
            int amount = (int) Math.ceil(current), total = (int) Math.ceil(maximum);
            if (!tired && !exhausted && color == tint && displayed == amount && capacity == total) return;
            if (!tired && StaminaTitle.set(bar, meterText(tint), amount, total)) {
                title = null;
            } else {
                String text = UiColors.TEXT + "Stamina: " + meterText(tint) + amount
                        + UiColors.DIVIDER + " / " + UiColors.MUTED + total;
                if (tired) text += UiColors.DOT + UiColors.NEGATIVE + String.format(java.util.Locale.ROOT,
                        "Exhausted %.1fs", tiredTicks / 20.0);
                if (!text.equals(title)) bar.setTitle(text);
                title = text;
            }
            color = tint;
            displayed = amount;
            capacity = total;
            exhausted = tired;
        }
    }
    private static final NamespacedKey HIDE_BAR = new NamespacedKey("projectsevenhavens", "hide_stamina_bar");
    private static final NamespacedKey SAVED_STAMINA = new NamespacedKey("projectsevenhavens", "stamina_remaining");
    private static final NamespacedKey SAVED_REGENERATION = new NamespacedKey("projectsevenhavens", "stamina_regeneration_at");
    private static final NamespacedKey SAVED_EXHAUSTION = new NamespacedKey("projectsevenhavens", "stamina_exhaustion_ends");
    private static final String BYPASS_PERMISSION = "bending.stamina.bypass";

    public static boolean toggleBar(Player player) {
        var data = player.getPersistentDataContainer();
        boolean show = data.has(HIDE_BAR, org.bukkit.persistence.PersistentDataType.BYTE);
        if (show) data.remove(HIDE_BAR);
        else data.set(HIDE_BAR, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        return show;
    }

    private static boolean wantsBar(Player player) {
        return !player.getPersistentDataContainer().has(HIDE_BAR, org.bukkit.persistence.PersistentDataType.BYTE);
    }

    public static void clear() {
        bars.values().forEach(meter -> meter.bar.removeAll());
        bars.clear();
        STATES.clear();
    }

    public static void shutdown() {
        Bukkit.getOnlinePlayers().forEach(Stamina::leave);
        clear();
    }

    public static void leave(Player player) {
        UUID id = player.getUniqueId();
        State state = STATES.remove(id);
        var meter = bars.remove(id);
        if (meter != null) meter.bar.removeAll();
        if (state == null || !enabled()) return;
        var data = player.getPersistentDataContainer();
        long now = System.currentTimeMillis();
        data.set(SAVED_STAMINA, PersistentDataType.DOUBLE, state.remaining);
        data.set(SAVED_REGENERATION, PersistentDataType.LONG, deadline(now, state.recoverAt));
        data.set(SAVED_EXHAUSTION, PersistentDataType.LONG, deadline(now, state.exhaustedUntil));
    }

    private static long deadline(long now, long until) {
        long left = Math.max(0, until - tick);
        return now + Math.min(left, (Long.MAX_VALUE - now) / 50) * 50;
    }

    private static long ticksUntil(long deadline, long now) {
        return deadline <= now ? tick : tick + 1 + (deadline - now - 1) / 50;
    }

    private static State state(Player player) {
        UUID id = player.getUniqueId();
        State state = STATES.get(id);
        if (state != null || !enabled()) return state;
        return restore(player, id);
    }

    private static State restore(Player player, UUID id) {
        var data = player.getPersistentDataContainer();
        Double saved = data.get(SAVED_STAMINA, PersistentDataType.DOUBLE);
        if (saved == null) return null;
        long restoreAt = data.getOrDefault(SAVED_REGENERATION, PersistentDataType.LONG, 0L);
        long exhaustedUntil = data.getOrDefault(SAVED_EXHAUSTION, PersistentDataType.LONG, 0L);
        data.remove(SAVED_STAMINA);
        data.remove(SAVED_REGENERATION);
        data.remove(SAVED_EXHAUSTION);
        long now = System.currentTimeMillis();
        double elapsed = Math.max(0, now - Math.max(restoreAt, exhaustedUntil)) / 1000.0;
        State state = new State();
        state.remaining = Double.isFinite(saved)
                ? Math.clamp(saved + elapsed * amount("RegenerationPerSecond"), 0, maximum()) : maximum();
        state.recoverAt = ticksUntil(restoreAt, now);
        state.exhaustedUntil = exhaustedUntil > now ? ticksUntil(exhaustedUntil, now) : 0;
        STATES.put(id, state);
        return state;
    }

    private static void updateBars(double limit) {
        if (!ConfigManager.staminaConfig.get().getBoolean("ShowBossBar")) {
            bars.values().forEach(meter -> meter.bar.removeAll());
            bars.clear();
            return;
        }
        bars.entrySet().removeIf(entry -> {
            if (entry.getValue().viewer == Bukkit.getPlayer(entry.getKey())) return false;
            entry.getValue().bar.removeAll();
            return true;
        });
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (!wantsBar(player)) {
                Meter hidden = bars.remove(id);
                if (hidden != null) hidden.bar.removeAll();
                continue;
            }
            var meter = bars.computeIfAbsent(id, ignored -> new Meter());
            State state = STATES.get(id); // tick has already restored every online player.
            double current = state == null ? limit : Math.min(state.remaining, limit);
            long tiredTicks = state != null && state.exhaustedUntil > tick
                    && !player.hasPermission(BYPASS_PERMISSION) ? state.exhaustedUntil - tick : 0;
            // The first add already includes progress, style and title. Prepare those values
            // before attaching the viewer so a new or re-enabled bar needs only one packet.
            meter.update(current, limit, tiredTicks);
            if (meter.viewer != player) {
                meter.bar.addPlayer(player);
                meter.viewer = player;
            }
        }
    }

    private static BarColor meterColor(double fraction, boolean exhausted) {
        if (exhausted || fraction <= .2) return BarColor.RED;
        return fraction <= .5 ? BarColor.YELLOW : BarColor.GREEN;
    }

    private static net.md_5.bungee.api.ChatColor meterText(BarColor color) {
        return switch (color) {
            case RED -> UiColors.NEGATIVE;
            case YELLOW -> UiColors.WARNING;
            default -> UiColors.POSITIVE;
        };
    }

    public static net.md_5.bungee.api.ChatColor displayColor(Player player) {
        return meterText(meterColor(remaining(player) / maximum(), exhausted(player)));
    }

    private Stamina() {}

    private static final class State {
        double remaining = maximum();
        long recoverAt;
        long exhaustedUntil;
    }

    public static boolean enabled() {
        return ConfigManager.staminaConfig.get().getBoolean("Enabled");
    }

    public static double maximum() {
        return Math.max(1, amount("Maximum"));
    }

    public static double remaining(Player player) {
        State state = state(player);
        return state == null ? maximum() : Math.min(state.remaining, maximum());
    }

    public static boolean exhausted(Player player) {
        if (player == null || !enabled() || player.hasPermission(BYPASS_PERMISSION)) return false;
        State state = state(player);
        return state != null && state.exhaustedUntil > tick;
    }

    /** Report the normal activation budget without spending it or triggering exhaustion. */
    public static boolean canAffordActivation(Player player, CoreAbility ability) {
        if (!enabled() || player.hasPermission(BYPASS_PERMISSION) || ability instanceof PassiveAbility || ability.isHiddenAbility()) return true;
        double cost = amount("Abilities." + ability.getName() + ".Activation")
                * com.projectsevenhavens.spirit.ability.dark.HuntStance.activeCostMultiplier(player);
        return remaining(player) + 1e-9 >= cost;
    }

    /** Base prices for help. They use the same live settings as spend, without pricing perks or bypass. */
    public static double activationCost(CoreAbility ability) {
        return amount("Abilities." + ability.getName() + ".Activation");
    }

    public static double sustainCost(CoreAbility ability) {
        return amount("Abilities." + ability.getName() + ".PerSecond");
    }

    public static boolean spend(CoreAbility ability, boolean sustaining) {
        return spend(ability, sustaining ? "PerSecond" : "Activation", sustaining ? 0.05 : 1);
    }

    /** A mode or a secondary action with its own configured, possibly fractional price. */
    public static boolean spendAmount(CoreAbility ability, double cost) {
        if (ability == null || !Double.isFinite(cost) || cost < 0 || !Bukkit.isPrimaryThread()) return false;
        Player player = ability.getPlayer();
        if (player == null || !player.isOnline() || player.isDead()) return false;
        return !enabled() || ability instanceof PassiveAbility || ability.isHiddenAbility()
                || player.hasPermission(BYPASS_PERMISSION) || spend(player, cost);
    }

    public static boolean spendForAction(CoreAbility ability, String action) {
        return spendForAction(ability, action, 1);
    }

    /** Debit all units as a single transaction, e.g. one tick for several controlled mobs. */
    public static boolean spendForAction(CoreAbility ability, String action, int units) {
        if (units < 0) throw new IllegalArgumentException("Negative action count");
        return units == 0 || spend(ability, action, units);
    }

    private static boolean spend(CoreAbility ability, String costKey, double multiplier) {
        Player player = ability.getPlayer();
        if (player == null || !enabled() || ability instanceof PassiveAbility || ability.isHiddenAbility()
                || player.hasPermission(BYPASS_PERMISSION)) return true;
        return spend(player, amount("Abilities." + ability.getName() + "." + costKey) * multiplier);
    }

    public static boolean spendCombo(Player player, String combo) {
        return !enabled() || player.hasPermission(BYPASS_PERMISSION)
                || spend(player, amount("Abilities." + combo + ".Activation"));
    }

    /** The component casts already paid. Only collect the balance of the activation price. */
    public static boolean payTeam(Player opener, Player finisher, CoreAbility move, CoreAbility first, CoreAbility second) {
        if (!Bukkit.isPrimaryThread()) return false;
        if (!enabled()) return true;
        double cost = activationCost(move);
        double finishCredit = second == null || first == second ? 0 : activationCost(second);
        double firstDue = Math.max(0, cost - activationCost(first) - (opener == finisher ? finishCredit : 0));
        double secondDue = Math.max(0, cost - finishCredit);
        if (!canPayRole(opener, firstDue) || opener != finisher && !canPayRole(finisher, secondDue)) return false;
        return (opener.hasPermission(BYPASS_PERMISSION) || spend(opener, firstDue))
                && (opener == finisher || finisher.hasPermission(BYPASS_PERMISSION) || spend(finisher, secondDue));
    }

    public static boolean canPayRole(Player player, double cost) {
        return !enabled() || player.hasPermission(BYPASS_PERMISSION) || !exhausted(player)
                && remaining(player) + 1e-9 >= cost * com.projectsevenhavens.spirit.ability.dark.HuntStance.activeCostMultiplier(player);
    }

    private static void exhaust(Player player, State state) {
        ComboManager.forget(player);
        FileConfiguration config = ConfigManager.staminaConfig.get();
        state.remaining = 0;
        state.exhaustedUntil = tick + Math.clamp(config.getLong("ExhaustionTicks"), 1, Integer.MAX_VALUE);
        state.recoverAt = state.exhaustedUntil;
        int duration = (int) Math.clamp(state.exhaustedUntil - tick, 0, Integer.MAX_VALUE);
        if (duration > 0) {
            for (var effect : java.util.List.of(org.bukkit.potion.PotionEffectType.SLOWNESS,
                    org.bukkit.potion.PotionEffectType.MINING_FATIGUE)) {
                player.addPotionEffect(new org.bukkit.potion.PotionEffect(effect, duration, 9, false, false, true));
            }
            if (player.getGameMode() != org.bukkit.GameMode.CREATIVE && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
                player.setFlying(false);
                player.setAllowFlight(false);
            }
        }
        player.sendMessage(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Stamina.Exhausted", "Not enough stamina."));
    }

    private static boolean spend(Player player, double cost) {
        // All callers already checked enabled and bypass. Restore before testing exhaustion.
        State state = state(player);
        if (state != null && state.exhaustedUntil > tick) return false;
        if (cost == 0) return true;
        cost *= com.projectsevenhavens.spirit.ability.dark.HuntStance.activeCostMultiplier(player);
        if (cost == 0) {
            return true;
        }
        if (state == null) {
            state = new State();
            STATES.put(player.getUniqueId(), state);
        }
        state.remaining = Math.min(state.remaining, maximum());
        FileConfiguration config = ConfigManager.staminaConfig.get();
        if (state.remaining + 1e-9 < cost) {
            exhaust(player, state);
            return false;
        }
        state.remaining = Math.max(0, state.remaining - cost);
        state.recoverAt = Math.max(state.recoverAt, tick + Math.clamp(config.getLong("RegenerationDelayTicks"), 0, Integer.MAX_VALUE));
        return true;
    }


    /**
     * Transfer normal stamina, keeping exhaustion intact and clipping both balances.
     * Caller supplies action-specific protection and line-of-sight checks.
     */
    public static double transfer(Player donor, Player recipient, double offered, double efficiency, double reserve) {
        return transfer(donor, recipient, offered, efficiency, reserve, null);
    }

    /** Charge the first useful transfer and its activation together without breaching the donor's reserve. */
    public static double transfer(Player donor, Player recipient, double offered, double efficiency, double reserve,
                                  CoreAbility opening) {
        if (!Bukkit.isPrimaryThread() || donor == null || recipient == null || donor.getUniqueId().equals(recipient.getUniqueId())
                || !enabled() || !donor.isOnline() || !recipient.isOnline() || donor.isDead() || recipient.isDead()
                || donor.getWorld() != recipient.getWorld() || donor.getLocation().distanceSquared(recipient.getLocation()) > 1024
                || !Double.isFinite(offered) || offered <= 0 || offered > 50
                || !Double.isFinite(efficiency) || efficiency <= 0 || efficiency > 1
                || !Double.isFinite(reserve) || reserve < 1 || exhausted(donor)) return 0;
        double capacity = maximum();
        double source = remaining(donor), target = remaining(recipient);
        double activation = 0;
        if (opening != null) {
            if (opening.isRemoved() || !opening.isStarted() || opening.getPlayer() != donor) return 0;
            if (!donor.hasPermission(BYPASS_PERMISSION) && !opening.isHiddenAbility()) {
                activation = amount("Abilities." + opening.getName() + ".Activation")
                        * com.projectsevenhavens.spirit.ability.dark.HuntStance.activeCostMultiplier(donor);
            }
        }
        double cost = Math.min(offered, Math.min(Math.max(0, source - reserve - activation), Math.max(0, capacity - target) / efficiency));
        if (!Double.isFinite(cost) || cost <= 1e-9) return 0;
        State from = STATES.computeIfAbsent(donor.getUniqueId(), id -> new State());
        State to = STATES.computeIfAbsent(recipient.getUniqueId(), id -> new State());
        double gain = cost * efficiency;
        from.remaining = Math.max(0, source - cost - activation);
        from.recoverAt = Math.max(from.recoverAt, tick + Math.clamp(ConfigManager.staminaConfig.get().getLong("RegenerationDelayTicks"), 0, Integer.MAX_VALUE));
        to.remaining = Math.min(capacity, target + gain);
        return gain;
    }

    public static void tick() {
        tick++;
        if (!enabled()) {
            clear();
            return;
        }
        double maximum = maximum();
        double regeneration = amount("RegenerationPerSecond") / 20;
        long delay = Math.clamp(ConfigManager.staminaConfig.get().getLong("RegenerationDelayTicks"), 0, Integer.MAX_VALUE);
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            State state = STATES.get(id);
            if (state == null) state = restore(player, id);
            if (state == null) continue;
            // A cast may legally spend the last point. Apply its penalty on the following tick,
            // once, so the accepted action can finish and the recovery deadline can still expire.
            if (state.remaining <= 1e-9 && state.exhaustedUntil == 0 && !player.isDead()
                    && !player.hasPermission(BYPASS_PERMISSION)) exhaust(player, state);
            if (player.isSprinting()) state.recoverAt = Math.max(state.recoverAt, tick + delay);
            if (!player.isDead() && state.remaining < maximum && regeneration > 0) {
                boolean ready = tick >= state.recoverAt && tick >= state.exhaustedUntil;
                // Rage replaces normal recovery. Never shorten either deadline or stack the Chi bonus.
                double rate = FieryRage.recovery(player, ready).orElseGet(() ->
                        ready ? TrainedBody.multiplier(player) * HuntStance.activeRegenerationMultiplier(player) : 0);
                state.remaining = Math.min(maximum, state.remaining + regeneration * rate);
            }
            if (state.remaining > 1e-9 && tick >= state.exhaustedUntil) state.exhaustedUntil = 0;
            if (state.remaining >= maximum && tick >= state.exhaustedUntil && tick >= state.recoverAt) {
                STATES.remove(player.getUniqueId());
            }
        }
        updateBars(maximum);
    }
    private static double amount(String path) {
        double value = ConfigManager.staminaConfig.get().getDouble(path);
        return Double.isFinite(value) ? Math.max(0, value) : 0;
    }
}
