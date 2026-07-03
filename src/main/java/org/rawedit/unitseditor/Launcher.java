package org.rawedit.unitseditor;

import javafx.application.Application;
import org.rawedit.unitseditor.components.terminal.TerminalOutputCapture;

public class Launcher {

    public static void main(String[] args) {
        // Must happen before anything writes to System.out, so the Terminal panel's Log tab misses nothing.
        TerminalOutputCapture.install();
        Application.launch(UnitsEditorApplication.class, args);
    }
}
