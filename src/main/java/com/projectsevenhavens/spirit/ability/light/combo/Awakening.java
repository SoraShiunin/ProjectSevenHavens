package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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

		var gate1916 = BloodGate.Awakening_Awakening_gate1.observe(bPlayer == null);
		if (gate1916.probe == 2) gate1916 = gate1916.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate1916.probe == 3) gate1916 = gate1916.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (gate1916.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = BloodRules.healers_radius(config.getDouble(path + "Radius", BloodTuning.Read_Awakening_Radius), true);
        if (!Double.isFinite(radius)) return;
		duration = config.getLong(path + "Duration");
		healAmount = config.getDouble(path + "HealAmount");
		damage = config.getDouble(path + "Damage");

        int interval = config.getInt(path + "AttackInterval", BloodTuning.Read_Awakening_AttackInterval);
        attackInterval = interval;
		enableParticles = config.getBoolean(path + "EnableParticles");
		
		origin = player.getLocation();
		
        if (!SpiritFieldTargets.begin(this)) return;
        bPlayer.addCooldown(this);
        var gate1917 = BloodGate.Awakening_Awakening_gate2.observe(closing);
        if (gate1917.probe == 2) gate1917 = gate1917.observe(isRemoved());
        if (gate1917.accept()) return;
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
		return com.projectsevenhavens.util.BloodCatalog.Awakening.isSneakAbility;
	}

	@Override
	public void progress() {
		var gate1918 = BloodGate.Awakening_progress_gate1.observe(player.isOnline());
		if (gate1918.probe == 2) gate1918 = gate1918.observe(player.isDead());
		if (gate1918.probe == 3) gate1918 = gate1918.observe(player.getWorld().equals(origin.getWorld()));
		if (gate1918.probe == 4) gate1918 = gate1918.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1918.probe == 5) gate1918 = gate1918.observe(SpiritFieldTargets.allowed(this, origin));
		if (gate1918.accept()) {
			remove();
			return;
		}
        schedule = BloodRules.healers_awaken(getRunningTicks(), duration, enableParticles, radius, attackInterval,
                plantSample, nextShot, frame, cells, work);
        if (schedule < 0) releaseSpirits();
        else awakenSpirits();
        var gate1919 = BloodGate.Awakening_progress_gate2.observe(closing);
        if (gate1919.probe == 2) gate1919 = gate1919.observe(isRemoved());
        if (gate1919.accept()) return;
        tickBeams();
        var effectGate357 = BloodGate.Awakening_progress_effect1.observe(closed);
        if (effectGate357.probe == 2) effectGate357 = effectGate357.observe(beams.isEmpty());
        if (effectGate357.accept()) remove();
    }

    private int plantSample, summonAttempts;
    private long nextShot;
    private final double[] frame = new double[13];
    private final int[] work = new int[5];
    private final int[] cells = new int[48];
    private final long[] shot = new long[3];
    private int schedule;

    private void awakenSpirits() {
        int count = BloodRules.soulpatch_garden(schedule, work, frame, cells, garden);
        for (int step = 0; step < count; step++) {
            switch (garden[step]) {
                case 1 -> changeBlocks();
                case 2 -> summonLightSpirit();
                case 6 -> { if (closing) return; }
                case 3 -> {
                    double spread = frame[0];
                    Methods.spawnParticle(Particle.END_ROD, origin.clone().add(0, .5, 0), 2, spread, spread, spread, 0);
                }
                case 4 -> {
                    for (var entity : java.util.List.copyOf(entities)) {
                        if (closing) return;
                        var gate1920 = BloodGate.Awakening_awakenSpirits_gate1.observe(entity.isValid());
                        if (gate1920.probe == 2) gate1920 = gate1920.observe(entity.isDead());
                        if (gate1920.probe == 3) gate1920 = gate1920.observe(entity.getWorld() == origin.getWorld());
                        if (gate1920.probe == 4) gate1920 = gate1920.observe(SpiritFieldTargets.allowed(this, entity.getLocation()));
                        if (gate1920.accept()) continue;
                        entities.remove(entity);
                        entity.remove();
                    }
                }
                case 5 -> { if (attack()) nextShot = shot[1]; }
            }
        }
    }

    // Work and cancellation steps, followed by sixteen four-word sample rows.
    private final int[] garden = new int[72];

    private void changeBlocks() {
        int count = (int) frame[3], capacity = (int) frame[4];
        for (int n = 0; !closing && n < count && tempBlocks.size() < capacity; n++) {
            plantSample++;
            int row = 8+4*n;
            if (garden[row] == 0) continue;
            int x = garden[row+1], y = garden[row+2], z = garden[row+3];
            if (!origin.getWorld().isChunkLoaded((origin.getBlockX() + x) >> 4, (origin.getBlockZ() + z) >> 4)) continue;
            Block block = origin.getBlock().getRelative(x, y, z);
            var effectGate358 = BloodGate.Awakening_changeBlocks_effect1.observe(plantAllowed(block));
            if (effectGate358.probe == 2) effectGate358 = effectGate358.observe(java.util.Arrays.asList(plants).contains(block.getType()));
            if (effectGate358.accept()) clearPlant(block);
        }
    }

    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight();
    }

    private boolean plantAllowed(Block block) {
        if (!loaded(block)) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        var gate1921 = BloodGate.Awakening_plantAllowed_gate1.observe(TempBlock.isTempBlock(block));
        if (gate1921.probe == 2) gate1921 = gate1921.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
        if (gate1921.accept()) return false;
        Location eye = origin.clone().add(0, frame[8], 0);
        Vector delta = center.toVector().subtract(eye.toVector());
        if (delta.lengthSquared() < frame[9]) return true;
        var hit = eye.getWorld().rayTraceBlocks(eye, delta, delta.length(), org.bukkit.FluidCollisionMode.NEVER, true);
        var decision916 = BloodGate.Awakening_plantAllowed_decision1.observe(hit == null);
        if (decision916.probe == 2) decision916 = decision916.observe(block.equals(hit.getHitBlock()));
        return decision916.accept();
    }

    private void clearPlant(Block block) {
        var gate1922 = BloodGate.Awakening_clearPlant_gate1.observe(closing);
        if (gate1922.probe == 2) gate1922 = gate1922.observe(TempBlock.isTempBlock(block));
        if (gate1922.probe == 3) gate1922 = gate1922.observe(tempBlocks.size() >= (int) frame[4]);
        if (gate1922.accept()) return;
        var data = block.getBlockData();
        var part = data instanceof org.bukkit.block.data.Bisected halves ? halves : null;
        int[] steps = new int[7];
        int count = BloodRules.soulpatch_hide(part != null, part != null && part.getHalf() == org.bukkit.block.data.Bisected.Half.TOP,
                tempBlocks.size(), frame, enableParticles, steps);
        Block other = null;
        TempBlock first = null, second = null;
        for (int step = 0; step < count; step++) {
            switch (steps[step]) {
                case 1, 2 -> {
                    other = block.getRelative(steps[step] == 1 ? BlockFace.DOWN : BlockFace.UP);
                    if (!plantAllowed(other) || other.getType() != block.getType()
                            || !(other.getBlockData() instanceof org.bukkit.block.data.Bisected otherPart)
                            || otherPart.getHalf() == part.getHalf()) return;
                }
                case 3 -> first = new TempBlock(block, Material.AIR);
                case 4 -> {
                    var gate1923 = BloodGate.Awakening_clearPlant_gate2.observe(closing);
                    if (gate1923.probe == 2) gate1923 = gate1923.observe(TempBlock.get(block) != first);
                    if (gate1923.probe == 3) gate1923 = gate1923.observe(TempBlock.isTempBlock(other));
                    if (gate1923.accept()) {
                        if (TempBlock.get(block) == first) first.revertBlock();
                        return;
                    }
                    second = new TempBlock(other, Material.AIR);
                }
                case 5 -> {
                    var gate1924 = BloodGate.Awakening_clearPlant_gate3.observe(closing);
                    if (gate1924.probe == 2) gate1924 = gate1924.observe(TempBlock.get(other) != second);
                    if (gate1924.probe == 3) gate1924 = gate1924.observe(TempBlock.get(block) != first);
                    if (gate1924.accept()) {
                        if (TempBlock.get(other) == second) second.revertBlock();
                        if (TempBlock.get(block) == first) first.revertBlock();
                        return;
                    }
                    first.addAttachedBlock(second);
                }
                case 6 -> {
                    if (second == null) {
                        if (TempBlock.get(block) != first) return;
                        if (closing) { first.revertBlock(); return; }
                    }
                    tempBlocks.add(first);
                    if (second != null) tempBlocks.add(second);
                }
                case 7 -> Methods.displaySpellInstantParticle(block.getLocation().add(0, .5, 0), 3, .2F, .2F, .2F, .2F);
                default -> throw new IllegalStateException("Unknown plant operation");
            }
        }
    }
    private static final EntityType[] SPIRIT_FORMS = {EntityType.ALLAY, EntityType.FOX, EntityType.RABBIT,
            EntityType.FROG, EntityType.SHEEP, EntityType.PARROT};

    private static Location summonPosition(Location origin, double radius, int attempt) {
        double[] point = new double[4];
        BloodRules.healers_spiral(attempt, radius, point);
        return origin.clone().add(Math.cos(point[0]) * point[1] * point[2], point[3],
                Math.sin(point[0]) * point[1] * point[2]);
    }

    private void summonLightSpirit() {
        int form = BloodRules.healers_form(config.getInt(path + "MaxSummons", BloodTuning.Read_Awakening_MaxSummons),
                entities.size(), summonAttempts);
        if (form < 0) return;
        int attempt = summonAttempts++;
        Location at = summonPosition(origin, radius, attempt);
        Location start = origin.clone().add(0, 1, 0);
        Vector delta = at.toVector().subtract(start.toVector());
        if (!SpiritFieldTargets.allowed(this, at)) return;
        Block foot = at.getBlock();
        Block head = at.clone().add(0, frame[10], 0).getBlock();
        var gate1925 = BloodGate.Awakening_summonLightSpirit_gate1.observe(loaded(start.getBlock()));
        if (gate1925.probe == 2) gate1925 = gate1925.observe(loaded(foot));
        if (gate1925.probe == 3) gate1925 = gate1925.observe(loaded(head));
        if (gate1925.probe == 4) gate1925 = gate1925.observe(foot.isPassable());
        if (gate1925.probe == 5) gate1925 = gate1925.observe(foot.isLiquid());
        if (gate1925.probe == 6) gate1925 = gate1925.observe(head.isPassable());
        if (gate1925.probe == 7) gate1925 = gate1925.observe(head.isLiquid());
        if (gate1925.probe == 8) gate1925 = gate1925.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        if (gate1925.probe == 9) gate1925 = gate1925.observe(GeneralMethods.isRegionProtectedFromBuild(this, at.clone().add(0, frame[10], 0)));
        if (gate1925.probe == 10) gate1925 = gate1925.observe(AirMovementRoute.clear(this, start, delta, frame[11]));
        if (gate1925.accept()) return;
        var type = SPIRIT_FORMS[form].getEntityClass().asSubclass(org.bukkit.entity.Mob.class);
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
        var gate1926 = BloodGate.Awakening_summonLightSpirit_gate2.observe(spirit.isValid());
        if (gate1926.probe == 2) gate1926 = gate1926.observe(closing);
        if (gate1926.probe == 3) gate1926 = gate1926.observe(SpiritFieldTargets.allowed(this, at));
        if (gate1926.accept()) { spirit.remove(); return; }
        entities.add(spirit);
        if (enableParticles) Methods.spawnParticle(Particle.ENCHANT, at, 10, .2, .2, .2, .2);
        at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, .5f, 2f);
    }

    private record Beam(Location tip, Vector direction, double remaining, double[] flight, int samples) {
        Beam(Location tip, Vector direction, double remaining) {
            this(tip, direction, remaining, new double[33]);
        }
        private Beam(Location tip, Vector direction, double remaining, double[] flight) {
            this(tip, direction, remaining, flight, BloodRules.healers_beam(remaining,
                    direction.getX(), direction.getY(), direction.getZ(), flight));
        }

        Location point(int index) {
            int offset = 9 + index * 3;
            return tip.clone().add(flight[offset], flight[offset + 1], flight[offset + 2]);
        }
    }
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
            var decision917 = BloodGate.Awakening_dark_decision1.observe(profile != null);
            if (decision917.probe == 2) decision917 = decision917.observe(profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK));
            return decision917.accept();
        }
        return SpiritFieldTargets.monster(living);
    }

    private boolean attack() {
        int index = BloodRules.shadow_shooter(entities.size(), beams.size(), shooter, getRunningTicks(), (long) frame[2], shot);
        if (index < 0) return false;
        shooter = (int) shot[0];
        Entity spirit = entities.get(index);
        Location at = spirit.getLocation().add(0, frame[10], 0);
        if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
        Location eye = at.clone().add(0, frame[11], 0);
        double best = frame[5];
        Vector aim = null;
        double[] unit = new double[3];
        int checked = 0;
        for (Entity entity : at.getWorld().getNearbyEntities(at, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living)) continue;
            var liveBranch558 = BloodGate.Awakening_attack_branch1.observe(beamContact(living));
            if (liveBranch558.probe == 2) liveBranch558 = liveBranch558.observe(dark(living));
            if (liveBranch558.probe == 3) liveBranch558 = liveBranch558.observe(SpiritFieldTargets.hostile(this, living));
            if (liveBranch558.accept()) continue;
            if (++checked > shot[2]) break;
            Location position = center(living);
            Vector delta = position.toVector().subtract(at.toVector());
            double distance = BloodRules.halo_beam_aim(delta.getX(), delta.getY(), delta.getZ(), best, unit);
            var gate1927 = BloodGate.Awakening_attack_gate1.observe(distance < 0);
            if (gate1927.probe == 2) gate1927 = gate1927.observe(SpiritFieldTargets.allowed(this, position));
            if (gate1927.accept()) continue;
            Vector sight = position.toVector().subtract(eye.toVector());
            if (!AirMovementRoute.clear(this, eye, sight, frame[12])) continue;
            best = distance;
            aim = new Vector(unit[0], unit[1], unit[2]);
        }
        var gate1928 = BloodGate.Awakening_attack_gate2.observe(closing);
        if (gate1928.probe == 2) gate1928 = gate1928.observe(aim == null);
        if (gate1928.accept()) return false;
        beams.add(new Beam(at, aim, frame[6]));
        return true;
    }

    private boolean beamContact(Entity entity) {
        return entity instanceof LivingEntity && entity != player && entity.isValid() && !entity.isDead()
                && !entity.getScoreboardTags().contains("psh_awakening_spirit")
                && com.projectsevenhavens.spirit.ability.dark.Corruption.forSpider(entity) == null && !entities.contains(entity) && (!(entity instanceof Player target)
                || target.isOnline() && target.getGameMode() != GameMode.CREATIVE && target.getGameMode() != GameMode.SPECTATOR);
    }

    private boolean lightRecipient(Player target) {
        var gate1929 = BloodGate.Awakening_lightRecipient_gate1.observe(beamContact(target));
        if (gate1929.probe == 2) gate1929 = gate1929.observe(target.getWorld() != origin.getWorld());
        if (gate1929.probe == 3) gate1929 = gate1929.observe(target.hasMetadata("NPC"));
        if (gate1929.probe == 4) gate1929 = gate1929.observe(Commands.invincible.contains(target.getName()));
        if (gate1929.probe == 5) gate1929 = gate1929.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
        if (gate1929.accept()) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(target);
        var decision918 = BloodGate.Awakening_lightRecipient_decision1.observe(profile != null);
        if (decision918.probe == 2) decision918 = decision918.observe(profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.LIGHT));
        return decision918.accept();
    }

    private boolean intercepted(Beam beam, double distance) {
        int samples = beam.samples();
        for (int i = 1; i <= samples; i++) {
            Location point = beam.point(i);
            if (Shelter.blocksAttack(this, point)) return true;
        }
        return false;
    }

    private void tickBeams() {
        for (int i = beams.size() - 1; i >= 0; i--) {
            Beam beam = beams.get(i);
            double distance = beam.flight()[0];
            Location at = beam.tip();
            Location end = beam.point(0);
            double width = beam.flight()[30];
            var decision919 = BloodGate.Awakening_tickBeams_decision1.observe(SpiritFieldTargets.allowed(this, end));
            if (decision919.probe == 2) decision919 = decision919.observe(AirMovementRoute.clear(this, at, end.toVector().subtract(at.toVector()), width));
            if (decision919.probe == 3) decision919 = decision919.observe(AirShield.blocksAttack(this, at, end));
            if (decision919.probe == 4) decision919 = decision919.observe(intercepted(beam, distance));
            boolean blocked = decision919.accept();
            var hit = blocked ? null : at.getWorld().rayTrace(at, beam.direction(), distance,
                    org.bukkit.FluidCollisionMode.NEVER, true, width, this::beamContact);
            int stepAction = BloodRules.healers_flight(closing, blocked, hit != null, enableParticles, beam.flight());
            if (stepAction < 0) return;
            if (stepAction == 0) { beams.remove(i); continue; }
            if (stepAction == 1) {
                beams.remove(i);
                Location point = hit.getHitPosition().toLocation(at.getWorld());
                if (hit.getHitEntity() instanceof LivingEntity living) {
                    var liveBranch559 = BloodGate.Awakening_tickBeams_branch1.observe(SpiritFieldTargets.allowed(this, point));
                    if (liveBranch559.probe == 2) liveBranch559 = liveBranch559.observe(SpiritFieldTargets.allowed(this, living.getLocation()));
                    if (liveBranch559.probe == 3) liveBranch559 = liveBranch559.observe(SpiritFieldTargets.allowed(this, center(living)));
                    if (liveBranch559.accept()) impact(living);
                }
                var gate1930 = BloodGate.Awakening_tickBeams_gate1.observe(isRemoved());
                if (gate1930.probe == 2) gate1930 = gate1930.observe(closing);
                if (gate1930.accept()) return;
            } else {
                if (stepAction == 3) {
                    for (int step = 1; step <= beam.flight()[8]; step++) {
                        Location point = beam.point(step + (int) beam.flight()[31]);
                        double spread = beam.flight()[32];
                        Methods.spawnParticle(Particle.ENCHANTED_HIT, point, 1, spread, spread, spread, 0);
                    }
                }
                beams.set(i, new Beam(end, beam.direction(), beam.flight()[1]));
            }
        }
    }

    private void impact(LivingEntity living) {
        Player recipient = living instanceof Player p ? p : null;
        var gate1931 = BloodGate.Awakening_impact_gate1.observe(recipient != null);
        if (gate1931.probe == 2) gate1931 = gate1931.observe(recipient.hasMetadata("NPC"));
        if (gate1931.probe == 3) gate1931 = gate1931.observe(Commands.invincible.contains(recipient.getName()));
        if (gate1931.accept()) return;
        boolean light = recipient != null && lightRecipient(recipient);
        var gate1932 = BloodGate.Awakening_impact_gate2.observe(light);
        if (gate1932.probe == 2) gate1932 = gate1932.observe(recipient.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) == null);
        if (gate1932.accept()) return;
        int action = BloodRules.shadow_impact(light, !light && dark(living), healAmount, damage);
        if (action == 2) {
            var event = new org.bukkit.event.entity.EntityRegainHealthEvent(recipient, healAmount,
                    org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.CUSTOM);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) return;
            int[] checks = new int[5];
            int count = BloodRules.finalsymbiosis_recovery(event.getAmount(), checks);
            for (int i = 0; i < count; i++) {
                boolean proceed = switch (checks[i]) {
                    case BloodRules.FINALSYMBIOSIS_OP_CASTER -> !isRemoved() && player.isOnline()
                            && !player.isDead() && player.getWorld() == origin.getWorld();
                    case BloodRules.FINALSYMBIOSIS_OP_ORIGIN -> SpiritFieldTargets.allowed(this, origin);
                    case BloodRules.FINALSYMBIOSIS_OP_ALLY -> lightRecipient(recipient);
                    case BloodRules.FINALSYMBIOSIS_OP_CENTER -> SpiritFieldTargets.allowed(this, center(recipient));
                    case BloodRules.FINALSYMBIOSIS_OP_HEAL -> {
                        var liveMax = recipient.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                        if (liveMax != null) {
                            double health = BloodRules.shadow_regain(recipient.getHealth(), liveMax.getValue(), event.getAmount());
                            if (health >= 0) recipient.setHealth(health);
                        }
                        yield true;
                    }
                    default -> false;
                };
                if (!proceed) return;
            }
            return;
        }
        var liveBranch560 = BloodGate.Awakening_impact_branch1.observe(action == 3);
        if (liveBranch560.probe == 2) liveBranch560 = liveBranch560.observe(SpiritFieldTargets.hostile(this, living));
        if (liveBranch560.probe == 3) liveBranch560 = liveBranch560.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
        if (liveBranch560.probe == 4) liveBranch560 = liveBranch560.observe(closing);
        if (liveBranch560.probe == 5) liveBranch560 = liveBranch560.observe(enableParticles);
        if (liveBranch560.accept())
            com.projectsevenhavens.interaction.ExplosionDebris.burst(this, center(living),
                    com.projectsevenhavens.spirit.utilities.SpiritPalette.LIGHT.accent);
    }

    private void releaseSpirits() {
        if (closed) return;
        closed = true;
        for (Entity entity : java.util.List.copyOf(entities)) {
            var gate1933 = BloodGate.Awakening_releaseSpirits_gate1.observe(enableParticles);
            if (gate1933.probe == 2) gate1933 = gate1933.observe(entity.isValid());
            if (gate1933.probe == 3) gate1933 = gate1933.observe(entity.getWorld() == origin.getWorld());
            if (gate1933.probe == 4) gate1933 = gate1933.observe(SpiritFieldTargets.allowed(this, entity.getLocation()));
            if (gate1933.accept()) {
                Location at = entity.getLocation();
                Methods.displaySpellInstantParticle(at.clone().add(0, 1, 0), 6, .2F, .2F, .2F, 0);
                Methods.spawnParticle(Particle.ENCHANT, at, 10, .2, .2, .2, 0);
            }
            entity.remove();
        }
        entities.clear();
    }

    @Override public void remove() {
        var gate1934 = BloodGate.Awakening_remove_gate1.observe(closing);
        if (gate1934.probe == 2) gate1934 = gate1934.observe(isRemoved());
        if (gate1934.accept()) return;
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
	    return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
	            com.projectsevenhavens.util.BloodRules.ASTRAL_OP_AWAKENING);
	}

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Awakening_Enabled);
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
