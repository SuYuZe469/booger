package studio.booger.features.modules.movement;
import studio.booger.event.impl.entity.PushEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
public class NoPushModule extends Module {
    private static NoPushModule INSTANCE;

    public NoPushModule() {
        super("NoPush", "Prevents entity and block pushes", Category.MOVEMENT);
        INSTANCE = this;
    }

    public static boolean isActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    @Subscribe public void onPush(PushEvent event) { event.cancel(); }
}
