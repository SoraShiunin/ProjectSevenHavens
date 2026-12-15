package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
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
import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import net.md_5.bungee.api.ChatColor;

public class Corruption extends DarkAbility {
	private final DisplayMotion displayMotion = new DisplayMotion();
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
	
	private static String path = "Abilities.Spirits.DarkSpirit.Corruption.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	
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
    private boolean closing;
	private int lingerTicks;
	private int fadeTicks;
	private record Site(int x, int z) {
		int distanceSquared() { return x * x + z * z; }
	}
	private record Tile(Block ground, int index, BlockDisplay display) {}
	private static final java.util.Set<Block> occupied = new java.util.HashSet<>();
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
	
	public Corruption(Player player) {
		super(player);
				
		if (bPlayer == null || !bPlayer.canBend(this) || bPlayer.isOnCooldown(this)
				|| !DarkInputs.canHoldField(player)) {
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
		
		lingerTicks = Math.clamp(config.getInt(path + "LingerTicks", 80), 0, 1200);
		fadeTicks = Math.clamp(config.getInt(path + "FadeTicks", 80), 1, 1200);
		origin = player.getLocation();
		
		
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Corruption", origin)) {
			return;
		}
	    if (!Double.isFinite(radius) || radius <= 0) {
	        radius = 1;  // Default to a positive value if the configured radius is not valid
	    }
		radius = Math.clamp(radius, 1, 12);
        duration = Double.isFinite(duration) ? Math.clamp(duration, 0, 120) : 0;
        prepareSites();
		if (DarkInputs.begin(this, 128)) origin.getWorld().playSound(origin, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.8F, 0.3F);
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

    boolean holding() { return isStarted() && !isRemoved() && !closing && releasedAt < 0; }

    void release() {
        if (!holding()) return;
        releasedAt = age;
        bPlayer.addCooldown(this);
    }

    @Override
    public boolean consumesSustainedStamina() {
        return releasedAt < 0 && player != null && player.isSneaking();
    }
	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld())
				|| (holding() && !binding.valid(this)) || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !origin.getWorld().isChunkLoaded(origin.getBlockX() >> 4, origin.getBlockZ() >> 4)
                || GeneralMethods.isRegionProtectedFromBuild(this, origin)) {
			remove();
			return;
		}
		age++;
		if (!player.isSneaking() || age >= duration * 20) release();
        if (isRemoved()) return;
		if (displayMotion.due()) {
			double fade = releasedAt < 0 ? 1 : 1 - Math.max(0, age - releasedAt - lingerTicks) / (double) fadeTicks;
			animateTiles(fade);
		}
		if (releasedAt >= 0 && age - releasedAt >= lingerTicks) {
			while (!entities.isEmpty()) SpiritSummons.release(entities.removeLast());
			if (age - releasedAt >= lingerTicks + fadeTicks) remove();
			return;
		}
		if (releasedAt < 0 && age % 2 == 0) {
			growTile();
			growTile();
		}
		if (isRemoved()) return;
		if (age % 10 == 0 && releasedAt < 0) summonDarkSpirits();
		if (isRemoved()) return;
		directSpiders();
		if (age % 10 != 0) return;
        double reach = Math.clamp(radius, 1, 12);
        var nearby = origin.getWorld().getNearbyEntities(origin, reach, reach, reach).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(living -> living != player && !living.isDead() && living.isValid() && !entities.contains(living)
                        && !(living instanceof org.bukkit.entity.ArmorStand)
                        && !(living instanceof Player p && (!p.isOnline() || !player.canSee(p)
                                || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getGameMode() == org.bukkit.GameMode.CREATIVE)))
                .sorted(java.util.Comparator.comparingDouble(e -> e.getLocation().distanceSquared(origin))).limit(128).toList();
        for (LivingEntity living : nearby) {
            if (isRemoved()) return;
            if (living.getWorld() != origin.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(this, living.getBoundingBox().getCenter().toLocation(living.getWorld()))) continue;
            BendingPlayer profile = living instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
            boolean dark = profile != null && profile.hasElement(SpiritElement.DARK);
            if (!dark && !DarkInputs.opponent(this, living)) continue;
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
		if (isRemoved() || cursor >= sites.size() || occupied.size() >= 512) return;
		Site site = sites.get(cursor++);
        if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + site.x()) >> 4, (origin.getBlockZ() + site.z()) >> 4)) return;
		for (int offset = 1; offset >= -4; offset--) {
			Block ground = origin.getBlock().getRelative(site.x(), offset, site.z());
			Block above = ground.getRelative(BlockFace.UP);
			if (ground.getY() < ground.getWorld().getMinHeight() || above.getY() >= ground.getWorld().getMaxHeight()) continue;
			if (!ground.getType().isSolid() || !above.isPassable()) continue;
			Location center = above.getLocation().add(.5, 0, .5);
			if (occupied.contains(ground) || !SpiritRelocation.allowed(this, center)) return;
			BlockDisplay display = DisplaySpawn.block(center, piece -> {
				piece.setPersistent(false);
				piece.setBlock(SpiritPalette.DARK.segment(cursor).createBlockData());
				piece.setBrightness(SpiritPalette.DARK.brightness);
				piece.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.001f), new Quaternionf()));
				piece.setInterpolationDuration(DisplayMotion.TICKS);
			});
			if (isRemoved() || !display.isValid() || occupied.size() >= 512 || display.getWorld() != center.getWorld()
					|| display.getLocation().distanceSquared(center) > .01 || !occupied.add(ground)) { display.remove(); return; }
			tiles.add(new Tile(ground, cursor, display));
			return;
		}
	}

	private void animateTiles(double fade) {
		for (var it = tiles.iterator(); it.hasNext();) {
			Tile tile = it.next();
			Block above = tile.ground().getRelative(BlockFace.UP);
			Location center = above.getLocation().add(.5, 0, .5);
			if (!tile.display().isValid() || tile.display().getWorld() != center.getWorld()
					|| tile.display().getLocation().distanceSquared(center) > .01 || !SpiritRelocation.allowed(this, center)
					|| !tile.ground().getType().isSolid() || !above.isPassable()) {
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
			float lift = .1f + (height + (shard ? width * (float) Math.sin(.12) : 0)) / 2;
			if (!displayMotion.pose(tile.index(), tile.display(), center.add(0, lift, 0), width, height, width, rotation)) continue;
			Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
			offset.y += lift;
			DisplayMotion.transform(tile.display(), new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
		}
	}

	private void summonDarkSpirits() {
		if (spidernumber >= Math.min(16, spidertotal) || rand.nextDouble() >= config.getDouble(path + "SpawnChance", .45)) return;
		int extent = (int) Math.clamp(radius, 1, 12);
		int x = rand.nextInt(2 * extent + 1) - extent;
		int z = rand.nextInt(2 * extent + 1) - extent;
		if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + x) >> 4, (origin.getBlockZ() + z) >> 4)) return;
        for (int dy = 1; dy >= -4; dy--) {
			Block ground = origin.getBlock().getRelative(x, dy, z);
			Block above = ground.getRelative(BlockFace.UP);
			if (ground.getY() < ground.getWorld().getMinHeight() || above.getY() >= ground.getWorld().getMaxHeight()) continue;
			if (!ground.getType().isSolid() || !above.isPassable()) continue;
			Location at = above.getLocation().add(.5, 0, .5);
			if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return;
			Mob spider = SpiritSummons.spawn(this, at, org.bukkit.entity.CaveSpider.class, 1200, this::canAttack, mob -> {});
			if (spider == null) return;
            darkSpirit = spider;
			entities.add(spider);
			spidernumber++;
			spider.setPersistent(false);
			spider.setCustomName(SpiritElement.DARK.getColor().toString() + ChatColor.BOLD + darkSpiritNames[rand.nextInt(darkSpiritNames.length)]);
			spider.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 400, 2, false));
			spider.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 400, 1, false));
			at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			Methods.spawnParticle(Particle.WITCH, at, 10, .2F, .2F, .2F, .2F);
			return;
		}
	}

	private boolean canAttack(LivingEntity victim) {
        Location at = victim.getLocation();
        int horizontal = Math.clamp(attackRadius, 0, 32);
        if (closing || at.getWorld() != origin.getWorld() || player.getWorld() != origin.getWorld()
                || Math.abs(at.getX() - origin.getX()) > horizontal || Math.abs(at.getZ() - origin.getZ()) > horizontal
                || Math.abs(at.getY() - origin.getY()) > Math.clamp(attackYRadius, 0, 32)
                || !SpiritSummons.canHunt(this, victim) || !DarkInputs.opponent(this, victim)) return false;
		// Dark allegiance alone grants field resistance. The live DarkAlliance
		// passive, PvP and team gates in canHunt/opponent decide spider immunity.
		return true;
	}

	private void directSpiders() {
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) return;
		double horizontal = Math.clamp(attackRadius, 0, 32);
		var targets = origin.getWorld().getNearbyEntities(origin, horizontal, Math.clamp(attackYRadius, 0, 32), horizontal)
				.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).filter(this::canAttack).toList();
		for (Entity entity : List.copyOf(entities)) {
            if (isRemoved()) return;
			Mob spider = (Mob) entity;
			Location at = spider.getLocation();
			if (!at.getWorld().equals(origin.getWorld())) { spider.setTarget(null); continue; }
			LivingEntity nearest = targets.stream().filter(t -> t.getWorld() == at.getWorld() && t.isValid() && !t.isDead())
					.min(java.util.Comparator.comparingDouble(t -> t.getLocation().distanceSquared(at))).orElse(null);
			SpiritSummons.direct(spider, nearest);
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
        if (closing || isRemoved()) return;
        closing = true;
        if (releasedAt < 0 && isStarted()) bPlayer.addCooldown(this);
		super.remove();
		for (Tile tile : tiles) {
			tile.display().remove();
			occupied.remove(tile.ground());
		}
		tiles.clear();

		for (Entity entity : entities) {
			Methods.spawnParticle(Particle.WITCH, entity.getLocation().add(0, 1, 0), 10, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 20, 0.2F, 0.2F, 0.2F);
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.5F);
			SpiritSummons.release(entity);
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
