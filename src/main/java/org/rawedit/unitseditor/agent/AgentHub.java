package org.rawedit.unitseditor.agent;

import java.util.List;
import java.util.ArrayList;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.agent.mcp.McpAccess;
import org.rawedit.unitseditor.agent.mcp.McpServer;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.IOException;

/**
 * The tools of the open project and the interface through which external agents reach them.
 */
public final class AgentHub {

    private static final Logger log = Logger.getClientInstance();

    private static volatile ToolBox tools;
    /** Those of the Copilot and more. */
    private static volatile ToolBox agentTools;
    private static volatile Workspace workspace;
    private static McpServer server;
    private static McpAccess access;

    private AgentHub() {
    }

    /** Called when a project is opened in the main window. */
    public static void open(EditorArea area, AgentServices services) {
        workspace = new EditorWorkspace(area);
        ProjectTools project = new ProjectTools(workspace, services);
        tools = new ToolBox(project.all());
        List<AgentTool> all = new ArrayList<>(project.all());
        all.addAll(new EditorTools(area, project).all());
        all.addAll(new UiTools(path -> workspace.open(project.any(path), 0)).all());
        agentTools = new ToolBox(all);
    }

    /** Called when the project is closed. */
    public static void close() {
        tools = null;
        agentTools = null;
        workspace = null;
        stopServer();
    }

    public static ToolBox tools() {
        return tools;
    }

    public static Workspace workspace() {
        return workspace;
    }

    /**
     * Starts or stops the interface for external agents as the settings say.
     *
     * @return the problem if it could not be started, otherwise {@code null}
     */
    public static synchronized String applySettings() {
        ProgramSettings settings = SettingsManager.getInstance().getGlobal();
        if (!settings.getBool(ProgramSettings.KEY_AGENT_SERVER)) {
            stopServer();
            return null;
        }
        int port = settings.getInt(ProgramSettings.KEY_AGENT_SERVER_PORT);
        try {
            McpAccess wanted = McpAccess.forPort(port);
            // An agent that saves the settings would lose its connection
            if (server != null && wanted.equals(access)) return null;
            stopServer();
            McpServer started = new McpServer(() -> agentTools, wanted, Globals.VERSION);
            started.start();
            server = started;
            access = wanted;
            return null;
        } catch (IOException e) {
            log.error("The agent interface could not be started on port " + port);
            log.error(e);
            return e.getMessage();
        }
    }

    public static synchronized boolean isServerRunning() {
        return server != null;
    }

    private static synchronized void stopServer() {
        if (server != null) server.stop();
        server = null;
    }
}
