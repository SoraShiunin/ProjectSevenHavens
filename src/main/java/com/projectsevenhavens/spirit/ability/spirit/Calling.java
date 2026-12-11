package com.projectsevenhavens.spirit.ability.spirit;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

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
	private int openedAt;
    private LivingEntity focus;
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
		
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Calling.class)) {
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
		if (!allowed(origin) || GeneralMethods.isRegionProtectedFromBuild(player, "Calling", origin)) {
			return;
		}
		
        amount = Math.clamp(amount, 0, 16);
        if (amount == 0 || !Double.isFinite(selfDamage) || selfDamage < 0
                || player.getHealth() - selfDamage < 2 || !player.isSneaking() || !origin.getBlock().isPassable()) return;
        Location eye = player.getEyeLocation();
        var route = origin.toVector().subtract(eye.toVector());
        if (route.lengthSquared() > .000001 && player.getWorld().rayTraceBlocks(eye, route, route.length(),
                org.bukkit.FluidCollisionMode.NEVER, true) != null) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (player.getHealth() - selfDamage < 2) { remove(); return; }
        player.setHealth(player.getHealth() - selfDamage);
        origin.getWorld().playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, 1);
        bPlayer.addCooldown(this);
    }
    @Override public void progress() {
        if (origin == null || !player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld()
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || !allowed(origin)) { remove(); return; }
        if (opened && portalTicks - openedAt >= Math.clamp(duration / 50, 1, 1200)) { remove(); return; }
        startCallingloop();
    }

    private boolean allowed(Location at) {
        var world = at.getWorld();
        return world == origin.getWorld() && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    private boolean summonSpace(Location at) {
        var world = at.getWorld();
        if (at.getBlockY() <= world.getMinHeight() || at.getBlockY() >= world.getMaxHeight() - 4
                || !world.getWorldBorder().isInside(at) || !allowed(at)) return false;
        var above = at.clone().add(0, 1, 0);
        if (!allowed(above)) return false;
        var base = at.getBlock();
        return base.isPassable() && !base.isLiquid() && above.getBlock().isPassable();
    }

    private boolean clear(Location a, Location b) {
        var direction = b.toVector().subtract(a.toVector());
        return direction.lengthSquared() < .000001 || a.getWorld().rayTraceBlocks(a, direction, direction.length(),
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private Location center(LivingEntity target) { return target.getBoundingBox().getCenter().toLocation(origin.getWorld()); }

    private boolean eligible(LivingEntity target) {
        if (target == null || !target.isValid() || target.isDead() || target.getWorld() != origin.getWorld()
                || target.getType() == EntityType.VEX || (target instanceof Player candidatePlayer && (!candidatePlayer.isOnline()
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.CREATIVE))
                        || !Methods.canTargetOpponent(player, target, this)) return false;
        Location eye = player.getEyeLocation(), at = center(target);
        double radius = Math.clamp(attackRadius, 1, 32);
        return (attackYRadius == 9 || Math.abs(eye.getY() - at.getY()) <= Math.clamp(attackYRadius, 1, 32))
                && at.distanceSquared(eye) <= radius * radius && allowed(at) && clear(eye, at);
    }

    private LivingEntity chooseFocus() {
        LivingEntity best = null;
        double score = Double.POSITIVE_INFINITY;
        Location eye = player.getEyeLocation();
        var facing = eye.getDirection();
        int range = Math.clamp(attackRadius, 1, 32);
        for (Entity candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living) || !eligible(living)) continue;
            var offset = center(living).toVector().subtract(eye.toVector());
            double distance = offset.length();
            if (distance <= .001) continue;
            double current = distance + (1 - facing.dot(offset.multiply(1 / distance))) * 3;
            if (current < score) { best = living; score = current; }
        }
        return best;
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
			
            openedAt = portalTicks;
			for (int i = 0; i < amount; i++) {
				double angle = i * Math.PI * 2 / amount;
				Location at = origin.clone().add(.6 * Math.cos(angle), 0, .6 * Math.sin(angle));
				if (!summonSpace(at) || !clear(origin, at)) continue;
				Mob spirit = at.getWorld().spawn(at, org.bukkit.entity.Vex.class, vex -> {
                    vex.setAI(false); vex.setGravity(false); vex.setCollidable(false); vex.setPersistent(false);
                });
                if (!spirit.isValid()) continue;
				SpiritSummon = spirit;
				entities.add(spirit);
				spirit.setPersistent(false);
				spirit.setCustomName(ChatColor.AQUA + "" + ChatColor.BOLD + NeutralSpiritNames[rand.nextInt(NeutralSpiritNames.length)]);
				spirit.getEquipment().setItemInMainHand(new ItemStack(Material.AIR));
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
			}
		}
		entities.removeIf(entity -> !entity.isValid() || entity.isDead());
		if (entities.isEmpty()) { remove(); return; }
		if (portalTicks % 4 == 0) Methods.spawnParticle(Particle.REVERSE_PORTAL, origin, 5, .5F, .5F, .5F, 0);
        if (portalTicks % 4 == 0 || !eligible(focus)) focus = chooseFocus();
        for (Entity entity : entities) {
            Mob spirit = (Mob) entity;
            Location from = spirit.getLocation();
            if (!allowed(from)) { spirit.remove(); continue; }
            Location to = focus == null ? origin : center(focus);
            var delta = to.toVector().subtract(from.toVector());
            double distance = delta.length();
            if (distance > 1.4) {
                var velocity = delta.multiply(Math.min(.27, distance - 1.4) / distance);
                Location next = from.clone().add(velocity);
                if (allowed(next) && clear(from, next) && next.getBlock().isPassable()) spirit.setVelocity(velocity);
                else spirit.setVelocity(new org.bukkit.util.Vector());
            } else {
                spirit.setVelocity(new org.bukkit.util.Vector());
                if (focus != null && portalTicks % 20 == 0 && clear(from, to)
                        && !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, to))
                    strike(focus, Math.clamp(3 + 3.0 * spiritDamage, 0, 20));
            }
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
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Calling.Enabled", true); }

    @Override
	public String getName() {
		return "Calling";
	}

	@Override
	public Location getLocation() {
		return origin;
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
                || !eligible(living)) return;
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
