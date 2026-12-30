package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import studio.booger.Booger;
import studio.booger.features.modules.Module;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

@Oa7hInclude
public class NoFallModule extends Module {
    public NoFallModule() {
        super("NoFall", "Removes fall damage", Category.PLAYER);
    }


    @Oa7hExclude
    @Override
    public void onTick() {
        if (!mc.player.onGround() && Booger.positionManager.getFallDistance() > 3) {
            sendNoFallPacket();
        }
    }

    private void sendNoFallPacket() {

        boolean bl = mc.player.horizontalCollision;
        ServerboundMovePlayerPacket.PosRot packet = new ServerboundMovePlayerPacket.PosRot(
                mc.player.getX(), mc.player.getY() + 0.000000001, mc.player.getZ(),
                mc.player.getYRot(), mc.player.getXRot(), false, bl);
        mc.player.connection.send(packet);
    }
}
