package com.mineberry.essentials;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.net.URI;

/**
 * A "Join our Discord" card on the title screen and the pause menu, in the bottom-left corner. It looks like the card
 * FastClient shows in its bottom-right: a dark panel, the Discord logo on top, "JOIN OUR DISCORD / CLICK HERE" under it.
 * Bottom-left on purpose: launchers like FastClient put their own Discord card in the bottom-right, and the two must not overlap.
 * It sits well above the version text ("Minecraft 26.2 ...") that vanilla draws in the very corner.
 * Turn it off with "showDiscordButton": false in the config. Hidden until the Terms are accepted.
 */
public final class DiscordButton {

    /** The Discord invite (the same one as in fabric.mod.json). */
    public static final String INVITE = "https://discord.com/invite/ApRvuNsX3j";

    private static final int W = 100, H = 60, MARGIN = 6, LIFT = 24;   // LIFT keeps the whole card above the version text in the corner

    private static final int BLURPLE = 0xFF5865F2, BLUE_TEXT = 0xFF5B7BFF, WHITE = 0xFFFFFFFF;

    /** The Discord "Clyde" logo, 20 x 15 ('#' = pixel; the two eyes and the mouth are the holes). */
    private static final String[] LOGO = {
            "....####....####....",
            "..#######..#######..",
            ".##################.",
            ".##################.",
            "####################",
            "###..####..####..###",
            "###..####..####..###",
            "####################",
            "####################",
            ".##################.",
            ".##################.",
            "..####..####..####..",
            "...##....##....##...",
            "....#...........#...",
            "...................."};

    private DiscordButton() {}

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof TitleScreen) && !(screen instanceof PauseScreen)) return;
            if (!Config.showDiscordButton() || !Terms.accepted()) return;
            Screens.getWidgets(screen).add(new Card(MARGIN, height - LIFT - H, W, H));
        });
    }

    /** The clickable card: a vanilla Button (so clicks, hover and focus just work) that paints itself as the card. */
    private static final class Card extends Button {

        Card(int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal("Join our Discord"),
                    b -> net.minecraft.util.Util.getPlatform().openUri(URI.create(INVITE)), DEFAULT_NARRATION);
        }

        // NOTE: the one method that depends on the 26.2 widget render API (like the blit line in ScreenshotScreen).
        // If the compiler complains, rename it to this version's widget draw method; the body stays the same.
        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hover = this.isHoveredOrFocused();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            Font font = Minecraft.getInstance().font;

            // panel: dark fill, 1px border (blurple when hovered), corners cut like the rest of the mod's boxes
            int border = hover ? BLURPLE : 0xFF3A3D4A;
            Ui.fill(g, x + 1, y, x + w - 1, y + h, border);
            Ui.fill(g, x, y + 1, x + w, y + h - 1, border);
            int fill = hover ? 0xE61E2030 : 0xE6111320;
            Ui.fill(g, x + 2, y + 1, x + w - 2, y + h - 1, fill);
            Ui.fill(g, x + 1, y + 2, x + w - 1, y + h - 2, fill);

            // logo, centred near the top (2px per logo pixel would be 40 wide: 1 logo pixel = 2 gui pixels)
            int s = 2, lw = LOGO[0].length() * s, lh = 14 * s;
            int lx = x + (w - lw) / 2, ly = y + 5;
            for (int r = 0; r < LOGO.length; r++) {
                String row = LOGO[r];
                for (int c = 0; c < row.length(); ) {
                    if (row.charAt(c) != '#') { c++; continue; }
                    int start = c;
                    while (c < row.length() && row.charAt(c) == '#') c++;
                    Ui.fill(g, lx + start * s, ly + r * s, lx + c * s, ly + (r + 1) * s, BLURPLE);
                }
            }

            // text: "JOIN OUR" white + "DISCORD" blue on one line, "CLICK HERE" white below
            String join = "JOIN OUR ", discord = "DISCORD", click = "CLICK HERE";
            int tw = font.width(join) + font.width(discord);
            int tx = x + (w - tw) / 2, ty = ly + lh + 4;
            Ui.txt(g, font, join, tx, ty, WHITE, true);
            Ui.txt(g, font, discord, tx + font.width(join), ty, BLUE_TEXT, true);
            Ui.txt(g, font, click, x + (w - font.width(click)) / 2, ty + 10, hover ? 0xFFFFFFFF : 0xFFD0D3DE, true);
        }
    }
}
