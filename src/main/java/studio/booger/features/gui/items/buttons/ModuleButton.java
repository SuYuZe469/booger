package studio.booger.features.gui.items.buttons;

import studio.booger.features.gui.BoogerGui;
import studio.booger.features.gui.items.Item;
import studio.booger.features.gui.DescriptionOverlay;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.animation.AnimationFlag;
import studio.booger.util.animation.Easing;
import studio.booger.util.render.ScissorUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

public class ModuleButton extends Button {
    private static final int CONTENT_TOP = 13;
    private static final int CLOSED_HEIGHT = 12;

    private final Module module;
    private List<Item> items = new ArrayList<>();
    private final AnimationFlag expandProgress = new AnimationFlag(Easing.OUT_CUBIC, 180.0f);
    private boolean subOpen;

    public ModuleButton(Module module) {
        super(module.getName());
        this.module = module;
        this.initSettings();
    }

    @SuppressWarnings("unchecked")
    public void initSettings() {
        ArrayList<Item> newItems = new ArrayList<>();
        if (!this.module.getSettings().isEmpty()) {
            for (Setting<?> setting : orderedSettings()) {
                if (setting.getValue() instanceof Boolean && !setting.getName().equals("Enabled")) {
                    newItems.add(new BooleanButton((Setting<Boolean>) setting));
                }
                if (setting.getValue() instanceof Bind && !setting.getName().equalsIgnoreCase("Keybind") && !this.module.getName().equalsIgnoreCase("Hud")) {
                    newItems.add(new BindButton((Setting<Bind>) setting));
                }
                if (setting == this.module.bindMode) {
                    continue;
                }
                if ((setting.getValue() instanceof String || setting.getValue() instanceof Character) && !setting.getName().equalsIgnoreCase("displayName")) {
                    newItems.add(new StringButton((Setting<String>) setting));
                }
                if (setting.isColorSetting()) {
                    newItems.add(new ColorButton((Setting<java.awt.Color>) setting));
                    continue;
                }
                if (setting.isNumberSetting() && setting.hasRestriction()) {
                    newItems.add(new Slider((Setting<Number>) setting));
                    continue;
                }
                if (!setting.isEnumSetting()) continue;
                newItems.add(new EnumButton((Setting<Enum<?>>) setting));
            }
        }
        newItems.add(new BindButton((Setting<Bind>) this.module.getSettingByName("Keybind")));
        this.items = newItems;
    }

    private List<Setting<?>> orderedSettings() {
        List<Setting<?>> result = new ArrayList<>();
        List<Setting<?>> all = this.module.getSettings();
        for (Setting<?> setting : all) {
            if (setting.getParent() == null) {
                appendTree(result, setting, all);
            }
        }
        for (Setting<?> setting : all) {
            if (!result.contains(setting)) {
                appendTree(result, setting, all);
            }
        }
        return result;
    }

    private void appendTree(List<Setting<?>> result, Setting<?> parent, List<Setting<?>> all) {
        if (result.contains(parent)) return;
        result.add(parent);
        for (Setting<?> setting : all) {
            if (setting.getParent() == parent) {
                appendTree(result, setting, all);
            }
        }
    }

    @Override
    public String getName() {
        return this.module.getDisplayName();
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(context, mouseX, mouseY, partialTicks);
        if (this.isHovering(mouseX, mouseY)) {
            DescriptionOverlay.offer(this.module.getDescription());
        }
        ClickGuiModule settings = ClickGuiModule.getInstance();
        if (settings != null && settings.subArrow.getValue() && !this.items.isEmpty()) {
            int indicatorColor = settings.subIndicatorColor.getValue().getRGB();
            drawString(this.subOpen ? "-" : "+", this.x + this.width - 6.5f,
                    this.y + 2.0f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f,
                    withSearchTextAlpha(indicatorColor));
        }

        float fullContentHeight = layoutItems();
        float visibleContentHeight = fullContentHeight * expandProgress();
        if (visibleContentHeight <= 0.01f) {
            return;
        }

        int clipTop = Math.round(this.y + CONTENT_TOP);
        int clipBottom = clipTop + Math.max(1, Math.round(visibleContentHeight));
        ScissorUtil.enable(context, Math.round(this.x), clipTop, Math.round(this.x + this.width), clipBottom);
        try {
            for (Item item : this.items) {
                if (!item.isHidden()) {
                    item.drawScreen(context, mouseX, mouseY, partialTicks);
                }
            }
        } finally {
            ScissorUtil.disable(context);
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 1 && this.isHovering(mouseX, mouseY) && !this.items.isEmpty()) {
            this.subOpen = !this.subOpen;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            return;
        }

        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (!this.subOpen || !isContentHovered(mouseX, mouseY)) {
            return;
        }

        layoutItems();
        for (Item item : this.items) {
            if (!item.isHidden() && isItemClickAreaHovered(item, mouseX, mouseY)) {
                item.mouseClicked(mouseX, mouseY, mouseButton);
                return;
            }
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int releaseButton) {
        super.mouseReleased(mouseX, mouseY, releaseButton);
        if (!this.subOpen && expandProgress() <= 0.01f) {
            return;
        }
        for (Item item : this.items) {
            if (!item.isHidden()) {
                item.mouseReleased(mouseX, mouseY, releaseButton);
            }
        }
    }

    @Override
    public void onKeyTyped(String typedChar, int keyCode) {
        super.onKeyTyped(typedChar, keyCode);
        if (!this.subOpen) {
            return;
        }
        for (Item item : this.items) {
            if (!item.isHidden()) {
                item.onKeyTyped(typedChar, keyCode);
            }
        }
    }

    @Override
    public boolean onKeyPressed(int key) {
        if (super.onKeyPressed(key)) return true;
        if (!this.subOpen) {
            return false;
        }
        for (Item item : this.items) {
            if (!item.isHidden() && item.onKeyPressed(key)) return true;
        }
        return false;
    }

    @Override
    public int getHeight() {
        float contentHeight = layoutItems();
        return CLOSED_HEIGHT + Math.round((CONTENT_TOP - CLOSED_HEIGHT + contentHeight) * expandProgress());
    }

    public Module getModule() {
        return this.module;
    }

    @Override
    protected int getSearchAlpha() {
        return BoogerGui.getClickGui().getModuleSearchAlpha(this.module);
    }

    @Override
    protected int withSearchTextAlpha(int color) {
        if (!BoogerGui.getClickGui().getSearchText().trim().isEmpty() && getSearchAlpha() == 255) {
            return 0xFFFFFFFF;
        }
        return super.withSearchTextAlpha(color);
    }

    @Override
    public void toggle() {
        this.module.toggle();
    }

    @Override
    public boolean getState() {
        return this.module.isEnabled();
    }

    private float layoutItems() {
        float itemY = this.y + CONTENT_TOP;
        for (Item item : this.items) {
            item.update();
            if (item.isHidden()) continue;
            item.setLocation(this.x + 2.0f, itemY);
            item.setWidth(this.width - 4);
            itemY += item.getHeight() + 0.5f;
        }
        return Math.max(0.0f, itemY - (this.y + CONTENT_TOP));
    }

    private boolean isContentHovered(int mouseX, int mouseY) {
        float visibleContentHeight = layoutItems() * expandProgress();
        return mouseX >= this.x && mouseX <= this.x + this.width
                && mouseY >= this.y + CONTENT_TOP && mouseY < this.y + CONTENT_TOP + visibleContentHeight;
    }

    private static boolean isItemClickAreaHovered(Item item, int mouseX, int mouseY) {
        return mouseX >= item.getX() && mouseX <= item.getX() + item.getWidth()
                && mouseY >= item.getY() && mouseY < item.getY() + item.getHeight();
    }

    private float expandProgress() {
        float target = this.subOpen ? 1.0f : 0.0f;
        ClickGuiModule settings = ClickGuiModule.getInstance();
        if (settings == null || settings.animation.getValue() == ClickGuiModule.AnimationMode.NONE) {
            this.expandProgress.force(target);
            return target;
        }

        this.expandProgress.setEasing(settings.animation.getValue() == ClickGuiModule.AnimationMode.EXPO
                ? Easing.OUT_EXPO : Easing.OUT_CUBIC);
        return this.expandProgress.getAndUpdate(target);
    }
}
