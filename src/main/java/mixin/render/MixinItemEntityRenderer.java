package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.ducks.render.IItemEntityRenderState;
import studio.booger.features.modules.client.ClientSetting;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(ItemEntityRenderer.class)
public abstract class MixinItemEntityRenderer extends EntityRenderer<ItemEntity, ItemEntityRenderState> {

    @Shadow @Final private RandomSource random;

    protected MixinItemEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void booger$extractPhysicsState(ItemEntity itemEntity, ItemEntityRenderState itemEntityRenderState, float f, CallbackInfo ci) {
        if (itemEntityRenderState instanceof IItemEntityRenderState state) {
            state.booger$setOnGround(itemEntity.onGround());
            state.booger$setYRot(itemEntity.getYRot());
        }
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void booger$submitPhysics(ItemEntityRenderState itemEntityRenderState, PoseStack poseStack,
                                        SubmitNodeCollector submitNodeCollector, CameraRenderState cameraRenderState,
                                        CallbackInfo ci) {
        if (!ClientSetting.isItemPhysics() || itemEntityRenderState.item.isEmpty()) {
            return;
        }

        ci.cancel();

        poseStack.pushPose();
        AABB aABB = itemEntityRenderState.item.getModelBoundingBox();
        float f = -((float) aABB.minY) + 0.0625F;

        boolean onGround = false;
        float yRot = 0.0f;
        if (itemEntityRenderState instanceof IItemEntityRenderState state) {
            onGround = state.booger$isOnGround();
            yRot = state.booger$getYRot();
        }

        if (onGround) {

            poseStack.translate(0.0F, f + 0.03F, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(yRot));
        } else {

            float g = Mth.sin((double) (itemEntityRenderState.ageInTicks / 10.0F + itemEntityRenderState.bobOffset)) * 0.1F + 0.1F;
            poseStack.translate(0.0F, g + f, 0.0F);

            float weight = ClientSetting.getItemPhysicsWeight();
            float speed = ClientSetting.getItemPhysicsSpeed();
            float rot = (itemEntityRenderState.ageInTicks / 20.0F + itemEntityRenderState.bobOffset) * (180.0F / (float) Math.PI) * speed;

            poseStack.mulPose(Axis.XP.rotation(weight * rot * 0.017453292F));
            poseStack.mulPose(Axis.YP.rotation(weight * rot * 0.017453292F));
            poseStack.mulPose(Axis.ZP.rotation(1.35F * rot * 0.017453292F));
        }

        ItemEntityRenderer.submitMultipleFromCount(poseStack, submitNodeCollector, itemEntityRenderState.lightCoords, itemEntityRenderState, this.random, aABB);
        poseStack.popPose();

        super.submit(itemEntityRenderState, poseStack, submitNodeCollector, cameraRenderState);
    }
}
