package studio.booger.features.modules.client;

import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.skin.SkinCacheEntry;
import studio.booger.features.modules.client.skin.SkinFetcher;
import studio.booger.features.settings.Setting;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public class SkinModule extends Module {
    private static SkinModule INSTANCE;

    public final Setting<String> playerName = str("Name", "Notch");
    public final Setting<ModelType> modelType = mode("Model", ModelType.SLIM);
    public final Setting<Boolean> cape = bool("Cape", true);
    public final Setting<CapeType> capeType = mode("CapeType", CapeType.CIALLO);

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Booger-SkinFetcher");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicLong requestGeneration = new AtomicLong();

    private volatile Future<?> currentTask;
    private volatile SkinCacheEntry currentEntry;
    private volatile LoadState loadState = LoadState.IDLE;
    private volatile String requestedName = "";

    public SkinModule() {
        super("Skin", "Changes your local skin and cape.", Category.CLIENT);
        capeType.setParent(cape);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        loadSkin(playerName.getValue());
    }

    @Override
    public void onDisable() {
        requestGeneration.incrementAndGet();
        cancelCurrentTask();
        currentEntry = null;
        loadState = LoadState.IDLE;
        requestedName = "";
    }

    @Override
    public void onTick() {
        String configuredName = playerName.getValue().trim();
        if (!configuredName.equals(requestedName)) {
            loadSkin(configuredName);
        }
    }

    @Override
    public String getDisplayInfo() {
        return switch (loadState) {
            case IDLE -> null;
            case LOADING -> "...";
            case SUCCESS -> currentEntry != null ? currentEntry.playerName() : null;
            case FAILED -> "Failed";
        };
    }

    public boolean hasSkin() {
        return isEnabled() && currentEntry != null;
    }

    public boolean isSkinRegistered() {
        SkinCacheEntry entry = currentEntry;
        return entry != null && entry.isRegistered();
    }

    public ClientAsset.Texture getSkinTexture() {
        SkinCacheEntry entry = currentEntry;
        if (entry == null) return null;
        Identifier identifier = entry.identifier();
        return new ClientAsset.ResourceTexture(identifier, identifier);
    }

    public PlayerModelType getModel() {
        if (modelType.getValue() == ModelType.SLIM) return PlayerModelType.SLIM;
        if (modelType.getValue() == ModelType.DEFAULT) return PlayerModelType.WIDE;

        SkinCacheEntry entry = currentEntry;
        return entry != null && entry.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE;
    }

    public boolean hasCape() {
        return isEnabled() && cape.getValue();
    }

    public ClientAsset.Texture getCapeTexture() {
        Identifier identifier = Identifier.fromNamespaceAndPath("booger", "cape/" + capeType.getValue().path());
        return new ClientAsset.ResourceTexture(identifier, identifier);
    }

    public static SkinModule getInstance() {
        return INSTANCE;
    }

    private void loadSkin(String rawName) {
        String name = rawName.trim();
        requestedName = name;
        long generation = requestGeneration.incrementAndGet();
        cancelCurrentTask();
        currentEntry = null;

        if (name.isEmpty()) {
            loadState = LoadState.FAILED;
            return;
        }

        SkinCacheEntry cached = SkinFetcher.getCached(name);
        if (cached != null) {
            currentEntry = cached;
            loadState = LoadState.SUCCESS;
            return;
        }

        loadState = LoadState.LOADING;
        currentTask = executor.submit(() -> {
            SkinCacheEntry entry = SkinFetcher.fetchSkin(name);
            if (generation != requestGeneration.get() || !isEnabled()) return;

            currentEntry = entry;
            loadState = entry == null ? LoadState.FAILED : LoadState.SUCCESS;
        });
    }

    private void cancelCurrentTask() {
        Future<?> task = currentTask;
        if (task != null) task.cancel(true);
        currentTask = null;
    }

    public enum ModelType {
        AUTO,
        DEFAULT,
        SLIM
    }

    public enum LoadState {
        IDLE,
        LOADING,
        SUCCESS,
        FAILED
    }

    public enum CapeType {
        CIALLO("ciallo.png"),
        CREEPER("creeper.png"),
        HAOCHEN("haochen.png"),
        MONV("monv.png"),
        RINAN("rinan.png"),
        XINGYE("xingye.png"),
        ZHENXUN("zhenxun.png");

        private final String path;

        CapeType(String path) {
            this.path = path;
        }

        public String path() {
            return path;
        }
    }
}
