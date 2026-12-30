package studio.booger.features.modules.client;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.ClientEvent;
import studio.booger.features.commands.Command;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;

import static studio.booger.features.commands.MessageSignatures.GENERAL;

public class ClickGuiModule extends Module {
    private static ClickGuiModule INSTANCE;

    private boolean openPending = false;

    public enum EnableRenderMode {
        FILL,
        FADE
    }

    public enum AnimationMode {
        NONE,
        CUBIC,
        EXPO
    }

    public final Setting<String> prefix = str("Prefix", ".");
    public final Setting<Color> color = color("Color", 101, 202, 219, 130, "Accent color.");
    public final Setting<Color> topColor = color("TopColor", 171, 225, 240, 118, "Header bar color.");
    public final Setting<Color> backgroundColor = color("BackgroundColor", 6, 6, 6, 0, "Panel body background color.");
    public final Setting<Color> moduleColor = color("ModuleColor", 0, 0, 0, 0, "Single module idle background color.");

    public final Setting<EnableRenderMode> enableRenderMode = mode("RenderMode", EnableRenderMode.FILL);
    public final Setting<Double> fadeLength = num("FadeLength", 0.2, 0.1, 1.0, 0.05);
    public final Setting<Color> activeColor = color("ActiveColor", 133, 185, 206, 0, "Color when module is enabled.");

    public final Setting<Color> enabledTextColor = color("EnabledText", 137, 211, 231, 255, "Text color when enabled.");
    public final Setting<Color> disabledTextColor = color("DisabledText", 137, 137, 137, 255, "Text color when disabled.");
    public final Setting<Color> subIndicatorColor = color("SubIndicatorColor", 243, 243, 243, 255, "Color for the + / - expansion icons.");

    public final Setting<Boolean> subArrow = bool("SubArrow", false, "Shows a > / v indicator for modules with settings.");
    public final Setting<Boolean> centerText = bool("CenterText", false, "Centers module and setting labels horizontally.");

    public final Setting<Boolean> background = bool("DarkenScreen", false, "Darkens the game screen behind the ClickGUI.");

    public final Setting<Boolean> rainbow = bool("Rainbow", false);
    public final Setting<Integer> rainbowHue = num("Delay", 240, 0, 600);
    public final Setting<Float> rainbowBrightness = num("Brightness", 139.7f, 1.0f, 255.0f);
    public final Setting<Float> rainbowSaturation = num("Saturation", 150.0f, 1.0f, 255.0f);

    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 5, 1, 20);
    public final Setting<Integer> blurStrength = num("BlurStrength", 100, 0, 100);

    public final Setting<Boolean> outline = bool("Outline", true, "Draw a thin border around each ClickGUI panel.");
    public final Setting<Color> outlineColor = color("OutlineColor", 99, 193, 219, 166, "Color used by ClickGUI borders.");

    public final Setting<Integer> fontOffset = num("FontOffset", -6, -20, 20, 1);
    public final Setting<AnimationMode> animation = mode("Animation", AnimationMode.CUBIC);

    public ClickGuiModule() {
        super("ClickGui", "Opens the ClickGui", Module.Category.CLIENT);
        setBind(GLFW.GLFW_KEY_RIGHT_SHIFT);
        this.drawn.setValueNoEvent(false);

        fadeLength.setVisibility(v -> enableRenderMode.getValue() == EnableRenderMode.FADE);
        rainbowHue.setVisibility(v -> rainbow.getValue());
        rainbowBrightness.setVisibility(v -> rainbow.getValue());
        rainbowSaturation.setVisibility(v -> rainbow.getValue());
        blurRadius.setVisibility(v -> blur.getValue());
        blurStrength.setVisibility(v -> blur.getValue());
        outlineColor.setVisibility(v -> outline.getValue());

        INSTANCE = this;
    }

    @Subscribe
    public void onSettingChange(ClientEvent event) {
        if (event.getType() == ClientEvent.Type.SETTING_UPDATE && event.getSetting().getFeature().equals(this)) {
            if (event.getSetting().equals(this.prefix)) {
                Booger.commandManager.setCommandPrefix(this.prefix.getPlannedValue());
                Command.sendMessage("Prefix set to {global} %s", GENERAL, Booger.commandManager.getCommandPrefix());
            }
            if (event.getSetting().equals(this.color)) {
                Booger.colorManager.setColor(this.color.getPlannedValue());
            }
        }
    }

    @Override
    public void onEnable() {
        if (nullCheck()) return;

        if (mc.screen instanceof ChatScreen) {
            openPending = true;
            return;
        }

        openPending = false;
        mc.setScreen(BoogerGui.getClickGui());
        ClientSetting.saveAutoConfig();
    }

    @Override
    public void onDisable() {
        openPending = false;
        ClientSetting.saveAutoConfig();
    }

    @Override
    public void onLoad() {
        Booger.colorManager.setColor(this.color.getValue());
        Booger.commandManager.setCommandPrefix(this.prefix.getValue());
    }

    @Override
    public void onTick() {
        if (openPending) {

            if (mc.screen instanceof ChatScreen) return;

            openPending = false;
            mc.setScreen(BoogerGui.getClickGui());
            ClientSetting.saveAutoConfig();
            return;
        }

        if (!(mc.screen instanceof BoogerGui)) {
            this.disable();
        }
    }

    public static ClickGuiModule getInstance() {
        return INSTANCE;
    }
}
