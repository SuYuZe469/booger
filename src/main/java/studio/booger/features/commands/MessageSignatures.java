package studio.booger.features.commands;

import studio.booger.util.chat.Signature;
import studio.booger.util.chat.SimpleSignature;

public class MessageSignatures {
    public static final Signature GENERAL = SimpleSignature.fromLong(-1L);
    public static final Signature SUCCESS = SimpleSignature.fromLong(0L);
    public static final Signature FAIL    = SimpleSignature.fromLong(1L);
}
