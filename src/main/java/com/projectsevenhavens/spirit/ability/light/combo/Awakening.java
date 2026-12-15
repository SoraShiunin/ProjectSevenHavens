package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;

import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.entity.Player;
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
import com.projectsevenhavens.spirit.ability.light.Shelter;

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

	private boolean enableParticles;
	
	
	private Location origin;
	
	private Material[] plants = new Material[] {
    		Material.SHORT_GRASS, Material.FERN, Material.TALL_GRASS, Material.LARGE_FERN, Material.DANDELION, Material.POPPY, 
    		Material.OXEYE_DAISY, Material.SUNFLOWER, Material.CACTUS, Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET, 
    		Material.RED_TULIP, Material.ORANGE_TULIP, Material.PINK_TULIP, Material.WHITE_TULIP, Material.LILAC, Material.ROSE_BUSH, Material.PEONY };

	public Awakening(Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "Radius", 6), .1, 12);
        if (!Double.isFinite(radius)) return;
		duration = config.getLong(path + "Duration");
		healAmount = config.getDouble(path + "HealAmount");
		damage = config.getDouble(path + "Damage");

        int interval = config.getInt(path + "AttackInterval", 20);
        attackInterval = Math.clamp(interval == 5 ? 20 : interval, 1, 1200);
		enableParticles = config.getBoolean(path + "EnableParticles");
		
		origin = player.getLocation();
		
        if (!SpiritFieldTargets.begin(this)) return;
        bPlayer.addCooldown(this);
        if (closing || isRemoved()) return;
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
		if (!player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld()) || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !SpiritFieldTargets.allowed(this, origin)) {
			remove();
			return;
		}
        if (getRunningTicks() >= Math.clamp(duration / 50, 1, 1200)) releaseSpirits();
        else awakenSpirits();
        if (closing || isRemoved()) return;
        tickBeams();
        if (closed && beams.isEmpty()) remove();
    }

    private int plantSample, summonAttempts;
    private long nextShot;

    private void awakenSpirits() {
        long age = getRunningTicks();
        changeBlocks();
        if (closing) return;
        if (age % 4 == 1) summonLightSpirit();
        if (closing) return;
        if (enableParticles && age % 4 == 0) {
            double spread = Math.min(4, radius * .5);
            Methods.spawnParticle(Particle.END_ROD, origin.clone().add(0, .5, 0), 2, spread, spread, spread, 0);
        }
        for (var entity : java.util.List.copyOf(entities)) {
            if (closing) return;
            if (entity.isValid() && !entity.isDead() && entity.getWorld() == origin.getWorld()
                    && SpiritFieldTargets.allowed(this, entity.getLocation())) continue;
            entities.remove(entity);
            entity.remove();
        }
        if (age >= nextShot && attack()) nextShot = age + attackInterval;
    }

    private void changeBlocks() {
        int r = Math.max(1, (int) radius), width = 2 * r + 1, total = width * width * width;
        for (int n = 0; !closing && n < 16 && plantSample < total && tempBlocks.size() < 64; n++) {
            int i = (plantSample++ * 127 + total / 2) % total;
            int x = i % width - r, y = i / width % width - r, z = i / (width * width) - r;
            if (x*x + y*y + z*z > r*r) continue;
            if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + x) >> 4, (origin.getBlockZ() + z) >> 4)) continue;
            Block block = origin.getBlock().getRelative(x, y + 1, z);
            if (plantAllowed(block) && java.util.Arrays.asList(plants).contains(block.getType())) clearPlant(block);
        }
    }

    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight();
    }

    private boolean plantAllowed(Block block) {
        if (!loaded(block)) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        if (TempBlock.isTempBlock(block) || GeneralMethods.isRegionProtectedFromBuild(this, center)) return false;
        Location eye = origin.clone().add(0, 1.6, 0);
        Vector delta = center.toVector().subtract(eye.toVector());
        if (delta.lengthSquared() < .000001) return true;
        var hit = eye.getWorld().rayTraceBlocks(eye, delta, delta.length(), org.bukkit.FluidCollisionMode.NEVER, true);
        return hit == null || block.equals(hit.getHitBlock());
    }

    private void clearPlant(Block block) {
        if (closing || TempBlock.isTempBlock(block) || tempBlocks.size() >= 64) return;
        if (block.getBlockData() instanceof org.bukkit.block.data.Bisected part) {
            Block other = block.getRelative(part.getHalf() == org.bukkit.block.data.Bisected.Half.TOP
                    ? BlockFace.DOWN : BlockFace.UP);
            if (tempBlocks.size() > 62 || !plantAllowed(other) || other.getType() != block.getType()
                    || !(other.getBlockData() instanceof org.bukkit.block.data.Bisected otherPart)
                    || otherPart.getHalf() == part.getHalf()) return;
            TempBlock first = new TempBlock(block, Material.AIR);
            if (closing || TempBlock.get(block) != first || TempBlock.isTempBlock(other)) {
                if (TempBlock.get(block) == first) first.revertBlock();
                return;
            }
            TempBlock second = new TempBlock(other, Material.AIR);
            if (closing || TempBlock.get(other) != second || TempBlock.get(block) != first) {
                if (TempBlock.get(other) == second) second.revertBlock();
                if (TempBlock.get(block) == first) first.revertBlock();
                return;
            }
            first.addAttachedBlock(second);
            tempBlocks.add(first);
            tempBlocks.add(second);
        } else {
            TempBlock hidden = new TempBlock(block, Material.AIR);
            if (TempBlock.get(block) != hidden) return;
            if (closing) { hidden.revertBlock(); return; }
            tempBlocks.add(hidden);
        }
        if (enableParticles) Methods.displaySpellInstantParticle(block.getLocation().add(0, .5, 0), 3, .2F, .2F, .2F, .2F);
    }
    private static final EntityType[] SPIRIT_FORMS = {EntityType.ALLAY, EntityType.ALLAY, EntityType.FOX,
            EntityType.ALLAY, EntityType.RABBIT, EntityType.FROG, EntityType.ALLAY, EntityType.SHEEP, EntityType.PARROT};

    private static Location summonPosition(Location origin, double radius, int attempt) {
        double angle = attempt * 2.3999632297;
        return origin.clone().add(Math.cos(angle) * radius * .55, 1, Math.sin(angle) * radius * .55);
    }

    private void summonLightSpirit() {
        int limit = Math.clamp(config.getInt(path + "MaxSummons", 16), 1, 16);
        if (entities.size() >= limit || summonAttempts >= limit * 4) return;
        int attempt = summonAttempts++;
        Location at = summonPosition(origin, radius, attempt);
        Location start = origin.clone().add(0, 1, 0);
        Vector delta = at.toVector().subtract(start.toVector());
        if (!SpiritFieldTargets.allowed(this, at)) return;
        Block foot = at.getBlock();
        Block head = at.clone().add(0, .6, 0).getBlock();
        if (!loaded(start.getBlock()) || !loaded(foot) || !loaded(head)
                || !foot.isPassable() || foot.isLiquid() || !head.isPassable() || head.isLiquid()
                || GeneralMethods.isRegionProtectedFromBuild(this, at)
                || GeneralMethods.isRegionProtectedFromBuild(this, at.clone().add(0, .6, 0))
                || !AirMovementRoute.clear(this, start, delta, .2)) return;
        var type = SPIRIT_FORMS[attempt % SPIRIT_FORMS.length].getEntityClass().asSubclass(org.bukkit.entity.Mob.class);
        var spirit = at.getWorld().spawn(at, type, mob -> {
            mob.setAI(false);
            mob.setGravity(false);
            mob.setCollidable(false);
            mob.setSilent(true);
            mob.setInvulnerable(true);
            mob.setPersistent(false);
            mob.setGlowing(true);
            mob.addScoreboardTag("psh_awakening_spirit");
        });
        if (!spirit.isValid() || closing || !SpiritFieldTargets.allowed(this, at)) { spirit.remove(); return; }
        entities.add(spirit);
        if (enableParticles) Methods.spawnParticle(Particle.ENCHANT, at, 10, .2, .2, .2, .2);
        at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, .5f, 2f);
    }

    private record Beam(Location tip, Vector direction, double remaining) {}
    private final java.util.List<Beam> beams = new ArrayList<>();
    private boolean closed, closing;
    private int shooter;

    private static Location center(LivingEntity entity) {
        return entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
    }

    private boolean dark(LivingEntity living) {
        if (living instanceof Player recipient) {
            if (recipient.hasMetadata("NPC")) return false;
            BendingPlayer profile = BendingPlayer.getBendingPlayer(recipient);
            return profile != null && profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK);
        }
        return SpiritFieldTargets.monster(living);
    }

    private boolean attack() {
        if (entities.isEmpty() || beams.size() >= 32) return false;
        Entity spirit = entities.get(Math.floorMod(shooter++, entities.size()));
        Location at = spirit.getLocation().add(0, .6, 0);
        if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
        Location eye = at.clone().add(0, .2, 0);
        double best = radius * radius;
        Vector aim = null;
        int checked = 0;
        for (Entity entity : at.getWorld().getNearbyEntities(at, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || !beamContact(living) || !dark(living)
                    || !SpiritFieldTargets.hostile(this, living)) continue;
            if (++checked > 64) break;
            Location position = center(living);
            Vector delta = position.toVector().subtract(at.toVector());
            double distance = delta.lengthSquared();
            if (distance <= .000001 || distance > best || !SpiritFieldTargets.allowed(this, position)) continue;
            Vector sight = position.toVector().subtract(eye.toVector());
            if (!AirMovementRoute.clear(this, eye, sight, .05)) continue;
            best = distance;
            aim = delta.normalize();
        }
        if (closing || aim == null) return false;
        beams.add(new Beam(at, aim, radius * 2));
        return true;
    }

    private boolean beamContact(Entity entity) {
        return entity instanceof LivingEntity && entity != player && entity.isValid() && !entity.isDead()
                && !entity.getScoreboardTags().contains("psh_awakening_spirit")
                && com.projectsevenhavens.spirit.ability.dark.Corruption.forSpider(entity) == null && !entities.contains(entity) && (!(entity instanceof Player target)
                || target.isOnline() && target.getGameMode() != GameMode.CREATIVE && target.getGameMode() != GameMode.SPECTATOR);
    }

    private boolean lightRecipient(Player target) {
        if (!beamContact(target) || target.getWorld() != origin.getWorld() || target.hasMetadata("NPC")
                || Commands.invincible.contains(target.getName())
                || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(target);
        return profile != null && profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.LIGHT);
    }

    private boolean intercepted(Beam beam, double distance) {
        int samples = Math.max(1, (int) Math.ceil(distance / .2));
        for (int i = 1; i <= samples; i++) {
            Location point = beam.tip().clone().add(beam.direction().clone().multiply(distance * i / samples));
            if (Shelter.blocksAttack(this, point)) return true;
        }
        return false;
    }

    private void tickBeams() {
        for (int i = beams.size() - 1; i >= 0; i--) {
            Beam beam = beams.get(i);
            double distance = Math.min(.6, beam.remaining());
            Location at = beam.tip();
            Location end = at.clone().add(beam.direction().clone().multiply(distance));
            if (!SpiritFieldTargets.allowed(this, end) || !AirMovementRoute.clear(this, at, end.toVector().subtract(at.toVector()), .18)
                    || AirShield.blocksAttack(this, at, end) || intercepted(beam, distance)) {
                if (closing) return;
                beams.remove(i);
                continue;
            }
            var hit = at.getWorld().rayTrace(at, beam.direction(), distance, org.bukkit.FluidCollisionMode.NEVER, true, .18,
                    this::beamContact);
            if (closing) return;
            if (hit != null) {
                beams.remove(i);
                Location point = hit.getHitPosition().toLocation(at.getWorld());
                if (hit.getHitEntity() instanceof LivingEntity living && SpiritFieldTargets.allowed(this, point)
                        && SpiritFieldTargets.allowed(this, living.getLocation())
                        && SpiritFieldTargets.allowed(this, center(living))) impact(living);
                if (isRemoved() || closing) return;
            } else if (beam.remaining() <= distance) beams.remove(i);
            else {
                if (enableParticles) {
                    for (int step = 1; step <= 3; step++) {
                        Location point = at.clone().add(beam.direction().clone().multiply(distance * step / 3));
                        Methods.spawnParticle(Particle.ENCHANTED_HIT, point, 1, .05, .05, .05, 0);
                    }
                }
                beams.set(i, new Beam(end, beam.direction(), beam.remaining() - distance));
            }
        }
    }

    private void impact(LivingEntity living) {
        if (living instanceof Player recipient) {
            if (recipient.hasMetadata("NPC") || Commands.invincible.contains(recipient.getName())) return;
            if (lightRecipient(recipient)) {
                var max = recipient.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                if (max == null || !Double.isFinite(healAmount) || healAmount <= 0) return;
                var event = new org.bukkit.event.entity.EntityRegainHealthEvent(recipient, healAmount,
                        org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.CUSTOM);
                org.bukkit.Bukkit.getPluginManager().callEvent(event);
                if (!event.isCancelled() && Double.isFinite(event.getAmount()) && event.getAmount() > 0
                        && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == origin.getWorld()
                        && SpiritFieldTargets.allowed(this, origin) && lightRecipient(recipient)
                        && SpiritFieldTargets.allowed(this, center(recipient))) {
                    var liveMax = recipient.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    if (liveMax != null && recipient.getHealth() < liveMax.getValue())
                        recipient.setHealth(Math.min(liveMax.getValue(), recipient.getHealth() + event.getAmount()));
                }
                return;
            }
        }
        if (dark(living) && Double.isFinite(damage) && damage > 0 && SpiritFieldTargets.hostile(this, living)
                && DamageHandler.damageEntityConfirmed(living, damage, this) && !closing && enableParticles)
            com.projectsevenhavens.interaction.ExplosionDebris.burst(this, center(living),
                    com.projectsevenhavens.spirit.utilities.SpiritPalette.LIGHT.accent);
    }

    private void releaseSpirits() {
        if (closed) return;
        closed = true;
        for (Entity entity : java.util.List.copyOf(entities)) {
            if (enableParticles && entity.isValid() && entity.getWorld() == origin.getWorld()
                    && SpiritFieldTargets.allowed(this, entity.getLocation())) {
                Location at = entity.getLocation();
                Methods.displaySpellInstantParticle(at.clone().add(0, 1, 0), 6, .2F, .2F, .2F, 0);
                Methods.spawnParticle(Particle.ENCHANT, at, 10, .2, .2, .2, 0);
            }
            entity.remove();
        }
        entities.clear();
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        releaseSpirits();
        for (int i = tempBlocks.size() - 1; i >= 0; i--) {
            TempBlock temp = tempBlocks.get(i);
            if (TempBlock.get(temp.getBlock()) == temp) temp.revertBlock();
        }
        tempBlocks.clear();
        beams.clear();
        super.remove();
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
