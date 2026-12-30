package studio.booger.features.modules.client;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.lang.Translations;
import studio.booger.util.input.ImeOverlay;

import java.awt.Color;

public class ClientSetting extends Module {
    private static ClientSetting INSTANCE;

    public final Setting<Translations.Language> language =
            mode("Language", Translations.Language.ENGLISH);
    public final Setting<Boolean> theme = bool("Theme", true);
    public final Setting<Boolean> mainMenuBottomLeft = bool("MainMenuBottomLeft", false,
            "Moves the title-screen button column to the bottom-left corner; off keeps the vanilla centered layout.");
    public final Setting<Boolean> autoConfig = bool("AutoConfig", true);

    public final Setting<Boolean> inputFix = bool("InputFix", false,
            "Shows the Windows IME candidate window and suppresses the IME while not typing.");
    public final Setting<Boolean> inputFixHorizontal = bool("InputFixHorizontal", true);
    public final Setting<Boolean> inputFixAutoPosition = bool("InputFixAutoPos", false);
    public final Setting<Float> inputFixX = num("InputFixX", 218.0f, 0.0f, 1000.0f, 1.0f);
    public final Setting<Float> inputFixY = num("InputFixY", 170.0f, 0.0f, 1000.0f, 1.0f);
    public final Setting<Float> inputFixRadius = num("InputFixRadius", 0.0f, 0.0f, 10.0f, 1.0f);
    public final Setting<Color> inputFixBackgroundColor = color("InputFixBackground", 30, 30, 40, 42);
    public final Setting<Color> inputFixCompositionColor = color("InputFixComposition", 80, 200, 120, 255);
    public final Setting<Color> inputFixTextColor = color("InputFixText", 255, 255, 255, 255);
    public final Setting<Boolean> portalGui = bool("PortalGui", true,
            "Allows opening Chat and ClickGUI while standing inside Nether Portals.");

    public final Setting<Boolean> itemPhysics = bool("ItemPhysics", true,
            "Applies realistic tumbling in the air and flat laying on the ground for dropped items.");
    public final Setting<Float> itemPhysicsWeight = num("ItemWeight", 0.5f, 0.1f, 2.0f, 0.1f);
    public final Setting<Float> itemPhysicsSpeed = num("ItemRotSpeed", 5.0f, 0.1f, 5.0f, 0.1f);

    public ClientSetting() {
        super("ClientSetting", "Global client settings.", Category.CLIENT);
        enabled.setValueNoEvent(true);

        inputFixHorizontal.setParent(inputFix);
        inputFixAutoPosition.setParent(inputFix);
        inputFixRadius.setParent(inputFix);
        inputFixBackgroundColor.setParent(inputFix);
        inputFixCompositionColor.setParent(inputFix);
        inputFixTextColor.setParent(inputFix);
        inputFixX.setParent(inputFix);
        inputFixY.setParent(inputFix);

        inputFixX.setVisibility(value -> inputFix.getValue() && !inputFixAutoPosition.getValue());
        inputFixY.setVisibility(value -> inputFix.getValue() && !inputFixAutoPosition.getValue());

        itemPhysicsWeight.setParent(itemPhysics);
        itemPhysicsSpeed.setParent(itemPhysics);

        INSTANCE = this;
    }

    @Override
    public void onTick() {
        ImeOverlay.tick();
    }

    @Override
    public void enable() {
        enabled.setValueNoEvent(true);
    }

    @Override
    public void disable() {
        enabled.setValueNoEvent(true);
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    public static Translations.Language nameLanguage() {
        return INSTANCE == null ? Translations.Language.ENGLISH : INSTANCE.language.getValue();
    }

    public static ClientSetting getInstance() {
        return INSTANCE;
    }

    public static boolean portalGui() {
        return INSTANCE != null && INSTANCE.portalGui.getValue();
    }

    public static boolean isItemPhysics() {
        return INSTANCE != null && INSTANCE.itemPhysics.getValue();
    }

    public static boolean isMainMenuBottomLeft() {
        return INSTANCE != null && INSTANCE.mainMenuBottomLeft.getValue();
    }

    public static float getItemPhysicsWeight() {
        return INSTANCE == null ? 0.5f : INSTANCE.itemPhysicsWeight.getValue();
    }

    public static float getItemPhysicsSpeed() {
        return INSTANCE == null ? 1.0f : INSTANCE.itemPhysicsSpeed.getValue();
    }

    public static void saveAutoConfig() {
        ClientSetting setting = INSTANCE;
        if (setting != null && setting.autoConfig.getValue() && Booger.configManager != null) {
            Booger.configManager.saveModules();
        }
    }
}
