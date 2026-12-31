package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Runs tests that need controls. Like {@link EditorUiTest} only if the variable {@code UE_UI_TESTS} is set. */
public final class FxTests {

    private FxTests() {
    }

    public interface Code {
        void run() throws Exception;
    }

    public static void start() throws Exception {
        assumeTrue(System.getenv("UE_UI_TESTS") != null, "UE_UI_TESTS is not set");
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException e) {
            // Another test was first
            return;
        }
        started.get(20, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    public static void run(Code code) throws Exception {
        CompletableFuture<Throwable> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                code.run();
                done.complete(null);
            } catch (Throwable e) {
                done.complete(e);
            }
        });
        Throwable error = done.get(20, TimeUnit.SECONDS);
        if (error instanceof Error e) throw e;
        if (error != null) throw (Exception) error;
    }
}
