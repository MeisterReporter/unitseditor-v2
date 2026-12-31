package org.rawedit.unitseditor.components.editors.form;

import javafx.application.Platform;
import org.rawedit.logging.Logger;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Work for the forms that should not hold up the interface. One thread is enough for reading, as only one form is used at
 * a time. What takes longer has another one, so that the forms do not have to wait for it.
 */
public final class FormThread {

    private static final ExecutorService reading = executor("form");
    private static final ExecutorService checking = executor("form checks");

    private FormThread() {
    }

    private static ExecutorService executor(String name) {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Runs a task in the background and hands its result to the interface. */
    public static <T> void run(Supplier<T> task, Consumer<T> then) {
        run(reading, task, then);
    }

    /** Like {@link #run}, for work that takes longer. */
    public static <T> void runLong(Supplier<T> task, Consumer<T> then) {
        run(checking, task, then);
    }

    private static <T> void run(ExecutorService executor, Supplier<T> task, Consumer<T> then) {
        executor.execute(() -> {
            try {
                T result = task.get();
                Platform.runLater(() -> then.accept(result));
            } catch (RuntimeException e) {
                Logger.getClientInstance().error(e);
            }
        });
    }
}
