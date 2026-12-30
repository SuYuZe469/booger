package mixin.render;

import com.llamalad7.mixinextras.sugar.Local;
import studio.booger.Booger;
import studio.booger.ducks.render.IChatComponent;
import studio.booger.features.modules.misc.ChatModule;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@MixinObfuscate
@Mixin(ChatComponent.class)
public abstract class MixinChatComponent implements IChatComponent {
    @Final @Shadow
    private Minecraft minecraft;

    @Final @Shadow
    private List<GuiMessage> allMessages;

    @Final @Shadow
    private List<GuiMessage.Line> trimmedMessages;

    @Shadow
    private void refreshTrimmedMessages() {}

    @Shadow
    public abstract int getLinesPerPage();

    @Shadow
    private int chatScrollbarPos;

    @Shadow
    private boolean newMessageSinceScroll;

    @Unique
    private int booger$scrollBeforeMessage;

    @Unique
    private ChatComponent.ChatGraphicsAccess booger$currentAccess;

    @Unique
    private float booger$currentXOffset;

    @Unique
    private static final Map<GuiMessage.Line, Long> booger$animStartTimes =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Inject(method = "forEachLine", at = @At("HEAD"), cancellable = true)
    private void booger$protectForEachLine(@Coerce Object alphaCalculator, @Coerce Object lineConsumer, CallbackInfoReturnable<Integer> cir) {
        if (this.trimmedMessages == null || this.trimmedMessages.isEmpty()) {
            this.chatScrollbarPos = 0;
            cir.setReturnValue(0);
            return;
        }

        int maxScroll = Math.max(0, this.trimmedMessages.size() - this.getLinesPerPage());
        if (this.chatScrollbarPos < 0 || this.chatScrollbarPos > maxScroll) {
            this.chatScrollbarPos = Mth.clamp(this.chatScrollbarPos, 0, maxScroll);
        }
    }

    @Inject(method = "clearMessages", at = @At("RETURN"))
    private void booger$onClearMessages(boolean bl, CallbackInfo ci) {
        this.chatScrollbarPos = 0;
        this.booger$scrollBeforeMessage = 0;
        booger$animStartTimes.clear();
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IIZ)V",
            at = @At("HEAD")
    )
    private void booger$captureAccess(ChatComponent.ChatGraphicsAccess chatGraphicsAccess, int i, int j, boolean bl, CallbackInfo ci) {
        this.booger$currentAccess = chatGraphicsAccess;
        this.booger$currentXOffset = 0.0f;
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IIZ)V",
            at = @At("RETURN")
    )
    private void booger$releaseAccess(ChatComponent.ChatGraphicsAccess chatGraphicsAccess, int i, int j, boolean bl, CallbackInfo ci) {
        this.booger$currentAccess = null;
        this.booger$currentXOffset = 0.0f;
    }

    @Inject(
            method = "forEachLine",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(Lnet/minecraft/client/GuiMessage$Line;IF)V"
            )
    )
    private void booger$beforeLineAccept(@Coerce Object alphaCalculator, @Coerce Object lineConsumer, CallbackInfoReturnable<Integer> cir, @Local GuiMessage.Line line) {
        if (this.booger$currentAccess == null || line == null) return;

        ChatModule module = Booger.moduleManager.getModuleByClass(ChatModule.class);
        if (module == null || !module.isEnabled() || !module.animation.getValue()) {
            return;
        }

        if (this.minecraft.gui.getGuiTicks() - line.addedTime() > 10) {
            return;
        }

        long animStart = booger$animStartTimes.computeIfAbsent(line, l -> System.currentTimeMillis());
        long elapsed = System.currentTimeMillis() - animStart;
        long animDuration = 300L;

        if (elapsed >= 0 && elapsed < animDuration) {
            double progress = (double) elapsed / animDuration;

            double ease = 1.0 - Math.pow(1.0 - progress, 3);
            double fade = 1.0 - ease;

            float xOffset = (float) (fade * -50.0);
            this.booger$currentXOffset = xOffset;

            this.booger$currentAccess.updatePose(matrix -> matrix.translate(xOffset, 0.0f));
        } else {
            this.booger$currentXOffset = 0.0f;
        }
    }

    @Inject(
            method = "forEachLine",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(Lnet/minecraft/client/GuiMessage$Line;IF)V",
                    shift = At.Shift.AFTER
            )
    )
    private void booger$afterLineAccept(@Coerce Object alphaCalculator, @Coerce Object lineConsumer, CallbackInfoReturnable<Integer> cir) {

        if (this.booger$currentAccess != null && this.booger$currentXOffset != 0.0f) {
            float revert = -this.booger$currentXOffset;
            this.booger$currentAccess.updatePose(matrix -> matrix.translate(revert, 0.0f));
            this.booger$currentXOffset = 0.0f;
        }
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD")
    )
    private void booger$rememberScroll(Component component, MessageSignature messageSignature, GuiMessageTag guiMessageTag, CallbackInfo ci) {
        this.booger$scrollBeforeMessage = this.chatScrollbarPos;
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("RETURN")
    )
    private void booger$restoreScroll(Component component, MessageSignature messageSignature, GuiMessageTag guiMessageTag, CallbackInfo ci) {
        ChatModule module = Booger.moduleManager.getModuleByClass(ChatModule.class);
        if (module != null && module.isEnabled() && module.antiScroll.getValue() && this.booger$scrollBeforeMessage > 0) {
            if (this.trimmedMessages == null || this.trimmedMessages.isEmpty()) {
                this.chatScrollbarPos = 0;
            } else {
                int maxScroll = Math.max(0, this.trimmedMessages.size() - this.getLinesPerPage());
                this.chatScrollbarPos = Mth.clamp(this.booger$scrollBeforeMessage, 0, maxScroll);
                this.newMessageSinceScroll = true;
            }
        }
    }

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Component booger$timestamp(Component message) {
        ChatModule module = Booger.moduleManager.getModuleByClass(ChatModule.class);
        if (module != null && module.isEnabled() && module.timeStamps.getValue() && message != null) {
            return Component.literal("[" + java.time.LocalTime.now().withNano(0) + "] ").append(message);
        }
        return message;
    }

    @Override
    public void booger$addMessage(GuiMessage message) {
        if (this.minecraft != null && !this.minecraft.isSameThread()) {
            this.minecraft.execute(() -> this.booger$addMessage(message));
            return;
        }
        this.allMessages.add(0, message);
        this.refreshTrimmedMessages();
    }

    @Override
    public void booger$removeMessage(MessageSignature signature) {
        if (this.minecraft != null && !this.minecraft.isSameThread()) {
            this.minecraft.execute(() -> this.booger$removeMessage(signature));
            return;
        }
        this.allMessages.removeIf(message -> signature.equals(message.signature()));
        this.refreshTrimmedMessages();
    }
}
