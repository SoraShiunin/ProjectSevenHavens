package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.util.DamageHandler;

public class SwiftKick extends ChiAbility {

	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute("ChiBlockChance")
	private int blockChance;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Entity target;
	private Entity contact;
	private World castWorld;
	private boolean resolving, closing;
	private double range;
	private long chiDuration;

	public SwiftKick(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		var gate518 = BloodGate.SwiftKick_SwiftKick_gate1.observe(bPlayer == null);
		if (gate518.probe == 2) gate518 = gate518.observe(this.bPlayer.canBend(this));
		if (gate518.probe == 3) gate518 = gate518.observe(hasAbility(player, SwiftKick.class));
		if (gate518.probe == 4) gate518 = gate518.observe(hasAbility(player, RapidPunch.class));
		if (gate518.probe == 5) gate518 = gate518.observe(player.isOnGround());
		if (gate518.accept()) {
			return;
		}
		this.damage = getConfig().getDouble("Abilities.Chi.SwiftKick.Damage");
		this.blockChance = getConfig().getInt("Abilities.Chi.SwiftKick.ChiBlockChance");
		this.cooldown = getConfig().getLong("Abilities.Chi.SwiftKick.Cooldown");
		double[] tuning = new double[1];
		boolean ready = BloodRules.ninja_attack(damage,
				getConfig().getDouble("Abilities.Chi.SwiftKick.Range", BloodTuning.Read_Chi_SwiftKick_Range), tuning);
		this.range = tuning[0];
		this.chiDuration = getConfig().getLong("Abilities.Chi.SwiftKick.ChiDuration");
		var gate519 = BloodGate.SwiftKick_SwiftKick_gate2.observe(ready);
		if (gate519.probe == 2) gate519 = gate519.observe(canAffectTarget(targetentity));
		if (gate519.probe == 3) gate519 = gate519.observe(ChiContact.reachable(player, targetentity, range, false));
		if (gate519.accept()) return;
		this.target = targetentity;
		this.contact = targetentity;
		this.castWorld = player.getWorld();
		this.start();
		// Resolve in the accepted attack, before landing can invalidate the airborne input.
		var liveBranch126 = BloodGate.SwiftKick_open_branch1.observe(isStarted());
		if (liveBranch126.probe == 2) liveBranch126 = liveBranch126.observe(isRemoved());
		if (liveBranch126.accept()) progress();
	}

	@Override
	public void progress() {
		var gate520 = BloodGate.SwiftKick_progress_gate1.observe(isStarted());
		if (gate520.probe == 2) gate520 = gate520.observe(isRemoved());
		if (gate520.probe == 3) gate520 = gate520.observe(resolving);
		if (gate520.probe == 4) gate520 = gate520.observe(closing);
		if (gate520.accept()) return;
		resolving = true;
		try {
			long plan = BloodRules.fists_swift(damage, contact instanceof Player);
			for (; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case BloodRules.FISTS_OP_BEND -> {
						if (!bPlayer.canBendIgnoreBinds(this)) return;
					}
					case BloodRules.FISTS_OP_IDENTITY -> {
						if (!ownsContact()) return;
					}
					case BloodRules.FISTS_OP_DISTANCE -> {
						if (!ChiContact.reachable(player, contact, range, false)) return;
					}
					case BloodRules.FISTS_OP_DAMAGE -> {
						if (!DamageHandler.damageEntityConfirmed((LivingEntity) contact, damage, this)) return;
					}
					case BloodRules.FISTS_OP_SOUND -> contact.getWorld().playSound(contact.getBoundingBox().getCenter().toLocation(castWorld),
							org.bukkit.Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, .5f, 1f);
					case BloodRules.FISTS_OP_PUSH -> {
						if (getConfig().getBoolean("Abilities.Chi.SwiftKick.ExtraKnockback", BloodTuning.Read_Chi_SwiftKick_ExtraKnockback)) push((LivingEntity) contact);
					}
					case BloodRules.FISTS_OP_CHI -> {
						Player victim = (Player) contact;
						var effectGate81 = BloodGate.SwiftKick_progress_effect1.observe(ownsContact());
						if (effectGate81.probe == 2) effectGate81 = effectGate81.observe(ChiPassive.willAbilityChiBlock(player, victim, blockChance, range));
						if (effectGate81.probe == 3) effectGate81 = effectGate81.observe(ownsContact());
						if (effectGate81.accept())
							ChiPassive.blockChi(victim, chiDuration);
					}
					default -> { return; }
				}
			}
		} finally {
			remove();
		}
	}

	private void push(LivingEntity victim) {
		var facing = GeneralMethods.getBendingEye(player).getDirection();
		double[] motion = new double[3];
		long policy = BloodRules.ninja_push(facing.getX(), facing.getY(), facing.getZ(), motion);
		GeneralMethods.trySetVelocity(this, victim, new org.bukkit.util.Vector(motion[0], motion[1], motion[2]),
				(affected, velocity) -> {
					Location end = null;
					for (long plan = policy; plan != 0; plan >>>= 4) {
						boolean valid = switch ((int) (plan & 15)) {
							case BloodRules.NINJA_OP_MOTION -> affected == victim && Double.isFinite(velocity.lengthSquared());
							case BloodRules.NINJA_OP_CURRENT -> ownsContact();
							case BloodRules.NINJA_OP_DESTINATION -> {
								end = victim.getLocation().add(velocity);
								yield end.getBlockY() >= castWorld.getMinHeight() && end.getBlockY() < castWorld.getMaxHeight();
							}
							case BloodRules.NINJA_OP_LOADED -> castWorld.isChunkLoaded(end.getBlockX() >> 4, end.getBlockZ() >> 4);
							case BloodRules.NINJA_OP_BORDER -> castWorld.getWorldBorder().isInside(end);
							case BloodRules.NINJA_OP_PROTECTED -> !GeneralMethods.isRegionProtectedFromBuild(this, end);
							default -> false;
						};
						if (!valid) return false;
					}
					return true;
				});
	}

	private boolean ownsContact() {
		var decision331 = BloodGate.SwiftKick_ownsContact_decision1.observe(BloodRules.martial_kick_live(closing, isRemoved(), player.isOnline(), player.isDead(), player.getWorld() == castWorld, target == contact));
		if (decision331.probe == 2) decision331 = decision331.observe(canAffectTarget(contact));
		if (decision331.probe == 3) decision331 = decision331.observe(isRemoved());
		if (decision331.probe == 4) decision331 = decision331.observe(target == contact);
		if (decision331.probe == 5) decision331 = decision331.observe(player.getWorld() == castWorld);
		if (decision331.probe == 6) decision331 = decision331.observe(contact.getWorld() == castWorld);
		return decision331.accept();
	}

	@Override
	public void remove() {
		var gate521 = BloodGate.SwiftKick_remove_gate1.observe(closing);
		if (gate521.probe == 2) gate521 = gate521.observe(isRemoved());
		if (gate521.accept()) return;
		closing = true;
		try {
			if (isStarted()) bPlayer.addCooldown(this);
		} finally {
			super.remove();
		}
	}

	@Override
	public String getName() {
		return "SwiftKick";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SwiftKick.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SwiftKick.isHarmlessAbility;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public int getBlockChance() {
		return this.blockChance;
	}

	public void setBlockChance(final int blockChance) {
		this.blockChance = blockChance;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		this.target = target;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
