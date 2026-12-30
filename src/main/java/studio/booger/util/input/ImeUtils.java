package studio.booger.util.input;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public final class ImeUtils {

    public interface TsfNative extends Library {
        int TSF_Init();

        void TSF_Cleanup();

        int TSF_GetComposition(Pointer buffer, int maxLen);

        int TSF_GetCandidateCount();

        int TSF_GetCandidate(int index, Pointer buffer, int maxLen);
    }

    public interface Win32API extends Library {
        Win32API IMM32 = Native.load("imm32", Win32API.class);
        Win32API USER32 = Native.load("user32", Win32API.class);

        Pointer GetForegroundWindow();

        Pointer ImmGetContext(Pointer hWnd);

        Pointer ImmAssociateContext(Pointer hWnd, Pointer hIMC);

        boolean ImmReleaseContext(Pointer hWnd, Pointer hIMC);
    }

    private interface Kernel32API extends Library {
        Kernel32API INSTANCE = Native.load("kernel32", Kernel32API.class);

        boolean IsProcessorFeaturePresent(int processorFeature);
    }

    public static final class ImeData {
        public String composition = "";
        public List<String> candidates = new ArrayList<>();
    }

    private static final String DLL_RESOURCE = "assets/booger/win/TsfImeFix.dll";
    private static final int PF_AVX2_INSTRUCTIONS_AVAILABLE = 40;
    private static final int MAX_CANDIDATES = 9;
    private static final int BUFFER_CHARS = 1024;

    private static Memory sharedBuffer;

    private static TsfNative tsf;
    private static volatile boolean initialized;
    private static Pointer savedContext;
    private static boolean imeAllowed = true;

    static {
        if (isWindows() && isAvx2Supported()) {
            tsf = loadNative();
            if (tsf != null) {
                try {
                    sharedBuffer = new Memory(BUFFER_CHARS * 2L);
                } catch (Throwable ignored) {
                    tsf = null;
                }
            }
        }
    }

    private ImeUtils() {
    }

    public static boolean isAvailable() {
        return tsf != null;
    }

    public static void startImeMonitor() {
        if (tsf == null || initialized) return;
        try {
            initialized = tsf.TSF_Init() != 0;
        } catch (Throwable ignored) {
            initialized = false;
        }
    }

    public static void stopImeMonitor() {
        if (tsf == null || !initialized) return;
        try {
            tsf.TSF_Cleanup();
        } catch (Throwable ignored) {

        } finally {
            initialized = false;
        }
    }

    public static void setImeAllowed(boolean allowed) {
        if (!isWindows() || allowed == imeAllowed) return;

        try {
            Pointer window = Win32API.USER32.GetForegroundWindow();
            if (window == null) return;

            if (allowed) {
                if (savedContext != null) {
                    Win32API.IMM32.ImmAssociateContext(window, savedContext);
                }
                imeAllowed = true;
                return;
            }

            Pointer context = Win32API.IMM32.ImmGetContext(window);
            if (context != null) {
                savedContext = context;
                Win32API.IMM32.ImmReleaseContext(window, context);
            }
            Win32API.IMM32.ImmAssociateContext(window, Pointer.NULL);
            imeAllowed = false;
        } catch (Throwable ignored) {

        }
    }

    public static ImeData getImeData() {
        ImeData data = new ImeData();
        Memory buffer = sharedBuffer;
        if (!initialized || tsf == null || buffer == null) return data;

        try {
            int length = tsf.TSF_GetComposition(buffer, BUFFER_CHARS);
            if (length > 0) {
                data.composition = new String(buffer.getCharArray(0, Math.min(length, BUFFER_CHARS)));
            }

            int count = Math.min(tsf.TSF_GetCandidateCount(), MAX_CANDIDATES);
            for (int index = 0; index < count; index++) {
                int candidateLength = tsf.TSF_GetCandidate(index, buffer, BUFFER_CHARS);
                if (candidateLength > 0) {
                    data.candidates.add((index + 1) + ". "
                            + new String(buffer.getCharArray(0, Math.min(candidateLength, BUFFER_CHARS))));
                }
            }
        } catch (Throwable ignored) {

        }

        return data;
    }

    private static TsfNative loadNative() {
        try {
            byte[] payload;
            try (InputStream stream = ImeUtils.class.getClassLoader().getResourceAsStream(DLL_RESOURCE)) {
                if (stream == null) return null;
                payload = stream.readAllBytes();
            }

            Path directory = Path.of(System.getProperty("java.io.tmpdir"), "booger-native");
            Files.createDirectories(directory);
            Path extracted = directory.resolve("TsfImeFix-" + digest(payload) + ".dll");

            if (!Files.isRegularFile(extracted) || Files.size(extracted) != payload.length) {
                Path staging = Files.createTempFile(directory, "TsfImeFix-", ".tmp");
                try {
                    Files.write(staging, payload);
                    Files.move(staging, extracted, StandardCopyOption.ATOMIC_MOVE);
                } catch (Throwable raced) {

                    Files.deleteIfExists(staging);
                    if (!Files.isRegularFile(extracted)) return null;
                }
            }
            return Native.load(extracted.toAbsolutePath().toString(), TsfNative.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String digest(byte[] payload) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload), 0, 8);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }

    private static boolean isAvx2Supported() {
        try {
            com.sun.management.HotSpotDiagnosticMXBean bean = java.lang.management.ManagementFactory
                    .getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            if (bean != null) {

                return Integer.parseInt(bean.getVMOption("UseAVX").getValue().trim()) >= 2;
            }
        } catch (Throwable ignored) {

        }

        try {

            return Kernel32API.INSTANCE.IsProcessorFeaturePresent(PF_AVX2_INSTRUCTIONS_AVAILABLE);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
