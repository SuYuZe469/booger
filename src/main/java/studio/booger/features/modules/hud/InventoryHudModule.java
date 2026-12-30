package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RoundedRect;
import studio.booger.util.render.StrinovaBlur;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;

import java.awt.Color;

public final class InventoryHudModule extends HudModule {
    private static final int GRID_WIDTH = 162;
    private static final int GRID_HEIGHT = 54;
    private static final int PADDING = 2;

    public final Setting<Boolean> background = bool("Background", true);
    public final Setting<Color> bgColor = color("BgColor", 0, 0, 0, 100);
    public final Setting<Mode> mode = mode("Mode", Mode.LEGACY);
    public final Setting<Double> bgRadius = num("BgRadius", 6.0, 0.0, 16.0, 0.5);

    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 1, 1, 20);
    public final Setting<Integer> blurStrength = num("BlurStrength", 100, 0, 100);

    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Color> outlineColor = color("OutlineColor", 116, 222, 222, 255);

    public InventoryHudModule() {
        super("Inventory", "Displays the player inventory.", GRID_WIDTH + PADDING * 2, GRID_HEIGHT + PADDING * 2);
        pos.setValueNoEvent(new Vector2f(0.82604164f, 0.42407408f));

        bgColor.setParent(background);
        bgRadius.setVisibility(v -> mode.getValue() == Mode.MODERN && background.getValue());
        blurRadius.setParent(blur);
        blurStrength.setParent(blur);
        outlineColor.setParent(outline);
    }

    @Override
    protected void render(Render2DEvent event) {
        int width = GRID_WIDTH + PADDING * 2;
        int height = GRID_HEIGHT + PADDING * 2;
        setWidth(width);
        setHeight(height);
        super.render(event);
        if (nullCheck()) return;

        int left = (int) getX();
        int top = (int) getY();
        GuiGraphics graphics = event.getContext();

        int bgArgb = background.getValue() ? bgColor.getValue().getRGB() : 0x00000000;

        if (background.getValue() && mode.getValue() == Mode.MODERN) {
            float radius = bgRadius.getValue().floatValue();
            if (blur.getValue()) {
                StrinovaBlur.drawRoundedRectCorners(graphics, blurRadius.getValue(),
                        left, top, width, height, radius, radius, radius, radius, bgArgb);
            } else {
                RoundedRect.fillCorners(graphics, left, top, width, height,
                        radius, radius, radius, radius, bgArgb);
            }
        } else if (blur.getValue()) {
            float strength = blurStrength.getValue() / 100.0f;
            StrinovaBlur.drawRect(
                    graphics,
                    blurRadius.getValue(),
                    left, top,
                    width, height,
                    bgArgb,
                    strength
            );
        } else if (background.getValue()) {
            graphics.fill(left, top, left + width, top + height, bgArgb);
        }

        if (outline.getValue()) {
            drawRectOutline(graphics, left, top, width, height, outlineColor.getValue().getRGB());
        }

        for (int index = 0; index < 27; index++) {
            int itemX = left + PADDING + (index % 9) * 18 + 1;
            int itemY = top + PADDING + (index / 9) * 18 + 1;
            draw(event, mc.player.getInventory().getItem(index + 9), itemX, itemY);
        }
    }

    private void draw(Render2DEvent event, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        event.getContext().renderItem(stack, x, y);
        event.getContext().renderItemDecorations(mc.font, stack, x, y);
    }

    private void drawRectOutline(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public enum Mode {
        LEGACY,
        MODERN
    }
}
