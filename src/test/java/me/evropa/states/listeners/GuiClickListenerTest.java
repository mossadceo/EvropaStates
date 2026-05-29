package me.evropa.states.listeners;

import me.evropa.states.gui.GuiManager;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GuiClickListenerTest {

    @Test
    void recognizesTaggedAdminGuiTitle() throws Exception {
        GuiClickListener listener = new GuiClickListener(null);
        Method isOurGui = GuiClickListener.class.getDeclaredMethod("isOurGui", String.class);
        isOurGui.setAccessible(true);

        boolean recognized = (boolean) isOurGui.invoke(
            listener, GuiManager.TAG_ADMIN + "§4⚙ §cAdmin Panel");

        assertTrue(recognized);
    }
}
