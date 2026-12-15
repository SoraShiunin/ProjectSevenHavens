package com.projectsevenhavens.airbending;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.bukkit.Location;
import org.bukkit.entity.Mob;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.interaction.CastChecks;

/** Spigot 26.3 exposes no Bukkit pathfinder. Use its mapped, public navigation API for real walking. */
final class CompanionPath {
    private static Methods api;
    private static boolean unsupported;
    private final Object navigation;

    private static final class Methods {
        final Method handle, navigation, find, length, node, move, stop;
        final Field x, y, z;

        Methods() throws ReflectiveOperationException {
            handle = Class.forName("org.bukkit.craftbukkit.entity.CraftMob").getMethod("getHandle");
            navigation = handle.getReturnType().getMethod("getNavigation");
            var navigator = navigation.getReturnType();
            find = navigator.getMethod("createPath", double.class, double.class, double.class, int.class);
            var path = find.getReturnType();
            length = path.getMethod("getNodeCount");
            node = path.getMethod("getNode", int.class);
            x = node.getReturnType().getField("x");
            y = node.getReturnType().getField("y");
            z = node.getReturnType().getField("z");
            move = navigator.getMethod("moveTo", path, double.class);
            stop = navigator.getMethod("stop");
        }
    }

    private CompanionPath(Object navigation) {
        this.navigation = navigation;
    }

    static CompanionPath of(Mob mob) {
        if (unsupported) return null;
        try {
            if (api == null) api = new Methods();
            return new CompanionPath(api.navigation.invoke(api.handle.invoke(mob)));
        } catch (ReflectiveOperationException | LinkageError failure) {
            unsupported = true;
            ProjectSevenHavens.log.warning("Companion navigation unavailable on this Spigot build: "
                    + failure.getClass().getSimpleName());
            return null;
        }
    }

    void walk(WhistleCall cast, Mob mob, Location destination) {
        try {
            Object path = api.find.invoke(navigation, destination.getX(), destination.getY(), destination.getZ(), 1);
            int steps = path == null ? 0 : (int) api.length.invoke(path);
            if (steps < 1 || steps > 256) { stop(); return; }
            Location previous = mob.getLocation();
            for (int i = 0; i < steps; i++) {
                Object point = api.node.invoke(path, i);
                Location next = new Location(mob.getWorld(), api.x.getInt(point) + .5,
                        api.y.getInt(point), api.z.getInt(point) + .5);
                if (!AirMovementRoute.permitted(cast, previous, next.toVector().subtract(previous.toVector()))
                        || !CastChecks.permitted(cast, next) || !cast.owns(mob)) {
                    stop();
                    return;
                }
                previous = next;
            }
            if (cast.owns(mob) && mob.getTarget() == null && mob.getWorld() == destination.getWorld()
                    && CastChecks.active(cast)) api.move.invoke(navigation, path, 1.0);
        } catch (ReflectiveOperationException failure) {
            stop();
        }
    }

    void stop() {
        try {
            api.stop.invoke(navigation);
        } catch (ReflectiveOperationException failure) {
            ProjectSevenHavens.log.warning("Could not stop a companion's navigation.");
        }
    }
}
