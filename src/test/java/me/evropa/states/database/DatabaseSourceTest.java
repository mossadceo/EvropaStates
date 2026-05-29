package me.evropa.states.database;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseSourceTest {

    @Test
    void seaTerritoriesHaveWeeklyTaxColumnAndMigration() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/database/Database.java"));

        assertTrue(source.contains("weekly_tax INTEGER DEFAULT 15"));
        assertTrue(source.contains("ALTER TABLE sea_territories ADD COLUMN weekly_tax INTEGER DEFAULT 15"));
    }

    @Test
    void statesPersistSerializedBannerItem() throws Exception {
        String database = Files.readString(Path.of(
            "src/main/java/me/evropa/states/database/Database.java"));
        String manager = Files.readString(Path.of(
            "src/main/java/me/evropa/states/managers/StateManager.java"));
        String gui = Files.readString(Path.of(
            "src/main/java/me/evropa/states/gui/GuiManager.java"));

        assertTrue(database.contains("banner_item TEXT"));
        assertTrue(database.contains("ALTER TABLE states ADD COLUMN banner_item TEXT"));
        assertTrue(manager.contains("serializeBannerItem"));
        assertTrue(manager.contains("deserializeBannerItem"));
        assertTrue(manager.contains("BukkitObjectOutputStream"));
        assertTrue(manager.contains("BukkitObjectInputStream"));
        assertTrue(manager.contains("state.setBannerItem(deserializeBannerItem"));
        assertTrue(manager.contains("serializeBannerItem(state.getBannerItem())"));
        assertTrue(gui.contains("state.getBannerItem()"));
        assertTrue(gui.contains("bannerPreview"));
    }
}
