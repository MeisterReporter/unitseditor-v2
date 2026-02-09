package org.rawedit.unitseditor.util;

public final class ErrorUtil {

    private ErrorUtil() {
        throwUtilityClass(this);
    }

    public static void throwUtilityClass(Object caller) {
        throw new UnsupportedOperationException("%s is a utility class and cannot be instantiated"
                .formatted(caller.getClass())
        );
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
