package com.projectsevenhavens.waterbending.util;

import java.util.function.BooleanSupplier;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;

public class WaterReturn extends WaterAbility {

	private long time;
	private long interval;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private Location location;
	private Block origin;
	private TempBlock block;

	public WaterReturn(final Player player, final Block block) {
		super(player);
		if (this.bPlayer == null || hasAbility(player, WaterReturn.class) || block == null) {
			return;
		}

		this.origin = block;
		this.location = block.getLocation().add(.5, .5, .5);
		if (!allowed(location) || block.getState() instanceof org.bukkit.block.TileState) return;
		this.range = 30;
		this.interval = 50;

		if (this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			if (isTransparent(player, block) && (!block.isLiquid() || isWater(block) && TempBlock.isTempBlock(block))
					&& this.hasEmptyWaterBottle()) {
				var selected = WaterSourceVolume.Selection.capture(block);
				if (selected.layer() != null && selected.layer().surface() == ElementalPart.WATER_SCREEN) return;
				this.start(false);
				if (!isStarted() || isRemoved()) return;
				if (!allowed(location) || !selected.matches(block) || !hasEmptyWaterBottle()
						|| selected.layer() != null && !isWater(block)) {
					remove();
					return;
				}
				if (!contactWater(block) || !allowed(location) || !selected.matches(block)) { remove(); return; }
				this.block = new TempBlock(block, Material.WATER.createBlockData(), this);
				if (!WaterIntake.returnFrom(this, this.block)) remove();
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
		Location eye = player.getEyeLocation();
		if (!allowed(location) || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !hasEmptyWaterBottle() || location.distanceSquared(eye) > range * range
				|| WaterIntake.head(this) == null || block != null && !block.isExposed()) {
			remove();
			return;
		}
		if (location.distanceSquared(eye) <= 2.25) { fillBottle(); return; }
		long now = System.currentTimeMillis();
		if (interval > 50 && now < time + interval) return;
		time = now;
		if (WaterIntake.step(this, origin, eye, false) == WaterIntake.Status.BLOCKED) {
			remove();
			return;
		}
		location = WaterIntake.head(this);
		block = WaterIntake.headLayer(this);
		if (location.distanceSquared(eye) <= 2.25) fillBottle();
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
					&& WaterIntake.head(this) != null && (block != null ? block.isExposed()
					: location.getBlock().getType() == Material.WATER && !TempBlock.isTempBlock(location.getBlock())));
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


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WATER;
    }
}
