package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.ability.util.CastTiming;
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
		if (source == victim || !profile.getBoundAbilityName().isBlank() || !profile.hasElement(Element.CHI)
				|| !profile.canBendInWorld() || profile.isPermaRemoved() || !source.hasPermission("bending.chi.passive")
				|| !profile.isToggledPassives() || !profile.isPassiveToggled(Element.CHI) || !profile.isElementToggled(Element.CHI)
				|| (Commands.isToggledForAll || !profile.isToggled()) && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")
				|| profile.isChiBlocked() || profile.isParalyzed() || profile.isBloodbent() || profile.isControlledByMetalClips()
				|| !profile.canBendWithWeapons(Element.CHI) || Stamina.enabled() && Stamina.exhausted(source)
				|| source.getGameMode() == GameMode.SPECTATOR || !source.getWorld().getPVP() || !source.canSee(victim)
				|| victim.isInvulnerable() || victim.hasMetadata("BendingImmunity") || victim.getGameMode() == GameMode.CREATIVE
				|| victim.getGameMode() == GameMode.SPECTATOR || Commands.invincible.contains(victim.getName())) return false;
		return !BendingBoardManager.isTeammate(source, victim) && ChiContact.reachable(source, victim, 5, false)
				&& !RegionProtection.isRegionProtected(source, victim.getLocation()) && canReceiveChiBlock(victim);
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
		double newChance = getChance();

		if (stance instanceof AcrobatStance acrobat) {
			newChance += acrobat.getActiveChiBlockBoost();
		}

		if (quickStrike != null) {
			newChance += quickStrike.getBlockChance();
		} else if (swiftKick != null) {
			newChance += swiftKick.getBlockChance();
		}

		if (!(ThreadLocalRandom.current().nextDouble(100) < Math.clamp(newChance, 0, 100))) {
			return false;
		} else if (bPlayer.isChiBlocked()) {
			return false;
		}

		return true;
	}

	public static boolean willAbilityChiBlock(Player attacker, Player victim, double percentChance) {
		return willAbilityChiBlock(attacker, victim, percentChance, 5);
	}

	public static boolean willAbilityChiBlock(Player attacker, Player victim, double percentChance, double range) {
		if (attacker == victim || attacker.isDead() || victim.isDead() || !attacker.isOnline() || !victim.isOnline()
				|| attacker.getWorld() != victim.getWorld()
				|| !ChiContact.reachable(attacker, victim, Math.clamp(range, 0, 8), false)) return false;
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
		if (!player.isOnline() || player.isDead() || !canReceiveChiBlock(player)) return;
		if (Suffocate.isChannelingSphere(player)) {
			Suffocate.remove(player);
		}
		final BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
		if (bending == null || !canReceiveChiBlock(player)) return;
		boolean firstBlock = !bending.isChiBlocked();
		bending.blockChi();
		// Refresh the expiry for every accepted hit without drowning the individual impacts.
		if (firstBlock && bending.isChiBlocked()) player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 2, 0);

		long expires = CoreAbility.getCurrentTick() + Math.clamp(CastTiming.ticksFromMillis(duration), 1, 1200);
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
				if (blocks.get(id) != active) {
					this.cancel();
					return;
				}
				long now = CoreAbility.getCurrentTick();
				active.values().removeIf(until -> until <= now);
				if (!player.isOnline() || player.isDead() || active.isEmpty()) {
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
		return Math.clamp(CastTiming.ticksFromMillis(getDuration()), 1, 1200);
	}
}
