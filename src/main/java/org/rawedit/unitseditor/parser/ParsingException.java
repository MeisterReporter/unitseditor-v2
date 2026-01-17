package org.rawedit.unitseditor.parser;

import org.antlr.v4.runtime.misc.ParseCancellationException;

public class ParsingException extends ParseCancellationException {

    private final int line;
    private final int charPositionInLine;
    private final int end;
    private final String msg;

    public ParsingException(int line, int charPositionInLine, int end, String msg) {
        super("line " + line + ":" + charPositionInLine + " " + msg);
        this.line = line;
        this.charPositionInLine = charPositionInLine;
        this.end = end;
        this.msg = msg;
    }

    // ---------
    // Getter --
    // ---------

    public int getLine() {
        return line;
    }

    public int getCharPositionInLine() {
        return charPositionInLine;
    }

    public String getMsg() {
        return msg;
    }

    public int getEnd() {
        return end;
    }
}
