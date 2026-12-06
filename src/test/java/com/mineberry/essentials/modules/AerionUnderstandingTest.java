package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mineberry.essentials.modules.AerionIntents.Intent;
import com.mineberry.essentials.modules.AerionIntents.Kind;
import com.mineberry.essentials.modules.AerionIntents.Reading;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What Aerion understands, not which keyword was in the message. */
class AerionUnderstandingTest {

    private static Reading read(String message) {
        return AerionIntents.interpret(message, null).orElseThrow(() -> new AssertionError("not understood: " + message));
    }

    private static void acts(String message, Kind kind, Boolean on, String targetContains) {
        Reading r = read(message);
        assertTrue(r.confidence() >= AerionIntents.SURE, message + " should be done at once, was " + r.confidence());
        assertEquals(kind, r.intent().kind(), message);
        assertEquals(on, r.intent().on(), message);
        assertTrue(r.intent().target().contains(targetContains), message + " -> " + r.intent().target());
    }

    private static void asks(String message, Boolean on, String targetContains) {
        Reading r = read(message);
        assertTrue(r.confidence() >= AerionIntents.MAYBE && r.confidence() < AerionIntents.SURE, message + " should ask first, was " + r.confidence());
        assertEquals(Kind.TOGGLE, r.intent().kind(), message);
        assertEquals(on, r.intent().on(), message);
        assertTrue(r.intent().target().contains(targetContains), message);
    }

    private static void ignores(String message) {
        Optional<Reading> r = AerionIntents.interpret(message, null);
        assertTrue(r.isEmpty() || r.get().confidence() < AerionIntents.MAYBE, message + " is not for Aerion's hands, got " + r);
    }

    // ---------------------------------------------------------------- the many ways to say it

    @Test void switchingVerbsAndIdioms() {
        acts("get rid of the clock", Kind.TOGGLE, false, "clock");
        acts("ditch the watermark", Kind.TOGGLE, false, "watermark");
        acts("kill the armor display", Kind.TOGGLE, false, "armor");
        acts("shut off the fps counter", Kind.TOGGLE, false, "fps");
        acts("stop showing my ping", Kind.TOGGLE, false, "ping");
        acts("bring back the potions", Kind.TOGGLE, true, "potions");
        acts("put the compass back on", Kind.TOGGLE, true, "compass");
        acts("shut up the notifications", Kind.TOGGLE, false, "notifications");
        acts("mute aerion alerts", Kind.TOGGLE, false, "alerts");
    }

    @Test void wishesAndShortForms() {
        acts("i dont want to see my coords anymore", Kind.TOGGLE, false, "coords");
        acts("i want the clock gone", Kind.TOGGLE, false, "clock");
        acts("i want my ping back", Kind.TOGGLE, true, "ping");
        acts("i want to see my fps", Kind.TOGGLE, true, "fps");
        acts("no more keystrokes", Kind.TOGGLE, false, "keystrokes");
        acts("without the watermark", Kind.TOGGLE, false, "watermark");
        acts("compass off", Kind.TOGGLE, false, "compass");
        acts("fps on", Kind.TOGGLE, true, "fps");
        acts("ping hidden", Kind.TOGGLE, false, "ping");
    }

    @Test void politeAndRamblingSentences() {
        acts("could you please turn off the notifications for me", Kind.TOGGLE, false, "notifications");
        acts("would you mind hiding the scoreboard", Kind.TOGGLE, false, "scoreboard");
        acts("hey aerion pls turn on the airdrop helper", Kind.TOGGLE, true, "airdrop helper");
        acts("could you possibly hide the compass for me because it is really bugging me right now", Kind.TOGGLE, false, "compass");
        acts("the fps counter is annoying, remove it", Kind.TOGGLE, false, "fps");
    }

    @Test void typosInTheVerbAndTheName() {
        acts("turn of the compass", Kind.TOGGLE, false, "compass");
        acts("trun off the compass", Kind.TOGGLE, false, "compass");
        acts("dissable the clock", Kind.TOGGLE, false, "clock");
        assertEquals(List.of("hud_compass"), AerionIntents.resolve("compas", List.of(new AerionIntents.Item("hud_compass", "Compass (HUD)"))).stream().map(AerionIntents.Item::id).toList());
        assertEquals(List.of("hud_keystrokes"), AerionIntents.resolve("keystoke display", List.of(new AerionIntents.Item("hud_keystrokes", "Keystrokes / CPS (HUD)", AerionIntents.aliasesFor("hud_keystrokes")))).stream().map(AerionIntents.Item::id).toList());
    }

    @Test void aGuessIsAskedBeforeItIsDone() {
        asks("the compass is so annoying", false, "compass");
        asks("my fps counter is in the way", false, "fps");
        asks("i hate the watermark", false, "watermark");
        asks("i turned off the compass by mistake", true, "compass");
        asks("my compass disappeared", true, "compass");
        asks("where did my clock go", true, "clock");
        asks("i need the coordinates", true, "coordinates");
        asks("kill the compas", false, "compas");   // a typo on a loose verb: say what was understood
    }

    // ---------------------------------------------------------------- negation: the worst bug was doing the opposite

    @Test void notTurningOffMeansLeaveItAlone() {
        for (String m : List.of("dont turn off the compass", "please dont disable safe logout", "never hide the compass", "do not disable send guard",
                "i dont want you to turn off safe logout", "dont hide my coords")) {
            assertEquals(Kind.KEEP, read(m).intent().kind(), m);
        }
        assertEquals("compass", read("dont turn off the compass").intent().target());
    }

    @Test void dontShowMeIsHide() {
        acts("dont show me the compass", Kind.TOGGLE, false, "compass");
    }

    // ---------------------------------------------------------------- questions are not commands

    @Test void howToQuestionsGetAnOfferNotAnAction() {
        for (String m : List.of("how do i turn off the compass", "how can i hide my ping", "is there a way to disable the clock", "can i turn off the watermark")) {
            Reading r = read(m);
            assertEquals(Kind.OFFER, r.intent().kind(), m);
            assertTrue(AerionIntents.parse(m).isEmpty(), "parse() must not act on a question: " + m);
        }
        assertEquals(Boolean.FALSE, read("how do i turn off the compass").intent().on());
    }

    @Test void questionsAndHypotheticalsDoNothing() {
        for (String m : List.of("what does the compass do", "what happens if i turn off safe logout", "if i hide the clock will it come back",
                "how do i undo a ban", "what does undo do", "what should i do to undo a mute", "how do i test an alert", "is the compass on")) {
            ignores(m);
        }
    }

    @Test void undoOnlyWhenYouAskForIt() {
        for (String m : List.of("undo", "undo that", "please undo the last thing", "revert that", "i changed my mind", "take that back", "bring it back")) {
            assertEquals(Kind.UNDO, read(m).intent().kind(), m);
        }
        // naming something is not "undo": it is that thing
        assertEquals(Kind.TOGGLE, read("put the compass back").intent().kind());
    }

    // ---------------------------------------------------------------- never steal a question from the guide

    @Test void generalWordsAreNotCommandsUnlessTheyNameSomething() {
        for (String m : List.of("show me the server ip", "show me legend prices", "show rules", "show me how to claim", "hide my base", "clear chat", "delete chat",
                "turn left", "kill the zombie", "drop the items", "stop lag", "stop spamming", "mute eli for spam", "mute command for spam",
                "i want to buy legend", "i want a refund", "i dont want to pay", "how much is legend", "hello", "thanks", "show me the time",
                "show me clans", "hide pvp", "hide crate key", "what servers is the council on")) {
            ignores(m);
        }
    }

    @Test void anExtraWordIsNotSilentlyDropped() {
        // "game mode" is not the Tournament Mode module just because both say "mode"
        Reading r = read("turn off game mode");
        assertEquals("game mode", r.intent().target());
        assertTrue(AerionIntents.resolve("game mode", List.of(new AerionIntents.Item("tournament_mode", "Tournament Mode", "tourney mode"))).isEmpty());
    }

    // ---------------------------------------------------------------- lists, waypoints

    @Test void listsAndWaypoints() {
        assertEquals(Kind.LIST_MODULES, read("what modules are on").intent().kind());
        assertEquals(Kind.LIST_MODULES, read("which features are enabled").intent().kind());
        assertEquals(Kind.LIST_MODULES, read("whats on").intent().kind());
        ignores("what servers is the council on");
        assertEquals(Kind.LIST_WAYPOINTS, read("show my waypoints").intent().kind());
        assertEquals(Kind.WAYPOINT_REMOVE, read("get rid of my base waypoint").intent().kind());
        assertEquals("base", read("get rid of my base waypoint").intent().target());
        assertEquals(Kind.WAYPOINT_REMOVE_ALL, read("clear all my waypoints").intent().kind());
        assertEquals(new Intent(Kind.TOGGLE, Boolean.TRUE, "waypoints"), read("show waypoints").intent());
    }

    @Test void yesAndNoAreMoreRelaxed() {
        for (String s : List.of("go ahead", "yes please", "do it", "yeah sure")) assertTrue(AerionIntents.isYes(s), s);
        for (String s : List.of("no thanks", "leave it", "nah", "keep it")) assertTrue(AerionIntents.isNo(s), s);
        assertFalse(AerionIntents.isYes("go away"));
        assertFalse(AerionIntents.isNo("no one knows the rules"));
    }

    @Test void findNamedIsStrict() {
        assertEquals("hud_compass", AerionIntents.findNamed("the compass", null).orElseThrow().id());
        assertTrue(AerionIntents.findNamed("pvp", null).isEmpty());    // a common word
        assertTrue(AerionIntents.findNamed("mode", null).isEmpty());   // only part of a name
        assertTrue(AerionIntents.findNamed("chat", null).isEmpty());   // fits several things
    }

    // ---------------------------------------------------------------- questions about the game

    @Test void stateAndPerformanceQuestions() {
        assertEquals(new AerionQuery.Query(AerionQuery.Kind.STATE, "compass"), AerionQuery.parse("is the compass on").orElseThrow());
        assertEquals(new AerionQuery.Query(AerionQuery.Kind.STATE, "safe logout"), AerionQuery.parse("is safe logout enabled").orElseThrow());
        assertEquals(AerionQuery.Kind.STATE, AerionQuery.parse("is my ping showing").orElseThrow().kind());
        assertEquals(AerionQuery.Kind.PING, AerionQuery.parse("whats my ping").orElseThrow().kind());
        assertEquals(AerionQuery.Kind.PERFORMANCE, AerionQuery.parse("is my game lagging").orElseThrow().kind());
        assertEquals(AerionQuery.Kind.PERFORMANCE, AerionQuery.parse("why is my game laggy").orElseThrow().kind());
        assertEquals(AerionQuery.Kind.WHERE_AM_I, AerionQuery.parse("which dimension am i in").orElseThrow().kind());
        assertEquals(new AerionQuery.Query(AerionQuery.Kind.DISTANCE, "spawn"), AerionQuery.parse("how far am i from spawn").orElseThrow());
        // the server lagging is /gc, general talk about ping or lag is the guide's
        assertTrue(AerionQuery.parse("is the server lagging").isEmpty());
        assertTrue(AerionQuery.parse("high ping").isEmpty());
        assertTrue(AerionQuery.parse("lag").isEmpty());
    }

    @Test void performanceVerdict() {
        assertTrue(AerionQuery.performance(240, 30).contains("smooth"));
        assertTrue(AerionQuery.performance(20, 30).contains("your side"));
        assertTrue(AerionQuery.performance(200, 300).contains("connection"));
        assertTrue(AerionQuery.performance(15, 400).startsWith("You're getting 15 FPS with 400 ms ping"));
        assertTrue(AerionQuery.performance(120, null).startsWith("You're getting 120 FPS. "));
    }

    // ---------------------------------------------------------------- airdrop: only the live status runs /airdrop on the server

    @Test void onlyLiveQuestionsRunTheAirdropCommand() {
        for (String m : List.of("airdrop", "airdrop info", "when is the next air drop?", "is there an airdrop right now", "where is the airdrop",
                "airdrop coords", "set a waypoint for the airdrop", "how long until the airdrop", "tell me the airdrop status")) {
            assertTrue(AirdropParser.wantsLiveInfo(m), m);
        }
        for (String m : List.of("what is an airdrop", "what are airdrops", "are airdrops worth it", "how do i turn off the airdrop helper",
                "what does the airdrop helper do", "how do airdrops work", "what loot is in airdrops", "is airdrop pvp", "how much is legend rank")) {
            assertFalse(AirdropParser.wantsLiveInfo(m), m);
        }
    }

    // ---------------------------------------------------------------- answering "which one?" and following up

    @Test void answeringWhichOne() {
        assertEquals(AerionIntents.ALL, AerionIntents.choiceIndex("all of them", 3));
        assertEquals(AerionIntents.ALL, AerionIntents.choiceIndex("both", 2));
        assertEquals(1, AerionIntents.choiceIndex("the second one", 3));
        assertEquals(1, AerionIntents.choiceIndex("2", 3));
        assertEquals(2, AerionIntents.choiceIndex("the last one", 3));
        assertEquals(0, AerionIntents.choiceIndex("1st", 3));
        assertEquals(AerionIntents.NONE, AerionIntents.choiceIndex("7", 3));
        assertEquals(AerionIntents.NONE, AerionIntents.choiceIndex("hide fps", 3));   // a new sentence, not an answer
    }

    @Test void followUpsReuseWhatWasJustDone() {
        for (String m : List.of("and the clock too", "also clock", "same for the clock", "do the same for the clock", "clock as well")) {
            assertEquals(Optional.of("clock"), AerionIntents.sameFor(m, null), m);
        }
        assertTrue(AerionIntents.sameFor("and what is the compass", null).isEmpty());
        assertTrue(AerionIntents.sameFor("and on anarchy", null).isEmpty());
        assertTrue(AerionIntents.sameFor("and the legend rank too", null).isEmpty());
        assertTrue(AerionIntents.sameFor("hide the clock too", null).isEmpty());   // has its own verb
    }

    // ---------------------------------------------------------------- the real guide

    @Test void everydayWordingReachesTheRightGuideEntry() {
        com.mineberry.essentials.AerionBrain brain = com.mineberry.essentials.AerionBrain.forServer("mineberry");
        assertTrue(brain.answer("how do i stop people from stealing my stuff").contains("/rg claim"));
        assertTrue(brain.answer("what are the server's addresses so i can join").contains("mc.mineberry.org"));
        assertTrue(brain.answer("how do i make a home so i can teleport back").contains("/sethome"));
        assertTrue(brain.answer("someone destroyed my house what do i do").contains("staff"));
        assertTrue(brain.answer("how do i earn cash quickly").contains("Auction House"));
    }

    // ---------------------------------------------------------------- how people really type

    @Test void slangIsSpelledOut() {
        assertEquals("what is your ip", AerionSlang.normalize("Wat is ur ip"));
        assertEquals("could you hide the compass", AerionSlang.normalize("cud u hide the compass"));
        assertEquals("let me know", AerionSlang.normalize("lemme know"));
        assertEquals("i dont know", AerionSlang.normalize("idk"));
        // not slang: commands, bang-commands, letters glued to numbers
        assertEquals("/u 5", AerionSlang.normalize("/u 5"));
        assertEquals("!u", AerionSlang.normalize("!u"));
        assertEquals("u2", AerionSlang.normalize("u2"));
    }

    @Test void slangReachesTheCommandReaderAndTheGuide() {
        acts("cud u hide my fps", Kind.TOGGLE, false, "fps");
        acts("plz turn off ur compass", Kind.TOGGLE, false, "compass");
        assertEquals(AerionQuery.Kind.DISTANCE, AerionQuery.parse("hw far is home").orElseThrow().kind());
        com.mineberry.essentials.AerionBrain brain = com.mineberry.essentials.AerionBrain.forServer("mineberry");
        assertTrue(brain.answer("whats ur name").contains("Aerion"));
        assertTrue(brain.answer("wat is the ip").contains("mc.mineberry.org"));
    }
}
