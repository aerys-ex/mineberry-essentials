package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ServerStatsTest {

    @Test void chatExtrasTimestampsAreStrippedFromStatLines() {
        ServerStats.ParsedLine tps = ServerStats.parseLine("[14:40] TPS: 19.8");
        assertEquals(ServerStats.LineKind.STAT, tps.kind());
        assertEquals("TPS: 19.8", tps.text());

        ServerStats.ParsedLine uptime = ServerStats.parseLine("[14:40:34] Uptime: 2h 3m");
        assertEquals(ServerStats.LineKind.STAT, uptime.kind());
        assertEquals("Uptime: 2h 3m", uptime.text());
    }

    @Test void chatExtrasTimestampsAreStrippedFromDenials() {
        assertEquals(ServerStats.LineKind.DENIAL,
                ServerStats.parseLine("[09:05] You don't have permission").kind());
        assertEquals(ServerStats.LineKind.DENIAL,
                ServerStats.parseLine("[09:05:12] You do not have permission").kind());
    }

    @Test void timestampedPlayerChatIsNeverAGcAnswer() {
        assertEquals(ServerStats.LineKind.IGNORE,
                ServerStats.parseLine("[14:40] <Steve> TPS: 20").kind());
        assertEquals(ServerStats.LineKind.IGNORE,
                ServerStats.parseLine("[14:40] Steve: You don't have permission").kind());
        assertEquals(ServerStats.LineKind.IGNORE,
                ServerStats.parseLine("<Steve> You do not have permission").kind());
        assertEquals(ServerStats.LineKind.IGNORE,
                ServerStats.parseLine("Steve> TPS: 20").kind());
    }

    @Test void unrelatedSystemChatIsIgnored() {
        assertEquals(ServerStats.LineKind.IGNORE, ServerStats.parseLine("[14:40] Welcome back").kind());
        assertEquals(ServerStats.LineKind.IGNORE, ServerStats.parseLine(null).kind());
    }
}
