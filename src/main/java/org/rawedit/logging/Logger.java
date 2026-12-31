package org.rawedit.logging;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * A custom class for Logging. It supports message, success, info, warning and error printing. Every log output will be
 * written into a .log file in {@code ~/.ue/logs}. Further the Logger distinguishes between {@link LoggingSide#CLIENT}
 * and {@link LoggingSide#SERVER} and uses ANSI coloring for the messages.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public final class Logger {

    private static final String ANSI_RESET = "\u001B[0m";
    private static final String ANSI_BLACK = "\u001B[30m";
    private static final String ANSI_GREY = "\u001B[90m";
    private static final String ANSI_RED = "\u001B[31m";
    private static final String ANSI_GREEN = "\u001B[32m";
    private static final String ANSI_YELLOW = "\u001B[33m";
    private static final String ANSI_BLUE = "\u001B[34m";
    private static final String ANSI_PURPLE = "\u001B[35m";
    private static final String ANSI_CYAN = "\u001B[36m";
    private static final String ANSI_WHITE = "\u001B[37m";

    private static final String LOG_FORMAT = "[%s] [%s]: %s%n";
    private static final String LOG_FORMAT_LINE_UPDATE = "\r[%s] [%s]: %s";

    private static final int MAX_LOG_FILES = 30;

    private static final Set<LoggingType> PRINT_TYPES = new HashSet<>(Set.of(LoggingType.DEBUG, LoggingType.MESSAGE,
            LoggingType.SUCCESS, LoggingType.INFO, LoggingType.WARNING, LoggingType.ERROR));

    private static String parentPath = new File(System.getProperty("user.home"), ".ue").getPath();

    private static Logger neutralSingleton;
    private static Logger clientSingleton;
    private static Logger serverSingleton;

    private final LoggingSide side;

    private final File logFile;

    private Logger(LoggingSide side) {
        this.side = side;
        File logDirectory = new File(parentPath, "logs");
        // Create Logs directory if it does not exist
        if (!logDirectory.exists() && logDirectory.mkdirs()) {
            System.out.println("Created logs directory.");
        }
        File[] files = logDirectory.listFiles((dir, name) -> name.toLowerCase().endsWith(".log"));
        if (files != null) {
            // Remove the oldest files if the maximum number of log files is reached
            File toDelete = null;
            FileTime oldest = null;
            if (files.length >= MAX_LOG_FILES) {
                for (File file : files) {
                    try {
                        FileTime creationDate = (FileTime) Files.getAttribute(file.toPath(), "creationTime");
                        if (oldest == null || creationDate.compareTo(oldest) < 0) {
                            oldest = creationDate;
                            toDelete = file;
                        }
                    } catch (IOException e) {
                        System.err.println(getErrorStack(e));
                    }
                }
            }
            // Delete oldest file
            if (toDelete != null) {
                if (!toDelete.delete()) {
                    System.err.println("Could not delete log file: " + toDelete.getName());
                }
            }
        } else {
            System.err.println("Could not read logs directory");
        }
        // Create new log file
        String fileName = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + "_" + side.name();
        logFile = new File(logDirectory, fileName + ".log");
        if (!logFile.exists()) {
            try {
                if (!logFile.createNewFile()) {
                    System.err.println("Could not create log file: " + logFile.getName());
                }
            } catch (IOException e) {
                System.err.println(getErrorStack(e));
            }
        }
    }

    ////////////////////////////
    // Static Instance Getter //
    ////////////////////////////

    /**
     * Get the neutral instance of the Logger class. Once created the {@link Logger} reference is always the same on
     * your machine.
     *
     * @return The reference to the neutral instance.
     */
    public static Logger getNeutralInstance() {
        if (neutralSingleton == null) {
            neutralSingleton = new Logger(LoggingSide.NEUTRAL);
        }

        return neutralSingleton;
    }

    /**
     * Get the neutral instance of the Logger class. Once created the {@link Logger} reference is always the same on
     * your machine. You cen specify a path where your logfiles should land.
     *
     * @param parentPath The path where the log folder should be created.
     *
     * @return The reference to the neutral instance.
     */
    public static Logger getNeutralInstance(String parentPath) {
        Logger.parentPath = parentPath;
        return getNeutralInstance();
    }

    /**
     * Get the client instance of the Logger class. Once created the {@link Logger} reference is always the same on your
     * machine.
     *
     * @return The reference to the client instance.
     */
    public static Logger getClientInstance() {
        if (clientSingleton == null) {
            clientSingleton = new Logger(LoggingSide.CLIENT);
        }

        return clientSingleton;
    }

    /**
     * Get the client instance of the Logger class. Once created the {@link Logger} reference is always the same on your
     * machine. You cen specify a path where your logfiles should land.
     *
     * @param parentPath The path where the log folder should be created.
     *
     * @return The reference to the client instance.
     */
    public static Logger getClientInstance(String parentPath) {
        Logger.parentPath = parentPath;
        return getClientInstance();
    }

    /**
     * Get the server instance of the Logger class. Once created the {@link Logger} reference is always the same on your
     * machine.
     *
     * @return The reference to the server instance.
     */
    public static Logger getServerInstance() {
        if (serverSingleton == null) {
            serverSingleton = new Logger(LoggingSide.SERVER);
        }

        return serverSingleton;
    }

    /**
     * Get the server instance of the Logger class. Once created the {@link Logger} reference is always the same on your
     * machine. You cen specify a path where your logfiles should land.
     *
     * @param parentPath The path where the log folder should be created.
     *
     * @return The reference to the server instance.
     */
    public static Logger getServerInstance(String parentPath) {
        Logger.parentPath = parentPath;
        return getServerInstance();
    }

    public static boolean isPrinted(LoggingType type) {
        return PRINT_TYPES.contains(type);
    }

    public static void shouldPrint(LoggingType type, boolean print) {
        if (print) {
            PRINT_TYPES.add(type);
        } else {
            PRINT_TYPES.remove(type);
        }
    }

    public static void doNotPrint() {
        PRINT_TYPES.clear();
    }

    /////////////////////
    // Logging Methods //
    /////////////////////

    /**
     * Print a debug message to the log using the default color.
     *
     * @param msg The debug message to print
     */
    public void debug(String msg) {
        if (PRINT_TYPES.contains(LoggingType.DEBUG))
            System.out.printf(newLineInt() + ANSI_GREY + LOG_FORMAT + ANSI_RESET, side, LoggingType.DEBUG, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.DEBUG, msg));
    }

    /**
     * Print a message to the log using the default color.
     *
     * @param msg The message to print
     */
    public void message(String msg) {
        if (PRINT_TYPES.contains(LoggingType.MESSAGE))
            System.out.printf(newLineInt() + ANSI_RESET + LOG_FORMAT, side, LoggingType.MESSAGE, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.MESSAGE, msg));
    }

    /**
     * Print an {@link Exception} with its stack trace to the log using the default color.
     *
     * @param e The {@link Exception} which was thrown.
     */
    public void message(Exception e) {
        message(getErrorStack(e));
    }

    /**
     * Print a success message to the log using green color.
     *
     * @param msg The success message
     */
    public void success(String msg) {
        if (PRINT_TYPES.contains(LoggingType.SUCCESS))
            System.out.printf(newLineInt() + ANSI_GREEN + LOG_FORMAT + ANSI_RESET, side, LoggingType.SUCCESS, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.SUCCESS, msg));
    }

    /**
     * Print an information to the log using cyan color.
     *
     * @param msg The information message
     */
    public void info(String msg) {
        if (PRINT_TYPES.contains(LoggingType.INFO))
            System.out.printf(newLineInt() + ANSI_CYAN + LOG_FORMAT + ANSI_RESET, side, LoggingType.INFO, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.INFO, msg));
    }

    /**
     * Print an {@link Exception} with its stack trace to the log using cyan color.
     *
     * @param e The {@link Exception} which was thrown.
     */
    public void info(Exception e) {
        info(getErrorStack(e));
    }

    /**
     * Print a warning to the log using yellow color.
     *
     * @param msg The warning message
     */
    public void warning(String msg) {
        if (PRINT_TYPES.contains(LoggingType.WARNING))
            System.out.printf(newLineInt() + ANSI_YELLOW + LOG_FORMAT + ANSI_RESET, side, LoggingType.WARNING, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.WARNING, msg));
    }

    /**
     * Print an {@link Exception} with its stack trace to the log using yellow color.
     *
     * @param e The {@link Exception} which was thrown.
     */
    public void warning(Exception e) {
        warning(getErrorStack(e));
    }

    /**
     * Print an error to the log using red color.
     *
     * @param msg The error message.
     */
    public void error(String msg) {
        if (PRINT_TYPES.contains(LoggingType.ERROR))
            System.out.printf(newLineInt() + ANSI_RED + LOG_FORMAT + ANSI_RESET, side, LoggingType.ERROR, msg);
        writeToLogFile(LOG_FORMAT.formatted(side, LoggingType.ERROR, msg));
    }

    /**
     * Print an {@link Exception} with its stack trace to the log using red color.
     *
     * @param e The {@link Exception} which was thrown.
     */
    public void error(Throwable e) {
        error(getErrorStack(e));
    }

    public void updateLine(LoggingType type, String msg) {
        System.out.printf(LOG_FORMAT_LINE_UPDATE, side, type, msg);
    }

    public void progress(Optional<Long> startTimeMs, long max, long current) {
        String etaHms = "N/A";
        if (startTimeMs.isPresent()) {
            long eta = current == 0 ? 0 : (max - current) * (System.currentTimeMillis() - startTimeMs.get()) / current;
            etaHms = current == 0 ? "N/A" : String.format("%02d:%02d:%02d", TimeUnit.MILLISECONDS.toHours(eta),
                    TimeUnit.MILLISECONDS.toMinutes(eta) % TimeUnit.HOURS.toMinutes(1),
                    TimeUnit.MILLISECONDS.toSeconds(eta) % TimeUnit.MINUTES.toSeconds(1));
        }

        StringBuilder string = new StringBuilder(140);
        int percent = (int) (current * 100 / max);
        string.append("\r")
                .append(String.join("", Collections.nCopies(percent == 0 ? 2 : 2 - (int) (Math.log10(percent)), " ")))
                .append(String.format(" %d%% [", percent))
                .append(String.join("", Collections.nCopies(percent, "=")))
                .append('>')
                .append(String.join("", Collections.nCopies(100 - percent, " ")))
                .append(']')
                .append(String.format(" %d/%d, ETA: %s", current, max, etaHms));
        System.out.printf(LOG_FORMAT_LINE_UPDATE, side, "Progress", string);
    }

    private boolean animationRun = false;
    private int animationIndex = 0;
    private String intermediateMessage = "";
    private final Runnable intermediateRunnable = () -> {
        final String animationSequence = "|/-\\";
        final float animationTime = 2f;
        while (animationRun) {
            updateLine(LoggingType.INFO, intermediateMessage + " " + animationSequence.charAt(animationIndex));
            animationIndex = (animationIndex + 1) % animationSequence.length();
            try {
                Thread.sleep((long) ((animationTime + 1000f) / animationSequence.length()));
            } catch (InterruptedException e) {
                error(e);
            }
        }
    };

    public void startIntermediate(String msg) {
        animationRun = true;
        animationIndex = 0;
        intermediateMessage = msg;
        new Thread(intermediateRunnable, "Logger Intermediate Animation").start();
    }

    public void endIntermediate() {
        animationRun = false;
        intermediateMessage = "";
        System.out.println("\r");
    }

    // -------------------------
    // Private Helper Methods --
    // -------------------------

    private String getErrorStack(Throwable e) {
        StringBuilder builder = new StringBuilder();
        builder.append(e.getMessage());
        for (StackTraceElement stackTrace : e.getStackTrace()) {
            builder.append(System.lineSeparator());
            builder.append("at ");
            builder.append(stackTrace);
        }
        return builder.toString();
    }

    private void writeToLogFile(String msg) {
        if (!logFile.exists()) return;
        // Write the message at the end of the log file
        try {
            FileWriter writer = new FileWriter(logFile, true);
            writer.write(msg);
            writer.close();
        } catch (IOException e) {
            System.err.println(getErrorStack(e));
        }
    }

    /**
     * Returns a new line indicator (str.format) based on whether the intermediate animation is running or not.
     */
    private String newLineInt() {
        return (animationRun ? "%n" : "");
    }
}
