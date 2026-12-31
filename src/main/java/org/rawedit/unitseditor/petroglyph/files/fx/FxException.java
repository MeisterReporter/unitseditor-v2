package org.rawedit.unitseditor.petroglyph.files.fx;

/**
 * Thrown when an effect (.fxo/.fx) or one of its shaders cannot be read, evaluated or translated.
 */
public class FxException extends Exception {

    public FxException(String message) {
        super(message);
    }

    public FxException(String message, Throwable cause) {
        super(message, cause);
    }
}
