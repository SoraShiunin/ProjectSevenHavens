package com.projectsevenhavens.spirit.listeners;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import com.projectsevenhavens.spirit.ability.spirit.SpiritTether;
import com.projectsevenhavens.spirit.ability.light.LightTether;
import com.projectsevenhavens.spirit.ability.dark.DarkTether;
import com.projectsevenhavens.spirit.ability.primal.PrimalLightTether;
import com.projectsevenhavens.spirit.ability.primal.PrimalDarkTether;
import com.projectsevenhavens.spirit.ability.dark.HuntStance;
import com.projectsevenhavens.spirit.ability.dark.PredatorStance;
import com.projectsevenhavens.spirit.ability.light.Wish2;
import com.projectsevenhavens.spirit.ability.light.Lumen;
import com.projectsevenhavens.spirit.ability.light.LightBarrier;
import com.projectsevenhavens.spirit.ability.dark.MaliceStance;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.ability.light.LightDome;
import com.projectsevenhavens.spirit.ability.light.EnergyTransfer;
import com.projectsevenhavens.spirit.ability.spirit.EnergyScreech;
import com.projectsevenhavens.spirit.ability.spirit.MomentumExchange;
import com.projectsevenhavens.spirit.ability.spirit.Float2;
import com.projectsevenhavens.spirit.ability.spirit.Agility2;
import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.dark.Berserker;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge;
import com.projectsevenhavens.spirit.ability.dark.DarkBlast;
import com.projectsevenhavens.spirit.ability.dark.DarkDash;
import com.projectsevenhavens.spirit.ability.dark.DarkSoar;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.Onslaught;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.dark.Shadow;
import com.projectsevenhavens.spirit.ability.dark.Strike;
import com.projectsevenhavens.spirit.ability.light.Alleviate;
import com.projectsevenhavens.spirit.ability.light.Enlightenment;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeamCharge;
import com.projectsevenhavens.spirit.ability.light.LightBlast;
import com.projectsevenhavens.spirit.ability.light.LightDash;
import com.projectsevenhavens.spirit.ability.light.LightShot;
import com.projectsevenhavens.spirit.ability.light.LightSoar;
import com.projectsevenhavens.spirit.ability.light.LuminousCorruption;
import com.projectsevenhavens.spirit.ability.light.Orb;
import com.projectsevenhavens.spirit.ability.light.Safeguard;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.light.Shelter.ShelterType;
import com.projectsevenhavens.spirit.ability.light.Wish;
import com.projectsevenhavens.spirit.ability.lightspirit.passive.Afterglow;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.primal.CallingRift2;
import com.projectsevenhavens.spirit.ability.primal.Exchange;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.Float;
import com.projectsevenhavens.spirit.ability.spirit.Paint;
import com.projectsevenhavens.spirit.ability.spirit.Possess;
import com.projectsevenhavens.spirit.ability.spirit.Soar;
import com.projectsevenhavens.spirit.ability.spirit.SpiritBlast;
import com.projectsevenhavens.spirit.ability.spirit.SpiritStruck;
import com.projectsevenhavens.spirit.ability.spirit.Swap;
import com.projectsevenhavens.spirit.ability.spirit.Vanish;
import com.projectsevenhavens.spirit.ability.spirit.Vortex;
import com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket;
import com.projectsevenhavens.spirit.ability.spirit.passive.EnergyVeil;
import com.projectsevenhavens.spirit.ability.water.Corrupt;
import com.projectsevenhavens.spirit.ability.water.Purify;
import com.projectsevenhavens.spirit.utilities.TempSpectator;


public class Abilities implements Listener {
	
	@EventHandler
    public void EnergyVeilxpGain(PlayerExpChangeEvent event) {
        if (event.getAmount() <= 0) return;
        Player player = event.getPlayer();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        CoreAbility veil = CoreAbility.getAbility(EnergyVeil.class);
        if (veil == null || !veil.isEnabled() || profile == null || !profile.hasElement(SpiritElement.NEUTRAL)
                || !profile.canBendPassive(veil) || !profile.canUsePassive(veil)) return;
        double boosted = Math.floor(event.getAmount() * EnergyVeil.veilApply(player));
        event.setAmount((int) Math.min(Integer.MAX_VALUE, boosted));
    }

    /** Contact passives observe a real, uncancelled hit. The shared listener already emitted the swing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpiritContact(EntityDamageByEntityEvent event) {
        if (event.getCause() != DamageCause.ENTITY_ATTACK || event.getFinalDamage() <= 0
                || !(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || DamageHandler.isReceivingDamage(target) || com.projectsevenhavens.GeneralMethods.isFakeEvent(event)) return;
        var profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null || !profile.canCurrentlyBendWithWeapons()
                || com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
                || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
                || BendingListener.spiritInputReserved(player, profile.getBoundAbilityName())) return;
        var bound = profile.getBoundAbility();
        if (bound instanceof SpiritStruck && profile.canBend(bound)) new SpiritStruck(player, target);
        else if (bound instanceof LuminousCorruption && profile.canBend(bound)) new LuminousCorruption(player, target);
    }

	@EventHandler(ignoreCancelled = true)
	public void onPlayerDamage(EntityDamageEvent event) {
		
		if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() == DamageCause.FALL && Skyrocket.protectsFromFall(player)) {
            event.setCancelled(true);
            return;
        }
        var shadow = CoreAbility.getAbility(player, com.projectsevenhavens.spirit.ability.dark.Shadow.class);
        if (shadow != null && shadow.protectsCaster()) {
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        BendingPlayer owner = BendingPlayer.getBendingPlayer(player);
        CoreAbility passive = CoreAbility.getAbility(Afterglow.class);
        if (owner == null || passive == null || !owner.hasElement(SpiritElement.LIGHT)
                || !owner.canBendPassive(passive) || !owner.canUsePassive(passive)) return;
        // Spigot's death event is final. The first residue pulse is scheduled for the next tick.
        new Afterglow(player, player.getLocation());
    }

	@EventHandler
	public void removeBlocks(EntityChangeBlockEvent event) {
		if (event.getEntityType() == EntityType.FALLING_BLOCK) {
			if(Skyrocket.fallingBlocks.remove(event.getEntity())){
				event.setCancelled(true);
			}
		}
	}
    /** Air, block and contact punches reach this handler once, after normal combo dispatch. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(PlayerSwingEvent event) {
        Player player = event.getPlayer();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null || !profile.canBendInWorld()) return;
        if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
                || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
                || !profile.canCurrentlyBendWithWeapons()
                || BendingListener.spiritInputReserved(player, profile.getBoundAbilityName())) return;
        CoreAbility selected = profile.getBoundAbility();
        if (selected == null || !selected.isEnabled()) return;
        switch (profile.getBoundAbilityName().toLowerCase(java.util.Locale.ROOT)) {
            case "lumen" -> {
                if (event.getContact() == null) Lumen.punch(player, null);
                else if (event.getContact() instanceof LivingEntity hit && Lumen.punch(player, hit)) event.setCancelled(true);
            }
            case "huntstance" -> new HuntStance(player);
            case "predatorstance" -> new PredatorStance(player);
            case "malicestance" -> new MaliceStance(player);
            case "agility2" -> new Agility2(player, false);
            case "agility" -> { if (!profile.isOnCooldown("Dash")) new Dash(player); }
            case "lightagility" -> { if (!profile.isOnCooldown("LightDash")) new LightDash(player); }
            case "darkagility" -> { if (!profile.isOnCooldown("DarkDash")) new DarkDash(player); }
            case "vortex" -> { if (!profile.isOnCooldown("Vortex")) new Vortex(player); }
            case "berserker" -> new Berserker(player);
            case "shackle" -> new Shackle(player);
            case "swap" -> Swap.punch(player);
            case "lightshot" -> new LightShot(player);
            case "shelter" -> Shelter.punch(player);
            case "strike" -> new Strike(player);
            case "lightblast" -> { if (!CoreAbility.hasAbility(player, LightBlast.class)) new LightBlast(player, LightBlast.LightBlastType.CLICK); }
            case "darkblast" -> { if (!CoreAbility.hasAbility(player, DarkBlast.class)) new DarkBlast(player, DarkBlast.DarkBlastType.CLICK); }
            case "spiritblast" -> new SpiritBlast(player);
            case "calling" -> new Calling(player);
            case "callingrift" -> new CallingRift(player);
            case "callingrift2" -> new CallingRift2(player, false);
            case "paint" -> Paint.input(player, true);
            case "exchange" -> new Exchange(player);
            case "momentumexchange" -> MomentumExchange.punch(player);
            case "float2" -> Float2.punch(player);
            case "float" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Float.class)) new Float(player); }
            case "onslaught" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Onslaught.class)) new Onslaught(player); }
            case "lightbeam" -> {
                var charge = CoreAbility.getAbility(player, LightBeamCharge.class);
                if (charge != null && profile.canBend(selected) && !CoreAbility.hasAbility(player, LightBeam.class) && charge.launch())
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.4F, 1.5F);
            }
            case "darkbeam" -> {
                var charge = CoreAbility.getAbility(player, DarkBeamCharge.class);
                if (charge != null && profile.canBend(selected) && !CoreAbility.hasAbility(player, DarkBeam.class) && charge.launch())
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.4F, .5F);
            }
        }
    }

    /** Called only on the accepted down edge, after exit controls, reservations and combo recording. */
    public static void sneak(Player player, BendingPlayer profile) {
        var selected = profile.getBoundAbility();
        if (selected == null || !selected.isEnabled()) return;
        switch (profile.getBoundAbilityName().toLowerCase(java.util.Locale.ROOT)) {
            case "energyscreech" -> new EnergyScreech(player);
            case "momentumexchange" -> MomentumExchange.cancel(player);
            case "float2" -> Float2.cancel(player);
            case "sap" -> new Sap(player);
            case "wish2" -> new Wish2(player);
            case "lightbarrier" -> new LightBarrier(player);
            case "lightdome" -> new LightDome(player);
            case "energytransfer" -> new EnergyTransfer(player);
            case "spirittether" -> new SpiritTether(player);
            case "lighttether" -> new LightTether(player);
            case "darktether" -> new DarkTether(player);
            case "primallighttether" -> new PrimalLightTether(player);
            case "primaldarktether" -> new PrimalDarkTether(player);
            case "callingrift" -> new CallingRift(player, true);
            case "callingrift2" -> new CallingRift2(player, true);
            case "alleviate" -> new Alleviate(player);
            case "intoxicate" -> new Intoxicate(player);
            case "corrupt" -> new Corrupt(player);
            case "purify" -> new Purify(player);
            case "paint" -> Paint.input(player, false);
            case "agility2" -> new Agility2(player, true);
            case "agility" -> { if (!profile.isOnCooldown("Soar")) new Soar(player); }
            case "lightagility" -> { if (!profile.isOnCooldown("LightSoar")) new LightSoar(player); }
            case "darkagility" -> { if (!profile.isOnCooldown("DarkSoar")) new DarkSoar(player); }
            case "possess" -> { if (!CoreAbility.hasAbility(player, Possess.class)) new Possess(player); }
            case "shelter" -> { if (!CoreAbility.hasAbility(player, Shelter.class)) new Shelter(player, ShelterType.SHIFT); }
            case "vanish" -> new Vanish(player);
            case "orb" -> new Orb(player);
            case "wish" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Wish.class)) new Wish(player); }
            case "enlightenment" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Enlightenment.class)) new Enlightenment(player); }
            case "corruption" -> { if (!CoreAbility.hasAbility(player, Corruption.class)) new Corruption(player); }
            case "safeguard" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Safeguard.class)) new Safeguard(player); }
            case "shadow" -> { if (profile.canBend(selected) && !CoreAbility.hasAbility(player, Shadow.class)) new Shadow(player); }
            case "lightbeam", "darkbeam" -> {
                if (SpiritBeam.hasCast(player) || !profile.canBend(selected)) return;
                CoreAbility charge = selected instanceof LightBeam ? new LightBeamCharge(player) : new DarkBeamCharge(player);
                if (charge.isStarted() && !charge.isRemoved())
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, .3F, .5F);
            }
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        if (Possess.getPossessed(event.getEntity()) != null) {
            Possess possess = Possess.getPossessed(event.getEntity());
            possess.remove();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPaintSample(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        var profile = BendingPlayer.getBendingPlayer(event.getPlayer());
        if (profile == null || !"Paint".equalsIgnoreCase(profile.getBoundAbilityName()) || event.getClickedBlock() == null
                || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY || !profile.canCurrentlyBendWithWeapons()
                || com.projectsevenhavens.ability.util.MultiAbilityManager.hasMultiAbilityBound(event.getPlayer())
                || BendingListener.spiritInputReserved(event.getPlayer(), profile.getBoundAbilityName())) return;
        if (Paint.sample(event.getPlayer(), event.getClickedBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerLeave(PlayerQuitEvent event) {
        TempSpectator.destroy(event.getPlayer());
    }
}