package com.mineberry.essentials.modules;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text-speak and quick typing, turned into the words Aerion's matchers know: "wat r the rules" is not a different question
 * from "what are the rules". Used by both the command reader and the guide, so they hear the same thing. Only whole words
 * are changed, and only ones that cannot be anything else in a chat about the server.
 */
public final class AerionSlang {

    private static final Map<String, String> WORDS = Map.ofEntries(
            Map.entry("wat", "what"), Map.entry("wut", "what"), Map.entry("wht", "what"), Map.entry("watt", "what"),
            Map.entry("hw", "how"), Map.entry("hpw", "how"), Map.entry("abt", "about"), Map.entry("bout", "about"),
            Map.entry("ur", "your"), Map.entry("u", "you"), Map.entry("cud", "could"), Map.entry("cld", "could"),
            Map.entry("shud", "should"), Map.entry("wud", "would"), Map.entry("wanna", "want to"), Map.entry("gonna", "going to"),
            Map.entry("lemme", "let me"), Map.entry("gimme", "give me"), Map.entry("dunno", "dont know"), Map.entry("idk", "i dont know"),
            Map.entry("rn", "right now"), Map.entry("plss", "please"), Map.entry("plzz", "please"), Map.entry("pleaze", "please"),
            Map.entry("wen", "when"), Map.entry("whn", "when"), Map.entry("whr", "where"), Map.entry("wher", "where"),
            Map.entry("hlp", "help"), Map.entry("rnk", "rank"), Map.entry("rnks", "ranks"), Map.entry("srvr", "server"),
            Map.entry("tmrw", "tomorrow"), Map.entry("thru", "through"));

    private static final Pattern WORD = Pattern.compile("[a-z]+");

    private AerionSlang() {}

    /** The message with its slang spelled out. Lower case, apostrophes removed; other characters are kept. */
    public static String normalize(String message) {
        if (message == null) return "";
        String lower = message.toLowerCase(Locale.ROOT).replace("'", "").replace("\u2019", "");
        Matcher m = WORD.matcher(lower);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            // a letter run glued to a digit or a slash ("u2", "/u") is not slang
            int before = m.start() - 1, after = m.end();
            boolean glued = (before >= 0 && (Character.isDigit(lower.charAt(before)) || lower.charAt(before) == '/' || lower.charAt(before) == '!'))
                    || (after < lower.length() && Character.isDigit(lower.charAt(after)));
            String to = glued ? null : WORDS.get(m.group());
            m.appendReplacement(out, Matcher.quoteReplacement(to == null ? m.group() : to));
        }
        m.appendTail(out);
        return out.toString();
    }
}
