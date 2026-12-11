package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SafeLogoutModuleTest {
    private static final Pattern ENTERED = Pattern.compile("entered pvp mode", Pattern.CASE_INSENSITIVE);

    @Test void chatExtrasTimestampDoesNotHideServerCombatNotice() {
        assertTrue(SafeLogoutModule.matchesServerNotice(ENTERED, "[14:40] You've entered PvP mode!"));
        assertTrue(SafeLogoutModule.matchesServerNotice(ENTERED, "[14:40] [PvP] » You've entered PvP mode!"));
    }

    @Test void timestampedPlayerChatStillCannotStartCombat() {
        assertFalse(SafeLogoutModule.matchesServerNotice(ENTERED, "[14:40] <Steve> You've entered PvP mode!"));
        assertFalse(SafeLogoutModule.matchesServerNotice(ENTERED, "[14:40] Steve: entered pvp mode"));
    }
}
