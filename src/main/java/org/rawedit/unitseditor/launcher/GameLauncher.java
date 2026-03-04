package org.rawedit.unitseditor.launcher;

import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

public class GameLauncher {

    private static final Logger log = Logger.getClientInstance();

    private static final String MOD_LAUNCH_OPTIONS = "MODPATH=%s";

    private static final List<String> EAW_GAME_EXECUTABLES = List.of("sweaw.exe", "runme.exe");
    private static final List<String> FOC_GAME_EXECUTABLES = List.of("swfoc.exe", "runme2.exe");

    private static final String REG_DWORD = "REG_DWORD";
    private static final String REG_SZ = "REG_SZ";

    private static final File EDITOR_DIR = new File(System.getProperty("user.home"), ".ue");

    private String gameDir = "";
    private String modPath = "";

    private int gpuIndex = 0;
    private Path gamePath;
    private Process gameProcess;
    private Callback callback;

    public void launchGame() {
        gamePath = Path.of(gameDir);

        // Find Empire at War .exe
        File eawExecutable = null;
        if (Files.exists(gamePath.resolve("GameData/" + EAW_GAME_EXECUTABLES.getFirst()))) {
            eawExecutable = gamePath.resolve("GameData/" + EAW_GAME_EXECUTABLES.getFirst()).toFile();
        } else if (Files.exists(gamePath.resolve(EAW_GAME_EXECUTABLES.get(1)))) {
            eawExecutable = gamePath.resolve(EAW_GAME_EXECUTABLES.get(1)).toFile();
        } else {
            log.warning("EaW executable not found");
        }
        // Find Forces of Corruption .exe
        File focExecutable = null;
        if (Files.exists(gamePath.resolve("corruption/" + FOC_GAME_EXECUTABLES.getFirst()))) {
            focExecutable = gamePath.resolve("corruption/" + FOC_GAME_EXECUTABLES.getFirst()).toFile();
        } else if (Files.exists(gamePath.resolve(FOC_GAME_EXECUTABLES.get(1)))) {
            focExecutable = gamePath.resolve(FOC_GAME_EXECUTABLES.get(1)).toFile();
        } else if (Files.exists(gamePath.resolve("EAWX/" + FOC_GAME_EXECUTABLES.getFirst()))) {
            focExecutable = gamePath.resolve("EAWX/" + FOC_GAME_EXECUTABLES.getFirst()).toFile();
        } else if (Files.exists(gamePath.resolve(FOC_GAME_EXECUTABLES.get(1)))) {
            focExecutable = gamePath.resolve(FOC_GAME_EXECUTABLES.get(1)).toFile();
        } else {
            log.warning("FoC executable not found");
        }

        int launchGameIndex = -1;

        if (!Window.getWindows().isEmpty()) {
            VBox content = new VBox(8);
            content.setPadding(new Insets(16));
            RadioButton selectEaw = new RadioButton("Empire at War");
            RadioButton selectFoc = new RadioButton("Forces of Corruption");
            ToggleGroup toggleGroup = new ToggleGroup();
            selectEaw.setToggleGroup(toggleGroup);
            selectFoc.setToggleGroup(toggleGroup);
            toggleGroup.selectToggle(selectEaw);

            Alert alert = new DialogBuilder()
                    .setTitle("Game Launcher")
                    .setHeaderText("Select which game you want to launch")
                    .setContent(content)
                    .build();
            alert.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                if (selectEaw.isSelected()) {
                    launchGameIndex = 0;
                } else if (selectFoc.isSelected()) {
                    launchGameIndex = 1;
                }
            }
        } else {
            Scanner scanner = new Scanner(System.in);
            boolean request = true;
            while (request) {
                System.out.println("Select which game you want to launch:");
                System.out.println("1> Empire at War");
                System.out.println("2> Forces of Corruption");
                System.out.print("> ");
                int idx = scanner.nextInt();
                if (idx == 1 || idx == 2) {
                    launchGameIndex = idx - 1;
                    request = false;
                } else {
                    System.out.printf("Invalid input %d, enter a value between [1,2].%n", idx);
                }
            }
        }

        if (launchGameIndex > -1) {
            ProcessBuilder pb;
            if (launchGameIndex == 0) {
                pb = createLaunchCommand(eawExecutable, MOD_LAUNCH_OPTIONS.formatted(modPath));
            } else {
                pb = createLaunchCommand(focExecutable, MOD_LAUNCH_OPTIONS.formatted(modPath));
            }
            String dpiDesktop = "96";
            String dpiFont = "96";
            try {
                if (getOS().equals("linux")) {
                    // installRequiredLibs();
                    updateRegistry(eawExecutable, focExecutable);
                    dpiDesktop = readWineRegistry("HKEY_CURRENT_USER\\Control Panel\\Desktop", "LogPixels");
                    dpiFont = readWineRegistry("HKEY_CURRENT_USER\\Software\\Wine\\Fonts", "LogPixels");
                    setWineRegistry("HKEY_CURRENT_USER\\Control Panel\\Desktop", "LogPixels", "96", REG_DWORD);
                    setWineRegistry("HKEY_CURRENT_USER\\Software\\Wine\\Fonts", "LogPixels", "96", REG_DWORD);
                    restartWineServer();
                }
                log.message("Executing: " + pb.command());
                gameProcess = pb.start();
                Thread outputThread = readProcessOutput("Game", gameProcess);
                if (callback != null) callback.onGameStarted();
                int exitCode = gameProcess.waitFor();
                outputThread.join();
                if (exitCode != 0) {
                    log.error("[Game] Exited with code: " + exitCode);
                } else {
                    log.message("[Game] Exited.");
                }
            } catch (IOException | InterruptedException e) {
                log.error(e);
            } finally {
                // Reset dpi to original value
                if (dpiDesktop != null && dpiFont != null) {
                    int dpiValue = dpiDesktop.startsWith("0x")
                            ? Integer.parseInt(dpiDesktop.substring(2), 16)
                            : Integer.parseInt(dpiDesktop);
                    try {
                        setWineRegistry("HKEY_CURRENT_USER\\Control Panel\\Desktop", "LogPixels",
                                String.valueOf(dpiValue), REG_DWORD);
                    } catch (IOException | InterruptedException e) {
                        log.error(e);
                    }
                    dpiValue = dpiFont.startsWith("0x")
                            ? Integer.parseInt(dpiFont.substring(2), 16)
                            : Integer.parseInt(dpiFont);
                    try {
                        setWineRegistry("HKEY_CURRENT_USER\\Software\\Wine\\Fonts", "LogPixels",
                                String.valueOf(dpiValue), REG_DWORD);
                    } catch (IOException | InterruptedException e) {
                        log.error(e);
                    }
                }
            }
        }
    }

    public void stopGame() {
        if (gameProcess != null) {
            gameProcess.destroy();
        }
    }

    // ───────────────────
    // Internal Methods ──
    // ───────────────────

    private void restartWineServer() throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder("wineserver", "-k");
        pb.redirectErrorStream(true);

        log.message("Restarting wineserver to apply registry changes...");
        pb.start().waitFor();

        // Give wineserver time to fully stop before the next wine invocation
        Thread.sleep(500);
    }

    private void updateRegistry(File eawExecutable, File focExecutable) throws IOException, InterruptedException {
        if (eawExecutable == null || focExecutable == null) {
            throw new RuntimeException(
                    "Both the Empire at War and Forces of Corruption executables must be found to update the registry");
        }
        // EaW
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War\\1.0",
                "EAWGold",
                String.valueOf(0x01323fb3),
                REG_DWORD
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War\\1.0",
                "ExePath",
                toWinePath(eawExecutable.toPath()),
                REG_SZ
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War\\1.0",
                "Installed",
                String.valueOf(0x00000001),
                REG_DWORD
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War\\1.0",
                "InstallPath",
                toWinePath(eawExecutable.getParentFile().toPath()),
                REG_SZ
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War\\1.0",
                "Revision",
                String.valueOf(0x00002779), // V1.5
                REG_DWORD
        );
        // FoC
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War Forces of Corruption\\1.0",
                "EAWGold",
                String.valueOf(0x01323fb3),
                REG_DWORD
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War Forces of Corruption\\1.0",
                "ExePath",
                toWinePath(focExecutable.toPath()),
                REG_SZ
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War Forces of Corruption\\1.0",
                "Installed",
                String.valueOf(0x00000001),
                REG_DWORD
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War Forces of Corruption\\1.0",
                "InstallPath",
                toWinePath(focExecutable.getParentFile().toPath()),
                REG_SZ
        );
        setWineRegistry(
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\LucasArts\\Star Wars Empire at War Forces of Corruption\\1.0",
                "Revision",
                String.valueOf(0x00002774), // V1.0
                REG_DWORD
        );
    }

    // ───────────────────
    // Registry Utility ──
    // ───────────────────

    /**
     * Sets a string value in the Wine registry using the reg add command. Both the 32-bit (Wow6432Node) and 64-bit
     * registry hives are written to ensure compatibility with both 32-bit and 64-bit applications.
     *
     * @param keyPath   the registry key path (e.g. "HKEY_LOCAL_MACHINE\SOFTWARE\...")
     * @param valueName the name of the registry value to set
     * @param data      the string data to write
     *
     * @throws IOException          if the process cannot be started
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    private void setWineRegistry(String keyPath, String valueName, String data, String type)
            throws IOException, InterruptedException {
        // Write to both 64-bit and 32-bit (Wow6432Node) registry hives
        List<String> keyPaths = List.of(
                keyPath,
                keyPath.replace("SOFTWARE\\", "SOFTWARE\\Wow6432Node\\")
        );

        for (String path : keyPaths) {
            ProcessBuilder pb = new ProcessBuilder(
                    "wine", "reg", "add", path,
                    "/v", valueName,
                    "/t", type,
                    "/d", data,
                    "/f"
            );
            pb.redirectErrorStream(true);

            log.message("Setting registry: " + path + " -> " + valueName + " = " + data);

            Process process = pb.start();
            Thread outputThread = readProcessOutput("Wine", process);
            int exitCode = process.waitFor();
            outputThread.join();

            if (exitCode != 0) {
                log.error("Failed to set registry key: " + path + " (exit code " + exitCode + ")");
            }
        }
    }

    /**
     * Reads a value from the Wine registry using the reg query command.
     *
     * @param keyPath   the registry key path (e.g. "HKEY_CURRENT_USER\Control Panel\Desktop")
     * @param valueName the name of the registry value to read
     *
     * @return the value data as a string, or null if the key/value was not found
     *
     * @throws IOException          if the process cannot be started
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    private String readWineRegistry(String keyPath, String valueName)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(
                "wine", "reg", "query", keyPath,
                "/v", valueName
        );
        pb.redirectErrorStream(true);

        Process process = pb.start();

        String result = null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // Output format: "    <valueName>    REG_SZ    <data>"
                //                "    <valueName>    REG_DWORD    0x<hex>"
                String trimmed = line.trim();
                if (trimmed.startsWith(valueName)) {
                    String[] parts = trimmed.split("\\s{2,}");
                    if (parts.length >= 3) {
                        result = parts[parts.length - 1].trim();
                    }
                }
            }
        }

        process.waitFor();
        return result;
    }

    /**
     * Converts an absolute Linux path to its Wine Windows path equivalent. Wine maps the root filesystem (/) to the Z:
     * drive by default.
     *
     * @param path the Linux path to convert
     *
     * @return the Wine-compatible Windows path (e.g. "Z:\\home\\user\\...")
     */
    private String toWinePath(Path path) {
        return "Z:\\" + path.toAbsolutePath().toString()
                .replace("/", "\\")
                .replaceFirst("^\\\\", "");
    }

    // ──────────────────
    // Process Utility ──
    // ──────────────────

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

    private ProcessBuilder createLaunchCommand(File executable, String... args) {
        ProcessBuilder pb;
        String os = getOS();
        String[] cmd;
        if (os.equals("windows")) {
            cmd = new String[args.length + 1];
            cmd[0] = executable.getAbsolutePath();
            System.arraycopy(args, 0, cmd, 1, args.length);
        } else {
            cmd = new String[args.length + 2];
            cmd[0] = "wine";
            cmd[1] = executable.getAbsolutePath();
            System.arraycopy(args, 0, cmd, 2, args.length);
        }
        pb = new ProcessBuilder(cmd);
        if (os.equals("linux")) {
            // Is steam version?
            if (Files.exists(executable.getParentFile().toPath().resolve("steam_api64.dll"))) {
                throw new RuntimeException("The provided game installation is the Steam version, " +
                        "which will not run using wine. Use the builtin Steam launcher instead.");
            }
            // Set linux options
            pb.environment().put("WINEDEBUG", "err+all");
            // Forward display environment to Wine
            String display = System.getenv("DISPLAY");
            String waylandDisplay = System.getenv("WAYLAND_DISPLAY");
            if (display != null) {
                pb.environment().put("DISPLAY", display);
                log.message("Set DISPLAY to: " + display);
            }
            if (waylandDisplay != null) {
                pb.environment().put("WAYLAND_DISPLAY", waylandDisplay);
                log.message("Set WAYLAND_DISPLAY to: " + waylandDisplay);
            }
            // Set graphics card
            // Does not work!
            /*GPUUtil.GPUInfo info = GPUUtil.unixListAvailableGpus().get(gpuIndex);
            log.message("Using GPU: %s".formatted(info.name()));
            pb.environment().put("DRI_PRIME", String.valueOf(gpuIndex));
            pb.environment().put("MESA_VK_DEVICE_SELECT", "pci:%s:%s".formatted(
                    info.vendor().replace("0x", ""),
                    info.device().replace("0x", "")
            ));
            log.message("Setup Environment Variables");*/
        }
        File directory = executable.getParentFile();
        log.message("Directory: " + directory);
        pb.directory(directory);
        pb.redirectErrorStream(true);
        return pb;
    }

    // ─────────────
    // OS Utility ──
    // ─────────────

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

    // ─────────
    // Setter ──
    // ─────────

    public void setGameDir(String gameDir) {
        this.gameDir = gameDir;
    }

    public void setModPath(String modPath) {
        this.modPath = modPath;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    // ───────────────────
    // Internal Classes ──
    // ───────────────────

    public interface Callback {
        void onGameStarted();
    }
}
