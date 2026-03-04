package org.rawedit.unitseditor.launcher;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.StringUtil;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.Optional;

/**
 * Handles launching Star Wars: Empire at War via Steam across different operating systems. Manages Steam configuration
 * (localconfig.vdf) to inject mod launch parameters, and restores the original configuration on editor shutdown.
 */
public class SteamGameLauncher {

    private static final Logger log = Logger.getClientInstance();

    private static final String STEAM_APP_ID = "32470";
    private static final String MOD_LAUNCH_OPTIONS = "MODPATH=%s";

    private static final long STEAM_STOP_TIMEOUT_MS = 15_000;
    private static final long STEAM_START_TIMEOUT_MS = 30_000;
    private static final long STEAM_POLL_INTERVAL_MS = 500;
    private static final long LOG_POLL_INTERVAL_MS = 500;
    private static final long GAME_PROCESS_FIND_TIMEOUT_MS = 2 * 60_000;

    private static final List<String> GAME_EXECUTABLES = List.of("runme.exe", "runme2.exe");

    private Path steamInstallPath;
    private String originalLaunchOptions;
    private boolean launchOptionsModified = false;

    private String modPath;
    private Callback callback;
    private ProcessHandle gameHandle;

    private int logLine = 0;

    /**
     * Initializes the launcher and registers a shutdown hook to restore the original Steam launch options when the
     * editor exits.
     */
    public SteamGameLauncher() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::restoreLaunchOptions));
    }

    /**
     * Launches Empire at War with the configured mod via the Steam launch dialog. Stops Steam, injects mod launch
     * options into localconfig.vdf, then restarts Steam.
     *
     * @throws GameLaunchException if any step of the launch process fails
     */
    public void launchGame() throws GameLaunchException {
        steamInstallPath = detectSteamInstallPath();

        boolean changed = injectLaunchOptions();
        if (changed) startSteam();
        openLaunchDialog();
        waitForGameProcess();
    }

    public void stopGame() {
        if (gameHandle != null && gameHandle.isAlive()) {
            boolean b = gameHandle.destroy();
            if (b) {
                log.message("[SteamGameLauncher] Game Stopped.");
            } else {
                log.error("[SteamGameLauncher] Failed to stop game. Handle could not request termination.");
            }
        }
    }

    // -------------------------------------------------------------------------
    // Steam process management
    // -------------------------------------------------------------------------

    /**
     * Stops the running Steam process. On Windows, Steam is terminated via taskkill; on Linux via pkill or flatpak.
     *
     * @throws GameLaunchException if the process cannot be terminated
     */
    private void stopSteam() throws GameLaunchException {
        // TODO: Maybe warn the user before stopping Steam (e.g. downloads will be interrupted)
        log.message("[SteamGameLauncher] Stopping Steam...");
        try {
            String os = getOS();
            ProcessBuilder pb;
            if (os.equals("windows")) {
                pb = new ProcessBuilder("taskkill", "/F", "/IM", "steam.exe");
            } else {
                if (isFlatpakSteamInstalled()) {
                    pb = new ProcessBuilder("flatpak", "kill", "com.valvesoftware.Steam");
                } else {
                    pb = new ProcessBuilder("pkill", "-f", "steam");
                }
            }
            pb.redirectErrorStream(true).start().waitFor();

            waitForSteamStop();
            log.message("[SteamGameLauncher] Steam stopped.");
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GameLaunchException("Failed to stop Steam: " + e.getMessage(), e);
        }
    }

    /**
     * Starts Steam without opening the main window.
     *
     * @throws GameLaunchException if Steam cannot be started
     */
    private void startSteam() throws GameLaunchException {
        try {
            log.message("[SteamGameLauncher] Starting Steam...");
            ProcessBuilder pb = createSteamCommand("-silent");
            pb.start();

            waitForSteamReady();
            log.message("[SteamGameLauncher] Steam started.");
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GameLaunchException("Failed to start Steam: " + e.getMessage(), e);
        }
    }

    /**
     * Opens the Steam launch dialog for the configured app ID.
     *
     * @throws GameLaunchException if the URI cannot be opened
     */
    private void openLaunchDialog() throws GameLaunchException {
        String uri = "steam://launch/" + STEAM_APP_ID + "/dialog";
        try {
            ProcessBuilder pb = createSteamCommand(uri);
            pb.start();
        } catch (IOException e) {
            throw new GameLaunchException("Failed to open Steam launch dialog: " + e.getMessage(), e);
        }
    }

    /**
     * Polls until the Steam process is no longer running or the timeout is exceeded.
     *
     * @throws GameLaunchException  if Steam does not stop within {@code STEAM_STOP_TIMEOUT_MS}
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    private void waitForSteamStop() throws GameLaunchException, InterruptedException {
        long deadline = System.currentTimeMillis() + STEAM_STOP_TIMEOUT_MS;

        while (System.currentTimeMillis() < deadline) {
            if (!isSteamProcessRunning()) {
                return;
            }
            Thread.sleep(STEAM_POLL_INTERVAL_MS);
        }

        throw new GameLaunchException(
                "Timed out waiting for Steam to stop after " + STEAM_STOP_TIMEOUT_MS + "ms."
        );
    }

    /**
     * Polls until the Steam IPC socket/pipe is available, indicating Steam is fully initialized, or the timeout is
     * exceeded.
     *
     * @throws GameLaunchException  if Steam does not become ready within {@code STEAM_START_TIMEOUT_MS}
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    private void waitForSteamReady() throws GameLaunchException, InterruptedException {
        long deadline = System.currentTimeMillis() + STEAM_START_TIMEOUT_MS;

        while (System.currentTimeMillis() < deadline) {
            if (isSteamProcessRunning()) {
                return;
            }
            Thread.sleep(STEAM_POLL_INTERVAL_MS);
        }

        throw new GameLaunchException(
                "Timed out waiting for Steam to become ready after " + STEAM_START_TIMEOUT_MS + "ms."
        );
    }

    /**
     * Checks whether the Steam process is currently running. Uses {@code pgrep} on Linux and {@code tasklist} on
     * Windows.
     *
     * @return true if Steam is running
     */
    private boolean isSteamProcessRunning() {
        try {
            ProcessBuilder pb;
            if (getOS().equals("windows")) {
                pb = new ProcessBuilder("tasklist", "/FI", "IMAGENAME eq steam.exe", "/NH");
            } else {
                pb = new ProcessBuilder("pgrep", "-x", "steam");
            }

            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String output = reader.lines().collect(java.util.stream.Collectors.joining());
                if (getOS().equals("windows")) {
                    return output.toLowerCase().contains("steam.exe");
                } else {
                    return !output.isBlank();
                }
            }
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Polls until the Steam reaper process for the configured app ID is found, then blocks until it exits. The reaper
     * process is Steam's game supervisor and is the only game-related process visible outside the Proton/bwrap
     * container.
     *
     * @throws GameLaunchException if the reaper process cannot be found within the timeout
     */
    private void waitForGameProcess() throws GameLaunchException {
        log.message("[SteamGameLauncher] Waiting for game process (" + STEAM_APP_ID + ")...");

        String os = getOS();

        gameHandle = os.equals("windows")
                ? findGameProcessWindows()
                : findReaperProcess();
        if (callback != null) callback.onGameStarted();

        log.message("[SteamGameLauncher] Game started (reaper PID " + gameHandle.pid() + "). Waiting for exit...");

        // Stream stderr of the reaper process to capture any crash output
        if (os.equals("linux")) {
            try {
                pollProtonLog(gameHandle);
            } catch (InterruptedException | IOException e) {
                log.error(e);
            }
            attachToProcessOutput("Game", gameHandle.pid());
        }

        // Block until the reaper exits
        gameHandle.onExit().join();

        // ProcessHandle does not expose exit code — use /proc to detect crash
        // A clean exit removes /proc/<pid>; abnormal exit may still log via stderr
        log.message("[SteamGameLauncher] Game process exited.");
    }

    /**
     * Searches for the Steam reaper process associated with the configured app ID. The reaper command line contains
     * "SteamLaunch AppId=<id>". Polls until found or timeout is exceeded.
     *
     * @return the {@link ProcessHandle} of the reaper process
     *
     * @throws GameLaunchException if the reaper process is not found within the timeout
     */
    private ProcessHandle findReaperProcess() throws GameLaunchException {
        String appIdMarker = "AppId=" + STEAM_APP_ID;
        long deadline = System.currentTimeMillis() + GAME_PROCESS_FIND_TIMEOUT_MS;

        while (System.currentTimeMillis() < deadline) {
            Optional<ProcessHandle> handle = ProcessHandle.allProcesses()
                    .filter(p -> p.info().command()
                            .map(cmd -> cmd.contains("reaper"))
                            .orElse(false))
                    .filter(p -> p.info().commandLine()
                            .map(cmdLine -> cmdLine.contains(appIdMarker)
                                    && StringUtil.containsOneOf(cmdLine, GAME_EXECUTABLES.toArray(String[]::new)))
                            .orElse(false))
                    .findFirst();

            if (handle.isPresent()) {
                return handle.get();
            }

            try {
                Thread.sleep(STEAM_POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GameLaunchException("Interrupted while waiting for game process.", e);
            }
        }

        throw new GameLaunchException(
                "Game reaper process not found within " + GAME_PROCESS_FIND_TIMEOUT_MS + "ms. "
                        + "The game may not have started."
        );
    }

    /**
     * Searches for the game executable process on Windows. Polls until one of the known EaW/FoC executables is found or
     * the timeout is exceeded.
     *
     * @return the {@link ProcessHandle} of the game process
     *
     * @throws GameLaunchException if the game process is not found within the timeout
     */
    private ProcessHandle findGameProcessWindows() throws GameLaunchException {
        long deadline = System.currentTimeMillis() + GAME_PROCESS_FIND_TIMEOUT_MS;

        while (System.currentTimeMillis() < deadline) {
            Optional<ProcessHandle> handle = ProcessHandle.allProcesses()
                    .filter(p -> p.info().command()
                            .map(cmd -> GAME_EXECUTABLES.stream()
                                    .anyMatch(exe -> cmd.toLowerCase().endsWith(exe.toLowerCase())))
                            .orElse(false))
                    .findFirst();

            if (handle.isPresent()) {
                return handle.get();
            }

            try {
                Thread.sleep(STEAM_POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GameLaunchException("Interrupted while waiting for game process.", e);
            }
        }

        throw new GameLaunchException(
                "Game process not found within " + GAME_PROCESS_FIND_TIMEOUT_MS + "ms. "
                        + "The game may not have started or uses an unexpected executable name."
        );
    }

    /**
     * Polls the Proton log file for new content at a fixed interval and prints it to the console. Runs in a background
     * daemon thread until the provided {@link ProcessHandle} exits.
     *
     * @param reaperHandle the reaper process handle — polling stops when it exits
     *
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    private void pollProtonLog(ProcessHandle reaperHandle)
            throws InterruptedException, IOException {
        String home = System.getProperty("user.home");
        Path protonLog = isFlatpakSteamInstalled() ?
                Path.of(home, ".var", "app", "com.valvesoftware.Steam", "steam-" + STEAM_APP_ID + ".log")
                : Path.of(System.getProperty("user.home"), "steam-" + STEAM_APP_ID + ".log");
        log.message("Looking for Log at: " + protonLog);
        // Delete log at startup (clear)
        if (Files.exists(protonLog)) {
            Files.delete(protonLog);
            log.message("Deleted existing log.");
        }

        // Wait until Proton creates the log file
        long deadline = System.currentTimeMillis() + GAME_PROCESS_FIND_TIMEOUT_MS;
        while (!Files.exists(protonLog)) {
            if (System.currentTimeMillis() > deadline) {
                log.error("Proton log file not found within timeout: " + protonLog);
                return;
            }
            Thread.sleep(STEAM_POLL_INTERVAL_MS);
        }

        log.message("Polling Proton log: " + protonLog);

        Thread pollingThread = new Thread(() -> {
            int lastLine = 0;

            while (reaperHandle.isAlive()) {
                try {
                    List<String> lines = Files.readAllLines(protonLog);

                    if (lines.size() > lastLine) {
                        lines.subList(lastLine, lines.size())
                                .forEach(line -> log.message("[Proton] " + line));
                        lastLine = lines.size();
                    }

                    Thread.sleep(LOG_POLL_INTERVAL_MS);
                } catch (IOException | InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            // Final read after process exits to catch remaining output
            try {
                List<String> lines = Files.readAllLines(protonLog);
                if (lines.size() > lastLine) {
                    lines.subList(lastLine, lines.size())
                            .forEach(line -> log.message("[Proton] " + line));
                }
            } catch (IOException e) {
                log.error("Failed to read final log output: " + e.getMessage());
            }

        }, "proton-log-poll");

        pollingThread.setDaemon(true);
        pollingThread.start();
    }

    /**
     * Attaches to the stderr of a process via /proc/<pid>/fd/2 in a background thread to capture crash output. Silently
     * skips if the file descriptor is not accessible, which can happen inside Flatpak sandboxes.
     *
     * @param pid the PID of the process to monitor
     */
    private void attachToProcessOutput(String name, long pid) {
        Path stderrPath = Path.of("/proc", String.valueOf(pid), "fd", "2");

        if (!Files.exists(stderrPath)) {
            log.warning("[SteamGameLauncher] Process stderr not accessible, crash output will not be captured.");
            return;
        }

        Thread outputThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            new ProcessBuilder("tail", "-f", "--pid=" + pid, stderrPath.toString())
                                    .redirectErrorStream(true)
                                    .start()
                                    .getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.error("[%s] ".formatted(name) + line);
                }
            } catch (IOException e) {
                log.error("[SteamGameLauncher] Lost connection to game process output: " + e.getMessage());
            }
        }, "game-output-stream");

        outputThread.setDaemon(true);
        outputThread.start();
    }

    private Thread readProcessOutput(String prefix, final Process p) {
        Thread outputThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.message("[%s] ".formatted(prefix) + line);
                }
            } catch (IOException e) {
                log.error("[%s] Output stream closed: ".formatted(prefix) + e.getMessage());
                log.error(e);
            }
        }, "game-output-stream");
        outputThread.setDaemon(true);
        outputThread.start();
        return outputThread;
    }

    /**
     * Checks whether the running Steam process has PROTON_LOG=1 set in its environment by reading /proc/<pid>/environ.
     *
     * @return true if PROTON_LOG=1 is set in the Steam process environment
     */
    private boolean isSteamProtonLogEnabled() {
        Optional<ProcessHandle> steamProcess = ProcessHandle.allProcesses()
                .filter(p -> p.info().command()
                        .map(cmd -> cmd.contains("steam"))
                        .orElse(false))
                .findFirst();

        if (steamProcess.isEmpty()) {
            return false;
        }

        Path environ = Path.of("/proc", String.valueOf(steamProcess.get().pid()), "environ");

        if (!Files.exists(environ)) {
            return false;
        }

        try {
            // /proc/<pid>/environ is null-byte separated
            byte[] bytes = Files.readAllBytes(environ);
            String content = new String(bytes);
            return content.contains("PROTON_LOG=1");
        } catch (IOException e) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // localconfig.vdf management
    // -------------------------------------------------------------------------

    /**
     * Reads the current launch options from localconfig.vdf, stores them, and replaces them with the mod launch
     * options.
     *
     * @throws GameLaunchException if the VDF file cannot be read or written
     */
    private boolean injectLaunchOptions() throws GameLaunchException {
        Path vdfPath = resolveLocalConfigPath();

        try {
            List<String> lines = Files.readAllLines(vdfPath);
            originalLaunchOptions = extractLaunchOptions(lines);
            log.debug("Original: %s <-> Wanted: %s"
                    .formatted(originalLaunchOptions, MOD_LAUNCH_OPTIONS.formatted(modPath)));
            // Only change launch options if they differ
            if (originalLaunchOptions == null || !originalLaunchOptions.equals(MOD_LAUNCH_OPTIONS.formatted(modPath))
                    || !isSteamProtonLogEnabled()) {
                stopSteam();
                List<String> modified = setLaunchOptions(lines, MOD_LAUNCH_OPTIONS.formatted(modPath));
                Files.write(vdfPath, modified);
                launchOptionsModified = true;
                return true;
            }
        } catch (IOException e) {
            throw new GameLaunchException("Failed to modify localconfig.vdf: " + e.getMessage(), e);
        }
        return false;
    }

    /**
     * Restores the original launch options in localconfig.vdf. Called automatically by the shutdown hook when the
     * editor exits.
     */
    private void restoreLaunchOptions() {
        if (!launchOptionsModified) {
            return;
        }

        try {
            Path vdfPath = resolveLocalConfigPath();
            List<String> lines = Files.readAllLines(vdfPath);
            List<String> restored = setLaunchOptions(lines, originalLaunchOptions != null ? originalLaunchOptions : "");
            Files.write(vdfPath, restored);
        } catch (IOException e) {
            log.error("[SteamGameLauncher] Failed to restore localconfig.vdf:");
            log.error(e);
        } catch (GameLaunchException e) {
            log.error(e);
        }
    }

    /**
     * Navigates the VDF structure along the given key path and returns the line index at which the target block's
     * opening brace was found, or -1 if not found. After this method returns, the caller knows the block starts at the
     * returned index.
     *
     * @param lines   the lines of the VDF file
     * @param keyPath the ordered list of keys to navigate
     *
     * @return the line index of the opening '{' of the final block, or -1 if not found
     */
    private int findVdfBlock(List<String> lines, List<String> keyPath) {
        int pathIndex = 0;
        // depth[i] tracks at which brace depth we matched keyPath[i]
        int[] matchedAtDepth = new int[keyPath.size()];
        int braceDepth = 0;
        boolean awaitingBrace = false;

        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();

            if (trimmed.equals("{")) {
                braceDepth++;
                if (awaitingBrace && pathIndex <= keyPath.size()) {
                    matchedAtDepth[pathIndex - 1] = braceDepth;
                    awaitingBrace = false;
                    if (pathIndex == keyPath.size()) {
                        return i; // Found the opening brace of the target block
                    }
                }
                continue;
            }

            if (trimmed.equals("}")) {
                // If we backed out past a matched key, reset pathIndex
                for (int p = pathIndex - 1; p >= 0; p--) {
                    if (braceDepth <= matchedAtDepth[p]) {
                        pathIndex = p;
                        break;
                    }
                }
                braceDepth--;
                continue;
            }

            if (!awaitingBrace && pathIndex < keyPath.size()) {
                String expected = "\"" + keyPath.get(pathIndex) + "\"";
                if (trimmed.equalsIgnoreCase(expected)) {
                    pathIndex++;
                    awaitingBrace = true;
                }
            }
        }

        return -1;
    }

    /**
     * Extracts the current LaunchOptions value for the configured app ID from VDF lines.
     *
     * @param lines the lines of localconfig.vdf
     *
     * @return the current launch options string, or null if not found
     */
    private String extractLaunchOptions(List<String> lines) {
        List<String> keyPath = List.of(
                "UserLocalConfigStore", "Software", "Valve", "Steam", "apps", STEAM_APP_ID
        );

        int blockStart = findVdfBlock(lines, keyPath);
        if (blockStart < 0) {
            return null;
        }

        int depth = 0;
        for (int i = blockStart; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();

            if (trimmed.equals("{")) {
                depth++;
                continue;
            }
            if (trimmed.equals("}")) {
                depth--;
                if (depth <= 0) break;
                continue;
            }

            if (depth == 1 && trimmed.toLowerCase().startsWith("\"launchoptions\"")) {
                return extractVdfValue(trimmed);
            }
        }

        return null;
    }

    /**
     * Returns a modified copy of the VDF lines with the LaunchOptions for the configured app ID set to the given value.
     * If no existing entry is found, a new one is inserted.
     *
     * @param lines      the original lines of localconfig.vdf
     * @param newOptions the launch options string to set
     *
     * @return the modified list of lines
     */
    private List<String> setLaunchOptions(List<String> lines, String newOptions) {
        List<String> keyPath = List.of(
                "UserLocalConfigStore", "Software", "Valve", "Steam", "apps", STEAM_APP_ID
        );

        List<String> result = new java.util.ArrayList<>(lines);

        int blockStart = findVdfBlock(result, keyPath);
        if (blockStart < 0) {
            return result;
        }

        int depth = 0;
        int lastOpenBrace = blockStart;

        for (int i = blockStart; i < result.size(); i++) {
            String trimmed = result.get(i).trim();

            if (trimmed.equals("{")) {
                depth++;
                if (depth == 1) lastOpenBrace = i;
                continue;
            }

            if (trimmed.equals("}")) {
                depth--;
                if (depth <= 0) {
                    // LaunchOptions not found — insert before closing brace
                    result.add(i, "\t\t\t\t\t\t\"LaunchOptions\"\t\t\"" + newOptions + "\"");
                    return result;
                }
                continue;
            }

            if (depth == 1 && trimmed.toLowerCase().startsWith("\"launchoptions\"")) {
                result.set(i, "\t\t\t\t\t\t\"LaunchOptions\"\t\t\"" + newOptions + "\"");
                return result;
            }
        }

        return result;
    }

    // -------------------------------------------------------------------------
    // Steam path detection
    // -------------------------------------------------------------------------

    /**
     * Resolves the path to localconfig.vdf within the detected Steam installation. The file is located at
     * {@code <steam>/userdata/<userId>/config/localconfig.vdf}. If multiple user IDs are found, the first one is used.
     *
     * @return the resolved path to localconfig.vdf
     *
     * @throws GameLaunchException if the file cannot be found
     */
    private Path resolveLocalConfigPath() throws GameLaunchException {
        Path userdata = steamInstallPath.resolve("userdata");

        if (!Files.isDirectory(userdata)) {
            throw new GameLaunchException("Steam userdata directory not found at: " + userdata);
        }

        try (var stream = Files.newDirectoryStream(userdata)) {
            for (Path userDir : stream) {
                Path vdf = userDir.resolve("config").resolve("localconfig.vdf");
                if (Files.exists(vdf)) {
                    return vdf;
                }
            }
        } catch (IOException e) {
            throw new GameLaunchException("Failed to scan Steam userdata directory: " + e.getMessage(), e);
        }

        throw new GameLaunchException("localconfig.vdf not found in Steam userdata directory.");
    }

    /**
     * Detects the Steam installation directory based on the current operating system. Checks all known default
     * locations and Flatpak paths.
     *
     * @return the resolved Steam installation path
     *
     * @throws GameLaunchException if no valid Steam installation can be found
     */
    private Path detectSteamInstallPath() throws GameLaunchException {
        String os = getOS();
        String home = System.getProperty("user.home");

        List<Path> candidates;

        if (os.equals("windows")) {
            candidates = List.of(
                    Path.of("C:\\Program Files (x86)\\Steam"),
                    Path.of("C:\\Program Files\\Steam")
            );
        } else {
            candidates = List.of(
                    Path.of(home, ".steam", "steam"),
                    Path.of(home, ".local", "share", "Steam"),
                    // Flatpak Steam stores its data under a sandboxed home directory
                    Path.of(home, ".var", "app", "com.valvesoftware.Steam", "data", "Steam")
            );
        }

        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }

        throw new GameLaunchException(
                "Steam installation directory not found. Searched: " + candidates
        );
    }

    /**
     * Extracts the value from a VDF key-value line of the format {@code "Key"  "Value"}.
     *
     * @param line a single trimmed VDF line
     *
     * @return the extracted value string, or null if the format is unexpected
     */
    private String extractVdfValue(String line) {
        int secondQuote = line.indexOf('"', 1);
        if (secondQuote < 0) return null;
        int thirdQuote = line.indexOf('"', secondQuote + 1);
        if (thirdQuote < 0) return null;
        int fourthQuote = line.indexOf('"', thirdQuote + 1);
        if (fourthQuote < 0) return null;
        return line.substring(thirdQuote + 1, fourthQuote);
    }

    // -------------------------------------------------------------------------
    // Utility
    // -------------------------------------------------------------------------

    /**
     * Returns a normalized OS identifier string: "windows", "linux", or "mac".
     *
     * @return lowercase OS identifier
     */
    private String getOS() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "mac";
        return "linux";
    }

    /**
     * Checks whether Flatpak is available in PATH and Steam is installed as a Flatpak package.
     *
     * @return true if Flatpak is available and Steam is installed via Flatpak
     */
    private boolean isFlatpakSteamInstalled() {
        if (!isCommandAvailable("flatpak")) {
            return false;
        }
        try {
            Process process = new ProcessBuilder("flatpak", "list", "--app", "--columns=application")
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                return reader.lines()
                        .anyMatch(line -> line.trim().equals("com.valvesoftware.Steam"));
            }
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Checks whether a given command is available in the system PATH via {@code which}.
     *
     * @param command the command name to check
     *
     * @return true if the command was found
     */
    private boolean isCommandAvailable(String command) {
        try {
            Process process = new ProcessBuilder("which", command)
                    .redirectErrorStream(true)
                    .start();
            return process.waitFor() == 0;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private ProcessBuilder createSteamCommand(String command) {
        ProcessBuilder pb;
        String os = getOS();
        if (os.equals("windows")) {
            Path steamExe = steamInstallPath.resolve("steam.exe");
            pb = new ProcessBuilder(steamExe.toString(), command);
        } else {
            if (isFlatpakSteamInstalled()) {
                pb = new ProcessBuilder("flatpak", "run", "--env=PROTON_LOG=1", "com.valvesoftware.Steam", command);
            } else {
                pb = new ProcessBuilder("steam", command);
                pb.environment().put("PROTON_LOG", "1");
            }
        }
        return pb;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void setModPath(String modPath) {
        this.modPath = modPath;
    }

    // ───────────
    // Internal ──
    // ───────────

    /**
     * Exception thrown when the game cannot be launched.
     */
    public static class GameLaunchException extends Exception {

        public GameLaunchException(String message) {
            super(message);
        }

        public GameLaunchException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public interface Callback {
        void onGameStarted();
    }
}