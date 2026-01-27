package org.rawedit.ai;

import org.rawedit.ai.llm.model.Ollama;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

public final class OllamaStatus {

    private static final Logger log = Logger.getClientInstance();

    private OllamaStatus() {
        throw new UnsupportedOperationException("Utility class should not be instantiated");
    }

    public static boolean isRunning() {
        SettingsManager manager = SettingsManager.getInstance();
        ProgramSettings settings = manager.getGlobal();
        String url = settings.getString(ProgramSettings.KEY_AI_PROVIDER_URL);
        if (url == null || url.isEmpty()) {
            url = Ollama.DEFAULT_URL;
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(url.split(":")[0], Integer.parseInt(url.split(":")[1])), 30);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean start() {
        ProcessBuilder builder = new ProcessBuilder("ollama", "serve");
        try {
            builder.start();
        } catch (IOException e) {
            log.error(e);
            return false;
        }

        return true;
    }
}
