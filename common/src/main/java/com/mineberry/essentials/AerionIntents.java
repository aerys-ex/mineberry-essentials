package com.mineberry.essentials.modules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Works out what you ask Aerion to DO ("turn off compass", "get rid of the clock", "i don't want to see my ping anymore",
 * "remove the airdrop waypoint", "undo") and which module, HUD element or waypoint you mean. No Minecraft code in it, so
 * it can be tested on its own; AerionActions carries it out.
 *
 * <h2>How it reads a message</h2>
 * It does not look for a keyword. It asks four things, in this order:
 * <ol>
 *   <li><b>What kind of sentence is it?</b> A question ("what does undo do"), a how-to ("how do I turn off the compass"),
 *       a polite request ("could you hide the compass") or a plain statement / command. Only requests and statements can
 *       change anything. A how-to about something Aerion can simply do becomes an {@link Kind#OFFER}.</li>
 *   <li><b>What is being asked?</b> A switching verb (turn off, disable, hide, get rid of, stop showing...), a wish
 *       ("i don't want the clock anymore", "i want my ping back"), a short form ("compass off", "no more coords"), or a
 *       complaint ("the compass is annoying", "my fps counter disappeared"). Negation is understood: "don't turn off the
 *       compass" is a {@link Kind#KEEP}, not a switch-off.</li>
 *   <li><b>Which thing?</b> The names of your real modules and HUD elements are looked for anywhere in the sentence, with
 *       typos, plurals and extra words ("fps counter", "the keystrokes display") allowed.</li>
 *   <li><b>How sure is it?</b> See {@link Reading#confidence()}. At or above {@link #SURE} Aerion acts. Between
 *       {@link #MAYBE} and {@link #SURE} he asks "Do you want me to...?" first. Below that it is not for him.</li>
 * </ol>
 *
 * Words that are too general to mean a command on their own ("show", "clear", "kill", "stop") only count when they are
 * next to the name of something Aerion can really switch, so "show me the server ip" and "clear chat" go to the guide.
 */
public final class AerionIntents {

    public enum Kind {
        /** Switch a module or HUD element on / off (on == null means flip it). */
        TOGGLE,
        WAYPOINT_REMOVE,
        WAYPOINT_REMOVE_ALL,
        /** Hide or show one waypoint without deleting it. */
        WAYPOINT_VISIBILITY,
        LIST_WAYPOINTS,
        LIST_MODULES,
        /** Pick the default Aerion (target "mineberry" or "minepeak"). */
        SET_DEFAULT,
        UNDO,
        TEST_ALERT,
        /** The player said not to change something ("don't turn off the compass"). Nothing is done. */
        KEEP,
        /** A how-to question about something Aerion can just do ("how do I turn off the compass?"). Only from {@link #interpret}. */
        OFFER
    }

    /** {@code on} is null when the player did not say (toggle). {@code target} is what they named, may be empty. */
    public record Intent(Kind kind, Boolean on, String target) {}

    /** An intent and how sure Aerion is about it, from 0 to 1. */
    public record Reading(Intent intent, double confidence) {}

    /** Something that can be named: a module, a HUD element or a waypoint. aliases are extra names, separated by commas. */
    public record Item(String id, String name, String aliases) {
        public Item(String id, String name) { this(id, name, ""); }
    }

    /** At or above this Aerion just does it. */
    public static final double SURE = 0.75;
    /** At or above this (and below {@link #SURE}) Aerion asks "do you want me to...?" first. Below it the message is not a command. */
    public static final double MAYBE = 0.45;

    // ---------------------------------------------------------------- words

    /** Little words that are not part of a name. */
    private static final Set<String> FILLER = setOf("please", "pls", "plz", "can", "could", "would", "will", "you", "u", "hey", "hi",
            "yo", "the", "a", "an", "my", "me", "for", "to", "module", "mod", "feature", "option", "thing", "it", "back", "again", "now",
            "just", "mineberry", "also", "and", "that", "this", "one", "of", "on", "off", "up", "down", "i", "im", "id", "ill", "we",
            "your", "our", "anymore", "any", "more", "there", "here", "then", "really", "very", "so", "too", "possibly", "maybe",
            "kindly", "bit", "little", "quickly", "those", "these", "them", "is", "are", "be", "do", "want", "need", "like", "see",
            "have", "get", "let", "from", "in", "at", "with", "out", "away", "right", "all", "completely", "totally", "entirely");
    /** Dropped when comparing names. Not "aerion": it is part of the names "Aerion in Chat" and "Aerion Mini Chat". */
    private static final Set<String> NORM_DROP = setOf("the", "a", "an", "my", "me", "for", "to", "of", "and", "it", "that", "this", "please",
            "counter", "display", "widget", "meter", "indicator", "readout", "box", "element", "overlay", "thing", "feature", "option",
            "setting", "module", "mod", "info", "information", "bar", "panel", "status", "thingy", "stuff");
    /** Said to Aerion before the real sentence, or tacked on after it. */
    private static final Set<String> LEAD = setOf("aerion", "hey", "hi", "hello", "yo", "ok", "okay", "so", "well", "hmm", "hm", "um", "uh",
            "oh", "btw", "listen", "alright", "bro", "mate", "dude", "man", "lol", "and", "then", "pls", "plz", "please", "ah", "ay");
    private static final Set<String> TAIL = setOf("please", "pls", "plz", "thanks", "thx", "thank", "you", "ty", "bro", "mate", "dude",
            "man", "aerion", "lol", "now", "rn", "asap", "tho", "though", "thanks", "okay", "ok", "for", "me");
    /** Where the reason starts: "hide the compass because it is annoying". Everything after it is not part of the request. */
    private static final Set<String> BECAUSE = setOf("because", "since", "cause", "cuz", "coz", "bcs", "bc");
    private static final Set<String> QUESTION_START = setOf("how", "what", "whats", "why", "where", "when", "which", "who", "whose", "is",
            "are", "was", "were", "am", "does", "do", "did", "has", "have", "should", "if", "whether", "isnt", "arent", "doesnt", "will",
            "would", "shall", "whos", "wheres", "hows");
    private static final Set<String> NEGATE = setOf("dont", "not", "never", "no", "nt", "without", "cant", "wont", "shouldnt", "mustnt", "neither");
    private static final Set<String> WAYPOINT_WORDS = setOf("waypoint", "waypoints", "wp", "wps", "marker", "markers", "pin", "pins");
    private static final Set<String> ALERT_WORDS = setOf("alert", "alerts", "notification", "notifications", "notif", "notifs");
    private static final Set<String> SET_VERBS = setOf("set", "make", "use", "change", "switch", "choose", "pick", "should", "want", "select");
    private static final Set<String> UNDO_WORDS = setOf("undo", "revert", "rollback", "unmake");
    private static final Set<String> YES = setOf("yes", "y", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm", "do", "it", "that", "please",
            "yea", "ya", "go", "ahead", "alright", "fine", "absolutely", "definitely", "proceed", "correct", "ofc", "of", "course", "affirmative",
            "ye", "yess", "yh", "pls");
    private static final Set<String> NO = setOf("no", "n", "nope", "nah", "naw", "cancel", "stop", "dont", "do", "never", "mind", "nevermind",
            "it", "that", "nvm", "leave", "keep", "thanks", "thank", "you", "thx", "wait", "not", "now", "as", "is", "negative");
    /** The ways to say a thing is gone, as in "the clock gone", "compass off". */
    private static final Set<String> OFF_PARTICLES = setOf("off", "gone", "hidden", "disabled", "away", "removed", "invisible", "deactivated");
    private static final Set<String> ON_PARTICLES = setOf("on", "visible", "enabled", "showing", "back", "activated", "displayed");
    private static final Set<String> DESIRE = setOf("want", "wanna", "need", "wish", "prefer", "like", "love", "rather", "wants");
    private static final Set<String> DISLIKE = setOf("hate", "dislike", "despise", "loathe");
    private static final Set<String> COMPLAINT = setOf("annoying", "annoyed", "ugly", "useless", "distracting", "distracts", "blocking", "blocks",
            "cluttering", "clutters", "bugging", "irritating", "pointless", "unnecessary", "obnoxious", "intrusive", "bothering", "bothers",
            "cluttered", "messy", "pointless", "overkill", "irrelevant", "unwanted", "annoys", "annoy", "bug", "bugs", "ruins", "covers", "covering");
    private static final Set<String> MISSING = setOf("disappeared", "vanished", "missing", "gone", "missing", "vanish", "disappear");
    private static final Set<String> REGRET = setOf("mistake", "accident", "accidentally", "oops", "oopsie", "mistakenly", "misclick", "misclicked",
            "wrongly", "ugh", "whoops", "unintentionally");
    private static final Set<String> PAST = setOf("turned", "switched", "disabled", "hid", "removed", "deleted", "enabled", "activated",
            "cleared", "killed", "toggled", "flipped", "shut", "dropped", "wiped", "erased");
    /** Names that are common words. Next to a loose verb they only get a "do you want me to...?". */
    private static final Set<String> WEAK_NAMES = setOf("time", "player", "players", "position", "key", "keys", "effect", "effects", "reply", "admin",
            "party", "clan", "search", "wheel", "pie", "pin", "logo", "sidebar", "pvp", "guard", "reset", "recorder", "mention", "mentions", "radial");

    /** Extra names for modules and HUD elements, by id, so "pie menu" or "cps" work. */
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("aerion_mini", "mini chat,aerion mini,mini aerion,aerion on screen"),
            Map.entry("aerion_chat", "bang aerion,aerion command,aerion in chat,!aerion"),
            Map.entry("aerion_alerts", "alerts,notifications,notifs,aerion notifications,aerion alerts,aerion popups,popups"),
            Map.entry("clan_chat", "clan,cc,clan chat"),
            Map.entry("admin_chat", "admin,ac,admin chat"),
            Map.entry("party_chat", "party,pc,party chat"),
            Map.entry("chat_extras", "mentions,timestamps,chat extras,time stamps,chat times,mention sound"),
            Map.entry("chat_search", "search chat,chat search,chat finder"),
            Map.entry("color_code_chat", "color code,colour code,colour chat,color chat,color codes,colour codes"),
            Map.entry("quick_reply", "reply,quick reply,fast reply"),
            Map.entry("safe_logout", "logout,safe logout"),
            Map.entry("pvp_command_lock", "pvp lock,command lock,pvp"),
            Map.entry("send_guard", "guard,send guard,double send"),
            Map.entry("evidence", "recorder,evidence recorder,evidence,report recorder"),
            Map.entry("screenshot", "screenshots,f2,screenshot module,screen shot"),
            Map.entry("radial_menu", "radial,pie menu,pie,wheel,radial wheel,command wheel"),
            Map.entry("airdrop", "airdrops,airdrop helper,air drop,air drops"),
            Map.entry("freelook", "free look,look around,lunar look,alt look"),
            Map.entry("self_nametag", "nametag,name tag,own nametag,my nametag,self name tag,own name"),
            Map.entry("tournament_mode", "tourney mode,tournament mode"),
            Map.entry("tournament_hud", "tourney hud"),
            Map.entry("hud_fps", "fps,frame rate,framerate,frames,frame counter,fps counter"),
            Map.entry("hud_ping", "ping,latency,ms"),
            Map.entry("hud_coords", "coords,coordinates,xyz,position,location,cords"),
            Map.entry("hud_sprint", "sprint,sneak,sprinting"),
            Map.entry("hud_clock", "clock,real time,time of day"),
            Map.entry("hud_keystrokes", "keystrokes,cps,keys,wasd,key display,clicks per second"),
            Map.entry("hud_armor", "armor,armour,armor status,durability"),
            Map.entry("hud_potions", "potions,effects,potion effects,status effects"),
            Map.entry("hud_compass", "compass,direction bar,heading"),
            Map.entry("hud_biome", "biome,time,biome time,world time,ingame time"),
            Map.entry("hud_watermark", "watermark,logo,mineberry logo,brand"),
            Map.entry("hud_scoreboard", "scoreboard,sidebar,score board"),
            Map.entry("hud_tournament", "tournament players,players,tournament list"));

    /**
     * The names of the real modules and HUD elements, used when the caller has no live list (tests, and as a fallback).
     * AerionActions passes the live list from the mod, so a new module is understood without touching this.
     */
    private static final List<Item> DEFAULT_ITEMS = defaultItems();

    private static List<Item> defaultItems() {
        String[][] all = {
                {"admin_chat", "Admin Chat Toggle"}, {"aerion_chat", "Aerion in Chat"}, {"aerion_mini", "Aerion Mini Chat"},
                {"aerion_alerts", "Aerion Alerts"}, {"airdrop", "Airdrop Helper"}, {"chat_extras", "Chat Extras"},
                {"chat_search", "Chat Search"}, {"clan_chat", "Clan Chat Toggle"}, {"color_code_chat", "Color Code Chat"},
                {"evidence", "Evidence Recorder"}, {"freelook", "Freelook"}, {"party_chat", "Party Chat Toggle"},
                {"pvp_command_lock", "PvP Command Lock"}, {"quick_reply", "Quick Reply"}, {"radial_menu", "Radial Menu"},
                {"safe_logout", "Safe Logout"}, {"screenshot", "Screenshot"}, {"self_nametag", "Self Nametag"},
                {"send_guard", "Send Guard"}, {"tournament_hud", "Tournament HUD"}, {"tournament_mode", "Tournament Mode"},
                {"waypoints", "Waypoints"},
                {"hud_watermark", "Watermark (HUD)"}, {"hud_fps", "FPS (HUD)"}, {"hud_ping", "Ping (HUD)"},
                {"hud_coords", "Coordinates (HUD)"}, {"hud_sprint", "Sprint Status (HUD)"}, {"hud_clock", "Clock (HUD)"},
                {"hud_keystrokes", "Keystrokes / CPS (HUD)"}, {"hud_armor", "Armor Status (HUD)"},
                {"hud_potions", "Potion Effects (HUD)"}, {"hud_compass", "Compass (HUD)"}, {"hud_biome", "Biome / Time (HUD)"},
                {"hud_tournament", "Tournament Players (HUD)"}, {"hud_scoreboard", "Scoreboard (HUD)"}};
        List<Item> out = new ArrayList<>();
        for (String[] m : all) out.add(new Item(m[0], m[1], ALIASES.getOrDefault(m[0], "")));
        return List.copyOf(out);
    }

    private AerionIntents() {}

    /** The extra names of a module / HUD element (empty if none). */
    public static String aliasesFor(String id) {
        return ALIASES.getOrDefault(id, "");
    }

    // ---------------------------------------------------------------- verbs

    private enum Pol { ON, OFF, FLIP }

    /**
     * SWITCH: says outright that something is switched (turn off, disable, toggle): a name Aerion does not know still gets an answer.
     * SHOW: hide / show / display: also a command, but "show me the server ip" is not, so the name has to be one Aerion knows.
     * LOOSE: could mean something else (clear chat, kill the zombie, stop lag): the name has to be known and clear.
     * RESTORE: bring back / put back: with no name it means "undo".
     */
    private enum Style { SWITCH, SHOW, LOOSE, RESTORE }

    private record Verb(List<String> words, Pol pol, Style style) {}

    private static final List<Verb> VERBS = verbs();

    private static List<Verb> verbs() {
        List<Verb> v = new ArrayList<>();
        for (String w : List.of("disable", "deactivate")) v.add(new Verb(List.of(w), Pol.OFF, Style.SWITCH));
        for (String w : List.of("enable", "activate", "reenable")) v.add(new Verb(List.of(w), Pol.ON, Style.SWITCH));
        for (String w : List.of("toggle", "flip")) v.add(new Verb(List.of(w), Pol.FLIP, Style.SWITCH));
        v.add(new Verb(List.of("hide"), Pol.OFF, Style.SHOW));
        for (String w : List.of("show", "display", "reveal", "unhide")) v.add(new Verb(List.of(w), Pol.ON, Style.SHOW));
        for (String w : List.of("remove", "delete", "erase", "clear", "wipe", "kill", "drop", "ditch", "lose", "dismiss", "scrap", "trash",
                "banish", "nuke", "axe", "cut", "forget", "unmark", "mute", "silence", "disappear", "hush")) {
            v.add(new Verb(List.of(w), Pol.OFF, Style.LOOSE));
        }
        v.add(new Verb(List.of("get", "rid", "of"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("rid", "of"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("stop", "showing"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("stop", "displaying"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("quit", "showing"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("shut", "up"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("stop"), Pol.OFF, Style.LOOSE));
        v.add(new Verb(List.of("start"), Pol.ON, Style.LOOSE));
        for (String w : List.of("restore", "reinstate", "unremove")) v.add(new Verb(List.of(w), Pol.ON, Style.RESTORE));
        v.sort((a, b) -> b.words().size() - a.words().size());   // the longest phrase first
        return List.copyOf(v);
    }

    /** turn / switch / shut / power: the particle (on / off) says which way. */
    private static final Set<String> PARTICLE_VERBS = setOf("turn", "switch", "shut", "power", "flick", "flip");
    /** bring / put / get / give ... back: puts something back. */
    private static final Set<String> BACK_VERBS = setOf("bring", "put", "get", "give", "set", "change", "go", "take");

    // ---------------------------------------------------------------- reading a message

    /**
     * What the message asks Aerion to do, when he is sure, or empty when it is not a command (a question for the guide,
     * small talk, ...). A how-to ({@link Kind#OFFER}) or an unsure reading is not here: see {@link #interpret}.
     */
    public static Optional<Intent> parse(String message) {
        return interpret(message, null).filter(r -> r.confidence() >= SURE && r.intent().kind() != Kind.OFFER).map(Reading::intent);
    }

    /** Same as {@link #parse(String)} with the real names of the player's modules and HUD elements. */
    public static Optional<Intent> parse(String message, List<Item> known) {
        return interpret(message, known).filter(r -> r.confidence() >= SURE && r.intent().kind() != Kind.OFFER).map(Reading::intent);
    }

    /** The mood of a sentence and the words that carry the request (a polite opener like "could you" is taken off). */
    private enum Mood { ASK, HOWTO, REQUEST, TELL }

    private record Voice(Mood mood, List<String> body) {}

    /**
     * What the message asks for and how sure Aerion is. Empty when it asks for nothing he can do.
     * {@code known} are the real names to look for; null uses the built-in list.
     */
    public static Optional<Reading> interpret(String message, List<Item> known) {
        List<String> all = tokens(message);
        if (all.isEmpty() || all.size() > 40) return Optional.empty();
        List<Item> items = known == null || known.isEmpty() ? DEFAULT_ITEMS : known;

        List<String> t = trim(fixVerbTypos(all));
        if (t.isEmpty()) return Optional.empty();
        t = beforeBecause(t);
        t = firstRequest(t);
        Voice voice = voiceOf(t);
        List<String> w = voice.body();
        if (w.isEmpty()) return Optional.empty();
        Mood mood = voice.mood();

        boolean waypointWord = w.stream().anyMatch(WAYPOINT_WORDS::contains);

        // ---- things that are never a command when they are asked as a question ("what does undo do")
        Optional<Reading> list = lists(w, waypointWord, mood);
        if (list.isPresent()) return list;
        if (mood == Mood.ASK) return missingQuestion(w, items);

        if (mood != Mood.HOWTO) {
            Optional<Reading> special = specials(w, items);
            if (special.isPresent()) return special;
        }

        // ---- switching things on and off, hiding / removing waypoints
        Optional<Reading> verbFrame = verbFrame(w, items, mood, waypointWord);
        if (verbFrame.isPresent()) return verbFrame;
        if (mood == Mood.HOWTO) return Optional.empty();
        Optional<Reading> feeling = feelingFrame(w, items, waypointWord);
        if (feeling.isPresent()) return feeling;
        return Optional.empty();
    }

    // ---------------------------------------------------------------- the sentence around the request

    private static final Map<String, String> VERB_TYPOS = Map.ofEntries(Map.entry("trun", "turn"), Map.entry("tunr", "turn"), Map.entry("turm", "turn"),
            Map.entry("rurn", "turn"), Map.entry("tirn", "turn"), Map.entry("swich", "switch"), Map.entry("swithc", "switch"), Map.entry("swtich", "switch"),
            Map.entry("dissable", "disable"), Map.entry("disble", "disable"), Map.entry("diasble", "disable"), Map.entry("disalbe", "disable"),
            Map.entry("enabel", "enable"), Map.entry("enbale", "enable"), Map.entry("enalbe", "enable"), Map.entry("togle", "toggle"),
            Map.entry("toggel", "toggle"), Map.entry("remvoe", "remove"), Map.entry("remov", "remove"), Map.entry("reomve", "remove"),
            Map.entry("hdie", "hide"), Map.entry("hied", "hide"), Map.entry("deactive", "deactivate"), Map.entry("acitvate", "activate"));

    /** Mistyped switching verbs, and "turn of the compass" (off with one f), when a turn / switch verb is there to say it. */
    private static List<String> fixVerbTypos(List<String> t) {
        List<String> out = new ArrayList<>(t.size());
        boolean turn = false;
        for (int i = 0; i < t.size(); i++) {
            String w = VERB_TYPOS.getOrDefault(t.get(i), t.get(i));
            if (PARTICLE_VERBS.contains(w)) turn = true;
            if (turn && (w.equals("of") || w.equals("ff") || w.equals("offf") || w.equals("ofg")) && i - lastIndex(out, PARTICLE_VERBS) <= 4) w = "off";
            out.add(w);
        }
        return out;
    }

    private static int lastIndex(List<String> w, Set<String> any) {
        for (int i = w.size() - 1; i >= 0; i--) if (any.contains(w.get(i))) return i;
        return -1000;
    }

    /** Takes the address ("hey aerion") off the front and the politeness off the end. */
    private static List<String> trim(List<String> t) {
        int from = 0, to = t.size();
        while (from < to && LEAD.contains(t.get(from))) from++;
        while (to > from && TAIL.contains(t.get(to - 1)) && !(t.get(to - 1).equals("me") && to - 1 > from && t.get(to - 2).equals("give"))) to--;
        return new ArrayList<>(t.subList(from, to));
    }

    /** "hide the compass because it is annoying": the reason is not part of what is asked. */
    private static List<String> beforeBecause(List<String> t) {
        for (int i = 2; i < t.size(); i++) if (BECAUSE.contains(t.get(i))) return new ArrayList<>(t.subList(0, i));
        return t;
    }

    private static final Set<String> HOWTO_OPENER = setOf("how", "can", "could", "would", "should", "do", "does", "did", "i", "we", "to", "is", "there",
            "a", "way", "it", "possible", "any", "where", "what", "the");

    private static final Map<String, String> BASE_FORMS = Map.ofEntries(Map.entry("hiding", "hide"), Map.entry("disabling", "disable"),
            Map.entry("enabling", "enable"), Map.entry("removing", "remove"), Map.entry("deleting", "delete"), Map.entry("showing", "show"),
            Map.entry("displaying", "display"), Map.entry("turning", "turn"), Map.entry("switching", "switch"), Map.entry("killing", "kill"),
            Map.entry("dropping", "drop"), Map.entry("clearing", "clear"), Map.entry("activating", "activate"), Map.entry("toggling", "toggle"),
            Map.entry("muting", "mute"), Map.entry("ditching", "ditch"), Map.entry("stopping", "stop"), Map.entry("getting", "get"),
            Map.entry("bringing", "bring"), Map.entry("putting", "put"), Map.entry("restoring", "restore"), Map.entry("undoing", "undo"));

    /** "hiding" is "hide" when it comes right after a polite opener ("would you mind hiding..."). */
    private static String baseForm(String w) {
        return BASE_FORMS.getOrDefault(w, w);
    }

    private static final Set<String> JOINERS = setOf("and", "then", "but", "also", "plus", "after");

    /**
     * "hide fps and show clock" is two requests; this reads the first (AerionActions reads each part on its own and does
     * them all). "turn off compass and fps" stays whole: nothing after the "and" is a new verb.
     */
    private static List<String> firstRequest(List<String> t) {
        for (int j = 1; j < t.size() - 1; j++) {
            if (!JOINERS.contains(t.get(j))) continue;
            List<String> later = t.subList(j + 1, t.size());
            if (findVerb(later) != null && findVerb(t.subList(0, j)) != null) return new ArrayList<>(t.subList(0, j));
        }
        return t;
    }

    private static Voice voiceOf(List<String> t) {
        String first = t.get(0), second = t.size() > 1 ? t.get(1) : "";
        // "could you hide the compass", "would you mind turning off the clock": a request to Aerion
        if (Set.of("can", "could", "would", "will", "may", "might").contains(first) && Set.of("you", "u", "ya", "aerion").contains(second)) {
            List<String> body = new ArrayList<>(t.subList(2, t.size()));
            while (!body.isEmpty() && Set.of("please", "pls", "possibly", "maybe", "kindly", "just", "mind", "also", "now", "perhaps").contains(body.get(0))) body.remove(0);
            if (!body.isEmpty()) body.set(0, baseForm(body.get(0)));   // "would you mind hiding..."
            return new Voice(Mood.REQUEST, body);
        }
        if (first.equals("do") && second.equals("you") && t.size() > 2 && t.get(2).equals("mind")) {
            List<String> body = new ArrayList<>(t.subList(3, t.size()));
            if (!body.isEmpty()) body.set(0, baseForm(body.get(0)));
            return new Voice(Mood.REQUEST, body);
        }
        if (first.equals("do") && (second.equals("not") || second.equals("nt"))) return new Voice(Mood.TELL, t);   // "do not turn off the compass"
        boolean howto = (first.equals("how") && Set.of("do", "can", "could", "would", "should", "to", "does", "did", "i", "we").contains(second))
                || (first.equals("is") && second.equals("there") && t.contains("way")) || (first.equals("is") && second.equals("it") && t.contains("possible"))
                || (first.equals("any") && second.equals("way")) || (first.equals("where") && Set.of("do", "can", "would", "should").contains(second))
                || (first.equals("what") && second.equals("is") && t.contains("way"))
                || ((first.equals("can") || first.equals("could")) && (second.equals("i") || second.equals("we")));
        if (howto) {
            List<String> body = new ArrayList<>(t);   // "how do i turn off the compass": the opener is not part of the request
            while (!body.isEmpty() && HOWTO_OPENER.contains(body.get(0))) body.remove(0);
            return new Voice(Mood.HOWTO, body);
        }
        if (QUESTION_START.contains(first)) return new Voice(Mood.ASK, t);
        return new Voice(Mood.TELL, t);
    }

    // ---------------------------------------------------------------- lists, undo, test alert, default

    private static Optional<Reading> lists(List<String> w, boolean waypointWord, Mood mood) {
        if (mood == Mood.HOWTO) return Optional.empty();
        boolean list = w.contains("list") || w.contains("have") || w.contains("saved") || w.contains("got") || w.contains("own");
        boolean remove = w.stream().anyMatch(s -> s.equals("remove") || s.equals("delete") || s.equals("clear") || s.equals("erase") || s.equals("forget") || s.equals("wipe"));
        if (waypointWord && list && !remove) return Optional.of(sure(Kind.LIST_WAYPOINTS, null, "", 0.95));
        boolean things = w.contains("modules") || w.contains("features") || w.contains("settings") || w.contains("options") || w.contains("everything")
                || w.contains("stuff") || w.contains("things") || w.contains("widgets") || w.contains("elements");
        boolean state = w.stream().anyMatch(s -> Set.of("on", "off", "enabled", "disabled", "active", "running", "using", "activated", "installed").contains(s));
        boolean ask = w.contains("list") || w.contains("what") || w.contains("which") || w.contains("show") || w.contains("whats") || w.contains("see");
        if (w.contains("modules") || w.contains("features")) {
            if (w.contains("list") || w.contains("what") || w.contains("which") || w.contains("show")) return Optional.of(sure(Kind.LIST_MODULES, null, "", 0.95));
        }
        if (things && state && ask && !w.contains("how")) return Optional.of(sure(Kind.LIST_MODULES, null, "", 0.85));
        // "what is turned off", "whats on", "what do i have enabled": no word for the things, but nothing else is named either
        Set<String> frame = setOf("what", "whats", "which", "is", "are", "do", "i", "have", "my", "turned", "switched", "on", "off", "enabled", "disabled",
                "active", "running", "using", "the", "a", "right", "now", "currently", "all", "got", "activated", "currently");
        boolean wh = w.contains("what") || w.contains("whats") || w.contains("which");
        if (state && wh && frame.containsAll(w)) return Optional.of(sure(Kind.LIST_MODULES, null, "", 0.75));   // nothing else is named
        return Optional.empty();
    }

    private static Optional<Reading> specials(List<String> w, List<Item> items) {
        Found named = locate(w, items, Set.of(), 0);
        boolean none = named == null;
        boolean shortMsg = w.size() <= 8;

        if (w.stream().anyMatch(UNDO_WORDS::contains) && shortMsg) return Optional.of(sure(Kind.UNDO, null, "", 0.95));
        if (none && shortMsg) {
            boolean back = w.contains("back");
            if ((back && (w.contains("bring") || w.contains("restore") || w.contains("put") || w.contains("change") || w.contains("set") || w.contains("take")
                    || w.contains("go") || w.contains("switch") || w.contains("turn")) && !w.contains("on") && !w.contains("off"))
                    || indexOf(w, List.of("changed", "my", "mind")) >= 0 || indexOf(w, List.of("change", "my", "mind")) >= 0
                    || indexOf(w, List.of("take", "that", "back")) >= 0 || indexOf(w, List.of("take", "it", "back")) >= 0
                    || indexOf(w, List.of("reverse", "that")) >= 0 || indexOf(w, List.of("reverse", "it")) >= 0) {
                return Optional.of(sure(Kind.UNDO, null, "", 0.9));
            }
        }
        if (w.stream().anyMatch(ALERT_WORDS::contains) && w.stream().anyMatch(s -> s.equals("test") || s.equals("preview") || s.equals("sample") || s.equals("example"))) {
            return Optional.of(sure(Kind.TEST_ALERT, null, "", 0.95));
        }
        if (w.contains("default") && w.stream().anyMatch(SET_VERBS::contains)) {
            for (String s : w) if (s.equals("minepeak") || s.equals("mineberry")) return Optional.of(sure(Kind.SET_DEFAULT, null, s, 0.95));
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------- the verb ("turn off", "get rid of", "hide")

    private static Optional<Reading> verbFrame(List<String> w, List<Item> items, Mood mood, boolean waypointWord) {
        VerbHit verb = findVerb(w);
        if (verb == null) return Optional.empty();

        boolean negated = negatedBefore(w, verb.at());
        Pol pol = verb.pol();
        Style style = verb.style();
        Set<Integer> skip = new LinkedHashSet<>(verb.used());

        // ---- hide / remove a waypoint, or "turn off waypoints" (the module)
        if (waypointWord || (style == Style.LOOSE && pol == Pol.OFF && airdropWaypoint(w))) {
            return waypointFrame(w, verb, negated, items);
        }

        // ---- which thing
        List<String> leftover = new ArrayList<>();
        for (int i = 0; i < w.size(); i++) if (!skip.contains(i) && !FILLER.contains(w.get(i)) && !NEGATE.contains(w.get(i))) leftover.add(w.get(i));
        String target = String.join(" ", leftover);
        if (Set.of("hud", "all hud", "whole hud", "overlay", "hud overlay", "everything", "all", "hud elements").contains(target)) return Optional.empty();   // the whole HUD is only hidden from the settings

        Found found = locate(w, items, skip, verb.at());
        boolean pronoun = leftover.isEmpty();   // "turn it off", "hide that"
        String name = null;
        if (found != null) {
            boolean exact = found.score() >= 100, typo = found.score() < 55;
            boolean whole = norm(found.text()).equals(norm(target));
            if (style == Style.SWITCH) {
                // "turn off chat" asks which chat; "turn off game mode" is not "mode": the extra word has to be explained
                if (exact || typo || whole) name = found.text();
            } else if (exact || typo) {
                if (!explained(w, skip, found)) return Optional.empty();   // "hide crate key" is not about the keys display
                name = found.text();
            }
        }
        if (name == null && style == Style.SWITCH && !leftover.isEmpty() && !resolve(target, items).isEmpty()) name = target;
        Matched matchOfName = name == null ? null : match(name, items);
        boolean unique = matchOfName != null && matchOfName.items().size() == 1;
        boolean weak = matchOfName != null && isWeak(name);

        // a loose or ambiguous verb needs a clear, known name
        if (style == Style.LOOSE || style == Style.RESTORE || style == Style.SHOW) {
            if (name == null && !(style == Style.RESTORE && pronoun)) return Optional.empty();
            if (name != null && !unique) return Optional.empty();
        }
        if (style == Style.RESTORE && name == null) {
            return negated ? Optional.empty() : Optional.of(sure(Kind.UNDO, null, "", 0.9));   // "bring it back"
        }

        Boolean on = pol == Pol.ON ? Boolean.TRUE : pol == Pol.OFF ? Boolean.FALSE : null;
        double confidence = style == Style.SWITCH ? 0.95 : style == Style.SHOW ? 0.9 : 0.85;
        if (weak && style != Style.SWITCH) return Optional.empty();   // "show me the time", "hide pvp": common words, the guide's business
        if (matchOfName != null && matchOfName.fuzzy()) confidence = Math.min(confidence, style == Style.SWITCH ? 0.8 : 0.7);   // a typo: say what was understood first
        if (name == null && style == Style.SWITCH) name = pronoun ? "" : target;   // "turn off the lights": Aerion says he has none
        if (name == null) return Optional.empty();

        // ---- negation: "don't turn off the compass" leaves it; "don't show me the compass" hides it
        if (negated) {
            if (pol == Pol.OFF || pol == Pol.FLIP) return Optional.of(new Reading(new Intent(Kind.KEEP, null, name), 0.9));
            if (style == Style.SHOW) return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.FALSE, name), Math.min(confidence, 0.85)));
            return Optional.of(new Reading(new Intent(Kind.KEEP, null, name), 0.9));
        }

        // ---- "how do I turn off the compass?": offer to do it
        if (mood == Mood.HOWTO) {
            if (!unique || pol == Pol.FLIP) return Optional.empty();
            return Optional.of(new Reading(new Intent(Kind.OFFER, on, name), 0.8));
        }
        return Optional.of(new Reading(new Intent(Kind.TOGGLE, on, name), confidence));
    }

    private static boolean airdropWaypoint(List<String> w) {
        return w.contains("airdrop") && !w.contains("helper") && !w.contains("module");
    }

    private static Optional<Reading> waypointFrame(List<String> w, VerbHit verb, boolean negated, List<Item> items) {
        Pol pol = verb.pol();
        Set<Integer> skip = new LinkedHashSet<>(verb.used());
        List<String> rest = new ArrayList<>();
        for (int i = 0; i < w.size(); i++) {
            String s = w.get(i);
            if (skip.contains(i) || FILLER.contains(s) && !s.equals("all") || NEGATE.contains(s)) continue;
            rest.add(s);
        }
        boolean removeVerb = verb.style() == Style.LOOSE && pol == Pol.OFF && !Set.of("stop", "mute", "silence", "hush", "start").contains(verb.words().get(0));
        if (negated) return Optional.of(new Reading(new Intent(Kind.KEEP, null, ""), 0.85));

        if (removeVerb) {
            List<String> name = new ArrayList<>();
            for (String s : rest) if (!WAYPOINT_WORDS.contains(s)) name.add(s);
            String first = verb.words().get(0);
            boolean every = name.isEmpty() ? first.equals("clear") || first.equals("wipe") : name.size() == 1 && Set.of("all", "every", "everything").contains(name.get(0));
            if (every) return Optional.of(sure(Kind.WAYPOINT_REMOVE_ALL, null, "", 0.95));
            name.remove("all");
            return Optional.of(sure(Kind.WAYPOINT_REMOVE, null, String.join(" ", name), 0.95));
        }

        // hide / show / turn on / turn off / enable / disable
        List<String> name = new ArrayList<>();
        boolean mine = false;
        for (String s : rest) {
            if (WAYPOINT_WORDS.contains(s)) continue;
            if (s.equals("all") || s.equals("every")) continue;
            name.add(s);
        }
        for (String s : w) if (s.equals("my") || s.equals("me") || s.equals("all") || s.equals("every") || s.equals("saved")) mine = true;
        Boolean on = pol == Pol.ON ? Boolean.TRUE : pol == Pol.OFF ? Boolean.FALSE : null;
        if (name.isEmpty() && verb.style() == Style.SHOW && pol == Pol.ON && mine && (w.contains("my") || w.contains("me") || w.contains("saved"))) {
            return Optional.of(sure(Kind.LIST_WAYPOINTS, null, "", 0.85));   // "show me my waypoints"
        }
        if (!name.isEmpty()) return Optional.of(sure(Kind.WAYPOINT_VISIBILITY, on, String.join(" ", name), verb.style() == Style.LOOSE ? 0.8 : 0.95));
        return Optional.of(sure(Kind.TOGGLE, on, "waypoints", 0.95));   // "turn off waypoints" is the module
    }

    private record VerbHit(int at, Pol pol, Style style, Set<Integer> used, List<String> words) {}

    /** The first verb phrase in the sentence, with the words it takes up ("turn ... off" takes two). */
    private static VerbHit findVerb(List<String> w) {
        for (int i = 0; i < w.size(); i++) {
            String s = w.get(i);
            if (PARTICLE_VERBS.contains(s) && !s.equals("flip")) {
                int end = Math.min(w.size(), i + 7);
                for (int j = i + 1; j < end; j++) {
                    String p = w.get(j);
                    if (p.equals("on") || p.equals("off")) {
                        return new VerbHit(i, p.equals("on") ? Pol.ON : Pol.OFF, Style.SWITCH, new LinkedHashSet<>(List.of(i, j)), List.of(s));
                    }
                    if (p.equals("down") && s.equals("shut")) return new VerbHit(i, Pol.OFF, Style.SWITCH, new LinkedHashSet<>(List.of(i, j)), List.of(s));
                }
            }
            for (Verb v : VERBS) {
                if (!startsWith(w, i, v.words())) continue;
                Set<Integer> used = new LinkedHashSet<>();
                for (int k = 0; k < v.words().size(); k++) used.add(i + k);
                return new VerbHit(i, v.pol(), v.style(), used, v.words());
            }
            // "bring the compass back", "put my ping back", "get the clock back"
            if (BACK_VERBS.contains(s) && !s.equals("take") && !s.equals("go") && !s.equals("set") && !s.equals("change")) {
                int end = Math.min(w.size(), i + 7);
                for (int j = i + 1; j < end; j++) {
                    if (w.get(j).equals("back")) return new VerbHit(i, Pol.ON, Style.RESTORE, new LinkedHashSet<>(List.of(i, j)), List.of(s));
                }
            }
        }
        return null;
    }

    private static boolean negatedBefore(List<String> w, int verbAt) {
        for (int i = Math.max(0, verbAt - 4); i < verbAt; i++) if (NEGATE.contains(w.get(i))) return true;
        return false;
    }

    // ---------------------------------------------------------------- wishes, short forms, complaints

    private static Optional<Reading> feelingFrame(List<String> w, List<Item> items, boolean waypointWord) {
        if (waypointWord) return Optional.empty();
        boolean negated = w.stream().anyMatch(NEGATE::contains);
        boolean wish = w.stream().anyMatch(DESIRE::contains);
        boolean dislike = w.stream().anyMatch(DISLIKE::contains);
        boolean regret = w.stream().anyMatch(REGRET::contains);
        boolean past = w.stream().anyMatch(PAST::contains);
        boolean complaint = w.stream().anyMatch(COMPLAINT::contains) || indexOf(w, List.of("in", "the", "way")) >= 0 || indexOf(w, List.of("in", "my", "way")) >= 0
                || indexOf(w, List.of("too", "big")) >= 0 || indexOf(w, List.of("too", "much")) >= 0 || indexOf(w, List.of("take", "up", "space")) >= 0
                || indexOf(w, List.of("waste", "of", "space")) >= 0;
        boolean missing = w.stream().anyMatch(MISSING::contains) || indexOf(w, List.of("not", "showing")) >= 0 || indexOf(w, List.of("isnt", "showing")) >= 0
                || indexOf(w, List.of("dont", "see")) >= 0 || indexOf(w, List.of("cant", "see")) >= 0 || indexOf(w, List.of("wheres")) >= 0
                || indexOf(w, List.of("where", "is")) >= 0 || indexOf(w, List.of("where", "did")) >= 0 || indexOf(w, List.of("not", "there")) >= 0;

        Found found = locate(w, items, Set.of(), -1);
        Matched m = found == null ? null : match(found.text(), items);
        boolean unique = m != null && m.items().size() == 1;
        if (found == null || !unique || (found.score() < 100 && found.score() >= 55)) return Optional.empty();   // a wish needs the real name
        if (!explained(w, Set.of(), found)) return Optional.empty();
        String name = found.text();
        if (isWeak(name)) return Optional.empty();
        double cap = m.fuzzy() ? 0.7 : 1.0;
        int wordsOutsideName = w.size() - (found.end() - found.start());

        // "i dont want to see the compass anymore", "i dont need the clock", "i dont like the watermark"
        if ((wish && negated) || dislike || (negated && w.stream().anyMatch(s -> s.equals("like") || s.equals("need")))) {
            boolean seeing = w.stream().anyMatch(s -> Set.of("see", "look", "use", "have", "anymore", "showing", "displayed", "screen", "around", "there").contains(s));
            return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.FALSE, name), Math.min(cap, seeing ? 0.85 : 0.65)));
        }
        // "i want the clock gone", "i want my ping back", "i want to see my fps", "i need the compass"
        if (wish && !negated) {
            boolean gone = w.stream().anyMatch(OFF_PARTICLES::contains) || w.stream().anyMatch(s -> s.equals("hidden"));
            boolean back = w.stream().anyMatch(s -> ON_PARTICLES.contains(s) || s.equals("see") || s.equals("again"));
            if (gone) return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.FALSE, name), Math.min(cap, 0.88)));
            return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, name), Math.min(cap, back ? 0.85 : 0.6)));
        }
        // "i turned off the compass by mistake": offer to turn it back on
        if (regret && (past || w.contains("off") || w.contains("on") || w.contains("hid") || w.contains("removed"))) {
            return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, name), Math.min(cap, 0.6)));
        }
        // short forms: "compass off", "fps on please", "the clock gone", "no more coords", "without the watermark"
        if (wordsOutsideName <= 4 && !past) {
            int after = found.end();
            String particle = after < w.size() ? w.get(after) : "";
            int before = found.start() - 1;
            while (before >= 0 && Set.of("the", "my", "a", "any", "that", "this", "your").contains(w.get(before))) before--;
            boolean noMore = before >= 1 && w.get(before).equals("more") && w.get(before - 1).equals("no");
            boolean without = before >= 0 && w.get(before).equals("without");
            boolean no = before >= 0 && w.get(before).equals("no");
            if (OFF_PARTICLES.contains(particle) || noMore || without || no) {
                return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.FALSE, name), Math.min(cap, 0.85)));
            }
            if (ON_PARTICLES.contains(particle) && !particle.equals("back")) {
                return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, name), Math.min(cap, 0.8)));
            }
            if (particle.equals("back")) return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, name), Math.min(cap, 0.75)));
        }
        // complaint: "the compass is annoying", "my fps counter is in the way". Not an order: Aerion asks.
        if (complaint && !missing) return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.FALSE, name), 0.55));
        // "my ping disappeared", "i dont see the compass": probably switched off, Aerion asks.
        if (missing && !past) return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, name), Math.min(cap, 0.55)));
        return Optional.empty();
    }

    /** "where did my clock go", "why is my fps not showing": a question, but the answer a player wants is to have it back. Aerion asks. */
    private static Optional<Reading> missingQuestion(List<String> w, List<Item> items) {
        boolean lost = (indexOf(w, List.of("where", "did")) == 0 && w.contains("go")) || indexOf(w, List.of("where", "is")) == 0
                || indexOf(w, List.of("wheres")) == 0 || indexOf(w, List.of("why", "is")) == 0 || indexOf(w, List.of("why", "cant", "i", "see")) == 0
                || indexOf(w, List.of("why", "dont", "i", "see")) == 0;
        boolean gone = w.stream().anyMatch(MISSING::contains) || w.contains("go") || indexOf(w, List.of("not", "showing")) >= 0
                || indexOf(w, List.of("isnt", "showing")) >= 0 || w.contains("see");
        if (!lost || !gone) return Optional.empty();
        Found f = locate(w, items, Set.of(), -1);
        if (f == null || f.score() >= 55 && f.score() < 100 || isWeak(f.text())) return Optional.empty();
        if (match(f.text(), items).items().size() != 1) return Optional.empty();
        return Optional.of(new Reading(new Intent(Kind.TOGGLE, Boolean.TRUE, f.text()), 0.55));
    }

    private static Reading sure(Kind kind, Boolean on, String target, double confidence) {
        return new Reading(new Intent(kind, on, target), confidence);
    }

    /** A short yes ("yes", "yeah do it", "ok", "go ahead"). */
    public static boolean isYes(String message) {
        List<String> t = tokens(message);
        if (t.equals(List.of("do", "it")) || t.equals(List.of("do", "that")) || t.equals(List.of("go", "for", "it"))) return true;
        return shortAnswer(message, YES, Set.of("it", "that", "please", "go", "of", "pls", "do"));
    }

    /** A short no ("no", "cancel", "never mind", "dont do it", "no thanks"). */
    public static boolean isNo(String message) {
        return shortAnswer(message, NO, Set.of("it", "that", "do", "thanks", "thank", "you", "thx", "not", "now", "as", "is"));
    }

    /** At most four words, all of them from {@code words}, and at least one that is not just filler. */
    private static boolean shortAnswer(String message, Set<String> words, Set<String> weak) {
        List<String> t = tokens(message);
        if (t.isEmpty() || t.size() > 4) return false;
        boolean strong = false;
        for (String w : t) {
            if (!words.contains(w)) return false;
            if (!weak.contains(w)) strong = true;
        }
        return strong;
    }

    // ---------------------------------------------------------------- answers and follow-ups

    /** {@link #choiceIndex} says the player wants every option ("all of them", "both"). */
    public static final int ALL = -2;
    /** {@link #choiceIndex} found no choice in the message. */
    public static final int NONE = -1;

    /**
     * Which of {@code count} listed options a short answer picks: "2", "the second one", "the last one" give its position
     * (from 0), "all of them" / "both" / "everything" give {@link #ALL}. A longer message is a new sentence, not an answer.
     */
    public static int choiceIndex(String message, int count) {
        List<String> t = tokens(message);
        t.removeIf(w -> Set.of("the", "one", "please", "pls", "number", "no", "option", "of", "it", "i", "mean", "want", "take", "pick", "choose", "go", "with").contains(w));
        if (t.isEmpty() || t.size() > 3 || count < 1) return NONE;
        for (String w : t) if (Set.of("all", "both", "every", "each", "everything", "them", "everyone").contains(w)) return count > 1 ? ALL : 0;
        String w = t.get(0);
        if (w.equals("last") || w.equals("final")) return count - 1;
        String[] ordinals = {"first", "second", "third", "fourth", "fifth", "sixth"};
        for (int i = 0; i < ordinals.length; i++) if (w.equals(ordinals[i]) || w.equals(String.valueOf(i + 1)) || w.equals((i + 1) + (i == 0 ? "st" : i == 1 ? "nd" : i == 2 ? "rd" : "th"))) return i < count ? i : NONE;
        return NONE;
    }

    private static final Set<String> SAME_LEAD = setOf("and", "also", "same", "plus", "then", "likewise", "ditto");

    /**
     * "and the clock too", "also fps", "same for ping", "do the same for the clock": the name of the thing, when the message
     * only says "do that again to this" and has no verb of its own. The caller applies what it did last. Empty otherwise.
     */
    public static Optional<String> sameFor(String message, List<Item> items) {
        List<String> t = tokens(message);
        if (t.isEmpty() || t.size() > 7 || findVerb(t) != null) return Optional.empty();
        boolean lead = SAME_LEAD.contains(t.get(0)) || (t.size() > 2 && t.get(0).equals("do") && t.get(1).equals("the") && t.get(2).equals("same"));
        boolean tail = t.size() > 1 && (t.get(t.size() - 1).equals("too") || (t.size() > 2 && t.get(t.size() - 2).equals("as") && t.get(t.size() - 1).equals("well")));
        if (!lead && !tail) return Optional.empty();
        Optional<Item> named = findNamed(message, items);
        if (named.isEmpty()) return Optional.empty();
        // nothing else may be in the sentence: "and what is the compass" is a question
        List<String> rest = new ArrayList<>();
        for (String w : t) if (!SAME_LEAD.contains(w) && !FILLER.contains(w) && !Set.of("too", "well", "as", "for", "with", "do", "same", "the", "to").contains(w)) rest.add(w);
        Found f = locate(t, items == null || items.isEmpty() ? DEFAULT_ITEMS : items, Set.of(), -1);
        return f != null && rest.size() <= (f.end() - f.start()) ? Optional.of(f.text()) : Optional.empty();
    }

    // ---------------------------------------------------------------- finding what they meant

    /**
     * The items that best match what the player named. One item = sure. Several = ask which one. None = no such thing.
     * An exact name wins over partial matches ("waypoints" is the Waypoints module, not "Waypoint 1"). Typos, plurals and
     * extra words ("fps counter", "the keystrokes display", "compas") are fine.
     */
    public static List<Item> resolve(String target, List<Item> items) {
        return match(target, items).items();
    }

    /**
     * The one module or HUD element a phrase clearly names ("the compass", "safe logout"), or empty. A common word
     * ("pvp", "time"), a partial name ("mode") or a name that fits several things gives nothing, so a question that
     * only happens to contain such a word is not taken for a question about a module.
     */
    public static Optional<Item> findNamed(String text, List<Item> items) {
        List<String> w = tokens(text);
        Found f = locate(w, items == null || items.isEmpty() ? DEFAULT_ITEMS : items, Set.of(), -1);
        if (f == null || (f.score() >= 55 && f.score() < 100) || isWeak(f.text())) return Optional.empty();
        List<Item> hit = match(f.text(), items == null || items.isEmpty() ? DEFAULT_ITEMS : items).items();
        return hit.size() == 1 ? Optional.of(hit.get(0)) : Optional.empty();
    }

    private record Matched(List<Item> items, int score, boolean fuzzy) {}

    private static Matched match(String target, List<Item> items) {
        List<String> want = norm(target);
        if (want.isEmpty()) return new Matched(List.of(), 0, false);
        String wantPhrase = String.join(" ", want);
        int best = 0;
        List<Item> out = new ArrayList<>();
        for (Item item : items) {
            int score = score(item, want, wantPhrase);
            if (score == 0) continue;
            if (score > best) { best = score; out.clear(); }
            if (score == best) out.add(item);
        }
        return new Matched(out, best, best > 0 && best < 55);
    }

    private static int score(Item item, List<String> want, String wantPhrase) {
        List<String> phrases = new ArrayList<>();
        phrases.add(String.join(" ", norm(item.name())));
        phrases.add(String.join(" ", norm(item.id().replace('_', ' '))));
        if (!item.aliases().isBlank()) for (String a : item.aliases().split(",")) phrases.add(String.join(" ", norm(a)));
        int best = 0;
        for (int k = 0; k < phrases.size(); k++) {
            String p = phrases.get(k);
            if (p.isEmpty()) continue;
            if (p.equals(wantPhrase)) return 100;
            List<String> pt = Arrays.asList(p.split(" "));
            if (pt.containsAll(want)) best = Math.max(best, 60);
            else if (k >= 2 && want.containsAll(pt)) best = Math.max(best, 50);   // an alias inside a longer request
            else if (fuzzyAll(want, pt)) best = Math.max(best, 40);            // typos: "compas", "keystroke"
            else if (k >= 2 && fuzzyAll(pt, want)) best = Math.max(best, 35);
        }
        return best;
    }

    /** Every word of {@code a} is the same as, or one typo away from, some word of {@code b}. */
    private static boolean fuzzyAll(List<String> a, List<String> b) {
        if (a.isEmpty()) return false;
        for (String x : a) {
            boolean ok = false;
            for (String y : b) if (closeWords(x, y)) { ok = true; break; }
            if (!ok) return false;
        }
        return true;
    }

    private static boolean closeWords(String x, String y) {
        if (x.equals(y)) return true;
        if (x.length() < 5 || y.length() < 5 || Math.max(x.length(), y.length()) < 6) return false;   // short words are too easy to confuse ("store" and "score", "ping" and "pink")
        if (x.charAt(0) != y.charAt(0)) return false;
        int max = Math.max(x.length(), y.length()) >= 9 ? 2 : 1;
        // norm() cuts a plural "s" ("compas" -> "compa" but "compass" stays), so also try with the s put back
        return typoDistance(x, y) <= max || typoDistance(x + "s", y) <= max || typoDistance(x, y + "s") <= max;
    }

    private static int typoDistance(String x, String y) {
        return Math.abs(x.length() - y.length()) > 2 ? 99 : distance(x, y);
    }

    /** Edit distance where swapping two neighbouring letters counts as one change. */
    static int distance(String a, String b) {
        int n = a.length(), m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[n][m];
    }

    /** A name found in the sentence: where it is ({@code start} to {@code end}, end excluded) and what it says. */
    private record Found(int start, int end, String text, int score) {}

    /**
     * Looks through the sentence for the name of something Aerion can switch, wherever it stands in it. The best name
     * wins (an exact one over a partial one, a longer one over a shorter one); between equal ones the one nearest
     * to the verb ({@code anchor}, -1 for none) and after it. {@code skip} are the positions of the verb itself.
     */
    private static Found locate(List<String> w, List<Item> items, Set<Integer> skip, int anchor) {
        Found best = null;
        int bestRank = -1, bestDistance = Integer.MAX_VALUE;
        for (int n = Math.min(4, w.size()); n >= 1; n--) {
            for (int i = 0; i + n <= w.size(); i++) {
                boolean blocked = false;
                for (int k = i; k < i + n; k++) if (skip.contains(k)) { blocked = true; break; }
                if (blocked) continue;
                List<String> gram = w.subList(i, i + n);
                if (FILLER.contains(gram.get(0)) || FILLER.contains(gram.get(n - 1)) || NEGATE.contains(gram.get(0))) continue;
                if (norm(String.join(" ", gram)).isEmpty()) continue;
                String text = String.join(" ", gram);
                Matched m = match(text, items);
                if (m.items().isEmpty()) continue;
                int rank = m.score() * 10 + n;
                int distance = anchor < 0 ? i : (i >= anchor ? i - anchor : (anchor - i) + 3);
                if (rank > bestRank || (rank == bestRank && distance < bestDistance)) {
                    best = new Found(i, i + n, text, m.score());
                    bestRank = rank;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /** Words that describe how someone feels about a thing, or fill a sentence. They do not name another thing. */
    private static final Set<String> NOISE = setOf("annoying", "annoyed", "ugly", "useless", "distracting", "stupid", "dumb", "big", "small", "tiny",
            "huge", "giant", "pointless", "unnecessary", "bad", "terrible", "awful", "horrible", "weird", "random", "whole", "damn", "freaking", "fucking",
            "irritating", "obnoxious", "intrusive", "cluttering", "bugging", "bothering", "blocking", "covering", "ruining", "always", "constantly",
            "still", "even", "already", "ever", "yet", "much", "way", "is", "are", "was", "were", "looks", "seems", "feels", "its", "thats", "theres",
            "gone", "missing", "disappeared", "vanished", "hidden", "visible", "showing", "mistake", "accident", "accidentally", "oops", "by", "mistakenly",
            "turned", "switched", "disabled", "enabled", "hid", "removed", "deleted", "off", "on");
    /** A word that starts "...in the top corner", "...while i play": more about where or when, not another thing. */
    private static final Set<String> ASIDE = setOf("in", "at", "on", "from", "near", "while", "when", "during", "for", "so", "because", "by", "off",
            "to", "of", "with", "if", "after", "before", "right", "anymore", "any", "again", "back", "please", "pls", "now", "today", "tonight", "forever");

    /**
     * Are the words around the name only filler? "hide the compass in the corner" is, "hide crate key" is not: it names
     * something else (crate keys), so the keystrokes display is not what was meant.
     */
    private static boolean explained(List<String> w, Set<Integer> skip, Found f) {
        for (int i = 0; i < f.start(); i++) {
            String s = w.get(i);
            if (skip.contains(i) || FILLER.contains(s) || NEGATE.contains(s) || NOISE.contains(s) || COMPLAINT.contains(s) || MISSING.contains(s) || PAST.contains(s)) continue;
            if (DESIRE.contains(s) || DISLIKE.contains(s) || REGRET.contains(s)) continue;
            return false;
        }
        boolean aside = false;
        for (int i = f.end(); i < w.size(); i++) {
            String s = w.get(i);
            if (skip.contains(i) || aside) { continue; }
            if (FILLER.contains(s) || NEGATE.contains(s) || NOISE.contains(s) || COMPLAINT.contains(s) || MISSING.contains(s) || PAST.contains(s)
                    || OFF_PARTICLES.contains(s) || ON_PARTICLES.contains(s) || DESIRE.contains(s) || REGRET.contains(s)) continue;
            if (ASIDE.contains(s)) { aside = true; continue; }
            return false;
        }
        return true;
    }

    private static boolean isWeak(String name) {
        List<String> n = norm(name);
        return n.size() == 1 && WEAK_NAMES.contains(n.get(0)) || WEAK_NAMES.contains(String.join(" ", n));
    }

    // ---------------------------------------------------------------- words

    /** Lower-case words of a message: letters and digits only, apostrophes dropped ("don't" is "dont"). */
    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String w : AerionSlang.normalize(s).split("[^a-z0-9]+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    /** Words with a plural "s" removed, so "waypoints" and "waypoint" are the same. */
    static List<String> norm(String s) {
        List<String> out = new ArrayList<>();
        for (String w : tokens(s)) {
            if (NORM_DROP.contains(w)) continue;
            out.add(w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w);
        }
        return out;
    }

    private static boolean startsWith(List<String> w, int at, List<String> phrase) {
        if (at + phrase.size() > w.size()) return false;
        for (int i = 0; i < phrase.size(); i++) if (!w.get(at + i).equals(phrase.get(i))) return false;
        return true;
    }

    private static int indexOf(List<String> w, List<String> phrase) {
        for (int i = 0; i + phrase.size() <= w.size(); i++) if (startsWith(w, i, phrase)) return i;
        return -1;
    }

    private static Set<String> setOf(String... words) {
        return new LinkedHashSet<>(Arrays.asList(words));
    }
}
