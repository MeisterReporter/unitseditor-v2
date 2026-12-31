package org.rawedit.unitseditor.components.editors.common;

import org.rawedit.logging.Logger;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;

/**
 * Opens files with the program the operating system has for them.
 */
public final class SystemOpener {

    private SystemOpener() {
    }

    public static void open(File file) {
        // AWT may block for a moment, and on Linux it conflicts with the GTK of JavaFX
        Thread thread = new Thread(() -> {
            try {
                if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                    Desktop.getDesktop().open(file);
                } else {
                    new ProcessBuilder("xdg-open", file.getAbsolutePath())
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                }
            } catch (IOException | UnsupportedOperationException e) {
                Logger.getClientInstance().error("Opening " + file.getName() + " failed: " + e.getMessage());
            }
        }, "Open externally");
        thread.setDaemon(true);
        thread.start();
    }
}
