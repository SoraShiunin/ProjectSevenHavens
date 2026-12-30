package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.GameMode;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.chiblocking.AcrobatStance;
import com.projectsevenhavens.chiblocking.QuickStrike;
import com.projectsevenhavens.chiblocking.SwiftKick;
import com.projectsevenhavens.configuration.ConfigManager;

public class ChiPassive {
	private static final Object ORDINARY_BLOCK = new Object();
	private static final Map<UUID, Map<Object, Long>> blocks = new HashMap<>();
	/** Ordinary empty-slot melee has no bound ability to check on behalf of the passive. */
	public static boolean canBlockOnContact(BendingPlayer profile, Player source, Player victim) {
		var decision343 = BloodGate.ChiPassive_canBlockOnContact_decision1.observe(source != victim);
		if (decision343.probe == 2) decision343 = decision343.observe(profile.getBoundAbilityName().isBlank());
		boolean empty = decision343.accept();
		long gates = BloodRules.fists_contact(source == victim, empty, empty && profile.hasElement(Element.CHI));
		if (gates == 0) return false;
		while (gates != 0) {
			boolean accepted = switch ((int) (gates & 15)) {
				case BloodRules.FISTS_OP_WORLD -> profile.canBendInWorld() && !profile.isPermaRemoved();
				case BloodRules.FISTS_OP_PERMIT -> source.hasPermission("bending.chi.passive");
				case BloodRules.FISTS_OP_TOGGLE -> profile.isToggledPassives() && profile.isPassiveToggled(Element.CHI)
						&& profile.isElementToggled(Element.CHI);
				case BloodRules.FISTS_OP_GLOBAL -> !Commands.isToggledForAll && profile.isToggled()
						|| !ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending");
				case BloodRules.FISTS_OP_CONTROL -> !profile.isChiBlocked() && !profile.isParalyzed()
						&& !profile.isBloodbent() && !profile.isControlledByMetalClips();
				case BloodRules.FISTS_OP_WEAPON -> profile.canBendWithWeapons(Element.CHI);
				case BloodRules.FISTS_OP_STAMINA -> !Stamina.enabled() || !Stamina.exhausted(source);
				case BloodRules.FISTS_OP_SOURCE -> source.getGameMode() != GameMode.SPECTATOR
						&& source.getWorld().getPVP() && source.canSee(victim);
				case BloodRules.FISTS_OP_VICTIM -> !victim.isInvulnerable() && !victim.hasMetadata("BendingImmunity")
						&& victim.getGameMode() != GameMode.CREATIVE && victim.getGameMode() != GameMode.SPECTATOR
						&& !Commands.invincible.contains(victim.getName());
				case BloodRules.FISTS_OP_TEAM -> !BendingBoardManager.isTeammate(source, victim);
				case BloodRules.FISTS_OP_REACH -> ChiContact.reachable(source, victim, 5, false);
				case BloodRules.FISTS_OP_REGION -> !RegionProtection.isRegionProtected(source, victim.getLocation());
				case BloodRules.FISTS_OP_AVATAR -> canReceiveChiBlock(victim);
				default -> false;
			};
			if (!accepted) return false;
			gates >>>= 4;
		}
		return true;
	}

	public static boolean willChiBlock(final Player attacker, final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return false;
		}

		final BendingPlayer source = BendingPlayer.getBendingPlayer(attacker);
		final StanceAbility stance = source == null ? null : source.getStance();
		final QuickStrike quickStrike = CoreAbility.getAbility(attacker, QuickStrike.class);
		final SwiftKick swiftKick = CoreAbility.getAbility(attacker, SwiftKick.class);
		double chance = getChance();
		double boost = stance instanceof AcrobatStance acrobat ? acrobat.getActiveChiBlockBoost() : 0;
		return BloodRules.stance_roll(chance, boost, quickStrike != null,
				quickStrike == null ? 0 : quickStrike.getBlockChance(),
				quickStrike == null && swiftKick != null ? swiftKick.getBlockChance() : 0,
				ThreadLocalRandom.current().nextDouble(100))
				&& !bPlayer.isChiBlocked();
	}

	public static boolean willAbilityChiBlock(Player attacker, Player victim, double percentChance) {
		return willAbilityChiBlock(attacker, victim, percentChance, 5);
	}

	public static boolean willAbilityChiBlock(Player attacker, Player victim, double percentChance, double range) {
		var decision344 = BloodGate.ChiPassive_willAbilityChiBlock_decision1.observe(attacker != victim);
		if (decision344.probe == 2) decision344 = decision344.observe(attacker.isDead());
		if (decision344.probe == 3) decision344 = decision344.observe(victim.isDead());
		boolean dead = decision344.accept();
		var decision345 = BloodGate.ChiPassive_willAbilityChiBlock_decision2.observe(attacker != victim);
		if (decision345.probe == 2) decision345 = decision345.observe(dead);
		if (decision345.probe == 3) decision345 = decision345.observe(attacker.isOnline());
		if (decision345.probe == 4) decision345 = decision345.observe(victim.isOnline());
		boolean online = decision345.accept();
		double reach = BloodRules.stance_reach(attacker == victim, dead, online,
				online && attacker.getWorld() == victim.getWorld(), range);
		var gate530 = BloodGate.ChiPassive_willAbilityChiBlock_gate1.observe(reach < 0);
		if (gate530.probe == 2) gate530 = gate530.observe(ChiContact.reachable(attacker, victim, reach, false));
		if (gate530.accept()) return false;
		BendingPlayer source = BendingPlayer.getBendingPlayer(attacker);
		double boost = source != null && source.getStance() instanceof AcrobatStance stance
				? stance.getActiveChiBlockBoost() : 0;
		var decision346 = BloodGate.ChiPassive_willAbilityChiBlock_decision3.observe(canReceiveChiBlock(victim));
		if (decision346.probe == 2) decision346 = decision346.observe(BloodRules.chi_roll(percentChance, boost, 0, ThreadLocalRandom.current().nextDouble(100)));
		return decision346.accept();
	}

	public static boolean canReceiveChiBlock(Player victim) {
		BendingPlayer bending = BendingPlayer.getBendingPlayer(victim);
		var decision347 = BloodGate.ChiPassive_canReceiveChiBlock_decision1.observe(bending != null);
		if (decision347.probe == 2) decision347 = decision347.observe(bending.isAvatarState());
		if (decision347.probe == 3) decision347 = decision347.observe(ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.CanBeChiblocked"));
		return decision347.accept();
	}

	public static void blockChi(final Player player) {
		blockChi(player, getDuration());
	}

	public static void blockChi(final Player player, final long duration) {
		applyBlock(player, duration, ORDINARY_BLOCK);
	}

	public static Runnable blockChiFor(Player player, long duration) {
		Object owner = new Object();
		applyBlock(player, duration, owner);
		return () -> {
			Map<Object, Long> active = blocks.get(player.getUniqueId());
			var gate531 = BloodGate.ChiPassive_blockChiFor_gate1.observe(active != null);
			if (gate531.probe == 2) gate531 = gate531.observe(active.remove(owner) != null);
			if (gate531.probe == 3) gate531 = gate531.observe(active.isEmpty());
			if (gate531.accept()) {
				clear(player);
			}
		};
	}

	public static void clear(Player player) {
		if (blocks.remove(player.getUniqueId()) == null) return;
		BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
		if (bending != null) bending.unblockChi();
	}

	/** Drop pending expirations before reload cancels the tasks that own them. */
	public static void clearAll() {
		for (UUID id : blocks.keySet()) {
			BendingPlayer bending = BendingPlayer.getPlayers().get(id);
			if (bending != null) bending.unblockChi();
		}
		blocks.clear();
	}

	private static void applyBlock(Player player, long duration, Object owner) {
		var decision348 = BloodGate.ChiPassive_applyBlock_decision1.observe(player.isOnline());
		if (decision348.probe == 2) decision348 = decision348.observe(player.isDead());
		if (decision348.probe == 3) decision348 = decision348.observe(canReceiveChiBlock(player));
		boolean eligible = decision348.accept();
		long actions = BloodRules.stance_block(eligible, eligible && Suffocate.isChannelingSphere(player));
		BendingPlayer bending = null;
		boolean firstBlock = false;
		while (actions != 0) {
			switch ((int) (actions & 15)) {
				case BloodRules.STANCE_OP_SPHERE -> Suffocate.remove(player);
				case BloodRules.STANCE_OP_RECHECK -> {
					bending = BendingPlayer.getBendingPlayer(player);
					var gate532 = BloodGate.ChiPassive_applyBlock_gate1.observe(bending == null);
					if (gate532.probe == 2) gate532 = gate532.observe(canReceiveChiBlock(player));
					if (gate532.accept()) return;
				}
				case BloodRules.STANCE_OP_APPLY -> {
					firstBlock = !bending.isChiBlocked();
					bending.blockChi();
				}
				case BloodRules.STANCE_OP_NOTIFY -> {
					var effectGate85 = BloodGate.ChiPassive_applyBlock_effect1.observe(firstBlock);
					if (effectGate85.probe == 2) effectGate85 = effectGate85.observe(bending.isChiBlocked());
					if (effectGate85.accept())
						player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);
				}
				case BloodRules.STANCE_OP_DEADLINE -> schedule(player, duration, owner, bending);
			}
			actions >>>= 4;
		}
	}

	private static void schedule(Player player, long duration, Object owner, BendingPlayer bending) {
		long now = CoreAbility.getCurrentTick();
		UUID id = player.getUniqueId();
		Map<Object, Long> current = blocks.get(id);
		long expires = BloodRules.fists_deadline(now, duration,
				current == null ? Long.MIN_VALUE : current.getOrDefault(owner, Long.MIN_VALUE));
		if (current != null) {
			current.put(owner, expires);
			return;
		}
		Map<Object, Long> active = new HashMap<>();
		active.put(owner, expires);
		blocks.put(id, active);
		new BukkitRunnable() {
			private Object[] owners = new Object[1];
			private long[] expiries = new long[1];

			@Override
			public void run() {
				if (blocks.get(id) != active) {
					this.cancel();
					return;
				}
				long tick = CoreAbility.getCurrentTick();
				if (expiries.length != active.size()) {
					expiries = new long[active.size()];
					owners = new Object[active.size()];
				}
				int index = 0;
				for (var entry : active.entrySet()) {
					owners[index] = entry.getKey();
					expiries[index++] = entry.getValue();
				}
				boolean online = player.isOnline();
				int expired = BloodRules.fists_expire(tick, online, online && player.isDead(), expiries);
				for (int i = 0; i < expired; i++) active.remove(owners[(int) expiries[i]]);
				if (expired < 0) {
					blocks.remove(id, active);
					bending.unblockChi();
					this.cancel();
				} else {
					ChatUtil.sendActionBar(Element.CHI.getColor() + "* Chiblocked *", player);
				}
			}
		}.runTaskTimer(ProjectSevenHavens.plugin, 0, 1);
	}

	public static double getChance() {
		return ConfigManager.getConfig().getDouble("Abilities.Chi.Passive.BlockChi.Chance");
	}

	public static int getDuration() {
		return ConfigManager.getConfig().getInt("Abilities.Chi.Passive.BlockChi.Duration");
	}

	public static long getTicks() {
		return BloodRules.fists_deadline(0, getDuration(), Long.MIN_VALUE);
	}
}
