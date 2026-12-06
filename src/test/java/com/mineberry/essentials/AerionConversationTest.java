package com.mineberry.essentials;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Follow-ups against the real MineBerry guide: Aerion keeps track of what the talk is about. */
class AerionConversationTest {

    private static AerionBrain.Chat chat() {
        return AerionBrain.forServer("mineberry").newChat(1);
    }

    @Test void comparingMeansAllOfThatKindNotTheLastOneMentioned() {
        AerionBrain.Chat c = chat();
        c.say("how much is legend on survival");
        c.say("and hero");
        c.say("what about avenger");
        String cheapest = c.say("which is cheapest");
        assertTrue(cheapest.contains("Cheapest Survival rank") && cheapest.contains("Silver"), cheapest);
    }

    @Test void anOpenerDoesNotSwallowTheFollowUp() {
        AerionBrain.Chat c = chat();
        c.say("how much is hero");
        String a = c.say("ok and anarchy");
        assertTrue(a.contains("Anarchy rank: Hero"), a);
    }

    @Test void itMeansTheRankTalkedAbout() {
        AerionBrain.Chat c = chat();
        c.say("how much is avenger on survival");
        String a = c.say("what does it give");
        assertTrue(a.startsWith("Avenger (Survival) perks"), a);
    }

    @Test void withNoRankInMindAerionAsksInsteadOfPickingOne() {
        AerionBrain.Chat c = chat();
        String ask = c.say("what does it give");
        assertTrue(ask.startsWith("Which rank do you mean?"), ask);
        assertTrue(c.say("avenger").startsWith("Avenger (Survival) perks"));
    }

    @Test void vagueFollowUpsGoBackToTheLastTopic() {
        AerionBrain.Chat c = chat();
        c.say("how do i set a home");
        assertTrue(c.say("how many can i have").contains("/sethome"));
        AerionBrain.Chat d = chat();
        d.say("i got scammed");
        assertTrue(d.say("what do i do").contains("Staff"));
    }

    @Test void aPronounRuleQuestionStaysOnTheLastPunishment() {
        AerionBrain.Chat c = chat();
        c.say("what happens if i xray");
        String a = c.say("is it bannable");
        assertTrue(a.contains("xray") && a.contains("ban 180d"), a);
    }

    @Test void aComparisonCanBeNarrowedToTheSecondOne() {
        AerionBrain.Chat c = chat();
        c.say("which is better, legend or hero");
        String a = c.say("the second one");
        assertTrue(a.startsWith("Hero (Survival) perks"), a);
    }
}
