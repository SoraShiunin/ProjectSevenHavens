package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BloodGeometry;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class AirBlast extends AirAbility {

	private record Selection(Location location, long expires, int slot) {}
    private static final Map<Player, Selection> ORIGINS = new ConcurrentHashMap<>();
	public static final Material[] DOORS = Tag.WOODEN_DOORS.getValues().toArray(new Material[0]);
	public static final Material[] TDOORS = Tag.WOODEN_TRAPDOORS.getValues().toArray(new Material[0]);
	public static final Material[] BUTTONS = Tag.BUTTONS.getValues().toArray(new Material[0]);

	private boolean canFlickLevers;
	private boolean canOpenDoors;
	private boolean canPressButtons;
	private boolean canCoolLava;
	private boolean isFromOtherOrigin;
	private boolean showParticles;
	private int ticks;
	private int particles;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private double speedFactor;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.SELF_PUSH)
	private double pushFactor;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactorForOthers;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private Location location;
	private Location previous;
	private Location origin;
	private Vector direction;
	private AirBurst source;
	private Random random;
	private ArrayList<Block> affectedLevers;
	private ArrayList<Entity> affectedEntities;

	public AirBlast(final Player player) {
		super(player);
		var gate128 = BloodGate.AirBlast_AirBlast_gate1.observe(this.bPlayer == null);
		if (gate128.probe == 2) gate128 = gate128.observe(this.bPlayer.canBend(this));
		if (gate128.probe == 3) gate128 = gate128.observe(AirInput.gustLimitReached());
		if (gate128.accept()) {
			return;
		} else {
			var liveBranch15 = BloodGate.AirBlast_open_branch1.observe(loaded(player.getEyeLocation()));
			if (liveBranch15.probe == 2) liveBranch15 = liveBranch15.observe(player.getEyeLocation().getBlock().isLiquid());
			if (liveBranch15.accept()) {
			return;
		}
		}

		this.setFields();

		Selection selection = ORIGINS.remove(player);
        Location eye = GeneralMethods.getBendingEye(player);
		var liveBranch16 = BloodGate.AirBlast_open_branch2.observe(selection != null);
		if (liveBranch16.probe == 2) liveBranch16 = liveBranch16.observe(isSelectionValid(player, selection));
		if (liveBranch16.accept()) return;
		if (selection != null) {
            this.isFromOtherOrigin = true;
            this.origin = selection.location().clone();
            this.direction = aimed(player, this.range).toVector();
        } else {
            this.origin = eye;
            this.direction = eye.getDirection();
        }
        double[] aim = {direction.getX(), direction.getY(), direction.getZ()};
        boolean usable = BloodRules.trace_direction(selection != null, origin.getX(), origin.getY(), origin.getZ(), aim);
        direction.setX(aim[0]).setY(aim[1]).setZ(aim[2]);
        var gate129 = BloodGate.AirBlast_AirBlast_gate2.observe(usable);
        if (gate129.probe == 2) gate129 = gate129.observe(RegionProtection.isRegionProtected(player, this.origin, getName()));
        if (gate129.accept()) return;
        boolean finite = BloodRules.gale_direction(0, 0, 0, direction.getX(), direction.getY(), direction.getZ(), aim);
        direction.setX(aim[0]).setY(aim[1]).setZ(aim[2]);
        if (!finite) return;
		this.location = this.origin.clone();
		this.start();
		var effectGate14 = BloodGate.AirBlast_AirBlast_effect1.observe(isStarted());
		if (effectGate14.probe == 2) effectGate14 = effectGate14.observe(isRemoved());
		if (effectGate14.accept()) this.bPlayer.addCooldown(this);
	}

	public AirBlast(final Player player, final Location location, final Vector direction, final double modifiedPushFactor, final AirBurst burst) {
		super(player);
		var gate130 = BloodGate.AirBlast_AirBlast_gate3.observe(loaded(player.getEyeLocation()));
		if (gate130.probe == 2) gate130 = gate130.observe(player.getEyeLocation().getBlock().isLiquid());
		if (gate130.probe == 3) gate130 = gate130.observe(loaded(location));
		if (gate130.probe == 4) gate130 = gate130.observe(location.getBlock().isLiquid());
		if (gate130.accept()) {
			return;
		}
		this.source = burst;
		this.origin = location.clone();
		this.direction = direction.clone();
		this.location = location.clone();

		this.setFields();

		double[] powers = {pushFactor, pushFactorForOthers, 0};
		boolean avatar = bPlayer.isAvatarState();
		boolean pay = BloodRules.trace_child(avatar, burst != null,
				avatar ? getConfig().getDouble("Abilities.Avatar.AvatarState.Air.AirBlast.Push.Self") : 0,
				avatar ? getConfig().getDouble("Abilities.Avatar.AvatarState.Air.AirBlast.Push.Entities") : 0,
				modifiedPushFactor, powers);
		pushFactor = powers[0];
		pushFactorForOthers = powers[1];
		canOpenDoors = canPressButtons = canFlickLevers = powers[2] != 0;
		start(pay);
	}

	private void setFields() {
		this.particles = getConfig().getInt("Abilities.Air.AirBlast.Particles");
		this.cooldown = getConfig().getLong("Abilities.Air.AirBlast.Cooldown");
		this.speed = getConfig().getDouble("Abilities.Air.AirBlast.Speed");
        double[] limits = {getConfig().getDouble("Abilities.Air.AirBlast.Range"), getConfig().getDouble("Abilities.Air.AirBlast.Radius"), speed};
        BloodRules.gale_profile(false, 1, limits);
        range = limits[0];
        radius = limits[1];
        this.damage = getConfig().getDouble("Abilities.Air.AirBlast.Damage", BloodTuning.Read_Air_AirBlast_Damage);
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirBlast.Push.Self");
		this.pushFactorForOthers = getConfig().getDouble("Abilities.Air.AirBlast.Push.Entities");
		this.canFlickLevers = getConfig().getBoolean("Abilities.Air.AirBlast.CanFlickLevers");
		this.canOpenDoors = getConfig().getBoolean("Abilities.Air.AirBlast.CanOpenDoors");
		this.canPressButtons = getConfig().getBoolean("Abilities.Air.AirBlast.CanPressButtons");
		this.canCoolLava = getConfig().getBoolean("Abilities.Air.AirBlast.CanCoolLava");

		this.isFromOtherOrigin = false;
		this.showParticles = true;
		this.random = new Random();
		this.affectedLevers = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();
	}

	private static boolean isSelectionValid(Player player, Selection selection) {
        Location origin = selection.location();
        BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        long now = getCurrentTick();
        var decision77 = BloodGate.AirBlast_isSelectionValid_decision1.observe(selection.expires() >= now);
        if (decision77.probe == 2) decision77 = decision77.observe(bender != null);
        if (decision77.probe == 3) decision77 = decision77.observe(player.isOnline());
        if (decision77.probe == 4) decision77 = decision77.observe(player.isDead());
        if (decision77.probe == 5) decision77 = decision77.observe(BloodRules.trace_selection(now, selection.expires(), selection.slot(), player.getInventory().getHeldItemSlot()));
        if (decision77.probe == 6) decision77 = decision77.observe("AirBlast".equalsIgnoreCase(bender.getAbilities().get(selection.slot())));
        if (decision77.probe == 7) decision77 = decision77.observe(loaded(origin));
        if (decision77.probe == 8) decision77 = decision77.observe(origin.getWorld() == player.getWorld());
        if (decision77.probe == 9) decision77 = decision77.observe(origin.getBlock().isLiquid());
        if (decision77.probe == 10) decision77 = decision77.observe(origin.getBlock().isPassable());
        if (decision77.probe == 11) decision77 = decision77.observe(BloodRules.gale_selection(false, getCurrentTick(), selection.expires(), origin.distanceSquared(player.getEyeLocation()), getSelectRange()));
        if (decision77.probe == 12) decision77 = decision77.observe(bender.canBendIgnoreCooldowns(getAbility("AirBlast")));
        if (decision77.probe == 13) decision77 = decision77.observe(RegionProtection.isRegionProtected(player, origin, "AirBlast"));
        return decision77.accept();
    }

    static Location aimed(Player player, double range) {
        return AirMovementRoute.aimGust(player, "AirBlast", range);
    }

    boolean independent() {
        var policy = BloodGate.AirBlast_independent;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> source == null;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

	static void selectionChanged(Player player, int slot, boolean rebinding) {
		var origin = ORIGINS.get(player);
		var effectGate15 = BloodGate.AirBlast_selectionChanged_effect1.observe(origin != null);
		if (effectGate15.probe == 2) effectGate15 = effectGate15.observe(BloodRules.gale_cancel(false, origin.slot(), slot, rebinding));
		if (effectGate15.accept()) ORIGINS.remove(player, origin);
	}

	static void forgetOrigin(Player player) {
        ORIGINS.remove(player);
    }

	static boolean hasOrigin(Player player) {
		Selection selected = ORIGINS.get(player);
		if (selected == null) return false;
		long now = getCurrentTick();
		return BloodRules.trace_selection(now, selected.expires(), selected.slot(),
				selected.expires() >= now ? player.getInventory().getHeldItemSlot() : -1)
				&& selected.location().getWorld() == player.getWorld();
	}

    public static void progressOrigins() {
        for (var entry : ORIGINS.entrySet()) {
            if (isSelectionValid(entry.getKey(), entry.getValue())) {
                playAirbendingParticles(entry.getValue().location(), getSelectParticles(), .275F, .275F, .275F);
            } else {
                ORIGINS.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    public static void setOrigin(final Player player) {
		var gate131 = BloodGate.AirBlast_setOrigin_gate1.observe(loaded(player.getEyeLocation()));
		if (gate131.probe == 2) gate131 = gate131.observe(player.getEyeLocation().getBlock().isLiquid());
		if (gate131.accept()) return;
        Location location = aimed(player, getSelectRange());
        var gate132 = BloodGate.AirBlast_setOrigin_gate2.observe(loaded(location));
        if (gate132.probe == 2) gate132 = gate132.observe(location.getBlock().isLiquid());
        if (gate132.probe == 3) gate132 = gate132.observe(location.getBlock().isPassable());
        if (gate132.probe == 4) gate132 = gate132.observe(RegionProtection.isRegionProtected(player, location, "AirBlast"));
        if (gate132.accept()) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var ability = getAbility(AirBlast.class);
		var gate133 = BloodGate.AirBlast_setOrigin_gate3.observe(profile == null);
		if (gate133.probe == 2) gate133 = gate133.observe(ability == null);
		if (gate133.probe == 3) gate133 = gate133.observe(profile.canBend(ability));
		if (gate133.accept()) return;
		int slot = player.getInventory().getHeldItemSlot() + 1;
		Selection previous = ORIGINS.get(player);
		long expires = BloodRules.gust_expiry(getCurrentTick(), previous == null ? 0 : previous.expires(),
                previous != null && previous.slot() == slot);
        ORIGINS.put(player, new Selection(location, expires, slot));
    }

	private static boolean loaded(Location at) {
		return AirMovementRoute.loaded(at);
	}

    private boolean clearLoadedPath(Vector path) {
        double[] pathPoints = new double[16 * 3 + 1];
        int sample = 1;
        int total;
        do {
            total = BloodRules.finalfunnel_clearance(path.getX(), path.getY(), path.getZ(), sample, pathPoints);
            if (total == 0) return true;
            for (int i = 0; i + 2 < pathPoints.length && sample <= total; i += 3, sample++) {
                if (!loaded(location.clone().add(pathPoints[i], pathPoints[i+1], pathPoints[i+2]))) return false;
            }
        } while (sample <= total);
        return this.location.getWorld().rayTraceBlocks(this.location, path, pathPoints[pathPoints.length - 1],
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private void advanceLocation() {
		if (this.showParticles) {
			playAirbendingParticles(this.location, this.particles, 0.275F, 0.275F, 0.275F);
		}
		if (this.random.nextInt(4) == 0) {
			playAirbendingSound(this.location);
		}

		double[] path = new double[40 * 3 + 1];
        int samples = 0, consumed = 0;
        while (samples == 0 || consumed < samples) {
            double dx = direction.getX(), dy = direction.getY(), dz = direction.getZ(), pace = speedFactor;
            samples = BloodRules.finalfunnel_head(location.getX(), location.getY(), location.getZ(),
                    dx, dy, dz, pace, samples, consumed, path);
            for (int k = 0; k + 2 < path.length && consumed < samples; k += 3) {
                Location next = this.location.clone();
                next.setX(path[k]);
                next.setY(path[k+1]);
                next.setZ(path[k+2]);
                var decision78 = BloodGate.AirBlast_advanceLocation_decision1.observe(loaded(next));
                if (decision78.probe == 2) decision78 = decision78.observe(AirMovementRoute.clearGustCorner(this.location, next));
                if (decision78.probe == 3) decision78 = decision78.observe(AirShield.blocksAttack(this, this.location, next));
                if (decision78.probe == 4) decision78 = decision78.observe(BloodRules.trace_distance(next.distanceSquared(this.origin), range, false));
                if (decision78.accept()) {
                    this.remove();
                    return;
                }
                // A moving water cell itself can be the contact. Stop the gust there even without a match.
                Block cell = next.getBlock();
                var decision79 = BloodGate.AirBlast_advanceLocation_decision2.observe(cell.getType() == Material.WATER);
                if (decision79.probe == 2) decision79 = decision79.observe(independent());
                boolean water = decision79.accept();
                if (water) {
                    if (RegionProtection.isRegionProtected(this, next)) { remove(); return; }
                } else {
                    var liveBranch17 = BloodGate.AirBlast_advanceLocation_branch1.observe(checkLocation(cell));
                    if (liveBranch17.probe == 2) liveBranch17 = liveBranch17.observe(isRemoved());
                    if (liveBranch17.accept()) return;
                }
                double stride = path[path.length - 1];
                if (Double.compare(speedFactor, pace) != 0) {
                    double[] updated = new double[1];
                    BloodRules.finalfunnel_head(0, 0, 0, 0, 0, 0, speedFactor, samples, consumed, updated);
                    stride = updated[0];
                }
                if (next.getWorld().rayTraceBlocks(this.location, this.direction, stride,
                        org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
                var gate134 = BloodGate.AirBlast_advanceLocation_gate1.observe(independent());
                if (gate134.probe == 2) gate134 = gate134.observe(TeamContact.sample(this, next));
                if (gate134.probe == 3) gate134 = gate134.observe(water);
                if (gate134.probe == 4) gate134 = gate134.observe(reactAt(next, direction));
                if (gate134.accept()) { remove(); return; }
                this.location = next;
                consumed++;
                // Contact hooks can change a head, speed or direction mid-tick.
                var liveBranch18 = BloodGate.AirBlast_advanceLocation_branch2.observe(consumed < samples);
                if (liveBranch18.probe == 2) liveBranch18 = liveBranch18.observe(BloodRules.trace_resume(next.getX(), next.getY(), next.getZ(), pace,
                        dx, dy, dz, path[k], path[k+1], path[k+2], speedFactor,
                        direction.getX(), direction.getY(), direction.getZ()));
                if (liveBranch18.accept()) break;
            }
        }
    }

    public boolean checkLocation(Block block) {
		if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
			this.remove();
			return false;
		}

        boolean liquid = block.isLiquid();
        int action = BloodRules.gale_blast_cell(liquid, liquid && block.getType() == Material.LAVA,
                canCoolLava, !liquid && affectedLevers.contains(block));
        switch (action) {
            case GALE_OP_COOL -> {
                if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
                else {
                    var liveBranch19 = BloodGate.AirBlast_checkLocation_branch1.observe(block.getBlockData() instanceof Levelled);
                    if (liveBranch19.probe == 2) liveBranch19 = liveBranch19.observe(AirMechanisms.mayBreak(this, block));
                    if (liveBranch19.accept())
                    AirMechanisms.harden(this, block, coolingMillis());
                }
            }
            case GALE_OP_PASS -> { return true; }
            case GALE_OP_PROCESS -> {
                boolean processed = processBlock(block.getLocation());
                var decision80 = BloodGate.AirBlast_checkLocation_decision1.observe(processed);
                if (decision80.probe == 2) decision80 = decision80.observe(FireAbility.isFire(block.getType()));
                boolean fire = decision80.accept();
                var decision81 = BloodGate.AirBlast_checkLocation_decision2.observe(processed);
                if (decision81.probe == 2) decision81 = decision81.observe(block.isPassable());
                boolean passable = decision81.accept();
                if (BloodRules.trace_passable(processed, fire, !processed && !fire && block.getType().isAir(),
                        passable, processed && !passable && affectedLevers.contains(block))) return true;
            }
        }
        remove();
        return false;
    }

    private long coolingMillis() {
        return BloodRules.gale_cooling(getConfig().getInt("Abilities.Air.AirBlast.CoolingTicks", BloodTuning.Read_Air_AirBlast_CoolingTicks));
    }

	private void affect(final Entity entity) {
		if (entity instanceof Player) {
			if (Commands.invincible.contains(((Player) entity).getName())) {
				return;
			}
		}
			
		final Player caster = this.player;
		final Location struckAt = entity.getLocation();
		final boolean isUser = entity.getUniqueId().equals(caster.getUniqueId());
		var gate135 = BloodGate.AirBlast_affect_gate1.observe(isUser);
		if (gate135.probe == 2) gate135 = gate135.observe(isFromOtherOrigin);
		if (gate135.accept()) return;
        boolean sameWorld = location.getWorld().equals(origin.getWorld());
        double knockback = BloodRules.gale_force(false, isUser, isFromOtherOrigin, pushFactor, pushFactorForOthers,
                sameWorld, sameWorld ? location.distance(origin) : 0, range, entity.isOnGround() && source == null,
                direction.lengthSquared());
        var gate136 = BloodGate.AirBlast_affect_gate2.observe(knockback == 0);
        if (gate136.probe == 2) gate136 = gate136.observe(permitsPushContact(caster, entity, struckAt));
        if (gate136.accept()) return;
        Vector momentum = entity.getVelocity();
        double[] impulse = {direction.getX(), direction.getY(), direction.getZ()};
        int plan = BloodRules.gale_motion(false, entity instanceof LivingEntity, isUser, source != null, damage,
                affectedEntities.size(), momentum.getX(), momentum.getY(), momentum.getZ(), knockback, impulse);
        Vector push = new Vector(impulse[0], impulse[1], impulse[2]);
        // Native damage can impart its own knockback. Apply and track the gust last.
        var liveBranch20 = BloodGate.AirBlast_affect_branch1.observe((plan & GALE_OP_DAMAGE) != 0);
        if (liveBranch20.probe == 2) liveBranch20 = liveBranch20.observe(affectedEntities.contains(entity));
        if (liveBranch20.accept()) {
            if ((plan & 16) != 0) DamageHandler.damageEntity(entity, damage, source);
            else DamageHandler.damageEntity(entity, damage, this);
			this.affectedEntities.add(entity);
			if (!permitsPushContact(caster, entity, struckAt)) return;
		}

		final boolean moved = (entity instanceof LivingEntity || AirMovementRoute.loose(this, entity, push))
				&& GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
						affected == entity && permitsPushRoute(caster, affected, struckAt, actual));
		if (!permitsPushContact(caster, entity, struckAt)) return;
		if (moved && (plan & GALE_OP_TRACK) != 0 && entity instanceof LivingEntity victim) AirWallImpact.track(this, victim, victim.getVelocity(), 0);
		var gate137 = BloodGate.AirBlast_affect_gate3.observe((plan & GALE_OP_EXTINGUISH) != 0);
		if (gate137.probe == 2) gate137 = gate137.observe(entity.getFireTicks() > 0);
		if (gate137.accept()) {
			entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
			entity.setFireTicks(0);
		}
		breakBreathbendingHold(entity);
	}

	private boolean permitsPushContact(final Player caster, final Entity target, final Location struckAt) {
		final var world = struckAt.getWorld();
		var decision82 = BloodGate.AirBlast_permitsPushContact_decision1.observe(isRemoved());
		if (decision82.probe == 2) decision82 = decision82.observe(location == null);
		if (decision82.probe == 3) decision82 = decision82.observe(caster != player);
		if (decision82.probe == 4) decision82 = decision82.observe(caster.isOnline());
		if (decision82.probe == 5) decision82 = decision82.observe(caster.isDead());
		if (decision82.probe == 6) decision82 = decision82.observe(caster.getWorld() != world);
		if (decision82.probe == 7) decision82 = decision82.observe(location.getWorld() != world);
		if (decision82.probe == 8) decision82 = decision82.observe(target.getWorld() != world);
		if (decision82.probe == 9) decision82 = decision82.observe(target.isValid());
		if (decision82.probe == 10) decision82 = decision82.observe(target.isDead());
		if (decision82.probe == 11) decision82 = decision82.observe(BloodRules.trace_push_contact(target.getLocation().distanceSquared(struckAt), false));
		if (decision82.probe == 12) decision82 = decision82.observe(loaded(struckAt));
		if (decision82.probe == 13) decision82 = decision82.observe(world.getWorldBorder().isInside(struckAt));
		if (decision82.probe == 14) decision82 = decision82.observe(GeneralMethods.isRegionProtectedFromBuild(this, struckAt));
		if (decision82.accept()) return false;
		return !target.hasMetadata("BendingImmunity")
				&& (!(target instanceof LivingEntity living) || AirWallImpact.allowed(this, living));
	}

	private boolean permitsPushRoute(final Player caster, final Entity target, final Location struckAt, final Vector impulse) {
		var policy = BloodGate.AirBlast_permitsPushRoute;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> permitsPushContact(caster, target, struckAt);
		        case 2 -> AirMovementRoute.permitsImpulse(this, target, impulse);
		        case 3 -> target instanceof LivingEntity;
		        case 4 -> AirMovementRoute.loose(this, target, impulse);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean scanFire(final double contactRadius) {
		final var world = location.getWorld();
        int bx = location.getBlockX(), by = location.getBlockY(), bz = location.getBlockZ();
		int[] points = BloodGeometry.sphere(location, contactRadius, true);
		int i = 0;
		while (i < points.length) {
			final int x = points[i], y = points[i + 1], z = points[i + 2];
			i += 3;
			final double cx = location.getX(), cy = location.getY(), cz = location.getZ();
			if (!scanFireCell(new Location(world, x + .5, y + .5, z + .5))) return false;
			var gate138 = BloodGate.AirBlast_scanFire_gate1.observe(location.getX() == cx);
			if (gate138.probe == 2) gate138 = gate138.observe(location.getY() == cy);
			if (gate138.probe == 3) gate138 = gate138.observe(location.getZ() == cz);
			if (gate138.accept()) continue;

			// A protection or extinguish hook redirected the gust. Recompute the original
			// cube in Blood and resume strictly after this cell in x/y/z order.
            int[] grid = new int[4];
            BloodRules.gale_grid(bx, by, bz, contactRadius, grid);
            points = BloodGeometry.sphere(location, contactRadius, true, grid[0], grid[1], grid[2], grid[3], grid[3], grid[3]);
            i = BloodRules.gale_resume(points, x, y, z);
		}
		return true;
	}

	private boolean scanFireCell(final Location cell) {
		if (!loaded(cell)) return true;
		var liveBranch21 = BloodGate.AirBlast_scanFireCell_branch1.observe(FireAbility.isFire(cell.getBlock().getType()));
		if (liveBranch21.probe == 2) liveBranch21 = liveBranch21.observe(RegionProtection.isRegionProtected(this, cell));
		if (liveBranch21.probe == 3) liveBranch21 = liveBranch21.observe(clearLoadedPath(cell.toVector().subtract(this.location.toVector())));
		if (liveBranch21.accept()) processBlock(cell);
		var decision83 = BloodGate.AirBlast_scanFireCell_decision1.observe(isRemoved());
		if (decision83.probe == 2) decision83 = decision83.observe(location != null);
		if (decision83.probe == 3) decision83 = decision83.observe(location.getWorld() == cell.getWorld());
		return decision83.accept();
	}

	@Override
	public void progress() {
		var gate139 = BloodGate.AirBlast_progress_gate1.observe(this.player.isDead());
		if (gate139.probe == 2) gate139 = gate139.observe(this.player.isOnline());
		if (gate139.probe == 3) gate139 = gate139.observe(this.player.getWorld() != this.location.getWorld());
		if (gate139.probe == 4) gate139 = gate139.observe(loaded(this.location));
		if (gate139.accept()) {
			this.remove();
			return;
		} else {
			var liveBranch22 = BloodGate.AirBlast_progress_branch1.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.location));
			if (liveBranch22.probe == 2) liveBranch22 = liveBranch22.observe(AirShield.blocksAttack(this, this.location));
			if (liveBranch22.accept()) {
			this.remove();
			return;
		}
		}

		double[] profile = new double[2];
        int[] limits = new int[3];
        int phase = BloodRules.gale_tick(false, true, ticks, speed, radius, profile, limits);
        ticks = limits[1];
        speedFactor = profile[0];
        if (phase == GALE_OP_REMOVE) { remove(); return; }
        final double contactRadius = profile[1];
        if (!scanFire(contactRadius)) return;
        boolean same = location.getWorld().equals(origin.getWorld());
        if (!BloodRules.gale_span(false, same, same ? location.distanceSquared(origin) : 0, range)) {
            remove();
            return;
        }

		int visited = 0;
		for (final Entity entity : AirMovementRoute.gustTargets(player, previous, location, contactRadius)) {
			if (++visited > limits[0]) break;
			if (!entity.isValid()) continue;
			boolean livingTarget = entity instanceof LivingEntity;
			boolean item = entity instanceof org.bukkit.entity.Item;
			boolean falling = entity instanceof org.bukkit.entity.FallingBlock;
			var decision84 = BloodGate.AirBlast_progress_decision1.observe(livingTarget);
			if (decision84.probe == 2) decision84 = decision84.observe(item);
			if (decision84.probe == 3) decision84 = decision84.observe(falling);
			if (decision84.probe == 4) decision84 = decision84.observe(entity.hasMetadata("BendingImmunity"));
			boolean immune = decision84.accept();
			boolean caster = entity == player;
			if (!BloodRules.trace_target(livingTarget, item, falling, immune, caster, isFromOtherOrigin,
					caster && !immune && isFromOtherOrigin ? entity.getLocation().distanceSquared(location) : 0,
					contactRadius)) continue;
			var gate140 = BloodGate.AirBlast_progress_gate2.observe(GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
			if (gate140.probe == 2) gate140 = gate140.observe(entity instanceof Player);
			if (gate140.probe == 3) gate140 = gate140.observe(Commands.invincible.contains(((Player) entity).getName()));
			if (gate140.accept()) {
				continue;
			}
			if (entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
			final Location feet = entity.getLocation();
			double[] delta = new double[3];
			BloodRules.gale_contact(false, false, contactRadius, location.getX(), location.getY(), location.getZ(),
					feet.getX(), feet.getY(), feet.getZ(), delta);
			Vector path = new Vector(delta[0], delta[1], delta[2]);
			if (!AirMovementRoute.clear(this, this.location, path, .01)) continue;
			this.affect(entity);
			var gate141 = BloodGate.AirBlast_progress_gate3.observe(isRemoved());
			if (gate141.probe == 2) gate141 = gate141.observe(player.getWorld() != this.location.getWorld());
			if (gate141.accept()) return;
		}

		previous = location;
		this.advanceLocation();
		return;
	}

	/**
	 * Process all blocks that should be modified for the selected location
	 * @param location The location of the block
	 * @return False if the ability should be removed
	 */
	private boolean processBlock(Location location) {
		Block testblock = location.getBlock();
		if (GeneralMethods.isRegionProtectedFromBuild(this, location)) {
			return false;
		}
		boolean fire = FireAbility.isFire(testblock.getType());
		int action = BloodRules.trace_mechanism(fire, !fire && affectedLevers.contains(testblock));
		if (action == TRACE_OP_SKIP) return false;
		if (action == TRACE_OP_EXTINGUISH) {
			if (!AirMechanisms.extinguish(this, testblock)) return false;
			testblock.getWorld().playEffect(testblock.getLocation(), Effect.EXTINGUISH, 0);
			return true;
		}

		AirMechanisms.activate(this, testblock, affectedLevers, canOpenDoors, canFlickLevers, canPressButtons);
		Material type = testblock.getType();
		if (BloodRules.trace_light(type.toString().contains("CANDLE"), type.toString().contains("CAMPFIRE"),
				type == Material.REDSTONE_WALL_TORCH)) {
			if (testblock.getBlockData() instanceof Lightable lightable) {
				if (lightable.isLit()) {
					lightable.setLit(false);
					testblock.setBlockData(lightable);
					testblock.getWorld().playEffect(testblock.getLocation(), Effect.EXTINGUISH, 0);
				}
			}
		}
		return true;
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAirBlastsAroundPoint(final Location location, final double radius) {
		if (location == null || !location.isWorldLoaded()) return false;
		boolean removed = false;
		for (final AirBlast airBlast : getAbilities(AirBlast.class)) {
			final Location airBlastlocation = airBlast.location;
			if (!airBlast.isRemoved() && airBlastlocation != null && airBlastlocation.isWorldLoaded()
					&& location.getWorld() == airBlastlocation.getWorld()
					&& BloodRules.trace_distance(location.distanceSquared(airBlastlocation), radius, true)) {
				airBlast.remove();
				removed = true;
			}
		}
		return removed;
	}

	@Override
	public String getName() {
		return "AirBlast";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirBlast.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirBlast.isHarmlessAbility;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getPushFactorForOthers() {
		return this.pushFactorForOthers;
	}

	public void setPushFactorForOthers(final double pushFactorForOthers) {
		this.pushFactorForOthers = pushFactorForOthers;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public boolean isCanFlickLevers() {
		return this.canFlickLevers;
	}

	public void setCanFlickLevers(final boolean canFlickLevers) {
		this.canFlickLevers = canFlickLevers;
	}

	public boolean isCanOpenDoors() {
		return this.canOpenDoors;
	}

	public void setCanOpenDoors(final boolean canOpenDoors) {
		this.canOpenDoors = canOpenDoors;
	}

	public boolean isCanPressButtons() {
		return this.canPressButtons;
	}

	public void setCanPressButtons(final boolean canPressButtons) {
		this.canPressButtons = canPressButtons;
	}

	public boolean isCanCoolLava() {
		return this.canCoolLava;
	}

	public void setCanCoolLava(final boolean canCoolLava) {
		this.canCoolLava = canCoolLava;
	}

	@Override public boolean allowsSelfContact() { return isFromOtherOrigin; }

	public boolean isFromOtherOrigin() {
		return this.isFromOtherOrigin;
	}

	public void setFromOtherOrigin(final boolean isFromOtherOrigin) {
		this.isFromOtherOrigin = isFromOtherOrigin;
	}

	public boolean isShowParticles() {
		return this.showParticles;
	}

	public void setShowParticles(final boolean showParticles) {
		this.showParticles = showParticles;
	}

	public AirBurst getSource() {
		return this.source;
	}

	public void setSource(final AirBurst source) {
		this.source = source;
	}

	public ArrayList<Block> getAffectedLevers() {
		return this.affectedLevers;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public void setLocation(final Location location) {
		this.location = location;
		previous = null;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public int getParticles() {
		return this.particles;
	}

	public void setParticles(final int particles) {
		this.particles = particles;
	}

	public static int getSelectParticles() {
		return getConfig().getInt("Abilities.Air.AirBlast.SelectParticles");
	}

	public static double getSelectRange() {
		return BloodRules.trace_select_range(getConfig().getDouble("Abilities.Air.AirBlast.SelectRange"));
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.AIR_SHOT;
    }
}
