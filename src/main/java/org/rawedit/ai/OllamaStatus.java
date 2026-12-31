package org.rawedit.ai;

import org.rawedit.ai.llm.OllamaModel;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

public final class OllamaStatus {

    private static final Logger log = Logger.getClientInstance();

    private OllamaStatus() {
        throw new UnsupportedOperationException("Utility class should not be instantiated");
    }

    /**
     * @param url the address from the settings, empty for the default
     */
    public static boolean isRunning(String url) {
        String address = url == null || url.isBlank() ? OllamaModel.DEFAULT_URL
                : url.contains("://") ? url.trim() : "http://" + url.trim();
        try (Socket socket = new Socket()) {
            URI uri = URI.create(address);
            socket.connect(new InetSocketAddress(uri.getHost(), uri.getPort() < 0 ? 11434 : uri.getPort()), 500);
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Starts Ollama if it is installed and waits a moment until it answers.
     */
    public static boolean start() {
        try {
            new ProcessBuilder("ollama", "serve")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            for (int i = 0; i < 20; i++) {
                if (isRunning(null)) return true;
                Thread.sleep(250);
            }
        } catch (IOException e) {
            log.info("Ollama is not installed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return false;
    }
}
