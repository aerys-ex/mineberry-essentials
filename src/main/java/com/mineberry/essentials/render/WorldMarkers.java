package com.mineberry.essentials.render;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hook for drawing in-world markers (waypoints). On Minecraft 26.x this is driven by
 * LevelRenderEvents.BEFORE_GIZMOS; on 1.21.11 there is no such Fabric event, so a small
 * LevelRenderer mixin calls this right after the per-frame gizmo collector is installed.
 */
public final class WorldMarkers {

    private static final List<Runnable> HOOKS = new CopyOnWriteArrayList<>();

    private WorldMarkers() {}

    public static void register(Runnable hook) {
        HOOKS.add(hook);
    }

    /** Called once per frame by the LevelRenderer mixin, inside the gizmo collection scope. */
    public static void renderAll() {
        for (Runnable hook : HOOKS) {
            try {
                hook.run();
            } catch (Throwable ignored) {
                // one broken marker must never break the frame
            }
        }
    }
}
