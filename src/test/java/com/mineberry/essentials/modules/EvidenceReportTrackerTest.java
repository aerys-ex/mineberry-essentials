package com.mineberry.essentials.modules;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceReportTrackerTest {
    @TempDir
    Path temp;

    @Test
    void finalShotFinishingFirstWaitsForEarlierWritesAndExportsOnlyOnce() {
        EvidenceReportTracker tracker = new EvidenceReportTracker();
        EvidenceReportTracker.Write earlierImage = tracker.expect(false);
        EvidenceReportTracker.Write earlierLog = tracker.expect(false);
        EvidenceReportTracker.Write finalImage = tracker.expect(true);
        Path earlyFile = temp.resolve("early.png");
        Path finalFile = temp.resolve("final.png");

        assertFalse(tracker.succeeded(finalImage, finalFile, "final", "final where"));
        assertFalse(tracker.claimAutoExport());
        assertEquals(2, tracker.snapshot().outstandingWrites());

        assertFalse(tracker.succeeded(earlierImage, earlyFile, null, "early where"));
        assertTrue(tracker.succeeded(earlierLog, null, "early", null));
        assertTrue(tracker.claimAutoExport());
        assertFalse(tracker.claimAutoExport(), "automatic export must be claimed once");

        assertFalse(tracker.succeeded(finalImage, finalFile, "duplicate", null), "duplicate completion is ignored");
        EvidenceReportTracker.Snapshot snapshot = tracker.snapshot();
        assertEquals(3, snapshot.expectedWrites());
        assertEquals(0, snapshot.outstandingWrites());
        assertEquals(2, snapshot.files().size());
        assertEquals(2, snapshot.lines().size());
        assertEquals("final where", snapshot.lastWhere());
        assertTrue(snapshot.autoExportClaimed());
    }

    @Test
    void failedFinalShotSuppressesAutomaticExport() {
        EvidenceReportTracker tracker = new EvidenceReportTracker();
        EvidenceReportTracker.Write earlier = tracker.expect(false);
        EvidenceReportTracker.Write finalShot = tracker.expect(true);
        Path earlyFile = temp.resolve("early.png");

        assertFalse(tracker.succeeded(earlier, earlyFile, "early", null));
        assertFalse(tracker.failed(finalShot));
        assertFalse(tracker.claimAutoExport());

        EvidenceReportTracker.Snapshot snapshot = tracker.snapshot();
        assertTrue(snapshot.failed());
        assertFalse(snapshot.finalShotSucceeded());
        assertEquals(java.util.List.of(earlyFile), snapshot.files());
        assertEquals(java.util.List.of("early"), snapshot.lines());
    }

    @Test
    void earlierFailureAfterSuccessfulFinalShotSuppressesPartialSuccessExport() {
        EvidenceReportTracker tracker = new EvidenceReportTracker();
        EvidenceReportTracker.Write earlier = tracker.expect(false);
        EvidenceReportTracker.Write finalShot = tracker.expect(true);
        Path finalFile = temp.resolve("final.png");

        assertFalse(tracker.succeeded(finalShot, finalFile, "final", null));
        assertFalse(tracker.failed(earlier));
        assertFalse(tracker.claimAutoExport());

        EvidenceReportTracker.Snapshot snapshot = tracker.snapshot();
        assertTrue(snapshot.failed());
        assertTrue(snapshot.finalShotSucceeded());
        assertEquals(0, snapshot.outstandingWrites());
        assertEquals(java.util.List.of(finalFile), snapshot.files());
        assertEquals(java.util.List.of("final"), snapshot.lines());
    }

    @Test
    void failedExpectedLogWriteAlsoSuppressesAutomaticExport() {
        EvidenceReportTracker tracker = new EvidenceReportTracker();
        EvidenceReportTracker.Write finalImage = tracker.expect(true);
        EvidenceReportTracker.Write finalLog = tracker.expect(false);

        assertFalse(tracker.succeeded(finalImage, temp.resolve("final.png"), null, null));
        assertFalse(tracker.failed(finalLog));
        assertFalse(tracker.claimAutoExport());
        assertTrue(tracker.snapshot().lines().isEmpty());
    }
}
