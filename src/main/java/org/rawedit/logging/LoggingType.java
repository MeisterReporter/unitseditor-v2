package org.rawedit.logging;

/**
 * The types of logging message which are available for the {@link Logger}.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public enum LoggingType {
    /**
     * Debug messages are only useful for developers to trace issues.
     */
    DEBUG("Debug"),
    /**
     * Messages print useful but unimportant things and are therefore colored default.
     */
    MESSAGE("Message"),
    /**
     * Success indicates an operation or action executed successfully and is colored green to directly recognize it.
     */
    SUCCESS("Success"),
    /**
     * An information is important to get a glimpse for what's happening. It is colored cyan to better distinguish from
     * messages.
     */
    INFO("Info"),
    /**
     * A warning is a sign that something happened which will not corrupt the execution of the program but is important
     * to know, therefore its colored yellow.
     */
    WARNING("Warning"),
    /**
     * An error can cause serious issues while executing a program, it's vital to know when the program has an error.
     * Error are colored red.
     */
    ERROR("Error");

    private final String name;

    LoggingType(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
