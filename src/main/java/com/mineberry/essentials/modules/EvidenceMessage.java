package com.mineberry.essentials.modules;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Trusted, non-overlay server text at the boundary of the evidence recorder. */
final class EvidenceMessage {
    enum Source { GAME, PLAYER_CHAT }
    enum Kind { REQUEST, ACCEPTED, NO_PVP, KILLED, OTHER }

    /**
     * @param text timestamp-free text used for matching and duplicate suppression
     * @param original the original server line, retained in evidence logs
     */
    record Parsed(Kind kind, String actor, String text, String original) {}

    private static final Pattern TIME_TAG = Pattern.compile(
            "^(?:\\[\\s*\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:[AaPp][Mm])?\\s*\\]"
                    + "|\\(\\s*\\d{1,2}:\\d{2}(?::\\d{2})?\\s*\\))\\s*");
    private static final Pattern REQUEST = Pattern.compile(
            "~?(\\w{1,16}) has requested that you teleport to them", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCEPTED = Pattern.compile("Teleport request accepted", Pattern.CASE_INSENSITIVE);
    private static final Pattern NO_PVP = Pattern.compile("Sorry, but you can'?t PvP here", Pattern.CASE_INSENSITIVE);
    private static final Pattern KILLED = Pattern.compile("You were killed by (\\w{1,16})", Pattern.CASE_INSENSITIVE);

    private EvidenceMessage() {}

    /** Player chat and overlay/action-bar text are deliberately not evidence sources. */
    static Parsed parse(Source source, boolean overlay, String line) {
        if (source != Source.GAME || overlay || line == null) return null;
        String text = TIME_TAG.matcher(line).replaceFirst("");
        Parsed parsed;
        Matcher m = REQUEST.matcher(text);
        if (m.find()) parsed = new Parsed(Kind.REQUEST, m.group(1), text, line);
        else if (ACCEPTED.matcher(text).find()) parsed = new Parsed(Kind.ACCEPTED, null, text, line);
        else if (NO_PVP.matcher(text).find()) parsed = new Parsed(Kind.NO_PVP, null, text, line);
        else {
            m = KILLED.matcher(text);
            parsed = m.find() ? new Parsed(Kind.KILLED, m.group(1), text, line)
                    : new Parsed(Kind.OTHER, null, text, line);
        }
        // Some servers relay decorated player text as GAME messages too. Reject sender-shaped lines for state-changing
        // evidence events, while leaving OTHER available for the separate server-notice PvP matcher and its labels.
        if (parsed.kind() != Kind.OTHER && TournamentParser.looksLikePlayerChat(text)) return null;
        return parsed;
    }
}
