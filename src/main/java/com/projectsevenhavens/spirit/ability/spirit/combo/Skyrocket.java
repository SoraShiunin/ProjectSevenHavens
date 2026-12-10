package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Skyrocket extends SpiritAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.Neutral.Combo.Skyrocket.";
	FileConfiguration config = SpiritModule.getConfig();
	
	public static Set<Entity> fallingBlocks = new HashSet<>();
	
	private long cooldown;
	private long regenTime;
	private double speed;
	private double damage;
	private double radius;
	private boolean enabled;
	
	private TempBlock temp;
	private Vector direction;
	private Vector dir;
	Random rand = new Random();
	private FallingBlock fb;

	public Skyrocket(Player player) {
		super(player);

		if (!bPlayer.canBendIgnoreBinds(this)) {
			return;
		}
		
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Skyrocket", player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		regenTime = config.getLong(path + "RegenTime");
		speed = config.getDouble(path + "Speed");
		damage = config.getDouble(path + "Damage");
		radius = config.getDouble(path + "Radius");
		enabled = config.getBoolean(path + "Disabled");
		
		dir = player.getEyeLocation().getDirection();
		
		start();
        if (!isStarted()) return;
        bPlayer.addCooldown(this);
		
		Methods.spawnParticle(Particle.ENCHANTED_HIT, player.getLocation(), 8, 0.3F, 0.3F, 0.3F, 1F);
		
		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.2F, 2F);
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5F, 1F);
		
		skyRocket();
		
		Methods.spawnParticle(Particle.EXPLOSION, player.getLocation(), 3, 0.2F, 0.2F, 0.2F);

		fallingBlocks.removeIf(e -> (e.isDead() || !e.isValid()));
		
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public String getName() {
		return "Skyrocket";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || getRunningTicks() > 1200) {
			remove();
			return;
		}
		if (getRunningTicks() > 5 && player.isOnGround()) {
			Block landing = player.getLocation().getBlock().getRelative(BlockFace.DOWN);
			player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 1.5F, 0.1F);
			slamGround(landing);
			remove();
			return;
		}
		Methods.spawnParticle(Particle.CRIT, player.getLocation().add(0, 1, 0), 2, 0.2F, 0.2F, 0.2F, 0.1F);
	}
	
	private void skyRocket() {
		player.setVelocity(dir.multiply(Math.clamp(speed, 0, 5)));
	}

	private void slamGround(Block landing) {
        int changed = 0;
		for (Block block : GeneralMethods.getBlocksAroundPoint(player.getLocation(), Math.min(8, radius))) {
            if (changed >= 64) break;
            if (!block.getType().isSolid() || block.getState() instanceof org.bukkit.block.Container || TempBlock.isTempBlock(block)) continue;
			if (GeneralMethods.isRegionProtectedFromBuild(player, "Skyrocket", block.getLocation())) {
				continue;
			}
			if(block.equals(landing)){
				continue;
			}
			if (block.getType() == Material.BEDROCK || block.getType() == Material.BARRIER) {
				continue;
			}

			direction = player.getEyeLocation().getDirection();
			double x = rand.nextDouble() * 3;
			double z = rand.nextDouble() * 3;
			double y = rand.nextDouble() * 3;

			x = (rand.nextBoolean()) ? x : -x;
			z = (rand.nextBoolean()) ? z : -z;
			y = (rand.nextBoolean()) ? y : -y;

			fb = player.getWorld().spawnFallingBlock(block.getLocation(), block.getBlockData());

			fb.setVelocity(direction.clone().add(new Vector(x, y, z)).normalize().multiply(0.9));
			fb.setHurtEntities(false);
            fb.setCancelDrop(true);
			fb.setDropItem(false);

			fallingBlocks.add(fb);
            FallingBlock debris = fb;
            debris.setPersistent(false);
            player.getServer().getScheduler().runTaskLater(SpiritModule.plugin, () -> {
                if (fallingBlocks.remove(debris)) debris.remove();
            }, Math.clamp((regenTime + 49) / 50, 1, 1200));
			
			temp = new TempBlock(block, Material.AIR);
			temp.setRevertTime(regenTime);
            changed++;
			Methods.spawnParticle(Particle.BLOCK, temp.getLocation(), 3, 0.1F, 0.1F, 0.1F, 0F, block.getBlockData());
		
		}
		
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(player.getLocation(), radius)) {
			if (entity instanceof LivingEntity living && Methods.canTargetOpponent(player, living, this)) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
					continue;
				}
				DamageHandler.damageEntity(entity, damage, this);
			}
		}
	}
	
	@Override
	public Object createNewComboInstance(Player player) {
		return new Skyrocket(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		ArrayList<AbilityInformation> combo = new ArrayList<>();
		combo.add(new AbilityInformation("Agility", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Agility", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Agility", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Agility", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Agility", ClickType.LEFT_CLICK));
		return combo;
	}

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + ".Enabled", true);
    }
	@Override
	public String getAbilityType() {
		return MOBILITY;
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
