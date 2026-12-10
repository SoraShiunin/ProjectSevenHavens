package com.projectsevenhavens.spirit.ability.primal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Distinct consent-based Wilds link; an offer never grants a capability until accepted. */
public final class PrimalLink2 extends PrimalLink {
    private record Offer(UUID recipient, long expiry) {}
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    public PrimalLink2(Player caster) { super(caster); }
    static boolean awaiting(Player caster) {
        Offer offer = OFFERS.get(caster.getUniqueId());
        return offer != null && System.nanoTime() - offer.expiry() < 0;
    }
    public static void cleanOffers() {
        long now = System.nanoTime();
        OFFERS.values().removeIf(offer -> now - offer.expiry() >= 0);
    }
    public static void closeAll() {
        OFFERS.clear();
        PrimalConnectionLease.closeAll();
    }
    @Override public Object createNewComboInstance(Player caster) {
        var profile = BendingPlayer.getBendingPlayer(caster);
        if (profile == null || PrimalConnectionLease.occupied(caster) || !profile.canBendIgnoreBinds(this)) return null;
        Player recipient = closest(caster, 6);
        if (recipient == null) return null;
        cleanOffers();
        UUID key = caster.getUniqueId();
        if (OFFERS.size() >= 64 && !OFFERS.containsKey(key)) return null;
        int ticks = Math.clamp(SpiritModule.getConfig().getInt(path() + "ConsentTicks", 200), 20, 600);
        OFFERS.put(key, new Offer(recipient.getUniqueId(), System.nanoTime() + ticks * 50_000_000L));
        caster.sendMessage("PrimalLink2 offered to " + recipient.getName() + ".");
        recipient.sendMessage(caster.getName() + " offers PrimalLink2. Right-click them to accept.");
        return null;
    }
    @Override public ArrayList<AbilityInformation> getCombination() {
        var result = new ArrayList<AbilityInformation>();
        result.add(new AbilityInformation("SpiritTether", ClickType.LEFT_CLICK));
        result.add(new AbilityInformation("LightTether", ClickType.LEFT_CLICK));
        result.add(new AbilityInformation("DarkTether", ClickType.LEFT_CLICK));
        return result;
    }
    @Override public String getName() { return "PrimalLink2"; }
    @Override public long getCooldown() {
        return Math.clamp(SpiritModule.getConfig().getLong(path() + "Cooldown", 5000), 0, 120000);
    }
    @Override public boolean consumesSustainedStamina() { return PrimalConnectionLease.controlsCaster(player); }

    private static void forget(Player player) {
        UUID id = player.getUniqueId();
        OFFERS.remove(id);
        OFFERS.values().removeIf(offer -> offer.recipient().equals(id));
        PrimalConnectionLease.cancelFor(player);
    }

    public static final class Controls implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void accept(PlayerInteractEntityEvent event) {
            Player recipient = event.getPlayer();
            if (PrimalConnectionLease.controlsCaster(recipient)) { event.setCancelled(true); return; }
            if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Player caster)) return;
            Offer offer = OFFERS.get(caster.getUniqueId());
            if (offer == null || !awaiting(caster) || !offer.recipient().equals(recipient.getUniqueId())
                    || recipient.getWorld() != caster.getWorld()
                    || recipient.getLocation().distanceSquared(caster.getLocation()) > 9) return;
            OFFERS.remove(caster.getUniqueId(), offer);
            if (new PrimalLink2(caster).begin(recipient, true)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void sneak(PlayerToggleSneakEvent event) {
            if (event.isSneaking()) forget(event.getPlayer());
        }
        @EventHandler public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }
        @EventHandler public void death(PlayerDeathEvent event) { forget(event.getEntity()); }
        @EventHandler public void changedWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void teleport(PlayerTeleportEvent event) { PrimalConnectionLease.cancelFor(event.getPlayer()); }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void attack(EntityDamageByEntityEvent event) {
            Player caster = event.getDamager() instanceof Player player ? player
                    : event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player player ? player : null;
            if (PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void shoot(EntityShootBowEvent event) {
            if (event.getEntity() instanceof Player caster && PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void launch(ProjectileLaunchEvent event) {
            if (event.getEntity().getShooter() instanceof Player caster && PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void interact(PlayerInteractEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void breakBlock(BlockBreakEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void placeBlock(BlockPlaceEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }
    }
}