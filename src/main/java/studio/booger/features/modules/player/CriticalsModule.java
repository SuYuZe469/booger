package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.features.modules.combat.KillAuraModule;
import studio.booger.features.modules.misc.KeyPearlModule;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import studio.booger.Booger;
import studio.booger.ducks.network.IPlayerMovePacket;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;

@Oa7hInclude
public class CriticalsModule extends Module {
    public static CriticalsModule INSTANCE;

    public final Setting<Mode> mode = mode("Mode", Mode.OldNCP);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", true);
    public final Setting<Boolean> onlyAuraActive = bool("OnlyAuraActive", false);
    public final Setting<Boolean> movePause = bool("MovePause", false);
    public final Setting<Boolean> setNoGround = bool("SetNoGround", false);
    public final Setting<Boolean> autoJump = bool("AutoJump", false);
    public final Setting<Boolean> mini = bool("Mini", true);
    public final Setting<Double> motionY = num("MotionY", 0.05, 0.0, 1.0, 0.001);
    public final Setting<Boolean> airStuck = bool("AirStuck", false);
    public final Setting<Double> stuckTicks = num("StuckTicks", 10.0, 1.0, 20.0, 1.0);
    public final Setting<Boolean> autoDisable = bool("AutoDisable", true);
    public final Setting<Boolean> crawlingDisable = bool("CrawlingDisable", true);
    public final Setting<Boolean> autoMode = bool("AutoMode", false);

    private boolean requireJump;
    private boolean wasHoldingWeapon;
    private boolean isStucking;
    private int currentStuckTicks;

    public CriticalsModule() {
        super("Criticals", "Forces critical hits using packet or ground modes.", Category.PLAYER);
        INSTANCE = this;

        onlyGround.setVisibility(value -> mode.getValue() != Mode.Ground);
        setNoGround.setVisibility(value -> mode.getValue() == Mode.Ground);
        autoJump.setVisibility(value -> mode.getValue() == Mode.Ground);
        mini.setVisibility(value -> mode.getValue() == Mode.Ground && autoJump.getValue());
        motionY.setVisibility(value -> mode.getValue() == Mode.Ground && autoJump.getValue());
        airStuck.setVisibility(value -> mode.getValue() == Mode.Ground);
        stuckTicks.setVisibility(value -> mode.getValue() == Mode.Ground && airStuck.getValue());
        autoDisable.setVisibility(value -> mode.getValue() == Mode.Ground);
        crawlingDisable.setVisibility(value -> mode.getValue() == Mode.Ground);

        mini.setParent(autoJump);
        motionY.setParent(autoJump);
        stuckTicks.setParent(airStuck);
    }

    @Oa7hExclude
    @Override
    public String getDisplayInfo() {
        if (autoMode.getValue()) {
            return mode.getValue().name() + (isHoldingWeapon() ? " [Active]" : " [Idle]");
        }
        return mode.getValue().name();
    }

    @Override
    public void onEnable() {
        isStucking = false;
        currentStuckTicks = 0;
        wasHoldingWeapon = isHoldingWeapon();
        requireJump = true;

        if (nullCheck()) return;
        if (mode.getValue() == Mode.Ground && shouldDisableGroundMode()) {
            if (autoDisable.getValue()) disable();
            return;
        }

        if (mode.getValue() == Mode.Ground && autoJump.getValue() && mc.player.onGround()) {
            jump();
        }
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        isStucking = false;
        currentStuckTicks = 0;
        requireJump = false;
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck()) return;

        if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            isStucking = false;
            currentStuckTicks = 0;
        }

        if (mode.getValue() != Mode.Ground || !airStuck.getValue() || !isStucking) return;
        if (event.getPacket() instanceof ClientboundSetEntityMotionPacket packet
                && packet.getId() == mc.player.getId()) {
            event.cancel();
        } else if (event.getPacket() instanceof ClientboundExplodePacket) {
            event.cancel();
        }
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || KeyPearlModule.isThrowing() || isPausedByConditions()) return;

        if (autoMode.getValue() && !isHoldingWeapon()) return;

        if (mode.getValue() == Mode.Ground) {
            if (setNoGround.getValue()
                    && event.getPacket() instanceof ServerboundMovePlayerPacket
                    && event.getPacket() instanceof IPlayerMovePacket packet) {
                packet.booger$setOnGround(false);
            }
            return;
        }

        if (!(event.getPacket() instanceof ServerboundInteractPacket packet) || !isAttack(packet)) return;

        Entity entity = mc.level.getEntity(packet.entityId);
        if (entity == null || entity instanceof EndCrystal) return;
        if (onlyGround.getValue() && !mc.player.onGround() && !mc.player.getAbilities().flying) return;
        if (mc.player.isInLava() || mc.player.isInWater()) return;

        doCrit(entity);
    }

    @Oa7hExclude
    @Subscribe
    private void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (autoMode.getValue()) {
            boolean holding = isHoldingWeapon();
            if (!holding) {
                wasHoldingWeapon = false;
                return;
            }
            if (!wasHoldingWeapon) {
                requireJump = true;
                wasHoldingWeapon = true;
            }
        }

        if (mode.getValue() != Mode.Ground || isPausedByConditions()) return;

        if (mc.player.onGround()) {
            isStucking = false;
            currentStuckTicks = 0;
        }

        if (isStucking && airStuck.getValue()) {
            currentStuckTicks++;
            if (currentStuckTicks > stuckTicks.getValue().intValue()) {
                isStucking = false;
            } else {
                mc.player.setDeltaMovement(Vec3.ZERO);
            }
        }

        if (shouldDisableGroundMode()) {
            if (autoDisable.getValue()) disable();
            return;
        }

        if (mc.player.onGround() && autoJump.getValue() && requireJump) {
            jump();
            requireJump = false;
            if (airStuck.getValue()) {
                isStucking = true;
                currentStuckTicks = 0;
            }
        }
    }

    @Oa7hExclude
    private boolean isHoldingWeapon() {
        if (mc.player == null) return false;
        ItemStack stack = mc.player.getMainHandItem();
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)
                || stack.getItem() instanceof MaceItem || stack.getItem() instanceof TridentItem;
    }

    @Oa7hExclude
    private boolean isPausedByConditions() {
        Module maceSpoof = Booger.moduleManager == null ? null : Booger.moduleManager.getModuleByName("MaceSpoof");
        if (maceSpoof != null && maceSpoof.isEnabled()) return true;

        if (onlyAuraActive.getValue()) {
            KillAuraModule killAura = Booger.moduleManager == null
                    ? null : Booger.moduleManager.getModuleByClass(KillAuraModule.class);
            if (killAura == null || !killAura.isEnabled()) return true;
        }

        return movePause.getValue() && isMoving();
    }

    @Oa7hExclude
    private boolean shouldDisableGroundMode() {
        return (crawlingDisable.getValue() && mc.player.isVisuallyCrawling())
                || (isMoving() && autoDisable.getValue());
    }

    @Oa7hExclude
    private boolean isMoving() {
        return mc.player != null && (mc.player.xxa != 0.0f || mc.player.zza != 0.0f);
    }

    @Oa7hExclude
    private boolean isStatic() {
        if (mc.player == null) return true;
        Vec3 motion = mc.player.getDeltaMovement();
        return motion.x == 0.0 && mc.player.onGround() && motion.z == 0.0;
    }

    @Oa7hExclude
    private void jump() {
        if (mini.getValue()) {
            Vec3 motion = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(motion.x, motionY.getValue(), motion.z);
        } else {
            mc.player.jumpFromGround();
        }
    }

    private void doCrit(Entity entity) {
        switch (mode.getValue()) {
            case UpdatedNCP -> sendCrit(entity, 2.71875E-7, 0.0);
            case Strict -> {
                mc.player.crit(entity);
                sendPosition(0.062600301692775, false);
                sendPosition(0.07260029960661, false);
                sendPosition(0.0, false);
                sendPosition(0.0, false);
            }
            case NCP -> sendCrit(entity, 0.0625, 0.0);
            case OldNCP -> {
                mc.player.crit(entity);
                sendPosition(1.058293536E-5, false);
                sendPosition(9.16580235E-6, false);
                sendPosition(1.0371854E-7, false);
            }
            case Hypixel2K22 -> {
                mc.player.crit(entity);
                sendPosition(0.0045, true);
                sendPosition(1.52121E-4, false);
                sendPosition(0.3, false);
                sendPosition(0.025, false);
            }
            case Packet -> sendCrit(entity, 5.0E-4, 1.0E-4);
            case BBTT -> {
                if (isMoving() || !isStatic()) return;
                sendPosition(0.0, true);
                sendPosition(0.0625, false);
                sendPosition(0.045, false);
            }
            case Ground -> {

            }
        }
    }

    @Oa7hExclude
    private void sendCrit(Entity entity, double first, double second) {
        mc.player.crit(entity);
        sendPosition(first, false);
        sendPosition(second, false);
    }

    @Oa7hExclude
    private void sendPosition(double yOffset, boolean onGround) {
        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                mc.player.getX(),
                mc.player.getY() + yOffset,
                mc.player.getZ(),
                onGround,
                mc.player.horizontalCollision
        ));
    }

    @Oa7hExclude
    private boolean isAttack(ServerboundInteractPacket packet) {
        return packet.action.getType() == ServerboundInteractPacket.ActionType.ATTACK;
    }

    public enum Mode {
        UpdatedNCP,
        Strict,
        NCP,
        OldNCP,
        Hypixel2K22,
        Packet,
        Ground,
        BBTT
    }
}
