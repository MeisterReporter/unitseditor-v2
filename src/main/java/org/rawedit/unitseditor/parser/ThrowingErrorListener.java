package org.rawedit.unitseditor.parser;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;

public class ThrowingErrorListener extends BaseErrorListener {

    public static final ThrowingErrorListener INSTANCE = new ThrowingErrorListener();

    @Override
    public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                            int line, int charPositionInLine, String msg, RecognitionException e)
            throws ParsingException {
        // There is no exception for a token that is only missing or too much
        int stop = offendingSymbol instanceof Token token ? token.getStopIndex()
                : e != null && e.getOffendingToken() != null ? e.getOffendingToken().getStopIndex() : -1;
        throw new ParsingException(line, charPositionInLine, stop, msg);
    }
}
