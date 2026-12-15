package com.projectsevenhavens.interaction;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

/** Initial metadata for the plugin's own, newly constructed displays. */
public final class DisplaySpawn {
    private DisplaySpawn() {}

    /**
     * The caller supplies material and shape together immediately after insertion. Start
     * as air so the first tracker update contains both, without a full-size placeholder.
     */
    public static BlockDisplay pending(Location at) {
        return at.getWorld().spawn(at, BlockDisplay.class);
    }

    public static BlockDisplay block(Location at, Consumer<BlockDisplay> initialize) {
        return block(at, initialize, false);
    }

    public static TextDisplay text(Location at, Consumer<TextDisplay> initialize) {
        return at.getWorld().spawn(at, TextDisplay.class, part -> {
            initialize.accept(part);
            initialSnapshot(part);
        });
    }

    static BlockDisplay block(Location at, Consumer<BlockDisplay> initialize, boolean restart) {
        return at.getWorld().spawn(at, BlockDisplay.class, part -> {
            initialize.accept(part);
            if (initialSnapshot(part) && restart) {
                // Zero is omitted from a spawn snapshot. An explicit animation start is an
                // event, even when its value is zero. Keep it in the first incremental update.
                part.setInterpolationDelay(0);
            }
        });
    }

    // On Spigot 26.3 the tracker constructs a full snapshot from getNonDefaultValues().
    // The setters used by the initializer also queued those same fields for the next tick.
    // Drain just that queue *before* world insertion. Spawn events, later changes and
    // newly tracking viewers continue to use the normal server synchronization path.
    private record Access(Method handle, Method data, Method pack) {
        static Access resolve() {
            if (!Bukkit.getBukkitVersion().startsWith("26.3-") || !Bukkit.getVersion().contains("Spigot-"))
                return null;
            try {
                var handle = Class.forName("org.bukkit.craftbukkit.entity.CraftDisplay").getMethod("getHandle");
                var data = handle.getReturnType().getMethod("getEntityData");
                var type = data.getReturnType();
                if (type.getMethod("getNonDefaultValues").getReturnType() != List.class) return null;
                var pack = type.getMethod("packDirty");
                return pack.getReturnType() == List.class ? new Access(handle, data, pack) : null;
            } catch (ReflectiveOperationException | SecurityException | LinkageError unsupported) {
                return null;
            }
        }
    }

    private static Access access = Access.resolve();

    private static boolean initialSnapshot(Display part) {
        Access api = access;
        if (api == null || part.isInWorld() || part.isValid()) return false;
        try {
            api.pack.invoke(api.data.invoke(api.handle.invoke(part)));
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unsupported) {
            // Incompatible implementations retain ordinary Bukkit updates for every cast.
            access = null;
            return false;
        }
    }
}
