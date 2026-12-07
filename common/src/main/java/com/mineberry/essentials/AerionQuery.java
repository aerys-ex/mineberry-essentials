package com.mineberry.essentials.modules;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Questions about the game right now that Aerion can answer from what the mod knows: "where am I", "how far is home",
 * "which way is the airdrop", "nearest waypoint", "what's my fps". No Minecraft code in it, so it can be tested on its own;
 * AerionActions reads the game and fills in the answer.
 *
 * A question about a place Aerion has no waypoint for ("where is the shop") is NOT taken here: AerionActions hands it
 * back so the normal guide can answer it.
 */
public final class AerionQuery {

    public enum Kind {
        WHERE_AM_I, NEAREST, DISTANCE, FPS,
        /** "what's my ping" */
        PING,
        /** "is my game lagging": FPS and ping together, with a verdict. */
        PERFORMANCE,
        /** "is the compass on": {@code target} is the module or HUD element. */
        STATE,
        /** "what version are you", "which version of the mod do I have" */
        MOD_VERSION,
        /** "is there a new version", "am I up to date", "check for updates" */
        MOD_UPDATE
    }

    /** {@code target} is what the player named for DISTANCE (a waypoint) or STATE (a module), empty otherwise. */
    public record Query(Kind kind, String target) {}

    private static final Set<String> NOT_A_QUESTION = Set.of("remove", "delete", "clear", "erase", "hide", "toggle", "turn", "switch",
            "disable", "enable", "convert", "add", "set", "save");
    private static final Set<String> WAYPOINT_WORDS = Set.of("waypoint", "waypoints", "wp", "marker", "markers");
    private static final Set<String> PLACE_WORDS = Set.of("coords", "coord", "coordinates", "position", "location", "xyz", "pos");
    private static final Set<String> STOP = Set.of("how", "far", "is", "are", "to", "the", "a", "my", "me", "from", "away", "of", "i", "get",
            "do", "way", "which", "direction", "distance", "where", "navigate", "go", "can", "you", "tell", "show", "please", "aerion",
            "waypoint", "waypoints", "wp", "marker", "whats", "what", "currently", "right", "now", "at", "in", "and", "us", "find", "give", "am", "pls");

    private AerionQuery() {}

    public static Optional<Query> parse(String message) {
        if (message == null || message.chars().anyMatch(Character::isDigit)) return Optional.empty();
        List<String> t = AerionIntents.tokens(message);
        if (t.isEmpty() || t.size() > 12 || t.stream().anyMatch(NOT_A_QUESTION::contains)) return Optional.empty();
        boolean asks = t.contains("what") || t.contains("whats") || t.contains("where") || t.contains("how") || t.contains("which")
                || t.contains("show") || t.contains("tell") || t.contains("give");

        if (t.contains("fps") && (asks || t.contains("my") || t.contains("current"))) return Optional.of(new Query(Kind.FPS, ""));

        // "is my game lagging", "why is my game laggy", "am i lagging": the game, not the server (that is /gc)
        boolean lagWord = t.contains("lagging") || t.contains("laggy") || t.contains("lag") || t.contains("stuttering") || t.contains("choppy")
                || t.contains("stuttery") || t.contains("freezing");
        if (lagWord && (t.contains("my") || t.contains("game") || t.contains("client") || t.contains("minecraft") || (t.contains("am") && t.contains("i")))
                && !t.contains("server") && !t.contains("srv")) {
            return Optional.of(new Query(Kind.PERFORMANCE, ""));
        }
        // "what's my ping", "how high is my latency"
        if ((t.contains("ping") || t.contains("latency")) && (t.contains("my") || t.contains("current") || t.contains("currently"))
                && (asks || t.contains("is") || t.contains("are"))
                && Set.of("showing", "enabled", "visible", "on", "off", "hidden", "disabled").stream().noneMatch(t::contains)) {
            return Optional.of(new Query(Kind.PING, ""));
        }
        // "which dimension am i in", "what world am i in"
        if ((t.contains("dimension") || t.contains("realm")) && ((t.contains("am") && t.contains("i")) || t.contains("my") || t.contains("current"))) {
            return Optional.of(new Query(Kind.WHERE_AM_I, ""));
        }
        Optional<Query> mod = modQuery(t);
        if (mod.isPresent()) return mod;
        // "is the compass on", "is safe logout enabled", "is my ping showing"
        Set<String> states = Set.of("on", "off", "enabled", "disabled", "active", "working", "showing", "visible", "hidden", "running", "activated", "enable");
        if ((t.get(0).equals("is") || t.get(0).equals("are") || t.get(0).equals("whether")) && t.size() >= 3 && states.contains(t.get(t.size() - 1))) {
            StringBuilder name = new StringBuilder();
            for (int i = 1; i < t.size() - 1; i++) {
                String w = t.get(i);
                if (STOP.contains(w) || w.equals("currently") || w.equals("still") || w.equals("really")) continue;
                if (name.length() > 0) name.append(' ');
                name.append(w);
            }
            if (name.length() > 0) return Optional.of(new Query(Kind.STATE, name.toString()));
        }

        if (t.contains("where") && t.contains("am") && t.contains("i")) return Optional.of(new Query(Kind.WHERE_AM_I, ""));
        if ((t.contains("my") || t.contains("current") || t.contains("whats") || t.contains("what")) && t.stream().anyMatch(PLACE_WORDS::contains)
                && t.stream().noneMatch(WAYPOINT_WORDS::contains)) {
            return Optional.of(new Query(Kind.WHERE_AM_I, ""));
        }

        if ((t.contains("nearest") || t.contains("closest")) && t.stream().anyMatch(WAYPOINT_WORDS::contains)) {
            return Optional.of(new Query(Kind.NEAREST, ""));
        }

        boolean trigger = (t.contains("how") && t.contains("far")) || t.contains("distance") || (t.contains("where") && t.contains("is"))
                || (t.contains("which") && t.contains("way")) || t.contains("direction") || (t.contains("get") && t.contains("to"))
                || t.contains("navigate");
        if (!trigger) return Optional.empty();
        StringBuilder target = new StringBuilder();
        for (String w : t) {
            if (STOP.contains(w)) continue;
            if (target.length() > 0) target.append(' ');
            target.append(w);
        }
        return target.length() == 0 ? Optional.empty() : Optional.of(new Query(Kind.DISTANCE, target.toString()));
    }

    private static final Set<String> MOD_WORDS = Set.of("mod", "mods", "mineberry", "essentials", "aerion", "you", "ur", "your", "yours", "this");
    private static final Set<String> NOT_THE_MOD = Set.of("minecraft", "mc", "server", "srv", "java", "fabric", "forge", "windows", "api", "plugin",
            "plugins", "should", "supported", "support", "rank", "ranks", "store", "shop", "crate", "season", "wipe", "map", "game");
    private static final Set<String> HAVE_WORDS = Set.of("have", "installed", "using", "running", "on", "my");
    private static final Set<String> UPDATE_WORDS = Set.of("update", "updates", "updated", "outdated", "upgrade", "newer", "newest", "latest", "new");

    /** Questions about the mod itself: which version is installed, and whether a newer one is out. */
    private static Optional<Query> modQuery(List<String> t) {
        boolean version = t.contains("version") || t.contains("ver") || t.contains("versions");
        boolean upToDate = t.contains("up") && t.contains("date");
        boolean updateWord = t.stream().anyMatch(UPDATE_WORDS::contains) || upToDate;
        boolean aboutMod = t.stream().anyMatch(MOD_WORDS::contains);
        boolean other = t.stream().anyMatch(NOT_THE_MOD::contains) && !t.contains("mod") && !t.contains("mineberry") && !t.contains("essentials");
        if (other || !(version || updateWord)) return Optional.empty();
        boolean haveWord = t.stream().anyMatch(HAVE_WORDS::contains);
        boolean thereIs = t.contains("there") || t.contains("any") || t.contains("out") || t.contains("available") || t.contains("check") || t.contains("released");
        boolean question = t.contains("is") || t.contains("am") || t.contains("are") || t.contains("any") || t.contains("check") || t.contains("do");
        // "is there a new version", "is a new version out", "am i up to date", "check for updates", "is mineberry outdated"
        boolean strong = upToDate || t.contains("update") || t.contains("updates") || t.contains("updated") || t.contains("outdated") || t.contains("upgrade");
        boolean wants = (version && updateWord) || (strong && (aboutMod || thereIs || upToDate || t.contains("outdated")));
        if (wants && (question || t.contains("latest") || t.contains("newest"))) return Optional.of(new Query(Kind.MOD_UPDATE, ""));
        // "what version are you", "which version of the mod do i have", "what version am i on"
        if (version && (aboutMod || haveWord || t.contains("am") && t.contains("i"))) return Optional.of(new Query(Kind.MOD_VERSION, ""));
        return Optional.empty();
    }

    /** "You're getting 144 FPS with 38 ms ping, so it should feel smooth." {@code ping} is null when it is not known. */
    public static String performance(int fps, Integer ping) {
        boolean lowFps = fps < 30, midFps = fps < 60;
        boolean highPing = ping != null && ping > 200, midPing = ping != null && ping > 100;
        StringBuilder sb = new StringBuilder("You're getting ").append(fps).append(" FPS");
        if (ping != null) sb.append(" with ").append(ping).append(" ms ping");
        sb.append(". ");
        if (lowFps && highPing) sb.append("Both are bad: the low FPS is your computer and the high ping is your connection.");
        else if (lowFps) sb.append("That FPS is low, so the lag is on your side. Lowering the render distance usually helps.");
        else if (highPing) sb.append("Your FPS is fine, but that ping is high, so the lag is your connection to the server.");
        else if (midFps || midPing) sb.append("Playable, but not great" + (midPing && !midFps ? ": the ping is a bit high." : "."));
        else sb.append("That is smooth, so any lag you see is probably the server. Ask me for the server stats.");
        return sb.toString();
    }

    /** The compass direction of an offset in the world: -Z is north, +X is east. */
    public static String compass(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));   // 0 = north, 90 = east
        angle = (angle % 360 + 360) % 360;
        String[] names = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        return names[(int) Math.round(angle / 45.0) % 8];
    }

    /** Where an offset is compared with the way the player looks (Minecraft yaw: 0 = south, 90 = west). */
    public static String relative(double yaw, double dx, double dz) {
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = ((target - yaw) % 360 + 540) % 360 - 180;   // [-180, 180), positive = to the right
        double a = Math.abs(rel);
        String side = rel > 0 ? "right" : "left";
        if (a < 22.5) return "straight ahead";
        if (a < 67.5) return "ahead to your " + side;
        if (a < 112.5) return "to your " + side;
        if (a < 157.5) return "behind you to the " + side;
        return "behind you";
    }
}
