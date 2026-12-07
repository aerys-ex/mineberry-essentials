package com.mineberry.essentials;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Aerion's HUD alerts: a small card at the top centre of the screen for things that matter ("update available",
 * "you reached your waypoint"). Up to three show at once, newest on top, and each fades out by itself.
 *
 * Anything in the mod can call {@link #push}. It does nothing while the Aerion Alerts module is switched off
 * (Control Center, or just tell Aerion "turn off alerts").
 */
public final class AerionNotifier {

    public enum Level {
        INFO(0xFFE65B93, "Aerion", "i"), WARN(0xFFFF9B3D, "Aerion  -  heads up", "!"), ALERT(0xFFFF5566, "Aerion  -  important", "!");

        final int accent;
        final String title, glyph;

        Level(int accent, String title, String glyph) {
            this.accent = accent;
            this.title = title;
            this.glyph = glyph;
        }
    }

    /** The module id (see AerionAlertsModule). */
    public static final String MODULE_ID = "aerion_alerts";

    private static final int MAX_SHOWN = 3, MAX_QUEUED = 8, WRAP_W = 240, MAX_LINES = 4, MIN_W = 150, ICON = 11;
    private static final long SHOW_MS = 7_000, SHOW_ALERT_MS = 14_000, FADE_MS = 600, ENTER_MS = 380, DUPLICATE_MS = 20_000;

    private static final class Note {
        final Level level;
        final String text;
        final long born = Clock.ms();
        long shownAt;   // set when it is first drawn, so a note raised in a menu is not used up before you see it
        float curY = Float.NaN;   // where the card is drawn now; it glides to its place in the stack when one above goes away

        Note(Level level, String text) {
            this.level = level;
            this.text = text;
        }

        long duration() { return level == Level.ALERT ? SHOW_ALERT_MS : SHOW_MS; }
    }

    private static final List<Note> NOTES = new ArrayList<>();
    private static long lastFrame;

    private AerionNotifier() {}

    public static void init() {
        HudElementRegistry.addLast(MineBerryEssentials.id("aerion_alerts"), (g, delta) -> draw(g));
    }

    /** True while alerts are switched on (and the Terms were accepted). */
    public static boolean enabled() {
        return Terms.accepted() && Config.isEnabled(MODULE_ID);
    }

    /** Shows an alert. Safe to call from any thread. The same text twice within 20 seconds shows once. */
    public static void push(Level level, String text) {
        if (text == null || text.isBlank() || !enabled()) return;
        long now = Clock.ms();
        synchronized (NOTES) {
            for (Note n : NOTES) if (n.text.equals(text) && now - n.born < DUPLICATE_MS) return;
            NOTES.add(0, new Note(level, text.strip()));
            while (NOTES.size() > MAX_QUEUED) NOTES.remove(NOTES.size() - 1);
        }
    }

    public static void info(String text) { push(Level.INFO, text); }

    public static void warn(String text) { push(Level.WARN, text); }

    public static void alert(String text) { push(Level.ALERT, text); }

    private static void draw(GuiGraphics g) {
        if (!enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        long now = Clock.ms();
        var font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();

        List<Note> visible = new ArrayList<>();
        synchronized (NOTES) {
            NOTES.removeIf(n -> n.shownAt != 0 && now - n.shownAt > n.duration());
            for (Note n : NOTES) {
                if (visible.size() >= MAX_SHOWN) break;
                if (n.shownAt == 0) n.shownAt = now;
                visible.add(n);
            }
        }

        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float glide = 1f - (float) Math.exp(-dt * 14f);   // the same speed at any frame rate

        int target = 10;
        for (Note n : visible) {
            List<String> lines = AerionTalk.wrap(font, n.text, WRAP_W);
            if (lines.size() > MAX_LINES) {
                lines = new ArrayList<>(lines.subList(0, MAX_LINES));
                lines.set(MAX_LINES - 1, trimTo(font, lines.get(MAX_LINES - 1), WRAP_W) + "...");
            }
            int textW = font.width(n.level.title) + ICON + 6;
            for (String s : lines) textW = Math.max(textW, font.width(s));
            int w = Math.max(MIN_W, textW + 26), h = 24 + lines.size() * 10 + 8;
            int x = (screenW - w) / 2;

            long age = now - n.shownAt, left = n.duration() - age;
            float in = Math.min(1f, age / (float) ENTER_MS);
            float ease = 1f - (1f - in) * (1f - in) * (1f - in);   // slides down and settles
            float out = left < FADE_MS ? Math.max(0.05f, left / (float) FADE_MS) : 1f;
            float a = Math.min(ease, out);

            if (Float.isNaN(n.curY)) n.curY = target;
            else n.curY += (target - n.curY) * glide;
            int y = Math.round(n.curY - (1f - ease) * (h * 0.7f) - (1f - out) * 6f);

            if (!Ui.toast(g, x, y, w, h, n.level.accent, a)) {
                g.fill(x - 1, y - 1, x + w + 1, y + h + 1, fade(0x66000000, a));
                g.fill(x, y, x + w, y + h, fade(0xE0241024, a));
                g.fill(x, y, x + 4, y + h, fade(n.level.accent, a));
            }

            // badge with the level's symbol, then the title in the accent colour
            int bx = x + 11, by = y + 6;
            g.fill(bx, by, bx + ICON, by + ICON, fade(n.level.accent, a * 0.30f));
            g.fill(bx + 1, by + 1, bx + ICON - 1, by + ICON - 1, fade(n.level.accent, a * 0.85f));
            g.drawString(font, n.level.glyph, bx + (ICON - font.width(n.level.glyph)) / 2 + 1, by + 2, fade(0xFFFFFFFF, a), false);
            g.drawString(font, n.level.title, bx + ICON + 6, y + 8, fade(lighten(n.level.accent), a), true);

            int ty = y + 22;
            for (String s : lines) { g.drawString(font, s, x + 12, ty, fade(0xFFF4F4F8, a), false); ty += 10; }

            // time left: a thin bar that runs down, so you can tell how long it stays
            int barX = x + 12, barW = w - 24, barY = y + h - 5;
            float frac = Math.max(0f, Math.min(1f, left / (float) n.duration()));
            g.fill(barX, barY, barX + barW, barY + 2, fade(0x33FFFFFF, a));
            g.fill(barX, barY, barX + Math.round(barW * frac), barY + 2, fade(n.level.accent, a));

            target += h + 5;
        }
    }

    /** The accent a little lighter, for text on a dark card. */
    private static int lighten(int argb) {
        int r = (argb >> 16) & 255, gr = (argb >> 8) & 255, b = argb & 255;
        r += (255 - r) / 3; gr += (255 - gr) / 3; b += (255 - b) / 3;
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    /** The text cut so it fits in w pixels with room for an ellipsis. */
    private static String trimTo(net.minecraft.client.gui.Font font, String text, int w) {
        String t = text;
        while (t.length() > 1 && font.width(t + "...") > w) t = t.substring(0, t.length() - 1);
        return t.stripTrailing();
    }

    /** The colour with its alpha multiplied by a (0..1). */
    private static int fade(int argb, float a) {
        int alpha = Math.round(((argb >>> 24) & 255) * a);
        return (alpha << 24) | (argb & 0xFFFFFF);
    }
}
