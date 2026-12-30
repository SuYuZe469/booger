package studio.booger.features.modules.misc;

import studio.booger.Booger;
import studio.booger.event.impl.input.MouseInputEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.MessageSignatures;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;

@Oa7hInclude
public class FriendModule extends Module {
    public static FriendModule INSTANCE;

    public final Setting<Boolean> sendMessage = bool("SendMessage", false);
    public final Setting<Boolean> mcf = bool("MCF", true);

    public FriendModule() {
        super("Friend", "Manage friends with mouse targeting.", Category.MISC);
        INSTANCE = this;
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == MouseInputEvent.class ? 100 : 0;
    }

    public static boolean isTabFriend(String name) {
        return Booger.friendManager != null && Booger.friendManager.isFriend(name);
    }

    public static boolean isFriendFeatureEnabled() {
        return INSTANCE != null && INSTANCE.enabled.getValue();
    }

    @Subscribe
    @Oa7hExclude
    private void onMouseInput(MouseInputEvent event) {
        if (!mcf.getValue() || nullCheck() || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS) return;
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_MIDDLE) return;

        Player player = getTargetedPlayer();
        if (player == null) return;

        String name = player.getGameProfile().name();
        boolean friend = Booger.friendManager.isManualFriend(name);
        if (!friend && Booger.friendManager.addFriend(name)) {
            Command.sendMessage("{aqua} %s has been friended.", MessageSignatures.GENERAL, name);
            sendAddedFriendMessage(name);
            event.cancel();
        } else if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && friend) {
            Booger.friendManager.removeFriend(name);
            Command.sendMessage("{red} %s has been unfriended.", MessageSignatures.GENERAL, name);
            event.cancel();
        }
    }

    private Player getTargetedPlayer() {
        Entity entity = mc.crosshairPickEntity;
        if (!(entity instanceof Player) && mc.hitResult instanceof EntityHitResult hit) {
            entity = hit.getEntity();
        }
        return entity instanceof Player player && player != mc.player ? player : null;
    }

    @Oa7hExclude
    public static void sendAddedFriendMessage(String name) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !INSTANCE.sendMessage.getValue()
                || name == null || name.isBlank() || mc.getConnection() == null) return;

        mc.getConnection().sendCommand("msg " + name + " I Just Added You As Friend On Booger\uFF01");
    }
}
