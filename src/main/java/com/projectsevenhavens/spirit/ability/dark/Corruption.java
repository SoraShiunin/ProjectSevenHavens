package com.projectsevenhavens.spirit.ability.dark;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.TempBlock;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import net.md_5.bungee.api.ChatColor;

public class Corruption extends DarkAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Corruption.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	private ArrayList<TempBlock> tempBlocks = new ArrayList<TempBlock>();
	
	private long cooldown;
	private double radius;
	private double duration;
	private int effectDuration;
	private int effectPower;
	private long poisonDuration;
	private int attackRadius;
	private int attackYRadius;
	private int spidertotal;
	private int age;
	private int releasedAt = -1;
	private int lingerTicks;
	private int fadeTicks;
	private record Site(int x, int z) {
		int distanceSquared() { return x * x + z * z; }
	}
	private record Tile(Block ground, int index, BlockDisplay display) {}
	private static final java.util.Set<Block> occupied = new java.util.HashSet<>();
	private static final Material[] palette = {Material.BLACKSTONE, Material.SOUL_SOIL, Material.MUD, Material.MUDDY_MANGROVE_ROOTS};
	private final List<Site> sites = new ArrayList<>();
	private final List<Tile> tiles = new ArrayList<>();
	private int cursor;
	private int spidernumber = 0;

	static String[] darkSpiritNames = { "Abyssal", "Blighted", "Corrupted", "Dark", "Dread", "Ebon", "Ghastly", "Grim", "Malevolent", "Necrotic", 
	"Shadow", "Sinister", "Spectral", "Vile", "Wicked", "Wrathful", "Vengeful", "Vicious", "Vindictive", "Voracious", "Wretched", "Zealous",
	"Baleful", "Cursed", "Doomed", "Forsaken", "Gloomy", "Haunted", "Infernal", "Macabre", "Morbid", "Ominous", "Pernicious", "Ravenous", 
	"Spiteful", "Tenebrous", "Unholy", "Unhallowed", "Malevolent", "Malignant", "Menacing", "Mournful", "Nocturnal", "Phantom", "Sable", 
	"Somber", "Sorrowful", "Twilight", "Umbra", "Void"
	};

	

	private Location origin;
	public Entity darkSpirit;
	
	Random rand = new Random();
	
	private Material[] plants = new Material[] {
    		Material.SHORT_GRASS, Material.FERN, Material.TALL_GRASS, Material.LARGE_FERN, Material.DANDELION, Material.POPPY, 
    		Material.OXEYE_DAISY, Material.SUNFLOWER, Material.CACTUS, Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET, 
    		Material.RED_TULIP, Material.ORANGE_TULIP, Material.PINK_TULIP, Material.WHITE_TULIP, Material.LILAC, Material.ROSE_BUSH, Material.PEONY};

	public Corruption(Player player) {
		super(player);
				
		if (!bPlayer.canBend(this) || bPlayer.isOnCooldown(this)) {
			return;
		}
		cooldown = config.getLong(path + "Cooldown");
		radius = config.getDouble(path + "Radius");
		duration = config.getDouble(path + "Duration");
		effectPower = config.getInt(path + "EffectAmplifier");
		poisonDuration = config.getLong(path + "EffectDuration");
		attackRadius = config.getInt(path + "AttackRadius");
		attackYRadius = config.getInt(path + "AttackYRadius");
		spidertotal = config.getInt(path + "SpiderTotal");
		
		effectDuration = (int) Math.clamp(poisonDuration, 1, 30) * 20;
        effectPower = Math.clamp(effectPower, 0, 10);
		
		lingerTicks = Math.max(0, config.getInt(path + "LingerTicks", 80));
		fadeTicks = Math.max(1, config.getInt(path + "FadeTicks", 80));
		origin = player.getLocation();
		
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.8F, 0.3F);
		
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Corruption", origin)) {
			return;
		}
	    if (!Double.isFinite(radius) || radius <= 0) {
	        radius = 1;  // Default to a positive value if the configured radius is not valid
	    }
		prepareSites();
		start();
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
		return "Corruption";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

    @Override
    public boolean consumesSustainedStamina() {
        return releasedAt < 0 && player != null && player.isSneaking();
    }
	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld())
				|| GeneralMethods.isRegionProtectedFromBuild(this, origin)) {
			remove();
			return;
		}
		age++;
		if (releasedAt < 0 && (!player.isSneaking() || age >= Math.min(2400, duration * 20) || !bPlayer.canBendIgnoreBindsCooldowns(this))) {
			releasedAt = age;
			bPlayer.addCooldown(this);
		}
		if (age % 4 == 0) {
			double fade = releasedAt < 0 ? 1 : 1 - Math.max(0, age - releasedAt - lingerTicks) / (double) fadeTicks;
			animateTiles(fade);
		}
		if (releasedAt >= 0 && age - releasedAt >= lingerTicks) {
			if (!entities.isEmpty()) {
				entities.forEach(Entity::remove);
				entities.clear();
			}
			int remaining = Math.max(1, fadeTicks - (age - releasedAt - lingerTicks));
			int count = (int) Math.ceil(tempBlocks.size() / (double) remaining);
			for (int i = 0; i < count; i++) tempBlocks.remove(tempBlocks.size() - 1).revertBlock();
			if (remaining == 1) remove();
			return;
		}
		if (releasedAt < 0 && age % 2 == 0) {
			growTile();
			corruptBlocks();
			growTile();
			corruptBlocks();
		}
		directSpiders();
		if (age % 10 != 0) return;
		if (releasedAt < 0) summonDarkSpirits();
        double reach = Math.clamp(radius, 1, 12);
        int examined = 0;
        for (Entity entity : origin.getWorld().getNearbyEntities(origin, reach, reach, reach)) {
            if (++examined > 128) break;
            if (!(entity instanceof LivingEntity living) || living.equals(player) || living.isDead()
                    || entities.contains(living) || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) continue;
            BendingPlayer profile = living instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
            boolean dark = profile != null && profile.hasElement(SpiritElement.DARK);
            if (!dark && !Methods.canTargetOpponent(player, living, this)) continue;
            PotionEffectType effect = dark ? PotionEffectType.RESISTANCE : PotionEffectType.POISON;
            living.addPotionEffect(new PotionEffect(effect, effectDuration, effectPower));
        }
    }
	private void prepareSites() {
		double visualRadius = Math.clamp(radius, 1, 12) * Math.clamp(config.getDouble(path + "VisualRadiusMultiplier", 1.5), 1, 2);
		int extent = (int) Math.ceil(visualRadius);
		List<Site> candidates = new ArrayList<>();
		for (int x = -extent; x <= extent; x++) {
			for (int z = -extent; z <= extent; z++) {
				Site site = new Site(x, z);
				if (site.distanceSquared() <= visualRadius * visualRadius) candidates.add(site);
			}
		}
		candidates.sort(java.util.Comparator.comparingInt(Site::distanceSquared));
		int count = Math.min(candidates.size(), Math.clamp(config.getInt(path + "MaxDisplays", 96), 1, 128));
		for (int i = 0; i < count; i++) {
			int index = count == 1 ? 0 : (int) Math.round(i * (candidates.size() - 1.0) / (count - 1));
			sites.add(candidates.get(index));
		}
	}

	private void growTile() {
		if (cursor >= sites.size() || occupied.size() >= 512) return;
		Site site = sites.get(cursor++);
		for (int offset = 1; offset >= -4; offset--) {
			Block ground = origin.getBlock().getRelative(site.x(), offset, site.z());
			Block above = ground.getRelative(BlockFace.UP);
			if (!ground.getType().isSolid() || !above.isPassable()) continue;
			if (occupied.contains(ground) || GeneralMethods.isRegionProtectedFromBuild(this, above.getLocation())) return;
			Location center = above.getLocation().add(.5, 0, .5);
			BlockDisplay display = center.getWorld().spawn(center, BlockDisplay.class, piece -> {
				piece.setPersistent(false);
				piece.setBlock(palette[cursor % palette.length].createBlockData());
				piece.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.001f), new Quaternionf()));
				piece.setInterpolationDuration(4);
			});
			occupied.add(ground);
			tiles.add(new Tile(ground, cursor, display));
			return;
		}
	}

	private void animateTiles(double fade) {
		for (var it = tiles.iterator(); it.hasNext();) {
			Tile tile = it.next();
			Block above = tile.ground().getRelative(BlockFace.UP);
			if (!tile.ground().getType().isSolid() || !above.isPassable() || GeneralMethods.isRegionProtectedFromBuild(this, above.getLocation())) {
				tile.display().remove();
				occupied.remove(tile.ground());
				it.remove();
				continue;
			}
			double local = Math.clamp(fade * 1.4 - .4 * tile.index() / cursor, 0, 1);
			boolean shard = tile.index() % 3 == 0;
			float width = (float) ((shard ? .58 : .88) * local);
			float height = (float) ((shard ? .26 : .18) * local);
			Quaternionf rotation = new Quaternionf();
			if (shard) rotation.rotateY((float) (age * .008 + tile.index())).rotateZ((float) (.12 * Math.sin(age * .035 + tile.index())));
			Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
			offset.y += .1f + (height + (shard ? width * (float) Math.sin(.12) : 0)) / 2;
			tile.display().setTransformation(new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
			tile.display().setInterpolationDelay(0);
		}
	}

	private void corruptBlocks() {
        if (tempBlocks.size() >= 64) return;
		Location loc = origin.clone();
		loc.add((rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
				(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius),
				(rand.nextBoolean() ? 1 : -1) * rand.nextInt((int) radius));
		
		Block block = loc.getBlock().getRelative(BlockFace.UP);
        if (TempBlock.isTempBlock(block) || block.getState() instanceof org.bukkit.block.TileState
                || block.getBlockData() instanceof org.bukkit.block.data.Bisected) return;

		if (block.getType() != Material.AIR) {
			if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
				return;
			}
			
			Methods.spawnParticle(Particle.DRAGON_BREATH, origin, 1, radius, 0F, radius, 0, 0.05F);
			
			if (GeneralMethods.isSolid(block)) {
				int randomBlock = rand.nextInt(6);
				if (randomBlock == 0) {
					//block.setType(Material.COARSE_DIRT); Maybe to use later for a configuration option for permanent block changes
					final TempBlock tempBlock = new TempBlock(block, Material.MUDDY_MANGROVE_ROOTS);
					tempBlocks.add(tempBlock);
				} else if (randomBlock == 1) {
					final TempBlock tempBlock = new TempBlock(block, Material.PODZOL);
					tempBlocks.add(tempBlock);
				}
				else if (randomBlock == 2) {
					final TempBlock tempBlock = new TempBlock(block, Material.MUD);
					tempBlocks.add(tempBlock);
				}
				else if (randomBlock > 3) {
					final TempBlock tempBlock = new TempBlock(block, Material.MYCELIUM);
					tempBlocks.add(tempBlock);
				}

				Methods.spawnParticle(Particle.WITCH, block.getLocation().add(0, 1, 0), 3, 0.2F, 0.2F, 0.2F, 0.2F);
				
				
			}
			
			for (Material plants : this.plants) {

				if (block.getType() == plants) {
					Methods.spawnParticle(Particle.WITCH, block.getLocation().add(0, 1, 0), 3, 0.2F, 0.2F, 0.2F, 0.2F);
				int randomBlock = rand.nextInt(6);

				if (randomBlock == 0) {
					//block.setType(Material.COARSE_DIRT);
					final TempBlock tempBlock = new TempBlock(block, Material.PALE_OAK_SAPLING);
					tempBlocks.add(tempBlock);
				} else if (randomBlock == 1) {
					final TempBlock tempBlock = new TempBlock(block, Material.MANGROVE_ROOTS);
					tempBlocks.add(tempBlock);
				}
				else if (randomBlock > 2) {
					final TempBlock tempBlock = new TempBlock(block, Material.DEAD_BUSH);
					tempBlocks.add(tempBlock);
				}

				}
			}
		}
	}
	
	private void summonDarkSpirits() {
		if (spidernumber >= Math.min(16, spidertotal) || rand.nextDouble() >= config.getDouble(path + "SpawnChance", .45)) return;
		int extent = (int) Math.clamp(radius, 1, 12);
		int x = rand.nextInt(2 * extent + 1) - extent;
		int z = rand.nextInt(2 * extent + 1) - extent;
		for (int dy = 1; dy >= -4; dy--) {
			Block ground = origin.getBlock().getRelative(x, dy, z);
			Block above = ground.getRelative(BlockFace.UP);
			if (!ground.getType().isSolid() || !above.isPassable()) continue;
			Location at = above.getLocation().add(.5, 0, .5);
			if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return;
			Mob spider = (Mob) at.getWorld().spawnEntity(at, EntityType.CAVE_SPIDER);
			darkSpirit = spider;
			entities.add(spider);
			spidernumber++;
			spider.setPersistent(false);
			spider.setCustomName(ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + darkSpiritNames[rand.nextInt(darkSpiritNames.length)]);
			spider.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, (int) duration * 20, 2, false));
			spider.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, (int) duration * 20, 1, false));
			at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			Methods.spawnParticle(Particle.WITCH, at, 10, .2F, .2F, .2F, .2F);
			return;
		}
	}

	private boolean canAttack(LivingEntity victim) {
        if (entities.contains(victim) || !Methods.canTargetOpponent(player, victim, this)) return false;
		if (victim instanceof Player p) {
			BendingPlayer profile = BendingPlayer.getBendingPlayer(p);
			return !Commands.invincible.contains(p.getName()) && (profile == null || !profile.hasElement(SpiritElement.DARK));
		}
		return true;
	}

	private void directSpiders() {
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) return;
		double horizontal = Math.clamp(attackRadius, 0, 32);
		var targets = origin.getWorld().getNearbyEntities(origin, horizontal, Math.clamp(attackYRadius, 0, 32), horizontal)
				.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).filter(this::canAttack).toList();
		for (Entity entity : entities) {
			Mob spider = (Mob) entity;
			Location at = spider.getLocation();
			if (!at.getWorld().equals(origin.getWorld())) { spider.setTarget(null); continue; }
			LivingEntity nearest = targets.stream().min(java.util.Comparator.comparingDouble(t -> t.getLocation().distanceSquared(at))).orElse(null);
			if (!java.util.Objects.equals(spider.getTarget(), nearest)) spider.setTarget(nearest);
		}
	}

	public static Corruption forSpider(Entity entity) {
		if (entity.getType() != EntityType.CAVE_SPIDER) return null;
		for (Corruption field : getAbilities(Corruption.class)) {
			if (field.entities.contains(entity)) return field;
		}
		return null;
	}

	public void strike(Entity victim, double damage) {
		if (victim instanceof LivingEntity living && player.isOnline() && !player.isDead() && canAttack(living)) {
			com.projectsevenhavens.util.DamageHandler.damageEntity(living, player, damage, this);
		}
	}
	@Override
	public void remove() {
		super.remove();
		for (Tile tile : tiles) {
			tile.display().remove();
			occupied.remove(tile.ground());
		}
		tiles.clear();

		for (TempBlock temp : tempBlocks) {
			if(TempBlock.isTempBlock(temp.getBlock())) {
				temp.revertBlock();
			}
		}

		for (Entity entity : entities) {
			Methods.spawnParticle(Particle.WITCH, entity.getLocation().add(0, 1, 0), 10, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 20, 0.2F, 0.2F, 0.2F);
			player.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.5F);
			entity.remove();
		}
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
