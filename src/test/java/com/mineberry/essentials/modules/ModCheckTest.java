package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ModCheckTest {

    @Test void understandsTheRequest() {
        assertTrue(ModCheck.asks("check my mods and resourcepack to see if anything is not allowed"));
        assertTrue(ModCheck.asks("are any of my mods illegal"));
        assertTrue(ModCheck.asks("scan my mods for hacks"));
        assertTrue(ModCheck.asks("is my texture pack allowed"));
        assertTrue(ModCheck.asks("check my resource packs"));
    }

    @Test void generalQuestionsGoToTheGuide() {
        assertFalse(ModCheck.asks("are mods allowed"));
        assertFalse(ModCheck.asks("how do I install mods"));
        assertFalse(ModCheck.asks("what is a resource pack"));
        assertFalse(ModCheck.asks("hide the compass"));
    }

    @Test void statementsAboutModsAreNotRequests() {
        assertFalse(ModCheck.asks("my mods are fine"));
        assertFalse(ModCheck.asks("i think mods are fine"));
        assertFalse(ModCheck.asks("i love this mod"));
        assertFalse(ModCheck.asks("mods are safe"));
    }

    @Test void flagsHackClientsAndXrayPacks() {
        assertEquals(ModCheck.Verdict.BANNED, ModCheck.checkMod("wurst", "Wurst Client").orElseThrow().verdict());
        assertEquals(ModCheck.Verdict.BANNED, ModCheck.checkMod("meteor-client", "Meteor Client").orElseThrow().verdict());
        assertEquals(ModCheck.Verdict.BANNED, ModCheck.checkPack("Xray Ultimate 1.21.zip").orElseThrow().verdict());
    }

    @Test void unnamedModsAskStaffAndBaritoneIsAutomation() {
        assertEquals(ModCheck.Verdict.ASK_STAFF, ModCheck.checkMod("freecam", "Freecam").orElseThrow().verdict());
        assertEquals(ModCheck.Verdict.BANNED, ModCheck.checkMod("baritone", "Baritone").orElseThrow().verdict());
        assertTrue(ModCheck.checkMod("fairplay-freecam", "Fair Play Freecam").isEmpty());
    }

    @Test void xaeroMinimapIsNotNamedInTheRules() {
        assertEquals(ModCheck.Verdict.ASK_STAFF, ModCheck.checkMod("xaerominimap", "Xaero's Minimap").orElseThrow().verdict());
        assertTrue(ModCheck.checkMod("xaerominimap_fair", "Xaero's Minimap - Fair Play Edition").isEmpty());
    }

    @Test void fullbrightIsAllowed() {
        assertTrue(ModCheck.checkMod("fullbright", "Fullbright").isEmpty());
        assertTrue(ModCheck.checkPack("Fullbright.zip").isEmpty());
    }

    @Test void normalModsAndPacksPass() {
        assertTrue(ModCheck.checkMod("sodium", "Sodium").isEmpty());
                assertTrue(ModCheck.checkMod("mineberry_essentials", "MineBerry Essentials").isEmpty());
        assertTrue(ModCheck.checkPack("Faithful 32x.zip").isEmpty());
    }

    @Test void reportSaysWhatWasFound() {
        String clean = ModCheck.report(10, 2, List.of());
        assertTrue(clean.contains("Nothing I know of is against the rules"));
        String bad = ModCheck.report(10, 2, List.of(new ModCheck.Finding("Wurst Client", "hack client", ModCheck.Verdict.BANNED)));
        assertTrue(bad.contains("Not allowed: Wurst Client"));
    }
}
