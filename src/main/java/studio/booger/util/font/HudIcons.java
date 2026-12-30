package studio.booger.util.font;

public final class HudIcons {

    public static final String FLASH = of(0xE3E7);

    public static final String WHATSHOT = of(0xE80E);

    public static final String FLARE = of(0xE3E4);

    public static final String GRAPHIC_EQ = of(0xE1B5);

    public static final String SPEED = of(0xE9E4);

    public static final String STARS = of(0xE8D2);

    public static final String SECURITY = of(0xE32A);

    public static final String ALL_INCLUSIVE = of(0xEA5E);

    public static final String TUNE = of(0xE429);

    public static final String WIFI_OFF = of(0xE648);

    public static final String PERSON = of(0xE7FD);

    public static final String STAR = of(0xE838);

    public static final String CHECK = of(0xE86C);

    public static final String CLOSE = of(0xE5CD);

    private HudIcons() {
    }

    private static String of(int codePoint) {
        return new String(Character.toChars(codePoint));
    }
}
