package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
            this.expiry = BloodRules.healers_deadline(getCurrentTick(), ticks, true);
        }

        boolean ready() {
            return check(0, getCurrentTick(), false, null);
        }

        // Every check runs against the live pair. Permission and line-of-sight
        // callbacks can invalidate either entry before the gesture is queued.
        private boolean check(int stage, long now, boolean ready, PlayerInteractEntityEvent click) {
            int[] checks = new int[7];
            int count = BloodRules.healers_offer(stage, now, expiry, acceptAt, ready, checks);
            BendingPlayer profile = null;
            com.projectsevenhavens.ability.CoreAbility combo = null;
            for (int i = 0; i < count; i++) {
                boolean allowed = switch (checks[i]) {
                    case 0 -> caster.getWorld() == world;
                    case 1 -> PrimalConnectionLease.available(caster, recipient, true);
                    case 2 -> {
                        profile = BendingPlayer.getBendingPlayer(caster);
                        combo = getAbility(PrimalLink2.class);
                        yield profile != null && profile == pending.bPlayer && combo != null;
                    }
                    case 3 -> PrimalConnectionLease.authorizedCaster(caster, combo);
                    case 4 -> profile.canBendIgnoreBinds(combo);
                    case 5 -> TetherAbility.tripleTargets(caster).contains(recipient);
                    case 6 -> PrimalConnectionLease.canOffer(caster, recipient, pending);
                    case 7 -> !caster.isSneaking();
                    case 8 -> !recipient.isSneaking();
                    case 9 -> ready();
                    case 10 -> recipient.hasLineOfSight(caster);
                    case 11 -> OFFERS.get(caster.getUniqueId()) == this && OFFERS.get(recipient.getUniqueId()) == this;
                    case 12 -> {
                        acceptance = click;
                        acceptAt = BloodRules.healers_deadline(getCurrentTick(), 0, false);
                        yield true;
                    }
                    case 13 -> close();
                    case 14 -> acceptance != null && acceptance.isCancelled();
                    case 15 -> pending.begin(recipient, true);
                    default -> false;
                };
                if (!allowed) return false;
            }
            return count > 0;
        }

        boolean close() {
            boolean held = OFFERS.remove(caster.getUniqueId(), this);
            var decision936 = BloodGate.PrimalLink2_close_decision1.observe(OFFERS.remove(recipient.getUniqueId(), this));
            if (decision936.probe == 2) decision936 = decision936.observe(held);
            return decision936.accept();
        }
    }

    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    public PrimalLink2(Player caster) { super(caster); }
    public static boolean awaiting(Player participant) {
        if (participant == null) return false;
        var offer = OFFERS.get(participant.getUniqueId());
        var decision937 = BloodGate.PrimalLink2_awaiting_decision1.observe(offer != null);
        if (decision937.probe == 2) decision937 = decision937.observe(offer.caster == participant);
        if (decision937.probe == 3) decision937 = decision937.observe(offer.recipient == participant);
        return decision937.accept();
    }

    /** Both Bukkit entity-interact paths reserve the exact offer before ordinary right-click routing. */
    public static boolean reservesAcceptance(Player recipient, Entity target, EquipmentSlot hand) {
        if (hand != EquipmentSlot.HAND || !(target instanceof Player caster)) return false;
        var offer = OFFERS.get(caster.getUniqueId());
        var decision938 = BloodGate.PrimalLink2_reservesAcceptance_decision1.observe(offer != null);
        if (decision938.probe == 2) decision938 = decision938.observe(BloodRules.ghosts_accept(offer.caster == caster, offer.recipient == recipient, OFFERS.get(recipient.getUniqueId()) == offer, getCurrentTick(), offer.expiry));
        return decision938.accept();
    }

    public static void cleanOffers() {
        PrimalConnectionLease.retryDismounts();
        if (OFFERS.isEmpty()) return;
        for (var offer : new HashSet<>(OFFERS.values())) {
            boolean ready = offer.ready();
            offer.check(2, getCurrentTick(), ready, null);
        }
    }

    public static void closeAll() {
        OFFERS.clear();
        PrimalConnectionLease.closeAll();
    }

    public boolean offer(Player caster) {
        double[] invitation = new double[2];
        int ticks = BloodRules.finalsymbiosis_invite(OFFERS.containsKey(caster.getUniqueId()), OFFERS.size(),
                SpiritModule.getConfig().getInt(path() + "ConsentTicks", 200), invitation);
        var gate1972 = BloodGate.PrimalLink2_offer_gate1.observe(ticks == 0);
        if (gate1972.probe == 2) gate1972 = gate1972.observe(PrimalConnectionLease.occupied(caster));
        if (gate1972.accept()) return false;
        Player recipient = closest(caster, invitation[0]);
        if (recipient == null) return false;
        var offer = new Offer(caster, recipient, ticks);
        var decision939 = BloodGate.PrimalLink2_offer_decision1.observe(offer.ready());
        if (decision939.probe == 2) decision939 = decision939.observe(BloodRules.ghosts_offer(OFFERS.containsKey(caster.getUniqueId()), OFFERS.containsKey(recipient.getUniqueId()), OFFERS.size(), ticks) == 0);
        if (decision939.accept()) return false;
        OFFERS.put(caster.getUniqueId(), offer);
        OFFERS.put(recipient.getUniqueId(), offer);
        String ability = getElement().getColor() + getName() + UiColors.TEXT;
        caster.sendMessage(ability + " offered to " + UiColors.LINK + recipient.getName()
                + UiColors.TEXT + ". Release sneak and wait for acceptance.");
        recipient.sendMessage(UiColors.LINK + caster.getName() + UiColors.TEXT + " offers " + ability
                + ". Both release sneak, then right-click them within " + UiColors.WARNING
                + invitation[1] + " seconds." + UiColors.TEXT + " Sneak again to leave.");
        return true;
    }

    @Override public Object createNewComboInstance(Player caster) {
        offer(caster);
        return null;
    }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_PRIMAL_LINK2);
    }
    @Override public String getName() { return "PrimalLink2"; }
    @Override public long getCooldown() {
        return BloodRules.healers_link_limit(SpiritModule.getConfig().getLong(path() + "Cooldown", 5000));
    }
    @Override public boolean consumesSustainedStamina() { return BloodGate.PrimalLink2_consumesSustainedStamina.observe(PrimalConnectionLease.controlsCaster(player)).accept(); }

    private static void forgetOffer(Player player) {
        Offer offer = OFFERS.get(player.getUniqueId());
        var effectGate365 = BloodGate.PrimalLink2_forgetOffer_effect1.observe(offer != null);
        if (effectGate365.probe == 2) effectGate365 = effectGate365.observe(offer.caster == player);
        if (effectGate365.probe == 3) effectGate365 = effectGate365.observe(offer.recipient == player);
        if (effectGate365.accept()) offer.close();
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
            offer.check(1, 0, false, event);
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
