package org.rawedit.logging;

/**
 * The side the Logger currently logs for.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public enum LoggingSide {
    /**
     * Indicator for a Neutral logging, not client, not server.
     */
    NEUTRAL("Neutral"),
    /**
     * Indicator for the client side.
     */
    CLIENT("Client"),
    /**
     * Indicator for the server side.
     */
    SERVER("Server");

    private final String name;

    LoggingSide(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
