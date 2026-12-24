package com.projectsevenhavens;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.wilds.WildsControls;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.team.CooperativeMove;
import com.projectsevenhavens.waterbending.SweatLash;
import com.projectsevenhavens.waterbending.UndertowRescue;
import com.projectsevenhavens.wilds.WildsInput;
import com.projectsevenhavens.waterbending.BloodInputs;
import com.projectsevenhavens.airbending.AirBreath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.passive.WallRun;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirBurst;
import com.projectsevenhavens.airbending.AirScooter;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.AirSuction;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.airbending.Tornado;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.airbending.passive.GracefulDescent;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.AttributeCache;
import com.projectsevenhavens.attribute.AttributeModification;
import com.projectsevenhavens.attribute.AttributeModifier;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.AcrobatStance;
import com.projectsevenhavens.chiblocking.HighJump;
import com.projectsevenhavens.chiblocking.Paralyze;
import com.projectsevenhavens.chiblocking.QuickStrike;
import com.projectsevenhavens.chiblocking.RapidPunch;
import com.projectsevenhavens.chiblocking.RopeArrow;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.chiblocking.SwiftKick;
import com.projectsevenhavens.chiblocking.WarriorStance;
import com.projectsevenhavens.airbending.AirInput;
import com.projectsevenhavens.airbending.combo.AirStream;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.earthbending.EarthInput;
import com.projectsevenhavens.firebending.util.FirebendingManager;
import com.projectsevenhavens.firebending.Backdraft;
import com.projectsevenhavens.firebending.lightning.LightningStream;
import com.projectsevenhavens.interaction.Momentum;
import com.projectsevenhavens.spirit.ability.api.SpiritInputs;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.waterbending.WaterInputs;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.ability.dark.Berserker;
import com.projectsevenhavens.chiblocking.passive.Acrobatics;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.earthbending.Collapse;
import com.projectsevenhavens.earthbending.CollapseWall;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.Push;
import com.projectsevenhavens.earthbending.Pull;
import com.projectsevenhavens.earthbending.EarthSurf;
import com.projectsevenhavens.earthbending.EarthFold;
import com.projectsevenhavens.earthbending.Shatter;
import com.projectsevenhavens.airbending.AirStep;
import com.projectsevenhavens.airbending.Crosswind;
import com.projectsevenhavens.earthbending.EarthGrab;
import com.projectsevenhavens.earthbending.EarthGrab.GrabMode;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.earthbending.EarthTunnel;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.RaiseEarthWall;
import com.projectsevenhavens.earthbending.Ripple;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.earthbending.combo.EarthPillars;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.earthbending.lava.LavaFlow.AbilityType;
import com.projectsevenhavens.earthbending.lava.LavaSurge;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.earthbending.passive.EarthPassive;
import com.projectsevenhavens.earthbending.passive.FerroControl;
import com.projectsevenhavens.event.AbilityRecalculateAttributeEvent;
import com.projectsevenhavens.event.EntityBendingDeathEvent;
import com.projectsevenhavens.event.HorizontalVelocityChangeEvent;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.event.PlayerChangeSubElementEvent;
import com.projectsevenhavens.event.PlayerJumpEvent;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.event.WorldTimeEvent;
import com.projectsevenhavens.firebending.Blaze;
import com.projectsevenhavens.firebending.BlazeArc;
import com.projectsevenhavens.firebending.BlazeRing;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.FireBreath;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.firebending.FireSki;
import com.projectsevenhavens.firebending.FireManipulation;
import com.projectsevenhavens.firebending.FireManipulation.FireManipulationType;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.HeatControl;
import com.projectsevenhavens.firebending.HeatControl.HeatControlType;
import com.projectsevenhavens.firebending.Illumination;
import com.projectsevenhavens.firebending.WallOfFire;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.firebending.passive.FirePassive;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FlightHandler;
import com.projectsevenhavens.util.FlightHandler.Flight;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.PassiveHandler;
import com.projectsevenhavens.util.StatisticsManager;
import com.projectsevenhavens.util.StatisticsMethods;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempFallingBlock;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.TorrentWave;
import com.projectsevenhavens.waterbending.WaterBubble;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterRing;
import com.projectsevenhavens.waterbending.ice.IceBridge;
import com.projectsevenhavens.waterbending.plant.PlantControl;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.waterbending.healing.Mend;
import com.projectsevenhavens.waterbending.healing.HealingWaters;
import com.projectsevenhavens.waterbending.ice.FrostBreath;
import com.projectsevenhavens.waterbending.ice.IceBlast;
import com.projectsevenhavens.waterbending.ice.IceSpikeBlast;
import com.projectsevenhavens.waterbending.ice.IceSpikePillar;
import com.projectsevenhavens.waterbending.ice.IceSpikePillarField;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.ice.PhaseChange.PhaseChangeType;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.passive.FastSwim;
import com.projectsevenhavens.waterbending.passive.HydroSink;

import net.md_5.bungee.api.ChatColor;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.FluidLevelChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import static com.projectsevenhavens.ProjectSevenHavens.plugin;

public class BendingListener implements Listener {
	private static final HashMap<Entity, Ability> BENDING_ENTITY_DEATH = new HashMap<>(); // Entities killed by Bending.
	private static final HashMap<Player, Pair<String, Player>> BENDING_PLAYER_DEATH = new HashMap<>(); // Player killed by Bending. Stores the victim (k), and a pair of the ability and killer (v)
	private static final Set<UUID> RIGHT_CLICK_INTERACT = new HashSet<>(); // Player right click block.
	private static final Map<UUID, Long> DROPS = new HashMap<>();
	private static final Map<UUID, Long> ENTITY_USES = new HashMap<>();
	private static final Map<UUID, Long> MELEE_CONTACTS = new HashMap<>();
	private record WallGesture(long tick, boolean contact) {}
	private static final Map<UUID, WallGesture> WALL_GESTURES = new HashMap<>();
	private record CastTurn(long tick, float priorHead, PlayerMoveEvent movement) {}
	private static final Map<Player, CastTurn> CAST_TURNS = new java.util.IdentityHashMap<>();
	// Keep the native interaction available through reentrant addon swing callbacks.
	private final Map<PlayerSwingEvent, PlayerInteractEvent> nativeSwings = new java.util.IdentityHashMap<>();
	private final Set<UUID> pendingElementRefresh = new HashSet<>();

	public static void register(ProjectSevenHavens plugin) {
		var manager = plugin.getServer().getPluginManager();
		var listener = new BendingListener();
		// Record only accepted inputs. The combo must see the held charge before
		// any of the release listeners on this same priority retire it.
		manager.registerEvent(PlayerToggleSneakEvent.class, listener, EventPriority.MONITOR,
				(ignored, event) -> listener.acceptSneak((PlayerToggleSneakEvent) event), plugin, true);
		manager.registerEvents(new com.projectsevenhavens.waterbending.util.IceOrigin(), plugin);
		manager.registerEvents(listener, plugin);
	}

	public BendingListener() {
		// Reload cancels pending Bukkit tasks, including short-lived click suppression.
		RIGHT_CLICK_INTERACT.clear();
		DROPS.clear();
		ENTITY_USES.clear();
		MELEE_CONTACTS.clear();
		WALL_GESTURES.clear();
		clearTurns();
		Shockwave.clearLandings();
		ChiContact.clearAims();
		BENDING_ENTITY_DEATH.clear();
		BENDING_PLAYER_DEATH.clear();
		JUMPS.clear();
	}
	private static final Map<Player, Integer> JUMPS = new HashMap<>();

	/** Reserve ordinary binding gestures without cancelling vanilla input or active mode controls. */
	public static boolean spiritInputReserved(final Player player, final String boundName) {
		return inputReserved(player, boundName, false) || shieldReservesCast(player, boundName);
	}

	// FireShield permits recipe inputs while active. Other standalone moves wait for it to end.
	private static boolean shieldReservesCast(Player player, String boundName) {
		return player != null && !"FireShield".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, FireShield.class);
	}

	// Evaluate release gestures as if holds that end on this edge had already closed.
	// Their actual cleanup runs at MONITOR, after cancellation has been resolved.
	private static boolean inputReserved(Player player, String boundName, boolean releasing) {
		return inputReserved(player, boundName, releasing, false);
	}

	private static boolean inputReserved(Player player, String boundName, boolean releasing, boolean reservedAirGesture) {
		if (player == null) return false;
		if (!releasing && WildsControls.reserves(player)) return true;
		if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
				|| com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
				|| CoreAbility.hasAbility(player, RapidPunch.class) || SpiritInputs.reserves(player, boundName, releasing)) return true;
		if (!releasing && (IceBullet.controlsInput(player) || WaterSpoutWave.preparingForeignPunch(player, boundName) != null)) return true;
		if (releasing) {
			return DarkInputs.reservesRelease(player, boundName) || FirebendingManager.reservesRelease(player, boundName)
					|| EarthInput.reservesRelease(player, boundName) || WaterInputs.reservesRelease(player, boundName);
		}
		return DarkInputs.reserves(player, boundName) || AirInput.reserves(player, boundName, reservedAirGesture)
				|| FirebendingManager.reserves(player, boundName) || EarthInput.reserves(player, boundName)
				|| WaterInputs.reserves(player, boundName);
	}

	public static boolean useBlocked(Player player) {
		return MovementHandler.isStopped(player) || Bloodbending.isBloodbent(player) || BloodInputs.held(player) || Suffocate.isBreathbent(player)
				|| com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster(player);
	}

	private static boolean iceInput(Player player, boolean right) {
		var ice = CoreAbility.getAbility(player, IceBullet.class);
		if (ice == null || !ice.ownsInput()) return false;
		if (right) ice.doRightClick();
		else ice.doLeftClick();
		return true;
	}

	private static boolean reservedPunch(Player player, BendingPlayer profile, boolean contact) {
		if (com.projectsevenhavens.waterbending.RiverInputs.punch(player)) return true;
		if (SpiritInputs.punch(player)) return true;
		// Native melee and the arm swing can be delivered in either order. The second callback
		// is still needed for a direct Chi hit, but must not instantly turn off the wall burst.
		long tick = CoreAbility.getCurrentTick();
		WallGesture last = WALL_GESTURES.get(player.getUniqueId());
		if (last != null && last.tick() == tick && last.contact() != contact) {
			WALL_GESTURES.remove(player.getUniqueId());
		} else {
			WALL_GESTURES.put(player.getUniqueId(), new WallGesture(tick, contact));
			WallRun.punch(player);
		}
		if (iceInput(player, false)) return true;
		String selected = profile.getBoundAbilityName();
		var wave = WaterSpoutWave.preparingForeignPunch(player, selected);
		if (wave == null) {
			if (AirInput.heldShield(player)) {
				// Only AirStream may use punches through a maintained AirShield.
				if (profile.canCurrentlyBendWithWeapons() && profile.getBoundAbility() != null
						&& profile.canBendIgnoreCooldowns(profile.getBoundAbility())
						&& !inputReserved(player, selected, false, true)) ComboManager.airStreamPunch(player, contact);
				return true;
			}
			// A held Tornado reserves other binds. Only the exact configured Twister finish may pass.
			if (!CoreAbility.hasAbility(player, Tornado.class)
					|| !"AirBlast".equalsIgnoreCase(selected) && !("Twister".equalsIgnoreCase(selected)
					&& ComboManager.canDebugBind(player, profile.getBoundAbility()))) return false;
			if (profile.canCurrentlyBendWithWeapons() && profile.canBendIgnoreCooldowns(profile.getBoundAbility())
					&& !inputReserved(player, selected, false, true)) ComboManager.twisterFinish(player, contact);
			return true;
		}
		boolean debugIceWave = "IceWave".equalsIgnoreCase(selected) && ComboManager.canDebugBind(player, profile.getBoundAbility());
		if (wave.acceptsReservedIceWavePunch(debugIceWave ? "PhaseChange" : selected) && profile.canCurrentlyBendWithWeapons()
				&& !CoreAbility.hasAbility(player, RapidPunch.class)) ComboManager.punch(player, contact);
		return true;
	}

	private static boolean allowsComboInput(final Player player, final BendingPlayer bPlayer) {
		return MultiAbilityManager.hasMultiAbilityBound(player) || !inputReserved(player, bPlayer.getBoundAbilityName(), false);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBendingInterrupted(EntityDamageEvent event) {
		if (event.getFinalDamage() <= 0 || GeneralMethods.isFakeEvent(event)
				|| !(event.getEntity() instanceof Player player) || BendingPlayer.isWorldDisabled(player.getWorld())) return;
		Suffocate.interrupt(player);
		Tremorsense.interruptListen(player);
		var sweat = CoreAbility.getAbility(player, SweatLash.class);
		if (sweat != null) sweat.interrupt();
		var rescue = CoreAbility.getAbility(player, UndertowRescue.class);
		if (rescue != null) rescue.interrupt();
		var grab = CoreAbility.getAbility(player, EarthGrab.class);
		if (grab != null) grab.remove();
	}
	@EventHandler(ignoreCancelled = true)
	public void onHungerExhaustion(org.bukkit.event.entity.EntityExhaustionEvent event) {
		if (event.getEntity() instanceof Player player) {
			float amount = event.getExhaustion();
			if (amount > 0 && Float.isFinite(amount)) event.setExhaustion((float)(amount * PassiveHandler.hungerFactor(player)));
		}
	}
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void protectSelectedSource(org.bukkit.event.block.BlockDamageEvent event) {
		if (BlockSource.reservedMiningClick(event.getPlayer(), event.getBlock())
				|| BlockSource.selectsOnPunch(event.getPlayer(), event.getBlock())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockBreak(final BlockBreakEvent event) {
		if (!com.projectsevenhavens.interaction.PermanentTerrain.checking(event)
				&& BlockSource.reservedMiningClick(event.getPlayer(), event.getBlock())) {
			event.setCancelled(true);
			return;
		}
		if (BendingPlayer.isWorldDisabled(event.getBlock().getWorld())) {
			return;
		}

		final Block block = event.getBlock();
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) return;
		final String abil = bPlayer.getBoundAbilityName();
		CoreAbility ability;

		if (bPlayer.isElementToggled(Element.EARTH) && bPlayer.isPassiveToggled(Element.EARTH)) {
			Tremorsense tremorsense = CoreAbility.getAbility(player, Tremorsense.class);
			if (tremorsense != null) {
				if (block.equals(tremorsense.getBlock())) {
					if (!tremorsense.canBreak()) {
						tremorsense.setUpBreaking();
						event.setCancelled(true);
					}
				}
			}
		}

		if (bPlayer.isElementToggled(Element.WATER) && bPlayer.isToggled()) {
			if (abil != null && abil.equalsIgnoreCase("Surge")) {
				ability = CoreAbility.getAbility(SurgeWall.class);
			} else if (abil != null && abil.equalsIgnoreCase("Torrent")) {
				ability = CoreAbility.getAbility(Torrent.class);
			} else if (abil != null && abil.equalsIgnoreCase("WaterSpout")) {
				ability = CoreAbility.getAbility(WaterSpoutWave.class);
			} else {
				ability = CoreAbility.getAbility(abil);
			}

			if (ability instanceof WaterAbility waterAbility && !waterAbility.allowBreakPlants() && WaterAbility.isPlant(block) && WaterAbility.isPlantbendable(player, block.getType(), false)) {
				event.setCancelled(true);
				return;
			}
		}

		final EarthBlast blast = EarthBlast.getBlastFromSource(block);
		if (blast != null) {
			blast.remove();
		}

		if (PhaseChange.getFrozenBlocksAsBlock().contains(block)) {
			if (PhaseChange.thaw(block)) {
				event.setCancelled(true);
			}
		} else if (SurgeWall.getWallBlocks().containsKey(block)) {
			event.setCancelled(true);
		} else if (!SurgeWave.canThaw(block)) {
			SurgeWave.thaw(block);
			event.setCancelled(true);
		} else if (LavaFlow.isLavaFlowBlock(block)) {
			if (LavaFlow.removeBlock(block)) event.setCancelled(true);
		} else if (EarthAbility.getMovedEarth().containsKey(block)) {
			return; // Retire the restore record only once protection handlers have accepted the break.
		} else if (TempBlock.ownsForEdit(block)) {
			event.setCancelled(true);
			TempBlock.revertBlock(block, Material.AIR);
		} else if (DensityShift.isPassiveSand(block)) {
			DensityShift.revertSand(block);
		} else if (WaterBubble.isAir(block)) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockFlowTo(final BlockFromToEvent event) {
		final Block toblock = event.getToBlock();
		final Block fromblock = event.getBlock();
		TempBlock from = TempBlock.get(fromblock);
		if (TempBlock.owns(toblock) || TempBlock.owns(fromblock) && (from == null || !from.allowsOutflow())) {
			event.setCancelled(true);
			return;
		}
		if (BendingPlayer.isWorldDisabled(fromblock.getWorld())) return;

		if (ElementalAbility.isLava(fromblock)) {
			event.setCancelled(!EarthPassive.canFlowFromTo(fromblock, toblock));
		} else if (ElementalAbility.isWater(fromblock)) {
			event.setCancelled(WaterBubble.isAir(toblock) || !WaterManipulation.canFlowFromTo(fromblock, toblock));
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onFluidLevelChange(final FluidLevelChangeEvent event) {
		Block block = event.getBlock();
		// A saved cell can outlast the cast, the player's session and even a world toggle.
		if (TempBlock.owns(block) || (!BendingPlayer.isWorldDisabled(block.getWorld()) && TempBlock.isTouchingTempBlock(block))) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockForm(final BlockFormEvent event) {
		Block block = event.getBlock();
		if (TempBlock.owns(block)) {
			event.setCancelled(true);
			return;
		}
		if (BendingPlayer.isWorldDisabled(block.getWorld())) return;
		if (!WaterManipulation.canPhysicsChange(block) || !EarthPassive.canPhysicsChange(block)) {
			event.setCancelled(true);
			return;
		}

		if (block.getType().name().endsWith("_CONCRETE_POWDER")) {
			boolean marked = true;
			for (final BlockFace face : GeneralMethods.ADJACENT_FACES) {
				final Block relative = block.getRelative(face);
				if (relative.getType() == Material.WATER && !TempBlock.isTempBlock(relative)) {
					marked = false; // if there is any normal water around it, prevent it.
					break;
				}
			}

			if (marked) {
				event.setCancelled(true);
			}
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockMeltEvent(final BlockFadeEvent event) {
		final Block block = event.getBlock();
		if (TempBlock.owns(block)) {
			event.setCancelled(true);
			return;
		}
		if (block.getType() != Material.FIRE) {
			event.setCancelled(!WaterManipulation.canPhysicsChange(block)
				|| !EarthPassive.canPhysicsChange(block)
				|| PhaseChange.getFrozenBlocksAsBlock().contains(block)
				|| !SurgeWave.canThaw(block)
				|| !Torrent.canThaw(block));
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockPhysics(final BlockPhysicsEvent event) {
		final Block block = event.getBlock();
		if (TempBlock.owns(block) || !WaterManipulation.canPhysicsChange(block) || !EarthPassive.canPhysicsChange(block) || EarthAbility.getPreventPhysicsBlocks().contains(block)) {
			event.setCancelled(true);
			return;
		}

		// If there is a TempBlock of Air below gravity affected blocks, prevent it from updating.
		Material type = block.getType();
		if (!(type == Material.SAND || type == Material.RED_SAND || type == Material.GRAVEL || type == Material.ANVIL || type == Material.DRAGON_EGG)) {
			return;
		}

		Block below = block.getRelative(BlockFace.DOWN);
		if (ElementalAbility.isAir(below.getType()) && TempBlock.isTempBlock(below)) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockPlace(final BlockPlaceEvent event) {
		final Player player = event.getPlayer();
		if (MovementHandler.isStopped(player) || Bloodbending.isBloodbent(player) || Suffocate.isBreathbent(player)) {
			event.setCancelled(true);
			return;
		}

		//Stop combos from triggering from placing blocks.
		//The block place method triggers AFTER interactions, so we have to remove
		//triggers that have already been added.
		if (!com.projectsevenhavens.interaction.PermanentTerrain.checking(event))
			ComboManager.removeRecentType(player, ClickType.RIGHT_CLICK_BLOCK);

	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void confirmedPlacement(final BlockPlaceEvent event) {
		if (com.projectsevenhavens.interaction.PermanentTerrain.checking(event)) return;
		if (!event.canBuild()) return;
		Material heldType = event.getItemInHand().getType();
		if (heldType == Material.FLINT_AND_STEEL || heldType == Material.FIRE_CHARGE) return;
		if (event instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi) {
			for (var state : multi.getReplacedBlockStates()) confirmPlacedCell(state.getBlock());
		} else confirmPlacedCell(event.getBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void confirmedBucketPlacement(org.bukkit.event.player.PlayerBucketEmptyEvent event) {
		confirmPlacedCell(event.getBlock());
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void protectBorrowedFluid(org.bukkit.event.player.PlayerBucketFillEvent event) {
		if (TempBlock.ownsForEdit(event.getBlock())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void confirmedBucketFill(org.bukkit.event.player.PlayerBucketFillEvent event) {
		PlantRegrowth.edited(event.getBlock());
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void protectDispenserTarget(org.bukkit.event.block.BlockDispenseEvent event) {
		Material item = event.getItem().getType();
		if (item != Material.BUCKET && (item == Material.MILK_BUCKET || !item.name().endsWith("_BUCKET"))) return;
		Block dispenser = event.getBlock();
		if (dispenser.getType() != Material.DISPENSER
				|| !(dispenser.getBlockData() instanceof org.bukkit.block.data.Directional directional)) return;
		Block target = dispenser.getRelative(directional.getFacing());
		if (TempBlock.ownsForEdit(target)) event.setCancelled(true);
	}

	private static void confirmPlacedCell(Block block) {
		PlantRegrowth.edited(block);
		EarthAbility.placedBlock(block);
		TempBlock.removeBlock(block);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onElementChange(final PlayerChangeElementEvent event) {
		refreshAfterElementEdit(event.getTarget());
	}

	// The event is sent before the edit so other plugins can veto it. Read the committed
	// profile once on the next tick, including bulk grants and their child elements.
	private void refreshAfterElementEdit(org.bukkit.OfflinePlayer target) {
		if (!Bukkit.isPrimaryThread()) {
			Bukkit.getScheduler().runTask(plugin, () -> refreshAfterElementEdit(target));
			return;
		}
		Player player = target.getPlayer();
		if (player == null || !pendingElementRefresh.add(player.getUniqueId())) return;
		Bukkit.getScheduler().runTask(plugin, () -> {
			pendingElementRefresh.remove(player.getUniqueId());
			if (!player.isOnline()) return;
			BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
			if (profile == null || profile.getPlayer() != player) return;
			profile.updateDisplayPrefix();
			BendingBoardManager.updateAllSlots(player);
			PassiveManager.registerPassives(player);
			FirePassive.handle(player);
		});
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onEntityChangeBlockEvent(final EntityChangeBlockEvent event) {
		final Entity entity = event.getEntity();
		boolean disabled = BendingPlayer.isWorldDisabled(event.getBlock().getWorld());
		if (!event.isCancelled() && (TempBlock.owns(event.getBlock()) || !disabled && (MovementHandler.isStopped(entity)
				|| Bloodbending.isBloodbent(entity) || Suffocate.isBreathbent(entity)))) {
			event.setCancelled(true);
		}
		if (!(entity instanceof FallingBlock fallingBlock)) return;
		if (LavaSurge.getAllFallingBlocks().remove(fallingBlock)) event.setCancelled(true);
		TempFallingBlock tracked = TempFallingBlock.get(fallingBlock);
		if (tracked == null) return;
		// A temporary falling block must never fall through to a vanilla placement,
		// including when the destination is disabled or a placement listener fails.
		boolean mayPlace = !disabled && !event.isCancelled();
		event.setCancelled(true);
		try {
			if (mayPlace) tracked.tryPlace();
		} finally {
			tracked.remove();
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityCombust(final EntityCombustEvent event) {
		final Entity entity = event.getEntity();
		if (!(entity instanceof LivingEntity)) {
			return;
		}
		final Block block = entity.getLocation().getBlock();
		final Player source = FireAbility.getSourcePlayers().get(block);
		if (source != null) {
			new FireDamageTimer(entity, source, FireAbility.getFlameSource(block), false);
		}
	}

	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onEntityDamageByBlock(final EntityDamageByBlockEvent event) {
		// Lava is attributed once at NORMAL, including contact events without a damager block.
		if (event.getCause() != DamageCause.LAVA) handleTempBlockDamage(event, event.getDamager(), event.getDamage());
	}

	private static void handleTempBlockDamage(final EntityDamageEvent event, final Block block, final double damage) {
		//Fix for MythicLib firing false EntityDamageEvents to test its own stuff
		if (block == null || BendingPlayer.isWorldDisabled(block.getWorld()) || GeneralMethods.isFakeEvent(event)) {
			return;
		}

		final TempBlock tempBlock = TempBlock.get(block);
		if (tempBlock == null) {
			return;
		}

		if (EarthAbility.isEarthbendable(block.getType(), true, true, true) && GeneralMethods.isSolid(block)) {
			event.setCancelled(true);
			return;
		}

		if (event.getCause() == DamageCause.LAVA && EarthAbility.isLava(block)) {
			tempBlock.getAbility().ifPresent(ability -> {
				if (ability instanceof LavaFlow && (event.getEntity().equals(ability.getPlayer())
						|| GeneralMethods.isRegionProtectedFromBuild(ability, event.getEntity().getLocation()))) {
					event.setCancelled(true);
					return;
				}
				new FireDamageTimer(event.getEntity(), ability.getPlayer(), ability, true);
				event.setCancelled(true);
				FireDamageTimer.dealFlameDamage(event.getEntity(), ability instanceof LavaFlow ? ConfigManager.getConfig().getDouble("Abilities.Earth.LavaFlow.ContactDamage", 4) : damage);
			});
			return;
		}

		if (!tempBlock.canSuffocate()) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onEntityDamageEvent(final EntityDamageEvent event) {
		final Entity entity = event.getEntity();
		final Entity source = event.getDamageSource().getCausingEntity();
		// MythicLib also fires synthetic events to probe damage, with no combat taking place.
		final boolean fakeEvent = GeneralMethods.isFakeEvent(event);
		final boolean combat = !fakeEvent && !event.isCancelled() && event.getDamage() > 0
				&& entity instanceof LivingEntity && source != null && !source.equals(entity);
		double multiplier = 1;
		if (entity instanceof Player defender) {
			EarthArmor armor = CoreAbility.getAbility(defender, EarthArmor.class);
			if (combat && armor != null && armor.isFormed()) {
				double reduced = armor.ward(event);
				if (reduced <= 0) {
					event.setDamage(0);
					return;
				}
				multiplier *= reduced / event.getDamage();
			}
			if (combat) {
				BendingPlayer bending = BendingPlayer.getBendingPlayer(defender);
				if (bending != null && bending.getStance() instanceof WarriorStance stance) multiplier *= stance.damageMultiplier(false);
			}
		}
		if (combat && source instanceof Player attacker && entity instanceof LivingEntity target) {
			BendingPlayer bending = BendingPlayer.getBendingPlayer(attacker);
			double stance = bending != null && bending.getStance() instanceof WarriorStance warrior
					? warrior.damageMultiplier(true) : 1;
			double rage = Berserker.outgoingMultiplier(attacker, target);
			multiplier *= Math.min(1, stance) * Math.max(rage, stance);
		}
		if (multiplier != 1) event.setDamage(event.getDamage() * multiplier);
		double damage = event.getDamage();

		if (fakeEvent) return;

		if (entity instanceof Player && event.getCause() == DamageCause.ENTITY_ATTACK
				&& event.getDamage(EntityDamageEvent.DamageModifier.BASE) == 0
				&& event.getFinalDamage() == 0) {
			return;
		}

		if (BendingPlayer.isWorldDisabled(entity.getWorld())) {
			return;
		}

		if (event.getCause() == DamageCause.FIRE && FireAbility.getSourcePlayers().containsKey(entity.getLocation().getBlock())) {
			Block flame = entity.getLocation().getBlock();
			new FireDamageTimer(entity, FireAbility.getSourcePlayers().get(flame), FireAbility.getFlameSource(flame), true);
		}
		
		if (event.getCause() == DamageCause.FIRE_TICK && FireDamageTimer.isEnflamed(entity)) {
			event.setCancelled(true);
			FireDamageTimer.dealFlameDamage(entity, damage);
		}

		if (event.getCause() == DamageCause.LAVA && !event.isCancelled() && !LavaFlow.handleOwnedContact(event)) {
			Block block = event instanceof EntityDamageByBlockEvent byBlock ? byBlock.getDamager() : null;
			if (block == null || !TempBlock.isTempBlock(block)) {
				block = entity instanceof LivingEntity living ? living.getEyeLocation().getBlock() : entity.getLocation().getBlock();
			}
			handleTempBlockDamage(event, block, damage);
		}


		if (entity instanceof Player player) {
            final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			if (bPlayer == null || !bPlayer.canBendInWorld()) {
				return;
			}

			if (event.getCause() == DamageCause.FLY_INTO_WALL && poweredJet(player)) {
				event.setCancelled(true);
			}

		}
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void observeBendingDamage(EntityDamageEvent event) {
		if (event.getEntity() instanceof LivingEntity victim && DamageHandler.isReceivingDamage(victim)
				&& !GeneralMethods.isFakeEvent(event)) DamageHandler.observeDamage(event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onEntityDamageEventArmorIgnore(final EntityDamageEvent event) {
		if (DamageHandler.ignoreArmor(event.getEntity()) && !GeneralMethods.isFakeEvent(event)) {
			DamageHandler.entityDamageCallback(event);
		}
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void onConfirmedDeath(EntityDeathEvent event) {
		DamageHandler.confirmDeath(event.getEntity());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void releaseOnDeath(EntityDeathEvent event) {
		MovementHandler.release(event.getEntity());
		com.projectsevenhavens.util.FootRestraint.release(event.getEntity().getUniqueId());
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityDeath(final EntityDeathEvent event) {
		LivingEntity entity = event.getEntity();
		List<ItemStack> drops = event.getDrops();
		if (TempArmor.hasTempArmor(entity)) {
			for (final TempArmor tempArmor : List.copyOf(TempArmor.getTempArmorList(entity))) {
				tempArmor.revert(drops, event instanceof PlayerDeathEvent death && death.getKeepInventory());
			}

			if (MetalClips.isControlled(entity)) {
				MetalClips.removeControlledEnitity(entity);
			}
		}

		if (BENDING_ENTITY_DEATH.remove(entity) instanceof CoreAbility ability && (ability instanceof FireAbility || FireDamageTimer.isEnflamed(entity))) {
			final List<ItemStack> newDrops = new ArrayList<>(drops.size());
			for (ItemStack drop : drops) {
				if (drop.hasItemMeta()) { newDrops.add(drop); continue; }
				newDrops.add(switch(drop.getType()) {
					case BEEF -> new ItemStack(Material.COOKED_BEEF, drop.getAmount());
					case SALMON -> new ItemStack(Material.COOKED_SALMON, drop.getAmount());
					case CHICKEN -> new ItemStack(Material.COOKED_CHICKEN, drop.getAmount());
					case PORKCHOP -> new ItemStack(Material.COOKED_PORKCHOP, drop.getAmount());
					case MUTTON -> new ItemStack(Material.COOKED_MUTTON, drop.getAmount());
					case RABBIT -> new ItemStack(Material.COOKED_RABBIT, drop.getAmount());
					case COD -> new ItemStack(Material.COOKED_COD, drop.getAmount());
					default -> drop;
				});
			}
			drops.clear();
			drops.addAll(newDrops);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void preventTemporaryHarvest(BlockBreakEvent event) {
		if (TempBlock.ownsForEdit(event.getBlock())) {
			// The normal bending handler can be skipped while a profile is loading.
			// Drops alone cannot protect the underlying block from being replaced by air.
			event.setCancelled(true);
			event.setDropItems(false);
			event.setExpToDrop(0);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void preventTemporaryDrops(org.bukkit.event.block.BlockDropItemEvent event) {
		if (TempBlock.ownsForEdit(event.getBlock(), event.getBlockState().getBlockData())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onTemporarySpread(org.bukkit.event.block.BlockSpreadEvent event) {
		if (TempBlock.owns(event.getBlock()) || TempBlock.owns(event.getSource())
				|| PlantRegrowth.awaitingRegrowth(event.getBlock())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void shieldExplosion(EntityExplodeEvent event) {
		event.blockList().removeIf(TempBlock::ownsForEdit);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void shieldBlockExplosion(org.bukkit.event.block.BlockExplodeEvent event) {
		event.blockList().removeIf(TempBlock::ownsForEdit);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void confirmedBreak(final BlockBreakEvent event) {
		if (com.projectsevenhavens.interaction.PermanentTerrain.checking(event)) return;
		PlantRegrowth.edited(event.getBlock());
		if (!BendingPlayer.isWorldDisabled(event.getBlock().getWorld())) EarthAbility.removeRevertIndex(event.getBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onEntityExplode(final EntityExplodeEvent event) {
		var blast = FireBlastCharged.getFireball(event.getEntity());
		if (blast != null) com.projectsevenhavens.interaction.ExplosionDebris.afterExplosion(blast, event);
		confirmedExplosion(event.blockList());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockExplode(final org.bukkit.event.block.BlockExplodeEvent event) {
		confirmedExplosion(event.blockList());
	}

	private static void confirmedExplosion(List<Block> blocks) {
		for (final Block block : blocks) {
			if (TempBlock.ownsForEdit(block)) continue;
			PlantRegrowth.edited(block);
			final EarthBlast blast = EarthBlast.getBlastFromSource(block);

			if (blast != null) {
				blast.remove();
			}

			if (PhaseChange.getFrozenBlocksAsBlock().contains(block)) {
				PhaseChange.thaw(block);
			}

			if (SurgeWall.getWallBlocks().containsKey(block)) {
				block.setType(Material.AIR);
			}

			if (!SurgeWave.canThaw(block)) {
				SurgeWave.thaw(block);
			}

			if (EarthAbility.getMovedEarth().containsKey(block)) {
				EarthAbility.removeRevertIndex(block);
			}
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityExplodeEvent(final EntityExplodeEvent event) {
		handleMovementRestriction(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityInteractEvent(final EntityInteractEvent event) {
		handleMovementRestriction(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityProjectileLaunchEvent(final ProjectileLaunchEvent event) {
		handleMovementRestriction(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityShootBowEvent(final EntityShootBowEvent event) {
		handleMovementRestriction(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityTransform(final EntityTransformEvent event) {
		if (event.getTransformReason() == EntityTransformEvent.TransformReason.SPLIT && event.getEntity() instanceof org.bukkit.entity.Slime) {
			handleMovementRestriction(event);
		}
	}

	/*@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntitySuffocatedByTempBlocks(final EntityDamageEvent event) {
		if (event.getCause() == DamageCause.SUFFOCATION) {
			if (TempBlock.isTempBlock(event.getEntity().getLocation().add(0, 1, 0).getBlock())) {
				event.setCancelled(true);
			}
		}
	}*/

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityTarget(final EntityTargetEvent event) {
		handleMovementRestriction(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityTargetLiving(final EntityTargetLivingEntityEvent event) {
		handleMovementRestriction(event);
	}

	private <E extends EntityEvent & Cancellable> void handleMovementRestriction(E event) {
		final Entity entity = event.getEntity();
		if (!BendingPlayer.isWorldDisabled(entity.getWorld())) {
			if (MovementHandler.isStopped(entity) || Bloodbending.isBloodbent(entity) || Suffocate.isBreathbent(entity)) event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityTeleportEvent(final EntityTeleportEvent event) {
		final Entity entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld())) {
			return;
		}

		if (entity instanceof LivingEntity livingEntity && MetalClips.isActivelyControlled(livingEntity)) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onConfirmedEntityTeleport(final EntityTeleportEvent event) {
		final Entity entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld())) return;
		if (entity instanceof LivingEntity livingEntity) {
			if (MetalClips.isControlled(livingEntity)) MetalClips.removeControlledEnitity(livingEntity);
			for (final TempArmor armor : List.copyOf(TempArmor.getTempArmorList(livingEntity))) armor.revert();
		}
		if (entity instanceof Player player) {
			EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
			if (armor != null) armor.remove();
		}
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void beforeVelocity(org.bukkit.event.player.PlayerVelocityEvent event) {
		com.projectsevenhavens.airbending.AirWallImpact.velocityBefore(event);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void afterVelocity(org.bukkit.event.player.PlayerVelocityEvent event) {
		com.projectsevenhavens.airbending.AirWallImpact.velocityAfter(event);
	}

	@EventHandler
	public void onHorizontalCollision(final HorizontalVelocityChangeEvent event) {
		if (event.getEntity() == event.getInstigator() || !(event.getEntity() instanceof LivingEntity)) {
			return;
		}

		final double minimumDistance = plugin.getConfig().getDouble("Properties.HorizontalCollisionPhysics.WallDamageMinimumDistance");
		final double maxDamage = plugin.getConfig().getDouble("Properties.HorizontalCollisionPhysics.WallDamageCap");
		final double damage = ((event.getDistanceTraveled() - minimumDistance) < 0 ? 0 : event.getDistanceTraveled() - minimumDistance) / (event.getDifference().length());
		if (damage > 0) {
			DamageHandler.damageEntity(event.getEntity(), Math.min(damage, maxDamage), event.getAbility());
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onInventoryClick(final InventoryClickEvent event) {
		if (MetalClips.isActivelyControlled(event.getWhoClicked())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onEntityBendingDeath(final EntityBendingDeathEvent event) {
		Entity entity = event.getEntity();
		Player attacker = event.getAttacker();
		Ability ability = event.getAbility();
		String abilityName = ability.getName();
		CoreAbility coreAbility = CoreAbility.getAbility(abilityName);
		BENDING_ENTITY_DEATH.put(entity, ability);
		Bukkit.getScheduler().runTask(plugin, () -> BENDING_ENTITY_DEATH.remove(entity, ability));

		if (entity instanceof Player player) {
			if (ConfigManager.languageConfig.get().getBoolean("DeathMessages.Enabled")) {
				BENDING_PLAYER_DEATH.put(player, Pair.of(ability.getElement().getColor() + abilityName, attacker));
				Bukkit.getScheduler().runTaskLater(plugin, () -> BENDING_PLAYER_DEATH.remove(player), 20L);
			}
			if (attacker != null && coreAbility != null && ProjectSevenHavens.isStatisticsEnabled()) {
				StatisticsMethods.addStatisticAbility(attacker.getUniqueId(), coreAbility, com.projectsevenhavens.util.Statistic.PLAYER_KILLS, 1);
			}
		}
		if (attacker != null && coreAbility != null && ProjectSevenHavens.isStatisticsEnabled()) {
			StatisticsMethods.addStatisticAbility(attacker.getUniqueId(), coreAbility, com.projectsevenhavens.util.Statistic.TOTAL_KILLS, 1);
		}
	}

	/** @deprecated The single registered chat handler is SpiritBendingListener. */
	@Deprecated
	public void onPlayerChat(final AsyncPlayerChatEvent event) {
		com.projectsevenhavens.spirit.listeners.SpiritBendingListener.format(event);
	}

	private static boolean poweredJet(Player player) {
		var jet = CoreAbility.getAbility(player, FireJet.class);
		var ski = CoreAbility.getAbility(player, FireSki.class);
		return (jet != null && jet.isFlying()) || (ski != null && ski.isFlying());
	}

	public static boolean supportedByFlight(Player player) {
		return poweredJet(player) || CoreAbility.hasAbility(player, AirScooter.class) || CoreAbility.hasAbility(player, AirSpout.class)
				|| FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId());
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDamage(final EntityDamageEvent event) {
		if (BendingPlayer.isWorldDisabled(event.getEntity().getWorld()) || GeneralMethods.isFakeEvent(event) || !(event.getEntity() instanceof Player player)) {
			return;
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || bPlayer.isChiBlocked()) {
			return;
		}

		DamageCause cause = event.getCause();
		String boundAbility = bPlayer.getBoundAbilityName();

		if (cause == DamageCause.FALL && supportedByFlight(player)) {
			Shockwave.forgetLanding(player);
			event.setCancelled(true);
			return;
		}

		if (cause == DamageCause.FALL) {
			if (bPlayer.hasElement(Element.EARTH)) {
				if (boundAbility.equalsIgnoreCase("Shockwave")) {
					new Shockwave(player, true);
				} else if (boundAbility.equalsIgnoreCase("Catapult")) {
					new EarthPillars(player, true);
				}
			}

			if (bPlayer.hasElement(Element.AIR)) {
				if (boundAbility.equalsIgnoreCase("AirBurst")) {
					new AirBurst(player, true);
				}
			}

			List<CoreAbility> damagePrevention = java.util.Arrays.asList(
					CoreAbility.getAbility(GracefulDescent.class),
					CoreAbility.getAbility(DensityShift.class),
					CoreAbility.getAbility(HydroSink.class)
			);
			for (CoreAbility ability : damagePrevention) {
				if (ability != null && ability.isEnabled() && bPlayer.hasElement(ability.getElement()) && bPlayer.canBendPassive(ability) && bPlayer.canUsePassive(ability) && PassiveManager.hasPassive(player, ability)) {
					boolean cancelled = switch (ability) {
						case DensityShift ignored -> DensityShift.softenLanding(player);
						case HydroSink ignored -> HydroSink.applyNoFall(player);

						default -> true;
					};
					if (cancelled) {
						event.setCancelled(true);
						break;
					}
				}
			}

			if (!event.isCancelled()) {
				double factor = com.projectsevenhavens.spirit.listeners.Passives.fallMultiplier(bPlayer);
				CoreAbility acrobatics = CoreAbility.getAbility(Acrobatics.class);
				if (acrobatics != null && bPlayer.canBendPassive(acrobatics) && bPlayer.canUsePassive(acrobatics)
						&& PassiveManager.hasPassive(player, acrobatics)) {
					double reduction = Acrobatics.getFallReductionFactor();
					if (Double.isFinite(reduction)) factor = Math.min(factor, 1 - Math.clamp(reduction, 0, 1));
				}
				if (factor < 1) event.setDamage(event.getDamage() * factor);
				if (factor <= 0) event.setCancelled(true);
				final Flight flight = Manager.getManager(FlightHandler.class).getInstance(player);
				if (flight != null && flight.getPlayer() == flight.getSource()) {
					event.setCancelled(true);
				}
			}
		}

		CoreAbility heatControl = CoreAbility.getAbility(HeatControl.class);
		if ((cause == DamageCause.FIRE || cause == DamageCause.FIRE_TICK) && heatControl != null && bPlayer.hasElement(Element.FIRE) && bPlayer.canBendPassive(heatControl) && bPlayer.canUsePassive(heatControl)) {
			if (!HeatControl.canBurn(player)) event.setCancelled(true);
		}

		if (cause == DamageCause.SUFFOCATION && bPlayer.hasElement(Element.EARTH) && TempBlock.isTempBlock(player.getEyeLocation().getBlock())) {
			event.setDamage(0D);
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHealingPotionChanged(org.bukkit.event.entity.EntityPotionEffectEvent event) {
		HealingWaters.potionChanged(event);
		EarthArmor.absorptionChanged(event);
		SpiritBuffs.potionChanged(event);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void finishEarthWard(EntityDamageEvent event) {
		EarthArmor.finishWard(event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerDamageFinal(EntityDamageEvent event) {
		if (event.getEntity() instanceof Player player) {
			final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			final EarthArmor earthArmor = CoreAbility.getAbility(player, EarthArmor.class);
			if (earthArmor != null) {
				earthArmor.updateAbsorbtion();
			}

			//Check if AvatarState will save them from death, or if AvatarState should activate due to low health
			if (bPlayer != null && AvatarState.activateLowHealth(bPlayer, event.getFinalDamage(), event.getFinalDamage() >= player.getHealth())) {
				event.setDamage(0D);
				event.setCancelled(true);
			}
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCommittedCombustionHit(EntityDamageEvent event) {
		if (event.getEntity() instanceof Player player) {
			if (event.getFinalDamage() > 0) {
				Combustion charge = CoreAbility.getAbility(player, Combustion.class);
				if (charge != null) charge.destabilize();
			}
		}
	}

	// Remember even a vetoed attack. The matching arm swing must not acquire a different
	// target through the empty-swing fallback on the same game tick.
	@EventHandler(priority = EventPriority.LOWEST)
	public void rememberContact(EntityDamageByEntityEvent event) {
		if (event.getCause() != DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player player)
				|| event.getEntity() instanceof LivingEntity target && DamageHandler.isReceivingDamage(target)
				|| GeneralMethods.isFakeEvent(event) || BendingPlayer.isWorldDisabled(player.getWorld())) return;
		var profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return;
		var selected = profile.getBoundAbility();
		if (selected instanceof QuickStrike || selected instanceof SwiftKick || selected instanceof RapidPunch || selected instanceof RopeArrow
				|| selected instanceof com.projectsevenhavens.chiblocking.Backstab
				|| selected instanceof com.projectsevenhavens.chiblocking.Jab
				|| selected instanceof com.projectsevenhavens.chiblocking.NinjaStance
				|| selected instanceof com.projectsevenhavens.ability.ComboAbility
				|| selected instanceof com.projectsevenhavens.spirit.ability.light.Lumen) {
			MELEE_CONTACTS.put(player.getUniqueId(), CoreAbility.getCurrentTick());
			ChiContact.discardAim(player);
			com.projectsevenhavens.spirit.ability.light.Lumen.discardAim(player);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDamageByPlayer(final EntityDamageByEntityEvent event) {
		final Entity source = event.getDamager();
		final Entity entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld()) || GeneralMethods.isFakeEvent(event)) {
			return;
		}

		final FireBlastCharged fireball = FireBlastCharged.getFireball(source);
		if (fireball != null) {
			event.setCancelled(true);
			fireball.dealDamage(entity);
			return;
		}

		if (MovementHandler.blocksAttacks(source)) {
			event.setCancelled(true);
			return;
		}

	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBendingMelee(final EntityDamageByEntityEvent event) {
		final Entity source = event.getDamager();
		final Entity entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld()) || GeneralMethods.isFakeEvent(event)
				|| MovementHandler.blocksAttacks(source)) return;
		// Stop DamageHandler causing this event to fire infinitely
		if (entity instanceof LivingEntity livingEntity && DamageHandler.isReceivingDamage(livingEntity)) {
			return;
		}
		if (event.getCause() != DamageCause.ENTITY_ATTACK || !(source instanceof Player sourcePlayer)) {
            return;
        }

        if (BloodInputs.resist(sourcePlayer)) {
            event.setCancelled(true);
            return;
        }
        if (BloodInputs.held(sourcePlayer)) return;
        final BendingPlayer bPLayer = BendingPlayer.getBendingPlayer(sourcePlayer);
        if (bPLayer == null) {
            return;
        }

		if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(sourcePlayer)
				|| com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(sourcePlayer)) return;
		if (!spiritInputReserved(sourcePlayer, bPLayer.getBoundAbilityName())) ChatUtil.castInput(sourcePlayer);
		if (bPLayer.isChiBlocked() || Suffocate.isBreathbent(sourcePlayer)
				|| Bloodbending.isBloodbent(sourcePlayer) && !"AvatarState".equalsIgnoreCase(bPLayer.getBoundAbilityName())) return;
		if (CooperativeMove.punch(sourcePlayer, bPLayer)) {
			MELEE_CONTACTS.put(sourcePlayer.getUniqueId(), CoreAbility.getCurrentTick());
			ChatUtil.discardInput(sourcePlayer);
			event.setCancelled(true);
			return;
		}
		if (reservedPunch(sourcePlayer, bPLayer, entity instanceof LivingEntity)) {
			ChatUtil.discardInput(sourcePlayer);
			return;
		}
		BlockSource.update(sourcePlayer, ClickType.LEFT_CLICK);
		final boolean chi = !spiritInputReserved(sourcePlayer, bPLayer.getBoundAbilityName())
				&& bPLayer.canCurrentlyBendWithWeapons() && bPLayer.isElementToggled(Element.CHI);
		final CoreAbility ability = bPLayer.getBoundAbility();
		boolean chiCombo = ability instanceof QuickStrike || ability instanceof SwiftKick;
		boolean consumed = chi && entity instanceof LivingEntity && chiCombo && ComboManager.addChiContact(sourcePlayer, entity);
		if (consumed) {
			ChatUtil.discardInput(sourcePlayer);
			event.setCancelled(true);
			return;
		}
		if (!chiCombo && bPLayer.canCurrentlyBendWithWeapons() && allowsComboInput(sourcePlayer, bPLayer)
				&& ComboManager.punch(sourcePlayer, entity instanceof LivingEntity ? entity : null)) {
			MELEE_CONTACTS.put(sourcePlayer.getUniqueId(), CoreAbility.getCurrentTick());
			if (ability instanceof com.projectsevenhavens.chiblocking.combo.Immobilize) event.setCancelled(true);
			ChatUtil.discardInput(sourcePlayer);
			return;
		}
		if (chi && ability instanceof ChiAbility && bPLayer.canBend(ability)) {
			if (ability instanceof QuickStrike) {
				QuickStrike strike = new QuickStrike(sourcePlayer, entity);
				if (strike.isStarted() && !strike.isRemoved()) event.setCancelled(true);
			} else if (ability instanceof SwiftKick) {
				SwiftKick strike = new SwiftKick(sourcePlayer, entity);
				if (strike.isStarted()) event.setCancelled(true);
			} else if (ability instanceof RapidPunch) {
				RapidPunch strike = new RapidPunch(sourcePlayer, entity);
				if (strike.isStarted() && !strike.isRemoved()) event.setCancelled(true);
			} else if (ability instanceof com.projectsevenhavens.chiblocking.Backstab && entity instanceof LivingEntity victim
					&& new com.projectsevenhavens.chiblocking.Backstab(sourcePlayer, victim).replacesMelee()) {
				event.setCancelled(true);
			}
		}

		PlayerSwingEvent swingEvent = new PlayerSwingEvent(sourcePlayer, entity); //Allow addons to handle a swing without
		Bukkit.getPluginManager().callEvent(swingEvent);                  //needing to repeat the checks above themselves
		if (swingEvent.isCancelled()) {
			event.setCancelled(true);
		}
    }

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCommittedChiHit(final EntityDamageByEntityEvent event) {
		if (event.getCause() != DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player source)
				|| !(event.getEntity() instanceof LivingEntity target) || !(event.getFinalDamage() > 0)
				|| GeneralMethods.isFakeEvent(event) || DamageHandler.isReceivingDamage(target)
				|| BendingPlayer.isWorldDisabled(target.getWorld())) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
		if (profile == null || !profile.canBendInWorld()) return;
		if (MultiAbilityManager.hasMultiAbilityBound(source)
				|| com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(source)
				|| com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(source)) return;
		if (useBlocked(source) || spiritInputReserved(source, profile.getBoundAbilityName()) || !profile.isElementToggled(Element.CHI)) return;
		if (profile.getBoundAbility() instanceof Paralyze ability && profile.canCurrentlyBendWithWeapons() && profile.canBend(ability)) {
			new Paralyze(source, target);
		} else if (target instanceof Player victim && ChiPassive.canBlockOnContact(profile, source, victim)
				&& ChiPassive.willChiBlock(source, victim)) {
			ChiPassive.blockChi(victim);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDeath(final PlayerDeathEvent event) {
		Player player = event.getEntity();
		var converted = BendingPlayer.getBendingPlayer(player);
		if (converted != null) converted.spiritSwitch().restore();
		endBoundInputs(player);
		com.projectsevenhavens.waterbending.util.WaterReturn.discardRecoveredWater(player);
		if (event.getKeepInventory()) {
			for (final TempArmor armor : List.copyOf(TempArmor.getTempArmorList(player))) {
				armor.revert(event.getDrops(), true);
			}
			// Do nothing further. TempArmor drops are handled by the EntityDeath event and not PlayerDeath.
		}

		Pair<String, Player> deathInfo = BENDING_PLAYER_DEATH.remove(player);
		if (deathInfo != null) {
			final String ability = deathInfo.getLeft();
			final Player killer = deathInfo.getRight();
			if (killer == null) {
				return;
			}
			final String tempAbility = ChatColor.stripColor(ability).replaceAll(" ", "");
			final CoreAbility coreAbil = CoreAbility.getAbility(tempAbility);
			String deathMessage = ConfigManager.languageConfig.get().getString("DeathMessages.Default");
			Element element = coreAbil != null ? coreAbil.getElement() : null;
			
			if (element != null && HorizontalVelocityTracker.hasBeenDamagedByHorizontalVelocity(player) && Arrays.asList(HorizontalVelocityTracker.abils).contains(tempAbility)) {
				if (ConfigManager.languageConfig.get().contains("Abilities." + element.getName() + "." + tempAbility + ".HorizontalVelocityDeath")) {
					deathMessage = ConfigManager.languageConfig.get().getString("Abilities." + element.getName() + "." + tempAbility + ".HorizontalVelocityDeath");
				}
			} else if (element != null) {
				if (element instanceof SubElement subElement) {
					element = subElement.getParentElement();
				}
				if (ConfigManager.languageConfig.get().contains("Abilities." + element.getName() + "." + tempAbility + ".DeathMessage")) {
					deathMessage = ConfigManager.languageConfig.get().getString("Abilities." + element.getName() + "." + tempAbility + ".DeathMessage");
				} else if (ConfigManager.languageConfig.get().contains("Abilities." + element.getName() + ".Combo." + tempAbility + ".DeathMessage")) {
					deathMessage = ConfigManager.languageConfig.get().getString("Abilities." + element.getName() + ".Combo." + tempAbility + ".DeathMessage");
				}
			}
			deathMessage = deathMessage
							.replace("{victim}", event.getEntity().getName())
							.replace("{attacker}", killer.getName())
							.replace("{ability}", ability);

			event.setDeathMessage(deathMessage);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerItemDrop(PlayerDropItemEvent event) {
		Player player = event.getPlayer();
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer != null && bPlayer.getBoundAbility() != null) {
			DROPS.put(player.getUniqueId(), CoreAbility.getCurrentTick());
		}
	}

	// Bukkit can pre-cancel air interactions when there is no vanilla action to perform.
	@EventHandler(priority = EventPriority.HIGHEST)
	public void onComboUseAir(final PlayerInteractEvent event) {
		if (event.getAction() != Action.RIGHT_CLICK_AIR || event.getHand() != EquipmentSlot.HAND) return;
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld() || useBlocked(player) || event.useItemInHand() == Event.Result.DENY
				|| bPlayer.isChiBlocked() || !bPlayer.canCurrentlyBendWithWeapons()) return;
		if (iceInput(player, true)) return;
		var flight = CoreAbility.getAbility(player, FlightMultiAbility.class);
		if (flight != null) {
			flight.requestAimedCarry();
			return;
		}
		if (allowsComboInput(player, bPlayer) && (ComboManager.use(player, ClickType.RIGHT_CLICK, null)
				|| !shieldReservesCast(player, bPlayer.getBoundAbilityName())
				&& WildsControls.handle(bPlayer, WildsInput.Action.USE, null, null))) {
			event.setUseItemInHand(Event.Result.DENY);
			return;
		}
		if ("EarthSmash".equalsIgnoreCase(bPlayer.getBoundAbilityName()) && !spiritInputReserved(player, "EarthSmash")) {
			new EarthSmash(player, ClickType.RIGHT_CLICK);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerInteraction(final PlayerInteractEvent event) {
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld()) {
			return;
		}

		if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
		if (useBlocked(player)) { event.setCancelled(true); return; }
		if (event.getHand() != EquipmentSlot.HAND || bPlayer.isChiBlocked() || !bPlayer.canCurrentlyBendWithWeapons()) return;
		final UUID uuid = player.getUniqueId();
		if (RIGHT_CLICK_INTERACT.add(uuid)) {
			Bukkit.getScheduler().runTaskLater(plugin, () -> RIGHT_CLICK_INTERACT.remove(uuid), 1L);
		}
		if (iceInput(player, true)) return;
		var flight = CoreAbility.getAbility(player, FlightMultiAbility.class);
		if (flight != null) {
			flight.requestAimedCarry();
			return;
		}
		if (!allowsComboInput(player, bPlayer)) return;
		if (ComboManager.use(player, ClickType.RIGHT_CLICK_BLOCK, event.getClickedBlock())
				|| !shieldReservesCast(player, bPlayer.getBoundAbilityName())
				&& WildsControls.handle(bPlayer, WildsInput.Action.USE, null, event.getClickedBlock())) {
			event.setUseItemInHand(Event.Result.DENY);
			event.setUseInteractedBlock(Event.Result.DENY);
			return;
		}
		if ("EarthSmash".equalsIgnoreCase(bPlayer.getBoundAbilityName()) && !shieldReservesCast(player, "EarthSmash"))
			new EarthSmash(player, ClickType.RIGHT_CLICK);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerInteractEntity(final PlayerInteractAtEntityEvent event) {
		interactWithEntity(event);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerUseEntity(final PlayerInteractEntityEvent event) {
		if (!(event instanceof PlayerInteractAtEntityEvent)) interactWithEntity(event);
	}

	private void interactWithEntity(PlayerInteractEntityEvent event) {
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld()) {
			return;
		}

		if (useBlocked(player)) { event.setCancelled(true); return; }
		if (event.getHand() != EquipmentSlot.HAND) return;

		if (com.projectsevenhavens.spirit.ability.primal.PrimalLink2.reservesAcceptance(player, event.getRightClicked(), event.getHand())) return;
		// A client can send INTERACT_AT and INTERACT for the same gesture.
		final UUID uuid = player.getUniqueId();
		final long tick = CoreAbility.getCurrentTick();
		if (Long.valueOf(tick).equals(ENTITY_USES.put(uuid, tick))) return;
		Entity rightClicked = event.getRightClicked();
		for (var marker : rightClicked.getMetadata("earthgrab:trap")) {
			if (marker.getOwningPlugin() == plugin && marker.value() instanceof EarthGrab grab && !grab.isRemoved()) {
				grab.damageTrap();
				event.setCancelled(true);
				return;
			}
		}
		if (rightClicked.hasMetadata("temparmorstand")) {
			event.setCancelled(true);
			return;
		}

		if (bPlayer.isChiBlocked()) return;
		if (rightClicked instanceof Player target && FlightMultiAbility.requestedCarry(player, target)) {
			FlightMultiAbility.acceptCarryRequest(player, target, event);
			return;
		}
		if (!bPlayer.canCurrentlyBendWithWeapons() || iceInput(player, true)) return;
		if (rightClicked instanceof Player target && FlightMultiAbility.getFlyingPlayers().contains(uuid)) {
			final FlightMultiAbility flight = CoreAbility.getAbility(player, FlightMultiAbility.class);
			if (flight != null) flight.requestCarry(target);
			return;
		}
		if (allowsComboInput(player, bPlayer) && (ComboManager.use(player, ClickType.RIGHT_CLICK_ENTITY, null, rightClicked)
				|| !shieldReservesCast(player, bPlayer.getBoundAbilityName())
				&& WildsControls.handle(bPlayer, WildsInput.Action.USE, rightClicked, null))) {
			event.setCancelled(true);
			return;
		}
		if ("HealingWaters".equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& !spiritInputReserved(player, bPlayer.getBoundAbilityName())) {
			final HealingWaters instance = CoreAbility.getAbility(player, HealingWaters.class);
			if (instance != null && instance.charged) {
				instance.click();
				event.setCancelled(true);
				return;
			}
		}

	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerItemDamage(final PlayerItemDamageEvent event) {
		final TempArmor armor = TempArmor.getVisibleTempArmor(event.getPlayer());
        if (armor == null) {
            return;
        }

        final ItemStack damaged = event.getItem();
        for (final ItemStack itemStack : armor.getNewArmor()) {
            if (itemStack != null && damaged.isSimilar(itemStack)) {
                event.setCancelled(true);
                break;
            }
        }
    }

	@EventHandler
	public void onPlayerJoin(final PlayerJoinEvent event) {
		final Player player = event.getPlayer();
		JUMPS.put(player, player.getStatistic(Statistic.JUMP));

		// Load the player's bending data from the database
		BendingPlayer.getOrLoadOfflineAsync(player);

		if (ProjectSevenHavens.isStatisticsEnabled()) {
			Manager.getManager(StatisticsManager.class).load(player.getUniqueId());
		}

		if (ConfigManager.languageConfig.get().getBoolean("Chat.Branding.JoinMessage.Enabled")) {
			Bukkit.getScheduler().runTaskLater(plugin, () -> {
				ChatColor color = ChatUtil.brandColor();
				final String topBorder = ConfigManager.languageConfig.get().getString("Chat.Branding.Borders.TopBorder");
				final String bottomBorder = ConfigManager.languageConfig.get().getString("Chat.Branding.Borders.BottomBorder");
				if (!topBorder.isEmpty()) {
					player.sendMessage(ChatUtil.color(topBorder));
				}
				player.sendMessage(ChatUtil.multiline(UiColors.TEXT + "Thanks for using " + color + "ProjectSevenHavens" + UiColors.TEXT + " for Bending"));
				if (!bottomBorder.isEmpty()) {
					player.sendMessage(ChatUtil.color(bottomBorder));
				}
			}, 20 * 4);
		}
	}

	public static void endBoundInputs(Player player) {
		WildsControls.leave(player);
		CAST_TURNS.remove(player);
		DROPS.remove(player.getUniqueId());
		ENTITY_USES.remove(player.getUniqueId());
		MELEE_CONTACTS.remove(player.getUniqueId());
		WALL_GESTURES.remove(player.getUniqueId());
		Shockwave.forgetLanding(player);
		AirStep.forget(player);
		Momentum.clear(player);
		RIGHT_CLICK_INTERACT.remove(player.getUniqueId());
		RegionProtection.invalidate(player);
		BlockSource.forget(player);
		ComboManager.forget(player);
		ChiContact.leave(player);
		FlightMultiAbility.stopFor(player);
		AirInput.stop(player);
		AirStream.stop(player);
		SpiritInputs.leave(player);
		MultiAbilityManager.remove(player);
	}

	@EventHandler
	public void onPlayerChangeWorld(final PlayerChangedWorldEvent event) {
		endBoundInputs(event.getPlayer());
		TetherAbility.casterChangedWorld(event.getPlayer(), event.getFrom());
		AirScooter.check(event.getPlayer());
		AirSwipe.releaseCharge(event.getPlayer());
		Suffocate.worldChanged(event.getPlayer());
		AirBreath.release(event.getPlayer());
		HealingWaters.worldChanged(event.getPlayer());
		AvatarState.worldChanged(event.getPlayer());
		PhaseChange.worldChanged(event.getPlayer());
		Lightning.worldChanged(event.getPlayer());
		AcrobatStance.worldChanged(event.getPlayer());
		com.projectsevenhavens.waterbending.util.WaterReturn.discardRecoveredWater(event.getPlayer());
		PassiveManager.registerPassives(event.getPlayer());
		BendingBoardManager.changeWorld(event.getPlayer());

		// Different worlds can have independent inventories.
		for (TempArmor armor : List.copyOf(TempArmor.getTempArmorList(event.getPlayer()))) armor.revert();
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerKick(final PlayerKickEvent event) {
		JUMPS.remove(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onRestrainedPlayerTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
		CAST_TURNS.remove(event.getPlayer());
		Shockwave.forgetLanding(event.getPlayer());
		com.projectsevenhavens.util.FootRestraint.release(event.getPlayer().getUniqueId());
		MovementHandler.release(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onRestrainedEntityTeleport(EntityTeleportEvent event) {
		MovementHandler.release(event.getEntity());
		com.projectsevenhavens.util.FootRestraint.release(event.getEntity().getUniqueId());
	}

	@EventHandler
	public void onAimRespawn(org.bukkit.event.player.PlayerRespawnEvent event) {
		CAST_TURNS.remove(event.getPlayer());
	}

	// Spigot can deliver a punch after accepting rotation but before updating the living entity's head.
	// Keep the event through this frame only, so a later cancellation can never supply a cast direction.
	@EventHandler(priority = EventPriority.MONITOR)
	public void onCastTurn(final PlayerMoveEvent event) {
		final Player player = event.getPlayer();
		final Location to = event.getTo();
		if (event.isCancelled() || event instanceof org.bukkit.event.player.PlayerTeleportEvent
				|| to == null || to.getWorld() != player.getWorld() || player.isInsideVehicle()
				|| !Float.isFinite(to.getYaw())) {
			CAST_TURNS.remove(player);
			return;
		}
		if (event.getFrom().getYaw() == to.getYaw() && !CAST_TURNS.containsKey(player)) return;
		final float head = player.getLocation().getYaw();
		if (head != to.getYaw()) {
			CAST_TURNS.put(player, new CastTurn(CoreAbility.getCurrentTick(), head, event));
		} else if (event.getFrom().getX() == to.getX() && event.getFrom().getY() == to.getY()
				&& event.getFrom().getZ() == to.getZ()) {
			// A look back supersedes the earlier turn. A position-only packet can repeat the old head yaw.
			CAST_TURNS.remove(player);
		}
	}

	static void clearTurns() {
		CAST_TURNS.clear();
	}

	static void applyCastTurn(Player player, Location eye) {
		if (!Bukkit.isPrimaryThread()) return;
		final CastTurn turn = CAST_TURNS.get(player);
		if (turn == null || turn.tick() != CoreAbility.getCurrentTick() || turn.priorHead() != eye.getYaw()
				|| turn.movement().isCancelled() || player.isInsideVehicle()) return;
		final Location to = turn.movement().getTo();
		if (to == null || to.getWorld() != eye.getWorld() || !Float.isFinite(to.getYaw())) return;
		// The body-facing quadrant is current even when the head is stale. Never synthesize a yaw from it.
		final BlockFace facing = switch ((int) Math.floor(to.getYaw() / 90.0 + .5) & 3) {
			case 0 -> BlockFace.SOUTH;
			case 1 -> BlockFace.WEST;
			case 2 -> BlockFace.NORTH;
			default -> BlockFace.EAST;
		};
		if (player.getFacing() == facing) eye.setYaw(to.getYaw());
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerMove(final PlayerMoveEvent event) {
		if (event instanceof org.bukkit.event.player.PlayerTeleportEvent) return;
		final Player player = event.getPlayer();
		if (BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		}

		Location from = event.getFrom();
		Location to = event.getTo();
        if (to != null && (!FlightMultiAbility.permitsLevitationMove(player, from, to)
                    || !SpiritInputs.permitsMove(player, to))) {
            event.setCancelled(true);
            return;
        }
		if (to != null) {
			Location constrained = com.projectsevenhavens.util.FootRestraint.constrain(player, from, to);
			if (constrained != to) {
				event.setTo(constrained);
				to = constrained;
			}
		}
		if (to == null || from.toVector().equals(to.toVector())) {
			return;
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (MovementHandler.isStopped(player)) {
			event.setCancelled(true);
			return;
		}

		if (CoreAbility.hasAbility(player, WaterSpout.class) || CoreAbility.hasAbility(player, AirSpout.class)) {
			Vector velocity = new Vector(to.getX() - from.getX(), 0, to.getZ() - from.getZ());
			final double currentSpeedSqr = velocity.lengthSquared();
			final double maxSpeed = .2;
			final double maxSpeedSqr = maxSpeed * maxSpeed;
			if (currentSpeedSqr > maxSpeedSqr) {
				// apply only if moving set a factor
				velocity = velocity.normalize().multiply(maxSpeed);
				event.getPlayer().setVelocity(velocity);
			}
			return;
		}

		if (Bloodbending.isBloodbent(player)) {
			final BendingPlayer bender = Bloodbending.getBloodbender(player);
			if (bender != null && bender.isAvatarState()) {
				event.setCancelled(true);
				return;
			}

			final Location loc = Bloodbending.getBloodbendingLocation(player);
			if (player.getWorld().equals(loc.getWorld())) {
				Vector bentVelocity = Bloodbending.getBloodbendingVector(player);
				if (bentVelocity != null && !player.getVelocity().equals(bentVelocity)) {
					player.setVelocity(bentVelocity);
				}
			}
			return;
		}

		if (bPlayer != null) {
			if (to.getBlock() != from.getBlock()) {
				FirePassive.handle(player);
			}
		}

		if (to.getY() > from.getY()) {
			Material block = from.getBlock().getType();
			if (block != Material.VINE && block != Material.LADDER) {
				final int current = player.getStatistic(Statistic.JUMP);
				final int last = JUMPS.get(player);

				if (last != current) {
					JUMPS.put(player, current);
					final double yDif = to.getY() - from.getY();
					if ((yDif < 0.035 || yDif > 0.037) && (yDif < 0.116 || yDif > 0.118)) {
						Bukkit.getServer().getPluginManager().callEvent(new PlayerJumpEvent(player, yDif));
					}
				}
			}
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlayerGameModeChange(final PlayerGameModeChangeEvent event) {
		final Player player = event.getPlayer();
		SpiritInputs.gameModeChanged(player);
		if (com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.internalMode(event)) return;
		if (event.getNewGameMode() == GameMode.SPECTATOR) {
			Commands.invincible.add(player.getName());
		} else if (event.getNewGameMode() != GameMode.SPECTATOR) {
			Commands.invincible.remove(player.getName());
		}
	}

	@EventHandler
	public void onPlayerQuit(final PlayerQuitEvent event) {
		com.projectsevenhavens.command.TeamComboCommand.forget(event.getPlayer());
		var leaving = BendingPlayer.getBendingPlayer(event.getPlayer());
		if (leaving != null) leaving.spiritSwitch().restore();
		com.projectsevenhavens.spirit.listeners.SpiritBendingListener.forget(event.getPlayer());
		endBoundInputs(event.getPlayer());
		DensityShift.revertOwned(event.getPlayer().getUniqueId());
		com.projectsevenhavens.util.FootRestraint.release(event.getPlayer().getUniqueId());
		MovementHandler.release(event.getPlayer());
		final Player player = event.getPlayer();
		com.projectsevenhavens.waterbending.util.WaterReturn.discardRecoveredWater(player);
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		BendingBoardManager.clean(player);
		com.projectsevenhavens.ability.util.Stamina.leave(player);

		if (ProjectSevenHavens.isStatisticsEnabled()) {
			Manager.getManager(StatisticsManager.class).store(player.getUniqueId());
		}

		Commands.invincible.remove(player.getName());

		Preset.unloadPreset(player);

		for (final TempArmor armor : List.copyOf(TempArmor.getTempArmorList(player))) {
			armor.revert();
		}

		if (MetalClips.isControlled(player)) {
			MetalClips.removeControlledEnitity(player);
		}

		JUMPS.remove(player);

		for (final CoreAbility ability : List.copyOf(CoreAbility.getAbilities())) {
			for (CoreAbility instance : List.copyOf(CoreAbility.getAbilities(player, ability.getClass())))
				if (!instance.isRemoved()) instance.remove();
		}
		Manager.getManager(FlightHandler.class).release(player);

		if (bPlayer == null) {
			return;
		}

		if (ProjectSevenHavens.isDatabaseCooldownsEnabled()) bPlayer.saveCooldowns();
		Bukkit.getScheduler().runTaskLater(plugin, () -> {
					if (BendingPlayer.getBendingPlayer(player) != bPlayer) return;
					OfflineBendingPlayer converted = OfflineBendingPlayer.convertToOffline(bPlayer);
					if (!converted.isOnline()) { //We test if they are still offline. If they relog by joining on a different client, they will be online now, and an error will be thrown otherwise.
						converted.uncacheAfter(ConfigManager.defaultConfig.get().getLong("Properties.PlayerDataUnloadTime", 5 * 60 * 1000));
					}
				}, 1L);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSkiffJump(org.bukkit.event.player.PlayerInputEvent event) {
		Player player = event.getPlayer();
		if (!event.getInput().isJump() || player.getCurrentInput().isJump() || !player.isInsideVehicle()
				|| useBlocked(player)) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile != null && "CurrentSkiff".equals(profile.getBoundAbilityName())
				&& !spiritInputReserved(player, "CurrentSkiff")) {
			WildsControls.handle(profile, WildsInput.Action.JUMP, null, null);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerSneak(final PlayerToggleSneakEvent event) {
		final Player player = event.getPlayer();
		if (BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

        if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player) || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) return;
		final boolean releasing = !event.isSneaking();
		final String abilityName = bPlayer.getBoundAbilityName();
		if (!releasing && Suffocate.isBreathbent(player)) {
			if (!("AirSwipe".equalsIgnoreCase(abilityName) || "FireBlast".equalsIgnoreCase(abilityName)
					|| "EarthBlast".equalsIgnoreCase(abilityName) || "WaterManipulation".equalsIgnoreCase(abilityName))) {
				event.setCancelled(true);
				return;
			}
		}

		if (!releasing && (MovementHandler.isStopped(player) || Bloodbending.isBloodbent(player) || BloodInputs.held(player))) {
			event.setCancelled(true);
			return;
		} else if (bPlayer.isChiBlocked()) {
			event.setCancelled(true);
			return;
		}

	}

	private void acceptSneak(PlayerToggleSneakEvent event) {
		Player player = event.getPlayer();
		CooperativeMove channel = TeamComboManager.recipe(player);
		if (channel != null && channel.channelled()) {
			if (!event.isSneaking()) channel.remove();
			return;
		}
		if (event.isSneaking() && TeamComboManager.optOut(player)) return;
		if (!event.isSneaking()) Tremorsense.interruptListen(player);
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld() || bPlayer.isChiBlocked()
				|| com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
				|| com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) return;
		boolean releasing = !event.isSneaking();
		if (!releasing && SpiritInputs.sneak(player)) return;
		String abilityName = bPlayer.getBoundAbilityName();
		boolean allowGesture = MultiAbilityManager.hasMultiAbilityBound(player)
				|| !inputReserved(player, abilityName, releasing);
		if (!releasing && allowGesture && !shieldReservesCast(player, abilityName)) ChatUtil.castInput(player, true);
		if (!releasing) BlockSource.update(player, ClickType.SHIFT_DOWN);
		// Suffocate permits four individual defensive moves, never an entire recipe.
		if (!Suffocate.isBreathbent(player) && bPlayer.canCurrentlyBendWithWeapons() && allowGesture && ComboManager.sneak(player, releasing)) {
			ChatUtil.discardInput(player);
			return;
		}
		if (!releasing && allowGesture && !shieldReservesCast(player, abilityName)
				&& WildsControls.handle(bPlayer, WildsInput.Action.SNEAK_DOWN, null, null)) return;

		final CoreAbility ability = bPlayer.getBoundAbility();
		if (event.isSneaking() && PassiveManager.hasPassive(player, CoreAbility.getAbility(FerroControl.class))) {
			new FerroControl(player);
		}
		if (!releasing && !CoreAbility.hasAbility(player, FastSwim.class)
				&& PassiveManager.hasPassive(player, CoreAbility.getAbility(FastSwim.class))) {
			new FastSwim(player);
		}

		if (!releasing && ability != null && allowGesture && !shieldReservesCast(player, abilityName) && bPlayer.canCurrentlyBendWithWeapons()
				&& bPlayer.canBendInWorld() && !MultiAbilityManager.hasMultiAbilityBound(player)) {
			com.projectsevenhavens.spirit.listeners.Abilities.sneak(player, bPlayer);
		}
		if (ability == null || ability instanceof AddonAbility || releasing || spiritInputReserved(player, abilityName)
				|| !bPlayer.canBendIgnoreCooldowns(ability)
				|| !bPlayer.canCurrentlyBendWithWeapons() || !bPlayer.isElementToggled(ability.getElement())) {
			return;
		}

		switch(ability) {
			case Tornado ignored -> new Tornado(player);
			case AirBlast ignored -> AirBlast.setOrigin(player);
			case Crosswind ignored -> Crosswind.cancelSelection(player);
			case AirBurst ignored -> new AirBurst(player, false);
			case AirSuction ignored -> new AirSuction(player);
			case AirSwipe ignored -> new AirSwipe(player, true);
			case AirShield ignored -> new AirShield(player);
			case AirBreath ignored -> new AirBreath(player);
			case Suffocate ignored -> new Suffocate(player);
			case Bloodbending ignored -> new Bloodbending(player);
			case IceBlast ignored -> new IceBlast(player);
			case IceSpikeBlast ignored -> new IceSpikeBlast(player);
			case IceSpikePillar ignored -> new IceSpikeBlast(player);
			case IceSpikePillarField ignored -> new IceSpikeBlast(player);
			case OctopusForm ignored -> OctopusForm.form(player);
			case PhaseChange ignored -> {
				final PhaseChange phaseChange = CoreAbility.getAbility(player, PhaseChange.class);
				if (phaseChange == null) {
					new PhaseChange(player, PhaseChangeType.MELT);
				} else {
					phaseChange.startNewType(PhaseChangeType.MELT);
				}
			}
			case WaterManipulation ignored -> new WaterManipulation(player);
			case WaterRing ignored -> WaterRing.toggle(player);
			case PlantControl ignored -> PlantControl.grapple(player);
            case FireShots ignored -> FireShots.sneak(player);
            case FireBreath ignored -> new FireBreath(player);
			case WaterBubble ignored -> new WaterBubble(player, true);
			case SurgeWall ignored -> SurgeWall.form(player);
			case SurgeWave ignored -> SurgeWall.form(player);
			case Torrent ignored -> Torrent.create(player);
			case TorrentWave ignored -> Torrent.create(player);
			case WaterArms ignored -> new WaterArms(player);
            case Mend ignored -> new Mend(player);
			case HealingWaters ignored -> new HealingWaters(player);
			case FrostBreath ignored -> new FrostBreath(player);
			case Catapult ignored -> new Catapult(player, true);
			case EarthSurf ignored -> {
				EarthSurf ride = CoreAbility.getAbility(player, EarthSurf.class);
				if (ride != null) ride.remove();
			}
			case EarthBlast ignored -> new EarthBlast(player);
			case EarthArmor ignored -> new EarthArmor(player);
			case RaiseEarth ignored -> new RaiseEarthWall(player);
			case RaiseEarthWall ignored -> new RaiseEarthWall(player);
			case Collapse ignored -> new CollapseWall(player);
			case CollapseWall ignored -> new CollapseWall(player);
			case Shockwave ignored -> new Shockwave(player, false);
			case HighJump ignored -> new HighJump(player, true);
			case EarthTunnel ignored -> new EarthTunnel(player);
			case Tremorsense ignored -> {
				if (Tremorsense.listeningAim(player)) return;
				bPlayer.toggleTremorSense();
				ChatUtil.displayMovePreview(player);
				BendingBoardManager.updateAllSlots(player);
			}
			case Extraction ignored -> new Extraction(player);
			case LavaFlow ignored -> new LavaFlow(player, LavaFlow.AbilityType.SHIFT);
			case EarthSmash ignored -> new EarthSmash(player, ClickType.SHIFT_DOWN);
			case MetalClips ignored -> {
				final MetalClips clips = CoreAbility.getAbility(player, MetalClips.class);
				if (clips != null) {
					clips.selectForControl();
				} else {
					new MetalClips(player, 1);
				}
			}
			case EarthGrab ignored -> new EarthGrab(player, GrabMode.DRAG);
			case Blaze ignored -> new BlazeRing(player);
			case BlazeArc ignored -> new BlazeRing(player);
			case BlazeRing ignored -> new BlazeRing(player);
			case FireBlast ignored -> new FireBlastCharged(player);
			case FireBlastCharged ignored -> new FireBlastCharged(player);
			case HeatControl ignored -> new HeatControl(player, HeatControlType.COOK);
			case FireBurst ignored -> new FireBurst(player);
			case FireShield ignored -> new FireShield(player, true);
			case Lightning bolt when bolt.getClass() == Lightning.class -> new Lightning(player);
			case Backdraft ignored -> new Backdraft(player);
			case LightningStream ignored -> new LightningStream(player);
			case Combustion ignored -> new Combustion(player);
			case FireManipulation ignored -> new FireManipulation(player, FireManipulationType.SHIFT);
			default -> {}
		}
	}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFireShotsSlotChange(final PlayerItemHeldEvent event) {
		if (Preset.editingMode(event.getPlayer())) return;
        if (event.getNewSlot() != event.getPreviousSlot()) {
            Shockwave.forgetLanding(event.getPlayer());
            RopeArrow.release(event.getPlayer());
            ChiContact.discardAim(event.getPlayer());
            com.projectsevenhavens.spirit.ability.light.Lumen.discardAim(event.getPlayer());
        }
        AirInput.slotChanged(event.getPlayer(), event.getNewSlot());
		FirebendingManager.slotChanged(event.getPlayer(), event.getNewSlot());
        EarthInput.slotChanged(event.getPlayer(), event.getNewSlot());
        WaterInputs.slotChanged(event.getPlayer(), event.getNewSlot());
        DarkInputs.slotChanged(event.getPlayer(), event.getNewSlot());
        SpiritInputs.slotChanged(event.getPlayer(), event.getNewSlot());
        Suffocate.slotChanged(event.getPlayer(), event.getNewSlot());
        Mend.slotChanged(event.getPlayer(), event.getNewSlot());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWaterManipulationSlotChange(final PlayerItemHeldEvent event) {
		if (Preset.editingMode(event.getPlayer())) return;
        if (event.getNewSlot() != event.getPreviousSlot())
            BlockSource.slotChanged(event.getPlayer(), event.getNewSlot());
        WaterManipulation.preparationSlotChanged(event.getPlayer(), event.getNewSlot());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpiritInputRelease(final PlayerToggleSneakEvent event) {
        if (event.isSneaking()) return;
        WildsControls.handle(BendingPlayer.getBendingPlayer(event.getPlayer()), WildsInput.Action.SNEAK_UP, null, null);
        SpiritInputs.release(event.getPlayer());
        DarkInputs.release(event.getPlayer());
        WaterInputs.release(event.getPlayer());
        EarthInput.release(event.getPlayer());
        AirStream.stop(event.getPlayer());
        AirInput.release(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChargedFireBlastRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) FirebendingManager.release(event.getPlayer());
        if (!event.isSneaking()) Suffocate.remove(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirScooterDismount(final PlayerToggleSneakEvent event) {
        if (event.isSneaking()) {
			AirScooter.check(event.getPlayer());
			FlightMultiAbility.releaseRide(event.getPlayer());
		}
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirSwipeChargeRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) AirSwipe.releaseCharge(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirBurstChargeRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) AirBurst.releaseCharge(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWaterSpoutWaveRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) WaterSpoutWave.releaseCharge(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirBreathRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) AirBreath.release(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHealingWatersRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) HealingWaters.release(event.getPlayer());
    }


    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMendRelease(final PlayerToggleSneakEvent event) {
        final Player player = event.getPlayer();
        if (!event.isSneaking() && !com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
                && !com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) Mend.release(player);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhaseChangeMeltRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) PhaseChange.releaseMelt(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFastSwimRelease(final PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) FastSwim.release(event.getPlayer());
    }

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerSlotChange(final PlayerItemHeldEvent event) {
		final Player player = event.getPlayer();
		if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.modeSlot(player, event.getNewSlot())) {
			if (event.getNewSlot() >= 7) event.setCancelled(true);
			else BendingBoardManager.changeActiveSlot(player, event.getNewSlot() + 1);
			return;
		}
		if (BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		} else if (!MultiAbilityManager.canChangeSlot(player, event.getNewSlot())) {
			event.setCancelled(true);
			return;
		}

		final int slot = event.getNewSlot() + 1;
		ChatUtil.displayMovePreview(player, slot);
		BendingBoardManager.changeActiveSlot(player, slot);

		if (ConfigManager.defaultConfig.get().getBoolean("Abilities.Water.WaterArms.DisplayBoundMsg")) {
			final WaterArms waterArms = WaterArms.active(player);
			if (waterArms != null) {
				waterArms.displayBoundMsg(slot);
				return;
			}
		}

		Bukkit.getScheduler().runTaskLater(plugin, () -> Illumination.slotChange(player), 1L);
	}

    /** Stop only the outgoing PSH casts, after the stored exchange succeeds. */
    static void interruptLoadout(Player player) {
        var outgoing = CoreAbility.getAbilitiesByInstances().stream()
                .filter(cast -> cast.getPlayer() == player && !cast.isRemoved()
                        && cast.getClass().getClassLoader() == ProjectSevenHavens.class.getClassLoader()
                        && (!(cast instanceof com.projectsevenhavens.ability.PassiveAbility) || cast instanceof WallRun))
                .toList();
        ComboManager.forget(player);
        BlockSource.forget(player);
        MultiAbilityManager.remove(player);
        for (CoreAbility cast : outgoing) {
            if (!cast.isRemoved() && cast.getPlayer() == player) cast.remove();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOffhandPreset(final PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        if (bender == null || !bender.isToggled() || bender.getElements().isEmpty()
                || player.isDead() || BendingPlayer.isWorldDisabled(player.getWorld())
                || !player.hasPermission("bending.command.preset.bind")) return;
        if (Preset.swapOffhand(player, bender)) {
            ChatUtil.sendActionBar(UiColors.POSITIVE + "Swapped with " + UiColors.SETTING + "offhand_swap", player);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerSwapItems(final PlayerSwapHandItemsEvent event) {
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

		final ItemStack main = event.getMainHandItem();
		final ItemStack off = event.getOffHandItem();
		if (allowsComboInput(player, bPlayer) && (main == null || main.getType().isAir()) && (off == null || off.getType().isAir())) {
			if (ComboManager.use(player, ClickType.OFFHAND_TRIGGER, null)) event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onPlayerInteract(final PlayerInteractEvent event) {
		final Player player = event.getPlayer();
		if (BendingPlayer.isWorldDisabled(player.getWorld()) || event.getHand() != EquipmentSlot.HAND
				|| (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_AIR)
				|| (event.getAction() == Action.LEFT_CLICK_BLOCK && event.isCancelled())
				|| (event.getAction() == Action.LEFT_CLICK_AIR
					&& Long.valueOf(CoreAbility.getCurrentTick()).equals(DROPS.remove(player.getUniqueId())))
				|| event.getAction() == Action.LEFT_CLICK_AIR && RIGHT_CLICK_INTERACT.contains(player.getUniqueId())
				|| Long.valueOf(CoreAbility.getCurrentTick()).equals(MELEE_CONTACTS.get(player.getUniqueId()))) {
			return;
		}

		if (BloodInputs.resist(player) || BloodInputs.held(player)) {
			event.setCancelled(true);
			return;
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

        if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player) || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) return;

		if (!spiritInputReserved(player, bPlayer.getBoundAbilityName())) ChatUtil.castInput(player);
		if (Suffocate.isBreathbent(player)) {
			event.setCancelled(true);
			return;
		} else if (Bloodbending.isBloodbent(player) && !bPlayer.getBoundAbilityName().equalsIgnoreCase("AvatarState")) {
			event.setCancelled(true);
			return;
		} else if (MovementHandler.blocksAttacks(player)) {
			event.setCancelled(true);
			return;
		} else if (bPlayer.isChiBlocked()) {
			event.setCancelled(true);
			return;
		}

		if (CooperativeMove.punch(player, bPlayer)) {
			ChatUtil.discardInput(player);
			event.setCancelled(true);
			return;
		}
		if (reservedPunch(player, bPlayer, false)) {
			ChatUtil.discardInput(player);
			return;
		}
		if (event.getAction() == Action.LEFT_CLICK_BLOCK && bPlayer.getBoundAbility() instanceof QuickStrike
				&& !spiritInputReserved(player, "QuickStrike") && QuickStrike.strikeRidge(player, event.getClickedBlock())) {
			ChatUtil.discardInput(player);
			event.setCancelled(true);
			return;
		}
		if (event.getAction() == Action.LEFT_CLICK_BLOCK && BlockSource.selectsOnPunch(player, event.getClickedBlock())) {
			BlockSource.reserveMiningClick(player, event.getClickedBlock());
			event.setUseInteractedBlock(Event.Result.DENY);
		}
		BlockSource.update(player, ClickType.LEFT_CLICK);
		if (bPlayer.canCurrentlyBendWithWeapons() && allowsComboInput(player, bPlayer)
				&& ComboManager.punch(player, false)) {
			ChatUtil.discardInput(player);
			return;
		}

		PlayerSwingEvent swingEvent = new PlayerSwingEvent(player);
		nativeSwings.put(swingEvent, event);
		try {
			Bukkit.getPluginManager().callEvent(swingEvent);
		} finally {
			nativeSwings.remove(swingEvent);
		}
		if (swingEvent.isCancelled()) {
			event.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onPlayerInteract(PlayerSwingEvent event) {
		Player player = event.getPlayer();
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld()) {
			return;
		}

		// The active overlay owns its mode labels, even if a normal ability has the same name.
		final String multiAbility = MultiAbilityManager.getBoundMultiAbility(player);
		final CoreAbility ability = multiAbility == null ? bPlayer.getBoundAbility() : null;
		PlayerInteractEvent nativeSwing = nativeSwings.get(event);
		Block clicked = nativeSwing == null ? null : nativeSwing.getClickedBlock();
		if (ability == null) {
			if (WildsControls.handle(bPlayer, WildsInput.Action.PUNCH, event.getContact(), clicked)) return;
			if (multiAbility != null && bPlayer.canCurrentlyBendWithWeapons()) {
				if (multiAbility.equalsIgnoreCase("WaterArms")) {
					new WaterArms(player);
				} else if (multiAbility.equalsIgnoreCase("Flight")) {
					new FlightMultiAbility(player);
				}
			}
			return;
		} else if (ability instanceof AddonAbility || spiritInputReserved(player, bPlayer.getBoundAbilityName())
				|| !bPlayer.canBendIgnoreCooldowns(ability) || !bPlayer.canCurrentlyBendWithWeapons() || !bPlayer.isElementToggled(ability.getElement())) {
			return;
		}

		if (event.getContact() == null && ability instanceof ChiAbility) {
			ChiContact.punchAir(player, ability, event, nativeSwings.get(event));
		}
		if (WildsControls.handle(bPlayer, WildsInput.Action.PUNCH, event.getContact(), clicked)) return;
		switch(ability) {
			case EarthTunnel ignored -> EarthTunnel.punch(player);
			case LightningStream ignored -> LightningStream.punch(player);
			case AirBlast ignored -> new AirBlast(player);
			case AirStep ignored -> new AirStep(player);
			case Crosswind ignored -> Crosswind.punch(player);
			case AirSuction ignored -> AirSuction.shoot(player);
			case AirBurst ignored -> AirBurst.coneBurst(player);
			case AirScooter ignored -> new AirScooter(player);
			case AirSpout ignored -> new AirSpout(player);
			case AirSwipe ignored -> new AirSwipe(player);
			case FlightMultiAbility ignored -> new FlightMultiAbility(player);
			case WaterArms ignored -> new WaterArms(player);
			case Bloodbending ignored -> Bloodbending.launch(player);
			case IceBlast ignored -> IceBlast.activate(player);
			case IceSpikeBlast ignored -> IceSpikeBlast.activate(player);
			case IceSpikePillar ignored -> IceSpikeBlast.activate(player);
			case IceSpikePillarField ignored -> IceSpikeBlast.activate(player);
			case OctopusForm ignored -> new OctopusForm(player);
			case PhaseChange ignored -> {
				if (!CoreAbility.hasAbility(player, PhaseChange.class)) {
					new PhaseChange(player, PhaseChangeType.FREEZE);
				} else {
					final PhaseChange pc = CoreAbility.getAbility(player, PhaseChange.class);
					pc.startNewType(PhaseChangeType.FREEZE);
				}
			}
			case WaterBubble ignored -> new WaterBubble(player, false);
			case WaterSpout ignored -> new WaterSpout(player);
			case WaterSpoutWave ignored -> new WaterSpout(player);
			case WaterManipulation ignored -> WaterManipulation.moveWater(player);
			case WaterRing ignored -> WaterRing.punch(player);
			case PlantControl ignored -> PlantControl.punch(player, event.getContact());
			case IceBridge ignored -> IceBridge.punch(player);
			case SurgeWall ignored -> new SurgeWall(player);
			case SurgeWave ignored -> new SurgeWall(player);
			case Torrent ignored -> new Torrent(player);
			case TorrentWave ignored -> new Torrent(player);
			case Catapult ignored -> new Catapult(player, false);
			case EarthSurf ignored -> { if (player.isSprinting()) new EarthSurf(player); }
			case EarthBlast ignored -> EarthBlast.throwEarth(player);
			case Push ignored -> new Push(player);
			case Pull ignored -> Pull.punch(player);
			case EarthFold ignored -> { if (player.isSneaking()) new EarthFold(player); }
			case Shatter ignored -> new Shatter(player);
			case RaiseEarth ignored -> new RaiseEarth(player);
			case RaiseEarthWall ignored -> new RaiseEarth(player);
			case Collapse ignored -> new Collapse(player);
			case CollapseWall ignored -> new Collapse(player);
			case Shockwave ignored -> Shockwave.coneShockwave(player);
			case Ripple ignored -> Shockwave.coneShockwave(player);
			case EarthArmor ignored -> {
				final EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
				if (armor != null && armor.isFormed()) {
					armor.click();
				}
			}
			case Tremorsense ignored -> {
				if (Tremorsense.tryListen(player)) event.setCancelled(true);
				else new Tremorsense(player, true);
			}
			case MetalClips ignored -> {
				final MetalClips clips = CoreAbility.getAbility(player, MetalClips.class);
				if (clips == null) {
					new MetalClips(player, 0);
				} else if (!player.isSneaking() || !clips.isControlling()) {
					clips.shootMetal();
				} else if (clips.fullyWrapped()) {
					clips.crush();
				}
			}
			case LavaSurge ignored -> {
				final LavaSurge surge = CoreAbility.getAbility(player, LavaSurge.class);
				if (surge != null) {
					surge.launch();
				}
			}
			case LavaFlow ignored -> new LavaFlow(player, AbilityType.CLICK);
			case EarthSmash ignored -> new EarthSmash(player, ClickType.LEFT_CLICK);
			case EarthGrab ignored -> new EarthGrab(player, GrabMode.PROJECTING);
			case Blaze ignored -> new Blaze(player);
			case BlazeArc ignored -> new Blaze(player);
			case BlazeRing ignored -> new Blaze(player);
			case FireBlast ignored -> new FireBlast(player);
			case FireBlastCharged ignored -> new FireBlast(player);
            case FireShots ignored -> FireShots.punch(player);
			case FireJet ignored -> { if (!FireSki.handleSwing(player)) new FireJet(player); }
			case HeatControl ignored -> new HeatControl(player, HeatControlType.MELT);
			case Illumination ignored -> {
				if (ConfigManager.defaultConfig.get().getBoolean("Abilities.Fire.Illumination.Passive")) {
					bPlayer.toggleIllumination();
					ChatUtil.displayMovePreview(player);
					BendingBoardManager.updateAllSlots(player);
				} else {
					new Illumination(player);
				}
			}
			case FireBurst ignored -> FireBurst.coneBurst(player);
			case FireShield ignored -> new FireShield(player);
			case WallOfFire ignored -> new WallOfFire(player);
			case HealingWaters ignored -> {
				HealingWaters healing = CoreAbility.getAbility(player, HealingWaters.class);
				if (healing != null) healing.click();
			}
			case Combustion ignored -> Combustion.explode(player);
			case FireManipulation ignored -> {
				FireManipulation active = CoreAbility.getAbility(player, FireManipulation.class);
				if (active != null) active.click();
			}
			case HighJump ignored -> new HighJump(player);
			case RopeArrow ignored -> {
				if (RopeArrow.punch(player)) event.setCancelled(true);
			}
			case Smokescreen ignored -> new Smokescreen(player);
			case WarriorStance ignored -> new WarriorStance(player);
			case AcrobatStance ignored -> new AcrobatStance(player);
			case AvatarState ignored -> new AvatarState(player);
			default -> {}
		}

	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerToggleFlight(final PlayerToggleFlightEvent event) {
		final Player player = event.getPlayer();
		if (BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		} else if (CoreAbility.hasAbility(player, Tornado.class) || Bloodbending.isBloodbent(player) || Suffocate.isBreathbent(player)
				|| CoreAbility.hasAbility(player, FireJet.class) || CoreAbility.hasAbility(player, AvatarState.class)) {
			event.setCancelled(player.getGameMode() != GameMode.CREATIVE);
			return;
		}

		if (FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId()) && player.isFlying()) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerToggleGlide(final EntityToggleGlideEvent event) {
		if (!(event.getEntity() instanceof Player player) || BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		}

		if (FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId())) {
			if (player.isGliding() && !FlightMultiAbility.isLevitating(player)) {
				event.setCancelled(true);
			}
		} else if (ConfigManager.getConfig().getBoolean("Abilities.Fire.FireJet.ShowGliding") && CoreAbility.getAbility(player, FireJet.class) != null) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onProjectileHit(final ProjectileHitEvent event) {
		final Projectile projectile = event.getEntity();
		final Integer id = projectile.getEntityId();
		final Smokescreen smokescreen = Smokescreen.getSnowballs().remove(id);
		if (smokescreen != null) {
			final Location location = projectile.getLocation();
			smokescreen.impact(location);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPickupItem(final EntityPickupItemEvent event) {
		LivingEntity entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld())) {
			return;
		}
		Item item = event.getItem();
		for (final MetalClips metalClips : CoreAbility.getAbilities(MetalClips.class)) {
			if (metalClips.getTrackedIngots().contains(item)) {
				event.setCancelled(true);
				return;
			}
		}

		// Native player pickups go to inventory. Never replace or drop an armor snapshot.
		if (!(entity instanceof Player) && TempArmor.covers(entity, GeneralMethods.getArmorIndex(item.getItemStack().getType()))) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onInventoryPickupItem(final InventoryPickupItemEvent event) {
		Item item = event.getItem();
		if (BendingPlayer.isWorldDisabled(item.getWorld())) {
			return;
		}
		for (final MetalClips metalClips : CoreAbility.getAbilities(MetalClips.class)) {
			if (metalClips.getTrackedIngots().contains(item)) {
				event.setCancelled(true);
				return;
			}
		}
	}

	@EventHandler
	public void onTimeChange(WorldTimeEvent event) {
		for (CoreAbility ability : CoreAbility.getAbilitiesByInstances()) {
			if (ability instanceof WaterAbility || ability instanceof FireAbility) {
				ability.recalculateAttributes();
			}
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onAttributeRecalc(AbilityRecalculateAttributeEvent event) {
		CoreAbility ability = event.getAbility();
		// FireBurst passes its already adjusted values to each ray. Other attributes still belong to the child.
		if (ability instanceof FireBlast blast && blast.inheritsBurstAttributes()
				&& (Attribute.DAMAGE.equals(event.getAttribute()) || Attribute.RANGE.equals(event.getAttribute()))) return;
		Player player = ability.getPlayer();
		Location location = ability.getLocation();
		if (event.hasMarker(DayNightFactor.class) && player != null && location != null) {
			boolean day = FireAbility.isDay(location.getWorld());
			boolean night = WaterAbility.isNight(location.getWorld());
			if (ability instanceof WaterAbility && night && player.hasPermission("bending.water.nightfactor")) {
				DayNightFactor dayNightFactor = event.getMarker(DayNightFactor.class);
				double factor = dayNightFactor.factor() != -1 ? dayNightFactor.factor() : WaterAbility.getNightFactor();
				//If the factor isn't the default, use the one in the annotation

				AttributeModifier modifier = dayNightFactor.invert() ? AttributeModifier.DIVISION : AttributeModifier.MULTIPLICATION;
				AttributeModification mod = AttributeModification.of(modifier, factor, AttributeModification.NIGHT_FACTOR);
				event.addModification(mod);
			} else if (ability instanceof FireAbility && day && player.hasPermission("bending.fire.dayfactor")) {
				DayNightFactor dayNightFactor = event.getMarker(DayNightFactor.class);
				double factor = dayNightFactor.factor() == -1 ? FireAbility.getDayFactor() : dayNightFactor.factor();
				//If the factor isn't the default, use the one in the annotation

				AttributeModifier modifier = dayNightFactor.invert() ? AttributeModifier.DIVISION : AttributeModifier.MULTIPLICATION;
				AttributeModification mod = AttributeModification.of(modifier, factor, AttributeModification.DAY_FACTOR);
				event.addModification(mod);
			}
		}

		//Blue fire has factors for a few attributes. But only do it for pure fire abilities and not combustion/lightning
		Element element = ability.getElement();
		BendingPlayer bPlayer = ability.getBendingPlayer();
		if ((element == Element.FIRE || element == Element.BLUE_FIRE) && bPlayer.hasElement(Element.BLUE_FIRE) && player.hasPermission("bending.fire.bluefirefactor")) {
            switch (event.getAttribute()) {
                case Attribute.DAMAGE, FireBreath.MOB_DAMAGE -> {
                    double factor = BlueFireAbility.getDamageFactor();
                    event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor, AttributeModification.PRIORITY_NORMAL - 50, AttributeModification.BLUE_FIRE_DAMAGE));
                }
                case Attribute.COOLDOWN -> {
                    double factor = BlueFireAbility.getCooldownFactor();
                    event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor, AttributeModification.PRIORITY_NORMAL - 50, AttributeModification.BLUE_FIRE_COOLDOWN));
                }
                case Attribute.RANGE -> {
                    double factor = BlueFireAbility.getRangeFactor();
                    event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, factor, AttributeModification.PRIORITY_NORMAL - 50, AttributeModification.BLUE_FIRE_RANGE));
                }
            }
		}

		//AvatarState factors if the avatarstate is active
		if (bPlayer.isAvatarState()) {
			AttributeCache cache = CoreAbility.getAttributeCache(ability).get(event.getAttribute());
			if (cache != null && cache.getAvatarStateModifier().isPresent()) { //Check if there is a cached avatarstate modifier for this attribute
				event.addModification(cache.getAvatarStateModifier().get());
			}
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onItemMerge(final ItemMergeEvent event) {
		Item entity = event.getEntity();
		if (BendingPlayer.isWorldDisabled(entity.getWorld())) {
			return;
		}

		for (final MetalClips metalClips : CoreAbility.getAbilities(MetalClips.class)) {
			List<Item> trackedIngots = metalClips.getTrackedIngots();
			if (trackedIngots.contains(entity) || trackedIngots.contains(event.getTarget())) {
				event.setCancelled(true);
				break;
			}
		}
	}

	private static boolean movesTemporary(Block piston, List<Block> blocks, BlockFace direction) {
		if (TempBlock.ownsForEdit(piston)) return true;
		// The piston head itself can displace an empty or fluid cell even with no pushed blocks.
		BlockFace facing = piston.getBlockData() instanceof org.bukkit.block.data.Directional data
				? data.getFacing() : direction;
		if (TempBlock.ownsForEdit(piston.getRelative(facing))) return true;
		for (Block block : blocks) {
			if (TempBlock.ownsForEdit(block) || TempBlock.ownsForEdit(block.getRelative(direction))) return true;
		}
		return false;
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBlockPistonExtendEvent(final BlockPistonExtendEvent event) {
		if (movesTemporary(event.getBlock(), event.getBlocks(), event.getDirection())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBlockPistonRetractEvent(final BlockPistonRetractEvent event) {
		if (movesTemporary(event.getBlock(), event.getBlocks(), event.getDirection())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBendingSubElementChange(final PlayerChangeSubElementEvent event) {
		refreshAfterElementEdit(event.getTarget());
	}

	static void bindingChanged(Player player, int slot, String previous, String replacement) {
		if (java.util.Objects.equals(previous, replacement)) return;
		if (slot == player.getInventory().getHeldItemSlot() + 1)
			BlockSource.forget(player);
		ComboManager.bindingChanged(player, previous, replacement);
		WildsControls.bindingChanged(player, slot, previous);
		TetherAbility.originalBindingChanged(player, slot, replacement);
		SpiritInputs.bindingChanged(player, slot, replacement);
		DarkInputs.bindingChanged(player, slot, previous, replacement);
		ChiContact.bindingChanged(player, slot, previous, replacement);
		AirInput.bindingChanged(player, slot, previous, replacement);
		com.projectsevenhavens.avatar.EnergyInputs.bindingChanged(player, slot, replacement);
		FirebendingManager.bindingChanged(player, slot, replacement);
		EarthInput.originalBindingChanged(player, slot, previous, replacement);
		WaterInputs.bindingChanged(player, slot, previous, replacement);
	}

	private static String bPlayerNameAt(Player player, int slot) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		return profile == null ? null : profile.getAbilities().get(slot);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBindChange(final PlayerBindChangeEvent event) {
		Player player = event.getPlayer().getPlayer();
		if (player == null) {
			return;
		}

		if (event.isMultiAbility()) {
			var profile = BendingPlayer.getBendingPlayer(player);
			if (profile == null) return;
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (player.isOnline() && profile.getPlayer() == player && BendingPlayer.getBendingPlayer(player) == profile) {
					BendingBoardManager.updateAllSlots(player);
				}
			});
		} else {
			int slot = event.getSlot();
			var profile = BendingPlayer.getBendingPlayer(player);
			if (profile == null || profile.editingSlot(slot) || slot < 1 || slot > 9) return;
			String previous = bPlayerNameAt(player, slot);
			// External callers may fire this event before changing their slot map.
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (BendingPlayer.getBendingPlayer(player) != profile || !player.isOnline()
						|| MultiAbilityManager.hasMultiAbilityBound(player)) return;
				bindingChanged(player, slot, previous, bPlayerNameAt(player, slot));
				BendingBoardManager.updateAllSlots(player);
			});
		}
	}

	@EventHandler
	public void onPluginUnload(PluginDisableEvent event) {
		if (!(event.getPlugin() instanceof JavaPlugin disabled)) return;
		RegionProtection.unloadPlugin(disabled);
		BendingPlayer.BEND_HOOKS.remove(disabled);
		BendingPlayer.BIND_HOOKS.remove(disabled);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void releaseUnloadedRestraints(org.bukkit.event.world.EntitiesUnloadEvent event) {
		for (Entity entity : event.getEntities()) {
			if (!(entity instanceof LivingEntity living)) continue;
			MovementHandler.release(living);
			com.projectsevenhavens.util.FootRestraint.release(living.getUniqueId());
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onWorldUnload(WorldUnloadEvent event) {
		TempFallingBlock.removeAllInWorld(event.getWorld());
		TempBlock.removeAllInWorld(event.getWorld());
		EarthAbility.revertInWorld(event.getWorld());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onLightningRodChunkUnload(org.bukkit.event.world.ChunkUnloadEvent event) {
		Lightning.unloadRodPulses(event.getChunk());
		TempFallingBlock.removeAllInChunk(event.getChunk());
		TempBlock.removeAllInChunk(event.getChunk());
		EarthAbility.revertInChunk(event.getChunk());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onTerrainChunkLoad(org.bukkit.event.world.ChunkLoadEvent event) {
		TempBlock.queueLoadedChunk(event.getChunk());
	}

	public static HashMap<Player, Pair<String, Player>> getBendingPlayerDeath() {
		return BENDING_PLAYER_DEATH;
	}

	public static Set<UUID> getRightClickPlayers() {
		return RIGHT_CLICK_INTERACT;
	}

	/**
	 * Use {@link #getRightClickPlayers()} instead.
	 */
	@Deprecated
	public static List<UUID> getRightClickInteract() {
		return new ArrayList<>(RIGHT_CLICK_INTERACT);
	}

	/**
	 * Deprecated. Use {@link OfflineBendingPlayer#isToggled()} instead.
	 * @return list of players with bending toggled off
	 */
	@Deprecated
	public static ArrayList<UUID> getToggledOut() {
		return BendingPlayer.getOfflinePlayers().values().stream().filter(player -> !player.isToggled()).map(OfflineBendingPlayer::getUUID).collect(Collectors.toCollection(ArrayList::new));
	}

	public static Map<Player, Integer> getJumpStatistics() {
		return JUMPS;
	}
}
