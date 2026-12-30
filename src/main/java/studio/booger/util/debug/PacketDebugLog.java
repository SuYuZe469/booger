package studio.booger.util.debug;

import studio.booger.util.chat.ChatUtil;
import studio.booger.util.chat.SimpleSignature;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

public final class PacketDebugLog {
    private static final DateTimeFormatter FILE_STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);

    private final String name;
    private final AtomicLong sequence = new AtomicLong();
    private final Object fileLock = new Object();

    private volatile boolean toChat;
    private volatile BufferedWriter writer;
    private volatile Path path;
    private volatile long anchorNanos = System.nanoTime();

    public PacketDebugLog(String name) {
        this.name = name;
    }

    public void open(boolean chat, boolean file) {
        close();
        sequence.set(0L);
        anchorNanos = System.nanoTime();
        toChat = chat;
        if (file) openFile();
        line("LOG", "opened" + (path == null ? "" : " -> " + path));
    }

    public void close() {
        synchronized (fileLock) {
            BufferedWriter open = writer;
            writer = null;
            if (open != null) {
                try {
                    open.write("--- closed ---");
                    open.newLine();
                    open.flush();
                    open.close();
                } catch (IOException ignored) {

                }
            }
        }
        toChat = false;
    }

    public void anchor(String label) {
        anchorNanos = System.nanoTime();
        sequence.set(0L);
        line("MARK", "===== " + label + " =====");
    }

    public boolean isOpen() {
        return toChat || writer != null;
    }

    public Path getPath() {
        return path;
    }

    public void line(String category, String detail) {
        if (!isOpen()) return;

        long index = sequence.incrementAndGet();
        double seconds = (System.nanoTime() - anchorNanos) / 1.0E9;
        String text = String.format(Locale.ROOT, "[%+07.3fs #%03d] %-5s %s", seconds, index, category, detail);

        writeFile(text);
        if (toChat) writeChat(index, category, text);
    }

    private void writeFile(String text) {
        synchronized (fileLock) {
            BufferedWriter open = writer;
            if (open == null) return;
            try {
                open.write(text);
                open.newLine();

                open.flush();
            } catch (IOException ignored) {
            }
        }
    }

    private void writeChat(long index, String category, String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        MutableComponent component = Component.literal(text)
                .setStyle(Style.EMPTY.withColor(colourFor(category)));

        mc.execute(() -> ChatUtil.sendClientSideMessage(component, SimpleSignature.fromLong(hash(index))));
    }

    private long hash(long index) {
        return ((long) name.hashCode() << 32) ^ index;
    }

    private static ChatFormatting colourFor(String category) {
        return switch (category) {
            case "MARK" -> ChatFormatting.GOLD;
            case "RECV" -> ChatFormatting.AQUA;
            case "SEND" -> ChatFormatting.GREEN;
            case "DROP" -> ChatFormatting.RED;
            case "STATE" -> ChatFormatting.LIGHT_PURPLE;
            default -> ChatFormatting.GRAY;
        };
    }

    private void openFile() {
        try {
            Path directory = FabricLoader.getInstance().getGameDir().resolve("booger").resolve("packetlog");
            Files.createDirectories(directory);
            Path target = directory.resolve(name + "-" + LocalDateTime.now().format(FILE_STAMP) + ".log");
            synchronized (fileLock) {
                writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                path = target;
            }
        } catch (Throwable ignored) {

            synchronized (fileLock) {
                writer = null;
                path = null;
            }
        }
    }
}
