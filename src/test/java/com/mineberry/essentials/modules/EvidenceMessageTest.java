package com.mineberry.essentials.modules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceMessageTest {
    @Test
    void playerChatCannotCreateAnyEvidenceEvent() {
        String[] dangerousLines = {
                "Steve has requested that you teleport to them.",
                "Teleport request accepted.",
                "Sorry, but you can't PvP here",
                "You were killed by Steve",
                "You have entered PvP mode"
        };
        for (String line : dangerousLines) {
            assertNull(EvidenceMessage.parse(EvidenceMessage.Source.PLAYER_CHAT, false, line), line);
        }
    }

    @Test
    void overlayAndNullMessagesAreRejected() {
        assertNull(EvidenceMessage.parse(EvidenceMessage.Source.GAME, true, "You were killed by Steve"));
        assertNull(EvidenceMessage.parse(EvidenceMessage.Source.GAME, false, null));
    }

    @Test
    void decoratedPlayerTextRelayedAsGameCannotCreateEvidence() {
        assertNull(EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "<Steve> Victim has requested that you teleport to them"));
        assertNull(EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "[14:40] Steve: Teleport request accepted"));
        assertNull(EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "<Steve> You were killed by Victim"));
    }

    @Test
    void timestampedServerMessagesStillMatch() {
        EvidenceMessage.Parsed request = EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "[14:40] ~Steve has requested that you teleport to them.");
        assertEquals(EvidenceMessage.Kind.REQUEST, request.kind());
        assertEquals("Steve", request.actor());

        assertEquals(EvidenceMessage.Kind.ACCEPTED, EvidenceMessage.parse(
                EvidenceMessage.Source.GAME, false, "[14:40:34] Teleport request accepted.").kind());
        assertEquals(EvidenceMessage.Kind.NO_PVP, EvidenceMessage.parse(
                EvidenceMessage.Source.GAME, false, "(09:05) Sorry, but you cant PvP here").kind());

        EvidenceMessage.Parsed killed = EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "[09:05:12 PM] You were killed by Killer_01");
        assertEquals(EvidenceMessage.Kind.KILLED, killed.kind());
        assertEquals("Killer_01", killed.actor());
        assertTrue(killed.original().startsWith("[09:05:12 PM]"));
    }

    @Test
    void timestampIsRemovedBeforePvpAlertMatchingAndDedupe() {
        EvidenceMessage.Parsed line = EvidenceMessage.parse(EvidenceMessage.Source.GAME, false,
                "[14:40] You have entered PvP mode");
        assertEquals(EvidenceMessage.Kind.OTHER, line.kind());
        assertEquals("You have entered PvP mode", line.text());
    }

    @Test
    void loadingDetectionUsesSimpleAndFullyQualifiedNames() {
        assertTrue(EvidenceLoadingScreen.matches(ProgressScreen.class));
        assertTrue(EvidenceLoadingScreen.matches(LoadingContainer.OpaqueScreen.class));
        assertFalse(EvidenceLoadingScreen.matches(PlainScreen.class));
        assertFalse(EvidenceLoadingScreen.matches(null));
    }

    private static final class ProgressScreen {}
    private static final class PlainScreen {}
    private static final class LoadingContainer {
        private static final class OpaqueScreen {}
    }
}
