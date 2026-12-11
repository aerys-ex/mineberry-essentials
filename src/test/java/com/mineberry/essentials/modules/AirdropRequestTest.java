package com.mineberry.essentials.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AirdropRequestTest {

    private static void apply(AirdropParser.State state, String line, long now) {
        state.apply(AirdropParser.parse(line).orElseThrow(() -> new AssertionError(line)), now);
    }

    @Test void responseAndConvertedWaypointUseOneImmutableSnapshot() {
        AirdropParser.State state = new AirdropParser.State();
        long now = 10_000;
        apply(state, "Airdrop Information", now);
        apply(state, "Status: Preparing!", now);
        apply(state, "Level: Hard", now);
        apply(state, "Location: X: 800, Y: 64, Z: -1600", now);
        apply(state, "Time to spawn 2 min!", now);
        AirdropResponse response = AirdropResponse.capture(41, state, now, true, CoordConvert.Dim.NETHER, true);

        // A newer server block must not alter the answer, conversion, or insertion for request 41.
        apply(state, "Airdrop Information", now + 1);
        apply(state, "Status: Waiting", now + 1);
        apply(state, "Location: X: 80, Y: 10, Z: 90", now + 1);

        assertEquals(41, response.requestId());
        assertEquals("Hard", response.level());
        assertTrue(response.live());
        assertTrue(response.answer().contains("X: 800, Y: 64, Z: -1600"), response.answer());
        CoordConvert.Result converted = CoordConvert.convert(
                new CoordConvert.Request(response.convertTo(), response.x(), response.y(), response.z(), false, false),
                CoordConvert.Dim.OVERWORLD, response.x(), response.y(), response.z());
        AirdropWaypointRules.Target target = response.convertedWaypoint(converted);
        assertEquals(new AirdropWaypointRules.Target("Airdrop Nether (Hard)", 100, 64, -200,
                CoordConvert.Dim.NETHER.id), target);
    }

    @Test void ordinaryWaypointComesFromTheResponseAndIsExplicitlyOverworld() {
        AirdropParser.State state = new AirdropParser.State();
        apply(state, "Airdrop Information", 0);
        apply(state, "Status: Spawned", 0);
        apply(state, "Level: Easy", 0);
        apply(state, "Location: X: -40, Y: 65, Z: 72", 0);
        AirdropResponse response = AirdropResponse.capture(7, state, 0, true, null, true);

        apply(state, "Airdrop Information", 1);
        apply(state, "Location: X: 999, Y: 1, Z: 999", 1);

        assertEquals(new AirdropWaypointRules.Target("Airdrop (Easy)", -40, 65, 72,
                CoordConvert.Dim.OVERWORLD.id), response.normalWaypoint());
    }

    @Test void timedOutRequestCannotUseStaleLivenessForInsertion() {
        AirdropParser.State state = new AirdropParser.State();
        apply(state, "Airdrop Information", 0);
        apply(state, "Status: Spawned", 0);
        apply(state, "Location: X: 1, Y: 2, Z: 3", 0);
        AirdropResponse response = AirdropResponse.capture(8, state, 4_000, true, CoordConvert.Dim.NETHER, false);

        assertEquals(AirdropResponse.NO_ANSWER, response.answer());
        assertFalse(response.gotLine());
        assertFalse(response.live());
        assertFalse(response.shouldMark());
    }

    @Test void sameLocationChecksIncludeDimension() {
        assertTrue(AirdropWaypointRules.sameNormalAt("Airdrop (Easy)", CoordConvert.Dim.OVERWORLD.id,
                10, 64, 20, 10, 64, 20));
        assertFalse(AirdropWaypointRules.sameNormalAt("Airdrop (Easy)", CoordConvert.Dim.NETHER.id,
                10, 64, 20, 10, 64, 20), "same XYZ in the Nether is not an Overworld airdrop");
        assertFalse(AirdropWaypointRules.sameNormalAt("Airdrop Nether (Easy)", CoordConvert.Dim.OVERWORLD.id,
                10, 64, 20, 10, 64, 20), "converted waypoints are a different kind");
    }

    @Test void replacementPreservesOtherWaypointKindsAndDimensions() {
        assertTrue(AirdropWaypointRules.removesNormal("Airdrop"));
        assertTrue(AirdropWaypointRules.removesNormal("Airdrop (Easy)"));
        assertFalse(AirdropWaypointRules.removesNormal("Airdrop Nether (Easy)"));
        assertFalse(AirdropWaypointRules.removesNormal("Airdrop Overworld (Easy)"));

        assertTrue(AirdropWaypointRules.removesConverted("Airdrop Nether (Easy)",
                CoordConvert.Dim.NETHER.id, CoordConvert.Dim.NETHER));
        assertFalse(AirdropWaypointRules.removesConverted("Airdrop Nether (Easy)",
                CoordConvert.Dim.OVERWORLD.id, CoordConvert.Dim.NETHER));
        assertFalse(AirdropWaypointRules.removesConverted("Airdrop Overworld (Easy)",
                CoordConvert.Dim.NETHER.id, CoordConvert.Dim.NETHER));
        assertFalse(AirdropWaypointRules.removesConverted("Airdrop (Easy)",
                CoordConvert.Dim.NETHER.id, CoordConvert.Dim.NETHER));
    }
}
