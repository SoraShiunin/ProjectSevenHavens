package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.configuration.ConfigManager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;

public class PlantRegrowth extends PlantAbility {

	private BlockData data;
	private BlockData upperData;
	private long time;
	private long regrowTime;
	private Material type;
	private Block block;
	private BlockData dried;
	private boolean applied;
    private boolean physical, closing;
	private static final java.util.Set<Block> DEBITING = new java.util.HashSet<>();

	public PlantRegrowth(final Player player, final Block block) {
		this(player, block, false, true, false);
	}

    public static boolean canDrain(CoreAbility ability, Block source) {
        if (RegionProtection.isRegionProtected(ability, source.getLocation())) return false;
        Block root = rootOf(source);
        if (!root.equals(source) && RegionProtection.isRegionProtected(ability, root.getLocation())) return false;
        if (root.getBlockData() instanceof Bisected half && isDoubleHeightPlant(root.getType())
                && half.getHalf() == Bisected.Half.BOTTOM) {
            Block upper = root.getRelative(BlockFace.UP);
            if (upper.getType() == root.getType() && RegionProtection.isRegionProtected(ability, upper.getLocation())) return false;
        }
        return true;
    }

    public static Block rootOf(Block source) {
        if (source.getBlockData() instanceof Bisected half && half.getHalf() == Bisected.Half.TOP
                && isDoubleHeightPlant(source.getType())) {
            Block lower = source.getRelative(BlockFace.DOWN);
            if (lower.getType() == source.getType() && lower.getBlockData() instanceof Bisected other
                    && other.getHalf() == Bisected.Half.BOTTOM) return lower;
        }
        return source;
    }

    public static boolean drain(CoreAbility ability, Block source, boolean physics) {
        return drainAll(ability, java.util.List.of(source), physics, () -> true);
    }

    public static boolean drainAll(CoreAbility ability, java.util.List<Block> sources, boolean physics,
            java.util.function.BooleanSupplier commit) {
        if (!org.bukkit.Bukkit.isPrimaryThread() || sources.isEmpty() || ability.getPlayer() == null) return false;
        var roots = new java.util.LinkedHashSet<Block>();
        var before = new java.util.LinkedHashMap<Block, BlockData>();
        for (Block source : sources) {
            if (!loaded(source) || source.getWorld() != ability.getPlayer().getWorld()) return false;
            Block root = rootOf(source);
            if (!roots.add(root) || !snapshot(before, root)) return false;
            if (isDoubleHeightPlant(root.getType()) && root.getBlockData() instanceof Bisected half) {
                if (half.getHalf() != Bisected.Half.BOTTOM || root.getY() + 1 >= root.getWorld().getMaxHeight()) return false;
                Block upper = root.getRelative(BlockFace.UP);
                if (upper.getType() != root.getType() || !(upper.getBlockData() instanceof Bisected other)
                        || other.getHalf() != Bisected.Half.TOP || !snapshot(before, upper)) return false;
            }
        }
        if (!java.util.Collections.disjoint(DEBITING, before.keySet())) return false;
        DEBITING.addAll(before.keySet());
        var prepared = new java.util.ArrayList<PlantRegrowth>(roots.size());
        var written = new java.util.LinkedHashMap<Block, BlockData>();
        boolean accepted = false;
        try {
            for (Block root : roots) {
                if (!canDrain(ability, root) || !unchanged(root, before.get(root))) return false;
                var staged = new PlantRegrowth(ability.getPlayer(), root, true, physics, true);
                prepared.add(staged);
                if (staged.regrowTime > 0 && (!staged.isStarted() || staged.isRemoved())) return false;
                staged.dried = staged.dryResult(true);
            }
            // Resolve all permission and start callbacks before touching the first physical cell.
            if (ability.isRemoved() || !prepared.stream().allMatch(draw -> draw.sourceUnchanged(ability))) return false;
            for (var entry : before.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            for (PlantRegrowth draw : prepared) {
                if (occupied(draw.block, draw.dried)) return false;
                if (draw.upperData != null && occupied(draw.block.getRelative(BlockFace.UP), Material.AIR.createBlockData())) return false;
            }
            for (PlantRegrowth draw : prepared) {
                if (draw.upperData != null && !write(draw.block.getRelative(BlockFace.UP), Material.AIR.createBlockData(), before, written)) return false;
                if (!write(draw.block, draw.dried, before, written)) return false;
            }
            if (ability.isRemoved() || !commit.getAsBoolean() || ability.isRemoved()
                    || prepared.stream().anyMatch(PlantRegrowth::isRemoved)) return false;
            for (var entry : written.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            accepted = true;
            for (PlantRegrowth draw : prepared) draw.applied = true;
            for (PlantRegrowth draw : prepared) draw.showDrying();
            return true;
        } finally {
            try {
                if (!accepted) {
                    // Undo only the exact states written here, never a later change or another TempBlock.
                    for (var entry : new java.util.ArrayList<>(written.entrySet()).reversed()) {
                        Block cell = entry.getKey();
                        if (unchanged(cell, entry.getValue())) cell.setBlockData(before.get(cell), false);
                    }
                    for (PlantRegrowth draw : prepared) if (draw.isStarted() && !draw.isRemoved()) draw.remove();
                }
            } finally {
                DEBITING.removeAll(before.keySet());
            }
        }
    }

    private static boolean loaded(Block cell) {
        return cell.getWorld().isChunkLoaded(cell.getX() >> 4, cell.getZ() >> 4)
                && cell.getY() >= cell.getWorld().getMinHeight() && cell.getY() < cell.getWorld().getMaxHeight();
    }

    private static boolean snapshot(java.util.Map<Block, BlockData> before, Block cell) {
        return loaded(cell) && !TempBlock.isTempBlock(cell) && !(cell.getState() instanceof org.bukkit.block.TileState)
                && before.putIfAbsent(cell, cell.getBlockData()) == null;
    }

    private static boolean unchanged(Block cell, BlockData state) {
        return loaded(cell) && !TempBlock.isTempBlock(cell) && cell.getBlockData().equals(state);
    }

    private static boolean write(Block cell, BlockData after, java.util.Map<Block, BlockData> before,
            java.util.Map<Block, BlockData> written) {
        if (!unchanged(cell, before.get(cell)) || after.equals(before.get(cell))) return false;
        written.put(cell, after);
        cell.setBlockData(after, false);
        return unchanged(cell, after);
    }

    private static boolean occupied(Block cell, BlockData after) {
        if (after.getMaterial().isAir() && cell.getCollisionShape().getBoundingBoxes().isEmpty()) return false;
        var bounds = org.bukkit.util.BoundingBox.of(cell).expand(-1e-7);
        return !cell.getWorld().getNearbyEntities(bounds,
                entity -> entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
    }

    private boolean sourceUnchanged(CoreAbility ability) {
        return !isRemoved() && block.getWorld() == ability.getPlayer().getWorld()
                && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && !TempBlock.isTempBlock(block) && data.equals(block.getBlockData()) && canDrain(ability, block)
                && (upperData == null || !TempBlock.isTempBlock(block.getRelative(BlockFace.UP))
                    && upperData.equals(block.getRelative(BlockFace.UP).getBlockData()));
    }
	private PlantRegrowth(final Player player, final Block block, boolean waterSource, boolean physics, boolean staged) {
		super(player);

        this.physical = waterSource;
		this.regrowTime = getConfig().getLong("Abilities.Water.Plantbending.RegrowTime");
		if (this.regrowTime > 0 || waterSource) {
			this.block = block;
			this.type = block.getType();
			this.data = block.getBlockData();

			if (this.data instanceof Bisected half && isDoubleHeightPlant(this.type)) {
				final boolean isUpper = half.getHalf() == Bisected.Half.TOP;
				final Block other = block.getRelative(isUpper ? BlockFace.DOWN : BlockFace.UP);
				if (other.getType() == this.type && other.getBlockData() instanceof Bisected otherHalf
						&& half.getHalf() != otherHalf.getHalf()) {
					final Block upper = isUpper ? block : other;
					this.block = isUpper ? other : block;
					this.data = this.block.getBlockData();
					this.upperData = upper.getBlockData();
				}
			}

			if (this.regrowTime > 0) {
				this.time = System.currentTimeMillis() + this.regrowTime / 2 + (long) (Math.random() * this.regrowTime) / 2;
				this.start(false);
				if (!this.isStarted()) {
					return;
				}
			}
            if (!staged && (waterSource || upperData != null)) applyDry(physics, waterSource);
            if (!staged) applied = true;
        }
    }

    private void applyDry(boolean physics, boolean waterSource) {
        dried = dryResult(waterSource);
        if (upperData != null) block.getRelative(BlockFace.UP).setType(Material.AIR, false);
        block.setBlockData(dried, upperData == null && physics);
        applied = true;
        if (waterSource) showDrying();
    }

    private BlockData dryResult(boolean waterSource) {
        boolean showDry = waterSource && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled");
        return showDry || waterSource && (type == Material.WATER_CAULDRON || type == Material.POWDER_SNOW_CAULDRON
                || data instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())
                ? dryData() : Material.AIR.createBlockData();
    }

    private void showDrying() {
        if (ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled")
                && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles"))
            block.getWorld().spawnParticle(Particle.SPLASH, block.getLocation().add(.5, 1, .5), 6, .32, .09, .32, .02);
    }
	private BlockData dryData() {
		if (this.data instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()) {
			var dry = (org.bukkit.block.data.Waterlogged)wet.clone();
			dry.setWaterlogged(false);
			return dry;
		}
        if (this.type == Material.WET_SPONGE) return Material.SPONGE.createBlockData();
        if (this.type == Material.MUD) return Material.DIRT.createBlockData();
        if (this.type == Material.MUDDY_MANGROVE_ROOTS) return Material.MANGROVE_ROOTS.createBlockData();
        if ((this.type == Material.WATER_CAULDRON || this.type == Material.POWDER_SNOW_CAULDRON)
                && this.data instanceof org.bukkit.block.data.Levelled water) {
            if (water.getLevel() <= 1) return Material.CAULDRON.createBlockData();
            var dry = (org.bukkit.block.data.Levelled) water.clone();
            dry.setLevel(water.getLevel() - 1);
            return dry;
        }
		if (this.data instanceof org.bukkit.block.data.Orientable wood) {
			Material stripped = Material.matchMaterial("STRIPPED_" + this.type.name());
			if (stripped != null && stripped.createBlockData() instanceof org.bukkit.block.data.Orientable dry) {
				dry.setAxis(wood.getAxis());
				return dry;
			}
		}
		if (Tag.LEAVES.isTagged(this.type)) return Material.MANGROVE_ROOTS.createBlockData();
		if (this.type == Material.GRASS_BLOCK || this.type == Material.MOSS_BLOCK) return Material.DIRT.createBlockData();
		if (Tag.SAPLINGS.isTagged(this.type) || (this.upperData != null && this.type != Material.SMALL_DRIPLEAF)) {
			return Material.DEAD_BUSH.createBlockData();
		}
		return Material.AIR.createBlockData();
	}

	private static boolean isDoubleHeightPlant(final Material type) {
		return switch (type) {
			case TALL_GRASS, LARGE_FERN, SUNFLOWER, LILAC, ROSE_BUSH, PEONY, PITCHER_PLANT, SMALL_DRIPLEAF -> true;
			default -> false;
		};
	}

	@Override
	public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
		super.remove();
		if (this.block == null || !this.applied || !this.isStarted()) {
			return;
		}
		final Block upper = this.upperData == null ? null : this.block.getRelative(BlockFace.UP);
        if (physical) {
            if (!unchanged(block, dried) || upper != null && !unchanged(upper, Material.AIR.createBlockData())
                    || data.getMaterial().isSolid() && occupied(block, data)) return;
            block.setBlockData(data, false);
            if (upper != null) upper.setBlockData(upperData, false);
            return;
        }
		boolean replaceable = ElementalAbility.isAir(this.block.getType())
				|| (this.dried != null && this.block.getBlockData().equals(this.dried));
		if (!replaceable || (upper != null && !ElementalAbility.isAir(upper.getType()))) {
			GeneralMethods.dropItems(this.block, GeneralMethods.getDrops(this.block, this.type, this.data));
		} else if (upper != null) {
			this.block.setBlockData(this.data, false);
			upper.setBlockData(this.upperData, false);
		} else {
			this.block.setType(this.type);
			this.block.setBlockData(this.data);
		}
	}

	@Override
	public void progress() {
        if (!applied || !loaded(block)) return;
        if (physical && time < System.currentTimeMillis() && data.getMaterial().isSolid()
                && unchanged(block, dried) && occupied(block, data)) return;
		if (this.time < System.currentTimeMillis() && !TempBlock.isTempBlock(this.block)
				&& (this.upperData == null || !TempBlock.isTempBlock(this.block.getRelative(BlockFace.UP)))) {
			this.remove();
		}
	}

	@Override
	public String getName() {
		return "PlantRegrowth";
	}

	@Override
	public Location getLocation() {
		return this.block != null ? this.block.getLocation() : null;
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	public BlockData getData() {
		return this.data;
	}

	public void setData(final BlockData data) {
		this.data = data;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getRegrowTime() {
		return this.regrowTime;
	}

	public void setRegrowTime(final long regrowTime) {
		this.regrowTime = regrowTime;
	}

	public Material getType() {
		return this.type;
	}

	public void setType(final Material type) {
		this.type = type;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

}
