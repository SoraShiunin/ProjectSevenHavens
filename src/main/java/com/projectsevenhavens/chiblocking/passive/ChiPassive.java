package com.projectsevenhavens.chiblocking.passive;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.ability.StanceAbility;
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
	public static boolean willChiBlock(final Player attacker, final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return false;
		}

		final BendingPlayer source = BendingPlayer.getBendingPlayer(attacker);
		final StanceAbility stance = source == null ? null : source.getStance();
		final QuickStrike quickStrike = CoreAbility.getAbility(attacker, QuickStrike.class);
		final SwiftKick swiftKick = CoreAbility.getAbility(attacker, SwiftKick.class);
		double newChance = getChance();

		if (stance instanceof AcrobatStance acrobat) {
			newChance += acrobat.getActiveChiBlockBoost();
		}

		if (quickStrike != null) {
			newChance += quickStrike.getBlockChance();
		} else if (swiftKick != null) {
			newChance += swiftKick.getBlockChance();
		}

		if (Math.random() > newChance / 100.0) {
			return false;
		} else if (bPlayer.isChiBlocked()) {
			return false;
		}

		return true;
	}

	public static boolean willAbilityChiBlock(Player attacker, Player victim, double percentChance) {
		BendingPlayer source = BendingPlayer.getBendingPlayer(attacker);
		double boost = source != null && source.getStance() instanceof AcrobatStance stance
				? stance.getActiveChiBlockBoost() : 0;
		return canReceiveChiBlock(victim)
				&& ThreadLocalRandom.current().nextDouble(100) < Math.clamp(percentChance + boost, 0, 100);
	}

	public static boolean canReceiveChiBlock(Player victim) {
		BendingPlayer bending = BendingPlayer.getBendingPlayer(victim);
		return bending != null && (!bending.isAvatarState()
				|| ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.CanBeChiblocked"));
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
			if (active != null && active.remove(owner) != null && active.isEmpty()) {
				BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
				if (bending != null) bending.unblockChi();
			}
		};
	}

	private static void applyBlock(Player player, long duration, Object owner) {
		if (!canReceiveChiBlock(player)) return;
		if (Suffocate.isChannelingSphere(player)) {
			Suffocate.remove(player);
		}
		final BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
		bending.blockChi();
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);

		long expires = System.currentTimeMillis() + Math.clamp(duration, 1, 60000);
		UUID id = player.getUniqueId();
		Map<Object, Long> current = blocks.get(id);
		if (current != null) {
			current.merge(owner, expires, Math::max);
			return;
		}
		Map<Object, Long> active = new HashMap<>();
		active.put(owner, expires);
		blocks.put(id, active);
		new BukkitRunnable() {
			@Override
			public void run() {
				long now = System.currentTimeMillis();
				active.values().removeIf(until -> until <= now);
				if (!player.isOnline() || active.isEmpty()) {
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
		return getDuration() / 50;
	}
}
