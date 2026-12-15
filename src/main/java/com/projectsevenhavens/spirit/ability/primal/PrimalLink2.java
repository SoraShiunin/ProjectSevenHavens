package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.HashSet;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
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
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

/** A pending offer reserves both players but grants no access. */
public final class PrimalLink2 extends PrimalLink {
    private static final class Offer {
        final Player caster, recipient;
        final PrimalLink2 pending;
        final World world;
        final long expiry;
        long acceptAt = Long.MAX_VALUE;
        PlayerInteractEntityEvent acceptance;

        Offer(Player caster, Player recipient, int ticks) {
            this.caster = caster;
            this.recipient = recipient;
            this.pending = new PrimalLink2(caster);
            this.world = caster.getWorld();
            this.expiry = getCurrentTick() + ticks;
        }

        boolean ready() {
            if (getCurrentTick() >= expiry || caster.getWorld() != world
                    || !PrimalConnectionLease.available(caster, recipient, true)) return false;
            var profile = BendingPlayer.getBendingPlayer(caster);
            var combo = getAbility(PrimalLink2.class);
            return profile != null && profile == pending.bPlayer && combo != null && PrimalConnectionLease.authorizedCaster(caster, combo)
                    && profile.canBendIgnoreBinds(combo)
                    && TetherAbility.tripleTargets(caster).contains(recipient)
                    && PrimalConnectionLease.canOffer(caster, recipient, pending);
        }

        boolean close() {
            boolean held = OFFERS.remove(caster.getUniqueId(), this);
            return OFFERS.remove(recipient.getUniqueId(), this) && held;
        }
    }

    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    public PrimalLink2(Player caster) { super(caster); }
    public static boolean awaiting(Player participant) {
        if (participant == null) return false;
        var offer = OFFERS.get(participant.getUniqueId());
        return offer != null && (offer.caster == participant || offer.recipient == participant);
    }

    /** Both Bukkit entity-interact paths reserve the exact offer before ordinary right-click routing. */
    public static boolean reservesAcceptance(Player recipient, Entity target, EquipmentSlot hand) {
        if (hand != EquipmentSlot.HAND || !(target instanceof Player caster)) return false;
        var offer = OFFERS.get(caster.getUniqueId());
        return offer != null && offer.caster == caster && offer.recipient == recipient
                && OFFERS.get(recipient.getUniqueId()) == offer && getCurrentTick() < offer.expiry;
    }

    public static void cleanOffers() {
        PrimalConnectionLease.retryDismounts();
        if (OFFERS.isEmpty()) return;
        for (var offer : new HashSet<>(OFFERS.values())) {
            if (!offer.ready()) { offer.close(); continue; }
            if (getCurrentTick() < offer.acceptAt || !offer.close()) continue;
            if (offer.acceptance != null && offer.acceptance.isCancelled() && !offer.caster.isSneaking()
                    && !offer.recipient.isSneaking() && offer.recipient.hasLineOfSight(offer.caster))
                offer.pending.begin(offer.recipient, true);
        }
    }

    public static void closeAll() {
        OFFERS.clear();
        PrimalConnectionLease.closeAll();
    }

    public boolean offer(Player caster) {
        if (OFFERS.containsKey(caster.getUniqueId()) || OFFERS.size() >= 256 || PrimalConnectionLease.occupied(caster)) return false;
        Player recipient = closest(caster, 4);
        if (recipient == null) return false;
        int ticks = Math.clamp(SpiritModule.getConfig().getInt(path() + "ConsentTicks", 200), 20, 600);
        var offer = new Offer(caster, recipient, ticks);
        if (!offer.ready() || OFFERS.containsKey(caster.getUniqueId()) || OFFERS.containsKey(recipient.getUniqueId())
                || OFFERS.size() >= 256) return false;
        OFFERS.put(caster.getUniqueId(), offer);
        OFFERS.put(recipient.getUniqueId(), offer);
        String ability = getElement().getColor() + getName() + UiColors.TEXT;
        caster.sendMessage(ability + " offered to " + UiColors.LINK + recipient.getName()
                + UiColors.TEXT + ". Release sneak and wait for acceptance.");
        recipient.sendMessage(UiColors.LINK + caster.getName() + UiColors.TEXT + " offers " + ability
                + ". Both release sneak, then right-click them within " + UiColors.WARNING
                + (ticks / 20.0) + " seconds." + UiColors.TEXT + " Sneak again to leave.");
        return true;
    }

    @Override public Object createNewComboInstance(Player caster) {
        offer(caster);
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

    private static void forgetOffer(Player player) {
        Offer offer = OFFERS.get(player.getUniqueId());
        if (offer != null && (offer.caster == player || offer.recipient == player)) offer.close();
    }

    private static void forget(Player player) {
        forgetOffer(player);
        PrimalConnectionLease.cancelFor(player);
    }

    public static final class Controls implements Listener {
        public Controls() {
            for (Player player : Bukkit.getOnlinePlayers()) PrimalConnectionLease.recover(player);
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void join(PlayerJoinEvent event) { PrimalConnectionLease.recover(event.getPlayer()); }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void acceptAt(PlayerInteractAtEntityEvent event) {
            accept(event);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void accept(PlayerInteractEntityEvent event) {
            Player recipient = event.getPlayer();
            if (PrimalConnectionLease.controlsCaster(recipient)) { event.setCancelled(true); return; }
            if (!reservesAcceptance(recipient, event.getRightClicked(), event.getHand())) return;
            Player caster = (Player) event.getRightClicked();
            Offer offer = OFFERS.get(caster.getUniqueId());
            event.setCancelled(true);
            if (offer.acceptAt != Long.MAX_VALUE || caster.isSneaking() || recipient.isSneaking()
                    || !offer.ready() || !recipient.hasLineOfSight(caster)
                    || OFFERS.get(caster.getUniqueId()) != offer || OFFERS.get(recipient.getUniqueId()) != offer) return;
            // PSH consumes this gesture. Never merge if another plugin reclaimed that same click.
            offer.acceptance = event;
            offer.acceptAt = getCurrentTick() + 1;
        }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void sneak(PlayerToggleSneakEvent event) {
            if (event.isSneaking()) forget(event.getPlayer());
        }
        @EventHandler public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }
        @EventHandler public void death(PlayerDeathEvent event) { forget(event.getEntity()); }
        @EventHandler public void changedWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void limitTravel(PlayerTeleportEvent event) {
            if (!PrimalConnectionLease.permitsTeleport(event)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void teleport(PlayerTeleportEvent event) {
            forgetOffer(event.getPlayer());
            PrimalConnectionLease.teleported(event);
        }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void mode(PlayerGameModeChangeEvent event) {
            if (!PrimalConnectionLease.internalMode(event)) forget(event.getPlayer());
        }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void unload(WorldUnloadEvent event) {
            for (var offer : new HashSet<>(OFFERS.values())) if (offer.world == event.getWorld()) offer.close();
            PrimalConnectionLease.unload(event.getWorld());
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void move(PlayerMoveEvent event) {
            if (event instanceof PlayerTeleportEvent) return;
            if (!PrimalConnectionLease.checkHostMove(event.getPlayer(), event.getFrom(), event.getTo()))
                event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void inventory(InventoryOpenEvent event) {
            if (event.getPlayer() instanceof Player caster && PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void click(InventoryClickEvent event) {
            if (event.getWhoClicked() instanceof Player caster && PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void drag(InventoryDragEvent event) {
            if (event.getWhoClicked() instanceof Player caster && PrimalConnectionLease.controlsCaster(caster)) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void drop(PlayerDropItemEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void swap(PlayerSwapHandItemsEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void consume(PlayerItemConsumeEvent event) {
            if (PrimalConnectionLease.controlsCaster(event.getPlayer())) event.setCancelled(true);
        }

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
