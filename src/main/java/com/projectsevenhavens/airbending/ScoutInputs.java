package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        SpiritScout current = action == Action.SNEAK_DOWN && "SpiritScout".equals(name) ? active(player) : null;
        int gesture = BloodRules.breeze_scout_gesture(action == Action.SNEAK_DOWN, action == Action.SNEAK_UP,
                "SpiritScout".equals(name), "Taming".equals(name), "WhistleCall".equals(name), current != null);
        if (gesture == -1) {
            var scout = active(player);
            if (scout != null) scout.sneak(false);
            var tame = CoreAbility.getAbility(player, Taming.class);
            var liveBranch52 = BloodGate.ScoutInputs_handle_branch1.observe(tame != null);
            if (liveBranch52.probe == 2) liveBranch52 = liveBranch52.observe(tame.charging());
            if (liveBranch52.accept()) tame.remove();
            var call = CoreAbility.getAbility(player, WhistleCall.class);
            var liveBranch53 = BloodGate.ScoutInputs_handle_branch2.observe(call != null);
            if (liveBranch53.probe == 2) liveBranch53 = liveBranch53.observe(call.charging());
            if (liveBranch53.accept()) call.remove();
            return BloodRules.animal_held(scout != null, false, tame != null && tame.charging(),
                    call != null && call.charging());
        }
        switch (gesture) {
            case 1 -> new SpiritScout(player);
            case 2 -> current.sneak(true);
            case 3 -> new Taming(player);
            case 4 -> new WhistleCall(player);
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
        return BloodRules.animal_held(scout != null, scout != null && scout.projecting(),
                tame != null && !tame.isRemoved() && tame.charging(),
                call != null && !call.isRemoved() && call.charging());
    }

    public static boolean restricted(Player player) {
        var scout = active(player);
        boolean pending = ScoutReturn.pending(player);
        return scout == null ? pending : (scout.state(pending) & BloodRules.ANIMAL_OP_RESTRICTED) != 0;
    }

    public static boolean maintaining(Player player, CoreAbility ability) {
        return ability instanceof SpiritScout scout && active(player) == scout
                && (scout.state(ScoutReturn.pending(player)) & BloodRules.ANIMAL_OP_MAINTAIN) != 0;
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
        var liveBranch54 = BloodGate.ScoutInputs_input_branch1.observe(scout != null);
        if (liveBranch54.probe == 2) liveBranch54 = liveBranch54.observe(scout.exploring());
        if (liveBranch54.accept()) scout.sneak(event.getInput().isSneak());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        var scout = active(event.getPlayer());
        int action = BloodRules.animal_movement(ScoutReturn.pending(event.getPlayer()), scout != null && scout.projecting());
        var effectGate32 = BloodGate.ScoutInputs_move_effect1.observe(action == BloodRules.ANIMAL_OP_ABORT);
        if (effectGate32.probe == 2) effectGate32 = effectGate32.observe(action == BloodRules.ANIMAL_OP_TRAVEL_SCOUT);
        if (effectGate32.probe == 3) effectGate32 = effectGate32.observe(scout.travel(event.getFrom(), event.getTo()));
        if (effectGate32.accept()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        var gate275 = BloodGate.ScoutInputs_mode_gate1.observe(restricted(event.getPlayer()));
        if (gate275.probe == 2) gate275 = gate275.observe(internalMode(event));
        if (gate275.accept()) {
            event.setCancelled(true);
            var scout = active(event.getPlayer());
            if (scout != null) scout.interrupt();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        var effectGate33 = BloodGate.ScoutInputs_teleport_effect1.observe(restricted(event.getPlayer()));
        if (effectGate33.probe == 2) effectGate33 = effectGate33.observe(ScoutReturn.returning(event));
        if (effectGate33.accept()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void portal(PlayerPortalEvent event) {
        if (restricted(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        var effectGate34 = BloodGate.ScoutInputs_interact_effect1.observe(restricted(event.getPlayer()));
        if (effectGate34.probe == 2) effectGate34 = effectGate34.observe(SpiritScout.body(event.getRightClicked()) != null);
        if (effectGate34.accept()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interactAt(PlayerInteractAtEntityEvent event) { interact(event); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dispense(BlockDispenseArmorEvent event) {
        if (SpiritScout.body(event.getTargetEntity()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void creatureTeleport(EntityTeleportEvent event) {
        var effectGate35 = BloodGate.ScoutInputs_creatureTeleport_effect1.observe(WhistleCall.called(event.getEntity()));
        if (effectGate35.probe == 2) effectGate35 = effectGate35.observe(SpiritScout.body(event.getEntity()) != null);
        if (effectGate35.accept())
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        var effectGate36 = BloodGate.ScoutInputs_target_effect1.observe(event.getTarget() != null);
        if (effectGate36.probe == 2) effectGate36 = effectGate36.observe(Taming.calm(event.getEntity()) != null);
        if (effectGate36.accept()) event.setCancelled(true);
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
        if (calm == null) return;
        double damage = event.getFinalDamage();
        if (BloodRules.animal_injury(damage, damage > 0 && GeneralMethods.isFakeEvent(event))) calm.remove();
    }

    private record Strike(Player player, DamageSource source, double damage) {
        int disposition(boolean waitForReturn) {
            boolean online = player.isOnline();
            var decision171 = BloodGate.ScoutInputs_disposition_decision1.observe(waitForReturn);
            if (decision171.probe == 2) decision171 = decision171.observe(online);
            if (decision171.probe == 3) decision171 = decision171.observe(ScoutReturn.pending(player));
            boolean pending = decision171.accept();
            var decision172 = BloodGate.ScoutInputs_disposition_decision2.observe(online);
            if (decision172.probe == 2) decision172 = decision172.observe(pending);
            boolean ready = decision172.accept();
            GameMode mode = ready ? player.getGameMode() : null;
            return BloodRules.breeze_strike(online, pending, ready && player.isDead(), ready && player.isInvulnerable(),
                    mode == GameMode.SPECTATOR, mode == GameMode.CREATIVE,
                    ready && Commands.invincible.contains(player.getName()));
        }
        void apply() { player.damage(damage, source); }
    }

    // Redirect before a melee input can fire twice. The real player still receives a normal cancellable damage event.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void bodyHit(EntityDamageEvent event) {
        SpiritScout scout = SpiritScout.body(event.getEntity());
        if (scout == null) return;
        event.setCancelled(true);
        Player owner = scout.getPlayer();
        if (!BloodRules.breeze_body_hit(scout.exploring(), event.getEntity().isInvulnerable(), event.getDamage(),
                GeneralMethods.isFakeEvent(event), owner.hasMetadata("BendingImmunity"),
                Commands.invincible.contains(owner.getName()))) return;
        Entity source = event.getDamageSource().getCausingEntity();
        if (Taming.calm(source) != null) return;
        if (source instanceof Tameable pet && pet.getOwner() instanceof Player tamer) source = tamer;
        if (source instanceof Player attacker) {
            var liveBranch55 = BloodGate.ScoutInputs_bodyHit_branch1.observe(BloodRules.breeze_body_attack(attacker == owner,
                attacker.isOnline(), attacker.isOnline() && restricted(attacker), attacker.getWorld() == owner.getWorld(),
                owner.getWorld().getPVP()));
            if (liveBranch55.probe == 2) liveBranch55 = liveBranch55.observe(BendingBoardManager.isTeammate(attacker, owner));
            if (liveBranch55.probe == 3) liveBranch55 = liveBranch55.observe(RegionProtection.isRegionProtected(attacker, event.getEntity().getLocation(), scout));
            if (liveBranch55.accept()) return;
        }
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
        if (BloodRules.animal_recovery_tick(CoreAbility.getCurrentTick())) ScoutReturn.retry(false);
        for (Strike strike : List.copyOf(strikes)) {
            int disposition = strike.disposition(true);
            if (disposition == 0) continue;
            strikes.remove(strike);
            if (disposition > 0) strike.apply();
        }
    }

    @Override public void clear() {
        for (var type : TECHNIQUES)
            for (var cast : List.copyOf(CoreAbility.getAbilities(type))) cast.remove();
        ScoutReturn.retry(!ProjectSevenHavens.plugin.isEnabled());
        for (Strike strike : List.copyOf(strikes)) if (strike.disposition(false) > 0) strike.apply();
        strikes.clear();
        recoverOnline = true;
    }
}
