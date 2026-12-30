package studio.booger.features.gui.items.buttons;

import studio.booger.Booger;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.KeyboardUtil;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class BindButton
        extends Button {
    private final Setting<Bind> setting;
    public boolean isListening;

    public BindButton(Setting<Bind> setting) {
        super(setting.getDisplayName());
        this.setting = setting;
        this.width = 15;
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        offerDescription(this.setting, mouseX, mouseY);
        int color = ClickGuiModule.getInstance().color.getValue().getRGB();
        RenderUtil.rect(context, this.x, this.y, this.x + (float) this.width + 7.4f, this.y + (float) this.height - 0.5f, this.getState() ? (!this.isHovering(mouseX, mouseY) ? 0x11555555 : -2007673515) : (!this.isHovering(mouseX, mouseY) ? Booger.colorManager.getColorWithAlpha(y, ClickGuiModule.getInstance().color.getValue().getAlpha()) : Booger.colorManager.getColorWithAlpha(y, ClickGuiModule.getInstance().topColor.getValue().getAlpha())));
        boolean modePicker = isModePickerVisible(mouseX, mouseY);
        if (this.isListening) {
            drawString("Press a Key...", this.x + 2.3f, this.y - 1.7f - (float) BoogerGui.getClickGui().getTextOffset(), -1);
        } else if (modePicker) {
            Module module = setting.getFeature() instanceof Module value ? value : null;
            if (module == null) {
                drawString(this.setting.getDisplayName(), this.x + 2.3f, this.y - 1.7f - (float) BoogerGui.getClickGui().getTextOffset(), -1);
            } else {
                int toggleColor = module.getBindMode() == Module.BindMode.TOGGLE ? -1 : 0xFF777777;
                int holdColor = module.getBindMode() == Module.BindMode.HOLD ? -1 : 0xFF777777;
                drawString("Toggle", this.x + 2.3f, this.y - 1.7f - (float) BoogerGui.getClickGui().getTextOffset(), toggleColor);
                drawString("Hold", this.x + 38.0f, this.y - 1.7f - (float) BoogerGui.getClickGui().getTextOffset(), holdColor);
            }
        } else {
            String str = KeyboardUtil.getKeyName(setting.getValue());
            drawString(this.setting.getDisplayName() + " " + str, this.x + 2.3f, this.y - 1.7f - (float) BoogerGui.getClickGui().getTextOffset(), this.getState() ? -1 : -5592406);
        }
    }

    @Override
    public void update() {
        this.setHidden(!this.setting.isVisible());
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && !this.isListening && isModePickerVisible(mouseX, mouseY)
                && setting.getFeature() instanceof Module module) {
            float split = this.x + Math.max(32.0f, this.width * 0.5f);
            module.bindMode.setValue(mouseX < split ? Module.BindMode.TOGGLE : Module.BindMode.HOLD);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.isListening) {
            if (mouseButton != 0 && mouseButton != 1) {
                this.setting.setValue(new Bind(-mouseButton - 2));
                this.onMouseClick();
            }
        } else if (this.isHovering(mouseX, mouseY)) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        }
    }

    @Override
    public boolean onKeyPressed(int key) {
        if (!this.isListening) return false;

        Bind bind = new Bind(key);
        if (key == GLFW.GLFW_KEY_DELETE
                || key == GLFW.GLFW_KEY_BACKSPACE
                || key == GLFW.GLFW_KEY_ESCAPE) {
            bind = new Bind(-1);
        }
        this.setting.setValue(bind);
        this.onMouseClick();
        return true;
    }

    @Override
    public void toggle() {
        this.isListening = !this.isListening;
    }

    @Override
    public boolean getState() {
        return !this.isListening;
    }

    private boolean isModePickerVisible(int mouseX, int mouseY) {
        return setting.getFeature() instanceof Module module && setting == module.bind
                && this.isHovering(mouseX, mouseY)
                && (GLFW.glfwGetKey(mc.getWindow().handle(), GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(mc.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
    }
}
