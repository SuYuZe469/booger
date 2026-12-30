package studio.booger.handler;

import studio.booger.Booger;
import studio.booger.event.impl.network.ChatEvent;
import studio.booger.features.modules.misc.ChatModule;
import studio.booger.features.modules.player.NoEffectModule;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;

import static studio.booger.util.traits.Util.EVENT_BUS;

public class NetworkHandler {

    public static void handleUpdateAttributes(ClientboundUpdateAttributesPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!NoEffectModule.disablesSlowness() || minecraft.player == null
                || packet.getEntityId() != minecraft.player.getId()) {
            return;
        }

        net.minecraft.world.effect.MobEffects.SLOWNESS.value()
                .removeAttributeModifiers(minecraft.player.getAttributes());
    }

    public static boolean handleSendChat(String content) {
        return EVENT_BUS.post(new ChatEvent(content));
    }

    public static String handleAppendChatPrefix(String message) {
        ChatModule module = Booger.moduleManager.getModuleByClass(ChatModule.class);
        if (module != null && module.isEnabled()) {
            if (!message.startsWith("/") && !message.startsWith(".")) {
                if (module.prefix.getValue()) {
                    String p = module.prefixMode.getValue().getText();
                    if (!message.startsWith("!") && !message.startsWith(">")) {
                        message = p + message;
                    }
                }
            }
        }
        return message;
    }
}
