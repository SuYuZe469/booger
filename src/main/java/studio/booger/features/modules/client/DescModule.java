package studio.booger.features.modules.client;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.lang.Translations;

public final class DescModule extends Module {
    private static DescModule INSTANCE;

    public final Setting<Translations.Language> language =
            mode("Language", Translations.Language.ENGLISH);

    public DescModule() {
        super("Desc", "Shows descriptions for hovered ClickGui modules and settings.", Category.CLIENT);
        INSTANCE = this;
    }

    public static Translations.Language descLanguage() {
        return INSTANCE == null ? Translations.Language.ENGLISH : INSTANCE.language.getValue();
    }
}
