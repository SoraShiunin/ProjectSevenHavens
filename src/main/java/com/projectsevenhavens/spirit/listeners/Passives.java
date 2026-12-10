package com.projectsevenhavens.spirit.listeners;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.EtherealBody;
import com.projectsevenhavens.spirit.ability.lightspirit.passive.EphemeralBody;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import com.projectsevenhavens.spirit.ability.spirit.passive.SpiritualBody;

public class Passives implements Listener {

    private static double strongestReduction(double current, double factor) {
        return Double.isFinite(factor) ? Math.min(current, Math.clamp(factor, 0, 1)) : current;
    }

    private static boolean available(BendingPlayer player, Class<? extends CoreAbility> type) {
        CoreAbility passive = CoreAbility.getAbility(type);
        return passive != null && passive.isEnabled() && player.canUsePassive(passive) && player.canBendPassive(passive);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamageEventTriggered(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null) return;
        double factor;
        switch (event.getCause()) {
            case FALL -> {
                factor = 1;
                if (profile.hasElement(SpiritElement.DARK) && available(profile, EtherealBody.class))
                    factor = strongestReduction(factor, EtherealBody.getFallDamageModifier2());
                if (profile.hasElement(SpiritElement.LIGHT) && available(profile, EphemeralBody.class))
                    factor = strongestReduction(factor, EphemeralBody.getFallDamageModifier3());
                if (profile.hasElement(SpiritElement.NEUTRAL) && available(profile, SpiritualBody.class))
                    factor = strongestReduction(factor, SpiritualBody.getFallDamageModifier());
                if (factor == 1) return;
            }
            case ENTITY_ATTACK -> {
                if (!(event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit)
                        || !(hit.getDamager() instanceof org.bukkit.entity.LivingEntity)
                        || com.projectsevenhavens.util.DamageHandler.isReceivingDamage(player)
                        || !profile.hasElement(SpiritElement.DARK) || !available(profile, EtherealBody.class)) return;
                                factor = EtherealBody.getAttackDamageModifier();
            }
            case MAGIC -> {
                if (!profile.hasElement(SpiritElement.LIGHT) || !available(profile, EphemeralBody.class)) return;
                factor = EphemeralBody.getMagicDamageModifier();
            }
            default -> { return; }
        }
        if (!Double.isFinite(factor)) return;
        double damage = event.getDamage() * Math.clamp(factor, 0, 1);
        event.setDamage(damage);
        if (damage == 0) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Mob) || !(event.getTarget() instanceof Player)) {
        	return;
        }
        if (event.getTarget() instanceof Player) {
        	Player player = (Player) event.getTarget();
        	BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
            if (bPlayer == null) {
                // Handle case when BendingPlayer is null
                return;
            }
        	boolean darkallianceenabled = SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Passive.DarkAlliance.Enabled");
        	
        	if (darkallianceenabled) {
        		if (bPlayer.hasElement(SpiritElement.DARK)) {
            		event.setCancelled(true);
                    event.setTarget(null);
                    return;
            	}
        	}
        	
        	if (bPlayer.hasElement(SpiritElement.DARK) && bPlayer.getBoundAbilityName().equalsIgnoreCase("Corruption") && CoreAbility.hasAbility(player, Corruption.class) || event.getTarget().getType() == EntityType.CAVE_SPIDER) 
        	{
        		event.setCancelled(true);
        		// System.out.println("NULL VEX TARGET" + " " + event.getTarget().getName());
               
        	}
        	//Can prbly delete one of these
        	if (bPlayer.hasElement(SpiritElement.DARK) && bPlayer.getBoundAbilityName().equalsIgnoreCase("Corruption") && event.getEntity().getName().contains("DarkSpirit") && event.getTarget().getName() == player.getName() /*&& event.getTarget().getName() == bPlayer.getName() && bPlayer.getBoundAbility().toString() == "Calling"*/)
        	{
        		if (CoreAbility.hasAbility(player, Corruption.class)) {
            			event.setCancelled(true);
        		}
                    //System.out.println("NULL TARGET" + " " + event.getTarget().getName());
            		//System.out.println("CASTER NAME" + " " + player.getName());
            		
            }
        	if (bPlayer.hasElement(SpiritElement.NEUTRAL) && bPlayer.getBoundAbilityName().equalsIgnoreCase("Calling") && CoreAbility.hasAbility(player, Calling.class) || event.getTarget().getType() == EntityType.VEX) 
        	{
        		event.setCancelled(true);
        		// System.out.println("NULL VEX TARGET" + " " + event.getTarget().getName());
               
        	}
        	
        	if (bPlayer.hasElement(SpiritElement.NEUTRAL) && bPlayer.getBoundAbilityName().equalsIgnoreCase("Calling") && event.getEntity().getName().contains("Spirit") && event.getTarget().getName() == player.getName() /*&& event.getTarget().getName() == bPlayer.getName() && bPlayer.getBoundAbility().toString() == "Calling"*/)
        	{
        		if (CoreAbility.hasAbility(player, Calling.class)) {
            			event.setCancelled(true);
        		}
                    //System.out.println("NULL TARGET" + " " + event.getTarget().getName());
            		//System.out.println("CASTER NAME" + " " + player.getName());
            		
            }
        		
            	
            	if (bPlayer.hasElement(SpiritElement.PRIMAL) && bPlayer.getBoundAbilityName().equalsIgnoreCase("CallingRift") && CoreAbility.hasAbility(player, CallingRift.class) || event.getTarget().getType() == EntityType.VEX) 
            	{
            		event.setCancelled(true);
            		// System.out.println("NULL VEX TARGET" + " " + event.getTarget().getName());
                   
            	}
            	if (bPlayer.hasElement(SpiritElement.PRIMAL) && bPlayer.getBoundAbilityName().equalsIgnoreCase("CallingRift") && event.getEntity().getName().contains("Spirit") && event.getTarget().getName() == player.getName() /*&& event.getTarget().getName() == bPlayer.getName() && bPlayer.getBoundAbility().toString() == "Calling"*/)
            	{
                		
                	if (CoreAbility.hasAbility(player, CallingRift.class)) {
                		event.setCancelled(true);
                	}
                        //System.out.println("NULL TARGET" + " " + event.getTarget().getName());
                		//System.out.println("CASTER NAME" + " " + player.getName());
                		
                	}
        		
        	}
        }
    }
	
