package studio.booger.features.modules.player;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.ducks.network.IPlayerMovePacket;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.HoleKickModule;
import studio.booger.features.modules.combat.MaceGodModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.EnchantmentUtil;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import mixin.render.AccessorClientLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.function.Predicate;

public class SpeedMineModule extends Module {
    public static final int ROTATION_PRIORITY = 900;
    public static SpeedMineModule INSTANCE;
    public static BlockPos secondPos;
    public static double progress;
    public static boolean ghost;
    public static boolean complete;
    public static volatile BlockPos noCollideTarget;

    public final Setting<Page> page = mode("Page", Page.PLACE);

    public final Setting<Boolean> noGhostHand = bool("1.21", false);
    public final Setting<Boolean> noCollide = bool("NoCollide", false);
    public final Setting<Double> range = num("Range", 6.0, 3.0, 10.0, 0.1);
    public final Setting<Double> stopDelay = num("StopDelay", 0.0, 0.0, 500.0, 1.0);
    public final Setting<Double> startDelay = num("StartDelay", 0.0, 0.0, 500.0, 1.0);
    public final Setting<Double> damage = num("Damage", 0.64, 0.0, 2.0, 0.01);
    public final Setting<Integer> maxBreak = num("MaxBreak", 20, 0, 20);
    public final Setting<Timing> timing = mode("Timing", Timing.ALL);
    public final Setting<Boolean> grimDisabler = bool("GrimDisabler", false);
    public final Setting<Boolean> instant = bool("Instant", true);
    public final Setting<Boolean> wait = bool("Wait", true);
    public final Setting<Boolean> mineAir = bool("MineAir", true);
    public final Setting<Boolean> doubleBreak = bool("DoubleBreak", true);
    public final Setting<Boolean> doubleMineSwitcher = bool("DoubleMineSwitcher", true);
    public final Setting<Double> keepTime = num("KeepTime", 600.0, 0.0, 2000.0, 1.0);

    public final Setting<Double> minHealth = num("MinHealth", 8.0, 0.0, 36.0, 0.5);
    public final Setting<Boolean> healthAbsorb = bool("HealthAbsorb", true);

    public final Setting<Boolean> enemyCheck = bool("EnemyCheck", true);
    public final Setting<Double> enemyRange = num("EnemyRange", 10.0, 1.0, 30.0, 0.5);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<Double> doubleBreakDelay = num("DoubleDelay", 50.0, 0.0, 500.0, 1.0);
    public final Setting<Double> doubleStart = num("Start", 0.9, 0.0, 2.0, 0.01);
    public final Setting<Double> timeOut = num("TimeOut", 1.52, 0.0, 2.0, 0.01);
    public final Setting<Boolean> setAir = bool("SetAir", false);
    public final Setting<Boolean> swing = bool("Swing", false);
    public final Setting<Boolean> endSwing = bool("EndSwing", false);
    public final Setting<SwingSide> swingSide = mode("SwingSide", SwingSide.SERVER);

    public final Setting<Boolean> unbreakableCancel = bool("UnbreakableCancel", false);
    public final Setting<Boolean> switchReset = bool("SwitchReset", false);
    public final Setting<Boolean> preferWeb = bool("PreferWeb", false);
    public final Setting<Boolean> preferHead = bool("PreferHead", true);
    public final Setting<Boolean> farCancel = bool("FarCancel", true);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", false);
    public final Setting<Boolean> webBypass = bool("WebBypass", false);
    public final Setting<Boolean> noWeb = bool("NoWeb", false);
    public final Setting<Boolean> checkWeb = bool("CheckWeb", false);
    public final Setting<Boolean> checkGround = bool("CheckGround", false);
    public final Setting<Boolean> smart = bool("Smart", true);
    public final Setting<Boolean> usingPause = bool("UsingPause", true);
    public final Setting<Boolean> macePause = bool("MacePause", true);
    public final Setting<Boolean> allowOffhand = bool("AllowOffhand", true);
    public final Setting<Boolean> bypassGround = bool("BypassGround", true);
    public final Setting<Double> bypassTime = num("BypassTime", 800.0, 0.0, 2000.0, 1.0);
    public final Setting<Bind> pause = key("Pause", Bind.none());

    public final Setting<Boolean> startRotate = bool("StartRotate", true);
    public final Setting<Boolean> endRotate = bool("EndRotate", true);
    public final Setting<Boolean> doubleEndRotate = bool("DoubleEndRotate", true);
    public final Setting<Boolean> doubleStartRotate = bool("DoubleStartRotate", false);
    public final Setting<Double> syncTime = num("Sync", 300.0, 0.0, 1000.0, 1.0);
    public final Setting<Boolean> yawStep = bool("YawStep", true);
    public final Setting<Boolean> fallFlying = bool("FallFlying", true);
    public final Setting<Double> steps = num("Steps", 1.0, 0.0, 1.0, 0.01);
    public final Setting<Boolean> onlyLooking = bool("OnlyLooking", false);
    public final Setting<Double> fov = num("Fov", 360.0, 0.0, 360.0, 0.1);
    public final Setting<Double> priority = num("Priority", 100.0, 0.0, 1000000.0, 1.0);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);

    public final Setting<Boolean> crystal = bool("Crystal", true);
    public final Setting<Boolean> onlyCev = bool("OnlyCev", false);
    public final Setting<Boolean> waitPlace = bool("WaitPlace", true);
    public final Setting<Boolean> spamPlace = bool("SpamPlace", false);
    public final Setting<Boolean> afterBreak = bool("AfterBreak", true);
    public final Setting<Boolean> detectProgress = bool("DetectProgress", true);
    public final Setting<Double> crystalProgress = num("Progress", 0.9, 0.0, 1.0, 0.01);
    public final Setting<Bind> obsidian = key("Obsidian", Bind.none());
    public final Setting<Bind> enderChest = key("EnderChest", Bind.none());
    public final Setting<Boolean> placeRotate = bool("PlaceRotate", true);
    public final Setting<Double> placeDelay = num("PlaceDelay", 100.0, 0.0, 1000.0, 1.0);

    public final Setting<Boolean> checkDouble = bool("CheckDouble", true);
    public final Setting<Animation> animation = mode("Animation", Animation.UP);
    public final Setting<MineEasing> ease = mode("Ease", MineEasing.CUBIC_OUT);
    public final Setting<MineEasing> fadeEase = mode("FadeEase", MineEasing.CUBIC_IN_OUT);
    public final Setting<Double> expandLine = num("ExpandLine", 0.0, 0.0, 1.0, 0.01);

    public final Setting<Color> startFill = color("StartFill", 98, 207, 216, 21);
    public final Setting<Color> startOutline = color("StartOutline", 105, 216, 216, 255);
    public final Setting<Color> endFill = color("EndFill", 98, 207, 216, 21);
    public final Setting<Color> endOutline = color("EndOutline", 105, 216, 216, 255);

    public final Setting<Color> doubleStartFill = color("DoubleStartFill", 98, 207, 216, 21);
    public final Setting<Color> doubleStartOutline = color("DoubleStartOutline", 105, 216, 216, 255);
    public final Setting<Color> doubleEndFill = color("DoubleEndFill", 98, 207, 216, 21);
    public final Setting<Color> doubleEndOutline = color("DoubleEndOutline", 105, 216, 216, 255);

    public final Setting<Boolean> text = bool("Text", true);
    public final Setting<Double> textScale = num("TextScale", 1.0, 0.1, 5.0, 0.1);
    public final Setting<Boolean> box = bool("Box", true);
    public final Setting<Boolean> outline = bool("Outline", true);

    private final Timer mineTimer = new Timer();
    private final Timer secondTimer = new Timer();
    private final Timer delayTimer = new Timer();
    private final Timer startTimer = new Timer();
    private final Timer placeTimer = new Timer();
    private final DecimalFormat decimal = new DecimalFormat("0.0");

    private BlockPos breakPos;
    private Direction breakSide;
    private Direction secondSide;
    private boolean startPacket;
    private boolean secondStartSent;
    private boolean secondBootstrapSent;
    private boolean secondSent;
    public boolean manualTarget = false;
    private boolean pendingMainStop;
    private boolean pendingSecondStop;
    private boolean waitingForCrystal;
    private boolean sendGroundPacket;
    private boolean sendingGrimStop;
    private int breakNumber;
    private double breakFinalTime = Double.MAX_VALUE;
    private double secondFinalTime = Double.MAX_VALUE;
    private long lastEndBreak;
    private long mainGeneration;
    private long secondGeneration;
    private Runnable deferredMainStop;
    private Runnable deferredSecondStop;

    private int revertSlot = -1;
    private long revertTime = -1L;

    public SpeedMineModule() {
        super("SpeedMine", "ForeverHack packet mining and DoubleBreak.", Category.PLAYER);
        INSTANCE = this;
        configureVisibility();
        configureParents();
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        if (eventType == TickEvent.Pre.class || eventType == TickEvent.Post.class) {
            return ROTATION_PRIORITY;
        }
        return eventType == PacketEvent.Send.class ? -200 : 0;
    }

    private void configureVisibility() {
        noGhostHand.setVisibility(value -> on(Page.GENERAL));
        noCollide.setVisibility(value -> on(Page.GENERAL));
        range.setVisibility(value -> on(Page.GENERAL));
        stopDelay.setVisibility(value -> on(Page.GENERAL));
        startDelay.setVisibility(value -> on(Page.GENERAL));
        damage.setVisibility(value -> on(Page.GENERAL));
        maxBreak.setVisibility(value -> on(Page.GENERAL));
        timing.setVisibility(value -> on(Page.GENERAL));
        grimDisabler.setVisibility(value -> on(Page.GENERAL));
        instant.setVisibility(value -> on(Page.GENERAL));
        wait.setVisibility(value -> on(Page.GENERAL) && !instant.getValue());
        mineAir.setVisibility(value -> on(Page.GENERAL) && wait.getValue() && !instant.getValue());
        doubleBreak.setVisibility(value -> on(Page.GENERAL));
        doubleMineSwitcher.setVisibility(value -> on(Page.GENERAL));
        keepTime.setVisibility(value -> on(Page.GENERAL) && doubleMineSwitcher.getValue());

        minHealth.setVisibility(value -> on(Page.GENERAL) && doubleMineSwitcher.getValue());
        healthAbsorb.setVisibility(value -> on(Page.GENERAL) && doubleMineSwitcher.getValue());
        enemyCheck.setVisibility(value -> on(Page.GENERAL) && doubleMineSwitcher.getValue());
        enemyRange.setVisibility(value -> on(Page.GENERAL) && doubleMineSwitcher.getValue() && enemyCheck.getValue());

        switchMode.setVisibility(value -> on(Page.GENERAL));
        doubleBreakDelay.setVisibility(value -> on(Page.GENERAL));
        doubleStart.setVisibility(value -> on(Page.GENERAL));
        timeOut.setVisibility(value -> on(Page.GENERAL));
        setAir.setVisibility(value -> on(Page.GENERAL));
        swing.setVisibility(value -> on(Page.GENERAL));
        endSwing.setVisibility(value -> on(Page.GENERAL));
        swingSide.setVisibility(value -> on(Page.GENERAL));

        unbreakableCancel.setVisibility(value -> on(Page.CHECK));
        switchReset.setVisibility(value -> on(Page.CHECK));
        preferWeb.setVisibility(value -> on(Page.CHECK));
        preferHead.setVisibility(value -> on(Page.CHECK));
        farCancel.setVisibility(value -> on(Page.CHECK));
        onlyGround.setVisibility(value -> on(Page.CHECK));
        webBypass.setVisibility(value -> on(Page.CHECK));
        noWeb.setVisibility(value -> on(Page.CHECK));
        checkWeb.setVisibility(value -> on(Page.CHECK));
        checkGround.setVisibility(value -> on(Page.CHECK));
        smart.setVisibility(value -> on(Page.CHECK));
        usingPause.setVisibility(value -> on(Page.CHECK));
        allowOffhand.setVisibility(value -> on(Page.CHECK));
        bypassGround.setVisibility(value -> on(Page.CHECK));
        bypassTime.setVisibility(value -> on(Page.CHECK));
        pause.setVisibility(value -> on(Page.CHECK));

        startRotate.setVisibility(value -> on(Page.ROTATION));
        endRotate.setVisibility(value -> on(Page.ROTATION));
        doubleEndRotate.setVisibility(value -> on(Page.ROTATION));
        doubleStartRotate.setVisibility(value -> on(Page.ROTATION));
        syncTime.setVisibility(value -> on(Page.ROTATION));
        yawStep.setVisibility(value -> on(Page.ROTATION));
        fallFlying.setVisibility(value -> on(Page.ROTATION));
        steps.setVisibility(value -> on(Page.ROTATION));
        onlyLooking.setVisibility(value -> on(Page.ROTATION));
        fov.setVisibility(value -> on(Page.ROTATION));
        priority.setVisibility(value -> on(Page.ROTATION));
        rotateMode.setVisibility(value -> on(Page.ROTATION));

        crystal.setVisibility(value -> on(Page.PLACE));
        onlyCev.setVisibility(value -> on(Page.PLACE));
        waitPlace.setVisibility(value -> on(Page.PLACE));
        spamPlace.setVisibility(value -> on(Page.PLACE));
        afterBreak.setVisibility(value -> on(Page.PLACE));
        detectProgress.setVisibility(value -> on(Page.PLACE));
        crystalProgress.setVisibility(value -> on(Page.PLACE));
        obsidian.setVisibility(value -> on(Page.PLACE));
        enderChest.setVisibility(value -> on(Page.PLACE));
        placeRotate.setVisibility(value -> on(Page.PLACE));
        placeDelay.setVisibility(value -> on(Page.PLACE));

        checkDouble.setVisibility(value -> on(Page.RENDER));
        animation.setVisibility(value -> on(Page.RENDER));
        ease.setVisibility(value -> on(Page.RENDER));
        fadeEase.setVisibility(value -> on(Page.RENDER));
        expandLine.setVisibility(value -> on(Page.RENDER));
        startFill.setVisibility(value -> on(Page.RENDER));
        startOutline.setVisibility(value -> on(Page.RENDER));
        endFill.setVisibility(value -> on(Page.RENDER));
        endOutline.setVisibility(value -> on(Page.RENDER));

        doubleStartFill.setVisibility(value -> on(Page.RENDER));
        doubleStartOutline.setVisibility(value -> on(Page.RENDER));
        doubleEndFill.setVisibility(value -> on(Page.RENDER));
        doubleEndOutline.setVisibility(value -> on(Page.RENDER));

        text.setVisibility(value -> on(Page.RENDER));
        textScale.setVisibility(value -> on(Page.RENDER));
        box.setVisibility(value -> on(Page.RENDER));
        outline.setVisibility(value -> on(Page.RENDER));
    }

    private void configureParents() {
        doubleMineSwitcher.setParent(doubleBreak);
        keepTime.setParent(doubleMineSwitcher);

        minHealth.setParent(doubleMineSwitcher);
        healthAbsorb.setParent(doubleMineSwitcher);
        enemyCheck.setParent(doubleMineSwitcher);
        enemyRange.setParent(enemyCheck);

        doubleBreakDelay.setParent(doubleBreak);
        doubleStart.setParent(doubleBreak);
        timeOut.setParent(doubleBreak);
        doubleEndRotate.setParent(doubleBreak);
        doubleStartRotate.setParent(doubleBreak);

        allowOffhand.setParent(usingPause);
        bypassTime.setParent(bypassGround);
        fallFlying.setParent(yawStep);
        steps.setParent(yawStep);
        onlyLooking.setParent(yawStep);
        fov.setParent(onlyLooking);

        onlyCev.setParent(crystal);
        waitPlace.setParent(crystal);
        spamPlace.setParent(crystal);
        afterBreak.setParent(crystal);
        detectProgress.setParent(crystal);
        crystalProgress.setParent(detectProgress);
        textScale.setParent(text);
    }

    private boolean on(Page expected) {
        return page.getValue() == expected;
    }

    private boolean isLowHealth() {
        double min = minHealth.getValue();
        if (min <= 0.0 || mc.player == null) return false;
        float hp = mc.player.getHealth();
        if (healthAbsorb.getValue()) hp += mc.player.getAbsorptionAmount();
        return hp < min;
    }

    private boolean hasEnemyNearby() {
        if (mc.level == null || mc.player == null) return false;
        double rangeSq = enemyRange.getValue() * enemyRange.getValue();
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            if (mc.player.distanceToSqr(p) <= rangeSq) return true;
        }
        return false;
    }

    private boolean shouldBlockSwitch() {
        if (!isLowHealth()) return false;
        return !enemyCheck.getValue() || hasEnemyNearby();
    }

    @Override
    public void onEnable() {
        resetAll();
    }

    @Override
    public void onDisable() {
        forceRevertSlot();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revert();
        resetAll();
    }

    private void resetAll() {
        forceRevertSlot();
        breakPos = null;
        noCollideTarget = null;
        breakSide = null;
        secondPos = null;
        secondSide = null;
        startPacket = false;
        secondStartSent = false;
        secondBootstrapSent = false;
        secondSent = false;
        manualTarget = false;
        pendingMainStop = false;
        pendingSecondStop = false;
        deferredMainStop = null;
        deferredSecondStop = null;
        waitingForCrystal = false;
        sendGroundPacket = false;
        ghost = false;
        complete = false;
        progress = 0.0;
        breakNumber = 0;
        breakFinalTime = Double.MAX_VALUE;
        secondFinalTime = Double.MAX_VALUE;
        mainGeneration++;
        secondGeneration++;
    }

    public static BlockPos getBreakPos() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE.breakPos : null;
    }

    public BlockPos getCurrentPos() {
        return this.breakPos;
    }

    public BlockPos getDoublePos() {
        return secondPos;
    }

    public void breakCurrentInstant() {
        if (this.breakPos != null && !isAir(this.breakPos)) {
            stopMain();
        }
    }

    public static boolean isInstantReady(BlockPos pos) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || pos == null) return false;

        if (pos.equals(INSTANCE.breakPos)) {
            if (ghost) return true;
            if (complete) return true;
            if (progress >= 1.0) return true;
            if (INSTANCE.breakFinalTime != Double.MAX_VALUE && INSTANCE.mineTimer.passedMs((long) INSTANCE.breakFinalTime)) {
                return true;
            }
        }
        if (INSTANCE.doubleBreak.getValue() && pos.equals(secondPos)) {
            if (INSTANCE.secondSent) return true;
            if (INSTANCE.secondFinalTime != Double.MAX_VALUE && INSTANCE.secondTimer.passedMs((long) INSTANCE.secondFinalTime)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isMining(BlockPos pos) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || pos == null) return false;
        return pos.equals(INSTANCE.breakPos) || (INSTANCE.doubleBreak.getValue() && pos.equals(secondPos));
    }

    public static void setSecondPos(BlockPos pos) {
        if (INSTANCE != null) INSTANCE.setSecondary(pos);
    }

    private void setSecondary(BlockPos pos) {
        secondPos = pos == null ? null : pos.immutable();
        secondSide = null;
        secondStartSent = false;
        secondBootstrapSent = false;
        secondSent = false;
        pendingSecondStop = false;
        deferredSecondStop = null;
        secondTimer.reset();
        secondGeneration++;
    }

    public static boolean handleManualAttack(BlockPos pos, Direction side) {
        SpeedMineModule module = INSTANCE;
        if (module == null || !module.isEnabled() || nullCheck() || mc.player.isCreative()) return false;
        if (module.isUsingPaused()) return false;

        boolean selected = module.selectTarget(pos, side, true, true);
        if (selected) {
            module.manualTarget = true;
        }
        return selected;
    }

    public void mine(BlockPos pos) {
        if (nullCheck() || pos == null || !isEnabled()) return;
        if (mc.player.isCreative()) {
            mc.gameMode.startDestroyBlock(pos, getClickSide(pos));
            return;
        }

        if (this.manualTarget && shouldPauseForManualTarget()) {
            return;
        }

        if (pos.equals(this.breakPos)) {
            return;
        }

        selectTarget(pos, null, false, true);
    }

    private boolean selectTarget(BlockPos pos, Direction side, boolean manual, boolean startImmediately) {
        if (pos == null || pos.equals(breakPos) || isAir(pos) || unbreakable(pos) || !inRange(pos)) return false;
        if (noWeb.getValue() && isWeb(pos)) return false;
        if (preferWeb.getValue() && isWeb(breakPos)) return false;
        if (preferHead.getValue() && isHeadTarget(breakPos)) return false;
        Direction resolvedSide = side == null ? getClickSideStrict(pos) : side;
        if (resolvedSide == null) return false;

        breakPos = pos.immutable();
        breakSide = resolvedSide;
        manualTarget = manual;
        startPacket = false;
        pendingMainStop = false;
        deferredMainStop = null;
        waitingForCrystal = false;
        breakNumber = 0;
        ghost = false;
        complete = false;
        progress = 0.0;
        noCollideTarget = null;
        mineTimer.reset();
        startTimer.reset();
        mainGeneration++;

        if (startImmediately && startTimer.passedMs(startDelay.getValue().longValue())) {
            startMain();
        }
        return true;
    }

    public boolean shouldPauseForManualTarget() {
        if (!this.manualTarget) {
            return false;
        }
        if (this.breakPos == null || isAir(this.breakPos) || unbreakable(this.breakPos) || !inRange(this.breakPos)) {
            this.manualTarget = false;
            return false;
        }
        return true;
    }

    private boolean shouldPauseForMace() {
        return macePause.getValue() && MaceGodModule.INSTANCE != null && MaceGodModule.INSTANCE.isEnabled();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || shouldPauseForMace()) return;
        handleRevertSlot();
        runDeferredStops();
        if (timing.getValue() != Timing.POST) updateMining();
        refreshNoCollideTarget();
    }

    @Subscribe
    public void onPostTick(TickEvent.Post event) {
        if (nullCheck() || shouldPauseForMace()) return;
        handleRevertSlot();
        if (timing.getValue() != Timing.PRE) updateMining();
        refreshNoCollideTarget();
    }

    private void refreshNoCollideTarget() {
        noCollideTarget = noCollide.getValue() && progress >= 1.0 && breakPos != null ? breakPos : null;
    }

    private void runDeferredStops() {
        if (deferredMainStop != null) {
            Runnable action = deferredMainStop;
            deferredMainStop = null;
            action.run();
        }
        if (deferredSecondStop != null) {
            Runnable action = deferredSecondStop;
            deferredSecondStop = null;
            action.run();
        }
    }

    private void handleRevertSlot() {

        if (revertSlot != -1 && (shouldBlockSwitch() || System.currentTimeMillis() >= revertTime)) {
            if (mc.player != null && mc.player.connection != null) {
                mc.player.getInventory().setSelectedSlot(revertSlot);
                mc.player.connection.send(new ServerboundSetCarriedItemPacket(revertSlot));
            }
            revertSlot = -1;
            revertTime = -1L;
        }
    }

    private void forceRevertSlot() {
        if (revertSlot != -1 && mc.player != null && mc.player.connection != null) {
            mc.player.getInventory().setSelectedSlot(revertSlot);
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(revertSlot));
        }
        revertSlot = -1;
        revertTime = -1L;
    }

    private void updateMining() {
        if (mc.player.isCreative()) {
            resetAll();
            return;
        }

        if (noWeb.getValue() && isWeb(breakPos)) clearMain();
        if (noWeb.getValue() && isWeb(secondPos)) setSecondary(null);

        updateSecondary();

        if (breakPos == null) {
            breakNumber = 0;
            progress = 0.0;
            return;
        }
        if (unbreakable(breakPos)) {
            if (unbreakableCancel.getValue()) clearMain();
            return;
        }
        if (!inRange(breakPos)) {
            if (farCancel.getValue()) clearMain();
            return;
        }
        if (isUsingPaused() || pause.getValue().isDown()) return;

        boolean air = isAir(breakPos);
        if (air) {
            complete = true;
            breakNumber = 0;
            handleAirTarget();
            if (!wait.getValue() && !instant.getValue()) {
                clearMain();
            }
            return;
        }

        complete = false;
        int tool = getBestToolSlot(breakPos);
        breakFinalTime = getBreakTime(breakPos, tool, damage.getValue());
        progress = breakFinalTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, mineTimer.getPassedTimeMs() / breakFinalTime);

        if (!startPacket) {
            if (maxBreak.getValue() > 0 && breakNumber >= maxBreak.getValue()) return;
            if (startTimer.passedMs(startDelay.getValue().longValue())) startMain();
            return;
        }

        if (waitingForCrystal && waitPlace.getValue()) {
            if (hasCrystalAbove(breakPos)) {
                waitingForCrystal = false;
            } else if (!placeTimer.passedMs(placeDelay.getValue().longValue())) {
                return;
            } else {
                waitingForCrystal = false;
            }
        }

        if (crystal.getValue() && canPlaceCrystal(breakPos.above()) && placeTimer.passedMs(placeDelay.getValue().longValue())) {
            boolean ready = !detectProgress.getValue() || progress >= crystalProgress.getValue();
            if (ready && tryPlaceCrystal()) return;
        }
        if (onlyGround.getValue() && !mc.player.onGround()) return;

        if (HoleKickModule.INSTANCE != null && HoleKickModule.INSTANCE.isHoleKickTarget(breakPos)) {
            return;
        }

        if (!delayTimer.passedMs(stopDelay.getValue().longValue())
                || !mineTimer.passedMs((long) breakFinalTime)
                || System.currentTimeMillis() - lastEndBreak < doubleBreakDelay.getValue()) return;
        stopMain();
    }

    private void handleAirTarget() {
        if (breakPos == null || !placeTimer.passedMs(placeDelay.getValue().longValue())) return;
        if (enderChest.getValue().isDown()) {
            placeBoundBlock(Blocks.ENDER_CHEST);
        } else if (obsidian.getValue().isDown()) {
            placeBoundBlock(Blocks.OBSIDIAN);
        }
    }

    private void updateSecondary() {
        if (!doubleBreak.getValue()) {
            if (secondPos != null) setSecondary(null);
            return;
        }
        if (secondPos == null) return;
        if (isAir(secondPos) || unbreakable(secondPos) || !inRange(secondPos)) {
            setSecondary(null);
            return;
        }

        int secondaryTool = getBestHotbarToolSlot(secondPos);
        secondFinalTime = getBreakTime(secondPos, secondaryTool, 1.0);

        if (!SwitchEatModule.isEating() && secondTimer.passedMs((long) (secondFinalTime * timeOut.getValue()))) {
            setSecondary(null);
            return;
        }

        if (breakPos != null && !startPacket && !pendingMainStop) return;

        if (!secondStartSent) {
            BlockPos target = secondPos;
            Direction side = getSecondSide();
            long generation = secondGeneration;
            if (side == null) {
                setSecondary(null);
                return;
            }
            queueRotation(target, side, doubleStartRotate.getValue(), RotationStage.SECOND_START, generation, () -> {
                if (!isCurrentSecondary(target, generation) || secondStartSent) return;
                secondTimer.reset();
                if (!secondBootstrapSent) {
                    sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
                    sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, side);
                    sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
                    secondBootstrapSent = true;
                } else if (!target.equals(breakPos)) {
                    sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
                }
                secondStartSent = true;
            });
            return;
        }

        if (breakPos != null && !startPacket && !pendingMainStop) return;
        if (secondPos.equals(breakPos) || secondSent || pendingSecondStop) return;

        if (mc.player.isUsingItem() || SwitchEatModule.isEating()) {
            return;
        }

        if (!secondTimer.passedMs((long) (secondFinalTime * doubleStart.getValue()))
                || System.currentTimeMillis() - lastEndBreak < doubleBreakDelay.getValue()) {
            return;
        }

        BlockPos target = secondPos;
        Direction side = getSecondSide();
        long generation = secondGeneration;
        if (side == null) {
            setSecondary(null);
            return;
        }
        pendingSecondStop = true;
        Runnable stop = () -> {
            try {
                if (!isCurrentSecondary(target, generation) || secondSent) return;
                withDoubleMineTool(target, () -> {
                    if (!isCurrentSecondary(target, generation) || secondSent) return;
                    sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, side);
                    if (endSwing.getValue()) swing();
                    secondSent = true;
                    lastEndBreak = System.currentTimeMillis();
                });
            } finally {
                pendingSecondStop = false;
            }
        };
        queueRotation(target, side, doubleEndRotate.getValue(), RotationStage.SECOND_STOP, generation,
                () -> deferOrRunSecondary(stop));
    }

    private void startMain() {
        BlockPos target = breakPos;
        Direction side = getMainSide();
        long generation = mainGeneration;
        if (target == null || side == null || startPacket) return;
        queueRotation(target, side, startRotate.getValue(), RotationStage.MAIN_START, generation, () -> {
            if (!isCurrentMain(target, generation) || startPacket || isAir(target)) return;
            mineTimer.reset();
            delayTimer.reset();
            waitingForCrystal = false;
            if (swing.getValue()) swing();

            if (doubleBreak.getValue()) {
                if (secondPos == null || isAir(secondPos)) {
                    setSecondary(target);
                    secondFinalTime = getBreakTime(target, getBestToolSlot(target), 1.0);
                }
                if (target.equals(secondPos) && !secondBootstrapSent) {
                    sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
                    sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, side);
                    secondBootstrapSent = true;
                    secondStartSent = true;
                    secondTimer.reset();
                } else if (!target.equals(secondPos)) {
                    sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
                    sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, side);
                }
            }

            sendAction(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, side);
            startPacket = true;
            startTimer.reset();
        });
    }

    private void stopMain() {
        if (pendingMainStop) return;
        BlockPos target = breakPos;
        Direction side = getMainSide();
        long generation = mainGeneration;
        if (target == null || side == null) return;
        pendingMainStop = true;
        Runnable stop = () -> {
            try {
                if (!isCurrentMain(target, generation) || !startPacket || isAir(target)) return;
                withMainTool(target, () -> {
                    if (!isCurrentMain(target, generation) || !startPacket || isAir(target)) return;
                    sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, side);
                    if (endSwing.getValue()) swing();
                    lastEndBreak = System.currentTimeMillis();
                    breakNumber++;
                    delayTimer.reset();
                    startTimer.reset();
                    if (setAir.getValue()) mc.level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
                    if (afterBreak.getValue() && crystal.getValue()) attackCrystalsAround(target);
                    ghost = true;
                });
            } finally {
                pendingMainStop = false;
            }
        };
        queueRotation(target, side, endRotate.getValue(), RotationStage.MAIN_STOP, generation,
                () -> deferOrRunMain(stop));
    }

    private void deferOrRunMain(Runnable action) {
        if (noGhostHand.getValue()) deferredMainStop = action;
        else action.run();
    }

    private void deferOrRunSecondary(Runnable action) {
        if (noGhostHand.getValue()) deferredSecondStop = action;
        else action.run();
    }

    private void queueRotation(BlockPos pos, Direction side, boolean shouldRotate, RotationStage stage,
                               long generation, Runnable action) {
        if (!shouldRotate || Booger.rotationManager == null || resolveRotateMode() == RotateMode.NONE) {
            action.run();
            return;
        }
        Vec3 target = faceCenter(pos, side);
        RotateMode mode = resolveRotateMode();
        int priorityValue = miningPriority(stage);
        if (mode == RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(target), priorityValue, action);
            return;
        }
        Booger.rotationManager.sync(Angles.pos(target), priorityValue, action, mode.toClientMode(), this,
                () -> isEnabled() && isRotationStillValid(pos, stage, generation));
    }

    private int miningPriority(RotationStage stage) {
        return switch (stage) {
            case MAIN_STOP -> ROTATION_PRIORITY;
            case SECOND_STOP -> ROTATION_PRIORITY - 1;
            case MAIN_START -> ROTATION_PRIORITY - 2;
            case SECOND_START -> ROTATION_PRIORITY - 3;
        };
    }

    private boolean isRotationStillValid(BlockPos pos, RotationStage stage, long generation) {
        return switch (stage) {
            case MAIN_START, MAIN_STOP -> isCurrentMain(pos, generation);
            case SECOND_START, SECOND_STOP -> isCurrentSecondary(pos, generation);
        };
    }

    private boolean isCurrentMain(BlockPos pos, long generation) {
        return breakPos != null && breakPos.equals(pos) && mainGeneration == generation;
    }

    private boolean isCurrentSecondary(BlockPos pos, long generation) {
        return secondPos != null && secondPos.equals(pos) && secondGeneration == generation;
    }

    private RotateMode resolveRotateMode() {
        if (rotateMode.getValue() != RotateMode.DEFAULT) return rotateMode.getValue();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        if (settings == null || settings.rotateMode.getValue() == AntiCheatModule.RotateMode.NONE) return RotateMode.ONTICK;
        return switch (settings.rotateMode.getValue()) {
            case SMOOTH -> RotateMode.SMOOTH;
            case ONTICK -> RotateMode.ONTICK;
            case C06 -> RotateMode.C06;
            case NONE -> RotateMode.NONE;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        if (switchMode.getValue() != SwitchMode.DEFAULT) return switchMode.getValue().toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    private void withMainTool(BlockPos pos, Runnable action) {
        if (Booger.switchManager == null) {
            action.run();
            return;
        }
        Predicate<ItemStack> predicate = buildToolPredicate(pos);
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();

        if (!Booger.switchManager.switchTo(predicate, mode)) {
            action.run();
            return;
        }
        try {
            action.run();
        } finally {
            Booger.switchManager.revert();
        }
    }

    private void withDoubleMineTool(BlockPos pos, Runnable action) {
        if (!doubleMineSwitcher.getValue() || mc.player == null || mc.player.connection == null) {
            action.run();
            return;
        }

        if (shouldBlockSwitch()) {
            action.run();
            return;
        }

        int originalSlot = mc.player.getInventory().getSelectedSlot();
        int bestToolSlot = getBestHotbarToolSlot(pos);

        if (bestToolSlot != originalSlot) {
            mc.player.getInventory().setSelectedSlot(bestToolSlot);
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(bestToolSlot));

            this.revertSlot = originalSlot;
            this.revertTime = System.currentTimeMillis() + keepTime.getValue().longValue();
        }

        action.run();

        if (keepTime.getValue() <= 0.0 && revertSlot != -1) {
            mc.player.getInventory().setSelectedSlot(revertSlot);
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(revertSlot));
            revertSlot = -1;
            revertTime = -1L;
        }
    }

    private Predicate<ItemStack> buildToolPredicate(BlockPos pos) {
        boolean isWebTarget = isWeb(pos);
        BlockState state = mc.level.getBlockState(pos);
        return stack -> {
            if (stack == null || stack.isEmpty()) return false;
            if (isWebTarget) {
                return stack.is(ItemTags.SWORDS);
            }
            return stack.getDestroySpeed(state) > 1.0f;
        };
    }

    private void sendAction(ServerboundPlayerActionPacket.Action action, BlockPos pos, Direction side) {
        if (mc.player == null || mc.player.connection == null || pos == null || side == null) return;
        if (mc.level instanceof ClientLevel clientLevel) {
            BlockStatePredictionHandler prediction = ((AccessorClientLevel) clientLevel).booger$getBlockStatePredictionHandler();
            try (BlockStatePredictionHandler ignored = prediction.startPredicting()) {
                mc.player.connection.send(new ServerboundPlayerActionPacket(action, pos, side, prediction.currentSequence()));
            }
            return;
        }
        mc.player.connection.send(new ServerboundPlayerActionPacket(action, pos, side));
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || shouldPauseForMace()) return;
        if (event.getPacket() instanceof ServerboundSetCarriedItemPacket && switchReset.getValue()) {
            startPacket = false;
            ghost = false;
            complete = false;
            mineTimer.reset();
            return;
        }
        if (event.getPacket() instanceof ServerboundMovePlayerPacket packet) {
            sendGroundPacket = shouldSpoofGround();
            if (sendGroundPacket && packet instanceof IPlayerMovePacket mutablePacket) {
                mutablePacket.booger$setOnGround(true);
            }
            return;
        }
        if (!(event.getPacket() instanceof ServerboundPlayerActionPacket packet)) return;
        if (packet.getAction() == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            if (packet.getPos().equals(breakPos)) {
                startPacket = true;
                if (grimDisabler.getValue() && !sendingGrimStop) {
                    sendingGrimStop = true;
                    try {
                        sendAction(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, packet.getPos(), packet.getDirection());
                    } finally {
                        sendingGrimStop = false;
                    }
                    startPacket = true;
                }
            }
            if (packet.getPos().equals(secondPos) && !packet.getPos().equals(breakPos)) secondStartSent = true;
        } else if (packet.getAction() == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                && packet.getPos().equals(breakPos) && !instant.getValue() && !sendingGrimStop) {
            startPacket = false;
            ghost = false;
            complete = false;
        }
    }

    private boolean shouldSpoofGround() {
        if (!bypassGround.getValue() && !webBypass.getValue()) return false;
        if (webBypass.getValue() && isPlayerInWeb() && (hasMineTarget(breakPos) || hasMineTarget(secondPos))) return true;
        if (!bypassGround.getValue()) return false;
        if (hasMineTarget(breakPos)) {
            int slot = getBestToolSlot(breakPos);
            if (mineTimer.passedMs((long) Math.max(0.0, getBreakTime(breakPos, slot, damage.getValue()) - bypassTime.getValue()))) {
                return true;
            }
        }
        if (hasMineTarget(secondPos)) {
            int slot = getBestHotbarToolSlot(secondPos);
            return secondTimer.passedMs((long) Math.max(0.0, getBreakTime(secondPos, slot, 1.0) - bypassTime.getValue()));
        }
        return false;
    }

    private boolean hasMineTarget(BlockPos pos) {
        return pos != null && !isAir(pos);
    }

    private boolean isUsingPaused() {
        return usingPause.getValue() && mc.player.isUsingItem()
                && (!allowOffhand.getValue() || mc.player.getUsedItemHand() == InteractionHand.MAIN_HAND);
    }

    private void clearMain() {
        boolean clearSecond = breakPos != null && breakPos.equals(secondPos);
        breakPos = null;
        noCollideTarget = null;
        breakSide = null;
        startPacket = false;
        pendingMainStop = false;
        deferredMainStop = null;
        manualTarget = false;
        ghost = false;
        complete = false;
        progress = 0.0;
        mainGeneration++;
        if (clearSecond) setSecondary(null);
    }

    private Direction getMainSide() {
        if (breakPos == null) return null;
        if (breakSide == null) breakSide = getClickSide(breakPos);
        return breakSide;
    }

    private Direction getSecondSide() {
        if (secondPos == null) return null;
        if (secondSide == null) secondSide = getClickSide(secondPos);
        return secondSide;
    }

    public Direction getClickSideStrict(BlockPos pos) {
        return inRange(pos) ? getClickSide(pos) : null;
    }

    private Direction getClickSide(BlockPos pos) {
        if (pos == null) return null;
        Direction closest = Direction.UP;
        double distance = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            Vec3 face = Vec3.atCenterOf(pos).add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
            double candidate = mc.player.getEyePosition().distanceToSqr(face);
            if (candidate <= distance) {
                closest = side;
                distance = candidate;
            }
        }
        return closest;
    }

    private static Vec3 faceCenter(BlockPos pos, Direction side) {
        return Vec3.atCenterOf(pos).add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
    }

    private int getBestToolSlot(BlockPos pos) {
        if (pos == null) return mc.player.getInventory().getSelectedSlot();
        BlockState state = mc.level.getBlockState(pos);
        boolean web = isWeb(pos);
        int bestSlot = mc.player.getInventory().getSelectedSlot();
        float bestScore = 1.0f;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            float score;
            if (web && stack.is(ItemTags.SWORDS)) {
                score = stack.getDestroySpeed(Blocks.COBWEB.defaultBlockState())
                        + EnchantmentUtil.getLevel(Enchantments.EFFICIENCY, stack);
            } else {
                score = stack.getDestroySpeed(state) + EnchantmentUtil.getLevel(Enchantments.EFFICIENCY, stack);
            }
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private int getBestHotbarToolSlot(BlockPos pos) {
        if (pos == null) return mc.player.getInventory().getSelectedSlot();
        boolean web = isWeb(pos);
        int bestSlot = mc.player.getInventory().getSelectedSlot();
        float bestScore = 1.0f;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            float score;
            if (web && stack.is(ItemTags.SWORDS)) {
                score = stack.getDestroySpeed(Blocks.COBWEB.defaultBlockState())
                        + EnchantmentUtil.getLevel(Enchantments.EFFICIENCY, stack);
            } else {
                score = stack.is(ItemTags.PICKAXES) ? 100.0f : 1.0f;
            }
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private double getBreakTime(BlockPos pos, int slot, double multiplier) {
        int safeSlot = Math.max(0, Math.min(35, slot));
        float strength = getBlockStrength(pos, mc.player.getInventory().getItem(safeSlot));
        return strength <= 0.0f ? Double.MAX_VALUE : 1.0 / strength / 20.0 * 1000.0 * multiplier;
    }

    private float getBlockStrength(BlockPos pos, ItemStack stack) {
        BlockState state = mc.level.getBlockState(pos);
        float hardness = state.getDestroySpeed(mc.level, pos);
        if (hardness < 0.0f) return 0.0f;
        float divisor = state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state) ? 100.0f : 30.0f;
        return getDigSpeed(pos, state, stack) / hardness / divisor;
    }

    private float getDigSpeed(BlockPos pos, BlockState state, ItemStack stack) {
        float speed = stack.isEmpty() ? 1.0f : stack.getDestroySpeed(state);
        if (speed > 1.0f && !stack.isEmpty()) {
            int efficiency = EnchantmentUtil.getLevel(Enchantments.EFFICIENCY, stack);
            if (efficiency > 0) speed += efficiency * efficiency + 1.0f;
        }
        if (mc.player.hasEffect(MobEffects.HASTE)) {
            speed *= 1.0f + (mc.player.getEffect(MobEffects.HASTE).getAmplifier() + 1) * 0.2f;
        }
        if (mc.player.hasEffect(MobEffects.MINING_FATIGUE)) {
            speed *= switch (mc.player.getEffect(MobEffects.MINING_FATIGUE).getAmplifier()) {
                case 0 -> 0.3f;
                case 1 -> 0.09f;
                case 2 -> 0.0027f;
                default -> 0.00081f;
            };
        }
        if (mc.player.isEyeInFluid(FluidTags.WATER)
                && !EnchantmentUtil.has(Enchantments.AQUA_AFFINITY, EquipmentSlot.HEAD)) {
            speed /= 5.0f;
        }
        boolean bypass = sendGroundPacket || (webBypass.getValue() && isPlayerInWeb());
        boolean inWeb = checkWeb.getValue() && !bypass && isPlayerInWeb() && isWeb(pos);
        if (checkGround.getValue() && (!mc.player.onGround() || inWeb)
                && (!smart.getValue() || inWeb || mc.player.isFallFlying())) {
            speed /= 5.0f;
        }
        return Math.max(0.0f, speed);
    }

    public static boolean unbreakable(BlockPos pos) {
        if (INSTANCE == null || nullCheck() || pos == null) return false;
        float hardness = mc.level.getBlockState(pos).getDestroySpeed(mc.level, pos);
        return hardness < 0.0f || hardness == 100.0f;
    }

    private boolean inRange(BlockPos pos) {
        return pos != null && mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) <= range.getValue();
    }

    private boolean isAir(BlockPos pos) {
        if (pos == null) return true;
        BlockState state = mc.level.getBlockState(pos);
        return state.isAir() || (state.is(Blocks.FIRE) && hasCrystalAbove(pos));
    }

    private boolean isWeb(BlockPos pos) {
        return pos != null && mc.level.getBlockState(pos).is(Blocks.COBWEB);
    }

    private boolean isHeadTarget(BlockPos pos) {
        return pos != null && mc.player.isCrouching() && pos.equals(mc.player.blockPosition().above());
    }

    private boolean isPlayerInWeb() {
        AABB box = mc.player.getBoundingBox();
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (mc.level.getBlockState(pos).is(Blocks.COBWEB)) return true;
        }
        return false;
    }

    private boolean canPlaceCrystal(BlockPos pos) {
        if (!crystal.getValue() || (onlyCev.getValue() && !obsidian.getValue().isDown())) return false;
        BlockPos support = pos.below();
        Block block = mc.level.getBlockState(support).getBlock();
        return (block == Blocks.OBSIDIAN || block == Blocks.BEDROCK)
                && mc.level.getBlockState(pos).isAir()
                && mc.level.getBlockState(pos.above()).isAir()
                && noBlockingEntity(pos)
                && noBlockingEntity(pos.above());
    }

    private boolean noBlockingEntity(BlockPos pos) {
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), Entity::isAlive)) {
            if (!(entity instanceof ItemEntity) && !(entity instanceof ArmorStand)) return false;
        }
        return true;
    }

    private boolean tryPlaceCrystal() {
        if (breakPos == null || !canPlaceCrystal(breakPos.above())) return false;
        Predicate<ItemStack> predicate = stack -> stack != null && stack.is(Items.END_CRYSTAL);
        boolean placed = withTemporaryItem(predicate, () -> {
            BlockPos support = breakPos;
            BlockHitResult hit = new BlockHitResult(faceCenter(support, Direction.UP), Direction.UP, support, false);
            if (mc.level instanceof ClientLevel clientLevel) {
                BlockStatePredictionHandler prediction = ((AccessorClientLevel) clientLevel).booger$getBlockStatePredictionHandler();
                try (BlockStatePredictionHandler ignored = prediction.startPredicting()) {
                    mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundUseItemOnPacket(
                            InteractionHand.MAIN_HAND, hit, prediction.currentSequence()));
                }
            } else {
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            }
            swing();
        });
        if (placed) {
            waitingForCrystal = true;
            placeTimer.reset();
        }
        return placed && waitPlace.getValue();
    }

    private void placeBoundBlock(Block block) {
        if (breakPos == null || !mc.level.getBlockState(breakPos).canBeReplaced()) return;
        Predicate<ItemStack> predicate = stack -> {
            if (stack == null || stack.isEmpty()) return false;
            return stack.getItem() instanceof BlockItem item && item.getBlock() == block;
        };
        if (withTemporaryItem(predicate, () -> InteractionUtil.place(breakPos, false, InteractionHand.MAIN_HAND, true))) {
            placeTimer.reset();
        }
    }

    private boolean withTemporaryItem(Predicate<ItemStack> predicate, Runnable action) {
        if (Booger.switchManager == null) return false;
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();

        if (!Booger.switchManager.switchTo(predicate, mode)) return false;
        try {
            action.run();
            return true;
        } finally {
            Booger.switchManager.revert();
        }
    }

    private boolean hasCrystalAbove(BlockPos pos) {
        return hasCrystal(new AABB(pos.above()));
    }

    private boolean hasCrystal(AABB box) {
        return !mc.level.getEntitiesOfClass(EndCrystal.class, box, Entity::isAlive).isEmpty();
    }

    private void attackCrystalsAround(BlockPos pos) {
        for (Direction direction : Direction.values()) {
            AABB box = new AABB(pos.relative(direction));
            for (EndCrystal crystalEntity : mc.level.getEntitiesOfClass(EndCrystal.class, box, Entity::isAlive)) {
                if (mc.player.distanceToSqr(crystalEntity) <= 36.0) {
                    mc.gameMode.attack(mc.player, crystalEntity);
                    swing();
                }
            }
        }
    }

    private void swing() {
        if (swingSide.getValue() != SwingSide.CLIENT) mc.player.swing(InteractionHand.MAIN_HAND);
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck() || mc.player.isCreative() || shouldPauseForMace()) return;
        if (breakPos != null) {
            double amount = breakFinalTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, mineTimer.getPassedTimeMs() / breakFinalTime);
            progress = amount;
            drawTarget(event, breakPos, amount, startFill.getValue(), startOutline.getValue(), endFill.getValue(), endOutline.getValue());
        }
        if (secondPos != null && (!checkDouble.getValue() || !secondPos.equals(breakPos))) {
            double amount = secondFinalTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, secondTimer.getPassedTimeMs() / secondFinalTime);
            drawTarget(event, secondPos, amount, doubleStartFill.getValue(), doubleStartOutline.getValue(), doubleEndFill.getValue(), doubleEndOutline.getValue());
        }
    }

    private void drawTarget(Render3DEvent event, BlockPos pos, double amount, Color fromFill, Color fromOutline, Color toFill, Color toOutline) {
        double shapeProgress = ease.getValue().apply(amount);
        double colorProgress = fadeEase.getValue().apply(amount);
        AABB fillBounds = animationBounds(pos, shapeProgress, false);
        AABB outlineBounds = animationBounds(pos, Math.min(1.0, shapeProgress + expandLine.getValue()), true);
        if (box.getValue()) RenderUtil.drawBoxFilled(event.getMatrix(), fillBounds, lerp(fromFill, toFill, colorProgress));
        if (outline.getValue()) RenderUtil.drawBox(event.getMatrix(), outlineBounds, lerp(fromOutline, toOutline, colorProgress), 1.0f);
    }

    private AABB animationBounds(BlockPos pos, double value, boolean outlinePass) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        return switch (animation.getValue()) {
            case CENTER -> {
                double inset = (1.0 - value) * 0.5;
                yield new AABB(x + inset, y + inset, z + inset, x + 1.0 - inset, y + 1.0 - inset, z + 1.0 - inset);
            }
            case GROW -> {
                double inset = (1.0 - value) * 0.5;
                yield new AABB(x + inset, y, z + inset, x + 1.0 - inset, y + 1.0, z + 1.0 - inset);
            }
            case UP -> new AABB(x, y, z, x + 1.0, y + value, z + 1.0);
            case DOWN -> new AABB(x, y + 1.0 - value, z, x + 1.0, y + 1.0, z + 1.0);
            case OSCILLATION -> {
                double inset = Math.abs(0.5 - value);
                yield new AABB(x + inset, y + inset, z + inset, x + 1.0 - inset, y + 1.0 - inset, z + 1.0 - inset);
            }
            case NONE -> new AABB(pos);
        };
    }

    private static Color lerp(Color start, Color end, double amount) {
        return new Color(
                (int) Math.round(start.getRed() + (end.getRed() - start.getRed()) * amount),
                (int) Math.round(start.getGreen() + (end.getGreen() - start.getGreen()) * amount),
                (int) Math.round(start.getBlue() + (end.getBlue() - start.getBlue()) * amount),
                (int) Math.round(start.getAlpha() + (end.getAlpha() - start.getAlpha()) * amount)
        );
    }

    @Override
    public String getInfo() {
        return breakPos == null ? null : progress >= 1.0 ? "Done" : decimal.format(progress * 100.0) + "%";
    }

    private enum RotationStage { MAIN_START, MAIN_STOP, SECOND_START, SECOND_STOP }
    public enum Page { GENERAL, CHECK, PLACE, ROTATION, RENDER }
    public enum Timing { ALL, PRE, POST }
    public enum SwingSide { CLIENT, SERVER }
    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;
        private AntiCheatModule.RotateMode toClientMode() {
            return this == SMOOTH ? AntiCheatModule.RotateMode.SMOOTH : AntiCheatModule.RotateMode.ONTICK;
        }
    }
    public enum SwitchMode {
        DEFAULT, NONE, NORMAL, SILENT, INVENTORY;
        private AntiCheatModule.SwitchMode toClientMode() {
            return switch (this) {
                case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
                case SILENT -> AntiCheatModule.SwitchMode.SILENT;
                case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
                case DEFAULT, NONE -> AntiCheatModule.SwitchMode.NONE;
            };
        }
    }
    public enum Animation { CENTER, GROW, UP, DOWN, OSCILLATION, NONE }
    public enum MineEasing {
        LINEAR { @Override double apply(double value) { return value; } },
        CUBIC_IN_OUT {
            @Override double apply(double value) {
                return value < 0.5 ? 4.0 * value * value * value : 1.0 - Math.pow(-2.0 * value + 2.0, 3.0) / 2.0;
            }
        },
        CUBIC_OUT { @Override double apply(double value) { return 1.0 - Math.pow(1.0 - value, 3.0); } },
        EXPO_OUT { @Override double apply(double value) { return value >= 1.0 ? 1.0 : 1.0 - Math.pow(2.0, -10.0 * value); } };
        abstract double apply(double value);
    }
}
