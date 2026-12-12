package com.projectsevenhavens.spirit.utilities;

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
        public boolean isActive() { return owns(this) && !closing; }

        public boolean resize(double factor) {
            if (!owns(this) || closing || !Double.isFinite(factor) || !player.isOnline()
                    || !player.getWorld().getUID().equals(world)) return false;
            if (factor < 1) {
                size.rememberSafePosition();
                // Mark before shrinking: after an unclean stop a normal body can appear in a tiny tunnel.
                persistReturn(this);
            }
            boolean applied = size.resize(factor);
            if (size.factor() >= 1) clearReturn(player);
            return applied;
        }

        public void refresh() {
            if (!owns(this) || closing) return;
            size.rememberSafePosition();
            if (size.factor() < 1) persistReturn(this);
        }

        public boolean restoreBody() {
            if (!owns(this) || restoring) return false;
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
        return Bukkit.isPrimaryThread() && active.get(lease.player.getUniqueId()) == lease;
    }

    /** A vetoed restoration must not let a still-tiny player attack after the form closes. */
    public boolean awaitingTinyReturn(Player player) {
        var lease = active.get(player.getUniqueId());
        return lease != null && lease.player == player && lease.closing && lease.factor() <= 1d / 7 + 1e-6;
    }

    public Lease acquire(Player player, Predicate<Location> permit) {
        if (!Bukkit.isPrimaryThread() || player == null || !player.isOnline()
                || active.containsKey(player.getUniqueId())) return null;
        if (pendingReturn(player)) {
            if (!TemporarySpiritSize.clearAtNormalSize(player, player.getLocation())) return null;
            clearReturn(player);
        }
        var body = TemporarySpiritSize.acquire(player, permit);
        if (body == null) return null;
        var lease = new Lease(player, body);
        active.put(player.getUniqueId(), lease);
        return lease;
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
        if (lease != null && !lease.restoring) lease.close();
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
        if (!player.isOnline() || player.isDead() || !pendingReturn(player)) return;
        Predicate<Location> permitted = at -> !GeneralMethods.isRegionProtectedFromBuild(player, ABILITY, at);
        Location here = player.getLocation();
        // Cleanup does not require build permission if the unmodified body already fits in place.
        if (TemporarySpiritSize.clearAtNormalSize(player, here)) {
            clearReturn(player);
            return;
        }
        Location checkpoint = readReturn(player);
        if (checkpoint != null && permitted.test(checkpoint) && TemporarySpiritSize.clearAtNormalSize(player, checkpoint)
                && player.teleport(checkpoint, PlayerTeleportEvent.TeleportCause.PLUGIN)
                && permitted.test(player.getLocation()) && TemporarySpiritSize.clearAtNormalSize(player, player.getLocation())) {
            clearReturn(player);
            return;
        }
        for (int dy = 1; dy <= 8; dy++) {
            Location next = here.clone().add(0, dy, 0);
            if (permitted.test(next) && TemporarySpiritSize.clearAtNormalSize(player, next)
                    && player.teleport(next, PlayerTeleportEvent.TeleportCause.PLUGIN)
                    && permitted.test(player.getLocation()) && TemporarySpiritSize.clearAtNormalSize(player, player.getLocation())) {
                clearReturn(player);
                return;
            }
        }
        if (attempt < 5) Bukkit.getScheduler().runTaskLater(plugin, () -> recoverJoin(player, attempt + 1), 10L);
        else plugin.getLogger().warning("A SelfScale recovery location is obstructed; ask the player to move to open space.");
    }
}
