package org.rawedit.unitseditor.util;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class ReflectionUtil {

    private ReflectionUtil() {
        ErrorUtil.throwUtilityClass(this);
    }

    /**
     * Returns a string representation of the caller's stack trace, excluding the first two elements (the current method
     * and its caller).
     *
     * @return a string representation of the caller's stack trace
     */
    public static String getCallerTrace() {
        return Arrays.stream(Thread.currentThread().getStackTrace())
                .skip(2)
                .map(e -> String.format("%s.%s(%s:%d)",
                        e.getClassName(),
                        e.getMethodName(),
                        e.getFileName(),
                        e.getLineNumber()))
                .collect(Collectors.joining("\n    at ", "", ""));
    }
}
