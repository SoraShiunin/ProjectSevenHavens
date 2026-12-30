package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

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

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.airbending.AirMovementRoute;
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
	private final SpiritSummons.Portal portal = new SpiritSummons.Portal();
	private int portalTicks;
    private final double[] openings = new double[17];
    private double[] offsets;
    private final int[] limits = new int[1];
    private int charge;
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
		
		var gate1974 = BloodGate.Calling_Calling_gate1.observe(bPlayer == null);
		if (gate1974.probe == 2) gate1974 = gate1974.observe(bPlayer.canBend(this));
		if (gate1974.accept()) {
			return;
		}
		this.target = player;
		origin = GeneralMethods.getBendingPosition(player);
		var aim = origin.getDirection();
        double[] coords = {aim.getX(), aim.getY(), aim.getZ()};
        BloodRules.statechange_origin(origin.getX(), origin.getY(), origin.getZ(), coords);
        origin.setX(coords[0]);
        origin.setY(coords[1]);
        origin.setZ(coords[2]);
		if (!(this.target instanceof LivingEntity)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.Duration", BloodTuning.Read_Spirits_Neutral_Calling_Duration);
        this.amount = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.Amount");
        charge = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.PortalChargeTicks", BloodTuning.Read_Spirits_Neutral_Calling_PortalChargeTicks);
        this.attackRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.AttackRadius");
        this.attackYRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.AttackYRadius", BloodTuning.Read_Spirits_Neutral_Calling_AttackYRadius);
        this.selfDamage = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Calling.SelfDamage");
        this.spiritDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Calling.SpiritDamage");
		var gate1975 = BloodGate.Calling_Calling_gate2.observe(allowed(origin));
		if (gate1975.probe == 2) gate1975 = gate1975.observe(GeneralMethods.isRegionProtectedFromBuild(player, "Calling", origin));
		if (gate1975.accept()) {
			return;
		}
		
        amount = BloodRules.ghosts_summons(false, amount, selfDamage, player.getHealth(), charge, openings);
        charge = (int) openings[0];
        var gate1976 = BloodGate.Calling_Calling_gate3.observe(amount == 0);
        if (gate1976.probe == 2) gate1976 = gate1976.observe(player.isSneaking());
        if (gate1976.probe == 3) gate1976 = gate1976.observe(origin.getBlock().isPassable());
        if (gate1976.accept()) return;
        offsets = new double[amount*2];
        for (int i = 0; i < amount; ++i) {
            offsets[i*2] = Math.cos(openings[i+1]);
            offsets[i*2+1] = Math.sin(openings[i+1]);
        }
        if (!BloodRules.statechange_openings(false, offsets)) return;
        Location eye = player.getEyeLocation();
        var route = origin.toVector().subtract(eye.toVector());
        if (!AirMovementRoute.clear(this, eye, route.clone(), .3)) return;
        if (!SpiritSummons.begin(this, amount, () -> {
            int[] gates = new int[9];
            int count = BloodRules.statechange_admission(false, false, charge, gates);
            for (int i = 0; i < count; ++i) {
                boolean pass = switch (gates[i]) {
                    case BloodRules.STATECHANGE_OP_BEGIN -> beginSelection(false);
                    case BloodRules.STATECHANGE_OP_SELECTED -> selectedAtOrigin(origin.getWorld());
                    case BloodRules.STATECHANGE_OP_BEND -> bPlayer.canBend(this);
                    case BloodRules.STATECHANGE_OP_ALLOWED -> allowed(origin);
                    case BloodRules.STATECHANGE_OP_CLEAR -> origin.getBlock().isPassable() && AirMovementRoute.clear(this, eye, route, .3);
                    case BloodRules.STATECHANGE_OP_SPACE -> hasOpening();
                    case BloodRules.STATECHANGE_OP_STILL -> eye.toVector().equals(player.getEyeLocation().toVector());
                    case BloodRules.STATECHANGE_OP_PAY -> player.isSneaking() && BloodRules.statechange_cost(player.getHealth(), selfDamage, true) >= 0;
                    default -> false;
                };
                if (!pass) return false;
            }
            return true;
        })) return;
        player.setHealth(BloodRules.statechange_cost(player.getHealth(), selfDamage, false));
        origin.getWorld().playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, 1);
        bPlayer.addCooldown(this);
    }
    @Override public void progress() {
        var gate1977 = BloodGate.Calling_progress_gate1.observe(origin == null);
        if (gate1977.probe == 2) gate1977 = gate1977.observe(player.isOnline());
        if (gate1977.probe == 3) gate1977 = gate1977.observe(player.isDead());
        if (gate1977.probe == 4) gate1977 = gate1977.observe(player.getWorld() != origin.getWorld());
        if (gate1977.probe == 5) gate1977 = gate1977.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1977.probe == 6) gate1977 = gate1977.observe(allowed(origin));
        if (gate1977.accept()) { remove(); return; }
        if (BloodRules.statechange_portal(getRunningTicks(), opened ? openedAt : -1, charge, duration,
                false, false, limits) != BloodRules.STATECHANGE_OP_DRAW) { remove(); return; }
        startCallingloop();
    }

    private boolean allowed(Location at) {
        var world = at.getWorld();
        var decision941 = BloodGate.Calling_allowed_decision1.observe(world == origin.getWorld());
        if (decision941.probe == 2) decision941 = decision941.observe(at.getBlockY() >= world.getMinHeight());
        if (decision941.probe == 3) decision941 = decision941.observe(at.getBlockY() < world.getMaxHeight());
        if (decision941.probe == 4) decision941 = decision941.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (decision941.probe == 5) decision941 = decision941.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        return decision941.accept();
    }

    private Location opening(int index) {
        return origin.clone().add(offsets[2*index], 0, offsets[2*index+1]);
    }

    private boolean hasOpening() {
        for (int i = 0; i < amount; i++) {
            Location at = opening(i);
            var gate1978 = BloodGate.Calling_hasOpening_gate1.observe(summonSpace(at));
            if (gate1978.probe == 2) gate1978 = gate1978.observe(clear(origin, at));
            if (gate1978.accept()) return true;
        }
        return false;
    }

    private boolean summonSpace(Location at) {
        var world = at.getWorld();
        var gate1979 = BloodGate.Calling_summonSpace_gate1.observe(at.getBlockY() <= world.getMinHeight());
        if (gate1979.probe == 2) gate1979 = gate1979.observe(at.getBlockY() >= world.getMaxHeight() - 4);
        if (gate1979.probe == 3) gate1979 = gate1979.observe(world.getWorldBorder().isInside(at));
        if (gate1979.probe == 4) gate1979 = gate1979.observe(allowed(at));
        if (gate1979.accept()) return false;
        var above = at.clone().add(0, 1, 0);
        if (!allowed(above)) return false;
        var base = at.getBlock();
        var decision942 = BloodGate.Calling_summonSpace_decision1.observe(base.isPassable());
        if (decision942.probe == 2) decision942 = decision942.observe(base.isLiquid());
        if (decision942.probe == 3) decision942 = decision942.observe(above.getBlock().isPassable());
        return decision942.accept();
    }

    private boolean clear(Location a, Location b) {
        var direction = b.toVector().subtract(a.toVector());
        var decision943 = BloodGate.Calling_clear_decision1.observe(a.getWorld() == b.getWorld());
        if (decision943.probe == 2) decision943 = decision943.observe(AirMovementRoute.clear(this, a, direction, .08));
        return decision943.accept();
    }

    private Location center(LivingEntity target) { return target.getBoundingBox().getCenter().toLocation(origin.getWorld()); }

    private boolean eligible(LivingEntity target) {
        if (!SpiritSummons.canHunt(this, target)) return false;
        Location eye = player.getEyeLocation(), at = center(target);
        var decision944 = BloodGate.Calling_eligible_decision1.observe(BloodRules.ghosts_vex_target(attackRadius, attackYRadius, eye.getY() - at.getY(), at.distanceSquared(eye)));
        if (decision944.probe == 2) decision944 = decision944.observe(allowed(at));
        if (decision944.probe == 3) decision944 = decision944.observe(clear(eye, at));
        return decision944.accept();
    }

    private LivingEntity chooseFocus() {
        LivingEntity best = null;
        double score = Double.POSITIVE_INFINITY;
        Location eye = GeneralMethods.getBendingEye(player);
        var facing = eye.getDirection();
        int range = BloodRules.statechange_hunt(attackRadius, attackYRadius, 0, true);
        for (Entity candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living)) continue;
            var offset = center(living).toVector().subtract(eye.toVector());
            double current = BloodRules.spirit_focus(false, range, score, offset.getX(), offset.getY(),
                    offset.getZ(), facing.getX(), facing.getY(), facing.getZ());
            var gate1980 = BloodGate.Calling_chooseFocus_gate1.observe(current < score);
            if (gate1980.probe == 2) gate1980 = gate1980.observe(eligible(living));
            if (gate1980.accept()) { best = living; score = current; }
        }
        return best;
    }

	private void startCallingloop() {
		if (GeneralMethods.isRegionProtectedFromBuild(player, "Calling", origin)) {
			remove();
			return;
		}	
		portalTicks = (int) getRunningTicks();
		if (!portal.draw(this, origin, SpiritPalette.SPIRIT, charge)) { remove(); return; }
		int stage = BloodRules.statechange_portal(portalTicks, opened ? openedAt : -1, charge, duration,
                false, true, limits);
        var decision945 = BloodGate.Calling_startCallingloop_decision1.observe(stage == 0);
        if (decision945.probe == 2) decision945 = decision945.observe(stage == BloodRules.STATECHANGE_OP_END);
        if (decision945.accept()) return;
        if (stage == BloodRules.STATECHANGE_OP_SPAWN) {
			opened = true;
			
            openedAt = portalTicks;
			for (int i = 0; i < amount; i++) {
				Location at = opening(i);
				var gate1981 = BloodGate.Calling_startCallingloop_gate1.observe(summonSpace(at));
				if (gate1981.probe == 2) gate1981 = gate1981.observe(clear(origin, at));
				if (gate1981.accept()) continue;
				Mob spirit = SpiritSummons.spawnAttacker(this, at, org.bukkit.entity.Vex.class,
                        limits[0], spiritDamage, this::eligible);
                if (isRemoved()) return;
                if (spirit == null) continue;
				SpiritSummon = spirit;
				entities.add(spirit);
				spirit.setCustomName(getElement().getColor().toString() + ChatColor.BOLD + NeutralSpiritNames[rand.nextInt(NeutralSpiritNames.length)]);
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
			}
            SpiritSummons.releaseReservation(this);
		}
		entities.removeIf(entity -> !entity.isValid() || entity.isDead());
		if (entities.isEmpty()) { remove(); return; }
        LivingEntity focus = chooseFocus();
        for (Entity entity : List.copyOf(entities)) {
            if (isRemoved()) return;
            SpiritSummons.direct((Mob) entity, focus);
        }
    }

	@Override
	public void remove() {
		if (isRemoved()) return;
        SpiritSummons.releaseReservation(this);
		super.remove();
		portal.close();
		for (Entity entity : entities) SpiritSummons.dismiss(this, entity);
		entities.clear();
		SpiritSummon = null;
	}
	
	@Override
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Calling.Enabled", BloodTuning.Read_Spirits_Neutral_Calling_Enabled); }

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
		return com.projectsevenhavens.util.BloodCatalog.Calling.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Calling.isHarmlessAbility;
	}

	public static Calling forSummon(Entity entity) {
		if (entity.getType() != EntityType.VEX) return null;
		for (Calling cast : getAbilities(Calling.class)) {
			if (cast.entities.contains(entity)) return cast;
		}
		return null;
	}

	public void strike(Entity victim, double damage) {
        if (!(victim instanceof LivingEntity living)) return;
        var liveBranch586 = BloodGate.Calling_strike_branch1.observe(isRemoved());
        if (liveBranch586.probe == 2) liveBranch586 = liveBranch586.observe(player.isOnline());
        if (liveBranch586.probe == 3) liveBranch586 = liveBranch586.observe(player.isDead());
        if (liveBranch586.probe == 4) liveBranch586 = liveBranch586.observe(eligible(living));
        if (liveBranch586.accept()) return;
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
