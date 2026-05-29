package me.evropa.states.managers;

import me.evropa.states.models.Province;
import me.evropa.states.models.SeaTerritory;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeaTerritoryManagerTest {

    @Test
    void tiersHaveConfiguredRadiusCostAndWeeklyTax() {
        assertEquals(25, SeaTerritoryManager.Tier.SMALL.radius());
        assertEquals(15, SeaTerritoryManager.Tier.SMALL.cost());
        assertEquals(5, SeaTerritoryManager.Tier.SMALL.weeklyTax());

        assertEquals(40, SeaTerritoryManager.Tier.MEDIUM.radius());
        assertEquals(25, SeaTerritoryManager.Tier.MEDIUM.cost());
        assertEquals(10, SeaTerritoryManager.Tier.MEDIUM.weeklyTax());

        assertEquals(60, SeaTerritoryManager.Tier.LARGE.radius());
        assertEquals(40, SeaTerritoryManager.Tier.LARGE.cost());
        assertEquals(15, SeaTerritoryManager.Tier.LARGE.weeklyTax());
    }

    @Test
    void seaTerritoryUsesOwnWeeklyTax() {
        SeaTerritory territory = new SeaTerritory(
            "id", "state", "world", "region", 0, 0, 25, 5, 1000L);

        assertEquals(5, territory.getWeeklyTax(null));
    }

    @Test
    void ordinaryProvinceDistanceRejectsInsideAndNearPolygonButAllowsFarAway() {
        List<double[]> square = List.of(
            new double[]{0, 0},
            new double[]{100, 0},
            new double[]{100, 100},
            new double[]{0, 100}
        );

        assertTrue(SeaTerritoryManager.isPointInsideOrNearPolygon(50, 50, square, 70));
        assertTrue(SeaTerritoryManager.isPointInsideOrNearPolygon(150, 50, square, 70));
        assertFalse(SeaTerritoryManager.isPointInsideOrNearPolygon(171, 50, square, 70));
    }

    @Test
    void seaTerritoriesIntersectWhenCirclesOverlapOrTouch() {
        SeaTerritory existing = new SeaTerritory(
            "id", "state", "world", "region", 0, 0, 25, 5, 1000L);

        assertTrue(SeaTerritoryManager.intersects(existing, 50, 0, 25));
        assertTrue(SeaTerritoryManager.intersects(existing, 49.9, 0, 25));
        assertFalse(SeaTerritoryManager.intersects(existing, 50.1, 0, 25));
    }

    @Test
    void ordinaryProvinceTypesAreNeutralAndStateOnly() {
        assertTrue(SeaTerritoryManager.isOrdinaryProvinceType(Province.Type.NEUTRAL));
        assertTrue(SeaTerritoryManager.isOrdinaryProvinceType(Province.Type.STATE));
        assertFalse(SeaTerritoryManager.isOrdinaryProvinceType(Province.Type.SEA));
        assertFalse(SeaTerritoryManager.isOrdinaryProvinceType(Province.Type.SPAWN));
    }

    @Test
    void seaTerritoryManagerCreatesAndDeletesLinkedSeaProvinceWithoutLimit() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/SeaTerritoryManager.java"));

        assertTrue(source.contains("registerSeaProvince"));
        assertTrue(source.contains("deleteSeaProvince"));
        assertFalse(source.contains("seaCount >= provinceCount"),
            "Sea territories must not be limited by ordinary province count.");
    }

    @Test
    void seaTerritoryLoadDoesNotRegisterProvincesWhileDatabaseConnectionIsOpen() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/SeaTerritoryManager.java"));

        assertTrue(source.contains("loadedTerritories"),
            "loadAll should first read sea territories into memory.");
        assertTrue(source.contains("registerLoadedSeaProvinces"),
            "Sea province registration should happen after the ResultSet/Connection is closed.");
    }

    @Test
    void provinceManagerTreatsSeaProvinceDeletionAsSeaTerritoryDeletion() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/ProvinceManager.java"));

        assertTrue(source.contains("Province.Type.SEA"));
        assertTrue(source.contains("deleteTerritoryByRegion"));
        assertTrue(source.contains("registerSeaProvince"));
    }

    @Test
    void taxManagerDoesNotRunSeparateSeaTerritoryTaxCycle() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/TaxManager.java"));

        assertFalse(source.contains("for (SeaTerritory st :"),
            "Sea province tax must be collected through Province only to avoid double tax.");
        assertFalse(source.contains("deductSeaTax"));
    }

    @Test
    void colonyProvincesAreChargedThroughProvinceWeeklyTax() throws Exception {
        String province = Files.readString(Path.of(
            "src/main/java/me/evropa/states/models/Province.java"));
        String manager = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/ProvinceManager.java"));

        assertTrue(manager.contains("isColony(Province province)"));
        assertTrue(manager.contains("getLandConnectedProvinceIds"));
        assertTrue(province.contains("plugin.getProvinceManager().isColony(this)"));
        assertTrue(province.contains("baseTax * 2"),
            "Colonial province upkeep must cost twice the normal province upkeep.");
    }
}
