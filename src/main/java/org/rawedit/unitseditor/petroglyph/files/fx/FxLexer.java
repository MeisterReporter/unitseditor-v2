package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits preprocessed {@code .fx} source into tokens. Comments and preprocessor leftovers are skipped.
 */
final class FxLexer {

    enum Kind {
        IDENTIFIER, NUMBER, STRING, SYMBOL, END
    }

    /**
     * @param text  characters of the token; strings without their quotes
     * @param begin offset of the first character in the source
     * @param end   offset after the last character
     */
    record Token(Kind kind, String text, int begin, int end, int line) {

        boolean is(String symbol) {
            return kind != Kind.STRING && text.equals(symbol);
        }
    }

    private static final Pattern TOKEN = Pattern.compile(
            "(?<skip>\\s+|//[^\\n]*|/\\*.*?\\*/|#[^\\n]*)"
                    + "|(?<name>[A-Za-z_]\\w*)"
                    + "|(?<number>0[xX][0-9a-fA-F]+[uUlL]*|(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?[fFhHuUlL]*)"
                    + "|\"(?<string>[^\"]*)\""
                    + "|(?<symbol><=|>=|==|!=|&&|\\|\\||\\+\\+|--|\\+=|-=|\\*=|/=|<<|>>|.)", Pattern.DOTALL);

    private FxLexer() {
    }

    static List<Token> tokenize(String source) {
        List<Token> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(source);
        int position = 0;
        int line = 1;
        while (position < source.length() && matcher.find(position)) {
            int begin = matcher.start();
            int end = matcher.end();
            if (matcher.group("skip") == null) {
                String text = matcher.group("name");
                Kind kind = Kind.IDENTIFIER;
                if (text == null) {
                    text = matcher.group("number");
                    kind = Kind.NUMBER;
                }
                if (text == null) {
                    text = matcher.group("string");
                    kind = Kind.STRING;
                }
                if (text == null) {
                    text = matcher.group("symbol");
                    kind = Kind.SYMBOL;
                }
                tokens.add(new Token(kind, text, begin, end, line));
            }
            for (int i = begin; i < end; i++) {
                if (source.charAt(i) == '\n') {
                    line++;
                }
            }
            position = end;
        }
        tokens.add(new Token(Kind.END, "", source.length(), source.length(), line));
        return tokens;
    }
}
