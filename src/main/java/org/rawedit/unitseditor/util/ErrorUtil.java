package org.rawedit.unitseditor.util;

public final class ErrorUtil {

    private ErrorUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    public static String getErrorStack(Exception e) {
        StringBuilder builder = new StringBuilder();
        builder.append(e.getMessage());
        for (StackTraceElement stackTrace : e.getStackTrace()) {
            builder.append(System.lineSeparator());
            builder.append("at ");
            builder.append(stackTrace);
        }
        return builder.toString();
    }
}
