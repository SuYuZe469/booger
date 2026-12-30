package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.gui.HudEditorScreen;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.modules.combat.AutoRegearModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.ProjectionUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.Color;

public class AutoRegearHudModule extends HudModule {
    public static AutoRegearHudModule INSTANCE;

    private static final int GRID_WIDTH = 162;
    private static final int GRID_HEIGHT = 54;
    private static final int PADDING = 2;

    public enum DisplayMode {
        TWO_D,
        WORLD
    }

    public final Setting<DisplayMode> displayMode = mode("DisplayMode", DisplayMode.WORLD);
    public final Setting<Double> worldYOffset = num("WorldYOffset", 0.8, 0.0, 3.0, 0.1);

    public final Setting<Boolean> background = bool("Background", true);
    public final Setting<Color> bgColor = color("BgColor", 0, 0, 0, 120);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Color> outlineColor = color("OutlineColor", 116, 222, 222, 154);
    public final Setting<Boolean> showTitle = bool("Title", true);
    public final Setting<Color> textColor = color("TextColor", 255, 255, 255, 255);

    public AutoRegearHudModule() {
        super("Regear", "Displays AutoRegear's silent container contents.", GRID_WIDTH + PADDING * 2, GRID_HEIGHT + PADDING * 2);
        INSTANCE = this;

        worldYOffset.setVisibility(v -> displayMode.getValue() == DisplayMode.WORLD);
        bgColor.setParent(background);
        outlineColor.setParent(outline);
        textColor.setParent(showTitle);
    }

    @Override
    protected void render(Render2DEvent event) {
        int width = GRID_WIDTH + PADDING * 2;
        int height = GRID_HEIGHT + PADDING * 2;
        setWidth(width);
        setHeight(height);
        super.render(event);

        if (nullCheck()) return;

        boolean inEditor = mc.screen instanceof HudEditorScreen;
        if (!inEditor && !shouldRenderContent()) return;

        if (!inEditor && !(mc.player.containerMenu instanceof ChestMenu)
                && !(mc.player.containerMenu instanceof ShulkerBoxMenu)) {
            return;
        }

        int left;
        int top;

        if (displayMode.getValue() == DisplayMode.WORLD && !inEditor) {

            BlockPos targetBlock = AutoRegearModule.INSTANCE.placePos;
            if (targetBlock == null) return;

            Vec3 worldTarget = Vec3.atCenterOf(targetBlock).add(0.0, worldYOffset.getValue(), 0.0);
            Matrix4f mvp = ProjectionUtil.getMVPMatrix();
            Vector3f screenPos = ProjectionUtil.toScreen(worldTarget, mvp);

            if (screenPos == null) return;

            left = (int) (screenPos.x - width / 2.0f);
            top = (int) (screenPos.y - height);
        } else {

            left = (int) getX();
            top = (int) getY();
        }

        GuiGraphics graphics = event.getContext();

        if (showTitle.getValue()) {
            FontRenderUtil.draw(graphics, "Regear", left, top - FontRenderUtil.height() - 2, textColor.getValue().getRGB(), true);
        }

        if (background.getValue()) {
            graphics.fill(left, top, left + width, top + height, bgColor.getValue().getRGB());
        }

        if (outline.getValue()) {
            drawRectOutline(graphics, left, top, width, height, outlineColor.getValue().getRGB());
        }

        for (int slot = 0; slot < 27; slot++) {
            ItemStack stack = inEditor ? ItemStack.EMPTY : mc.player.containerMenu.getSlot(slot).getItem();
            if (stack.isEmpty()) continue;
            int itemX = left + PADDING + (slot % 9) * 18 + 1;
            int itemY = top + PADDING + (slot / 9) * 18 + 1;
            graphics.renderItem(stack, itemX, itemY);
            graphics.renderItemDecorations(mc.font, stack, itemX, itemY);
        }
    }

    private boolean shouldRenderContent() {
        return AutoRegearModule.INSTANCE != null && AutoRegearModule.INSTANCE.isEnabled()
                && AutoRegearModule.INSTANCE.silentScreenActive;
    }

    private void drawRectOutline(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }
}
