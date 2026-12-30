package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.features.modules.combat.AutoCrystalModule;
import studio.booger.features.modules.render.ViewModelModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ItemInHandRenderer.class)
public abstract class MixinItemInHandRenderer {
    @Shadow @Mutable private ItemStack mainHandItem;
    @Shadow @Mutable private ItemStack offHandItem;
    @Shadow @Mutable private float mainHandHeight;
    @Shadow @Mutable private float oMainHandHeight;
    @Shadow @Mutable private float offHandHeight;
    @Shadow @Mutable private float oOffHandHeight;

    @Shadow
    private void applyEatTransform(PoseStack poseStack, float f, HumanoidArm humanoidArm, ItemStack itemStack, Player player) {}

    @Shadow
    private void applyItemArmTransform(PoseStack poseStack, HumanoidArm humanoidArm, float f) {}

    @Unique
    private static final ThreadLocal<InteractionHand> booger$capturedHand = new ThreadLocal<>();

    @ModifyVariable(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2,
            require = 1
    )
    private float booger$limitSwing(float swingProgress) {
        ViewModelModule module = ViewModelModule.getInstance();
        return module != null && module.isEnabled()
                ? module.getSwingProgress(swingProgress) : swingProgress;
    }

    @Redirect(
            method = "swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
            require = 1
    )
    private void booger$swingTranslation(PoseStack pose, float x, float y, float z) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module == null || !module.isEnabled()
                || module.swingAniMode.getValue() == ViewModelModule.SwingAniMode.Vanilla) {
            pose.translate(x, y, z);
            return;
        }

        if (module.swingAniMode.getValue() == ViewModelModule.SwingAniMode.Smooth) return;

        pose.translate(
                module.swingX.getValue() ? x * module.swingXScale.getValue() : 0.0f,
                module.swingY.getValue() ? y * module.swingYScale.getValue() : 0.0f,
                module.swingZ.getValue() ? z * module.swingZScale.getValue() : 0.0f);
    }

    @Inject(
            method = "applyItemArmAttackTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void booger$swingRotation(PoseStack pose, HumanoidArm arm, float swingProgress, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module == null || !module.isEnabled()
                || module.swingAniMode.getValue() != ViewModelModule.SwingAniMode.Custom) return;

        float xScale = module.swingRotateX.getValue() ? module.swingRotateXScale.getValue() : 0.0f;
        float yScale = module.swingRotateY.getValue() ? module.swingRotateYScale.getValue() : 0.0f;
        float zScale = module.swingRotateZ.getValue() ? module.swingRotateZScale.getValue() : 0.0f;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float yawSwing = Mth.sin(swingProgress * swingProgress * (float) Math.PI);
        float swing = Mth.sin(Mth.sqrt(swingProgress) * (float) Math.PI);

        pose.mulPose(Axis.YP.rotationDegrees(side * (45.0f + yawSwing * -20.0f * yScale)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * swing * -20.0f * zScale));
        pose.mulPose(Axis.XP.rotationDegrees(swing * -80.0f * xScale));
        pose.mulPose(Axis.YP.rotationDegrees(side * -45.0f));
        ci.cancel();
    }

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void booger$instantSwap(float partialTick, PoseStack pose, SubmitNodeCollector collector,
                                      LocalPlayer player, int light, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module != null && module.isEnabled()) {
            if (!module.mainhandSwap.getValue()) {
                mainHandItem = player.getMainHandItem();
                mainHandHeight = 1.0f;
                oMainHandHeight = 1.0f;
            }
            if (!module.offhandSwap.getValue()) {
                offHandItem = player.getOffhandItem();
                offHandHeight = 1.0f;
                oOffHandHeight = 1.0f;
            }
        }
        ItemStack spoof = AutoCrystalModule.getSpoofItemStack();
        if (spoof == null) {
            spoof = studio.booger.features.modules.combat.CrystalAuraModule.getSpoofItemStack();
        }
        if (spoof != null) {
            mainHandItem = spoof;
        }
    }

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD")
    )
    private void booger$captureHand(AbstractClientPlayer player, float partialTick, float pitch,
                                      InteractionHand hand, float swingProgress, ItemStack item,
                                      float equippedProgress, PoseStack pose, SubmitNodeCollector collector,
                                      int light, CallbackInfo ci) {
        booger$capturedHand.set(hand);
    }

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                    ordinal = 0, shift = At.Shift.AFTER),
            require = 1
    )
    private void booger$eatingViewOffset(AbstractClientPlayer player, float partialTick, float pitch,
                                         InteractionHand hand, float swingProgress, ItemStack item,
                                         float equippedProgress, PoseStack pose, SubmitNodeCollector collector,
                                         int light, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module == null || !module.isEnabled() || !module.eatingTranslate.getValue()
                || (!module.isEating(hand) && !module.isEatingDebug(hand))) return;

        pose.translate(module.eatingTranslateX.getValue(), module.eatingTranslateY.getValue(),
                module.eatingTranslateZ.getValue());
    }

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"
            )
    )
    private void booger$applyDebugEat(AbstractClientPlayer player, float partialTick, float pitch,
                                        InteractionHand hand, float swingProgress, ItemStack item,
                                        float equippedProgress, PoseStack pose, SubmitNodeCollector collector,
                                        int light, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module != null && module.isEnabled() && module.isEatingDebug(hand) && !player.isUsingItem()) {
            HumanoidArm arm = (hand == InteractionHand.MAIN_HAND) ? player.getMainArm() : player.getMainArm().getOpposite();
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            pose.translate(-(float)side * 0.56F, -(-0.52F + equippedProgress * -0.6F), 0.72F);
            this.applyEatTransform(pose, partialTick, arm, item, player);
            this.applyItemArmTransform(pose, arm, equippedProgress);
        }
    }

    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void booger$clearHand(float partialTick, PoseStack pose, SubmitNodeCollector collector,
                                    LocalPlayer player, int light, CallbackInfo ci) {
        booger$capturedHand.remove();
    }

    @Inject(
            method = "renderItem",
            at = @At("HEAD")
    )
    private void booger$transformItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                        PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        InteractionHand hand = booger$capturedHand.get();
        if (module == null || !module.isEnabled() || hand == null) return;
        if (module.isEating(hand) || module.isEatingDebug(hand)) {
            if (module.eatingScale.getValue()) {
                pose.scale(module.eatingScaleX.getValue(), module.eatingScaleY.getValue(), module.eatingScaleZ.getValue());
            }
            if (module.eatingRotate.getValue()) {
                pose.mulPose(Axis.XP.rotationDegrees(module.eatingRotateX.getValue()));
                pose.mulPose(Axis.YP.rotationDegrees(module.eatingRotateY.getValue()));
                pose.mulPose(Axis.ZP.rotationDegrees(module.eatingRotateZ.getValue()));
            }
            return;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            pose.translate(module.positionMainX.getValue(), module.positionMainY.getValue(), module.positionMainZ.getValue());
            pose.scale(module.scaleMainX.getValue(), module.scaleMainY.getValue(), module.scaleMainZ.getValue());
            pose.mulPose(Axis.XP.rotationDegrees(module.rotationMainX.getValue()));
            pose.mulPose(Axis.YP.rotationDegrees(module.rotationMainY.getValue()));
            pose.mulPose(Axis.ZP.rotationDegrees(module.rotationMainZ.getValue()));
        } else {
            pose.translate(module.positionOffX.getValue(), module.positionOffY.getValue(), module.positionOffZ.getValue());
            pose.scale(module.scaleOffX.getValue(), module.scaleOffY.getValue(), module.scaleOffZ.getValue());
            pose.mulPose(Axis.XP.rotationDegrees(module.rotationOffX.getValue()));
            pose.mulPose(Axis.YP.rotationDegrees(module.rotationOffY.getValue()));
            pose.mulPose(Axis.ZP.rotationDegrees(module.rotationOffZ.getValue()));
        }
    }

    @Inject(method = "applyEatTransform", at = @At("HEAD"), cancellable = true)
    private void booger$eatingAnimation(PoseStack pose, float partialTick, HumanoidArm arm,
                                          ItemStack stack, Player player, CallbackInfo ci) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module == null || !module.isEnabled() || !module.eating.getValue()) return;

        ci.cancel();

        float useTicks;
        float progress;

        if (!player.isUsingItem() && module.eatAnimiDebug.getValue()) {
            useTicks = player.tickCount + partialTick;
            progress = 0.0f;
        } else {
            int duration = stack.getUseDuration(player);
            if (duration <= 0) duration = 32;
            useTicks = player.getUseItemRemainingTicks() - partialTick + 1.0f;
            progress = useTicks / (float) duration;
        }

        if (progress < 0.8f) {
            float jiggle = Mth.abs(Mth.cos(useTicks / 4.0f * (float) Math.PI)
                    * (module.eatFactor.getValue() * 0.001f));
            pose.translate(0.0f, jiggle, 0.0f);
        }

        float f = 1.0f - (float) Math.pow(progress, 27.0);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(f * 0.6f * side, f * -0.5f, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(side * f * 90.0f));
        pose.mulPose(Axis.XP.rotationDegrees(f * 10.0f));
        pose.mulPose(Axis.ZP.rotationDegrees(side * f * 30.0f));
    }

    @Redirect(
            method = "renderHandsWithItems",
            at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;")
    )
    private Quaternionf booger$noSway(Axis axis, float degrees) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module != null && module.isEnabled() && module.noSway.getValue()) {
            return new Quaternionf();
        }
        return axis.rotationDegrees(degrees);
    }
}
