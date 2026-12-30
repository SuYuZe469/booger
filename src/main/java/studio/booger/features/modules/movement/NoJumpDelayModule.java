package studio.booger.features.modules.movement;
import studio.booger.event.impl.entity.JumpDelayEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
public class NoJumpDelayModule extends Module {
    public NoJumpDelayModule() { super("NoJumpDelay", "Disables jump delay", Category.MOVEMENT); }
    @Subscribe public void onJumpDelay(JumpDelayEvent event) { event.setDelay(0); }
}
