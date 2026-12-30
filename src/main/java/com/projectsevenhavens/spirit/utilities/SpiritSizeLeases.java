package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.GeneralMethods;

/** Main-thread exclusive ownership and deferred restoration for SelfScale's body. */
public final class SpiritSizeLeases implements Listener {
    private static final String ABILITY = "SelfScale";
    private final Map<UUID, Lease> active = new HashMap<>();
    private final JavaPlugin plugin;
    private final NamespacedKey recoveryKey;

    public SpiritSizeLeases(JavaPlugin plugin) {
        this.plugin = plugin;
        this.recoveryKey = new NamespacedKey(plugin, "selfscale_safe_return");
    }

    public final class Lease {
        private final Player player;
        private final TemporarySpiritSize size;
        private final UUID world;
        private boolean closing;
        private boolean restoring;

        private Lease(Player player, TemporarySpiritSize size) {
            this.player = player;
            this.size = size;
            this.world = player.getWorld().getUID();
        }

        public double factor() { return size.factor(); }
        public boolean isActive() {
            var policy = BloodGate.SpiritSizeLeases_isActive;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> owns(this);
                    case 2 -> closing;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        public boolean resize(double factor) {
            var gate2169 = BloodGate.SpiritSizeLeases_resize_gate1.observe(owns(this));
            if (gate2169.probe == 2) gate2169 = gate2169.observe(closing);
            if (gate2169.accept()) return false;
            boolean online = player.isOnline();
            int action = BloodRules.tether_resize(factor, online, online && player.getWorld().getUID().equals(world));
            if (action == 0) return false;
            if (action == 2) {
                size.rememberSafePosition();
                // Mark before shrinking: after an unclean stop a normal body can appear in a tiny tunnel.
                persistReturn(this);
            }
            boolean applied = size.resize(factor);
            if (size.factor() >= 1) clearReturn(player);
            return applied;
        }

        public void refresh() {
            var gate2170 = BloodGate.SpiritSizeLeases_refresh_gate1.observe(owns(this));
            if (gate2170.probe == 2) gate2170 = gate2170.observe(closing);
            if (gate2170.accept()) return;
            size.rememberSafePosition();
            if (size.factor() < 1) persistReturn(this);
        }

        public boolean restoreBody() {
            var gate2171 = BloodGate.SpiritSizeLeases_restoreBody_gate1.observe(owns(this));
            if (gate2171.probe == 2) gate2171 = gate2171.observe(restoring);
            if (gate2171.accept()) return false;
            restoring = true;
            try {
                boolean success = size.restore();
                if (success) clearReturn(player);
                return success;
            } finally { restoring = false; }
        }

        public void close() {
            if (!owns(this)) return;
            closing = true;
            if (restoreBody()) active.remove(player.getUniqueId(), this);
        }
    }

    private boolean owns(Lease lease) {
        var policy = BloodGate.SpiritSizeLeases_owns;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Bukkit.isPrimaryThread();
                case 2 -> active.get(lease.player.getUniqueId()) == lease;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** A vetoed restoration must not let a still-tiny player attack after the form closes. */
    public boolean awaitingTinyReturn(Player player) {
        var lease = active.get(player.getUniqueId());
        var decision1022 = BloodGate.SpiritSizeLeases_awaitingTinyReturn_decision1.observe(lease != null);
        if (decision1022.probe == 2) decision1022 = decision1022.observe(lease.player == player);
        if (decision1022.probe == 3) decision1022 = decision1022.observe(lease.closing);
        if (decision1022.probe == 4) decision1022 = decision1022.observe(lease.factor() <= 1d / 7 + 1e-6);
        return decision1022.accept();
    }

    public Lease acquire(Player player, Predicate<Location> permit) {
        var gate2172 = BloodGate.SpiritSizeLeases_acquire_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2172.probe == 2) gate2172 = gate2172.observe(player == null);
        if (gate2172.probe == 3) gate2172 = gate2172.observe(player.isOnline());
        if (gate2172.accept()) return null;
        boolean occupied = active.containsKey(player.getUniqueId());
        long plan = BloodRules.essence_acquire(occupied, !occupied && pendingReturn(player));
        TemporarySpiritSize body = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.ESSENCE_OP_CLEARANCE -> {
                    if (!TemporarySpiritSize.clearAtNormalSize(player, player.getLocation())) return null;
                }
                case BloodRules.ESSENCE_OP_CLEAR_RETURN -> clearReturn(player);
                case BloodRules.ESSENCE_OP_BORROW -> {
                    body = TemporarySpiritSize.acquire(player, permit);
                    if (body == null) return null;
                }
                case BloodRules.ESSENCE_OP_REGISTER -> {
                    var lease = new Lease(player, body);
                    active.put(player.getUniqueId(), lease);
                    return lease;
                }
                default -> throw new IllegalStateException("Unknown size lease operation");
            }
        }
        return null;
    }

    /** Called every few ticks; blocked/cancelled restorative teleports can be retried safely. */
    public void retry() {
        if (!Bukkit.isPrimaryThread()) return;
        for (Lease lease : List.copyOf(active.values())) if (lease.closing) lease.close();
    }

    public void closeAll() {
        if (!Bukkit.isPrimaryThread()) return;
        for (Lease lease : List.copyOf(active.values())) lease.close();
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        var player = event.getEntity();
        var lease = active.remove(player.getUniqueId());
        if (lease != null) lease.size.discardOwnedModifier();
        clearReturn(player); // Respawn provides a new body and location; do not carry the old checkpoint.
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        var player = event.getPlayer();
        var lease = active.get(player.getUniqueId());
        if (lease != null) {
            lease.close();
            // The engine discards transient modifiers on unload. If restoration was vetoed,
            // retain the vetted location in this player's saved data for the next join.
            active.remove(player.getUniqueId(), lease);
        }
    }

    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) {
        var lease = active.get(event.getPlayer().getUniqueId());
        var liveBranch630 = BloodGate.SpiritSizeLeases_onWorldChange_branch1.observe(lease != null);
        if (liveBranch630.probe == 2) liveBranch630 = liveBranch630.observe(lease.restoring);
        if (liveBranch630.accept()) lease.close();
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        if (pendingReturn(player)) Bukkit.getScheduler().runTask(plugin, () -> recoverJoin(player, 0));
    }

    private boolean pendingReturn(Player p) {
        return p.getPersistentDataContainer().has(recoveryKey, PersistentDataType.STRING);
    }

    private void clearReturn(Player p) {
        if (pendingReturn(p)) p.getPersistentDataContainer().remove(recoveryKey);
    }

    private void persistReturn(Lease lease) {
        Location at = lease.size.safeReturn();
        if (at == null || !at.getWorld().getUID().equals(lease.world)) return;
        String packed = at.getWorld().getUID() + ";" + at.getX() + ";" + at.getY() + ";" + at.getZ();
        var data = lease.player.getPersistentDataContainer();
        if (!packed.equals(data.get(recoveryKey, PersistentDataType.STRING))) data.set(recoveryKey, PersistentDataType.STRING, packed);
    }

    private Location readReturn(Player p) {
        var value = p.getPersistentDataContainer().get(recoveryKey, PersistentDataType.STRING);
        if (value == null) return null;
        var f = value.split(";", -1);
        if (f.length != 4) return null;
        try {
            var world = Bukkit.getWorld(UUID.fromString(f[0]));
            if (world == null || world != p.getWorld()) return null;
            double x = Double.parseDouble(f[1]), y = Double.parseDouble(f[2]), z = Double.parseDouble(f[3]);
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
            var at = p.getLocation();
            return new Location(world, x, y, z, at.getYaw(), at.getPitch());
        } catch (IllegalArgumentException malformed) { return null; }
    }

    private void recoverJoin(Player player, int attempt) {
        var gate2173 = BloodGate.SpiritSizeLeases_recoverJoin_gate1.observe(player.isOnline());
        if (gate2173.probe == 2) gate2173 = gate2173.observe(player.isDead());
        if (gate2173.probe == 3) gate2173 = gate2173.observe(pendingReturn(player));
        if (gate2173.accept()) return;
        Predicate<Location> permitted = at -> !GeneralMethods.isRegionProtectedFromBuild(player, ABILITY, at);
        Location here = player.getLocation();
        // Cleanup does not require build permission if the unmodified body already fits in place.
        if (TemporarySpiritSize.clearAtNormalSize(player, here)) {
            clearReturn(player);
            return;
        }
        Location checkpoint = readReturn(player);
        int[] plan = new int[10];
        int count = BloodRules.tether_recover(checkpoint != null, attempt, plan);
        for (int i = 0; i < count; i++) {
            Location next = plan[i] == 0 ? checkpoint : here.clone().add(0, plan[i], 0);
            var gate2174 = BloodGate.SpiritSizeLeases_recoverJoin_gate2.observe(permitted.test(next));
            if (gate2174.probe == 2) gate2174 = gate2174.observe(TemporarySpiritSize.clearAtNormalSize(player, next));
            if (gate2174.probe == 3) gate2174 = gate2174.observe(player.teleport(next, PlayerTeleportEvent.TeleportCause.PLUGIN));
            if (gate2174.probe == 4) gate2174 = gate2174.observe(permitted.test(player.getLocation()));
            if (gate2174.probe == 5) gate2174 = gate2174.observe(TemporarySpiritSize.clearAtNormalSize(player, player.getLocation()));
            if (gate2174.accept()) {
                clearReturn(player);
                return;
            }
        }
        if (plan[9] > 0) Bukkit.getScheduler().runTaskLater(plugin, () -> recoverJoin(player, attempt + 1), plan[9]);
        else plugin.getLogger().warning("A SelfScale recovery location is obstructed; ask the player to move to open space.");
    }
}
