package com.projectsevenhavens.spirit.listeners;

import org.bukkit.Bukkit;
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
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.player.PlayerToggleSneakEvent;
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
import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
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
import com.projectsevenhavens.spirit.ability.darkspirit.passive.SinisterAura;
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
import com.projectsevenhavens.spirit.ability.lightspirit.passive.WishfulThinking;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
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
import com.projectsevenhavens.spirit.utilities.RandomChance;
import com.projectsevenhavens.spirit.utilities.TempSpectator;


public class Abilities implements Listener {
	
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onCallingAttack(EntityDamageByEntityEvent event) {
		Entity attacker = event.getDamager();
		Corruption field = Corruption.forSpider(attacker);
		if (field != null) {
			event.setCancelled(true);
			field.strike(event.getEntity(), event.getDamage());
			return;
		}
		Calling cast = Calling.forSummon(attacker);
		if (cast != null) {
			event.setCancelled(true);
			cast.strike(event.getEntity(), event.getDamage());
			return;
		}
		if (attacker instanceof org.bukkit.entity.WitherSkull skull) {
			if (!skull.getScoreboardTags().contains(RIFT_SKULL)) return;
			event.setCancelled(true);
			if (!(skull.getShooter() instanceof Entity shooter)) return;
			attacker = shooter;
		}
		CallingRift rift = CallingRift.forSummon(attacker);
		if (rift == null) return;
		event.setCancelled(true);
		rift.strike(event.getEntity(), event.getDamage());
	}

	private static final String RIFT_SKULL = "spirits.callingrift.skull";

	@EventHandler(ignoreCancelled = true)
	public void onRiftSkullLaunch(org.bukkit.event.entity.ProjectileLaunchEvent event) {
		if (event.getEntity() instanceof org.bukkit.entity.WitherSkull skull
				&& skull.getShooter() instanceof Entity shooter && CallingRift.forSummon(shooter) != null) {
			skull.addScoreboardTag(RIFT_SKULL);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onRiftExplosion(org.bukkit.event.entity.EntityExplodeEvent event) {
		Entity source = event.getEntity();
		if (source.getScoreboardTags().contains(RIFT_SKULL) || CallingRift.forSummon(source) != null) {
			event.blockList().clear();
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onCallingSummonDeath(EntityDeathEvent event) {
		if (Calling.forSummon(event.getEntity()) == null && CallingRift.forSummon(event.getEntity()) == null
				&& Corruption.forSpider(event.getEntity()) == null) return;
		event.getDrops().clear();
		event.setDroppedExp(0);
	}
	//TEST
    @EventHandler
    public void EnergyVeilxpGain(PlayerExpChangeEvent event) {
        if (event.getAmount() <= 0) return;
        Player player = event.getPlayer();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        CoreAbility veil = CoreAbility.getAbility(EnergyVeil.class);
        if (veil == null || !veil.isEnabled() || profile == null || !profile.hasElement(SpiritElement.NEUTRAL)
                || !profile.canBendPassive(veil) || !profile.canUsePassive(veil)) return;
        long boosted = Math.round(event.getAmount() * EnergyVeil.veilApply(player));
        event.setAmount((int) Math.min(Integer.MAX_VALUE, boosted));
    }
	//TEST
	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDamageByPlayer(final EntityDamageByEntityEvent e) { //onPlayerDamageByPlayer is a lie
		final Entity source = e.getDamager();
		final Entity entity = e.getEntity();
		if (entity instanceof LivingEntity && DamageHandler.isReceivingDamage((LivingEntity) e.getEntity())) return; //This is what stops it from being activated from range with eg: fireblast
		if (source instanceof Player) { // This is the player hitting someone.
		final Player sourcePlayer = (Player) source;
		final BendingPlayer sourceBPlayer = BendingPlayer.getBendingPlayer(sourcePlayer);
		if (sourceBPlayer == null) {
			return;
		}
        final boolean reserved = BendingListener.spiritInputReserved(sourcePlayer, sourceBPlayer.getBoundAbilityName());
        if (!reserved && e.getCause() == DamageCause.ENTITY_ATTACK && entity instanceof LivingEntity living
                && "Lumen".equalsIgnoreCase(sourceBPlayer.getBoundAbilityName())
                && Lumen.punch(sourcePlayer, living)) {
            e.setCancelled(true);
            return;
        }
		final Ability boundAbil = sourceBPlayer.getBoundAbility();
		if (e.getDamage() == 0) return;
		if (!reserved && sourceBPlayer.getBoundAbility() != null) {
			if (!sourceBPlayer.isOnCooldown(boundAbil)) {
				if (sourceBPlayer.canBendPassive(sourceBPlayer.getBoundAbility())) {
					if (e.getCause() == DamageCause.ENTITY_ATTACK) {
						if (sourceBPlayer.getBoundAbility() instanceof SpiritAbility || sourceBPlayer.getBoundAbility() instanceof LightAbility || sourceBPlayer.getBoundAbility() instanceof DarkAbility) {
							if (sourceBPlayer.canCurrentlyBendWithWeapons()) {
								//if (sourceBPlayer.isElementToggled(Element.LightSpirit)) {
									if (boundAbil.equals(CoreAbility.getAbility(SpiritStruck.class))) {
										new SpiritStruck(sourcePlayer, entity);
									} else if (boundAbil.equals(CoreAbility.getAbility(LuminousCorruption.class))) {
										new LuminousCorruption(sourcePlayer, entity);
									}
							
							}
						
							}
						}
					}
				}
		} else {
			/*if (e.getCause() == DamageCause.ENTITY_ATTACK) {
				if (sourceBPlayer.canCurrentlyBendWithWeapons()) {
					if (sourceBPlayer.isElementToggled(Element.CHI)) {
						if (entity instanceof Player) {
							final Player targetPlayer = (Player) entity;
							if (ChiPassive.willChiBlock(sourcePlayer, targetPlayer)) {
								ChiPassive.blockChi(targetPlayer);
							}
						}
					}
				}
			}*/
		}

		if (e.getCause() == DamageCause.ENTITY_ATTACK) {
			PlayerSwingEvent swingEvent = new PlayerSwingEvent((Player)e.getDamager()); //Allow addons to handle a swing without
			Bukkit.getPluginManager().callEvent(swingEvent);                       		//needing to repeat the checks above themselves
			if (swingEvent.isCancelled()) {
				e.setCancelled(true);
				return;
			}
		}
	}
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
    public void onSettledSpiritDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !player.isOnline() || player.isDead()) return;
        double effectiveHit = event.getFinalDamage();
        if (!Double.isFinite(effectiveHit) || effectiveHit <= 0) return;
        BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        if (bender == null) return;
        var config = SpiritModule.getConfig();
        String auraPath = "Abilities.Spirits.DarkSpirit.Passive.SinisterAura.";
        var aura = CoreAbility.getAbility(SinisterAura.class);
        if (effectiveHit >= config.getDouble(auraPath + "MinimumHit", 1)
                && bender.hasElement(SpiritElement.DARK) && bender.canBendPassive(aura) && bender.canUsePassive(aura)
                && !CoreAbility.hasAbility(player, SinisterAura.class)
                && new RandomChance(config.getDouble(auraPath + "Chance")).chanceReached()) {
            new SinisterAura(player);
        }
        String wishPath = "Abilities.Spirits.LightSpirit.Passive.WishfulThinking.";
        var wish = CoreAbility.getAbility(WishfulThinking.class);
        if (effectiveHit >= config.getDouble(wishPath + "MinimumHit", 1)
                && bender.hasElement(SpiritElement.LIGHT) && bender.canBendPassive(wish) && bender.canUsePassive(wish)
                && !CoreAbility.hasAbility(player, WishfulThinking.class)
                && new RandomChance(config.getDouble(wishPath + "Chance")).chanceReached()) {
            new WishfulThinking(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onDeath(EntityDeathEvent event) {
		//System.out.println("Triggered Death");
		if (!(event.getEntity() instanceof Player)) {
        	return;
        }
		
		if (event.getEntity() instanceof Player) {
			Player player = (Player) event.getEntity();
			BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			//System.out.println("Triggered Death 2");
			if (bPlayer == null) {
				return;
			}
			
			CoreAbility afterglow = CoreAbility.getAbility(Afterglow.class);
			
			Location location = player.getLocation();
			
			if (afterglow != null && afterglow.isEnabled() && !bPlayer.isOnCooldown(afterglow.getName())
					&& bPlayer.hasElement(SpiritElement.LIGHT) && bPlayer.canBendPassive(afterglow) && bPlayer.canUsePassive(afterglow)) {
				//System.out.println("Triggered Afterglow");
				new Afterglow(player, location);	
			}
		}
	}

	@EventHandler
	public void removeBlocks(EntityChangeBlockEvent event) {
		if (event.getEntityType() == EntityType.FALLING_BLOCK) {
			if(Skyrocket.fallingBlocks.remove(event.getEntity())){
				event.setCancelled(true);
			}
		}
	}
    @EventHandler
    public void onClick(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

        Possess.punchPossessing(event.getPlayer());

        if (event.isCancelled() || bPlayer == null) return;
        if (BendingListener.spiritInputReserved(player, bPlayer.getBoundAbilityName())) {
            // An active dive still owns the gesture before ordinary bound attacks.
            if (!com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
                    && !com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) Skyrocket.dive(player);
            return;
        }
			
	
        if ("Lumen".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            Lumen.punch(player, null); return;
        }
        if ("HuntStance".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            new HuntStance(player); return;
        }
        if ("PredatorStance".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            new PredatorStance(player); return;
        }
        if ("MaliceStance".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            new MaliceStance(player);
            return;
        }

        if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player) || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player) || Skyrocket.dive(player)) return;
        if ("Agility2".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            // A completed combo claims this punch before starting the ordinary dash.
            player.getServer().getScheduler().runTaskLater(SpiritModule.plugin, () -> {
                if (player.isOnline() && !CoreAbility.hasAbility(player, Skyrocket.class)
                        && !BendingListener.spiritInputReserved(player, "Agility2")) new Agility2(player, false);
            }, 2L);
            return;
        }
        if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Agility")) {
            if (bPlayer.isOnCooldown("Dash")) return;
            new Dash(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Vortex")) {
            if (bPlayer.isOnCooldown("Vortex")) return;
            new Vortex(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightAgility")) {
            if (bPlayer.isOnCooldown("LightDash")) return;
            new LightDash(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Berserker")) {
            new Berserker(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("DarkAgility")) {
            if (bPlayer.isOnCooldown("DarkDash")) return;
            new DarkDash(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Shackle")) {
            new Shackle(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Swap")) {
            new Swap(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightShot")) {
            new LightShot(player);
                        
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Shelter")) {
            Shelter.punch(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Strike")) {
            new Strike(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightBlast") && !CoreAbility.hasAbility(player, LightBlast.class)) {
            new LightBlast(player, LightBlast.LightBlastType.CLICK);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("DarkBlast") && !CoreAbility.hasAbility(player, DarkBlast.class)) {
            new DarkBlast(player, DarkBlast.DarkBlastType.CLICK);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("SpiritBlast")) {
            new SpiritBlast(player);
            
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Calling")) {
            new Calling(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("CallingRift")) {
            new CallingRift(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Paint")) {
            Paint.input(player, true);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Exchange")) {
            new Exchange(player);

        }
		
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

        if (event.isCancelled() || bPlayer == null) return;

        // Release is handled by each active cast during progress.
        if (!event.isSneaking() || com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player) || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player) || Skyrocket.dive(player)) return;
        if (BendingListener.spiritInputReserved(player, bPlayer.getBoundAbilityName())) return;

        switch (bPlayer.getBoundAbilityName().toLowerCase(java.util.Locale.ROOT)) {
            case "energyscreech" -> { new EnergyScreech(player); return; }
            case "momentumexchange" -> { MomentumExchange.cancel(player); return; }
            case "float2" -> { Float2.cancel(player); return; }
            case "sap" -> { new Sap(player); return; }
            case "wish2" -> { new Wish2(player); return; }
            case "lightbarrier" -> { new LightBarrier(player); return; }
            case "lightdome" -> { new LightDome(player); return; }
            case "energytransfer" -> { new EnergyTransfer(player); return; }
            case "spirittether" -> { new SpiritTether(player); return; }
            case "lighttether" -> { new LightTether(player); return; }
            case "darktether" -> { new DarkTether(player); return; }
            case "primallighttether" -> { new PrimalLightTether(player); return; }
            case "primaldarktether" -> { new PrimalDarkTether(player); return; }
            default -> { }
        }

        if (bPlayer.getBoundAbilityName().equalsIgnoreCase("CallingRift") && !CoreAbility.hasAbility(player, CallingRift.class)) {
            new CallingRift(player, true);
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Alleviate")) {
            new Alleviate(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Intoxicate")) {
            new Intoxicate(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Corrupt")) {
            new Corrupt(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Purify")) {
            new Purify(player);

        } else if ("Paint".equalsIgnoreCase(bPlayer.getBoundAbilityName()) && event.isSneaking()) {
            Paint.input(player, false);
        } else if ("Agility2".equalsIgnoreCase(bPlayer.getBoundAbilityName()) && event.isSneaking()) {
            new Agility2(player, true);
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Agility") && event.isSneaking()) {
            if (bPlayer.isOnCooldown("Soar")) return;
            new Soar(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightAgility") && event.isSneaking()) {
            if (bPlayer.isOnCooldown("LightSoar")) return;
            new LightSoar(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("DarkAgility") && event.isSneaking()) {
            if (bPlayer.isOnCooldown("DarkSoar")) return;
            new DarkSoar(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Possess")) {
            if (event.isSneaking()) {
                if (!CoreAbility.hasAbility(player, Possess.class)) new Possess(player);
                else if (Possess.stopSpectating(event.getPlayer())) event.setCancelled(true);
            }
        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Shelter") && !CoreAbility.hasAbility(player, Shelter.class)) {
            new Shelter(player, ShelterType.SHIFT);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Vanish") && event.isSneaking()) {
            new Vanish(player);

        } else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Orb")) {
            new Orb(player);

        }  else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Wish") && bPlayer.canBend(CoreAbility.getAbility(Wish.class)) && !CoreAbility.hasAbility(player, Wish.class)) {
			new Wish(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Enlightenment") && bPlayer.canBend(CoreAbility.getAbility(Enlightenment.class)) && !CoreAbility.hasAbility(player, Enlightenment.class)) {
			new Enlightenment(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Corruption") && !CoreAbility.hasAbility(player, Corruption.class)) {
			new Corruption(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightBeam") && bPlayer.canBendIgnoreBinds(CoreAbility.getAbility(LightBeamCharge.class)) && event.isSneaking() && !bPlayer.isOnCooldown("LightBeam") && !SpiritBeam.hasCast(player)) {
			player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.3F, 0.5F);
			//System.out.println("LightBeamCharge Triggered");
			new LightBeamCharge(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("DarkBeam") && bPlayer.canBendIgnoreBinds(CoreAbility.getAbility(DarkBeamCharge.class)) && event.isSneaking() && !bPlayer.isOnCooldown("DarkBeam") && !SpiritBeam.hasCast(player)) {
			player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.3F, 0.5F);
			//System.out.println("DarkBeamCharge Triggered");
			new DarkBeamCharge(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Safeguard") && bPlayer.canBend(CoreAbility.getAbility(Safeguard.class)) && !CoreAbility.hasAbility(player, Safeguard.class)) {
			new Safeguard(player);
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Shadow") && bPlayer.canBend(CoreAbility.getAbility(Shadow.class)) && !CoreAbility.hasAbility(player, Shadow.class)) {
			new Shadow(player);
			
		}//boundAbil.equals(CoreAbility.getAbility(SpiritStruck.class))
    }
    
	@SuppressWarnings("deprecation")
	@EventHandler
	public void click(final PlayerInteractEvent event) {
		if (event.getHand() != EquipmentSlot.HAND) {
			return;
		}
		if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_AIR) {
			return;
		}
		if (event.getAction() == Action.LEFT_CLICK_BLOCK && event.isCancelled()){
			return;
		}

		Player player = event.getPlayer();
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		if (bPlayer == null || BendingListener.spiritInputReserved(player, bPlayer.getBoundAbilityName())) {
			return;
		}
        if ("MomentumExchange".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            MomentumExchange.punch(player); return;
        }
        if ("Float2".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
            Float2.punch(player);
            return;
        }
		final CoreAbility coreAbil = bPlayer.getBoundAbility();
		final String abil = bPlayer.getBoundAbilityName();

		if (coreAbil == null) {
			return;
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("LightBeam") && bPlayer.canBend(CoreAbility.getAbility(LightBeam.class)) && !CoreAbility.hasAbility(player, LightBeam.class)) {
			LightBeamCharge lightBeam = CoreAbility.getAbility(player, LightBeamCharge.class);
			if (lightBeam != null && lightBeam.launch()) {
				player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.4F, 1.5F);
			}
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("DarkBeam") && bPlayer.canBend(CoreAbility.getAbility(DarkBeam.class)) && !CoreAbility.hasAbility(player, DarkBeam.class)) {
			DarkBeamCharge darkBeam = CoreAbility.getAbility(player, DarkBeamCharge.class);
			if (darkBeam != null && darkBeam.launch()) {
				player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.4F, 0.5F);
			}
			
		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Float") && bPlayer.canBend(CoreAbility.getAbility(Float.class)) && !CoreAbility.hasAbility(player, Float.class)) {
			new Float(player);

		} else if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Onslaught") && bPlayer.canBend(CoreAbility.getAbility(Onslaught.class)) && !CoreAbility.hasAbility(player, Onslaught.class)) {
			new Onslaught(player);
			
		}
	}
	
	
    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        if (Possess.getPossessed(event.getEntity()) != null) {
            Possess possess = Possess.getPossessed(event.getEntity());
            possess.remove();
        }
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {

        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

        if (bPlayer == null) {
            return;
        }
        if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Vanish")
                || bPlayer.getBoundAbilityName().equalsIgnoreCase("Possess")) {
            if (event.getCause() == TeleportCause.SPECTATE) {
                event.setCancelled(true);
            }
        }
    }
    
    @EventHandler(ignoreCancelled = true)
    public void onPaintSample(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        var profile = BendingPlayer.getBendingPlayer(event.getPlayer());
        if (profile != null && "Paint".equalsIgnoreCase(profile.getBoundAbilityName()) && event.getClickedBlock() != null
                && !BendingListener.spiritInputReserved(event.getPlayer(), profile.getBoundAbilityName()))
            Paint.sample(event.getPlayer(), event.getClickedBlock());
    }
//WIP
/*	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerInteraction(final PlayerInteractEvent event) {
	    if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
	        return;
	    }
        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
        Possess.punchPossessing(event.getPlayer());

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null) {
            return;
        }
        Material clickedMaterial = clickedBlock.getType();
        if (clickedMaterial != null) {
            if (bPlayer.getBoundAbilityName().equalsIgnoreCase("Paint") && event.getHand() == EquipmentSlot.HAND) {
                int color = PaintChangeColor.getColor(clickedMaterial);
                System.out.println("Color: " + color);
                new PaintChangeColor(player);
            }
        }
        
	}*/

			
			
    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getDismounted() instanceof Player) {
            //event.getDismounted().sendMessage("Worked");
        }
    }

    @EventHandler
    public void onPlayerLeave(PlayerQuitEvent event) {
        TempSpectator.destroy(event.getPlayer());
    }
}