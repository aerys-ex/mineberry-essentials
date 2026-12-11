package com.mineberry.essentials.modules;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Incident-local write accounting. All methods return decisions/data only; callers perform export and other callbacks
 * after leaving these synchronized methods.
 */
final class EvidenceReportTracker {
    static final class Write {
        private final long sequence;

        private Write(long sequence) {
            this.sequence = sequence;
        }
    }

    record Snapshot(List<Path> files, List<String> lines, String lastWhere, int expectedWrites,
                    int outstandingWrites, boolean failed, boolean finalShotSucceeded,
                    boolean autoExportClaimed) {}

    private final Map<Write, Boolean> outstanding = new HashMap<>();
    private final List<Path> files = new ArrayList<>();
    private final List<String> lines = new ArrayList<>();
    private String lastWhere;
    private long lastWhereSequence;
    private int expectedWrites;
    private boolean sawFinalShot;
    private boolean finalShotSucceeded;
    private boolean failed;
    private boolean cancelled;
    private boolean autoExportClaimed;

    synchronized Write expect(boolean finalShot) {
        Write write = new Write(++expectedWrites);
        outstanding.put(write, finalShot);
        if (finalShot) sawFinalShot = true;
        return write;
    }

    /** Records only artifacts whose actual writes succeeded. Returns true when the last required write settled cleanly. */
    synchronized boolean succeeded(Write write, Path file, String logLine, String where) {
        Boolean finalShot = outstanding.remove(write);
        if (finalShot == null) return false;
        if (file != null) files.add(file);
        if (logLine != null) lines.add(logLine);
        if (where != null && write.sequence > lastWhereSequence) {
            lastWhere = where;
            lastWhereSequence = write.sequence;
        }
        if (finalShot) finalShotSucceeded = true;
        return ready() && !autoExportClaimed;
    }

    /** Any expected-write failure permanently suppresses automatic partial-success export for this incident. */
    synchronized boolean failed(Write write) {
        Boolean finalShot = outstanding.remove(write);
        if (finalShot == null) return false;
        failed = true;
        return ready() && !autoExportClaimed;
    }

    /** Cancellation is not an IO failure, but also never makes an incident eligible for automatic export. */
    synchronized void cancel(Write write) {
        if (write != null && outstanding.remove(write) != null) cancelled = true;
    }

    synchronized boolean claimAutoExport() {
        if (!ready() || autoExportClaimed) return false;
        autoExportClaimed = true;
        return true;
    }

    synchronized Snapshot snapshot() {
        return new Snapshot(new ArrayList<>(files), new ArrayList<>(lines), lastWhere, expectedWrites,
                outstanding.size(), failed, finalShotSucceeded, autoExportClaimed);
    }

    private boolean ready() {
        return outstanding.isEmpty() && sawFinalShot && finalShotSucceeded && !failed && !cancelled;
    }
}
