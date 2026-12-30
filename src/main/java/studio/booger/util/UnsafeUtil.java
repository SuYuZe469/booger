package studio.booger.util;

import sun.misc.Unsafe;

import java.lang.reflect.Field;

public class UnsafeUtil {
    public static final Unsafe UNSAFE;

    static {
        Unsafe unsafeInstance = null;
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            unsafeInstance = (Unsafe) field.get(null);
        } catch (Exception e) {
            e.printStackTrace();
        }
        UNSAFE = unsafeInstance;
    }

    public static void setField(Object object, String fieldName, Object value) {
        if (UNSAFE == null || object == null) return;
        try {
            Field field = object.getClass().getDeclaredField(fieldName);
            long offset = UNSAFE.objectFieldOffset(field);
            UNSAFE.putObject(object, offset, value);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
