package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.Booger;
import studio.booger.util.render.CrystalChamsRenderQueue;
import studio.booger.util.render.NametagTextQueue;
import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;

@MixinObfuscate
@Mixin(GameRenderer.class)
public class MixinGameRenderer {
    @org.spongepowered.asm.mixin.injection.Inject(method = "renderLevel", at = @At("HEAD"))
    private void booger$prepareHandMask(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        CrystalChamsRenderQueue.beginFrame();
        NametagTextQueue.beginFrame();
        if (Booger.shaderManager != null) Booger.shaderManager.beginHandFrame();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
            shift = At.Shift.AFTER))
    private void booger$renderChamsAfterWorld(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        CrystalChamsRenderQueue.renderAfterWorld();
        NametagTextQueue.renderAfterWorld();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void booger$noHurtCam(PoseStack pose, float partialTick,
                                 org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.hurtCam)) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
    private void booger$noTotem(ItemStack stack,
                               org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.totem)) ci.cancel();
    }
}
