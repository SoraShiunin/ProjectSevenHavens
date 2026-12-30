package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
import com.projectsevenhavens.spirit.SpiritElement;
import net.md_5.bungee.api.ChatColor;

public class CallingRift extends PrimalAbility {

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
	Random rand = new Random();
	private Location origin;
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	private boolean bigRift = false;
	
	private boolean spawned;
    private int stage;
    private final List<Location> openings = new ArrayList<>();
    private final int[] limits = new int[4];
	
	public CallingRift(Player player) {
        this(player, player.isSneaking());
    }

    public CallingRift(Player player, boolean largeRift) {
        super(player);
		var gate1956 = BloodGate.CallingRift_CallingRift_gate1.observe(this.bPlayer == null);
		if (gate1956.probe == 2) gate1956 = gate1956.observe(this.bPlayer.canBend(this));
		if (gate1956.accept()) {
			return;
		}
		this.target = player;
		origin = player.getLocation();
		if (!(this.target instanceof LivingEntity)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.CallingRift.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.CallingRift.Duration");
        this.amount = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.Amount");
        this.attackRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.AttackRadius");
        this.attackYRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.AttackYRadius");
        this.spiritDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.SpiritDamage");
        this.selfDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.SelfDamage");
		var gate1957 = BloodGate.CallingRift_CallingRift_gate2.observe(loaded(origin));
		if (gate1957.probe == 2) gate1957 = gate1957.observe(GeneralMethods.isRegionProtectedFromBuild(player, "CallingRift", origin));
		if (gate1957.accept()) {
			return;
		}

		amount = BloodRules.ghosts_summons(true, amount, selfDamage, 0, 0, new double[1]);
        if (amount == 0) return;
        bigRift = largeRift;
        if (!canPay()) return;
        for (int i = 0; i < amount; i++) {
            double[] pair = {rand.nextDouble(), rand.nextDouble()};
            if (!BloodRules.statechange_openings(true, pair)) return;
            Location at = origin.clone().add(pair[0], 1, pair[1]);
            if (summonSpace(at)) openings.add(at);
        }
        if (openings.isEmpty() || !SpiritSummons.begin(this, openings.size(), () -> {
            int[] gates = new int[9];
            int count = BloodRules.statechange_admission(true, false, -1, gates);
            for (int i = 0; i < count; ++i) {
                boolean pass = switch (gates[i]) {
                    case BloodRules.STATECHANGE_OP_BEGIN -> beginSelection(false);
                    case BloodRules.STATECHANGE_OP_SELECTED -> selectedAtOrigin(origin.getWorld());
                    case BloodRules.STATECHANGE_OP_BEND -> bPlayer.canBend(this);
                    case BloodRules.STATECHANGE_OP_LOADED -> loaded(origin);
                    case BloodRules.STATECHANGE_OP_ALLOWED -> !GeneralMethods.isRegionProtectedFromBuild(this, origin);
                    case BloodRules.STATECHANGE_OP_SPACE -> openings.stream().anyMatch(this::summonSpace);
                    case BloodRules.STATECHANGE_OP_STILL -> origin.toVector().equals(player.getLocation().toVector());
                    case BloodRules.STATECHANGE_OP_PAY -> canPay();
                    default -> false;
                };
                if (!pass) return false;
            }
            return true;
        })) return;
        player.setHealth(BloodRules.spirit_rift_health(false, bigRift, player.getHealth(), 0, selfDamage, false));
        if (bigRift) origin.getWorld().playSound(origin, Sound.ENTITY_ELDER_GUARDIAN_DEATH, 1, 0);
        bPlayer.addCooldown(this);
    }
    private boolean canPay() {
        var maximum = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        var decision926 = BloodGate.CallingRift_canPay_decision1.observe(maximum != null);
        if (decision926.probe == 2) decision926 = decision926.observe(BloodRules.spirit_rift_health(false, bigRift, player.getHealth(), maximum.getValue(), selfDamage, true) >= 0);
        return decision926.accept();
    }

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || !loaded(origin)
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, origin)
                || (stage = BloodRules.statechange_portal(getRunningTicks(), spawned ? 0 : -1, -1,
                        duration, false, false, limits)) == BloodRules.STATECHANGE_OP_END) {
            remove();
            return;
        }
        startCallingRiftloop();
    }

    private boolean eligible(LivingEntity victim) {
        if (!SpiritSummons.canHunt(this, victim)) return false;
        var center = player.getLocation();
        int range = BloodRules.statechange_hunt(attackRadius, attackYRadius,
                victim.getLocation().getY() - center.getY(), false);
        var decision927 = BloodGate.CallingRift_eligible_decision1.observe(range >= 0);
        if (decision927.probe == 2) decision927 = decision927.observe(victim.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(center, range, range, range)));
        return decision927.accept();
    }

    private static boolean loaded(Location at) {
        var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean summonSpace(Location at) {
        var world = at.getWorld();
        var decision928 = BloodGate.CallingRift_summonSpace_decision1.observe(loaded(at));
        if (decision928.probe == 2) decision928 = decision928.observe(BloodRules.finalsentinel_space(at.getBlockY(), world.getMinHeight(), world.getMaxHeight()));
        if (decision928.probe == 3) decision928 = decision928.observe(world.getWorldBorder().isInside(at));
        if (decision928.probe == 4) decision928 = decision928.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        if (decision928.accept()) return false;
        var above = at.clone().add(0, 1, 0);
        var decision929 = BloodGate.CallingRift_summonSpace_decision2.observe(loaded(above));
        if (decision929.probe == 2) decision929 = decision929.observe(GeneralMethods.isRegionProtectedFromBuild(this, above));
        if (decision929.probe == 3) decision929 = decision929.observe(at.getBlock().isPassable());
        if (decision929.probe == 4) decision929 = decision929.observe(above.getBlock().isPassable());
        return decision929.accept();
    }

	private void startCallingRiftloop() {
		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			remove();
			return;
		}
		var decision930 = BloodGate.CallingRift_startCallingRiftloop_decision1.observe(spawned);
		if (decision930.probe == 2) decision930 = decision930.observe(stage == BloodRules.STATECHANGE_OP_SPAWN);
		if (decision930.accept()) {
			spawned = true;
			for (Location at : openings) {
				if (!summonSpace(at)) continue;
				int ticks = limits[0];
                Mob spirit = SpiritSummons.spawnAttacker(this, at, bigRift ? Warden.class : Wither.class,
                        ticks, spiritDamage, this::eligible);
                if (isRemoved()) return;
                if (spirit == null) continue;
				entities.add(spirit);
				SpiritSummon = spirit;
				spirit.setCustomName((bigRift ? SpiritElement.DARK : SpiritElement.LIGHT).getColor().toString() + ChatColor.BOLD + (bigRift ? "Dark Terror" : "Light Terror"));
				Methods.spawnParticle(Particle.PORTAL, at, 4, .2F, .2F, .2F, .2F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			}
            openings.clear();
            SpiritSummons.releaseReservation(this);
		}
		entities.removeIf(entity -> !entity.isValid() || entity.isDead());
		if (entities.isEmpty()) { remove(); return; }
		boolean acquire = BloodRules.finalsentinel_hunt(attackRadius, limits);
        int range = limits[1];
        List<LivingEntity> nearby = acquire ? player.getWorld().getNearbyEntities(player.getLocation(), range, range, range).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(this::eligible).limit(limits[2]).toList() : List.of();
        double[] distances = nearby.isEmpty() ? null : new double[nearby.size()];
		for (Entity entity : List.copyOf(entities)) {
            if (isRemoved()) return;
			Mob spirit = (Mob) entity;
            if (!acquire) {
                SpiritSummons.maintainFocus(this, spirit);
                continue;
            }
            for (int i = 0; i < nearby.size(); i++) {
                LivingEntity living = nearby.get(i);
                distances[i] = spirit.getWorld() == living.getWorld()
                        ? spirit.getLocation().distanceSquared(living.getLocation()) : -1;
            }
            int index = distances == null ? -1 : BloodRules.ghosts_prey(distances);
            SpiritSummons.direct(spirit, index < 0 ? null : nearby.get(index));
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
        SpiritSummons.releaseReservation(this);
		super.remove();
		for (Entity entity : entities) SpiritSummons.dismiss(this, entity);
		entities.clear();
		SpiritSummon = null;
	}
	
	@Override
	public String getName() {
		return "CallingRift";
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
		return com.projectsevenhavens.util.BloodCatalog.CallingRift.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.CallingRift.isHarmlessAbility;
	}

	public static CallingRift forSummon(Entity entity) {
		var gate1958 = BloodGate.CallingRift_forSummon_gate1.observe(entity.getType() != EntityType.WITHER);
		if (gate1958.probe == 2) gate1958 = gate1958.observe(entity.getType() != EntityType.WARDEN);
		if (gate1958.accept()) return null;
		for (CallingRift cast : getAbilities(CallingRift.class)) {
			if (cast.entities.contains(entity)) return cast;
		}
		return null;
	}

	public void strike(Entity victim, double damage) {
		if (!(victim instanceof LivingEntity living)) return;
		var liveBranch584 = BloodGate.CallingRift_strike_branch1.observe(player.isOnline());
		if (liveBranch584.probe == 2) liveBranch584 = liveBranch584.observe(player.isDead());
		if (liveBranch584.probe == 3) liveBranch584 = liveBranch584.observe(isRemoved());
		if (liveBranch584.probe == 4) liveBranch584 = liveBranch584.observe(eligible(living));
		if (liveBranch584.accept()) return;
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
