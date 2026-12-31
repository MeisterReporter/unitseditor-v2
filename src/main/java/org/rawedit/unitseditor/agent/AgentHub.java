package org.rawedit.unitseditor.agent;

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
    private static volatile Workspace workspace;
    private static McpServer server;

    private AgentHub() {
    }

    /** Called when a project is opened in the main window. */
    public static void open(Workspace workspace, AgentServices services) {
        AgentHub.workspace = workspace;
        tools = new ToolBox(new ProjectTools(workspace, services).all());
    }

    /** Called when the project is closed. */
    public static void close() {
        tools = null;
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
        stopServer();
        if (!settings.getBool(ProgramSettings.KEY_AGENT_SERVER)) return null;
        int port = settings.getInt(ProgramSettings.KEY_AGENT_SERVER_PORT);
        try {
            McpServer started = new McpServer(AgentHub::tools, McpAccess.forPort(port), Globals.VERSION);
            started.start();
            server = started;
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
