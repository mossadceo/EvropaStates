package me.evropa.states.integrations;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldGuardIntegrationSourceTest {

    @Test
    void seaTerritoriesUsePolygonalCircleRegions() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/WorldGuardIntegration.java"));

        assertTrue(source.contains("createCircularPolygonRegion"));
        assertTrue(source.contains("ProtectedPolygonalRegion"));
        assertFalse(source.contains("ProtectedCuboidRegion region = new ProtectedCuboidRegion(regionName"));
    }
}
