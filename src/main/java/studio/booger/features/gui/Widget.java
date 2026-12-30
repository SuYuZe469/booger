package studio.booger.features.gui;

import studio.booger.features.Feature;
import studio.booger.features.gui.items.Item;
import studio.booger.features.gui.items.buttons.Button;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.util.ColorUtil;
import studio.booger.util.animation.AnimationFlag;
import studio.booger.util.animation.Easing;
import studio.booger.util.render.RenderUtil;
import studio.booger.util.render.ScissorUtil;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class Widget extends Feature {
    private static final int SEARCH_HEIGHT = 14;
    protected GuiGraphics context;
    private final List<Item> items = new ArrayList<>();
    public boolean drag;
    private int x;
    private int y;
    private int x2;
    private int y2;
    private int width;
    private int height;
    private boolean open;
    private boolean hidden = false;
    private final AnimationFlag expandProgress = new AnimationFlag(Easing.OUT_CUBIC, 220.0f);

    public Widget(String name, int x, int y, boolean open) {
        super(name);
        this.x = x;
        this.y = y;
        this.width = 90;
        this.height = 13;
        this.open = open;
    }

    private void drag(int mouseX, int mouseY) {
        if (!this.drag) {
            return;
        }
        this.x = this.x2 + mouseX;
        this.y = this.y2 + mouseY;
    }

    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        this.context = context;
        this.drag(mouseX, mouseY);
        ClickGuiModule settings = ClickGuiModule.getInstance();
        float totalItemHeight = layoutItems();
        float progress = expandProgress(settings);
        float contentHeight = totalItemHeight * progress;
        int windowHeight = Math.max(1, Math.round(this.height + contentHeight));

        if (contentHeight > 0.01f) {
            int bodyBgRgb = settings.backgroundColor.getValue().getRGB();
            if (settings.blur.getValue()) {
                StrinovaBlur.drawRect(context, settings.blurRadius.getValue(), this.x, this.y,
                        this.width, windowHeight, bodyBgRgb,
                        settings.blurStrength.getValue() / 100.0f);
            } else {
                RenderUtil.rect(context, this.x, this.y, this.x + this.width,
                        this.y + windowHeight, bodyBgRgb);
            }
        }

        int headerColor = settings.rainbow.getValue()
                ? ColorUtil.rainbow(settings.rainbowHue.getValue()).getRGB()
                : settings.topColor.getValue().getRGB();
        RenderUtil.rect(context, this.x, this.y, this.x + this.width, this.y + this.height, headerColor);

        float textX = (float) this.x + 4.0f;
        if (settings.centerText.getValue()) {
            float textWidth = FontRenderUtil.width(this.getName());
            textX = this.x + (this.width - textWidth) / 2.0f;
        }
        drawString(this.getName(), textX, (float) this.y + 2.0f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, -1);

        if (isSearchPanel() && contentHeight > 0.01f) {
            int searchY = this.y + this.height + 1;
            int searchColor = BoogerGui.getClickGui().isSearchFocused() ? 0xAA303044 : 0x7720202B;
            RenderUtil.rect(context, this.x + 2, searchY, this.x + this.width - 2,
                    searchY + SEARCH_HEIGHT - 1, searchColor);
            String query = BoogerGui.getClickGui().getSearchText();
            String label = query.isEmpty() ? "Search..." : query;
            int labelColor = query.isEmpty() ? 0xFF88888F : 0xFFFFFFFF;
            drawString(label, this.x + 5, searchY + 2.0f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, labelColor);
            if (BoogerGui.getClickGui().isSearchFocused()) {
                int caretX = this.x + 5 + FontRenderUtil.width(label);
                RenderUtil.rect(context, caretX, searchY + 3, caretX + 1, searchY + SEARCH_HEIGHT - 3,
                        settings.color.getValue().getRGB());
            }
        }

        if (contentHeight > 0.01f) {
            int contentTop = this.y + this.height;
            int contentBottom = contentTop + Math.max(1, Math.round(contentHeight));
            int clipTop = contentTop - Math.max(2, BoogerGui.getClickGui().getTextOffset());
            ScissorUtil.enable(context, x, clipTop, x + width, contentBottom);
            for (Item item : this.getItems()) {
                if (item.isHidden()) continue;
                item.drawScreen(context, mouseX, mouseY, partialTicks);
            }
            ScissorUtil.disable(context);
        }

        if (contentHeight > 0.01f && settings.outline.getValue()) {
            RenderUtil.rect(context, this.x, this.y, this.x + this.width,
                    this.y + windowHeight, settings.outlineColor.getValue().getRGB(), 1.0f);
        }
    }

    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && this.isHovering(mouseX, mouseY)) {
            this.x2 = this.x - mouseX;
            this.y2 = this.y - mouseY;
            BoogerGui.getClickGui().getComponents().forEach(component -> {
                if (component.drag) {
                    component.drag = false;
                }
            });
            this.drag = true;
            return;
        }
        if (mouseButton == 1 && this.isHovering(mouseX, mouseY)) {
            this.open = !this.open;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return;
        }
        if (!this.open) {
            return;
        }
        if (!this.isContentHovered(mouseX, mouseY)) {
            return;
        }
        this.layoutItems();
        for (Item item : this.getItems()) {
            if (item.isHidden() || !isItemClickAreaHovered(item, mouseX, mouseY)) continue;
            item.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
    }

    public void mouseReleased(int mouseX, int mouseY, int releaseButton) {
        if (releaseButton == 0) {
            this.drag = false;
        }
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.mouseReleased(mouseX, mouseY, releaseButton));
    }

    public void onKeyTyped(String typedChar, int keyCode) {
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.onKeyTyped(typedChar, keyCode));
    }

    public boolean onKeyPressed(int key) {
        if (!open) return false;
        for (Item item : this.getItems()) {
            if (!item.isHidden() && item.onKeyPressed(key)) return true;
        }
        return false;
    }

    public void addButton(Button button) {
        this.items.add(button);
    }

    public int getX() { return this.x; }
    public void setX(int x) { this.x = x; }
    public int getY() { return this.y; }
    public void setY(int y) { this.y = y; }
    public int getWidth() { return this.width; }
    public void setWidth(int width) { this.width = width; }
    public int getHeight() { return this.height; }
    public void setHeight(int height) { this.height = height; }
    public boolean isHidden() { return this.hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }
    public boolean isOpen() { return this.open; }
    public void setOpen(boolean open) { this.open = open; }
    public final List<Item> getItems() { return this.items; }

    public boolean isHovering(int mouseX, int mouseY) {
        return mouseX >= this.getX() && mouseX <= this.getX() + this.getWidth() && mouseY >= this.getY() && mouseY <= this.getY() + this.getHeight();
    }

    public boolean isSearchPanel() {
        return "Client".equalsIgnoreCase(getName());
    }

    public boolean isSearchBoxHovered(int mouseX, int mouseY) {
        if (!isSearchPanel() || !open) return false;
        int searchY = this.y + this.height + 1;
        return mouseX >= this.x + 2 && mouseX <= this.x + this.width - 2
                && mouseY >= searchY && mouseY < searchY + SEARCH_HEIGHT;
    }

    private int searchOffset() {
        return isSearchPanel() && open ? SEARCH_HEIGHT : 0;
    }

    private float layoutItems() {
        float itemY = (float) (this.getY() + this.getHeight()) + 1.0f + searchOffset();
        for (Item item : this.getItems()) {
            item.update();
            if (item.isHidden()) continue;
            item.setLocation((float) this.x + 1.5f, itemY);
            item.setWidth(this.getWidth() - 3);
            itemY += (float) item.getHeight() + 0.5f;
        }
        return Math.max(0.0f, itemY - ((float) (this.getY() + this.getHeight())));
    }

    private boolean isContentHovered(int mouseX, int mouseY) {
        float contentHeight = layoutItems() * expandProgress(ClickGuiModule.getInstance());
        int contentTop = this.y + this.height;
        return mouseX >= this.x && mouseX <= this.x + this.width
                && mouseY >= contentTop && mouseY < contentTop + contentHeight;
    }

    private static boolean isItemClickAreaHovered(Item item, int mouseX, int mouseY) {
        return mouseX >= item.getX() && mouseX <= item.getX() + item.getWidth()
                && mouseY >= item.getY() && mouseY < item.getY() + item.getHeight();
    }

    private float expandProgress(ClickGuiModule settings) {
        float target = open ? 1.0f : 0.0f;
        switch (settings.animation.getValue()) {
            case NONE -> {
                expandProgress.force(target);
                return target;
            }
            case EXPO -> expandProgress.setEasing(Easing.OUT_EXPO);
            case CUBIC -> expandProgress.setEasing(Easing.OUT_CUBIC);
        }
        return expandProgress.getAndUpdate(target);
    }

    protected void drawString(String text, double x, double y, Color color) {
        drawString(text, x, y, color.hashCode());
    }

    protected void drawString(String text, double x, double y, int color) {
        FontRenderUtil.draw(context, text, x, y, color, false);
    }
}
