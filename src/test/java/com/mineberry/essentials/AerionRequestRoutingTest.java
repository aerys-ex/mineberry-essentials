package com.mineberry.essentials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mineberry.essentials.modules.AirdropParser;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AerionRequestRoutingTest {
    private static final AtomicInteger IDS = new AtomicInteger();

    private static String server() {
        return "request-test-" + IDS.incrementAndGet();
    }

    @Test void fullScreenReplacementIgnoresTheOldCancellation() {
        AerionRequestGuard local = new AerionRequestGuard();
        String server = server();
        AerionRequestGuard.Ticket localA = local.begin();
        AerionRequestGuard.Ticket sharedA = AerionTalk.beginRequest(server);
        AerionRequestGuard.Ticket localB = local.begin();
        AerionRequestGuard.Ticket sharedB = AerionTalk.beginRequest(server);
        boolean[] waiting = {true};

        // AerionScreen.serverAnswer's ordering: local identity first, then the shared conversation identity.
        Runnable oldCancellation = () -> {
            if (!local.complete(localA)) return;
            waiting[0] = false;
            AerionTalk.completeRequest(server, sharedA);
        };
        oldCancellation.run();

        assertTrue(waiting[0], "A's cancellation must not clear B's waiting indicator");
        assertTrue(local.complete(localB));
        assertTrue(AerionTalk.completeRequest(server, sharedB));
        assertFalse(local.complete(localA), "A remains stale after B completes");
    }

    @Test void sharedPathSuppressesStaleTextButReleasesTheMiniWait() {
        String server = server();
        AerionRequestGuard mini = new AerionRequestGuard();
        AerionRequestGuard.Ticket local = mini.begin();
        AerionRequestGuard.Ticket old = AerionTalk.beginRequest(server);
        int originalMessages = AerionTalk.session(server).messages().size();
        AerionTalk.beginRequest(server); // a newer full-screen or !aerion question
        List<String> answers = new ArrayList<>();
        boolean[] waiting = {true};

        AerionTalk.finishRequest(server, old, "stale", answers::add, () -> {
            if (mini.complete(local)) waiting[0] = false;
        });

        assertTrue(answers.isEmpty());
        assertFalse(waiting[0]);
        assertEquals(originalMessages, AerionTalk.session(server).messages().size(), "stale text was not appended");
    }

    @Test void clearChatInvalidatesLocalAndSharedCallbacks() {
        String server = server();
        AerionRequestGuard full = new AerionRequestGuard();
        AerionRequestGuard.Ticket local = full.begin();
        AerionRequestGuard.Ticket shared = AerionTalk.beginRequest(server);
        int originalMessages = AerionTalk.session(server).messages().size();
        full.invalidate();
        AerionTalk.invalidateRequests(server);
        List<String> answers = new ArrayList<>();

        AerionTalk.finishRequest(server, shared, "late answer", answers::add, () -> {});

        assertFalse(full.complete(local));
        assertTrue(answers.isEmpty());
        assertEquals(originalMessages, AerionTalk.session(server).messages().size(), "cleared chat stayed cleared");
    }

    @Test void currentSharedAnswerStillCompletes() {
        String server = server();
        AerionRequestGuard.Ticket current = AerionTalk.beginRequest(server);
        List<String> answers = new ArrayList<>();
        AerionTalk.finishRequest(server, current, "fresh", answers::add, () -> {
            throw new AssertionError("current request was cancelled");
        });
        assertEquals(List.of("fresh"), answers);
        assertEquals("fresh", AerionTalk.session(server).messages().get(AerionTalk.session(server).messages().size() - 1).text());
        AerionTalk.finishRequest(server, current, "duplicate", answers::add, () -> {});
        assertEquals(List.of("fresh"), answers, "a duplicate callback cannot complete twice");
    }

    @Test void liveRoutingLeavesInformationalAirdropQuestionsOffline() {
        assertTrue(AirdropParser.asksAboutAirdrop("what is an airdrop?"));
        assertFalse(AirdropParser.wantsLiveInfo("what is an airdrop?"));
        assertFalse(AirdropParser.wantsLiveInfo("how do I turn off the airdrop helper?"));

        String convert = "fetch airdrop coords, convert them to nether and add a waypoint";
        assertTrue(AirdropParser.wantsLiveInfo(convert));
        assertTrue(AirdropParser.wantsWaypoint(convert));
        assertTrue(AirdropParser.wantsConvert(convert));
    }
}
