package studio.booger.ducks.render;

import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.MessageSignature;

public interface IChatComponent {
    void booger$addMessage(GuiMessage message);
    void booger$removeMessage(MessageSignature signature);
}
