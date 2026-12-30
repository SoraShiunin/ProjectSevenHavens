package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        private int color = -1;
        private boolean exhausted;
        private final double[] frame = new double[5];

        void update(double current, double maximum, long tiredTicks) {
            double previous = bar.getProgress();
            int code = BloodRules.chain_meter(current, maximum, tiredTicks, previous, exhausted, color,
                    displayed, capacity, frame);
            BarColor tint = barColor(code);
            if (previous != frame[0]) bar.setProgress(frame[0]);
            var effectGate13 = BloodGate.Stamina_update_effect1.observe(color != code);
            if (effectGate13.probe == 2) effectGate13 = effectGate13.observe(bar.getColor() != tint);
            if (effectGate13.accept()) bar.setColor(tint);
            if (frame[4] == 0) return;
            boolean tired = frame[4] == 2;
            int amount = (int) frame[1], total = (int) frame[2];
            var gate110 = BloodGate.Stamina_update_gate1.observe(tired);
            if (gate110.probe == 2) gate110 = gate110.observe(StaminaTitle.set(bar, meterText(tint), amount, total));
            if (gate110.accept()) {
                title = null;
            } else {
                String text = UiColors.TEXT + "Stamina: " + meterText(tint) + amount
                        + UiColors.DIVIDER + " / " + UiColors.MUTED + total;
                if (tired) text += UiColors.DOT + UiColors.NEGATIVE + String.format(java.util.Locale.ROOT,
                        "Exhausted %.1fs", frame[3]);
                if (!text.equals(title)) bar.setTitle(text);
                title = text;
            }
            color = code;
            displayed = amount;
            capacity = total;
            exhausted = tired;
        }
    }
    private static final NamespacedKey HIDE_BAR = new NamespacedKey("projectsevenhavens", "hide_stamina_bar");
    private static final NamespacedKey SAVED_STAMINA = new NamespacedKey("projectsevenhavens", "stamina_remaining");
    private static final NamespacedKey SAVED_REGENERATION = new NamespacedKey("projectsevenhavens", "stamina_regeneration_at");
    private static final NamespacedKey SAVED_EXHAUSTION = new NamespacedKey("projectsevenhavens", "stamina_exhaustion_ends");
    private static final NamespacedKey SAVED_PENDING = new NamespacedKey("projectsevenhavens", "stamina_pending_exhaustion_ends");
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
        var liveBranch12 = BloodGate.Stamina_leave_branch1.observe(state == null);
        if (liveBranch12.probe == 2) liveBranch12 = liveBranch12.observe(enabled());
        if (liveBranch12.accept()) return;
        var data = player.getPersistentDataContainer();
        long now = System.currentTimeMillis();
        data.set(SAVED_STAMINA, PersistentDataType.DOUBLE, state.pool[0]);
        data.set(SAVED_REGENERATION, PersistentDataType.LONG, BloodRules.stamina_deadline(tick, now, state.gates[0], false));
        data.set(SAVED_EXHAUSTION, PersistentDataType.LONG, BloodRules.stamina_deadline(tick, now, state.gates[1], true));
        if (BloodRules.stamina_owes_penalty(state.pool[0], state.gates[1], player.isDead())
                && !player.hasPermission(BYPASS_PERMISSION)) {
            long pending = BloodRules.stamina_pending_deadline(tick, now, state.gates[2],
                    ConfigManager.staminaConfig.get().getLong("ExhaustionTicks"));
            data.set(SAVED_PENDING, PersistentDataType.LONG, pending);
        }
    }

    private static State state(Player player) {
        UUID id = player.getUniqueId();
        State state = STATES.get(id);
        var liveBranch13 = BloodGate.Stamina_state_branch1.observe(state != null);
        if (liveBranch13.probe == 2) liveBranch13 = liveBranch13.observe(enabled());
        if (liveBranch13.accept()) return state;
        return restore(player, id);
    }

    private static State restore(Player player, UUID id) {
        var data = player.getPersistentDataContainer();
        Double saved = data.get(SAVED_STAMINA, PersistentDataType.DOUBLE);
        if (saved == null) return null;
        long restoreAt = data.getOrDefault(SAVED_REGENERATION, PersistentDataType.LONG, 0L);
        long exhaustedUntil = data.getOrDefault(SAVED_EXHAUSTION, PersistentDataType.LONG, 0L);
        long pendingUntil = data.getOrDefault(SAVED_PENDING, PersistentDataType.LONG, 0L);
        data.remove(SAVED_STAMINA);
        data.remove(SAVED_REGENERATION);
        data.remove(SAVED_EXHAUSTION);
        data.remove(SAVED_PENDING);
        long now = System.currentTimeMillis();
        State state = new State();
        state.pool[0] = BloodRules.stamina_restore(tick, now, restoreAt, exhaustedUntil, pendingUntil, saved,
                amount("RegenerationPerSecond"), state.pool[0], state.gates);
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
            double current = state == null ? limit : state.pool[0];
            long tiredTicks = 0;
            var gate111 = BloodGate.Stamina_updateBars_gate1.observe(state != null);
            if (gate111.probe == 2) gate111 = gate111.observe(state.gates[1] > tick);
            if (gate111.accept()) {
                boolean bypass = player.hasPermission(BYPASS_PERMISSION);
                tiredTicks = BloodRules.fatigue_expiry(tick, state.gates[1], bypass, true);
            }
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
        return barColor(BloodRules.stamina_color(fraction, exhausted));
    }

    private static BarColor barColor(int tint) {
        return switch (tint) {
            case 0 -> BarColor.RED;
            case 1 -> BarColor.YELLOW;
            case 2 -> BarColor.GREEN;
            default -> throw new IllegalStateException("Invalid stamina meter color");
        };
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
        // Reuse the native row throughout the session, including zero-cost ticks.
        final double[] pool = { maximum() };
        final long[] gates = new long[3]; // regeneration, exhaustion, pending post-debit penalty
    }

    public static boolean enabled() {
        return ConfigManager.staminaConfig.get().getBoolean("Enabled");
    }

    public static double maximum() {
        return BloodRules.stamina_limit(ConfigManager.staminaConfig.get().getDouble("Maximum"), false, 0);
    }

    public static double remaining(Player player) {
        State state = state(player);
        return BloodRules.stamina_limit(ConfigManager.staminaConfig.get().getDouble("Maximum"),
                state != null, state == null ? 0 : state.pool[0]);
    }

    public static boolean exhausted(Player player) {
        var gate112 = BloodGate.Stamina_exhausted_gate1.observe(player == null);
        if (gate112.probe == 2) gate112 = gate112.observe(enabled());
        if (gate112.probe == 3) gate112 = gate112.observe(player.hasPermission(BYPASS_PERMISSION));
        if (gate112.accept()) return false;
        State state = state(player);
        return state != null && BloodRules.fatigue_expiry(tick, state.gates[1], false, false) != 0;
    }

    /** Report the normal activation budget without spending it or triggering exhaustion. */
    public static boolean canAffordActivation(Player player, CoreAbility ability) {
        return payment(BloodRules.FATIGUE_OP_QUOTE, player, ability, null, 0);
    }

    /** Base prices for help. They use the same live settings as spend, without pricing perks or bypass. */
    public static double activationCost(CoreAbility ability) {
        return amount("Abilities." + ability.getName() + ".Activation");
    }

    public static double sustainCost(CoreAbility ability) {
        return amount("Abilities." + ability.getName() + ".PerSecond");
    }

    public static boolean spend(CoreAbility ability, boolean sustaining) {
        return payment(sustaining ? BloodRules.FATIGUE_OP_SUSTAIN : BloodRules.FATIGUE_OP_ACTIVATE,
                null, ability, null, 1);
    }

    /** A mode or a secondary action with its own configured, possibly fractional price. */
    public static boolean spendAmount(CoreAbility ability, double cost) {
        return payment(BloodRules.FATIGUE_OP_EXACT, null, ability, null, cost);
    }

    public static boolean spendForAction(CoreAbility ability, String action) {
        return spendForAction(ability, action, 1);
    }

    /** Debit all units as a single transaction, e.g. one tick for several controlled mobs. */
    public static boolean spendForAction(CoreAbility ability, String action, int units) {
        return spend(ability, action, units);
    }

    private static boolean spend(CoreAbility ability, String costKey, double multiplier) {
        return payment(BloodRules.FATIGUE_OP_ACTION, null, ability, costKey, multiplier);
    }

    public static boolean spendCombo(Player player, String combo) {
        return payment(BloodRules.FATIGUE_OP_COMBO, player, null, combo, 1);
    }

    private static boolean payment(int kind, Player player, CoreAbility ability, String key, double value) {
        int plan = BloodRules.fatigue_payment(kind, ability != null, value);
        if (plan < 0) throw new IllegalArgumentException("Negative action count");
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.FATIGUE_OP_FREE -> { return true; }
                case BloodRules.FATIGUE_OP_PRIMARY -> { if (!Bukkit.isPrimaryThread()) return false; }
                case BloodRules.FATIGUE_OP_LIVE_OWNER -> {
                    player = ability.getPlayer();
                    var gate113 = BloodGate.Stamina_payment_gate1.observe(player == null);
                    if (gate113.probe == 2) gate113 = gate113.observe(player.isOnline());
                    if (gate113.probe == 3) gate113 = gate113.observe(player.isDead());
                    if (gate113.accept()) return false;
                }
                case BloodRules.FATIGUE_OP_OPTIONAL_OWNER -> {
                    player = ability.getPlayer();
                    if (player == null) return true;
                }
                case BloodRules.FATIGUE_OP_ENABLED -> { if (!enabled()) return true; }
                case BloodRules.FATIGUE_OP_BYPASS -> { if (player.hasPermission(BYPASS_PERMISSION)) return true; }
                case BloodRules.FATIGUE_OP_VISIBLE -> {
                    var gate114 = BloodGate.Stamina_payment_gate2.observe(ability instanceof PassiveAbility);
                    if (gate114.probe == 2) gate114 = gate114.observe(ability.isHiddenAbility());
                    if (gate114.accept()) return true;
                }
                case BloodRules.FATIGUE_OP_QUOTE -> {
                    double cost = activationCost(ability);
                    double multiplier = HuntStance.activeCostMultiplier(player);
                    return BloodRules.stamina_budget(remaining(player), cost, multiplier, false);
                }
                case BloodRules.FATIGUE_OP_ROLE -> {
                    boolean tired = exhausted(player);
                    return BloodRules.stamina_budget(tired ? 0 : remaining(player), value,
                            tired ? 1 : HuntStance.activeCostMultiplier(player), tired);
                }
                case BloodRules.FATIGUE_OP_EXACT -> { return spend(player, value); }
                case BloodRules.FATIGUE_OP_COMBO -> { return spend(player, amount("Abilities." + key + ".Activation")); }
                case BloodRules.FATIGUE_OP_ACTIVATE, BloodRules.FATIGUE_OP_SUSTAIN, BloodRules.FATIGUE_OP_ACTION -> {
                    String suffix = switch (kind) {
                        case BloodRules.FATIGUE_OP_ACTIVATE -> "Activation";
                        case BloodRules.FATIGUE_OP_SUSTAIN -> "PerSecond";
                        default -> key;
                    };
                    double raw = ConfigManager.staminaConfig.get().getDouble("Abilities." + ability.getName() + "." + suffix);
                    return spend(player, BloodRules.fatigue_price(kind, raw, value));
                }
                default -> throw new IllegalStateException("Unknown stamina payment operation");
            }
        }
        return false;
    }

    /** The component casts already paid. Only collect the balance of the activation price. */
    public static boolean payTeam(Player opener, Player finisher, CoreAbility move, CoreAbility first, CoreAbility second) {
        int plan = BloodRules.fatigue_payment(BloodRules.FATIGUE_OP_TEAM, true, 0);
        double[] due = null;
        while (plan != 0) {
            switch (plan & 15) {
                case BloodRules.FATIGUE_OP_PRIMARY -> { if (!Bukkit.isPrimaryThread()) return false; }
                case BloodRules.FATIGUE_OP_ENABLED -> { if (!enabled()) return true; }
                case BloodRules.FATIGUE_OP_TEAM -> {
                    double cost = activationCost(move);
                    double finishCredit = second == null || first == second ? 0 : activationCost(second);
                    due = new double[2];
                    plan = BloodRules.fatigue_team(cost, activationCost(first), finishCredit, opener == finisher, due);
                    if (plan == 0) return false;
                    continue;
                }
                case BloodRules.FATIGUE_OP_CHECK_FIRST -> { if (!canPayRole(opener, due[0])) return false; }
                case BloodRules.FATIGUE_OP_CHECK_LAST -> { if (!canPayRole(finisher, due[1])) return false; }
                case BloodRules.FATIGUE_OP_PAY_FIRST -> {
                    var gate115 = BloodGate.Stamina_payTeam_gate1.observe(opener.hasPermission(BYPASS_PERMISSION));
                    if (gate115.probe == 2) gate115 = gate115.observe(spend(opener, due[0]));
                    if (gate115.accept()) return false;
                }
                case BloodRules.FATIGUE_OP_PAY_LAST -> {
                    var gate116 = BloodGate.Stamina_payTeam_gate2.observe(finisher.hasPermission(BYPASS_PERMISSION));
                    if (gate116.probe == 2) gate116 = gate116.observe(spend(finisher, due[1]));
                    if (gate116.accept()) return false;
                }
                default -> throw new IllegalStateException("Unknown team payment operation");
            }
            plan >>>= 4;
        }
        return due != null;
    }

    public static boolean canPayRole(Player player, double cost) {
        return payment(BloodRules.FATIGUE_OP_ROLE, player, null, null, cost);
    }

    private static void exhaust(Player player, State state) {
        ComboManager.forget(player);
        FileConfiguration config = ConfigManager.staminaConfig.get();
        long effects = BloodRules.fatigue_penalty(tick, config.getLong("ExhaustionTicks"), state.pool, state.gates);
        int duration = (int) (effects >>> 20);
        int amplifier = (int) ((effects >>> 16) & 15);
        for (int plan = (int) effects & 0xffff; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.FATIGUE_OP_SLOW, BloodRules.FATIGUE_OP_FATIGUE -> {
                    var effect = (plan & 15) == BloodRules.FATIGUE_OP_SLOW
                            ? org.bukkit.potion.PotionEffectType.SLOWNESS : org.bukkit.potion.PotionEffectType.MINING_FATIGUE;
                    player.addPotionEffect(new org.bukkit.potion.PotionEffect(effect, duration, amplifier, false, false, true));
                }
                case BloodRules.FATIGUE_OP_GROUND -> {
                    var gate117 = BloodGate.Stamina_exhaust_gate1.observe(player.getGameMode() != org.bukkit.GameMode.CREATIVE);
                    if (gate117.probe == 2) gate117 = gate117.observe(player.getGameMode() != org.bukkit.GameMode.SPECTATOR);
                    if (gate117.accept()) {
                        player.setFlying(false);
                        player.setAllowFlight(false);
                    }
                }
                case BloodRules.FATIGUE_OP_WARN -> player.sendMessage(UiColors.NEGATIVE
                        + ConfigManager.languageConfig.get().getString("Stamina.Exhausted", "Not enough stamina."));
                default -> throw new IllegalStateException("Unknown exhaustion operation");
            }
        }
    }

    private static boolean spend(Player player, double cost) {
        State state = state(player);
        boolean fresh = state == null;
        double multiplier = 1;
        int plan = BloodRules.fatigue_begin(tick, fresh ? 0 : state.gates[1], cost, fresh);
        while (plan != 0) {
            switch (plan & 15) {
                case BloodRules.FATIGUE_OP_OPEN -> state = new State();
                case BloodRules.FATIGUE_OP_HUNT -> multiplier = HuntStance.activeCostMultiplier(player);
                case BloodRules.FATIGUE_OP_LEDGER -> {
                    plan = BloodRules.fatigue_commit(tick, cost, multiplier, fresh ? state.pool[0] : maximum(),
                            ConfigManager.staminaConfig.get().getLong("RegenerationDelayTicks"), fresh, state.pool, state.gates);
                    continue;
                }
                case BloodRules.FATIGUE_OP_STORE -> STATES.put(player.getUniqueId(), state);
                case BloodRules.FATIGUE_OP_PENALTY -> exhaust(player, state);
                case BloodRules.FATIGUE_OP_PAID -> { return true; }
                default -> throw new IllegalStateException("Unknown debit operation");
            }
            plan >>>= 4;
        }
        return false;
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
        return transfer(donor, recipient, offered, efficiency, reserve, opening, 0);
    }

    /** A channel can require a useful gain before charging either its opening or the donation. */
    public static double transfer(Player donor, Player recipient, double offered, double efficiency, double reserve,
                                  CoreAbility opening, double minimumGain) {
        var gate118 = BloodGate.Stamina_transfer_gate1.observe(Bukkit.isPrimaryThread());
        if (gate118.probe == 2) gate118 = gate118.observe(donor == null);
        if (gate118.probe == 3) gate118 = gate118.observe(recipient == null);
        if (gate118.probe == 4) gate118 = gate118.observe(donor.getUniqueId().equals(recipient.getUniqueId()));
        if (gate118.probe == 5) gate118 = gate118.observe(enabled());
        if (gate118.probe == 6) gate118 = gate118.observe(donor.isOnline());
        if (gate118.probe == 7) gate118 = gate118.observe(recipient.isOnline());
        if (gate118.probe == 8) gate118 = gate118.observe(donor.isDead());
        if (gate118.probe == 9) gate118 = gate118.observe(recipient.isDead());
        if (gate118.probe == 10) gate118 = gate118.observe(donor.getWorld() != recipient.getWorld());
        if (gate118.accept()) return 0;
        int plan = BloodRules.fatigue_offer(donor.getLocation().distanceSquared(recipient.getLocation()),
                offered, efficiency, reserve, opening != null);
        double capacity = 0, source = 0, target = 0, activation = 0, multiplier = 1;
        while (plan != 0) {
            switch (plan & 15) {
                case BloodRules.FATIGUE_OP_DONOR -> { if (exhausted(donor)) return 0; }
                case BloodRules.FATIGUE_OP_BALANCES -> {
                    capacity = maximum();
                    source = remaining(donor);
                    target = remaining(recipient);
                }
                case BloodRules.FATIGUE_OP_OWNER -> {
                    var gate119 = BloodGate.Stamina_transfer_gate2.observe(opening.isRemoved());
                    if (gate119.probe == 2) gate119 = gate119.observe(opening.isStarted());
                    if (gate119.probe == 3) gate119 = gate119.observe(opening.getPlayer() != donor);
                    if (gate119.accept()) return 0;
                }
                case BloodRules.FATIGUE_OP_OPENING -> {
                    var gate120 = BloodGate.Stamina_transfer_gate3.observe(donor.hasPermission(BYPASS_PERMISSION));
                    if (gate120.probe == 2) gate120 = gate120.observe(opening.isHiddenAbility());
                    if (gate120.accept()) {
                        activation = activationCost(opening);
                        multiplier = HuntStance.activeCostMultiplier(donor);
                    }
                }
                case BloodRules.FATIGUE_OP_MOVE -> {
                    return commitTransfer(donor, recipient, offered, efficiency, reserve, minimumGain,
                            capacity, source, target, activation, multiplier);
                }
                default -> throw new IllegalStateException("Unknown transfer operation");
            }
            plan >>>= 4;
        }
        return 0;
    }

    private static double commitTransfer(Player donor, Player recipient, double offered, double efficiency, double reserve, double minimumGain,
                                         double capacity, double source, double target, double activation, double multiplier) {
        UUID id = donor.getUniqueId();
        State from = STATES.get(id);
        if (from == null) from = new State();
        double[] balances = new double[2];
        double gain = BloodRules.stamina_transfer(tick, ConfigManager.staminaConfig.get().getLong("RegenerationDelayTicks"),
                capacity, source, target, offered, efficiency, reserve, activation, multiplier, minimumGain, balances, from.gates);
        if (gain < 0) return 0;
        STATES.putIfAbsent(id, from);
        State to = STATES.computeIfAbsent(recipient.getUniqueId(), ignored -> new State());
        from.pool[0] = balances[0];
        to.pool[0] = balances[1];
        return gain;
    }

    public static void tick() {
        tick++;
        if (!enabled()) {
            clear();
            return;
        }
        double maximum = maximum();
        double regeneration = amount("RegenerationPerSecond");
        long delay = ConfigManager.staminaConfig.get().getLong("RegenerationDelayTicks");
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            State state = STATES.get(id);
            if (state == null) state = restore(player, id);
            if (state == null) continue;
            int stage = 0;
            double rage = -1, training = 1, hunt = 1;
            while (true) {
                var decision72 = BloodGate.Stamina_tick_decision1.observe(stage == 0);
                if (decision72.probe == 2) decision72 = decision72.observe(stage == BloodRules.FATIGUE_OP_EMPTY);
                boolean sample = decision72.accept();
                stage = BloodRules.fatigue_tick(tick, delay, maximum, regeneration, stage, state.pool[0],
                        sample && player.isDead(), sample && player.isSprinting(), rage, training, hunt, state.pool, state.gates);
                if (stage == 0) break;
                if (stage == BloodRules.FATIGUE_OP_RETIRE) {
                    STATES.remove(player.getUniqueId());
                    break;
                }
                switch (stage) {
                    case BloodRules.FATIGUE_OP_EMPTY -> {
                        if (!player.hasPermission(BYPASS_PERMISSION)) exhaust(player, state);
                    }
                    case BloodRules.FATIGUE_OP_EMERGENCY, BloodRules.FATIGUE_OP_READY ->
                            rage = FieryRage.recovery(player, stage == BloodRules.FATIGUE_OP_READY).orElse(-1);
                    case BloodRules.FATIGUE_OP_MODIFIERS -> {
                        training = TrainedBody.multiplier(player);
                        hunt = HuntStance.activeRegenerationMultiplier(player);
                    }
                    default -> throw new IllegalStateException("Unknown stamina tick operation");
                }
            }
        }
        updateBars(maximum);
    }
    private static double amount(String path) {
        return BloodRules.stamina_price(ConfigManager.staminaConfig.get().getDouble(path), 1);
    }
}
