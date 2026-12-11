package com.mineberry.essentials;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AerionActionsTest {
    @Test void fabricPrefixDoesNotHideThirdPartyMods() {
        assertTrue(AerionActions.shouldScanMod("fabric-xray", "fabric", false));
        assertTrue(AerionActions.shouldScanMod("fabric-freecam", "fabric", false));
        assertTrue(AerionActions.shouldScanMod("ordinary-mod", "fabric", false));
    }

    @Test void actualBuiltinsAndNestedFabricModulesStayExcluded() {
        assertFalse(AerionActions.shouldScanMod("fabric-api", "fabric", false));
        assertFalse(AerionActions.shouldScanMod("fabric-networking-api-v1", "builtin", false));
        assertFalse(AerionActions.shouldScanMod("fabric-networking-api-v1", "fabric", true));
        assertFalse(AerionActions.shouldScanMod("minecraft", "builtin", false));
        assertFalse(AerionActions.shouldScanMod("java", "builtin", false));
        assertFalse(AerionActions.shouldScanMod("fabricloader", "fabric", false));
    }

    @Test void resourcePackFilterKeepsSuspiciousFabricNames() {
        assertTrue(AerionActions.shouldScanResourcePack("file/fabric-xray.zip"));
        assertTrue(AerionActions.shouldScanResourcePack("fabric-freecam-pack"));
        assertFalse(AerionActions.shouldScanResourcePack("vanilla"));
        assertFalse(AerionActions.shouldScanResourcePack("fabric"));
        assertFalse(AerionActions.shouldScanResourcePack("fabric-api"));
        assertFalse(AerionActions.shouldScanResourcePack("mod/fabric-api"));
        assertFalse(AerionActions.shouldScanResourcePack(null));
    }
}
