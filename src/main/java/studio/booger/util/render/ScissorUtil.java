package studio.booger.util.render;

import net.minecraft.client.gui.GuiGraphics;

public class ScissorUtil {
    private static int X_1;
    private static int Y_1;
    private static int X_2;
    private static int Y_2;
    private static int depth;

    public static void enable(GuiGraphics context, int x1, int y1, int x2, int y2) {
        context.enableScissor(x1, y1, x2, y2);
        depth++;
        X_1 = x1;
        Y_1 = y1;
        X_2 = x2;
        Y_2 = y2;
    }

    public static void disable(GuiGraphics context) {
        if (depth <= 0) {
            return;
        }
        context.disableScissor();
        depth--;
    }

    public static void enable(GuiGraphics context) {
        context.enableScissor(X_1, Y_1, X_2, Y_2);
        depth++;
    }

    public static boolean isEnabled() {
        return depth > 0;
    }
}
