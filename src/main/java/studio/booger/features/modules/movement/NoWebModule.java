package studio.booger.features.modules.movement;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.manager.TimerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class NoWebModule extends Module {
    public static NoWebModule INSTANCE;

    public final Setting<Mode> mode = mode("Mode", Mode.IGNORE);
    public final Setting<Boolean> onlySneak = bool("OnlySneak", false);
    public final Setting<Double> xzSpeed = num("XZSpeed", 26.700000000000003, 0.0, 100.0, 0.1);
    public final Setting<Double> ySpeed = num("YSpeed", 27.900000000000002, 0.0, 100.0, 0.1);
    public final Setting<Double> speed = num("Speed", 3.0, 0.0, 8.0, 0.1);

    private boolean working;

    public NoWebModule() {
        super("NoWeb", "Removes or changes cobweb slowdown.", Category.MOVEMENT);
        INSTANCE = this;

        xzSpeed.setVisibility(value -> mode.getValue() == Mode.CUSTOM);
        ySpeed.setVisibility(value -> mode.getValue() == Mode.CUSTOM);
        speed.setVisibility(value -> mode.getValue() == Mode.VANILLA || mode.getValue() == Mode.STRICT);
    }

    @Override
    public void onEnable() {
        working = false;
        releaseTimer();
    }

    @Override
    public void onDisable() {
        working = false;
        releaseTimer();
    }

    @Override
    public String getDisplayInfo() {
        String name = mode.getValue().name();
        return name.charAt(0) + name.substring(1).toLowerCase();
    }

    @Subscribe
    private void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) {
            working = false;
            releaseTimer();
            return;
        }

        working = shouldWork();
        if (!working) {
            releaseTimer();
            return;
        }

        switch (mode.getValue()) {
            case VANILLA -> mc.player.setDeltaMovement(
                    mc.player.getDeltaMovement().x,
                    -speed.getValue(),
                    mc.player.getDeltaMovement().z
            );
            case STRICT -> requestTimer();
            case CUSTOM, IGNORE -> releaseTimer();
        }
    }

    public boolean affects(Entity entity) {
        return isEnabled() && entity == mc.player && sneakOk();
    }

    public boolean sneakOk() {
        return !nullCheck() && (!onlySneak.getValue() || mc.options.keyShift.isDown());
    }

    public double xzScale() {
        return xzSpeed.getValue() / 100.0;
    }

    public double yScale() {
        return ySpeed.getValue() / 100.0;
    }

    private boolean shouldWork() {
        return !mc.player.onGround() && sneakOk() && isInWeb();
    }

    private boolean isInWeb() {
        AABB box = mc.player.getBoundingBox();
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (mc.level.getBlockState(pos).is(Blocks.COBWEB)) return true;
        }
        return false;
    }

    private void requestTimer() {
        if (Booger.timerManager != null) {
            Booger.timerManager.request(this, speed.getValue().floatValue(), TimerManager.PRIORITY_NO_WEB);
        }
    }

    private void releaseTimer() {
        if (Booger.timerManager != null) Booger.timerManager.release(this);
    }

    public enum Mode {
        VANILLA,
        STRICT,
        CUSTOM,
        IGNORE
    }

}
