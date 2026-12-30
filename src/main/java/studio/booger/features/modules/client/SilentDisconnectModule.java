package studio.booger.features.modules.client;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class SilentDisconnectModule extends Module {
    private static SilentDisconnectModule INSTANCE;
    private static Object manualConnection;

    public final Setting<Boolean> showReason = bool("ShowReason", true);

    public SilentDisconnectModule() {
        super("SilentDisconnect", "Keeps the client world visible after a server disconnect and shows the reason in chat.", Category.CLIENT);
        INSTANCE = this;
    }

    public static void markManualDisconnect(Minecraft client) {
        manualConnection = client == null ? null : client.getConnection();
    }

    public static boolean handleServerDisconnect(Object listener, DisconnectionDetails details) {
        SilentDisconnectModule module = INSTANCE;
        if (module == null || !module.isEnabled()) return false;
        if (listener == manualConnection) {
            manualConnection = null;
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return false;
        Component reason = details == null || details.reason() == null
                ? Component.literal("The server closed the connection.")
                : details.reason();
        client.execute(() -> {
            if (module.showReason.getValue() && client.gui != null) {
                client.gui.getChat().addMessage(Component.literal("[SilentDisconnect] ")
                        .withStyle(ChatFormatting.RED)
                        .append(reason));
            }
        });
        Booger.LOGGER.warn("Server disconnected while SilentDisconnect was enabled: {}", reason.getString());
        return true;
    }
}
