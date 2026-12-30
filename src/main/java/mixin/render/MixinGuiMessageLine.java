package mixin.render;

import studio.booger.ducks.render.IGuiMessageLine;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Unique;

@MixinObfuscate
@Mixin(GuiMessage.Line.class)
public class MixinGuiMessageLine implements IGuiMessageLine {
    @Unique
    private final long booger$animStart = System.currentTimeMillis();

    @Override
    public long booger$getAnimStart() {
        return booger$animStart;
    }
}
