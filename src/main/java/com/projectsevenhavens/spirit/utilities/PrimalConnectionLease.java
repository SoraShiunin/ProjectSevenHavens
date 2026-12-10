package com.projectsevenhavens.spirit.utilities;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.spirit.SpiritElement;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

/** Main-thread, transient ownership shared by the separate Primal link abilities. */
public final class PrimalConnectionLease implements AutoCloseable {
    private static final Map<UUID, PrimalConnectionLease> OWNERS = new HashMap<>();
    private static final Map<UUID, PrimalConnectionLease> RECIPIENTS = new HashMap<>();
    private final Player caster, target;
    private final CoreAbility source;
    private final boolean passenger;
    private final long expires;
    private final SpiritConcealment concealment = new SpiritConcealment();
    private boolean closed, moving;

    private PrimalConnectionLease(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        this.caster = caster;
        this.target = target;
        this.source = source;
        this.passenger = passenger;
        this.expires = System.nanoTime() + Math.clamp(ticks, 1, 18000) * 50_000_000L;
    }

    /** Caller must have checked the same-target tether recipe and consent for passenger mode. */
    public static PrimalConnectionLease open(Player caster, Player target, CoreAbility source, boolean passenger, int ticks) {
        if (!Bukkit.isPrimaryThread() || source == null || !eligible(caster) || !eligible(target) || caster == target
                || caster.getWorld() != target.getWorld() || caster.isInsideVehicle() || target.isInsideVehicle()
                || !caster.getPassengers().isEmpty() || !target.getPassengers().isEmpty()
                || occupied(caster) || occupied(target) || OWNERS.size() >= 32
                || caster.getLocation().distanceSquared(target.getLocation()) > (passenger ? 9 : 36)) return null;
        var lease = new PrimalConnectionLease(caster, target, source, passenger, ticks);
        if (!lease.authorized(caster.getLocation()) || !lease.authorized(target.getLocation())) return null;
        OWNERS.put(caster.getUniqueId(), lease);
        RECIPIENTS.put(target.getUniqueId(), lease);
        if (passenger) {
            var a = caster.getLocation();
            var b = target.getLocation();
            Vector delta = b.toVector().subtract(a.toVector());
            if (!lease.safePath(a, b, delta) || !caster.hasLineOfSight(target) || !target.addPassenger(caster)
                    || caster.getVehicle() != target) { lease.close(); return null; }
        }
        lease.concealment.maintain(caster);
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .2f, 1.5f);
        return lease;
    }

    private static boolean eligible(Player player) {
        return player != null && player.isOnline() && player.isValid() && !player.isDead() && !player.hasMetadata("NPC")
                && player.getGameMode() != GameMode.SPECTATOR && player.getGameMode() != GameMode.CREATIVE;
    }
    private boolean authorized(Location at) {
        return at.getWorld() == caster.getWorld() && !GeneralMethods.isRegionProtectedFromBuild(source, at);
    }
    private boolean valid() {
        return !closed && eligible(caster) && eligible(target) && caster.getWorld() == target.getWorld()
                && System.nanoTime() - expires < 0 && authorized(caster.getLocation()) && authorized(target.getLocation())
                && (!passenger || caster.getVehicle() == target);
    }
    public static boolean occupied(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        return OWNERS.containsKey(id) || RECIPIENTS.containsKey(id);
    }
    public static boolean controlsCaster(Player caster) {
        if (caster == null) return false;
        var lease = OWNERS.get(caster.getUniqueId());
        return lease != null && !lease.closed;
    }
    public static boolean received(Player player) {
        if (player == null) return false;
        var lease = RECIPIENTS.get(player.getUniqueId());
        return lease != null && lease.valid();
    }

    /** Replaces only existing element membership checks; never grants a Bukkit permission. */
    public static boolean lendsElement(Player recipient, CoreAbility ability) {
        if (!Bukkit.isPrimaryThread() || !received(recipient) || ability == null || ability instanceof PassiveAbility) return false;
        var lease = RECIPIENTS.get(recipient.getUniqueId());
        String name = ability.getName().toLowerCase(Locale.ROOT);
        if (name.equals("avatarstate") || name.equals("spiritavatar")) return true;
        Element element = ability.getElement();
        if (lease.passenger) return element == SpiritElement.PRIMAL
                && !name.equals("primallink") && !name.equals("primallink2");
        return element == Element.AIR || element == Element.WATER || element == Element.EARTH || element == Element.FIRE;
    }
    public boolean ongoing() { return !closed; }
    public boolean tick() {
        if (!valid()) { close(); return false; }
        if (!passenger) {
            Location a = caster.getLocation();
            Location b = target.getLocation();
            Vector delta = b.toVector().subtract(a.toVector());
            double distance = delta.length();
            if (distance > 6) { close(); return false; }
            if (distance > 1.6) {
                Location step = a.clone().add(delta.multiply(Math.min(.27, distance - 1.6) / distance));
                Vector part = step.toVector().subtract(a.toVector());
                if (safePath(a, step, part) && step.getBlock().isPassable() && step.clone().add(0, 1, 0).getBlock().isPassable()) {
                    moving = true;
                    boolean moved;
                    try { moved = caster.teleport(step, PlayerTeleportEvent.TeleportCause.PLUGIN); }
                    finally { moving = false; }
                    if (!moved) { close(); return false; }
                    caster.setFallDistance(0);
                }
            }
        }
        concealment.maintain(caster);
        return true;
    }

    private boolean safePath(Location a, Location b, Vector delta) {
        double length = delta.length();
        if (!authorized(a) || !authorized(b)) return false;
        if (length <= .000001) return true;
        Location eye = a.clone().add(0, .8, 0);
        if (a.getWorld().rayTraceBlocks(eye, delta, length, FluidCollisionMode.NEVER, true) != null) return false;
        int samples = Math.max(1, (int) Math.ceil(length * 4));
        for (int i = 1; i < samples; i++)
            if (!authorized(a.clone().add(delta.clone().multiply(i / (double) samples)))) return false;
        return true;
    }

    public static void cancelFor(Player player) {
        if (player == null) return;
        var id = player.getUniqueId();
        var lease = OWNERS.get(id);
        if (lease == null) lease = RECIPIENTS.get(id);
        if (lease != null && !lease.moving) lease.close();
    }
    public static void closeAll() {
        for (var lease : new ArrayList<>(OWNERS.values())) lease.close();
    }
    @Override public void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(caster.getUniqueId(), this);
        RECIPIENTS.remove(target.getUniqueId(), this);
        if (passenger && caster.getVehicle() == target) target.removePassenger(caster);
        concealment.release(caster);
    }
}