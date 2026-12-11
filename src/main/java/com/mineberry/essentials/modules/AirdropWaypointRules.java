package com.mineberry.essentials.modules;

import java.util.Objects;

/** Immutable airdrop waypoint destinations and the kind/dimension rules used when replacing or finding them. */
public final class AirdropWaypointRules {

    public static final String PREFIX = "Airdrop";

    /** A fully resolved insertion: no later waypoint code needs to reread the mutable airdrop response state. */
    public record Target(String name, int x, int y, int z, String dimension) {}

    private AirdropWaypointRules() {}

    /** Ordinary airdrops are Overworld locations even when the player asks from another dimension. */
    public static Target normal(int x, int y, int z, String level) {
        return new Target(PREFIX + levelSuffix(level), x, y, z, CoordConvert.Dim.OVERWORLD.id);
    }

    /** Converted airdrops retain the conversion's target dimension. */
    public static Target converted(CoordConvert.Result result, int y, String level) {
        CoordConvert.Dim to = result.to();
        return new Target(PREFIX + " " + to.label + levelSuffix(level), result.toX(), y, result.toZ(), to.id);
    }

    private static String levelSuffix(String level) {
        return level == null || level.isEmpty() ? "" : " (" + level + ")";
    }

    /** Only an ordinary airdrop, never "Airdrop Nether ..." or "Airdrop Overworld ...". */
    public static boolean isNormal(String name) {
        if (name == null) return false;
        return name.equals(PREFIX) || name.startsWith(PREFIX + " (");
    }

    /** Only the requested converted kind; the dimension is checked separately by {@link #removesConverted}. */
    public static boolean isConverted(String name, CoordConvert.Dim kind) {
        if (name == null || kind == null) return false;
        String base = PREFIX + " " + kind.label;
        return name.equals(base) || name.startsWith(base + " (");
    }

    /** Replacement of a normal airdrop leaves every converted waypoint alone. */
    public static boolean removesNormal(String name) {
        return isNormal(name);
    }

    /** Replacement of a converted airdrop is scoped to both its converted kind and dimension. */
    public static boolean removesConverted(String name, String dimension, CoordConvert.Dim kind) {
        return isConverted(name, kind) && Objects.equals(dimension, kind == null ? null : kind.id);
    }

    /** Same-location checks for ordinary airdrops include both waypoint kind and dimension. */
    public static boolean sameNormalAt(String name, String dimension, int wx, int wy, int wz,
                                       int x, int y, int z) {
        return isNormal(name) && Objects.equals(dimension, CoordConvert.Dim.OVERWORLD.id)
                && wx == x && wy == y && wz == z;
    }
}
