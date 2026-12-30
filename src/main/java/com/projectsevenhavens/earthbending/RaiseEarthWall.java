package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;

public class RaiseEarthWall extends EarthAbility {

	@Attribute(Attribute.SELECT_RANGE)
	private int selectRange;
	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.WIDTH)
	private int width;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Location location;

	@Override
	public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.RaiseEarthWall.consumesSustainedStamina; }

	public RaiseEarthWall(final Player player) {
		super(player);
		this.selectRange = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.SelectRange");
		this.height = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.Height");
		this.width = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.Width");
		this.cooldown = getConfig().getLong("Abilities.Earth.RaiseEarth.Wall.Cooldown");

		var gate850 = BloodGate.RaiseEarthWall_RaiseEarthWall_gate1.observe(this.bPlayer.canBend(this));
		if (gate850.probe == 2) gate850 = gate850.observe(this.bPlayer.isOnCooldown("RaiseEarthWall"));
		if (gate850.accept()) {
			return;
		}

		this.start(false);
	}

	@Override
	public String getName() {
		return "RaiseEarth";
	}

	@Override
	public void progress() {
		var gate851 = BloodGate.RaiseEarthWall_progress_gate1.observe(bPlayer.canBend(this));
		if (gate851.probe == 2) gate851 = gate851.observe(bPlayer.isOnCooldown("RaiseEarthWall"));
		if (gate851.accept()) { remove(); return; }
		final Location eye = GeneralMethods.getBendingEye(player);
		eye.setPitch(0);
		final Vector direction = eye.getDirection();
		double x = direction.getX(), z = direction.getZ();
		if (z * z + x * x < .000001) { remove(); return; }

		final Block sblock = BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN, false);

		if (sblock == null) {
			Block selected = EarthColumnGuard.target(this, selectRange, height, true);
			if (selected == null) { remove(); return; }
			this.location = selected.getLocation();
		} else {
			this.location = sblock.getLocation();
		}
		if (!EarthColumnGuard.canCaptureDrySource(this, location.getBlock())) { remove(); return; }

		var seeds = new java.util.LinkedHashSet<Block>();
		double[] offsets = new double[16 * 3 + 1];
		int count = BloodRules.pillars_wall(x, z, width, offsets);
		for (int i = 0; i < count; i++) {
			int p = i * 3;
			Block block = location.clone().add(offsets[p], offsets[p + 1], offsets[p + 2]).getBlock();
			if (!EarthColumnGuard.canReadRisingCell(this, block)) continue;
			boolean open = openRisingCell(block);
			var decision505 = BloodGate.RaiseEarthWall_progress_decision1.observe(open);
			if (decision505.probe == 2) decision505 = decision505.observe(EarthColumnGuard.canCaptureRisingSource(this, block));
			boolean captured = decision505.accept();
			int travel = 0;
			for (int step; (step = BloodRules.pillars_seek(true, height, travel, open, captured)) != 0;) {
				Block next = block.getRelative(step < 0 ? BlockFace.DOWN : BlockFace.UP);
				var gate852 = BloodGate.RaiseEarthWall_progress_gate2.observe(step < 0);
				if (gate852.probe == 2) gate852 = gate852.observe(EarthColumnGuard.canReadRisingCell(this, next));
				if (gate852.accept()) break;
				captured = EarthColumnGuard.canCaptureRisingSource(this, next);
				var gate853 = BloodGate.RaiseEarthWall_progress_gate3.observe(step > 0);
				if (gate853.probe == 2) gate853 = gate853.observe(captured);
				if (gate853.accept()) break;
				block = next;
				travel += step;
				var decision506 = BloodGate.RaiseEarthWall_progress_decision2.observe(step < 0);
				if (decision506.probe == 2) decision506 = decision506.observe(captured);
				if (decision506.probe == 3) decision506 = decision506.observe(openRisingCell(block));
				open = decision506.accept();
			}
			int depth = EarthColumnGuard.wallDepth(this, block, height);
			if (EarthColumnGuard.canShift(this, block, BlockFace.UP, depth)) seeds.add(block);
		}
		if (!seeds.isEmpty()) {
			var cast = new EarthColumnShift.Cast("RaiseEarthWall", cooldown, false);
			for (Block block : seeds) {
				if (isRemoved()) break;
				RaiseEarth column = new RaiseEarth(player, block.getLocation(), height, false,
						getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed"), cast);
				column.wallSection(cast);
				column.setNoiseReduction((int) offsets[48]);
			}
		}
		this.remove();
	}

	private boolean openRisingCell(Block block) {
		var policy = BloodGate.RaiseEarthWall_openRisingCell;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block.getType() == org.bukkit.Material.SNOW;
		        case 2 -> block.isPassable();
		        case 3 -> isTransparent(block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.RaiseEarthWall.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.RaiseEarthWall.isHarmlessAbility;
	}

	public int getRange() {
		return this.selectRange;
	}

	public void setRange(final int range) {
		this.selectRange = range;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public int getWidth() {
		return this.width;
	}

	public void setWidth(final int width) {
		this.width = width;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public int getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final int selectRange) {
		this.selectRange = selectRange;
	}

}
