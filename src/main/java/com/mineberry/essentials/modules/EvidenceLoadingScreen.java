package com.mineberry.essentials.modules;

import java.util.Locale;

/** Loading-screen name matching kept independent of Minecraft for focused coverage. */
final class EvidenceLoadingScreen {
    private static final String[] MARKERS = {"loading", "receiving", "progress", "connect", "download", "reconfig"};

    private EvidenceLoadingScreen() {}

    static boolean matches(Class<?> screen) {
        if (screen == null) return false;
        return matches(screen.getSimpleName()) || matches(screen.getName());
    }

    private static boolean matches(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String marker : MARKERS) {
            if (lower.contains(marker)) return true;
        }
        return false;
    }
}
