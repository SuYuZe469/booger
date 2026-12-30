package studio.booger.features.modules.misc;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class ChatModule extends Module {
    public static ChatModule INSTANCE;

    public enum PrefixMode {
        RED("!"),
        GREEN(">");

        private final String text;

        PrefixMode(String text) {
            this.text = text;
        }

        public String getText() {
            return text;
        }
    }

    public final Setting<Boolean> antiScroll = bool("AntiScroll", true);
    public final Setting<Boolean> timeStamps = bool("TimeStamps", true);
    public final Setting<Boolean> animation = bool("Animation", true);
    public final Setting<Boolean> prefix = bool("Prefix", true);
    public final Setting<PrefixMode> prefixMode = mode("PrefixMode", PrefixMode.GREEN);

    public ChatModule() {
        super("Chat", "Booger chat improvements", Category.MISC);
        INSTANCE = this;
        prefixMode.setVisibility(v -> prefix.getValue());
    }
}
