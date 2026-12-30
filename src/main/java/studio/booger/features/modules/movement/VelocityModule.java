package studio.booger.features.modules.movement;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.UnsafeUtil;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public class VelocityModule extends Module {
    public static VelocityModule INSTANCE;

    public enum Mode {
        Cancel,
        Modify
    }

    public final Setting<Mode> mode = mode("Mode", Mode.Modify);
    public final Setting<Boolean> entityMotion = bool("EntityMotion", true);
    public final Setting<Boolean> explosions = bool("Explosions", true);

    public VelocityModule() {
        super("Velocity", "Modifies or cancels incoming velocity packets", Category.MOVEMENT);
        INSTANCE = this;
    }

    @Subscribe
    public void onPacket(PacketEvent.Receive event) {
        if (nullCheck()) return;
        if (event.getPacket() instanceof ClientboundExplodePacket packet) {
            if (explosions.getValue()) {
                if (mode.getValue() == Mode.Modify) {
                    UnsafeUtil.setField(packet, "playerKnockback", Optional.empty());
                }
            }
        }
        else if (event.getPacket() instanceof ClientboundSetEntityMotionPacket packet) {
            if (handleEntityMotion(packet)) {
                event.cancel();
            }
        }
    }

    public static boolean handleTranslatedExplosion(ClientboundExplodePacket packet) {
        VelocityModule module = INSTANCE;
        if (module == null || !module.isEnabled() || module.nullCheck() || !module.explosions.getValue()) {
            return false;
        }
        if (module.mode.getValue() == Mode.Modify) {
            UnsafeUtil.setField(packet, "playerKnockback", Optional.empty());
            return false;
        }
        return module.mode.getValue() == Mode.Cancel;
    }

    public static boolean handleTranslatedEntityMotion(ClientboundSetEntityMotionPacket packet) {
        VelocityModule module = INSTANCE;
        return module != null && module.isEnabled() && !module.nullCheck() && module.handleEntityMotion(packet);
    }

    private boolean handleEntityMotion(ClientboundSetEntityMotionPacket packet) {
        if (!entityMotion.getValue() || mc.player == null || packet.getId() != mc.player.getId()) {
            return false;
        }

        if (mode.getValue() == Mode.Cancel) {
            return true;
        } else if (mode.getValue() == Mode.Modify) {
            UnsafeUtil.setField(packet, "movement", Vec3.ZERO);
            return false;
        }
        return false;
    }
}
