package studio.booger.util.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

public final class IasAccountCompat {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("ias");

    private static volatile long lastInterceptAt;

    private IasAccountCompat() {
    }

    public static boolean isLoaded() {
        return LOADED;
    }

    public static String currentAccountName() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getUser() == null ? "" : minecraft.getUser().getName();
    }

    public static void markIntercepted() {
        lastInterceptAt = System.currentTimeMillis();
    }

    public static boolean isInterceptActive() {
        return System.currentTimeMillis() - lastInterceptAt < 1_000L;
    }
}
