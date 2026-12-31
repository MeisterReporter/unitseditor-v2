package org.rawedit.unitseditor.launcher;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.launcher.RunConfiguration.Start;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Starts the mod with a run configuration, one at a time, and tells when it runs and ends. The output goes to the log.
 */
public final class GameRunner {

    public enum State {IDLE, STARTING, RUNNING}

    /** Told about every change, on the runner's thread. */
    public interface Listener {
        void changed(State state);

        /** The game could not be started or ended with an error. */
        void failed(String message);

        /** The check of the mod's data is done. */
        void checked(String report);
    }

    private static final Logger log = Logger.getClientInstance();
    private static final long CHECK_TIMEOUT_SECONDS = 120;

    private final Project project;
    private final Listener listener;
    private final BooleanSupplier confirmSteamRestart;

    private volatile State state = State.IDLE;
    private volatile boolean stopped;
    private volatile Runnable stop = () -> {
    };

    public GameRunner(Project project, BooleanSupplier confirmSteamRestart, Listener listener) {
        this.project = project;
        this.confirmSteamRestart = confirmSteamRestart;
        this.listener = listener;
    }

    public State state() {
        return state;
    }

    /**
     * Starts a configuration in the background.
     *
     * @throws IOException if it cannot be started, because a program is missing or the game already runs
     */
    public synchronized void start(RunConfiguration run) throws IOException {
        if (state != State.IDLE) throw new IOException("The game is already running.");
        Task task = switch (run.target()) {
            case EAW_ADVANCED -> eawAdvanced(run);
            case STANDALONE -> standalone(run);
            case STEAM -> steam(run);
        };
        stopped = false;
        enter(State.STARTING);
        Thread thread = new Thread(() -> {
            try {
                task.run();
            } catch (Exception e) {
                // Ending the program closes its output, which is no failure when it was asked for
                if (stopped) return;
                log.error("The game could not be started: " + e.getMessage());
                listener.failed(e.getMessage());
            } finally {
                stop = () -> {
                };
                enter(State.IDLE);
            }
        }, "game-runner");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        stopped = true;
        stop.run();
    }

    /**
     * Lets EAW Advanced read all data of the mod and waits for its report.
     */
    public String check(GameType game) throws IOException {
        RunConfiguration run = RunConfiguration.of("Check", RunConfiguration.Target.EAW_ADVANCED, game, Start.CHECK);
        return report(new ProcessBuilder(command(run)));
    }

    // -----------
    // Programs --
    // -----------

    private interface Task {
        void run() throws Exception;
    }

    private Task eawAdvanced(RunConfiguration run) throws IOException {
        List<String> command = command(run);
        ProcessBuilder builder = new ProcessBuilder(command).directory(new File(command.getFirst()).getParentFile());
        if (run.start() == Start.CHECK) return () -> listener.checked(report(builder));
        return () -> {
            log.message("Starting: " + String.join(" ", command));
            Process process = builder.redirectErrorStream(true).start();
            stop = () -> end(process);
            enter(State.RUNNING);
            String lastError = null;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("[ERROR]")) {
                        lastError = line.substring(7).strip();
                        log.error("[EAW Advanced] " + lastError);
                    } else {
                        log.message("[EAW Advanced] " + line.replaceFirst("^\\[INFO] ", ""));
                    }
                }
            }
            int code = process.waitFor();
            if (code != 0) {
                throw new IOException(lastError != null ? lastError : "EAW Advanced ended with code " + code);
            }
        };
    }

    private Task standalone(RunConfiguration run) throws IOException {
        GameLauncher launcher = new GameLauncher();
        launcher.setGameDir(installation().root().getPath());
        launcher.setModPath(SteamGameLauncher.modArgument(new File(project.path()), project.modPath()));
        launcher.setBaseMods(baseMods(run));
        launcher.setCallback(() -> enter(State.RUNNING));
        stop = launcher::stopGame;
        return () -> launcher.launchGame(run.game());
    }

    private Task steam(RunConfiguration run) {
        SteamGameLauncher launcher = new SteamGameLauncher();
        launcher.setModPath(SteamGameLauncher.modArgument(new File(project.path()), project.modPath()));
        launcher.setBaseMods(baseMods(run));
        launcher.setCallback(new SteamGameLauncher.Callback() {
            @Override
            public void onGameStarted() {
                enter(State.RUNNING);
            }

            @Override
            public boolean confirmSteamRestart() {
                return confirmSteamRestart.getAsBoolean();
            }
        });
        stop = launcher::stopGame;
        return launcher::launchGame;
    }

    /** Asks the program to end. While it loads it may not listen, then it is ended after a moment. */
    private static void end(Process process) {
        process.destroy();
        Thread.startVirtualThread(() -> {
            try {
                if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                process.destroyForcibly();
            }
        });
    }

    // ---------
    // Helper --
    // ---------

    private List<String> command(RunConfiguration run) throws IOException {
        File program = EawAdvanced.find();
        if (program == null) {
            throw new IOException("EAW Advanced was not found. Choose its program in the run configuration.");
        }
        GameLocator.Installation game = installation();
        List<File> mods = new ArrayList<>();
        if (run.baseMods()) baseModFolders().forEach(mods::add);
        // The game's own data opened as a project is no mod
        File own = project.data().getCanonicalFile();
        if (!own.equals(game.eawData().getCanonicalFile())
                && (game.focData() == null || !own.equals(game.focData().getCanonicalFile()))) {
            mods.add(new File(project.path()));
        }
        boolean unlisted = SettingsManager.getInstance().getProject(ProjectSettings.class)
                .getBool(ProjectSettings.KEY_UNLISTED_ARCHIVES);
        return EawAdvanced.command(program, game, run, mods, unlisted);
    }

    /** The mods this one builds on, from the lowest to the highest priority. */
    private List<File> baseModFolders() {
        return GameLocator.tiersOf(project).stream().filter(t -> t.kind() == DataTier.Kind.BASE_MOD)
                .map(t -> t.data().getParentFile()).toList();
    }

    /** The same mods as arguments of the original game, which wants the highest priority first. */
    private List<String> baseMods(RunConfiguration run) {
        if (!run.baseMods()) return List.of();
        return baseModFolders().reversed().stream()
                .map(mod -> SteamGameLauncher.modArgument(mod, new Project(mod.getPath(), mod.getName(), run.game()).modPath()))
                .toList();
    }

    private static GameLocator.Installation installation() throws IOException {
        GameLocator.Installation installation = GameLocator.findInstallation();
        if (installation == null) {
            throw new IOException("Empire at War was not found. Choose its folder in the settings.");
        }
        return installation;
    }

    private String report(ProcessBuilder builder) throws IOException {
        Process process = builder.redirectError(ProcessBuilder.Redirect.DISCARD).start();
        stop = process::destroy;
        try {
            // The report ends with the program; the watchdog only matters if it hangs
            Thread watchdog = Thread.startVirtualThread(() -> {
                try {
                    if (!process.waitFor(CHECK_TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly();
                } catch (InterruptedException e) {
                    process.destroyForcibly();
                }
            });
            String report = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int code = process.waitFor();
            watchdog.interrupt();
            if (code != 0) throw new IOException("The check ended with code " + code + ".\n" + report);
            return report;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("The check was interrupted.");
        }
    }

    private void enter(State next) {
        state = next;
        listener.changed(next);
    }
}
