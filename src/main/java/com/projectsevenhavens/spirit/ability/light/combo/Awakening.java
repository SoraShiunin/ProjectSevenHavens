package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Frog;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;

import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import net.md_5.bungee.api.ChatColor;

public class Awakening extends LightAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Combo.Awakening.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	private ArrayList<TempBlock> tempBlocks = new ArrayList<TempBlock>();
	
	private long cooldown;
	private double radius;
	private long duration;
	private double damage;
	private double healAmount;
	private int attackInterval;
    private double spawnChance;
	private double attackChance;
	private boolean enableParticles;
	
	private long time;
	
	private Location origin;
	private Location location;
	private Vector direction;
	private Entity lightSpirit;
	static String[] lightSpiritNames = {"Aurora", "Celestia", "Dawn", "Eos", "Helios", "Luna", "Phoebe", "Ra", "Sol", "Sun", "Venus", "Zephyr", "Harmony", "Joy", "Bliss", 
	"Grace", "Hope", "Faith", "Charity", "Serenity", "Peace", "Love", "Kindness", "Purity", "Radiance", "Virtue", "Bliss", "Euphoria", "Tranquility", "Compassion", "Gentleness", 
	"Mercy", "Benevolence", "Generosity", "Forgiveness", "Humility", "Patience", "Wisdom", "Courage", "Strength", "Unity", "Friendship", "Honesty", "Integrity", "Loyalty", "Respect",
	 "Dignity", "Empathy"};
	Random rand = new Random();
	
	private Material[] plants = new Material[] {
    		Material.SHORT_GRASS, Material.FERN, Material.TALL_GRASS, Material.LARGE_FERN, Material.DANDELION, Material.POPPY, 
    		Material.OXEYE_DAISY, Material.SUNFLOWER, Material.CACTUS, Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET, 
    		Material.RED_TULIP, Material.ORANGE_TULIP, Material.PINK_TULIP, Material.WHITE_TULIP, Material.LILAC, Material.ROSE_BUSH, Material.PEONY };

	public Awakening(Player player) {
		super(player);

		if (!bPlayer.canBendIgnoreBinds(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "Radius", 6), 1, 12);
		duration = config.getLong(path + "Duration");
		healAmount = config.getDouble(path + "HealAmount");
		damage = config.getDouble(path + "Damage");
		attackChance = Math.clamp(config.getDouble(path + "AttackChance"), 0, 1);
        attackInterval = Math.clamp(config.getInt(path + "AttackInterval", 5), 1, 1200);
        spawnChance = Math.clamp(config.getDouble(path + "SpawnChance", .15), 0, 1);
		enableParticles = config.getBoolean(path + "EnableParticles");
		
		time = System.currentTimeMillis();
		origin = player.getLocation();
		
        start();
        if (!isStarted() || isRemoved()) return;
        bPlayer.addCooldown(this);
        player.getWorld().playSound(origin, Sound.BLOCK_BEACON_AMBIENT, 1.5F, 1F);
    }
	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return origin;
	}

	@Override
	public String getName() {
		return "Awakening";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld()) || GeneralMethods.isRegionProtectedFromBuild(this, origin)) {
			remove();
			return;
		}
		if (System.currentTimeMillis() - time >= Math.min(60000, duration)) {
			remove();
			return;
		} else {
			awakenSpirits();
		}
	}
	
	private void awakenSpirits() {
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Awakening", origin)) {
			return;
		}
		
		summonLightSpirits();
		
		changeBlocks();
		
        entities.removeIf(entity -> !entity.isValid() || entity.isDead());
        if (getRunningTicks() % attackInterval == 1 % attackInterval) attack();
	}
	
	private void changeBlocks() {
		for (int i = 1; i < 16; i++) {
			Location loc = origin.clone();
			loc.add((rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
					(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
					(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius));
			
			Block block = loc.getBlock().getRelative(BlockFace.UP);
			
			if (block.getType() != Material.AIR) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
					continue;
				}
				
				Methods.spawnParticle(Particle.END_ROD, origin, 1, radius, 0F, radius, 0.05F);
				
				if (GeneralMethods.isSolid(block)) {
					// final TempBlock temp = new TempBlock(block, Material.BARRIER);
					
					if (enableParticles) {
						Methods.displaySpellInstantParticle(block.getLocation().add(0, 1, 0), 3, 0.2F, 0.2F, 0.2F, 0.2F);
					}
					
				//	tempBlocks.add(temp);
				}
				
                if (java.util.Arrays.asList(plants).contains(block.getType())) clearPlant(block);
            }
        }
    }

    private void clearPlant(Block block) {
        if (TempBlock.isTempBlock(block) || tempBlocks.size() >= 64) return;
        if (block.getBlockData() instanceof org.bukkit.block.data.Bisected part) {
            Block other = block.getRelative(part.getHalf() == org.bukkit.block.data.Bisected.Half.TOP
                    ? BlockFace.DOWN : BlockFace.UP);
            if (other.getType() != block.getType() || TempBlock.isTempBlock(other)
                    || GeneralMethods.isRegionProtectedFromBuild(this, other.getLocation()) || tempBlocks.size() > 62) return;
            TempBlock first = new TempBlock(block, Material.AIR);
            TempBlock second = new TempBlock(other, Material.AIR);
            first.addAttachedBlock(second);
            tempBlocks.add(first);
            tempBlocks.add(second);
        } else {
            tempBlocks.add(new TempBlock(block, Material.AIR));
        }
        Methods.displaySpellInstantParticle(block.getLocation().add(0, .5, 0), 3, .2F, .2F, .2F, .2F);
    }
	private void summonLightSpirits() {
		if (entities.size() < Math.clamp(config.getInt(path + "MaxSummons", 16), 1, 16) && rand.nextDouble() < spawnChance) {
			Location loc = origin.clone();
			loc.add((rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
					(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
					(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius));
			
			if (loc.getBlock().getType() == Material.AIR) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) {
					return;
				}
				if (Math.random() < 0.35) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.ALLAY);
				}
				else if (Math.random() < 0.10) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.FOX);
				}
				else if (Math.random() < 0.10) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.RABBIT);
				}
				else if (Math.random() < 0.10) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.FROG);
				}
				else if (Math.random() < 0.05) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.SHEEP);
				}
				else if (Math.random() < 0.05) {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.PARROT);
				}
				else {
					lightSpirit = player.getWorld().spawnEntity(loc, EntityType.ALLAY);
				}
				
				lightSpirit.setCustomName(ChatColor.YELLOW + "" + ChatColor.BOLD + lightSpiritNames[rand.nextInt(lightSpiritNames.length)]);
				lightSpirit.setInvulnerable(true);
                lightSpirit.setPersistent(false);
				lightSpirit.setGlowing(true);
				
				player.getWorld().playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, 2F);
				
				Methods.spawnParticle(Particle.ENCHANT, loc, 10, 0.2F, 0.2F, 0.2F, 0.2F);
				
				entities.add(lightSpirit);
			}
		}
	}
	
    private void attack() {
        var nearby = origin.getWorld().getNearbyEntities(origin, radius, radius, radius);
        int shots = 0;
        for (Entity spirit : entities) {
            if (rand.nextDouble() >= attackChance) continue;
            for (Entity entity : nearby) {
                if (!(entity instanceof LivingEntity living) || isSummonForm(entity)
                        || !Methods.canTargetOpponent(player, living, this)) continue;
                if (living instanceof Player recipient) {
                    BendingPlayer profile = BendingPlayer.getBendingPlayer(recipient);
                    if (profile == null || !profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK)) continue;
                }
                if (shots++ >= 32) return;
                beam(spirit, living);
                if (living instanceof Monster && rand.nextDouble() < attackChance && shots++ < 32) beam(spirit, living);
            }
        }
    }

    private static boolean isSummonForm(Entity entity) {
        return entity instanceof Allay || entity instanceof Fox || entity instanceof Rabbit
                || entity instanceof Frog || entity instanceof Sheep || entity instanceof Parrot;
    }
	private void beam(Entity spirit, Entity target) {
		Location point = spirit.getLocation().add(0, 1, 0);
		Location end = target.getLocation().add(0, 1, 0);
		Vector delta = end.toVector().subtract(point.toVector());
		double distance = delta.length();
		if (distance < .001) return;
		Vector step = delta.normalize();
		java.util.Set<java.util.UUID> touched = new java.util.HashSet<>();
		point.getWorld().playSound(point, Sound.BLOCK_BEACON_DEACTIVATE, .5F, 1F);
		for (double travelled = 0; travelled < distance; travelled++) {
			double length = Math.min(1, distance - travelled);
			if (point.getWorld().rayTraceBlocks(point, step, length, org.bukkit.FluidCollisionMode.NEVER, true) != null) break;
			point.add(step.clone().multiply(length));
			if (GeneralMethods.isRegionProtectedFromBuild(this, point) || AirShield.blocksAttack(this, point)) break;
			Methods.spawnParticle(Particle.ENCHANTED_HIT, point, 5);
			for (Entity hit : GeneralMethods.getEntitiesAroundPoint(point, 1.5)) {
				if (!(hit instanceof LivingEntity living) || hit.equals(player) || hit.isDead()
						|| hit instanceof Allay || hit instanceof Fox || hit instanceof Rabbit || hit instanceof Frog
						|| hit instanceof Sheep || hit instanceof Parrot || !touched.add(hit.getUniqueId())
						|| GeneralMethods.isRegionProtectedFromBuild(this, hit.getLocation())) continue;
				if (living instanceof Player recipient) {
					if (Commands.invincible.contains(recipient.getName())) continue;
					BendingPlayer profile = BendingPlayer.getBendingPlayer(recipient);
					if (profile == null) continue;
					if (profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.LIGHT)) {
						double maximum = recipient.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
						recipient.setHealth(Math.min(maximum, recipient.getHealth() + Math.max(0, healAmount)));
						Methods.spawnParticle(Particle.HEART, recipient.getEyeLocation(), 1);
						continue;
					}
					if (!profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK)) continue;
				}
                if (Methods.canTargetOpponent(player, living, this))
				    DamageHandler.damageEntity(living, living instanceof Monster ? 1 + damage * 3 : damage, this);
			}
		}
	}

	@Override
	public void remove() {
		super.remove();
		
		for (TempBlock temp : tempBlocks) {
			if(TempBlock.isTempBlock(temp.getBlock())) {
				temp.revertBlock();
			}
		}
		
		for (Entity entity : entities) {
			Methods.displaySpellInstantParticle(entity.getLocation().add(0, 1, 0), 10, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.ENCHANT, entity.getLocation(), 20, 0.2F, 0.2F, 0.2F, 0.2F);
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.5F);
			entity.remove();
		}
	}

	@Override
	public Object createNewComboInstance(Player player) {
		return new Awakening(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		ArrayList<AbilityInformation> combo = new ArrayList<>();
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Alleviate", ClickType.LEFT_CLICK));
		return combo;
	}

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }
	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
