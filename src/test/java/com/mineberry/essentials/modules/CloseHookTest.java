package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CloseHookTest {
    @Test void identityPreventsSelfChainingAcrossTicksAndWindows() {
        CloseHook<Object> hook = new CloseHook<>();
        Object ours = new Object();
        Object foreign = new Object();

        assertFalse(hook.isMine(ours));
        hook.installed(10, ours);
        assertTrue(hook.isMine(ours));
        assertFalse(hook.isMine(foreign));
        assertFalse(hook.isMine(null));

        hook.installed(20, ours);
        assertTrue(hook.isMine(ours), "a recreated window can reuse our callback without another wrapper");
        assertSame(ours, hook.callback());
        assertEqualsWindow(20, hook);
    }

    private static void assertEqualsWindow(long expected, CloseHook<?> hook) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, hook.window());
    }
}
