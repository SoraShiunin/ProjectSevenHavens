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
        var prepared = new java.util.ArrayList<PlantRegrowth>(sources.size());
        for (Block source : sources) {
            if (!canDrain(ability, source)) {
                prepared.forEach(PlantRegrowth::remove);
                return false;
            }
            var staged = new PlantRegrowth(ability.getPlayer(), source, true, physics, true);
            prepared.add(staged);
            if (staged.regrowTime > 0 && !staged.isStarted()) {
                prepared.forEach(PlantRegrowth::remove);
                return false;
            }
        }
        if (!prepared.stream().allMatch(draw -> draw.sourceUnchanged(ability)) || !commit.getAsBoolean()) {
            prepared.forEach(PlantRegrowth::remove);
            return false;
        }
        prepared.forEach(draw -> draw.applyDry(physics));
        return true;
    }

    private boolean sourceUnchanged(CoreAbility ability) {
        return data.equals(block.getBlockData()) && canDrain(ability, block)
                && (upperData == null || upperData.equals(block.getRelative(BlockFace.UP).getBlockData()));
    }
	private PlantRegrowth(final Player player, final Block block, boolean waterSource, boolean physics, boolean staged) {
		super(player);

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

    private void applyDry(boolean physics) {
        applyDry(physics, true);
    }

    private void applyDry(boolean physics, boolean waterSource) {
        boolean showDry = waterSource && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled");
        dried = showDry || waterSource && type == Material.WATER_CAULDRON ? dryData() : Material.AIR.createBlockData();
        if (upperData != null) block.getRelative(BlockFace.UP).setType(Material.AIR, false);
        block.setBlockData(dried, upperData == null && physics);
        applied = true;
        if (showDry && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles"))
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
        if (this.type == Material.WATER_CAULDRON && this.data instanceof org.bukkit.block.data.Levelled water) {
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
		super.remove();
		if (this.block == null || !this.applied || !this.isStarted()) {
			return;
		}
		final Block upper = this.upperData == null ? null : this.block.getRelative(BlockFace.UP);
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
