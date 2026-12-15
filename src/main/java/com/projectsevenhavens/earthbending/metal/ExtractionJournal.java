package com.projectsevenhavens.earthbending.metal;

import com.projectsevenhavens.util.UiColors;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;

/** Identifies interrupted native debits and never delivers inventory items during recovery. */
final class ExtractionJournal implements Listener {
	private enum Phase {
		PREPARED, DEBITED, COMMITTED, FORFEITED;

		boolean isPending() {
			return this == PREPARED || this == DEBITED;
		}
	}

	private record Cell(UUID world, int x, int y, int z, UUID golem) {
		static Cell at(Block block) {
			return new Cell(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), null);
		}

		static Cell at(IronGolem golem) {
			return new Cell(golem.getWorld().getUID(), 0, 0, 0, golem.getUniqueId());
		}
	}

	private record Slot(int index, ItemStack before, ItemStack after) {
		boolean matches(Player player, boolean delivered) {
			return Objects.equals(normalize(player.getInventory().getItem(index)), delivered ? after : before);
		}
	}

	private record Receipt(UUID id, UUID player, Cell cell, String before, String after,
			double vitality, long time, Phase phase, List<Slot> slots) {
		Receipt update(Phase phase) {
			return new Receipt(id, player, cell, before, after, vitality, time, phase, slots);
		}

		boolean matches(Player player, boolean delivered) {
			return slots.stream().allMatch(slot -> slot.matches(player, delivered));
		}
	}

	private final ProjectSevenHavens plugin;
	private final NamespacedKey receiptKey;
	private final Path directory;
	private final Map<Cell, Receipt> sources = new HashMap<>();
	private final Map<UUID, Receipt> pending = new HashMap<>();
	private final java.util.Set<UUID> striking = new java.util.HashSet<>();
	// A synchronous debit callback must not reconcile its own still-PREPARED source.
	private final java.util.Set<UUID> inFlight = new java.util.HashSet<>();
	private org.bukkit.scheduler.BukkitTask retry;

	ExtractionJournal(ProjectSevenHavens plugin) throws IOException {
		this.plugin = plugin;
		receiptKey = new NamespacedKey("projectsevenhavens", "extraction_receipt");
		directory = plugin.getDataFolder().toPath().resolve("extraction");
		Files.createDirectories(directory);
		try (var files = Files.list(directory)) {
			for (Path path : files.filter(file -> file.getFileName().toString().endsWith(".yml")).toList()) {
				Receipt receipt = read(path);
				sources.merge(receipt.cell(), receipt, (first, second) -> {
					if (first.before().equals(second.id().toString())) return first;
					if (second.before().equals(first.id().toString())) return second;
					return first.time() >= second.time() ? first : second;
				});
				if (receipt.phase().isPending() && pending.putIfAbsent(receipt.player(), receipt) != null)
					throw new IOException("Multiple unresolved extraction receipts for " + receipt.player());
			}
		}
		restartRecovery();
	}

	void restartRecovery() {
		if (retry != null) retry.cancel();
		org.bukkit.event.HandlerList.unregisterAll(this);
		Bukkit.getPluginManager().registerEvents(this, plugin);
		retry = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
			for (UUID id : List.copyOf(pending.keySet())) {
				Player player = Bukkit.getPlayer(id);
				if (player != null) recover(player);
			}
		}, 100, 100);
	}

	static ItemStack normalize(ItemStack item) {
		return item == null || item.getType().isAir() ? null : item;
	}

	private static double vitality(IronGolem golem) {
		return golem.getHealth() + golem.getAbsorptionAmount();
	}

	private String marker(IronGolem golem) {
		return golem.getPersistentDataContainer().getOrDefault(receiptKey, PersistentDataType.STRING, "");
	}

	/** Inventory users must not attempt a reconciliation from inside a debit callback. */
	boolean hasPending(UUID player) {
		return pending.containsKey(player) || inFlight.contains(player);
	}

	boolean ready(Player player) {
		if (inFlight.contains(player.getUniqueId())) return false;
		recover(player);
		if (!pending.containsKey(player.getUniqueId())) return true;
		player.sendMessage(UiColors.WARNING + "Extraction recovery is pending. Ask an administrator to inspect your extraction receipt.");
		return false;
	}

	boolean available(Block block) {
		return !sources.containsKey(Cell.at(block));
	}

	boolean ore(Player player, Block block, org.bukkit.Material replacement, ItemStack[] after, BooleanSupplier pay) {
		Cell cell = Cell.at(block);
		if (sources.containsKey(cell)) return false;
		String before = block.getBlockData().getAsString();
		String host = replacement.createBlockData().getAsString();
		Receipt receipt = prepare(player, UUID.randomUUID(), cell, before, host, 0, after);
		return perform(player, receipt, null, pay, () -> {
			if (!block.getBlockData().getAsString().equals(before)) return false;
			block.setType(replacement, false);
			return block.getBlockData().getAsString().equals(host);
		}, () -> block.getBlockData().getAsString().equals(before));
	}

	boolean golem(Player player, IronGolem golem, ItemStack[] after, BooleanSupplier pay, Runnable strike) {
		Cell cell = Cell.at(golem);
		Receipt previous = sources.get(cell);
		String before = marker(golem);
		if (previous == null ? !before.isEmpty() : previous.phase() != Phase.COMMITTED
				|| !before.equals(previous.id().toString())) return false;
		UUID id = UUID.randomUUID();
		Receipt receipt = prepare(player, id, cell, before, id.toString(), vitality(golem), after);
		return perform(player, receipt, previous, pay, () -> {
			if (!golem.isValid() || golem.isDead() || vitality(golem) != receipt.vitality()
					|| !marker(golem).equals(before)) return false;
			striking.add(golem.getUniqueId());
			try {
				strike.run();
			} finally {
				striking.remove(golem.getUniqueId());
			}
			if (vitality(golem) >= receipt.vitality()) return false;
			golem.getPersistentDataContainer().set(receiptKey, PersistentDataType.STRING, id.toString());
			return marker(golem).equals(id.toString());
		}, () -> golem.isValid() && vitality(golem) == receipt.vitality() && marker(golem).equals(before));
	}

	private Receipt prepare(Player player, UUID id, Cell cell, String before, String after, double vitality, ItemStack[] inventory) {
		List<Slot> slots = new ArrayList<>();
		ItemStack[] existing = player.getInventory().getStorageContents();
		for (int index = 0; index < inventory.length; index++) {
			ItemStack old = normalize(existing[index]);
			ItemStack next = normalize(inventory[index]);
			if (!Objects.equals(old, next)) slots.add(new Slot(index, old == null ? null : old.clone(), next.clone()));
		}
		return new Receipt(id, player.getUniqueId(), cell, before, after, vitality, System.currentTimeMillis(),
				Phase.PREPARED, List.copyOf(slots));
	}

	private boolean perform(Player player, Receipt receipt, Receipt previous, BooleanSupplier pay,
			BooleanSupplier debit, BooleanSupplier untouched) {
		if (pending.containsKey(receipt.player()) || receipt.slots().isEmpty() || !inFlight.add(receipt.player())) return false;
		try {
			persist(receipt);
			if (!pay.getAsBoolean() || !receipt.matches(player, false)) {
				abort(receipt, previous);
				return false;
			}
			if (!debit.getAsBoolean()) {
				if (untouched.getAsBoolean() && receipt.matches(player, false)) abort(receipt, previous);
				else retain(receipt);
				return false;
			}
			receipt = receipt.update(Phase.DEBITED);
			persist(receipt);
			if (!player.isOnline() || player.isDead() || !player.getWorld().getUID().equals(receipt.cell().world())
					|| !receipt.matches(player, false)) {
				retain(receipt);
				return false;
			}
			for (Slot slot : receipt.slots()) player.getInventory().setItem(slot.index(), slot.after().clone());
			if (!receipt.matches(player, true)) {
				retain(receipt);
				return false;
			}
			player.saveData();
			persist(receipt.update(Phase.COMMITTED));
			if (previous != null) {
				try {
					Files.deleteIfExists(path(previous));
				} catch (IOException cleanup) {
					plugin.getLogger().warning("Retained superseded extraction receipt: " + previous.id());
				}
			}
			return true;
		} catch (IOException | RuntimeException failure) {
			if (Files.exists(path(receipt)) || pending.containsKey(receipt.player())) retain(receipt);
			plugin.getLogger().warning("Extraction journal operation failed: " + receipt.id() + " (" + failure.getMessage() + ")");
			return false;
		} finally {
			inFlight.remove(receipt.player());
		}
	}

	private void retain(Receipt receipt) {
		pending.putIfAbsent(receipt.player(), receipt);
		sources.putIfAbsent(receipt.cell(), receipt);
		plugin.getLogger().warning("Extraction receipt requires reconciliation: " + receipt.id());
	}

	private void recover(Player player) {
		Receipt receipt = pending.get(player.getUniqueId());
		if (receipt == null || !player.isOnline() || inFlight.contains(receipt.player())) return;
		var world = Bukkit.getWorld(receipt.cell().world());
		if (world == null) return;
		Supplier<String> source;
		boolean untouched;
		Receipt previous = null;
		if (receipt.cell().golem() == null) {
			Cell cell = receipt.cell();
			if (!world.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) return;
			Block block = world.getBlockAt(cell.x(), cell.y(), cell.z());
			source = () -> block.getBlockData().getAsString();
			untouched = source.get().equals(receipt.before());
		} else {
			if (!(Bukkit.getEntity(receipt.cell().golem()) instanceof IronGolem golem) || golem.getWorld() != world) return;
			source = () -> marker(golem);
			untouched = source.get().equals(receipt.before()) && vitality(golem) == receipt.vitality();
			if (untouched && !receipt.before().isEmpty()) {
				try {
					previous = read(directory.resolve(receipt.before() + ".yml"));
				} catch (IOException failure) {
					return;
				}
			}
		}
		try {
			if (untouched && receipt.matches(player, false)) abort(receipt, previous);
			else if (source.get().equals(receipt.after()) && receipt.matches(player, true)) {
				player.saveData();
				persist(receipt.update(Phase.COMMITTED));
			}
		} catch (IOException | RuntimeException failure) {
			plugin.getLogger().warning("Extraction receipt remains pending: " + receipt.id() + " (" + failure.getMessage() + ")");
		}
	}

	private Path path(Receipt receipt) {
		return directory.resolve(receipt.id() + ".yml");
	}

	private void abort(Receipt receipt, Receipt previous) throws IOException {
		Files.deleteIfExists(path(receipt));
		pending.remove(receipt.player(), receipt);
		if (previous == null) sources.remove(receipt.cell(), receipt);
		else sources.put(receipt.cell(), previous);
	}

	private void persist(Receipt receipt) throws IOException {
		YamlConfiguration data = new YamlConfiguration();
		data.set("id", receipt.id().toString());
		data.set("player", receipt.player().toString());
		data.set("world", receipt.cell().world().toString());
		data.set("x", receipt.cell().x());
		data.set("y", receipt.cell().y());
		data.set("z", receipt.cell().z());
		if (receipt.cell().golem() != null) data.set("golem", receipt.cell().golem().toString());
		data.set("before", receipt.before());
		data.set("after", receipt.after());
		data.set("vitality", receipt.vitality());
		data.set("time", receipt.time());
		data.set("phase", receipt.phase().name());
		for (Slot slot : receipt.slots()) {
			data.set("slots." + slot.index() + ".before", slot.before());
			data.set("slots." + slot.index() + ".after", slot.after());
		}
		Path temporary = Files.createTempFile(directory, "extraction-", ".tmp");
		try {
			try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
				ByteBuffer buffer = StandardCharsets.UTF_8.encode(data.saveToString());
				while (buffer.hasRemaining()) channel.write(buffer);
				channel.force(true);
			}
			Files.move(temporary, path(receipt), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary);
		}
		sources.put(receipt.cell(), receipt);
		if (!receipt.phase().isPending()) pending.remove(receipt.player());
		else pending.put(receipt.player(), receipt);
	}

	private Receipt read(Path path) throws IOException {
		YamlConfiguration data = new YamlConfiguration();
		try {
			data.load(path.toFile());
			var storedSlots = Objects.requireNonNull(data.getConfigurationSection("slots"));
			var slots = new ArrayList<Slot>();
			for (String key : storedSlots.getKeys(false)) {
				int index = Integer.parseInt(key);
				if (index < 0 || index >= 36) throw new IllegalArgumentException("Invalid storage slot");
				slots.add(new Slot(index, storedSlots.getItemStack(key + ".before"),
						Objects.requireNonNull(storedSlots.getItemStack(key + ".after"))));
			}
			UUID id = UUID.fromString(data.getString("id"));
			if (slots.isEmpty() || !path.getFileName().toString().equals(id + ".yml"))
				throw new IllegalArgumentException("Invalid receipt identity or slots");
			String golem = data.getString("golem");
			Cell cell = new Cell(UUID.fromString(data.getString("world")), data.getInt("x"), data.getInt("y"),
					data.getInt("z"), golem == null ? null : UUID.fromString(golem));
			String before = Objects.requireNonNull(data.getString("before"));
			String after = Objects.requireNonNull(data.getString("after"));
			if (golem != null && (!after.equals(id.toString()) || !before.isEmpty()
					&& !UUID.fromString(before).toString().equals(before))) throw new IllegalArgumentException("Invalid golem marker");
			return new Receipt(id, UUID.fromString(data.getString("player")), cell, before, after,
					data.getDouble("vitality"), data.getLong("time"), Phase.valueOf(data.getString("phase")), List.copyOf(slots));
		} catch (org.bukkit.configuration.InvalidConfigurationException | RuntimeException failure) {
			throw new IOException("Could not read " + path.getFileName(), failure);
		}
	}

	List<String> review(org.bukkit.command.CommandSender sender, List<String> arguments) throws IOException {
		String action = arguments.isEmpty() ? "list" : arguments.getFirst().toLowerCase(java.util.Locale.ROOT);
		if (action.equals("list") && arguments.size() <= 1) {
			var rows = sources.values().stream().sorted(java.util.Comparator
					.comparing((Receipt receipt) -> !receipt.phase().isPending())
					.thenComparing(java.util.Comparator.comparingLong(Receipt::time).reversed()))
					.limit(20).map(receipt -> receipt.id() + " | " + receipt.phase() + " | " + receipt.player()).toList();
			return rows.isEmpty() ? List.of("No extraction receipts.") : rows;
		}
		if (arguments.size() < 2) throw new IllegalArgumentException("Specify an extraction receipt ID.");
		UUID id = UUID.fromString(arguments.get(1));
		Receipt receipt = sources.values().stream().filter(entry -> entry.id().equals(id)).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown active extraction receipt."));
		if (action.equals("inspect") && arguments.size() == 2) {
			return List.of("Extraction receipt " + id + " | " + receipt.phase() + " | Player " + receipt.player(),
					"Source " + sourceDescription(receipt) + " | " + observedSource(receipt),
					"Recovery can confirm saved items or release a lock without awarding items.",
					"Review token " + revision(sender, receipt));
		}
		if (!List.of("reconcile", "forfeit", "retire").contains(action) || arguments.size() != 4
				|| !arguments.get(3).equalsIgnoreCase("confirm"))
			throw new IllegalArgumentException("Use inspect, reconcile, forfeit, or retire. Changes require the receipt ID, review token, and confirm.");
		String token = arguments.get(2);
		if (inFlight.contains(receipt.player())) throw new IllegalArgumentException("The extraction operation is still in progress.");
		if (!revision(sender, receipt).equals(token)) throw new IllegalArgumentException("The receipt or native state changed. Inspect it again.");

		Player player = Bukkit.getPlayer(receipt.player());
		Block block = blockSource(receipt);
		IronGolem golem = golemSource(receipt);
		if (block != null) requireProtectionAccess(sender, block.getLocation());
		if (golem != null) requireProtectionAccess(sender, golem.getLocation());
		if (sources.get(receipt.cell()) != receipt || !revision(sender, receipt).equals(token))
			throw new IllegalArgumentException("The receipt or native state changed during review. Inspect it again.");
		if (action.equals("forfeit")) {
			if (!receipt.phase().isPending() || player == null || !player.isOnline())
				throw new IllegalArgumentException("Forfeit requires an unresolved receipt and a connected recipient.");
			player.saveData();
			if (!revision(sender, receipt).equals(token)) throw new IllegalArgumentException("Native state changed during saving. Inspect it again.");
			persist(receipt.update(Phase.FORFEITED));
			return List.of("Released the recipient's inventory lock. The source remains fenced.");
		}

		if (action.equals("retire")) {
			if (receipt.cell().golem() == null || receipt.phase().isPending()
					|| receipt.phase() == Phase.COMMITTED && (golem == null || marker(golem).equals(receipt.after())))
				throw new IllegalArgumentException("Retire requires a loaded, forfeited or stale restored golem.");
			if (golem == null) throw new IllegalArgumentException("The golem is absent. Its receipt remains fenced.");
			var world = golem.getWorld();
			golem.remove();
			world.save();
			return List.of("Removed the fenced golem without drops. Its receipt remains on disk.");
		}

		if (receipt.phase().isPending()) {
			if (player == null || !player.isOnline() || block == null && golem == null)
				throw new IllegalArgumentException("Load the source and connect the recipient before reconciliation.");
			boolean untouched = receipt.matches(player, false) && (block != null
					? block.getBlockData().getAsString().equals(receipt.before())
					: marker(golem).equals(receipt.before()) && vitality(golem) == receipt.vitality());
			boolean delivered = receipt.matches(player, true) && (block != null
					? block.getBlockData().getAsString().equals(receipt.after()) : marker(golem).equals(receipt.after()));
			if (!untouched && !delivered)
				throw new IllegalArgumentException("The source and inventory disagree. Investigate or forfeit this receipt.");
			player.saveData();
			if (!revision(sender, receipt).equals(token)) throw new IllegalArgumentException("Native state changed during saving. Inspect it again.");
			if (untouched) {
				Receipt previous = receipt.cell().golem() == null || receipt.before().isEmpty()
						? null : read(directory.resolve(receipt.before() + ".yml"));
				abort(receipt, previous);
				return List.of("Closed the untouched extraction receipt.");
			}
			persist(receipt.update(Phase.COMMITTED));
			return List.of("Confirmed the items already in the recipient's inventory.");
		}

		if (block == null) throw new IllegalArgumentException("Load the source ore chunk. Committed golem receipts remain on disk.");
		String installed = block.getBlockData().getAsString();
		if (installed.equals(receipt.before())) {
			block.setBlockData(Bukkit.createBlockData(receipt.after()), false);
			installed = block.getBlockData().getAsString();
			if (!installed.equals(receipt.after())) throw new IllegalArgumentException("The source debit was refused.");
		}
		block.getWorld().save();
		if (!block.getBlockData().getAsString().equals(installed))
			throw new IllegalArgumentException("The source changed while saving. Its fence remains.");
		abort(receipt, null);
		return List.of("Saved the source world and reconciled the ore fence.");
	}

	private Block blockSource(Receipt receipt) {
		Cell cell = receipt.cell();
		var world = Bukkit.getWorld(cell.world());
		if (cell.golem() != null || world == null || !world.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) return null;
		return world.getBlockAt(cell.x(), cell.y(), cell.z());
	}

	private IronGolem golemSource(Receipt receipt) {
		return receipt.cell().golem() != null && Bukkit.getEntity(receipt.cell().golem()) instanceof IronGolem golem
				&& golem.getWorld().getUID().equals(receipt.cell().world()) ? golem : null;
	}

	private String sourceDescription(Receipt receipt) {
		Cell cell = receipt.cell();
		return cell.golem() == null ? cell.world() + " " + cell.x() + " " + cell.y() + " " + cell.z() : "Golem " + cell.golem();
	}

	private String observedSource(Receipt receipt) {
		Block block = blockSource(receipt);
		if (block != null) return block.getBlockData().getAsString();
		IronGolem golem = golemSource(receipt);
		return golem == null ? "Unavailable" : marker(golem) + " vitality=" + vitality(golem);
	}

	private String revision(org.bukkit.command.CommandSender sender, Receipt receipt) {
		try {
			var digest = java.security.MessageDigest.getInstance("SHA-256");
			var data = new YamlConfiguration();
			data.set("reviewer", sender.getName());
			data.set("id", receipt.id().toString());
			data.set("phase", receipt.phase().name());
			data.set("source", observedSource(receipt));
			Player player = Bukkit.getPlayer(receipt.player());
			data.set("connected", player != null && player.isOnline());
			if (player != null) {
				for (Slot slot : receipt.slots()) data.set("slots." + slot.index(), normalize(player.getInventory().getItem(slot.index())));
			}
			byte[] value = digest.digest(data.saveToString().getBytes(StandardCharsets.UTF_8));
			return java.util.HexFormat.of().formatHex(value, 0, 12);
		} catch (java.security.NoSuchAlgorithmException unavailable) {
			throw new IllegalStateException(unavailable);
		}
	}

	private void requireProtectionAccess(org.bukkit.command.CommandSender sender, org.bukkit.Location location) {
		if (!(sender instanceof Player staff)) return;
		var ability = com.projectsevenhavens.ability.CoreAbility.getAbility(Extraction.class);
		for (var hook : com.projectsevenhavens.region.RegionProtection.getActiveProtections().values()) {
			if (hook.isRegionProtected(staff, location, ability))
				throw new IllegalArgumentException("Source protection denies reconciliation.");
		}
	}

	boolean hasSources() {
		return !sources.isEmpty();
	}

	boolean fenced(Block block) {
		if (sources.isEmpty()) return false;
		Receipt receipt = sources.get(Cell.at(block));
		return receipt != null && (receipt.phase() != Phase.COMMITTED
				|| block.getBlockData().getAsString().equals(receipt.before()));
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBreak(BlockBreakEvent event) {
		if (fenced(event.getBlock()) || pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlace(BlockPlaceEvent event) {
		if (fenced(event.getBlockPlaced()) || pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPistonExtend(BlockPistonExtendEvent event) {
		if (event.getBlocks().stream().anyMatch(block -> fenced(block) || fenced(block.getRelative(event.getDirection()))))
			event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPistonRetract(BlockPistonRetractEvent event) {
		if (event.getBlocks().stream().anyMatch(block -> fenced(block) || fenced(block.getRelative(event.getDirection()))))
			event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onEntityExplosion(EntityExplodeEvent event) {
		event.blockList().removeIf(this::fenced);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBlockExplosion(BlockExplodeEvent event) {
		event.blockList().removeIf(this::fenced);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onEntityChangeBlock(EntityChangeBlockEvent event) {
		if (fenced(event.getBlock())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onClick(InventoryClickEvent event) {
		if (pending.containsKey(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDrag(InventoryDragEvent event) {
		if (pending.containsKey(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDrop(PlayerDropItemEvent event) {
		if (pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPickup(EntityPickupItemEvent event) {
		if (pending.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDamage(org.bukkit.event.entity.EntityDamageEvent event) {
		if (event.getEntity() instanceof IronGolem golem && !striking.contains(golem.getUniqueId())) {
			Receipt receipt = sources.get(Cell.at(golem));
			if (receipt != null && (receipt.phase() != Phase.COMMITTED || !marker(golem).equals(receipt.after())))
				event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
		if (pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onConsume(org.bukkit.event.player.PlayerItemConsumeEvent event) {
		if (pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	// Decide before either inactive receipts or live armor turn a borrowed piece into a drop.
	@EventHandler(priority = EventPriority.LOWEST)
	public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
		if (hasPending(event.getEntity().getUniqueId())) event.setKeepInventory(true);
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void clearRetainedDrops(org.bukkit.event.entity.PlayerDeathEvent event) {
		if (event.getKeepInventory() && hasPending(event.getEntity().getUniqueId())) event.getDrops().clear();
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInteract(org.bukkit.event.player.PlayerInteractEvent event) {
		if (pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
		ready(event.getPlayer());
	}
}
