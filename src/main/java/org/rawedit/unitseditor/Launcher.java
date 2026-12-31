package org.rawedit.unitseditor;

import javafx.application.Application;
import org.rawedit.unitseditor.components.terminal.TerminalOutputCapture;

public class Launcher {

    public static void main(String[] args) throws java.io.IOException {
        if (args.length > 0 && args[0].equals("--mcp")) {
            // Only passes messages of an agent on to the running editor
            org.rawedit.unitseditor.agent.mcp.McpBridge.run();
            return;
        }
        // Must happen before anything writes to System.out, so the Terminal panel's Log tab misses nothing.
        TerminalOutputCapture.install();
        Application.launch(UnitsEditorApplication.class, args);
    }
}
