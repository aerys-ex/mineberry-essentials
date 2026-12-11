package com.mineberry.essentials.modules;

/** Strong references and identity tracking for one installed window-close callback. */
final class CloseHook<T> {
    private long window;
    private T callback;

    /** Identity, not equals: a callback must never be wrapped as its own predecessor. */
    boolean isMine(T current) {
        return callback != null && callback == current;
    }

    void installed(long window, T callback) {
        if (window == 0L || callback == null) throw new IllegalArgumentException("A callback and window are required");
        this.window = window;
        this.callback = callback;
    }

    long window() {
        return window;
    }

    T callback() {
        return callback;
    }
}
