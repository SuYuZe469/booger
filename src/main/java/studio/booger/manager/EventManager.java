package studio.booger.manager;

import studio.booger.Booger;
import studio.booger.event.Stage;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.entity.player.UpdateWalkingPlayerEvent;
import studio.booger.event.impl.input.KeyInputEvent;
import studio.booger.event.impl.input.MouseInputEvent;
import studio.booger.event.impl.network.ChatEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.Feature;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import studio.booger.features.modules.render.AmbienceModule;

public class EventManager extends Feature {

    public static float tickRate = 20.0f;
    private static long lastTimeUpdate = 0L;
    private static final float[] samples = new float[20];
    private static int sampleIndex = 0;

    private static void updateTps() {
        long now = System.currentTimeMillis();
        if (lastTimeUpdate != 0L) {
            float elapsed = (now - lastTimeUpdate) / 1000.0f;
            if (elapsed > 0.1f && elapsed < 5.0f) {
                float tps = Math.min(20.0f, 20.0f / elapsed);
                samples[sampleIndex] = tps;
                sampleIndex = (sampleIndex + 1) % samples.length;
                float sum = 0.0f;
                int count = 0;
                for (float s : samples) {
                    if (s > 0) {
                        sum += s;
                        count++;
                    }
                }
                if (count > 0) {
                    tickRate = sum / count;
                }
            }
        }
        lastTimeUpdate = now;
    }

    public void init() {
        EVENT_BUS.register(this);
    }

    public void onUnload() {
        EVENT_BUS.unregister(this);
    }

    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (nullCheck())
            return;
        Booger.moduleManager.onTick();
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        Booger.serverManager.onPacketReceived();
        if (event.getPacket() instanceof ClientboundSetTimePacket packet) {
            Booger.serverManager.update();

            updateTps();

            if (AmbienceModule.INSTANCE != null) {
                AmbienceModule.INSTANCE.handleTimePacket(packet);
                if (AmbienceModule.INSTANCE.shouldCancelTimePacket()) event.cancel();
            }
        }
        if (event.getPacket() instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload)
                && payload instanceof BrandPayload(String brand)) {
            Booger.serverManager.setServerBrand(brand);
        }
    }

    @Subscribe
    public void onWorldRender(Render3DEvent event) {
        Booger.moduleManager.onRender3D(event);
    }

    @Subscribe
    public void onRenderGameOverlayEvent(Render2DEvent event) {
        Booger.moduleManager.onRender2D(event);
    }

    @Subscribe
    public void onKeyInput(KeyInputEvent event) {
        Booger.moduleManager.onKeyInput(event.getKey(), event.getAction());
    }

    @Subscribe
    public void onMouseInput(MouseInputEvent event) {
        Booger.moduleManager.onMouseInput(event.getButton(), event.getAction());
    }

    @Subscribe
    public void onChatSent(ChatEvent event) {
        String message = event.getMessage();
        if (!message.startsWith(Booger.commandManager.getCommandPrefix())) {
            return;
        }
        event.cancel();
        Booger.commandManager.onChatSent(message);
    }
}
