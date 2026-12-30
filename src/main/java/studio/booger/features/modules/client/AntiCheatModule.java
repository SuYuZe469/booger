package studio.booger.features.modules.client;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public final class AntiCheatModule extends Module {
    private static AntiCheatModule INSTANCE;

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<Float> rotateSpeed = num("RotateSpeed", 180.0f, 1.0f, 180.0f, 5.0f);
    public final Setting<Boolean> moveFix = bool("MoveFix", false);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.MAIN);
    public final Setting<Integer> placeRange = num("PlaceRange", 2, 1, 5);
    public final Setting<Boolean> prediction = bool("Prediction", true);
    public final Setting<Double> predictionFactor = num("PredictionFactor", 1.4, 0.1, 3.0, 0.1);

    public final Setting<Boolean> oldVersion = bool("1.12", false);

    public final Setting<Boolean> accurate = bool("Accurate", false);
    public final Setting<Boolean> splitter = bool("Splitter", false);

    public AntiCheatModule() {
        super("AntiCheat", "Global interaction policy shared by combat modules.", Category.CLIENT);
        drawn.setValueNoEvent(false);
        enabled.setValueNoEvent(true);
        INSTANCE = this;

        rotateMode.description("项目所有请求转头模块共用的转头方式。NONE 不转头，SMOOTH 平滑转头，ONTICK 在 tick 中转头，C06 使用旋转数据包。");
        rotateSpeed.description("RotateMode 为 SMOOTH 时，每次更新允许转向的最大角度。数值越高转头越快。");
        moveFix.description("转头伪装期间按服务器朝向修正移动输入，避免前后左右方向与画面朝向不一致。");
        switchMode.description("项目所有物品切换模块共用的切换方式。NONE 不自动切换；NORMAL 切换可见热键栏；SILENT 静默热键栏；INVENTORY 从背包临时切换。");
        swingMode.description("全局默认挥手方式。AUTO 本地与服务端双向挥手；MAIN 强制主手；OFF 强制副手；PACKET 只发送挥手包（本地手部静止）；NONE 彻底静默。");
        placeRange.description("辅助放置寻找依赖方块时允许延伸的最大方块数。");
        enabled.description("AntiCheat 是全局策略模块，始终保持启用；此项仅用于配置兼容。");
        drawn.description("是否在 ArrayList 中显示 AntiCheat。默认隐藏，因为它始终处于工作状态。");
        bind.description("AntiCheat 没有可切换的启用状态，此快捷键仅保留用于配置兼容。");
        bindMode.description("AntiCheat 没有可切换的启用状态，此模式仅保留用于配置兼容。");
        displayName.description("AntiCheat 在 ClickGUI 和 ArrayList 中显示的名称。");
        rotateSpeed.setVisibility(value -> rotateMode.getValue() == RotateMode.SMOOTH);
        prediction.description("Uses EarthHack-style remote interpolation snapshots for combat prediction.");
        predictionFactor.description("Scales each server interpolation delta before prediction snapshots are built.");
        predictionFactor.setVisibility(value -> prediction.getValue());
        predictionFactor.setParent(prediction);
        oldVersion.description("Uses the pre-1.13 two-block crystal clearance check.");
        accurate.description("Do not ignore the age of dropped entities during placement checks.");
        splitter.description("Check all crystal hitbox points when selecting wall range.");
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

    public static AntiCheatModule getInstance() {
        return INSTANCE;
    }

    public static RotateMode globalRotateMode() {
        AntiCheatModule module = INSTANCE;
        return module == null ? RotateMode.NONE : module.rotateMode.getValue();
    }

    public static float globalRotateSpeed() {
        AntiCheatModule module = INSTANCE;
        return module == null ? 45.0f : module.rotateSpeed.getValue();
    }

    public static boolean globalMoveFix() {
        AntiCheatModule module = INSTANCE;
        return module != null && module.moveFix.getValue();
    }

    public static SwitchMode globalSwitchMode() {
        AntiCheatModule module = INSTANCE;
        return module == null ? SwitchMode.NONE : module.switchMode.getValue();
    }

    public static SwingMode globalSwingMode() {
        AntiCheatModule module = INSTANCE;
        return module == null ? SwingMode.AUTO : module.swingMode.getValue();
    }

    public static int globalPlaceRange() {
        AntiCheatModule module = INSTANCE;
        return module == null ? 1 : module.placeRange.getValue();
    }

    public static boolean predictionEnabled() {
        AntiCheatModule module = INSTANCE;
        return module == null || module.prediction.getValue();
    }

    public static double predictionFactor() {
        AntiCheatModule module = INSTANCE;
        return module == null ? 1.0 : module.predictionFactor.getValue();
    }

    public static boolean oldVersion() {
        AntiCheatModule module = INSTANCE;
        return module != null && module.oldVersion.getValue();
    }

    public static boolean accurate() {
        AntiCheatModule module = INSTANCE;
        return module != null && module.accurate.getValue();
    }

    public static boolean splitter() {
        AntiCheatModule module = INSTANCE;
        return module != null && module.splitter.getValue();
    }

    public enum RotateMode {
        NONE,
        SMOOTH,
        ONTICK,
        C06
    }

    public enum SwitchMode {
        NONE,
        NORMAL,
        SILENT,
        INVENTORY
    }

    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
