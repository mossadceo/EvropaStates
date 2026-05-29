package me.evropa.states.listeners;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeaTerritorySourceTest {

    @Test
    void bannerPlaceNoLongerCreatesSeaTerritories() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/BannerPlaceListener.java"));

        assertFalse(source.contains("createTerritory("),
            "Placing a banner must not create sea territories anymore.");
        assertFalse(source.contains("BannerMeta"),
            "Sea territory creation must not depend on banner display names.");
    }

    @Test
    void rightClickListenerHandlesAnyPlacedBanner() throws Exception {
        Path path = Path.of("src/main/java/me/evropa/states/listeners/SeaTerritoryBannerListener.java");
        assertTrue(Files.exists(path), "Right-click banner listener must exist.");

        String source = Files.readString(path);
        assertTrue(source.contains("PlayerInteractEvent"));
        assertTrue(source.contains("Action.RIGHT_CLICK_BLOCK"));
        assertTrue(source.contains("Tag.BANNERS"));
        assertTrue(source.contains("BANNER_COOLDOWN_MILLIS = 3000"));
        assertFalse(source.contains("BannerMeta"));
        assertFalse(source.contains("hasDisplayName"));
    }

    @Test
    void bannerCooldownExpiresAndIsClearedOnQuitOrDisable() throws Exception {
        String listener = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/SeaTerritoryBannerListener.java"));
        String quit = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/PlayerQuitListener.java"));
        String plugin = Files.readString(Path.of(
            "src/main/java/me/evropa/states/EvropaStates.java"));

        assertTrue(listener.contains("elapsed >= 0"));
        assertTrue(listener.contains("elapsed < BANNER_COOLDOWN_MILLIS"));
        assertTrue(listener.contains("lastBannerClick.remove"));
        assertTrue(listener.contains("clearPlayer"));
        assertTrue(listener.contains("clearAll"));
        assertTrue(quit.contains("SeaTerritoryBannerListener.clearPlayer"));
        assertTrue(plugin.contains("SeaTerritoryBannerListener.clearAll"));
    }

    @Test
    void seaProvincesDoNotExposeMayorManagement() throws Exception {
        String gui = Files.readString(Path.of(
            "src/main/java/me/evropa/states/gui/GuiManager.java"));
        String click = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/GuiClickListener.java"));
        String chat = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/ChatListener.java"));
        String admin = Files.readString(Path.of(
            "src/main/java/me/evropa/states/commands/AdminCommand.java"));

        assertTrue(gui.contains("province.getType() != Province.Type.SEA"));
        assertTrue(gui.contains("Расформировать"));
        assertTrue(click.contains("не может иметь мэра"));
        assertTrue(chat.contains("Морская провинция не может иметь мэра"));
        assertTrue(admin.contains("Морская провинция не может иметь мэра"));
    }

    @Test
    void provinceEntryListenerDoesNotPutNullIntoConcurrentMap() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/ProvinceEntryListener.java"));

        assertFalse(source.contains("lastProvince.put(uuid, regionNow);"),
            "ConcurrentHashMap must never receive null when the player leaves a province.");
        assertTrue(source.contains("lastProvince.remove(uuid)"));
        assertTrue(source.contains("event.getTo() == null"));
    }

    @Test
    void guiClickListenerHandlesSeaTerritoryGui() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/GuiClickListener.java"));

        assertTrue(source.contains("TAG_SEA_TERRITORY"));
        assertTrue(source.contains("createTerritoryFromBanner"));
    }
}
