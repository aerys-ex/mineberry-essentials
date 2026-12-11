package com.mineberry.essentials;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shared guides ({@code mod.json}: how to use MineBerry Essentials, {@code minecraft.json}: general game knowledge)
 * must answer real questions, must not take questions away from a server's own guide, and must not make Aerion
 * guess at things it knows nothing about.
 */
class AerionGuidesTest {

    private final AerionBrain brain = AerionBrain.forServer("mineberry");

    private void assertAnswer(AerionBrain from, String question, String... parts) {
        String answer = from.answer(question);
        for (String part : parts) assertTrue(answer.contains(part), "\"" + question + "\" -> " + answer);
    }

    private void assertAnswer(String question, String... parts) {
        assertAnswer(brain, question, parts);
    }

    private boolean isUnknown(AerionBrain from, String question) {
        AerionBrain.Chat chat = from.newChat(1);
        chat.say(question);
        return chat.wasUnknown();
    }

    @Test
    void knowsItsOwnMod() {
        assertAnswer("what keybinds are there", "Right Control", "Left Alt", "F8");
        assertAnswer("how do i use freelook", "Left Alt");
        assertAnswer("what does left alt do", "camera");
        assertAnswer("how do i set a waypoint", "Press B");
        assertAnswer("what is safe logout", "IN PVP MODE", "I'm safe - unlock");
        assertAnswer("i cant quit the game", "I'm safe - unlock");
        assertAnswer("what is tournament mode", "blocks every command");
        assertAnswer("my commands are blocked", "Tournament Mode", "PvP Command Lock");
        assertAnswer("my message wasnt sent", "Send Guard");
        assertAnswer("how do i take a screenshot", "F2", "clipboard");
        assertAnswer("how do i convert coordinates to nether", "divided by 8");
        assertAnswer("how do i install the mod", "Fabric Loader", "Minecraft 26.1", "Java 25", "modrinth.com");
        String installAnswer = brain.answer("how do i install the mod");
        assertFalse(installAnswer.contains("Minecraft 26.2"), installAnswer);
        assertFalse(installAnswer.contains("Minecraft 1.21.11"), installAnswer);
        assertFalse(installAnswer.contains("Java 21"), installAnswer);
        assertAnswer("what is an airdrop", "Airdrop Helper");
    }

    @Test
    void knowsMinecraftBasics() {
        assertAnswer("how do i make a crafting table", "4 planks");
        assertAnswer("how to make a bed", "3 wool");
        assertAnswer("what do creepers drop", "gunpowder");
        assertAnswer("how to make a furnace", "8 cobblestone");
        assertAnswer("where to find gold", "Y -16");
        assertAnswer("how do i get iron", "Y 16");
        assertAnswer("how to cure a zombie villager", "Weakness", "golden apple");
        assertAnswer("how to summon the wither", "soul sand");
        assertAnswer("how to make a piston", "4 cobblestone");
        assertAnswer("what is the best food", "golden carrots");
        assertAnswer("how high can i build", "319");
    }

    @Test
    void generalAnswersSayTheyAreGeneralMinecraft() {
        assertAnswer("how to make torches", "General Minecraft");
    }

    @Test
    void theSharedGuidesAlsoWorkWhileAGuideIsStillEmpty() {
        AerionBrain peak = AerionBrain.forServer("minepeak");
        assertFalse(peak.isReady());
        assertAnswer(peak, "what keybinds are there", "Right Control");
        assertAnswer(peak, "how do i make a furnace", "8 cobblestone");
        assertTrue(isUnknown(peak, "how much is a rank"), "an empty guide must not guess");
    }

    @Test
    void aServersOwnGuideStillWinsOverTheSharedOnes() {
        assertAnswer("how do i set a home", "/sethome");
        assertAnswer("how much is legend rank", "Survival rank: Legend $39.99");
        assertAnswer("what is the server ip", "mineberry.org");
    }

    @Test
    void craftingIsNotACrateWithATypo() {
        String answer = brain.answer("how do i make a crafting table");
        assertFalse(answer.toLowerCase().contains("crate"), answer);
    }

    @Test
    void aGenericWordAloneDoesNotPickATopic() {
        // "make" fits every question, so it must not offer "make a home" or "make money" for a pancake recipe
        AerionBrain.Chat chat = brain.newChat(1);
        String answer = chat.say("how do i make pancakes");
        assertTrue(chat.wasUnknown(), answer);
        assertFalse(answer.contains("[not sure]"), answer);
    }

    @Test
    void stillAdmitsWhenItDoesNotKnow() {
        for (String question : new String[]{"who won the world cup", "what is bitcoin", "how do i learn python", "how do i cook pasta"}) {
            assertTrue(isUnknown(brain, question), question + " -> " + brain.answer(question));
        }
    }

    @Test
    void honeyAsAPetNameIsStillSmallTalk() {
        assertFalse(brain.answer("hey honey").contains("bee nest"));
        assertAnswer("how do i get honey", "bee nest");
    }
}
