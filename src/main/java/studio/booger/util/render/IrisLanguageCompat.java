package studio.booger.util.render;

import studio.booger.Booger;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Map;

public final class IrisLanguageCompat {
    private static Access access;
    private static Object previousPack;
    private static Object previousLanguages;
    private static String selectedLocale;
    private static boolean failed;

    private IrisLanguageCompat() {}

    public static String selectedLocale(Object languages) {
        if (failed) return null;
        try {
            if (access == null) access = new Access();
            Object pack = ((Optional<?>) access.currentPack.invoke(null)).orElse(null);
            if (pack != previousPack) {
                previousPack = pack;
                previousLanguages = null;
                selectedLocale = null;
                if (pack != null) {
                    previousLanguages = access.languageMap.invoke(pack);
                    Object options = access.packOptions.invoke(pack);
                    Object optionSet = access.optionSet.invoke(options);
                    if (!((Map<?, ?>) access.stringOptions.invoke(optionSet)).containsKey("LALA_LANGUAGE_MODE")) return null;
                    Object values = access.optionValues.invoke(options);
                    String mode = (String) access.stringValue.invoke(values, "LALA_LANGUAGE_MODE");
                    selectedLocale = switch (mode == null ? "0" : mode) {
                        case "1" -> "zh_cn";
                        case "2" -> "en_us";
                        default -> null;
                    };
                }
            }
            return languages == previousLanguages ? selectedLocale : null;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            failed = true;
            Booger.LOGGER.warn("Could not read Iris LanguageMode; using game language", exception);
            return null;
        }
    }

    private static final class Access {
        private final Method currentPack = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPack");
        private final Class<?> packClass = Class.forName("net.irisshaders.iris.shaderpack.ShaderPack");
        private final Method languageMap = packClass.getMethod("getLanguageMap");
        private final Method packOptions = packClass.getMethod("getShaderPackOptions");
        private final Method optionValues = Class.forName("net.irisshaders.iris.shaderpack.option.ShaderPackOptions").getMethod("getOptionValues");
        private final Method optionSet = Class.forName("net.irisshaders.iris.shaderpack.option.ShaderPackOptions").getMethod("getOptionSet");
        private final Method stringOptions = Class.forName("net.irisshaders.iris.shaderpack.option.OptionSet").getMethod("getStringOptions");
        private final Method stringValue = Class.forName("net.irisshaders.iris.shaderpack.option.values.OptionValues")
                .getMethod("getStringValueOrDefault", String.class);

        private Access() throws ReflectiveOperationException {}
    }
}
