package org.rawedit.unitseditor.problems;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.GameLocator;
import org.rawedit.unitseditor.vfs.ResourceIndex;

import java.io.File;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The problems of the whole mod. Checks it after it was opened and whenever its files change, or only on request if the
 * user wants that. The properties belong to the JavaFX thread.
 */
public final class ProblemService {

    /** Enough for several files saved at once. */
    private static final long DELAY_MILLIS = 1200;
    private static final Logger log = Logger.getClientInstance();

    /**
     * @param problems      null until the first check is done
     * @param time          when it was done
     * @param unusedUnknown whether unused files were wanted, but cannot be told without the data of the game
     */
    public record Result(List<ModProblem> problems, LocalTime time, boolean unusedUnknown) {
    }

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "Check the mod");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private final ModChecker checker = new ModChecker(ProjectValidator::validate, ProjectValidator::validateLua);
    private final ReadOnlyObjectWrapper<Result> result = new ReadOnlyObjectWrapper<>(new Result(null, null, false));
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper();
    private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper();
    private final Consumer<List<File>> listener = files -> later();
    private volatile boolean unusedUnknown;
    private volatile int request;
    private volatile boolean closed;

    public ProblemService() {
        Instance.addFilesChangedListener(listener);
        Instance.whenLoaded().thenRun(this::later);
    }

    public ReadOnlyObjectProperty<Result> resultProperty() {
        return result.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty runningProperty() {
        return running.getReadOnlyProperty();
    }

    /** From 0 to 1 while a check is running. */
    public ReadOnlyDoubleProperty progressProperty() {
        return progress.getReadOnlyProperty();
    }

    private static boolean isSet(String key) {
        return SettingsManager.getInstance().getProject(ProjectSettings.class).getBool(key);
    }

    /** Checks in a moment if the user wants checks in the background. */
    public void later() {
        if (closed || !isSet(ProjectSettings.KEY_CHECK_IN_BACKGROUND)) return;
        int own = ++request;
        executor.schedule(() -> {
            // Only the last of several changes in a row
            if (own == request) run(own);
        }, DELAY_MILLIS, TimeUnit.MILLISECONDS);
    }

    /** Whether the last check could not tell which files are unused. For every thread. */
    public boolean isUnusedUnknown() {
        return unusedUnknown;
    }

    /** Checks at once. Completes with all problems, also those before if the check failed. */
    public CompletableFuture<List<ModProblem>> check() {
        int own = ++request;
        CompletableFuture<List<ModProblem>> done = new CompletableFuture<>();
        Instance.whenLoaded().thenRun(() -> executor.execute(() -> done.complete(run(own))));
        return done;
    }

    private List<ModProblem> run(int own) {
        ResourceIndex resources = Instance.getResources();
        if (closed || resources == null) return List.of();
        Platform.runLater(() -> {
            progress.set(0);
            running.set(true);
        });
        List<ModProblem> found = null;
        boolean findUnused = isSet(ProjectSettings.KEY_CHECK_UNUSED_FILES);
        // The original data names files of the mod as well
        boolean hasGame = GameLocator.hasGame(Instance.project, resources.tiers());
        try {
            long[] shown = {0};
            found = checker.check(resources, isSet(ProjectSettings.KEY_CHECK_SYNTAX),
                    isSet(ProjectSettings.KEY_CHECK_REFERENCES), findUnused && hasGame,
                    (done, all) -> {
                        long now = System.currentTimeMillis();
                        if (now - shown[0] < 100) return;
                        shown[0] = now;
                        Platform.runLater(() -> progress.set((double) done / all));
                    }, () -> closed);
        } catch (RuntimeException e) {
            log.error("The mod could not be checked.");
            log.error(e);
        }
        List<ModProblem> problems = found;
        LocalTime time = LocalTime.now();
        boolean unknown = findUnused && (!hasGame || checker.isUnusedUnknown());
        unusedUnknown = unknown;
        Platform.runLater(() -> {
            if (problems != null) result.set(new Result(problems, time, unknown));
            if (own == request) running.set(false);
        });
        return problems == null ? List.of() : problems;
    }

    public void close() {
        closed = true;
        Instance.removeFilesChangedListener(listener);
        executor.shutdownNow();
    }
}
