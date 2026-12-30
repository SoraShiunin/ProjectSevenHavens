package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private final double[] opacity = new double[1];
    private final int[] fieldPlan = new int[5];
    private final int[] spawnPlan = new int[6];
	private record Site(int x, int z) {}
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
				
		var gate1663 = BloodGate.Corruption_Corruption_gate1.observe(bPlayer == null);
		if (gate1663.probe == 2) gate1663 = gate1663.observe(bPlayer.canBend(this));
		if (gate1663.probe == 3) gate1663 = gate1663.observe(bPlayer.isOnCooldown(this));
		if (gate1663.probe == 4) gate1663 = gate1663.observe(DarkInputs.canHoldField(player));
		if (gate1663.accept()) {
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
		
		int[] effects = {0, effectPower, attackRadius, attackYRadius, spidertotal, config.getInt(path + "LingerTicks", BloodTuning.Read_Corruption_LingerTicks),
                config.getInt(path + "FadeTicks", BloodTuning.Read_Corruption_FadeTicks)};
        double[] field = {radius, duration};
        BloodRules.malice_field_settings(poisonDuration, effects, field);
        effectDuration = effects[0];
        effectPower = effects[1];
        attackRadius = effects[2];
        attackYRadius = effects[3];
        spidertotal = effects[4];
        lingerTicks = effects[5];
        fadeTicks = effects[6];
		origin = player.getLocation();
		
		
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Corruption", origin)) {
			return;
		}
	    radius = field[0];
        duration = field[1];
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
		return com.projectsevenhavens.util.BloodCatalog.Corruption.isSneakAbility;
	}

    boolean holding() {
        var policy = BloodGate.Corruption_holding;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> closing;
                case 4 -> releasedAt < 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void release() {
        if (!holding()) return;
        releasedAt = age;
        bPlayer.addCooldown(this);
    }

    @Override
    public boolean consumesSustainedStamina() {
        var policy = BloodGate.Corruption_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> releasedAt < 0;
                case 2 -> player != null;
                case 3 -> player.isSneaking();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
	@Override
	public void progress() {
		var gate1664 = BloodGate.Corruption_progress_gate1.observe(player.isOnline());
		if (gate1664.probe == 2) gate1664 = gate1664.observe(player.isDead());
		if (gate1664.probe == 3) gate1664 = gate1664.observe(player.getWorld().equals(origin.getWorld()));
		if (gate1664.probe == 4) gate1664 = gate1664.observe(holding());
		if (gate1664.probe == 5) gate1664 = gate1664.observe(binding.valid(this));
		if (gate1664.probe == 6) gate1664 = gate1664.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1664.probe == 7) gate1664 = gate1664.observe(!origin.getWorld().isChunkLoaded(origin.getBlockX() >> 4, origin.getBlockZ() >> 4));
		if (gate1664.probe == 8) gate1664 = gate1664.observe(GeneralMethods.isRegionProtectedFromBuild(this, origin));
		if (gate1664.accept()) {
			remove();
			return;
		}
		age++;
		int phase = BloodRules.demon_field(age, player.isSneaking(), duration, releasedAt, lingerTicks, fadeTicks, opacity, fieldPlan);
        if ((phase & 1) != 0) release();
        if (isRemoved()) return;
        if (displayMotion.due()) animateTiles(opacity[0]);
        if (closing) return;
        if ((phase & 16) != 0) {
			while (!entities.isEmpty()) SpiritSummons.release(entities.removeLast());
			if ((phase & 32) != 0) remove();
			return;
		}
		if (releasedAt < 0) {
            int growth = fieldPlan[0];
            for (int i = 0; i < growth; i++) growTile();
        }
		if (isRemoved()) return;
		var effectGate290 = BloodGate.Corruption_progress_effect1.observe((phase & 4) != 0);
		if (effectGate290.probe == 2) effectGate290 = effectGate290.observe(releasedAt < 0);
		if (effectGate290.accept()) summonDarkSpirits();
		if (isRemoved()) return;
		directSpiders();
		if ((phase & 8) == 0) return;
        double reach = radius;
        var nearby = origin.getWorld().getNearbyEntities(origin, reach, reach, reach).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(living -> living != player && !living.isDead() && living.isValid() && !entities.contains(living)
                        && !(living instanceof org.bukkit.entity.ArmorStand)
                        && !(living instanceof Player p && (!p.isOnline() || !player.canSee(p)
                                || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getGameMode() == org.bukkit.GameMode.CREATIVE)))
                .sorted(java.util.Comparator.comparingDouble(e -> e.getLocation().distanceSquared(origin))).limit(fieldPlan[4]).toList();
        for (LivingEntity living : nearby) {
            if (isRemoved()) return;
            var gate1665 = BloodGate.Corruption_progress_gate2.observe(living.getWorld() != origin.getWorld());
            if (gate1665.probe == 2) gate1665 = gate1665.observe(GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
            if (gate1665.probe == 3) gate1665 = gate1665.observe(GeneralMethods.isRegionProtectedFromBuild(this, living.getBoundingBox().getCenter().toLocation(living.getWorld())));
            if (gate1665.accept()) continue;
            BendingPlayer profile = living instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
            var decision837 = BloodGate.Corruption_progress_decision1.observe(profile != null);
            if (decision837.probe == 2) decision837 = decision837.observe(profile.hasElement(SpiritElement.DARK));
            boolean dark = decision837.accept();
            var gate1666 = BloodGate.Corruption_progress_gate3.observe(dark);
            if (gate1666.probe == 2) gate1666 = gate1666.observe(DarkInputs.opponent(this, living));
            if (gate1666.accept()) continue;
            PotionEffectType effect = dark ? PotionEffectType.RESISTANCE : PotionEffectType.POISON;
            living.addPotionEffect(new PotionEffect(effect, effectDuration, effectPower));
        }
    }
	private void prepareSites() {
		int[] points = new int[256];
        int count = BloodRules.dark_sites(radius, config.getDouble(path + "VisualRadiusMultiplier", BloodTuning.Read_Corruption_VisualRadiusMultiplier),
                config.getInt(path + "MaxDisplays", BloodTuning.Read_Corruption_MaxDisplays), points);
        for (int i = 0; i < count; i++) sites.add(new Site(points[2 * i], points[2 * i + 1]));
	}

	private void growTile() {
        if (isRemoved()) return;
        int[] levels = new int[7];
        double[] shape = new double[3];
        int next = BloodRules.soulpatch_tile(cursor, sites.size(), occupied.size(), fieldPlan, levels, shape);
        if (next < 0) return;
        int index = cursor;
        cursor = next;
        Site site = sites.get(index);
        if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + site.x()) >> 4, (origin.getBlockZ() + site.z()) >> 4)) return;
		for (int probe = 1; probe <= levels[0]; probe++) {
            int offset = levels[probe];
			Block ground = origin.getBlock().getRelative(site.x(), offset, site.z());
			Block above = ground.getRelative(BlockFace.UP);
			if (ground.getY() < ground.getWorld().getMinHeight() || above.getY() >= ground.getWorld().getMaxHeight()) continue;
			var gate1667 = BloodGate.Corruption_growTile_gate1.observe(ground.getType().isSolid());
			if (gate1667.probe == 2) gate1667 = gate1667.observe(above.isPassable());
			if (gate1667.accept()) continue;
			Location center = above.getLocation().add(shape[0], 0, shape[0]);
			var gate1668 = BloodGate.Corruption_growTile_gate2.observe(occupied.contains(ground));
			if (gate1668.probe == 2) gate1668 = gate1668.observe(SpiritRelocation.allowed(this, center));
			if (gate1668.accept()) return;
			BlockDisplay display = DisplaySpawn.block(center, piece -> {
				piece.setPersistent(false);
				piece.setBlock(SpiritPalette.DARK.segment(cursor).createBlockData());
				piece.setBrightness(SpiritPalette.DARK.brightness);
				piece.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f((float) shape[1]), new Quaternionf()));
				piece.setInterpolationDuration(DisplayMotion.TICKS);
			});
			var gate1669 = BloodGate.Corruption_growTile_gate3.observe(isRemoved());
			if (gate1669.probe == 2) gate1669 = gate1669.observe(display.isValid());
			if (gate1669.probe == 3) gate1669 = gate1669.observe(occupied.size() >= fieldPlan[1]);
			if (gate1669.probe == 4) gate1669 = gate1669.observe(display.getWorld() != center.getWorld());
			if (gate1669.probe == 5) gate1669 = gate1669.observe(display.getLocation().distanceSquared(center) > shape[2]);
			if (gate1669.probe == 6) gate1669 = gate1669.observe(occupied.add(ground));
			if (gate1669.accept()) { display.remove(); return; }
			tiles.add(new Tile(ground, cursor, display));
			return;
		}
	}

	private double[] poses = new double[0];

    private void animateTiles(double fade) {
        if (tiles.isEmpty()) return;
        if (poses.length < 4 * cursor) poses = new double[4 * sites.size()];
        BloodRules.malice_tiles(age, cursor, fade, poses);
		for (var it = tiles.iterator(); it.hasNext();) {
			Tile tile = it.next();
			Block above = tile.ground().getRelative(BlockFace.UP);
			Location center = above.getLocation().add(.5, 0, .5);
			var gate1670 = BloodGate.Corruption_animateTiles_gate1.observe(tile.display().isValid());
			if (gate1670.probe == 2) gate1670 = gate1670.observe(tile.display().getWorld() != center.getWorld());
			if (gate1670.probe == 3) gate1670 = gate1670.observe(tile.display().getLocation().distanceSquared(center) > .01);
			if (gate1670.probe == 4) gate1670 = gate1670.observe(SpiritRelocation.allowed(this, center));
			// A protection or display removal hook can retire this field and clear tiles.
			if (closing) return;
			if (gate1670.probe == 5) gate1670 = gate1670.observe(tile.ground().getType().isSolid());
			if (gate1670.probe == 6) gate1670 = gate1670.observe(above.isPassable());
			if (gate1670.accept()) {
				tile.display().remove();
				if (closing) return;
				occupied.remove(tile.ground());
				it.remove();
				continue;
			}
			int offsetIndex = (tile.index() - 1) * 4;
            boolean shard = tile.index() % 3 == 0;
            float width = (float) poses[offsetIndex], height = (float) poses[offsetIndex + 1];
			Quaternionf rotation = new Quaternionf();
			if (shard) rotation.rotateY((float) poses[offsetIndex + 2]).rotateZ((float) (.12 * Math.sin(poses[offsetIndex + 3])));
			float lift = .1f + (height + (shard ? width * (float) Math.sin(.12) : 0)) / 2;
			if (!displayMotion.pose(tile.index(), tile.display(), center.add(0, lift, 0), width, height, width, rotation)) continue;
			Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -width / 2));
			offset.y += lift;
			DisplayMotion.transform(tile.display(), new Transformation(offset, rotation, new Vector3f(width, height, width), new Quaternionf()));
		}
	}

	private void summonDarkSpirits() {
		var decision838 = BloodGate.Corruption_summonDarkSpirits_decision1.observe(spidernumber >= spidertotal);
		if (decision838.probe == 2) decision838 = decision838.observe(BloodRules.demon_summon(rand.nextDouble(), config.getDouble(path + "SpawnChance", BloodTuning.Read_Corruption_SpawnChance), radius, spawnPlan));
		if (decision838.accept()) return;
        int x = rand.nextInt(spawnPlan[1]) - spawnPlan[0];
        int z = rand.nextInt(spawnPlan[1]) - spawnPlan[0];
        if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + x) >> 4, (origin.getBlockZ() + z) >> 4)) return;
        for (int dy = fieldPlan[2]; dy >= fieldPlan[3]; dy--) {
			Block ground = origin.getBlock().getRelative(x, dy, z);
			Block above = ground.getRelative(BlockFace.UP);
			if (ground.getY() < ground.getWorld().getMinHeight() || above.getY() >= ground.getWorld().getMaxHeight()) continue;
			var gate1671 = BloodGate.Corruption_summonDarkSpirits_gate1.observe(ground.getType().isSolid());
			if (gate1671.probe == 2) gate1671 = gate1671.observe(above.isPassable());
			if (gate1671.accept()) continue;
			Location at = above.getLocation().add(.5, 0, .5);
			if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return;
			Mob spider = SpiritSummons.spawn(this, at, org.bukkit.entity.CaveSpider.class, spawnPlan[2], this::canAttack, mob -> {});
			if (spider == null) return;
            darkSpirit = spider;
			entities.add(spider);
			spidernumber++;
			spider.setPersistent(false);
			spider.setCustomName(SpiritElement.DARK.getColor().toString() + ChatColor.BOLD + darkSpiritNames[rand.nextInt(darkSpiritNames.length)]);
			spider.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, spawnPlan[3], spawnPlan[4], false));
			spider.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, spawnPlan[3], spawnPlan[5], false));
			at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			Methods.spawnParticle(Particle.WITCH, at, 10, .2F, .2F, .2F, .2F);
			return;
		}
	}

	private boolean canAttack(LivingEntity victim) {
        Location at = victim.getLocation();
        var decision839 = BloodGate.Corruption_canAttack_decision1.observe(closing);
        if (decision839.probe == 2) decision839 = decision839.observe(at.getWorld() != origin.getWorld());
        if (decision839.probe == 3) decision839 = decision839.observe(player.getWorld() != origin.getWorld());
        if (decision839.probe == 4) decision839 = decision839.observe(BloodRules.malice_pursuit(at.getX() - origin.getX(), at.getY() - origin.getY(), at.getZ() - origin.getZ(), attackRadius, attackYRadius));
        if (decision839.probe == 5) decision839 = decision839.observe(SpiritSummons.canHunt(this, victim));
        if (decision839.probe == 6) decision839 = decision839.observe(DarkInputs.opponent(this, victim));
        if (decision839.accept()) return false;
		// Dark allegiance alone grants field resistance. The live DarkAlliance
		// passive, PvP and team gates in canHunt/opponent decide spider immunity.
		return true;
	}

	private void directSpiders() {
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) return;
		double horizontal = attackRadius;
		var targets = origin.getWorld().getNearbyEntities(origin, horizontal, attackYRadius, horizontal)
				.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).filter(this::canAttack).toList();
        double[] distances = new double[targets.size()];
        for (Entity entity : List.copyOf(entities)) {
            if (isRemoved()) return;
			Mob spider = (Mob) entity;
			Location at = spider.getLocation();
			if (!at.getWorld().equals(origin.getWorld())) { spider.setTarget(null); continue; }
			for (int i = 0; i < targets.size(); i++) {
                LivingEntity t = targets.get(i);
                distances[i] = t.getWorld() == at.getWorld() && t.isValid() && !t.isDead()
                        ? t.getLocation().distanceSquared(at) : -1;
            }
            int pick = BloodRules.demon_prey(distances);
            LivingEntity nearest = pick < 0 ? null : targets.get(pick);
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
		if (victim instanceof LivingEntity living) {
			var liveBranch542 = BloodGate.Corruption_strike_branch1.observe(player.isOnline());
			if (liveBranch542.probe == 2) liveBranch542 = liveBranch542.observe(player.isDead());
			if (liveBranch542.probe == 3) liveBranch542 = liveBranch542.observe(canAttack(living));
			if (liveBranch542.accept()) {
			com.projectsevenhavens.util.DamageHandler.damageEntity(living, player, damage, this);
		}
		}
	}
	@Override
	public void remove() {
        var gate1672 = BloodGate.Corruption_remove_gate1.observe(closing);
        if (gate1672.probe == 2) gate1672 = gate1672.observe(isRemoved());
        if (gate1672.accept()) return;
        closing = true;
        int[] steps = new int[4];
        int start = BloodRules.soulpatch_retire(releasedAt, releasedAt < 0 && isStarted(), steps);
        for (int i = start; i < steps.length; i++) {
            switch (steps[i]) {
                case 1 -> bPlayer.addCooldown(this);
                case 2 -> super.remove();
                case 3 -> {
                    for (Tile tile : tiles) {
                        tile.display().remove();
                        occupied.remove(tile.ground());
                    }
                    tiles.clear();
                }
                case 4 -> {
                    for (Entity entity : entities) {
                        Methods.spawnParticle(Particle.WITCH, entity.getLocation().add(0, 1, 0), 10, 0.2F, 0.2F, 0.2F, 0.2F);
                        Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 20, 0.2F, 0.2F, 0.2F);
                        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.5F);
                        SpiritSummons.release(entity);
                    }
                }
                default -> throw new IllegalStateException("Unknown field retirement step");
            }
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
