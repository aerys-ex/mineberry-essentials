package com.mineberry.essentials.modules;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceSessionTest {
    @Test
    void disableAndDisconnectInvalidateWorkButRetainLatestForManualExport() {
        EvidenceSession<Object> session = new EvidenceSession<>();
        Object latest = new Object();
        session.latest(latest);
        long beforeDisable = session.generation();

        EvidenceReportTracker tracker = new EvidenceReportTracker();
        EvidenceReportTracker.Write completed = tracker.expect(false);
        EvidenceReportTracker.Write queuedFinal = tracker.expect(true);
        Path retainedFile = Path.of("retained.png");
        tracker.succeeded(completed, retainedFile, "retained log", "somewhere");

        session.reset(); // onToggled(false)
        tracker.cancel(queuedFinal);
        assertSame(latest, session.latest());
        assertFalse(session.isGenerationCurrent(beforeDisable));
        assertFalse(tracker.claimAutoExport());
        assertEquals(java.util.List.of(retainedFile), tracker.snapshot().files());
        assertEquals(java.util.List.of("retained log"), tracker.snapshot().lines());

        long beforeDisconnect = session.generation();
        session.reset(); // JOIN / DISCONNECT use this same invalidation
        assertSame(latest, session.latest());
        assertFalse(session.isGenerationCurrent(beforeDisconnect));
        assertTrue(session.isCurrent(session.generation(), latest));
    }

    @Test
    void staleAnnouncementIsRejectedWhenGenerationOrLatestChanges() {
        EvidenceSession<String> session = new EvidenceSession<>();
        session.latest("first");
        long token = session.generation();
        assertTrue(session.isCurrent(token, "first"));

        session.reset();
        assertFalse(session.isCurrent(token, "first"));
        long newToken = session.generation();
        session.latest("second");
        assertFalse(session.isCurrent(newToken, "first"), "old incident is no longer latest");
        assertTrue(session.isCurrent(newToken, "second"));
    }
}
