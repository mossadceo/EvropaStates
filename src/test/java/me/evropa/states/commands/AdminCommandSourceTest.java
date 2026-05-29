package me.evropa.states.commands;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminCommandSourceTest {

    @Test
    void adminInventoryTitleUsesGuiManagerAdminTag() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/me/evropa/states/commands/AdminCommand.java"));

        assertTrue(source.contains("GuiManager.TAG_ADMIN +"),
            "Admin GUI title must include GuiManager.TAG_ADMIN so clicks are cancelled and routed.");
    }

    @Test
    void adminGuiHasDetailedInventoryNavigationForCoreData() throws Exception {
        String click = Files.readString(Path.of(
            "src/main/java/me/evropa/states/listeners/GuiClickListener.java"));

        assertTrue(click.contains("openAdminStateList"));
        assertTrue(click.contains("openAdminStateDetail"));
        assertTrue(click.contains("openAdminProvinceList"));
        assertTrue(click.contains("openAdminProvinceDetail"));
        assertTrue(click.contains("openAdminSeaList"));
        assertTrue(click.contains("openAdminMemberList"));
        assertTrue(click.contains("extractAdminId"));
    }
}
