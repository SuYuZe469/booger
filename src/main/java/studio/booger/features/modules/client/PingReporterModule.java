package studio.booger.features.modules.client;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Timer;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.concurrent.ThreadLocalRandom;

public class PingReporterModule extends Module {
    public static PingReporterModule INSTANCE;
    public final Setting<Double> delay = num("Delay", 10.5, 1.0, 60.0, 0.5);
    public final Setting<Boolean> antiSpam = bool("AntiSpam", true, "Appends 4 random letters to bypass server spam filters.");

    private final Timer timer = new Timer();

    public PingReporterModule() {
        super("PingReporter", "Automatically reports your current ping in chat periodically.", Category.CLIENT);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        timer.reset();
    }

    @Subscribe
    public void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        if (timer.passedMs((long) (delay.getValue() * 1000.0))) {
            int currentPing = getPing();
            String payload = "MyPing is " + currentPing + "!";
            if (antiSpam.getValue()) {
                payload = payload + " " + randomLetters();
            }
            if (payload.length() > 256) {
                payload = payload.substring(0, 256);
            }

            sendChatMessage(payload);
            timer.reset();
        }
    }
    private static String randomLetters() {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        return sb.toString();
    }
    private int getPing() {
        if (mc.getConnection() == null || mc.player == null) {
            return 0;
        }

        PlayerInfo playerInfo = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return playerInfo != null ? playerInfo.getLatency() : 0;
    }
    private void sendChatMessage(String message) {
        if (mc.getConnection() != null) {
            mc.getConnection().sendChat(message);
        }
    }

    @Override
    public String getInfo() {
        return getPing() + "ms";
    }
}
