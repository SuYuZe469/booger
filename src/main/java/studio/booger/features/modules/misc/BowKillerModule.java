package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.*;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class BowKillerModule extends Module {

    public static BowKillerModule INSTANCE;

    public enum Mode {
        Default,
        Height
    }

    public final Setting<Mode> mode = mode("Mode", Mode.Default);
    public final Setting<Double> runs = num("Runs", 10.0, 0.0, 200.0, 1.0);
    public final Setting<Double> buffer = num("Buffer", 70.0, 0.0, 200.0, 1.0);
    public final Setting<Integer> teleports = num("Teleports", 0, 0, 100);
    public final Setting<Integer> interval = num("Interval", 25, 0, 100);
    public final Setting<Boolean> always = bool("Always", false);

    public final Setting<Boolean> rotate = bool("Rotate", false);
    public final Setting<Boolean> predict = bool("Predict", false);
    public final Setting<Integer> ticks = num("Ticks", 1, 0, 5);
    public final Setting<Integer> height = num("Height", 10, 0, 170);

    private int packets = 0;
    private boolean cancelling = false;
    private int teleportID = 0;

    public BowKillerModule() {
        super("BowKiller", "Instant bow exploit that deals insane damage.", Category.MISC);
        INSTANCE = this;

        height.setVisibility(v -> mode.getValue() == Mode.Height);
        predict.setVisibility(v -> rotate.getValue());
        ticks.setVisibility(v -> rotate.getValue());
    }

    @Override
    public void onEnable() {
        packets = 0;
        cancelling = false;
        teleportID = 0;
    }

    @Subscribe
    public void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (!mc.player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BOW)
                && !mc.player.getItemInHand(InteractionHand.OFF_HAND).is(Items.BOW)) {
            this.cancelling = false;
            this.packets = 0;
            return;
        }

        if (mc.player.isUsingItem()) {
            if (this.cancelling) {
                this.packets++;
            }
        } else {
            this.packets = 0;
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck()) return;

        if (event.getPacket() instanceof ClientboundPlayerPositionPacket packet) {
            this.teleportID = packet.id();
        }
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) return;

        if (event.getPacket() instanceof ServerboundUseItemPacket) {
            if (mc.player.onGround() && (mc.player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BOW)
                    || mc.player.getItemInHand(InteractionHand.OFF_HAND).is(Items.BOW))) {
                this.cancelling = true;
            }
        }

        if (event.getPacket() instanceof ServerboundPlayerActionPacket packet) {
            if (packet.getAction() == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) {
                if (mc.player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BOW)
                        || mc.player.getItemInHand(InteractionHand.OFF_HAND).is(Items.BOW)) {

                    this.cancelling = false;

                    sendPacket(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));

                    if ((double) this.packets < this.runs.getValue() * 2.0 && !this.always.getValue()) {
                        return;
                    }

                    boolean collision = mc.player.horizontalCollision;

                    int totalRuns = (int) (this.runs.getValue() + this.buffer.getValue());
                    for (int n = 0; n < totalRuns; n++) {

                        if (this.interval.getValue() != 0 && n != 0 && n % this.interval.getValue() == 0) {
                            for (int i = 0; i < this.teleports.getValue(); i++) {
                                sendPacket(new ServerboundAcceptTeleportationPacket(this.teleportID));
                            }
                        }

                        float[] rotations = aim();
                        float yaw = rotations != null ? rotations[0] : mc.player.getYRot();
                        float pitch = rotations != null ? rotations[1] : mc.player.getXRot();

                        if (this.mode.getValue() == Mode.Default) {
                            sendPacket(new ServerboundMovePlayerPacket.PosRot(
                                    mc.player.getX(), mc.player.getY() + 1.3E-13, mc.player.getZ(),
                                    yaw, pitch, true, collision
                            ));
                            sendPacket(new ServerboundMovePlayerPacket.PosRot(
                                    mc.player.getX(), mc.player.getY() + 2.7E-13, mc.player.getZ(),
                                    yaw, pitch, false, collision
                            ));
                        } else if (this.mode.getValue() == Mode.Height) {
                            shift(this.height.getValue());
                            mc.player.setOnGround(true);
                        }
                    }
                    this.packets = 0;
                }
            }
        }
    }

    private void shift(int heightValue) {
        int chargeY = charge(heightValue);
        int n4 = (int) Math.abs(chargeY / 10.0);
        n4 = n4 > 20 ? 1 : n4;

        BlockPos currentPos = mc.player.blockPosition();
        BlockPos targetPos1 = currentPos.offset(0, chargeY, 0);
        BlockPos targetPos2 = currentPos.offset(0, chargeY + 1, 0);
        Vec3 startPos = mc.player.position();
        boolean collision = mc.player.horizontalCollision;

        if (!empty(targetPos1, targetPos2)) {
            return;
        }

        Entity vehicle = mc.player.getVehicle();
        if (vehicle != null) {
            for (int i = 0; i < n4 - 1; ++i) {
                sendPacket(ServerboundMoveVehiclePacket.fromEntity(vehicle));
            }
            double x = vehicle.getX();
            double y = vehicle.getY();
            double z = vehicle.getZ();
            vehicle.setPos(x, y + chargeY, z);
            sendPacket(ServerboundMoveVehiclePacket.fromEntity(vehicle));
            for (int i = 0; i < 2; ++i) {
                vehicle.setPos(startPos);
                sendPacket(ServerboundMoveVehiclePacket.fromEntity(vehicle));
            }
            return;
        }

        for (int i = 0; i < n4 - 1; ++i) {
            sendPacket(new ServerboundMovePlayerPacket.StatusOnly(false, collision));
        }

        sendPacket(new ServerboundMovePlayerPacket.Pos(
                mc.player.getX(), mc.player.getY() + chargeY, mc.player.getZ(), false, collision
        ));

        for (int i = 0; i < 2; ++i) {
            sendPacket(new ServerboundMovePlayerPacket.Pos(
                    startPos.x, startPos.y, startPos.z, false, collision
            ));
        }
    }

    private int charge(int heightValue) {
        BlockPos pos = mc.player.blockPosition();
        int targetY = pos.getY() + heightValue;
        while (targetY > pos.getY()) {
            BlockPos checkPos = new BlockPos(pos.getX(), targetY, pos.getZ());
            if (empty(checkPos, checkPos.above())) {
                return targetY - pos.getY();
            }
            targetY--;
        }
        return 0;
    }

    private boolean empty(BlockPos pos1, BlockPos pos2) {
        return empty(pos1) && empty(pos2);
    }

    private boolean empty(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.canBeReplaced() && mc.level.getFluidState(pos).isEmpty() && !state.is(Blocks.POWDER_SNOW);
    }

    private float[] aim() {
        if (!rotate.getValue()) return null;
        Player targetEnemy = getClosestEnemy();
        if (targetEnemy == null) return null;

        Vec3 targetPos = targetEnemy.position().add(0, targetEnemy.getEyeHeight() / 2.0, 0);

        if (predict.getValue()) {
            Vec3 velocity = targetEnemy.getDeltaMovement();
            targetPos = targetPos.add(velocity.scale(ticks.getValue()));
        }

        return getRotations(mc.player.getEyePosition(), targetPos);
    }

    private Player getClosestEnemy() {
        double closestDistance = Double.MAX_VALUE;
        Player closestPlayer = null;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            double dist = mc.player.distanceToSqr(p);
            if (dist < closestDistance) {
                closestDistance = dist;
                closestPlayer = p;
            }
        }
        return closestPlayer;
    }

    private float[] getRotations(Vec3 from, Vec3 to) {
        double diffX = to.x - from.x;
        double diffY = to.y - from.y;
        double diffZ = to.z - from.z;
        double diffXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float yaw = (float) Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(diffY, diffXZ));

        return new float[]{
                mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()),
                mc.player.getXRot() + Mth.wrapDegrees(pitch - mc.player.getXRot())
        };
    }

    private void sendPacket(net.minecraft.network.protocol.Packet<?> packet) {
        if (mc.player != null && mc.player.connection != null) {
            mc.player.connection.send(packet);
        }
    }
}
