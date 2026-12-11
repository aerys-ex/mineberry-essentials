package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestTrackerTest {

    @Test void replacementCompletesAOnceAndDoesNotDetachB() {
        RequestTracker<String> requests = new RequestTracker<>();
        List<String> completions = new ArrayList<>();
        RequestTracker.Start<String> a = requests.start("A");
        RequestTracker.Start<String> b = requests.start("B");
        assertNotEquals(a.current().id(), b.current().id());
        assertSame(a.current(), b.previous());

        // The module invokes this after releasing its lock.
        completions.add(b.previous().value() + ":cancelled");
        assertNull(requests.complete(a.current().id()), "A's late timeout cannot complete A again or detach B");
        RequestTracker.Entry<String> answered = requests.complete(b.current().id());
        completions.add(answered.value() + ":answered");
        assertNull(requests.cancel());

        assertEquals(List.of("A:cancelled", "B:answered"), completions);
    }

    @Test void timeoutThenDisconnectCompletesExactlyOnce() {
        RequestTracker<String> requests = new RequestTracker<>();
        List<String> completions = new ArrayList<>();
        RequestTracker.Entry<String> request = requests.start("request").current();

        RequestTracker.Entry<String> timeout = requests.complete(request.id());
        if (timeout != null) completions.add(timeout.value() + ":timeout");
        RequestTracker.Entry<String> disconnect = requests.cancel();
        if (disconnect != null) completions.add(disconnect.value() + ":disconnect");

        assertEquals(List.of("request:timeout"), completions);
    }

    @Test void disconnectThenTimeoutCompletesExactlyOnce() {
        RequestTracker<String> requests = new RequestTracker<>();
        List<String> completions = new ArrayList<>();
        RequestTracker.Entry<String> request = requests.start("request").current();

        RequestTracker.Entry<String> disconnect = requests.cancel();
        if (disconnect != null) completions.add(disconnect.value() + ":disconnect");
        RequestTracker.Entry<String> timeout = requests.complete(request.id());
        if (timeout != null) completions.add(timeout.value() + ":timeout");

        assertEquals(List.of("request:disconnect"), completions);
    }
}
