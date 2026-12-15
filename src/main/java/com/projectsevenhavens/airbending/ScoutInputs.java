package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.wilds.WildsInput;

/** Controls shared by the three Spiritual techniques. PrimalLink's event guards also restrict scouts. */
public final class ScoutInputs implements WildsInput {
    private final List<Strike> strikes = new ArrayList<>();
    private boolean recoverOnline = true;

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.SNEAK_UP) {
            var scout = active(player);
            if (scout != null) scout.sneak(false);
            var tame = CoreAbility.getAbility(player, Taming.class);
            if (tame != null && tame.charging()) tame.remove();
            var call = CoreAbility.getAbility(player, WhistleCall.class);
            if (call != null && call.charging()) call.remove();
            return scout != null || tame != null && tame.charging() || call != null && call.charging();
        }
        if (action != Action.SNEAK_DOWN || name == null) return false;
        switch (name) {
            case "SpiritScout" -> {
                SpiritScout scout = active(player);
                if (scout != null) scout.sneak(true);
                else new SpiritScout(player);
            }
            case "Taming" -> new Taming(player);
            case "WhistleCall" -> new WhistleCall(player);
            default -> { return false; }
        }
        return true;
    }

    private static SpiritScout active(Player player) {
        var scout = CoreAbility.getAbility(player, SpiritScout.class);
        return scout != null && scout.getPlayer() == player && !scout.isRemoved() ? scout : null;
    }

    public static boolean charging(Player player) {
        var scout = active(player);
        var tame = CoreAbility.getAbility(player, Taming.class);
        var call = CoreAbility.getAbility(player, WhistleCall.class);
        return scout != null && !scout.projecting() || tame != null && !tame.isRemoved() && tame.charging()
                || call != null && !call.isRemoved() && call.charging();
    }

    public static boolean restricted(Player player) {
        var scout = active(player);
        return scout != null && scout.projecting() || ScoutReturn.pending(player);
    }

    public static boolean maintaining(Player player, CoreAbility ability) {
        return ability instanceof SpiritScout scout && active(player) == scout && scout.exploring()
                && !ScoutReturn.pending(player);
    }

    public static boolean internalMode(PlayerGameModeChangeEvent event) { return ScoutReturn.internal(event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void join(PlayerJoinEvent event) { ScoutReturn.restore(event.getPlayer(), null); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switchSlot(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() == event.getNewSlot()) return;
        var tame = CoreAbility.getAbility(event.getPlayer(), Taming.class);
        if (tame != null) tame.remove();
        var call = CoreAbility.getAbility(event.getPlayer(), WhistleCall.class);
        if (call != null) call.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void sneak(PlayerToggleSneakEvent event) {
        var scout = active(event.getPlayer());
        if (scout != null) scout.sneak(event.isSneaking());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void input(PlayerInputEvent event) {
        var scout = active(event.getPlayer());
        if (scout != null && scout.exploring()) scout.sneak(event.getInput().isSneak());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        var scout = active(event.getPlayer());
        if (ScoutReturn.pending(event.getPlayer()) || scout != null && scout.projecting()
                && !scout.travel(event.getFrom(), event.getTo())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        if (restricted(event.getPlayer()) && !internalMode(event)) {
            event.setCancelled(true);
            var scout = active(event.getPlayer());
            if (scout != null) scout.interrupt();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        if (restricted(event.getPlayer()) && !ScoutReturn.returning(event)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void portal(PlayerPortalEvent event) {
        if (restricted(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (restricted(event.getPlayer()) || SpiritScout.body(event.getRightClicked()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interactAt(PlayerInteractAtEntityEvent event) { interact(event); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dispense(BlockDispenseArmorEvent event) {
        if (SpiritScout.body(event.getTargetEntity()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void creatureTeleport(EntityTeleportEvent event) {
        if (WhistleCall.called(event.getEntity()) || SpiritScout.body(event.getEntity()) != null)
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() != null && Taming.calm(event.getEntity()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void attack(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager();
        if (source instanceof Projectile shot && shot.getShooter() instanceof Entity shooter) source = shooter;
        if (Taming.calm(source) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        Taming calm = Taming.calm(event.getEntity());
        if (calm != null && event.getFinalDamage() > 0 && !GeneralMethods.isFakeEvent(event)) calm.remove();
    }

    private record Strike(Player player, DamageSource source, double damage) {
        void apply() {
            if (player.isOnline() && !player.isDead() && !player.isInvulnerable()
                    && player.getGameMode() != GameMode.SPECTATOR && player.getGameMode() != GameMode.CREATIVE
                    && !Commands.invincible.contains(player.getName())) player.damage(damage, source);
        }
    }

    // Redirect before a melee input can fire twice. The real player still receives a normal cancellable damage event.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void bodyHit(EntityDamageEvent event) {
        SpiritScout scout = SpiritScout.body(event.getEntity());
        if (scout == null) return;
        event.setCancelled(true);
        Player owner = scout.getPlayer();
        if (!scout.exploring() || event.getEntity().isInvulnerable() || !(event.getDamage() > 0)
                || !Double.isFinite(event.getDamage()) || GeneralMethods.isFakeEvent(event)
                || owner.hasMetadata("BendingImmunity") || Commands.invincible.contains(owner.getName())) return;
        Entity source = event.getDamageSource().getCausingEntity();
        if (Taming.calm(source) != null) return;
        if (source instanceof Tameable pet && pet.getOwner() instanceof Player tamer) source = tamer;
        if (source instanceof Player attacker && (attacker == owner || !attacker.isOnline() || restricted(attacker)
                || attacker.getWorld() != owner.getWorld() || !owner.getWorld().getPVP()
                || BendingBoardManager.isTeammate(attacker, owner)
                || RegionProtection.isRegionProtected(attacker, event.getEntity().getLocation(), scout))) return;
        if (!scout.exploring()) return;
        scout.remove();
        strikes.add(new Strike(owner, event.getDamageSource(), event.getDamage()));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(EntityDeathEvent event) {
        SpiritScout scout = SpiritScout.body(event.getEntity());
        if (scout == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        scout.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void unload(EntitiesUnloadEvent event) {
        for (var entity : event.getEntities()) {
            var scout = SpiritScout.body(entity);
            if (scout != null) scout.remove();
            var tame = Taming.calm(entity);
            if (tame != null) tame.remove();
            WhistleCall.unload(entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloadWorld(WorldUnloadEvent event) {
        for (SpiritScout scout : List.copyOf(CoreAbility.getAbilities(SpiritScout.class)))
            if (scout.getLocation().getWorld() == event.getWorld()) scout.remove();
    }

    private static final List<Class<? extends CoreAbility>> TECHNIQUES = List.of(SpiritScout.class, Taming.class, WhistleCall.class);

    @Override public void leave(Player player) {
        for (var type : TECHNIQUES)
            for (var cast : List.copyOf(CoreAbility.getAbilities(player, type)))
                if (cast.getPlayer() == player) cast.remove();
    }

    @Override public void tick() {
        if (recoverOnline) {
            recoverOnline = false;
            for (Player player : Bukkit.getOnlinePlayers()) if (active(player) == null) ScoutReturn.restore(player, null);
        }
        if (CoreAbility.getCurrentTick() % 5 == 0) ScoutReturn.retry(false);
        for (Strike strike : List.copyOf(strikes)) {
            if (strike.player.isOnline() && ScoutReturn.pending(strike.player)) continue;
            strikes.remove(strike);
            strike.apply();
        }
    }

    @Override public void clear() {
        for (var type : TECHNIQUES)
            for (var cast : List.copyOf(CoreAbility.getAbilities(type))) cast.remove();
        ScoutReturn.retry(!ProjectSevenHavens.plugin.isEnabled());
        for (Strike strike : List.copyOf(strikes)) strike.apply();
        strikes.clear();
        recoverOnline = true;
    }
}
