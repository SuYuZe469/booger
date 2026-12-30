package tech.Oa7hTeam.obfuscate.nativeobf;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface Oa7hInclude {
    Mode mode() default Mode.STRONG;

    boolean fallback() default true;

    String profile() default "default";

    enum Mode {

        STRONG,

        BASIC,

        JAVA
    }
}
