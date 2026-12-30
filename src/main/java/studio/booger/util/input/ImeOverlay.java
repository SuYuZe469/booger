package studio.booger.util.input;

import studio.booger.features.modules.client.ClientSetting;
import studio.booger.util.font.Fonts;
import studio.booger.util.render.RoundedRect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen;

import static studio.booger.util.traits.Util.mc;

public final class ImeOverlay {

    private static final float PADDING = 4.0f;
    private static final float CANDIDATE_GAP = 2.0f;
    private static final float SCREEN_MARGIN = 2.0f;

    private static final float CHAT_CLEARANCE = 16.0f;

    private static boolean typing = true;

    private static boolean suppressing;

    private static boolean monitoring;

    private ImeOverlay() {
    }

    public static void tick() {
        ClientSetting setting = ClientSetting.getInstance();
        boolean wantSuppress = setting != null && setting.inputFix.getValue();

        boolean wantMonitor = wantSuppress && ImeUtils.isAvailable();

        if (wantMonitor != monitoring) {
            monitoring = wantMonitor;
            if (wantMonitor) {
                ImeUtils.startImeMonitor();
            } else {
                ImeUtils.stopImeMonitor();
            }
        }

        if (wantSuppress != suppressing) {
            suppressing = wantSuppress;
            if (!wantSuppress) {

                ImeUtils.setImeAllowed(true);
                typing = true;
                return;
            }
        }
        syncTypingState();
    }

    public static void shutdown() {
        if (monitoring) {
            monitoring = false;
            ImeUtils.stopImeMonitor();
        }
        if (suppressing) {
            suppressing = false;
            ImeUtils.setImeAllowed(true);
            typing = true;
        }
    }

    private static void syncTypingState() {
        if (!suppressing) return;

        boolean typingNow = isTypingScreen(mc.screen);
        if (typingNow != typing) {
            typing = typingNow;
            ImeUtils.setImeAllowed(typingNow);
        }
    }

    public static void render(GuiGraphics graphics) {
        try {

            syncTypingState();

            ClientSetting setting = ClientSetting.getInstance();
            if (setting == null || !setting.inputFix.getValue() || !monitoring || !typing) return;

            ImeUtils.ImeData ime = ImeUtils.getImeData();
            if (ime.composition == null || ime.composition.isEmpty()) return;

            if (setting.inputFixHorizontal.getValue()) {
                renderHorizontal(graphics, setting, ime);
            } else {
                renderVertical(graphics, setting, ime);
            }
        } catch (Throwable ignored) {

        }
    }

    private static void renderHorizontal(GuiGraphics graphics, ClientSetting setting, ImeUtils.ImeData ime) {
        float lineHeight = mc.font.lineHeight;

        float candidateRow = 0.0f;
        for (String candidate : ime.candidates) {
            candidateRow += Fonts.width(candidate + "  ");
        }

        float boxWidth = Math.max(Fonts.width(ime.composition), candidateRow) + PADDING * 2;
        float boxHeight = lineHeight * 2 + PADDING * 3;

        if (boxWidth > mc.getWindow().getGuiScaledWidth() - SCREEN_MARGIN * 2) {
            renderVertical(graphics, setting, ime);
            return;
        }

        float[] origin = anchor(setting, boxWidth, boxHeight);
        drawBackground(graphics, setting, origin[0], origin[1], boxWidth, boxHeight);

        Fonts.draw(graphics, ime.composition,
                Math.round(origin[0] + PADDING), Math.round(origin[1] + PADDING),
                setting.inputFixCompositionColor.getValue().getRGB(), true);

        float cursorX = origin[0] + PADDING;
        float candidateY = origin[1] + PADDING * 2 + lineHeight;
        for (String candidate : ime.candidates) {
            Fonts.draw(graphics, candidate,
                    Math.round(cursorX), Math.round(candidateY),
                    setting.inputFixTextColor.getValue().getRGB(), true);
            cursorX += Fonts.width(candidate + "  ");
        }
    }

    private static void renderVertical(GuiGraphics graphics, ClientSetting setting, ImeUtils.ImeData ime) {
        float lineHeight = mc.font.lineHeight;

        float widest = Fonts.width(ime.composition);
        for (String candidate : ime.candidates) {
            widest = Math.max(widest, Fonts.width(candidate));
        }

        float boxWidth = widest + PADDING * 2;
        float boxHeight = lineHeight + ime.candidates.size() * (lineHeight + CANDIDATE_GAP) + PADDING * 2;
        float[] origin = anchor(setting, boxWidth, boxHeight);

        drawBackground(graphics, setting, origin[0], origin[1], boxWidth, boxHeight);

        Fonts.draw(graphics, ime.composition,
                Math.round(origin[0] + PADDING), Math.round(origin[1] + PADDING),
                setting.inputFixCompositionColor.getValue().getRGB(), true);

        float candidateY = origin[1] + PADDING + lineHeight + CANDIDATE_GAP;
        for (String candidate : ime.candidates) {
            Fonts.draw(graphics, candidate,
                    Math.round(origin[0] + PADDING), Math.round(candidateY),
                    setting.inputFixTextColor.getValue().getRGB(), true);
            candidateY += lineHeight + CANDIDATE_GAP;
        }
    }

    private static float[] anchor(ClientSetting setting, float boxWidth, float boxHeight) {
        float screenWidth = mc.getWindow().getGuiScaledWidth();
        float screenHeight = mc.getWindow().getGuiScaledHeight();

        float x;
        float y;
        if (setting.inputFixAutoPosition.getValue()) {
            x = (screenWidth - boxWidth) / 2.0f;
            y = screenHeight - boxHeight - CHAT_CLEARANCE;
        } else {
            x = setting.inputFixX.getValue();
            y = setting.inputFixY.getValue();
        }

        x = clamp(x, SCREEN_MARGIN, screenWidth - boxWidth - SCREEN_MARGIN);
        y = clamp(y, SCREEN_MARGIN, screenHeight - boxHeight - SCREEN_MARGIN);
        return new float[]{x, y};
    }

    private static float clamp(float value, float min, float max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static void drawBackground(GuiGraphics graphics, ClientSetting setting,
                                       float x, float y, float width, float height) {
        RoundedRect.fill(graphics, x, y, width, height,
                setting.inputFixRadius.getValue(), setting.inputFixBackgroundColor.getValue().getRGB());
    }

    private static boolean isTypingScreen(Screen screen) {
        if (screen == null) return false;
        if (screen.getFocused() instanceof EditBox) return true;
        return screen instanceof ChatScreen
                || screen instanceof AbstractSignEditScreen
                || screen instanceof AnvilScreen
                || screen instanceof BookEditScreen
                || screen instanceof AbstractCommandBlockEditScreen
                || screen instanceof JigsawBlockEditScreen
                || screen instanceof StructureBlockEditScreen;
    }
}
