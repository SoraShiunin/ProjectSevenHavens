package com.projectsevenhavens.waterbending.util;

import java.util.function.BooleanSupplier;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.util.TempBlock;

public class WaterReturn extends WaterAbility {

	private long time;
	private long interval;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private Location location;
	private TempBlock block;

	public WaterReturn(final Player player, final Block block) {
		super(player);
		if (this.bPlayer == null || hasAbility(player, WaterReturn.class) || block == null) {
			return;
		}

		this.location = block.getLocation();
		if (!allowed(location) || block.getState() instanceof org.bukkit.block.TileState) return;
		this.range = 30;
		this.interval = 50;

		if (this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			if (isTransparent(player, block) && (!block.isLiquid() || isWater(block) && TempBlock.isTempBlock(block))
					&& this.hasEmptyWaterBottle()) {
				var selected = WaterSourceVolume.Selection.capture(block);
				this.start(false);
				if (!isStarted() || isRemoved()) return;
				if (!allowed(location) || !selected.matches(block) || !hasEmptyWaterBottle()
						|| selected.layer() != null && !isWater(block)) {
					remove();
					return;
				}
				this.block = new TempBlock(block, Material.WATER.createBlockData(), this);
				if (!this.block.isExposed()) remove();
			}
		}
	}

	private boolean allowed(Location point) {
		return player.isOnline() && !player.isDead() && point.getWorld() == player.getWorld()
				&& point.getBlockY() >= player.getWorld().getMinHeight() && point.getBlockY() < player.getWorld().getMaxHeight()
				&& point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, point);
	}

	@Override public boolean consumesSustainedStamina() { return false; }

	@Override
	public void progress() {
		if (!allowed(location) || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| block == null || !block.isExposed()) {
			this.remove();
			return;
		} else if (!this.hasEmptyWaterBottle()) {
			this.remove();
			return;
		} else if (System.currentTimeMillis() < this.time + this.interval) {
			return;
		}

		if (this.location.distanceSquared(this.player.getEyeLocation()) <= 2.25) { fillBottle(); return; }
		final Vector direction = GeneralMethods.getDirection(this.location, this.player.getEyeLocation()).normalize();
		this.time = System.currentTimeMillis();
		this.location = this.location.clone().add(direction);

		if (!allowed(location)) {
			this.remove();
			return;
		} else if (this.location.getBlock().equals(this.block.getLocation().getBlock())) {
			return;
		}

		if (this.location.distanceSquared(this.player.getEyeLocation()) > this.range * this.range) {
			this.remove();
			return;
		} else if (this.location.distanceSquared(this.player.getEyeLocation()) <= 1.5 * 1.5) {
			this.fillBottle();
			return;
		}

		final Block newblock = this.location.getBlock();
		if (isTransparent(this.player, newblock) && !newblock.isLiquid() && !TempBlock.isTempBlock(newblock)
				&& !(newblock.getState() instanceof org.bukkit.block.TileState)) {
			var selected = WaterSourceVolume.Selection.capture(newblock);
			WaterSourceVolume.releaseLayer(this.block);
			this.block = null;
			if (isRemoved() || !allowed(location) || !selected.matches(newblock)) {
				remove();
				return;
			}
			this.block = new TempBlock(newblock, Material.WATER.createBlockData(), this);
			if (!this.block.isExposed()) remove();
		} else if (isTransparent(this.player, newblock)) {
			if (isWater(newblock)) {
				newblock.getWorld().spawnParticle(Particle.BUBBLE, newblock.getLocation().clone().add(.5, .5, .5), 5, Math.random(), Math.random(), Math.random(), 0, null, true);
			}
		} else {
			this.remove();
			return;
		}

	}

	@Override
	public void remove() {
		super.remove();
		WaterSourceVolume.releaseLayer(this.block);
		this.block = null;
	}

	private boolean hasEmptyWaterBottle() {
        return refillPlan(player.getInventory()) != null;
    }

    static boolean hasContainer(Player player) {
        return refillPlan(player.getInventory()) != null;
    }

    public static boolean canRefill(Player player) {
        return !hasAbility(player, WaterReturn.class) && refillPlan(player.getInventory()) != null;
    }

    private boolean filling;

    private void fillBottle() {
        if (filling || isRemoved()) return;
        filling = true;
        try {
            WaterSourceVolume.recover(this, () -> !isRemoved() && allowed(location)
					&& block != null && block.isExposed());
        } finally {
            remove();
        }
    }

    private record Refill(int container, int output, ItemStack glass) {}

    // Bukkit storage is 0..35. Offhand is 40, never scan armour slots.
    private static int candidate(PlayerInventory inventory, int i) {
        return i == -2 ? 40 : i == -1 ? inventory.getHeldItemSlot() : i;
    }

    private static Refill refillPlan(PlayerInventory inventory) {
        int free = inventory.firstEmpty();
        ItemStack ordinary = new ItemStack(Material.GLASS_BOTTLE);
        for (int i = -2; i < 36; i++) {
            int slot = candidate(inventory, i);
            ItemStack glass = inventory.getItem(slot);
            if (glass == null || !glass.isSimilar(ordinary) || glass.getAmount() < 1
                    || glass.getAmount() > glass.getMaxStackSize()) continue;
            if (glass.getAmount() == 1) return new Refill(slot, slot, glass.clone());
            if (free >= 0 && free < 36) return new Refill(slot, free, glass.clone());
        }
        return null;
    }

	/** Hold a copy of every spendable slot across permission, stamina and surrender callbacks. */
	private record InventoryView(int selected, ItemStack[] items) {
		static InventoryView capture(PlayerInventory inventory) {
			ItemStack[] items = new ItemStack[41];
			for (int i = 0; i < items.length; i++) {
				if (i >= 36 && i != 40) continue;
				ItemStack item = inventory.getItem(i);
				items[i] = item == null ? null : item.clone();
			}
			return new InventoryView(inventory.getHeldItemSlot(), items);
		}

		boolean matches(PlayerInventory inventory) {
			if (selected != inventory.getHeldItemSlot()) return false;
			for (int i = 0; i < items.length; i++) {
				if (i >= 36 && i != 40) continue;
				if (!java.util.Objects.equals(items[i], inventory.getItem(i))) return false;
			}
			return true;
		}

		void replace(PlayerInventory inventory, java.util.Map<Integer, ItemStack> changes) {
			var written = new java.util.ArrayList<Integer>();
			try {
				for (var change : changes.entrySet()) {
					int slot = change.getKey();
					if (!java.util.Objects.equals(items[slot], inventory.getItem(slot))) {
						throw new IllegalStateException("Inventory changed during water transfer");
					}
					written.add(slot);
					inventory.setItem(slot, change.getValue().clone());
				}
			} catch (RuntimeException failure) {
				for (int slot : written.reversed()) {
					try {
						if (changes.get(slot).equals(inventory.getItem(slot)))
							inventory.setItem(slot, items[slot] == null ? null : items[slot].clone());
					} catch (RuntimeException restore) {
						failure.addSuppressed(restore);
					}
				}
				throw failure;
			}
		}
	}

	static boolean refill(Player player, BooleanSupplier surrender) {
		PlayerInventory inventory = player.getInventory();
		var before = InventoryView.capture(inventory);
		var plan = refillPlan(inventory);
		if (plan == null || !before.matches(inventory) || !surrender.getAsBoolean()) return false;
		// Ownership is already surrendered. A changed inventory cannot receive a second portion.
		if (!before.matches(inventory)) return true;
		var changes = new java.util.LinkedHashMap<Integer, ItemStack>();
		if (plan.container() != plan.output()) {
			ItemStack output = before.items()[plan.output()];
			if (output != null && !output.getType().isAir()) return true;
			var rest = plan.glass().clone();
			rest.setAmount(rest.getAmount() - 1);
			changes.put(plan.container(), rest);
		}
		changes.put(plan.output(), waterBottleItem());
		before.replace(inventory, changes);
		return true;
	}

	public static int firstWaterBottle(final PlayerInventory inventory) {
        ItemStack ordinary = waterBottleItem();
        for (int i = -2; i < 36; i++) {
            int slot = candidate(inventory, i);
            if (ordinary.equals(inventory.getItem(slot))) return slot;
        }
        return -1;
    }

    static boolean drawBottle(Player player, BooleanSupplier payment) {
        PlayerInventory inventory = player.getInventory();
		var before = InventoryView.capture(inventory);
		int slot = firstWaterBottle(inventory);
		if (slot < 0 || !before.matches(inventory) || !payment.getAsBoolean() || !before.matches(inventory)) return false;
		before.replace(inventory, java.util.Map.of(slot, new ItemStack(Material.GLASS_BOTTLE)));
        return true;
    }

    public static boolean offerRecoveredWater(Player player) {
        return WaterSourceVolume.offerRecovered(player, () -> true);
    }

    private static boolean hasRecoveredWater(Player player) {
        return WaterSourceVolume.hasRecovered(player);
    }

    public static void discardRecoveredWater(Player player) {
        WaterSourceVolume.discardRecovered(player);
    }
	public static boolean hasPortableWater(Player player) {
		return hasWaterBottle(player) || hasRecoveredWater(player);
	}

	public static boolean consumePortableWater(Player player) {
		return WaterSourceVolume.consumeImmediate(player);
	}

	public static boolean hasWaterBottle(final Player player) {
		final PlayerInventory inventory = player.getInventory();

		return WaterReturn.firstWaterBottle(inventory) >= 0;
	}

	public static void emptyWaterBottle(final Player player) {
        drawBottle(player, () -> true);
    }

	public static ItemStack waterBottleItem() {
		final ItemStack water = new ItemStack(Material.POTION);
		final PotionMeta meta = (PotionMeta) water.getItemMeta();

		meta.setBasePotionType(PotionType.WATER);
		water.setItemMeta(meta);

		return water;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public TempBlock getBlock() {
		return this.block;
	}

	public void setBlock(final TempBlock block) {
		this.block = block;
	}

	@Override
	public String getName() {
		return "Bottlebending";
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

}
