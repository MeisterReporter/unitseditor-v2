package org.rawedit.unitseditor.os;

import org.rawedit.logging.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

public class DesktopEntryManager {

    private static final Logger log = Logger.getClientInstance();

    public static String APP_NAME = "ChangeMe";
    public static String APP_ID = "me.change";
    public static String APP_ICON = "/icon.png";

    public static void createDesktopEntry() {
        if (!isLinux()) {
            return;
        }

        try {
            String userHome = System.getProperty("user.home");
            Path applicationsDir = Paths.get(userHome, ".local", "share", "applications");
            Path desktopFile = applicationsDir.resolve(APP_ID + ".desktop");

            Files.createDirectories(applicationsDir);

            String jarPath = getJarPath();
            String javaPath = getJavaPath();
            String iconPath = extractIcon();

            String desktopEntry = buildDesktopEntry(javaPath, jarPath, iconPath);

            Files.writeString(desktopFile, desktopEntry,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);

            desktopFile.toFile().setExecutable(true, false);

            updateDesktopDatabase();
        } catch (IOException e) {
            log.error(e);
        }
    }

    private static String buildDesktopEntry(String javaPath, String jarPath, String iconPath) {
        StringBuilder sb = new StringBuilder();
        sb.append("[Desktop Entry]\n");
        sb.append("Type=Application\n");
        sb.append("Version=1.0\n");
        sb.append("Name=").append(APP_NAME).append("\n");
        sb.append("Comment=Modding IDE for Star Wars: Empire at War\n");
        sb.append("Exec=").append(javaPath).append(" -jar ").append(jarPath).append(" %F\n");
        sb.append("Icon=").append(iconPath).append("\n");
        sb.append("Terminal=false\n");
        sb.append("Categories=Development;\n");
        sb.append("StartupWMClass=").append(APP_ID).append("\n");
        sb.append("StartupNotify=true\n");

        return sb.toString();
    }

    private static String getJarPath() {
        Path current = Paths.get(".");
        try {
            String path = DesktopEntryManager.class
                    .getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI()
                    .getPath();

            if (path.endsWith(".jar")) {
                return path;
            }

            return current.toAbsolutePath().normalize().toString();
        } catch (Exception e) {
            return current.toAbsolutePath().normalize().toString();
        }
    }

    private static String getJavaPath() {
        String javaHome = System.getProperty("java.home");
        Path javaBin = Paths.get(javaHome, "bin", "java");

        if (Files.exists(javaBin)) {
            return javaBin.toString();
        }

        return "java";
    }

    private static String extractIcon() throws IOException {
        String userHome = System.getProperty("user.home");

        Path simpleIconDir = Paths.get(userHome, ".local", "share", "pixmaps");
        Files.createDirectories(simpleIconDir);
        Path simpleIcon = simpleIconDir.resolve(APP_ID + ".png");

        String mainIconPath = null;

        try (var inputStream = DesktopEntryManager.class.getResourceAsStream(APP_ICON)) {
            if (inputStream != null) {
                Files.copy(inputStream, simpleIcon,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                mainIconPath = simpleIcon.toString();
            }
        }

        return mainIconPath != null ? mainIconPath : APP_ID;
    }

    private static void updateDesktopDatabase() {
        try {
            String userHome = System.getProperty("user.home");
            Path applicationsDir = Paths.get(userHome, ".local", "share", "applications");

            ProcessBuilder pb = new ProcessBuilder(
                    "update-desktop-database",
                    applicationsDir.toString()
            );
            pb.start().waitFor();

        } catch (Exception e) {
            log.error(e);
        }
    }

    public static boolean isLinux() {
        String os = System.getProperty("os.name").toLowerCase();
        return os.contains("linux");
    }

    public static void removeDesktopEntry() {
        if (!isLinux()) {
            return;
        }

        try {
            String userHome = System.getProperty("user.home");
            Path desktopFile = Paths.get(userHome, ".local", "share", "applications",
                    APP_ID + ".desktop");

            Files.deleteIfExists(desktopFile);
            updateDesktopDatabase();
        } catch (IOException e) {
            log.error(e);
        }
    }
}