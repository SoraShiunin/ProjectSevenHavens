package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private record EntityUse(long tick, UUID cancelledTarget, boolean at) {}
	private static final Map<UUID, EntityUse> ENTITY_USES = new HashMap<>();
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
		var policy = BloodGate.BendingListener_spiritInputReserved;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> player != null;
		        case 2 -> admission(1, player, null, boundName, null, null);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean shieldReservesCast(Player player, String boundName) {
		var policy = BloodGate.BendingListener_shieldReservesCast;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> player != null;
		        case 2 -> admission(2, player, null, boundName, null, null);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean admission(int op, Player player, BendingPlayer profile, String name, ItemStack main, ItemStack off) {
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> inputReserved(player, name, false);
				case 2 -> "FireShield".equalsIgnoreCase(name);
				case 3 -> CoreAbility.hasAbility(player, FireShield.class);
				case 4 -> MultiAbilityManager.hasMultiAbilityBound(player);
				case 5 -> inputReserved(player, profile.getBoundAbilityName(), false);
				case 6 -> allowsComboInput(player, profile);
				case 7 -> main == null || main.getType().isAir();
				case 8 -> off == null || off.getType().isAir();
				case 9 -> ComboManager.use(player, ClickType.OFFHAND_TRIGGER, null);
				case 10 -> spiritInputReserved(player, profile.getBoundAbilityName());
				case 11 -> profile.canCurrentlyBendWithWeapons();
				case 12 -> profile.isElementToggled(Element.CHI);
				default -> throw new IllegalStateException("Unknown input admission step");
			};
			op = CastRoute.ADMISSION.next(op, result);
		}
		return op == -1;
	}

	// Evaluate release gestures as if holds that end on this edge had already closed.
	// Their actual cleanup runs at MONITOR, after cancellation has been resolved.
	private static boolean inputReserved(Player player, String boundName, boolean releasing) {
		return inputReserved(player, boundName, releasing, false);
	}

	private static boolean inputReserved(Player player, String boundName, boolean releasing, boolean reservedAirGesture) {
		if (player == null) return false;
		for (long path = BloodRules.intent_reservations(releasing, reservedAirGesture); path != 0; path >>>= 4) {
			boolean claimed = switch ((int) (path & 15)) {
				case 1 -> WildsControls.reserves(player);
				case 2 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
				case 3 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
				case 4 -> CoreAbility.hasAbility(player, RapidPunch.class);
				case 5 -> SpiritInputs.reserves(player, boundName, releasing);
				case 6 -> IceBullet.controlsInput(player);
				case 7 -> WaterSpoutWave.preparingForeignPunch(player, boundName) != null;
				case 8 -> releasing ? DarkInputs.reservesRelease(player, boundName) : DarkInputs.reserves(player, boundName);
				case 9 -> AirInput.reserves(player, boundName, false);
				case 13 -> AirInput.reserves(player, boundName, true);
				case 10 -> releasing ? FirebendingManager.reservesRelease(player, boundName) : FirebendingManager.reserves(player, boundName);
				case 11 -> releasing ? EarthInput.reservesRelease(player, boundName) : EarthInput.reserves(player, boundName);
				case 12 -> releasing ? WaterInputs.reservesRelease(player, boundName) : WaterInputs.reserves(player, boundName);
				default -> throw new IllegalStateException("Unknown reservation check");
			};
			if (claimed) return true;
		}
		return false;
	}

	public static boolean useBlocked(Player player) {
		return restrictedInput(player, null, 1);
	}

	// 0 movement, 1 use, 2/3 sneak down/up, 4 contact, 5 swing.
	private static boolean restrictedInput(Entity entity, BendingPlayer profile, int gesture) {
		for (long path = BloodRules.intent_restrictions(gesture); path != 0; path >>>= 4) {
			boolean blocked = switch ((int) (path & 15)) {
				case 1 -> MovementHandler.isStopped(entity);
				case 2 -> Bloodbending.isBloodbent(entity);
				case 3 -> BloodInputs.held((Player) entity);
				case 4 -> Suffocate.isBreathbent(entity);
				case 5 -> com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster((Player) entity);
				case 6 -> profile.isChiBlocked();
				case 7 -> Bloodbending.isBloodbent(entity) && !"AvatarState".equalsIgnoreCase(profile.getBoundAbilityName());
				case 8 -> MovementHandler.blocksAttacks(entity);
				default -> throw new IllegalStateException("Unknown input restriction");
			};
			if (blocked) return true;
		}
		return false;
	}

	private static boolean iceInput(Player player, boolean right) {
		var ice = CoreAbility.getAbility(player, IceBullet.class);
		var gate1 = BloodGate.BendingListener_iceInput_gate1.observe(ice == null);
		if (gate1.probe == 2) gate1 = gate1.observe(ice.ownsInput());
		if (gate1.accept()) return false;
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
		if (BloodRules.input_wall_pair(last != null, last != null ? last.tick() : 0L,
				last != null && last.contact(), tick, contact)) {
			WALL_GESTURES.remove(player.getUniqueId());
		} else {
			WALL_GESTURES.put(player.getUniqueId(), new WallGesture(tick, contact));
			WallRun.punch(player);
		}
		if (iceInput(player, false)) return true;
		String selected = profile.getBoundAbilityName();
		var wave = WaterSpoutWave.preparingForeignPunch(player, selected);
		var decision1 = BloodGate.BendingListener_reservedPunch_decision1.observe(wave == null);
		if (decision1.probe == 2) decision1 = decision1.observe(AirInput.heldShield(player));
		boolean shield = decision1.accept();
		var decision2 = BloodGate.BendingListener_reservedPunch_decision2.observe(wave == null);
		if (decision2.probe == 2) decision2 = decision2.observe(shield);
		if (decision2.probe == 3) decision2 = decision2.observe(CoreAbility.hasAbility(player, Tornado.class));
		boolean tornado = decision2.accept();
		var decision3 = BloodGate.BendingListener_reservedPunch_decision3.observe(tornado);
		if (decision3.probe == 2) decision3 = decision3.observe("Twister".equalsIgnoreCase(selected));
		if (decision3.probe == 3) decision3 = decision3.observe(ComboManager.canDebugBind(player, profile.getBoundAbility()));
		boolean debugTwister = decision3.accept();
		var decision4 = BloodGate.BendingListener_reservedPunch_decision4.observe(wave != null);
		if (decision4.probe == 2) decision4 = decision4.observe("IceWave".equalsIgnoreCase(selected));
		if (decision4.probe == 3) decision4 = decision4.observe(ComboManager.canDebugBind(player, profile.getBoundAbility()));
		boolean debugWave = decision4.accept();
		int owner = BloodRules.intent_reserved_punch(wave != null, shield, tornado, "AirBlast".equalsIgnoreCase(selected), debugTwister, debugWave);
		int[] path = new int[24];
		int op = BloodRules.casts_reserved(owner, path);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> profile.canCurrentlyBendWithWeapons();
				case 2 -> profile.getBoundAbility() != null;
				case 3 -> profile.canBendIgnoreCooldowns(profile.getBoundAbility());
				case 4 -> inputReserved(player, selected, false, true);
				case 5 -> { ComboManager.airStreamPunch(player, contact); yield true; }
				case 6 -> { ComboManager.twisterFinish(player, contact); yield true; }
				case 7 -> wave.acceptsReservedIceWavePunch(selected);
				case 8 -> wave.acceptsReservedIceWavePunch("PhaseChange");
				case 9 -> CoreAbility.hasAbility(player, RapidPunch.class);
				case 10 -> { ComboManager.punch(player, contact); yield true; }
				default -> throw new IllegalStateException("Unknown reserved punch");
			};
			op = path[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	// These routes are independent of the player and world. Load them lazily
	// after plugin initialization and keep every live handle local to the event.
	private record CastRoute(int start, int[] edges) {
		static CastRoute load(int size, java.util.function.ToIntFunction<int[]> rules) {
			int[] edges = new int[size];
			return new CastRoute(rules.applyAsInt(edges), edges);
		}
		int next(int op, boolean result) { return edges[op * 2 + (result ? 1 : 0)]; }

		static final CastRoute FLOW = load(60, p -> BloodRules.casts_physics(1, p));
		static final CastRoute LEVEL = load(60, p -> BloodRules.casts_physics(2, p));
		static final CastRoute FORM = load(60, p -> BloodRules.casts_physics(3, p));
		static final CastRoute FADE = load(60, p -> BloodRules.casts_physics(4, p));
		static final CastRoute PHYSICS = load(60, p -> BloodRules.casts_physics(5, p));
		static final CastRoute MINING = load(40, BloodRules::casts_mining);
		static final CastRoute BOUND = load(10, BloodRules::casts_bound);
		static final CastRoute OBSERVERS = load(68, BloodRules::releases_observers);
		static final CastRoute ADMISSION = load(42, BloodRules::releases_admission);
		static final CastRoute EXCHANGE = load(24, BloodRules::releases_exchange);
		static final CastRoute MOVE = load(48, BloodRules::casts_movement);
		static final CastRoute VARIANTS = load(280, BloodRules::casts_variants);
		static final CastRoute TERRAIN_EDIT = load(52, BloodRules::eventland_edit);
		static final CastRoute INTERRUPT = load(22, BloodRules::eventland_interrupt);
		static final CastRoute FALLING = load(24, BloodRules::eventland_falling);
		static final CastRoute ENTITY_USE = load(36, BloodRules::eventland_entity);
		static final CastRoute ARMOR = load(12, BloodRules::eventland_armor);
		static final CastRoute PISTON = load(14, BloodRules::eventland_piston);
	}

	private static boolean allowsComboInput(final Player player, final BendingPlayer bPlayer) {
		return admission(4, player, bPlayer, null, null, null);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBendingInterrupted(EntityDamageEvent event) {
		long plan = BloodRules.events_interrupt(event.getFinalDamage(), false);
		if (plan == 0 || GeneralMethods.isFakeEvent(event) || !(event.getEntity() instanceof Player player)
				|| BendingPlayer.isWorldDisabled(player.getWorld())) return;
		interruptDamage(player, plan);
	}

	private static void interruptDamage(Player player, long plan) {
		CastRoute route = CastRoute.INTERRUPT;
		SweatLash sweat = null;
		UndertowRescue rescue = null;
		EarthGrab grab = null;
		Combustion charge = null;
		int op = route.start();
		while (op != 0) {
			if (op == -1) {
				if (plan == 0) return;
				op = (int) (plan & 15);
				plan >>>= 4;
			}
			boolean result = switch (op) {
				case 1 -> { Suffocate.interrupt(player); yield true; }
				case 2 -> { Tremorsense.interruptListen(player); yield true; }
				case 3 -> (sweat = CoreAbility.getAbility(player, SweatLash.class)) != null;
				case 4 -> (rescue = CoreAbility.getAbility(player, UndertowRescue.class)) != null;
				case 5 -> (grab = CoreAbility.getAbility(player, EarthGrab.class)) != null;
				case 6 -> (charge = CoreAbility.getAbility(player, Combustion.class)) != null;
				case 7 -> { sweat.interrupt(); yield true; }
				case 8 -> { rescue.interrupt(); yield true; }
				case 9 -> { grab.remove(); yield true; }
				case 10 -> { charge.destabilize(); yield true; }
				default -> throw new IllegalStateException("Unknown damage interruption");
			};
			op = route.next(op, result);
		}
	}
	@EventHandler(ignoreCancelled = true)
	public void onHungerExhaustion(org.bukkit.event.entity.EntityExhaustionEvent event) {
		if (event.getEntity() instanceof Player player) {
			float amount = event.getExhaustion();
			if (BloodRules.casts_uses_hunger(amount)) event.setExhaustion(BloodRules.casts_exhaustion(amount, PassiveHandler.hungerFactor(player)));
		}
	}
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void protectSelectedSource(org.bukkit.event.block.BlockDamageEvent event) {
		var liveBranch89 = BloodGate.BendingListener_protectSelectedSource_branch1.observe(BlockSource.reservedMiningClick(event.getPlayer(), event.getBlock()));
		if (liveBranch89.probe == 2) liveBranch89 = liveBranch89.observe(BlockSource.selectsOnPunch(event.getPlayer(), event.getBlock()));
		if (liveBranch89.accept()) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockBreak(final BlockBreakEvent event) {
		var gate2 = BloodGate.BendingListener_onBlockBreak_gate1.observe(com.projectsevenhavens.interaction.PermanentTerrain.checking(event));
		if (gate2.probe == 2) gate2 = gate2.observe(BlockSource.reservedMiningClick(event.getPlayer(), event.getBlock()));
		if (gate2.accept()) {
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
		CoreAbility ability = null;
		Tremorsense tremorsense = null;
		CastRoute route = CastRoute.MINING;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> bPlayer.isElementToggled(Element.EARTH);
				case 2 -> bPlayer.isPassiveToggled(Element.EARTH);
				case 3 -> (tremorsense = CoreAbility.getAbility(player, Tremorsense.class)) != null;
				case 4 -> block.equals(tremorsense.getBlock());
				case 5 -> tremorsense.canBreak();
				case 6 -> { tremorsense.setUpBreaking(); event.setCancelled(true); yield true; }
				case 7 -> bPlayer.isElementToggled(Element.WATER);
				case 8 -> bPlayer.isToggled();
				case 9 -> "Surge".equalsIgnoreCase(abil);
				case 10 -> "Torrent".equalsIgnoreCase(abil);
				case 11 -> "WaterSpout".equalsIgnoreCase(abil);
				case 12 -> (ability = CoreAbility.getAbility(SurgeWall.class)) instanceof WaterAbility;
				case 13 -> (ability = CoreAbility.getAbility(Torrent.class)) instanceof WaterAbility;
				case 14 -> (ability = CoreAbility.getAbility(WaterSpoutWave.class)) instanceof WaterAbility;
				case 15 -> (ability = CoreAbility.getAbility(abil)) instanceof WaterAbility;
				case 16 -> ((WaterAbility) ability).allowBreakPlants();
				case 17 -> WaterAbility.isPlant(block);
				case 18 -> WaterAbility.isPlantbendable(player, block.getType(), false);
				case 19 -> { editTerrain(block, event, BloodRules.intent_terrain(false)); yield true; }
				default -> throw new IllegalStateException("Unknown block break operation");
			};
			op = route.next(op, result);
		}
		if (op == -1) event.setCancelled(true);
	}

	// Block ownership may change when a cast ends. Query the next owner only
	// after the previous callback. Only pending player breaks have an event.
	private static void editTerrain(Block block, BlockBreakEvent event, long steps) {
		CastRoute route = CastRoute.TERRAIN_EDIT;
		EarthBlast blast = null;
		int op = route.start();
		while (op != 0) {
			if (op == -1) {
				if (steps == 0) return;
				op = (int) (steps & 15);
				steps >>>= 4;
			}
			boolean result = switch (op) {
				case 1, 9 -> PhaseChange.getFrozenBlocksAsBlock().contains(block);
				case 2, 10 -> SurgeWall.getWallBlocks().containsKey(block);
				case 3, 11 -> SurgeWave.canThaw(block);
				case 4 -> LavaFlow.isLavaFlowBlock(block);
				case 5, 12 -> EarthAbility.getMovedEarth().containsKey(block);
				case 6 -> TempBlock.ownsForEdit(block);
				case 7 -> DensityShift.isPassiveSand(block);
				case 8 -> WaterBubble.isAir(block);
				case 13 -> (blast = EarthBlast.getBlastFromSource(block)) != null;
				case 14 -> { blast.remove(); yield true; }
				case 15, 22 -> PhaseChange.thaw(block);
				case 16, 19 -> { event.setCancelled(true); yield true; }
				case 17, 24 -> { SurgeWave.thaw(block); yield true; }
				case 18 -> LavaFlow.removeBlock(block);
				case 20 -> { TempBlock.revertBlock(block, Material.AIR); yield true; }
				case 21 -> { DensityShift.revertSand(block); yield true; }
				case 23 -> { block.setType(Material.AIR); yield true; }
				case 25 -> { EarthAbility.removeRevertIndex(block); yield true; }
				default -> throw new IllegalStateException("Unknown terrain edit");
			};
			op = route.next(op, result);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockFlowTo(final BlockFromToEvent event) {
		Block target = event.getToBlock();
		Block source = event.getBlock();
		protectCell(event, source, target, TempBlock.get(source), CastRoute.FLOW);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onFluidLevelChange(final FluidLevelChangeEvent event) {
		protectCell(event, event.getBlock(), null, null, CastRoute.LEVEL);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockForm(final BlockFormEvent event) {
		protectCell(event, event.getBlock(), null, null, CastRoute.FORM);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockMeltEvent(final BlockFadeEvent event) {
		protectCell(event, event.getBlock(), null, null, CastRoute.FADE);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockPhysics(final BlockPhysicsEvent event) {
		protectCell(event, event.getBlock(), null, null, CastRoute.PHYSICS);
	}

	private static void protectCell(Cancellable event, Block block, Block target, TempBlock from, CastRoute route) {
		int face = 0;
		Block neighbor = null;
		Material type = null;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> TempBlock.owns(target);
				case 2 -> TempBlock.owns(block);
				case 3 -> from != null && from.allowsOutflow();
				case 4 -> BendingPlayer.isWorldDisabled(block.getWorld());
				case 5 -> ElementalAbility.isLava(block);
				case 6 -> EarthPassive.canFlowFromTo(block, target);
				case 7 -> ElementalAbility.isWater(block);
				case 8 -> WaterBubble.isAir(target);
				case 9 -> WaterManipulation.canFlowFromTo(block, target);
				case 10 -> TempBlock.isTouchingTempBlock(block);
				case 11 -> WaterManipulation.canPhysicsChange(block);
				case 12 -> EarthPassive.canPhysicsChange(block);
				case 13 -> block.getType().name().endsWith("_CONCRETE_POWDER");
				case 14 -> face < GeneralMethods.ADJACENT_FACES.size();
				case 15 -> {
					neighbor = block.getRelative(GeneralMethods.ADJACENT_FACES.get(face++));
					yield neighbor.getType() == Material.WATER;
				}
				case 16, 28 -> TempBlock.isTempBlock(neighbor);
				case 17 -> block.getType() == Material.FIRE;
				case 18 -> PhaseChange.getFrozenBlocksAsBlock().contains(block);
				case 19 -> SurgeWave.canThaw(block);
				case 20 -> Torrent.canThaw(block);
				case 21 -> EarthAbility.getPreventPhysicsBlocks().contains(block);
				case 22 -> (type = block.getType()) == Material.SAND;
				case 23 -> type == Material.RED_SAND;
				case 24 -> type == Material.GRAVEL;
				case 25 -> type == Material.ANVIL;
				case 26 -> type == Material.DRAGON_EGG;
				case 27 -> {
					neighbor = block.getRelative(BlockFace.DOWN);
					yield ElementalAbility.isAir(neighbor.getType());
				}
				default -> throw new IllegalStateException("Unknown block physics operation");
			};
			op = route.next(op, result);
		}
		if (op < 0) event.setCancelled(op == -1);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onBlockPlace(final BlockPlaceEvent event) {
		final Player player = event.getPlayer();
		if (restrictedInput(player, null, 0)) {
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
		var gate3 = BloodGate.BendingListener_confirmedPlacement_gate1.observe(heldType == Material.FLINT_AND_STEEL);
		if (gate3.probe == 2) gate3 = gate3.observe(heldType == Material.FIRE_CHARGE);
		if (gate3.accept()) return;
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
		var gate4 = BloodGate.BendingListener_protectDispenserTarget_gate1.observe(item != Material.BUCKET);
		if (gate4.probe == 2) gate4 = gate4.observe(item == Material.MILK_BUCKET);
		if (gate4.probe == 3) gate4 = gate4.observe(item.name().endsWith("_BUCKET"));
		if (gate4.accept()) return;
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
		var gate5 = BloodGate.BendingListener_refreshAfterElementEdit_gate1.observe(player == null);
		if (gate5.probe == 2) gate5 = gate5.observe(pendingElementRefresh.add(player.getUniqueId()));
		if (gate5.accept()) return;
		Bukkit.getScheduler().runTask(plugin, () -> {
			pendingElementRefresh.remove(player.getUniqueId());
			if (!player.isOnline()) return;
			BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
			var liveBranch90 = BloodGate.BendingListener_refreshAfterElementEdit_branch1.observe(profile == null);
			if (liveBranch90.probe == 2) liveBranch90 = liveBranch90.observe(profile.getPlayer() != player);
			if (liveBranch90.accept()) return;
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
		TempFallingBlock tracked = null;
		CastRoute route = CastRoute.FALLING;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1, 11 -> event.isCancelled();
				case 2 -> TempBlock.owns(event.getBlock());
				case 3, 10 -> disabled;
				case 4 -> restrictedInput(entity, null, 0);
				case 5, 8 -> { event.setCancelled(true); yield true; }
				case 6 -> entity instanceof FallingBlock;
				case 7 -> LavaSurge.getAllFallingBlocks().remove((FallingBlock) entity);
				case 9 -> (tracked = TempFallingBlock.get((FallingBlock) entity)) != null;
				default -> throw new IllegalStateException("Unknown falling block operation");
			};
			op = route.next(op, result);
		}
		if (op == 0) return;
		// Vanilla must never place a tracked block, even if its hook fails.
		event.setCancelled(true);
		try {
			if (op == -2) tracked.tryPlace();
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
		var gate6 = BloodGate.BendingListener_handleTempBlockDamage_gate1.observe(block == null);
		if (gate6.probe == 2) gate6 = gate6.observe(BendingPlayer.isWorldDisabled(block.getWorld()));
		if (gate6.probe == 3) gate6 = gate6.observe(GeneralMethods.isFakeEvent(event));
		if (gate6.accept()) return;
		TempBlock temp = TempBlock.get(block);
		if (temp == null) return;
		var decision5 = BloodGate.BendingListener_handleTempBlockDamage_decision1.observe(EarthAbility.isEarthbendable(block.getType(), true, true, true));
		if (decision5.probe == 2) decision5 = decision5.observe(GeneralMethods.isSolid(block));
		boolean solidEarth = decision5.accept();
		var decision6 = BloodGate.BendingListener_handleTempBlockDamage_decision2.observe(solidEarth);
		if (decision6.probe == 2) decision6 = decision6.observe(event.getCause() == DamageCause.LAVA);
		if (decision6.probe == 3) decision6 = decision6.observe(EarthAbility.isLava(block));
		boolean lava = decision6.accept();
		CoreAbility ability = lava ? temp.getAbility().orElse(null) : null;
		boolean flow = ability instanceof LavaFlow;
		var decision7 = BloodGate.BendingListener_handleTempBlockDamage_decision3.observe(flow);
		if (decision7.probe == 2) decision7 = decision7.observe(event.getEntity().equals(ability.getPlayer()));
		if (decision7.probe == 3) decision7 = decision7.observe(GeneralMethods.isRegionProtectedFromBuild(ability, event.getEntity().getLocation()));
		boolean exempt = decision7.accept();
		long plan = BloodRules.events_terrain_damage(solidEarth, lava, ability != null, flow, exempt, !solidEarth && !lava && temp.canSuffocate());
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> event.setCancelled(true);
				case 2 -> new FireDamageTimer(event.getEntity(), ability.getPlayer(), ability, true);
				case 3 -> FireDamageTimer.dealFlameDamage(event.getEntity(), damage);
				case 4 -> FireDamageTimer.dealFlameDamage(event.getEntity(), ConfigManager.getConfig().getDouble("Abilities.Earth.LavaFlow.ContactDamage", BloodTuning.Read_Earth_LavaFlow_ContactDamage));
			}
		}
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onEntityDamageEvent(final EntityDamageEvent event) {
		final Entity entity = event.getEntity();
		final Entity source = event.getDamageSource().getCausingEntity();
		boolean fake = GeneralMethods.isFakeEvent(event);
		var decision8 = BloodGate.BendingListener_onEntityDamageEvent_decision1.observe(fake);
		if (decision8.probe == 2) decision8 = decision8.observe(event.isCancelled());
		boolean cancelled = decision8.accept();
		double base = fake || cancelled ? 0 : event.getDamage();
		long plan = BloodRules.events_damage(damageKind(event.getCause()), fake, cancelled, base,
				entity instanceof LivingEntity, entity instanceof Player, source instanceof Player,
				base > 0 && entity instanceof LivingEntity && source != null && !source.equals(entity));
		EarthArmor armor = null;
		double beforeWard = 1, afterWard = 1, incoming = 1, outgoing = 1, rage = 1, damage = 0;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> armor = CoreAbility.getAbility((Player) entity, EarthArmor.class);
				case 2 -> {
					var gate7 = BloodGate.BendingListener_onEntityDamageEvent_gate1.observe(armor != null);
					if (gate7.probe == 2) gate7 = gate7.observe(armor.isFormed());
					if (gate7.accept()) {
						afterWard = armor.ward(event);
						if (afterWard <= 0) { event.setDamage(0); return; }
						beforeWard = event.getDamage();
					}
				}
				case 3 -> {
					BendingPlayer profile = BendingPlayer.getBendingPlayer((Player) entity);
					if (profile != null && profile.getStance() instanceof WarriorStance stance) incoming = stance.damageMultiplier(false);
				}
				case 4 -> {
					Player attacker = (Player) source;
					BendingPlayer profile = BendingPlayer.getBendingPlayer(attacker);
					if (profile != null && profile.getStance() instanceof WarriorStance stance) outgoing = stance.damageMultiplier(true);
					rage = Berserker.outgoingMultiplier(attacker, (LivingEntity) entity);
				}
				case 5 -> {
					double scale = BloodRules.input_combat_multiplier(beforeWard, afterWard, incoming, outgoing, rage);
					if (scale != 1) event.setDamage(event.getDamage() * scale);
				}
				case 6 -> damage = event.getDamage();
				case 7 -> { var liveBranch91 = BloodGate.BendingListener_onEntityDamageEvent_branch1.observe(event.getDamage(EntityDamageEvent.DamageModifier.BASE) == 0);
				if (liveBranch91.probe == 2) liveBranch91 = liveBranch91.observe(event.getFinalDamage() == 0);
				if (liveBranch91.accept()) return; }
				case 8 -> { if (BendingPlayer.isWorldDisabled(entity.getWorld())) return; }
				case 9 -> {
					if (FireAbility.getSourcePlayers().containsKey(entity.getLocation().getBlock())) {
						Block flame = entity.getLocation().getBlock();
						new FireDamageTimer(entity, FireAbility.getSourcePlayers().get(flame), FireAbility.getFlameSource(flame), true);
					}
				}
				case 10 -> {
					if (FireDamageTimer.isEnflamed(entity)) {
						event.setCancelled(true);
						FireDamageTimer.dealFlameDamage(entity, damage);
					}
				}
				case 11 -> {
					var gate8 = BloodGate.BendingListener_onEntityDamageEvent_gate2.observe(event.isCancelled());
					if (gate8.probe == 2) gate8 = gate8.observe(LavaFlow.handleOwnedContact(event));
					if (gate8.accept()) continue;
					Block block = event instanceof EntityDamageByBlockEvent byBlock ? byBlock.getDamager() : null;
					var gate9 = BloodGate.BendingListener_onEntityDamageEvent_gate3.observe(block == null);
					if (gate9.probe == 2) gate9 = gate9.observe(TempBlock.isTempBlock(block));
					if (gate9.accept()) {
						block = entity instanceof LivingEntity living ? living.getEyeLocation().getBlock() : entity.getLocation().getBlock();
					}
					handleTempBlockDamage(event, block, damage);
				}
				case 12 -> {
					BendingPlayer profile = BendingPlayer.getBendingPlayer((Player) entity);
					var gate10 = BloodGate.BendingListener_onEntityDamageEvent_gate4.observe(profile == null);
					if (gate10.probe == 2) gate10 = gate10.observe(profile.canBendInWorld());
					if (gate10.accept()) return;
				}
				case 13 -> { if (poweredJet((Player) entity)) event.setCancelled(true); }
			}
		}
	}

	// Stable values shared by the damage and player protection rules.
	private static int damageKind(DamageCause cause) {
		return switch (cause) {
			case ENTITY_ATTACK -> 1;
			case FIRE -> 2;
			case FIRE_TICK -> 3;
			case LAVA -> 4;
			case FLY_INTO_WALL -> 5;
			case FALL -> 6;
			case SUFFOCATION -> 7;
			default -> 0;
		};
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void observeBendingDamage(EntityDamageEvent event) {
		if (event.getEntity() instanceof LivingEntity victim) {
			var liveBranch92 = BloodGate.BendingListener_observeBendingDamage_branch1.observe(DamageHandler.isReceivingDamage(victim));
			if (liveBranch92.probe == 2) liveBranch92 = liveBranch92.observe(GeneralMethods.isFakeEvent(event));
			if (liveBranch92.accept()) DamageHandler.observeDamage(event);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onEntityDamageEventArmorIgnore(final EntityDamageEvent event) {
		var gate11 = BloodGate.BendingListener_onEntityDamageEventArmorIgnore_gate1.observe(DamageHandler.ignoreArmor(event.getEntity()));
		if (gate11.probe == 2) gate11 = gate11.observe(GeneralMethods.isFakeEvent(event));
		if (gate11.accept()) {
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

		if (BENDING_ENTITY_DEATH.remove(entity) instanceof CoreAbility ability) {
			var liveBranch93 = BloodGate.BendingListener_onEntityDeath_branch1.observe(ability instanceof FireAbility);
			if (liveBranch93.probe == 2) liveBranch93 = liveBranch93.observe(FireDamageTimer.isEnflamed(entity));
			if (liveBranch93.accept()) {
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
		var liveBranch94 = BloodGate.BendingListener_onTemporarySpread_branch1.observe(TempBlock.owns(event.getBlock()));
		if (liveBranch94.probe == 2) liveBranch94 = liveBranch94.observe(TempBlock.owns(event.getSource()));
		if (liveBranch94.probe == 3) liveBranch94 = liveBranch94.observe(PlantRegrowth.awaitingRegrowth(event.getBlock()));
		if (liveBranch94.accept()) event.setCancelled(true);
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
		long steps = BloodRules.intent_terrain(true);
		for (final Block block : blocks) {
			if (TempBlock.ownsForEdit(block)) continue;
			PlantRegrowth.edited(block);
			editTerrain(block, null, steps);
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
		var gate12 = BloodGate.BendingListener_onEntityTransform_gate1.observe(event.getTransformReason() == EntityTransformEvent.TransformReason.SPLIT);
		if (gate12.probe == 2) gate12 = gate12.observe(event.getEntity() instanceof org.bukkit.entity.Slime);
		if (gate12.accept()) {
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
			if (restrictedInput(entity, null, 0)) event.setCancelled(true);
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

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHorizontalCollision(final HorizontalVelocityChangeEvent event) {
		// The legacy event constructor supplies no trajectory to measure.
		if (event.getStartPoint() == null || event.getEndPoint() == null) return;
		var gate13 = BloodGate.BendingListener_onHorizontalCollision_gate1.observe(event.getEntity() == event.getInstigator());
		if (gate13.probe == 2) gate13 = gate13.observe(event.getEntity() instanceof LivingEntity);
		if (gate13.accept()) {
			return;
		}

		final double minimumDistance = plugin.getConfig().getDouble("Properties.HorizontalCollisionPhysics.WallDamageMinimumDistance");
		final double maxDamage = plugin.getConfig().getDouble("Properties.HorizontalCollisionPhysics.WallDamageCap");
		double[] hit = new double[1];
		if (BloodRules.input_wall_impact(event.getDistanceTraveled(), minimumDistance, event.getDifference().length(), maxDamage, hit)) {
			DamageHandler.damageEntity(event.getEntity(), hit[0], event.getAbility());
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

		long plan = BloodRules.events_attribution(entity instanceof Player, attacker != null, coreAbility != null,
				entity instanceof Player && ConfigManager.languageConfig.get().getBoolean("DeathMessages.Enabled"));
		for (; plan != 0; plan >>>= 8) {
			switch ((int) (plan & 255)) {
				case 1 -> {
					Player player = (Player) entity;
					BENDING_PLAYER_DEATH.put(player, Pair.of(ability.getElement().getColor() + abilityName, attacker));
					long lifetime = (plan >>> 8) & 255;
					Bukkit.getScheduler().runTaskLater(plugin, () -> BENDING_PLAYER_DEATH.remove(player), lifetime);
					plan >>>= 8;
				}
				case 2, 3 -> {
					if (ProjectSevenHavens.isStatisticsEnabled()) {
						var stat = (plan & 255) == 2 ? com.projectsevenhavens.util.Statistic.PLAYER_KILLS : com.projectsevenhavens.util.Statistic.TOTAL_KILLS;
						StatisticsMethods.addStatisticAbility(attacker.getUniqueId(), coreAbility, stat, 1);
					}
				}
			}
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
		var decision9 = BloodGate.BendingListener_poweredJet_decision1.observe(jet != null);
		if (decision9.probe == 2) decision9 = decision9.observe(jet.isFlying());
		if (decision9.probe == 3) decision9 = decision9.observe(ski != null);
		if (decision9.probe == 4) decision9 = decision9.observe(ski.isFlying());
		return decision9.accept();
	}

	public static boolean supportedByFlight(Player player) {
		var policy = BloodGate.BendingListener_supportedByFlight;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> poweredJet(player);
		        case 2 -> CoreAbility.hasAbility(player, AirScooter.class);
		        case 3 -> CoreAbility.hasAbility(player, AirSpout.class);
		        case 4 -> FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDamage(final EntityDamageEvent event) {
		if (BendingPlayer.isWorldDisabled(event.getEntity().getWorld()) || GeneralMethods.isFakeEvent(event)
				|| !(event.getEntity() instanceof Player player)) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var gate14 = BloodGate.BendingListener_onPlayerDamage_gate1.observe(profile == null);
		if (gate14.probe == 2) gate14 = gate14.observe(profile.isChiBlocked());
		if (gate14.accept()) return;
		int cause = damageKind(event.getCause());
		String bound = profile.getBoundAbilityName();
		int[] checks = new int[3];
		long plan = BloodRules.events_defenses(cause, cause == 6 && supportedByFlight(player),
				"Shockwave".equalsIgnoreCase(bound), "Catapult".equalsIgnoreCase(bound), "AirBurst".equalsIgnoreCase(bound), checks);
		CoreAbility heat = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> { Shockwave.forgetLanding(player); event.setCancelled(true); }
				case 2, 3, 4, 10 -> {
					int landing = (int) (plan & 15);
					if (profile.hasElement(Element.EARTH)) {
						if (landing == 2) new Shockwave(player, true);
						else if (landing == 3) new EarthPillars(player, true);
					}
					var liveBranch95 = BloodGate.BendingListener_onPlayerDamage_branch1.observe(profile.hasElement(Element.AIR));
					if (liveBranch95.probe == 2) liveBranch95 = liveBranch95.observe(landing == 4);
					if (liveBranch95.accept()) new AirBurst(player, true);
				}
				case 5 -> {
					// Landing casts can alter registered passives. Resolve all three together now.
					CoreAbility[] passive = { CoreAbility.getAbility(GracefulDescent.class),
							CoreAbility.getAbility(DensityShift.class), CoreAbility.getAbility(HydroSink.class) };
					for (int index : checks) {
						if (catchesFall(player, profile, passive[index])) {
							event.setCancelled(true);
							break;
						}
					}
				}
				case 6 -> {
					if (event.isCancelled()) continue;
					double spirit = com.projectsevenhavens.spirit.listeners.Passives.fallMultiplier(profile);
					CoreAbility acrobatics = CoreAbility.getAbility(Acrobatics.class);
					var decision10 = BloodGate.BendingListener_onPlayerDamage_decision1.observe(acrobatics != null);
					if (decision10.probe == 2) decision10 = decision10.observe(profile.canBendPassive(acrobatics));
					if (decision10.probe == 3) decision10 = decision10.observe(profile.canUsePassive(acrobatics));
					if (decision10.probe == 4) decision10 = decision10.observe(PassiveManager.hasPassive(player, acrobatics));
					boolean agile = decision10.accept();
					double factor = BloodRules.input_fall_factor(spirit, agile, agile ? Acrobatics.getFallReductionFactor() : 0);
					if (factor < 1) event.setDamage(event.getDamage() * factor);
					if (factor <= 0) event.setCancelled(true);
					Flight flight = Manager.getManager(FlightHandler.class).getInstance(player);
					var effectGate1 = BloodGate.BendingListener_onPlayerDamage_effect1.observe(flight != null);
					if (effectGate1.probe == 2) effectGate1 = effectGate1.observe(flight.getPlayer() == flight.getSource());
					if (effectGate1.accept()) event.setCancelled(true);
				}
				case 7 -> heat = CoreAbility.getAbility(HeatControl.class);
				case 8 -> {
					var liveBranch96 = BloodGate.BendingListener_onPlayerDamage_branch2.observe(heat != null);
					if (liveBranch96.probe == 2) liveBranch96 = liveBranch96.observe(profile.hasElement(Element.FIRE));
					if (liveBranch96.probe == 3) liveBranch96 = liveBranch96.observe(profile.canBendPassive(heat));
					if (liveBranch96.probe == 4) liveBranch96 = liveBranch96.observe(profile.canUsePassive(heat));
					if (liveBranch96.probe == 5) liveBranch96 = liveBranch96.observe(HeatControl.canBurn(player));
					if (liveBranch96.accept()) event.setCancelled(true);
				}
				case 9 -> {
					var gate15 = BloodGate.BendingListener_onPlayerDamage_gate2.observe(profile.hasElement(Element.EARTH));
					if (gate15.probe == 2) gate15 = gate15.observe(TempBlock.isTempBlock(player.getEyeLocation().getBlock()));
					if (gate15.accept()) {
						event.setDamage(0D);
						event.setCancelled(true);
					}
				}
			}
		}
	}

	private static boolean catchesFall(Player player, BendingPlayer profile, CoreAbility ability) {
		var gate16 = BloodGate.BendingListener_catchesFall_gate1.observe(ability == null);
		if (gate16.probe == 2) gate16 = gate16.observe(ability.isEnabled());
		if (gate16.probe == 3) gate16 = gate16.observe(profile.hasElement(ability.getElement()));
		if (gate16.probe == 4) gate16 = gate16.observe(profile.canBendPassive(ability));
		if (gate16.probe == 5) gate16 = gate16.observe(profile.canUsePassive(ability));
		if (gate16.probe == 6) gate16 = gate16.observe(PassiveManager.hasPassive(player, ability));
		if (gate16.accept()) return false;
		return switch (ability) {
			case DensityShift ignored -> DensityShift.softenLanding(player);
			case HydroSink ignored -> HydroSink.applyNoFall(player);
			default -> true;
		};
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
			var liveBranch97 = BloodGate.BendingListener_onPlayerDamageFinal_branch1.observe(bPlayer != null);
			if (liveBranch97.probe == 2) liveBranch97 = liveBranch97.observe(AvatarState.activateLowHealth(bPlayer, event.getFinalDamage(), event.getFinalDamage() >= player.getHealth()));
			if (liveBranch97.accept()) {
				event.setDamage(0D);
				event.setCancelled(true);
			}
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCommittedCombustionHit(EntityDamageEvent event) {
		if (event.getEntity() instanceof Player player) interruptDamage(player, BloodRules.events_interrupt(event.getFinalDamage(), true));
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
		if (BloodRules.events_tracks_contact(selected instanceof QuickStrike, selected instanceof SwiftKick,
				selected instanceof RapidPunch, selected instanceof RopeArrow,
				selected instanceof com.projectsevenhavens.chiblocking.Backstab,
				selected instanceof com.projectsevenhavens.chiblocking.Jab,
				selected instanceof com.projectsevenhavens.chiblocking.NinjaStance,
				selected instanceof com.projectsevenhavens.ability.ComboAbility,
				selected instanceof com.projectsevenhavens.spirit.ability.light.Lumen)) {
			MELEE_CONTACTS.put(player.getUniqueId(), CoreAbility.getCurrentTick());
			ChiContact.discardAim(player);
			com.projectsevenhavens.spirit.ability.light.Lumen.discardAim(player);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerDamageByPlayer(final EntityDamageByEntityEvent event) {
		final Entity source = event.getDamager();
		final Entity entity = event.getEntity();
		var gate17 = BloodGate.BendingListener_onPlayerDamageByPlayer_gate1.observe(BendingPlayer.isWorldDisabled(entity.getWorld()));
		if (gate17.probe == 2) gate17 = gate17.observe(GeneralMethods.isFakeEvent(event));
		if (gate17.accept()) {
			return;
		}

		final FireBlastCharged fireball = FireBlastCharged.getFireball(source);
		switch (BloodRules.events_attack(fireball != null, fireball == null && MovementHandler.blocksAttacks(source))) {
			case 1 -> event.setCancelled(true);
			case 2 -> {
				event.setCancelled(true);
				fireball.dealDamage(entity);
			}
		}
	}

	// Only read the binding, target block and permissions when each callback runs.
	private static boolean preparePunch(Player player, BendingPlayer profile, Cancellable event, Entity target,
			PlayerInteractEvent interaction) {
		int[] plan = new int[48];
		int op = BloodRules.dispatch_punch(interaction == null, target instanceof LivingEntity,
				interaction != null && interaction.getAction() == Action.LEFT_CLICK_BLOCK, plan);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
				case 2 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
				case 3 -> spiritInputReserved(player, profile.getBoundAbilityName());
				case 4 -> restrictedInput(player, profile, 4);
				case 5 -> restrictedInput(player, profile, 5);
				case 6 -> CooperativeMove.punch(player, profile);
				case 7 -> CooperativeMove.punch(player, profile);
				case 8 -> reservedPunch(player, profile, true);
				case 9 -> reservedPunch(player, profile, false);
				case 10 -> profile.getBoundAbility() instanceof QuickStrike;
				case 11 -> BlockSource.selectsOnPunch(player, interaction.getClickedBlock());
				case 12 -> { BlockSource.update(player, ClickType.LEFT_CLICK); yield true; }
				case 13 -> profile.canCurrentlyBendWithWeapons();
				case 14 -> { ChatUtil.castInput(player); yield true; }
				case 15 -> { event.setCancelled(true); yield true; }
				case 16 -> { MELEE_CONTACTS.put(player.getUniqueId(), CoreAbility.getCurrentTick()); yield true; }
				case 17 -> { ChatUtil.discardInput(player); yield true; }
				case 18 -> spiritInputReserved(player, "QuickStrike");
				case 19 -> QuickStrike.strikeRidge(player, interaction.getClickedBlock());
				case 20 -> {
					BlockSource.reserveMiningClick(player, interaction.getClickedBlock());
					interaction.setUseInteractedBlock(Event.Result.DENY);
					yield true;
				}
				case 21 -> allowsComboInput(player, profile);
				case 22 -> ComboManager.punch(player, false);
				case 23 -> { ChatUtil.discardInput(player); yield true; }
				default -> throw new IllegalStateException("Unknown punch preparation stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBendingMelee(final EntityDamageByEntityEvent event) {
		final Entity source = event.getDamager();
		final Entity entity = event.getEntity();
		var gate18 = BloodGate.BendingListener_onBendingMelee_gate1.observe(BendingPlayer.isWorldDisabled(entity.getWorld()));
		if (gate18.probe == 2) gate18 = gate18.observe(GeneralMethods.isFakeEvent(event));
		if (gate18.probe == 3) gate18 = gate18.observe(MovementHandler.blocksAttacks(source));
		if (gate18.accept()) return;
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

		if (!preparePunch(sourcePlayer, bPLayer, event, entity, null)) return;
		final boolean chi = admission(10, sourcePlayer, bPLayer, null, null, null);
		final CoreAbility ability = bPLayer.getBoundAbility();
		long plan = BloodRules.events_melee(chi, entity instanceof LivingEntity, ability instanceof QuickStrike,
				ability instanceof SwiftKick, ability instanceof ChiAbility, ability instanceof com.projectsevenhavens.chiblocking.combo.Immobilize,
				ability instanceof RapidPunch, ability instanceof com.projectsevenhavens.chiblocking.Backstab);
		CoreAbility strike = null;
		int[] path = new int[50];
		int op = BloodRules.releases_melee(plan, path);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> ComboManager.addChiContact(sourcePlayer, entity);
				case 2, 3 -> bPLayer.canCurrentlyBendWithWeapons();
				case 4, 10 -> bPLayer.canBend(ability);
				case 5 -> (strike = new QuickStrike(sourcePlayer, entity)).isStarted();
				case 6 -> (strike = new SwiftKick(sourcePlayer, entity)).isStarted();
				case 7 -> (strike = new RapidPunch(sourcePlayer, entity)).isStarted();
				case 8 -> new com.projectsevenhavens.chiblocking.Backstab(sourcePlayer, (LivingEntity) entity).replacesMelee();
				case 9 -> {
					PlayerSwingEvent swing = new PlayerSwingEvent(sourcePlayer, entity);
					Bukkit.getPluginManager().callEvent(swing);
					yield swing.isCancelled();
				}
				case 11, 17 -> { ChatUtil.discardInput(sourcePlayer); yield true; }
				case 12, 16, 19 -> { event.setCancelled(true); yield true; }
				case 13 -> allowsComboInput(sourcePlayer, bPLayer);
				case 14 -> ComboManager.punch(sourcePlayer, entity instanceof LivingEntity ? entity : null);
				case 15 -> { MELEE_CONTACTS.put(sourcePlayer.getUniqueId(), CoreAbility.getCurrentTick()); yield true; }
				case 18 -> strike.isRemoved();
				default -> throw new IllegalStateException("Unknown melee input step");
			};
			op = path[op * 2 + (result ? 1 : 0)];
		}
    }

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCommittedChiHit(final EntityDamageByEntityEvent event) {
		if (event.getCause() != DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player source)
				|| !(event.getEntity() instanceof LivingEntity target)) return;
		long plan = BloodRules.events_commit(event.getFinalDamage(), target instanceof Player);
		var gate19 = BloodGate.BendingListener_onCommittedChiHit_gate1.observe(plan == 0);
		if (gate19.probe == 2) gate19 = gate19.observe(GeneralMethods.isFakeEvent(event));
		if (gate19.probe == 3) gate19 = gate19.observe(DamageHandler.isReceivingDamage(target));
		if (gate19.probe == 4) gate19 = gate19.observe(BendingPlayer.isWorldDisabled(target.getWorld()));
		if (gate19.accept()) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
		var gate20 = BloodGate.BendingListener_onCommittedChiHit_gate2.observe(profile == null);
		if (gate20.probe == 2) gate20 = gate20.observe(profile.canBendInWorld());
		if (gate20.accept()) return;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> { if (MultiAbilityManager.hasMultiAbilityBound(source)) return; }
				case 2 -> { if (com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(source)) return; }
				case 3 -> { if (com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(source)) return; }
				case 4 -> { if (useBlocked(source)) return; }
				case 5 -> { if (spiritInputReserved(source, profile.getBoundAbilityName())) return; }
				case 6 -> { if (!profile.isElementToggled(Element.CHI)) return; }
				case 7 -> {
					if (profile.getBoundAbility() instanceof Paralyze ability) {
						var liveBranch98 = BloodGate.BendingListener_onCommittedChiHit_branch1.observe(profile.canCurrentlyBendWithWeapons());
						if (liveBranch98.probe == 2) liveBranch98 = liveBranch98.observe(profile.canBend(ability));
						if (liveBranch98.accept()) {
						new Paralyze(source, target);
						return;
					}
					}
				}
				case 8 -> {
					Player victim = (Player) target;
					var effectGate2 = BloodGate.BendingListener_onCommittedChiHit_effect1.observe(ChiPassive.canBlockOnContact(profile, source, victim));
					if (effectGate2.probe == 2) effectGate2 = effectGate2.observe(ChiPassive.willChiBlock(source, victim));
					if (effectGate2.accept()) ChiPassive.blockChi(victim);
				}
			}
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
			
			var decision11 = BloodGate.BendingListener_onPlayerDeath_decision1.observe(element != null);
			if (decision11.probe == 2) decision11 = decision11.observe(HorizontalVelocityTracker.hasBeenDamagedByHorizontalVelocity(player));
			boolean impact = decision11.accept();
			long plan = BloodRules.events_death_message(element != null, element instanceof SubElement,
					impact, impact && Arrays.asList(HorizontalVelocityTracker.abils).contains(tempAbility));
			for (; plan != 0; plan >>>= 4) {
				int operation = (int) (plan & 15);
				if (operation == 1) {
					element = ((SubElement) element).getParentElement();
					continue;
				}
				String root = "Abilities." + element.getName() + ".";
				String key = switch (operation) {
					case 2 -> root + tempAbility + ".HorizontalVelocityDeath";
					case 3 -> root + tempAbility + ".DeathMessage";
					case 4 -> root + "Combo." + tempAbility + ".DeathMessage";
					default -> throw new IllegalStateException("Unknown death message");
				};
				if (ConfigManager.languageConfig.get().contains(key)) {
					deathMessage = ConfigManager.languageConfig.get().getString(key);
					break;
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
		var gate21 = BloodGate.BendingListener_onPlayerItemDrop_gate1.observe(bPlayer != null);
		if (gate21.probe == 2) gate21 = gate21.observe(bPlayer.getBoundAbility() != null);
		if (gate21.accept()) {
			DROPS.put(player.getUniqueId(), CoreAbility.getCurrentTick());
		}
	}

	// Bukkit can pre-cancel air interactions when there is no vanilla action to perform.
	@EventHandler(priority = EventPriority.HIGHEST)
	public void onComboUseAir(final PlayerInteractEvent event) {
		var gate22 = BloodGate.BendingListener_onComboUseAir_gate1.observe(event.getAction() != Action.RIGHT_CLICK_AIR);
		if (gate22.probe == 2) gate22 = gate22.observe(event.getHand() != EquipmentSlot.HAND);
		if (gate22.accept()) return;
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate23 = BloodGate.BendingListener_onComboUseAir_gate2.observe(bPlayer == null);
		if (gate23.probe == 2) gate23 = gate23.observe(bPlayer.canBendInWorld());
		if (gate23.probe == 3) gate23 = gate23.observe(useBlocked(player));
		if (gate23.probe == 4) gate23 = gate23.observe(event.useItemInHand() == Event.Result.DENY);
		if (gate23.accept()) return;
		dispatchUse(player, bPlayer, event, null, null, false);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerInteraction(final PlayerInteractEvent event) {
		final Player player = event.getPlayer();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate24 = BloodGate.BendingListener_onPlayerInteraction_gate1.observe(bPlayer == null);
		if (gate24.probe == 2) gate24 = gate24.observe(bPlayer.canBendInWorld());
		if (gate24.accept()) {
			return;
		}

		if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
		if (useBlocked(player)) { event.setCancelled(true); return; }
		if (event.getHand() == EquipmentSlot.HAND) dispatchUse(player, bPlayer, event, null, null, true);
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
		CastRoute route = CastRoute.ENTITY_USE;
		EntityUse gesture = null;
		Entity target = null;
		java.util.Iterator<org.bukkit.metadata.MetadataValue> markers = null;
		org.bukkit.metadata.MetadataValue marker = null;
		EarthGrab grab = null;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> bPlayer != null;
				case 2 -> bPlayer.canBendInWorld();
				case 3 -> useBlocked(player);
				case 4 -> event.getHand() == EquipmentSlot.HAND;
				case 5 -> com.projectsevenhavens.spirit.ability.primal.PrimalLink2.reservesAcceptance(
						player, event.getRightClicked(), event.getHand());
				case 6 -> {
					// INTERACT_AT and INTERACT can report a single gesture.
					gesture = ENTITY_USES.get(player.getUniqueId());
					yield gesture != null && gesture.tick() == CoreAbility.getCurrentTick();
				}
				case 7 -> {
					gesture = new EntityUse(CoreAbility.getCurrentTick(), null, event instanceof PlayerInteractAtEntityEvent);
					ENTITY_USES.put(player.getUniqueId(), gesture);
					target = event.getRightClicked();
					markers = target.getMetadata("earthgrab:trap").iterator();
					yield true;
				}
				case 8 -> markers.hasNext();
				case 9 -> (marker = markers.next()).getOwningPlugin() == plugin;
				case 10 -> {
					grab = marker.value() instanceof EarthGrab trap ? trap : null;
					yield grab != null;
				}
				case 11 -> grab.isRemoved();
				case 12 -> { grab.damageTrap(); yield true; }
				case 13 -> target.hasMetadata("temparmorstand");
				case 14 -> event.getRightClicked().hasMetadata("temparmorstand");
				case 15 -> event.getRightClicked().getUniqueId().equals(gesture.cancelledTarget());
				case 16 -> gesture.at() != (event instanceof PlayerInteractAtEntityEvent);
				case 17 -> ENTITY_USES.replace(player.getUniqueId(), gesture, new EntityUse(gesture.tick(), null, gesture.at()));
				default -> throw new IllegalStateException("Unknown entity use operation");
			};
			op = route.next(op, result);
		}
		if (op == -1) event.setCancelled(true);
		else if (op == -2) dispatchUse(player, bPlayer, null, event, target, false);
		if (target != null && event.isCancelled()) {
			ENTITY_USES.replace(player.getUniqueId(), gesture, new EntityUse(gesture.tick(), target.getUniqueId(), gesture.at()));
		}
	}

	// Dispatch the exact native interaction, including an off-axis entity hit.
	// Callbacks may replace the active equipment or binding. Do not prefetch them.
	private void dispatchUse(Player player, BendingPlayer profile, PlayerInteractEvent interaction,
			PlayerInteractEntityEvent use, Entity target, boolean block) {
		int[] plan = new int[58];
		FlightMultiAbility flight = null;
		HealingWaters healing = null;
		int op = BloodRules.dispatch_use(use != null, block, target instanceof Player, plan);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> profile.isChiBlocked();
				case 2 -> FlightMultiAbility.requestedCarry(player, (Player) target);
				case 3 -> profile.canCurrentlyBendWithWeapons();
				case 4 -> iceInput(player, true);
				case 5 -> FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId());
				case 6 -> {
					UUID uuid = player.getUniqueId();
					if (RIGHT_CLICK_INTERACT.add(uuid)) {
						Bukkit.getScheduler().runTaskLater(plugin, () -> RIGHT_CLICK_INTERACT.remove(uuid), 1L);
					}
					yield true;
				}
				case 7 -> (flight = CoreAbility.getAbility(player, FlightMultiAbility.class)) != null;
				case 8 -> allowsComboInput(player, profile);
				case 9 -> allowsComboInput(player, profile);
				case 10 -> "EarthSmash".equalsIgnoreCase(profile.getBoundAbilityName());
				case 11 -> "HealingWaters".equalsIgnoreCase(profile.getBoundAbilityName());
				case 12 -> "EarthSmash".equalsIgnoreCase(profile.getBoundAbilityName());
				case 13 -> { FlightMultiAbility.acceptCarryRequest(player, (Player) target, use); yield true; }
				case 14 -> (flight = CoreAbility.getAbility(player, FlightMultiAbility.class)) != null;
				case 15 -> { flight.requestCarry((Player) target); yield true; }
				case 16 -> { flight.requestAimedCarry(); yield true; }
				case 17 -> use != null ? ComboManager.use(player, ClickType.RIGHT_CLICK_ENTITY, null, target)
						: block ? ComboManager.use(player, ClickType.RIGHT_CLICK_BLOCK, interaction.getClickedBlock())
						: ComboManager.use(player, ClickType.RIGHT_CLICK, null);
				case 18 -> shieldReservesCast(player, profile.getBoundAbilityName());
				case 19 -> WildsControls.handle(profile, WildsInput.Action.USE, target, block ? interaction.getClickedBlock() : null);
				case 20 -> { use.setCancelled(true); yield true; }
				case 21 -> { interaction.setUseItemInHand(Event.Result.DENY); yield true; }
				case 22 -> { interaction.setUseInteractedBlock(Event.Result.DENY); yield true; }
				case 23 -> spiritInputReserved(player, "EarthSmash");
				case 24 -> shieldReservesCast(player, "EarthSmash");
				case 25 -> { new EarthSmash(player, ClickType.RIGHT_CLICK); yield true; }
				case 26 -> spiritInputReserved(player, profile.getBoundAbilityName());
				case 27 -> (healing = CoreAbility.getAbility(player, HealingWaters.class)) != null && healing.charged;
				case 28 -> { healing.click(); yield true; }
				default -> throw new IllegalStateException("Unknown right-click stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerItemDamage(final PlayerItemDamageEvent event) {
		CastRoute route = CastRoute.ARMOR;
		TempArmor armor = null;
		ItemStack damaged = null;
		ItemStack[] pieces = null;
		ItemStack piece = null;
		int index = 0;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> (armor = TempArmor.getVisibleTempArmor(event.getPlayer())) != null;
				case 2 -> {
					damaged = event.getItem();
					pieces = armor.getNewArmor();
					yield true;
				}
				case 3 -> index < pieces.length;
				case 4 -> (piece = pieces[index++]) != null;
				case 5 -> damaged.isSimilar(piece);
				default -> throw new IllegalStateException("Unknown temporary armor check");
			};
			op = route.next(op, result);
		}
		if (op == -1) event.setCancelled(true);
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
		var gate25 = BloodGate.BendingListener_onCastTurn_gate1.observe(event.isCancelled());
		if (gate25.probe == 2) gate25 = gate25.observe(event instanceof org.bukkit.event.player.PlayerTeleportEvent);
		if (gate25.probe == 3) gate25 = gate25.observe(to == null);
		if (gate25.probe == 4) gate25 = gate25.observe(to.getWorld() != player.getWorld());
		if (gate25.probe == 5) gate25 = gate25.observe(player.isInsideVehicle());
		if (gate25.probe == 6) gate25 = gate25.observe(Float.isFinite(to.getYaw()));
		if (gate25.accept()) {
			CAST_TURNS.remove(player);
			return;
		}
		final Location from = event.getFrom();
		var gate26 = BloodGate.BendingListener_onCastTurn_gate2.observe(from.getYaw() == to.getYaw());
		if (gate26.probe == 2) gate26 = gate26.observe(CAST_TURNS.containsKey(player));
		if (gate26.accept()) return;
		final float head = player.getLocation().getYaw();
		switch (BloodRules.input_turn(head, to.getYaw(), from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ())) {
			case 1 -> CAST_TURNS.put(player, new CastTurn(CoreAbility.getCurrentTick(), head, event));
			case 2 -> CAST_TURNS.remove(player);
			default -> {}
		}
	}

	static void clearTurns() {
		CAST_TURNS.clear();
	}

	static void applyCastTurn(Player player, Location eye) {
		if (!Bukkit.isPrimaryThread()) return;
		final CastTurn turn = CAST_TURNS.get(player);
		if (turn == null) return;
		final Location to = turn.movement().getTo();
		if (to == null || to.getWorld() != eye.getWorld() || !Float.isFinite(to.getYaw())) return;
		int facing = switch (player.getFacing()) {
			case SOUTH -> 0;
			case WEST -> 1;
			case NORTH -> 2;
			case EAST -> 3;
			default -> -1;
		};
		// Keep Java's saturating double-to-int conversion for extreme finite yaw values.
		if (BloodRules.input_cast_turn(turn.tick(), CoreAbility.getCurrentTick(), turn.priorHead(), eye.getYaw(),
				turn.movement().isCancelled(), player.isInsideVehicle(), (int) Math.floor(to.getYaw() / 90.0 + .5), facing)) {
			eye.setYaw(to.getYaw());
		}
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
		if (to == null) return;
		Location constrained = null;
		BendingPlayer profile = null;
		Vector bentVelocity = null;
		Material block = null;
		int current = 0;
		double rise = 0;
		CastRoute route = CastRoute.MOVE;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> FlightMultiAbility.permitsLevitationMove(player, from, to);
				case 2 -> SpiritInputs.permitsMove(player, to);
				case 3 -> (constrained = com.projectsevenhavens.util.FootRestraint.constrain(player, from, to)) == to;
				case 4 -> { event.setTo(constrained); to = constrained; yield true; }
				case 5 -> to == null || from.toVector().equals(to.toVector());
				case 6 -> {
					profile = BendingPlayer.getBendingPlayer(player);
					yield MovementHandler.isStopped(player);
				}
				case 7 -> CoreAbility.hasAbility(player, WaterSpout.class);
				case 8 -> CoreAbility.hasAbility(player, AirSpout.class);
				case 9 -> {
					double[] motion = new double[2];
					if (BloodRules.casts_spout(to.getX(), from.getX(), to.getZ(), from.getZ(), motion)) {
						event.getPlayer().setVelocity(new Vector(motion[0], 0, motion[1]));
					}
					yield true;
				}
				case 10 -> Bloodbending.isBloodbent(player);
				case 11 -> {
					BendingPlayer bender = Bloodbending.getBloodbender(player);
					yield bender != null && bender.isAvatarState();
				}
				case 12 -> {
					Location loc = Bloodbending.getBloodbendingLocation(player);
					yield player.getWorld().equals(loc.getWorld());
				}
				case 13 -> {
					bentVelocity = Bloodbending.getBloodbendingVector(player);
					yield bentVelocity != null && !player.getVelocity().equals(bentVelocity);
				}
				case 14 -> { player.setVelocity(bentVelocity); yield true; }
				case 15 -> profile != null;
				case 16 -> to.getBlock() != from.getBlock();
				case 17 -> { FirePassive.handle(player); yield true; }
				case 18 -> to.getY() > from.getY();
				case 19 -> (block = from.getBlock().getType()) == Material.VINE;
				case 20 -> block == Material.LADDER;
				case 21 -> {
					current = player.getStatistic(Statistic.JUMP);
					yield JUMPS.get(player) != current;
				}
				case 22 -> {
					JUMPS.put(player, current);
					rise = to.getY() - from.getY();
					yield BloodRules.input_jump(rise);
				}
				case 23 -> { Bukkit.getServer().getPluginManager().callEvent(new PlayerJumpEvent(player, rise)); yield true; }
				default -> throw new IllegalStateException("Unknown movement operation");
			};
			op = route.next(op, result);
		}
		if (op == -1) event.setCancelled(true);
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
		var gate27 = BloodGate.BendingListener_onSkiffJump_gate1.observe(event.getInput().isJump());
		if (gate27.probe == 2) gate27 = gate27.observe(player.getCurrentInput().isJump());
		if (gate27.probe == 3) gate27 = gate27.observe(player.isInsideVehicle());
		if (gate27.probe == 4) gate27 = gate27.observe(useBlocked(player));
		if (gate27.accept()) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var gate28 = BloodGate.BendingListener_onSkiffJump_gate2.observe(profile != null);
		if (gate28.probe == 2) gate28 = gate28.observe("CurrentSkiff".equals(profile.getBoundAbilityName()));
		if (gate28.probe == 3) gate28 = gate28.observe(spiritInputReserved(player, "CurrentSkiff"));
		if (gate28.accept()) {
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

		boolean releasing = false;
		boolean breathbent = false;
		String abilityName = null;
		int op = 13;
		while (op > 0) {
			boolean result = switch (op) {
				case 13 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
				case 14 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
				case 15 -> {
					releasing = !event.isSneaking();
					abilityName = bPlayer.getBoundAbilityName();
					yield !releasing;
				}
				case 16 -> (breathbent = Suffocate.isBreathbent(player));
				case 17 -> BloodRules.input_suffocate_veto(releasing, breathbent,
						"AirSwipe".equalsIgnoreCase(abilityName), "FireBlast".equalsIgnoreCase(abilityName),
						"EarthBlast".equalsIgnoreCase(abilityName), "WaterManipulation".equalsIgnoreCase(abilityName));
				case 18 -> restrictedInput(player, bPlayer, releasing ? 3 : 2);
				default -> throw new IllegalStateException("Unknown sneak check");
			};
			op = CastRoute.ADMISSION.next(op, result);
		}
		if (op == -1) event.setCancelled(true);
	}

	private void acceptSneak(PlayerToggleSneakEvent event) {
		Player player = event.getPlayer();
		CooperativeMove channel = TeamComboManager.recipe(player);
		BendingPlayer bPlayer = null;
		int[] plan = new int[54];
		boolean releasing = false, overlay = false, reserved = false;
		String abilityName = null;
		int op = BloodRules.releases_accept(plan);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> channel != null && channel.channelled();
				case 2 -> event.isSneaking();
				case 3 -> { channel.remove(); yield true; }
				case 4 -> event.isSneaking();
				case 5 -> TeamComboManager.optOut(player);
				case 6 -> event.isSneaking();
				case 7 -> { Tremorsense.interruptListen(player); yield true; }
				case 8 -> (bPlayer = BendingPlayer.getBendingPlayer(player)) != null;
				case 9 -> bPlayer.canBendInWorld();
				case 10 -> bPlayer.isChiBlocked();
				case 11 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
				case 12 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
				case 13 -> !(releasing = !event.isSneaking());
				case 14 -> SpiritInputs.sneak(player);
				case 15 -> {
					abilityName = bPlayer.getBoundAbilityName();
					yield overlay = MultiAbilityManager.hasMultiAbilityBound(player);
				}
				case 16 -> (reserved = inputReserved(player, abilityName, releasing));
				default -> throw new IllegalStateException("Unknown sneak admission stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		if (op != -1) return;
		CoreAbility ability = null;
		op = BloodRules.dispatch_sneak(!releasing, overlay, reserved, plan);
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> shieldReservesCast(player, abilityName);
				case 2 -> { BlockSource.update(player, ClickType.SHIFT_DOWN); yield true; }
				case 3 -> Suffocate.isBreathbent(player);
				case 4 -> shieldReservesCast(player, abilityName);
				case 5 -> { ability = bPlayer.getBoundAbility(); yield true; }
				case 6 -> PassiveManager.hasPassive(player, CoreAbility.getAbility(FerroControl.class));
				case 7 -> CoreAbility.hasAbility(player, FastSwim.class);
				case 8 -> ability != null;
				case 9 -> ability != null;
				case 10 -> Suffocate.isBreathbent(player);
				case 11 -> { ChatUtil.castInput(player, true); yield true; }
				case 12 -> bPlayer.canCurrentlyBendWithWeapons();
				case 13 -> ComboManager.sneak(player, releasing);
				case 14 -> { ChatUtil.discardInput(player); yield true; }
				case 15 -> WildsControls.handle(bPlayer, WildsInput.Action.SNEAK_DOWN, null, null);
				case 16 -> { new FerroControl(player); yield true; }
				case 17 -> PassiveManager.hasPassive(player, CoreAbility.getAbility(FastSwim.class));
				case 18 -> { new FastSwim(player); yield true; }
				case 19 -> shieldReservesCast(player, abilityName);
				case 20 -> bPlayer.canCurrentlyBendWithWeapons();
				case 21 -> bPlayer.canBendInWorld();
				case 22 -> MultiAbilityManager.hasMultiAbilityBound(player);
				case 23 -> { com.projectsevenhavens.spirit.listeners.Abilities.sneak(player, bPlayer); yield true; }
				case 24 -> ability instanceof AddonAbility;
				case 25 -> permitsBoundInput(player, bPlayer, ability, abilityName);
				case 26 -> { dispatchInput(player, bPlayer, ability, null); yield true; }
				default -> throw new IllegalStateException("Unknown sneak input stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFireShotsSlotChange(final PlayerItemHeldEvent event) {
		Player player = event.getPlayer();
		if (Preset.editingMode(player)) return;
		int slot = event.getNewSlot();
		long plan = BloodRules.events_slot(slot, event.getPreviousSlot(), false);
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> Shockwave.forgetLanding(player);
				case 2 -> RopeArrow.release(player);
				case 3 -> ChiContact.discardAim(player);
				case 4 -> com.projectsevenhavens.spirit.ability.light.Lumen.discardAim(player);
				case 5 -> AirInput.slotChanged(player, slot);
				case 6 -> FirebendingManager.slotChanged(player, slot);
				case 7 -> EarthInput.slotChanged(player, slot);
				case 8 -> WaterInputs.slotChanged(player, slot);
				case 9 -> DarkInputs.slotChanged(player, slot);
				case 10 -> SpiritInputs.slotChanged(player, slot);
				case 11 -> Suffocate.slotChanged(player, slot);
				case 12 -> Mend.slotChanged(player, slot);
			}
		}
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWaterManipulationSlotChange(final PlayerItemHeldEvent event) {
		Player player = event.getPlayer();
		if (Preset.editingMode(player)) return;
		int slot = event.getNewSlot();
		long plan = BloodRules.events_slot(slot, event.getPreviousSlot(), true);
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 13 -> BlockSource.slotChanged(player, slot);
				case 14 -> WaterManipulation.preparationSlotChanged(player, slot);
			}
		}
    }

	// Preserve the independent MONITOR registrations and the ordering of
	// accepted combo input ahead of release callbacks on that same edge.
	private static void observeSneak(PlayerToggleSneakEvent event, int op) {
		Player player = event.getPlayer();
		while (op > 0) {
			boolean result = switch (op) {
				case 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 20 -> event.isSneaking();
				case 12 -> WildsControls.handle(BendingPlayer.getBendingPlayer(player), WildsInput.Action.SNEAK_UP, null, null);
				case 13 -> { SpiritInputs.release(player); yield true; }
				case 14 -> { DarkInputs.release(player); yield true; }
				case 15 -> { WaterInputs.release(player); yield true; }
				case 16 -> { EarthInput.release(player); yield true; }
				case 17 -> { AirStream.stop(player); yield true; }
				case 18 -> { AirInput.release(player); yield true; }
				case 19 -> { FirebendingManager.release(player); yield true; }
				case 21 -> { Suffocate.remove(player); yield true; }
				case 22 -> { AirScooter.check(player); yield true; }
				case 23 -> { FlightMultiAbility.releaseRide(player); yield true; }
				case 24 -> { AirSwipe.releaseCharge(player); yield true; }
				case 25 -> { AirBurst.releaseCharge(player); yield true; }
				case 26 -> { WaterSpoutWave.releaseCharge(player); yield true; }
				case 27 -> { AirBreath.release(player); yield true; }
				case 28 -> { HealingWaters.release(player); yield true; }
				case 29 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
				case 30 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
				case 31 -> { Mend.release(player); yield true; }
				case 32 -> { PhaseChange.releaseMelt(player); yield true; }
				case 33 -> { FastSwim.release(player); yield true; }
				default -> throw new IllegalStateException("Unknown cast release step");
			};
			op = CastRoute.OBSERVERS.next(op, result);
		}
	}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpiritInputRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChargedFireBlastRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 2);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirScooterDismount(final PlayerToggleSneakEvent event) {
        observeSneak(event, 3);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirSwipeChargeRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 4);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirBurstChargeRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 5);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWaterSpoutWaveRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 6);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAirBreathRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 7);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHealingWatersRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 8);
    }


    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMendRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 9);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhaseChangeMeltRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 10);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFastSwimRelease(final PlayerToggleSneakEvent event) {
        observeSneak(event, 11);
    }

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlayerSlotChange(final PlayerItemHeldEvent event) {
		final Player player = event.getPlayer();
		int index = event.getNewSlot();
		boolean scale = com.projectsevenhavens.spirit.ability.spirit.SelfScale.modeSlot(player, index);
		var decision12 = BloodGate.BendingListener_onPlayerSlotChange_decision1.observe(scale);
		if (decision12.probe == 2) decision12 = decision12.observe(BendingPlayer.isWorldDisabled(player.getWorld()));
		boolean disabled = decision12.accept();
		int route = BloodRules.intent_slot(index, scale, disabled, !scale && !disabled && MultiAbilityManager.canChangeSlot(player, index));
		int[] plan = new int[16];
		int op = BloodRules.releases_slot(route, plan);
		int slot = plan[0];
		WaterArms arms = null;
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> { event.setCancelled(true); yield true; }
				case 2 -> { ChatUtil.displayMovePreview(player, slot); yield true; }
				case 3 -> { BendingBoardManager.changeActiveSlot(player, slot); yield true; }
				case 4 -> ConfigManager.defaultConfig.get().getBoolean("Abilities.Water.WaterArms.DisplayBoundMsg");
				case 5 -> (arms = WaterArms.active(player)) != null;
				case 6 -> { arms.displayBoundMsg(slot); yield true; }
				case 7 -> { Bukkit.getScheduler().runTaskLater(plugin, () -> Illumination.slotChange(player), 1L); yield true; }
				default -> throw new IllegalStateException("Unknown held slot step");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	/** Stop only the outgoing PSH casts, after the stored exchange succeeds. */
	static void interruptLoadout(Player player) {
		var outgoing = CoreAbility.getAbilitiesByInstances().stream()
				.filter(cast -> exchangeStep(CastRoute.EXCHANGE.start(), player, cast))
				.toList();
		exchangeStep(6, player, null);
		for (CoreAbility cast : outgoing) exchangeStep(9, player, cast);
	}

	private static boolean exchangeStep(int op, Player player, CoreAbility cast) {
		while (op > 0) {
			boolean result = switch (op) {
				case 1, 10 -> cast.getPlayer() == player;
				case 2, 9 -> cast.isRemoved();
				case 3 -> cast.getClass().getClassLoader() == ProjectSevenHavens.class.getClassLoader();
				case 4 -> cast instanceof com.projectsevenhavens.ability.PassiveAbility;
				case 5 -> cast instanceof WallRun;
				case 6 -> { ComboManager.forget(player); yield true; }
				case 7 -> { BlockSource.forget(player); yield true; }
				case 8 -> { MultiAbilityManager.remove(player); yield true; }
				case 11 -> { cast.remove(); yield true; }
				default -> throw new IllegalStateException("Unknown loadout step");
			};
			op = CastRoute.EXCHANGE.next(op, result);
		}
		return op == -1;
	}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOffhandPreset(final PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        var decision13 = BloodGate.BendingListener_onOffhandPreset_decision1.observe(bender == null);
        if (decision13.probe == 2) decision13 = decision13.observe(BloodRules.input_offhand_preset(bender.isToggled(), bender.getElements().isEmpty(), player.isDead(), BendingPlayer.isWorldDisabled(player.getWorld())));
        if (decision13.probe == 3) decision13 = decision13.observe(player.hasPermission("bending.command.preset.bind"));
        if (decision13.accept()) return;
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
		if (admission(6, player, bPlayer, null, main, off)) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onPlayerInteract(final PlayerInteractEvent event) {
		final Player player = event.getPlayer();
		var gate29 = BloodGate.BendingListener_onPlayerInteract_gate1.observe(BendingPlayer.isWorldDisabled(player.getWorld()));
		if (gate29.probe == 2) gate29 = gate29.observe(event.getHand() != EquipmentSlot.HAND);
		if (gate29.probe == 3) gate29 = gate29.observe(event.getAction() != Action.LEFT_CLICK_BLOCK);
		if (gate29.probe == 4) gate29 = gate29.observe(event.getAction() != Action.LEFT_CLICK_AIR);
		if (gate29.probe == 5) gate29 = gate29.observe(event.getAction() == Action.LEFT_CLICK_BLOCK);
		if (gate29.probe == 6) gate29 = gate29.observe(event.isCancelled());
		if (gate29.accept()) {
			return;
		}

		// Consume a pending drop only on eligible air clicks, including stale entries.
		boolean air = event.getAction() == Action.LEFT_CLICK_AIR;
		long tick = CoreAbility.getCurrentTick();
		Long dropped = air ? DROPS.remove(player.getUniqueId()) : null;
		Long contact = MELEE_CONTACTS.get(player.getUniqueId());
		if (BloodRules.input_suppress_swing(tick, air, dropped != null, dropped == null ? 0L : dropped,
				air && RIGHT_CLICK_INTERACT.contains(player.getUniqueId()), contact != null, contact == null ? 0L : contact)) {
			return;
		}

		var decision14 = BloodGate.BendingListener_onPlayerInteract_decision1.observe(BloodInputs.resist(player));
		if (decision14.probe == 2) decision14 = decision14.observe(BloodInputs.held(player));
		if (decision14.accept()) {
			event.setCancelled(true);
			return;
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

		if (!preparePunch(player, bPlayer, event, null, event)) return;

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
		var gate30 = BloodGate.BendingListener_onPlayerInteract_gate2.observe(bPlayer == null);
		if (gate30.probe == 2) gate30 = gate30.observe(bPlayer.canBendInWorld());
		if (gate30.accept()) {
			return;
		}

		// The active overlay owns its mode labels, even if a normal ability has the same name.
		final String multiAbility = MultiAbilityManager.getBoundMultiAbility(player);
		final CoreAbility ability = multiAbility == null ? bPlayer.getBoundAbility() : null;
		PlayerInteractEvent nativeSwing = nativeSwings.get(event);
		Block clicked = nativeSwing == null ? null : nativeSwing.getClickedBlock();
		long path = BloodRules.intent_swing(ability != null, ability instanceof AddonAbility, ability instanceof ChiAbility,
				event.getContact() == null, multiAbility != null, "WaterArms".equalsIgnoreCase(multiAbility), "Flight".equalsIgnoreCase(multiAbility));
		for (; path != 0; path >>>= 4) {
			switch ((int) (path & 15)) {
				case 1 -> { if (!permitsBoundInput(player, bPlayer, ability, bPlayer.getBoundAbilityName())) return; }
				case 2 -> ChiContact.punchAir(player, ability, event, nativeSwings.get(event));
				case 3 -> { if (WildsControls.handle(bPlayer, WildsInput.Action.PUNCH, event.getContact(), clicked)) return; }
				case 4 -> { if (!bPlayer.canCurrentlyBendWithWeapons()) return; }
				case 5 -> new WaterArms(player);
				case 6 -> new FlightMultiAbility(player);
				case 7 -> dispatchInput(player, bPlayer, ability, event);
			}
		}
	}

	private static boolean permitsBoundInput(Player player, BendingPlayer profile, CoreAbility ability, String name) {
		CastRoute route = CastRoute.BOUND;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> spiritInputReserved(player, name);
				case 2 -> profile.canBendIgnoreCooldowns(ability);
				case 3 -> profile.canCurrentlyBendWithWeapons();
				case 4 -> profile.isElementToggled(ability.getElement());
				default -> throw new IllegalStateException("Unknown bound input check");
			};
			op = route.next(op, result);
		}
		return op == -1;
	}

	// Keep Java type matching (including registered subclasses) and actual Bukkit effects here.
	// Binding IDs are the keys of input_action in rules/input.blood.
	private static int inputBinding(CoreAbility ability) {
		return switch (ability) {
			case Tornado ignored -> 1;
			case AirBlast ignored -> 2;
			case Crosswind ignored -> 3;
			case AirBurst ignored -> 4;
			case AirSuction ignored -> 5;
			case AirSwipe ignored -> 6;
			case AirShield ignored -> 7;
			case AirBreath ignored -> 8;
			case Suffocate ignored -> 9;
			case Bloodbending ignored -> 10;
			case IceBlast ignored -> 11;
			case IceSpikeBlast ignored -> 12;
			case IceSpikePillar ignored -> 13;
			case IceSpikePillarField ignored -> 14;
			case OctopusForm ignored -> 15;
			case PhaseChange ignored -> 16;
			case WaterManipulation ignored -> 17;
			case WaterRing ignored -> 18;
			case PlantControl ignored -> 19;
			case FireShots ignored -> 20;
			case FireBreath ignored -> 21;
			case WaterBubble ignored -> 22;
			case SurgeWall ignored -> 23;
			case SurgeWave ignored -> 24;
			case Torrent ignored -> 25;
			case TorrentWave ignored -> 26;
			case WaterArms ignored -> 27;
			case Mend ignored -> 28;
			case HealingWaters ignored -> 29;
			case FrostBreath ignored -> 30;
			case Catapult ignored -> 31;
			case EarthSurf ignored -> 32;
			case EarthBlast ignored -> 33;
			case EarthArmor ignored -> 34;
			case RaiseEarth ignored -> 35;
			case RaiseEarthWall ignored -> 36;
			case Collapse ignored -> 37;
			case CollapseWall ignored -> 38;
			case Shockwave ignored -> 39;
			case HighJump ignored -> 40;
			case EarthTunnel ignored -> 41;
			case Tremorsense ignored -> 42;
			case Extraction ignored -> 43;
			case LavaFlow ignored -> 44;
			case EarthSmash ignored -> 45;
			case MetalClips ignored -> 46;
			case EarthGrab ignored -> 47;
			case Blaze ignored -> 48;
			case BlazeArc ignored -> 49;
			case BlazeRing ignored -> 50;
			case FireBlast ignored -> 51;
			case FireBlastCharged ignored -> 52;
			case HeatControl ignored -> 53;
			case FireBurst ignored -> 54;
			case FireShield ignored -> 55;
			case Lightning bolt when bolt.getClass() == Lightning.class -> 56;
			case Backdraft ignored -> 57;
			case LightningStream ignored -> 58;
			case Combustion ignored -> 59;
			case FireManipulation ignored -> 60;
			case AirStep ignored -> 61;
			case AirScooter ignored -> 62;
			case AirSpout ignored -> 63;
			case FlightMultiAbility ignored -> 64;
			case WaterSpout ignored -> 65;
			case WaterSpoutWave ignored -> 66;
			case IceBridge ignored -> 67;
			case Push ignored -> 68;
			case Pull ignored -> 69;
			case EarthFold ignored -> 70;
			case Shatter ignored -> 71;
			case Ripple ignored -> 72;
			case LavaSurge ignored -> 73;
			case FireJet ignored -> 74;
			case Illumination ignored -> 75;
			case WallOfFire ignored -> 76;
			case RopeArrow ignored -> 77;
			case Smokescreen ignored -> 78;
			case WarriorStance ignored -> 79;
			case AcrobatStance ignored -> 80;
			case AvatarState ignored -> 81;
			default -> 0;
		};
	}

	private static void dispatchInput(Player player, BendingPlayer bPlayer, CoreAbility ability, PlayerSwingEvent event) {
		boolean pressedSneak = event == null;
		int action = BloodRules.input_action(inputBinding(ability), pressedSneak,
				!pressedSneak && ability instanceof EarthSurf && player.isSprinting(),
				!pressedSneak && ability instanceof EarthFold && player.isSneaking());
		switch (action) {
			case 1 /* sneak Tornado */ -> new Tornado(player);
			case 2 /* sneak AirBlast */ -> AirBlast.setOrigin(player);
			case 3 /* sneak Crosswind */ -> Crosswind.cancelSelection(player);
			case 4 /* sneak AirBurst */ -> new AirBurst(player, false);
			case 5 /* sneak AirSuction */ -> new AirSuction(player);
			case 6 /* sneak AirSwipe */ -> new AirSwipe(player, true);
			case 7 /* sneak AirShield */ -> new AirShield(player);
			case 8 /* sneak AirBreath */ -> new AirBreath(player);
			case 9 /* sneak Suffocate */ -> new Suffocate(player);
			case 10 /* sneak Bloodbending */ -> new Bloodbending(player);
			case 11 /* sneak IceBlast */ -> new IceBlast(player);
			case 12 /* sneak IceSpikeBlast */ -> new IceSpikeBlast(player);
			case 13 /* sneak OctopusForm */ -> OctopusForm.form(player);
			case 14, 36, 40, 67, 86, 87, 88, 96, 98, 106 -> conditionalInput(player, bPlayer, event, action);
			case 15 /* sneak WaterManipulation */ -> new WaterManipulation(player);
			case 16 /* sneak WaterRing */ -> WaterRing.toggle(player);
			case 17 /* sneak PlantControl */ -> PlantControl.grapple(player);
			case 18 /* sneak FireShots */ -> FireShots.sneak(player);
			case 19 /* sneak FireBreath */ -> new FireBreath(player);
			case 20 /* sneak WaterBubble */ -> new WaterBubble(player, true);
			case 21 /* sneak SurgeWall */ -> SurgeWall.form(player);
			case 22 /* sneak Torrent */ -> Torrent.create(player);
			case 23 /* sneak WaterArms */ -> new WaterArms(player);
			case 24 /* sneak Mend */ -> new Mend(player);
			case 25 /* sneak HealingWaters */ -> new HealingWaters(player);
			case 26 /* sneak FrostBreath */ -> new FrostBreath(player);
			case 27 /* sneak Catapult */ -> new Catapult(player, true);
			case 28 /* sneak EarthSurf */ -> {
				EarthSurf ride = CoreAbility.getAbility(player, EarthSurf.class);
				if (ride != null) ride.remove();
			}
			case 29 /* sneak EarthBlast */ -> new EarthBlast(player);
			case 30 /* sneak EarthArmor */ -> new EarthArmor(player);
			case 31 /* sneak RaiseEarth */ -> new RaiseEarthWall(player);
			case 32 /* sneak Collapse */ -> new CollapseWall(player);
			case 33 /* sneak Shockwave */ -> new Shockwave(player, false);
			case 34 /* sneak HighJump */ -> new HighJump(player, true);
			case 35 /* sneak EarthTunnel */ -> new EarthTunnel(player);
			case 37 /* sneak Extraction */ -> new Extraction(player);
			case 38 /* sneak LavaFlow */ -> new LavaFlow(player, LavaFlow.AbilityType.SHIFT);
			case 39 /* sneak EarthSmash */ -> new EarthSmash(player, ClickType.SHIFT_DOWN);
			case 41 /* sneak EarthGrab */ -> new EarthGrab(player, GrabMode.DRAG);
			case 42 /* sneak Blaze */ -> new BlazeRing(player);
			case 43 /* sneak FireBlast */ -> new FireBlastCharged(player);
			case 44 /* sneak HeatControl */ -> new HeatControl(player, HeatControlType.COOK);
			case 45 /* sneak FireBurst */ -> new FireBurst(player);
			case 46 /* sneak FireShield */ -> new FireShield(player, true);
			case 47 /* sneak Lightning */ -> new Lightning(player);
			case 48 /* sneak Backdraft */ -> new Backdraft(player);
			case 49 /* sneak LightningStream */ -> new LightningStream(player);
			case 50 /* sneak Combustion */ -> new Combustion(player);
			case 51 /* sneak FireManipulation */ -> new FireManipulation(player, FireManipulationType.SHIFT);
			case 52 /* punch EarthTunnel */ -> EarthTunnel.punch(player);
			case 53 /* punch LightningStream */ -> LightningStream.punch(player);
			case 54 /* punch AirBlast */ -> new AirBlast(player);
			case 55 /* punch AirStep */ -> new AirStep(player);
			case 56 /* punch Crosswind */ -> Crosswind.punch(player);
			case 57 /* punch AirSuction */ -> AirSuction.shoot(player);
			case 58 /* punch AirBurst */ -> AirBurst.coneBurst(player);
			case 59 /* punch AirScooter */ -> new AirScooter(player);
			case 60 /* punch AirSpout */ -> new AirSpout(player);
			case 61 /* punch AirSwipe */ -> new AirSwipe(player);
			case 62 /* punch FlightMultiAbility */ -> new FlightMultiAbility(player);
			case 63 /* punch Bloodbending */ -> Bloodbending.launch(player);
			case 64 /* punch IceBlast */ -> IceBlast.activate(player);
			case 65 /* punch IceSpikeBlast */ -> IceSpikeBlast.activate(player);
			case 66 /* punch OctopusForm */ -> new OctopusForm(player);
			case 68 /* punch WaterBubble */ -> new WaterBubble(player, false);
			case 69 /* punch WaterSpout */ -> new WaterSpout(player);
			case 70 /* punch WaterManipulation */ -> WaterManipulation.moveWater(player);
			case 71 /* punch WaterRing */ -> WaterRing.punch(player);
			case 72 /* punch PlantControl */ -> PlantControl.punch(player, event.getContact());
			case 73 /* punch IceBridge */ -> IceBridge.punch(player);
			case 74 /* punch SurgeWall */ -> new SurgeWall(player);
			case 75 /* punch Torrent */ -> new Torrent(player);
			case 76 /* punch Catapult */ -> new Catapult(player, false);
			case 77 /* punch EarthSurf */ -> new EarthSurf(player);
			case 78 /* punch EarthBlast */ -> EarthBlast.throwEarth(player);
			case 79 /* punch Push */ -> new Push(player);
			case 80 /* punch Pull */ -> Pull.punch(player);
			case 81 /* punch EarthFold */ -> new EarthFold(player);
			case 82 /* punch Shatter */ -> new Shatter(player);
			case 83 /* punch RaiseEarth */ -> new RaiseEarth(player);
			case 84 /* punch Collapse */ -> new Collapse(player);
			case 85 /* punch Shockwave */ -> Shockwave.coneShockwave(player);
			case 89 /* punch LavaSurge */ -> {
				final LavaSurge surge = CoreAbility.getAbility(player, LavaSurge.class);
				if (surge != null) {
					surge.launch();
				}
			}
			case 90 /* punch LavaFlow */ -> new LavaFlow(player, AbilityType.CLICK);
			case 91 /* punch EarthSmash */ -> new EarthSmash(player, ClickType.LEFT_CLICK);
			case 92 /* punch EarthGrab */ -> new EarthGrab(player, GrabMode.PROJECTING);
			case 93 /* punch Blaze */ -> new Blaze(player);
			case 94 /* punch FireBlast */ -> new FireBlast(player);
			case 95 /* punch FireShots */ -> FireShots.punch(player);
			case 97 /* punch HeatControl */ -> new HeatControl(player, HeatControlType.MELT);
			case 99 /* punch FireBurst */ -> FireBurst.coneBurst(player);
			case 100 /* punch FireShield */ -> new FireShield(player);
			case 101 /* punch WallOfFire */ -> new WallOfFire(player);
			case 102 /* punch HealingWaters */ -> {
				HealingWaters healing = CoreAbility.getAbility(player, HealingWaters.class);
				if (healing != null) healing.click();
			}
			case 103 /* punch Combustion */ -> Combustion.explode(player);
			case 104 /* punch FireManipulation */ -> {
				FireManipulation active = CoreAbility.getAbility(player, FireManipulation.class);
				if (active != null) active.click();
			}
			case 105 /* punch HighJump */ -> new HighJump(player);
			case 107 /* punch Smokescreen */ -> new Smokescreen(player);
			case 108 /* punch WarriorStance */ -> new WarriorStance(player);
			case 109 /* punch AcrobatStance */ -> new AcrobatStance(player);
			case 110 /* punch AvatarState */ -> new AvatarState(player);
			default -> {}
		}
	}

	private static void conditionalInput(Player player, BendingPlayer profile, PlayerSwingEvent event, int op) {
		PhaseChange phase = null;
		MetalClips clips = null;
		EarthArmor armor = null;
		while (op > 0) {
			boolean result = switch (op) {
				case 14 -> (phase = CoreAbility.getAbility(player, PhaseChange.class)) != null;
				case 67 -> CoreAbility.hasAbility(player, PhaseChange.class);
				case 111 -> { new PhaseChange(player, PhaseChangeType.MELT); yield true; }
				case 112 -> { phase.startNewType(PhaseChangeType.MELT); yield true; }
				case 113 -> { new PhaseChange(player, PhaseChangeType.FREEZE); yield true; }
				case 114 -> { CoreAbility.getAbility(player, PhaseChange.class).startNewType(PhaseChangeType.FREEZE); yield true; }
				case 36 -> Tremorsense.listeningAim(player);
				case 87 -> Tremorsense.tryListen(player);
				case 106 -> RopeArrow.punch(player);
				case 115 -> { profile.toggleTremorSense(); yield true; }
				case 116 -> { ChatUtil.displayMovePreview(player); yield true; }
				case 117 -> { BendingBoardManager.updateAllSlots(player); yield true; }
				case 118 -> { new Tremorsense(player, true); yield true; }
				case 119 -> { event.setCancelled(true); yield true; }
				case 40, 88 -> (clips = CoreAbility.getAbility(player, MetalClips.class)) != null;
				case 120 -> { new MetalClips(player, 1); yield true; }
				case 121 -> { clips.selectForControl(); yield true; }
				case 122 -> { new MetalClips(player, 0); yield true; }
				case 123 -> player.isSneaking();
				case 124 -> { clips.shootMetal(); yield true; }
				case 125 -> clips.isControlling();
				case 126 -> clips.fullyWrapped();
				case 127 -> { clips.crush(); yield true; }
				case 86 -> (armor = CoreAbility.getAbility(player, EarthArmor.class)) != null;
				case 128 -> armor.isFormed();
				case 129 -> { armor.click(); yield true; }
				case 96 -> FireSki.handleSwing(player);
				case 98 -> ConfigManager.defaultConfig.get().getBoolean("Abilities.Fire.Illumination.Passive");
				case 130 -> { new FireJet(player); yield true; }
				case 131 -> { new Illumination(player); yield true; }
				case 132 -> { profile.toggleIllumination(); yield true; }
				default -> throw new IllegalStateException("Unknown conditional input");
			};
			op = CastRoute.VARIANTS.next(op, result);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerToggleFlight(final PlayerToggleFlightEvent event) {
		final Player player = event.getPlayer();
		if (BendingPlayer.isWorldDisabled(player.getWorld())) {
			return;
		}
		int decision = BloodRules.input_flight_toggle(CoreAbility.hasAbility(player, Tornado.class),
				Bloodbending.isBloodbent(player), Suffocate.isBreathbent(player), CoreAbility.hasAbility(player, FireJet.class),
				CoreAbility.hasAbility(player, AvatarState.class), player.getGameMode() == GameMode.CREATIVE,
				FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId()), player.isFlying());
		if (decision != 0) event.setCancelled(decision == 1);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onPlayerToggleGlide(final EntityToggleGlideEvent event) {
		if (!(event.getEntity() instanceof Player player) || BendingPlayer.isWorldDisabled(player.getWorld())) return;
		boolean flight = FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId());
		var decision15 = BloodGate.BendingListener_onPlayerToggleGlide_decision1.observe(flight);
		if (decision15.probe == 2) decision15 = decision15.observe(player.isGliding());
		boolean gliding = decision15.accept();
		var decision16 = BloodGate.BendingListener_onPlayerToggleGlide_decision2.observe(flight);
		if (decision16.probe == 2) decision16 = decision16.observe(ConfigManager.getConfig().getBoolean("Abilities.Fire.FireJet.ShowGliding"));
		boolean showJet = decision16.accept();
		if (BloodRules.events_glide(flight, gliding, gliding && FlightMultiAbility.isLevitating(player),
				showJet, showJet && CoreAbility.getAbility(player, FireJet.class) != null)) event.setCancelled(true);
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
		var liveBranch99 = BloodGate.BendingListener_onPickupItem_branch1.observe(entity instanceof Player);
		if (liveBranch99.probe == 2) liveBranch99 = liveBranch99.observe(TempArmor.covers(entity, GeneralMethods.getArmorIndex(item.getItemStack().getType())));
		if (liveBranch99.accept()) {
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
			var gate31 = BloodGate.BendingListener_onTimeChange_gate1.observe(ability instanceof WaterAbility);
			if (gate31.probe == 2) gate31 = gate31.observe(ability instanceof FireAbility);
			if (gate31.accept()) {
				ability.recalculateAttributes();
			}
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onAttributeRecalc(AbilityRecalculateAttributeEvent event) {
		CoreAbility ability = event.getAbility();
		String name = event.getAttribute();
		int effect = BloodRules.intent_attribute(ability instanceof FireBlast blast && blast.inheritsBurstAttributes(),
				Attribute.DAMAGE.equals(name), FireBreath.MOB_DAMAGE.equals(name), Attribute.COOLDOWN.equals(name), Attribute.RANGE.equals(name));
		if (effect < 0) return;
		Player player = ability.getPlayer();
		Location location = ability.getLocation();
		var gate32 = BloodGate.BendingListener_onAttributeRecalc_gate1.observe(event.hasMarker(DayNightFactor.class));
		if (gate32.probe == 2) gate32 = gate32.observe(player != null);
		if (gate32.probe == 3) gate32 = gate32.observe(location != null);
		if (gate32.accept()) {
			var world = location.getWorld();
			var environment = world.getEnvironment();
			DayNightFactor marker = event.getMarker(DayNightFactor.class);
			int celestial = BloodRules.intent_celestial(world.getTime(), environment == org.bukkit.World.Environment.NETHER
					|| environment == org.bukkit.World.Environment.THE_END, ability instanceof WaterAbility, ability instanceof FireAbility,
					marker.factor(), marker.invert());
			boolean night = (celestial & 1) != 0;
			var liveBranch100 = BloodGate.BendingListener_onAttributeRecalc_branch1.observe(celestial != 0);
			if (liveBranch100.probe == 2) liveBranch100 = liveBranch100.observe(player.hasPermission(night ? "bending.water.nightfactor" : "bending.fire.dayfactor"));
			if (liveBranch100.accept()) {
				double factor = (celestial & 8) == 0 ? marker.factor() : night ? WaterAbility.getNightFactor() : FireAbility.getDayFactor();
				AttributeModifier modifier = (celestial & 4) != 0 ? AttributeModifier.DIVISION : AttributeModifier.MULTIPLICATION;
				event.addModification(AttributeModification.of(modifier, factor, night ? AttributeModification.NIGHT_FACTOR : AttributeModification.DAY_FACTOR));
			}
		}

		Element element = ability.getElement();
		BendingPlayer bPlayer = ability.getBendingPlayer();
		var gate33 = BloodGate.BendingListener_onAttributeRecalc_gate2.observe(element == Element.FIRE);
		if (gate33.probe == 2) gate33 = gate33.observe(element == Element.BLUE_FIRE);
		if (gate33.probe == 3) gate33 = gate33.observe(bPlayer.hasElement(Element.BLUE_FIRE));
		if (gate33.probe == 4) gate33 = gate33.observe(player.hasPermission("bending.fire.bluefirefactor"));
		if (gate33.accept()) {
			int priority = AttributeModification.PRIORITY_NORMAL - 50;
			switch (effect) {
				case 1 -> event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, BlueFireAbility.getDamageFactor(), priority, AttributeModification.BLUE_FIRE_DAMAGE));
				case 2 -> event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, BlueFireAbility.getCooldownFactor(), priority, AttributeModification.BLUE_FIRE_COOLDOWN));
				case 3 -> event.addModification(AttributeModification.of(AttributeModifier.MULTIPLICATION, BlueFireAbility.getRangeFactor(), priority, AttributeModification.BLUE_FIRE_RANGE));
			}
		}

		//AvatarState factors if the avatarstate is active
		if (bPlayer.isAvatarState()) {
			AttributeCache cache = CoreAbility.getAttributeCache(ability).get(event.getAttribute());
			var gate34 = BloodGate.BendingListener_onAttributeRecalc_gate3.observe(cache != null);
			if (gate34.probe == 2) gate34 = gate34.observe(cache.getAvatarStateModifier().isPresent());
			if (gate34.accept()) { //Check if there is a cached avatarstate modifier for this attribute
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
			var gate35 = BloodGate.BendingListener_onItemMerge_gate1.observe(trackedIngots.contains(entity));
			if (gate35.probe == 2) gate35 = gate35.observe(trackedIngots.contains(event.getTarget()));
			if (gate35.accept()) {
				event.setCancelled(true);
				break;
			}
		}
	}

	private static boolean movesTemporary(Block piston, List<Block> blocks, BlockFace direction) {
		CastRoute route = CastRoute.PISTON;
		java.util.Iterator<Block> pending = null;
		Block moving = null;
		int op = route.start();
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> TempBlock.ownsForEdit(piston);
				case 2 -> {
					BlockFace facing = piston.getBlockData() instanceof org.bukkit.block.data.Directional data
							? data.getFacing() : direction;
					yield TempBlock.ownsForEdit(piston.getRelative(facing));
				}
				case 3 -> { pending = blocks.iterator(); yield true; }
				case 4 -> pending.hasNext();
				case 5 -> TempBlock.ownsForEdit(moving = pending.next());
				case 6 -> TempBlock.ownsForEdit(moving.getRelative(direction));
				default -> throw new IllegalStateException("Unknown piston ownership check");
			};
			op = route.next(op, result);
		}
		return op == -1;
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
		boolean same = java.util.Objects.equals(previous, replacement);
		long plan = BloodRules.events_binding(same, slot, same ? -1 : player.getInventory().getHeldItemSlot());
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> BlockSource.forget(player);
				case 2 -> ComboManager.bindingChanged(player, previous, replacement);
				case 3 -> WildsControls.bindingChanged(player, slot, previous);
				case 4 -> TetherAbility.originalBindingChanged(player, slot, replacement);
				case 5 -> SpiritInputs.bindingChanged(player, slot, replacement);
				case 6 -> DarkInputs.bindingChanged(player, slot, previous, replacement);
				case 7 -> ChiContact.bindingChanged(player, slot, previous, replacement);
				case 8 -> AirInput.bindingChanged(player, slot, previous, replacement);
				case 9 -> com.projectsevenhavens.avatar.EnergyInputs.bindingChanged(player, slot, replacement);
				case 10 -> FirebendingManager.bindingChanged(player, slot, replacement);
				case 11 -> EarthInput.originalBindingChanged(player, slot, previous, replacement);
				case 12 -> WaterInputs.bindingChanged(player, slot, previous, replacement);
			}
		}
	}

	private static String bPlayerNameAt(Player player, int slot) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		return profile == null ? null : profile.getAbilities().get(slot);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBindChange(final PlayerBindChangeEvent event) {
		Player player = event.getPlayer().getPlayer();
		if (player == null) return;
		boolean multi = event.isMultiAbility();
		int slot = multi ? 0 : event.getSlot();
		var profile = BendingPlayer.getBendingPlayer(player);
		long steps = BloodRules.eventland_bind(multi, slot, profile != null,
				!multi && profile != null && profile.editingSlot(slot));
		if (steps == 0) return;
		String previous = multi ? null : bPlayerNameAt(player, slot);
		// External callers may fire this event before changing their slot map.
		Bukkit.getScheduler().runTask(plugin, () -> {
			for (long plan = steps; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case 1 -> { if (!player.isOnline()) return; }
					case 2 -> { if (profile.getPlayer() != player) return; }
					case 3 -> { if (BendingPlayer.getBendingPlayer(player) != profile) return; }
					case 4 -> { if (MultiAbilityManager.hasMultiAbilityBound(player)) return; }
					case 5 -> bindingChanged(player, slot, previous, bPlayerNameAt(player, slot));
					case 6 -> BendingBoardManager.updateAllSlots(player);
					default -> throw new IllegalStateException("Unknown binding notification");
				}
			}
		});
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
