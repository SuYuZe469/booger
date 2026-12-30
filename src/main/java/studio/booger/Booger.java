package studio.booger;

import studio.booger.features.commands.impl.HoprcCommand;
import studio.booger.features.gui.BoogerGui;
import studio.booger.manager.*;
import studio.booger.util.BuildConfig;
import studio.booger.util.TextUtil;
import tech.Oa7hTeam.obfuscate.vm.Virtualize;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Booger implements ModInitializer, ClientModInitializer {

    public static float TIMER = 1f;

    public static final Logger LOGGER = LogManager.getLogger("Booger");
    public static ServerManager serverManager;
    public static ColorManager colorManager;
    public static RotationManager rotationManager;
    public static TimerManager timerManager;
    public static SwitchManager switchManager;
    public static PositionManager positionManager;
    public static HoleManager holeManager;
    public static EventManager eventManager;
    public static PopManager popManager;
    public static SpeedManager speedManager;
    public static CommandManager commandManager;
    public static FriendManager friendManager;
    public static YegouManager yegouManager;
    public static ModuleManager moduleManager;
    public static ConfigManager configManager;
    public static FontManager fontManager;
    public static FontRenderManager fontRenderManager;
    public static ShaderManager shaderManager;

    @Override
    @Virtualize
    public void onInitialize() {
        LOGGER.info("Pre-initializing {} v{}",
                BuildConfig.NAME, BuildConfig.VERSION);
        configManager = new ConfigManager();
        fontManager = new FontManager();
        fontRenderManager = new FontRenderManager();
        shaderManager = new ShaderManager();
        eventManager = new EventManager();
        popManager = new PopManager();
        serverManager = new ServerManager();
        rotationManager = new RotationManager();
        timerManager = new TimerManager();
        switchManager = new SwitchManager();
        positionManager = new PositionManager();
        friendManager = new FriendManager();
        yegouManager = new YegouManager();
        colorManager = new ColorManager();
        commandManager = new CommandManager();
        moduleManager = new ModuleManager();
        speedManager = new SpeedManager();
        holeManager = new HoleManager();

        HoprcCommand.registerEffect();
        TextUtil.init();
    }

    @Override
    public void onInitializeClient() {
        LOGGER.info("Initializing {}", BuildConfig.NAME);

        long startTime = System.nanoTime();

        eventManager.init();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> timerManager.reset());
        popManager.init();
        commandManager.init();
        moduleManager.init();
        configManager.addConfig(BoogerGui.getClickGui());
        fontManager.init();
        friendManager.init();
        yegouManager.init();

        configManager.load();
        colorManager.init();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> configManager.save()));

        long endTime = System.nanoTime();

        LOGGER.info("Initialized {} in {}ms",
                BuildConfig.NAME, (endTime - startTime) / 1000000.0);
    }
}
