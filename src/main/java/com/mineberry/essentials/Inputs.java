package com.mineberry.essentials;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * Physical input polling.
 *
 * <p>Minecraft 26.3 no longer exposes LWJGL's GLFW bindings to mods (it uses SDL internally),
 * so key and mouse state has to be read through Minecraft's own handlers instead.
 */
public final class Inputs {
    private Inputs() {
    }

    /** The key that {@link com.mojang.blaze3d.platform.InputConstants} uses for "no key". */
    public static final int NO_KEY = -1;

    public static boolean keyDown(int key) {
        return key != NO_KEY && InputConstants.isKeyDown(key);
    }

    public static boolean mouseDown(int button) {
        var mouse = Minecraft.getInstance().mouseHandler;
        return switch (button) {
            case 0 -> mouse.isLeftPressed();
            case 1 -> mouse.isRightPressed();
            case 2 -> mouse.isMiddlePressed();
            default -> false;
        };
    }
}
