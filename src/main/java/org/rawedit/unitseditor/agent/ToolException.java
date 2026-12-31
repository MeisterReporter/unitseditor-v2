package org.rawedit.unitseditor.agent;

/**
 * A tool cannot do what was asked. The message is written for the model: it says what is wrong and what to do instead.
 */
public class ToolException extends Exception {

    public ToolException(String message) {
        super(message);
    }
}
