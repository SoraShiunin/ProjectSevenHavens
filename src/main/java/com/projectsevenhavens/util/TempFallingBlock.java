package com.projectsevenhavens.util;

import com.projectsevenhavens.ability.CoreAbility;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.FallingBlock;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class TempFallingBlock {
    public static ConcurrentHashMap<FallingBlock, TempFallingBlock> instances = new ConcurrentHashMap<>();

    private FallingBlock fallingblock;
    private CoreAbility ability;
    private long creation;
    private final long creationTick = CoreAbility.getCurrentTick();
    private boolean expire;
    private Consumer<TempFallingBlock> onPlace;

    public TempFallingBlock(Location location, BlockData data, Vector velocity, CoreAbility ability) {
        this(location, data, velocity, ability, false);
    }

    public TempFallingBlock(Location location, BlockData data, Vector velocity, CoreAbility ability, boolean expire) {
        this.fallingblock = location.getWorld().spawnFallingBlock(location, data.clone());
        try {
            this.fallingblock.setPersistent(false);
            this.fallingblock.setDropItem(false);
            this.fallingblock.setVelocity(velocity);
        } catch (RuntimeException failed) {
            this.fallingblock.remove();
            throw failed;
        }
        this.ability = ability;
        this.creation = System.currentTimeMillis();
        this.expire = expire;
        instances.put(fallingblock, this);
    }

    public static void manage() {
        long tick = CoreAbility.getCurrentTick();
        for (TempFallingBlock tfb : instances.values()) {
            if (BloodRules.vest_falling(false, tick, tfb.creationTick, tfb.fallingblock.isValid(),
                    tfb.canExpire(), true, false) == 1) {
                tfb.remove();
            }
        }
    }

    public static TempFallingBlock get(FallingBlock fallingblock) {
        if (isTempFallingBlock(fallingblock)) {
            return instances.get(fallingblock);
        }
        return null;
    }

    public static boolean isTempFallingBlock(FallingBlock fallingblock) {
        return instances.containsKey(fallingblock);
    }

    public static void removeFallingBlock(FallingBlock fallingblock) {
        TempFallingBlock tracked = instances.get(fallingblock);
        if (tracked != null) tracked.remove();
    }

    public static void removeAllFallingBlocks() {
        List.copyOf(instances.values()).forEach(TempFallingBlock::remove);
    }

    public static void removeAllInWorld(World world) {
        for (TempFallingBlock tracked : List.copyOf(instances.values())) {
            if (tracked.fallingblock.getWorld() == world) tracked.remove();
        }
    }

    public static void removeAllInChunk(Chunk chunk) {
        for (TempFallingBlock tracked : List.copyOf(instances.values())) {
            Location at = tracked.getLocation();
            if (at.getWorld() != chunk.getWorld()) continue;
            if (BloodRules.vest_chunk(at.getBlockX(), chunk.getX(), at.getBlockZ(), chunk.getZ())) tracked.remove();
        }
    }

    public static List<TempFallingBlock> getFromAbility(CoreAbility ability) {
        List<TempFallingBlock> tfbs = new ArrayList<TempFallingBlock>();
        for (TempFallingBlock tfb : instances.values()) {
            if (tfb.getAbility() == ability) {
                tfbs.add(tfb);
            }
        }
        return tfbs;
    }

    public void remove() {
        if (instances.remove(fallingblock, this)) {
            onPlace = null;
            fallingblock.remove();
        }
    }

    public FallingBlock getFallingBlock() {
        return fallingblock;
    }

    public CoreAbility getAbility() {
        return ability;
    }

    public Material getMaterial() {
        return fallingblock.getBlockData().getMaterial();
    }

    public BlockData getMaterialData() {
        return fallingblock.getBlockData();
    }

    public BlockData getData() {
        return fallingblock.getBlockData();
    }

    public Location getLocation() {
        return fallingblock.getLocation();
    }

    public long getCreationTime() {
        return creation;
    }

    public boolean canExpire() {
        return expire;
    }

    public void tryPlace() {
        boolean pending = onPlace != null;
        var decision1145 = BloodGate.TempFallingBlock_tryPlace_decision1.observe(pending);
        if (decision1145.probe == 2) decision1145 = decision1145.observe(instances.get(fallingblock) == this);
        boolean registered = decision1145.accept();
        if (BloodRules.vest_falling(true, 0, creationTick, registered && fallingblock.isValid(),
                expire, registered, pending) != 2) return;
        Consumer<TempFallingBlock> callback = onPlace;
        onPlace = null;
        callback.accept(this);
    }

    public Consumer<TempFallingBlock> getOnPlace() {
        return onPlace;
    }

    public void setOnPlace(Consumer<TempFallingBlock> onPlace) {
        this.onPlace = onPlace;
    }
}
