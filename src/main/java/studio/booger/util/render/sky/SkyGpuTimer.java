package studio.booger.util.render.sky;

import static org.lwjgl.opengl.GL33C.*;

final class SkyGpuTimer implements AutoCloseable {
    private static final int CAPACITY = 4;
    private final int[][] queries = new int[CAPACITY][3];
    private final int[] strides = new int[CAPACITY];
    private int read;
    private int write;
    private int pending;
    private boolean recording;

    SkyGpuTimer() {
        for (int[] frame : queries) glGenQueries(frame);
    }

    void poll(SkyTraceBudget policy, SkyUpdateSchedule schedule, double budgetMillis) {
        if (pending == 0 || glGetQueryObjecti(queries[read][2], GL_QUERY_RESULT_AVAILABLE) == GL_FALSE) return;
        long start = glGetQueryObjecti64(queries[read][0], GL_QUERY_RESULT);
        long traceEnd = glGetQueryObjecti64(queries[read][1], GL_QUERY_RESULT);
        long end = glGetQueryObjecti64(queries[read][2], GL_QUERY_RESULT);
        if (strides[read] == 0) {
            schedule.measuredDisplay((end - start) / 1e6);
        } else {
            policy.measured((traceEnd - start) / 1e6, (end - start) / 1e6, budgetMillis, strides[read]);
            schedule.measured((end - start) / 1e6);
        }
        read = (read + 1) % CAPACITY;
        pending--;
    }

    void begin(int stride) {
        recording = pending < CAPACITY;
        if (!recording) return;
        strides[write] = stride;
        glQueryCounter(queries[write][0], GL_TIMESTAMP);
    }

    void endTrace() {
        if (recording) glQueryCounter(queries[write][1], GL_TIMESTAMP);
    }

    void end() {
        if (!recording) return;
        glQueryCounter(queries[write][2], GL_TIMESTAMP);
        write = (write + 1) % CAPACITY;
        pending++;
        recording = false;
    }

    @Override
    public void close() {
        for (int[] frame : queries) glDeleteQueries(frame);
    }
}
