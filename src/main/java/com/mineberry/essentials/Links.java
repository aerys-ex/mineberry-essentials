package com.mineberry.essentials;

import java.awt.Desktop;
import java.net.URI;

/** Opens a link in the system browser. Minecraft 26.3 removed {@code Util.getPlatform().openUri}. */
public final class Links {
    private Links() {
    }

    public static void open(String url) {
        if (url == null || url.isBlank()) return;
        Thread t = new Thread(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI.create(url));
                    return;
                }
            } catch (Throwable ignored) {
                // fall through to the platform command
            }
            try {
                String os = System.getProperty("os.name", "").toLowerCase();
                ProcessBuilder pb;
                if (os.contains("win")) {
                    pb = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url);
                } else if (os.contains("mac")) {
                    pb = new ProcessBuilder("open", url);
                } else {
                    pb = new ProcessBuilder("xdg-open", url);
                }
                pb.start();
            } catch (Throwable ignored) {
                // nothing else we can do
            }
        }, "mineberry-open-link");
        t.setDaemon(true);
        t.start();
    }
}
