package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
import com.projectsevenhavens.util.BlockSource;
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
		var gate3073 = BloodGate.WaterReturn_WaterReturn_gate1.observe(this.bPlayer == null);
		if (gate3073.probe == 2) gate3073 = gate3073.observe(hasAbility(player, WaterReturn.class));
		if (gate3073.probe == 3) gate3073 = gate3073.observe(block == null);
		if (gate3073.accept()) {
			return;
		}

		this.origin = block;
		this.location = block.getLocation().add(.5, .5, .5);
		var gate3074 = BloodGate.WaterReturn_WaterReturn_gate2.observe(allowed(location));
		if (gate3074.probe == 2) gate3074 = gate3074.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate3074.accept()) return;
		this.range = 30;
		this.interval = 50;

		if (this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			var gate3075 = BloodGate.WaterReturn_WaterReturn_gate3.observe(isTransparent(player, block));
			if (gate3075.probe == 2) gate3075 = gate3075.observe(block.isLiquid());
			if (gate3075.probe == 3) gate3075 = gate3075.observe(isWater(block));
			if (gate3075.probe == 4) gate3075 = gate3075.observe(TempBlock.isTempBlock(block));
			if (gate3075.probe == 5) gate3075 = gate3075.observe(this.hasEmptyWaterBottle());
			if (gate3075.accept()) {
				var selected = WaterSourceVolume.Selection.capture(block);
				var gate3076 = BloodGate.WaterReturn_WaterReturn_gate4.observe(selected.layer() != null);
				if (gate3076.probe == 2) gate3076 = gate3076.observe(selected.layer().surface() == ElementalPart.WATER_SCREEN);
				if (gate3076.accept()) return;
				this.start(false);
				var gate3077 = BloodGate.WaterReturn_WaterReturn_gate5.observe(isStarted());
				if (gate3077.probe == 2) gate3077 = gate3077.observe(isRemoved());
				if (gate3077.accept()) return;
				var gate3078 = BloodGate.WaterReturn_WaterReturn_gate6.observe(allowed(location));
				if (gate3078.probe == 2) gate3078 = gate3078.observe(selected.matches(block));
				if (gate3078.probe == 3) gate3078 = gate3078.observe(hasEmptyWaterBottle());
				if (gate3078.probe == 4) gate3078 = gate3078.observe(selected.layer() != null);
				if (gate3078.probe == 5) gate3078 = gate3078.observe(isWater(block));
				if (gate3078.accept()) {
					remove();
					return;
				}
				var gate3079 = BloodGate.WaterReturn_WaterReturn_gate7.observe(contactWater(block));
				if (gate3079.probe == 2) gate3079 = gate3079.observe(allowed(location));
				if (gate3079.probe == 3) gate3079 = gate3079.observe(selected.matches(block));
				if (gate3079.accept()) { remove(); return; }
				this.block = new TempBlock(block, Material.WATER.createBlockData(), this);
				if (!WaterIntake.returnFrom(this, this.block)) remove();
			}
		}
	}

	private boolean allowed(Location point) {
		if (point == null || !point.isWorldLoaded()) return false;
		var policy = BloodGate.WaterReturn_allowed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> player.isOnline();
		        case 2 -> player.isDead();
		        case 3 -> point.getWorld() == player.getWorld();
		        case 4 -> point.getBlockY() >= player.getWorld().getMinHeight();
		        case 5 -> point.getBlockY() < player.getWorld().getMaxHeight();
		        case 6 -> point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
		        case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, point.clone());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		// Protection hooks can move the player or unload the destination.
		return policy.accept() && !isRemoved() && player.isOnline() && !player.isDead()
				&& point.isWorldLoaded() && point.getWorld() == player.getWorld() && BlockSource.loaded(point);
	}

	@Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.WaterReturn.consumesSustainedStamina; }

	@Override
	public void progress() {
		var gate3080 = BloodGate.WaterReturn_progress_gate1.observe(allowed(location));
		if (gate3080.probe == 2) gate3080 = gate3080.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate3080.probe == 3) gate3080 = gate3080.observe(hasEmptyWaterBottle());
		if (gate3080.accept()) {
			remove();
			return;
		}
		Location eye = player.getEyeLocation();
		if (!location.isWorldLoaded() || location.getWorld() != eye.getWorld()) { remove(); return; }
		double distance = location.distanceSquared(eye);
		var decision1459 = BloodGate.WaterReturn_progress_decision1.observe(WaterIntake.head(this) != null);
		if (decision1459.probe == 2) decision1459 = decision1459.observe(block == null);
		if (decision1459.probe == 3) decision1459 = decision1459.observe(block.isExposed());
		boolean alive = decision1459.accept();
		long now = System.currentTimeMillis();
		switch (BloodRules.aqua_return(distance, range, now, time, interval, alive, false)) {
			case -1 -> { remove(); return; }
			case 0 -> { return; }
			case 2 -> { fillBottle(); return; }
		}
		time = now;
		if (WaterIntake.step(this, origin, eye, false) == WaterIntake.Status.BLOCKED) {
			remove();
			return;
		}
		location = WaterIntake.head(this);
		block = WaterIntake.headLayer(this);
		if (BloodRules.aqua_return(location.distanceSquared(eye), range, now, time, interval, true, true) == 2) fillBottle();
	}

	@Override
	public void remove() {
		super.remove();
		if (this.block != null && this.block.getAbility().orElse(null) == this)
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
        var policy = BloodGate.WaterReturn_canRefill;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> hasAbility(player, WaterReturn.class);
                case 2 -> refillPlan(player.getInventory()) != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean filling;

    private void fillBottle() {
        var gate3081 = BloodGate.WaterReturn_fillBottle_gate1.observe(filling);
        if (gate3081.probe == 2) gate3081 = gate3081.observe(isRemoved());
        if (gate3081.accept()) return;
        filling = true;
        try {
            WaterSourceVolume.recover(this, this::canCollect);
        } finally {
            remove();
        }
    }

    // Permission and inventory callbacks can move the player after the initial arrival check.
    private boolean canCollect() {
        if (isRemoved() || !allowed(location)) return false;
        Location head = WaterIntake.head(this);
        if (head == null || !head.equals(location) || block != WaterIntake.headLayer(this)) return false;
        if (BloodRules.aqua_return(head.distanceSquared(player.getEyeLocation()), range,
                System.currentTimeMillis(), time, interval, true, true) != 2) return false;
        if (block != null) return block.isExposed();
        Block cell = head.getBlock();
        return cell.getType() == Material.WATER && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    private record Refill(int container, int output, ItemStack glass) {}

    // Bukkit storage is 0..35. Offhand is 40, never scan armour slots.
    private static final int[] SEARCH = new int[37];
    private static final int[] SNAPSHOT = new int[37];
    private static final int[] VERIFY = new int[SNAPSHOT.length + 1];
    private static final int VIEW_SIZE = BloodRules.feeding_layout(SEARCH, SNAPSHOT, VERIFY);
    static {
        if (VIEW_SIZE == 0) throw new IllegalStateException("Inventory layout mismatch");
    }

    private static int candidate(PlayerInventory inventory, int i) {
        return i == -2 ? SEARCH[0] : i == -1 ? inventory.getHeldItemSlot() : i;
    }

    private static Refill refillPlan(PlayerInventory inventory) {
        int free = inventory.firstEmpty();
        ItemStack ordinary = new ItemStack(Material.GLASS_BOTTLE);
        int[] amounts = new int[41];
        for (int slot : SEARCH) {
            ItemStack glass = inventory.getItem(slot);
            var effectGate578 = BloodGate.WaterReturn_refillPlan_effect1.observe(glass != null);
            if (effectGate578.probe == 2) effectGate578 = effectGate578.observe(glass.isSimilar(ordinary));
            if (effectGate578.probe == 3) effectGate578 = effectGate578.observe(glass.getAmount() <= glass.getMaxStackSize());
            if (effectGate578.accept())
                amounts[slot] = glass.getAmount();
        }
        int slot = BloodRules.plant_bottle(inventory.getHeldItemSlot(), free, true, amounts);
        return slot < 0 ? null : new Refill(slot, amounts[0], inventory.getItem(slot).clone());
    }

	/** Hold a copy of every spendable slot across permission, stamina and surrender callbacks. */
	private record InventoryView(int selected, ItemStack[] items) {
		static InventoryView capture(PlayerInventory inventory) {
			ItemStack[] items = new ItemStack[VIEW_SIZE];
			for (int i : SNAPSHOT) {
				ItemStack item = inventory.getItem(i);
				items[i] = item == null ? null : item.clone();
			}
			return new InventoryView(inventory.getHeldItemSlot(), items);
		}

		boolean matches(PlayerInventory inventory) {
			for (int i : VERIFY) {
				if (i < 0) {
					if (selected != inventory.getHeldItemSlot()) return false;
				} else if (!java.util.Objects.equals(items[i], inventory.getItem(i))) return false;
			}
			return true;
		}

		void replace(PlayerInventory inventory, java.util.Map<Integer, ItemStack> changes) {
			int[] written = new int[changes.size()];
			int count = 0;
			try {
				for (var change : changes.entrySet()) {
					int slot = change.getKey();
					if (!java.util.Objects.equals(items[slot], inventory.getItem(slot))) {
						throw new IllegalStateException("Inventory changed during water transfer");
					}
					written[count++] = slot;
					inventory.setItem(slot, change.getValue().clone());
				}
			} catch (RuntimeException failure) {
				int restoreCount = BloodRules.feeding_rollback(count, written);
				for (int i = 0; i < restoreCount; i++) {
					int slot = written[i];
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
		int request = BloodRules.liquid_transfer(true, plan != null, plan != null && before.matches(inventory), false);
		var decision1460 = BloodGate.WaterReturn_refill_decision1.observe(request != BloodRules.LIQUID_OP_SURRENDER);
		if (decision1460.probe == 2) decision1460 = decision1460.observe(surrender.getAsBoolean());
		if (decision1460.accept()) return false;
		// Ownership is already surrendered. A changed inventory cannot receive a second portion.
		boolean same = before.matches(inventory);
		ItemStack output = before.items()[plan.output()];
		int remainder = BloodRules.liquid_refill(plan.container(), plan.output(), plan.glass().getAmount(),
				same, same && plan.container() != plan.output() && (output == null || output.getType().isAir()));
		if (remainder < 0) return true;
		var changes = new java.util.LinkedHashMap<Integer, ItemStack>();
		if (remainder > 0) {
			var rest = plan.glass().clone();
			rest.setAmount(remainder);
			changes.put(plan.container(), rest);
		}
		changes.put(plan.output(), waterBottleItem());
		before.replace(inventory, changes);
		return true;
	}

	public static int firstWaterBottle(final PlayerInventory inventory) {
        ItemStack ordinary = waterBottleItem();
        int[] amounts = new int[41];
        for (int slot : SEARCH) {
            if (ordinary.equals(inventory.getItem(slot))) amounts[slot] = 1;
        }
        return BloodRules.plant_bottle(inventory.getHeldItemSlot(), -1, false, amounts);
    }

    static boolean drawBottle(Player player, BooleanSupplier payment) {
        PlayerInventory inventory = player.getInventory();
		var before = InventoryView.capture(inventory);
		int slot = firstWaterBottle(inventory);
		int request = BloodRules.liquid_transfer(false, slot >= 0, slot >= 0 && before.matches(inventory), false);
		var decision1461 = BloodGate.WaterReturn_drawBottle_decision1.observe(request != BloodRules.LIQUID_OP_PAYMENT);
		if (decision1461.probe == 2) decision1461 = decision1461.observe(payment.getAsBoolean());
		if (decision1461.probe == 3) decision1461 = decision1461.observe(BloodRules.liquid_transfer(false, true, before.matches(inventory), true) != BloodRules.LIQUID_OP_BOTTLE);
		if (decision1461.accept()) return false;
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
		var policy = BloodGate.WaterReturn_hasPortableWater;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> hasWaterBottle(player);
		        case 2 -> hasRecoveredWater(player);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		return com.projectsevenhavens.util.BloodCatalog.WaterReturn.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterReturn.isHarmlessAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.WaterReturn.getCooldown;
	}

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterReturn.isHiddenAbility;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WATER;
    }
}
