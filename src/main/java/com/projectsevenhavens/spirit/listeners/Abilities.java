package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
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
import com.projectsevenhavens.spirit.ability.dark.Echoes;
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
        var gate2117 = BloodGate.Abilities_EnergyVeilxpGain_gate1.observe(veil == null);
        if (gate2117.probe == 2) gate2117 = gate2117.observe(veil.isEnabled());
        if (gate2117.probe == 3) gate2117 = gate2117.observe(profile == null);
        if (gate2117.probe == 4) gate2117 = gate2117.observe(profile.hasElement(SpiritElement.NEUTRAL));
        if (gate2117.probe == 5) gate2117 = gate2117.observe(profile.canBendPassive(veil));
        if (gate2117.probe == 6) gate2117 = gate2117.observe(profile.canUsePassive(veil));
        if (gate2117.accept()) return;
        event.setAmount(BloodRules.soul_experience(event.getAmount(), EnergyVeil.veilApply(player)));
    }

    /** Contact passives observe a real, uncancelled hit. The shared listener already emitted the swing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpiritContact(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || !BloodRules.soul_melee(event.getFinalDamage(), event.getCause() == DamageCause.ENTITY_ATTACK,
                        com.projectsevenhavens.GeneralMethods.isFakeEvent(event), DamageHandler.isReceivingDamage(target), false)) return;
        var profile = BendingPlayer.getBendingPlayer(player);
        var gate2118 = BloodGate.Abilities_onSpiritContact_gate1.observe(profile == null);
        if (gate2118.probe == 2) gate2118 = gate2118.observe(profile.canCurrentlyBendWithWeapons());
        if (gate2118.probe == 3) gate2118 = gate2118.observe(com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player));
        if (gate2118.probe == 4) gate2118 = gate2118.observe(com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player));
        if (gate2118.probe == 5) gate2118 = gate2118.observe(BendingListener.spiritInputReserved(player, profile.getBoundAbilityName()));
        if (gate2118.accept()) return;
        var bound = profile.getBoundAbility();
        var liveBranch608 = BloodGate.Abilities_onSpiritContact_branch1.observe(bound instanceof SpiritStruck);
        if (liveBranch608.probe == 2) liveBranch608 = liveBranch608.observe(profile.canBend(bound));
        if (liveBranch608.accept()) new SpiritStruck(player, target);
    }

	@EventHandler(ignoreCancelled = true)
	public void onPlayerDamage(EntityDamageEvent event) {
		
		if (!(event.getEntity() instanceof Player player)) return;
        var gate2119 = BloodGate.Abilities_onPlayerDamage_gate1.observe(event.getCause() == DamageCause.FALL);
        if (gate2119.probe == 2) gate2119 = gate2119.observe(Skyrocket.protectsFromFall(player));
        if (gate2119.accept()) {
            event.setCancelled(true);
            return;
        }
        var shadow = CoreAbility.getAbility(player, com.projectsevenhavens.spirit.ability.dark.Shadow.class);
        var gate2120 = BloodGate.Abilities_onPlayerDamage_gate2.observe(shadow != null);
        if (gate2120.probe == 2) gate2120 = gate2120.observe(shadow.protectsCaster());
        if (gate2120.accept()) {
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        BendingPlayer owner = BendingPlayer.getBendingPlayer(player);
        CoreAbility passive = CoreAbility.getAbility(Afterglow.class);
        var gate2121 = BloodGate.Abilities_onDeath_gate1.observe(owner == null);
        if (gate2121.probe == 2) gate2121 = gate2121.observe(passive == null);
        if (gate2121.probe == 3) gate2121 = gate2121.observe(owner.hasElement(SpiritElement.LIGHT));
        if (gate2121.probe == 4) gate2121 = gate2121.observe(owner.canBendPassive(passive));
        if (gate2121.probe == 5) gate2121 = gate2121.observe(owner.canUsePassive(passive));
        if (gate2121.accept()) return;
        // Spigot's death event is final. The first residue pulse is scheduled for the next tick.
        new Afterglow(player, player.getLocation());
    }

    /** Air, block and contact punches reach this handler once, after normal combo dispatch. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(PlayerSwingEvent event) {
        Player player = event.getPlayer();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        var gate2122 = BloodGate.Abilities_onClick_gate1.observe(profile == null);
        if (gate2122.probe == 2) gate2122 = gate2122.observe(profile.canBendInWorld());
        if (gate2122.accept()) return;
        var gate2123 = BloodGate.Abilities_onClick_gate2.observe(com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player));
        if (gate2123.probe == 2) gate2123 = gate2123.observe(com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player));
        if (gate2123.probe == 3) gate2123 = gate2123.observe(profile.canCurrentlyBendWithWeapons());
        if (gate2123.probe == 4) gate2123 = gate2123.observe(BendingListener.spiritInputReserved(player, profile.getBoundAbilityName()));
        if (gate2123.accept()) return;
        CoreAbility selected = profile.getBoundAbility();
        var liveBranch609 = BloodGate.Abilities_onClick_branch1.observe(selected == null);
        if (liveBranch609.probe == 2) liveBranch609 = liveBranch609.observe(selected.isEnabled());
        if (liveBranch609.accept()) return;
        dispatch(player, profile, selected, event);
    }

    /** Called only on the accepted down edge, after exit controls, reservations and combo recording. */
    public static void sneak(Player player, BendingPlayer profile) {
        var selected = profile.getBoundAbility();
        var liveBranch610 = BloodGate.Abilities_sneak_branch1.observe(selected == null);
        if (liveBranch610.probe == 2) liveBranch610 = liveBranch610.observe(selected.isEnabled());
        if (liveBranch610.accept()) return;
        dispatch(player, profile, selected, null);
    }

    private static final java.util.List<String> BINDS = java.util.List.of(
            "", "agility", "agility2", "alleviate", "berserker", "calling",
            "callingrift", "callingrift2", "corrupt", "corruption", "darkagility", "darkbeam",
            "darkblast", "darktether", "echoes", "energyscreech", "energytransfer", "enlightenment",
            "exchange", "float", "float2", "huntstance", "intoxicate", "lightagility",
            "lightbarrier", "lightbeam", "lightblast", "lightdome", "lightshot", "lighttether",
            "lumen", "malicestance", "momentumexchange", "onslaught", "orb", "paint",
            "possess", "predatorstance", "primaldarktether", "primallighttether", "purify", "safeguard",
            "sap", "shackle", "shadow", "shelter", "spiritblast", "spirittether",
            "strike", "swap", "vanish", "vortex", "wish", "wish2");

    // Keep callbacks ordered. In particular, canBend may itself start or end the selected ability.
    private static void dispatch(Player player, BendingPlayer profile, CoreAbility selected, PlayerSwingEvent event) {
        int binding = BINDS.indexOf(profile.getBoundAbilityName().toLowerCase(java.util.Locale.ROOT));
        int action = BloodRules.spirits_dispatch(binding, event == null);
        var gate2124 = BloodGate.Abilities_dispatch_gate1.observe(action == 0);
        if (gate2124.probe == 2) gate2124 = gate2124.observe(action < 0);
        if (gate2124.probe == 3) gate2124 = gate2124.observe(profile.canBend(selected));
        if (gate2124.accept()) return;
        action = Math.abs(action);
        String cooldown = switch (action) {
            case 6 -> "Dash";
            case 7 -> "LightDash";
            case 8 -> "DarkDash";
            case 9 -> "Vortex";
            case 52 -> "Soar";
            case 53 -> "LightSoar";
            case 54 -> "DarkSoar";
            default -> null;
        };
        var gate2125 = BloodGate.Abilities_dispatch_gate2.observe(cooldown != null);
        if (gate2125.probe == 2) gate2125 = gate2125.observe(profile.isOnCooldown(cooldown));
        if (gate2125.accept()) return;
        Class<? extends CoreAbility> exclusive = switch (action) {
            case 16 -> LightBlast.class;
            case 17 -> DarkBlast.class;
            case 26 -> Float.class;
            case 27 -> Onslaught.class;
            case 55 -> Possess.class;
            case 56 -> Shelter.class;
            case 60 -> Enlightenment.class;
            case 62 -> Safeguard.class;
            case 63 -> Shadow.class;
            default -> null;
        };
        var gate2126 = BloodGate.Abilities_dispatch_gate3.observe(exclusive != null);
        if (gate2126.probe == 2) gate2126 = gate2126.observe(CoreAbility.hasAbility(player, exclusive));
        if (gate2126.accept()) return;
        switch (action) {
            case 1 -> {
                if (event.getContact() == null) Lumen.punch(player, null);
                else if (event.getContact() instanceof LivingEntity hit && Lumen.punch(player, hit)) event.setCancelled(true);
            }
            case 2 -> new HuntStance(player);
            case 3 -> new PredatorStance(player);
            case 4 -> new MaliceStance(player);
            case 5 -> new Agility2(player, false);
            case 6 -> new Dash(player);
            case 7 -> new LightDash(player);
            case 8 -> new DarkDash(player);
            case 9 -> new Vortex(player);
            case 10 -> new Berserker(player);
            case 11 -> new Shackle(player);
            case 12 -> Swap.punch(player);
            case 13 -> new LightShot(player);
            case 14 -> Shelter.punch(player);
            case 15 -> new Strike(player);
            case 16 -> new LightBlast(player, LightBlast.LightBlastType.CLICK);
            case 17 -> new DarkBlast(player, DarkBlast.DarkBlastType.CLICK);
            case 18 -> new SpiritBlast(player);
            case 19 -> new Calling(player);
            case 20 -> new CallingRift(player);
            case 21 -> new CallingRift2(player, false);
            case 22 -> Paint.input(player, true);
            case 23 -> new Exchange(player);
            case 24 -> MomentumExchange.punch(player);
            case 25 -> Float2.punch(player);
            case 26 -> new Float(player);
            case 27 -> new Onslaught(player);
            case 28 -> {
                var charge = CoreAbility.getAbility(player, LightBeamCharge.class);
                var effectGate399 = BloodGate.Abilities_dispatch_effect1.observe(charge != null);
                if (effectGate399.probe == 2) effectGate399 = effectGate399.observe(profile.canBend(selected));
                if (effectGate399.probe == 3) effectGate399 = effectGate399.observe(CoreAbility.hasAbility(player, LightBeam.class));
                if (effectGate399.probe == 4) effectGate399 = effectGate399.observe(charge.launch());
                if (effectGate399.accept())
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.4F, 1.5F);
            }
            case 29 -> {
                var charge = CoreAbility.getAbility(player, DarkBeamCharge.class);
                var effectGate400 = BloodGate.Abilities_dispatch_effect2.observe(charge != null);
                if (effectGate400.probe == 2) effectGate400 = effectGate400.observe(profile.canBend(selected));
                if (effectGate400.probe == 3) effectGate400 = effectGate400.observe(CoreAbility.hasAbility(player, DarkBeam.class));
                if (effectGate400.probe == 4) effectGate400 = effectGate400.observe(charge.launch());
                if (effectGate400.accept())
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.4F, .5F);
            }
            case 30 -> new EnergyScreech(player);
            case 31 -> MomentumExchange.cancel(player);
            case 32 -> Float2.cancel(player);
            case 33 -> new Sap(player);
            case 34 -> new Wish2(player);
            case 35 -> new LightBarrier(player);
            case 36 -> new LightDome(player);
            case 37 -> new EnergyTransfer(player);
            case 38 -> new SpiritTether(player);
            case 39 -> new LightTether(player);
            case 40 -> new DarkTether(player);
            case 41 -> new PrimalLightTether(player);
            case 42 -> new PrimalDarkTether(player);
            case 43 -> new CallingRift(player, true);
            case 44 -> new CallingRift2(player, true);
            case 45 -> new Alleviate(player);
            case 46 -> new Intoxicate(player);
            case 47 -> new Echoes(player);
            case 48 -> new Corrupt(player);
            case 49 -> new Purify(player);
            case 50 -> Paint.input(player, false);
            case 51 -> new Agility2(player, true);
            case 52 -> new Soar(player);
            case 53 -> new LightSoar(player);
            case 54 -> new DarkSoar(player);
            case 55 -> new Possess(player);
            case 56 -> new Shelter(player, ShelterType.SHIFT);
            case 57 -> new Vanish(player);
            case 58 -> new Orb(player);
            case 59 -> new Wish(player);
            case 60 -> new Enlightenment(player);
            case 61 -> new Corruption(player);
            case 62 -> new Safeguard(player);
            case 63 -> new Shadow(player);
            case 64 -> {
                var gate2127 = BloodGate.Abilities_dispatch_gate4.observe(SpiritBeam.hasCast(player));
                if (gate2127.probe == 2) gate2127 = gate2127.observe(profile.canBend(selected));
                if (gate2127.accept()) return;
                CoreAbility charge = selected instanceof LightBeam ? new LightBeamCharge(player) : new DarkBeamCharge(player);
                var effectGate401 = BloodGate.Abilities_dispatch_effect3.observe(charge.isStarted());
                if (effectGate401.probe == 2) effectGate401 = effectGate401.observe(charge.isRemoved());
                if (effectGate401.accept())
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
        var gate2128 = BloodGate.Abilities_onPaintSample_gate1.observe(event.getHand() != EquipmentSlot.HAND);
        if (gate2128.probe == 2) gate2128 = gate2128.observe(event.getAction() != Action.RIGHT_CLICK_BLOCK);
        if (gate2128.accept()) return;
        var profile = BendingPlayer.getBendingPlayer(event.getPlayer());
        var gate2129 = BloodGate.Abilities_onPaintSample_gate2.observe(profile == null);
        if (gate2129.probe == 2) gate2129 = gate2129.observe("Paint".equalsIgnoreCase(profile.getBoundAbilityName()));
        if (gate2129.probe == 3) gate2129 = gate2129.observe(event.getClickedBlock() == null);
        if (gate2129.probe == 4) gate2129 = gate2129.observe(event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY);
        if (gate2129.probe == 5) gate2129 = gate2129.observe(profile.canCurrentlyBendWithWeapons());
        if (gate2129.probe == 6) gate2129 = gate2129.observe(com.projectsevenhavens.ability.util.MultiAbilityManager.hasMultiAbilityBound(event.getPlayer()));
        if (gate2129.probe == 7) gate2129 = gate2129.observe(BendingListener.spiritInputReserved(event.getPlayer(), profile.getBoundAbilityName()));
        if (gate2129.accept()) return;
        if (Paint.sample(event.getPlayer(), event.getClickedBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerLeave(PlayerQuitEvent event) {
        TempSpectator.destroy(event.getPlayer());
    }
}
