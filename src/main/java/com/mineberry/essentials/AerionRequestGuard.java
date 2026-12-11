package com.mineberry.essentials;

/**
 * Monotonically increasing identity for one consumer's outstanding Aerion work. Starting another question or clearing
 * the conversation invalidates the previous ticket; completing a ticket also invalidates it, so a duplicate callback
 * cannot complete the same request twice.
 *
 * <p>The screens and {@link AerionTalk} use this on the client thread. Synchronization also makes the exactly-once
 * hand-off safe if a transport invokes a late callback from another thread.</p>
 */
public final class AerionRequestGuard {

    public record Ticket(long generation) {}

    private long generation;

    /** Starts a new generation and invalidates every earlier ticket. */
    public synchronized Ticket begin() {
        return new Ticket(++generation);
    }

    /** Invalidates the outstanding ticket without starting another request (for example, Clear chat). */
    public synchronized void invalidate() {
        generation++;
    }

    /** True once for the current ticket, and false for stale or duplicate callbacks. */
    public synchronized boolean complete(Ticket ticket) {
        if (ticket == null || ticket.generation() != generation) return false;
        generation++;
        return true;
    }
}
