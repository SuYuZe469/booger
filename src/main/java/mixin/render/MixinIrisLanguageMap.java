package mixin.render;

import java.util.Map;
import studio.booger.util.render.IrisLanguageCompat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.LanguageMap", remap = false)
public abstract class MixinIrisLanguageMap {
    @Shadow @Final private Map<String, Map<String, String>> translationMaps;

    @Inject(method = "getTranslations", at = @At("HEAD"), cancellable = true, remap = false)
    private void booger$selectPackLanguage(String gameLocale, CallbackInfoReturnable<Map<String, String>> cir) {
        String locale = IrisLanguageCompat.selectedLocale(this);
        if (locale != null && translationMaps.containsKey(locale)) cir.setReturnValue(translationMaps.get(locale));
    }
}
