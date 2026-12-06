package com.mineberry.essentials.modules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Aerion checks your installed mods and resource packs against MineBerry's rules: "check my mods", "are any of my
 * resource packs not allowed", "scan my mods for hacks". The rule it uses is the one in the MineBerry guide:
 * no hack clients, no cheat texture packs (X-Ray), no auto clickers, no macro scripts, no automation like Baritone.
 *
 * It only goes by the NAMES of mods and packs, so a hack client with a changed name gets past it, and a harmless mod
 * with an unlucky name can be flagged. Things the published rules do not name (freecam, minimaps) are "ask staff",
 * not "banned".
 * No Minecraft code in it, so it can be tested on its own; AerionActions reads the real mod and pack lists and calls it.
 */
public final class ModCheck {

    public enum Verdict { BANNED, ASK_STAFF }

    /** One thing that was flagged. {@code what} is how the player knows it, {@code why} the short reason. */
    public record Finding(String what, String why, Verdict verdict) {}

    /** The rule in one line, for the start of the answer. */
    public static final String RULE = "no hack clients, cheat texture packs (X-Ray), auto clickers, macro scripts or automation like Baritone";

    /** {@code fairOk}: the Fair Play edition of it is allowed (Freecam, Xaero's Minimap), only the normal one is flagged. */
    private record Rule(String why, Verdict verdict, Set<String> ids, List<String> words, boolean fairOk) {
        Rule(String why, Verdict verdict, Set<String> ids, List<String> words) { this(why, verdict, ids, words, false); }
    }

    /** Mods: the id has to match exactly (short or common names) or the name / id has to contain one of the words. */
    private static final List<Rule> MOD_RULES = List.of(
            new Rule("hack client", Verdict.BANNED,
                    Set.of("meteor-client", "wurst", "impact", "future", "sigma", "aristois", "rusherhack", "liquidbounce", "bleachhack",
                            "thunderhack", "kamiblue", "salhack", "huzuni", "inertia", "phobos", "konas", "novoline", "vape", "wolfram"),
                    List.of("wurst", "meteorclient", "meteor-client", "liquidbounce", "rusherhack", "bleachhack", "thunderhack", "kamiblue",
                            "aristois", "huzuni", "killaura", "hackclient", "hack client", "cheatclient", "cheat client", "wallhack", "aimbot", "triggerbot")),
            new Rule("X-Ray mod", Verdict.BANNED, Set.of("xray", "advanced-xray", "advancedxray", "xray-ultimate"),
                    List.of("xray", "x-ray", "x ray", "oreesp", "ore esp", "orefinder", "ore finder")),
            new Rule("auto clicker", Verdict.BANNED, Set.of("autoclicker", "auto-clicker"),
                    List.of("autoclick", "auto click", "auto-click", "clickbot", "click bot")),
            new Rule("macro", Verdict.BANNED, Set.of("keybind-macro", "macromod", "macro-mod"),
                    List.of("macromod", "macro mod", "keybindmacro", "keybind macro", "command macro", "commandmacro")),
            // Freecam and minimaps are not named in the published rules (section 4), so they are "ask staff", not
            // "banned". Baritone is listed under the automation punishment, so that one stays a ban.
            new Rule("not named in my guide, ask staff", Verdict.ASK_STAFF, Set.of("freecam"),
                    List.of("freecam", "free cam"), true),
            new Rule("automation (ban 30d)", Verdict.BANNED, Set.of("baritone"), List.of("baritone")),
            new Rule("not named in my guide, ask staff", Verdict.ASK_STAFF, Set.of("xaerominimap"),
                    List.of("xaerominimap", "xaero's minimap", "xaeros minimap", "xaero minimap"), true),
            new Rule("not in my guide", Verdict.ASK_STAFF, Set.of("litematica", "tweakeroo"), List.of()));

    /** Resource packs are matched on their name only. */
    private static final List<Rule> PACK_RULES = List.of(
            new Rule("X-Ray pack", Verdict.BANNED, Set.of(),
                    List.of("xray", "x-ray", "x ray", "see through", "see-through", "wallhack", "ore esp", "ore finder", "orefinder", "transparent stone", "transparent ores")));

    private static final Set<String> SUBJECT = Set.of("mod", "mods", "modlist", "resourcepack", "resourcepacks", "resource", "texturepack", "texturepacks",
            "texture", "textures", "pack", "packs", "client", "clients", "addons", "extensions");
    private static final Set<String> CHECK_VERBS = Set.of("check", "scan", "audit", "verify", "inspect", "review", "test", "detect", "look", "validate", "analyze", "analyse");
    private static final Set<String> RULE_WORDS = Set.of("allowed", "banned", "illegal", "legal", "legit", "forbidden", "permitted", "cheat", "cheats", "cheating", "hack",
            "hacks", "hacked", "hacking", "xray", "rule", "rules", "ban", "bannable", "risky", "safe", "trouble", "wrong", "ok", "okay", "fine", "disallowed", "unallowed", "against");
    private static final Set<String> MINE = Set.of("my", "mine", "installed", "using", "have", "got", "own", "current");

    /** How a real question starts. Without one, a statement like "my mods are fine" must not run a scan. */
    private static final Set<String> QUESTION_START = Set.of("are", "is", "am", "was", "were", "do", "does", "did",
            "any", "which", "what", "whats", "who", "can", "could", "should", "would", "will");

    private ModCheck() {}

    /**
     * True when the message asks Aerion to look at the player's own mods or packs for anything not allowed. Generic questions
     * ("are mods allowed?", "how do I install mods") are not: those are for the guide.
     */
    public static boolean asks(String message) {
        if (message == null) return false;
        List<String> t = AerionIntents.tokens(message.replaceAll("(?i)resource\\s?-?packs?", "resourcepack").replaceAll("(?i)texture\\s?-?packs?", "texturepack")
                .replaceAll("(?i)x\\s?-\\s?ray", "xray"));
        if (t.isEmpty() || t.size() > 30) return false;
        boolean subject = t.stream().anyMatch(SUBJECT::contains);
        if (!subject) return false;
        boolean verb = t.stream().anyMatch(CHECK_VERBS::contains);
        boolean mine = t.stream().anyMatch(MINE::contains);
        boolean rule = t.stream().anyMatch(RULE_WORDS::contains);
        if (t.contains("how") && !verb) return false;   // "how do I install mods"
        if (verb && (mine || rule)) return true;        // "check my mods", "scan for hacks in my mods"
        // Without a verb, only a question can ask: "are any of my mods not allowed". A statement such as
        // "my mods are fine" or "i think mods are fine" is not a request to scan.
        return mine && rule && QUESTION_START.contains(t.get(0));
    }

    /** What is wrong with a mod, or empty when nothing is. id is the mod id, name its display name. */
    public static Optional<Finding> checkMod(String id, String name) {
        return check(MOD_RULES, id, name);
    }

    /** What is wrong with a resource pack, or empty. packName is its id or title ("file/XRay Ultimate.zip"). */
    public static Optional<Finding> checkPack(String packName) {
        return check(PACK_RULES, "", packName);
    }

    private static Optional<Finding> check(List<Rule> rules, String id, String name) {
        String i = norm(id), n = norm(name);
        String label = name == null || name.isBlank() ? id : name;
        for (Rule r : rules) {
            boolean hit = !i.isEmpty() && r.ids().contains(i);
            for (String w : r.words()) {
                if (hit) break;
                if (n.contains(w) || (!i.isEmpty() && i.contains(w))) hit = true;
            }
            if (hit && r.fairOk() && (i.contains("fair") || n.contains("fair"))) continue;   // "Fair Play Freecam", "Xaero's Minimap - Fair Play Edition"
            if (hit) return Optional.of(new Finding(label, r.why(), r.verdict()));
        }
        return Optional.empty();
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).strip().replace('_', '-');
    }

    /** Aerion's answer in plain words. counts are how many mods and packs were looked at. */
    public static String report(int mods, int packs, List<Finding> found) {
        StringBuilder sb = new StringBuilder("I looked at ").append(mods).append(" mod").append(mods == 1 ? "" : "s").append(" and ")
                .append(packs).append(" resource pack").append(packs == 1 ? "" : "s").append(" for the MineBerry rules (").append(RULE).append(").");
        List<String> banned = new ArrayList<>(), ask = new ArrayList<>();
        for (Finding f : found) (f.verdict() == Verdict.BANNED ? banned : ask).add(f.what() + " (" + f.why() + ")");
        if (!banned.isEmpty()) sb.append("\nNot allowed: ").append(String.join(", ", banned)).append(". Remove ").append(banned.size() == 1 ? "it" : "them").append(" before you join.");
        if (!ask.isEmpty()) sb.append("\nAsk staff first: ").append(String.join(", ", ask)).append(". My guide has no rule on ").append(ask.size() == 1 ? "it" : "them")
                .append(", so staff on the Discord have the last word.");
        if (found.isEmpty()) sb.append("\nNothing I know of is against the rules.");
        sb.append("\nI only go by names, so a renamed hack can slip past me. When in doubt, ask staff.");
        return sb.toString();
    }
}
