package com.mineberry.essentials;

/**
 * Stacks the fixed status boxes on the right edge (clan badge, Tournament Mode, ...) one under the other,
 * below the HUD boxes that live in the top-right corner, so nothing is drawn on top of anything else.
 * ClientHud calls begin() first every frame (it draws before the other HUD elements); each box then asks take() for its y.
 */
public final class StatusStack {

    private static final int GAP = 5;

    /** First free y below the top-right HUD column, and below the top-left one (used by the abuse alert). */
    public static int rightTop = 6, leftTop = 6;
    private static int cursor = -1;
    /** The frame (its graphics object) the stack was last reset for, so a frame that never reached begin() still starts clean. */
    private static Object frame;

    private StatusStack() {}

    static void begin(Object g, int edge) {
        frame = g;
        rightTop = edge;
        leftTop = edge;
        cursor = -1;
    }

    /** Reserves a box of the given height in the right-hand stack and returns the y it should be drawn at. */
    public static int take(Object g, int height) {
        if (g != frame) {   // first box of a new frame, even if ClientHud did not run first (other clients can skip or reorder it)
            frame = g;
            cursor = -1;
        }
        return take(height);
    }

    /** Reserves a box in the right-hand stack. A box that would run off the lower part of the screen goes back to the top instead of drifting away. */
    public static int take(int height) {
        int y = cursor < 0 ? rightTop : cursor;
        int sh = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        if (y + height > sh / 2) y = Math.min(rightTop, Math.max(0, sh / 2 - height));
        cursor = y + height + GAP;
        return y;
    }
}
