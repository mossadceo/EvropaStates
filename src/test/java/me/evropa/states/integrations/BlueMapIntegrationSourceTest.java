package me.evropa.states.integrations;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlueMapIntegrationSourceTest {

    @Test
    void refreshAllDoesNotDrawNeutralProvinceMarkers() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/BlueMapIntegration.java"));
        String refreshAllBody = methodBody(source, "public void refreshAll()");

        assertFalse(refreshAllBody.contains("putNeutralMarker"),
            "BlueMap refreshAll must leave neutral borders to BMMarker.");
    }

    @Test
    void singleProvinceUpdateRemovesNeutralMarkersInsteadOfDrawingThem() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/BlueMapIntegration.java"));
        String doUpdateBody = methodBody(source, "private void doUpdate");

        assertFalse(doUpdateBody.contains("putNeutralMarker"),
            "BlueMap updateProvince(null) must remove EvropaStates marker, not redraw neutral borders.");
    }

    @Test
    void seaTerritoriesRenderAsShapeMarkersNotPoiMarkers() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/BlueMapIntegration.java"));
        String addSeaTerritoryBody = methodBody(source, "public void addSeaTerritory");

        assertTrue(addSeaTerritoryBody.contains("ShapeMarker.builder()"));
        assertFalse(addSeaTerritoryBody.contains("POIMarker.builder()"));
    }

    @Test
    void seaTerritoryCircleUsesFifteenPoints() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/BlueMapIntegration.java"));
        String circleBody = methodBody(source, "private Shape buildCircleShape");

        assertTrue(circleBody.contains("SEA_CIRCLE_POINTS"));
        assertTrue(source.contains("SEA_CIRCLE_POINTS = 15"));
    }

    @Test
    void blueMapDetailsUseConfigTemplatesAndOwnedFallback() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/integrations/BlueMapIntegration.java"));
        String putMarkerBody = methodBody(source, "private void putMarker");
        String config = Files.readString(Path.of("src/main/resources/config.yml"));

        assertTrue(source.contains("bluemap.details.province-owned"));
        assertTrue(source.contains("bluemap.details.sea-owned"));
        assertTrue(source.contains("buildProvinceDetail"));
        assertTrue(source.contains("formatCompactMoney"));
        assertTrue(source.contains("isLegacyDetailTemplate"));
        assertTrue(source.contains("{state_treasury}"));
        assertTrue(source.contains("{member_count}"));
        assertTrue(source.contains("<b>{state}</b>"));
        assertTrue(source.contains("────────────"));
        assertFalse(putMarkerBody.contains("readDetail"),
            "Owned EvropaStates markers must not reuse BMMarker numeric/neutral detail.");
        assertTrue(putMarkerBody.contains("buildProvinceDetail(province, state)"));
        assertTrue(config.contains("Казна: {state_treasury}"));
        assertTrue(config.contains("<b>{state}</b>"));
        assertTrue(config.contains("────────────"));
        assertTrue(config.contains("Граждане ({member_count}): {members}"));
        assertFalse(source.contains("<b>{state} ()</b>"));
        assertFalse(source.contains("\"Нация\""));
        assertFalse(source.contains("Городской налог"));
        assertFalse(seaOwnedBlock(config).contains("{mayor}"),
            "Sea BlueMap detail must not include mayor placeholders.");
    }

    private String seaOwnedBlock(String config) {
        int start = config.indexOf("sea-owned:");
        if (start < 0) throw new AssertionError("sea-owned config block not found");
        int end = config.indexOf("\ntaxes:", start);
        return end < 0 ? config.substring(start) : config.substring(start, end);
    }

    private String methodBody(String source, String signaturePrefix) {
        int signature = source.indexOf(signaturePrefix);
        if (signature < 0) {
            throw new AssertionError("Method not found: " + signaturePrefix);
        }
        int openBrace = source.indexOf('{', signature);
        int depth = 0;
        for (int i = openBrace; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            if (c == '}') depth--;
            if (depth == 0) return source.substring(openBrace, i + 1);
        }
        throw new AssertionError("Could not parse method body for " + signaturePrefix);
    }
}
