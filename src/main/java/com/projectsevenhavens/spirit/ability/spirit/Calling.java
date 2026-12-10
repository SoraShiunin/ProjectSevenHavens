package com.projectsevenhavens.spirit.ability.spirit;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import net.md_5.bungee.api.ChatColor;

public class Calling extends SpiritAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.DAMAGE)
	private int spiritDamage;
	@Attribute(Attribute.RADIUS)
	private int attackRadius;
	private int attackYRadius;
	private int amount;
	private long selfDamage;
	private Entity target;
	public Entity SpiritSummon;
	private long time;
	private final List<org.bukkit.entity.BlockDisplay> rim = new ArrayList<>();
	private int portalTicks;
	private boolean opened;

	static String[] NeutralSpiritNames = {
		"Clowner", "Fighter", "Trickster", "Phantom", "Wraith", "Specter", 
		"Shadow", "Banshee", "Poltergeist", "Ghoul", "Revenant", "Shade", 
		"Apparition", "Haunter", "Spook", "Mischief", "Rogue", "Illusionist"
	};

	Random rand = new Random();
	private Location origin;
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	int summon = 0;
	
	public Calling(Player player) {
		super(player);
		time = System.currentTimeMillis();
		if (!this.bPlayer.canBend(this)) {
			return;
		}
		this.target = player;
		origin = player.getLocation().add(player.getEyeLocation().getDirection().multiply(2)).add(0, 1, 0);
		if (!(this.target instanceof LivingEntity)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.Duration");
        this.amount = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.Amount");
        this.attackRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.AttackRadius");
        this.attackYRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.AttackYRadius");
        this.selfDamage = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.SelfDamage");
        this.spiritDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.SpiritDamage");
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Calling", origin)) {
			return;
		}
		
        amount = Math.clamp(amount, 0, 16);
        if (amount == 0 || !Double.isFinite(selfDamage) || selfDamage < 0
                || player.getHealth() < selfDamage + 1 || !player.isSneaking() || !origin.getBlock().isPassable()) return;
        Location eye = player.getEyeLocation();
        var route = origin.toVector().subtract(eye.toVector());
        if (route.lengthSquared() > .000001 && player.getWorld().rayTraceBlocks(eye, route, route.length(),
                org.bukkit.FluidCollisionMode.NEVER, true) != null) return;
        start();
        if (!isStarted() || isRemoved()) return;
        player.setHealth(player.getHealth() - selfDamage);
        origin.getWorld().playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, 1);
        bPlayer.addCooldown(this);
    }
	@Override
	public void progress() {
		if (!bPlayer.canBendIgnoreBindsCooldowns(this)) {
			bPlayer.addCooldown(this);
			remove();
			return;
		}
		
		if (!player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld())) {
			remove();
			return;
		}
		
		if (opened && System.currentTimeMillis() - time >= duration) {
			remove();
			return;
		} else {
			startCallingloop();
		}
		
	}

	private void startCallingloop() {
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Calling", origin)) {
			remove();
			return;
		}	
		double growth = Math.min(1, ++portalTicks / 15.0);
		for (int i = 0; i < 16; i++) {
			double angle = i * Math.PI / 8 + portalTicks * .06;
			if (i == rim.size()) {
				rim.add(origin.getWorld().spawn(origin, org.bukkit.entity.BlockDisplay.class, piece -> {
					piece.setPersistent(false);
					piece.setBlock(Material.WARPED_STEM.createBlockData());
					piece.setInterpolationDuration(1);
				}));
			}
			var offset = new org.joml.Vector3f((float)(growth * Math.cos(angle)), (float)(growth * Math.sin(angle)), 0);
			rim.get(i).setTransformation(new org.bukkit.util.Transformation(offset, new org.joml.Quaternionf().rotateZ((float) angle),
					new org.joml.Vector3f(.12f, .12f, .3f), new org.joml.Quaternionf()));
			rim.get(i).setInterpolationDelay(0);
		}
		if (portalTicks < 15) return;
		if (!opened) {
			opened = true;
			time = System.currentTimeMillis();
			player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 15, 1));
			for (int i = 0; i < amount; i++) {
				double angle = i * Math.PI * 2 / amount;
				Location at = origin.clone().add(.6 * Math.cos(angle), 0, .6 * Math.sin(angle));
				if (!at.getBlock().isPassable() || GeneralMethods.isRegionProtectedFromBuild(this, at)) continue;
				Mob spirit = (Mob) at.getWorld().spawnEntity(at, EntityType.VEX);
				SpiritSummon = spirit;
				entities.add(spirit);
				spirit.setPersistent(false);
				spirit.setCustomName(ChatColor.AQUA + "" + ChatColor.BOLD + NeutralSpiritNames[rand.nextInt(NeutralSpiritNames.length)]);
				spirit.getEquipment().setItemInMainHand(new ItemStack(Material.AIR));
				spirit.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, (int)Math.clamp(duration / 50, 1, Integer.MAX_VALUE), Math.clamp(spiritDamage, 0, 255)));
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
			}
		}
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) { remove(); return; }
		if (portalTicks % 4 == 0) Methods.spawnParticle(Particle.REVERSE_PORTAL, origin, 5, .5F, .5F, .5F, 0);
        if ((portalTicks - 15) % 20 != 0) return;
        double horizontal = Math.clamp(attackRadius, 0, 48);
        double vertical = Math.clamp(attackYRadius, 0, 32);
        var candidates = player.getNearbyEntities(horizontal, vertical, horizontal);
        for (Entity entity : entities) {
            Mob spirit = (Mob) entity;
            LivingEntity nearest = null;
            double distance = Double.POSITIVE_INFINITY;
            for (Entity candidate : candidates) {
                if (!(candidate instanceof LivingEntity living) || living.getType() == EntityType.VEX
                        || !Methods.canTargetOpponent(player, living, this)) continue;
                double fromSummon = spirit.getLocation().distanceSquared(living.getLocation());
                if (fromSummon < distance) {
                    distance = fromSummon;
                    nearest = living;
                }
            }
            spirit.setTarget(nearest);
        }
    }
	@Override
	public void remove() {
		super.remove();
		rim.forEach(Entity::remove);
		rim.clear();

		for (Entity entity : entities) {
			Methods.spawnParticle(Particle.ASH, entity.getLocation().add(0, 1, 0), 4, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 3, 0.2F, 0.2F, 0.2F);
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.2F);
			
			entity.remove();
		}
	}
	
	@Override
	public String getName() {
		return "Calling";
	}

	@Override
	public Location getLocation() {
		return this.target != null ? this.target.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public static Calling forSummon(Entity entity) {
		if (entity.getType() != EntityType.VEX) return null;
		for (Calling cast : getAbilities(Calling.class)) {
			if (cast.entities.contains(entity)) return cast;
		}
		return null;
	}

	public void strike(Entity victim, double damage) {
        if (!(victim instanceof LivingEntity living) || !player.isOnline() || player.isDead()
                || living.getType() == EntityType.VEX || !Methods.canTargetOpponent(player, living, this)) return;
		com.projectsevenhavens.util.DamageHandler.damageEntity(living, player, damage, this);
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		this.target = target;
	}

	public long getDuration() {
		return this.duration;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public String getAbilityType() {
		// TODO Auto-generated method stub
		return OFFENSE;
	}
}
