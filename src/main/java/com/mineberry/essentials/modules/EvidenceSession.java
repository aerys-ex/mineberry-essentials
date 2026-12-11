package com.mineberry.essentials.modules;

/** Generation tokens invalidate asynchronous work without discarding the manually exportable latest incident. */
final class EvidenceSession<T> {
    private long generation = 1;
    private T latest;

    synchronized long generation() {
        return generation;
    }

    synchronized T latest() {
        return latest;
    }

    synchronized void latest(T incident) {
        latest = incident;
    }

    /** Starts a new operational session. The latest incident is intentionally retained. */
    synchronized long reset() {
        generation++;
        return generation;
    }

    synchronized boolean isGenerationCurrent(long token) {
        return generation == token;
    }

    synchronized boolean isCurrent(long token, T incident) {
        return generation == token && latest == incident;
    }
}
