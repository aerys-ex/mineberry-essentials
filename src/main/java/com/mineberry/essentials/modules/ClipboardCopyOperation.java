package com.mineberry.essentials.modules;

/** One clipboard operation's retry state. No status is shared with other concurrent copies. */
final class ClipboardCopyOperation {
    enum Outcome { SUCCESS, RETRYABLE_FAILURE, TOOL_MISSING, INTERRUPTED }

    record Result(boolean success, boolean toolMissing, int attempts) {}

    @FunctionalInterface
    interface Attempt {
        Outcome run();
    }

    @FunctionalInterface
    interface Pause {
        void sleep(long milliseconds) throws InterruptedException;
    }

    private ClipboardCopyOperation() {}

    static Result execute(Attempt attempt, long[] retryPausesMs, Pause pause) {
        int attempts = 0;
        Outcome outcome;
        while (true) {
            attempts++;
            outcome = attempt.run();
            if (outcome != Outcome.RETRYABLE_FAILURE || attempts > retryPausesMs.length) break;
            try {
                pause.sleep(retryPausesMs[attempts - 1]);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                outcome = Outcome.INTERRUPTED;
                break;
            }
        }
        return new Result(outcome == Outcome.SUCCESS, outcome == Outcome.TOOL_MISSING, attempts);
    }
}
