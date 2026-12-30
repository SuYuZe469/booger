package mixin.render;

import studio.booger.features.modules.render.CrystalChamsModule;
import net.minecraft.client.model.object.crystal.EndCrystalModel;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(EndCrystalModel.class)
public class MixinEndCrystalModel {

    @Unique
    private EndCrystalRenderState booger$current;

    @Redirect(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;)V",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;ageInTicks:F",
                    ordinal = 0))
    private float booger$spinAge(EndCrystalRenderState state) {
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        booger$current = module != null && module.isEnabled() && module.isCrystalState(state) ? state : null;
        if (booger$current != null && module.spin.getValue()) {
            return state.ageInTicks * module.spinSpeed.getValue();
        }
        return state.ageInTicks;
    }

    @Redirect(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EndCrystalRenderer;getY(F)F"))
    private float booger$bobY(float age) {
        float y = EndCrystalRenderer.getY(age);
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        if (booger$current != null && module.bob.getValue()) {
            return (y + 1.0f) * module.bobHeight.getValue() - 1.0f;
        }
        return y;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;)V", at = @At("TAIL"))
    private void booger$applyCrystalScales(EndCrystalRenderState state, CallbackInfo ci) {
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        if (module == null || !module.isEnabled() || !module.isCrystalState(state)) {
            return;
        }

        EndCrystalModel model = (EndCrystalModel) (Object) this;
        boolean showBase = module.renderBase.getValue() && state.showsBottom;
        float bScale = showBase ? Math.max(0.01f, module.baseScale.getValue()) : 0.00001f;
        model.base.xScale = bScale;
        model.base.yScale = bScale;
        model.base.zScale = bScale;
        boolean showOuter = module.renderOuter.getValue();
        float oScale = showOuter ? Math.max(0.01f, module.outerScale.getValue()) : 0.00001f;
        model.outerGlass.xScale = oScale;
        model.outerGlass.yScale = oScale;
        model.outerGlass.zScale = oScale;
        boolean showInner = module.renderInner.getValue();
        float targetInner = showInner ? Math.max(0.01f, module.innerScale.getValue()) : 0.00001f;
        float iScale = (targetInner / oScale) * 0.875F;
        model.innerGlass.xScale = iScale;
        model.innerGlass.yScale = iScale;
        model.innerGlass.zScale = iScale;
        boolean showCore = module.renderCore.getValue();
        float targetCore = showCore ? Math.max(0.01f, module.coreScale.getValue()) : 0.00001f;
        float cScale = (targetCore / targetInner) * 0.765625F;
        model.cube.xScale = cScale;
        model.cube.yScale = cScale;
        model.cube.zScale = cScale;

        if (module.baseHeight.getValue()) {

            model.outerGlass.y += module.baseHeightOffset.getValue().floatValue() * 8.0f;
        }
    }
}
