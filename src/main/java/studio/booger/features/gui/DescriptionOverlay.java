package studio.booger.features.gui;

import studio.booger.Booger;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.modules.client.DescModule;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.RenderUtil;
import studio.booger.util.render.StrinovaBlur;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

public final class DescriptionOverlay {
    private static final int MAX_TEXT_WIDTH = 240;
    private static final int PADDING = 5;
    private static final int MOUSE_OFFSET_X = 12;
    private static final int MOUSE_OFFSET_Y = 8;

    private static String description;
    private static boolean enabled;

    private DescriptionOverlay() {
    }

    public static void beginFrame() {
        description = null;
        DescModule module = Booger.moduleManager == null
                ? null
                : Booger.moduleManager.getModuleByClass(DescModule.class);
        enabled = module != null && module.isEnabled();
    }

    public static void offer(String value) {
        if (!enabled || value == null || value.isBlank()) {
            return;
        }

        description = value.strip();
    }

    public static void render(GuiGraphics context, int mouseX, int mouseY) {
        if (!enabled || description == null || description.isBlank()) {
            return;
        }

        int maximumWidth = Math.max(32, Math.min(MAX_TEXT_WIDTH, context.guiWidth() - PADDING * 2));
        List<String> lines = wrap(description, maximumWidth);
        if (lines.isEmpty()) {
            return;
        }

        int textWidth = 0;
        for (String line : lines) {
            textWidth = Math.max(textWidth, FontRenderUtil.width(line));
        }

        int lineHeight = Math.max(9, FontRenderUtil.height());
        int boxWidth = textWidth + PADDING * 2;
        int boxHeight = lines.size() * lineHeight + PADDING * 2;
        int left = mouseX + MOUSE_OFFSET_X;
        int top = mouseY + MOUSE_OFFSET_Y;

        if (left + boxWidth > context.guiWidth() - PADDING) {
            left = mouseX - MOUSE_OFFSET_X - boxWidth;
        }
        left = Math.max(PADDING, Math.min(left, context.guiWidth() - boxWidth - PADDING));
        if (top + boxHeight > context.guiHeight() - PADDING) {
            top = context.guiHeight() - boxHeight - PADDING;
        }
        top = Math.max(PADDING, top);

        ClickGuiModule settings = ClickGuiModule.getInstance();
        if (settings != null && settings.blur.getValue()) {
            StrinovaBlur.drawRect(context, settings.blurRadius.getValue(), left, top, boxWidth, boxHeight,
                    0x77000000, settings.blurStrength.getValue() / 100.0f);
        } else {
            RenderUtil.rect(context, left, top, left + boxWidth, top + boxHeight, 0x77000000);
        }
        for (int index = 0; index < lines.size(); index++) {
            FontRenderUtil.draw(context, lines.get(index), left + PADDING,
                    top + PADDING + index * lineHeight, 0xFFFFFFFF, false);
        }
    }

    private static List<String> wrap(String text, int maximumWidth) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.replace('\r', '\n').split("\\n", -1)) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }

            StringBuilder current = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                if (current.length() == 0) {
                    appendWord(lines, current, word, maximumWidth);
                    continue;
                }

                String candidate = current + " " + word;
                if (FontRenderUtil.width(candidate) <= maximumWidth) {
                    current.append(' ').append(word);
                } else {
                    lines.add(current.toString());
                    current.setLength(0);
                    appendWord(lines, current, word, maximumWidth);
                }
            }

            if (current.length() > 0) {
                lines.add(current.toString());
            }
        }
        return lines;
    }

    private static void appendWord(List<String> lines, StringBuilder current, String word, int maximumWidth) {
        if (FontRenderUtil.width(word) <= maximumWidth) {
            current.append(word);
            return;
        }

        StringBuilder segment = new StringBuilder();
        for (int offset = 0; offset < word.length(); ) {
            int codePoint = word.codePointAt(offset);
            String character = new String(Character.toChars(codePoint));
            if (segment.length() > 0 && FontRenderUtil.width(segment + character) > maximumWidth) {
                lines.add(segment.toString());
                segment.setLength(0);
            }
            segment.append(character);
            offset += Character.charCount(codePoint);
        }
        current.append(segment);
    }
}
