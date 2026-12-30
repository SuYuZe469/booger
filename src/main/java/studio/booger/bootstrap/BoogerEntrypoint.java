package studio.booger.bootstrap;

import studio.booger.Booger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;

import java.util.concurrent.atomic.AtomicBoolean;

public final class BoogerEntrypoint implements ModInitializer, ClientModInitializer {

    private static final Booger DELEGATE = new Booger();
    private static final AtomicBoolean COMMON_INITIALIZED = new AtomicBoolean();
    private static final AtomicBoolean CLIENT_INITIALIZED = new AtomicBoolean();

    @Override
    public void onInitialize() {
        initializeCommon();
    }

    @Override
    public void onInitializeClient() {
        initializeCommon();
        if (CLIENT_INITIALIZED.compareAndSet(false, true)) {
            DELEGATE.onInitializeClient();
        }
    }

    private static void initializeCommon() {
        if (COMMON_INITIALIZED.compareAndSet(false, true)) {
            DELEGATE.onInitialize();
        }
    }
}
