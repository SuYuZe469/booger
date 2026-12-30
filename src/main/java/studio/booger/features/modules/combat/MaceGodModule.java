package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

public class MaceGodModule extends Module {
    public static MaceGodModule INSTANCE;

    public final Setting<Integer> apt = num("APT", 3, 1, 20);
    public final Setting<Double> attackRange = num("AttackRange", 7.5, 1.0, 20.0, 0.1);
    public final Setting<Double> attackDelay = num("AttackDelay", 1800.0, 0.0, 2000.0, 10.0);
    public final Setting<Boolean> switchBypass = bool("SwitchBypass", true);
    public final Setting<Double> absorptionHeight = num("AbsorptionHeight", 64.0, 1.0, 500.0, 1.0);
    public final Setting<Double> normalHeight = num("NormalHeight", 40.0, 1.0, 500.0, 1.0);

    public final Setting<Boolean> stepDrop = bool("StepDrop", false);
    public final Setting<Double> stepHeight = num("StepHeight", 28.0, 1.0, 100.0, 1.0);

    private long lastAttackTime = 0L;

    public MaceGodModule() {
        super("MaceGod", "Pure packet sequence Mace instant smash.", Category.COMBAT);
        INSTANCE = this;

        stepHeight.setVisibility(v -> stepDrop.getValue());
    }

    @Override
    public void onEnable() {
        lastAttackTime = 0L;
    }

    @Override
    public void onDisable() {
        lastAttackTime = 0L;
        if (Booger.switchManager != null) {
            Booger.switchManager.revertOwned(this);
        }
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.player.connection == null) return;

        if (System.currentTimeMillis() - lastAttackTime < attackDelay.getValue().longValue()) {
            return;
        }

        Entity target = findTarget();
        if (target == null) return;

        if (switchBypass.getValue() && Booger.switchManager != null) {
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.MACE),
                    AntiCheatModule.SwitchMode.INVENTORY,
                    this
            );
            if (lease.isUsable()) {
                try {
                    executeAttackSequence(target);
                    lastAttackTime = System.currentTimeMillis();
                } finally {
                    Booger.switchManager.revert(lease);
                }
            }
        } else {
            if (mc.player.getMainHandItem().is(Items.MACE)) {
                executeAttackSequence(target);
                lastAttackTime = System.currentTimeMillis();
            }
        }
    }

    private void executeAttackSequence(Entity target) {
        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();
        boolean collision = mc.player.horizontalCollision;

        double totalDrop = hasAbsorption(target) ? absorptionHeight.getValue() : normalHeight.getValue();

        int loops = apt.getValue();
        for (int i = 0; i < loops; i++) {

            if (stepDrop.getValue()) {

                double step = Math.max(1.0, stepHeight.getValue());
                for (double h = step; h < totalDrop; h += step) {
                    double currentStepY = py - h;
                    for (int j = 0; j < 4; j++) {
                        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                                px, currentStepY, pz, false, collision));
                    }
                }

                double finalDropY = py - totalDrop;
                for (int j = 0; j < 4; j++) {
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                            px, finalDropY, pz, false, collision));
                }
            } else {

                double dropY = py - totalDrop;
                for (int j = 0; j < 4; j++) {
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                            px, dropY, pz, false, collision));
                }
            }

            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                    px, py, pz, false, collision));

            mc.player.connection.send(ServerboundInteractPacket.createAttackPacket(
                    target, mc.player.isShiftKeyDown()));

            mc.player.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
        }
    }

    private boolean hasAbsorption(Entity target) {
        if (target instanceof LivingEntity living) {
            return living.getAbsorptionAmount() > 0.0F
                    || living.hasEffect(MobEffects.ABSORPTION);
        }
        return false;
    }

    private Entity findTarget() {
        double rangeSq = attackRange.getValue() * attackRange.getValue();
        Player closest = null;
        double minDistance = Double.MAX_VALUE;

        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;

            double dist = mc.player.distanceToSqr(p);
            if (dist <= rangeSq && dist < minDistance) {
                minDistance = dist;
                closest = p;
            }
        }
        return closest;
    }
}
