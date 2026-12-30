package studio.booger.features.modules.client;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

public final class AntiCrashModule extends Module {
    private static final long RECOVERY_WINDOW_MS = 30_000L;
    private static AntiCrashModule INSTANCE;
    private static long recoveryWindowStart;
    private static int recoveryCount;

    public final Setting<Boolean> logCrash = bool("LogCrash", true);
    public final Setting<Integer> maxRecoveries = num("MaxRecoveries", 3, 1, 10, 1);

    public AntiCrashModule() {
        super("AntiCrash", "Returns to the title screen after recoverable client exceptions.", Category.CLIENT);
        enabled.setValueNoEvent(true);
        INSTANCE = this;
    }

    public static boolean recover(Minecraft client, Throwable throwable) {
        AntiCrashModule module = INSTANCE;
        if (module != null && !module.enabled.getValue()) return false;
        if (throwable instanceof VirtualMachineError
                || "java.lang.ThreadDeath".equals(throwable.getClass().getName())) return false;

        long now = System.currentTimeMillis();
        if (now - recoveryWindowStart > RECOVERY_WINDOW_MS) {
            recoveryWindowStart = now;
            recoveryCount = 0;
        }
        int limit = module == null ? 3 : module.maxRecoveries.getValue();
        if (recoveryCount >= limit) return false;
        recoveryCount++;

        if (module == null || module.logCrash.getValue()) {
            Booger.LOGGER.error("Recovered from a client exception; returning to the title screen (attempt {}/{})",
                    recoveryCount, limit, throwable);
        }

        TitleScreen titleScreen = new TitleScreen();
        try {
            client.disconnect(titleScreen, false);
        } catch (Throwable cleanupFailure) {
            try {
                client.setScreen(titleScreen);
            } catch (Throwable screenFailure) {
                Booger.LOGGER.error("AntiCrash could not open the title screen", screenFailure);
                return false;
            }
        }
        return true;
    }
}
