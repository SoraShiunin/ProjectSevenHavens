package com.projectsevenhavens.wilds;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/** A family of techniques sharing a control scheme. Only the owning family consumes a gesture. */
public interface WildsInput extends Listener {
    enum InputPlan {
        PASS, JAB, NINJA_TOGGLE, NINJA_DOWN, NINJA_UP, BOLA, DAGGER, CYCLE, CATCH, CRAFT, STOP_CRAFT,
        SPHERE_PUNCH, SPHERE_CONTROLS, BEAM_CYCLE, BEAM_START, BEAM_STOP, SEVER, SEAL, CHANNEL_RELEASE
    }

    enum Action {
        PUNCH, SNEAK_DOWN, SNEAK_UP, USE, JUMP;

        // Only gesture bindings are cached. Live ownership is checked at delivery.
        private static final int WIDTH = values().length;
        private static final InputPlan[] PLANS = InputPlan.values();
        private static final java.util.Map<String, int[]> ROUTES = new java.util.concurrent.ConcurrentHashMap<>();

        private InputPlan plan(String name, int family) {
            String key = name == null || name.isEmpty() || name.length() > 13 ? "-" : name;
            if (ROUTES.size() > 512) ROUTES.clear();
            int[] rows = ROUTES.computeIfAbsent(key, value -> {
                int[] entries = new int[WIDTH * 4];
                if (!BloodRules.tools_routes(value.chars().toArray(), entries))
                    throw new IllegalStateException("Invalid gesture table size");
                return entries;
            });
            return PLANS[rows[family * WIDTH + ordinal()]];
        }

        public InputPlan martial(String name) { return plan(name, 0); }
        public InputPlan weapons(String name) { return plan(name, 1); }
        public InputPlan avatar(String name) { return plan(name, 2); }
        public InputPlan energy(String name) { return plan(name, 3); }
    }

    default boolean handle(Player player, String name, Action action, Entity target, Block block) {
        return false;
    }

    default void leave(Player player) {}
    default void clear() {}
    default void tick() {}
}
