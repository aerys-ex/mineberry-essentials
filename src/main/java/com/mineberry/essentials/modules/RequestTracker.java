package com.mineberry.essentials.modules;

/**
 * Identity and exactly-once hand-off for one replaceable asynchronous request.
 *
 * <p>This helper deliberately does not invoke callbacks. Callers guard it with their existing lock, detach an entry,
 * release that lock, and only then complete the callback. A timeout, replacement, or disconnect can therefore never
 * complete the same entry twice.</p>
 */
public final class RequestTracker<T> {

    public record Entry<T>(long id, T value) {}
    public record Start<T>(Entry<T> current, Entry<T> previous) {}

    private long generation;
    private Entry<T> active;

    /** Installs a new request and returns both its identity and the replaced request, if any. */
    public Start<T> start(T value) {
        Entry<T> previous = active;
        Entry<T> current = new Entry<>(++generation, value);
        active = current;
        return new Start<>(current, previous);
    }

    /** The active entry, or null. Its identity must be checked again when detaching it. */
    public Entry<T> active() {
        return active;
    }

    /** Detaches {@code id} only if it is still active; stale timeout/answer attempts return null. */
    public Entry<T> complete(long id) {
        if (active == null || active.id() != id) return null;
        Entry<T> completed = active;
        active = null;
        return completed;
    }

    /** Detaches whichever request is active (replacement cleanup or disconnect). */
    public Entry<T> cancel() {
        Entry<T> cancelled = active;
        active = null;
        return cancelled;
    }
}
