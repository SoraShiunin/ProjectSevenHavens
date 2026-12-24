package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.apache.commons.lang3.tuple.Pair;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class Torrent extends WaterAbility {

	private static final double CLEANUP_RANGE = 50;
	private static final Map<TempBlock, Pair<Player, Integer>> FROZEN_BLOCKS = new ConcurrentHashMap<>();

	private boolean sourceSelected;
	private boolean settingUp;
	private boolean forming;
	private boolean formed;
	private boolean launch;
	private boolean launching;
	private boolean crosshairOnly;
	private boolean freeze;
    private boolean portable;
    private boolean returnableWater;
    private boolean supplied;
    private boolean recoverOnEnd;
    private long frozenAt;
    private final Set<Block> frozenOnce = new HashSet<>();
    private Location gatheringPoint;
	private WaterSourceVolume.Selection selected;
	private int ownerSlot;
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();

	int ownerSlot() {
		return ownerSlot;
	}

	boolean followsSlot() {
		return reservesInput() && !launch && !launching;
	}
	private boolean revert;
	private int layer;
	@Attribute("FreezeRadius")
	private int maxLayer;
	private int maxHits;
	private int hits = 1;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long chargeTimeout;
	private long revertTime;
	private double startAngle;
	private double angle;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute("Successive" + Attribute.DAMAGE) @DayNightFactor
	private double successiveDamage;
	@Attribute("Deflect" + Attribute.DAMAGE) @DayNightFactor
	private double deflectDamage;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	private Block sourceBlock;
	private TempBlock source;
	private Location location;
	private ArrayList<TempBlock> blocks;
	private ArrayList<TempBlock> launchedBlocks;
	// Physical samples and displayed cells are different quantities. Several samples can occupy
	// the same cell in a bend, and a clipped arc still carries its entire path into the throw.
	private final ArrayList<Location> stream = new ArrayList<>(11);
	private ArrayList<Entity> hurtEntities;
    private record TorrentHit(long time, int count) {}
    private final Map<java.util.UUID, TorrentHit> trainHits = new HashMap<>();

	public Torrent(final Player player) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		this.layer = 0;
		this.startAngle = 0;
		this.maxLayer = Math.clamp(getConfig().getInt("Abilities.Water.Torrent.MaxLayer"), 1, 6);
		this.knockback = getConfig().getDouble("Abilities.Water.Torrent.Knockback");
		this.angle = getConfig().getDouble("Abilities.Water.Torrent.Angle");
		this.radius = getConfig().getDouble("Abilities.Water.Torrent.Radius");
		this.knockup = getConfig().getDouble("Abilities.Water.Torrent.Knockup");
		this.interval = getConfig().getLong("Abilities.Water.Torrent.Interval");
		this.damage = getConfig().getDouble("Abilities.Water.Torrent.InitialDamage");
		this.successiveDamage = getConfig().getDouble("Abilities.Water.Torrent.SuccessiveDamage");
		this.maxHits = getConfig().getInt("Abilities.Water.Torrent.MaxHits");
		this.deflectDamage = getConfig().getDouble("Abilities.Water.Torrent.DeflectDamage");
		this.range = getConfig().getDouble("Abilities.Water.Torrent.Range");
		this.selectRange = getConfig().getDouble("Abilities.Water.Torrent.SelectRange");
		this.cooldown = getConfig().getLong("Abilities.Water.Torrent.Cooldown");
		this.chargeTimeout = getConfig().getLong("Abilities.Water.Torrent.ChargeTimeout");
		this.revert = getConfig().getBoolean("Abilities.Water.Torrent.Revert");
		this.revertTime = getConfig().getLong("Abilities.Water.Torrent.RevertTime");
		this.blocks = new ArrayList<>();
		this.launchedBlocks = new ArrayList<>();
		this.hurtEntities = new ArrayList<>();
        final Torrent oldTorrent = getAbilities(player, Torrent.class).stream().filter(cast -> cast.frozenAt == 0).findFirst().orElse(null);
		if (oldTorrent != null) {
			if (!oldTorrent.sourceSelected) {
				if (oldTorrent.formed || oldTorrent.launching) {
                    oldTorrent.use();
                    this.bPlayer.addCooldown("Torrent", oldTorrent.cooldown);
                }
				return;
			} else {
				oldTorrent.remove();
			}
		}

		if (this.bPlayer.isOnCooldown("Torrent")) {
			return;
		}


		this.time = System.currentTimeMillis();
		this.recalculateAttributes(); // Recalculate attributes to account for night factor
		this.sourceBlock = WaterSourceVolume.followUp(this,
				BlockSource.getWaterSourceBlock(player, selectRange, ClickType.LEFT_CLICK, true, true, bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
        if (sourceBlock != null && !WaterSourceVolume.hasRecovered(this)) {
            if (!WaterSourceVolume.canSelect(this, sourceBlock, WaterSourceVolume.RING_UNITS)) return;
			selected = WaterSourceVolume.Selection.capture(sourceBlock);
			gatheringPoint = sourceBlock.getLocation().add(.5, .92, .5);
        } else if (WaterSourceVolume.selectPortable(this)) {
            sourceBlock = null;
            portable = true;
            gatheringPoint = GeneralMethods.pointAhead(player, 1);
        } else {
            WaterSourceVolume.explainPlantAccess(this, selectRange);
            return;
        }
        sourceSelected = true;
        start(false);
    }

    private boolean sourceAvailable() {
		if (supplied) return true;
        if (portable) return WaterSourceVolume.available(this);
        return sourceBlock != null && sourceBlock.getWorld().equals(player.getWorld())
                && sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4)
				&& selected != null && selected.matches(sourceBlock)
                && sourceBlock.getLocation().distanceSquared(player.getLocation()) <= selectRange * selectRange
                && (settingUp ? isSource(player, sourceBlock) && CastChecks.permitted(this, sourceBlock.getLocation())
                    : WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS));
    }

    private boolean startRing(Location entry) {
        if (isRemoved() || !sourceAvailable()) { remove(); return false; }
        supplied = portable
                ? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
                : WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS,
                    () -> bPlayer.canBend(this) && CastChecks.permitted(this, entry) && CastChecks.active(this)
                        && player.isSneaking() && player.getInventory().getHeldItemSlot() + 1 == ownerSlot
                        && Stamina.spend(this, false));
        if (!supplied || isRemoved()) { remove(); return false; }
        returnableWater = portable;
        settingUp = false;
        forming = true;
        return true;
    }

    private void gather() {
        Location eye = player.getEyeLocation();
        double bearing = Math.atan2(sourceBlock.getZ() + .5 - eye.getZ(), sourceBlock.getX() + .5 - eye.getX());
        Location entry = eye.add(radius * Math.cos(bearing), 0, radius * Math.sin(bearing));
        if (gatheringPoint.distanceSquared(entry) > range * range) { remove(); return; }
        switch (WaterIntake.step(this, sourceBlock, entry)) {
            case BLOCKED -> remove();
            case MOVING -> location = gatheringPoint = WaterIntake.head(this);
            case ARRIVED -> {
                if (!startRing(entry)) return;
                // Keep the arrival cell visible even while the paid patch finishes drying.
                location = gatheringPoint = entry;
                startAngle = Math.toDegrees(bearing);
                stream.add(entry);
                displayStream(blocks);
            }
        }
    }

    private void growFreeze() {
        if (layer >= maxLayer) return;
        int radius = ++layer;
        for (Block block : ImpactIce.nearestFirst(location, radius)) {
            // Each radius revisits the interior. Never replace ice already drawn from this freeze.
            if (frozenOnce.contains(block) || !loaded(block.getLocation()) || block.getType() == Material.ICE
                    || TempBlock.isTempBlock(block) || !block.isPassable()
                    || block.getState() instanceof org.bukkit.block.TileState
                    || block.getLocation().add(.5, .5, .5).distanceSquared(player.getLocation()) < 2.25
                    || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) continue;
            Location center = block.getLocation().add(.5, .5, .5);
            if (!center.getWorld().getNearbyEntities(center, .5, .5, .5,
                    entity -> entity instanceof LivingEntity).isEmpty()) continue;
            TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
                .surface(ElementalPart.ICE, Torrent::thaw);
            if (!ice.isExposed()) {
                WaterSourceVolume.releaseLayer(ice);
                continue;
            }
            frozenOnce.add(block);
            FROZEN_BLOCKS.put(ice, Pair.of(player, getId()));
            ice.setRevertTask(() -> FROZEN_BLOCKS.remove(ice));
            // Count every successful placement for the entire cast, even if it has since thawed.
            if (frozenOnce.size() >= WaterSourceVolume.RING_UNITS) {
                layer = maxLayer;
                break;
            }
        }
    }

    private boolean detachFreeze(Location impact) {
        var phase = getAbility("PhaseChange");
        if (phase == null || !bPlayer.canBendIgnoreBindsCooldowns(phase)) return false;
		launchedBlocks.forEach(WaterSourceVolume::releaseLayer);
        launchedBlocks.clear();
        clearRing();
        launching = false;
        location = impact;
		frozenAt = getRunningTicks() + 1L;
        growFreeze();
        playIcebendingSound(impact);
        return true;
    }

    boolean reservesInput() {
        return !isRemoved() && frozenAt == 0;
    }

    static void release(Player player) {
        for (Torrent cast : java.util.List.copyOf(getAbilities(player, Torrent.class))) {
			if (!cast.reservesInput() || cast.sourceSelected) continue;
			if (cast.launch || cast.launching || cast.settingUp) cast.remove();
			else cast.releaseArc();
        }
    }

    private void releaseArc() {
        if (formed && !launch && bPlayer.canBendIgnoreCooldowns(this) && location != null
                && location.getWorld() == player.getWorld() && !isRemoved()
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation())) {
            formed = false;
            // Transfer before firing child start hooks. A nested parent removal cannot also return this draw.
            boolean handoff = returnableWater;
            returnableWater = false;
            TorrentWave wave = new TorrentWave(player, player.getEyeLocation(), radius, handoff);
            if (!wave.isStarted() && !isRemoved()) returnableWater = handoff;
        }
        remove();
    }

    @Override
    public boolean consumesSustainedStamina() {
        return launching && frozenAt == 0;
    }

    @Override
    public void progress() {
        if (frozenAt != 0) {
            if (location.getWorld() != player.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)
					|| revert && (getRunningTicks() + 1L - frozenAt) * 50L >= Math.max(50, revertTime)) {
                remove();
                return;
            }
			if (layer < maxLayer && cadence.due(getRunningTicks(), 50, WaterPace.ATTACK)) growFreeze();
            FROZEN_BLOCKS.entrySet().stream().filter(entry -> entry.getValue().getRight() == getId()
                    && GeneralMethods.isRegionProtectedFromBuild(this, entry.getKey().getLocation()))
                    .map(Map.Entry::getKey).toList().forEach(Torrent::thaw);
            if (layer == maxLayer && FROZEN_BLOCKS.values().stream().noneMatch(entry -> entry.getRight() == getId())) remove();
            return;
        }
		if (gatheringPoint == null || gatheringPoint.getWorld() != player.getWorld()
				|| !(launch || launching ? bPlayer.canBendIgnoreBindsCooldowns(this) : bPlayer.canBendIgnoreCooldowns(this))) {
			this.remove();
			return;
		}

		if (this.chargeTimeout > 0 && getRunningTicks() >= Math.max(1L, Math.round(this.chargeTimeout / 50.0))) {
			this.remove();
			return;
		}

		// The intake advances in server ticks. Ring growth and bottle travel keep their own cadence.
		if ((settingUp && !portable) || cadence.due(getRunningTicks(), interval, launch || launching ? WaterPace.ATTACK : WaterPace.UTILITY)) {
			this.time = System.currentTimeMillis();

			if (sourceSelected) {
                if (!sourceAvailable() || !bPlayer.getBoundAbilityName().equalsIgnoreCase(getName())) { remove(); return; }
                if (!player.isSneaking()) {
                    if (sourceBlock != null) playFocusWaterEffect(player, selected);
                    return;
                }
                sourceSelected = false;
                settingUp = true;
                location = gatheringPoint;
            }

            if (settingUp) {
                if (!player.isSneaking() || !sourceAvailable() || gatheringPoint.getWorld() != player.getWorld()) {
                    remove();
                    return;
                }
                if (!portable) { gather(); return; }
                Location eye = GeneralMethods.getBendingEye(player);
                double angle = eye.getDirection().angle(new Vector(1, 0, 0));
                Location setup = eye.clone().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
                if (gatheringPoint.distanceSquared(setup) > range * range) { remove(); return; }
                Location target = setup.clone();
                if (gatheringPoint.getBlockY() != setup.getBlockY()) target.setX(gatheringPoint.getX());
                if (gatheringPoint.getBlockY() != setup.getBlockY()) target.setZ(gatheringPoint.getZ());
                Vector step = target.toVector().subtract(gatheringPoint.toVector());
                if (step.lengthSquared() > 1) step.normalize();
                Location next = gatheringPoint.clone().add(step);
                int samples = Math.max(1, (int) Math.ceil(step.length() / .1));
                for (int i = 0; i <= samples; i++) {
                    Location point = gatheringPoint.clone().add(step.clone().multiply((double) i / samples));
					if (!loaded(point) || GeneralMethods.isRegionProtectedFromBuild(this, point) || !point.getBlock().isPassable()) {
                        remove();
                        return;
                    }
                }
                gatheringPoint = next;
                location = next;
                next.getWorld().spawnParticle(Particle.SPLASH, next, 4, .16, .16, .16, 0);
                if (next.distanceSquared(setup) <= 1) startRing(next);
				return;
			}

            if (this.forming && !this.player.isSneaking()) {
				this.location = this.player.getEyeLocation().add(this.radius, 0, 0);
				this.remove();
				return;
			}

			if (this.forming || (this.formed && !this.launch)) {
				if ((new Random()).nextInt(4) == 0) {
					playWaterbendingSound(this.location);
				}
				for (double theta = this.startAngle; theta < this.angle + this.startAngle; theta += 20) {
					final Location loc = this.player.getEyeLocation();
					final double phi = Math.toRadians(theta);
					final double dx = Math.cos(phi) * this.radius;
					final double dy = 0;
					final double dz = Math.sin(phi) * this.radius;
					loc.add(dx, dy, dz);
					if (loaded(loc) && isWater(loc.getBlock()) && GeneralMethods.isAdjacentToThreeOrMoreSources(loc.getBlock())) {
						loc.getWorld().spawnParticle(Particle.BUBBLE, loc.getBlock().getLocation().clone().add(.5, .5, .5), 5, Math.random(), Math.random(), Math.random(), 0, null, true);
					}
					loc.subtract(dx, dy, dz);
				}
				if (this.angle < 220) {
					this.angle = Math.min(220, this.angle + 20);
				}
				// The same update that fills the ring makes its punch/release actions ready.
				if (this.angle >= 220) {
					this.forming = false;
					this.formed = true;
				}

				this.formRing();
				if (this.blocks.isEmpty()) {
					this.remove();
					return;
				}

			}

			if (this.formed && !this.player.isSneaking() && !this.launch) {
				this.releaseArc();
				return;
			}

			if (this.launch && this.formed) {
				if (!beginThrow()) { remove(); return; }
			}
			if (this.launching && (!player.isSneaking() || !advanceThrow())) remove();
		}
	}

	private boolean beginThrow() {
		// Transfer the last visible frame. Rebuilding the ring here used to truncate everything
		// after the first solid cell, even when the rest of the ring had already formed.
		if (stream.isEmpty() || blocks.isEmpty()) return false;
		for (Location point : stream) {
			if (!loaded(point)) continue;
			TempBlock layer = TempBlock.get(point.getBlock());
			if (layer == null || !blocks.contains(layer) || !layer.isExposed()) continue;
			boolean blocked = GeneralMethods.isRegionProtectedFromBuild(this, point);
			if (isRemoved()) return false;
			if (blocked || !loaded(point) || !layer.isExposed()) continue;
			location = point.clone();
			launchedBlocks.addAll(blocks);
			blocks.clear();
			launching = true;
			launch = formed = false;
			if (crosshairOnly) {
				// Keep the entire cue inside the visible, permitted head cell.
				Location center = layer.getBlock().getLocation().add(.5, .5, .5);
				Vector step = GeneralMethods.getBendingEye(player).getDirection().multiply(.2);
				for (int i = -2; i <= 2; i++)
					center.getWorld().spawnParticle(Particle.BUBBLE, center.clone().add(step.clone().multiply(i)), 2, .02, .02, .02, 0);
			}
			return true;
		}
		return false;
	}

	private Location throwAim() {
		if (crosshairOnly) return crosshairAim();
		Location eye = GeneralMethods.getBendingEye(player);
		if (!BlockSource.loaded(eye)) return null;
		Vector look = eye.getDirection();
		double reach = Math.min(range, 128);
		double closest = reach * reach;
		LivingEntity target = null;
		for (Entity candidate : GeneralMethods.getEntitiesAroundPoint(this, eye, reach)) {
			if (!(candidate instanceof LivingEntity living) || living == player || hurtEntities.contains(living)) continue;
			Vector delta = living.getBoundingBox().getCenter().subtract(eye.toVector());
			double distance = delta.lengthSquared();
			if (distance > closest || delta.dot(look) <= 0 || delta.crossProduct(look).lengthSquared() >= 2.25
					|| !opponent(living) || !player.hasLineOfSight(living)) continue;
			target = living;
			closest = distance;
		}
		return target != null ? target.getLocation() : crosshairAim();
	}

	private Location crosshairAim() {
		return BlockSource.projectileBlockAim(player, range,
				layer -> layer.getBlock().getType() == Material.WATER && launchedBlocks.contains(layer));
	}

	private boolean advanceThrow() {
		if (stream.isEmpty() || !loaded(location) || !Double.isFinite(range) || range <= 0) return false;
		Location aim = throwAim();
		if (isRemoved() || aim == null || aim.getWorld() != location.getWorld()) return false;
		Vector step = aim.toVector().subtract(location.toVector());
		if (step.lengthSquared() > 0) step.normalize();
		Location next = location.clone().add(step);
		if (!loaded(next) || GeneralMethods.isRegionProtectedFromBuild(this, next)
				|| AirShield.blocksAttack(this, location, next) || isRemoved()) return false;
		boolean impact = location.distanceSquared(player.getLocation()) >= range * range
				|| location.distanceSquared(aim) <= 1 || !WaterSpout.clearTravelPath(location, step, .1);
		if (!impact && reactAt(next, step)) { remove(); return false; }
		if (impact && freeze && detachFreeze(location)) return true;
		if (isRemoved()) return false;
		if (!impact) {
			// Move exactly once. Crossing a previous sample needs no second lease or extra step.
			location = next;
			stream.addFirst(next.clone());
		}
		stream.removeLast();
		if (stream.isEmpty()) {
			recoverOnEnd = supplied;
			return false;
		}
		if (!displayStream(launchedBlocks)) return false;
		if (getRunningTicks() % 12 == 0) playWaterbendingSound(location);
		var touched = new java.util.HashSet<java.util.UUID>();
		for (int i = 0; i < stream.size(); i++) {
			Location point = stream.get(i);
			if (!loaded(point)) continue;
			TempBlock segment = TempBlock.get(point.getBlock());
			if (segment == null || !launchedBlocks.contains(segment) || !segment.isExposed()) continue;
			if (supplied && segment.getAbility().orElse(null) == this) TeamContact.sample(this, point);
			Vector direction = i == 0 ? step : stream.get(i - 1).toVector().subtract(point.toVector());
			if (direction.lengthSquared() > 0) direction.normalize();
			for (Entity entity : point.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(segment.getBlock()), GeneralMethods.getLivingEntityFilter())) {
				if (!(entity instanceof LivingEntity living) || touched.contains(entity.getUniqueId())
						|| living.getWorld() != point.getWorld()
						|| !opponent(living) || !WaterSpout.clearTravelPath(point, living.getBoundingBox().getCenter().subtract(point.toVector()), .1)) continue;
				touched.add(entity.getUniqueId());
				affect(entity, direction.clone());
				if (isRemoved()) return false;
			}
		}
		return true;
	}

	/** Reuse the exact visible leases and skip blocked samples individually. Never borrow another cast's trail. */
	private boolean displayStream(ArrayList<TempBlock> visible) {
		Map<Block, TempBlock> previous = new HashMap<>();
		for (TempBlock layer : visible) previous.put(layer.getBlock(), layer);
		var frame = new java.util.LinkedHashMap<Block, TempBlock>();
		for (Location point : stream) {
			if (!loaded(point)) continue;
			Block cell = point.getBlock();
			if (frame.containsKey(cell)) continue;
			boolean protectedCell = GeneralMethods.isRegionProtectedFromBuild(this, point);
			if (isRemoved()) return false;
			if (protectedCell || !loaded(point)) continue;
			TempBlock installed = previous.get(cell);
			if (installed != null) {
				if (installed.isExposed() && cell.getType() == Material.WATER) {
					previous.remove(cell);
					frame.put(cell, installed);
				}
				continue;
			}
			if (!contactWater(cell)) continue;
			if (TempBlock.isTempBlock(cell) || TempBlock.hasRecoveryRecord(cell) || !cell.isPassable()
					|| cell.getType() == Material.LAVA || cell.getState() instanceof org.bukkit.block.TileState) continue;
			TempBlock water = new TempBlock(cell, Material.WATER.createBlockData(), this).setBendableSource(false);
			if (isRemoved() || !water.isExposed()) {
				WaterSourceVolume.releaseLayer(water);
				if (isRemoved()) return false;
				continue;
			}
			// Register immediately so removal during the next protection callback also cleans up this cell.
			visible.add(water);
			frame.put(cell, water);
		}
		visible.clear();
		visible.addAll(frame.values());
		previous.values().forEach(WaterSourceVolume::releaseLayer);
		return !isRemoved() && !visible.isEmpty();
	}

	private boolean loaded(Location point) {
		var world = point.getWorld();
		return world == player.getWorld() && point.getBlockY() >= world.getMinHeight()
				&& point.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private boolean opponent(LivingEntity victim) {
		if (isRemoved() || victim == player || !victim.isValid() || victim.isDead() || victim.isInvulnerable()
				|| victim instanceof org.bukkit.entity.ArmorStand || victim.hasMetadata("BendingImmunity")
				|| BendingBoardManager.isTeammate(player, victim)
				|| !loaded(victim.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())) return false;
        if (!(victim instanceof Player target)) return true;
		return target.isOnline() && player.canSee(target) && target.getGameMode() != org.bukkit.GameMode.CREATIVE
				&& target.getGameMode() != org.bukkit.GameMode.SPECTATOR && player.getWorld().getPVP() && !Commands.invincible.contains(target.getName());
    }

    private void formRing() {
		this.startAngle = (this.startAngle + 30) % 360;
		Location eye = player.getEyeLocation();
		stream.clear();
		for (double offset = 0; offset < Math.min(220, angle); offset += 20) {
			double phi = Math.toRadians(startAngle + offset);
			stream.add(eye.clone().add(Math.cos(phi) * radius, 0, Math.sin(phi) * radius));
		}
		if (!displayStream(blocks)) return;
		var affected = new java.util.HashSet<java.util.UUID>();
		var entities = GeneralMethods.getEntitiesAroundPoint(this, eye, radius + 2);
		for (Location point : stream) {
			if (!loaded(point)) continue;
			TempBlock layer = TempBlock.get(point.getBlock());
			if (layer == null || !blocks.contains(layer) || !layer.isExposed()) continue;
			if (formed && supplied && layer.getAbility().orElse(null) == this) TeamContact.sample(this, point);
			for (Entity entity : entities) {
				if (!(entity instanceof LivingEntity living) || entity.getWorld() != point.getWorld()
						|| affected.contains(entity.getUniqueId()) || !entity.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(layer.getBlock()))
						|| !WaterSpout.clearTravelPath(point, living.getBoundingBox().getCenter().subtract(point.toVector()), .1)) continue;
				affected.add(entity.getUniqueId());
				deflect(entity);
				if (isRemoved()) return;
			}
		}
	}

	private void clearRing() {
		stream.clear();
		for (final TempBlock block : this.blocks) {
			WaterSourceVolume.releaseLayer(block);
		}
		this.blocks.clear();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		this.clearRing();
		for (final TempBlock block : this.launchedBlocks) {
			WaterSourceVolume.releaseLayer(block);
		}

		this.launchedBlocks.clear();
		if (this.source != null) {
			this.source.revertBlock();
		}

		if (frozenAt != 0) {
            FROZEN_BLOCKS.entrySet().stream().filter(entry -> entry.getValue().getRight() == getId())
                    .map(Map.Entry::getKey).toList().forEach(Torrent::thaw);
        }
        if (recoverOnEnd) returnWater(location);
    }

    private void returnWater(final Location location) {
        if (!returnableWater || location == null || !location.getWorld().equals(player.getWorld())
                || GeneralMethods.isRegionProtectedFromBuild(this, location)) return;
        if (WaterReturn.canRefill(player)) {
            returnableWater = false;
            new WaterReturn(player, location.getBlock());
        } else {
            WaterSourceVolume.recover(this, () -> {
                if (!returnableWater) return false;
                returnableWater = false;
                return true;
            });
        }
    }

    public static void create(final Player player) {
        if (!hasAbility(player, Torrent.class) && WaterReturn.hasPortableWater(player)) new Torrent(player);
    }

    private void use() {
		if (launching || launch) {
			if (bPlayer.canIcebend()) freeze = true;
		} else {
			crosshairOnly = player.getCurrentInput().isBackward();
			launch = true;
		}
	}

	private void deflect(final Entity entity) {
		if (!(entity instanceof LivingEntity living) || !opponent(living)) return;
		if (!DamageHandler.damageEntityConfirmed(living, this.deflectDamage, this) || !opponent(living)) return;

		var delta = living.getLocation().toVector().subtract(this.player.getLocation().toVector()).setY(0);
		if (delta.lengthSquared() > 1e-8) {
			double angle = Math.toRadians(50);
			double x = delta.getX(), z = delta.getZ();
			Vector push = new Vector(x * Math.cos(angle) - z * Math.sin(angle), 0,
					x * Math.sin(angle) + z * Math.cos(angle)).normalize().multiply(this.knockback);
			Vector motion = living.getVelocity();
			motion.setX(push.getX());
			motion.setZ(push.getZ());
			if (moveTarget(living, motion)) living.setFallDistance(0);
		}
		AirAbility.breakBreathbendingHold(living);
	}

	private boolean moveTarget(LivingEntity victim, Vector motion) {
		return GeneralMethods.trySetVelocity(this, victim, motion, (target, actual) ->
				target == victim && opponent(victim) && Double.isFinite(actual.lengthSquared())
				&& loaded(victim.getLocation().add(actual))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation().add(actual)));
	}

	private void affect(final Entity entity, final Vector direction) {
		if (entity.getEntityId() == this.player.getEntityId()) {
			return;
		}
		if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || (entity instanceof Player && Commands.invincible.contains(((Player) entity).getName()))) {
			return;
		}
		if (direction.getY() > this.knockup) {
			direction.setY(this.knockup);
		}
		if (!(entity instanceof LivingEntity living) || !opponent(living)) return;
		if (!this.freeze) {
			moveTarget(living, direction.multiply(this.knockback));
			if (!opponent(living)) return;
		}
        long now = getRunningTicks();
        TorrentHit previous = trainHits.get(entity.getUniqueId());
        int count = previous == null ? 0 : previous.count();
        long hitInterval = Math.max(50, getConfig().getLong("Abilities.Water.Torrent.HitInterval", 1000));
        if (count >= this.maxHits || previous != null && (now - previous.time()) * 50L < hitInterval) return;
		boolean confirmed = DamageHandler.rapidDamage(living, count == 0 ? this.damage : this.successiveDamage, this);
		if (!confirmed || isRemoved()) return;
        trainHits.put(entity.getUniqueId(), new TorrentHit(now, count + 1));
        AirAbility.breakBreathbendingHold(entity);
    }

	public static void progressAllCleanup() {
		for (final TempBlock block : FROZEN_BLOCKS.keySet()) {
			final Player player = FROZEN_BLOCKS.get(block).getLeft();
			final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			if (bPlayer == null || !block.isExposed() || block.getBlock().getType() != Material.ICE) {
				thaw(block);
				continue;
			} else if (!player.isOnline()) {
				thaw(block);
				continue;
			} else if (block.getBlock().getWorld() != player.getWorld()) {
				thaw(block);
				continue;
			} else if (block.getLocation().distanceSquared(player.getLocation()) > CLEANUP_RANGE * CLEANUP_RANGE || !bPlayer.canBendIgnoreBindsCooldowns(getAbility("Torrent"))) {
				thaw(block);
			}
		}
	}

	public static void thaw(final Block block) {
		if (TempBlock.isTempBlock(block)) {
			final TempBlock tblock = TempBlock.get(block);
			if (FROZEN_BLOCKS.containsKey(tblock)) {
				thaw(tblock);
			}
		}
	}

	public static void thaw(final TempBlock block) {
		if (FROZEN_BLOCKS.remove(block) != null) WaterSourceVolume.releaseLayer(block);
	}

	/**
	 * Thaws the entire mass of ice created by a torrent that the given block is
	 * part of
	 *
	 * @param origin part of the ice mass created by a torrent
	 */
	public static void massThaw(final TempBlock origin) {
		if (FROZEN_BLOCKS.containsKey(origin)) {
			final Player creator = FROZEN_BLOCKS.get(origin).getLeft();
			final int id = FROZEN_BLOCKS.get(origin).getRight();

			for (final TempBlock tb : FROZEN_BLOCKS.keySet()) {
				if (tb.equals(origin)) {
					continue;
				}

				final Player check = FROZEN_BLOCKS.get(tb).getLeft();
				final int id2 = FROZEN_BLOCKS.get(tb).getRight();
				if (creator.equals(check) && id == id2) {
					thaw(tb);
				}
			}

			thaw(origin);
		}
	}

	public static boolean canThaw(final Block block) {
		if (TempBlock.isTempBlock(block)) {
			final TempBlock tblock = TempBlock.get(block);
			return !FROZEN_BLOCKS.containsKey(tblock);
		}
		return true;
	}

	public static void removeCleanup() {
		for (final TempBlock block : FROZEN_BLOCKS.keySet()) {
			thaw(block);
		}
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final Torrent torrent = getAbility(player, Torrent.class);
		if (torrent != null) {
			if (torrent.sourceBlock == null) {
				return false;
			}
			if (torrent.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String getName() {
		return "Torrent";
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public boolean isCollidable() {
		return this.forming || this.formed || this.launch || this.launching;
	}

	@Override
	public boolean allowBreakPlants() {
		return false;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.blocks) {
			if (tblock.isExposed()) locations.add(tblock.getLocation());
		}
		for (final TempBlock tblock : this.launchedBlocks) {
			if (tblock.isExposed()) locations.add(tblock.getLocation());
		}
		return locations;
	}

	public boolean isSourceSelected() {
		return this.sourceSelected;
	}

	public void setSourceSelected(final boolean sourceSelected) {
		this.sourceSelected = sourceSelected;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isForming() {
		return this.forming;
	}

	public void setForming(final boolean forming) {
		this.forming = forming;
	}

	public boolean isFormed() {
		return this.formed;
	}

	public void setFormed(final boolean formed) {
		this.formed = formed;
	}

	public boolean isLaunch() {
		return this.launch;
	}

	public void setLaunch(final boolean launch) {
		this.launch = launch;
	}

	public boolean isLaunching() {
		return this.launching;
	}

	public void setLaunching(final boolean launching) {
		this.launching = launching;
	}

	public boolean isFreeze() {
		return this.freeze;
	}

	public void setFreeze(final boolean freeze) {
		this.freeze = freeze;
	}

	public int getLayer() {
		return this.layer;
	}

	public void setLayer(final int layer) {
		this.layer = layer;
	}

	public int getMaxLayer() {
		return this.maxLayer;
	}

	public void setMaxLayer(final int maxLayer) {
		this.maxLayer = maxLayer;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getStartAngle() {
		return this.startAngle;
	}

	public void setStartAngle(final double startAngle) {
		this.startAngle = startAngle;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getPush() {
		return this.knockback;
	}

	public void setPush(final double push) {
		this.knockback = push;
	}

	public double getMaxUpwardForce() {
		return this.knockup;
	}

	public void setMaxUpwardForce(final double maxUpwardForce) {
		this.knockup = maxUpwardForce;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getDeflectDamage() {
		return this.deflectDamage;
	}

	public void setDeflectDamage(final double deflectDamage) {
		this.deflectDamage = deflectDamage;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public ArrayList<TempBlock> getBlocks() {
		return this.blocks;
	}

	public void setBlocks(final ArrayList<TempBlock> blocks) {
		this.blocks = blocks;
	}

	public static double getCleanupRange() {
		return CLEANUP_RANGE;
	}

	public static boolean ownsFrozen(TempBlock layer) {
		return layer != null && FROZEN_BLOCKS.containsKey(layer);
	}

	public static Map<TempBlock, Player> getFrozenBlocks() {
		final Map<TempBlock, Player> blocks = new HashMap<>();
		for (final TempBlock tb : FROZEN_BLOCKS.keySet()) {
			blocks.put(tb, FROZEN_BLOCKS.get(tb).getLeft());
		}
		return blocks;
	}

	public ArrayList<TempBlock> getLaunchedBlocks() {
		return this.launchedBlocks;
	}

	public ArrayList<Entity> getHurtEntities() {
		return this.hurtEntities;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return launching ? ElementalPart.WATER_SHOT : frozenAt != 0 ? ElementalPart.ICE : formed ? ElementalPart.WATER : ElementalPart.NONE;
    }
}
