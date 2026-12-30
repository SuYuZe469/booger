package studio.booger.features.modules.movement;

import studio.booger.features.modules.Module;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

public class InvMoveModule extends Module {
    public final studio.booger.features.settings.Setting<Boolean> inventory = bool("Inventory", true);
    public InvMoveModule() { super("InvMove", "Allows movement while in inventory", Category.MOVEMENT); }
    @Override public void onTick() {
        if (mc.screen == null || mc.screen instanceof ChatScreen || !inventory.getValue()) return;
        long window = mc.getWindow().handle();
        mc.options.keyUp.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_W) == GLFW.GLFW_PRESS);
        mc.options.keyDown.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_S) == GLFW.GLFW_PRESS);
        mc.options.keyLeft.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_A) == GLFW.GLFW_PRESS);
        mc.options.keyRight.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS);
        mc.options.keyJump.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS);
        mc.options.keySprint.setDown(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS);
    }
}
