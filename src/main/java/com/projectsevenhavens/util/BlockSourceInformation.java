package com.projectsevenhavens.util;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.util.BlockSource.BlockSourceType;

/**
 * The information for a bending source block.
 *
 * @author kingbirdy
 */
public class BlockSourceInformation {
	private Player player;
	private Block block;
	private BlockSourceType sourceType;
	private ClickType clickType;
	private long creationTime;
	private final int slot;
	private final String binding;

	boolean current(Player caster) {
		var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(caster);
        boolean owner = caster == player;
        int current = owner && profile != null ? caster.getInventory().getHeldItemSlot() : -1;
        return BloodRules.found_current(owner, profile != null, slot, current,
                owner && profile != null && current == slot && java.util.Objects.equals(binding, profile.getBoundAbilityName()));
	}
	// Two gestures can arrive in the same millisecond. Preserve their server order.
	private static final java.util.concurrent.atomic.AtomicLong SEQUENCE = new java.util.concurrent.atomic.AtomicLong();
	private final long order = SEQUENCE.incrementAndGet();

	boolean moreRecentThan(BlockSourceInformation other) {
		return BloodRules.select_after(creationTime, order, other.creationTime, other.order);
	}

	/**
	 * Creates a new BlockSourceInformation.
	 *
	 * @param player The player the source belongs to
	 * @param block The source block
	 * @param sourceType What {@link BlockSourceType source type} the block is
	 * @param clickType
	 */
	public BlockSourceInformation(final Player player, final Block block, final BlockSourceType sourceType, final ClickType clickType) {
		this.player = player;
		this.block = block;
		this.sourceType = sourceType;
		this.creationTime = System.currentTimeMillis();
		var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
		this.binding = profile == null ? null : profile.getBoundAbilityName();
		this.slot = player.getInventory().getHeldItemSlot();
		this.clickType = clickType;
	}

	/**
	 * Gets the source block.
	 *
	 * @return The source block
	 */
	public Block getBlock() {
		return this.block;
	}

	/**
	 * Sets a new source block.
	 *
	 * @param block The new source block.
	 */
	public void setBlock(final Block block) {
		this.block = block;
	}

	/**
	 * Get what {@link BlockSourceType source type} the source is.
	 *
	 * @return The block's source type
	 */
	public BlockSourceType getSourceType() {
		return this.sourceType;
	}

	/**
	 * Sets the source type.
	 *
	 * @param sourceType The new source type.
	 */
	public void setSourceType(final BlockSourceType sourceType) {
		this.sourceType = sourceType;
	}

	/**
	 * Gets when the source was created.
	 *
	 * @return The source's creation time
	 */
	public long getCreationTime() {
		return this.creationTime;
	}

	/**
	 * Sets the source's creation time.
	 *
	 * @param creationTime The new creation time
	 */
	public void setCreationTime(final long creationTime) {
		this.creationTime = creationTime;
	}

	/**
	 * Get the player the source belongs to.
	 *
	 * @return The player the source belongs to
	 */
	public Player getPlayer() {
		return this.player;
	}

	/**
	 * Sets the player the source belongs to.
	 *
	 * @param player The player the source will belong to
	 */
	public void setPlayer(final Player player) {
		this.player = player;
	}

	/**
	 * Gets the {@link ClickType} used to select the source.
	 *
	 * @return The ClickType used to select the source
	 */
	public ClickType getClickType() {
		return this.clickType;
	}

	/**
	 * Sets the source's {@link ClickType}.
	 *
	 * @param clickType The ClickType to set
	 */
	public void setClickType(final ClickType clickType) {
		this.clickType = clickType;
	}
}
