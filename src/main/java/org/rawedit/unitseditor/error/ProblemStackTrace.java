package org.rawedit.unitseditor.error;

import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;

public class ProblemStackTrace {

    private static final int SKIP_ENTRIES = 4;

    private List<StackTraceElement> problemTrace;

    private ProblemStackTrace(int skipEntries) {
        this.problemTrace = new LinkedList<>();
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        if (trace.length > skipEntries) {
            for (int i = skipEntries; i < trace.length; i++) {
                StackTraceElement element = trace[i];
                // Add only relevant stack traces (= From the Program itself, not from Java or other libraries)
                if (element.getClassName().startsWith("org.rawedit.unitseditor")) {
                    this.problemTrace.add(trace[i]);
                }
            }
        }
    }

    public static ProblemStackTrace create() {
        return create(SKIP_ENTRIES);
    }

    /**
     *
     * @param skipEntries Number of stack trace entries to skip, mostly you want to use at least 2 to exclude the
     *                    current method and its caller. The method automatically adds 1 to skip itself.
     *
     * @return The problem stack trace
     */
    public static ProblemStackTrace create(int skipEntries) {
        return new ProblemStackTrace(skipEntries + 1);
    }

    public String stackTrace() {
        return problemTrace.stream()
                .map(e -> String.format("%s.%s(%s:%d)",
                        e.getClassName(),
                        e.getMethodName(),
                        e.getFileName(),
                        e.getLineNumber()))
                .collect(Collectors.joining("\n    at ", "", ""));
    }

    public void printStackTrace() {
        System.out.println(stackTrace());
    }

    public String toString() {
        StringBuilder builder = new StringBuilder();
        builder.append("Program");
        // Something we know the cause of?
        String lastMethod = problemTrace.getFirst().getMethodName();
        if (lastMethod.equals("parse")) {
            builder.append(" → File → Parsing");
        } else {
            // Anything else, just print the method names in the stack trace
            for (StackTraceElement element : problemTrace.reversed()) {
                String method = element.getMethodName();
                builder.append(" → ");
                builder.append(method);
            }
        }
        builder.append(" \uD83D\uDDF2");
        return builder.toString();
    }
}
