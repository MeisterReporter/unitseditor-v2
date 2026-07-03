package org.rawedit.unitseditor.components.terminal;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Tees {@link System#out} so the app keeps writing to the real console/log file (via {@link org.rawedit.logging.Logger})
 * exactly as before, while also keeping a bounded in-memory history and notifying live listeners - used to feed the
 * read-only "Log" tab of {@link TerminalConsole}.
 * <p>
 * Must be installed once, as early as possible (before anything writes to {@code System.out}), so no output is missed.
 * Listeners are invoked on whatever thread produced the output - callers must hop to the JavaFX thread themselves.
 */
public final class TerminalOutputCapture {

    private static final int MAX_BUFFER_CHARS = 500_000;

    private static final TerminalOutputCapture INSTANCE = new TerminalOutputCapture();

    private final StringBuilder buffer = new StringBuilder();
    private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();

    private TerminalOutputCapture() {
    }

    public static TerminalOutputCapture getInstance() {
        return INSTANCE;
    }

    /**
     * Replaces {@link System#out} with a tee that forwards to the original stream and to this capture.
     */
    public static void install() {
        PrintStream original = System.out;
        OutputStream tee = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                original.write(b);
                INSTANCE.append(new String(new byte[]{(byte) b}, StandardCharsets.UTF_8));
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                original.write(b, off, len);
                INSTANCE.append(new String(b, off, len, StandardCharsets.UTF_8));
            }

            @Override
            public void flush() throws IOException {
                original.flush();
            }
        };
        System.setOut(new PrintStream(tee, true, StandardCharsets.UTF_8));
    }

    private synchronized void append(String chunk) {
        buffer.append(chunk);
        if (buffer.length() > MAX_BUFFER_CHARS) {
            buffer.delete(0, buffer.length() - MAX_BUFFER_CHARS);
        }
        for (Consumer<String> listener : listeners) {
            listener.accept(chunk);
        }
    }

    /**
     * Subscribes for live updates and returns the buffered history so far, atomically (no gap/duplication between
     * the returned history and the first live update).
     */
    public synchronized String subscribe(Consumer<String> listener) {
        listeners.add(listener);
        return buffer.toString();
    }

    public void unsubscribe(Consumer<String> listener) {
        listeners.remove(listener);
    }
}
