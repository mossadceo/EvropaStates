package me.evropa.states.gui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GuiManagerSourceTest {

    @Test
    void provinceListMenuIsPagedWithNavigationControls() throws Exception {
        String gui = Files.readString(Path.of(
            "src/main/java/me/evropa/states/gui/GuiManager.java"));
        String click = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/GuiClickListener.java"));

        assertTrue(gui.contains("openProvinceListMenu(Player player, State state, int page)"));
        assertTrue(gui.contains("PROVINCE_PAGE_SLOTS"));
        assertTrue(gui.contains("item(inv, 45"));
        assertTrue(gui.contains("item(inv, 47"));
        assertTrue(gui.contains("item(inv, 49"));
        assertTrue(gui.contains("item(inv, 53"));
        assertTrue(click.contains("parseProvincePage"));
        assertTrue(click.contains("openProvinceListMenu(player, state, page - 1)"));
        assertTrue(click.contains("openProvinceListMenu(player, state, page + 1)"));
    }
}
